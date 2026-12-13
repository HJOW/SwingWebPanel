package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.io.IOException;
import java.util.LinkedList;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcDtlsTransport.SrtpKeys;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.RtcpPictureLoss;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.RtpPacket;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.SrtpRtcp;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.SrtpRtp;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.Vp8RtpAssembler;

/** Carries one negotiated VP8 stream and its feedback over an authenticated UDP route. / 인증한 UDP 경로에서 협상한 VP8 스트림 하나와 피드백을 전송한다. */
final class RtcVp8Transport implements RtcRtpTransport {
    /** Maximum number of complete encoded frames waiting on the decoder. / 복호기를 기다리는 완성 압축 프레임의 최대 수. */
    private static final int MAX_QUEUED = 4;
    /** Minimum spacing of PLI messages while waiting for a key frame. / 키 프레임을 대기할 때 PLI 메시지 사이의 최소 시간. */
    private static final long FEEDBACK_INTERVAL = TimeUnit.SECONDS.toNanos(1);
    /** Local RTP and RTCP source identifier. / 로컬 RTP·RTCP 출처 식별자. */
    private final long localSource;
    /** Negotiated remote RTP and RTCP source identifier. / 협상한 원격 RTP·RTCP 출처 식별자. */
    private final long remoteSource;
    /** Negotiated VP8 payload type. / 협상한 VP8 페이로드 유형. */
    private final int payloadType;
    /** Whether the peers negotiated reduced-size feedback. / 피어들이 축소 크기 피드백을 협상했는지 여부. */
    private final boolean reducedSize;
    /** Whether the negotiated payload supports picture loss feedback. / 협상 페이로드가 화면 손실 피드백을 지원하는지 여부. */
    private final boolean pictureLoss;
    /** Whether control may arrive from multiple authenticated senders. / 제어 데이터가 여러 인증 송신자로부터 도착할 수 있는지 여부. */
    private final boolean bundled;
    /** Whether the local peer may send video. / 로컬 피어가 비디오를 송신할 수 있는지 여부. */
    private final boolean send;
    /** Whether the local peer may receive video. / 로컬 피어가 비디오를 수신할 수 있는지 여부. */
    private final boolean receive;
    /** Local RTCP name for compound feedback. / 복합 피드백에 사용하는 로컬 RTCP 이름. */
    private final String canonicalName;
    /** Receiver for authenticated and sequenced compressed fragments. / 인증한 순번별 압축 조각을 수신하는 조립기. */
    private Vp8RtpAssembler assembler;
    /** Completed pictures that can be consumed sequentially. / 순서대로 소비할 수 있는 완성 화면. */
    private final LinkedList<Vp8RtpAssembler.Frame> frames = new LinkedList<Vp8RtpAssembler.Frame>();
    /** Local SRTP context after the DTLS handshake. / DTLS 핸드셰이크 뒤의 로컬 SRTP 문맥. */
    private SrtpRtp outgoingMedia;
    /** Remote SRTP context after the DTLS handshake. / DTLS 핸드셰이크 뒤의 원격 SRTP 문맥. */
    private SrtpRtp incomingMedia;
    /** Local SRTCP context after the DTLS handshake. / DTLS 핸드셰이크 뒤의 로컬 SRTCP 문맥. */
    private SrtpRtcp outgoingControl;
    /** Remote SRTCP context after the DTLS handshake. / DTLS 핸드셰이크 뒤의 원격 SRTCP 문맥. */
    private SrtpRtcp incomingControl;
    /** Whether decoded references need a new key picture. / 참조 복호 상태에 새 키 화면이 필요한지 여부. */
    private boolean needsKey = true;
    /** Whether feedback timing has started for the current loss episode. / 이번 손실 구간의 피드백 시계를 시작했는지 여부. */
    private boolean sentFeedback;
    /** Time of the most recent PLI for this loss episode. / 이번 손실 구간의 가장 최근 PLI 시각. */
    private long feedbackAt;
    /** Whether the remote peer has requested a new local key picture. / 원격 피어가 새 로컬 키 화면을 요청했는지 여부. */
    private boolean requested;
    /** Whether the transport and associated state have been released. / 전송 및 관련 상태가 해제됐는지 여부. */
    private boolean closed;

