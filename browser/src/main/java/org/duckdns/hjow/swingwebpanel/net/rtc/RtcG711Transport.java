package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcDtlsTransport.SrtpKeys;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.G711Payload;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.RtpPacket;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.SrtpRtcp;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.SrtpRtp;

/** Protects one G.711 stream and buffers recent authenticated audio blocks. / G.711 스트림 하나를 보호하고 최근 인증 오디오 블록을 보관한다. */
final class RtcG711Transport implements RtcRtpTransport {
    /** Bounds one RTP audio packet to 120 ms. / RTP 오디오 패킷 하나를 120 ms로 제한한다. */
    private static final int MAX_SAMPLES = G711Payload.CLOCK_RATE * 120 / 1000;
    /** Maximum number of audio blocks waiting on the consumer. / 소비자를 기다리는 오디오 블록의 최대 수. */
    private static final int MAX_QUEUED = 16;

    /** Local negotiated RTP source. / 로컬 협상 RTP 출처. */
    private final long localSource;
    /** Remote RTP source or minus one to learn it. / 원격 RTP 출처. 수신으로 확인하려면 -1. */
    private final long remoteSource;
    /** Negotiated payload number. / 협상 페이로드 번호. */
    private final int payloadType;
    /** Negotiated mono G.711 law. / 협상 모노 G.711 법칙. */
    private final G711Payload encoding;
    /** Whether local media may be sent. / 로컬 미디어 송신 가능 여부. */
    private final boolean send;
    /** Whether remote media may be received. / 원격 미디어 수신 가능 여부. */
    private final boolean receive;
    /** Pending decoded audio, in wrap-aware sample order. / 랩을 고려한 표본 순서로 보관하는 복호 오디오. */
    private final List<RtcAudioBlock> pending = new ArrayList<RtcAudioBlock>(MAX_QUEUED);
    /** Local directional protection context. / 로컬 방향 보호 문맥. */
    private SrtpRtp outgoing;
    /** Remote directional protection context. / 원격 방향 보호 문맥. */
    private SrtpRtp incoming;
    /** Remote control authentication and replay state. / 원격 제어 인증과 재생 상태. */
    private SrtpRtcp incomingControl;
    /** Current unsigned outgoing sequence. / 현재 부호 없는 송신 순번. */
    private int sequence;
    /** Current outgoing sample-clock position. / 현재 송신 표본 시계 위치. */
    private long timestamp;
    /** The most recent timestamp delivered to the consumer. / 소비자에게 마지막으로 전달한 타임스탬프. */
    private long delivered = -1;
    /** Whether the first outgoing packet still needs the talkspurt marker. / 첫 송신 패킷에 발화 마커가 필요한지 여부. */
    private boolean first = true;
    /** Whether the association has been released. / 연관이 해제됐는지 여부. */
    private boolean closed;

    /** Initializes a negotiated G.711 stream. / 협상한 G.711 스트림을 초기화한다.
     * @param localSource local SSRC / 로컬 SSRC
     * @param remoteSource remote SSRC or minus one / 원격 SSRC 또는 -1
     * @param payloadType negotiated payload number / 협상 페이로드 번호
     * @param encoding negotiated encoding / 협상 부호화
     * @param send outgoing permission / 송신 권한
     * @param receive incoming permission / 수신 권한
     * @param sequence initial 16-bit counter / 처음 16비트 카운터
     * @param timestamp initial 32-bit timestamp / 처음 32비트 타임스탬프 */
    RtcG711Transport(long localSource, long remoteSource, int payloadType, G711Payload encoding, boolean send, boolean receive,
            int sequence, long timestamp) {
        this.localSource = localSource;
        this.remoteSource = remoteSource;
        this.payloadType = payloadType;
        this.encoding = encoding;
        this.send = send;
        this.receive = receive;
        this.sequence = sequence;
        this.timestamp = timestamp;
    }

    /** Loads the negotiated audio protection contexts once. / 협상한 오디오 보호 문맥을 한 번 불러온다.
     * @param dtls authenticated DTLS path / 인증한 DTLS 경로
     * @return true once media keys are ready / 미디어 키가 준비되면 true
     * @throws IOException if deriving media keys fails / 미디어 키 파생에 실패했을 때 */
    public synchronized boolean activate(RtcDtlsTransport dtls) throws IOException {
        if (closed || outgoing != null) {
            return !closed;
        }
        SrtpKeys keys = dtls.mediaKeys();
        if (keys == null) {
            return false;
        }
        try {
            outgoing = new SrtpRtp(localSource, keys.sendKey, keys.sendSalt, true);
            incoming = new SrtpRtp(remoteSource, keys.receiveKey, keys.receiveSalt, false);
            incomingControl = new SrtpRtcp(-1, keys.receiveKey, keys.receiveSalt, false);
            return true;
        } catch (IOException failed) {
            close();
            throw failed;
        } finally {
            keys.clear();
        }
    }

