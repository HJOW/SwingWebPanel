package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks JPEG XR high-pass scan directions and the separate or interleaved flexbits syntax.
 * JPEG XR 고역 탐색 방향과 분리·교차 플렉스비트 구문을 검증한다. */
public final class JpegXrHighpassReaderTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXrHighpassReaderTest() {
    }

    /** Checks the different raster positions of the first vertical and horizontal scan coefficients.
     * 수직·수평 탐색의 첫 계수가 놓이는 서로 다른 행 우선 위치를 확인한다.
     * @throws Exception on unexpected read failure / 예상하지 않은 읽기 오류 시 발생 */
    public void testScanOrientation() throws Exception {
        int[][] coefficients = new int[1][256];
        StringBuilder codes = new StringBuilder("1");
        // 첫 매크로블록은 패턴의 예측값으로 모든 하위 블록이 표시된다.
        for (int i = 0; i < 16; i++) {
            codes.append(" 00010 0");
        }
        new JpegXrHighpassReader(1, 1).read(JpegXrRunLevelTest.bits(codes.toString()), null, 0, 0, 0, JpegXrHighpassReader.TOP, coefficients);
        Check.equal(1, coefficients[0][1], "first vertical position");
        Check.equal(0, coefficients[0][4], "no horizontal coefficient in a vertical scan");
        new JpegXrHighpassReader(1, 1).read(JpegXrRunLevelTest.bits(codes.toString()), null, 0, 0, 0, JpegXrHighpassReader.NONE, coefficients);
        Check.equal(1, coefficients[0][4], "first horizontal position");
        Check.equal(0, coefficients[0][1], "no vertical coefficient in a horizontal scan");
    }

    /** Exercises more than one macroblock so that the flexbits model acquires a nonzero width.
     * 플렉스비트 모델에 0이 아닌 너비가 생기도록 매크로블록을 둘 이상 읽는다.
     * @throws Exception on unexpected read failure / 예상하지 않은 읽기 오류 시 발생 */
    public void testSeparateAndInterleavedFlexbits() throws Exception {
        int[][] values = new int[1][256];
        String mask = "01 00 1 00";
        StringBuilder flexBits = new StringBuilder("11");
        // 첫 계수의 음수 보정 비트와 나머지 0 값을 구성한다.
        for (int i = 1; i < 16 * 15; i++) {
            flexBits.append('0');
        }
        JpegXrHighpassReader frequency = primedReader(values);
        JpegXrBits refinement = JpegXrRunLevelTest.bits(flexBits.toString());
        frequency.read(JpegXrRunLevelTest.bits(mask), refinement, 0, 0, 1, JpegXrHighpassReader.NONE, values);
        Check.equal(-1, values[0][4], "a previously zero VLC coefficient takes its own sign");
        Check.equal(241L, refinement.bitPosition(), "separate flexbits are read for all subblocks");
        JpegXrHighpassReader spatial = primedReader(values);
        JpegXrBits interleaved = JpegXrRunLevelTest.bits(mask + " " + flexBits);
        spatial.read(interleaved, interleaved, 0, 0, 1, JpegXrHighpassReader.NONE, values);
        Check.equal(-1, values[0][4], "shared packet supplies the same coefficient");
        Check.equal(248L, interleaved.bitPosition(), "all fields were consumed in block order");
        try {
            primedReader(values).read(JpegXrRunLevelTest.bits(mask), JpegXrRunLevelTest.bits("1"),
                    0, 0, 1, JpegXrHighpassReader.NONE, values);
            Check.fail("truncated flexbits accepted");
        } catch (MediaException damaged) {
            Check.equal(MediaException.Kind.CORRUPT, damaged.getKind(), "truncated refinement status");
        }
    }

    /** Checks that trimming preserves the magnitude and sign of the retained refinement bits.
     * 절삭 후에도 남겨 둔 보정 비트의 크기와 부호가 유지되는지 확인한다.
     * @throws Exception on unexpected read failure / 예상하지 않은 읽기 오류 시 발생 */
    public void testTrimmedRefinement() throws Exception {
        int[] values = new int[16];
        values[4] = -2;
        values[8] = 1;
        JpegXrBits packet = JpegXrRunLevelTest.bits("10 01 11 1 00 00 00 00 00 00 00 00 00 00 00 00");
        JpegXrCoefficientModel.refine(packet, values, 0, 3, 1);
        Check.equal(-20, values[4], "negative prefix retains its sign");
        Check.equal(10, values[8], "positive prefix and retained bit");
        Check.equal(-6, values[12], "sign explicitly follows a flex-only coefficient");
        Check.equal(31L, packet.bitPosition(), "trim reduces the width by one bit per coefficient");
    }

    /** Reads a dense initial macroblock to increase the refinement width of the next block.
     * 조밀한 첫 매크로블록을 읽어 다음 블록의 보정 비트 너비를 늘린다.
     * @param values scratch coefficient array / 임시 계수 배열
     * @return reader positioned after the first macroblock / 첫 매크로블록을 읽은 복호 객체
     * @throws Exception on unexpected read failure / 예상하지 않은 읽기 오류 시 발생 */
    private static JpegXrHighpassReader primedReader(int[][] values) throws Exception {
        StringBuilder codes = new StringBuilder("1");
        // 각 하위 블록의 AC 계수 열다섯 개를 모두 1로 채운다.
        for (int i = 0; i < 16; i++) {
            codes.append(" 010 0");
            // 일반 기호와 끝에서 두 번째 기호에 같은 연속 코드를 사용한다.
            for (int j = 0; j < 13; j++) {
                codes.append(" 10 0");
            }
            codes.append(" 0 0");
        }
        JpegXrHighpassReader reader = new JpegXrHighpassReader(1, 1);
        reader.read(JpegXrRunLevelTest.bits(codes.toString()), null, 0, 0, 0, JpegXrHighpassReader.NONE, values);
        Check.equal(1, values[0][255], "last coefficient of the dense macroblock");
        return reader;
    }
}
