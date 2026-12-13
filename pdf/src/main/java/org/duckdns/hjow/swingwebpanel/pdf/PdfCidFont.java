package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Font;
import java.awt.Shape;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Resolves a Type 0 font's descendant, glyph IDs and writing metrics. / Type 0 글꼴의 하위 글꼴·글리프 ID·쓰기 메트릭을 해석한다. */
final class PdfCidFont {
    /** A CID-to-GID stream can store one unsigned word per CID. / CID→GID 스트림은 CID마다 부호 없는 워드 하나를 저장할 수 있다. */
    private static final int MAX_MAP_BYTES = 2 * 65536;
    /** Maximum retained decoded paths for this font instance. / 이 글꼴 인스턴스에서 보관하는 디코딩 경로 최대 개수. */
    private static final int MAX_GLYPHS = 256;
    /** Encoding for the ASCII names in CIDSystemInfo. / CIDSystemInfo의 ASCII 이름 인코딩. */
    private static final Charset ASCII = Charset.forName("US-ASCII");
    /** Encoding that supplies raw character codes and CIDs. / 원시 문자 코드와 CID를 제공하는 인코딩. */
    final PdfCMap encoding;
    /** Name of a matching Adobe Unicode collection, if present. / 대응하는 Adobe 유니코드 문자 모음이 있으면 그 이름. */
    private final String collection;
    /** PDF widths and vertical origin definitions for the descendant. / 하위 글꼴의 PDF 폭 및 세로 원점 정의. */
    private final PdfCidMetrics metrics;
    /** Embedded TrueType descendant when present. / 제공한 경우 내장 TrueType 하위 글꼴. */
    private final PdfTrueTypeFont trueType;
    /** Embedded CFF1 descendant when present. / 제공한 경우 내장 CFF1 하위 글꼴. */
    private final PdfCffProgram cff;
    /** Big-endian GID vector, or null for identity mapping. / 빅 엔디언 GID 벡터, 항등 매핑이면 null. */
    private final byte[] map;
    /** Font rendering allowance shared by the page. / 쪽에서 공유하는 글꼴 렌더링 한도. */
    private final PdfContent content;
    /** Replacement font when the descendant has no embedded outline data. / 하위 글꼴에 내장 외곽선 자료가 없을 때의 대체 글꼴. */
    private final Font substitute;
    /** Outlines cached by glyph ID in access order. / 글리프 ID별로 접근 순서로 저장한 외곽선. */
    private final Map<Integer, Shape> outlines = new LinkedHashMap<Integer, Shape>(16, .75f, true);
    /** Fallback outlines cached by their Unicode text in access order. / 유니코드 텍스트별로 접근 순서로 저장한 대체 외곽선. */
    private final Map<String, Shape> replacements = new LinkedHashMap<String, Shape>(16, .75f, true);

