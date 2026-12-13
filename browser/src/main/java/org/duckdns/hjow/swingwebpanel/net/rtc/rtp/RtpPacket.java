package org.duckdns.hjow.swingwebpanel.net.rtc.rtp;

import java.nio.ByteBuffer;
import java.util.Arrays;

/** An immutable RTP version 2 datagram header and payload. / 불변 RTP 버전 2 데이터그램 헤더와 페이로드. */
public final class RtpPacket {
    /** Size of the fixed portion of an RTP header. / RTP 헤더의 고정 부분 크기. */
    private static final int FIXED_HEADER = 12;
    /** The RTP header P bit. / RTP 헤더의 P 비트. */
    private static final int PADDING = 0x20;
    /** The RTP header X bit. / RTP 헤더의 X 비트. */
    private static final int EXTENSION = 0x10;

    /** Payload type from the seven-bit PT field. / 7비트 PT 필드의 페이로드 유형. */
    private final int payloadType;
    /** The payload-specific RTP marker. / 페이로드별 RTP 마커. */
    private final boolean marker;
    /** Unsigned 16-bit packet sequence number. / 부호 없는 16비트 패킷 순번. */
    private final int sequence;
    /** Unsigned 32-bit media timestamp. / 부호 없는 32비트 미디어 타임스탬프. */
    private final long timestamp;
    /** Unsigned 32-bit synchronization source ID. / 부호 없는 32비트 동기 출처 ID. */
    private final long ssrc;
    /** Unpadded RTP payload bytes. / 패딩을 제외한 RTP 페이로드 바이트. */
    private final byte[] payload;

    /** Captures the checked packet data. / 검사한 패킷 데이터를 확보한다.
     * @param payloadType RTP payload type / RTP 페이로드 유형
     * @param marker M-bit value / M 비트 값
     * @param sequence RTP sequence / RTP 순번
     * @param timestamp RTP media time / RTP 미디어 시각
     * @param ssrc synchronization source / 동기 출처
     * @param payload owned unpadded bytes / 소유한 패딩 없는 바이트 */
    private RtpPacket(int payloadType, boolean marker, int sequence, long timestamp, long ssrc, byte[] payload) {
        this.payloadType = payloadType;
        this.marker = marker;
        this.sequence = sequence;
        this.timestamp = timestamp;
        this.ssrc = ssrc;
        this.payload = payload;
    }

    /** Writes a basic RTP version 2 packet with no header extensions or padding. / 확장과 패딩 없는 기본 RTP 버전 2 패킷을 작성한다.
     * @param payloadType negotiated payload number / 협상한 페이로드 번호
     * @param marker payload marker bit / 페이로드 마커 비트
     * @param sequence unsigned 16-bit sequence / 부호 없는 16비트 순번
     * @param timestamp unsigned 32-bit media time / 부호 없는 32비트 미디어 시각
     * @param ssrc unsigned 32-bit synchronization source / 부호 없는 32비트 동기 출처
     * @param payload bytes to append / 뒤에 붙일 바이트
     * @return complete RTP packet / 완전한 RTP 패킷 */
    public static byte[] encode(int payloadType, boolean marker, int sequence, long timestamp, long ssrc, byte[] payload) {
        if (payloadType < 0 || payloadType > 127 || sequence < 0 || sequence > 65535
                || timestamp < 0 || timestamp > 0xffffffffL || ssrc < 0 || ssrc > 0xffffffffL
                || payload == null || payload.length > 65507 - FIXED_HEADER) {
            throw new IllegalArgumentException("Invalid RTP packet fields");
        }
        ByteBuffer packet = ByteBuffer.allocate(FIXED_HEADER + payload.length);
        packet.put((byte) 0x80).put((byte) (payloadType | (marker ? 0x80 : 0)));
        packet.putShort((short) sequence).putInt((int) timestamp).putInt((int) ssrc).put(payload);
        return packet.array();
    }

