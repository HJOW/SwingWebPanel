package org.duckdns.hjow.swingwebpanel.net.rtc.stun;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Immutable STUN datagram framing from RFC 8489 §5 and §14. / RFC 8489 §5·§14의 불변 STUN 데이터그램 프레이밍. */
public final class StunMessage {
    /** The STUN fixed header length in octets. / STUN 고정 헤더의 바이트 길이. */
    static final int HEADER_SIZE = 20;
    /** The magic cookie after the message length. / 메시지 길이 뒤의 매직 쿠키. */
    static final int COOKIE = 0x2112a442;
    /** The Binding method code. / Binding 메서드 코드. */
    public static final int BINDING = 1;
    /** The largest body expressible with a 16-bit length and four-byte alignment. / 16비트 길이와 4바이트 정렬로 표현할 수 있는 최대 본문. */
    private static final int MAX_BODY_SIZE = 0xfffc;
    /** The unpredictable transaction identifier length in octets. / 예측 불가 트랜잭션 식별자의 바이트 길이. */
    public static final int TRANSACTION_ID_SIZE = 12;

    /** Two-bit STUN message class in protocol order. / 프로토콜 순서의 2비트 STUN 메시지 클래스. */
    public enum MessageClass {
        /** A request that expects a response. / 응답을 기대하는 요청. */
        REQUEST,
        /** An indication without a transaction response. / 트랜잭션 응답이 없는 통지. */
        INDICATION,
        /** A successful transaction response. / 성공한 트랜잭션 응답. */
        SUCCESS_RESPONSE,
        /** An unsuccessful transaction response. / 실패한 트랜잭션 응답. */
        ERROR_RESPONSE
    }

    /** An ordered attribute slice excluding its alignment padding. / 정렬 패딩을 제외한 순서 있는 속성 구간. */
    public static final class Attribute {
        /** Owned immutable encoded datagram. / 소유한 불변 데이터그램 원문. */
        private final byte[] packet;
        /** Attribute type number. / 속성 유형 번호. */
        private final int type;
        /** Offset of the attribute type in the datagram. / 데이터그램 안의 속성 유형 위치. */
        private final int offset;
        /** Unpadded attribute value length. / 패딩 없는 속성 값 길이. */
        private final int length;

        /** Captures one validated attribute range. / 검증한 속성 범위 하나를 확보한다.
         * @param packet backing datagram / 바탕 데이터그램
         * @param type attribute type / 속성 유형
         * @param offset header offset / 헤더 위치
         * @param length unpadded value length / 패딩 없는 값 길이 */
        private Attribute(byte[] packet, int type, int offset, int length) {
            this.packet = packet;
            this.type = type;
            this.offset = offset;
            this.length = length;
        }

        /** Returns the wire attribute number. / 전송 속성 번호를 반환한다.
         * @return unsigned 16-bit type / 부호 없는 16비트 유형 */
        public int getType() {
            return type;
        }

        /** Returns whether decoding this attribute is required. / 속성을 해석해야 하는지 반환한다.
         * @return true for comprehension-required attributes / 해석이 필수인 속성이면 true */
        public boolean isRequired() {
            return (type & 0x8000) == 0;
        }

        /** Returns a copy of the unpadded value. / 패딩 없는 값의 복사본을 반환한다.
         * @return attribute value bytes / 속성 값 바이트 */
        public byte[] getValue() {
            return Arrays.copyOfRange(packet, offset + 4, offset + 4 + length);
        }

        /** Returns the byte position of the attribute header. / 속성 헤더의 바이트 위치를 반환한다.
         * @return offset from the beginning of the datagram / 데이터그램 시작부터의 위치 */
        int offset() {
            return offset;
        }
    }

