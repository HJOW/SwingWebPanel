package org.duckdns.hjow.swingwebpanel.tls13.dtls;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.tls13.Tls13Exception;
import org.duckdns.hjow.swingwebpanel.tls13.proto.ByteReader;
import org.duckdns.hjow.swingwebpanel.tls13.proto.ByteWriter;

/** Encodes and validates the DTLS 1.2 Hello messages for the initial WebRTC cipher profile. / 초기 WebRTC 암호 프로파일의 DTLS 1.2 Hello 메시지를 생성하고 검증한다. */
final class DtlsHello {
    /** Mandatory WebRTC ECDHE/ECDSA AES-128-GCM suite. / 필수 WebRTC ECDHE/ECDSA AES-128-GCM 스위트. */
    private static final int ECDSA_SUITE = 0xc02b;
    /** ECDHE with RSA authentication and the same AES-128-GCM record protection. / RSA 인증 및 같은 AES-128-GCM 레코드 보호를 쓰는 ECDHE 암호군. */
    private static final int RSA_SUITE = 0xc02f;
    /** Named curve secp256r1. / 명명 곡선 secp256r1. */
    static final int P256 = 23;
    /** TLS 1.2 ECDSA with SHA-256 signature scheme. / TLS 1.2 SHA-256 ECDSA 서명 방식. */
    static final int ECDSA_SHA256 = 0x0403;
    /** TLS 1.2 RSASSA-PKCS1-v1_5 with SHA-256 signature scheme. / TLS 1.2 SHA-256 RSASSA-PKCS1-v1_5 서명 방식. */
    static final int RSA_SHA256 = 0x0401;
    /** DTLS-specific HelloVerifyRequest handshake type. / DTLS 전용 HelloVerifyRequest 핸드셰이크 유형. */
    static final int HELLO_VERIFY_REQUEST = 3;
    /** Initial handshake secure renegotiation signaling value. / 초기 핸드셰이크의 안전한 재협상 시그널링 값. */
    private static final int RENEGOTIATION_SCSV = 0x00ff;
    /** supported_groups extension number. / supported_groups 확장 번호. */
    private static final int GROUPS = 10;
    /** ec_point_formats extension number. / ec_point_formats 확장 번호. */
    private static final int POINT_FORMATS = 11;
    /** signature_algorithms extension number. / signature_algorithms 확장 번호. */
    private static final int SIGNATURES = 13;
    /** use_srtp extension number. / use_srtp 확장 번호. */
    private static final int USE_SRTP = 14;
    /** The AES-CM and full 80-bit HMAC-SHA1 media protection profile. / AES-CM과 80비트 전체 HMAC-SHA1 미디어 보호 프로파일. */
    private static final int SRTP_AES128_CM_HMAC_SHA1_80 = 1;
    /** extended_master_secret extension number. / extended_master_secret 확장 번호. */
    private static final int EXTENDED_MASTER = 23;
    /** renegotiation_info extension number. / renegotiation_info 확장 번호. */
    private static final int RENEGOTIATION = 0xff01;

    /** Decoded 32-byte Hello random. / 해석한 32바이트 Hello 난수. */
    final byte[] random;
    /** ClientHello cookie, or an empty value before verification or for a server. / ClientHello 쿠키. 검증 전 또는 서버이면 빈 값. */
    final byte[] cookie;
    /** Whether the peer supports secure renegotiation signaling. / 피어가 안전한 재협상 시그널링을 지원하는지 여부. */
    final boolean secureRenegotiation;
    /** Whether the point formats extension was sent. / 점 형식 확장이 보내졌는지 여부. */
    final boolean pointFormats;
    /** Whether the interoperable SRTP profile was offered or accepted. / 상호 운용 SRTP 프로파일이 제안되거나 수락됐는지 여부. */
    final boolean srtp;
    /** Whether ECDSA authentication was offered or selected. / ECDSA 인증을 제안했거나 선택했는지 여부. */
    private final boolean ecdsa;
    /** Whether RSA authentication was offered or selected. / RSA 인증을 제안했거나 선택했는지 여부. */
    private final boolean rsa;

