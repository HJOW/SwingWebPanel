package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;

/** Resolves TrueType glyph addresses, advances and character IDs from validated sfnt tables. / 검증한 sfnt 표에서 TrueType 글리프 주소·전진값·문자 ID를 해석한다. */
final class PdfTrueTypeFont {
    /** Maximum decoded TrueType program bytes accepted per embedded font. / 내장 글꼴 하나에 허용하는 최대 디코딩 TrueType 프로그램 바이트. */
    private static final int MAX_BYTES = 8 * 1024 * 1024;
    /** Raw glyf table containing all glyph bodies. / 모든 글리프 본문을 가진 원시 glyf 표. */
    private final PdfSfnt.Table outlines;
    /** Glyph offsets in the glyf table, including the final sentinel. / 최종 경계 값을 포함한 glyf 표의 글리프 오프셋. */
    private final int[] offsets;
    /** Horizontal metrics with shared final advance for trailing glyphs. / 마지막 전진값을 뒤쪽 글리프가 공유하는 가로 메트릭. */
    private final PdfSfnt.Table metrics;
    /** Number of full advance/sidebearing records. / 완전한 전진값·사이드베어링 레코드 수. */
    private final int metricCount;
    /** Character code to glyph index mappings. / 문자 코드에서 글리프 색인으로의 매핑. */
    private final PdfTrueTypeCmap cmap;
    /** Optional glyph-name mapping for codes absent from cmap. / cmap에 없는 코드를 위한 선택 글리프 이름 매핑. */
    private final PdfTrueTypeNames names;
    /** Number of design units in one em. / 1em의 설계 단위 수. */
    final int unitsPerEm;

    /** Reads a TrueType FontFile2 stream. / TrueType FontFile2 스트림을 읽는다.
     * @param file owning PDF / 원본 PDF
     * @param reference indirect embedded font stream reference / 간접 내장 글꼴 스트림 참조
     * @param content shared page memory allowance / 공유 쪽 메모리 한도
     * @param offset caller source position / 호출자 원본 위치
     * @return parsed TrueType font / 해석한 TrueType 글꼴
     * @throws IOException on missing tables or invalid data / 표 누락 또는 자료 오류 시
     */
    static PdfTrueTypeFont read(PdfFile file, PdfObject reference, PdfContent content, long offset) throws IOException {
        PdfFile.Indirect stream = reference != null && reference.type == PdfObject.Type.REFERENCE ? file.object(reference.reference()) : null;
        if (stream == null || stream.streamOffset < 0) {
            throw PdfLexer.error("Expected PDF TrueType FontFile2 stream", offset);
        }
        byte[] bytes = file.decodedStream(stream, MAX_BYTES);
        if (content != null) {
            content.chargeFontBytes(bytes.length, offset);
        }
        return new PdfTrueTypeFont(new PdfSfnt(bytes, stream.streamOffset));
    }

    /** Loads TrueType outline location, metric and mapping tables from an sfnt face. / sfnt 글꼴에서 TrueType 외곽선 위치·메트릭·매핑 표를 읽는다.
     * @param font validated table directory / 검증한 표 디렉터리
     * @throws PdfException if mandatory tables or their fields are invalid / 필수 표 또는 필드가 잘못됐을 때
     */
    PdfTrueTypeFont(PdfSfnt font) throws PdfException {
        PdfSfnt.Table head = font.required("head");
        head.check(0, 54);
        unitsPerEm = head.u16(18);
        int storage = head.s16(50);
        if (head.u32(12) != 0x5F0F3CF5L || unitsPerEm < 16 || unitsPerEm > 16384 || storage < 0 || storage > 1) {
            throw PdfLexer.error("Invalid PDF TrueType head table", head.offset);
        }
        PdfSfnt.Table maxp = font.required("maxp");
        int count = maxp.u16(4);
        if (count == 0) {
            throw PdfLexer.error("PDF TrueType font has no glyphs", maxp.offset);
        }
        outlines = font.required("glyf");
        PdfSfnt.Table loca = font.required("loca");
        int width = storage == 0 ? 2 : 4;
        offsets = new int[count + 1];
        loca.check(0, offsets.length * width);
        int previous = 0;
        // 글리프 위치가 순서대로 증가하며 glyf 경계 밖을 넘지 않아야 한다.
        for (int i = 0; i < offsets.length; i++) {
            int entry = i * width;
            long value = storage == 0 ? 2L * loca.u16(entry) : loca.u32(entry);
            int address = outlines.index(value, 0);
            if (address < previous) {
                throw PdfLexer.error("Reversed PDF TrueType loca entry", loca.offset + entry);
            }
            offsets[i] = address;
            previous = address;
        }
        PdfSfnt.Table hhea = font.required("hhea");
        metricCount = hhea.u16(34);
        metrics = font.required("hmtx");
        if (metricCount == 0 || metricCount > count) {
            throw PdfLexer.error("Invalid PDF TrueType hhea metric count", hhea.offset + 34);
        }
        metrics.check(0, 4 * metricCount + 2 * (count - metricCount));
        cmap = new PdfTrueTypeCmap(font.table("cmap"));
        names = new PdfTrueTypeNames(font.table("post"), count);
    }

