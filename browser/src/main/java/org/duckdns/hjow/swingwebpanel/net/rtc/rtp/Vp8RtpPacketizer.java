package org.duckdns.hjow.swingwebpanel.net.rtc.rtp;

/** Splits complete VP8 pictures into consecutive RTP packets (RFC 7741 §4). / 완전한 VP8 화면을 연속한 RTP 패킷으로 나눈다(RFC 7741 §4). */
public final class Vp8RtpPacketizer {
    /** Fixed RTP and VP8 headers leave headroom for SRTP, UDP, IPv6 and TURN. / 고정 RTP·VP8 헤더를 포함해 SRTP·UDP·IPv6·TURN 여유를 남기는 페이로드 한도. */
    private static final int FRAGMENT_BYTES = 1100;
    /** A live capture cannot queue more than the corresponding receiver's frame limit. / 실시간 캡처는 대응 수신 프레임의 한도를 넘겨 대기열에 넣을 수 없다. */
    private static final int MAX_FRAME_BYTES = 4 * 1024 * 1024;
    /** Nanoseconds per second for monotonic capture times. / 단조 캡처 시각의 초당 나노초 수. */
    private static final long SECOND = 1000000000L;
    /** VP8 RTP clock frequency. / VP8 RTP 시계 주파수. */
    private static final long CLOCK = 90000L;
    /** Negotiated dynamic payload type. / 협상한 동적 페이로드 유형. */
    private final int payloadType;
    /** Synchronization source for the local stream. / 로컬 스트림의 동기 출처. */
    private final long ssrc;
    /** Random unsigned initial RTP timestamp. / 부호 없는 임의 초기 RTP 타임스탬프. */
    private final long timestamp;
    /** Sequence number of the next RTP packet. / 다음 RTP 패킷의 순번. */
    private int sequence;
    /** Fifteen-bit PictureID of the next frame. / 다음 프레임의 15비트 PictureID. */
    private int pictureId;
    /** Whether a first capture time has been accepted. / 첫 캡처 시각을 받았는지 여부. */
    private boolean started;
    /** Monotonic time of the first frame. / 첫 프레임의 단조 시각. */
    private long baseNanos;
    /** Most recently sent offset in RTP clock units. / 최근 전송한 RTP 시계 단위 오프셋. */
    private long lastTick = -1;

    /** Creates the state of one negotiated outgoing source. / 협상한 송신 출처 하나의 상태를 만든다.
     * @param payloadType dynamic VP8 type / 동적 VP8 유형
     * @param ssrc unsigned synchronization source / 부호 없는 동기 출처
     * @param sequence initial unsigned 16-bit sequence number / 처음 16비트 부호 없는 순번
     * @param timestamp initial unsigned 32-bit RTP time / 처음 32비트 부호 없는 RTP 시각
     * @param pictureId initial unsigned 15-bit PictureID / 처음 15비트 부호 없는 PictureID */
    public Vp8RtpPacketizer(int payloadType, long ssrc, int sequence, long timestamp, int pictureId) {
        if (payloadType < 96 || payloadType > 127 || ssrc < 0 || ssrc > 0xffffffffL
                || sequence < 0 || sequence > 65535 || timestamp < 0 || timestamp > 0xffffffffL
                || pictureId < 0 || pictureId > 32767) {
            throw new IllegalArgumentException("Invalid VP8 RTP sender parameters");
        }
        this.payloadType = payloadType;
        this.ssrc = ssrc;
        this.sequence = sequence;
        this.timestamp = timestamp;
        this.pictureId = pictureId;
    }

    /** Creates MTU-sized RTP packets for one picture before SRTP protection. / SRTP 보호 전 화면 하나를 MTU 크기의 RTP 패킷들로 만든다.
     * @param frame encoded VP8 frame tag and partitions / 부호화한 VP8 프레임 태그와 파티션들
     * @param capturedAt monotonic capture time in nanoseconds / 나노초 단위 단조 캡처 시각
     * @return complete RTP packets in send order / 송신 순서의 완전한 RTP 패킷들 */
    public synchronized byte[][] packetize(byte[] frame, long capturedAt) {
        if (frame == null || frame.length < 3 || frame.length > MAX_FRAME_BYTES) {
            throw new IllegalArgumentException("Invalid size of a VP8 picture");
        }
        if (!started) {
            baseNanos = capturedAt;
            started = true;
        }
        long elapsed = capturedAt - baseNanos;
        long tick = elapsed / SECOND * CLOCK + elapsed % SECOND * CLOCK / SECOND;
        lastTick = Math.max(lastTick + 1, tick); // 같은 시각을 가진 두 화면도 서로 다른 타임스탬프를 사용한다.
        long wireTime = (timestamp + lastTick) & 0xffffffffL;
        byte[][] packets = new byte[(frame.length + FRAGMENT_BYTES - 1) / FRAGMENT_BYTES][];
        int offset = 0;
        for (int i = 0; i < packets.length; i++) { // RFC 7741 §4.4에 따라 파티션을 가로질러 PID 0으로 나눈다.
            int length = Math.min(FRAGMENT_BYTES, frame.length - offset);
            byte[] payload = new byte[length + 4];
            payload[0] = (byte) (offset == 0 ? 0x90 : 0x80); // X와 화면 시작 S.
            payload[1] = (byte) 0x80; // I 확장.
            payload[2] = (byte) (0x80 | (pictureId >>> 8));
            payload[3] = (byte) pictureId;
            System.arraycopy(frame, offset, payload, 4, length);
            offset += length;
            packets[i] = RtpPacket.encode(payloadType, offset == frame.length, sequence, wireTime, ssrc, payload);
            sequence = (sequence + 1) & 0xffff;
        }
        pictureId = (pictureId + 1) & 0x7fff;
        return packets;
    }
}
