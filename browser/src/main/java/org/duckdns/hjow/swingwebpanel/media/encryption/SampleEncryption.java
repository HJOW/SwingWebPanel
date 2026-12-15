package org.duckdns.hjow.swingwebpanel.media.encryption;

import java.security.GeneralSecurityException;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.crypto.Aes;
import org.duckdns.hjow.swingwebpanel.crypto.AesModes;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Common Encryption parameters for one ISO BMFF sample. / ISO BMFF 표본 하나의 공통 암호화 매개변수. */
public final class SampleEncryption {
    /** Size of an AES block or a Clear Key identifier. / AES 블록 또는 Clear Key 식별자의 크기. */
    private static final int BLOCK = 16;
    /** True for the CBCS scheme, false for the CENC scheme. / CBCS 방식은 true, CENC 방식은 false. */
    private final boolean cbcs;
    /** Identifier of the key required by this sample. / 이 표본이 필요로 하는 키의 식별자. */
    private final byte[] keyId;
    /** Initial block with a zero suffix for a short IV. / 짧은 IV의 뒷부분을 0으로 채운 초기 블록. */
    private final byte[] iv;
    /** Number of protected blocks per CBC pattern. / CBC 패턴당 보호된 블록 수. */
    private final int encryptedBlocks;
    /** Number of clear blocks per CBC pattern. / CBC 패턴당 평문 블록 수. */
    private final int skippedBlocks;
    /** Protected spans within the sample, as offset and length pairs. / 표본 내부 보호 영역의 위치와 길이 쌍. */
    private final int[] spans;
    /** Expected byte length of the complete sample. / 전체 표본의 예상 바이트 길이. */
    private final int sampleLength;

