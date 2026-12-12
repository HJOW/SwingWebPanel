package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Authenticates the standard PDF security handler and decrypts file objects. / PDF 표준 보안 처리기의 암호를 확인하고 파일 객체를 복호화한다. */
final class PdfSecurity {

    /** Standard legacy password padding from ISO 32000-1 Algorithm 2. / ISO 32000-1 알고리즘 2의 구형 암호 채움 바이트. */
    private static final byte[] PADDING = { 0x28, (byte) 0xBF, 0x4E, 0x5E, 0x4E, 0x75, (byte) 0x8A, 0x41,
        0x64, 0, 0x4E, 0x56, (byte) 0xFF, (byte) 0xFA, 1, 8, 0x2E, 0x2E, 0, (byte) 0xB6, (byte) 0xD0,
        0x68, 0x3E, (byte) 0x80, 0x2F, 0x0C, (byte) 0xA9, (byte) 0xFE, 0x64, 0x53, 0x69, 0x7A };

    /** File key obtained from either the user or owner password. / 사용자 또는 소유자 암호로 얻은 파일 키. */
    private final byte[] fileKey;
    /** Selected stream, string and metadata filters. / 선택한 스트림·문자열·메타데이터 필터. */
    private final PdfCryptFilters filters;
    /** Whether the document has released the key. / 문서가 키를 해제했는지 여부. */
    private boolean closed;

    /** Takes ownership of an authenticated file key. / 암호 확인을 마친 파일 키의 소유권을 넘겨받는다.
     * @param fileKey derived file key / 파생한 파일 키
     * @param filters selected crypt filters / 선택한 암호 필터
     */
    private PdfSecurity(byte[] fileKey, PdfCryptFilters filters) {
        this.fileKey = fileKey;
        this.filters = filters;
    }

