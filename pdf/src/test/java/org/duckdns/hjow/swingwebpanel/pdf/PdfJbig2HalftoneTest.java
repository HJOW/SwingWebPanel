package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks halftone placement, segment references and fixed-point grid clipping. / 하프톤 배치와 세그먼트 참조, 고정소수 격자 클립을 확인한다. */
public final class PdfJbig2HalftoneTest {
    /** Annex H grid dimensions, origin and step. / 부속서 H의 격자 치수와 원점, 증가량. */
    private static final String ANNEX_GRID = "0000000800000009000000000000000004000000";
    /** A small dictionary with patterns 01 and 11 repeated on both rows. / 두 행에서 01과 11 패턴을 반복하는 작은 사전. */
    private static final String TWO_PATTERNS = "0102020000000123d8";
    /** A tilted grid that skips the left column and clips the remaining edge cells. / 왼쪽 열을 생략하고 나머지 경계 칸을 자르는 기울어진 격자. */
    private static final String TILTED_GRID = "0000000400000003fffffd80000000c001800080";

    /** Creates halftone tests. / 하프톤 시험 사례를 만든다. */
    public PdfJbig2HalftoneTest() {
    }

    /** Checks the two published halftones on a page, including an external global dictionary. / 쪽에서 발행한 두 하프톤과 외부 전역 사전을 확인한다.
     * @throws IOException on unexpected decode errors / 예상 밖 디코딩 오류 시
     */
    public void testAnnexHImmediateHalftones() throws IOException {
        byte[] mmr = segment(3, 23, 1, header(32, 36, 16, 15, "01" + ANNEX_GRID + PdfJbig2GrayTest.MMR), 2);
        byte[] arithmetic = segment(3, 22, 1, header(32, 36, 16, 15, "02" + ANNEX_GRID + PdfJbig2GrayTest.ARITHMETIC), 2);
        byte[] globals = segment(2, 16, 0, PdfJpxTileSamplesTest.hex(PdfJbig2PatternTest.ARITHMETIC));
        byte[] info = segment(1, 48, 1, PdfJbig2PageTest.pageInformation(64, 56, 64, 0));
        byte[] first = PdfJbig2Test.decode(64, 56, segment(2, 16, 1, PdfJpxTileSamplesTest.hex(PdfJbig2PatternTest.MMR)), mmr);
        byte[] second = PdfJbig2.decode(PdfJpxPacketRoutingTest.join(info, arithmetic), globals, 64, 56);
        byte[] collective = PdfJpxTileSamplesTest.hex(PdfJbig2PatternTest.FIGURE);
        // 규격에 실린 배열의 좌우 비트와 페이지 바깥 여백을 모두 비교한다.
        for (int y = 0; y < 56; y++) {
            // 안쪽 좌표는 규격 그림 H.7의 패턴 안에서 직접 계산한다.
            for (int x = 0; x < 64; x++) {
                int expected = 1;
                if (x >= 16 && x < 48 && y >= 15 && y < 51) {
                    int dx = x - 16;
                    int dy = y - 15;
                    int col = 4 * (dx / 4 + dy / 4) + dx % 4;
                    expected = 1 ^ sample(collective, col, dy % 4);
                }
                Check.equal(expected, sample(first, x, y), "Annex H MMR cell " + x + "," + y);
                Check.equal(expected, sample(second, x, y), "Annex H arithmetic cell " + x + "," + y);
            }
        }
    }

