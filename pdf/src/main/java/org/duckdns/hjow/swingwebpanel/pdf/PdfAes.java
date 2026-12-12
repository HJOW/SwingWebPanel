package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Arrays;

/** Pure Java AES-128 and AES-256 for the standard PDF security handler. / PDF 표준 보안 처리기에 쓰는 순수 Java AES-128·AES-256 구현. */
final class PdfAes {

    /** Common AES block and CBC initialization vector length. / AES 블록과 CBC 초기화 벡터의 공통 길이. */
    static final int BLOCK = 16;
    /** AES forward substitution table. / AES 정방향 치환표. */
    private static final int[] SBOX = new int[256];
    /** AES inverse substitution table. / AES 역방향 치환표. */
    private static final int[] INVERSE = new int[256];

    static {
        // FIPS 197의 유한체 역원과 아핀 변환으로 정방향·역방향 치환표를 만든다.
        for (int value = 0; value < SBOX.length; value++) {
            int reciprocal = reciprocal(value);
            int substituted = reciprocal ^ rotateByte(reciprocal, 1) ^ rotateByte(reciprocal, 2)
                    ^ rotateByte(reciprocal, 3) ^ rotateByte(reciprocal, 4) ^ 0x63;
            SBOX[value] = substituted;
            INVERSE[substituted] = value;
        }
    }

    /** Number of AES rounds for this key size. / 이 키 크기에 적용할 AES 라운드 수. */
    private final int rounds;
    /** Expanded round keys in column order. / 열 순서대로 확장한 라운드 키. */
    private final byte[] roundKeys;

    /** Expands a PDF AES key without using a JCE provider or policy. / JCE 제공자나 정책을 사용하지 않고 PDF AES 키를 확장한다.
     * @param key sixteen or thirty-two bytes / 16 또는 32바이트 키
     */
    PdfAes(byte[] key) {
        if (key.length != 16 && key.length != 32) {
            throw new IllegalArgumentException("Invalid PDF AES key length");
        }
        rounds = key.length / 4 + 6;
        roundKeys = Arrays.copyOf(key, (rounds + 1) * BLOCK);
        int rcon = 1;
        // 이전 워드를 변환해 현재 키 길이만큼 앞의 워드와 XOR한다.
        for (int offset = key.length; offset < roundKeys.length; offset += 4) {
            int a = roundKeys[offset - 4] & 255;
            int b = roundKeys[offset - 3] & 255;
            int c = roundKeys[offset - 2] & 255;
            int d = roundKeys[offset - 1] & 255;
            if (offset % key.length == 0) {
                int first = a;
                a = SBOX[b] ^ rcon;
                b = SBOX[c];
                c = SBOX[d];
                d = SBOX[first];
                rcon = multiplyTwo(rcon);
            } else if (key.length == 32 && offset % key.length == 16) {
                // 256비트 키의 중간 워드에는 순환 없이 치환만 적용한다.
                a = SBOX[a];
                b = SBOX[b];
                c = SBOX[c];
                d = SBOX[d];
            }
            int base = offset - key.length;
            roundKeys[offset] = (byte) (roundKeys[base] ^ a);
            roundKeys[offset + 1] = (byte) (roundKeys[base + 1] ^ b);
            roundKeys[offset + 2] = (byte) (roundKeys[base + 2] ^ c);
            roundKeys[offset + 3] = (byte) (roundKeys[base + 3] ^ d);
        }
    }

    /** Encrypts or decrypts one independent block. / 독립 블록 하나를 암호화하거나 복호화한다.
     * @param input sixteen input bytes / 입력 바이트 16개
     * @param encrypt true to encrypt, false to decrypt / 암호화이면 true, 복호화이면 false
     * @return processed block / 처리한 블록
     * @throws IOException if the operation was cancelled / 작업이 중단되었을 때
     */
    byte[] block(byte[] input, boolean encrypt) throws IOException {
        PdfInput.checkInterrupted();
        if (input.length != BLOCK) {
            throw new IllegalArgumentException("Invalid PDF AES block length");
        }
        byte[] state = input.clone();
        if (encrypt) {
            encryptBlock(state);
        } else {
            decryptBlock(state);
        }
        return state;
    }

