package org.duckdns.hjow.swingwebpanel.net.rtc.turn;

import java.security.MessageDigest;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunIntegrity;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.MessageClass;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks interoperable TURN long-term challenges and authenticated field scope. / 호환 TURN 장기 인증 도전과 인증 필드 범위를 검증한다. */
public final class TurnAuthenticationTest {
    /** Transaction identifier used by the local test messages. / 로컬 시험 메시지가 쓰는 트랜잭션 식별자. */
    private static final byte[] ID = new byte[StunMessage.TRANSACTION_ID_SIZE];
    /** RFC 8489 legacy MD5 digest of user:realm:pass. / RFC 8489의 user:realm:pass에 대한 기존 MD5 다이제스트. */
    private static final byte[] MD5_KEY = { (byte) 0x84, (byte) 0x93, (byte) 0xfb, (byte) 0xc5, 0x3b, (byte) 0xa5, (byte) 0x82,
            (byte) 0xfb, 0x4c, 0x04, 0x4c, 0x45, 0x6b, (byte) 0xdc, 0x40, (byte) 0xeb };
    /** First offers an unknown algorithm with one parameter, followed by SHA-256 and MD5. / 매개변수 하나가 있는 미지 알고리즘, SHA-256, MD5 순서로 제시한다. */
    private static final byte[] OFFERED = { 1, 2, 0, 1, 5, 0, 0, 0, 0, 2, 0, 0, 0, 1, 0, 0 };

    /** Validates the bare request, RFC legacy digest and stale nonce replacement. / 인증 없는 첫 요청, RFC 기존 다이제스트와 만료 nonce 교체를 검증한다.
     * @throws Exception if fixture strings cannot be encoded / 시험 문자열을 인코딩할 수 없을 때 */
    public void testLegacyInitialChallengeAndRefresh() throws Exception {
        TurnAuthentication auth = new TurnAuthentication("user", "pass");
        StunMessage initial = parse(auth.encode(TurnWire.allocate(ID, false)));
        Check.equal(1, initial.getAttributes().size(), "first Allocate has only requested transport");
        Check.isTrue(auth.challenge(parse(challenge(401, "nonce1", null).encode())), "initial 401 accepted");
        StunMessage request = parse(auth.encode(TurnWire.allocate(ID, false)));
        Check.isTrue(StunIntegrity.verifyIntegrity(request, MD5_KEY), "RFC 8489 independently specified MD5 key");
        Check.equal("user", new String(request.getAttribute(0x0006).getValue(), "UTF-8"), "legacy username");
        Check.equal("nonce1", new String(request.getAttribute(0x0015).getValue(), "UTF-8"), "initial nonce");
        Check.isFalse(auth.challenge(parse(challenge(401, "nonce2", null).encode())), "identical credentials are not retried on 401");
        Check.isFalse(auth.challenge(parse(challenge(438, "nonce1", null).encode())), "stale response must renew the nonce");
        byte[] signed = StunIntegrity.encode(challenge(438, "nonce2", null), MD5_KEY, true);
        Check.isTrue(auth.challenge(parse(signed)), "authenticated 438 replaces active nonce");
        request = parse(auth.encode(TurnWire.refresh(ID, 600)));
        Check.equal("nonce2", new String(request.getAttribute(0x0015).getValue(), "UTF-8"), "subsequent Refresh uses renewed nonce");
        Check.isTrue(StunIntegrity.verifyIntegrity(request, MD5_KEY), "preserves the long-term key during Refresh");
        StunMessage response = parse(StunIntegrity.encode(new StunMessage.Builder(4, MessageClass.SUCCESS_RESPONSE, ID)
                .add(TurnWire.LIFETIME, new byte[] { 0, 0, 2, 88 }), MD5_KEY, true));
        Check.isTrue(auth.verify(response), "client authenticates success");
        Check.equal(Long.valueOf(600), Long.valueOf(TurnWire.lifetime(auth.covered(response, TurnWire.LIFETIME))), "lifetime is covered by the digest");
    }

