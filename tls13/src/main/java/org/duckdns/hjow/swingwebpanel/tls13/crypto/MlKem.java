package org.duckdns.hjow.swingwebpanel.tls13.crypto;

import java.security.SecureRandom;
import java.util.Arrays;

/**
 * FIPS 203 ML-KEM client key generation and decapsulation for the TLS 1.3 hybrid groups.
 * Generate a fresh key for a handshake, send its encapsulation key, and destroy the private material after decapsulation.
 * <p>
 * TLS 1.3 하이브리드 그룹에 쓰는 FIPS 203 ML-KEM 클라이언트 키 생성과 역캡슐화다.
 * 핸드셰이크마다 새 키를 만들고 캡슐화 키를 보낸 뒤 역캡슐화가 끝나면 개인 키 자료를 지운다.
 */
public final class MlKem {

    /** Parameters for ML-KEM-768. / ML-KEM-768 매개변수다. */
    public static final MlKem ML_KEM_768 = new MlKem(3, 10, 4);

    /** Parameters for ML-KEM-1024. / ML-KEM-1024 매개변수다. */
    public static final MlKem ML_KEM_1024 = new MlKem(4, 11, 5);

    /** Byte length of a seed, message, hash or shared secret. / 씨앗, 메시지, 해시 또는 공유 비밀의 바이트 길이다. */
    private static final int SECRET_SIZE = 32;

    /** Rank of the polynomial module. / 다항식 모듈의 차원이다. */
    private final int rank;

    /** Compressed width of each polynomial in the ciphertext vector. / 암호문 벡터의 각 다항식 계수를 압축한 비트 폭이다. */
    private final int widthU;

    /** Compressed width of the final ciphertext polynomial. / 마지막 암호문 다항식 계수를 압축한 비트 폭이다. */
    private final int widthV;

    /** Byte length of an encoded NTT polynomial vector. / 부호화한 NTT 다항식 벡터의 바이트 길이다. */
    private final int vectorSize;

    /**
     * Defines one FIPS 203 parameter set with eta1=eta2=2.
     * <p>
     * eta1=eta2=2인 FIPS 203 매개변수 집합 하나를 정의한다.
     *
     * @param rank the module rank / 모듈 차원
     * @param widthU the vector compression width / 벡터 압축 비트 폭
     * @param widthV the final polynomial compression width / 마지막 다항식의 압축 비트 폭
     */
    private MlKem(int rank, int widthU, int widthV) {
        this.rank = rank;
        this.widthU = widthU;
        this.widthV = widthV;
        this.vectorSize = rank * MlKemPolynomial.ENCODED_SIZE;
    }

    /**
     * Returns the encoded encapsulation key length.
     * <p>
     * 부호화한 캡슐화 키 길이를 반환한다.
     *
     * @return the length in bytes / 바이트 단위 길이
     */
    public int encapsulationKeySize() {
        return vectorSize + SECRET_SIZE;
    }

    /**
     * Returns the expected ciphertext length.
     * <p>
     * 예상 암호문 길이를 반환한다.
     *
     * @return the length in bytes / 바이트 단위 길이
     */
    public int ciphertextSize() {
        return MlKemPolynomial.SIZE / 8 * (rank * widthU + widthV);
    }

    /**
     * Generates fresh ML-KEM key material using the connection's random source.
     * <p>
     * 연결의 난수원으로 새 ML-KEM 키 자료를 만든다.
     *
     * @param random the secure random source / 안전한 난수원
     * @return the key pair, to be destroyed by the caller / 호출자가 지워야 할 키 쌍
     */
    public KeyPair generate(SecureRandom random) {
        byte[] d = new byte[SECRET_SIZE];
        byte[] z = new byte[SECRET_SIZE];
        try {
            random.nextBytes(d);
            random.nextBytes(z);
            return new KeyPair(this, keyGen(d, z));
        } finally {
            Arrays.fill(d, (byte) 0);
            Arrays.fill(z, (byte) 0);
        }
    }