    /** Processes a whole block-aligned CBC range without padding. / 패딩 없이 블록 경계에 맞춘 CBC 구간을 처리한다.
     * @param input block-aligned data / 블록 경계에 맞춘 데이터
     * @param offset first source byte / 원본의 첫 바이트 위치
     * @param length number of source bytes / 원본 바이트 수
     * @param iv sixteen-byte initialization vector / 16바이트 초기화 벡터
     * @param encrypt true to encrypt, false to decrypt / 암호화이면 true, 복호화이면 false
     * @return processed blocks / 처리한 블록들
     * @throws IOException if processing is cancelled / 작업이 중단되었을 때
     */
    byte[] cbc(byte[] input, int offset, int length, byte[] iv, boolean encrypt) throws IOException {
        PdfInput.checkInterrupted();
        if (iv.length != BLOCK || offset < 0 || length < 0 || length > input.length - offset || length % BLOCK != 0) {
            throw new IllegalArgumentException("Invalid PDF AES CBC range");
        }
        byte[] output = new byte[length];
        byte[] previous = iv.clone();
        byte[] state = new byte[BLOCK];
        boolean complete = false;
        try {
            // 앞 암호문 블록을 이어받아 지정 구간을 한 블록씩 처리한다.
            for (int index = 0; index < length; index += BLOCK) {
                if ((index & 4095) == 0) {
                    PdfInput.checkInterrupted();
                }
                System.arraycopy(input, offset + index, state, 0, BLOCK);
                if (encrypt) {
                    xor(state, previous);
                    encryptBlock(state);
                    System.arraycopy(state, 0, previous, 0, BLOCK);
                } else {
                    decryptBlock(state);
                    xor(state, previous);
                    System.arraycopy(input, offset + index, previous, 0, BLOCK);
                }
                System.arraycopy(state, 0, output, index, BLOCK);
            }
            complete = true;
            return output;
        } finally {
            Arrays.fill(previous, (byte) 0);
            Arrays.fill(state, (byte) 0);
            if (!complete) {
                Arrays.fill(output, (byte) 0);
            }
        }
    }

    /** Decrypts a PDF AES payload with its leading IV and validates the padding. / 앞부분의 IV를 사용해 PDF AES 페이로드를 복호화하고 패딩을 확인한다.
     * @param input encoded IV and ciphertext / 인코딩된 IV와 암호문
     * @return decrypted payload without its padding / 패딩을 제외한 복호화 페이로드
     * @throws IOException if the size or padding is invalid or processing is cancelled / 크기·패딩 오류 또는 중단 시
     */
    byte[] decryptPdf(byte[] input) throws IOException {
        if (input.length < BLOCK * 2 || input.length % BLOCK != 0) {
            throw new PdfException(PdfException.Kind.INVALID_FORMAT, "Invalid PDF AES payload size");
        }
        byte[] iv = Arrays.copyOf(input, BLOCK);
        byte[] plain = cbc(input, BLOCK, input.length - BLOCK, iv, false);
        try {
            int padding = plain[plain.length - 1] & 255;
            int mismatch = padding < 1 || padding > BLOCK ? 1 : 0;
            // 패딩을 구성하는 모든 바이트가 같은 길이 값을 담았는지 확인한다.
            for (int i = 1; i <= BLOCK; i++) {
                if (i <= padding) {
                    mismatch |= (plain[plain.length - i] & 255) ^ padding;
                }
            }
            if (mismatch != 0) {
                throw new PdfException(PdfException.Kind.INVALID_FORMAT, "Invalid PDF AES padding");
            }
            return Arrays.copyOf(plain, plain.length - padding);
        } finally {
            Arrays.fill(plain, (byte) 0);
        }
    }

