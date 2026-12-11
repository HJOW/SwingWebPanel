package org.duckdns.hjow.swingwebpanel.tls13.crypto;

/**
 * FIPS 204 ring operations for public ML-DSA verification data.
 * Coefficients are reduced to [0, q), and NTT multiplication is pointwise.
 * <p>
 * ML-DSA의 공개 검증 자료에 적용하는 FIPS 204 환 연산이다.
 * 계수는 [0, q)로 줄이며 NTT에서는 대응하는 계수끼리 곱한다.
 */
final class MlDsaPolynomial {

    /** Number of coefficients in a polynomial. / 다항식 하나의 계수 개수다. */
    static final int SIZE = 256;

    /** Prime field modulus for ML-DSA. / ML-DSA 소수 체의 법이다. */
    static final int Q = 8380417;

    /** Powers of the primitive root 1753 in bit-reversed order. / 원시근 1753의 거듭제곱을 비트 역순으로 둔 표다. */
    private static final int[] ZETAS = zetas();

    /**
     * Prevents construction of the arithmetic utility.
     * <p>
     * 연산 도우미는 인스턴스로 만들지 않는다.
     */
    private MlDsaPolynomial() {
    }

    /**
     * Builds the public twiddle factor table.
     * <p>
     * 공개 NTT 계수 표를 만든다.
     *
     * @return root powers in transform order / 변환 순서의 원시근 거듭제곱
     */
    private static int[] zetas() {
        int[] result = new int[SIZE];
        int power = 1;
        // 지수의 하위 8비트를 뒤집은 위치에 각각의 거듭제곱을 넣는다.
        for (int i = 0; i < SIZE; i++) {
            result[Integer.reverse(i) >>> 24] = power;
            power = (int) ((long) power * 1753 % Q);
        }
        return result;
    }

    /**
     * Converts a polynomial to NTT order in place.
     * <p>
     * 다항식을 제자리에서 NTT 순서로 변환한다.
     *
     * @param a the reduced coefficients / 줄인 계수
     */
    static void ntt(int[] a) {
        int next = 1;
        // 큰 간격에서 작은 간격으로 버터플라이를 적용한다.
        for (int span = SIZE / 2; span >= 1; span /= 2) {
            // 블록마다 FIPS 204 순서의 계수를 하나 쓴다.
            for (int start = 0; start < SIZE; start += 2 * span) {
                int zeta = ZETAS[next++];
                // 두 항의 합과 차를 각각 구한다.
                for (int i = start; i < start + span; i++) {
                    int t = (int) ((long) zeta * a[i + span] % Q);
                    a[i + span] = (a[i] + Q - t) % Q;
                    a[i] = (a[i] + t) % Q;
                }
            }
        }
    }

    /**
     * Converts a polynomial from NTT order back to coefficient order.
     * <p>
     * 다항식을 NTT 순서에서 계수 순서로 되돌린다.
     *
     * @param a the reduced NTT coefficients / 줄인 NTT 계수
     */
    static void inverseNtt(int[] a) {
        int next = SIZE - 1;
        // 정방향 버터플라이를 작은 간격부터 되돌린다.
        for (int span = 1; span <= SIZE / 2; span *= 2) {
            // 정방향과 반대로 NTT 계수를 읽는다.
            for (int start = 0; start < SIZE; start += 2 * span) {
                int zeta = ZETAS[next--];
                // 차의 부호를 반대로 하여 역방향 계수를 적용한다.
                for (int i = start; i < start + span; i++) {
                    int t = a[i];
                    a[i] = (t + a[i + span]) % Q;
                    a[i + span] = (int) ((long) zeta * (a[i + span] + Q - t) % Q);
                }
            }
        }
        // 각 항에 256의 곱셈 역원을 곱한다.
        for (int i = 0; i < SIZE; i++) {
            a[i] = (int) ((long) a[i] * 8347681 % Q);
        }
    }

