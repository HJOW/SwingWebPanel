package org.duckdns.hjow.swingwebpanel.tls13.crypto;

import java.util.Arrays;

/**
 * Polynomial sampling, encoding and ring arithmetic for FIPS 203.
 * Arrays hold 256 coefficients reduced to [0, q), either in coefficient order or in NTT order.
 * <p>
 * FIPS 203의 다항식 표본 추출, 바이트 부호화, 환 연산이다.
 * 배열은 [0, q)로 줄인 계수 256개를 계수 순서 또는 NTT 순서로 보관한다.
 */
final class MlKemPolynomial {

    /** Polynomial degree bound. / 다항식의 차수 상한이다. */
    static final int SIZE = 256;

    /** Byte length of a polynomial encoded at 12 bits per coefficient. / 계수당 12비트인 다항식의 바이트 길이다. */
    static final int ENCODED_SIZE = SIZE * 12 / 8;

    /** Prime field modulus. / 소수 체의 법이다. */
    private static final int Q = 3329;

    /** Fixed reciprocal for division by q on nonnegative operands below 2^32. / 2^32 미만의 음이 아닌 값에 쓰는 q의 고정 역수다. */
    private static final long RECIPROCAL = (1L << 32) / Q;

    /** Powers of 17 in bit-reversed exponent order for the NTT. / NTT에 쓰는 17의 거듭제곱을 지수의 비트 역순으로 보관한다. */
    private static final int[] ZETAS = zetas();

    /**
     * Prevents construction of the arithmetic utility.
     * <p>
     * 연산 도우미의 인스턴스 생성을 막는다.
     */
    private MlKemPolynomial() {
    }

    /**
     * Returns the twist factors for the transform and its inverse.
     * <p>
     * 변환과 역변환에 쓰는 계수 표를 반환한다.
     *
     * @return the 128 public twist factors / 공개 변환 계수 128개
     */
    private static int[] zetas() {
        int[] result = new int[128];
        int power = 1;
        // 17의 거듭제곱을 지수의 하위 7비트를 뒤집은 위치에 넣는다.
        for (int i = 0; i < result.length; i++) {
            result[Integer.reverse(i) >>> 25] = power;
            power = multiply(power, 17);
        }
        return result;
    }

    /**
     * Reduces a value in [0, 2q) with a single masked subtraction.
     * <p>
     * [0, 2q) 범위의 값을 마스크를 사용해 한 번 빼서 줄인다.
     *
     * @param value the unreduced value / 줄이기 전 값
     * @return the reduced value / 줄인 값
     */
    private static int reduceOnce(int value) {
        int difference = value - Q;
        return difference + ((difference >> 31) & Q);
    }

    /**
     * Divides by q with a fixed multiply, shift and one correction.
     * <p>
     * 고정된 곱셈, 시프트 및 한 번의 보정으로 q로 나눈다.
     *
     * @param value the nonnegative operand / 음이 아닌 피제수
     * @return the floor of value divided by q / 나눗셈의 버림 몫
     */
    private static int quotient(int value) {
        int estimate = (int) ((value * RECIPROCAL) >>> 32);
        int below = (value - estimate * Q - Q) >> 31;
        return estimate + (1 + below);
    }

    /**
     * Multiplies two reduced coefficients modulo q.
     * <p>
     * 줄인 계수 두 개를 곱하고 q를 법으로 줄인다.
     *
     * @param a the first coefficient / 첫 계수
     * @param b the second coefficient / 둘째 계수
     * @return their product modulo q / q를 법으로 한 곱
     */
    private static int multiply(int a, int b) {
        int product = a * b;
        return product - quotient(product) * Q;
    }

    /**
     * Adds the source polynomial to the target modulo q.
     * <p>
     * 대상 다항식에 원본 다항식을 q를 법으로 더한다.
     *
     * @param target the destination polynomial / 대상 다항식
     * @param source the polynomial to add / 더할 다항식
     */
    static void add(int[] target, int[] source) {
        // 대응하는 계수끼리 더해서 줄인다.
        for (int i = 0; i < SIZE; i++) {
            target[i] = reduceOnce(target[i] + source[i]);
        }
    }

