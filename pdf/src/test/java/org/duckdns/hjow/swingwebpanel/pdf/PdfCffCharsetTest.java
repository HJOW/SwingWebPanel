package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks the CFF standard names, keyed charset formats and built-in encodings. / CFF 표준 이름·키 charset 형식·내장 인코딩을 확인한다. */
public final class PdfCffCharsetTest {
    /** Creates CFF string and encoding tests. / CFF 문자열 및 인코딩 시험을 만든다. */
    public PdfCffCharsetTest() {
    }

    /** Compares predefined ISOAdobe, Expert and ExpertSubset values. / 사전 정의 ISOAdobe·Expert·ExpertSubset 값을 비교한다.
     * @throws IOException if the test font data cannot be built or read / 시험 글꼴 자료를 만들거나 읽을 수 없을 때
     */
    public void testPredefinedNamesCharsetsAndEncodings() throws IOException {
        PdfCffProgram defaultFont = new PdfCffProgram(PdfSfnt.Table.wrap(PdfCffProgramTest.fixture(false, false, false), 0), null);
        Check.equal(0, defaultFont.characters.named(".notdef"), "reserved GID zero");
        Check.equal(1, defaultFont.characters.named("space"), "ISOAdobe first encoded glyph");
        Check.equal("exclam", defaultFont.characters.encoding()[33], "StandardEncoding applies ISOAdobe SID");
        Check.isNull(defaultFont.characters.encoding()[65], "StandardEncoding leaves absent glyph unencoded");
        Check.equal("quoteright", PdfCffStandardData.standardName(39), "StandardEncoding apostrophe name");
        Check.equal("Semibold", PdfCffStandardData.name(390, defaultFont.strings), "last standard SID");
        PdfCffProgram expert = font(1, 1, null, null);
        Check.equal("exclamsmall", expert.characters.encoding()[33], "ExpertEncoding maps the Expert charset");
        Check.equal(2, expert.characters.named("exclamsmall"), "Expert glyph order");
        PdfCffProgram subset = font(2, 1, null, null);
        Check.equal(2, subset.characters.named("dollaroldstyle"), "ExpertSubset glyph order");
        Check.isNull(subset.characters.encoding()[33], "ExpertSubset leaves the missing small exclamation unencoded");
    }

    /** Checks all custom charset layouts, range encodings, and an extra code for a custom SID. / 사용자 charset 형식 전체·범위 인코딩·사용자 SID 추가 코드를 확인한다.
     * @throws IOException if the test font data cannot be built or read / 시험 글꼴 자료를 만들거나 읽을 수 없을 때
     */
    public void testCustomCharsetsAndEncodingSupplements() throws IOException {
        PdfCffProgram direct = font(0, 0, new byte[] { 0, 1, (byte) 135, 0, 34 },
                new byte[] { (byte) 128, 2, 65, 66, 1, 90, 1, (byte) 135 });
        Check.equal(1, direct.characters.named("customGlyph"), "first custom SID follows 391 standard strings");
        Check.equal("customGlyph", direct.characters.encoding()[65], "custom encoding uses first GID");
        Check.equal("A", direct.characters.encoding()[66], "custom encoding uses second GID");
        Check.equal("customGlyph", direct.characters.encoding()[90], "supplement finds GID by its SID");
        PdfCffProgram shortRange = font(0, 0, new byte[] { 1, 0, 34, 1 }, new byte[] { 1, 1, 70, 1 });
        Check.equal("A", shortRange.characters.encoding()[70], "range code maps first GID");
        Check.equal("B", shortRange.characters.encoding()[71], "range code maps next GID");
        PdfCffProgram longRange = font(0, 0, new byte[] { 2, 0, 34, 0, 1 }, new byte[] { 0, 2, 70, 71 });
        Check.equal(2, longRange.characters.named("B"), "charset format 2 expands unsigned word length");
        PdfCffProgram cid = new PdfCffProgram(PdfSfnt.Table.wrap(PdfCffProgramTest.fixture(true, true, false), 0), null);
        Check.equal(2, cid.characters.cid(600), "CID is separate from its glyph index");
        Check.equal(-1, cid.characters.cid(401), "CID may be absent from the embedded subset");
        Check.isNull(cid.characters.encoding(), "CID font gets its encoding from the PDF CMap");
    }

