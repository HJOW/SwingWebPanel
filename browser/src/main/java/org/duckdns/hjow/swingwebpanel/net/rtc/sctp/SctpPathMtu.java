package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpPacket.Chunk;

/** Probes the SCTP packet budget over an authenticated DTLS path. / 인증된 DTLS 경로에서 SCTP 패킷 크기 한도를 탐색한다. */
final class SctpPathMtu {
    /** SCTP HEARTBEAT chunk type. / SCTP HEARTBEAT 청크 유형. */
    static final int HEARTBEAT = 4;
    /** SCTP HEARTBEAT ACK chunk type. / SCTP HEARTBEAT ACK 청크 유형. */
    static final int HEARTBEAT_ACK = 5;
    /** Padding chunk type from RFC 4820. / RFC 4820의 패딩 청크 유형. */
    private static final int PAD = 0x84;
    /** Heartbeat Information parameter type. / Heartbeat Information 매개변수 유형. */
    private static final int HEARTBEAT_INFO = 1;
    /** Conservative initial SCTP packet size before DTLS overhead. / DTLS 오버헤드 전 보수적 초기 SCTP 패킷 크기. */
    static final int BASE = 1128;
    /** Small fallback SCTP packet size. / 작은 대체 SCTP 패킷 크기. */
    static final int MINIMUM = 1024;
    /** Upper budget allowing room for UDP, IPv6, DTLS and TURN headers. / UDP·IPv6·DTLS·TURN 헤더 공간을 남긴 상한. */
    static final int MAXIMUM = 1360;
    /** Probe time budget in milliseconds. / 밀리초 단위 탐색 시간 한도. */
    private static final long PROBE_TIMEOUT = 1000;
    /** Time before checking again for a usable larger size. / 더 큰 사용 가능 크기를 다시 탐색하기 전 시간. */
    private static final long RAISE_DELAY = 600000;
    /** Number of transmissions before rejecting a candidate size. / 후보 크기 거부 전 송신 횟수. */
    private static final int ATTEMPTS = 2;
    /** Heartbeat payload size including its parameter header. / 매개변수 헤더 포함 Heartbeat 페이로드 크기. */
    private static final int INFO_SIZE = 16;
    /** Unpadded size of a probe with its common header and two chunk headers. / 공통 헤더와 청크 헤더 두 개를 포함한 패딩 전 탐색 크기. */
    private static final int PROBE_HEADERS = 12 + 4 + INFO_SIZE + 4;

    /** Random source for authenticated but uniquely matched probes. / 인증 후 개별 일치를 확인할 탐색의 난수원. */
    private final SecureRandom random;
    /** Current SCTP packet budget. / 현재 SCTP 패킷 한도. */
    private int packetSize = BASE;
    /** Largest size confirmed during the current search cycle. / 현재 탐색 주기에서 확인한 최대 크기. */
    private int lower;
    /** Largest size still possible in the search cycle. / 현재 탐색 주기에서 남은 최대 크기. */
    private int upper = MAXIMUM;
    /** Size waiting for a probe, or zero after convergence. / 탐색 대기 크기. 수렴 뒤에는 0. */
    private int target = BASE;
    /** Attempts already made at the target size. / 목표 크기에 대한 기존 시도 수. */
    private int attempts;
    /** Outstanding heartbeat information, or null between probes. / 미확인 Heartbeat 정보. 탐색 사이에는 null. */
    private byte[] outstanding;
    /** Last probe send time. / 마지막 탐색 송신 시각. */
    private long sentAt;
    /** Search completion time for scheduling the next larger-size hunt. / 다음 상향 탐색을 예약할 완료 시각. */
    private long completedAt;
    /** Consecutive DATA timeout reports since the last fresh acknowledgement. / 마지막 새 확인 뒤 연속 DATA 시간 초과 보고 수. */
    private int losses;

    /** Creates a bounded path probe with a nonce source. / nonce 난수원으로 한도가 있는 경로 탐색을 만든다.
     * @param random secure nonce source / 안전한 nonce 공급원 */
    SctpPathMtu(SecureRandom random) {
        this.random = random;
    }

    /** Returns the current SCTP datagram size excluding external encapsulation. / 외부 캡슐화를 제외한 현재 SCTP 데이터그램 크기를 반환한다.
     * @return packet budget in bytes / 바이트 단위 패킷 한도 */
    int packetSize() {
        return packetSize;
    }

