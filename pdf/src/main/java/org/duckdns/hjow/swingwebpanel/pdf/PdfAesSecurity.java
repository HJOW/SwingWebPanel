package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Map;

/** Authenticates AES-256 standard security revisions 5 and 6. / AES-256 표준 보안 개정 5·6의 암호를 확인한다. */
final class PdfAesSecurity {

    /** Size of the validation hash and document key. / 확인 해시와 문서 키의 바이트 수. */
    private static final int KEY_BYTES = 32;
    /** Size of a user or owner credential with its two salts. / 솔트 두 개를 포함한 사용자 또는 소유자 확인 값 길이. */
    private static final int CREDENTIAL_BYTES = 48;
    /** Size of a validation or key salt. / 확인 또는 키 솔트의 길이. */
    private static final int SALT_BYTES = 8;
    /** Offset of the key salt in a credential. / 확인 값에서 키 솔트의 시작 위치. */
    private static final int KEY_SALT = KEY_BYTES + SALT_BYTES;

    /** Prevents instantiation of the authentication utility. / 암호 확인 도우미의 인스턴스 생성을 막는다. */
    private PdfAesSecurity() {
    }

    /** Authenticates a password, unwraps the file key and verifies the encrypted permissions block. / 암호를 확인하고 파일 키를 풀어 암호화된 권한 블록과 대조한다.
     * @param entries encryption dictionary / 암호화 사전
     * @param password Unicode user or owner password / 유니코드 사용자 또는 소유자 암호
     * @param hardened true for revision 6, false for revision 5 / 개정 6이면 true, 개정 5이면 false
     * @param flags encryption dictionary permission word / 암호화 사전의 권한 비트
     * @param metadataEncrypted whether the default metadata stream is encrypted / 기본 메타데이터 스트림 암호화 여부
     * @return authenticated file key, owned by the caller / 암호 확인을 마친 파일 키. 호출자에게 소유권을 넘긴다.
     * @throws IOException on invalid credentials, wrong password or cancellation / 확인 값 오류·잘못된 암호·중단 시
     */
    static byte[] open(Map<String, PdfObject> entries, char[] password, boolean hardened, int flags, boolean metadataEncrypted)
            throws IOException {
        byte[] owner = credential(entries, "O");
        byte[] user = credential(entries, "U");
        byte[] ownerKey = PdfSecurity.exactString(entries, "OE", KEY_BYTES);
        byte[] userKey = PdfSecurity.exactString(entries, "UE", KEY_BYTES);
        byte[] permissions = PdfSecurity.exactString(entries, "Perms", PdfAes.BLOCK);
        byte[] prepared = PdfPassword.prepare(password);
        byte[] key = null;
        boolean authenticated = false;
        try {
            if (matches(prepared, user, null, hardened)) {
                key = unwrap(prepared, user, null, hardened, userKey);
            } else if (matches(prepared, owner, user, hardened)) {
                key = unwrap(prepared, owner, user, hardened, ownerKey);
            } else {
                throw PdfSecurity.passwordRequired();
            }
            verifyPermissions(key, permissions, flags, metadataEncrypted);
            authenticated = true;
            return key;
        } finally {
            Arrays.fill(prepared, (byte) 0);
            if (!authenticated && key != null) {
                Arrays.fill(key, (byte) 0);
            }
        }
    }

    /** Reads the hash and salts, allowing the trailing bytes produced by Acrobat XI. / Acrobat XI가 뒤에 붙인 바이트를 허용하며 해시와 솔트를 읽는다.
     * @param entries encryption dictionary / 암호화 사전
     * @param name credential key, O or U / 확인 값 키 O 또는 U
     * @return exactly the bytes used by the password algorithm / 암호 알고리즘에서 사용하는 정확한 바이트
     * @throws PdfException if the required bytes are absent / 필요한 바이트가 없을 때
     */
    private static byte[] credential(Map<String, PdfObject> entries, String name) throws PdfException {
        PdfObject value = entries.get(name);
        if (value == null || value.type != PdfObject.Type.STRING) {
            throw new PdfException(PdfException.Kind.INVALID_FORMAT, "Invalid PDF encryption /" + name + " string");
        }
        byte[] bytes = value.stringBytes();
        if (bytes.length < CREDENTIAL_BYTES) {
            throw new PdfException(PdfException.Kind.INVALID_FORMAT, "Invalid PDF encryption /" + name + " length");
        }
        return bytes.length == CREDENTIAL_BYTES ? bytes : Arrays.copyOf(bytes, CREDENTIAL_BYTES);
    }

