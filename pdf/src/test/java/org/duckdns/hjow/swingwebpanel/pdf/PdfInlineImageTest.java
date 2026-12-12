package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks inline PDF image parsing and its binary boundaries in content streams. / 인라인 PDF 이미지 해석과 콘텐츠 스트림에서의 바이너리 경계를 확인한다. */
public final class PdfInlineImageTest {
    /** Four gray samples with an embedded EI-like token. / EI와 같은 토큰을 포함하는 네 회색 샘플. */
    private static final byte[] EMBEDDED = { 32, 69, 73, 32 };

    /** Creates the inline image tests. / 인라인 이미지 시험을 만든다. */
    public PdfInlineImageTest() {
    }

    /** Checks that bytes resembling an EI token remain image data and subsequent operators execute. / EI 토큰처럼 보이는 바이트가 이미지에 들어가고 뒤 연산자가 이어서 실행되는지 확인한다.
     * @throws IOException on image rendering errors / 이미지 그리기 오류 시
     */
    public void testBinarySamplesWithEmbeddedEndToken() throws IOException {
        BufferedImage image = PdfMeshTest.render(document(fixture()), 1);
        PdfMeshTest.pixel(image, 3, 5, new Color(32, 32, 32), "first space is data after the single ID separator");
        PdfMeshTest.pixel(image, 7, 5, new Color(69, 69, 69), "embedded E is a gray sample");
        PdfMeshTest.pixel(image, 11, 5, new Color(73, 73, 73), "embedded I is a gray sample");
        PdfMeshTest.pixel(image, 15, 5, new Color(32, 32, 32), "final sample space is part of the raster");
        PdfMeshTest.pixel(image, 22, 5, Color.BLUE, "operator following the actual terminator was processed");
    }

