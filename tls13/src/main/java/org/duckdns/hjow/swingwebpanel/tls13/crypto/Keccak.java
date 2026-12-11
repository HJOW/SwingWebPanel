package org.duckdns.hjow.swingwebpanel.tls13.crypto;

import java.util.Arrays;

/**
 * Byte-oriented SHA-3 and SHAKE sponge for ML-KEM, following FIPS 202.
 * Use the fixed-output helpers for a digest, or read successive bytes from a SHAKE128 stream and destroy its state afterwards.
 * <p>
 * FIPS 202를 따르는 ML-KEM용 바이트 단위 SHA-3 및 SHAKE 스펀지다.
 * 고정 길이 함수로 다이제스트를 얻거나 SHAKE128 스트림을 이어서 읽은 뒤 상태를 지운다.
 */
final class Keccak {

    /** Iota constants for the 24 rounds. / 24회 라운드의 이오타 상수다. */
    private static final long[] ROUND = {
        0x0000000000000001L, 0x0000000000008082L, 0x800000000000808aL, 0x8000000080008000L,
        0x000000000000808bL, 0x0000000080000001L, 0x8000000080008081L, 0x8000000000008009L,
        0x000000000000008aL, 0x0000000000000088L, 0x0000000080008009L, 0x000000008000000aL,
        0x000000008000808bL, 0x800000000000008bL, 0x8000000000008089L, 0x8000000000008003L,
        0x8000000000008002L, 0x8000000000000080L, 0x000000000000800aL, 0x800000008000000aL,
        0x8000000080008081L, 0x8000000000008080L, 0x0000000080000001L, 0x8000000080008008L
    };

    /** Rho offsets in lane order x + 5y. / 레인 순서 x + 5y의 로 회전량이다. */
    private static final int[] ROTATION = {
        0, 1, 62, 28, 27, 36, 44, 6, 55, 20, 3, 10, 43, 25, 39, 41, 45, 15, 21, 8, 18, 2, 61, 56, 14
    };

    /** Sponge state in little-endian lanes. / 작은 바이트 순서 레인의 스펀지 상태다. */
    private final long[] state = new long[25];

    /** Column parities for theta. / 세타에 쓰는 열 패리티다. */
    private final long[] parity = new long[5];

    /** Permuted lanes for chi. / 카이에 쓰는 순열 레인이다. */
    private final long[] lanes = new long[25];

    /** Bytes consumed or produced before the next permutation. / 다음 순열 전 흡수하거나 출력할 수 있는 바이트 수다. */
    private final int rate;

    /** Offset within the rate portion of the sponge. / 스펀지의 처리 구간 내 위치다. */
    private int position;

    /**
     * Absorbs all input parts and starts the output phase.
     * <p>
     * 입력 조각을 모두 흡수하고 출력 단계를 시작한다.
     *
     * @param rate the rate in bytes / 바이트 단위 처리량
     * @param suffix the domain and initial padding bit / 도메인과 첫 패딩 비트
     * @param parts the input parts / 입력 조각
     */
    private Keccak(int rate, int suffix, byte[][] parts) {
        this.rate = rate;
        // 조각 경계와 무관하게 이어서 흡수한다.
        for (byte[] part : parts) {
            // 각 바이트를 해당 레인에 넣고 블록이 차면 순열을 적용한다.
            for (byte value : part) {
                xorByte(position, value & 255);
                position++;
                if (position == rate) {
                    permute();
                    position = 0;
                }
            }
        }
        xorByte(position, suffix);
        xorByte(rate - 1, 0x80);
        permute();
        position = 0;
    }

    /**
     * Hashes the concatenation of the given pieces with SHA3-256.
     * <p>
     * 입력 조각을 이은 바이트에 SHA3-256을 적용한다.
     *
     * @param parts the input parts / 입력 조각
     * @return the 32-byte digest / 32바이트 다이제스트
     */
    static byte[] sha3256(byte[]... parts) {
        return new Keccak(136, 6, parts).digest(32);
    }

    /**
     * Hashes the concatenation of the given pieces with SHA3-512.
     * <p>
     * 입력 조각을 이은 바이트에 SHA3-512를 적용한다.
     *
     * @param parts the input parts / 입력 조각
     * @return the 64-byte digest / 64바이트 다이제스트
     */
    static byte[] sha3512(byte[]... parts) {
        return new Keccak(72, 6, parts).digest(64);
    }

