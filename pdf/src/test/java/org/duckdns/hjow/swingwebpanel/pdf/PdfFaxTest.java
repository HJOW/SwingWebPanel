package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises PDF CCITT fax data through the PDF image renderer. / PDF 이미지 렌더러로 CCITT 팩스 데이터를 시험한다. */
public final class PdfFaxTest {
    /** T.4 line delimiter shared by Group 3 data and its RTC trailer. / Group 3 데이터와 RTC 끝에서 쓰는 T.4 행 구분자. */
    private static final String EOL = "000000000001";
    /** White three pixels, black five pixels and white four pixels. / 흰색 3화소·검정 5화소·흰색 4화소. */
    private static final String ROW_A = "1000" + "0011" + "1011";
    /** Zero white pixels followed by twelve black pixels. / 흰색 0화소 다음 검정 12화소. */
    private static final String ROW_B = "00110101" + "0000111";
    /** Twelve white pixels. / 흰색 12화소. */
    private static final String ROW_C = "001000";

    /** Creates fax filter tests. / 팩스 필터 시험을 만든다. */
    public PdfFaxTest() {
    }

    /** Checks Group 3 line framing, zero-length initial white runs and the RTC trailer. / Group 3 행 프레이밍, 처음 흰색 길이 0과 RTC 끝을 확인한다.
     * @throws IOException on fax or PDF rendering failure / 팩스 또는 PDF 그리기 실패 시
     */
    public void testGroupThreeRowsAndRtc() throws IOException {
        BufferedImage image = PdfMeshTest.render(fixture(), 1);
        PdfMeshTest.pixel(image, 5, 26, Color.WHITE, "first row starts with white");
        PdfMeshTest.pixel(image, 13, 26, Color.BLACK, "first row black run");
        PdfMeshTest.pixel(image, 23, 26, Color.WHITE, "first row white tail");
        PdfMeshTest.pixel(image, 5, 17, Color.BLACK, "second row can start directly with black");
        PdfMeshTest.pixel(image, 25, 17, Color.BLACK, "second row reaches its final column");
        PdfMeshTest.pixel(image, 13, 7, Color.WHITE, "third row is entirely white");
    }

    /** Checks byte-aligned unframed rows and the one-bit sample polarity. / 바이트에 맞춘 구분자 없는 행과 1비트 샘플 극성을 확인한다.
     * @throws IOException on fax or PDF rendering failure / 팩스 또는 PDF 그리기 실패 시
     */
    public void testByteAlignedRowsAndBlackIsOne() throws IOException {
        String params = "/Columns 12 /Rows 2 /EncodedByteAlign true /EndOfBlock false /BlackIs1 true";
        byte[] members = packed(ROW_A + "0000" + ROW_B);
        BufferedImage reversed = PdfMeshTest.render(document(12, 2, params, "", members), 1);
        PdfMeshTest.pixel(reversed, 5, 27, Color.BLACK, "BlackIs1 exposes zero white samples to ordinary gray Decode");
        PdfMeshTest.pixel(reversed, 13, 27, Color.WHITE, "BlackIs1 exposes one black sample to ordinary gray Decode");
        BufferedImage normal = PdfMeshTest.render(document(12, 2, params, " /Decode [1 0]", members), 1);
        PdfMeshTest.pixel(normal, 5, 27, Color.WHITE, "reversed Decode restores visual white");
        PdfMeshTest.pixel(normal, 5, 9, Color.BLACK, "next line uses byte alignment before its first run");
    }

    /** Checks black and white make-up sequences including the repeated 2560 code. / 2,560 부호가 연속되는 흑백 보충 수열을 확인한다.
     * @throws IOException on fax or PDF rendering failure / 팩스 또는 PDF 그리기 실패 시
     */
    public void testMakeupSequencesForWideRows() throws IOException {
        String common2560 = "000000011111";
        String white5184 = common2560 + common2560 + "11011" + "00110101";
        String black2624 = common2560 + "0000001111" + "0000110111";
        int columns = 5184 + 2624;
        byte[] pdf = document(columns, 1, "/Columns " + columns + " /Rows 1 /EndOfBlock false", "", packed(white5184 + black2624));
        BufferedImage image = PdfMeshTest.render(pdf, 1);
        PdfMeshTest.pixel(image, 8, 10, Color.WHITE, "repeated common make-up plus white-specific 64");
        PdfMeshTest.pixel(image, 23, 10, Color.BLACK, "common make-up plus black-specific 64");
    }