    /** Appends raw TLV attributes and writes an aligned STUN message. / 원시 TLV 속성을 추가하고 정렬된 STUN 메시지를 쓴다. */
    public static final class Builder {
        /** Encoded method and class bits for the header. / 헤더용으로 인코딩된 메서드와 클래스 비트. */
        private final int type;
        /** Captured transaction identifier. / 확보한 트랜잭션 식별자. */
        private final byte[] transactionId;
        /** Encoded TLV attributes and padding. / 인코딩된 TLV 속성과 패딩. */
        private final ByteArrayOutputStream body = new ByteArrayOutputStream();

        /** Initializes explicit header parameters. / 명시적인 헤더 매개변수를 초기화한다.
         * @param method 12-bit STUN method number / 12비트 STUN 메서드 번호
         * @param messageClass message class / 메시지 클래스
         * @param transactionId 96-bit transaction identifier / 96비트 트랜잭션 식별자 */
        public Builder(int method, MessageClass messageClass, byte[] transactionId) {
            if (method < 0 || method > 0xfff || messageClass == null || transactionId == null
                    || transactionId.length != TRANSACTION_ID_SIZE) {
                throw new IllegalArgumentException("Invalid STUN header parameters");
            }
            int bits = messageClass.ordinal();
            type = (method & 0xf) | ((method & 0x70) << 1) | ((method & 0xf80) << 2) | ((bits & 1) << 4) | ((bits & 2) << 7);
            this.transactionId = transactionId.clone();
        }

        /** Appends a value with deterministic zero padding. / 값 뒤에 정해진 0 패딩을 붙인다.
         * @param attributeType unsigned 16-bit attribute type / 부호 없는 16비트 속성 유형
         * @param value attribute value / 속성 값
         * @return this builder / 이 작성기 */
        public Builder add(int attributeType, byte[] value) {
            if (attributeType < 0 || attributeType > 0xffff || value == null || value.length > MAX_BODY_SIZE
                    || body.size() + 4 + aligned(value.length) > MAX_BODY_SIZE) {
                throw new IllegalArgumentException("STUN attribute does not fit the message");
            }
            body.write(attributeType >> 8);
            body.write(attributeType);
            body.write(value.length >> 8);
            body.write(value.length);
            body.write(value, 0, value.length);
            for (int i = value.length; i < aligned(value.length); i++) { // 값 길이를 쓰고 정렬 바이트는 별도로 추가한다.
                body.write(0);
            }
            return this;
        }

        /** Encodes the current message with its exact body length. / 정확한 본문 길이로 현재 메시지를 인코딩한다.
         * @return independent STUN bytes / 독립된 STUN 바이트 */
        public byte[] encode() {
            ByteBuffer packet = ByteBuffer.allocate(HEADER_SIZE + body.size());
            packet.putShort((short) type).putShort((short) body.size()).putInt(COOKIE).put(transactionId);
            packet.put(body.toByteArray());
            return packet.array();
        }
    }

    /** Owned byte-for-byte datagram, including original padding. / 원래 패딩을 포함해 바이트 그대로 보유한 데이터그램. */
    private final byte[] packet;
    /** Decoded 12-bit method number. / 해석한 12비트 메서드 번호. */
    private final int method;
    /** Decoded message class. / 해석한 메시지 클래스. */
    private final MessageClass messageClass;
    /** Read-only ordered attribute list. / 순서를 보존한 읽기 전용 속성 목록. */
    private final List<Attribute> attributes;

    /** Takes ownership of parsed framing. / 해석한 프레이밍을 소유한다.
     * @param packet datagram bytes / 데이터그램 바이트
     * @param type encoded message type / 인코딩된 메시지 유형
     * @param attributes ordered attributes / 순서를 보존한 속성 */
    private StunMessage(byte[] packet, int type, List<Attribute> attributes) {
        this.packet = packet;
        method = (type & 0xf) | ((type & 0xe0) >>> 1) | ((type & 0x3e00) >>> 2);
        int code = ((type >>> 4) & 1) | ((type >>> 7) & 2);
        messageClass = MessageClass.values()[code];
        this.attributes = Collections.unmodifiableList(attributes);
    }

