package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks DC coefficient parsing and prediction on independent and synthetic image streams.
 * 독립 영상과 합성 스트림에서 DC 계수 해석과 예측을 검증한다. */
public final class JpegXrDcReaderTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXrDcReaderTest() {
    }

    /** Checks WIC's four-macroblock DC-only packet and the restored coefficients. / WIC의 매크로블록 4개 DC 전용 패킷과 복원 계수를 확인한다.
     * @throws Exception on loading or parsing failure / 로드 또는 해석 실패 시 발생 */
    public void testWindowsDcOnlyPacket() throws Exception {
        JpegXrCodestream stream = grayDc();
        Check.equal(1, stream.primary.bands, "DC-only frequency stream");
        JpegXrBits packet = stream.packet(0);
        JpegXrTileHeader.read(packet, stream, JpegXrTileHeader.DC);
        JpegXrDcCoding reader = new JpegXrDcCoding(stream.primary.components, stream.primary.color);
        int[][] rows = { { 0 }, { 0 }, { 0 }, { 0 } };
        int[] residuals = new int[rows.length];
        // 2×2 타일의 DC 비트를 매크로블록 순서로 읽는다.
        for (int i = 0; i < rows.length; i++) {
            reader.readMacroblock(packet, rows[i], i & 1, 2);
            residuals[i] = rows[i][0];
        }
        Check.isTrue(Arrays.equals(new int[] { -462, 296, 461, 605 }, residuals), "signed residuals from the WIC DC packet");
        Check.equal(0L, packet.remainingBytes(), "DC packet was consumed");
        Check.equal(JpegXrDcPrediction.NONE, JpegXrDcPrediction.restore(rows[0], null, null, null, 0), "tile origin");
        Check.equal(JpegXrDcPrediction.LEFT, JpegXrDcPrediction.restore(rows[1], rows[0], null, null, 0), "top edge");
        Check.equal(JpegXrDcPrediction.TOP, JpegXrDcPrediction.restore(rows[2], null, rows[0], null, 0), "left edge");
        Check.equal(JpegXrDcPrediction.BOTH, JpegXrDcPrediction.restore(rows[3], rows[2], rows[1], rows[0], 0), "interior predictor");
        Check.equal(-166, rows[1][0], "top-right DC coefficient");
        Check.equal(-1, rows[2][0], "bottom-left DC coefficient");
        Check.equal(521, rows[3][0], "bottom-right DC coefficient");
    }

    /** Checks the escape VLC, sign, refinement growth and the switch to the second prefix table. / 이스케이프, 부호, 추가 비트 증가 및 두 번째 접두 표 전환을 검증한다.
     * @throws Exception on loading or parsing failure / 로드 또는 해석 실패 시 발생 */
    public void testEscapedResidualAndAdaptivePrefix() throws Exception {
        JpegXrPlaneHeader plane = grayDc().primary;
        JpegXrDcCoding reader = new JpegXrDcCoding(plane.components, plane.color);
        int[] value = { 0 };
        reader.readMacroblock(bits("10000100000010000000111"), value, 0, 1);
        Check.equal(-4867, value[0], "escape magnitude, refinement and negative sign");

        reader = new JpegXrDcCoding(plane.components, plane.color);
        StringBuilder input = new StringBuilder();
        // 아홉 양의 계수로 표 전환 임계값을 넘고 열 번째 계수에는 두 번째 표의 접두 부호를 쓴다.
        for (int i = 0; i < 10; i++) {
            input.append(i == 9 ? "11" : "101");
            int refinement = Math.min(8 + i, 15);
            // 보정 비트 수만큼 0을 덧붙인다.
            for (int j = 0; j < refinement; j++) {
                input.append('0');
            }
            input.append(i == 9 ? '1' : '0');
        }
        JpegXrBits sequence = bits(input.toString());
        // 준비한 매크로블록 아홉 개를 차례로 읽는다.
        for (int i = 0; i < 9; i++) {
            reader.readMacroblock(sequence, value, 0, 1);
            Check.equal(1 << Math.min(8 + i, 15), value[0], "adapted refinement width");
        }
        reader.readMacroblock(sequence, value, 0, 1);
        Check.equal(-32768, value[0], "second prefix table after adaptation");
    }

    /** Checks the jointly coded YUV presence flags and rounded subsampled chroma prediction. / 공동 YUV 존재 플래그와 서브샘플링 색차의 평균 올림을 확인한다.
     * @throws Exception on reading or parsing failure / 읽기 또는 해석 실패 시 발생 */
    public void testYuvPresenceAndPrediction() throws Exception {
        byte[] file = JpegXrContainerTest.fixture();
        JpegXrContainer container = JpegXrContainer.parse(file, DecodeLimits.DEFAULT);
        JpegXrPlaneHeader rgb = new JpegXrCodestream(file, container.image, DecodeLimits.DEFAULT).primary;
        int[] values = { 0, 0, 0 };
        new JpegXrDcCoding(rgb.components, rgb.color).readMacroblock(bits("0100100000001000000001101000001011"), values, 0, 1);
        Check.isTrue(Arrays.equals(new int[] { 257, -1, -261 }, values), "joint flags select only Y and V level VLCs");
        int[] residual = { 0, 0, 0 };
        int[] left = { 3, -2, 0 };
        int[] top = { 4, -1, 1 };
        Check.equal(JpegXrDcPrediction.BOTH, JpegXrDcPrediction.restore(residual, left, top, new int[] { 0, 0, 0 }, 1),
                "the interior neighbours select combined prediction");
        Check.isTrue(Arrays.equals(new int[] { 3, -1, 1 }, residual), "subsampled U and V round toward positive infinity");
    }

    /** Loads the independent grayscale DC-only stream. / 독립 회색 DC 전용 스트림을 읽는다.
     * @return parsed image stream / 해석한 영상 스트림
     * @throws Exception if fixture loading fails / 자료 읽기에 실패하면 발생 */
    private static JpegXrCodestream grayDc() throws Exception {
        byte[] data = JpegXrContainerTest.fixture("wic-gray-dc.wdp", 189);
        JpegXrContainer container = JpegXrContainer.parse(data, DecodeLimits.DEFAULT);
        return new JpegXrCodestream(data, container.image, DecodeLimits.DEFAULT);
    }

    /** Encodes a test pattern of text bits as a bounded input stream. / 시험 문자열의 비트 패턴을 한도가 있는 입력으로 부호화한다.
     * @param pattern zeros and ones in read order / 읽기 순서의 0과 1
     * @return readable bits / 읽을 비트 스트림
     * @throws MediaException if the stream range is invalid / 스트림 범위가 잘못되면 발생 */
    private static JpegXrBits bits(String pattern) throws MediaException {
        byte[] data = new byte[(pattern.length() + 7) / 8];
        // 상위 비트부터 문자열의 값을 바이트에 채운다.
        for (int i = 0; i < pattern.length(); i++) {
            data[i >>> 3] |= (pattern.charAt(i) - '0') << (7 - (i & 7));
        }
        return new JpegXrBits(data, new JpegXrContainer.Stream(0, data.length));
    }
}
