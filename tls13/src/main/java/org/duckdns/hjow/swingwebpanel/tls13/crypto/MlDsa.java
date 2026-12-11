package org.duckdns.hjow.swingwebpanel.tls13.crypto;

/**
 * Pure ML-DSA signature verification from FIPS 204 for all three parameter sets.
 * Verification consumes the encoded public key and signature and does not use a private key.
 * <p>
 * FIPS 204의 세 매개변수 집합을 다루는 순수 ML-DSA 서명 검증이다.
 * 부호화한 공개 키와 서명을 받아 검증하며 개인 키를 사용하지 않는다.
 */
public final class MlDsa {

    /** ML-DSA-44 parameter set. / ML-DSA-44 매개변수 집합이다. */
    public static final MlDsa ML_DSA_44 = new MlDsa("ML-DSA-44", 4, 4, 39, 78, 18, 88, 80, 32);

    /** ML-DSA-65 parameter set. / ML-DSA-65 매개변수 집합이다. */
    public static final MlDsa ML_DSA_65 = new MlDsa("ML-DSA-65", 6, 5, 49, 196, 20, 32, 55, 48);

    /** ML-DSA-87 parameter set. / ML-DSA-87 매개변수 집합이다. */
    public static final MlDsa ML_DSA_87 = new MlDsa("ML-DSA-87", 8, 7, 60, 120, 20, 32, 75, 64);

    /** Empty FIPS 204 context used by TLS and X.509. / TLS와 X.509에 쓰는 빈 FIPS 204 컨텍스트다. */
    private static final byte[] EMPTY_CONTEXT = new byte[0];

    /** Byte length of the public matrix seed rho. / 공개 행렬 씨앗 rho의 바이트 길이다. */
    private static final int RHO_SIZE = 32;

    /** Byte length of a polynomial encoded at ten bits per coefficient. / 계수당 10비트인 다항식의 바이트 길이다. */
    private static final int PUBLIC_POLY_SIZE = 320;

    /** The FIPS 204 parameter set name. / FIPS 204 매개변수 집합의 이름이다. */
    private final String name;

    /** Number of rows in the public matrix (k). / 공개 행렬의 행 수 k다. */
    private final int rows;

    /** Number of columns in the public matrix (l). / 공개 행렬의 열 수 l이다. */
    private final int columns;

    /** Number of nonzero coefficients in the challenge polynomial (tau). / 도전 다항식의 0이 아닌 계수 수 tau다. */
    private final int weight;

    /** Strict upper bound exclusive for the infinity norm of z (gamma1 minus beta). / 응답 벡터 무한대 노름의 배타적 상한이다. */
    private final int zBound;

    /** Width of each encoded z coefficient. / 부호화된 응답 벡터 계수 하나의 비트 폭이다. */
    private final int zWidth;

    /** Response coefficient offset gamma1. / 응답 벡터 계수의 부호화 이동량 gamma1이다. */
    private final int gamma1;

    /** Rounding modulus 2 gamma2. / 반올림에 사용하는 법 2 gamma2다. */
    private final int alpha;

    /** Number of available high part values. / 상위 부분에 올 수 있는 값의 개수다. */
    private final int highCount;

    /** Width of each encoded coefficient from UseHint. / UseHint 계수 하나를 부호화하는 비트 폭이다. */
    private final int highWidth;

    /** Maximum number of nonzero hints (omega). / 0이 아닌 힌트의 최대 개수 omega다. */
    private final int hintLimit;

    /** Byte length of the commitment hash. / 커밋 해시의 바이트 길이다. */
    private final int challengeSize;

    /**
     * Builds one parameter set of FIPS 204 Table 1.
     * <p>
     * FIPS 204 표 1의 매개변수 집합 하나를 구성한다.
     *
     * @param name the standard algorithm name / 표준 알고리즘 이름
     * @param rows the matrix rows / 행렬의 행 수
     * @param columns the matrix columns / 행렬의 열 수
     * @param weight the challenge weight / 도전 다항식의 가중치
     * @param beta the margin subtracted from gamma1 / gamma1에서 뺄 여유 값
     * @param zWidth the packed response coefficient width / 응답 계수의 부호화 비트 폭
     * @param roundingDivisor the divisor of q minus one giving gamma2 / q에서 1을 뺀 값을 나누어 gamma2를 얻는 값
     * @param hintLimit the maximum hint weight / 최대 힌트 가중치
     * @param challengeSize the commitment hash length / 커밋 해시의 바이트 길이
     */
    private MlDsa(String name, int rows, int columns, int weight, int beta, int zWidth, int roundingDivisor, int hintLimit, int challengeSize) {
        this.name = name;
        this.rows = rows;
        this.columns = columns;
        this.weight = weight;
        this.zWidth = zWidth;
        gamma1 = 1 << (zWidth - 1);
        zBound = gamma1 - beta;
        alpha = 2 * ((MlDsaPolynomial.Q - 1) / roundingDivisor);
        highCount = (MlDsaPolynomial.Q - 1) / alpha;
        highWidth = 32 - Integer.numberOfLeadingZeros(highCount - 1);
        this.hintLimit = hintLimit;
        this.challengeSize = challengeSize;
    }