    /** Compares the computed validation hash with the credential's first 32 bytes. / 계산한 확인 해시를 확인 값의 앞 32바이트와 비교한다.
     * @param password prepared password / 전처리한 암호
     * @param credential user or owner credential / 사용자 또는 소유자 확인 값
     * @param user full user entry for owner validation, otherwise null / 소유자 검증의 사용자 값 전체 또는 null
     * @param hardened whether revision 6 hashing is required / 개정 6 해싱을 쓰는지 여부
     * @return true when the supplied password matches / 입력한 암호가 일치하면 true
     * @throws IOException on cancellation / 중단되었을 때
     */
    private static boolean matches(byte[] password, byte[] credential, byte[] user, boolean hardened) throws IOException {
        byte[] calculated = hash(password, credential, KEY_BYTES, user, hardened);
        try {
            int difference = 0;
            // 모든 비교 바이트를 확인한 뒤에 일치 여부를 정한다.
            for (int i = 0; i < KEY_BYTES; i++) {
                difference |= credential[i] ^ calculated[i];
            }
            return difference == 0;
        } finally {
            Arrays.fill(calculated, (byte) 0);
        }
    }

    /** Unwraps the file key with the selected credential's key salt and a zero IV. / 확인 값의 키 솔트와 0 IV를 사용해 파일 키를 복호화한다.
     * @param password prepared password / 전처리한 암호
     * @param credential selected user or owner credential / 선택한 사용자 또는 소유자 확인 값
     * @param user full user entry for owner validation, otherwise null / 소유자 검증의 사용자 값 전체 또는 null
     * @param hardened whether revision 6 hashing is required / 개정 6 해싱을 쓰는지 여부
     * @param wrapped encrypted file key / 암호화된 파일 키
     * @return clear file key / 평문 파일 키
     * @throws IOException on cancellation / 중단되었을 때
     */
    private static byte[] unwrap(byte[] password, byte[] credential, byte[] user, boolean hardened, byte[] wrapped) throws IOException {
        byte[] key = hash(password, credential, KEY_SALT, user, hardened);
        PdfAes aes = new PdfAes(key);
        try {
            return aes.cbc(wrapped, 0, wrapped.length, new byte[PdfAes.BLOCK], false);
        } finally {
            aes.destroy();
            Arrays.fill(key, (byte) 0);
        }
    }