    /** Checks G4 horizontal, pass, and signed vertical codes and the EOFB marker. / G4 수평·통과·부호 있는 수직 부호와 EOFB 표식을 확인한다.
     * @throws IOException on fax or PDF rendering failure / 팩스 또는 PDF 그리기 실패 시
     */
    public void testGroupFourReferenceModes() throws IOException {
        String rows = "001" + "0111" + "011" + "1"
                + "010" + "000011" + "1"
                + "0001" + "1"
                + "001" + "00110101" + "0000111"
                + "11"
                + "0000011" + "0000010" + "1"
                + "000011" + "000010" + "1";
        byte[] data = packed(rows + EOL + EOL);
        BufferedImage page = PdfMeshTest.render(document(12, 7, "/Columns 12 /K -1", "", data), 1);
        PdfMeshTest.pixel(page, 6, 29, Color.BLACK, "horizontal mode from all-white initial reference");
        PdfMeshTest.pixel(page, 14, 29, Color.WHITE, "horizontal row returns to white");
        PdfMeshTest.pixel(page, 4, 25, Color.BLACK, "vertical left one starts the black run earlier");
        PdfMeshTest.pixel(page, 16, 25, Color.BLACK, "vertical right two extends the black run");
        PdfMeshTest.pixel(page, 12, 21, Color.WHITE, "pass mode skips the prior black run");
        PdfMeshTest.pixel(page, 2, 17, Color.BLACK, "horizontal mode accepts an initial zero-length white run");
        PdfMeshTest.pixel(page, 2, 13, Color.BLACK, "vertical zero at x=0 reuses a reference start mark");
        PdfMeshTest.pixel(page, 5, 8, Color.WHITE, "vertical right three delays the black run");
        PdfMeshTest.pixel(page, 18, 8, Color.BLACK, "vertical left three ends at the proper column");
        PdfMeshTest.pixel(page, 14, 4, Color.BLACK, "second row also uses the vertical two codes");
        PdfMeshTest.pixel(page, 18, 4, Color.WHITE, "vertical left two ends the short black run");
    }

    /** Checks positive K, row tags, tagged RTC and invalid reference modes. / 양의 K, 행 태그, 태그가 있는 RTC와 잘못된 기준 모드를 확인한다.
     * @throws IOException on fax or PDF rendering failure / 팩스 또는 PDF 그리기 실패 시
     */
    public void testMixedGroupThreeAndInvalidTwoDimensionalRows() throws IOException {
        String rtc = EOL + "1" + EOL + "1" + EOL + "1" + EOL + "1" + EOL + "1" + EOL + "1";
        String contents = EOL + "1" + ROW_A + EOL + "0" + "111" + EOL + "1" + ROW_B + rtc;
        BufferedImage page = PdfMeshTest.render(document(12, 3, "/Columns 12 /K 17 /EndOfLine true", "", packed(contents)), 1);
        PdfMeshTest.pixel(page, 13, 26, Color.BLACK, "one-dimensional first row");
        PdfMeshTest.pixel(page, 13, 17, Color.BLACK, "following row repeats the first with vertical zero codes");
        PdfMeshTest.pixel(page, 23, 17, Color.WHITE, "mixed row tag does not alter decoded pixels");
        PdfMeshTest.pixel(page, 23, 6, Color.BLACK, "last row may return to one-dimensional coding");
        reject("/Columns 12 /K 1 /EndOfBlock false", EOL + "0" + "1", "must start with a one-dimensional row");
        reject("/Columns 12 /K -1 /EndOfBlock false", "011", "reference transition");
        reject("/Columns 12 /K -1", "1" + EOL, "end-of-facsimile-block");
    }

    /** Rejects missing line boundaries, overlong runs and short encoded streams. / 행 경계 누락, 지나치게 긴 런과 잘린 스트림을 거부한다.
     * @throws IOException on unexpected I/O errors / 예상 밖 입출력 오류 시
     */
    public void testMalformedFaxData() throws IOException {
        reject("/Columns 12 /EndOfLine true /EndOfBlock false", ROW_A, "Missing PDF CCITT EOL");
        reject("/Columns 12", EOL + ROW_A + EOL, "return-to-control");
        reject("/Columns 12 /EndOfBlock false", "11011" + "00110101", "run exceeds its row");
        reject("/Columns 12 /EndOfBlock false", "00000000", "CCITT run code");
        reject("/Columns 13 /EndOfBlock false", ROW_A, "do not match image dimensions");
    }