    /** Captures the selected payload format and the source identifiers. / 선택한 페이로드 형식과 출처 식별자를 확보한다.
     * @param localSource local RTP and RTCP SSRC / 로컬 RTP·RTCP SSRC
     * @param remoteSource remote RTP SSRC or minus one for a source learned after authentication / 원격 RTP SSRC. 인증 뒤 알아내려면 -1
     * @param payloadType negotiated dynamic VP8 type / 협상한 동적 VP8 유형
     * @param reducedSize whether RTCP can send feedback by itself / RTCP 피드백을 단독 전송할 수 있는지 여부
     * @param pictureLoss whether PLI was negotiated / PLI 협상 여부
     * @param send whether local video can be sent / 로컬 비디오 송신 허용 여부
     * @param receive whether remote video can be received / 원격 비디오 수신 허용 여부
     * @param canonicalName random session-specific local RTCP name / 세션별 임의 로컬 RTCP 이름
     * @param bundled whether control can arrive from other bundled media / 같은 번들의 다른 미디어에서도 제어가 도착할 수 있는지 여부 */
    RtcVp8Transport(long localSource, long remoteSource, int payloadType, boolean reducedSize, boolean pictureLoss,
            boolean send, boolean receive, String canonicalName, boolean bundled) {
        if (localSource < 0 || localSource > 0xffffffffL || remoteSource < -1 || remoteSource > 0xffffffffL
                || payloadType < 96 || payloadType > 127) {
            throw new IllegalArgumentException("Invalid VP8 RTP media parameters");
        }
        this.localSource = localSource;
        this.remoteSource = remoteSource;
        this.payloadType = payloadType;
        this.reducedSize = reducedSize;
        this.pictureLoss = pictureLoss;
        this.bundled = bundled;
        this.send = send;
        this.receive = receive;
        this.canonicalName = canonicalName;
    }

    /** Initializes the four directional protection contexts after DTLS authentication. / DTLS 인증 뒤 방향별 보호 문맥 네 개를 초기화한다.
     * @param dtls selected DTLS endpoint / 선택한 DTLS 끝점
     * @return true when media can be received and sent / 미디어를 수신하거나 보낼 수 있으면 true
     * @throws IOException if key derivation from the authenticated context fails / 인증 문맥의 키 파생에 실패할 때 */
    public synchronized boolean activate(RtcDtlsTransport dtls) throws IOException {
        if (closed || outgoingMedia != null) {
            return !closed;
        }
        SrtpKeys keys = dtls.mediaKeys();
        if (keys == null) {
            return false;
        }
        try {
            outgoingMedia = new SrtpRtp(localSource, keys.sendKey, keys.sendSalt, true);
            incomingMedia = new SrtpRtp(remoteSource, keys.receiveKey, keys.receiveSalt, false);
            outgoingControl = new SrtpRtcp(localSource, keys.sendKey, keys.sendSalt, true);
            incomingControl = new SrtpRtcp(-1, keys.receiveKey, keys.receiveSalt, false, bundled);
            return true;
        } catch (IOException e) {
            close();
            throw e;
        } finally {
            keys.clear();
        }
    }

    /** Protects an encoded outgoing VP8 packet. / 인코딩한 송신 VP8 패킷을 보호한다.
     * @param rtp complete RTP packet / 완전한 RTP 패킷
     * @return protected media UDP payload / 보호한 미디어 UDP 페이로드
     * @throws IOException when protection fails or media is unavailable / 보호에 실패하거나 미디어를 사용할 수 없을 때 */
    public synchronized byte[] protect(byte[] rtp) throws IOException {
        if (closed || !send || outgoingMedia == null) {
            throw new IOException("No authenticated VP8 media association");
        }
        if (rtp == null || rtp.length < 2 || (rtp[1] & 0x7f) != payloadType) {
            throw new IllegalArgumentException("Unexpected VP8 RTP payload type");
        }
        return outgoingMedia.protect(rtp);
    }

