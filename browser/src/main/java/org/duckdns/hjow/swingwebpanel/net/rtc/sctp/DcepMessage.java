package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;

/** DCEP channel metadata and WebRTC SCTP payload identifiers. / DCEP 채널 메타데이터와 WebRTC SCTP 페이로드 식별자. */
final class DcepMessage {
    /** DCEP protocol identifier. / DCEP 프로토콜 식별자. */
    static final int PPID_DCEP = 50;
    /** Nonempty UTF-8 message identifier. / 비어 있지 않은 UTF-8 메시지 식별자. */
    static final int PPID_TEXT = 51;
    /** Nonempty binary message identifier. / 비어 있지 않은 바이너리 메시지 식별자. */
    static final int PPID_BINARY = 53;
    /** Empty UTF-8 message identifier. / 빈 UTF-8 메시지 식별자. */
    static final int PPID_EMPTY_TEXT = 56;
    /** Empty binary message identifier. / 빈 바이너리 메시지 식별자. */
    static final int PPID_EMPTY_BINARY = 57;
    /** DATA_CHANNEL_OPEN message type. / DATA_CHANNEL_OPEN 메시지 유형. */
    private static final int OPEN = 3;
    /** DATA_CHANNEL_ACK message type. / DATA_CHANNEL_ACK 메시지 유형. */
    private static final int ACK = 2;
    /** Reliable transmission policy. / 신뢰 전송 정책. */
    static final int RELIABLE = 0;
    /** Retransmission-count-limited policy. / 재전송 횟수를 제한하는 정책. */
    static final int RETRANSMITS = 1;
    /** Lifetime-limited policy. / 유효 시간을 제한하는 정책. */
    static final int LIFETIME = 2;
    /** Flag marking an unordered channel. / 비순차 채널 플래그. */
    private static final int UNORDERED = 0x80;
    /** Width of the OPEN header before strings. / 문자열 앞의 OPEN 헤더 크기. */
    private static final int OPEN_HEADER_SIZE = 12;
    /** String encoding in metadata and text messages. / 메타데이터와 텍스트 메시지에 쓰는 문자열 인코딩. */
    private static final Charset UTF_8 = Charset.forName("UTF-8");

    /** Channel name. / 채널 이름. */
    final String label;
    /** Application protocol identifier text. / 응용 프로토콜 식별자 문자열. */
    final String protocol;
    /** Channel scheduling priority. / 채널 스케줄링 우선순위. */
    final int priority;
    /** One of the reliability policies. / 신뢰 전송 정책 중 하나. */
    final int policy;
    /** Unsigned retransmission or lifetime parameter. / 부호 없는 재전송 횟수 또는 유효 시간 매개변수. */
    final long reliability;
    /** Whether the channel orders its messages. / 채널이 메시지 순서를 유지하는지 여부. */
    final boolean ordered;

    /** Constructs checked DCEP metadata. / 검사한 DCEP 메타데이터를 구성한다.
     * @param label channel name / 채널 이름
     * @param protocol application subprotocol / 응용 하위 프로토콜
     * @param priority unsigned channel priority / 부호 없는 채널 우선순위
     * @param policy reliability policy / 신뢰 전송 정책
     * @param reliability retransmission limit or lifetime milliseconds / 재전송 한도 또는 유효 시간(밀리초)
     * @param ordered whether to order user messages / 사용자 메시지 순서를 유지하는지 여부 */
    DcepMessage(String label, String protocol, int priority, int policy, long reliability, boolean ordered) {
        if (label == null || protocol == null || priority < 0 || priority > 65535 || policy < RELIABLE || policy > LIFETIME
                || reliability < 0 || reliability > 0xffffffffL) {
            throw new IllegalArgumentException("Invalid DCEP channel metadata");
        }
        this.label = label;
        this.protocol = protocol;
        this.priority = priority;
        this.policy = policy;
        this.reliability = policy == RELIABLE ? 0 : reliability;
        this.ordered = ordered;
    }

