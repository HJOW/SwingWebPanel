package org.duckdns.hjow.swingwebpanel.video.vp9;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.video.vp9.Vp9TransformCoefficients.Type;

/** Fixed-point VP9 inverse DCT and ADST. / 고정소수점 VP9 역 DCT와 역 ADST. */
final class Vp9InverseTransform {

    /** Quarter-wave cosine table in units of 1/16384. / 1/16384 단위의 사분면 코사인 표. */
    private static final int[] COS = {
        16384, 16364, 16305, 16207, 16069, 15893, 15679, 15426, 15137, 14811, 14449, 14053, 13623, 13160, 12665, 12140,
        11585, 11003, 10394, 9760, 9102, 8423, 7723, 7005, 6270, 5520, 4756, 3981, 3196, 2404, 1606, 804, 0
    };

    /** Scratch space for the current one-dimensional transform. / 현재 1차원 변환의 임시 공간. */
    private final int[] t = new int[32];
    /** Scratch copy used by transform permutations. / 변환 순열에 쓰는 임시 복사본. */
    private final int[] copy = new int[32];
    /** ADST butterfly results before the additions and rounding. / 덧셈과 반올림 전의 ADST 버터플라이 결과. */
    private final long[] s = new long[16];

    /** Creates reusable scratch space for a single worker. / 작업 스레드 하나에서 재사용할 임시 공간을 만든다. */
    Vp9InverseTransform() {
    }

    /** Applies dequantization and the two inverse transform passes in place.
     * 역양자화와 두 역변환 패스를 제자리에서 적용한다.
     * @param coefficients quantized coefficients replaced with spatial residuals / 공간 잔차로 바뀌는 양자화 계수
     * @param size transform width (4, 8, 16 or 32) / 변환 너비(4, 8, 16 또는 32)
     * @param type row and column transform pair / 행과 열의 변환 쌍
     * @param dc the DC multiplier / DC 승수
     * @param ac the AC multiplier / AC 승수
     * @param depth sample bit depth / 표본 비트 깊이
     * @throws MediaException when a coefficient exceeds the allowed range / 계수가 허용 범위를 넘으면
     */
    void apply(int[] coefficients, int size, Type type, int dc, int ac, int depth) throws MediaException {
        int divisor = size == 32 ? 2 : 1;
        long limit = 1L << (depth + 7);
        for (int i = 0; i < coefficients.length; i++) { // DC와 AC 승수를 적용하고 음수를 포함해 0 쪽으로 나눈다.
            long dequantized = (long) coefficients[i] * (i == 0 ? dc : ac) / divisor;
            if (dequantized < -limit || dequantized >= limit) {
                throw new MediaException(MediaException.Kind.CORRUPT, "VP9 coefficient exceeds the dequantization range");
            }
            coefficients[i] = (int) dequantized;
        }
        int n = Integer.numberOfTrailingZeros(size);
        boolean rowAdst = type == Type.DCT_ADST || type == Type.ADST_ADST;
        boolean columnAdst = type == Type.ADST_DCT || type == Type.ADST_ADST;
        for (int row = 0; row < size; row++) { // 각 행을 먼저 역변환한다.
            System.arraycopy(coefficients, row * size, t, 0, size);
            axis(n, rowAdst);
            System.arraycopy(t, 0, coefficients, row * size, size);
        }
        int shift = Math.min(6, n + 2);
        for (int column = 0; column < size; column++) { // 행의 결과를 세로로 변환한 뒤 최종 자리수를 반올림한다.
            for (int row = 0; row < size; row++) {
                t[row] = coefficients[row * size + column];
            }
            axis(n, columnAdst);
            for (int row = 0; row < size; row++) { // 공간 잔차를 원래 위치에 쓴다.
                coefficients[row * size + column] = round(t[row], shift);
            }
        }
    }

    /** Picks a one-dimensional inverse transform. / 1차원 역변환을 선택한다.
     * @param n logarithm of the axis size / 축 길이의 로그2
     * @param adst whether the axis uses the sine transform / 축이 사인 변환을 사용하는지 여부
     */
    private void axis(int n, boolean adst) {
        if (adst) {
            if (n == 2) {
                adst4();
            } else {
                adst(n);
            }
            return;
        }
        int size = 1 << n;
        System.arraycopy(t, 0, copy, 0, size);
        for (int i = 0; i < size; i++) { // 역 DCT 입력을 비트 역순으로 배열한다.
            t[i] = copy[reverse(i, n)];
        }
        dct(n);
    }