    /** Captures Hello data after validating the negotiated profile. / 협상 프로파일을 검증한 뒤 Hello 데이터를 확보한다.
     * @param random Hello random / Hello 난수
     * @param cookie ClientHello cookie / ClientHello 쿠키
     * @param secureRenegotiation support for secure renegotiation signaling / 안전한 재협상 시그널링 지원 여부
     * @param pointFormats whether point formats were advertised / 점 형식을 알렸는지 여부
     * @param srtp whether the selected SRTP profile is available / 선택 SRTP 프로파일을 쓸 수 있는지 여부
     * @param ecdsa whether the supported ECDSA parameters are available / 지원하는 ECDSA 매개변수를 쓸 수 있는지 여부
     * @param rsa whether the supported RSA parameters are available / 지원하는 RSA 매개변수를 쓸 수 있는지 여부 */
    private DtlsHello(byte[] random, byte[] cookie, boolean secureRenegotiation, boolean pointFormats, boolean srtp,
            boolean ecdsa, boolean rsa) {
        this.random = random;
        this.cookie = cookie;
        this.secureRenegotiation = secureRenegotiation;
        this.pointFormats = pointFormats;
        this.srtp = srtp;
        this.ecdsa = ecdsa;
        this.rsa = rsa;
    }

    /** Makes a full DTLS ClientHello body, including its current cookie. / 현재 쿠키를 포함해 완전한 DTLS ClientHello 본문을 만든다.
     * @param random 32-byte client random / 클라이언트 난수 32바이트
     * @param cookie empty before a cookie challenge, or challenged value / 쿠키 요청 전이면 빈 값. 이후에는 받은 값
     * @return encoded ClientHello body / 인코딩한 ClientHello 본문 */
    static byte[] client(byte[] random, byte[] cookie) {
        return client(random, cookie, false);
    }

    /** Makes a ClientHello with optional DTLS-SRTP negotiation. / 선택 DTLS-SRTP 협상이 포함된 ClientHello를 만든다.
     * @param random 32-byte client random / 클라이언트 난수 32바이트
     * @param cookie current cookie for the server / 서버의 현재 쿠키
     * @param srtp whether the media protection profile is offered / 미디어 보호 프로파일을 제안할지 여부
     * @return encoded ClientHello body / 인코딩한 ClientHello 본문 */
    static byte[] client(byte[] random, byte[] cookie, boolean srtp) {
        if (random == null || random.length != 32 || cookie == null || cookie.length > 255) {
            throw new IllegalArgumentException("Invalid DTLS ClientHello fields");
        }
        ByteWriter extensions = new ByteWriter();
        extensions.u16(GROUPS).u16(4).u16(2).u16(P256);
        extensions.u16(POINT_FORMATS).u16(2).u8(1).u8(0);
        extensions.u16(SIGNATURES).u16(6).u16(4).u16(ECDSA_SHA256).u16(RSA_SHA256);
        extensions.u16(EXTENDED_MASTER).u16(0);
        extensions.u16(RENEGOTIATION).u16(1).u8(0);
        if (srtp) {
            writeSrtp(extensions);
        }
        return new ByteWriter().u16(DtlsRecord.VERSION_12).bytes(random).u8(0).vector8(cookie)
                .u16(4).u16(ECDSA_SUITE).u16(RSA_SUITE).u8(1).u8(0).vector16(extensions.toByteArray()).toByteArray();
    }