    /** Checks signed fractional placement, a nonzero vertical vector, arithmetic skipping and an overlapping XOR grid. / 부호 있는 소수 배치, 0이 아닌 세로 벡터, 산술 생략과 중첩 XOR 격자를 확인한다.
     * @throws IOException on unexpected decode errors / 예상 밖 디코딩 오류 시
     */
    public void testTiltedGridSkipAndXor() throws IOException {
        byte[] dictionary = segment(2, 16, 1, PdfJpxTileSamplesTest.hex(TWO_PATTERNS));
        byte[] image = header(4, 4, 0, 0, "ac" + TILTED_GRID + "1b7fffac");
        byte[] decoded = PdfJbig2Test.decode(4, 4, dictionary, segment(3, 23, 1, image, 2));
        byte[] expected = PdfJpxTileSamplesTest.hex("6f1fcfaf");
        // 외부 비트별 계산으로 준비한 결과에서 행마다 클립과 겹침을 확인한다.
        for (int y = 0; y < expected.length; y++) {
            Check.equal(expected[y], decoded[y], "tilted halftone row " + y);
        }
    }

    /** Checks invalid flags and oversized grid coordinates before allocating the planes. / 평면을 할당하기 전에 잘못된 플래그와 과대한 격자 크기를 확인한다.
     * @throws IOException on unexpected stream errors / 예상 밖 스트림 오류 시
     */
    public void testBadHalftoneHeader() throws IOException {
        reject("09" + TILTED_GRID, "MMR halftone flags");
        reject("70" + TILTED_GRID, "combination operator");
        reject("00ffffffff" + TILTED_GRID.substring(8), "dimension");
    }

    /** Reads a high-bit-first sample from an eight-byte row. / 행당 8바이트인 상위 비트 우선 샘플을 읽는다.
     * @param bytes packed bitmap / 압축 비트맵
     * @param x pixel column / 화소 열
     * @param y pixel row / 화소 행
     * @return packed bit / 압축 비트
     */
    private static int sample(byte[] bytes, int x, int y) {
        return bytes[8 * y + (x >>> 3)] >>> (7 - (x & 7)) & 1;
    }

    /** Encodes a region header followed by the halftone data. / 영역 머리부와 이어지는 하프톤 데이터를 부호화한다.
     * @param width region width / 영역 너비
     * @param height region height / 영역 높이
     * @param x page column / 쪽 열
     * @param y page row / 쪽 행
     * @param suffix halftone flags, grid and encoded planes in hex / 16진수 하프톤 플래그, 격자, 부호화 평면
     * @return complete halftone segment payload / 완전한 하프톤 세그먼트 본문
     * @throws IOException on fixture encoding errors / 시험 자료 인코딩 오류 시
     */
    private static byte[] header(int width, int height, int x, int y, String suffix) throws IOException {
        return PdfJpxPacketRoutingTest.join(PdfJbig2PageTest.regionInformation(width, height, x, y, 0), PdfJpxTileSamplesTest.hex(suffix));
    }

    /** Wraps a standard short segment header. / 표준 짧은 세그먼트 머리부를 붙인다.
     * @param number segment identifier / 세그먼트 식별자
     * @param type segment type / 세그먼트 유형
     * @param page associated page / 연결한 쪽
     * @param data encoded payload / 부호화 본문
     * @param references referred segment identifiers / 참조한 세그먼트 식별자
     * @return complete segment / 완전한 세그먼트
     * @throws IOException on fixture encoding errors / 시험 자료 인코딩 오류 시
     */
    private static byte[] segment(int number, int type, int page, byte[] data, int... references) throws IOException {
        return PdfJbig2SegmentTest.segment(number, type, page, data, 1, references);
    }

    /** Checks an invalid halftone header. / 형식이 잘못된 하프톤 머리부를 확인한다.
     * @param body flags and grid fields / 플래그와 격자 필드
     * @param diagnostic expected error fragment / 기대 오류 조각
     * @throws IOException on unexpected stream errors / 예상 밖 스트림 오류 시
     */
    private static void reject(String body, String diagnostic) throws IOException {
        byte[] dictionary = segment(2, 16, 1, PdfJpxTileSamplesTest.hex(TWO_PATTERNS));
        byte[] halftone = segment(3, 23, 1, header(4, 4, 0, 0, body), 2);
        try {
            PdfJbig2Test.decode(4, 4, dictionary, halftone);
            Check.fail("Accepted malformed halftone header");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), diagnostic, "halftone diagnostic");
        }
    }
}
