package org.duckdns.hjow.swingwebpanel.net.rtc.stun;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.zip.CRC32;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.Attribute;

/** Creates and verifies the STUN integrity fields used by ICE and TURN. / ICE와 TURN이 사용하는 STUN 무결성 필드를 생성하고 검증한다. */
public final class StunIntegrity {
    /** HMAC-SHA1 STUN MESSAGE-INTEGRITY attribute. / HMAC-SHA1 STUN MESSAGE-INTEGRITY 속성. */
    public static final int MESSAGE_INTEGRITY = 0x0008;
    /** HMAC-SHA256 STUN MESSAGE-INTEGRITY-SHA256 attribute. / HMAC-SHA256 STUN MESSAGE-INTEGRITY-SHA256 속성. */
    public static final int MESSAGE_INTEGRITY_SHA256 = 0x001c;
    /** CRC-32 STUN FINGERPRINT attribute. / CRC-32 STUN FINGERPRINT 속성. */
    public static final int FINGERPRINT = 0x8028;
    /** XOR constant applied to the CRC value. / CRC 값에 적용하는 XOR 상수. */
    private static final int FINGERPRINT_MASK = 0x5354554e;

    /** Supported integrity attributes and their Java MAC parameters. / 지원하는 무결성 속성과 Java MAC 매개변수. */
    private enum Algorithm {
        /** Legacy STUN HMAC-SHA1 for ICE or a compatible TURN server. / ICE 또는 호환 TURN 서버를 위한 STUN HMAC-SHA1. */
        SHA1(MESSAGE_INTEGRITY, 20, "HmacSHA1"),
        /** Full length STUN HMAC-SHA256. / 전체 길이 STUN HMAC-SHA256. */
        SHA256(MESSAGE_INTEGRITY_SHA256, 32, "HmacSHA256");

        /** Wire attribute type. / 전송 속성 유형. */
        final int type;
        /** Expected digest length. / 예상 다이제스트 길이. */
        final int size;
        /** JCA message authentication service. / JCA 메시지 인증 서비스. */
        final String service;

        /** Assigns the attribute and its exact HMAC representation. / 속성과 정확한 HMAC 표현을 지정한다.
         * @param type attribute type / 속성 유형
         * @param size digest byte length / 다이제스트 바이트 길이
         * @param service MAC service name / MAC 서비스 이름 */
        Algorithm(int type, int size, String service) {
            this.type = type;
            this.size = size;
            this.service = service;
        }
    }

    /** Utility class. / 유틸리티 클래스. */
    private StunIntegrity() {
    }

    /** Encodes with optional integrity and final fingerprint, retaining the caller's builder for later use. / 선택 무결성과 마지막 지문을 포함해 인코딩하고 호출자의 작성기를 유지한다.
     * @param builder the preliminary STUN attributes / 먼저 들어갈 STUN 속성
     * @param key bytes from the negotiated STUN credential, or null to omit integrity / 협상한 STUN 인증 정보의 바이트. 무결성 생략 시 null
     * @param fingerprint whether a final STUN fingerprint is required / 마지막 STUN 지문을 추가할지 여부
     * @return wire datagram / 전송 데이터그램 */
    public static byte[] encode(StunMessage.Builder builder, byte[] key, boolean fingerprint) {
        return encode(builder, key, fingerprint, Algorithm.SHA1);
    }

    /** Encodes a message with full length SHA-256 integrity and optional fingerprint. / 전체 길이 SHA-256 무결성과 선택 지문으로 메시지를 인코딩한다.
     * @param builder preliminary STUN attributes / 먼저 쓰는 STUN 속성
     * @param key negotiated nonempty credential key / 협상한 비어 있지 않은 인증 키
     * @param fingerprint whether to append the CRC fingerprint / CRC 지문을 추가할지 여부
     * @return wire datagram / 전송 데이터그램 */
    public static byte[] encodeSha256(StunMessage.Builder builder, byte[] key, boolean fingerprint) {
        if (key == null || key.length == 0) {
            throw new IllegalArgumentException("A STUN integrity key is required");
        }
        return encode(builder, key, fingerprint, Algorithm.SHA256);
    }