    /** Writes DATA_CHANNEL_OPEN with exact UTF-8 lengths. / 정확한 UTF-8 바이트 길이로 DATA_CHANNEL_OPEN을 쓴다.
     * @return DCEP OPEN bytes / DCEP OPEN 바이트 */
    byte[] encodeOpen() {
        byte[] name = encodeText(label);
        byte[] subprotocol = encodeText(protocol);
        if (name.length > 65535 || subprotocol.length > 65535) {
            throw new IllegalArgumentException("DCEP channel text exceeds its UTF-8 limit");
        }
        int type = policy | (ordered ? 0 : UNORDERED);
        ByteBuffer output = ByteBuffer.allocate(OPEN_HEADER_SIZE + name.length + subprotocol.length);
        output.put((byte) OPEN).put((byte) type).putShort((short) priority).putInt((int) reliability);
        output.putShort((short) name.length).putShort((short) subprotocol.length).put(name).put(subprotocol);
        return output.array();
    }

    /** Validates and reads an incoming DATA_CHANNEL_OPEN. / 수신 DATA_CHANNEL_OPEN을 검증하고 읽는다.
     * @param bytes full OPEN message / 전체 OPEN 메시지
     * @return channel metadata / 채널 메타데이터 */
    static DcepMessage parseOpen(byte[] bytes) {
        if (bytes == null || bytes.length < OPEN_HEADER_SIZE || bytes[0] != OPEN) {
            throw new IllegalArgumentException("Invalid DCEP OPEN");
        }
        ByteBuffer input = ByteBuffer.wrap(bytes);
        input.get();
        int type = input.get() & 0xff;
        int priority = input.getShort() & 0xffff;
        long reliability = input.getInt() & 0xffffffffL;
        int labelLength = input.getShort() & 0xffff;
        int protocolLength = input.getShort() & 0xffff;
        if (input.remaining() != labelLength + protocolLength) {
            throw new IllegalArgumentException("Invalid DCEP OPEN lengths");
        }
        String label = decodeText(bytes, OPEN_HEADER_SIZE, labelLength);
        String protocol = decodeText(bytes, OPEN_HEADER_SIZE + labelLength, protocolLength);
        return new DcepMessage(label, protocol, priority, type & ~UNORDERED, reliability, (type & UNORDERED) == 0);
    }

    /** Returns the DCEP acknowledgement encoding. / DCEP 확인 응답의 인코딩을 반환한다.
     * @return independent DATA_CHANNEL_ACK bytes / DATA_CHANNEL_ACK 바이트 복사본 */
    static byte[] encodeAck() {
        return new byte[] { ACK };
    }

    /** Identifies the single-byte DATA_CHANNEL_ACK message. / 한 바이트의 DATA_CHANNEL_ACK 메시지를 식별한다.
     * @param bytes complete DCEP message / 전체 DCEP 메시지
     * @return whether the message is an ACK / ACK 메시지인지 여부 */
    static boolean isAck(byte[] bytes) {
        return bytes != null && bytes.length == 1 && bytes[0] == ACK;
    }

    /** Encodes a WebRTC string payload, converting isolated surrogate code units to U+FFFD. / 고립 서로게이트를 U+FFFD로 바꿔 WebRTC 문자열을 인코딩한다.
     * @param text the JavaScript message string / 자바스크립트 메시지 문자열
     * @return sequence with its application PPID / 응용 PPID와 바이트 */
    static Payload text(String text) {
        byte[] bytes = encodeText(text);
        return bytes.length == 0 ? new Payload(PPID_EMPTY_TEXT, new byte[1]) : new Payload(PPID_TEXT, bytes);
    }

