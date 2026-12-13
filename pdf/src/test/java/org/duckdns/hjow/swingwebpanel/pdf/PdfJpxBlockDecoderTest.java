package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks JPEG 2000 arithmetic coefficient decoding. / JPEG 2000 산술 계수 디코딩을 검사한다. */
public final class PdfJpxBlockDecoderTest {
    /** Reversible OpenJPEG 2.5.4 packet for one 3 by 5 tile with no wavelet decompositions. / 웨이블릿 분해가 없는 3×5 타일의 가역 OpenJPEG 2.5.4 패킷. */
    private static final byte[] PACKET = { (byte) 0xDF, (byte) 0x80, 0x60, 0x07, 0x53, 0x14, (byte) 0xEA,
        (byte) 0xE2, (byte) 0x9B, (byte) 0xB6, (byte) 0x99, (byte) 0xFF, 0x49, (byte) 0xB3, (byte) 0xDB };
    /** Same image coded with bypass, reset and segmentation symbols enabled. / 같은 이미지를 우회·재설정·세그먼트 표시를 켜고 부호화한 패킷. */
    private static final byte[] CODED_MODES = { (byte) 0xDF, (byte) 0x80, (byte) 0xA2, 0x24, 0x48, (byte) 0x91,
        0x07, 0x4C, 0x3F, (byte) 0xD3, (byte) 0xCC, (byte) 0x8A, (byte) 0xAA, (byte) 0xB2, (byte) 0xFF, 0x3F,
        0x00, 0x5E, (byte) 0xBF, 0x00, 0x58, (byte) 0xBF, 0x00, 0x1A, (byte) 0xBF, 0x18, 0x2C, (byte) 0xBF };
    /** Same image with all six Part 1 coding style flags enabled. / Part 1의 여섯 부호화 플래그를 모두 켠 같은 이미지의 패킷. */
    private static final byte[] PREDICTABLE = { (byte) 0xDF, (byte) 0x81, 0x22, (byte) 0x89, 0x24, (byte) 0x92, 0x49,
        0x24, (byte) 0x92, (byte) 0x89, 0x07, 0x4A, 0x23, (byte) 0x90, 0x00, 0x10, (byte) 0x85, 0x4E, 0x21, 0x70,
        (byte) 0xA6, 0x18, (byte) 0xB6, 0x00, 0x5E, (byte) 0xB6, 0x00, 0x58, (byte) 0xB6, 0x00, 0x1A,
        (byte) 0xB6, 0x18, 0x2A, 0x58, (byte) 0xB6 };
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
        verify(PdfJpxBlockDecoder.decode(block, 9, 0, 0));
    }

    /** Exercises the combined raw bypass, probability resets and cleanup symbols. / 원시 비트 우회와 확률 재설정 및 정리 패스 표시를 함께 검사한다.
     * @throws IOException when reading the fixture fails / 시험 자료를 읽지 못했을 때
     */
    public void testOpenJpegBypassResetAndSegmentation() throws IOException {
        PdfJpxPackets.Block mixed = block(3, 5, CODED_MODES, 35);
        verify(PdfJpxBlockDecoder.decode(mixed, 9, 0, 35));
        try {
            PdfJpxBlockDecoder.decode(block(3, 5, PACKET), 9, 0, 32);
            Check.fail("Accepted a codeword with missing segmentation symbols");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "segmentation symbol", "bad segmentation diagnostic");
        }
    }

    /** Checks literal bits, mandatory stuffing and virtual extension at a segment end. / 원시 비트, 의무 채움과 세그먼트 끝의 가상 바이트를 검사한다.
     * @throws PdfException on unexpected raw bit decoding errors / 예상 밖 원시 비트 복원 오류 시
     */
    public void testRawByteStuffingAndExtension() throws PdfException {
        PdfJpxRawDecoder decoder = new PdfJpxRawDecoder(new byte[] { (byte) 255, 0x2A, 0 });
        Check.equal(255, bits(decoder, 8), "first byte's eight literal bits");
        Check.equal(0x2A, bits(decoder, 7), "stuffed zero excluded from the second byte");
        Check.equal(0, bits(decoder, 8), "third byte has eight usable bits again");
        Check.equal(255, bits(decoder, 8), "virtual ones follow a truncated raw codeword");
        try {
            PdfJpxRawDecoder invalid = new PdfJpxRawDecoder(new byte[] { (byte) 255, (byte) 128 });
            bits(invalid, 9);
            Check.fail("Accepted a nonzero raw stuffed bit");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "raw codeword stuffing", "raw bit stuffing diagnostic");
        }
    }

    /** Checks predictable raw and MQ termination with full and incomplete quality data. / 전체 및 불완전 품질 데이터에서 원시·MQ 예측 가능 종료를 검사한다.
     * @throws IOException if valid fixtures cannot be read / 유효한 시험 자료를 읽지 못했을 때
     */
    public void testPredictableTermination() throws IOException {
        verify(PdfJpxBlockDecoder.decode(block(3, 5, PREDICTABLE, 63), 9, 0, 63));
        PdfJpxRawDecoder partial = new PdfJpxRawDecoder(new byte[] { (byte) 0xAA });
        Check.equal(5, bits(partial, 3), "three useful bits before padding");
        partial.verifyTermination();
        PdfJpxRawDecoder stuffed = new PdfJpxRawDecoder(new byte[] { (byte) 255, 0x2A });
        Check.equal(255, bits(stuffed, 8), "padding follows a final FF");
        stuffed.verifyTermination();
        rejectRawEnd(new byte[] { (byte) 0xAB }, 3);
        rejectRawEnd(new byte[] { (byte) 255 }, 8);
        rejectRawEnd(new byte[0], 1);
        PdfJpxPackets.Block open = block(1, 1, new byte[] { (byte) 0xE5, 0, 0, 0, 0, 0 }, 16);
        Check.equal(1, PdfJpxBlockDecoder.decode(open, 4, 0, 16).length, "mid-segment cutoff does not require termination");
        try {
            PdfJpxBlockDecoder.decode(open, 1, 0, 16);
            Check.fail("Accepted unread bytes after final predictable MQ pass");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "predictable MQ termination", "arithmetic byte boundary");
        }
    }

    /** Restores mixed ROI and background samples and handles shifts beyond a machine word. / 섞인 ROI·배경 샘플을 복원하고 기계 워드보다 큰 이동량을 처리한다.
     * @throws IOException if valid fixtures cannot be read / 유효한 시험 자료를 읽지 못했을 때
     */
    public void testMaxshiftCoefficientReconstruction() throws IOException {
        byte[] packet = { (byte) 0xCF, (byte) 0xB4, 0x20, 0x11, (byte) 0xED, (byte) 0xF6, (byte) 0xBF, 0x6C, 0x17, (byte) 0xF3, 0x5A };
        long[] mixed = PdfJpxBlockDecoder.decode(block(3, 3, packet), 5, 0, 0, 4);
        int[] expected = { 1, -2, 3, -5, 4, -1, 0, 7, -3 };
        // 일부만 16배로 이동된 표본에서 복원한 정수와 중점을 대조한다.
        for (int i = 0; i < expected.length; i++) {
            Check.equal(2 * expected[i] + Integer.signum(expected[i]), (int) mixed[i], "mixed ROI coefficient " + i);
        }
        verify(PdfJpxBlockDecoder.decode(block(3, 5, PACKET), 9, 0, 0, 255));
    }

    /** Checks rejection of malformed predictable raw padding. / 잘못된 원시 예측 가능 패딩을 거부하는지 검사한다.
     * @param data raw codeword bytes / 원시 부호어 바이트
     * @param decisions number of bits used by coding decisions / 부호화 결정에서 사용한 비트 수
     * @throws PdfException if reading the requested decisions fails unexpectedly / 요청한 결정을 읽는 중 예상 밖 오류 시
     */
    private static void rejectRawEnd(byte[] data, int decisions) throws PdfException {
        PdfJpxRawDecoder decoder = new PdfJpxRawDecoder(data);
        bits(decoder, decisions);
        try {
            decoder.verifyTermination();
            Check.fail("Accepted invalid predictable raw termination");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "predictable raw termination", "raw termination diagnostic");
        }
    }

    /** Reads a group of literal bits for a test assertion. / 시험 대조를 위해 원시 비트 열을 읽는다.
     * @param decoder bounded raw decoder / 구간을 제한한 원시 디코더
     * @param width number of bits to read / 읽을 비트 수
     * @return packed unsigned bits / 묶은 부호 없는 비트
     * @throws PdfException if the raw data is malformed / 원시 데이터가 잘못되었을 때
     */
    private static int bits(PdfJpxRawDecoder decoder, int width) throws PdfException {
        int value = 0;
        // 지정한 비트 수만 상위 비트부터 묶는다.
        for (int i = 0; i < width; i++) {
            value = (value << 1) | decoder.bit();
        }
        return value;
    }

    /** Compares the reconstructed values to the known reference tile. / 복원한 값과 알려진 참조 타일을 비교한다.
     * @param result decoded signed midpoints / 복원한 부호 있는 중점
     */
    private static void verify(long[] result) {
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
        return block(width, height, bytes, 0);
    }

    /** Reads the only block of a small band with specified coding flags. / 지정한 부호화 플래그를 사용해 작은 서브밴드의 블록 한 개를 읽는다.
     * @param width tile width / 타일 너비
     * @param height tile height / 타일 높이
     * @param bytes encoded packet header and body / 인코딩한 패킷 머리부와 본문
     * @param style code-block style flags / 코드 블록 설정 플래그
     * @return code block described by the packet / 패킷에 기술된 코드 블록
     * @throws IOException on fixture construction or packet read failure / 시험 자료 생성 또는 패킷 읽기 실패 시
     */
    private static PdfJpxPackets.Block block(int width, int height, byte[] bytes, int style) throws IOException {
        PdfJpxContainer c = PdfJpxContainer.read(PdfJpxGeometryTest.sizStream(
                new int[] { width, height, 0, 0, width, height, 0, 0 }, new int[][] { { 7, 1, 1 } }));
        PdfJpxGeometry geometry = PdfJpxGeometry.read(c.codestream(), c);
        PdfJpxOptions options = new PdfJpxOptions(1);
        options.read(0xFF52, new PdfJpxCursor(new byte[] { 0, 0, 0, 1, 0, 0, 4, 4, (byte) style, 1 }));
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