    /** Tests modern algorithm echoing and anonymous user identity. / 현대 알고리즘 목록의 반환과 익명 사용자 식별을 시험한다.
     * @throws Exception if fixture or digest setup fails / 시험 자료나 다이제스트 설정에 실패하면 */
    public void testModernPasswordAlgorithmAndUserHash() throws Exception {
        TurnAuthentication auth = new TurnAuthentication("user", "pass");
        Check.isTrue(auth.challenge(parse(challenge(401, "obMatJos2wAAAfresh", OFFERED).encode())), "modern advertisement accepted");
        StunMessage request = parse(auth.encode(TurnWire.allocate(ID, false)));
        byte[] expectedHash = MessageDigest.getInstance("SHA-256").digest("user:realm".getBytes("UTF-8"));
        byte[] expectedKey = MessageDigest.getInstance("SHA-256").digest("user:realm:pass".getBytes("UTF-8"));
        Check.equal(null, request.getAttribute(0x0006), "anonymous response does not expose a username field");
        Check.isTrue(Arrays.equals(expectedHash, request.getAttribute(0x001e).getValue()), "anonymous identity derivation");
        Check.isTrue(Arrays.equals(OFFERED, request.getAttribute(0x8002).getValue()), "complete offered list is echoed byte-for-byte");
        Check.isTrue(Arrays.equals(new byte[] { 0, 2, 0, 0 }, request.getAttribute(0x001d).getValue()), "first supported algorithm selected");
        Check.isTrue(StunIntegrity.verifySha256(request, expectedKey), "modern request HMAC-SHA256");
        Check.equal(null, request.getAttribute(StunIntegrity.MESSAGE_INTEGRITY), "modern response requires SHA-256 integrity");
        StunMessage legacy = parse(StunIntegrity.encode(new StunMessage.Builder(3, MessageClass.SUCCESS_RESPONSE, ID), expectedKey, true));
        Check.isFalse(auth.verify(legacy), "legacy HMAC cannot authenticate a modern transaction");
        Check.isTrue(auth.challenge(parse(challenge(438, "obMatJos2wAAArenewed", OFFERED).encode())), "fresh modern nonce accepted without change of scheme");
    }

    /** Rejects removed algorithms, malformed challenge fields and a downgrade on renewal. / 제거된 알고리즘, 잘못된 도전 필드와 갱신 시 보안 수준 하향을 거부한다.
     * @throws Exception if a fixture challenge cannot be built / 시험 도전을 만들 수 없을 때 */
    public void testChallengeFieldValidation() throws Exception {
        TurnAuthentication auth = new TurnAuthentication("user", "pass");
        Check.isFalse(auth.challenge(parse(challenge(401, "obMatJos2gAAAprotected", null).encode())), "advertisement missing with algorithms flag");
        Check.isFalse(auth.challenge(parse(challenge(401, "obMatJos2gAA!bad", OFFERED).encode())), "invalid cookie symbols");
        Check.isFalse(auth.challenge(parse(challenge(401, "obMatJos2gAAAprotected", new byte[] { 0, 2, 0, 5 }).encode())), "truncated parameters");
        Check.isFalse(auth.challenge(parse(challenge(401, "obMatJos2gAAAprotected", new byte[] { 0, 3, 0, 0 }).encode())), "no supported algorithm");
        Check.isFalse(auth.challenge(parse(challenge(401, "obMatJos2gAAAprotected", OFFERED).add(0x0014, new byte[] { 65 }).encode())), "duplicate realm");
        Check.isFalse(auth.challenge(parse(challenge(438, "nonce", null).encode())), "stale nonce is invalid on the first request");
        Check.isTrue(auth.challenge(parse(challenge(401, "obMatJos2gAAAprotected", OFFERED).encode())), "unmodified challenge accepted");
        Check.isFalse(auth.challenge(parse(challenge(438, "legacy-replacement", null).encode())), "nonce refresh cannot lower negotiated security");
        Check.isFalse(auth.challenge(parse(challenge(438, "obMatJos2gAAAprotected2", new byte[] { 0, 1, 0, 0 }).encode())),
                "nonce refresh cannot replace the agreed password algorithm list");
    }