    /**
     * Returns the standard name of this parameter set.
     * <p>
     * 이 매개변수 집합의 표준 이름을 반환한다.
     *
     * @return the ML-DSA name / ML-DSA 이름
     */
    public String name() {
        return name;
    }

    /**
     * Returns the encoded public key length.
     * <p>
     * 부호화된 공개 키의 길이를 반환한다.
     *
     * @return the length in bytes / 바이트 단위 길이
     */
    public int publicKeySize() {
        return RHO_SIZE + rows * PUBLIC_POLY_SIZE;
    }

    /**
     * Returns the encoded signature length.
     * <p>
     * 부호화된 서명의 길이를 반환한다.
     *
     * @return the length in bytes / 바이트 단위 길이
     */
    public int signatureSize() {
        return challengeSize + columns * 32 * zWidth + hintLimit + rows;
    }

    /**
     * Verifies a pure ML-DSA signature with the empty context required by TLS and X.509.
     * <p>
     * TLS와 X.509에서 요구하는 빈 컨텍스트로 순수 ML-DSA 서명을 검증한다.
     *
     * @param publicKey the encoded public key / 부호화된 공개 키
     * @param message the signed bytes / 서명한 바이트
     * @param signature the encoded signature / 부호화된 서명
     * @return true if the signature is valid / 유효한 서명이면 true
     */
    public boolean verify(byte[] publicKey, byte[] message, byte[] signature) {
        return verify(publicKey, message, EMPTY_CONTEXT, signature);
    }

    /**
     * Verifies a pure ML-DSA signature with an explicit FIPS 204 context.
     * <p>
     * 지정한 FIPS 204 컨텍스트로 순수 ML-DSA 서명을 검증한다.
     *
     * @param publicKey the encoded public key / 부호화된 공개 키
     * @param message the signed bytes / 서명한 바이트
     * @param context the signing context (at most 255 bytes) / 서명 컨텍스트(최대 255바이트)
     * @param signature the encoded signature / 부호화된 서명
     * @return true if the length, encoding, response bound and commitment all match / 길이, 부호화, 응답 범위와 커밋이 모두 유효하면 true
     */
    boolean verify(byte[] publicKey, byte[] message, byte[] context, byte[] signature) {
        // 큰 공개 연산에 앞서 고정 길이와 컨텍스트 길이를 확인한다.
        if (publicKey.length != publicKeySize() || signature.length != signatureSize() || context.length > 255) {
            return false;
        }
        int[][] z = decodeResponse(signature);
        boolean[][] hints = decodeHints(signature);
        if (z == null || hints == null) {
            return false;
        }
        byte[] commitment = Bytes.copy(signature, 0, challengeSize);
        int[] c = MlDsaPolynomial.sampleChallenge(commitment, weight);
        MlDsaPolynomial.ntt(c);
        byte[] reconstructed = encodeCommitment(publicKey, hints, z, c);
        byte[] tr = Keccak.shake256(64, publicKey);
        byte[] mu = Keccak.shake256(64, tr, new byte[] { 0, (byte) context.length }, context, message);
        return Bytes.constantTimeEquals(commitment, Keccak.shake256(challengeSize, mu, reconstructed));
    }

    /**
     * Decodes response polynomials, checks their norms, and transforms them to NTT order.
     * <p>
     * 응답 다항식을 해독하고 계수의 노름을 검사한 뒤 NTT 순서로 변환한다.
     *
     * @param signature the encoded signature / 부호화된 서명
     * @return the NTT response vector, or null for an out-of-range coefficient / NTT 응답 벡터 또는 범위를 벗어나면 null
     */
    private int[][] decodeResponse(byte[] signature) {
        int[][] z = new int[columns][MlDsaPolynomial.SIZE];
        int stride = 32 * zWidth;
        // 응답 벡터의 다항식마다 부호화된 계수를 검사한다.
        for (int column = 0; column < columns; column++) {
            int offset = challengeSize + column * stride;
            // z의 절댓값은 gamma1 - beta 미만이어야 한다.
            for (int i = 0; i < MlDsaPolynomial.SIZE; i++) {
                int value = gamma1 - packedCoefficient(signature, offset, zWidth, i);
                if (value <= -zBound || value >= zBound) {
                    return null;
                }
                z[column][i] = value < 0 ? value + MlDsaPolynomial.Q : value;
            }
            MlDsaPolynomial.ntt(z[column]);
        }
        return z;
    }