    /** Recursively transforms the permuted even coefficients and combines the odd half.
     * 순열의 짝수 계수를 재귀 변환하고 홀수 절반을 합친다.
     * @param n logarithm of the axis size / 축 길이의 로그2
     */
    private void dct(int n) {
        int size = 1 << n;
        int half = size >> 1;
        int quarter = size >> 2;
        int eighth = size >> 3;
        if (n == 2) {
            rotate(0, 1, 16, true);
        } else {
            dct(n - 1);
        }
        for (int i = 0; i < quarter; i++) { // 홀수 계수 쌍을 비트 역순 각도로 회전한다.
            rotate(half + i, size - 1 - i, 32 - reverse(half + i, 5), false);
        }
        for (int i = 0; i < eighth; i++) { // 근접 쌍을 교차 합산한다.
            add(half + 4 * i, half + 4 * i + 1);
            add(half + 4 * i + 3, half + 4 * i + 2);
        }
        if (n == 5) {
            for (int i = 0; i < 2; i++) { // 32점에서만 필요한 중간 회전과 역순 합산을 적용한다.
                for (int j = 0; j < 2; j++) {
                    rotate(size - 2 - quarter * j - 4 * i, half + 1 + quarter * j + 4 * i, 28 - 16 * i + 56 * j, true);
                }
                for (int j = 0; j < 4; j++) { // 네 그룹을 서로 교차해 합산한다.
                    int a = half + eighth * j + i;
                    int b = half + quarter - 5 + eighth * j - i;
                    add((j & 1) == 0 ? a : b, (j & 1) == 0 ? b : a);
                }
            }
        }
        if (n >= 4) {
            for (int i = 0; i <= (n == 5 ? 1 : 0); i++) { // 16점과 32점의 추가 회전을 적용한다.
                rotate(size - n + 2 - i, half + n - 3 + i, 24, true);
                rotate(size - n + 2 - i - quarter, half + n - 3 + i + quarter, 72, true);
            }
            for (int i = 0; i <= 2 * n - 7; i++) { // 홀수 절반의 두 그룹을 서로 반대 방향으로 합산한다.
                add(half + i, half + quarter - 1 - i);
                add(size - 1 - i, half + quarter + i);
            }
        }
        for (int i = 0; i < eighth; i++) { // 중앙의 홀수 항을 45도 회전한다.
            rotate(size - eighth - 1 - i, half + eighth + i, 16, true);
        }
        for (int i = 0; i < half; i++) { // 짝수와 홀수 결과에서 최종 대칭 합·차를 만든다.
            add(i, size - 1 - i);
        }
    }

    /** Applies the four-point inverse sine transform. / 4점 역 사인 변환을 적용한다. */
    private void adst4() {
        long a = t[0];
        long b = t[1];
        long c = t[2];
        long d = t[3];
        long x = 5283 * a + 15212 * c + 9929 * d;
        long y = 9929 * a - 5283 * c - 15212 * d;
        long z = 13377 * b;
        t[0] = round(x + z, 14);
        t[1] = round(y + z, 14);
        t[2] = round(13377 * (a - c + d), 14);
        t[3] = round(x + y - z, 14);
    }

    /** Applies the eight- or sixteen-point inverse sine transform, including stage rounding.
     * 중간 반올림을 포함해 8점 또는 16점 역 사인 변환을 적용한다.
     * @param n logarithm of the axis size / 축 길이의 로그2
     */
    private void adst(int n) {
        int size = 1 << n;
        int half = size >> 1;
        int quarter = half >> 1;
        System.arraycopy(t, 0, copy, 0, size);
        for (int i = 0; i < half; i++) { // 홀수 입력은 뒤에서, 짝수 입력은 앞에서 읽어 회전한다.
            t[2 * i] = copy[size - 1 - 2 * i];
            t[2 * i + 1] = copy[2 * i];
            butterfly(2 * i, 2 * i + 1, 32 - 16 / size - (64 / size) * i, true);
        }
        for (int i = 0; i < half; i++) { // 첫 중간 단계의 합과 차를 반올림한다.
            sumRounded(i, half + i);
        }
        for (int i = 0; i < quarter; i++) { // 뒤쪽 절반을 두 번째 회전으로 바꾼다.
            int a = half + (n == 3 ? 3 * i : 2 * i);
            int b = half + 1 + (n == 3 ? i : 2 * i);
            butterfly(a, b, 32 - 64 / size - 16 * i, true);
        }
        for (int i = 0; i < quarter; i++) { // 두 번째 중간 합과 차를 반올림한다.
            sumRounded(half + i, half + quarter + i);
            add(i, quarter + i);
        }
        if (n == 4) {
            for (int group = 0; group < 2; group++) { // 16점의 각 반쪽에 공통 8점 하위 단계를 적용한다.
                int at = group * 8;
                butterfly(at + 4, at + 5, 24, true);
                butterfly(at + 7, at + 6, 8, true);
                sumRounded(at + 4, at + 6);
                sumRounded(at + 5, at + 7);
                add(at, at + 2);
                add(at + 1, at + 3);
                rotate(at + 2, at + 3, group == 0 ? 48 : 112, false);
                rotate(at + 6, at + 7, group == 0 ? 112 : 48, false);
            }
        } else {
            rotate(2, 3, 16, true);
            rotate(6, 7, 16, true);
        }
        System.arraycopy(t, 0, copy, 0, size);
        for (int i = 0; i < size; i++) { // 그레이 코드 역순으로 출력 위치를 바꾸고 규격상의 부호를 적용한다.
            int value = copy[reverse(i ^ (i >> 1), n)];
            t[i] = ((i & 1) != 0 && (n == 3 || i < 4 || i >= 12)) ? -value : value;
        }
    }

