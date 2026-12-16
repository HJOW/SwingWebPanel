package unicodegen;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.StringReader;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
    /** Separate date patterns and symbols extracted during the same SAX traversal. / 같은 SAX 순회에서 추출하는 날짜 패턴 및 기호 자료. */
    private final CldrDateData date = new CldrDateData(this);
    /** BCP 47 extension key currently being read. / 현재 읽는 BCP 47 확장 키. */
    private String key;
    /** Base name of the locale file being parsed. / 파싱 중인 로케일 파일의 기본 이름. */
    private String locale;
    /** Default numbering system characters collected from an LDML element. / LDML 요소에서 모은 기본 숫자 체계 문자열. */
    private StringBuilder numbering;
    /** Non-search collation identifiers found in the current locale. / 현재 로케일에서 찾은 검색 이외의 정렬 식별자. */
    private final Set<String> collations = new LinkedHashSet<String>();
    /** Parent locale table selected by the current supplemental component. / 현재 보충 자료 구성 요소가 선택한 상위 로케일 표. */
    private String parents;
    /** LDML list style for the current pattern group. / 현재 패턴 그룹의 LDML 목록 스타일. */
    private String listStyle;
    /** Part key for the current list pattern. / 읽고 있는 목록 패턴의 부분 키. */
    private String listPart;
    /** Text of the current list pattern. / 읽고 있는 목록 패턴의 내용. */
    private StringBuilder pattern;
    /** Supplemental table name for cardinal, ordinal or range rules. / 기수·서수·구간 규칙의 보충 자료 표 이름. */
    private String pluralTable;
    /** Locales sharing the current plural rule set. / 현재 복수형 규칙 집합을 공유하는 로케일. */
    private String pluralLocales;
    /** Category of the rule being read. / 읽고 있는 규칙의 범주. */
    private String pluralCategory;
    /** Rule and optional CLDR examples read from the current XML element. / 현재 XML 요소에서 읽은 규칙과 선택 CLDR 예시. */
    private StringBuilder pluralCondition;
    /** Whether the current number patterns belong to the Latin digit set. / 현재 숫자 패턴이 라틴 숫자 체계에 속하는지 여부. */
    private boolean latinDecimal;
    /** Long or short compact notation length. / 긴 또는 짧은 숫자 축약 표기 길이. */
    private String compactLength;
    /** Magnitude of the current compact pattern. / 읽고 있는 축약 패턴의 자릿수. */
    private String compactMagnitude;
    /** Plural category of the current compact pattern. / 현재 축약 패턴의 복수형 범주. */
    private String compactCategory;
    /** Text of the current compact decimal pattern. / 읽고 있는 십진수 축약 패턴의 내용. */
    private StringBuilder compactPattern;
    /** Relative unit and style, such as day or week-short. / day 또는 week-short 같은 상대 단위와 스타일. */
    private String relativeField;
    /** Future or past relative template group. / 미래 또는 과거 상대 템플릿 그룹. */
    private String relativeDirection;
    /** Table key of the relative or number data field being collected. / 수집 중인 상대 또는 숫자 자료 필드의 표 키. */
    private String dataKey;
    /** Table name of the relative or number data field being collected. / 수집 중인 상대 또는 숫자 자료 필드의 표 이름. */
    private String dataTable;
    /** Text of a data field that may contain localized characters. / 로케일 문자를 포함할 수 있는 자료 필드의 내용. */
    private StringBuilder localizedText;
    /** Active number symbol group's numbering system. / 현재 숫자 기호 그룹의 숫자 체계. */
    private String symbols;
    /** Numbering system of the current decimal or percentage pattern. / 현재 십진 또는 백분율 패턴의 숫자 체계. */
    private String numericPatternSystem;
    /** Decimal or percentage pattern table for the current LDML group. / 현재 LDML 그룹의 십진 또는 백분율 패턴 표. */
    private String numericPatternTable;
    /** Active numbering system for currency formatting. / 통화 서식의 현재 숫자 체계. */
    private String currencySystem;
    /** Current currency format length, or null for the standard length. / 현재 통화 서식 길이. 일반 길이면 null. */
    private String currencyLength;
    /** Standard or accounting currency format selected in the source. / 원본에서 선택한 일반 또는 회계 통화 서식. */
    private String currencyFormat;
    /** ISO code for the current currency names and symbols. / 현재 통화 이름과 기호의 ISO 코드. */
    private String currency;
    /** Current unit length for display patterns. / 표시 패턴의 현재 단위 길이. */
    private String unitLength;
    /** Current sanctioned simple unit name. / 현재 규격에서 허용한 단일 단위 이름. */
    private String unit;
    /** Whether the enclosing compound unit represents a rate denominator. / 둘러싼 복합 단위가 단위당 분모를 나타내는지 여부. */
    private boolean perUnit;
    /** Numbering system for range patterns. / 범위 패턴의 숫자 체계. */
    private String miscellaneousSystem;
    /** Current localeDisplayNames subtree marker. / 현재 localeDisplayNames 하위 트리 표지. */
    private boolean localizedNames;
    /** Current date-time field identifier for display names. / 날짜 필드 표시 이름을 위한 현재 식별자. */
    private String dateField;
    /** Whether the current day-period set supplies interval selection for formatting. / 현재 하루 시간대 집합이 서식 구간 선택을 제공하는지 여부. */
    private boolean dayPeriodFormatting;
    /** Locales sharing the current flexible day-period rules. / 현재 유연한 하루 시간대 규칙을 공유하는 로케일. */
    private String dayPeriodLocales;
    /** Unit identifiers from ECMA-402 table 2. / ECMA-402 표 2의 단위 식별자. */
    private static final String SANCTIONED_UNITS =
            "acre|bit|byte|celsius|centimeter|day|degree|fahrenheit|fluid-ounce|foot|gallon|gigabit|gigabyte|gram|hectare|hour|inch"
            + "|kilobit|kilobyte|kilogram|kilometer|liter|megabit|megabyte|meter|microsecond|mile|mile-scandinavian"
            + "|milliliter|millimeter|millisecond|minute|month|nanosecond|ounce|percent|petabyte|pound|second|stone|terabit|terabyte|week|yard|year";

    /** Constructs one extractor with empty output. / 빈 출력으로 변환기 하나를 만든다. */
    private CldrGen() {
    }

    /** Writes the sorted CLDR data as UTF-8 tab-separated rows. / 정렬된 CLDR 자료를 UTF-8 탭 구분 행으로 쓴다. */
    static void write(File input, File output, File zones) throws IOException {
        CldrGen data = new CldrGen();
        ZipFile archive = new ZipFile(input);
        try {
            XMLReader parser = parser();
            data.read(parser, archive, archive.getEntry("common/supplemental/supplementalMetadata.xml"));
            data.read(parser, archive, archive.getEntry("common/supplemental/likelySubtags.xml"));
            data.read(parser, archive, archive.getEntry("common/supplemental/supplementalData.xml"));
            data.read(parser, archive, archive.getEntry("common/supplemental/plurals.xml"));
            data.read(parser, archive, archive.getEntry("common/supplemental/ordinals.xml"));
            data.read(parser, archive, archive.getEntry("common/supplemental/pluralRanges.xml"));
            data.read(parser, archive, archive.getEntry("common/supplemental/numberingSystems.xml"));
            data.read(parser, archive, archive.getEntry("common/supplemental/dayPeriods.xml"));
            ZipEntry scripts = archive.getEntry("common/properties/scriptMetadata.txt");
            if (scripts == null || scripts.getSize() < 1 || scripts.getSize() > MAX_ENTRY) {
                throw new IOException("Missing or oversized CLDR script metadata");
            }
            data.readLines(archive.getInputStream(scripts), false);
            if (zones != null) {
                data.readLines(new FileInputStream(zones), true);
            }
            Enumeration<? extends ZipEntry> entries = archive.entries();
            while (entries.hasMoreElements()) { // 확장 키와 로케일별 숫자 및 정렬 자료의 XML을 선별한다.
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (name.endsWith(".xml") && (name.startsWith("common/bcp47/")
                        || name.startsWith("common/main/") || name.startsWith("common/collation/"))) {
                    data.read(parser, archive, entry);
                }
            }
        } catch (SAXException e) {
            throw new IOException("Invalid CLDR XML: " + e.getMessage(), e);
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
        String name = entry.getName();
        locale = name.startsWith("common/main/") || name.startsWith("common/collation/")
                ? name.substring(name.lastIndexOf('/') + 1, name.length() - 4) : null;
        if (name.startsWith("common/main/")) {
            add("locale", locale, locale);
        }
        numbering = null;
        collations.clear();
        parser.setContentHandler(this);
        parser.setEntityResolver(this);
        InputStream bytes = archive.getInputStream(entry);
        try {
            parser.parse(new InputSource(bytes));
            if (!collations.isEmpty()) {
                add("collations", locale, join(collations));
            }
        } finally {
            bytes.close();
        }
    }

    /** Supplies an empty DTD when a pinned source names an external file. / 고정 원본이 외부 파일을 참조하면 빈 DTD를 제공한다. */
    public InputSource resolveEntity(String publicId, String systemId) {
        return new InputSource(new StringReader(""));
    }

    /** Selects LDML and supplemental elements for locale lookup. / 로케일 조회용 LDML과 보충 자료 요소를 선별한다. */
    public void startElement(String uri, String localName, String name, Attributes attributes) throws SAXException {
        date.start(locale, name, attributes);
        if ("likelySubtag".equals(name)) {
            add("likelySubtag", attributes.getValue("from"), attributes.getValue("to"));
        } else if ("defaultContent".equals(name)) {
            for (String id : attributes.getValue("locales").trim().split("\\s+")) { // 상위 자료를 그대로 쓰는 기본 로케일도 조회 가능하게 등록한다.
                add("locale", id, id);
            }
        } else if ("languageAlias".equals(name) || "scriptAlias".equals(name) || "territoryAlias".equals(name)
                || "variantAlias".equals(name) || "subdivisionAlias".equals(name)) {
            add(name, attributes.getValue("type"), attributes.getValue("replacement"));
        } else if ("key".equals(name)) {
            key = attributes.getValue("name");
            aliases("extensionKey", attributes, null, key);
        } else if ("type".equals(name) && key != null) {
            aliases("extensionType", attributes, key + ":", attributes.getValue("name"));
            if ("tz".equals(key) && attributes.getValue("alias") != null) {
                String[] ids = attributes.getValue("alias").split("\\s+");
                String preferred = attributes.getValue("iana");
                if ("utc".equals(attributes.getValue("name")) || "gmt".equals(attributes.getValue("name"))) {
                    preferred = "UTC";
                } else if (preferred == null) {
                    preferred = ids[0];
                }
                for (String id : ids) { // 모든 별칭을 같은 IANA 시간대 기본 이름에 연결한다.
                    add("dateZoneAlias", id, preferred);
                }
            }
        } else if ("calendarPreference".equals(name)) {
            addAll("calendars", attributes.getValue("territories"), attributes.getValue("ordering"));
        } else if ("dayPeriodRuleSet".equals(name)) {
            dayPeriodFormatting = attributes.getValue("type") == null;
        } else if (dayPeriodFormatting && "dayPeriodRules".equals(name)) {
            dayPeriodLocales = attributes.getValue("locales");
        } else if (dayPeriodLocales != null && "dayPeriodRule".equals(name)) {
            String exact = attributes.getValue("at");
            String from = attributes.getValue("from");
            String before = attributes.getValue("before");
            if (exact != null || from != null && before != null) {
                for (String tag : dayPeriodLocales.split("\\s+")) { // 같은 하루 시간대 규칙을 공유하는 로케일마다 조회 행을 기록한다.
                    add("dateDayPeriodRule", tag + ":" + attributes.getValue("type"), exact == null ? from + "/" + before : exact);
                }
            }
        } else if ("hours".equals(name)) {
            Set<String> values = new LinkedHashSet<String>();
            values.add(hourCycle(attributes.getValue("preferred")));
            for (String hour : attributes.getValue("allowed").split("\\s+")) { // 우선 주기를 맨 앞에 두고 시간 주기를 중복 없이 모은다.
                values.add(hourCycle(hour));
            }
            addAll("hours", attributes.getValue("regions"), join(values));
        } else if (("firstDay".equals(name) || "weekendStart".equals(name) || "weekendEnd".equals(name))
                && attributes.getValue("alt") == null) {
            addAll(name, attributes.getValue("territories"), attributes.getValue("day"));
        } else if ("parentLocales".equals(name)) {
            String component = attributes.getValue("component");
            parents = component == null ? "parent" : "collations".equals(component) ? "collationParent" : null;
        } else if ("parentLocale".equals(name) && parents != null) {
            addAll(parents, attributes.getValue("locales"), attributes.getValue("parent"));
        } else if (locale != null && "defaultNumberingSystem".equals(name) && attributes.getValue("alt") == null) {
            numbering = new StringBuilder();
        } else if (locale != null && "collation".equals(name) && attributes.getValue("alt") == null) {
            String type = attributes.getValue("type");
            if (!"standard".equals(type) && !type.startsWith("search") && !type.startsWith("private")) {
                collations.add(type);
            }
        } else if (locale != null && "listPattern".equals(name)) {
            String type = attributes.getValue("type");
            listStyle = type == null ? "standard" : type;
        } else if (listStyle != null && "listPatternPart".equals(name) && attributes.getValue("alt") == null) {
            listPart = attributes.getValue("type");
            pattern = new StringBuilder();
        } else if (listStyle != null && "alias".equals(name) && "locale".equals(attributes.getValue("source"))) {
            String path = attributes.getValue("path");
            int quote = path.indexOf('\'');
            String alias = quote < 0 ? "standard" : path.substring(quote + 1, path.indexOf('\'', quote + 1));
            add("listAlias", locale + ":" + listStyle, alias);
        } else if ("plurals".equals(name)) {
            pluralTable = "ordinal".equals(attributes.getValue("type")) ? "pluralOrdinal" : "pluralCardinal";
        } else if ("pluralRules".equals(name) || "pluralRanges".equals(name)) {
            pluralLocales = attributes.getValue("locales");
        } else if ("pluralRule".equals(name)) {
            pluralCategory = attributes.getValue("count");
            pluralCondition = new StringBuilder();
        } else if ("pluralRange".equals(name)) {
            String subkey = ":" + attributes.getValue("start") + ":" + attributes.getValue("end");
            addPlural("pluralRange", subkey, attributes.getValue("result"));
        } else if (locale != null && "decimalFormats".equals(name)) {
            latinDecimal = "latn".equals(attributes.getValue("numberSystem"));
            numericPatternSystem = attributes.getValue("numberSystem");
            numericPatternTable = "numberDecimalPattern";
        } else if (locale != null && "percentFormats".equals(name)) {
            numericPatternSystem = attributes.getValue("numberSystem");
            numericPatternTable = "numberPercentPattern";
        } else if (numericPatternSystem != null && "decimalFormatLength".equals(name)) {
            compactLength = attributes.getValue("type");
        } else if (compactLength != null && "pattern".equals(name) && attributes.getValue("count") != null
                && attributes.getValue("alt") == null && attributes.getValue("type") != null) {
            compactMagnitude = attributes.getValue("type");
            compactCategory = attributes.getValue("count");
            if (compactMagnitude.matches("10+")) {
                compactPattern = new StringBuilder();
            }
        } else if ("info".equals(name) && attributes.getValue("iso4217") != null) {
            add("numberCurrencyDigits", attributes.getValue("iso4217"), attributes.getValue("digits"));
        } else if (locale != null && "currencyFormats".equals(name)) {
            currencySystem = attributes.getValue("numberSystem");
        } else if (currencySystem != null && "currencyFormatLength".equals(name)) {
            currencyLength = attributes.getValue("type");
        } else if (currencySystem != null && "currencyFormat".equals(name)) {
            currencyFormat = attributes.getValue("type");
        } else if (currencyFormat != null && currencyLength == null && "pattern".equals(name)
                && (attributes.getValue("alt") == null || "alphaNextToNumber".equals(attributes.getValue("alt")))) {
            String variant = attributes.getValue("alt") == null ? "" : ":alpha";
            localized("numberCurrencyPattern", locale + ":" + currencySystem + ":" + currencyFormat + variant);
        } else if (currencySystem != null && "unitPattern".equals(name) && attributes.getValue("count") != null
                && attributes.getValue("alt") == null) {
            localized("numberCurrencyUnit", locale + ":" + currencySystem + ":" + attributes.getValue("count"));
        } else if (locale != null && "currency".equals(name)) {
            currency = attributes.getValue("type");
        } else if (currency != null && "symbol".equals(name)
                && (attributes.getValue("alt") == null || "narrow".equals(attributes.getValue("alt")))) {
            localized("numberCurrencySymbol", locale + ":" + currency + (attributes.getValue("alt") == null ? "" : ":narrow"));
        } else if (currency != null && "displayName".equals(name) && attributes.getValue("alt") == null) {
            String category = attributes.getValue("count");
            localized("numberCurrencyName", locale + ":" + currency + ":" + (category == null ? "default" : category));
        } else if (locale != null && "unitLength".equals(name)) {
            unitLength = attributes.getValue("type");
        } else if (unitLength != null && "unit".equals(name)) {
            String type = attributes.getValue("type");
            String shortName = type.substring(type.indexOf('-') + 1);
            unit = shortName.matches("(?:" + SANCTIONED_UNITS + ")(?:-per-(?:" + SANCTIONED_UNITS + "))?") ? shortName : null;
        } else if (unitLength != null && "compoundUnit".equals(name)) {
            perUnit = "per".equals(attributes.getValue("type"));
        } else if (unit != null && "unitPattern".equals(name) && attributes.getValue("alt") == null
                && attributes.getValue("case") == null && attributes.getValue("gender") == null && attributes.getValue("count") != null) {
            localized("numberUnitPattern", locale + ":" + unitLength + ":" + unit + ":" + attributes.getValue("count"));
        } else if (unit != null && "perUnitPattern".equals(name) && attributes.getValue("alt") == null) {
            localized("numberUnitPer", locale + ":" + unitLength + ":" + unit);
        } else if (perUnit && "compoundUnitPattern".equals(name) && attributes.getValue("alt") == null) {
            localized("numberCompoundPer", locale + ":" + unitLength);
        } else if (locale != null && "miscPatterns".equals(name)) {
            miscellaneousSystem = attributes.getValue("numberSystem");
        } else if (miscellaneousSystem != null && "pattern".equals(name) && "range".equals(attributes.getValue("type"))) {
            localized("numberRangePattern", locale + ":" + miscellaneousSystem);
        } else if (locale != null && "localeDisplayNames".equals(name)) {
            localizedNames = true;
        } else if (localizedNames && name.matches("language|script|territory|variant") && attributes.getValue("menu") == null
                && isDisplayWidth(attributes.getValue("alt"))) {
            localized("displayName", locale + ":" + name + ":" + attributes.getValue("type") + displayWidth(attributes.getValue("alt")));
        } else if (localizedNames && "type".equals(name) && "calendar".equals(attributes.getValue("key"))
                && attributes.getValue("scope") == null && isDisplayWidth(attributes.getValue("alt"))) {
            localized("displayName", locale + ":calendar:" + attributes.getValue("type") + displayWidth(attributes.getValue("alt")));
        } else if (localizedNames && ("localePattern".equals(name) || "localeSeparator".equals(name))
                && attributes.getValue("alt") == null) {
            localized("displayPattern", locale + ":" + name);
        } else if (dateField != null && "displayName".equals(name) && attributes.getValue("alt") == null) {
            localized("displayName", locale + ":field:" + dateField);
        } else if ("numberingSystem".equals(name) && "numeric".equals(attributes.getValue("type"))) {
            String digits = attributes.getValue("digits");
            if (digits.codePointCount(0, digits.length()) == 10) {
                add("digits", attributes.getValue("id"), digits);
            }
        } else if (locale != null && "field".equals(name)) {
            String field = attributes.getValue("type");
            if (field.matches("(era|year|quarter|month|week|weekday|day|dayperiod|hour|minute|second|zone)(-short|-narrow)?")) {
                dateField = field;
            }
            if (field.matches("(year|quarter|month|week|day|hour|minute|second)(-short|-narrow)?")) {
                relativeField = field;
            }
        } else if (relativeField != null && "relativeTime".equals(name)) {
            relativeDirection = attributes.getValue("type");
        } else if (relativeField != null && "relative".equals(name) && attributes.getValue("alt") == null) {
            localized("relativeName", locale + ":" + relativeField + ":" + attributes.getValue("type"));
        } else if (relativeDirection != null && "relativeTimePattern".equals(name) && attributes.getValue("alt") == null) {
            localized("relativePattern", locale + ":" + relativeField + ":" + relativeDirection + ":" + attributes.getValue("count"));
        } else if (locale != null && "symbols".equals(name)) {
            symbols = attributes.getValue("numberSystem");
        } else if (symbols != null && isNumberSymbol(name) && attributes.getValue("alt") == null) {
            localized("numberSymbol", locale + ":" + symbols + ":" + name);
        } else if (locale != null && "minimumGroupingDigits".equals(name)) {
            localized("numberGrouping", locale);
        } else if (latinDecimal && compactLength == null && "pattern".equals(name)
                && attributes.getValue("alt") == null
                && (attributes.getValue("type") == null || "standard".equals(attributes.getValue("type")))) {
            localized("numberPattern", locale);
        } else if (numericPatternSystem != null && compactLength == null && "pattern".equals(name)
                && attributes.getValue("alt") == null
                && (attributes.getValue("type") == null || "standard".equals(attributes.getValue("type")))) {
            localized(numericPatternTable, locale + ":" + numericPatternSystem);
        }
    }

    /** Finishes pending element data. / 읽고 있던 요소의 자료를 마무리한다. */
    public void endElement(String uri, String localName, String name) throws SAXException {
        date.end();
        if ("key".equals(name)) {
            key = null;
        } else if ("parentLocales".equals(name)) {
            parents = null;
        } else if ("dayPeriodRuleSet".equals(name)) {
            dayPeriodFormatting = false;
        } else if ("dayPeriodRules".equals(name)) {
            dayPeriodLocales = null;
        } else if ("defaultNumberingSystem".equals(name) && numbering != null) {
            String value = numbering.toString().trim();
            if (!"↑↑↑".equals(value)) {
                add("numbering", locale, value);
            }
            numbering = null;
        } else if ("listPatternPart".equals(name) && pattern != null) {
            String value = pattern.toString();
            if (!"↑↑↑".equals(value)) {
                add("listPattern", locale + ":" + listStyle + ":" + listPart, value);
            }
            pattern = null;
        } else if ("listPattern".equals(name)) {
            listStyle = null;
        } else if ("pluralRule".equals(name)) {
            String value = pluralCondition.toString().split("@", 2)[0].trim().replaceAll("\\s+", " ");
            addPlural(pluralTable, ":" + pluralCategory, value.length() == 0 ? "always" : value);
            pluralCondition = null;
        } else if ("pattern".equals(name) && compactPattern != null) {
            String value = compactPattern.toString();
            java.util.regex.Matcher zeros = java.util.regex.Pattern.compile("0+").matcher(value);
            if (!"↑↑↑".equals(value) && !"∅∅∅".equals(value)) {
                int magnitude = compactMagnitude.length() - 1;
                add("numberCompactPattern", locale + ":" + numericPatternSystem + ":" + compactLength + ":" + magnitude + ":" + compactCategory, value);
                if (latinDecimal && "other".equals(compactCategory) && ("0".equals(value) || zeros.find())) {
                    int exponent = "0".equals(value) ? 0 : magnitude + 1 - zeros.group().length();
                    add("compactExponent", locale + ":" + compactLength + ":" + magnitude, Integer.toString(exponent));
                }
            }
            compactPattern = null;
        } else if ("decimalFormatLength".equals(name)) {
            compactLength = null;
        } else if ("decimalFormats".equals(name)) {
            latinDecimal = false;
            numericPatternSystem = null;
        } else if ("percentFormats".equals(name)) {
            numericPatternSystem = null;
        } else if ("currencyFormats".equals(name)) {
            currencySystem = null;
        } else if ("currencyFormatLength".equals(name)) {
            currencyLength = null;
        } else if ("currencyFormat".equals(name)) {
            currencyFormat = null;
        } else if ("currency".equals(name)) {
            currency = null;
        } else if ("unitLength".equals(name)) {
            unitLength = null;
        } else if ("unit".equals(name)) {
            unit = null;
        } else if ("compoundUnit".equals(name)) {
            perUnit = false;
        } else if ("miscPatterns".equals(name)) {
            miscellaneousSystem = null;
        } else if ("localeDisplayNames".equals(name)) {
            localizedNames = false;
        } else if ("field".equals(name)) {
            relativeField = null;
            dateField = null;
        } else if ("relativeTime".equals(name)) {
            relativeDirection = null;
        } else if ("symbols".equals(name)) {
            symbols = null;
        } else if (localizedText != null && ("relative".equals(name) || "relativeTimePattern".equals(name)
                || isNumberSymbol(name) || "minimumGroupingDigits".equals(name) || "pattern".equals(name) || "symbol".equals(name)
                || "displayName".equals(name) || "unitPattern".equals(name) || "perUnitPattern".equals(name) || "compoundUnitPattern".equals(name)
                || localizedNames && name.matches("language|script|territory|variant|type|localePattern|localeSeparator"))) {
            String data = localizedText.toString();
            if (!"↑↑↑".equals(data) && !"∅∅∅".equals(data)) {
                add(dataTable, dataKey, data);
            }
            localizedText = null;
        }
    }

    /** Identifies the number symbols used by decimal and percentage formatting. / 십진 및 백분율 서식의 숫자 기호를 식별한다. */
    private static boolean isNumberSymbol(String name) {
        return "decimal".equals(name) || "group".equals(name) || "minusSign".equals(name) || "plusSign".equals(name)
                || "nan".equals(name) || "infinity".equals(name) || "percentSign".equals(name) || "exponential".equals(name)
                || "approximatelySign".equals(name);
    }

    /** Checks whether a localized name supplies a display width. / 지역 이름이 표시 너비에 해당하는지 확인한다. */
    private static boolean isDisplayWidth(String alt) {
        return alt == null || "short".equals(alt) || "narrow".equals(alt);
    }

    /** Returns the optional short or narrow suffix for a name row. / 이름 행의 선택 짧은 또는 좁은 너비 접미사를 반환한다. */
    private static String displayWidth(String alt) {
        return alt == null ? "" : ":" + alt;
    }

    /** Collects split SAX text events for the selected LDML value. / 선택한 LDML 값의 분할 SAX 텍스트 이벤트를 모은다. */
    public void characters(char[] value, int start, int length) {
        date.characters(value, start, length);
        if (numbering != null) {
            numbering.append(value, start, length);
        }
        if (pattern != null) {
            pattern.append(value, start, length);
        }
        if (pluralCondition != null) {
            pluralCondition.append(value, start, length);
        }
        if (compactPattern != null) {
            compactPattern.append(value, start, length);
        }
        if (localizedText != null) {
            localizedText.append(value, start, length);
        }
    }

    /** Reads the script metadata or IANA territory table, grouping the latter by territory. / 문자 체계 자료 또는 IANA 지역 표를 읽고 시간대는 지역별로 모은다. */
    private void readLines(InputStream input, boolean zones) throws IOException, SAXException {
        Map<String, Set<String>> byRegion = new TreeMap<String, Set<String>>();
        BufferedReader reader = new BufferedReader(new InputStreamReader(input, "UTF-8"));
        try {
            String line;
            while ((line = reader.readLine()) != null) { // 빈 줄과 주석을 건너뛰고 자료 행의 필드를 읽는다.
                line = line.trim();
                if (line.length() == 0 || line.startsWith("#")) {
                    continue;
                }
                String[] fields = line.split(zones ? "\\t+" : "\\s*;\\s*");
                if (fields.length < (zones ? 3 : 7)) {
                    throw new IOException("Malformed " + (zones ? "IANA zone.tab" : "CLDR script metadata") + " row");
                }
                if (zones) {
                    Set<String> values = byRegion.get(fields[0]);
                    if (values == null) {
                        values = new LinkedHashSet<String>();
                        byRegion.put(fields[0], values);
                    }
                    values.add(fields[2]);
                } else if ("YES".equals(fields[6]) || "NO".equals(fields[6])) {
                    add("direction", fields[0], "YES".equals(fields[6]) ? "rtl" : "ltr");
                }
            }
        } finally {
            reader.close();
        }
        for (Map.Entry<String, Set<String>> region : byRegion.entrySet()) { // 지역마다 중복 없는 시간대 이름 목록을 저장한다.
            add("zones", region.getKey(), join(region.getValue()));
        }
    }

    /** Converts a CLDR hour pattern letter to a Unicode locale type. / CLDR 시각 패턴 문자를 유니코드 로케일 타입으로 변환한다. */
    private static String hourCycle(String pattern) throws SAXException {
        switch (pattern.charAt(0)) {
        case 'K': return "h11";
        case 'h': return "h12";
        case 'H': return "h23";
        case 'k': return "h24";
        default: throw new SAXException("Invalid CLDR hour pattern: " + pattern);
        }
    }

    /** Stores the same value under every listed key. / 나열한 모든 키에 같은 값을 저장한다. */
    private void addAll(String table, String keys, String value) throws SAXException {
        for (String item : keys.trim().split("\\s+")) { // 속성에서 공백으로 분리한 지역 또는 로케일별 행을 만든다.
            add(table, item, value);
        }
    }

    /** Writes one plural selection or range rule for all locales sharing it. / 해당 규칙을 공유하는 각 로케일에 복수형 선택 또는 구간 규칙을 쓴다. */
    private void addPlural(String table, String suffix, String value) throws SAXException {
        for (String id : pluralLocales.trim().split("\\s+")) { // 같은 규칙을 공유해도 각각의 로케일 접두어로 조회할 수 있게 한다.
            add(table, id + suffix, value);
        }
    }

    /** Starts collecting one localized string. / 지역화 문자열 하나의 수집을 시작한다. */
    private void localized(String table, String key) {
        dataTable = table;
        dataKey = key;
        localizedText = new StringBuilder();
    }

    /** Serializes a nonempty ordered set with spaces between values. / 비어 있지 않은 순서 집합을 공백 구분 문자열로 바꾼다. */
    private static String join(Set<String> values) {
        StringBuilder result = new StringBuilder();
        for (String item : values) { // 순서를 유지하면서 값과 구분자를 추가한다.
            if (result.length() > 0) {
                result.append(' ');
            }
            result.append(item);
        }
        return result.toString();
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
            if (("ca:".equals(prefix) || "co:".equals(prefix)) && lower.matches("[a-z0-9]+(?:-[a-z0-9]+)*")) {
                // LDML 내부 달력과 정렬 식별자는 공개 부분 태그보다 길 수 있다.
                add("ldmlType", prefix + lower, preferred == null ? name : preferred);
            }
            if (prefix == null ? lower.matches("[a-z0-9]{2}") : lower.matches("[a-z0-9]{3,8}(?:-[a-z0-9]{3,8})*")) {
                add(table, prefix == null ? lower : prefix + lower, preferred == null ? name : preferred);
            }
        }
    }

    /** Adds a normalized row and rejects conflicting data. / 정규화한 행을 추가하고 충돌 자료를 거부한다. */
    void add(String table, String name, String replacement) throws SAXException {
        boolean list = table.equals("listPattern");
        boolean plural = table.equals("pluralCardinal") || table.equals("pluralOrdinal");
        boolean localized = table.startsWith("relative") || table.startsWith("number") || table.startsWith("display")
                || table.startsWith("date") || table.equals("digits");
        if (name == null || replacement == null || !name.matches(table.equals("dateZoneAlias") ? "[A-Za-z0-9_+/-]+" : "[A-Za-z0-9_:-]+")
                || !(list ? replacement.matches("[^\\t\\r\\n]*\\{0\\}[^\\t\\r\\n]*\\{1\\}[^\\t\\r\\n]*")
                    : plural ? replacement.matches("[A-Za-z0-9 ,.=%!]+")
                    : localized ? replacement.matches("[^\\t\\r\\n]+")
                    : table.equals("zones") ? replacement.matches("[A-Za-z0-9_ /+-]+") : replacement.matches("[A-Za-z0-9_ -]+"))) {
            throw new SAXException("Invalid CLDR row: " + table + " " + name + " " + replacement);
        }
        int skeleton = name.indexOf(':', name.indexOf(':') + 1) + 1;
        String normalized = "dateSkeleton".equals(table) || "dateInterval".equals(table)
                ? name.substring(0, skeleton).replace('_', '-').toLowerCase(Locale.US) + name.substring(skeleton)
                : (table.equals("dateZoneAlias") ? name : name.replace('_', '-')).toLowerCase(Locale.US);
        String row = table + "\t" + normalized;
        String target = list || localized || table.equals("zones") ? replacement : replacement.replace('_', '-');
        String previous = rows.put(row, target);
        if (previous != null && !previous.equals(target)) {
            throw new SAXException("Conflicting CLDR row: " + row);
        }
    }

    /** Checks that the input contained every required table before producing a stable UTF-8 file. / 고정 UTF-8 파일을 쓰기 전에 필수 표가 모두 들어 있는지 확인한다. */
    private void save(File output) throws IOException {
        String[] tables = {"languageAlias", "scriptAlias", "territoryAlias", "variantAlias", "subdivisionAlias", "likelySubtag",
            "extensionType", "calendars", "hours", "firstDay", "weekendStart", "weekendEnd", "numbering", "collations", "direction",
            "listPattern", "listAlias", "locale", "pluralCardinal", "pluralOrdinal", "pluralRange", "relativeName",
            "relativePattern", "numberSymbol", "numberGrouping", "numberPattern", "numberDecimalPattern", "numberPercentPattern", "digits",
            "numberCompactPattern", "numberCurrencyDigits", "numberCurrencySymbol", "numberCurrencyName", "numberCurrencyPattern",
            "numberCurrencyUnit", "numberUnitPattern", "numberUnitPer", "numberCompoundPer", "numberRangePattern", "displayName", "displayPattern",
            "dateStylePattern", "dateSkeleton", "dateSymbol", "dateZonePattern", "dateZoneAlias", "dateEraStart", "dateInterval",
            "dateDurationPattern", "dateDayPeriodRule"};
        for (String table : tables) { // 누락된 필수 자료에서 불완전한 출력 파일을 만들지 않는다.
            if (rows.subMap(table + "\t", table + "\n").isEmpty()) {
                throw new IOException("Missing CLDR table: " + table);
            }
        }
        File display = new File(output.getAbsoluteFile().getParentFile(), "display-names.tsv");
        File dates = new File(output.getAbsoluteFile().getParentFile(), "date-formats.tsv");
        if (output.getCanonicalFile().equals(display.getCanonicalFile()) || output.getCanonicalFile().equals(dates.getCanonicalFile())) {
            throw new IOException("The primary output file cannot be display-names.tsv or date-formats.tsv");
        }
        save(output, "");
        save(display, "display");
        save(dates, "date");
    }

    /** Writes one resource, selecting only its own table groups. / 해당 표 그룹만 선별해 자료 파일 하나를 쓴다. */
    private void save(File output, String group) throws IOException {
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(output), "UTF-8"));
        try {
            writer.write("# CLDR 48 locale data. See META-INF/LICENSE-cldr.txt. Zones when present derive from IANA zone.tab.\n");
            for (Map.Entry<String, String> row : rows.entrySet()) { // 항상 같은 순서와 줄바꿈으로 출력한다.
                String key = row.getKey();
                if (group.length() == 0 ? key.startsWith("display") || key.startsWith("date") : !key.startsWith(group)) {
                    continue;
                }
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