    /** Builds a packet and advances its sample clock by the payload length. / 패킷을 만들고 표본 시계를 페이로드 길이만큼 전진한다.
     * @param pcm input mono G.711-rate PCM / G.711 레이트의 입력 모노 PCM
     * @return unencrypted RTP packet / 암호화 전 RTP 패킷 */
    synchronized byte[] packet(short[] pcm) {
        if (pcm == null || pcm.length == 0 || pcm.length > MAX_SAMPLES) {
            throw new IllegalArgumentException("Invalid PCM packet length");
        }
        byte[] wire = RtpPacket.encode(payloadType, first, sequence, timestamp, localSource, encoding.encode(pcm, 0, pcm.length));
        sequence = (sequence + 1) & 65535;
        timestamp = (timestamp + pcm.length) & 0xffffffffL;
        first = false;
        return wire;
    }

    /** Protects G.711 media for a negotiated direction. / 협상한 방향의 G.711 미디어를 보호한다.
     * @param rtp complete unprotected RTP / 보호 전 완전한 RTP
     * @return secured datagram / 보호한 데이터그램
     * @throws IOException when the route is unavailable or protection fails / 경로를 사용할 수 없거나 보호에 실패하면 */
    public synchronized byte[] protect(byte[] rtp) throws IOException {
        if (closed || !send || outgoing == null) {
            throw new IOException("No authenticated audio sending route");
        }
        return outgoing.protect(rtp);
    }

    /** Authenticates incoming control or data before decoding audio. / 오디오를 복호하기 전에 수신 제어 또는 데이터를 인증한다.
     * @param wire received datagram / 수신 데이터그램
     * @param now monotonic time supplied by the route / 경로가 제공한 단조 시각
     * @return null because no immediate response is needed / 즉시 응답이 필요 없어 null */
    public synchronized byte[] receive(byte[] wire, long now) {
        if (closed || incoming == null || wire.length < 2) {
            return null;
        }
        int kind = wire[1] & 255;
        try {
            if (kind >= 192 && kind <= 223) {
                incomingControl.unprotect(wire);
            } else if (receive && (kind & 127) == payloadType) {
                RtpPacket packet = incoming.unprotect(wire);
                byte[] payload = packet.getPayload();
                if (payload.length > 0 && payload.length <= MAX_SAMPLES) {
                    buffer(packet.getTimestamp(), payload);
                }
            }
        } catch (IOException invalid) {
            // 위조 패킷이나 재생 패킷은 오디오 큐와 경로를 변경하지 않는다.
        } catch (IllegalArgumentException invalid) {
            // 올바르지 않은 RTP 또는 RTCP도 버린다.
        }
        return null;
    }

    /** Queues one block in timestamp order, discarding old samples. / 블록 하나를 타임스탬프 순서로 보관하고 오래된 표본을 버린다.
     * @param time unsigned RTP timestamp / 부호 없는 RTP 타임스탬프
     * @param payload authenticated G.711 bytes / 인증 G.711 바이트 */
    private void buffer(long time, byte[] payload) {
        if (delivered >= 0 && (int) (time - delivered) <= 0) {
            return;
        }
        int index = 0;
        // 32비트 타임스탬프가 랩하는 경우에도 가까운 패킷의 상대 순서를 유지한다.
        while (index < pending.size()) {
            int comparison = (int) (time - pending.get(index).getTimestamp());
            if (comparison == 0) {
                return;
            }
            if (comparison < 0) {
                break;
            }
            index++;
        }
        pending.add(index, new RtcAudioBlock(time, encoding.decode(payload)));
        if (pending.size() > MAX_QUEUED) {
            pending.remove(0);
        }
    }

    /** Drains PCM blocks that have arrived since the last read. / 마지막 읽기 이후 도착한 PCM 블록을 꺼낸다.
     * @return bounded timestamp-ordered snapshot / 타임스탬프 순서를 따르는 한정 스냅샷 */
    synchronized RtcAudioBlock[] drain() {
        RtcAudioBlock[] result = pending.toArray(new RtcAudioBlock[pending.size()]);
        if (result.length != 0) {
            delivered = result[result.length - 1].getTimestamp();
            pending.clear();
        }
        return result;
    }

    /** Returns whether this open route negotiated incoming audio. / 열린 경로가 오디오 수신을 협상했는지 반환한다.
     * @return true for a live receiving direction / 실시간 수신 방향이면 true */
    synchronized boolean canReceive() {
        return !closed && receive;
    }

    /** Returns whether this open route negotiated outgoing audio. / 열린 경로가 오디오 송신을 협상했는지 반환한다.
     * @return true for a live sending direction / 실시간 송신 방향이면 true */
    synchronized boolean canSend() {
        return !closed && send;
    }

    /** Identifies the selected audio payload type. / 선택 오디오 페이로드 유형을 식별한다.
     * @return negotiated payload number / 협상한 페이로드 번호 */
    int getPayloadType() {
        return payloadType;
    }

    /** Gives the announced or authenticated origin of the audio stream. / 오디오 스트림의 알리거나 인증한 출처를 반환한다.
     * @return remote SSRC or minus one / 원격 SSRC 또는 -1 */
    synchronized long getReceiveSource() {
        return incoming == null ? remoteSource : incoming.getSource();
    }

    /** Releases all audio protection states and pending blocks. / 모든 오디오 보호 상태와 대기 블록을 해제한다. */
    public synchronized void close() {
        closed = true;
        pending.clear();
        if (outgoing != null) {
            outgoing.close();
            outgoing = null;
        }
        if (incoming != null) {
            incoming.close();
            incoming = null;
        }
        if (incomingControl != null) {
            incomingControl.close();
            incomingControl = null;
        }
    }
}