    /**
     * Subtracts the source polynomial from the target modulo q.
     * <p>
     * 대상 다항식에서 원본 다항식을 q를 법으로 뺀다.
     *
     * @param target the destination polynomial / 대상 다항식
     * @param source the polynomial to subtract / 뺄 다항식
     */
    static void subtract(int[] target, int[] source) {
        // 대응하는 계수끼리 빼고 줄이기 전에 q를 더한다.
        for (int i = 0; i < SIZE; i++) {
            target[i] = reduceOnce(target[i] + Q - source[i]);
        }
    }

    /**
     * Transforms a polynomial to NTT order in place (FIPS 203, Algorithm 9).
     * <p>
     * 다항식을 제자리에서 NTT 순서로 변환한다(FIPS 203 알고리즘 9).
     *
     * @param values the coefficient array / 계수 배열
     */
    static void ntt(int[] values) {
        int nextZeta = 1;
        // 큰 간격에서 작은 간격으로 버터플라이를 적용한다.
        for (int span = 128; span >= 2; span /= 2) {
            // 블록마다 규격 순서의 공개 계수를 하나 쓴다.
            for (int start = 0; start < SIZE; start += 2 * span) {
                int zeta = ZETAS[nextZeta++];
                // 같은 블록의 버터플라이를 모두 계산한다.
                for (int i = start; i < start + span; i++) {
                    int t = multiply(zeta, values[i + span]);
                    values[i + span] = reduceOnce(values[i] + Q - t);
                    values[i] = reduceOnce(values[i] + t);
                }
            }
        }
    }

    /**
     * Transforms a polynomial back from NTT order in place (FIPS 203, Algorithm 10).
     * <p>
     * 다항식을 제자리에서 NTT 순서로부터 되돌린다(FIPS 203 알고리즘 10).
     *
     * @param values the NTT coefficient array / NTT 계수 배열
     */
    static void inverseNtt(int[] values) {
        int nextZeta = 127;
        // 작은 간격에서 큰 간격으로 역변환한다.
        for (int span = 2; span <= 128; span *= 2) {
            // 정방향과 반대로 공개 계수를 순회한다.
            for (int start = 0; start < SIZE; start += 2 * span) {
                int zeta = ZETAS[nextZeta--];
                // 같은 블록의 역방향 버터플라이를 계산한다.
                for (int i = start; i < start + span; i++) {
                    int t = values[i];
                    values[i] = reduceOnce(t + values[i + span]);
                    values[i + span] = multiply(zeta, reduceOnce(values[i + span] + Q - t));
                }
            }
        }
        // 모든 계수를 128의 곱셈 역원으로 정규화한다.
        for (int i = 0; i < SIZE; i++) {
            values[i] = multiply(values[i], 3303);
        }
    }

    /**
     * Adds the product of two NTT polynomials to an NTT accumulator.
     * <p>
     * NTT 다항식 두 개의 곱을 NTT 누산 다항식에 더한다.
     *
     * @param target the accumulator / 누산 다항식
     * @param left the first factor / 첫 다항식
     * @param right the second factor / 둘째 다항식
     */
    static void productAdd(int[] target, int[] left, int[] right) {
        // 짝을 이룬 계수로 x²-gamma 모듈러 곱을 계산한다.
        for (int i = 0; i < SIZE; i += 2) {
            int gamma = ZETAS[64 + i / 4];
            // 공개 위치의 홀짝에 따라 부호가 바뀐다.
            if ((i & 2) != 0) {
                gamma = Q - gamma;
            }
            int cross = multiply(left[i + 1], right[i + 1]);
            int even = reduceOnce(multiply(left[i], right[i]) + multiply(gamma, cross));
            int odd = reduceOnce(multiply(left[i], right[i + 1]) + multiply(left[i + 1], right[i]));
            target[i] = reduceOnce(target[i] + even);
            target[i + 1] = reduceOnce(target[i + 1] + odd);
        }
    }

