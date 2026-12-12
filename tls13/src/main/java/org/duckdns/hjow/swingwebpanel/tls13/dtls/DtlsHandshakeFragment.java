package org.duckdns.hjow.swingwebpanel.tls13.dtls;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.tls13.Tls13Exception;
import org.duckdns.hjow.swingwebpanel.tls13.proto.ByteReader;
import org.duckdns.hjow.swingwebpanel.tls13.proto.ByteWriter;

/** A complete or fragmented handshake message within the DTLS record layer. / DTLS 레코드 계층의 완전한 핸드셰이크 메시지 또는 그 조각. */
public final class DtlsHandshakeFragment {
    /** Size of the DTLS handshake header. / DTLS 핸드셰이크 헤더 크기. */
    public static final int HEADER_SIZE = 12;
    /** Maximum length representable by the uint24 header fields. / 헤더의 uint24 필드가 표현할 수 있는 최대 길이. */
    static final int MAX_MESSAGE_LENGTH = 0xffffff;
    /** Largest sequence number representable in one handshake. / 한 핸드셰이크에서 표현할 수 있는 최대 순번. */
    static final int MAX_SEQUENCE = 0xffff;

    /** Handshake message type. / 핸드셰이크 메시지 유형. */
    private final int type;
    /** Entire message body length. / 전체 메시지 본문의 길이. */
    private final int messageLength;
    /** Sequence number of this handshake message. / 핸드셰이크 메시지의 순번. */
    private final int sequence;
    /** Position of the fragment within the body. / 메시지 본문에서 조각의 위치. */
    private final int offset;
    /** Owned fragment bytes. / 소유한 조각 바이트. */
    private final byte[] data;

    /** Creates a fragment from an independent copy of its bytes. / 바이트의 독립 복사본에서 조각을 만든다.
     * @param type handshake message type / 핸드셰이크 메시지 유형
     * @param messageLength full handshake body length / 전체 핸드셰이크 본문 길이
     * @param sequence handshake sequence number / 핸드셰이크 순번
     * @param offset fragment offset in the full body / 전체 본문에서 조각의 위치
     * @param data bytes of this fragment / 이 조각의 바이트 */
    public DtlsHandshakeFragment(int type, int messageLength, int sequence, int offset, byte[] data) {
        this(type, messageLength, sequence, offset, data, true);
    }

    /** Captures a validated fragment with its ownership rule. / 검증한 조각을 소유권 규칙과 함께 확보한다.
     * @param type handshake message type / 핸드셰이크 메시지 유형
     * @param messageLength full body length / 전체 본문 길이
     * @param sequence handshake sequence number / 핸드셰이크 순번
     * @param offset first body byte carried in the fragment / 조각에 실린 첫 본문 바이트 위치
     * @param data fragment data / 조각 데이터
     * @param copy whether to copy the data / 데이터를 복사할지 여부 */
    private DtlsHandshakeFragment(int type, int messageLength, int sequence, int offset, byte[] data, boolean copy) {
        if (type < 0 || type > 0xff || sequence < 0 || sequence > MAX_SEQUENCE || data == null
                || !valid(messageLength, offset, data.length)) {
            throw new IllegalArgumentException("Invalid DTLS handshake fragment");
        }
        this.type = type;
        this.messageLength = messageLength;
        this.sequence = sequence;
        this.offset = offset;
        this.data = copy ? data.clone() : data;
    }

    /** Reads all whole handshake fragments in a plaintext record. / 평문 레코드 안의 완전한 핸드셰이크 조각을 모두 읽는다.
     * @param plaintext complete DTLS handshake record fragment / 완전한 DTLS 핸드셰이크 레코드 조각
     * @return ordered list of independent fragments / 독립 조각의 순서 있는 목록
     * @throws Tls13Exception for invalid fields or cut record contents / 필드가 잘못됐거나 레코드 내용이 잘렸을 때 */
    public static List<DtlsHandshakeFragment> parse(byte[] plaintext) throws Tls13Exception {
        if (plaintext == null || plaintext.length < HEADER_SIZE) {
            throw Tls13Exception.protocol(Tls13Exception.DECODE_ERROR, "DTLS handshake header is truncated");
        }
        ByteReader source = new ByteReader(plaintext);
        List<DtlsHandshakeFragment> result = new ArrayList<DtlsHandshakeFragment>();
        while (source.remaining() > 0) { // 같은 레코드의 모든 조각을 각 헤더가 제공하는 경계로 구분한다.
            int type = source.u8();
            int total = source.u24();
            int sequence = source.u16();
            int offset = source.u24();
            int length = source.u24();
            if (!valid(total, offset, length)) {
                throw Tls13Exception.protocol(Tls13Exception.DECODE_ERROR, "DTLS handshake fragment has an invalid range");
            }
            result.add(new DtlsHandshakeFragment(type, total, sequence, offset, source.bytes(length), false));
        }
        return Collections.unmodifiableList(result);
    }

    /** Encodes a fragment including its DTLS handshake header. / DTLS 핸드셰이크 헤더와 함께 조각을 인코딩한다.
     * @return independent encoded bytes / 독립 인코딩 바이트 */
    public byte[] encode() {
        return new ByteWriter().u8(type).u24(messageLength).u16(sequence).u24(offset).u24(data.length).bytes(data).toByteArray();
    }

    /** Returns the message type. / 메시지 유형을 반환한다.
     * @return unsigned handshake type / 부호 없는 핸드셰이크 유형 */
    public int getType() {
        return type;
    }

    /** Returns the entire message length. / 전체 메시지 길이를 반환한다.
     * @return length of the body before fragmentation / 조각화 전 본문의 길이 */
    public int getMessageLength() {
        return messageLength;
    }

    /** Returns the per-handshake message sequence number. / 핸드셰이크에서 메시지 순번을 반환한다.
     * @return unsigned 16-bit message sequence / 부호 없는 16비트 메시지 순번 */
    public int getSequence() {
        return sequence;
    }

    /** Returns the fragment offset. / 조각 위치를 반환한다.
     * @return position in the full body / 전체 본문에서의 위치 */
    public int getOffset() {
        return offset;
    }

    /** Returns an independent copy of the fragment bytes. / 조각 바이트의 독립 복사본을 반환한다.
     * @return fragment or full body / 조각 또는 전체 본문 */
    public byte[] getData() {
        return data.clone();
    }

    /** Validates the length and position without overflowing arithmetic. / 정수 산술이 넘치지 않도록 길이와 위치를 검증한다.
     * @param total full message body length / 전체 메시지 본문 길이
     * @param offset fragment offset / 조각 위치
     * @param length occupied length / 차지하는 길이
     * @return whether the range is valid / 범위가 유효한지 여부 */
    private static boolean valid(int total, int offset, int length) {
        return total >= 0 && total <= MAX_MESSAGE_LENGTH && offset >= 0 && offset <= total && length <= total - offset
                && (total == 0 || length > 0);
    }
}