    /** Makes the matching ServerHello body without establishing a resumable session ID. / 재개할 세션 ID를 설정하지 않고 대응하는 ServerHello 본문을 만든다.
     * @param random 32-byte server random / 서버 난수 32바이트
     * @param client received ClientHello parameters / 수신한 ClientHello 매개변수
     * @return encoded ServerHello body / 인코딩한 ServerHello 본문
     * @throws Tls13Exception if the client did not offer ECDSA / 클라이언트가 ECDSA를 제안하지 않았을 때 */
    static byte[] server(byte[] random, DtlsHello client) throws Tls13Exception {
        return server(random, client, false, ECDSA_SHA256);
    }

    /** Makes a ServerHello that accepts SRTP when both peers offered it. / 양쪽 피어가 제안했을 때 SRTP를 수락하는 ServerHello를 만든다.
     * @param random 32-byte server random / 서버 난수 32바이트
     * @param client received ClientHello parameters / 받은 ClientHello 매개변수
     * @param srtp whether the local endpoint uses SRTP / 로컬 끝점이 SRTP를 사용하는지 여부
     * @param scheme server certificate signature scheme / 서버 인증서 서명 방식
     * @return encoded ServerHello body / 인코딩한 ServerHello 본문
     * @throws Tls13Exception if the client did not offer the server's authentication scheme / 클라이언트가 서버의 인증 방식을 제안하지 않았을 때 */
    static byte[] server(byte[] random, DtlsHello client, boolean srtp, int scheme) throws Tls13Exception {
        if (random == null || random.length != 32) {
            throw new IllegalArgumentException("Invalid DTLS ServerHello random");
        }
        if (!(scheme == ECDSA_SHA256 && client.ecdsa || scheme == RSA_SHA256 && client.rsa)) {
            throw unsupported();
        }
        ByteWriter extensions = new ByteWriter();
        if (client.pointFormats) { // 클라이언트가 제안한 선택형 확장만 응답한다.
            extensions.u16(POINT_FORMATS).u16(2).u8(1).u8(0);
        }
        extensions.u16(EXTENDED_MASTER).u16(0);
        if (client.secureRenegotiation) {
            extensions.u16(RENEGOTIATION).u16(1).u8(0);
        }
        if (srtp && client.srtp) {
            writeSrtp(extensions);
        }
        return new ByteWriter().u16(DtlsRecord.VERSION_12).bytes(random).u8(0).u16(scheme == RSA_SHA256 ? RSA_SUITE : ECDSA_SUITE).u8(0)
                .vector16(extensions.toByteArray()).toByteArray();
    }

