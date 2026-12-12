package org.duckdns.hjow.swingwebpanel.net.rtc.stun;

import java.nio.ByteBuffer;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.MessageClass;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies STUN authentication with public RFC fixtures and local datagrams. / 공개 RFC 자료와 로컬 데이터그램으로 STUN 인증을 검증한다. */
public final class StunIntegrityTest {
    /** RFC 5769 sample request credentials in ASCII. / RFC 5769 예시 요청의 ASCII 인증 정보. */
    private static final byte[] KEY = StunMessageTest.bytes("564f6b4a7862526c31526d5478556b2f57764a784274");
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
}