    /** Checks recognized colour-space abbreviations and current resources for inline images. / 인라인 이미지 색 공간 약어와 현재 리소스 해석을 확인한다.
     * @throws IOException on image rendering errors / 이미지 그리기 오류 시
     */
    public void testInlineIndexedDictionaryAndResourceName() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(PdfPageContentTest.ascii("q 8 0 0 8 2 2 cm BI /W 2 /H 1 /BPC 2 /CS [/I /RGB 2 <ff000000ff000000ff>] ID "));
        out.write(0x6F);
        out.write(PdfPageContentTest.ascii(" EI Q q 8 0 0 8 14 2 cm BI /W 2 /H 1 /BPC 2 /CS /Named /D [2 0] ID "));
        out.write(0x3F);
        out.write(PdfPageContentTest.ascii(" EI Q"));
        BufferedImage image = PdfMeshTest.render(document(out.toByteArray()), 1);
        PdfMeshTest.pixel(image, 4, 5, Color.GREEN, "abbreviated Indexed with RGB base");
        PdfMeshTest.pixel(image, 8, 5, Color.BLUE, "default Decode preserves index two");
        PdfMeshTest.pixel(image, 16, 5, Color.BLUE, "named current scope palette with Decode inverted");
        PdfMeshTest.pixel(image, 20, 5, Color.RED, "named current scope palette at reversed endpoint");
    }

    /** Checks single CR versus CRLF separators without consuming a legitimate LF sample. / 실제 LF 샘플을 버리지 않도록 단일 CR과 CRLF 구분을 확인한다.
     * @throws IOException on image rendering errors / 이미지 그리기 오류 시
     */
    public void testLineSeparatorBeforeSamples() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(PdfPageContentTest.ascii("q 8 0 0 8 2 2 cm BI /W 1 /H 1 /BPC 8 /CS /G ID\r\n"));
        out.write(200);
        out.write(PdfPageContentTest.ascii("\nEI Q q 8 0 0 8 14 2 cm BI /W 1 /H 1 /BPC 8 /CS /G ID\r\n EI Q"));
        BufferedImage image = PdfMeshTest.render(document(out.toByteArray()), 1);
        PdfMeshTest.pixel(image, 5, 5, new Color(200, 200, 200), "CRLF compatibility separator");
        PdfMeshTest.pixel(image, 17, 5, new Color(10, 10, 10), "LF remains sample when CR was sufficient");
    }

    /** Rejects incomplete dictionary data or an EI token outside an inline image. / 불완전 사전 데이터나 인라인 이미지 밖의 EI 토큰을 거부한다.
     * @throws IOException on unexpected I/O errors / 예상 밖 입출력 오류 시
     */
    public void testRejectsMalformedInlineSyntax() throws IOException {
        String image = "BI /W 2 /H 1 /BPC 8 /CS /G ID";
        reject(image + "<> EI", "white space after PDF inline image ID");
        reject(image + " X EI", "EI after PDF inline image data");
        reject(image + " XY EIx", "EI after PDF inline image data");
        reject("BI /W 1 BI", "name or ID");
        reject("1 " + image + " XY EI", "operands before PDF inline image BI");
        reject("EI", "Unexpected PDF inline image delimiter");
    }

    /** Checks binary Flate, LZW and RunLength data without scanning embedded EI tokens. / 본문 EI 토큰을 검색하지 않고 바이너리 Flate·LZW·RunLength 데이터를 확인한다.
     * @throws IOException on fixture creation or rendering failure / 시험 자료 생성 또는 그리기 실패 시
     */
    public void testBinaryFilterBoundaries() throws IOException {
        byte[] flate = deflate(EMBEDDED);
        String uncompressed = new String(flate, "ISO-8859-1");
        Check.contains(uncompressed, " EI ", "uncompressed zlib block contains the false delimiter");
        verifyFiltered("/F /Fl", flate, " EI", 4);
        PdfMeshTest.Packed lzw = new PdfMeshTest.Packed();
        int[] codes = { 256, 32, 69, 73, 32, 257 };
        // 리터럴과 종료 코드를 9비트씩 이어 정상 LZW 멤버를 만든다.
        for (int code : codes) {
            lzw.write(code, 9);
        }
        lzw.align();
        verifyFiltered("/Filter /LZWDecode", lzw.bytes(), " EI", 4);
        byte[] runLength = { 4, 32, 69, 73, 32, (byte) 128, (byte) 128 };
        verifyFiltered("/F /RL", runLength, " EI", 5);
    }

    /** Checks ASCII end markers, terminal filter arrays and predictor parameters. / ASCII 종료 표식, 연속 필터 배열과 예측 매개변수를 확인한다.
     * @throws IOException on fixture creation or rendering failure / 시험 자료 생성 또는 그리기 실패 시
     */
    public void testAsciiAndChainedFilterBoundaries() throws IOException {
        verifyFiltered("/F /AHx", PdfPageContentTest.ascii("20454920>"), "EI", 4);
        verifyFiltered("/F /A85", PdfPageContentTest.ascii("+@SjE~>"), " EI", 4);
        byte[] predictor = { 1, 32, 37, 4, (byte) 215 };
        StringBuilder hexadecimal = new StringBuilder();
        // zlib 스트림을 외부 도구 없이 ASCIIHex로 감싸 외부 필터를 먼저 읽게 한다.
        for (byte value : deflate(predictor)) {
            hexadecimal.append(Character.forDigit((value >>> 4) & 15, 16));
            hexadecimal.append(Character.forDigit(value & 15, 16));
        }
        hexadecimal.append('>');
        verifyFiltered("/F [/AHx /Fl] /DP [null << /Predictor 15 /Columns 4 >>]",
                PdfPageContentTest.ascii(hexadecimal.toString()), "\nEI", 4);
    }

    /** Rejects filtered data whose EOD, decoded rows or subsequent EI are incomplete. / EOD, 디코딩 행 또는 뒤 EI가 불완전한 필터 데이터를 거부한다.
     * @throws IOException on unexpected I/O errors / 예상 밖 입출력 오류 시
     */
    public void testRejectTruncatedFilteredImages() throws IOException {
        byte[] compressed = deflate(EMBEDDED);
        String zlib = "BI /W 4 /H 1 /BPC 8 /CS /G /F /Fl ID ";
        reject(concat(zlib, Arrays.copyOf(compressed, compressed.length - 3), ""), "Flate stream");
        reject(concat(zlib, compressed, " Q"), "EI after PDF inline image data");
        reject("BI /W 4 /H 1 /BPC 8 /CS /G /F /AHx ID 20> EI", "sample length");
        reject("BI /W 4 /H 1 /BPC 8 /CS /G /F /A85 ID +@SjE~ EI", "ASCII85 ending");
    }

    /** Creates content with an exact embedded EI-like byte sequence. / EI와 같은 정확한 바이트 시퀀스를 포함한 콘텐츠를 만든다.
     * @return decoded PDF page contents / 디코딩한 PDF 쪽 콘텐츠
     * @throws IOException on fixture creation failure / 시험 자료를 만들지 못했을 때
     */
    static byte[] fixture() throws IOException {
        return PdfPageContentTest.ascii("q 16 0 0 8 2 2 cm BI /W 4 /H 1 /BPC 8 /CS /G /Ignored (ID EI) /Length 1 ID  EI  EI Q"
                + " 0 0 1 rg 20 2 6 8 re f");
    }

    /** Builds a one-page PDF with the supplied inline commands. / 지정한 인라인 명령을 가진 단일 쪽 PDF를 만든다.
     * @param commands contents including image data / 이미지 데이터를 포함한 콘텐츠
     * @return fixture PDF / 시험 PDF
     * @throws IOException if writing fails / 기록에 실패했을 때
     */
    static byte[] document(byte[] commands) throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 32 20] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources"
                + " << /ColorSpace << /Named [/Indexed /DeviceRGB 2 <ff000000ff000000ff>] >> >> >>");
        int content = fixture.streamObject(4, "", commands);
        return PdfPageContentTest.complete(fixture, root, pages, page, content);
    }

    /** Expects the parser to diagnose invalid inline framing. / 잘못된 인라인 프레이밍의 오류를 확인한다.
     * @param commands invalid page content / 잘못된 쪽 콘텐츠
     * @param diagnostic expected message fragment / 기대 메시지 일부
     * @throws IOException on unexpected I/O errors / 예상 밖 입출력 오류 시
     */
    private static void reject(String commands, String diagnostic) throws IOException {
        reject(PdfPageContentTest.ascii(commands), diagnostic);
    }

    /** Expects the parser to diagnose invalid binary inline framing. / 잘못된 바이너리 인라인 프레이밍의 오류를 확인한다.
     * @param commands invalid page content / 잘못된 쪽 콘텐츠
     * @param diagnostic expected message fragment / 기대 메시지 일부
     * @throws IOException on unexpected I/O errors / 예상 밖 입출력 오류 시
     */
    private static void reject(byte[] commands, String diagnostic) throws IOException {
        try {
            PdfMeshTest.render(document(commands), 1);
            Check.fail("Accepted invalid inline image syntax");
        } catch (PdfException error) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, error.getKind(), "inline image framing error category");
            Check.contains(error.getMessage(), diagnostic, "inline image framing diagnostic");
        }
    }

    /** Builds zlib data with a stored block so the embedded EI byte sequence survives. / EI 바이트 시퀀스를 유지하는 비압축 블록으로 zlib 데이터를 만든다.
     * @param raw bytes to encode / 인코딩할 바이트
     * @return encoded member / 인코딩한 멤버
     * @throws IOException if writing fails / 기록에 실패했을 때
     */
    private static byte[] deflate(byte[] raw) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        Deflater deflater = new Deflater(Deflater.NO_COMPRESSION);
        try {
            DeflaterOutputStream out = new DeflaterOutputStream(buffer, deflater);
            out.write(raw);
            out.finish();
        } finally {
            deflater.end();
        }
        return buffer.toByteArray();
    }

    /** Joins page syntax and binary image bytes without a text conversion of the latter. / 바이너리 이미지 바이트를 텍스트로 바꾸지 않고 쪽 문법과 결합한다.
     * @param prefix page syntax before data / 데이터 앞 쪽 문법
     * @param bytes binary data / 바이너리 데이터
     * @param suffix page syntax after data / 데이터 뒤 쪽 문법
     * @return concatenated page content / 결합한 쪽 콘텐츠
     * @throws IOException if fixture creation fails / 시험 자료를 만들지 못했을 때
     */
    private static byte[] concat(String prefix, byte[] bytes, String suffix) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(PdfPageContentTest.ascii(prefix));
        out.write(bytes);
        out.write(PdfPageContentTest.ascii(suffix));
        return out.toByteArray();
    }

    /** Tests the first samples and a marker drawn after EI. / 첫 샘플과 EI 뒤에 그린 표시를 검사한다.
     * @param filter filter dictionary entries / 필터 사전 항목
     * @param encoded encoded data with its end marker / 종료 표식이 있는 인코딩 데이터
     * @param end syntax ending the inline image / 인라인 이미지를 종료하는 문법
     * @param width number of samples in one row / 한 행의 샘플 수
     * @throws IOException if rendering fails / 그리기에 실패했을 때
     */
    private static void verifyFiltered(String filter, byte[] encoded, String end, int width) throws IOException {
        String prefix = "q " + (width * 4) + " 0 0 8 2 2 cm BI /W " + width + " /H 1 /BPC 8 /CS /G " + filter + " ID ";
        BufferedImage image = PdfMeshTest.render(document(concat(prefix, encoded, end + " Q 0 0 1 rg 26 2 4 8 re f")), 1);
        // 필터에 관계없이 같은 네 화소와 EI 뒤 연산자의 표시를 검사한다.
        for (int i = 0; i < EMBEDDED.length; i++) {
            int gray = EMBEDDED[i];
            PdfMeshTest.pixel(image, 3 + 4 * i, 5, new Color(gray, gray, gray), filter + " output after decoded data end");
        }
        PdfMeshTest.pixel(image, 27, 5, Color.BLUE, filter + " following operation");
    }
}