    /** Reads a Hello compatible with the DTLS cipher profile and required EMS extension. / DTLS 암호 프로파일과 필수 EMS 확장에 맞는 Hello를 읽는다.
     * @param bytes Hello handshake body / Hello 핸드셰이크 본문
     * @param client whether this was sent by the client / 클라이언트가 보냈는지 여부
     * @return validated Hello parameters / 검증한 Hello 매개변수
     * @throws Tls13Exception when parsing or profile validation fails / 파싱이나 프로파일 검증이 실패할 때 */
    static DtlsHello read(byte[] bytes, boolean client) throws Tls13Exception {
        ByteReader input = new ByteReader(bytes);
        if (input.u16() != DtlsRecord.VERSION_12) {
            throw Tls13Exception.protocol(Tls13Exception.PROTOCOL_VERSION, "This DTLS profile uses DTLS 1.2");
        }
        byte[] random = input.bytes(32);
        if (input.vector8().length > 32) {
            throw Tls13Exception.protocol(Tls13Exception.DECODE_ERROR, "Invalid DTLS session identifier length");
        }
        byte[] cookie = client ? input.vector8() : new byte[0];
        boolean offeredRenegotiation = false;
        boolean ecdsa = false;
        boolean rsa = false;
        if (client) {
            ByteReader suites = input.sub16();
            while (suites.remaining() != 0) { // 호환할 수 있는 스위트와 초기 재협상 표시를 찾는다.
                int suite = suites.u16();
                ecdsa |= suite == ECDSA_SUITE;
                rsa |= suite == RSA_SUITE;
                offeredRenegotiation |= suite == RENEGOTIATION_SCSV;
            }
            boolean nullCompression = false;
            for (byte compression : input.vector8()) { // NULL 압축이 실제로 제안됐어야 한다.
                nullCompression |= compression == 0;
            }
            if ((!ecdsa && !rsa) || !nullCompression) {
                throw unsupported();
            }
        } else {
            int suite = input.u16();
            ecdsa = suite == ECDSA_SUITE;
            rsa = suite == RSA_SUITE;
            if ((!ecdsa && !rsa) || input.u8() != 0) {
                throw unsupported();
            }
        }
        ByteReader extensions = input.sub16();
        input.expectEnd();
        boolean extendedMaster = false;
        boolean ecdsaSignature = !client;
        boolean rsaSignature = !client;
        boolean group = true;
        boolean uncompressed = true;
        boolean srtp = false;
        Set<Integer> seen = new HashSet<Integer>();
        while (extensions.remaining() != 0) { // 알려진 확장은 개별 길이와 프로파일을 확인하고 나머지는 범위만 소비한다.
            int extension = extensions.u16();
            ByteReader value = extensions.sub16();
            if (!seen.add(Integer.valueOf(extension))) {
                throw Tls13Exception.protocol(Tls13Exception.ILLEGAL_PARAMETER, "Duplicate DTLS Hello extension");
            }
            switch (extension) {
                case EXTENDED_MASTER:
                    value.expectEnd();
                    extendedMaster = true;
                    break;
                case GROUPS:
                    group = contains(value.sub16(), P256);
                    value.expectEnd();
                    break;
                case SIGNATURES:
                    ByteReader signatures = value.sub16();
                    while (signatures.remaining() > 0) { // 암호군과 함께 제안된 SHA-256 서명 방식을 기록한다.
                        int accepted = signatures.u16();
                        ecdsaSignature |= accepted == ECDSA_SHA256;
                        rsaSignature |= accepted == RSA_SHA256;
                    }
                    value.expectEnd();
                    break;
                case POINT_FORMATS:
                    uncompressed = false;
                    for (byte format : value.vector8()) { // 이 프로파일은 압축하지 않은 P-256 점을 사용한다.
                        uncompressed |= format == 0;
                    }
                    value.expectEnd();
                    break;
                case USE_SRTP:
                    ByteReader profiles = value.sub16();
                    if (profiles.remaining() == 0 || (!client && profiles.remaining() != 2)) {
                        throw Tls13Exception.protocol(Tls13Exception.ILLEGAL_PARAMETER, "Invalid DTLS-SRTP profile list");
                    }
                    srtp = contains(profiles, SRTP_AES128_CM_HMAC_SHA1_80);
                    byte[] mki = value.vector8();
                    value.expectEnd();
                    if (!client && (!srtp || mki.length != 0)) {
                        throw Tls13Exception.protocol(Tls13Exception.ILLEGAL_PARAMETER, "The server selected an unsupported SRTP profile or MKI");
                    }
                    break;
                case RENEGOTIATION:
                    if (value.vector8().length != 0) {
                        throw Tls13Exception.protocol(Tls13Exception.HANDSHAKE_FAILURE, "Unexpected DTLS renegotiation binding");
                    }
                    value.expectEnd();
                    offeredRenegotiation = true;
                    break;
                default:
                    break;
            }
        }
        ecdsa &= ecdsaSignature;
        rsa &= rsaSignature;
        if (!extendedMaster || (!ecdsa && !rsa) || !group || !uncompressed) {
            throw unsupported();
        }
        return new DtlsHello(random, cookie, offeredRenegotiation, seen.contains(Integer.valueOf(POINT_FORMATS)), srtp, ecdsa, rsa);
    }

    /** Gets the signature scheme required by a selected ServerHello cipher suite. / ServerHello에서 선택된 암호군이 요구하는 서명 방식을 반환한다. */
    int serverScheme() {
        return rsa ? RSA_SHA256 : ECDSA_SHA256;
    }

