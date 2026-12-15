package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

/** Integer inverse transform and quantizer scaling for JPEG XR (T.832 §§9.8.4 and 9.9.7).
 * T.832 9.8.4·9.9.7절에 따른 JPEG XR 정수 역변환과 양자화 배율. */
final class JpegXrInverse {
    /** Maps each incoming coefficient to its position before the inverse transform. / 입력 계수마다 역변환 직전 위치를 지정한다. */
    private static final int[] PERMUTATION = { 0, 8, 4, 13, 2, 15, 3, 14, 1, 12, 5, 9, 7, 11, 6, 10 };

    /** Creates no instances of the stateless transform. / 상태 없는 역변환의 객체를 만들지 않는다. */
    private JpegXrInverse() {
    }

    /** Returns the integer scaling factor for a quantizer. / 양자화 지수의 정수 배율을 반환한다.
     * @param index quantization index from 0 to 255 / 0부터 255까지의 양자화 지수
     * @param scaled whether sample scaling is active / 표본 크기 조정 적용 여부
     * @param shift additional unit shift for the component and band / 성분과 밴드별 추가 비트 시프트
     * @return positive multiplier / 양의 배율 */
    static int quantizer(int index, boolean scaled, int shift) {
        if (index == 0) {
            return 1;
        }
        int mantissa = 16 + (index & 15);
        int group = index >>> 4;
        if (scaled) {
            return index < 16 ? index << shift : mantissa << (group - 1 + shift);
        }
        if (index < 32) {
            return (index + 3) >>> 2;
        }
        if (index < 48) {
            return (mantissa + 1) >>> 1;
        }
        return mantissa << (group - 3);
    }

    /** Performs the inverse 4×4 transform in place using a reusable 16-element scratch buffer.
     * 재사용할 16원소 임시 배열로 4×4 역변환을 같은 배열에 수행한다.
     * @param coefficients input coefficients replaced with samples / 표본으로 바뀔 입력 계수
     * @param scratch separate temporary buffer, at least 16 elements / 별도 임시 배열. 원소 16개 이상 */
    static void inverse4x4(long[] coefficients, long[] scratch) {
        // 계수를 역변환 연산의 순서로 옮긴다.
        for (int i = 0; i < PERMUTATION.length; i++) {
            scratch[PERMUTATION[i]] = coefficients[i];
        }
        hadamard(scratch, 0, 1, 4, 5, 1);
        odd(scratch, 2, 3, 6, 7);
        odd(scratch, 8, 12, 9, 13);
        oddOdd(scratch, 10, 11, 14, 15);
        hadamard(scratch, 0, 3, 12, 15, 0);
        hadamard(scratch, 5, 6, 9, 10, 0);
        hadamard(scratch, 1, 2, 13, 14, 0);
        hadamard(scratch, 4, 7, 8, 11, 0);
        System.arraycopy(scratch, 0, coefficients, 0, 16);
    }

    /** Performs the first inverse transform on subsampled 2×2 or 2×4 chroma blocks (T.832 §9.9.2).
     * T.832 9.9.2절에 따라 서브샘플링한 2×2 또는 2×4 색차 블록에 첫 역변환을 적용한다.
     * @param coefficients raster input coefficients replaced with raster samples / 행 우선 표본으로 바꿀 행 우선 입력 계수
     * @param height number of block rows, two or four / 블록 행 개수. 2 또는 4. */
    static void inverseChroma(long[] coefficients, int height) {
        // YUV422의 위·아래 두 그룹의 DC를 먼저 역변환한다.
        if (height == 4) {
            coefficients[0] -= (coefficients[4] + 1) >> 1;
            coefficients[4] += coefficients[0];
        }
        hadamard(coefficients, 0, 1, 2, 3, 0);
        swap(coefficients, 1, 2);
        if (height == 4) {
            hadamard(coefficients, 4, 6, 5, 7, 0);
            swap(coefficients, 5, 6);
        }
    }

    /** Swaps two entries in the first-transform block. / 첫 역변환 블록에서 두 항목의 위치를 바꾼다.
     * @param values transform block / 역변환 블록
     * @param a first position / 첫 위치
     * @param b second position / 두 번째 위치 */
    private static void swap(long[] values, int a, int b) {
        long firstValue = values[a];
        values[a] = values[b];
        values[b] = firstValue;
    }

    /** Performs the rounded 2×2 inverse Hadamard step. / 반올림을 포함한 2×2 역 아다마르 단계를 적용한다.
     * @param values coefficients to update / 갱신할 계수
     * @param a first index / 첫 인덱스
     * @param b second index / 두 번째 인덱스
     * @param c third index / 세 번째 인덱스
     * @param d fourth index / 네 번째 인덱스
     * @param round rounding bit / 반올림 비트 */
    static void hadamard(long[] values, int a, int b, int c, int d, int round) {
        long sum = values[a] + values[d];
        long difference = values[b] - values[c];
        long mid = (sum - difference + round) >> 1;
        long outC = mid - values[d];
        long outD = mid - values[c];
        values[a] = sum - outD;
        values[b] = difference + outC;
        values[c] = outC;
        values[d] = outD;
    }

    /** Applies the inverse odd step to one transform quadrant. / 역변환 사분면 하나에 홀수 역단계를 적용한다.
     * @param values coefficients to update / 갱신할 계수
     * @param a first index / 첫 인덱스
     * @param b second index / 두 번째 인덱스
     * @param c third index / 세 번째 인덱스
     * @param d fourth index / 네 번째 인덱스 */
    private static void odd(long[] values, int a, int b, int c, int d) {
        long plus = values[b] + values[d];
        long minus = values[a] - values[c];
        long outD = values[d] - (plus >> 1);
        long outC = values[c] + ((minus + 1) >> 1);
        minus -= (3 * plus + 4) >> 3;
        plus += (3 * minus + 4) >> 3;
        outC -= (3 * outD + 4) >> 3;
        outD += (3 * outC + 4) >> 3;
        outC -= (plus + 1) >> 1;
        outD = ((minus + 1) >> 1) - outD;
        values[a] = minus - outD;
        values[b] = plus + outC;
        values[c] = outC;
        values[d] = outD;
    }

    /** Applies the inverse odd-odd step to the high-high transform quadrant. / 고역 사분면에 두 축의 홀수 역단계를 적용한다.
     * @param values coefficients to update / 갱신할 계수
     * @param a first index / 첫 인덱스
     * @param b second index / 두 번째 인덱스
     * @param c third index / 세 번째 인덱스
     * @param d fourth index / 네 번째 인덱스 */
    private static void oddOdd(long[] values, int a, int b, int c, int d) {
        long outD = values[d] + values[a];
        long outC = values[c] - values[b];
        long halfD = outD >> 1;
        long halfC = outC >> 1;
        long outA = values[a] - halfD;
        long outB = values[b] + halfC;
        outA -= (outB * 3 + 3) >> 3;
        outB += (outA * 3 + 3) >> 2;
        outA -= (outB * 3 + 4) >> 3;
        outB -= halfC;
        outA += halfD;
        values[a] = outA;
        values[b] = -outB;
        values[c] = -outC - outB;
        values[d] = outD - outA;
    }
}
