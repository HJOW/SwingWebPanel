package org.duckdns.hjow.swingwebpanel.net.rtc.stun;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.zip.CRC32;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.Attribute;

/** Creates and verifies the STUN integrity fields used by ICE. / ICE가 사용하는 STUN 무결성 필드를 생성하고 검증한다. */
public final class StunIntegrity {
    /** HMAC-SHA1 STUN MESSAGE-INTEGRITY attribute. / HMAC-SHA1 STUN MESSAGE-INTEGRITY 속성. */
    public static final int MESSAGE_INTEGRITY = 0x0008;
    /** SHA-256 integrity field reserved in RFC 8489. / RFC 8489의 SHA-256 무결성 필드. */
    private static final int MESSAGE_INTEGRITY_SHA256 = 0x001c;
    /** CRC-32 STUN FINGERPRINT attribute. / CRC-32 STUN FINGERPRINT 속성. */
    public static final int FINGERPRINT = 0x8028;
    /** Size of the SHA-1 digest in octets. / SHA-1 다이제스트의 바이트 길이. */
    private static final int SHA1_SIZE = 20;
    /** XOR constant applied to the CRC value. / CRC 값에 적용하는 XOR 상수. */
    private static final int FINGERPRINT_MASK = 0x5354554e;
    /** HMAC algorithm and Java 6 standard service name. / HMAC 알고리즘 및 Java 6 표준 서비스 이름. */
    private static final String HMAC_SHA1 = "HmacSHA1";

    /** Utility class. / 유틸리티 클래스. */
    private StunIntegrity() {
    }

    /** Encodes with optional integrity and final fingerprint, retaining the caller's builder for later use. / 선택 무결성과 마지막 지문을 포함해 인코딩하고 호출자의 작성기를 유지한다.
     * @param builder the preliminary STUN attributes / 먼저 들어갈 STUN 속성
     * @param key bytes from the negotiated STUN credential, or null to omit integrity / 협상한 STUN 인증 정보의 바이트. 무결성 생략 시 null
     * @param fingerprint whether a final STUN fingerprint is required / 마지막 STUN 지문을 추가할지 여부
     * @return wire datagram / 전송 데이터그램 */
    public static byte[] encode(StunMessage.Builder builder, byte[] key, boolean fingerprint) {
        byte[] raw = builder.encode();
        StunMessage original = StunMessage.parse(raw, 0, raw.length);
        if (original.getAttribute(MESSAGE_INTEGRITY) != null || original.getAttribute(MESSAGE_INTEGRITY_SHA256) != null
                || original.getAttribute(FINGERPRINT) != null) { // 무결성 필드는 이 작성 단계에서만 붙인다.
            throw new IllegalArgumentException("The STUN message already contains integrity fields");
        }
        int lengthWithIntegrity = raw.length + (key == null ? 0 : 4 + SHA1_SIZE);
        int packetLength = lengthWithIntegrity + (fingerprint ? 8 : 0);
        if (packetLength - StunMessage.HEADER_SIZE > 0xfffc) {
            throw new IllegalArgumentException("STUN integrity fields exceed the message length limit");
        }
        byte[] wire = Arrays.copyOf(raw, packetLength);
        ByteBuffer output = ByteBuffer.wrap(wire);
        if (key != null) { // HMAC 계산 시 헤더 길이는 MESSAGE-INTEGRITY 끝까지로 조정한다.
            output.putShort(2, (short) (lengthWithIntegrity - StunMessage.HEADER_SIZE));
            byte[] hmac = hmac(wire, raw.length, key);
            output.position(raw.length);
            output.putShort((short) MESSAGE_INTEGRITY).putShort((short) SHA1_SIZE).put(hmac);
        }
        output.putShort(2, (short) (packetLength - StunMessage.HEADER_SIZE));
        if (fingerprint) { // CRC는 최종 길이를 가진 헤더와 FINGERPRINT 앞까지의 바이트를 사용한다.
            output.position(lengthWithIntegrity);
            output.putShort((short) FINGERPRINT).putShort((short) 4).putInt(crc(wire, lengthWithIntegrity));
        }
        return wire;
    }