    /** Encodes a WebRTC binary payload without altering the caller's message. / 호출자의 메시지를 바꾸지 않고 WebRTC 바이너리를 인코딩한다.
     * @param bytes binary message / 바이너리 메시지
     * @return sequence with its application PPID / 응용 PPID와 바이트 */
    static Payload binary(byte[] bytes) {
        return bytes.length == 0 ? new Payload(PPID_EMPTY_BINARY, new byte[1]) : new Payload(PPID_BINARY, bytes.clone());
    }

    /** Interprets one SCTP user message according to its WebRTC PPID. / WebRTC PPID를 기준으로 SCTP 사용자 메시지 하나를 해석한다.
     * @param ppid payload protocol identifier / 페이로드 프로토콜 식별자
     * @param bytes SCTP user message bytes / SCTP 사용자 메시지 바이트
     * @return a String for text, or byte array for binary / 텍스트면 String, 바이너리면 바이트 배열 */
    static Object decodeUser(long ppid, byte[] bytes) {
        if (ppid == PPID_EMPTY_TEXT) {
            return "";
        }
        if (ppid == PPID_EMPTY_BINARY) {
            return new byte[0];
        }
        if (ppid == PPID_TEXT) {
            return decodeText(bytes, 0, bytes.length);
        }
        if (ppid == PPID_BINARY) {
            return bytes.clone();
        }
        throw new IllegalArgumentException("Unsupported WebRTC SCTP payload protocol identifier");
    }

    /** Encodes a scalar value string as UTF-8. / 스칼라 값 문자열을 UTF-8로 인코딩한다.
     * @param text UTF-16 string / UTF-16 문자열
     * @return UTF-8 bytes / UTF-8 바이트 */
    private static byte[] encodeText(String text) {
        try {
            ByteBuffer encoded = UTF_8.newEncoder().onMalformedInput(CodingErrorAction.REPLACE)
                    .replaceWith(new byte[] { (byte) 0xef, (byte) 0xbf, (byte) 0xbd }).encode(CharBuffer.wrap(text));
            byte[] bytes = new byte[encoded.remaining()];
            encoded.get(bytes);
            return bytes;
        } catch (CharacterCodingException error) {
            throw new IllegalArgumentException("Could not encode DCEP text", error);
        }
    }

    /** Reads canonical UTF-8 from a message range. / 메시지 바이트 범위의 정규 UTF-8을 해석한다.
     * @param bytes message byte array / 메시지 바이트 배열
     * @param offset text start / 문자열 위치
     * @param length byte length / 바이트 길이
     * @return decoded text / 해석한 문자열 */
    private static String decodeText(byte[] bytes, int offset, int length) {
        try {
            ByteBuffer input = ByteBuffer.wrap(bytes, offset, length);
            String decoded = UTF_8.newDecoder().decode(input.duplicate()).toString();
            // Java 6 디코더가 수락하는 서로게이트 바이트열을 정규 UTF-8과 대조해 걸러낸다.
            if (!input.equals(ByteBuffer.wrap(encodeText(decoded)))) {
                throw new IllegalArgumentException("Malformed DCEP or WebRTC UTF-8 text");
            }
            return decoded;
        } catch (CharacterCodingException error) {
            throw new IllegalArgumentException("Malformed DCEP or WebRTC UTF-8 text", error);
        }
    }

    /** Byte payload and PPID for a WebRTC message. / WebRTC 메시지의 페이로드와 PPID. */
    static final class Payload {
        /** Payload protocol identifier. / 페이로드 프로토콜 식별자. */
        final int ppid;
        /** SCTP user data bytes. / SCTP 사용자 데이터 바이트. */
        final byte[] bytes;

        /** Captures owned bytes and their application identifier. / 소유한 바이트와 응용 식별자를 확보한다.
         * @param ppid payload protocol identifier / 페이로드 프로토콜 식별자
         * @param bytes owned message bytes / 소유한 메시지 바이트 */
        Payload(int ppid, byte[] bytes) {
            this.ppid = ppid;
            this.bytes = bytes;
        }
    }
}
