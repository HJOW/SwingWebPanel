package org.duckdns.hjow.swingwebpanel.tls13.crypto;

import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.tls13.Hex;

/**
 * Verifies the FIPS 202 functions on empty input, rate boundaries and multi-block output.
 * <p>
 * FIPS 202 함수의 빈 입력, 처리 블록 경계, 여러 블록 출력을 검증한다.
 */
public class KeccakTest {

    /**
     * Creates the test suite for the runner.
     * <p>
     * 실행기에 넘길 시험 스위트를 만든다.
     */
    public KeccakTest() {
    }

    /**
     * Checks SHA3-256 and SHA3-512, including padding at the end of a full block.
     * <p>
     * SHA3-256과 SHA3-512를 검사하며 꽉 찬 블록 바로 뒤의 패딩도 확인한다.
     */
    public void testSha3Padding() {
        Check.equal("a7ffc6f8bf1ed76651c14756a061d662f580ff4de43b49fa82d80a4b80f8434a",
                Hex.encode(Keccak.sha3256()), "SHA3-256 empty");
        Check.equal("a69f73cca23a9ac5c8b567dc185a756e97c982164fe25859e0d1dcc1475c80a615"
                + "b2123af1f5f94c11e3e9402c3ac558f500199d95b6d3e301758586281dcd26",
                Hex.encode(Keccak.sha3512()), "SHA3-512 empty");
        Check.equal("fded8fd9d6551c601eeb3b7c6bc5e5cfd8aad1d015b7e9aaa9c9b9475231d5e2",
                Hex.encode(Keccak.sha3256(sequence(0, 135))), "SHA3-256 one byte left");
        Check.equal("cf3ccff92480a29160c2d38317c430e14749bfee1788106957dfe73f8c4930e5",
                Hex.encode(Keccak.sha3256(sequence(0, 43), sequence(43, 93))), "SHA3-256 exactly one block");
        Check.equal("de1dcf3cc8444e9c5f67c26599565f91cc1bd8c0c33b42eda2b6f99aa0960c8a44"
                + "7c5fdb5009ae89228b32ad7654d99934b768beef4019590aff0af2b7f5fc66",
                Hex.encode(Keccak.sha3512(sequence(0, 217))), "SHA3-512 across blocks");
    }

    /**
     * Checks SHAKE against Python/OpenSSL reference output, with reads split across a rate boundary.
     * <p>
     * SHAKE를 Python/OpenSSL 대조 출력과 비교하며 처리 블록 경계를 나누어 읽는다.
     */
    public void testShakeOutput() {
        Keccak empty = Keccak.shake128();
        byte[] first = new byte[32];
        try {
            empty.squeeze(first);
        } finally {
            empty.destroy();
        }
        Check.equal("7f9c2ba4e88f827d616045507605853ed73b8093f6efbc88eb1a6eacfa66ef26",
                Hex.encode(first), "SHAKE128 empty");
        Check.equal("46b9dd2b0ba88d13233b3feb743eeb243fcd52ea62b81b82b50c27646ed5762fd75"
                + "dc4ddd8c0f200cb05019d67b592f6fc821c49479ab48640292eacb3b7c4be",
                Hex.encode(Keccak.shake256(64)), "SHAKE256 empty");
        Keccak stream = Keccak.shake128(sequence(0, 337));
        byte[] prefix = new byte[167];
        byte[] middle = new byte[2];
        byte[] suffix = new byte[241];
        try {
            stream.squeeze(prefix);
            stream.squeeze(middle);
            stream.squeeze(suffix);
        } finally {
            stream.destroy();
        }
        Check.equal("6dff29ed8f10e47d71a29e939aa21a3cbc782d73ab368f50cd445f90059dec3c",
                Hex.encode(HashAlg.SHA256.digest(prefix, middle, suffix)), "SHAKE128 410 bytes (SHA-256)");
        Check.equal("7d00af40a8b81857c744e55cd1ae6164a5f56715129f5999eaa268981f2efe64",
                Hex.encode(HashAlg.SHA256.digest(Keccak.shake256(300, sequence(0, 272)))),
                "SHAKE256 300 bytes (SHA-256)");
    }

    /**
     * Makes a sequence of ascending byte values modulo 256.
     * <p>
     * 256으로 순환하는 오름차순 바이트 자료를 만든다.
     *
     * @param first the initial byte value / 첫 바이트 값
     * @param length the number of bytes / 바이트 수
     * @return the sequence / 자료 배열
     */
    private static byte[] sequence(int first, int length) {
        byte[] data = new byte[length];
        // 지정한 시작 값부터 순서대로 한 바이트씩 넣는다.
        for (int i = 0; i < length; i++) {
            data[i] = (byte) (first + i);
        }
        return data;
    }
}