    /** Tests the MESSAGE-INTEGRITY HMAC for an ICE datagram. / ICE 데이터그램의 MESSAGE-INTEGRITY HMAC을 검사한다.
     * @param message received message / 수신 메시지
     * @param key negotiated STUN credential bytes / 협상한 STUN 인증 정보 바이트
     * @return true only when an unambiguous SHA-1 field matches / 하나의 SHA-1 필드가 일치할 때만 true */
    public static boolean verifyIntegrity(StunMessage message, byte[] key) {
        Attribute integrity = unique(message, MESSAGE_INTEGRITY);
        if (integrity == null) {
            return false;
        }
        byte[] value = integrity.getValue();
        if (value.length != SHA1_SIZE) {
            return false;
        }
        byte[] wire = message.getEncoded();
        int end = integrity.offset() + 4 + SHA1_SIZE;
        ByteBuffer.wrap(wire).putShort(2, (short) (end - StunMessage.HEADER_SIZE));
        return MessageDigest.isEqual(value, hmac(wire, integrity.offset(), key));
    }

    /** Reads an attribute covered by the SHA-1 field. Call after checking the HMAC. / SHA-1 필드가 보호하는 속성을 읽는다. HMAC 확인 후에 호출한다.
     * @param message authenticated message / 인증한 메시지
     * @param type requested attribute type / 요청할 속성 유형
     * @return first value before the integrity field, or null / 무결성 필드 앞의 첫 값 또는 null */
    public static Attribute authenticatedAttribute(StunMessage message, int type) {
        Attribute integrity = unique(message, MESSAGE_INTEGRITY);
        Attribute attribute = message.getAttribute(type);
        return integrity != null && attribute != null && attribute.offset() < integrity.offset() ? attribute : null;
    }

    /** Checks that a unique fingerprint exists at the end and matches the original bytes. / 끝에 하나의 지문이 있고 원본 바이트와 맞는지 검사한다.
     * @param message received datagram / 수신 데이터그램
     * @return true for a valid final CRC fingerprint / 유효한 마지막 CRC 지문이면 true */
    public static boolean verifyFingerprint(StunMessage message) {
        Attribute field = unique(message, FINGERPRINT);
        if (field == null) {
            return false;
        }
        byte[] value = field.getValue();
        byte[] wire = message.getEncoded();
        int offset = field.offset();
        return value.length == 4 && offset + 8 == wire.length && ByteBuffer.wrap(value).getInt() == crc(wire, offset);
    }

    /** Finds a uniquely occurring security attribute. / 한 번만 나타난 보안 속성을 찾는다.
     * @param message parsed message / 해석한 메시지
     * @param type required attribute type / 필요한 속성 유형
     * @return unique attribute or null for absent or ambiguous data / 유일한 속성. 없거나 모호하면 null */
    private static Attribute unique(StunMessage message, int type) {
        Attribute found = null;
        for (Attribute field : message.getAttributes()) { // 보안 속성이 중복되면 모호한 입력으로 처리한다.
            if (field.getType() == type) {
                if (found != null) {
                    return null;
                }
                found = field;
            }
        }
        return found;
    }

    /** Computes the STUN HMAC over the prefix before its attribute header. / 무결성 헤더 앞부분의 STUN HMAC을 계산한다.
     * @param wire packet with adjusted length / 길이를 조정한 패킷
     * @param length covered byte count / 무결성 보장 바이트 수
     * @param key nonempty credential key / 비어 있지 않은 인증 키
     * @return SHA-1 HMAC / SHA-1 HMAC */
    private static byte[] hmac(byte[] wire, int length, byte[] key) {
        if (key == null || key.length == 0) {
            throw new IllegalArgumentException("A STUN integrity key is required");
        }
        try {
            Mac mac = Mac.getInstance(HMAC_SHA1);
            mac.init(new SecretKeySpec(key, HMAC_SHA1));
            mac.update(wire, 0, length);
            return mac.doFinal();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot initialize STUN HMAC-SHA1", e);
        }
    }

    /** Computes the RFC 8489 fingerprint value. / RFC 8489 지문 값을 계산한다.
     * @param wire final packet / 최종 패킷
     * @param length covered octet count / 검사할 바이트 수
     * @return CRC-32 with the fingerprint mask / 지문 마스크를 적용한 CRC-32 */
    private static int crc(byte[] wire, int length) {
        CRC32 crc = new CRC32();
        crc.update(wire, 0, length);
        return ((int) crc.getValue()) ^ FINGERPRINT_MASK;
    }
}