    /**
     * Samples an NTT polynomial from public seed rho and two matrix indices.
     * <p>
     * 공개 씨앗 rho와 행렬의 두 인덱스로 NTT 다항식을 표본 추출한다.
     *
     * @param rho the matrix seed / 행렬 씨앗
     * @param column the matrix column / 행렬의 열
     * @param row the matrix row / 행렬의 행
     * @return the sampled NTT coefficients / 표본 추출한 NTT 계수
     */
    static int[] sampleMatrix(byte[] rho, int column, int row) {
        Keccak shake = Keccak.shake128(rho, new byte[] { (byte) column, (byte) row });
        byte[] block = new byte[168];
        int[] result = new int[SIZE];
        int count = 0;
        try {
            // 공개 입력에서 필요한 수의 계수가 나올 때까지 블록을 읽는다.
            while (count < SIZE) {
                shake.squeeze(block);
                // 세 바이트를 12비트 후보 두 개로 해석한다.
                for (int i = 0; i < block.length && count < SIZE; i += 3) {
                    int a = (block[i] & 255) | ((block[i + 1] & 15) << 8);
                    int b = ((block[i + 1] & 255) >>> 4) | ((block[i + 2] & 255) << 4);
                    // 공개 후보가 체의 원소 범위에 있을 때만 채택한다.
                    if (a < Q) {
                        result[count++] = a;
                    }
                    if (b < Q && count < SIZE) {
                        result[count++] = b;
                    }
                }
            }
            return result;
        } finally {
            shake.destroy();
        }
    }

    /**
     * Samples the centered binomial distribution with eta=2, used by both parameter sets.
     * <p>
     * 두 매개변수 집합에 쓰이는 eta=2의 중심 이항 분포에서 계수를 표본 추출한다.
     *
     * @param seed the sampling seed / 표본 추출 씨앗
     * @param nonce the polynomial counter / 다항식 순번
     * @return the reduced coefficients / 줄인 계수
     */
    static int[] sampleNoise(byte[] seed, int nonce) {
        byte[] random = Keccak.shake256(SIZE / 2, seed, new byte[] { (byte) nonce });
        int[] result = new int[SIZE];
        try {
            // 각 4비트 안에서 앞의 두 비트 합에서 뒤의 두 비트 합을 뺀다.
            for (int i = 0; i < SIZE; i++) {
                int bits = (random[i / 2] & 255) >>> (4 * (i % 2));
                int difference = (bits & 1) + ((bits >>> 1) & 1) - ((bits >>> 2) & 1) - ((bits >>> 3) & 1);
                result[i] = difference + ((difference >> 31) & Q);
            }
            return result;
        } finally {
            Arrays.fill(random, (byte) 0);
        }
    }

    /**
     * Encodes a polynomial, compressing first for widths below 12.
     * <p>
     * 다항식을 부호화한다. 폭이 12비트 미만이면 먼저 압축한다.
     *
     * @param polynomial the reduced coefficients / 줄인 계수
     * @param width the public bit width / 공개 비트 폭
     * @param out the destination bytes / 대상 바이트 배열
     * @param offset the offset in bytes / 바이트 배열 내 위치
     */
    static void encode(int[] polynomial, int width, byte[] out, int offset) {
        int mask = (1 << width) - 1;
        int buffer = 0;
        int bits = 0;
        // 공개 폭에 따라 같은 수의 계수를 비트열에 넣는다.
        for (int value : polynomial) {
            if (width < 12) {
                value = quotient((value << width) + Q / 2) & mask;
            }
            buffer |= value << bits;
            bits += width;
            // 완성된 바이트를 작은 비트부터 옮긴다.
            while (bits >= 8) {
                out[offset++] = (byte) buffer;
                buffer >>>= 8;
                bits -= 8;
            }
        }
    }

    /**
     * Decodes a polynomial, decompressing widths below 12.
     * <p>
     * 다항식을 해독한다. 폭이 12비트 미만이면 압축을 푼다.
     *
     * @param data the encoded polynomial / 부호화한 다항식
     * @param offset the offset in bytes / 바이트 배열 내 위치
     * @param width the public bit width / 공개 비트 폭
     * @return the reduced coefficients / 줄인 계수 배열
     */
    static int[] decode(byte[] data, int offset, int width) {
        int mask = (1 << width) - 1;
        int[] values = new int[SIZE];
        int buffer = 0;
        int bits = 0;
        // 공개 폭으로 계수 256개를 차례로 읽는다.
        for (int i = 0; i < SIZE; i++) {
            // 다음 계수에 필요한 바이트가 버퍼에 찰 때까지 읽는다.
            while (bits < width) {
                buffer |= (data[offset++] & 255) << bits;
                bits += 8;
            }
            int packed = buffer & mask;
            // 공개 폭에 따라 체 원소 표현으로 되돌린다.
            values[i] = width == 12 ? reduceOnce(packed) : (Q * packed + (1 << (width - 1))) >>> width;
            buffer >>>= width;
            bits -= width;
        }
        return values;
    }
}
