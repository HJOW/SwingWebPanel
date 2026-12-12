package org.duckdns.hjow.swingwebpanel.video.vp8;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8BoolDecoder;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks the ordering of the VP8 motion magnitude and sign bits. / VP8 움직임 크기와 부호 읽기 순서를 검증한다. */
public final class Vp8MotionVectorTest {
    /** Creates the test suite. / 시험 모음을 만든다. */
    public Vp8MotionVectorTest() {
    }

    /** A zero row leaves the next bit for the short negative column. / 세로 성분이 0이면 다음 비트를 짧은 음수 가로 성분이 사용한다. */
    public void testZeroAndShortSignedComponent() {
        // 0의 부호 비트를 생략한 분기열 0000 01101을 각 확률 128로 부호화했다.
        check(new byte[] { 6, (byte) 192, 0, 0 }, 0, -12);
    }

    /** A long magnitude below sixteen implies its third bit. / 16 미만의 긴 크기는 3번 비트가 암시된다. */
    public void testImplicitBitAndMaximumMagnitude() {
        // 부호화 전 분기열은 1 110 000000 0과 1 111 111111 1 1이다.
        check(new byte[] { (byte) 223, 95, (byte) 191, 2 }, 22, -2046);
    }

    /** Non-zero high bits make bit three explicit and precede the sign. / 높은 비트가 0이 아니면 명시적인 3번 비트 뒤에 부호가 온다. */
    public void testExplicitHighMagnitudeBitOrder() {
        // 부호화 전 분기열 1 101 101010 1 1은 -685, 뒤의 0 111 0은 +7이다.
        check(new byte[] { (byte) 218, 1, (byte) 209, (byte) 128 }, -1370, 14);
    }

    /** Reads two components from a known arithmetic interval. / 확인한 산술 구간에서 성분 두 개를 읽는다.
     * @param data encoded vector decisions / 부호화한 벡터 결정
     * @param row expected vertical displacement / 기대 세로 변위
     * @param column expected horizontal displacement / 기대 가로 변위 */
    private static void check(byte[] data, int row, int column) {
        int[] context = new int[19];
        Arrays.fill(context, 128);
        Vp8BoolDecoder reader = new Vp8BoolDecoder(data, 0, data.length);
        Vp8MotionVector result = Vp8MotionVector.read(reader, new int[][] { context, context });
        Check.equal(row, result.row, "vertical component in eighth-pixels");
        Check.equal(column, result.column, "horizontal component in eighth-pixels");
        Check.isTrue(!reader.isOverrun(), "vector is contained in the encoded bytes");
    }
}