    /** Parses the RTP datagram and removes any media padding. / RTP 데이터그램을 해석하고 미디어 패딩을 제거한다.
     * @param data datagram receive buffer / 데이터그램 수신 버퍼
     * @param offset offset of the RTP packet / RTP 패킷 위치
     * @param length complete packet size / 완전한 패킷 크기
     * @return immutable RTP packet / 불변 RTP 패킷 */
    public static RtpPacket parse(byte[] data, int offset, int length) {
        int header = headerLength(data, offset, length);
        int end = offset + length;
        if ((data[offset] & PADDING) != 0) { // 마지막 바이트의 패딩 길이가 본문 구간에 있는지 확인한다.
            int padding = data[end - 1] & 0xff;
            if (padding == 0 || padding > length - header) {
                throw new IllegalArgumentException("Invalid RTP padding");
            }
            end -= padding;
        }
        ByteBuffer fixed = ByteBuffer.wrap(data, offset, FIXED_HEADER);
        fixed.get();
        int markerType = fixed.get() & 0xff;
        int sequence = fixed.getShort() & 0xffff;
        long timestamp = fixed.getInt() & 0xffffffffL;
        long ssrc = fixed.getInt() & 0xffffffffL;
        return new RtpPacket(markerType & 0x7f, (markerType & 0x80) != 0, sequence, timestamp, ssrc,
                Arrays.copyOfRange(data, offset + header, end));
    }

    /** Finds the payload start using only the RTP plaintext header. / RTP 평문 헤더만 사용해 페이로드 시작을 찾는다.
     * @param data receive buffer / 수신 버퍼
     * @param offset RTP packet offset / RTP 패킷 위치
     * @param length available packet length / 사용할 수 있는 패킷 길이
     * @return byte size of the fixed header, CSRC list and extension / 고정 헤더와 CSRC 목록 및 확장의 바이트 크기 */
    public static int headerLength(byte[] data, int offset, int length) {
        if (data == null || offset < 0 || length < FIXED_HEADER || offset > data.length - length) {
            throw new IllegalArgumentException("Truncated RTP header");
        }
        int flags = data[offset] & 0xff;
        if ((flags >>> 6) != 2) {
            throw new IllegalArgumentException("Expected RTP version 2");
        }
        int header = FIXED_HEADER + 4 * (flags & 0xf);
        if (header > length) {
            throw new IllegalArgumentException("Truncated RTP CSRC list");
        }
        if ((flags & EXTENSION) != 0) {
            if (length - header < 4) {
                throw new IllegalArgumentException("Truncated RTP extension header");
            }
            int words = ((data[offset + header + 2] & 0xff) << 8) | (data[offset + header + 3] & 0xff);
            header += 4 + 4 * words;
            if (header > length) {
                throw new IllegalArgumentException("Truncated RTP header extension");
            }
        }
        return header;
    }

    /** Returns the negotiated RTP payload number. / 협상한 RTP 페이로드 번호를 반환한다.
     * @return unsigned seven-bit payload type / 부호 없는 7비트 페이로드 유형 */
    public int getPayloadType() {
        return payloadType;
    }

    /** Returns the RTP end marker for this payload format. / 이 페이로드 형식의 RTP 끝 마커를 반환한다.
     * @return true if the packet sets the RTP marker / 패킷에 RTP 마커가 지정돼 있으면 true */
    public boolean hasMarker() {
        return marker;
    }

    /** Returns the unsigned RTP packet sequence. / 부호 없는 RTP 패킷 순번을 반환한다.
     * @return sequence 0 through 65535 / 0부터 65535까지의 순번 */
    public int getSequence() {
        return sequence;
    }

    /** Returns the timestamp in the stream's clock ticks. / 스트림 시계의 틱으로 타임스탬프를 반환한다.
     * @return unsigned 32-bit timestamp / 부호 없는 32비트 타임스탬프 */
    public long getTimestamp() {
        return timestamp;
    }

    /** Returns the synchronization source identifier. / 동기 출처 식별자를 반환한다.
     * @return unsigned 32-bit SSRC / 부호 없는 32비트 SSRC */
    public long getSsrc() {
        return ssrc;
    }

    /** Returns independent unpadded payload bytes. / 패딩 없는 독립 페이로드 바이트를 반환한다.
     * @return payload bytes / 페이로드 바이트 */
    public byte[] getPayload() {
        return payload.clone();
    }
}
