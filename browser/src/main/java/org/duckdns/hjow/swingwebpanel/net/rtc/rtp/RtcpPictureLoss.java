package org.duckdns.hjow.swingwebpanel.net.rtc.rtp;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/** An RTCP payload-specific feedback indication that a picture was lost. / 화면 손실을 나타내는 RTCP 페이로드별 피드백. */
public final class RtcpPictureLoss {
    /** Standard RTCP payload-specific feedback type. / 표준 RTCP 페이로드별 피드백 유형. */
    private static final int PSFB = 206;
    /** Feedback message format for a PLI. / PLI의 피드백 메시지 형식. */
    private static final int PLI = 1;
    /** Byte size of a feedback message without FCI. / FCI 없는 피드백 메시지의 바이트 크기. */
    private static final int BYTES = 12;
    /** Unsigned RTCP sender source. / 부호 없는 RTCP 송신자 출처. */
    private final long sender;
    /** Unsigned SSRC of the damaged media stream. / 손상된 미디어 스트림의 부호 없는 SSRC. */
    private final long source;

    /** Creates the PLI for one RTP synchronization source. / RTP 동기 출처 하나에 대한 PLI를 만든다.
     * @param sender SSRC of the feedback sender / 피드백 송신자의 SSRC
     * @param source SSRC of the affected media / 손실을 겪은 미디어의 SSRC */
    public RtcpPictureLoss(long sender, long source) {
        if (sender < 0 || sender > 0xffffffffL || source < 0 || source > 0xffffffffL) {
            throw new IllegalArgumentException("Invalid RTCP source identifier");
        }
        this.sender = sender;
        this.source = source;
    }

    /** Returns the SSRC of the feedback receiver of media. / 피드백을 보낸 미디어 수신기의 SSRC를 반환한다.
     * @return sender of the PLI / PLI 송신자 */
    public long getSender() {
        return sender;
    }

    /** Returns the SSRC whose decoder has lost picture information. / 디코더의 화면 정보가 손실된 SSRC를 반환한다.
     * @return affected media SSRC / 영향을 받은 미디어 SSRC */
    public long getSource() {
        return source;
    }

    /** Serializes a PLI element for use in an allowed reduced-size or compound RTCP packet. / 허용된 축소 크기 또는 복합 RTCP 패킷에 사용할 PLI 항목을 직렬화한다.
     * @return encoded feedback element / 인코딩한 피드백 항목 */
    public byte[] encode() {
        return ByteBuffer.allocate(BYTES).put((byte) (0x80 | PLI)).put((byte) PSFB).putShort((short) 2)
                .putInt((int) sender).putInt((int) source).array();
    }

    /** Reads picture loss messages from a complete authenticated RTCP datagram. / 완전하고 인증한 RTCP 데이터그램에서 화면 손실 메시지를 읽는다.
     * @param datagram clear RTCP bytes after authentication / 인증 뒤의 평문 RTCP 바이트
     * @return PLI entries in their datagram order / 데이터그램 순서의 PLI 항목 */
    public static List<RtcpPictureLoss> parse(byte[] datagram) {
        if (datagram == null || datagram.length < RtcpPacket.CLEAR_BYTES) {
            throw new IllegalArgumentException("Missing RTCP data");
        }
        List<RtcpPictureLoss> indications = new ArrayList<RtcpPictureLoss>();
        ByteBuffer fields = ByteBuffer.wrap(datagram);
        int offset = 0;
        // 각 RTCP 항목의 길이만큼 이동하고 PLI에 해당하는 항목의 SSRC를 읽는다.
        while (offset < datagram.length) {
            int size = RtcpPacket.size(datagram, offset, datagram.length);
            int unpadded = RtcpPacket.unpaddedSize(datagram, offset, size);
            if ((datagram[offset] & 0x1f) == PLI && (datagram[offset + 1] & 0xff) == PSFB) {
                if (size != BYTES || unpadded != BYTES) {
                    throw new IllegalArgumentException("Invalid RTCP PLI length");
                }
                indications.add(new RtcpPictureLoss(fields.getInt(offset + 4) & 0xffffffffL,
                        fields.getInt(offset + 8) & 0xffffffffL));
            }
            offset += size;
        }
        return indications;
    }
}