    /** Parses the exact datagram extent from a receive buffer. / 수신 버퍼에서 정확한 데이터그램 범위를 해석한다.
     * @param data receive buffer / 수신 버퍼
     * @param offset first byte of the datagram / 데이터그램 첫 바이트
     * @param length datagram length / 데이터그램 길이
     * @return message and ordered attributes / 메시지 및 순서 있는 속성
     * @throws IllegalArgumentException on invalid framing / 프레이밍이 잘못됐을 때 */
    public static StunMessage parse(byte[] data, int offset, int length) {
        if (data == null || offset < 0 || length < HEADER_SIZE || length > HEADER_SIZE + MAX_BODY_SIZE || offset > data.length - length) {
            throw new IllegalArgumentException("Invalid STUN datagram size");
        }
        byte[] packet = Arrays.copyOfRange(data, offset, offset + length);
        ByteBuffer input = ByteBuffer.wrap(packet);
        int type = input.getShort() & 0xffff;
        int bodyLength = input.getShort() & 0xffff;
        if ((type & 0xc000) != 0 || bodyLength != length - HEADER_SIZE || (bodyLength & 3) != 0 || input.getInt() != COOKIE) {
            throw new IllegalArgumentException("Invalid STUN header");
        }
        input.position(HEADER_SIZE);
        List<Attribute> attributes = new ArrayList<Attribute>();
        while (input.hasRemaining()) { // 속성 길이를 패딩까지 검증한 뒤에만 다음 헤더로 이동한다.
            int start = input.position();
            int attributeType = input.getShort() & 0xffff;
            int attributeLength = input.getShort() & 0xffff;
            int paddedLength = aligned(attributeLength);
            if (paddedLength > input.remaining()) {
                throw new IllegalArgumentException("Truncated STUN attribute");
            }
            attributes.add(new Attribute(packet, attributeType, start, attributeLength));
            input.position(input.position() + paddedLength);
        }
        return new StunMessage(packet, type, attributes);
    }

    /** Returns the STUN method. / STUN 메서드를 반환한다.
     * @return unsigned 12-bit method / 부호 없는 12비트 메서드 */
    public int getMethod() {
        return method;
    }

    /** Returns the decoded class. / 해석한 클래스를 반환한다.
     * @return request, indication, success or error / 요청, 통지, 성공 또는 오류 */
    public MessageClass getMessageClass() {
        return messageClass;
    }

    /** Returns a copy of the transaction identifier. / 트랜잭션 식별자의 복사본을 반환한다.
     * @return 96-bit identifier / 96비트 식별자 */
    public byte[] getTransactionId() {
        return Arrays.copyOfRange(packet, 8, HEADER_SIZE);
    }

    /** Returns all ordered attributes, including duplicate types. / 같은 유형이 여러 번 나온 경우에도 순서대로 모든 속성을 반환한다.
     * @return immutable attribute list / 불변 속성 목록 */
    public List<Attribute> getAttributes() {
        return attributes;
    }

    /** Returns the first occurrence of an attribute type. / 해당 유형이 처음 나타난 속성을 반환한다.
     * @param type unsigned 16-bit attribute type / 부호 없는 16비트 속성 유형
     * @return the first occurrence or null / 첫 속성 또는 null */
    public Attribute getAttribute(int type) {
        for (Attribute attribute : attributes) { // 수신 순서를 유지해 같은 유형 중 첫 값을 선택한다.
            if (attribute.getType() == type) {
                return attribute;
            }
        }
        return null;
    }

    /** Returns an independent copy of the original wire bytes. / 원래 전송 바이트의 독립 복사본을 반환한다.
     * @return complete original datagram / 완전한 원본 데이터그램 */
    public byte[] getEncoded() {
        return packet.clone();
    }

    /** Rounds up to a four-byte boundary. / 4바이트 경계로 올림한다.
     * @param length unaligned octet count / 정렬 전 바이트 수
     * @return aligned length / 정렬된 길이 */
    private static int aligned(int length) {
        return (length + 3) & ~3;
    }
}