    /**
     * Decodes and validates the sparse hint representation (FIPS 204 Algorithm 21).
     * <p>
     * 희소 힌트 부호화를 해독하고 검사한다(FIPS 204 알고리즘 21).
     *
     * @param signature the encoded signature / 부호화된 서명
     * @return the hints, or null for a noncanonical encoding / 정규 힌트 배열 또는 부호화가 잘못되면 null
     */
    private boolean[][] decodeHints(byte[] signature) {
        int offset = signature.length - rows - hintLimit;
        boolean[][] hints = new boolean[rows][MlDsaPolynomial.SIZE];
        int count = 0;
        // 각 행의 누적 개수와 1인 계수 위치를 검사한다.
        for (int row = 0; row < rows; row++) {
            int end = signature[offset + hintLimit + row] & 255;
            if (end < count || end > hintLimit) {
                return null;
            }
            int previous = -1;
            // 중복 위치 또는 순서가 뒤집힌 위치는 정규 부호화가 아니다.
            while (count < end) {
                int index = signature[offset + count++] & 255;
                if (index <= previous) {
                    return null;
                }
                hints[row][index] = true;
                previous = index;
            }
        }
        // 실제 힌트가 끝난 뒤에 남은 바이트는 모두 0이어야 한다.
        while (count < hintLimit) {
            if (signature[offset + count++] != 0) {
                return null;
            }
        }
        return hints;
    }

    /**
     * Reconstructs and encodes the high bits of the public commitment.
     * <p>
     * 공개 커밋의 상위 부분을 복원하여 부호화한다.
     *
     * @param publicKey the encoded public key / 부호화된 공개 키
     * @param hints the decoded hints / 해독한 힌트
     * @param z the transformed response / 변환한 응답 벡터
     * @param c the transformed challenge / 변환한 도전 다항식
     * @return the encoded commitment high bits / 부호화한 커밋 상위 비트
     */
    private byte[] encodeCommitment(byte[] publicKey, boolean[][] hints, int[][] z, int[] c) {
        byte[] rho = Bytes.copy(publicKey, 0, RHO_SIZE);
        byte[] encoded = new byte[rows * 32 * highWidth];
        // 공개 행렬과 응답 벡터의 곱에서 도전 다항식과 공개 키의 곱을 뺀다.
        for (int row = 0; row < rows; row++) {
            int[] w = new int[MlDsaPolynomial.SIZE];
            // 행 전체를 준비하지 않고 각 열의 곱을 누적한다.
            for (int column = 0; column < columns; column++) {
                MlDsaPolynomial.productAdd(w, MlDsaPolynomial.sampleMatrix(rho, row, column), z[column]);
            }
            int[] t1 = new int[MlDsaPolynomial.SIZE];
            // 공개 키 상위 계수를 원래 자리인 2^13 배로 옮긴다.
            for (int i = 0; i < t1.length; i++) {
                t1[i] = packedCoefficient(publicKey, RHO_SIZE + row * PUBLIC_POLY_SIZE, 10, i) << 13;
            }
            MlDsaPolynomial.ntt(t1);
            MlDsaPolynomial.productSubtract(w, c, t1);
            MlDsaPolynomial.inverseNtt(w);
            int offset = row * 32 * highWidth;
            // 힌트로 상위 부분을 조정한 후 작은 비트 순서로 기록한다.
            for (int i = 0; i < w.length; i++) {
                int high = useHint(hints[row][i], w[i]);
                int shift = i * highWidth;
                int at = offset + shift / 8;
                int bits = high << (shift % 8);
                encoded[at] |= (byte) bits;
                if (shift % 8 + highWidth > 8) {
                    encoded[at + 1] |= (byte) (bits >>> 8);
                }
            }
        }
        return encoded;
    }

    /**
     * Extracts one little-endian coefficient field from a packed polynomial.
     * The supported widths are 10, 18 and 20, each spanning at most three bytes.
     * <p>
     * 부호화된 다항식에서 작은 비트 순서의 계수 필드 하나를 읽는다.
     * 지원 폭은 10, 18, 20비트이며 각 필드는 최대 세 바이트에 걸친다.
     *
     * @param data the encoded input / 부호화된 입력
     * @param offset the polynomial start in bytes / 바이트 단위 다항식 시작점
     * @param width the coefficient field width / 계수 필드 폭
     * @param index the coefficient index / 계수 번호
     * @return the unsigned packed field value / 부호 없는 필드 값
     */
    private static int packedCoefficient(byte[] data, int offset, int width, int index) {
        int bit = index * width;
        int at = offset + bit / 8;
        int word = (data[at] & 255) | ((data[at + 1] & 255) << 8);
        if (width > 16) {
            word |= (data[at + 2] & 255) << 16;
        }
        return (word >>> (bit % 8)) & ((1 << width) - 1);
    }

    /**
     * Applies the FIPS 204 UseHint operation to one reduced coefficient.
     * <p>
     * 줄인 계수 하나에 FIPS 204 UseHint 연산을 적용한다.
     *
     * @param hint the encoded correction bit / 부호화된 보정 비트
     * @param value the reduced coefficient / 줄인 계수
     * @return the corrected high part / 보정한 상위 부분
     */
    private int useHint(boolean hint, int value) {
        int low = value % alpha;
        if (low > alpha / 2) {
            low -= alpha;
        }
        int high;
        // q - 1 경계에서는 상위 부분을 0으로 순환시키고 하위 부분을 조정한다.
        if (value - low == MlDsaPolynomial.Q - 1) {
            high = 0;
            low--;
        } else {
            high = (value - low) / alpha;
        }
        return hint ? (high + (low > 0 ? 1 : highCount - 1)) % highCount : high;
    }
}
