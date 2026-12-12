package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.Collections;
import java.util.Map;

/** Applies the standard handler's named crypt filter assignments. / 표준 보안 처리기의 이름 있는 암호 필터 설정을 적용한다. */
final class PdfCryptFilters {

    /** Cipher selected by a standard security filter. / 표준 보안 필터가 선택하는 암호 방식. */
    enum Method {
        /** Passes plaintext through. / 평문을 그대로 전달한다. */
        IDENTITY,
        /** Applies RC4. / RC4를 적용한다. */
        RC4,
        /** Applies CBC with a 128-bit AES key. / 128비트 AES 키로 CBC를 적용한다. */
        AES128,
        /** Applies CBC with a 256-bit AES file key. / 256비트 AES 파일 키로 CBC를 적용한다. */
        AES256
    }

    /** The effective cipher and number of file-key bytes it uses. / 실제 암호 방식과 사용할 파일 키 바이트 수. */
    static final class Cipher {
        /** Data encryption method. / 데이터 암호화 방식. */
        final Method method;
        /** Number of file-key bytes. / 파일 키의 바이트 수. */
        final int length;

        /** Creates one configured filter. / 설정된 필터를 만든다.
         * @param method selected encryption algorithm / 선택한 암호 방식
         * @param length required key bytes / 필요한 키 바이트 수
         */
        Cipher(Method method, int length) {
            this.method = method;
            this.length = length;
        }
    }

    /** The built-in unencrypted filter name. / 암호화하지 않는 내장 필터 이름. */
    private static final String IDENTITY_NAME = "Identity";
    /** The built-in unencrypted filter. / 암호화하지 않는 내장 필터. */
    private static final Cipher IDENTITY = new Cipher(Method.IDENTITY, 0);
    /** Named filter dictionaries declared in CF. / CF에 선언한 이름 있는 필터 사전. */
    private final Map<String, PdfObject> names;
    /** File key lengths supported by the current security revision. / 현재 보안 개정에서 지원하는 파일 키 길이. */
    private final int length;
    /** Default cipher for strings. / 문자열의 기본 암호 방식. */
    final Cipher strings;
    /** Default cipher for ordinary streams. / 일반 스트림의 기본 암호 방식. */
    final Cipher streams;
    /** Default cipher for embedded files. / 첨부 파일의 기본 암호 방식. */
    final Cipher attachments;
    /** Whether a document metadata stream is encrypted by default. / 문서 메타데이터 스트림을 기본으로 암호화하는지 여부. */
    final boolean metadataEncrypted;

    /** Creates the effective filter configuration. / 실제로 사용할 필터 설정을 만든다.
     * @param names named filter dictionaries / 이름 있는 필터 사전
     * @param length file key length / 파일 키 길이
     * @param strings cipher for string values / 문자열 값에 쓸 암호 방식
     * @param streams cipher for ordinary streams / 일반 스트림에 쓸 암호 방식
     * @param attachments cipher for embedded file streams / 첨부 파일 스트림에 쓸 암호 방식
     * @param metadataEncrypted whether the metadata uses default encryption / 메타데이터에 기본 암호화를 적용하는지 여부
     */
    private PdfCryptFilters(Map<String, PdfObject> names, int length, Cipher strings, Cipher streams,
            Cipher attachments, boolean metadataEncrypted) {
        this.names = names;
        this.length = length;
        this.strings = strings;
        this.streams = streams;
        this.attachments = attachments;
        this.metadataEncrypted = metadataEncrypted;
    }

    /** Creates the fixed RC4 configuration for revisions 2 and 3. / 개정 2와 3의 고정 RC4 설정을 만든다.
     * @param length file key length / 파일 키 길이
     * @return legacy stream and string filters / 구형 스트림·문자열 필터
     */
    static PdfCryptFilters legacy(int length) {
        Cipher rc4 = new Cipher(Method.RC4, length);
        return new PdfCryptFilters(Collections.<String, PdfObject>emptyMap(), length, rc4, rc4, rc4, true);
    }

    /** Reads filter selections from the encryption dictionary. / 암호화 사전에서 선택한 필터를 읽는다.
     * @param fields standard encryption dictionary / 표준 암호화 사전
     * @param length file key length in bytes / 파일 키 바이트 길이
     * @return filter configuration / 필터 설정
     * @throws PdfException on malformed or unsupported filter settings / 필터 설정 형식·미지원 오류 시
     */
    static PdfCryptFilters read(Map<String, PdfObject> fields, int length) throws PdfException {
        PdfObject cf = fields.get("CF");
        Map<String, PdfObject> names = PdfCatalog.missing(cf) ? Collections.<String, PdfObject>emptyMap()
                : PdfCatalog.dictionary(cf, "CF");
        String strings = name(fields.get("StrF"), IDENTITY_NAME);
        String streams = name(fields.get("StmF"), IDENTITY_NAME);
        String attachments = name(fields.get("EFF"), streams);
        PdfObject metadata = fields.get("EncryptMetadata");
        if (!PdfCatalog.missing(metadata) && metadata.type != PdfObject.Type.BOOLEAN) {
            throw invalid("PDF EncryptMetadata must be boolean");
        }
        return new PdfCryptFilters(names, length, find(names, strings, length), find(names, streams, length),
                find(names, attachments, length), PdfCatalog.missing(metadata) || metadata.booleanValue());
    }