    /**
     * Opens a SHAKE128 stream from the given input.
     * <p>
     * 주어진 입력에서 SHAKE128 출력 스트림을 만든다.
     *
     * @param parts the input parts / 입력 조각
     * @return the stream, to be destroyed after reading / 읽은 뒤 지워야 할 스트림
     */
    static Keccak shake128(byte[]... parts) {
        return new Keccak(168, 0x1f, parts);
    }

    /**
     * Returns the requested number of SHAKE256 bytes.
     * <p>
     * 요청한 길이만큼 SHAKE256 출력 바이트를 반환한다.
     *
     * @param length the output length / 출력 길이
     * @param parts the input parts / 입력 조각
     * @return the output bytes / 출력 바이트
     */
    static byte[] shake256(int length, byte[]... parts) {
        return shake256Stream(parts).digest(length);
    }

    /**
     * Opens a SHAKE256 stream for callers that do not know the output length in advance.
     * <p>
     * 출력 길이를 미리 알 수 없는 호출자가 읽을 SHAKE256 스트림을 만든다.
     *
     * @param parts the input parts / 입력 조각
     * @return the stream, to be destroyed after reading / 읽은 뒤 지워야 할 스트림
     */
    static Keccak shake256Stream(byte[]... parts) {
        return new Keccak(136, 0x1f, parts);
    }

    /**
     * Reads successive output bytes into the supplied array.
     * <p>
     * 출력 바이트를 이어서 읽어 주어진 배열에 채운다.
     *
     * @param output the array to fill / 채울 배열
     */
    void squeeze(byte[] output) {
        // 배열 전체를 채우고 출력 블록을 다 쓰면 순열을 다시 적용한다.
        for (int i = 0; i < output.length; i++) {
            if (position == rate) {
                permute();
                position = 0;
            }
            output[i] = (byte) (state[position / 8] >>> (8 * (position % 8)));
            position++;
        }
    }

    /**
     * Clears the sponge and its permutation scratch arrays after use.
     * <p>
     * 사용이 끝난 스펀지와 순열 작업 배열을 지운다.
     */
    void destroy() {
        Arrays.fill(state, 0L);
        Arrays.fill(parity, 0L);
        Arrays.fill(lanes, 0L);
        position = 0;
    }

    /**
     * Reads a fixed-length digest and clears the sponge.
     * <p>
     * 고정 길이 다이제스트를 읽고 스펀지를 지운다.
     *
     * @param length the output length / 출력 길이
     * @return the output bytes / 출력 바이트
     */
    private byte[] digest(int length) {
        try {
            byte[] output = new byte[length];
            squeeze(output);
            return output;
        } finally {
            destroy();
        }
    }

    /**
     * XORs a byte into the indicated little-endian lane.
     * <p>
     * 작은 바이트 순서 레인의 해당 위치에 바이트 XOR을 적용한다.
     *
     * @param offset the state offset in bytes / 바이트 단위 상태 위치
     * @param value the unsigned byte / 부호 없는 바이트
     */
    private void xorByte(int offset, int value) {
        state[offset / 8] ^= (long) value << (8 * (offset % 8));
    }

    /**
     * Runs the 24 rounds of Keccak-p[1600, 24].
     * <p>
     * Keccak-p[1600, 24]의 24회 라운드를 적용한다.
     */
    private void permute() {
        // 매 라운드에서 세타, 로, 파이, 카이, 이오타를 순서대로 적용한다.
        for (long constant : ROUND) {
            // 세타: 열마다 모든 레인의 패리티를 구한다.
            for (int x = 0; x < 5; x++) {
                parity[x] = state[x] ^ state[x + 5] ^ state[x + 10] ^ state[x + 15] ^ state[x + 20];
            }
            // 열별 세타 보정을 적용하면서 로 회전과 파이 재배치를 수행한다.
            for (int x = 0; x < 5; x++) {
                long correction = parity[(x + 4) % 5] ^ Long.rotateLeft(parity[(x + 1) % 5], 1);
                // 이 열의 입력 레인을 모두 옮긴다.
                for (int y = 0; y < 5; y++) {
                    int i = x + 5 * y;
                    lanes[y + 5 * ((2 * x + 3 * y) % 5)] = Long.rotateLeft(state[i] ^ correction, ROTATION[i]);
                }
            }
            // 카이: 각 행에는 다른 두 레인의 비선형 결합을 적용한다.
            for (int row = 0; row < 25; row += 5) {
                // 행의 원본은 lanes에 보존되어 있다.
                for (int x = 0; x < 5; x++) {
                    state[row + x] = lanes[row + x] ^ (~lanes[row + (x + 1) % 5] & lanes[row + (x + 2) % 5]);
                }
            }
            state[0] ^= constant;
        }
    }
}