    /**
     * Derives a serialized decapsulation key from two seeds (Algorithms 13 and 16).
     * The encapsulation key is embedded after the PKE private vector.
     * <p>
     * 씨앗 두 개로 직렬화한 역캡슐화 키를 만든다(알고리즘 13과 16).
     * 캡슐화 키는 PKE 개인 벡터 뒤에 들어 있다.
     *
     * @param d the key generation seed / 키 생성 씨앗
     * @param z the implicit rejection seed / 암묵적 거부 씨앗
     * @return the serialized decapsulation key / 직렬화한 역캡슐화 키
     */
    byte[] keyGen(byte[] d, byte[] z) {
        if (d.length != SECRET_SIZE || z.length != SECRET_SIZE) {
            throw new IllegalArgumentException("ML-KEM seeds must be 32 bytes");
        }
        byte[] seeds = Keccak.sha3512(d, new byte[] { (byte) rank });
        byte[] rho = Arrays.copyOfRange(seeds, 0, SECRET_SIZE);
        byte[] sigma = Arrays.copyOfRange(seeds, SECRET_SIZE, seeds.length);
        byte[] key = new byte[2 * vectorSize + 3 * SECRET_SIZE];
        int[][] s = new int[rank][];
        boolean returned = false;
        try {
            // 개인 다항식을 표본 추출하고 NTT 순서로 직렬화한다.
            for (int i = 0; i < rank; i++) {
                s[i] = MlKemPolynomial.sampleNoise(sigma, i);
                MlKemPolynomial.ntt(s[i]);
                MlKemPolynomial.encode(s[i], 12, key, i * MlKemPolynomial.ENCODED_SIZE);
            }
            // 공개 벡터의 각 성분은 행렬의 행과 개인 벡터의 곱에 잡음을 더한 값이다.
            for (int row = 0; row < rank; row++) {
                int[] t = MlKemPolynomial.sampleNoise(sigma, rank + row);
                try {
                    MlKemPolynomial.ntt(t);
                    // 행렬의 한 행을 순회하며 내적을 누적한다.
                    for (int col = 0; col < rank; col++) {
                        MlKemPolynomial.productAdd(t, MlKemPolynomial.sampleMatrix(rho, col, row), s[col]);
                    }
                    MlKemPolynomial.encode(t, 12, key, vectorSize + row * MlKemPolynomial.ENCODED_SIZE);
                } finally {
                    Arrays.fill(t, 0);
                }
            }
            System.arraycopy(rho, 0, key, 2 * vectorSize, SECRET_SIZE);
            byte[] digest = Keccak.sha3256(publicKey(key));
            System.arraycopy(digest, 0, key, 2 * vectorSize + SECRET_SIZE, SECRET_SIZE);
            System.arraycopy(z, 0, key, 2 * vectorSize + 2 * SECRET_SIZE, SECRET_SIZE);
            returned = true;
            return key;
        } finally {
            Arrays.fill(seeds, (byte) 0);
            Arrays.fill(sigma, (byte) 0);
            clear(s);
            // 키를 반환하지 못했다면 출력 배열도 지운다.
            if (!returned) {
                Bytes.wipe(key);
            }
        }
    }

    /**
     * Extracts a copy of the public part of a serialized decapsulation key.
     * <p>
     * 직렬화한 역캡슐화 키의 공개 부분 사본을 얻는다.
     *
     * @param key the serialized key / 직렬화한 키
     * @return the encapsulation key / 캡슐화 키
     */
    byte[] publicKey(byte[] key) {
        return Arrays.copyOfRange(key, vectorSize, 2 * vectorSize + SECRET_SIZE);
    }

