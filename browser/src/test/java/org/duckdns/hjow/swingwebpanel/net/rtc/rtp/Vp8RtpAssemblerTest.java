package org.duckdns.hjow.swingwebpanel.net.rtc.rtp;

import java.nio.ByteBuffer;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies VP8 RTP reassembly, loss and unsigned counter rollover. / VP8 RTP 재조립, 유실 및 부호 없는 카운터 넘김을 검증한다. */
public final class Vp8RtpAssemblerTest {
    /** Negotiated VP8 RTP type. / 협상 VP8 RTP 유형. */
    private static final int PT = 96;
    /** Selected test SSRC. / 선택한 시험 SSRC. */
    private static final int SSRC = 173;

    /** Creates the suite. / 시험 모음을 만든다. */
    public Vp8RtpAssemblerTest() {
    }

    /** Reassembles last-first packets across the 16-bit sequence boundary. / 16비트 순번 경계에서 마지막 패킷부터 재조립한다. */
    public void testReorderingAndWrap() {
        Vp8RtpAssembler receiver = new Vp8RtpAssembler(PT, SSRC);
        long time = 0xfffffff0L;
        Check.equal(null, receiver.offer(packet(0, time, true, false, 5, 6)), "end marker alone cannot complete");
        Check.equal(null, receiver.offer(packet(65535, time, false, false, 3, 4)), "middle packet stays pending");
        Check.equal(null, receiver.offer(packet(65535, time, false, false, 3, 4)), "duplicate packet adds no bytes");
        Vp8RtpAssembler.Frame first = receiver.offer(packet(65534, time, false, true, 0, 2));
        Check.isTrue(Arrays.equals(new byte[] { 0, 2, 3, 4, 5, 6 }, first.getData()), "VP8 fragments in rollover order");
        Check.isTrue(first.isKeyFrame(), "first frame tag is a key");
        Check.isTrue(first.isDiscontinuous(), "first frame initializes references");
        Check.equal(null, receiver.offer(packet(65534, time, true, true, 9)), "old media timestamp ignored");
        Vp8RtpAssembler.Frame second = receiver.offer(packet(1, 8, true, true, 1, 9, 7));
        Check.isFalse(second.isDiscontinuous(), "timestamp wrap retains packet continuity");
        Check.isFalse(second.isKeyFrame(), "inter frame tag preserved");
        Check.equal(Long.valueOf(8L), Long.valueOf(second.getTimestamp()), "unsigned clock wraps");
    }

    /** Reports a gap instead of decoding a partial picture after dropped RTP data. / RTP 유실 후 미완성 화면을 복호하는 대신 순번 공백을 알린다. */
    public void testLossAndWrongSource() {
        Vp8RtpAssembler receiver = new Vp8RtpAssembler(PT, SSRC);
        receiver.offer(packet(1, 1, true, true, 0, 0, 0));
        Check.equal(null, receiver.offer(packet(2, 4, false, true, 0)), "first fragment without frame end");
        Check.equal(null, receiver.offer(packet(4, 4, true, false, 3)), "missing middle fragment");
        Check.equal(null, receiver.offer(wire(PT + 1, SSRC, 5, 6, true, true, new byte[] { 0, 0, 0 })), "wrong payload type ignored");
        Check.equal(null, receiver.offer(wire(PT, SSRC + 1, 5, 6, true, true, new byte[] { 0, 0, 0 })), "wrong source ignored");
        Vp8RtpAssembler.Frame next = receiver.offer(packet(5, 7, true, true, 0, 4, 6));
        Check.isTrue(next.isDiscontinuous(), "delivery marks a missing-reference boundary");
        Check.equal(null, receiver.offer(packet(3, 4, false, false, 2)), "late previous timestamp is dropped");
    }

    /** Bounds incomplete payload storage and recovers at the following timestamp. / 미완성 데이터 저장 한도를 적용하고 다음 타임스탬프에서 복구한다. */
    public void testFrameSizeLimitAndRecovery() {
        Vp8RtpAssembler receiver = new Vp8RtpAssembler(PT, SSRC, 3);
        Check.equal(null, receiver.offer(packet(1, 1, false, true, 0, 1)), "within partial frame limit");
        Check.equal(null, receiver.offer(packet(2, 1, true, false, 0, 1)), "over-limit frame is dropped");
        Check.isTrue(Arrays.equals(new byte[] { 0, 1, 2 }, receiver.offer(packet(3, 2, true, true, 0, 1, 2)).getData()),
                "next start recovers after over-limit frame");
    }

    /** Creates a small encoded frame fragment for the selected source. / 선택 출처용 작은 인코딩 프레임 조각을 만든다.
     * @param sequence RTP sequence / RTP 순번
     * @param timestamp media timestamp / 미디어 타임스탬프
     * @param marker frame end flag / 프레임 끝 플래그
     * @param start partition zero starts in this packet / 이 패킷에서 파티션 0이 시작하는지 여부
     * @param data VP8 bytes expressed as integers / 정수로 표현한 VP8 바이트
     * @return parsed test RTP packet / 파싱한 시험 RTP 패킷 */
    private static RtpPacket packet(int sequence, long timestamp, boolean marker, boolean start, int... data) {
        byte[] bytes = new byte[data.length];
        for (int i = 0; i < data.length; i++) { // 시험 정수를 압축 조각 바이트로 변환한다.
            bytes[i] = (byte) data[i];
        }
        return wire(PT, SSRC, sequence, timestamp, marker, start, bytes);
    }

    /** Writes a simple RTP packet with one VP8 descriptor byte. / VP8 서술자 바이트 하나로 단순 RTP 패킷을 쓴다.
     * @param payloadType RTP payload format / RTP 페이로드 형식
     * @param source synchronization source / 동기 출처
     * @param sequence RTP sequence / RTP 순번
     * @param timestamp media timestamp / 미디어 타임스탬프
     * @param marker frame end flag / 프레임 끝 플래그
     * @param start partition start / 파티션 시작
     * @param bytes frame fragment / 프레임 조각
     * @return parsed RTP packet / 파싱한 RTP 패킷 */
    private static RtpPacket wire(int payloadType, int source, int sequence, long timestamp, boolean marker, boolean start, byte[] bytes) {
        byte[] packet = ByteBuffer.allocate(13 + bytes.length).put((byte) 0x80).put((byte) (payloadType | (marker ? 0x80 : 0)))
                .putShort((short) sequence).putInt((int) timestamp).putInt(source).put((byte) (start ? 0x10 : 0)).put(bytes).array();
        return RtpPacket.parse(packet, 0, packet.length);
    }
}