    /** Reads a Type 0 dictionary and its sole CIDFont descendant. / Type 0 사전과 유일한 CIDFont 하위 글꼴을 읽는다.
     * @param file source document / 원본 문서
     * @param outer Type 0 dictionary / Type 0 사전
     * @param content shared page font budget / 공유 쪽 글꼴 한도
     * @param offset text operator source position / 텍스트 연산자 원본 위치
     * @throws IOException when font data is malformed or its descendant is unsupported / 글꼴 자료가 잘못되었거나 하위 유형이 미지원일 때
     */
    PdfCidFont(PdfFile file, Map<String, PdfObject> outer, PdfContent content, long offset) throws IOException {
        this.content = content;
        encoding = PdfCMap.read(file, outer.get("Encoding"), content, offset);
        PdfObject children = file.resolve(outer.get("DescendantFonts"));
        if (children == null || children.type != PdfObject.Type.ARRAY) {
            throw PdfLexer.error("Expected PDF DescendantFonts array", offset);
        }
        List<PdfObject> fonts = children.items();
        if (fonts.size() != 1) {
            throw PdfLexer.error("PDF Type 0 requires exactly one descendant font", offset);
        }
        Map<String, PdfObject> descendant = PdfCatalog.dictionary(file.resolve(fonts.get(0)), "CIDFont descendant");
        PdfObject subtype = file.resolve(descendant.get("Subtype"));
        if (subtype == null || subtype.type != PdfObject.Type.NAME) {
            throw PdfLexer.error("Missing PDF CIDFont subtype", offset);
        }
        boolean type2 = "CIDFontType2".equals(subtype.name());
        if (!type2 && !"CIDFontType0".equals(subtype.name())) {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF descendant /" + subtype.name());
        }
        Map<String, PdfObject> system = PdfCatalog.dictionary(file.resolve(descendant.get("CIDSystemInfo")), "CIDSystemInfo");
        collection = collection(file.resolve(system.get("Registry")), file.resolve(system.get("Ordering")));
        Map<String, PdfObject> descriptor = PdfCatalog.dictionary(file.resolve(descendant.get("FontDescriptor")), "CIDFont descriptor");
        PdfObject program = descriptor.get("FontFile2");
        PdfObject base = file.resolve(descendant.get("BaseFont"));
        String name = base != null && base.type == PdfObject.Type.NAME ? PdfFont.withoutSubset(base.name()) : Font.SANS_SERIF;
        PdfObject compact = descriptor.get("FontFile3");
        // CIDFontType2의 FontFile2를 먼저 해석하고 다른 내장 원본은 FontFile3의 하위 유형으로 고른다.
        if (type2 && !PdfCatalog.missing(program)) {
            trueType = PdfTrueTypeFont.read(file, program, content, offset);
            cff = null;
        } else if (!PdfCatalog.missing(compact)) {
            PdfFontFile3 embedded = new PdfFontFile3(file, compact, subtype.name(), name, content, offset);
            trueType = embedded.trueType;
            cff = embedded.cff;
        } else {
            trueType = null;
            cff = null;
        }
        if (trueType == null && cff == null) {
            PdfObject flags = file.resolve(descriptor.get("Flags"));
            int style = flags != null && flags.type == PdfObject.Type.INTEGER ? (int) flags.integerValue() : 0;
            substitute = PdfFont.fallback(name, style);
        } else {
            substitute = null;
        }
        metrics = new PdfCidMetrics(file, descendant, content, offset);
        map = type2 ? readMap(file, descendant.get("CIDToGIDMap"), content, offset) : null;
    }

    /** Checks whether to use embedded outlines or Unicode font substitution. / 내장 외곽선 또는 유니코드 글꼴 대체 사용 여부를 확인한다.
     * @return whether this font supplies embedded outlines / 이 글꼴이 내장 외곽선을 제공하는지 여부
     */
    boolean hasOutlines() {
        return substitute == null;
    }

    /** Selects the matching bundled CID-to-Unicode map name. / 대응하는 동봉 CID→Unicode 매핑 이름을 선택한다.
     * @param registry collection registry string / 문자 모음 등록 기관 문자열
     * @param ordering ordering string / 정렬 문자열
     * @return bundled collection resource name or null / 동봉 문자 모음 리소스 이름 또는 null
     */
    private static String collection(PdfObject registry, PdfObject ordering) {
        if (registry == null || registry.type != PdfObject.Type.STRING || ordering == null || ordering.type != PdfObject.Type.STRING
                || !"Adobe".equals(new String(registry.stringBytes(), ASCII))) {
            return null;
        }
        String value = new String(ordering.stringBytes(), ASCII);
        return value.matches("CNS1|GB1|Japan1|Korea1|KR") ? "Adobe-" + value + "-UCS2" : null;
    }

    /** Gets Unicode from the CID collection or a known Unicode source encoding. / CID 문자 모음 또는 알려진 유니코드 원본 인코딩에서 유니코드를 얻는다.
     * @param code original code from a text-showing operator / 텍스트 표시 연산자의 원래 코드
     * @return Unicode meaning or null when unknown / 유니코드 의미, 알 수 없으면 null
     * @throws IOException if the Adobe collection data cannot be loaded / Adobe 문자 모음 자료를 읽을 수 없을 때
     */
    String unicode(PdfCMap.Code code) throws IOException {
        int cid = encoding.cid(code);
        if (cid >= 0 && collection != null) {
            String text = PdfToUnicode.named(collection).lookup(cid, 2);
            if (text != null) {
                return text;
            }
        }
        return cid < 0 ? null : encoding.sourceUnicode(code);
    }