    /** Computes a validation or wrapping key for revision 5 or 6. / 개정 5 또는 6의 확인 키 또는 파일 키를 풀 암호 키를 계산한다.
     * @param password prepared password / 전처리한 암호
     * @param credential selected user or owner credential / 선택한 사용자 또는 소유자 확인 값
     * @param saltOffset salt location in the credential / 확인 값의 솔트 위치
     * @param user full user entry for the owner calculation, otherwise null / 소유자 검증의 사용자 값 전체 또는 null
     * @param hardened whether revision 6 Algorithm 2.B is required / 개정 6 알고리즘 2.B 필요 여부
     * @return 32-byte hash / 32바이트 해시
     * @throws IOException on cancellation / 중단되었을 때
     */
    private static byte[] hash(byte[] password, byte[] credential, int saltOffset, byte[] user, boolean hardened) throws IOException {
        MessageDigest digest = PdfSecurity.digest("SHA-256");
        digest.update(password);
        digest.update(credential, saltOffset, SALT_BYTES);
        if (user != null) {
            digest.update(user);
        }
        byte[] key = digest.digest();
        if (!hardened) {
            return key;
        }
        int rounds = 0;
        int tail;
        try {
            // 최소 64라운드를 수행하고 마지막 암호문 바이트에 따라 종료한다.
            do {
                PdfInput.checkInterrupted();
                byte[] encrypted = round(password, key, user);
                try {
                    int selector = 0;
                    // 256을 3으로 나눈 나머지가 1이므로 첫 16바이트 합의 나머지를 사용한다.
                    for (int i = 0; i < PdfAes.BLOCK; i++) {
                        selector += encrypted[i] & 255;
                    }
                    tail = encrypted[encrypted.length - 1] & 255;
                    Arrays.fill(key, (byte) 0);
                    key = PdfSecurity.digest(digestName(selector % 3)).digest(encrypted);
                } finally {
                    Arrays.fill(encrypted, (byte) 0);
                }
                rounds++;
            } while (rounds < 64 || tail > rounds - 32);
            return Arrays.copyOf(key, KEY_BYTES);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    /** Computes the CBC part of one Algorithm 2.B round. / 알고리즘 2.B 라운드 한 번의 CBC 연산을 계산한다.
     * @param password prepared password / 전처리한 암호
     * @param current current hash, including its entire SHA output / SHA 출력을 전부 담은 현재 해시
     * @param user optional owner calculation input / 선택 소유자 계산 입력
     * @return CBC-encrypted repetition / CBC로 암호화한 반복 입력
     * @throws IOException on cancellation / 중단되었을 때
     */
    private static byte[] round(byte[] password, byte[] current, byte[] user) throws IOException {
        int segment = password.length + current.length + (user == null ? 0 : user.length);
        byte[] repeated = new byte[64 * segment];
        System.arraycopy(password, 0, repeated, 0, password.length);
        System.arraycopy(current, 0, repeated, password.length, current.length);
        if (user != null) {
            System.arraycopy(user, 0, repeated, password.length + current.length, user.length);
        }
        // 준비한 구간을 두 배씩 복사해 같은 바이트열의 64회 반복을 만든다.
        for (int size = segment; size < repeated.length; size *= 2) {
            System.arraycopy(repeated, 0, repeated, size, size);
        }
        byte[] aesKey = Arrays.copyOf(current, PdfAes.BLOCK);
        byte[] iv = Arrays.copyOfRange(current, PdfAes.BLOCK, KEY_BYTES);
        PdfAes aes = new PdfAes(aesKey);
        try {
            return aes.cbc(repeated, 0, repeated.length, iv, true);
        } finally {
            aes.destroy();
            Arrays.fill(aesKey, (byte) 0);
            Arrays.fill(iv, (byte) 0);
            Arrays.fill(repeated, (byte) 0);
        }
    }

    /** Selects the SHA-2 digest required by the round selector. / 라운드 선택자가 요구하는 SHA-2 해시를 선택한다.
     * @param selector value from zero to two / 0부터 2까지의 값
     * @return JRE digest algorithm name / JRE의 해시 알고리즘 이름
     */
    private static String digestName(int selector) {
        if (selector == 0) {
            return "SHA-256";
        }
        return selector == 1 ? "SHA-384" : "SHA-512";
    }

    /** Verifies the P flags, metadata switch and fixed marker in AES-ECB Perms. / AES-ECB Perms의 P 권한 비트, 메타데이터 설정, 고정 표식을 검사한다.
     * @param key authenticated file key / 암호 확인을 마친 파일 키
     * @param encoded encrypted permissions block / 암호화된 권한 블록
     * @param flags expected permission word / 기대하는 권한 비트 값
     * @param metadataEncrypted expected metadata setting / 기대하는 메타데이터 암호화 설정
     * @throws IOException when the block is inconsistent or processing is cancelled / 블록이 일치하지 않거나 중단되었을 때
     */
    private static void verifyPermissions(byte[] key, byte[] encoded, int flags, boolean metadataEncrypted) throws IOException {
        PdfAes aes = new PdfAes(key);
        try {
            byte[] block = aes.block(encoded, false);
            try {
                int difference = 0;
                // P를 리틀 엔디언 순서의 32비트 값으로 확인한다.
                for (int i = 0; i < 4; i++) {
                    difference |= (block[i] & 255) ^ ((flags >>> (8 * i)) & 255);
                    difference |= (block[i + 4] & 255) ^ 255;
                }
                difference |= block[8] ^ (metadataEncrypted ? 'T' : 'F');
                difference |= (block[9] ^ 'a') | (block[10] ^ 'd') | (block[11] ^ 'b');
                if (difference != 0) {
                    throw new PdfException(PdfException.Kind.INVALID_FORMAT, "Invalid PDF AES-256 Perms block");
                }
            } finally {
                Arrays.fill(block, (byte) 0);
            }
        } finally {
            aes.destroy();
        }
    }
}