    /** Appends one SRTP protection profile with an empty master key identifier. / 빈 마스터 키 식별자와 SRTP 보호 프로파일 하나를 붙인다.
     * @param extensions extension list being written / 작성 중인 확장 목록 */
    private static void writeSrtp(ByteWriter extensions) {
        extensions.u16(USE_SRTP).u16(5).u16(2).u16(SRTP_AES128_CM_HMAC_SHA1_80).u8(0);
    }

    /** Encodes a DTLS cookie challenge. / DTLS 쿠키 요청을 인코딩한다.
     * @param cookie generated nonempty cookie / 생성한 비어 있지 않은 쿠키
     * @return HelloVerifyRequest body / HelloVerifyRequest 본문 */
    static byte[] verifyRequest(byte[] cookie) {
        return new ByteWriter().u16(DtlsRecord.VERSION_10).vector8(cookie).toByteArray();
    }

    /** Reads a challenge cookie without selecting the protocol from its formatting version. / 형식 버전에서 프로토콜을 선택하지 않고 요청 쿠키를 읽는다.
     * @param body HelloVerifyRequest body / HelloVerifyRequest 본문
     * @return nonempty cookie to echo in the next ClientHello / 다음 ClientHello에서 돌려줄 비어 있지 않은 쿠키
     * @throws Tls13Exception on an invalid challenge / 요청 형식이 잘못됐을 때 */
    static byte[] readVerifyRequest(byte[] body) throws Tls13Exception {
        ByteReader input = new ByteReader(body);
        int version = input.u16();
        byte[] cookie = input.vector8();
        input.expectEnd();
        if ((version != DtlsRecord.VERSION_10 && version != DtlsRecord.VERSION_12) || cookie.length == 0) {
            throw Tls13Exception.protocol(Tls13Exception.DECODE_ERROR, "Invalid DTLS HelloVerifyRequest");
        }
        return cookie;
    }

    /** Returns the original ClientHello parameters normalized to an empty cookie for the challenge HMAC. / 요청 HMAC을 위해 빈 쿠키로 정규화한 원래 ClientHello 매개변수를 반환한다.
     * @param body complete, validated ClientHello body / 완전히 검증한 ClientHello 본문
     * @return ClientHello fields with a zero-length cookie / 길이 0 쿠키를 둔 ClientHello 필드
     * @throws Tls13Exception if the ClientHello structure is truncated / ClientHello 구조가 잘렸을 때 */
    static byte[] cookieInput(byte[] body) throws Tls13Exception {
        ByteReader input = new ByteReader(body);
        input.u16();
        input.bytes(32);
        input.vector8();
        int prefix = body.length - input.remaining();
        input.vector8();
        return new ByteWriter().bytes(Arrays.copyOf(body, prefix)).u8(0).bytes(input.bytes(input.remaining())).toByteArray();
    }

    /** Checks a two-byte vector for a requested identifier. / 2바이트 벡터에 요구한 식별자가 있는지 검사한다.
     * @param values vector bounds / 벡터 범위
     * @param expected required value / 요구 값
     * @return true when the value is present / 값이 있으면 true
     * @throws Tls13Exception on a malformed vector / 벡터 형식이 잘못됐을 때 */
    static boolean contains(ByteReader values, int expected) throws Tls13Exception {
        boolean found = false;
        while (values.remaining() != 0) { // 나머지 길이도 끝까지 적용한다.
            found |= values.u16() == expected;
        }
        return found;
    }

    /** Creates the error for an unsupported WebRTC negotiation profile. / 지원하지 않는 WebRTC 협상 프로파일 오류를 만든다.
     * @return handshake failure alert / 핸드셰이크 실패 경보 */
    private static Tls13Exception unsupported() {
        return Tls13Exception.protocol(Tls13Exception.HANDSHAKE_FAILURE, "DTLS peer did not negotiate the P-256 AES-GCM profile with EMS");
    }
}
