package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.io.IOException;
import java.nio.ByteBuffer;

/** Demultiplexes distinct audio and video RTP sources on one BUNDLE path. / BUNDLE 경로 하나에서 서로 다른 오디오·비디오 RTP 출처를 분리한다. */
final class RtcBundledMedia implements RtcRtpTransport {
    /** Protected G.711 source. / 보호 G.711 출처. */
    private final RtcG711Transport audio;
    /** Protected VP8 source and the shared control receiver. / 보호 VP8 출처와 공용 제어 수신기. */
    private final RtcVp8Transport video;

    /** Uses two bound payload types within the negotiated ICE and DTLS path. / 협상한 ICE·DTLS 경로에서 따로 지정한 페이로드 유형 두 개를 사용한다.
     * @param audio active G.711 transport / 활성 G.711 전송
     * @param video active VP8 transport / 활성 VP8 전송 */
    RtcBundledMedia(RtcG711Transport audio, RtcVp8Transport video) {
        if (audio.getPayloadType() == video.getPayloadType()) {
            throw new IllegalArgumentException("Bundled RTP needs distinct payload types");
        }
        this.audio = audio;
        this.video = video;
    }

    /** Shares the authenticated endpoint while preserving per-source protection. / 출처별 보호 문맥을 유지하며 인증 끝점을 공유한다.
     * @param endpoint selected DTLS endpoint / 선택 DTLS 끝점
     * @return true when both streams can use protection / 두 스트림 모두 보호를 쓸 수 있으면 true
     * @throws IOException if protection cannot be prepared / 보호를 준비할 수 없으면 발생 */
    public boolean activate(RtcDtlsTransport endpoint) throws IOException {
        return audio.activate(endpoint) && video.activate(endpoint);
    }

    /** Protects locally generated RTP with its own source context. / 자체 출처 문맥으로 로컬에서 생성한 RTP를 보호한다.
     * @param rtp complete unprotected RTP packet / 보호 전 전체 RTP 패킷
     * @return protected RTP packet / 보호 RTP 패킷
     * @throws IOException when there is no associated source or protection fails / 대응 출처가 없거나 보호에 실패하면 */
    public byte[] protect(byte[] rtp) throws IOException {
        if (rtp == null || rtp.length < 12) {
            throw new IllegalArgumentException("A complete RTP header is required");
        }
        int payload = rtp[1] & 127;
        if (payload == audio.getPayloadType()) {
            return audio.protect(rtp);
        }
        if (payload == video.getPayloadType()) {
            return video.protect(rtp);
        }
        throw new IOException("Unnegotiated bundled RTP payload type");
    }

    /** Routes RTP by negotiated type and handles RTCP on the shared control context. / 협상 유형으로 RTP를 전달하고 공용 제어 문맥에서 RTCP를 처리한다.
     * @param wire protected UDP payload / 보호한 UDP 페이로드
     * @param now monotonic receive time / 단조 수신 시각
     * @return protected response if needed / 필요한 경우 보호 응답
     * @throws IOException if a response cannot be protected / 응답을 보호할 수 없을 때 */
    public byte[] receive(byte[] wire, long now) throws IOException {
        if (wire.length < 12) {
            return null;
        }
        int type = wire[1] & 255;
        if (type >= 192 && type <= 223) { // 모든 제어 SSRC를 한 곳에서 인증해 피드백을 처리한다.
            return video.receive(wire, now);
        }
        long source = ByteBuffer.wrap(wire).getInt(8) & 0xffffffffL;
        int payload = type & 127;
        if (payload == audio.getPayloadType() && source != video.getReceiveSource()) {
            return audio.receive(wire, now);
        }
        if (payload == video.getPayloadType() && source != audio.getReceiveSource()) {
            return video.receive(wire, now);
        }
        return null;
    }

    /** Releases the two independent sources. / 독립 출처 두 개를 해제한다. */
    public void close() {
        audio.close();
        video.close();
    }
}
