package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies the grayscale coded-block pattern on independent and synthetic JPEG XR packets.
 * 독립 및 합성 JPEG XR 패킷의 회색 부호화 블록 패턴을 검증한다. */
public final class JpegXrHighpassPatternTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXrHighpassPatternTest() {
    }

    /** Checks the first macroblock's actual non-flat blocks in a WIC high-pass packet.
     * WIC 고역 패킷의 첫 매크로블록에서 실제로 균일하지 않은 블록을 확인한다.
     * @throws Exception on reading or parsing failure / 읽기 또는 해석 실패 시 발생 */
    public void testWindowsHighpassPattern() throws Exception {
        byte[] contents = JpegXrContainerTest.fixture("wic-gray-full-freq.wdp", 976);
        JpegXrContainer container = JpegXrContainer.parse(contents, DecodeLimits.DEFAULT);
        JpegXrCodestream stream = new JpegXrCodestream(contents, container.image, DecodeLimits.DEFAULT);
        JpegXrBits hp = stream.packet(JpegXrTileHeader.HIGHPASS);
        JpegXrTileHeader quantizers = JpegXrTileHeader.read(hp, stream, JpegXrTileHeader.HIGHPASS);
        Check.equal(0, quantizers.primary.highpass.readIndex(hp), "WIC uses one high-pass quantizer");
        JpegXrHighpassPattern patterns = new JpegXrHighpassPattern(3, 1);
        Check.equal(0x6BD6, read(patterns, hp, 0, 0), "only the varied source subblocks carry high-pass coefficients");
    }

    /** Checks tile-edge prediction, direct masks for sparse patterns and inverted masks for dense patterns.
     * 타일 경계 예측, 성긴 패턴의 직접 마스크와 조밀한 패턴의 반전 마스크를 검증한다.
     * @throws Exception on reading failure / 읽기 실패 시 발생 */
    public void testPredictionModes() throws Exception {
        JpegXrHighpassPattern dense = new JpegXrHighpassPattern(2, 1);
        Check.equal(0xFFFF, read(dense, JpegXrRunLevelTest.bits("1"), 0, 0), "tile corner seed");
        Check.equal(0xFFFF, read(dense, JpegXrRunLevelTest.bits("1"), 1, 0), "first row seed from the left macroblock");
        Check.equal(0xFFF0, read(dense, JpegXrRunLevelTest.bits("01 00 0001"), 0, 1), "dense model inverts the residual");
        JpegXrHighpassPattern upper = new JpegXrHighpassPattern(1, 1);
        Check.equal(0xFFFF, read(upper, JpegXrRunLevelTest.bits("1"), 0, 0), "tile corner seed");
        Check.equal(0xFFFF, read(upper, JpegXrRunLevelTest.bits("1"), 0, 1), "first column seed from the preceding row");
        JpegXrHighpassPattern sparse = new JpegXrHighpassPattern(2, 1);
        Check.equal(0, read(sparse, JpegXrRunLevelTest.bits("01 00 1 00"), 0, 0), "corner seed cancelled by residual");
        Check.equal(0x0C00, read(sparse, JpegXrRunLevelTest.bits("01 10 01 1"), 1, 0), "sparse model uses the two-subblock residual");
        Check.equal(0x5005, read(sparse, JpegXrRunLevelTest.bits("001 101 001 00 001 00"), 0, 1), "two groups select their subblocks");
    }

    /** Checks that group and subblock prefix statistics adapt independently. / 그룹과 하위 블록의 접두 표 통계가 독립적으로 적응하는지 검증한다.
     * @throws Exception on reading failure / 읽기 실패 시 발생 */
    public void testAdaptiveCounts() throws Exception {
        JpegXrHighpassPattern reader = new JpegXrHighpassPattern(1, 1);
        // 하위 블록 기호는 행마다 네 번 관측되고 그룹 기호는 한 번 관측된다.
        for (int y = 0; y < 10; y++) {
            String group = y < 9 ? "0001 " : "011 ";
            String subblocks = y < 3 ? "0001 0001 0001 0001" : "011 011 011 011";
            JpegXrBits packet = JpegXrRunLevelTest.bits(group + subblocks);
            read(reader, packet, 0, y);
            Check.equal((long) (group + subblocks).replace(" ", "").length(), packet.bitPosition(), "adapted count prefixes");
        }
    }

    /** Reads the single mask of a grayscale tile. / 회색 타일의 마스크 하나를 읽는다.
     * @param reader pattern reader / 패턴 읽기 객체
     * @param bits coded pattern bits / 부호화 패턴 비트
     * @param x macroblock column / 매크로블록 열
     * @param y macroblock row / 매크로블록 행
     * @return decoded coded-block mask / 복호한 부호화 블록 마스크
     * @throws Exception on read failure / 읽기 실패 시 발생 */
    private static int read(JpegXrHighpassPattern reader, JpegXrBits bits, int x, int y) throws Exception {
        int[] mask = new int[1];
        reader.read(bits, x, y, mask);
        return mask[0];
    }
}