    /** Rejects invalid custom key counts and conflicting encoding assignments. / 잘못된 사용자 키 개수와 충돌한 인코딩 할당을 거부한다.
     * @throws IOException on an unexpected fixture error / 예상하지 않은 시험 자료 오류 시
     */
    public void testInvalidCharsetAndEncodingRecords() throws IOException {
        rejects(new byte[] { 1, 0, 34, 4 }, null, "charset range");
        rejects(new byte[] { 0, 0, 34, 0, 34 }, null, "Duplicate");
        rejects(new byte[] { 0, 1, (byte) 136, 0, 34 }, null, "INDEX item");
        rejects(null, new byte[] { 1, 1, (byte) 255, 1 }, "Encoding code range");
        rejects(null, new byte[] { 0, 2, 65, 65 }, "Conflicting");
        rejects(null, new byte[] { (byte) 128, 0, 1, 65, 0, 34 }, "supplement SID");
    }

    /** Builds a compact name-keyed font with configurable charset and encoding. / charset과 인코딩을 지정할 수 있는 압축 이름 키 글꼴을 만든다.
     * @param defaultCharset predefined charset when custom data is absent / 사용자 자료가 없을 때 사전 정의 charset
     * @param defaultEncoding predefined encoding when custom data is absent / 사용자 자료가 없을 때 사전 정의 인코딩
     * @param charset custom charset data, if any / 있으면 사용자 charset 자료
     * @param encoding custom encoding data, if any / 있으면 사용자 인코딩 자료
     * @return parsed CFF program / 해석한 CFF 프로그램
     * @throws IOException on fixture or decoder errors / 시험 자료 또는 디코더 오류 시
     */
    private static PdfCffProgram font(int defaultCharset, int defaultEncoding, byte[] charset, byte[] encoding) throws IOException {
        byte[] names = PdfCffProgramTest.index(PdfPageContentTest.ascii("Subset"));
        byte[] strings = PdfCffProgramTest.index(PdfPageContentTest.ascii("customGlyph"));
        byte[] globals = PdfCffProgramTest.index();
        byte[] glyphs = PdfCffProgramTest.index(new byte[] { 14 }, new byte[] { 14 }, new byte[] { 14 });
        int charAt = 4 + names.length + PdfCffProgramTest.index(dict(0, 0, 0)).length + strings.length + globals.length;
        int charsetAt = charset == null ? defaultCharset : charAt + glyphs.length;
        int encodingAt = encoding == null ? defaultEncoding : charAt + glyphs.length + (charset == null ? 0 : charset.length);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        output.write(new byte[] { 1, 0, 4, 1 });
        output.write(names);
        output.write(PdfCffProgramTest.index(dict(charAt, charsetAt, encodingAt)));
        output.write(strings);
        output.write(globals);
        output.write(glyphs);
        if (charset != null) {
            output.write(charset);
        }
        if (encoding != null) {
            output.write(encoding);
        }
        return new PdfCffProgram(PdfSfnt.Table.wrap(output.toByteArray(), 0), null);
    }

    /** Encodes three CFF1 top dictionary values at fixed widths. / 세 CFF1 상위 사전 값을 고정 너비로 부호화한다.
     * @param glyphs CharStrings INDEX address / CharStrings INDEX 주소
     * @param charset charset address or predefined value / charset 주소 또는 사전 정의 값
     * @param encoding encoding address or predefined value / 인코딩 주소 또는 사전 정의 값
     * @return Top DICT bytes / Top DICT 바이트
     * @throws IOException on fixture output errors / 시험 자료 출력 오류 시
     */
    private static byte[] dict(int glyphs, int charset, int encoding) throws IOException {
        ByteArrayOutputStream target = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(target);
        output.writeByte(29);
        output.writeInt(charset);
        output.writeByte(15);
        output.writeByte(29);
        output.writeInt(encoding);
        output.writeByte(16);
        output.writeByte(29);
        output.writeInt(glyphs);
        output.writeByte(17);
        return target.toByteArray();
    }

    /** Checks a malformed charset or encoding diagnostic. / 잘못된 charset 또는 인코딩 진단을 확인한다.
     * @param charset custom charset bytes or null / 사용자 charset 바이트 또는 null
     * @param encoding custom encoding bytes or null / 사용자 인코딩 바이트 또는 null
     * @param message expected diagnostic substring / 기대 진단 일부
     * @throws IOException on an unexpected fixture error / 예상하지 않은 시험 자료 오류 시
     */
    private static void rejects(byte[] charset, byte[] encoding, String message) throws IOException {
        try {
            font(0, 0, charset, encoding);
            Check.fail("accepted malformed PDF CFF font encoding");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), message, "CFF charset or encoding diagnostic");
        }
    }
}
