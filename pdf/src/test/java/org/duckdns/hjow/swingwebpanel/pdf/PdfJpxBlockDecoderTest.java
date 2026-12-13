package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks JPEG 2000 arithmetic coefficient decoding. / JPEG 2000 산술 계수 디코딩을 검사한다. */
public final class PdfJpxBlockDecoderTest {
    /** Reversible OpenJPEG 2.5.4 packet for one 3 by 5 tile with no wavelet decompositions. / 웨이블릿 분해가 없는 3×5 타일의 가역 OpenJPEG 2.5.4 패킷. */
    private static final byte[] PACKET = { (byte) 0xDF, (byte) 0x80, 0x60, 0x07, 0x53, 0x14, (byte) 0xEA,
        (byte) 0xE2, (byte) 0x9B, (byte) 0xB6, (byte) 0x99, (byte) 0xFF, 0x49, (byte) 0xB3, (byte) 0xDB };
    /** Original unsigned gray samples in row-major order. / 행 우선 순서의 원래 부호 없는 회색 샘플. */
    private static final int[] GRAY = { 128, 128, 128, 128, 160, 128, 0, 127, 255, 3, 128, 17, 200, 250, 128 };

    /** Creates the arithmetic coefficient tests. / 산술 계수 복원 시험을 만든다. */
    public PdfJpxBlockDecoderTest() {
    }

    /** Compares positive, negative and zero reconstructed midpoints to an independent encoded tile. / 독립 인코더의 타일에서 양수·음수·0인 복원 중점을 비교한다.
     * @throws IOException if sample decoding fails / 표본 디코딩에 실패했을 때
     */
    public void testOpenJpegCoefficientMidpoints() throws IOException {
        PdfJpxPackets.Block block = block(3, 5, PACKET);
        long[] result = PdfJpxBlockDecoder.decode(block, 9, 0, 0);
        Check.equal(GRAY.length, result.length, "decoded coefficient count");
        // DC 차이로 얻은 부호 있는 원래 계수와 그 중점을 비교한다.
        for (int i = 0; i < result.length; i++) {
            int expected = GRAY[i] - 128;
            Check.equal(2 * expected + Integer.signum(expected), (int) result[i], "fixed-point midpoint " + i);
        }
    }

    /** Rejects an impossible bit-plane budget and a physical marker inside a codeword. / 불가능한 비트 평면 수와 부호어에 포함된 실제 마커를 거부한다.
     * @throws IOException on unexpected fixture errors / 예상 밖 시험 자료 오류 시
     */
    public void testInvalidMagnitudeAndCodewordMarker() throws IOException {
        PdfJpxPackets.Block valid = block(3, 5, PACKET);
        reject(valid, 1, "magnitude or pass count");
        PdfJpxPackets.Block badMarker = block(1, 1, new byte[] { (byte) 0xE2, (byte) 0xFF, (byte) 0x92 });
        reject(badMarker, 1, "Unexpected marker");
    }

    /** Checks the diagnostic for a malformed coefficient block. / 잘못된 계수 블록의 진단을 검사한다.
     * @param block code block with its stored byte ranges / 바이트 구간을 저장한 코드 블록
     * @param magnitudePlanes magnitude planes of the test sub-band / 시험 서브밴드의 크기 평면 수
     * @param message expected diagnostic fragment / 기대 진단 일부
     */
    private static void reject(PdfJpxPackets.Block block, int magnitudePlanes, String message) {
        try {
            PdfJpxBlockDecoder.decode(block, magnitudePlanes, 0, 0);
            Check.fail("Accepted an invalid JPEG 2000 codeword");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), message, "codeword diagnostic");
        }
    }

    /** Reads the only block in a small LL band. / 작은 LL 서브밴드에서 블록 하나를 읽는다.
     * @param width tile width / 타일 너비
     * @param height tile height / 타일 높이
     * @param bytes encoded packet header and body / 인코딩한 패킷 머리부와 본문
     * @return code block configured by the packet / 패킷에서 구성한 코드 블록
     * @throws IOException on fixture or packet read failures / 시험 자료 또는 패킷 읽기 실패 시
     */
    private static PdfJpxPackets.Block block(int width, int height, byte[] bytes) throws IOException {
        PdfJpxContainer c = PdfJpxContainer.read(PdfJpxGeometryTest.sizStream(
                new int[] { width, height, 0, 0, width, height, 0, 0 }, new int[][] { { 7, 1, 1 } }));
        PdfJpxGeometry geometry = PdfJpxGeometry.read(c.codestream(), c);
        PdfJpxOptions options = new PdfJpxOptions(1);
        options.read(0xFF52, new PdfJpxCursor(new byte[] { 0, 0, 0, 1, 0, 0, 4, 4, 0, 1 }));
        options.read(0xFF5C, new PdfJpxCursor(new byte[] { 0x40, 0x40 }));
        PdfJpxOptions.Effective effective = options.resolve(null);
        PdfJpxPacketGrid grid = new PdfJpxPacketGrid(geometry, 0, effective);
        PdfJpxProgression order = new PdfJpxProgression(grid, effective.coding);
        PdfJpxPackets packets = new PdfJpxPackets(grid, effective);
        PdfJpxCursor input = new PdfJpxCursor(bytes);
        packets.header(input, order.precinct(0), 0).consume(input);
        return packets.precincts[0][0].blocks[0];
    }
}