    /** Performs one cosine butterfly with 14-bit rounding. / 코사인 버터플라이에 14비트 반올림을 적용한다.
     * @param a first position / 첫 위치
     * @param b second position / 둘째 위치
     * @param angle angle in units of pi/64 / 파이/64 단위 각도
     * @param flip whether to exchange the outputs / 출력 교환 여부
     */
    private void rotate(int a, int b, int angle, boolean flip) {
        long x = (long) t[a] * cosine(angle) - (long) t[b] * cosine(angle - 32);
        long y = (long) t[a] * cosine(angle - 32) + (long) t[b] * cosine(angle);
        t[a] = round(flip ? y : x, 14);
        t[b] = round(flip ? x : y, 14);
    }

    /** Performs one cosine butterfly without intermediate rounding. / 중간 반올림 없이 코사인 버터플라이를 수행한다.
     * @param a first position / 첫 위치
     * @param b second position / 둘째 위치
     * @param angle angle in units of pi/64 / 파이/64 단위 각도
     * @param flip whether to exchange the outputs / 출력 교환 여부
     */
    private void butterfly(int a, int b, int angle, boolean flip) {
        long x = (long) t[a] * cosine(angle) - (long) t[b] * cosine(angle - 32);
        long y = (long) t[a] * cosine(angle - 32) + (long) t[b] * cosine(angle);
        s[a] = flip ? y : x;
        s[b] = flip ? x : y;
    }

    /** Combines full-precision sine results with one rounding. / 반올림 전 사인 결과를 합쳐 한 번 반올림한다.
     * @param a first position / 첫 위치
     * @param b second position / 둘째 위치
     */
    private void sumRounded(int a, int b) {
        t[a] = round(s[a] + s[b], 14);
        t[b] = round(s[a] - s[b], 14);
    }

    /** Forms an unscaled sum and difference. / 배율 조정 없는 합과 차를 만든다.
     * @param a first position / 첫 위치
     * @param b second position / 둘째 위치
     */
    private void add(int a, int b) {
        int x = t[a];
        t[a] = x + t[b];
        t[b] = x - t[b];
    }

    /** Looks up one cosine in the fixed-point table using its quadrant. / 사분면에 따라 고정소수점 코사인 값을 찾는다.
     * @param angle angle in units of pi/64 / 파이/64 단위 각도
     * @return signed cosine / 부호 있는 코사인
     */
    private static int cosine(int angle) {
        int a = angle & 127;
        if (a <= 32) {
            return COS[a];
        }
        if (a <= 64) {
            return -COS[64 - a];
        }
        return a <= 96 ? -COS[a - 64] : COS[128 - a];
    }

    /** Reverses the requested low bits. / 지정한 하위 비트의 순서를 뒤집는다.
     * @param value bit pattern / 비트열
     * @param count bit count / 비트 수
     * @return reversed index / 역순 번호
     */
    private static int reverse(int value, int count) {
        return Integer.reverse(value) >>> (32 - count);
    }

    /** Rounds a signed fixed-point value according to Round2. / Round2를 따라 부호 있는 고정소수점 값을 반올림한다.
     * @param value fixed-point value / 고정소수점 값
     * @param bits fractional bit count / 소수 비트 수
     * @return rounded integer / 반올림 정수
     */
    private static int round(long value, int bits) {
        return (int) ((value + (1L << (bits - 1))) >> bits);
    }
}
