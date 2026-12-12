package org.duckdns.hjow.swingwebpanel.net.rtc.stun;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.MessageClass;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies STUN authentication with public RFC fixtures and local datagrams. / 공개 RFC 자료와 로컬 데이터그램으로 STUN 인증을 검증한다. */
public final class StunIntegrityTest {
    /** RFC 5769 sample request credentials in ASCII. / RFC 5769 예시 요청의 ASCII 인증 정보. */
    static final byte[] KEY = StunMessageTest.bytes("564f6b4a7862526c31526d5478556b2f57764a784274");
    /** Transaction matching RFC 5769 response vectors. / RFC 5769 응답에 일치하는 트랜잭션. */
    private static final byte[] TRANSACTION = StunMessageTest.bytes("b7e7a701bc34d686fa87dfae");

    /** Creates the suite. / 시험 모음을 만든다. */
    public StunIntegrityTest() {
    }

    /** Verifies both check fields from the RFC and distinguishes damage in either field. / RFC의 두 검사 필드를 검증하고 각 필드의 손상을 구분한다. */
    public void testRfc5769IntegrityAndFingerprint() {
        byte[] vector = StunMessageTest.bytes(StunMessageTest.REQUEST);
        StunMessage message = StunMessage.parse(vector, 0, vector.length);
        Check.isTrue(StunIntegrity.verifyIntegrity(message, KEY), "RFC HMAC covers original nonzero padding");
        Check.isTrue(StunIntegrity.verifyFingerprint(message), "RFC CRC matches");
        Check.isTrue(StunIntegrity.authenticatedAttribute(message, 0x0006) != null, "username covered");
        byte[] wrong = KEY.clone();
        wrong[0] ^= 1;
        Check.isFalse(StunIntegrity.verifyIntegrity(message, wrong), "wrong peer credential");
        vector[vector.length - 1] ^= 1;
        message = StunMessage.parse(vector, 0, vector.length);
        Check.isTrue(StunIntegrity.verifyIntegrity(message, KEY), "integrity stops before fingerprint");
        Check.isFalse(StunIntegrity.verifyFingerprint(message), "damaged CRC rejected");
        vector[64] ^= 1;
        message = StunMessage.parse(vector, 0, vector.length);
        Check.isFalse(StunIntegrity.verifyIntegrity(message, KEY), "damaged signed field rejected");
    }

    /** Generates deterministic authenticated and fingerprint-only packets. / 결정적인 인증 패킷과 지문 전용 패킷을 생성한다. */
    public void testEncodingPreservesBuilderAndOptionalFields() {
        StunMessage.Builder builder = new StunMessage.Builder(StunMessage.BINDING, MessageClass.REQUEST, TRANSACTION);
        builder.add(0x0024, new byte[] { 0, 1, 2, 3 });
        byte[] signed = StunIntegrity.encode(builder, KEY, true);
        Check.isTrue(Arrays.equals(signed, StunIntegrity.encode(builder, KEY, true)), "signing has no builder side effect");
        StunMessage message = StunMessage.parse(signed, 0, signed.length);
        Check.isTrue(StunIntegrity.verifyIntegrity(message, KEY), "new HMAC");
        Check.isTrue(StunIntegrity.verifyFingerprint(message), "new fingerprint");
        Check.equal(3, message.getAttributes().size(), "priority, integrity and fingerprint");
        byte[] unsigned = StunIntegrity.encode(builder, null, true);
        message = StunMessage.parse(unsigned, 0, unsigned.length);
        Check.isFalse(StunIntegrity.verifyIntegrity(message, KEY), "fingerprint-only packet has no HMAC");
        Check.isTrue(StunIntegrity.verifyFingerprint(message), "fingerprint-only packet retains CRC");
    }