    /** Reads the optional CID-to-GID mapping, retaining identity as an empty strategy. / 선택 CID→GID 매핑을 읽고 항등 매핑은 별도 자료 없이 보관한다.
     * @param file source PDF / 원본 PDF
     * @param reference mapping stream or identity name / 매핑 스트림 또는 항등 이름
     * @param content shared page font budget / 공유 쪽 글꼴 한도
     * @param offset text operator source position / 텍스트 연산자 원본 위치
     * @return two-byte GIDs or null for identity / 두 바이트 GID, 항등 매핑이면 null
     * @throws IOException on invalid or truncated mapping data / 매핑 자료가 잘못되거나 잘렸을 때
     */
    private static byte[] readMap(PdfFile file, PdfObject reference, PdfContent content, long offset) throws IOException {
        if (PdfCatalog.missing(reference)) {
            return null;
        }
        PdfObject value = file.resolve(reference);
        if (value != null && value.type == PdfObject.Type.NAME && "Identity".equals(value.name())) {
            return null;
        }
        PdfFile.Indirect stream = reference.type == PdfObject.Type.REFERENCE ? file.object(reference.reference()) : null;
        if (stream == null || stream.streamOffset < 0) {
            throw PdfLexer.error("Expected PDF CIDToGIDMap stream or Identity", offset);
        }
        byte[] bytes = file.decodedStream(stream, MAX_MAP_BYTES);
        if ((bytes.length & 1) != 0) {
            throw PdfLexer.error("Truncated PDF CIDToGIDMap word", stream.streamOffset);
        }
        content.chargeFontBytes(bytes.length, stream.streamOffset);
        return bytes;
    }

    /** Maps an input code to a glyph, using the CMap's substitution when a CID is absent. / CID가 없으면 CMap의 대체를 적용해 입력 코드를 글리프에 연결한다.
     * @param code extracted raw code and byte length / 읽은 원시 코드와 바이트 길이
     * @param unicode text for a missing outline if available / 내장 외곽선이 없으면 사용할 수 있는 텍스트
     * @return glyph outline and writing metrics / 글리프 외곽선과 쓰기 메트릭
     * @throws IOException on malformed outline data / 외곽선 자료가 잘못되었을 때
     */
    PdfFont.Glyph glyph(PdfCMap.Code code, String unicode) throws IOException {
        int cid = encoding.cid(code);
        if (substitute != null) {
            String text = unicode == null || unicode.length() == 0 ? "\uFFFD" : unicode;
            Shape outline = replacements.get(text);
            if (outline == null) {
                outline = PdfFont.logicalGlyph(substitute, text).outline;
                if (replacements.size() == MAX_GLYPHS) {
                    replacements.remove(replacements.keySet().iterator().next());
                }
                replacements.put(text, outline);
            }
            return metrics.glyph(outline, cid < 0 ? encoding.notdef(code) : cid, encoding.vertical);
        }
        int id = glyphId(cid);
        // 실제 글리프가 없는 CID는 CMap의 notdef CID를 거쳐 기본 0으로 내려간다.
        if (id < 0) {
            cid = encoding.notdef(code);
            id = glyphId(cid);
            if (id < 0) {
                cid = 0;
                id = 0;
            }
        }
        Integer key = Integer.valueOf(id);
        Shape outline = outlines.get(key);
        if (outline == null) {
            outline = cff == null ? PdfTrueTypeOutline.glyph(trueType, id, content).outline : PdfType2Outline.glyph(cff, id, content).outline;
            if (outlines.size() == MAX_GLYPHS) {
                outlines.remove(outlines.keySet().iterator().next());
            }
            outlines.put(key, outline);
        }
        return metrics.glyph(outline, cid, encoding.vertical);
    }

    /** Looks up a GID in the embedded descendant. / 내장 하위 글꼴에서 GID를 찾는다.
     * @param cid requested CID, or negative when unmapped / 요청 CID, 매핑되지 않았으면 음수
     * @return embedded glyph ID or -1 if no matching glyph exists / 내장 글리프 ID, 대응 글리프가 없으면 -1
     */
    private int glyphId(int cid) {
        if (cid < 0) {
            return -1;
        }
        if (cff != null) {
            return cff.characters.cid(cid);
        }
        int position = cid * 2;
        int id = map == null ? cid : position >= map.length ? 0 : (map[position] & 255) << 8 | map[position + 1] & 255;
        return trueType.hasGlyph(id) && (cid == 0 || id != 0) ? id : -1;
    }
}