    /**
     * Validates sample protection metadata and copies the key identifier and IV.
     * 표본 보호 메타데이터를 확인하고 키 식별자와 IV를 복사한다.
     *
     * @param scheme cenc or cbcs protection scheme / cenc 또는 cbcs 보호 방식
     * @param keyId AES-128 key identifier / AES-128 키 식별자
     * @param iv per-sample or constant initialization vector / 표본별 또는 상수 초기화 벡터
     * @param encryptedBlocks encrypted blocks per pattern / 패턴당 암호화 블록 수
     * @param skippedBlocks clear blocks per pattern / 패턴당 평문 블록 수
     * @param subsamples alternating clear and protected byte counts, empty for a whole sample / 평문·보호 바이트 수 쌍, 빈 배열은 표본 전체
     * @param sampleLength byte length of the sample / 표본의 바이트 길이
     * @throws MediaException if the auxiliary metadata is invalid / 보조 메타데이터가 유효하지 않을 때
     */
    public SampleEncryption(String scheme, byte[] keyId, byte[] iv, int encryptedBlocks,
            int skippedBlocks, int[] subsamples, int sampleLength) throws MediaException {
        cbcs = "cbcs".equals(scheme);
        if (!cbcs && !"cenc".equals(scheme)) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "Unsupported common encryption scheme");
        }
        // 암호 설정과 평문·보호 영역을 입력 표본의 크기와 대조한다.
        if (sampleLength < 0 || keyId.length != BLOCK || iv.length != 8 && iv.length != BLOCK
                || (subsamples.length & 1) != 0 || encryptedBlocks < 0 || encryptedBlocks > 15
                || skippedBlocks < 0 || skippedBlocks > 15 || encryptedBlocks == 0 && skippedBlocks != 0
                || !cbcs && encryptedBlocks != 0) {
            throw new MediaException(MediaException.Kind.CORRUPT, "Invalid sample protection parameters");
        }
        this.keyId = keyId.clone();
        this.iv = Arrays.copyOf(iv, BLOCK);
        this.encryptedBlocks = encryptedBlocks;
        this.skippedBlocks = skippedBlocks;
        this.sampleLength = sampleLength;
        if (subsamples.length == 0) {
            spans = new int[] {0, sampleLength};
            return;
        }
        spans = new int[subsamples.length];
        long offset = 0;
        // 보호 범위 앞의 평문과 암호문을 함께 계산해 오버플로와 경계 이탈을 확인한다.
        for (int i = 0; i < subsamples.length; i += 2) {
            int clear = subsamples[i];
            int protectedBytes = subsamples[i + 1];
            if (clear < 0 || protectedBytes < 0 || clear == 0 && protectedBytes == 0
                    || offset + clear + protectedBytes > sampleLength) {
                throw new MediaException(MediaException.Kind.CORRUPT, "Invalid encrypted subsample extent");
            }
            offset += clear;
            spans[i] = (int) offset;
            spans[i + 1] = protectedBytes;
            offset += protectedBytes;
        }
        if (offset != sampleLength) {
            throw new MediaException(MediaException.Kind.CORRUPT, "Incomplete encrypted sample extents");
        }
    }

    /** Returns a key identifier for lookup. / 조회할 키 식별자를 복사해 반환한다. */
    public byte[] keyId() {
        return keyId.clone();
    }

    /**
     * Returns a decrypted copy of the sample. / 표본의 복호된 복사본을 반환한다.
     *
     * @param input bytes of the complete sample / 전체 표본 바이트
     * @param key AES-128 key, or null while unavailable / AES-128 키, 사용 전이면 null
     * @return plaintext sample / 복호된 표본
     * @throws MediaException for an invalid sample or a missing key / 표본이 유효하지 않거나 키가 없을 때
     */
    public byte[] decrypt(byte[] input, byte[] key) throws MediaException {
        if (input.length != sampleLength) {
            throw new MediaException(MediaException.Kind.CORRUPT, "Encrypted sample size changed");
        }
        if (key == null) {
            throw new MediaException(MediaException.Kind.KEY_REQUIRED, "Waiting for a common encryption key");
        }
        if (key.length != BLOCK) {
            throw new MediaException(MediaException.Kind.CORRUPT, "Expected an AES-128 media key");
        }
        Aes cipher = new Aes(key);
        try {
            return cbcs ? decryptCbc(cipher, input) : decryptCtr(cipher, input);
        } finally {
            cipher.destroy();
        }
    }

    /** Runs one counter stream over the concatenated protected bytes. / 보호 바이트를 이어 붙여 카운터 스트림 하나를 적용한다. */
    private byte[] decryptCtr(Aes cipher, byte[] input) throws MediaException {
        try {
            if (spans.length == 2 && spans[1] == sampleLength) {
                return AesModes.ctr(cipher, iv, 64, input);
            }
            int length = 0;
            // 평문 바이트를 제외한 전체 암호문 크기를 구한다.
            for (int i = 1; i < spans.length; i += 2) {
                length += spans[i];
            }
            byte[] protectedBytes = new byte[length];
            int position = 0;
            // 평문을 뛰어넘어 암호문을 순서대로 모은다.
            for (int i = 0; i < spans.length; i += 2) {
                System.arraycopy(input, spans[i], protectedBytes, position, spans[i + 1]);
                position += spans[i + 1];
            }
            byte[] clear = AesModes.ctr(cipher, iv, 64, protectedBytes);
            byte[] output = input.clone();
            position = 0;
            // 복호된 보호 바이트를 원래 표본 위치에 되돌린다.
            for (int i = 0; i < spans.length; i += 2) {
                System.arraycopy(clear, position, output, spans[i], spans[i + 1]);
                position += spans[i + 1];
            }
            Arrays.fill(clear, (byte) 0);
            return output;
        } catch (GeneralSecurityException failure) {
            throw new MediaException(MediaException.Kind.CORRUPT, "Invalid sample counter parameters", failure);
        }
    }

    /** Restarts CBC at each protected span and chains only encrypted whole blocks. / 보호 영역마다 CBC를 다시 시작하고 암호화된 완전한 블록만 연결한다. */
    private byte[] decryptCbc(Aes cipher, byte[] input) {
        byte[] output = input.clone();
        // 보호 영역마다 독립 IV를 적용하며 마지막 불완전한 블록은 평문으로 둔다.
        for (int i = 0; i < spans.length; i += 2) {
            int offset = spans[i];
            int remaining = spans[i + 1] / BLOCK;
            byte[] previous = iv;
            int previousOffset = 0;
            // 패턴이 없는 경우 영역의 전체 블록을 연속 복호화한다.
            while (remaining > 0) {
                int count = encryptedBlocks == 0 ? remaining : Math.min(remaining, encryptedBlocks);
                cipher.decryptBlocks(input, offset, output, offset, count);
                // 원본 암호문을 체인으로 사용해 건너뛴 평문 블록을 연결에서 제외한다.
                for (int block = 0; block < count; block++) {
                    // 현재 블록을 IV 또는 이전 암호문과 배타적 논리합한다.
                    for (int k = 0; k < BLOCK; k++) {
                        output[offset + k] ^= previous[previousOffset + k];
                    }
                    previous = input;
                    previousOffset = offset;
                    offset += BLOCK;
                }
                int skipped = Math.min(skippedBlocks, remaining - count);
                offset += skipped * BLOCK;
                remaining -= count + skipped;
            }
        }
        return output;
    }
}
