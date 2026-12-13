package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks Type 1 eexec data and decoded charstrings against independently assembled fonts. / 독립 구성한 글꼴로 Type 1 eexec 자료와 디코딩한 charstring을 확인한다. */
public final class PdfType1ProgramTest {
    /** Creates Type 1 font program tests. / Type 1 글꼴 프로그램 시험을 만든다. */
    public PdfType1ProgramTest() {
    }

    /** Verifies both forms of eexec and the separate charstring encryption mode. / 두 eexec 형식과 별도 charstring 암호 모드를 검증한다.
     * @throws IOException on fixture or parsing errors / 시험 자료 또는 해석 오류 시
     */
    public void testBinaryHexEexecAndLenIv() throws IOException {
        byte[] glyph = { (byte) 139, (byte) 248, (byte) 136, 13, 14 };
        byte[] subr = { (byte) 139, 22, 11 };
        // 이진 eexec와 공백이 섞인 16진 eexec가 같은 자료를 내는지 대조한다.
        for (int mode = 0; mode < 2; mode++) {
            Parts parts = font(glyph, subr, mode == 0 ? 4 : -1, mode != 0);
            PdfType1Program parsed = PdfType1Program.parse(parts.bytes, parts.clear, parts.encrypted, 0);
            Check.equal("A", parsed.encoding[65], "explicit built-in Type 1 encoding");
            Check.isTrue(parsed.encoding[66] == null, "unassigned Type 1 code");
            Check.isTrue(Arrays.equals(glyph, parsed.glyphs.get("A")), "eexec and CharStrings byte data");
            Check.isTrue(Arrays.equals(subr, parsed.subroutines[0]), "local Subrs body");
            Check.isTrue(parsed.matrix.getScaleX() == .001 && parsed.matrix.getScaleY() == .001, "Type 1 FontMatrix");
        }
    }