    /**
     * Decapsulates a ciphertext (FIPS 203 Algorithm 18). A well-sized ciphertext that fails the re-encryption
     * comparison returns an implicit rejection secret from SHAKE256 with the same output shape as a valid ciphertext.
     * <p>
     * 암호문을 역캡슐화한다(FIPS 203 알고리즘 18). 길이가 맞지만 재암호화 결과와 다른 암호문에는
     * SHAKE256으로 계산한 암묵적 거부 비밀을 반환하며 정상 암호문과 출력 형식이 같다.
     *
     * @param key the internally generated decapsulation key / 내부에서 생성한 역캡슐화 키
     * @param ciphertext the peer ciphertext / 상대가 보낸 암호문
     * @return the 32-byte shared secret / 32바이트 공유 비밀
     */
    byte[] decapsulate(byte[] key, byte[] ciphertext) {
        if (key.length != 2 * vectorSize + 3 * SECRET_SIZE || ciphertext.length != ciphertextSize()) {
            throw new IllegalArgumentException("invalid ML-KEM key or ciphertext length");
        }
        int hashOffset = 2 * vectorSize + SECRET_SIZE;
        byte[] ek = publicKey(key);
        byte[] hash = Arrays.copyOfRange(key, hashOffset, hashOffset + SECRET_SIZE);
        if (!Bytes.constantTimeEquals(hash, Keccak.sha3256(ek))) {
            throw new IllegalArgumentException("invalid ML-KEM decapsulation key hash");
        }
        byte[] z = Arrays.copyOfRange(key, hashOffset + SECRET_SIZE, key.length);
        byte[] message = null;
        byte[] candidate = null;
        byte[] random = null;
        byte[] expected = null;
        byte[] shared = null;
        boolean returned = false;
        try {
            message = decrypt(key, ciphertext);
            candidate = Keccak.sha3512(message, hash);
            random = Arrays.copyOfRange(candidate, SECRET_SIZE, candidate.length);
            expected = encrypt(ek, message, random);
            shared = Keccak.shake256(SECRET_SIZE, z, ciphertext);
            int difference = 0;
            // 모든 바이트를 비교한 뒤 일치 여부의 마스크를 만든다.
            for (int i = 0; i < ciphertext.length; i++) {
                difference |= ciphertext[i] ^ expected[i];
            }
            int accept = ((difference | -difference) >>> 31) - 1;
            // 암호문의 유효 여부에 따라 분기하지 않고 비밀을 고른다.
            for (int i = 0; i < shared.length; i++) {
                shared[i] = (byte) ((shared[i] & ~accept) | (candidate[i] & accept));
            }
            returned = true;
            return shared;
        } finally {
            Bytes.wipe(z);
            Bytes.wipe(message);
            Bytes.wipe(candidate);
            Bytes.wipe(random);
            Bytes.wipe(expected);
            // 예외로 결과를 돌려주지 못했을 때는 결과 배열도 지운다.
            if (!returned) {
                Bytes.wipe(shared);
            }
        }
    }

    /**
     * Decrypts to the 32-byte message using K-PKE (Algorithm 15).
     * <p>
     * K-PKE로 암호문을 32바이트 메시지로 복호화한다(알고리즘 15).
     *
     * @param key the serialized key with its PKE private vector first / PKE 개인 벡터로 시작하는 직렬화 키
     * @param ciphertext the input ciphertext / 입력 암호문
     * @return the decrypted message / 복호화한 메시지
     */
    private byte[] decrypt(byte[] key, byte[] ciphertext) {
        int[] product = new int[MlKemPolynomial.SIZE];
        int stride = MlKemPolynomial.SIZE / 8 * widthU;
        int[] w = MlKemPolynomial.decode(ciphertext, rank * stride, widthV);
        try {
            // 개인 다항식과 암호문 벡터의 내적을 NTT 영역에서 계산한다.
            for (int i = 0; i < rank; i++) {
                int[] s = MlKemPolynomial.decode(key, i * MlKemPolynomial.ENCODED_SIZE, 12);
                try {
                    int[] u = MlKemPolynomial.decode(ciphertext, i * stride, widthU);
                    MlKemPolynomial.ntt(u);
                    MlKemPolynomial.productAdd(product, s, u);
                } finally {
                    Arrays.fill(s, 0);
                }
            }
            MlKemPolynomial.inverseNtt(product);
            MlKemPolynomial.subtract(w, product);
            byte[] message = new byte[SECRET_SIZE];
            MlKemPolynomial.encode(w, 1, message, 0);
            return message;
        } finally {
            Arrays.fill(product, 0);
            Arrays.fill(w, 0);
        }
    }