    /**
     * Accumulates a pointwise product in the NTT domain.
     * <p>
     * NTT 영역에서 계수별 곱을 누적한다.
     *
     * @param target the accumulator / 누산 다항식
     * @param a the first NTT polynomial / 첫 NTT 다항식
     * @param b the second NTT polynomial / 둘째 NTT 다항식
     */
    static void productAdd(int[] target, int[] a, int[] b) {
        // 같은 위치의 계수 곱을 누적한 뒤 법으로 줄인다.
        for (int i = 0; i < SIZE; i++) {
            target[i] = (int) ((target[i] + (long) a[i] * b[i]) % Q);
        }
    }

    /**
     * Subtracts the indicated pointwise product in the NTT domain.
     * <p>
     * NTT 영역에서 대응하는 계수의 곱을 뺀다.
     *
     * @param target the polynomial to update / 갱신할 다항식
     * @param a the first NTT polynomial / 첫 NTT 다항식
     * @param b the second NTT polynomial / 둘째 NTT 다항식
     */
    static void productSubtract(int[] target, int[] a, int[] b) {
        // 곱을 먼저 줄인 후 뺀다. 나머지는 음수가 되지 않게 한다.
        for (int i = 0; i < SIZE; i++) {
            int product = (int) ((long) a[i] * b[i] % Q);
            target[i] = (target[i] + Q - product) % Q;
        }
    }

    /**
     * Expands an element of the public matrix directly in the NTT domain.
     * <p>
     * 공개 행렬의 원소 하나를 NTT 영역에서 바로 생성한다.
     *
     * @param rho the public matrix seed / 공개 행렬 씨앗
     * @param row the matrix row / 행 번호
     * @param column the matrix column / 열 번호
     * @return the sampled coefficients / 표본 추출한 계수
     */
    static int[] sampleMatrix(byte[] rho, int row, int column) {
        Keccak stream = Keccak.shake128(rho, new byte[] { (byte) column, (byte) row });
        byte[] block = new byte[168];
        int[] result = new int[SIZE];
        int count = 0;
        try {
            // 공개 씨앗에서 256개의 체 원소를 얻을 때까지 읽는다.
            while (count < SIZE) {
                stream.squeeze(block);
                // 세 바이트에서 후보 하나를 읽고 범위를 확인한다.
                for (int i = 0; i < block.length && count < SIZE; i += 3) {
                    int value = (block[i] & 255) | ((block[i + 1] & 255) << 8) | ((block[i + 2] & 127) << 16);
                    if (value < Q) {
                        result[count++] = value;
                    }
                }
            }
            return result;
        } finally {
            stream.destroy();
        }
    }

    /**
     * Samples the sparse challenge polynomial with coefficients in {0, 1, -1} modulo q.
     * <p>
     * 계수가 0, 1, -1인 희소 도전 다항식을 q를 법으로 표본 추출한다.
     *
     * @param seed the encoded challenge / 부호화한 도전 값
     * @param weight the number of nonzero coefficients / 0이 아닌 계수의 개수
     * @return the challenge polynomial / 도전 다항식
     */
    static int[] sampleChallenge(byte[] seed, int weight) {
        Keccak stream = Keccak.shake256Stream(seed);
        byte[] signs = new byte[8];
        byte[] block = new byte[136];
        int at = block.length;
        int[] challenge = new int[SIZE];
        try {
            stream.squeeze(signs);
            // 공개 서명에 지정된 개수만큼 자리를 고르고 부호를 부여한다.
            for (int n = 0; n < weight; n++) {
                int i = SIZE - weight + n;
                int j;
                // 편향을 피하려고 현재 범위 밖의 바이트는 다시 뽑는다.
                do {
                    if (at == block.length) {
                        stream.squeeze(block);
                        at = 0;
                    }
                    j = block[at++] & 255;
                } while (j > i);
                challenge[i] = challenge[j];
                challenge[j] = ((signs[n / 8] >>> (n % 8)) & 1) == 0 ? 1 : Q - 1;
            }
            return challenge;
        } finally {
            stream.destroy();
        }
    }
}