    /** Verifies FontFile stream lengths and recognizes truncated private dictionaries. / FontFile 스트림 길이와 잘린 비공개 사전을 검증한다.
     * @throws IOException on unexpected fixture or parsing errors / 예상 밖 시험 자료 또는 해석 오류 시
     */
    public void testFontFileSegmentsAndTruncatedGlyphData() throws IOException {
        byte[] glyph = { (byte) 139, (byte) 139, 13, 14 };
        Parts parts = font(glyph, null, 4, false);
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 10 10] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R >>");
        int font = fixture.streamObject(4, parts.entries() + " /Filter /FlateDecode", PdfFiltersTest.deflate(parts.bytes));
        int wrong = fixture.streamObject(5, "/Length1 " + parts.clear + " /Length2 " + (parts.encrypted + 1) + " /Length3 0", parts.bytes);
        PdfFile file = PdfFile.open(PdfPageContentTest.complete(fixture, root, pages, page, font, wrong));
        try {
            PdfObject original = new PdfObject(PdfObject.Type.REFERENCE, new PdfObject.Reference(4, 0));
            Check.isTrue(Arrays.equals(glyph, PdfType1Program.read(file, original, null, 0).glyphs.get("A")), "decoded FontFile bytes");
            PdfObject invalid = new PdfObject(PdfObject.Type.REFERENCE, new PdfObject.Reference(5, 0));
            try {
                PdfType1Program.read(file, invalid, null, 0);
                Check.fail("accepted a FontFile segment extending past its stream");
            } catch (PdfException e) {
                Check.contains(e.getMessage(), "segments", "FontFile segment diagnostic");
            }
        } finally {
            file.close();
        }
        byte[] privateData = PdfPageContentTest.ascii("/lenIV -1 def /CharStrings 1 dict begin /A 500 RD X");
        Parts broken = parts(clearHeader(), privateData, false);
        try {
            PdfType1Program.parse(broken.bytes, broken.clear, broken.encrypted, 0);
            Check.fail("accepted a truncated Type 1 charstring body");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), "charstring", "truncated Type 1 body diagnostic");
        }
    }

    /** Builds a Type 1 fixture with a standard charstring namespace and one glyph. / 표준 charstring 이름 범위와 글리프 하나를 가진 Type 1 시험 자료를 만든다.
     * @param glyph decoded test glyph data / 디코딩한 시험 글리프 자료
     * @param subr optional decoded subroutine data / 선택 디코딩 서브루틴 자료
     * @param lenIV prefix byte count or -1 for plain glyph bytes / 접두 바이트 수 또는 평문 글리프 바이트면 -1
     * @param hex whether to write eexec in the hexadecimal form / 16진수 형식으로 eexec를 기록할지 여부
     * @return complete font bytes with segment lengths / 구간 길이를 포함한 전체 글꼴 바이트
     * @throws IOException on fixture output errors / 시험 자료 출력 오류 시
     */
    static Parts font(byte[] glyph, byte[] subr, int lenIV, boolean hex) throws IOException {
        ByteArrayOutputStream privateData = new ByteArrayOutputStream();
        privateData.write(PdfPageContentTest.ascii("dup /Private 8 dict dup begin\n"
                + "/RD {string currentfile exch readstring pop} executeonly def\n"
                + "/ND {noaccess def} executeonly def /NP {noaccess put} executeonly def\n"
                + "/lenIV " + lenIV + " def\n"));
        if (subr != null) {
            byte[] body = charBytes(subr, lenIV);
            privateData.write(PdfPageContentTest.ascii("/Subrs 1 array\ndup 0 " + body.length + " RD "));
            privateData.write(body);
            privateData.write(PdfPageContentTest.ascii(" NP\nnoaccess def\n"));
        }
        privateData.write(PdfPageContentTest.ascii("2 index /CharStrings 1 dict dup begin\n"));
        byte[] body = charBytes(glyph, lenIV);
        privateData.write(PdfPageContentTest.ascii("/A " + body.length + " RD "));
        privateData.write(body);
        privateData.write(PdfPageContentTest.ascii(" ND\nend\nend\nreadonly put\nnoaccess put\n"
                + "dup /FontName get exch definefont pop\nmark currentfile closefile\n"));
        return parts(clearHeader(), privateData.toByteArray(), hex);
    }

    /** Supplies the unchanged clear header for the fixture font. / 시험 글꼴에 쓸 원형 평문 헤더를 준비한다.
     * @return ASCII clear header / ASCII 평문 헤더
     * @throws IOException if the fixture cannot be encoded / 시험 자료를 인코딩할 수 없을 때
     */
    private static byte[] clearHeader() throws IOException {
        return PdfPageContentTest.ascii("%!PS-AdobeFont-1.0: TestTypeOne 1.0\n"
                + "11 dict begin /FontName /TestTypeOne def /FontType 1 def /PaintType 0 def\n"
                + "/FontMatrix [.001 0 0 .001 0 0] readonly def /FontBBox [0 0 850 850] readonly def\n"
                + "/Encoding 256 array 0 1 255 {1 index exch /.notdef put} for dup 65 /A put readonly def\n"
                + "currentdict end currentfile eexec\n");
    }

    /** Encodes one Type 1 charstring body for use in a test fixture. / 시험 자료에 사용할 Type 1 charstring 본문 하나를 부호화한다.
     * @param plain decoded charstring bytes / 디코딩한 charstring 바이트
     * @param prefix random prefix length or -1 / 임의 접두 길이 또는 -1
     * @return encoded charstring / 부호화한 charstring
     */
    private static byte[] charBytes(byte[] plain, int prefix) {
        return prefix < 0 ? plain : encrypt(plain, prefix, 4330);
    }

    /** Assembles a clear and encrypted test stream with its PDF segment sizes. / PDF 구간 크기를 갖추어 평문과 암호 시험 스트림을 합친다.
     * @param clear ASCII font header / ASCII 글꼴 헤더
     * @param privateData plaintext internal dictionaries / 평문 내부 사전
     * @param hex whether to use hexadecimal eexec / 16진수 eexec 사용 여부
     * @return complete fixture / 완성한 시험 자료
     * @throws IOException on fixture output errors / 시험 자료 출력 오류 시
     */
    private static Parts parts(byte[] clear, byte[] privateData, boolean hex) throws IOException {
        byte[] cipher = encrypt(privateData, 4, 55665);
        if (hex) {
            ByteArrayOutputStream ascii = new ByteArrayOutputStream();
            byte[] digits = PdfPageContentTest.ascii("0123456789ABCDEF");
            // 일정 간격의 줄바꿈을 넣어 16진 구간의 공백을 검증한다.
            for (int i = 0; i < cipher.length; i++) {
                int value = cipher[i] & 255;
                ascii.write(digits[value >>> 4]);
                ascii.write(digits[value & 15]);
                if (i % 8 == 7) {
                    ascii.write('\n');
                }
            }
            cipher = ascii.toByteArray();
        }
        ByteArrayOutputStream combined = new ByteArrayOutputStream();
        combined.write(clear);
        combined.write(cipher);
        return new Parts(combined.toByteArray(), clear.length, cipher.length);
    }

    /** Enciphers fixture values from the published Type 1 encryption recurrence. / 공개 Type 1 암호화 점화식으로 시험 값을 암호화한다.
     * @param text clear bytes / 평문 바이트
     * @param prefix count of prefixed bytes / 접두 바이트 수
     * @param state initial encryption state / 초기 암호 상태
     * @return encrypted bytes / 암호 바이트
     */
    private static byte[] encrypt(byte[] text, int prefix, int state) {
        byte[] result = new byte[prefix + text.length];
        // 시험 자료의 고정 접두 값도 나머지 평문과 같은 점화식에 넣는다.
        for (int i = 0; i < result.length; i++) {
            int value = i < prefix ? (i * 13 + 33) : text[i - prefix] & 255;
            int cipher = value ^ state / 256;
            result[i] = (byte) cipher;
            state = (int) (((cipher + state) * 52845L + 22719L) % 65536L);
        }
        return result;
    }

    /** Contains complete Type 1 fixture bytes and its segment lengths. / 전체 Type 1 시험 바이트와 구간 길이를 담는다. */
    static final class Parts {
        /** Raw bytes stored inside the PDF stream before stream filtering. / 스트림 필터 적용 전 PDF 스트림 내부에 저장할 원시 바이트. */
        final byte[] bytes;
        /** Number of clear font header bytes. / 평문 글꼴 헤더 바이트 수. */
        final int clear;
        /** Number of encrypted private section bytes. / 암호 비공개 구간 바이트 수. */
        final int encrypted;

        /** Binds an assembled program and its lengths. / 구성한 프로그램과 길이를 연결한다.
         * @param bytes raw font stream bytes / 원시 글꼴 스트림 바이트
         * @param clear cleartext section length / 평문 구간 길이
         * @param encrypted encrypted section length / 암호 구간 길이
         */
        Parts(byte[] bytes, int clear, int encrypted) {
            this.bytes = bytes;
            this.clear = clear;
            this.encrypted = encrypted;
        }

        /** Creates the required PDF FontFile length entries. / 필수 PDF FontFile 길이 항목을 만든다.
         * @return PDF dictionary entries / PDF 사전 항목
         */
        String entries() {
            return "/Length1 " + clear + " /Length2 " + encrypted + " /Length3 0";
        }
    }
}
