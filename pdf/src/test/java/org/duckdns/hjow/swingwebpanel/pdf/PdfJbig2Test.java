package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.security.MessageDigest;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies the embedded JBIG2 page decoder through real and synthetic region streams. / 실제 및 합성 영역 스트림에서 내장 JBIG2 쪽 디코더를 검증한다. */
public final class PdfJbig2Test {
    /** MMR row with black samples at columns 6–9. / 열 6~9가 검정인 MMR 행. */
    private static final String ROW = "00111100111";
    /** Two T.6 end-of-line codes marking the end of a variable-length bitmap. / 가변 길이 비트맵의 끝을 표시하는 두 T.6 행 종료 부호. */
    private static final String EOFB = "000000000001000000000001";

    /** Creates the embedded page decoder tests. / 내장 쪽 디코더 시험을 만든다. */
    public PdfJbig2Test() {
    }

    /** Checks the page-positioned Annex H generic region in both coding modes. / 두 부호 방식에 대해 쪽에 배치한 부속서 H 일반 영역을 확인한다.
     * @throws Exception on fixture read or digest failure / 시험 자료 읽기 또는 해시 실패 시
     */
    public void testAnnexHGenericRegionsOnPage() throws Exception {
        byte[] mmr = PdfJpxTileSamplesTest.hex("0126a071cea7fffffffffffffffffffffffffffffffffffffff8f0");
        byte[] mq = PdfJpxTileSamplesTest.hex("0803fffdff02fefefe04eeed87fbcb2bffac");
        byte[] placement = PdfJbig2PageTest.regionInformation(54, 44, 4, 11, 0);
        byte[] first = decode(64, 56, segment(2, 39, placement, mmr));
        byte[] second = decode(64, 56, segment(2, 39, placement, mq));
        byte[] shortened = PdfJbig2PageTest.regionInformation(54, 46, 4, 11, 0);
        byte[] stream = PdfJbig2SegmentTest.streaming(2, 38,
                PdfJpxPacketRoutingTest.join(shortened, mq, new byte[] { 0, 0, 0, 44 }));
        byte[] third = decode(64, 56, stream);
        byte[] expected = PdfJpxTileSamplesTest.hex("4579c1470553d3af7ac9cc5e45c61d5c32584cf4f9f310f076ebdfda4004f432");
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        byte[] digest = sha.digest(first);
        // 부속서 H 영역 PDF의 Poppler 432 DPI 화소 셀을 내보낸 전체 쪽과 대조한다.
        for (int i = 0; i < expected.length; i++) {
            Check.equal(expected[i], digest[i], "positioned MMR page digest byte " + i);
        }
        Check.equal(448, first.length, "64 by 56 page area");
        // 산술·스트리밍 산술 본문도 쪽의 동일한 위치에 같은 샘플을 낸다.
        for (int i = 0; i < first.length; i++) {
            Check.equal(first[i], second[i], "arithmetic page byte " + i);
            Check.equal(first[i], third[i], "unknown-length arithmetic page byte " + i);
        }
    }

    /** Uses the actual streamed row count and leaves intermediate bitmaps off the page. / 실제 스트리밍 행 수를 사용하고 중간 비트맵은 쪽에 배치하지 않는다.
     * @throws IOException on fixture reading or writing failure / 시험 자료 읽기 또는 쓰기 실패 시
     */
    public void testStreamingMmrAndIntermediateRegion() throws IOException {
        byte[] coding = PdfJpxPacketRoutingTest.join(new byte[] { 1 }, PdfFaxTest.packed(ROW));
        byte[] intermediate = segment(2, 36, PdfJbig2PageTest.regionInformation(12, 1, 0, 0, 0), coding);
        byte[] streamed = PdfJbig2SegmentTest.streaming(3, 38, PdfJpxPacketRoutingTest.join(
                PdfJbig2PageTest.regionInformation(12, 2, 0, 1, 0), new byte[] { 1 }, PdfFaxTest.packed(ROW + EOFB),
                new byte[] { 0, 0, 0, 0, 0, 1 }));
        byte[] last = segment(4, 39, PdfJbig2PageTest.regionInformation(12, 1, 0, 3, 0), coding);
        byte[] samples = decode(12, 4, intermediate, streamed, last);
        Check.equal(0xff, samples[0] & 255, "unreferenced intermediate bitmap never paints page pixels");
        Check.equal(0xfc, samples[2] & 255, "first actual MMR row paints its declared position");
        Check.equal(0x3f, samples[3] & 255, "streaming MMR preserves black samples beyond the byte boundary");
        Check.equal(0xff, samples[4] & 255, "missing nominal row of a streaming region does not paint");
        Check.equal(0xfc, samples[6] & 255, "next segment remains independently framed");
    }