    /** Opens the standard security handler with a user or owner password. / 사용자 또는 소유자 암호로 표준 보안 처리기를 연다.
     * @param dictionary encryption dictionary / 암호화 사전
     * @param identifiers trailer ID array / 트레일러의 ID 배열
     * @param password password, or null to try an empty password / 암호 또는 빈 암호를 시도하려면 null
     * @return unlocked handler / 잠금을 해제한 처리기
     * @throws IOException if the dictionary, password or requested handler is invalid / 사전·암호·처리기 오류 시
     */
    static PdfSecurity open(PdfObject dictionary, PdfObject identifiers, char[] password) throws IOException {
        Map<String, PdfObject> fields = PdfCatalog.dictionary(dictionary, "Encrypt");
        PdfObject filter = fields.get("Filter");
        if (filter == null || filter.type != PdfObject.Type.NAME || !"Standard".equals(filter.name())) {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "PDF security handler is not Standard");
        }
        long revision = integer(fields, "R");
        long version = integer(fields, "V");
        boolean legacy = (version == 1 && (revision == 2 || revision == 3)) || (version == 2 && revision == 3);
        boolean r4 = version == 4 && revision == 4;
        if (version == 5 && (revision == 5 || revision == 6)) {
            PdfCryptFilters filters = PdfCryptFilters.read(fields, 32);
            byte[] key = PdfAesSecurity.open(fields, password, revision == 6, permissionWord(fields), filters.metadataEncrypted);
            return new PdfSecurity(key, filters);
        }
        if (!legacy && !r4) {
            throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF security revision " + revision + " /V " + version);
        }
        long keyBits = r4 ? 128 : legacyKeyBits(fields, version);
        if (keyBits < 40 || keyBits > 128 || (keyBits & 7) != 0) {
            throw invalid("Invalid PDF RC4 key length");
        }
        int flags = permissionWord(fields);
        byte[] owner = exactString(fields, "O", 32);
        byte[] user = exactString(fields, "U", 32);
        byte[] id = firstIdentifier(identifiers);
        int keyLength = (int) (keyBits / 8);
        PdfCryptFilters filters = r4 ? PdfCryptFilters.read(fields, keyLength) : PdfCryptFilters.legacy(keyLength);
        byte[] encoded = PdfDocEncoding.encodePrefix(password, 32);
        if (encoded == null) {
            throw passwordRequired();
        }
        try {
            byte[] key = authenticate(encoded, owner, user, id, flags, keyLength, revision >= 3, filters.metadataEncrypted);
            return new PdfSecurity(key, filters);
        } finally {
            Arrays.fill(encoded, (byte) 0);
        }
    }

    /** Interprets the signed or unsigned syntax of the 32-bit permission word. / 부호 있는 또는 부호 없는 표기의 32비트 권한 값을 해석한다.
     * @param fields encryption dictionary / 암호화 사전
     * @return permission flags without reordering bytes / 바이트 순서를 바꾸지 않은 권한 비트
     * @throws PdfException when the value is absent or out of range / 값이 누락되었거나 범위를 넘을 때
     */
    private static int permissionWord(Map<String, PdfObject> fields) throws PdfException {
        long flags = integer(fields, "P");
        if (flags < Integer.MIN_VALUE || flags > 0xFFFFFFFFL) {
            throw invalid("Invalid PDF encryption permission word");
        }
        return (int) flags;
    }

    /** Gets the permitted variable or fixed key length in pre-crypt-filter versions. / 암호 필터 이전 버전의 가변 또는 고정 키 길이를 얻는다.
     * @param fields encryption dictionary / 암호화 사전
     * @param version encryption algorithm version / 암호 알고리즘 버전
     * @return bit length / 비트 길이
     * @throws PdfException when an explicit key length is not an integer / 명시한 키 길이가 정수가 아닐 때
     */
    private static long legacyKeyBits(Map<String, PdfObject> fields, long version) throws PdfException {
        return version == 1 || !fields.containsKey("Length") ? 40 : integer(fields, "Length");
    }

    /** Tries the supplied legacy password as user and as owner. / 입력한 구형 암호를 사용자 암호와 소유자 암호로 검사한다.
     * @param password password bytes / 암호 바이트
     * @param owner owner validation entry / 소유자 검증 값
     * @param user user validation entry / 사용자 검증 값
     * @param id first file identifier / 첫 문서 식별자
     * @param flags permission word / 권한 비트 값
     * @param keyLength file key length / 파일 키 길이
     * @param extended whether revision 3 operations apply / 개정 3 연산 적용 여부
     * @param metadataEncrypted whether metadata is protected / 메타데이터 암호화 여부
     * @return file key / 파일 키
     * @throws IOException on cancellation or an incorrect password / 중단 또는 잘못된 암호 시
     */
    private static byte[] authenticate(byte[] password, byte[] owner, byte[] user, byte[] id, int flags, int keyLength,
            boolean extended, boolean metadataEncrypted) throws IOException {
        byte[] key = userKey(password, owner, id, flags, keyLength, extended, metadataEncrypted);
        if (matchesUser(key, user, id, extended)) {
            return key;
        }
        Arrays.fill(key, (byte) 0);
        byte[] actualPassword = recoverUserPassword(password, owner, keyLength, extended);
        try {
            key = userKey(actualPassword, owner, id, flags, keyLength, extended, metadataEncrypted);
            if (matchesUser(key, user, id, extended)) {
                return key;
            }
            Arrays.fill(key, (byte) 0);
            throw passwordRequired();
        } finally {
            Arrays.fill(actualPassword, (byte) 0);
        }
    }

    /** Derives the legacy file key (ISO 32000-1 Algorithm 2). / 구형 파일 키를 파생한다(ISO 32000-1 알고리즘 2).
     * @param password encoded user password / 인코딩한 사용자 암호
     * @param owner owner value from Encrypt / Encrypt의 소유자 값
     * @param id first file identifier / 첫 문서 식별자
     * @param flags permission word / 권한 비트 값
     * @param length requested key bytes / 필요한 키 바이트 수
     * @param extended whether to repeat the hash / 해시 반복 여부
     * @param metadataEncrypted whether metadata is protected / 메타데이터 암호화 여부
     * @return file key / 파일 키
     */
    private static byte[] userKey(byte[] password, byte[] owner, byte[] id, int flags, int length, boolean extended,
            boolean metadataEncrypted) {
        MessageDigest md5 = digest("MD5");
        byte[] padded = pad(password);
        md5.update(padded);
        Arrays.fill(padded, (byte) 0);
        md5.update(owner);
        // 권한 값의 최하위 바이트부터 해시에 넣는다.
        for (int i = 0; i < 4; i++) {
            md5.update((byte) (flags >>> (i * 8)));
        }
        md5.update(id);
        if (!metadataEncrypted) {
            // 개정 4에서 평문 메타데이터를 지정하면 FF를 네 바이트 추가한다.
            for (int i = 0; i < 4; i++) {
                md5.update((byte) 0xFF);
            }
        }
        byte[] current = md5.digest();
        if (extended) {
            current = repeatDigest(md5, current, length);
        }
        return keyPrefix(current, length);
    }

    /** Authenticates a derived key against the Encrypt U entry. / 파생한 키를 Encrypt의 U와 대조해 확인한다.
     * @param key candidate document key / 문서 키 후보
     * @param expected user validation entry / 사용자 검증 값
     * @param id first file identifier / 첫 문서 식별자
     * @param extended whether the validation is for revision 3 / 개정 3 검증 여부
     * @return true for a matching key / 키가 일치하면 true
     * @throws IOException if processing is interrupted / 처리가 중단되었을 때
     */
    private static boolean matchesUser(byte[] key, byte[] expected, byte[] id, boolean extended) throws IOException {
        byte[] contents;
        if (extended) {
            MessageDigest md5 = digest("MD5");
            md5.update(PADDING);
            contents = md5.digest(id);
            // 검증 값은 키의 배타적 논리합을 바꾸며 스무 번 RC4 처리한 결과다.
            for (int i = 0; i < 20; i++) {
                rc4Iteration(contents, key, i);
            }
        } else {
            contents = PADDING.clone();
            rc4(contents, key);
        }
        int difference = 0;
        // 개정 3의 U는 앞 16바이트만 비교한다.
        for (int i = 0; i < contents.length; i++) {
            difference |= contents[i] ^ expected[i];
        }
        Arrays.fill(contents, (byte) 0);
        return difference == 0;
    }

    /** Decrypts the padded user password with the supplied owner password. / 입력한 소유자 암호로 패딩된 사용자 암호를 복호화한다.
     * @param password encoded owner password / 인코딩한 소유자 암호
     * @param entry owner entry O / 소유자 항목 O
     * @param length key length in bytes / 키 바이트 길이
     * @param extended whether to use revision 3 iteration / 개정 3 반복 사용 여부
     * @return candidate padded user password / 패딩한 사용자 암호 후보
     * @throws IOException if processing is interrupted / 처리가 중단되었을 때
     */
    private static byte[] recoverUserPassword(byte[] password, byte[] entry, int length, boolean extended) throws IOException {
        MessageDigest md5 = digest("MD5");
        byte[] padded = pad(password);
        byte[] current = md5.digest(padded);
        Arrays.fill(padded, (byte) 0);
        if (extended) {
            current = repeatDigest(md5, current, current.length);
        }
        byte[] key = keyPrefix(current, length);
        byte[] data = entry.clone();
        try {
            // 암호화의 역순으로 배타적 논리합을 적용한 키를 사용한다.
            for (int round = extended ? 19 : 0; round >= 0; round--) {
                rc4Iteration(data, key, round);
            }
            return data;
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    /** Repeats the MD5 digest 50 times over its required prefix. / MD5 해시의 필요한 접두부를 50번 다시 해싱한다.
     * @param md5 digest instance / 해시 객체
     * @param value first digest output / 초기 해시 출력
     * @param length bytes of each digest used for the next round / 다음 반복에서 각 해시로부터 사용할 바이트 수
     * @return final digest output / 최종 해시 출력
     */
    private static byte[] repeatDigest(MessageDigest md5, byte[] value, int length) {
        // 이전 해시 출력의 지정 부분만 다음 반복의 입력으로 쓴다.
        for (int i = 0; i < 50; i++) {
            md5.update(value, 0, length);
            Arrays.fill(value, (byte) 0);
            value = md5.digest();
        }
        return value;
    }

    /** Copies a key prefix and clears the intermediate digest. / 키 접두부를 복사하고 중간 해시 값을 지운다.
     * @param digest complete hash output / 전체 해시 출력
     * @param length required key bytes / 필요한 키 바이트 수
     * @return truncated key / 잘라 낸 키
     */
    private static byte[] keyPrefix(byte[] digest, int length) {
        byte[] key = Arrays.copyOf(digest, length);
        Arrays.fill(digest, (byte) 0);
        return key;
    }

    /** Completes a legacy password to 32 bytes with standard padding. / 표준 패딩으로 구형 암호의 길이를 32바이트로 맞춘다.
     * @param password encoded password / 인코딩한 암호
     * @return 32-byte padded password / 패딩한 32바이트 암호
     */
    private static byte[] pad(byte[] password) {
        int length = Math.min(password.length, PADDING.length);
        byte[] padded = Arrays.copyOf(password, PADDING.length);
        System.arraycopy(PADDING, 0, padded, length, PADDING.length - length);
        return padded;
    }

    /** Recursively decrypts the string values of one uncompressed indirect object. / 압축되지 않은 간접 객체 하나의 문자열 값을 재귀적으로 복호화한다.
     * @param value object whose strings are encrypted / 암호화한 문자열이 들어 있는 객체
     * @param reference object number and generation / 객체 번호와 세대 번호
     * @return value with decrypted strings / 문자열을 복호화한 값
     * @throws IOException if decryption is interrupted or its key was released / 복호화가 중단되었거나 키를 해제했을 때
     */
    synchronized PdfObject decryptStrings(PdfObject value, PdfObject.Reference reference) throws IOException {
        if (filters.strings.method == PdfCryptFilters.Method.IDENTITY) {
            return value;
        }
        byte[] key = objectKey(reference, filters.strings, false);
        PdfAes aes = filters.strings.method == PdfCryptFilters.Method.RC4 ? null : new PdfAes(key);
        try {
            return decryptStrings(value, key, aes);
        } finally {
            if (aes != null) {
                aes.destroy();
            }
            Arrays.fill(key, (byte) 0);
        }
    }

    /** Applies the same object key to each string while preserving names and references. / 이름과 참조를 보존하면서 각 문자열에 같은 객체 키를 적용한다.
     * @param value current object value / 현재 객체 값
     * @param key object key / 객체 키
     * @param aes expanded AES key, or null for RC4 / 확장한 AES 키 또는 RC4이면 null
     * @return decrypted value / 복호화한 값
     * @throws IOException on cancellation / 중단되었을 때
     */
    private static PdfObject decryptStrings(PdfObject value, byte[] key, PdfAes aes) throws IOException {
        switch (value.type) {
            case STRING:
                byte[] bytes = value.stringBytes();
                if (bytes.length == 0) {
                    return value;
                }
                return new PdfObject(PdfObject.Type.STRING, decrypt(bytes, key, aes));
            case ARRAY:
                List<PdfObject> items = new ArrayList<PdfObject>(value.items().size());
                // 배열 내부의 문자열을 같은 간접 객체의 키로 복호화한다.
                for (PdfObject item : value.items()) {
                    items.add(decryptStrings(item, key, aes));
                }
                return PdfObject.array(items);
            case DICTIONARY:
                Map<String, PdfObject> entries = new LinkedHashMap<String, PdfObject>();
                PdfObject type = value.entries().get("Type");
                boolean signature = type != null && type.type == PdfObject.Type.NAME
                        && ("Sig".equals(type.name()) || "DocTimeStamp".equals(type.name()));
                // 사전의 이름은 보존하고 값에 포함된 문자열을 복호화한다.
                for (Map.Entry<String, PdfObject> entry : value.entries().entrySet()) {
                    PdfObject item = entry.getValue();
                    entries.put(entry.getKey(), signature && "Contents".equals(entry.getKey()) ? item : decryptStrings(item, key, aes));
                }
                return PdfObject.dictionary(entries);
            default:
                return value;
        }
    }

    /** Decrypts stream data using the selected filter or its stream-specific default. / 스트림에서 선택한 필터 또는 해당 기본값으로 데이터를 복호화한다.
     * @param bytes owned encoded bytes / 소유한 인코딩 바이트
     * @param reference stream object number and generation / 스트림 객체 번호와 세대 번호
     * @param type stream Type name or null / 스트림의 Type 이름 또는 null
     * @param explicit whether the Crypt filter was specified explicitly / Crypt 필터를 명시했는지 여부
     * @param parameters explicit Crypt parameters or null / Crypt의 명시 매개변수 또는 null
     * @return decrypted bytes / 복호화한 바이트
     * @throws IOException when processing is cancelled or the key is gone / 처리가 중단되었거나 키가 해제되었을 때
     */
    synchronized byte[] decryptStream(byte[] bytes, PdfObject.Reference reference, String type, boolean explicit, PdfObject parameters)
            throws IOException {
        PdfCryptFilters.Cipher selected;
        if (explicit) {
            selected = filters.explicit(parameters);
        } else if (!filters.metadataEncrypted && "Metadata".equals(type)) {
            return bytes;
        } else {
            selected = "EmbeddedFile".equals(type) ? filters.attachments : filters.streams;
        }
        if (selected.method == PdfCryptFilters.Method.IDENTITY) {
            return bytes;
        }
        byte[] key = objectKey(reference, selected, explicit);
        PdfAes aes = selected.method == PdfCryptFilters.Method.RC4 ? null : new PdfAes(key);
        try {
            return decrypt(bytes, key, aes);
        } finally {
            if (aes != null) {
                aes.destroy();
            }
            Arrays.fill(key, (byte) 0);
        }
    }

    /** Runs the selected RC4 or AES payload conversion. / 선택한 RC4 또는 AES 페이로드 복호화를 실행한다.
     * @param bytes owned encoded data / 소유한 인코딩 데이터
     * @param key object key for RC4 / RC4 객체 키
     * @param aes expanded AES instance, or null for RC4 / 키를 확장한 AES 객체 또는 RC4이면 null
     * @return decrypted bytes / 복호화한 바이트
     * @throws IOException on invalid data or cancellation / 데이터 오류 또는 중단 시
     */
    private static byte[] decrypt(byte[] bytes, byte[] key, PdfAes aes) throws IOException {
        if (aes != null) {
            return aes.decryptPdf(bytes);
        }
        rc4(bytes, key);
        return bytes;
    }

    /** Derives the legacy object key or returns the bytes used directly by a Crypt filter. / 구형 객체 키를 파생하거나 명시 Crypt 필터가 그대로 사용하는 바이트를 반환한다.
     * @param reference object number and generation / 객체 번호와 세대 번호
     * @param cipher selected encryption method / 선택한 암호 방식
     * @param explicit whether this stream has an explicit Crypt filter / 이 스트림에 명시 Crypt 필터가 있는지 여부
     * @return object key / 객체 키
     * @throws IOException if the key was released or the operation was cancelled / 키를 해제했거나 작업이 중단되었을 때
     */
    private byte[] objectKey(PdfObject.Reference reference, PdfCryptFilters.Cipher cipher, boolean explicit) throws IOException {
        PdfInput.checkInterrupted();
        if (closed) {
            throw new IOException("PDF security handler is closed");
        }
        if (explicit || cipher.method == PdfCryptFilters.Method.AES256) {
            // 명시 Crypt와 AESV3는 파일 키에 객체 번호를 섞지 않는다.
            return Arrays.copyOf(fileKey, cipher.length);
        }
        MessageDigest md5 = digest("MD5");
        md5.update(fileKey, 0, cipher.length);
        md5.update((byte) reference.number);
        md5.update((byte) (reference.number >>> 8));
        md5.update((byte) (reference.number >>> 16));
        md5.update((byte) reference.generation);
        md5.update((byte) (reference.generation >>> 8));
        if (cipher.method == PdfCryptFilters.Method.AES128) {
            md5.update((byte) 's');
            md5.update((byte) 'A');
            md5.update((byte) 'l');
            md5.update((byte) 'T');
        }
        return keyPrefix(md5.digest(), Math.min(cipher.length + 5, 16));
    }

    /** Drops the key when its owning PDF is closed. / 소유하는 PDF를 닫을 때 키를 지운다. */
    synchronized void close() {
        closed = true;
        Arrays.fill(fileKey, (byte) 0);
    }

    /** Applies one RC4 round with a key XORed by the round number. / 키의 각 바이트에 반복 번호를 배타적 논리합한 뒤 RC4를 적용한다.
     * @param data bytes modified in place / 결과를 덮어쓸 바이트
     * @param key original key / 원래 키
     * @param iteration round number / 반복 번호
     * @throws IOException on cancellation / 중단되었을 때
     */
    private static void rc4Iteration(byte[] data, byte[] key, int iteration) throws IOException {
        byte[] variant = key.clone();
        try {
            // 반복에 해당하는 키를 만든다.
            for (int i = 0; i < variant.length; i++) {
                variant[i] ^= iteration;
            }
            rc4(data, variant);
        } finally {
            Arrays.fill(variant, (byte) 0);
        }
    }

    /** Applies RC4 to owned bytes; the same operation encrypts and decrypts. / 소유한 바이트에 RC4를 적용한다. 암호화와 복호화는 같은 연산이다.
     * @param data bytes modified in place / 결과를 덮어쓸 바이트
     * @param key nonempty RC4 key / 비어 있지 않은 RC4 키
     * @throws IOException when the job is cancelled / 작업이 중단되었을 때
     */
    static void rc4(byte[] data, byte[] key) throws IOException {
        int[] permutation = new int[256];
        // 키 스케줄에 쓸 순열을 항등 순열로 만든다.
        for (int i = 0; i < permutation.length; i++) {
            permutation[i] = i;
        }
        int j = 0;
        // 키의 바이트를 반복하여 초기 순열을 섞는다.
        for (int i = 0; i < permutation.length; i++) {
            j = (j + permutation[i] + (key[i % key.length] & 255)) & 255;
            swap(permutation, i, j);
        }
        int i = 0;
        j = 0;
        try {
            // 순열에서 다음 키 스트림 바이트를 얻고 데이터에 배타적 논리합한다.
            for (int index = 0; index < data.length; index++) {
                if ((index & 4095) == 0) {
                    PdfInput.checkInterrupted();
                }
                i = (i + 1) & 255;
                j = (j + permutation[i]) & 255;
                swap(permutation, i, j);
                data[index] ^= permutation[(permutation[i] + permutation[j]) & 255];
            }
        } finally {
            Arrays.fill(permutation, 0);
        }
    }

    /** Swaps two entries in the RC4 permutation. / RC4 순열의 두 값을 바꾼다.
     * @param state permutation array / 순열 배열
     * @param i first index / 첫 인덱스
     * @param j second index / 둘째 인덱스
     */
    private static void swap(int[] state, int i, int j) {
        int value = state[i];
        state[i] = state[j];
        state[j] = value;
    }

    /** Gets a digest required by the supported Java runtime. / 지원하는 Java 실행 환경에서 필수인 해시를 얻는다.
     * @param name standard digest name / 표준 해시 이름
     * @return new digest instance / 새 해시 객체
     */
    static MessageDigest digest(String name) {
        try {
            return MessageDigest.getInstance(name);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Required PDF message digest unavailable: " + name, e);
        }
    }

    /** Extracts the first unencrypted file identifier. / 암호화하지 않은 첫 문서 식별자를 얻는다.
     * @param identifiers trailer ID array / 트레일러 ID 배열
     * @return identifier bytes / 식별자 바이트
     * @throws PdfException if the identifier is missing or invalid / 식별자가 누락되었거나 잘못되었을 때
     */
    private static byte[] firstIdentifier(PdfObject identifiers) throws PdfException {
        if (identifiers == null || identifiers.type != PdfObject.Type.ARRAY || identifiers.items().isEmpty()
                || identifiers.items().get(0).type != PdfObject.Type.STRING) {
            throw invalid("Missing first PDF encryption file identifier");
        }
        return identifiers.items().get(0).stringBytes();
    }

    /** Gets a required encryption dictionary integer. / 필수 암호화 사전 정수 값을 얻는다.
     * @param entries encryption dictionary / 암호화 사전
     * @param name entry name / 항목 이름
     * @return parsed integer / 해석한 정수
     * @throws PdfException if the value is missing or invalid / 값이 누락되었거나 잘못되었을 때
     */
    private static long integer(Map<String, PdfObject> entries, String name) throws PdfException {
        PdfObject value = entries.get(name);
        if (value == null || value.type != PdfObject.Type.INTEGER) {
            throw invalid("Invalid PDF encryption /" + name + " integer");
        }
        return value.integerValue();
    }

    /** Gets a required binary string of the specified length. / 지정 길이의 필수 바이너리 문자열을 얻는다.
     * @param entries encryption dictionary / 암호화 사전
     * @param name entry name / 항목 이름
     * @param length expected length / 기대 길이
     * @return binary string bytes / 바이너리 문자열의 바이트
     * @throws PdfException if the string is missing or malformed / 문자열이 없거나 잘못되었을 때
     */
    static byte[] exactString(Map<String, PdfObject> entries, String name, int length) throws PdfException {
        PdfObject value = entries.get(name);
        if (value == null || value.type != PdfObject.Type.STRING) {
            throw invalid("Invalid PDF encryption /" + name + " string");
        }
        byte[] bytes = value.stringBytes();
        if (bytes.length != length) {
            throw invalid("Invalid PDF encryption /" + name + " length");
        }
        return bytes;
    }

    /** Creates the retryable password failure. / 암호를 다시 입력할 수 있는 실패를 만든다.
     * @return classified password failure / 암호로 분류한 실패
     */
    static PdfException passwordRequired() {
        return new PdfException(PdfException.Kind.PASSWORD_REQUIRED, "PDF password required or incorrect");
    }

    /** Creates a malformed encryption dictionary failure. / 암호화 사전 형식 오류를 만든다.
     * @param message diagnostic details / 진단 메시지
     * @return classified format failure / 형식으로 분류한 실패
     */
    private static PdfException invalid(String message) {
        return new PdfException(PdfException.Kind.INVALID_FORMAT, message);
    }
}