    /** Selects an index for a simple TrueType glyph. / 단순 TrueType 글리프의 색인을 선택한다.
     * @param code original unsigned PDF character code / 원래 부호 없는 PDF 문자 코드
     * @param name glyph name after the PDF Encoding / PDF Encoding 이후의 글리프 이름
     * @param direct whether to use the symbol byte mapping first / 기호 바이트 매핑을 먼저 사용할지 여부
     * @return usable glyph ID, where zero selects .notdef / 사용 가능한 글리프 ID, 0이면 .notdef 선택
     * @throws IOException on malformed mapping data or missing name tables / 잘못된 매핑 자료 또는 이름 표 누락 시
     */
    int glyphId(int code, String name, boolean direct) throws IOException {
        int id = direct ? cmap.symbol(code) : 0;
        if (id == 0 || id >= offsets.length - 1) {
            String text = PdfGlyphNames.unicode(name, false);
            id = 0;
            if (text.length() > 0 && text.codePointCount(0, text.length()) == 1) {
                id = cmap.unicode(text.codePointAt(0));
            }
            if (id == 0 || id >= offsets.length - 1) {
                id = names.lookup(name);
            }
            // Unicode와 post 이름에 없는 글리프는 구형 Macintosh 하위 표에서 찾는다.
            if (id == 0 && name != null) {
                id = cmap.mac(PdfFontEncoding.macintoshCode(name));
            }
        }
        return id >= offsets.length - 1 ? 0 : id;
    }

    /** Gets a bounded glyph table region by its glyph ID. / 글리프 ID로 경계를 적용한 글리프 표 영역을 얻는다.
     * @param glyph glyph ID / 글리프 ID
     * @return glyph record, which may contain no bytes / 글리프 레코드, 바이트가 없을 수 있음
     * @throws PdfException when an invalid glyph ID is supplied / 잘못된 글리프 ID를 제공했을 때
     */
    PdfSfnt.Table glyph(int glyph) throws PdfException {
        if (!hasGlyph(glyph)) {
            throw PdfLexer.error("Invalid PDF TrueType glyph index", outlines.offset);
        }
        return outlines.slice(offsets[glyph], offsets[glyph + 1] - offsets[glyph]);
    }

    /** Tests whether a glyph ID has an entry in this face. / 글리프 ID가 이 글꼴에 항목을 가지는지 확인한다.
     * @param glyph candidate glyph ID / 후보 글리프 ID
     * @return whether the font has this glyph, possibly with an empty outline / 글꼴에 이 글리프가 있는지 여부, 외곽선이 비어 있을 수 있음
     */
    boolean hasGlyph(int glyph) {
        return glyph >= 0 && glyph < offsets.length - 1;
    }

    /** Gets normalized horizontal advance for an existing glyph. / 존재하는 글리프의 정규화 가로 전진 폭을 얻는다.
     * @param glyph validated glyph ID / 검증한 글리프 ID
     * @return advance in normalized text units / 정규 텍스트 단위의 전진 폭
     * @throws PdfException if advance data cannot be read / 전진 폭 자료를 읽지 못할 때
     */
    double advance(int glyph) throws PdfException {
        return metrics.u16(Math.min(glyph, metricCount - 1) * 4) / (double) unitsPerEm;
    }
}