    /** Gets a cipher for an explicit stream Crypt selector. / 스트림의 명시적 Crypt 선택자에 맞는 암호 방식을 얻는다.
     * @param parameters optional Crypt DecodeParms dictionary / 선택 Crypt DecodeParms 사전
     * @return selected cipher / 선택한 암호 방식
     * @throws PdfException if the selector is invalid / 선택자가 잘못되었을 때
     */
    Cipher explicit(PdfObject parameters) throws PdfException {
        return find(names, explicitName(parameters), length);
    }

    /** Reads the optional Name entry of a Crypt filter. / Crypt 필터의 선택 Name 항목을 읽는다.
     * @param parameters matching optional filter parameters / 해당하는 선택 필터 매개변수
     * @return selected crypt filter name / 선택한 암호 필터 이름
     * @throws PdfException if the parameter object or name is malformed / 매개변수 객체나 이름이 잘못되었을 때
     */
    static String explicitName(PdfObject parameters) throws PdfException {
        if (PdfCatalog.missing(parameters)) {
            return IDENTITY_NAME;
        }
        return name(PdfCatalog.dictionary(parameters, "Crypt DecodeParms").get("Name"), IDENTITY_NAME);
    }

    /** Finds the named filter and interprets its selected encryption algorithm. / 이름으로 필터를 찾아 선택한 암호 방식을 해석한다.
     * @param names named filter dictionaries / 이름 있는 필터 사전
     * @param name chosen filter name / 선택한 필터 이름
     * @param length file key length / 파일 키 길이
     * @return configured filter / 설정된 필터
     * @throws PdfException on unknown or malformed filter / 알 수 없거나 잘못된 필터 시
     */
    private static Cipher find(Map<String, PdfObject> names, String name, int length) throws PdfException {
        if (IDENTITY_NAME.equals(name)) {
            return IDENTITY;
        }
        PdfObject definition = names.get(name);
        if (definition == null) {
            throw invalid("Unknown PDF crypt filter /" + name);
        }
        Map<String, PdfObject> fields = PdfCatalog.dictionary(definition, "crypt filter");
        String cfm = name(fields.get("CFM"), "None");
        String event = name(fields.get("AuthEvent"), "DocOpen");
        if (!"DocOpen".equals(event) && !"EFOpen".equals(event)) {
            throw invalid("Invalid PDF crypt filter authentication event");
        }
        if ("None".equals(cfm)) {
            return IDENTITY;
        }
        PdfObject configuredLength = fields.get("Length");
        if (!PdfCatalog.missing(configuredLength) && configuredLength.type != PdfObject.Type.INTEGER) {
            throw invalid("PDF crypt filter key length must be an integer");
        }
        long bytes = PdfCatalog.missing(configuredLength) ? length : configuredLength.integerValue();
        if ("V2".equals(cfm)) {
            if (bytes < 5 || bytes > length || length > 16) {
                throw invalid("Invalid PDF V2 crypt filter key length");
            }
            return new Cipher(Method.RC4, (int) bytes);
        }
        if ("AESV2".equals(cfm)) {
            if (bytes != 16 || length != 16) {
                throw invalid("Invalid PDF AESV2 crypt filter key length");
            }
            return new Cipher(Method.AES128, 16);
        }
        if ("AESV3".equals(cfm)) {
            if (bytes != 32 || length != 32) {
                throw invalid("Invalid PDF AESV3 crypt filter key length");
            }
            return new Cipher(Method.AES256, 32);
        }
        throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF crypt filter /" + cfm);
    }

    /** Returns a checked PDF name or its default. / 검증한 PDF 이름 또는 기본값을 반환한다.
     * @param object optional name value / 선택 이름 값
     * @param fallback default name when omitted / 생략 시 사용할 이름
     * @return decoded name / 해석한 이름
     * @throws PdfException if the value is not a name / 값이 이름이 아닐 때
     */
    private static String name(PdfObject object, String fallback) throws PdfException {
        if (PdfCatalog.missing(object)) {
            return fallback;
        }
        if (object.type != PdfObject.Type.NAME) {
            throw invalid("PDF crypt filter selector must be a name");
        }
        return object.name();
    }

    /** Creates a malformed crypt-filter setting failure. / 암호 필터 설정 형식 오류를 만든다.
     * @param message diagnostic detail / 진단 메시지
     * @return format failure / 형식 오류
     */
    private static PdfException invalid(String message) {
        return new PdfException(PdfException.Kind.INVALID_FORMAT, message);
    }
}
