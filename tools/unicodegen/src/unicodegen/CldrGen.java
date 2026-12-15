package unicodegen;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.StringReader;
import java.util.Enumeration;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.xml.XMLConstants;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.DefaultHandler;

/** Generates a compact table from the CLDR supplemental and BCP 47 XML data. / CLDR 보충 및 BCP 47 XML 자료에서 간결한 표를 만든다. */
final class CldrGen extends DefaultHandler {
    /** Largest XML entry used by the conversion. / 변환에 사용하는 XML 항목 하나의 최대 크기. */
    private static final long MAX_ENTRY = 2000000;
    /** Sorted output keyed by table name and lookup value. / 표 이름과 조회 값을 키로 사용하는 정렬된 출력. */
    private final TreeMap<String, String> rows = new TreeMap<String, String>();
    /** BCP 47 extension key currently being read. / 현재 읽는 BCP 47 확장 키. */
    private String key;

    /** Constructs one extractor with empty output. / 빈 출력으로 변환기 하나를 만든다. */
    private CldrGen() {
    }

    /** Writes the sorted CLDR data as UTF-8 tab-separated rows. / 정렬된 CLDR 자료를 UTF-8 탭 구분 행으로 쓴다. */
    static void write(File input, File output) throws IOException {
        CldrGen data = new CldrGen();
        ZipFile archive = new ZipFile(input);
        try {
            XMLReader parser = parser();
            data.read(parser, archive, archive.getEntry("common/supplemental/supplementalMetadata.xml"));
            data.read(parser, archive, archive.getEntry("common/supplemental/likelySubtags.xml"));
            Enumeration<? extends ZipEntry> entries = archive.entries();
            while (entries.hasMoreElements()) { // 확장 키와 값의 참고 표가 든 XML만 선별하여 읽는다.
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (name.startsWith("common/bcp47/") && name.endsWith(".xml")) {
                    data.read(parser, archive, entry);
                }
            }
        } catch (SAXException e) {
            throw new IOException("Invalid CLDR XML", e);
        } catch (ParserConfigurationException e) {
            throw new IOException("Cannot configure CLDR XML parser", e);
        } finally {
            archive.close();
        }
        data.save(output);
    }

    /** Configures the JRE XML reader without network entity resolution. / 네트워크 엔터티 조회를 사용하지 않도록 JRE XML 판독기를 설정한다. */
    private static XMLReader parser() throws ParserConfigurationException, SAXException {
        SAXParserFactory factory = SAXParserFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        XMLReader parser = factory.newSAXParser().getXMLReader();
        parser.setFeature("http://xml.org/sax/features/external-general-entities", false);
        parser.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        return parser;
    }

    /** Parses a selected ZIP entry in place. / 선택한 ZIP 항목을 파일로 풀지 않고 읽는다. */
    private void read(XMLReader parser, ZipFile archive, ZipEntry entry) throws IOException, SAXException {
        if (entry == null || entry.getSize() < 1 || entry.getSize() > MAX_ENTRY) {
            throw new IOException("Missing or oversized CLDR table: " + entry);
        }
        key = null;
        parser.setContentHandler(this);
        parser.setEntityResolver(this);
        InputStream bytes = archive.getInputStream(entry);
        try {
            parser.parse(new InputSource(bytes));
        } finally {
            bytes.close();
        }
    }

    /** Supplies an empty DTD when a pinned source names an external file. / 고정 원본이 외부 파일을 참조하면 빈 DTD를 제공한다. */
    public InputSource resolveEntity(String publicId, String systemId) {
        return new InputSource(new StringReader(""));
    }

    /** Selects alias and likely-subtag elements and stores their stable keys. / 별칭과 likelySubtags 요소를 선별하고 고정 키로 저장한다. */
    public void startElement(String uri, String localName, String name, Attributes attributes) throws SAXException {
        if ("likelySubtag".equals(name)) {
            add("likelySubtag", attributes.getValue("from"), attributes.getValue("to"));
        } else if ("languageAlias".equals(name) || "scriptAlias".equals(name) || "territoryAlias".equals(name)
                || "variantAlias".equals(name) || "subdivisionAlias".equals(name)) {
            add(name, attributes.getValue("type"), attributes.getValue("replacement"));
        } else if ("key".equals(name)) {
            key = attributes.getValue("name");
            aliases("extensionKey", attributes, null, key);
        } else if ("type".equals(name) && key != null) {
            aliases("extensionType", attributes, key + ":", attributes.getValue("name"));
        }
    }

    /** Clears the current extension key after its last type. / 마지막 타입을 읽은 뒤 현재 확장 키를 비운다. */
    public void endElement(String uri, String localName, String name) {
        if ("key".equals(name)) {
            key = null;
        }
    }

    /** Records each alias that can occur in a locale tag and any preferred replacement. / 로케일 태그에 나타날 수 있는 별칭과 우선 대체 표기를 기록한다. */
    private void aliases(String table, Attributes attrs, String prefix, String name) throws SAXException {
        String preferred = attrs.getValue("preferred");
        if (preferred != null) {
            add(table, prefix == null ? name : prefix + name, preferred);
        }
        String alias = attrs.getValue("alias");
        if (alias == null) {
            return;
        }
        for (String item : alias.split("\\s+")) { // 확장에 쓸 수 없는 외부 이름과 긴 키는 제외한다.
            String lower = item.toLowerCase(Locale.US);
            if (prefix == null ? lower.matches("[a-z0-9]{2}") : lower.matches("[a-z0-9]{3,8}(?:-[a-z0-9]{3,8})*")) {
                add(table, prefix == null ? lower : prefix + lower, preferred == null ? name : preferred);
            }
        }
    }

    /** Adds a normalized row and rejects conflicting data. / 정규화한 행을 추가하고 충돌 자료를 거부한다. */
    private void add(String table, String name, String replacement) throws SAXException {
        if (name == null || replacement == null || !name.matches("[A-Za-z0-9_:-]+") || !replacement.matches("[A-Za-z0-9_ -]+")) {
            throw new SAXException("Invalid CLDR row: " + table + " " + name + " " + replacement);
        }
        String row = table + "\t" + name.replace('_', '-').toLowerCase(Locale.US);
        String target = replacement.replace('_', '-');
        String previous = rows.put(row, target);
        if (previous != null && !previous.equals(target)) {
            throw new SAXException("Conflicting CLDR row: " + row);
        }
    }

    /** Checks that the input contained every required table before producing a stable UTF-8 file. / 고정 UTF-8 파일을 쓰기 전에 필수 표가 모두 들어 있는지 확인한다. */
    private void save(File output) throws IOException {
        String[] tables = {"languageAlias", "scriptAlias", "territoryAlias", "variantAlias", "subdivisionAlias", "likelySubtag", "extensionType"};
        for (String table : tables) { // 누락된 필수 자료에서 불완전한 출력 파일을 만들지 않는다.
            if (rows.subMap(table + "\t", table + "\n").isEmpty()) {
                throw new IOException("Missing CLDR table: " + table);
            }
        }
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(output), "UTF-8"));
        try {
            writer.write("# CLDR 48 supplemental and BCP 47 data. See META-INF/LICENSE-cldr.txt.\n");
            for (Map.Entry<String, String> row : rows.entrySet()) { // 항상 같은 순서와 줄바꿈으로 출력한다.
                writer.write(row.getKey());
                writer.write('\t');
                writer.write(row.getValue());
                writer.write('\n');
            }
        } finally {
            writer.close();
        }
    }
}