    /** Prepares one exact-size probe when its timer allows. / 타이머가 허용하면 정확한 크기의 탐색 패킷 하나를 준비한다.
     * @param now monotonic time in milliseconds / 밀리초 단위 단조 시각
     * @return one HEARTBEAT and PAD, or no chunks while waiting / HEARTBEAT와 PAD 하나씩. 대기 중이면 빈 목록 */
    List<Chunk> poll(long now) {
        if (outstanding != null) {
            if (now - sentAt < PROBE_TIMEOUT) {
                return Collections.emptyList();
            }
            outstanding = null;
            if (attempts >= ATTEMPTS) {
                upper = target - 4;
                if (lower == 0 && target > MINIMUM) {
                    target = MINIMUM;
                    attempts = 0;
                } else {
                    nextTarget(now);
                }
            }
        }
        if (target == 0) {
            if (now - completedAt < RAISE_DELAY) {
                return Collections.emptyList();
            }
            lower = packetSize;
            upper = MAXIMUM;
            nextTarget(now);
            if (target == 0) {
                return Collections.emptyList();
            }
        }
        ByteBuffer info = ByteBuffer.allocate(INFO_SIZE);
        info.putShort((short) HEARTBEAT_INFO).putShort((short) INFO_SIZE).putLong(random.nextLong()).putInt(target);
        outstanding = info.array();
        sentAt = now;
        attempts++;
        return Arrays.asList(Chunk.of(HEARTBEAT, 0, outstanding), Chunk.of(PAD, 0, new byte[target - PROBE_HEADERS]));
    }

    /** Accepts an exact echo of the current probe. / 현재 탐색의 정확한 응답을 수락한다.
     * @param chunk authenticated heartbeat acknowledgement / 인증한 Heartbeat 확인
     * @param now monotonic acknowledgement time / 단조 확인 시각 */
    void acknowledge(Chunk chunk, long now) {
        if (chunk.getType() != HEARTBEAT_ACK || outstanding == null || now - sentAt >= PROBE_TIMEOUT
                || !Arrays.equals(outstanding, chunk.getValue())) {
            return;
        }
        outstanding = null;
        packetSize = target;
        lower = target;
        losses = 0;
        nextTarget(now);
    }

    /** Restarts at the base budget after repeated DATA timeouts. / DATA가 연속으로 시간 초과하면 기본 크기에서 탐색을 재개한다.
     * @param now monotonic timeout time / 단조 시간 초과 시각 */
    void dataTimeout(long now) {
        if (++losses >= ATTEMPTS && packetSize > MINIMUM) {
            int previousSize = packetSize;
            target = packetSize > BASE ? BASE : MINIMUM;
            packetSize = target;
            lower = 0;
            upper = previousSize - 4;
            attempts = 0;
            outstanding = null;
            completedAt = now;
            losses = 0;
        }
    }

    /** Clears the black-hole loss streak on a fresh DATA acknowledgement. / 새 DATA 확인에서 경로 유실 연속 횟수를 초기화한다. */
    void dataAcknowledged() {
        losses = 0;
    }

    /** Echoes a well-formed Heartbeat Information parameter. / 형식이 올바른 Heartbeat Information 매개변수를 그대로 돌려보낸다.
     * @param request incoming HEARTBEAT / 수신 HEARTBEAT
     * @return matching acknowledgement or null for an invalid parameter / 대응 확인. 매개변수가 유효하지 않으면 null */
    static Chunk reply(Chunk request) {
        byte[] value = request.getValue();
        if (request.getType() != HEARTBEAT || value.length < 4 || value.length > MINIMUM - 16) {
            return null;
        }
        ByteBuffer header = ByteBuffer.wrap(value);
        return (header.getShort() & 0xffff) == HEARTBEAT_INFO && (header.getShort() & 0xffff) == value.length
                ? Chunk.of(HEARTBEAT_ACK, 0, value) : null;
    }

    /** Chooses a larger aligned size within the remaining search interval. / 남은 탐색 구간 안에서 더 큰 정렬 크기를 고른다.
     * @param now monotonic search time / 단조 탐색 시각 */
    private void nextTarget(long now) {
        attempts = 0;
        if (lower == 0 || upper <= lower) {
            target = 0;
            completedAt = now;
        } else {
            target = (lower + (upper - lower + 4) / 2) & ~3;
            if (target <= lower) {
                target = lower + 4;
            }
        }
    }
}