    /** Tests multibyte fields, exact wire nonce preservation and OpaqueString mappings. / 여러 바이트 필드, nonce 원문 보존과 OpaqueString 매핑을 시험한다.
     * @throws Exception if fixture encoding or key derivation fails / 시험 자료 인코딩이나 키 파생에 실패할 때 */
    public void testInternationalCredentialAndRealm() throws Exception {
        String realm = "서버" + (char) 0x00a0 + "realm";
        String password = "Ｐass" + (char) 0x00a0 + "비밀번호";
        TurnAuthentication auth = new TurnAuthentication("사용자e" + (char) 0x0301, password);
        byte[] originalNonce = "nonce-가".getBytes("UTF-8");
        StunMessage challenge = parse(new StunMessage.Builder(3, MessageClass.ERROR_RESPONSE, ID)
                .add(0x0009, new byte[] { 0, 0, 4, 1 }).add(0x0014, realm.getBytes("UTF-8")).add(0x0015, originalNonce).encode());
        Check.isTrue(auth.challenge(challenge), "UTF-8 realm and nonce accepted");
        StunMessage request = parse(auth.encode(TurnWire.allocate(ID, false)));
        Check.equal("사용자é", new String(request.getAttribute(0x0006).getValue(), "UTF-8"), "username uses NFC");
        Check.isTrue(Arrays.equals(realm.getBytes("UTF-8"), request.getAttribute(0x0014).getValue()), "realm echoed exactly as received");
        Check.isTrue(Arrays.equals(originalNonce, request.getAttribute(0x0015).getValue()), "nonce echoed exactly as received");
        byte[] prepared = "사용자é:서버 realm:Ｐass 비밀번호".getBytes("UTF-8");
        Check.isTrue(StunIntegrity.verifyIntegrity(request, MessageDigest.getInstance("MD5").digest(prepared)),
                "digest uses Unicode spaces mapped to ASCII while keeping case and fullwidth text");
    }

    /** Checks invalid UTF-8, ignorable characters and scripts with contextual rules. / 잘못된 UTF-8, 무시 문자와 문맥 규칙이 있는 문자를 검사한다. */
    public void testOpaqueStringContexts() {
        Check.equal("l·l", TurnProfile.prepare("l·l", 100), "Catalan middle dot between two lowercase l characters");
        Check.equal("日本・語", TurnProfile.prepare("日本・語", 100), "Katakana middle dot with Han");
        String indic = "क्" + (char) 0x200d + "ष";
        Check.equal(indic, TurnProfile.prepare(indic, 100), "joiner following Virama");
        String arabic = "ب" + (char) 0x200c + "ب";
        Check.equal(arabic, TurnProfile.prepare(arabic, 100), "non-joiner between dual-joining Arabic letters");
        rejectCredential("a·b");
        rejectCredential("a・b");
        rejectCredential("a" + (char) 0x200d + "b");
        rejectCredential("ب" + (char) 0x200d + "ب");
        rejectCredential("١۱");
        rejectCredential("test" + (char) 0x00ad);
        rejectCredential("test" + (char) 0xffff);
        rejectCredential("test" + (char) 0xd800);
        rejectCredential("test\t");
        rejectCredential(String.valueOf((char) 0x1100));
        TurnAuthentication auth = new TurnAuthentication("user", "pass");
        StunMessage invalid = parse(new StunMessage.Builder(3, MessageClass.ERROR_RESPONSE, ID)
                .add(0x0009, new byte[] { 0, 0, 4, 1 }).add(0x0014, new byte[] { (byte) 0xc0, (byte) 0xaf })
                .add(0x0015, new byte[] { 97 }).encode());
        Check.isFalse(auth.challenge(invalid), "malformed realm UTF-8 is rejected");
    }

    /** Asserts that a disallowed character prevents credential preparation. / 허용하지 않는 문자가 자격 증명 처리를 차단하는지 확인한다.
     * @param text invalid credential / 잘못된 자격 증명 */
    private static void rejectCredential(String text) {
        try {
            TurnProfile.prepare(text, 127);
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Disallowed OpaqueString input accepted");
    }

    /** Constructs the server response fields used by these tests. / 시험에서 사용하는 서버 응답 속성을 만든다.
     * @param status expected error status / 예상 오류 상태
     * @param nonce server-provided nonce / 서버가 제공한 nonce
     * @param algorithms raw offered list or null for legacy / 알고리즘 목록 원문. 이전 방식이면 null
     * @return error response builder / 오류 응답 작성기
     * @throws Exception if fixture encoding fails / 시험 자료 인코딩에 실패할 때 */
    private static StunMessage.Builder challenge(int status, String nonce, byte[] algorithms) throws Exception {
        StunMessage.Builder builder = new StunMessage.Builder(3, MessageClass.ERROR_RESPONSE, ID)
                .add(0x0009, new byte[] { 0, 0, (byte) (status / 100), (byte) (status % 100) })
                .add(0x0014, "realm".getBytes("UTF-8")).add(0x0015, nonce.getBytes("UTF-8"));
        return algorithms == null ? builder : builder.add(0x8002, algorithms);
    }

    /** Parses an entire response or request datagram. / 응답 또는 요청 데이터그램 전체를 해석한다.
     * @param bytes serialized message / 직렬화한 메시지
     * @return parsed STUN datagram / 해석한 STUN 데이터그램 */
    private static StunMessage parse(byte[] bytes) {
        return StunMessage.parse(bytes, 0, bytes.length);
    }
}