    /** Clears the expanded key after its last use. / 마지막 사용 후 확장 키를 지운다. */
    void destroy() {
        Arrays.fill(roundKeys, (byte) 0);
    }

    /** Applies AES forward rounds to a block in place. / 블록에 AES 정방향 라운드를 적용해 결과를 덮어쓴다.
     * @param state current block / 현재 블록
     */
    private void encryptBlock(byte[] state) {
        addKey(state, 0);
        // 마지막 라운드를 제외한 라운드는 열 혼합까지 수행한다.
        for (int round = 1; round < rounds; round++) {
            substitute(state, SBOX);
            shiftRows(state, false);
            mixColumns(state, false);
            addKey(state, round);
        }
        substitute(state, SBOX);
        shiftRows(state, false);
        addKey(state, rounds);
    }

    /** Applies AES inverse rounds to a block in place. / 블록에 AES 역방향 라운드를 적용해 결과를 덮어쓴다.
     * @param state current block / 현재 블록
     */
    private void decryptBlock(byte[] state) {
        addKey(state, rounds);
        // 확장 키를 역순으로 사용하고 중간 라운드의 열 혼합을 되돌린다.
        for (int round = rounds - 1; round > 0; round--) {
            shiftRows(state, true);
            substitute(state, INVERSE);
            addKey(state, round);
            mixColumns(state, true);
        }
        shiftRows(state, true);
        substitute(state, INVERSE);
        addKey(state, 0);
    }

    /** XORs one round key into the AES state. / AES 상태에 라운드 키 하나를 XOR한다.
     * @param state current block / 현재 블록
     * @param round round key number / 라운드 키 번호
     */
    private void addKey(byte[] state, int round) {
        int offset = round * BLOCK;
        // 라운드 키의 대응하는 바이트를 상태에 더한다.
        for (int i = 0; i < BLOCK; i++) {
            state[i] ^= roundKeys[offset + i];
        }
    }

    /** XORs a block with the previous ciphertext or IV. / 블록을 이전 암호문 또는 IV와 XOR한다.
     * @param state current block / 현재 블록
     * @param previous preceding block / 앞의 블록
     */
    private static void xor(byte[] state, byte[] previous) {
        // CBC의 이전 블록을 바이트마다 XOR한다.
        for (int i = 0; i < BLOCK; i++) {
            state[i] ^= previous[i];
        }
    }

    /** Applies one S-box to all bytes of the state. / 상태의 모든 바이트에 지정한 치환표를 적용한다.
     * @param state current block / 현재 블록
     * @param table forward or inverse substitution table / 정방향 또는 역방향 치환표
     */
    private static void substitute(byte[] state, int[] table) {
        // 각 바이트를 치환표의 값으로 바꾼다.
        for (int i = 0; i < BLOCK; i++) {
            state[i] = (byte) table[state[i] & 255];
        }
    }

    /** Rotates the rows in the column-major AES state. / 열 우선 AES 상태의 각 행을 순환 이동한다.
     * @param state current block / 현재 블록
     * @param inverse whether to reverse the rotations / 역방향으로 이동할지 여부
     */
    private static void shiftRows(byte[] state, boolean inverse) {
        // 1행과 3행은 서로 반대 방향으로 한 칸씩 이동한다.
        if (inverse) {
            rotateRowLeft(state, 3);
            rotateRowRight(state, 1);
        } else {
            rotateRowLeft(state, 1);
            rotateRowRight(state, 3);
        }
        byte temporary = state[2];
        state[2] = state[10];
        state[10] = temporary;
        temporary = state[6];
        state[6] = state[14];
        state[14] = temporary;
    }

    /** Rotates the selected row left by one column. / 지정한 행을 왼쪽으로 한 열 순환 이동한다.
     * @param state current block / 현재 블록
     * @param row row index / 행 인덱스
     */
    private static void rotateRowLeft(byte[] state, int row) {
        byte first = state[row];
        state[row] = state[row + 4];
        state[row + 4] = state[row + 8];
        state[row + 8] = state[row + 12];
        state[row + 12] = first;
    }