    /** Checks recovery at the next EOL, copying a good row once and clearing subsequent damaged rows. / 다음 EOL 복구, 직전 정상 행 복사와 잇따른 손상 행 초기화를 확인한다.
     * @throws IOException on fax or PDF rendering failure / 팩스 또는 PDF 그리기 실패 시
     */
    public void testDamagedLinesCanResynchronizeWithinBudget() throws IOException {
        String overlong = "11011" + "00110101";
        byte[] source = packed(EOL + ROW_B + EOL + overlong + EOL + overlong + EOL + ROW_A);
        String options = "/Columns 12 /Rows 4 /EndOfLine true /EndOfBlock false /DamagedRowsBeforeError ";
        BufferedImage image = PdfMeshTest.render(document(12, 4, options + "2", "", source), 1);
        PdfMeshTest.pixel(image, 6, 28, Color.BLACK, "first row is clean and black");
        PdfMeshTest.pixel(image, 6, 21, Color.BLACK, "first damaged row copies the previous decoded line");
        PdfMeshTest.pixel(image, 6, 13, Color.WHITE, "consecutive damaged row is replaced by white");
        PdfMeshTest.pixel(image, 13, 5, Color.BLACK, "normal decoding resumes at the next EOL");
        try {
            PdfMeshTest.render(document(12, 4, options + "1", "", source), 1);
            Check.fail("Accepted PDF CCITT damage exceeding the declared tolerance");
        } catch (PdfException error) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, error.getKind(), "excess damaged row category");
            Check.contains(error.getMessage(), "run exceeds its row", "excess damaged row preserves its diagnostic");
        }
        reject("/Columns 12 /EndOfBlock false /DamagedRowsBeforeError 5", overlong, "run exceeds its row");
        reject("/Columns 12 /EndOfBlock false /DamagedRowsBeforeError -1", ROW_A, "Negative PDF CCITT damaged row tolerance");
    }

    /** Checks T.4 uncompressed code words and the tagged exit that ends the row. / T.4 비압축 부호와 행을 끝내는 태그가 있는 종료를 확인한다.
     * @throws IOException on fax or PDF rendering failure / 팩스 또는 PDF 그리기 실패 시
     */
    public void testUncompressedGroupThreeRow() throws IOException {
        String data = "000000001111" + "1" + "01" + "00001" + "00000000001" + "1";
        BufferedImage image = PdfMeshTest.render(document(12, 1, "/Columns 12 /EndOfBlock false", "", packed(data)), 1);
        PdfMeshTest.pixel(image, 2, 17, Color.BLACK, "first uncompressed black sample");
        PdfMeshTest.pixel(image, 4, 17, Color.WHITE, "white sample before the next uncompressed mark");
        PdfMeshTest.pixel(image, 6, 17, Color.BLACK, "second uncompressed black sample");
        PdfMeshTest.pixel(image, 16, 17, Color.BLACK, "uncompressed four whites and one black");
        PdfMeshTest.pixel(image, 24, 17, Color.WHITE, "exit code contributes trailing white samples");
        reject("/Columns 12 /EndOfBlock false", data.substring(0, 12) + "0000000000001", "Invalid PDF CCITT uncompressed code");
    }

    /** Checks a T.6 literal that crosses two row boundaries before returning to compressed modes. / 두 행 경계를 가로질러 압축 모드로 돌아가는 T.6 리터럴을 확인한다.
     * @throws IOException on fax or PDF rendering failure / 팩스 또는 PDF 그리기 실패 시
     */
    public void testGroupFourUncompressedSamplesCanCrossRows() throws IOException {
        String data = "0000001111" + "00001" + "000001" + "00000001" + "1" + "1" + EOL + EOL;
        BufferedImage image = PdfMeshTest.render(document(4, 3, "/Columns 4 /K -1", "", packed(data)), 1);
        PdfMeshTest.pixel(image, 5, 25, Color.WHITE, "first row uses first four white literal samples");
        PdfMeshTest.pixel(image, 23, 25, Color.WHITE, "code's fifth sample belongs to the next row");
        PdfMeshTest.pixel(image, 5, 15, Color.BLACK, "first sample carried from the preceding row is black");
        PdfMeshTest.pixel(image, 17, 15, Color.WHITE, "five-white code covers the rest of the second row");
        PdfMeshTest.pixel(image, 16, 5, Color.WHITE, "third row has carried and exit white samples");
        PdfMeshTest.pixel(image, 23, 5, Color.BLACK, "exit tag supplies current black for a vertical mode");
    }

    /** Checks exact inline Fax consumption and bounds a sequence of nonprogressing extensions. / 인라인 팩스의 정확한 소비 위치와 진행하지 않는 확장 시퀀스의 한도를 확인한다.
     * @throws IOException on unexpected I/O errors / 예상 밖 입출력 오류 시
     */
    public void testInlineFaxBoundaryAndExtensionBudget() throws IOException {
        String row = "001" + "00110101" + "010" + "1";
        ByteArrayOutputStream commands = new ByteArrayOutputStream();
        commands.write(PdfPageContentTest.ascii("q 16 0 0 8 2 2 cm BI /W 2 /H 1 /CS /G /BPC 1 /F /CCF"
                + " /DP << /K -1 /Columns 2 >> ID "));
        commands.write(packed(row + EOL + EOL));
        commands.write(PdfPageContentTest.ascii(" EI Q 1 0 0 rg 22 2 8 8 re f"));
        BufferedImage image = PdfMeshTest.render(PdfInlineImageTest.document(commands.toByteArray()), 1);
        PdfMeshTest.pixel(image, 5, 5, Color.BLACK, "inline coded black sample");
        PdfMeshTest.pixel(image, 15, 5, Color.WHITE, "inline coded white sample");
        PdfMeshTest.pixel(image, 26, 5, Color.RED, "following operator resumes after inline fax EOFB");
        StringBuilder repeated = new StringBuilder();
        // 화소를 내보내지 않는 시작·종료 확장을 반복해 행 연산 한도를 검증한다.
        for (int i = 0; i < 40; i++) {
            repeated.append("000000111100000010");
        }
        try {
            byte[] data = packed(repeated.toString());
            PdfMeshTest.render(document(12, 1, "/Columns 12 /K -1 /EndOfBlock false", "", data), 1);
            Check.fail("Accepted excessive PDF CCITT nonprogressing extensions");
        } catch (PdfException error) {
            Check.equal(PdfException.Kind.LIMIT_EXCEEDED, error.getKind(), "extension processing budget category");
        }
    }

    /** Encodes a deterministic 12-by-3 Group 3 sample for independent reference. / 독립 대조에 쓸 결정적인 12×3 Group 3 표본을 인코딩한다.
     * @return complete PDF fixture / 완성한 PDF 시험 문서
     * @throws IOException if fixture creation fails / 시험 문서를 만들지 못했을 때
     */
    static byte[] fixture() throws IOException {
        byte[] image = packed(EOL + ROW_A + EOL + ROW_B + EOL + ROW_C + EOL + EOL + EOL + EOL + EOL + EOL);
        return document(12, 3, "/Columns 12 /EndOfLine true", "", image);
    }

    /** Expects a specific format error on one invalid one-dimensional row. / 잘못된 1차원 행 하나의 지정한 형식 오류를 기대한다.
     * @param params filter parameters / 필터 매개변수
     * @param member binary code string / 이진 부호 문자열
     * @param diagnostic expected message fragment / 기대 메시지 일부
     * @throws IOException on unexpected I/O errors / 예상 밖 입출력 오류 시
     */
    private static void reject(String params, String member, String diagnostic) throws IOException {
        try {
            PdfMeshTest.render(document(12, 1, params, "", packed(member)), 1);
            Check.fail("Accepted invalid PDF fax data");
        } catch (PdfException error) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, error.getKind(), "fax error category");
            Check.contains(error.getMessage(), diagnostic, "fax diagnostic");
        }
    }

    /** Packs a string of explicit CCITT code words with zero trailing padding. / 명시적인 CCITT 부호 문자열을 바이트로 묶고 끝을 0으로 채운다.
     * @param codes concatenated binary digits / 이어 붙인 이진 숫자
     * @return packed high-bit-first data / 상위 비트 우선 압축 데이터
     */
    static byte[] packed(String codes) {
        PdfMeshTest.Packed bits = new PdfMeshTest.Packed();
        // 먼저 각 부호의 비트를 순서대로 쓴 뒤 마지막 바이트만 0으로 채운다.
        for (int i = 0; i < codes.length(); i++) {
            bits.write(codes.charAt(i) - '0', 1);
        }
        bits.write(0, (8 - (codes.length() & 7)) & 7);
        return bits.bytes();
    }

    /** Builds a page with one fax image and non-square image placement. / 팩스 이미지 하나를 직사각형으로 배치한 쪽을 만든다.
     * @param columns image pixel width / 이미지 화소 너비
     * @param rows image pixel height / 이미지 화소 높이
     * @param params fax filter parameters / 팩스 필터 매개변수
     * @param extra additional image dictionary fields / 추가 이미지 사전 항목
     * @param data encoded fax bytes / 인코딩 팩스 바이트
     * @return complete PDF fixture / 완성한 PDF 시험 문서
     * @throws IOException if fixture construction fails / 시험 문서를 만들지 못했을 때
     */
    static byte[] document(int columns, int rows, String params, String extra, byte[] data) throws IOException {
        String fields = "/Width " + columns + " /Height " + rows + " /BitsPerComponent 1 /ColorSpace /DeviceGray"
                + " /Filter /CCITTFaxDecode /DecodeParms << " + params + " >>" + extra;
        return PdfImageMaskTest.document(fields, data, "/Width 1 /Height 1 /ImageMask true", new byte[] { 0 }, "q 24 0 0 30 2 2 cm /A Do Q");
    }
}