    /** Encodes a selected integrity algorithm with the same packet boundary rules. / 같은 패킷 경계 규칙으로 선택한 무결성 알고리즘을 인코딩한다.
     * @param builder preliminary STUN attributes / 먼저 쓰는 STUN 속성
     * @param key negotiated key or null for an unsigned message / 협상 키. 서명 없는 메시지면 null
     * @param fingerprint whether to append a final fingerprint / 마지막 지문 추가 여부
     * @param algorithm selected integrity attribute / 선택 무결성 속성
     * @return wire datagram / 전송 데이터그램 */
    private static byte[] encode(StunMessage.Builder builder, byte[] key, boolean fingerprint, Algorithm algorithm) {
        byte[] raw = builder.encode();
        StunMessage original = StunMessage.parse(raw, 0, raw.length);
        if (original.getAttribute(MESSAGE_INTEGRITY) != null || original.getAttribute(MESSAGE_INTEGRITY_SHA256) != null
                || original.getAttribute(FINGERPRINT) != null) { // 무결성 필드는 이 작성 단계에서만 붙인다.
            throw new IllegalArgumentException("The STUN message already contains integrity fields");
        }
        int lengthWithIntegrity = raw.length + (key == null ? 0 : 4 + algorithm.size);
        int packetLength = lengthWithIntegrity + (fingerprint ? 8 : 0);
        if (packetLength - StunMessage.HEADER_SIZE > 0xfffc) {
            throw new IllegalArgumentException("STUN integrity fields exceed the message length limit");
        }
        byte[] wire = Arrays.copyOf(raw, packetLength);
        ByteBuffer output = ByteBuffer.wrap(wire);
        if (key != null) { // HMAC 계산 시 헤더 길이는 MESSAGE-INTEGRITY 끝까지로 조정한다.
            output.putShort(2, (short) (lengthWithIntegrity - StunMessage.HEADER_SIZE));
            byte[] hmac = hmac(wire, raw.length, key, algorithm);
            output.position(raw.length);
            output.putShort((short) algorithm.type).putShort((short) algorithm.size).put(hmac);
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
        return verify(message, key, Algorithm.SHA1);
    }

    /** Tests one complete SHA-256 STUN integrity value. / 전체 SHA-256 STUN 무결성 값 하나를 검사한다.
     * @param message received message / 수신 메시지
     * @param key negotiated credential key / 협상한 인증 키
     * @return true for a single correct full-length digest / 정확한 전체 길이 다이제스트 하나면 true */
    public static boolean verifySha256(StunMessage message, byte[] key) {
        return verify(message, key, Algorithm.SHA256);
    }

    /** Verifies the exact signed data range of a selected integrity algorithm. / 선택한 무결성 알고리즘의 정확한 서명 범위를 검증한다.
     * @param message received message / 수신 메시지
     * @param key negotiated credential key / 협상한 인증 키
     * @param algorithm selected integrity field / 선택 무결성 속성
     * @return true if the selected field matches exactly / 선택한 필드가 정확히 일치하면 true */
    private static boolean verify(StunMessage message, byte[] key, Algorithm algorithm) {
        Attribute integrity = unique(message, algorithm.type);
        if (integrity == null) {
            return false;
        }
        byte[] value = integrity.getValue();
        if (value.length != algorithm.size) {
            return false;
        }
        byte[] wire = message.getEncoded();
        int end = integrity.offset() + 4 + algorithm.size;
        ByteBuffer.wrap(wire).putShort(2, (short) (end - StunMessage.HEADER_SIZE));
        return MessageDigest.isEqual(value, hmac(wire, integrity.offset(), key, algorithm));
    }

    /** Reads an attribute covered by the SHA-1 field. Call after checking the HMAC. / SHA-1 필드가 보호하는 속성을 읽는다. HMAC 확인 후에 호출한다.
     * @param message authenticated message / 인증한 메시지
     * @param type requested attribute type / 요청할 속성 유형
     * @return first value before the integrity field, or null / 무결성 필드 앞의 첫 값 또는 null */
    public static Attribute authenticatedAttribute(StunMessage message, int type) {
        return authenticatedAttribute(message, type, Algorithm.SHA1);
    }

    /** Reads a field only from the SHA-256 authenticated prefix after verification. / 검증한 SHA-256 인증 앞부분에서만 필드를 읽는다.
     * @param message authenticated STUN message / 인증한 STUN 메시지
     * @param type requested attribute type / 요청할 속성 유형
     * @return covered attribute or null / 무결성이 보호하는 속성. 없으면 null */
    public static Attribute authenticatedSha256Attribute(StunMessage message, int type) {
        return authenticatedAttribute(message, type, Algorithm.SHA256);
    }

    /** Finds a field preceding the selected integrity attribute. / 선택한 무결성 속성보다 앞에 있는 필드를 찾는다.
     * @param message authenticated message / 인증한 메시지
     * @param type requested attribute type / 요청할 속성 유형
     * @param algorithm verified integrity algorithm / 검증한 무결성 알고리즘
     * @return covered attribute or null / 무결성이 보호하는 속성. 없으면 null */
    private static Attribute authenticatedAttribute(StunMessage message, int type, Algorithm algorithm) {
        Attribute integrity = unique(message, algorithm.type);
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
     * @param algorithm selected MAC algorithm / 선택한 MAC 알고리즘
     * @return full STUN HMAC / 전체 STUN HMAC */
    private static byte[] hmac(byte[] wire, int length, byte[] key, Algorithm algorithm) {
        if (key == null || key.length == 0) {
            throw new IllegalArgumentException("A STUN integrity key is required");
        }
        try {
            Mac mac = Mac.getInstance(algorithm.service);
            mac.init(new SecretKeySpec(key, algorithm.service));
            mac.update(wire, 0, length);
            return mac.doFinal();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot initialize STUN message integrity", e);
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