    /** Confines authenticated access to fields preceding MESSAGE-INTEGRITY. / 인증 속성 접근을 MESSAGE-INTEGRITY 앞부분으로 제한한다. */
    public void testAuthenticatedAttributesExcludeUncoveredTail() {
        StunMessage.Builder builder = new StunMessage.Builder(StunMessage.BINDING, MessageClass.REQUEST, TRANSACTION);
        builder.add(0x0024, new byte[] { 0, 1, 2, 3 });
        byte[] signed = StunIntegrity.encode(builder, KEY, false);
        byte[] longer = Arrays.copyOf(signed, signed.length + 4);
        ByteBuffer header = ByteBuffer.wrap(longer);
        header.putShort(2, (short) (longer.length - StunMessage.HEADER_SIZE));
        header.putShort(signed.length, (short) 0x0025);
        StunMessage message = StunMessage.parse(longer, 0, longer.length);
        Check.isTrue(StunIntegrity.verifyIntegrity(message, KEY), "attributes after HMAC are outside its coverage");
        Check.isTrue(message.getAttribute(0x0025) != null, "raw decoder retains all attributes");
        Check.equal(null, StunIntegrity.authenticatedAttribute(message, 0x0025), "uncovered nomination flag not returned");
        Check.isTrue(StunIntegrity.authenticatedAttribute(message, 0x0024) != null, "signed priority returned");
    }

    /** Verifies RFC 8489 Appendix B.1 as corrected by verified errata 6268. / 검증된 정오표 6268로 수정한 RFC 8489 부록 B.1을 확인한다.
     * @throws Exception if the standard SHA-256 service is unavailable / 표준 SHA-256 서비스를 사용할 수 없으면 */
    public void testCorrectedRfc8489Sha256Vector() throws Exception {
        byte[] wire = StunMessageTest.bytes("000100902112a44278ad3433c6ad72c029da412e"
                + "001e00204a3cf38fef6992bda952c6780417da0f24819415569e60b205c46e41407f1704"
                + "001500296f624d61744a6f733241414143662f2f3439396b39353464364f4c33346f4c39465354767936347341000000"
                + "0014000b6578616d706c652e6f726700001d000400020000"
                + "001c0020b5c7bf005b6c52a21c51c5e892f81924136296cb927c43149309278cc6518e65");
        byte[] secret = StunMessageTest.bytes("e3839ee38388e383aae38383e382afe382b9");
        byte[] suffix = ":example.org:TheMatrIX".getBytes("UTF-8");
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        digest.update(secret);
        byte[] key = digest.digest(suffix);
        StunMessage parsed = StunMessage.parse(wire, 0, wire.length);
        Check.isTrue(StunIntegrity.verifySha256(parsed, key), "verified errata HMAC-SHA256 vector");
        StunMessage.Builder builder = new StunMessage.Builder(parsed.getMethod(), parsed.getMessageClass(), parsed.getTransactionId());
        for (StunMessage.Attribute field : parsed.getAttributes()) { // 참조 자료의 무결성 필드 앞을 작성기에 다시 넣는다.
            if (field.getType() == StunIntegrity.MESSAGE_INTEGRITY_SHA256) {
                break;
            }
            builder.add(field.getType(), field.getValue());
        }
        Check.isTrue(Arrays.equals(wire, StunIntegrity.encodeSha256(builder, key, false)), "independent reference encoding");
        byte[] fingerprint = StunIntegrity.encodeSha256(builder, key, true);
        StunMessage withFingerprint = StunMessage.parse(fingerprint, 0, fingerprint.length);
        Check.isTrue(StunIntegrity.verifySha256(withFingerprint, key), "SHA-256 adjusts length before optional fingerprint");
        Check.isTrue(StunIntegrity.verifyFingerprint(withFingerprint), "valid final fingerprint");
        Check.equal(null, StunIntegrity.authenticatedSha256Attribute(withFingerprint, StunIntegrity.FINGERPRINT), "fingerprint lies outside the signed range");
        Check.isTrue(StunIntegrity.authenticatedSha256Attribute(withFingerprint, 0x0014) != null, "realm is covered");
        wire[28] ^= 1;
        Check.isFalse(StunIntegrity.verifySha256(StunMessage.parse(wire, 0, wire.length), key), "damage to a signed attribute is rejected");
    }
}
