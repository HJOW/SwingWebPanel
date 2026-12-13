package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.io.IOException;

/** One RTP media stream attached to the selected ICE path. / 선택한 ICE 경로에 연결한 RTP 미디어 스트림 하나. */
interface RtcRtpTransport {
    /** Loads the authenticated DTLS protection state. / 인증한 DTLS 보호 상태를 가져온다.
     * @param endpoint selected DTLS endpoint / 선택한 DTLS 끝점
     * @return true if media protection is ready / 미디어 보호가 준비됐으면 true
     * @throws IOException if the protection contexts cannot be derived / 보호 문맥을 파생할 수 없을 때 */
    boolean activate(RtcDtlsTransport endpoint) throws IOException;

    /** Protects an outgoing RTP packet. / 송신 RTP 패킷을 보호한다.
     * @param rtp full unencrypted packet / 전체 평문 RTP 패킷
     * @return protected packet / 보호한 패킷
     * @throws IOException if media is not ready or protection fails / 미디어가 준비되지 않았거나 보호에 실패할 때 */
    byte[] protect(byte[] rtp) throws IOException;

    /** Handles incoming protected RTP or RTCP. / 수신 보호 RTP 또는 RTCP를 처리한다.
     * @param wire protected UDP payload / 보호 UDP 페이로드
     * @param now monotonic receive time / 단조 수신 시각
     * @return protected response if one is needed, otherwise null / 필요한 보호 응답 또는 null
     * @throws IOException if a response cannot be produced / 응답을 만들 수 없을 때 */
    byte[] receive(byte[] wire, long now) throws IOException;

    /** Releases the protection state and queued packets. / 보호 상태와 대기 패킷을 해제한다. */
    void close();
}