    /**
     * Re-encrypts a recovered message with K-PKE (Algorithm 14).
     * <p>
     * 복원한 메시지를 K-PKE로 다시 암호화한다(알고리즘 14).
     *
     * @param key the encapsulation key / 캡슐화 키
     * @param message the recovered message / 복원한 메시지
     * @param random the encryption randomness / 암호화 난수
     * @return the recomputed ciphertext / 다시 계산한 암호문
     */
    private byte[] encrypt(byte[] key, byte[] message, byte[] random) {
        byte[] rho = Arrays.copyOfRange(key, vectorSize, key.length);
        byte[] ciphertext = new byte[ciphertextSize()];
        int[][] y = new int[rank][];
        int[] v = new int[MlKemPolynomial.SIZE];
        int[] plain = MlKemPolynomial.decode(message, 0, 1);
        int stride = MlKemPolynomial.SIZE / 8 * widthU;
        try {
            // 임시 벡터를 준비하며 공개 키 벡터와의 내적을 누적한다.
            for (int i = 0; i < rank; i++) {
                y[i] = MlKemPolynomial.sampleNoise(random, i);
                MlKemPolynomial.ntt(y[i]);
                MlKemPolynomial.productAdd(v, MlKemPolynomial.decode(key, i * MlKemPolynomial.ENCODED_SIZE, 12), y[i]);
            }
            // 행렬을 전치한 뒤의 각 행과 임시 벡터의 곱을 암호문에 넣는다.
            for (int row = 0; row < rank; row++) {
                int[] u = new int[MlKemPolynomial.SIZE];
                int[] error = MlKemPolynomial.sampleNoise(random, rank + row);
                try {
                    // 행과 열을 바꿔 표본 추출하고 내적을 누적한다.
                    for (int col = 0; col < rank; col++) {
                        MlKemPolynomial.productAdd(u, MlKemPolynomial.sampleMatrix(rho, row, col), y[col]);
                    }
                    MlKemPolynomial.inverseNtt(u);
                    MlKemPolynomial.add(u, error);
                    MlKemPolynomial.encode(u, widthU, ciphertext, row * stride);
                } finally {
                    Arrays.fill(u, 0);
                    Arrays.fill(error, 0);
                }
            }
            int[] error = MlKemPolynomial.sampleNoise(random, 2 * rank);
            try {
                MlKemPolynomial.inverseNtt(v);
                MlKemPolynomial.add(v, error);
                MlKemPolynomial.add(v, plain);
                MlKemPolynomial.encode(v, widthV, ciphertext, rank * stride);
            } finally {
                Arrays.fill(error, 0);
            }
            return ciphertext;
        } finally {
            clear(y);
            Arrays.fill(v, 0);
            Arrays.fill(plain, 0);
        }
    }

    /**
     * Clears allocated polynomials when an operation ends.
     * <p>
     * 연산이 끝나면 할당한 다항식 배열을 지운다.
     *
     * @param vector the polynomial vector / 다항식 벡터
     */
    private static void clear(int[][] vector) {
        // 예외가 발생하기 전에 만들었던 배열을 모두 지운다.
        for (int[] polynomial : vector) {
            if (polynomial != null) {
                Arrays.fill(polynomial, 0);
            }
        }
    }

    /**
     * Owns the ephemeral ML-KEM key material for one handshake.
     * <p>
     * 핸드셰이크 하나의 임시 ML-KEM 키 자료를 소유한다.
     */
    public static final class KeyPair {

        /** Parameter set used to generate the key. / 키를 생성한 매개변수 집합이다. */
        private final MlKem algorithm;

        /** Serialized decapsulation key, or null after destruction. / 직렬화한 역캡슐화 키이며 지운 뒤에는 null이다. */
        private byte[] secret;

        /**
         * Takes ownership of the generated key.
         * <p>
         * 생성한 키 배열의 소유권을 받는다.
         *
         * @param algorithm the parameter set / 매개변수 집합
         * @param secret the owned decapsulation key / 소유할 역캡슐화 키
         */
        private KeyPair(MlKem algorithm, byte[] secret) {
            this.algorithm = algorithm;
            this.secret = secret;
        }

        /**
         * Returns an independent copy of the public encapsulation key.
         * <p>
         * 독립된 공개 캡슐화 키 사본을 반환한다.
         *
         * @return the encapsulation key / 캡슐화 키
         */
        public byte[] encapsulationKey() {
            return algorithm.publicKey(requireSecret());
        }

        /**
         * Derives a 32-byte secret from the received ciphertext.
         * <p>
         * 수신한 암호문으로 32바이트 비밀을 계산한다.
         *
         * @param ciphertext the peer ciphertext / 상대의 암호문
         * @return the derived secret / 계산한 비밀
         */
        public byte[] decapsulate(byte[] ciphertext) {
            return algorithm.decapsulate(requireSecret(), ciphertext);
        }

        /**
         * Clears the stored key and invalidates this key pair.
         * <p>
         * 보관한 키를 지우고 이 키 쌍을 더 이상 사용할 수 없게 한다.
         */
        public void destroy() {
            if (secret != null) {
                Arrays.fill(secret, (byte) 0);
                secret = null;
            }
        }

        /**
         * Checks the lifecycle before accessing key material.
         * <p>
         * 키 자료에 접근하기 전에 사용 가능한 상태인지 확인한다.
         *
         * @return the owned key bytes / 소유한 키 바이트
         */
        private byte[] requireSecret() {
            if (secret == null) {
                throw new IllegalStateException("ML-KEM key has been destroyed");
            }
            return secret;
        }
    }
}