    /** Separates authenticated media from control and optionally produces a PLI datagram. / 인증한 미디어와 제어를 분리하고 필요한 경우 PLI 데이터그램을 만든다.
     * @param wire potential SRTP or SRTCP payload / SRTP 또는 SRTCP를 담을 수 있는 페이로드
     * @param now monotonic time for feedback pacing / 피드백 간격에 사용하는 단조 시각
     * @return protected feedback or null / 보호 피드백 또는 null
     * @throws IOException if sending authenticated loss feedback cannot be prepared / 인증한 손실 피드백을 준비할 수 없을 때 */
    public synchronized byte[] receive(byte[] wire, long now) throws IOException {
        if (closed || incomingMedia == null || wire.length < 2) {
            return null;
        }
        int type = wire[1] & 0xff;
        Vp8RtpAssembler.Frame frame;
        long source;
        try {
            // 다중화 RTCP 유형은 RFC 5761의 두 번째 바이트 범위로 분리한다.
            if (type >= 192 && type <= 223) {
                for (RtcpPictureLoss pli : RtcpPictureLoss.parse(incomingControl.unprotect(wire))) {
                    // 이 송신자가 제공하는 영상에 대한 인증 피드백만 기억한다.
                    requested |= send && pictureLoss && pli.getSource() == localSource;
                }
                return null;
            }
            if (!receive || (type & 0x7f) != payloadType) {
                return null;
            }
            RtpPacket packet = incomingMedia.unprotect(wire);
            source = packet.getSsrc();
            if (assembler == null) { // SSRC가 SDP에 없으면 첫 인증 패킷의 출처로 조립기를 연다.
                assembler = new Vp8RtpAssembler(payloadType, source);
            }
            frame = assembler.offer(packet);
        } catch (IOException e) {
            return null; // 인증 실패와 재생 데이터는 경로 수명에 영향을 주지 않는다.
        } catch (IllegalArgumentException e) {
            return null; // 손상된 미디어·제어 데이터그램으로 다음 프레임 수신을 중단하지 않는다.
        }
        if (frame == null) {
            return null;
        }
        if (frames.size() >= MAX_QUEUED) { // 소비자가 뒤처지면 오래된 참조 체인을 지우고 키 프레임에서 다시 시작한다.
            frames.clear();
            needsKey = true;
        }
        if (frame.isKeyFrame()) {
            needsKey = false;
            sentFeedback = false;
        } else if (frame.isDiscontinuous()) {
            needsKey = true;
        }
        if (!needsKey) {
            frames.add(frame);
            notifyAll();
            return null;
        }
        if (!pictureLoss || (sentFeedback && now - feedbackAt < FEEDBACK_INTERVAL)) {
            return null;
        }
        RtcpPictureLoss pli = new RtcpPictureLoss(localSource, source);
        byte[] feedback = outgoingControl.protect(reducedSize ? pli.encode() : pli.encodeCompound(canonicalName));
        feedbackAt = now;
        sentFeedback = true;
        return feedback;
    }

    /** Delivers buffered encoded pictures to the video module owner. / 보관한 압축 화면을 비디오 모듈 소유자에 전달한다.
     * @return completed pictures in media order / 미디어 순서의 완성 화면 */
    synchronized Vp8RtpAssembler.Frame[] drainFrames() {
        Vp8RtpAssembler.Frame[] result = frames.toArray(new Vp8RtpAssembler.Frame[frames.size()]);
        frames.clear();
        return result;
    }

    /** Waits until at least one complete frame or the end of the stream. / 완성 화면이 하나 이상 도착하거나 스트림이 끝날 때까지 기다린다.
     * @return pending frames or null on shutdown / 대기 화면. 종료 시 null
     * @throws InterruptedException if the decoder worker is being cancelled / 복호 작업을 취소할 때 */
    synchronized Vp8RtpAssembler.Frame[] awaitFrames() throws InterruptedException {
        while (!closed && frames.isEmpty()) { // 압축 화면이 없으면 UDP 수신이나 종료의 통지를 기다린다.
            wait();
        }
        return closed ? null : drainFrames();
    }

    /** Reports whether this route negotiated incoming video. / 이 경로가 비디오 수신을 협상했는지 알려 준다.
     * @return true if a decoder can be attached while the route is open / 경로가 열려 있고 복호기를 연결할 수 있으면 true */
    synchronized boolean canReceive() {
        return receive && !closed;
    }

    /** Reports whether this route negotiated outgoing video. / 이 경로가 비디오 송신을 협상했는지 알려 준다.
     * @return true while the sending route is open / 송신 경로가 열려 있으면 true */
    synchronized boolean canSend() {
        return send && !closed;
    }

    /** Returns the media payload type chosen in SDP. / SDP에서 선택한 미디어 페이로드 유형을 반환한다.
     * @return negotiated dynamic payload type / 협상한 동적 페이로드 유형 */
    int getPayloadType() {
        return payloadType;
    }

    /** Gives the announced or authenticated origin of the video stream. / 영상 스트림의 알리거나 인증한 출처를 반환한다.
     * @return remote SSRC or minus one / 원격 SSRC 또는 -1 */
    synchronized long getReceiveSource() {
        return incomingMedia == null ? remoteSource : incomingMedia.getSource();
    }

    /** Consumes a verified request for a new local key picture. / 검증한 새 로컬 키 화면 요청을 소비한다.
     * @return true once for a pending request / 대기 요청마다 한 번 true */
    synchronized boolean consumePictureLoss() {
        boolean result = requested;
        requested = false;
        return result;
    }

    /** Clears keys and buffers when the nominated media association ends. / 지명 미디어 연결이 끝날 때 키와 버퍼를 지운다. */
    public synchronized void close() {
        closed = true;
        requested = false;
        frames.clear();
        notifyAll();
        assembler = null;
        if (outgoingMedia != null) {
            outgoingMedia.close();
        }
        if (incomingMedia != null) {
            incomingMedia.close();
        }
        if (outgoingControl != null) {
            outgoingControl.close();
        }
        if (incomingControl != null) {
            incomingControl.close();
        }
    }
}