    /** Rotates the selected row right by one column. / 지정한 행을 오른쪽으로 한 열 순환 이동한다.
     * @param state current block / 현재 블록
     * @param row row index / 행 인덱스
     */
    private static void rotateRowRight(byte[] state, int row) {
        byte last = state[row + 12];
        state[row + 12] = state[row + 8];
        state[row + 8] = state[row + 4];
        state[row + 4] = state[row];
        state[row] = last;
    }

    /** Multiplies each column by the forward or inverse AES matrix. / 각 열에 정방향 또는 역방향 AES 행렬을 곱한다.
     * @param state current block / 현재 블록
     * @param inverse whether to undo the column mixing / 열 혼합을 되돌릴지 여부
     */
    private static void mixColumns(byte[] state, boolean inverse) {
        // 서로 독립인 네 열에 대해 GF(256) 행렬을 적용한다.
        for (int i = 0; i < BLOCK; i += 4) {
            int a = state[i] & 255;
            int b = state[i + 1] & 255;
            int c = state[i + 2] & 255;
            int d = state[i + 3] & 255;
            if (inverse) {
                // 역행렬을 먼저 반대 성분의 보정으로 바꾼 뒤 같은 정방향 행렬을 적용한다.
                int u = multiplyTwo(multiplyTwo(a ^ c));
                int v = multiplyTwo(multiplyTwo(b ^ d));
                a ^= u;
                c ^= u;
                b ^= v;
                d ^= v;
            }
            int sum = a ^ b ^ c ^ d;
            state[i] = (byte) (a ^ sum ^ multiplyTwo(a ^ b));
            state[i + 1] = (byte) (b ^ sum ^ multiplyTwo(b ^ c));
            state[i + 2] = (byte) (c ^ sum ^ multiplyTwo(c ^ d));
            state[i + 3] = (byte) (d ^ sum ^ multiplyTwo(d ^ a));
        }
    }

    /** Multiplies a field byte by x modulo the AES polynomial. / AES 다항식으로 나눈 유한체에서 바이트에 x를 곱한다.
     * @param value unsigned byte / 부호 없는 바이트
     * @return product in GF(256) / GF(256)의 곱
     */
    private static int multiplyTwo(int value) {
        return ((value << 1) ^ (0x11B & -(value >>> 7))) & 255;
    }

    /** Computes one product for the public S-box construction. / 공개 치환표를 만드는 유한체 곱을 계산한다.
     * @param a first factor / 첫 인수
     * @param b second factor / 둘째 인수
     * @return field product / 유한체의 곱
     */
    private static int multiply(int a, int b) {
        int product = 0;
        // 둘째 인수의 비트에 대응하는 항을 더한 뒤 다음 차수로 이동한다.
        for (int i = 0; i < 8; i++) {
            product ^= a & -(b & 1);
            a = multiplyTwo(a);
            b >>>= 1;
        }
        return product;
    }

    /** Raises a field value to the 254th power to obtain its multiplicative inverse. / 유한체 값의 254제곱으로 곱셈 역원을 구한다.
     * @param value field element / 유한체 원소
     * @return inverse, or zero for zero / 역원 또는 입력이 0이면 0
     */
    private static int reciprocal(int value) {
        int result = 1;
        // 고정 지수의 비트를 확인해 제곱과 곱을 반복한다.
        for (int exponent = 254; exponent > 0; exponent >>>= 1) {
            if ((exponent & 1) != 0) {
                result = multiply(result, value);
            }
            value = multiply(value, value);
        }
        return result;
    }

    /** Rotates the bits within one field byte. / 유한체 바이트 안의 비트를 순환 이동한다.
     * @param value unsigned byte / 부호 없는 바이트
     * @param count left rotation count / 왼쪽 순환 이동할 비트 수
     * @return rotated byte / 순환 이동한 바이트
     */
    private static int rotateByte(int value, int count) {
        return ((value << count) | (value >>> (8 - count))) & 255;
    }
}