    /** Rejects incompatible generic flags, marker errors and cumulative pixel limits. / 호환되지 않는 일반 영역 플래그, 표식 오류와 누적 화소 한도 초과를 거부한다.
     * @throws IOException on unexpected input or output errors / 예상 밖 입출력 오류 시
     */
    public void testGenericRegionErrors() throws IOException {
        byte[] area = PdfJbig2PageTest.regionInformation(12, 1, 0, 0, 0);
        reject(segment(2, 39, area, new byte[] { 3 }), "generic region flags");
        reject(segment(2, 39, area, PdfJpxTileSamplesTest.hex("0602ff52")), "arithmetic termination marker");
        reject(segment(2, 39, area, PdfJpxTileSamplesTest.hex("0602ffffadffac")), "Premature PDF JBIG2 arithmetic");
        byte[] streamed = PdfJbig2SegmentTest.streaming(2, 38, PdfJpxPacketRoutingTest.join(
                area, new byte[] { 1 }, PdfFaxTest.packed(ROW), new byte[] { 0, 0, 0, 0, 0, 1 }));
        reject(streamed, "MMR EOFB");
        byte[] huge = PdfJbig2PageTest.regionInformation(16384, 4096, 0, 0, 0);
        reject(segment(2, 39, huge, new byte[] { 1 }), "image sample budget");
    }

    /** Builds one fixed-length page region from its header and coding bytes. / 머리부와 부호 바이트로 길이가 정해진 쪽 영역을 만든다.
     * @param number segment number / 세그먼트 번호
     * @param type region segment type / 영역 세그먼트 유형
     * @param header placement prefix / 배치 접두부
     * @param coding bitmap coding bytes / 비트맵 부호 바이트
     * @return complete segment bytes / 완성한 세그먼트 바이트
     * @throws IOException on writing failure / 기록 실패 시
     */
    private static byte[] segment(int number, int type, byte[] header, byte[] coding) throws IOException {
        return PdfJbig2SegmentTest.segment(number, type, 1, PdfJpxPacketRoutingTest.join(header, coding), 1);
    }

    /** Creates a minimal embedded page with the supplied image region segments. / 제공한 이미지 영역 세그먼트로 최소 내장 쪽을 만든다.
     * @param width PDF image width / PDF 이미지 너비
     * @param height PDF image height / PDF 이미지 높이
     * @param regions trailing embedded segments in physical order / 물리 순서로 이어지는 내장 세그먼트
     * @return PDF image samples / PDF 이미지 샘플
     * @throws IOException on invalid data or a test fixture failure / 데이터 오류 또는 시험 자료 실패 시
     */
    static byte[] decode(int width, int height, byte[]... regions) throws IOException {
        byte[] info = PdfJbig2SegmentTest.segment(1, 48, 1, PdfJbig2PageTest.pageInformation(width, height, 64, 0), 1);
        byte[] page = PdfJpxPacketRoutingTest.join(info, PdfJpxPacketRoutingTest.join(regions));
        return PdfJbig2.decode(page, null, width, height);
    }

    /** Verifies the diagnostic for a malformed generic region. / 잘못된 일반 영역의 진단을 검증한다.
     * @param region complete segment to decode / 디코딩할 전체 세그먼트
     * @param diagnostic expected message fragment / 기대 메시지 조각
     * @throws IOException on unexpected input errors / 예상 밖 입력 오류 시
     */
    private static void reject(byte[] region, String diagnostic) throws IOException {
        try {
            decode(12, 2, region);
            Check.fail("Accepted invalid JBIG2 generic region");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), diagnostic, "generic region error diagnostic");
        }
    }
}
