package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

/** Keeps RFC 9260 congestion and retransmission state for one path. / 한 경로의 RFC 9260 혼잡 및 재전송 상태를 유지한다. */
final class SctpCongestion {
    /** Initial and minimum retransmission timeout in milliseconds. / 밀리초 단위 초기 및 최소 재전송 타임아웃. */
    static final long INITIAL_RTO = 1000L;
    /** Maximum retransmission timeout in milliseconds. / 밀리초 단위 최대 재전송 타임아웃. */
    private static final long MAX_RTO = 60000L;
    /** Initial flight byte cap for an IPv4 path. / IPv4 경로의 초기 미확인 바이트 기준. */
    private static final int INITIAL_IPV4 = 4404;
    /** Initial flight byte cap for an IPv6 path. / IPv6 경로의 초기 미확인 바이트 기준. */
    private static final int INITIAL_IPV6 = 4344;

    /** Largest DATA chunk that fits the selected path. / 선택 경로에 맞는 최대 DATA 청크. */
    private int maximumChunk;
    /** Byte credit available to DATA packets. / DATA 패킷에 사용할 바이트 크레딧. */
    private long window;
    /** Upper bound for growing through slow start. / 느린 시작으로 증가할 때의 상한. */
    private long threshold = Long.MAX_VALUE;
    /** Newly acknowledged bytes accumulated in congestion avoidance. / 혼잡 회피에서 누적한 새 확인 바이트. */
    private long bytesAcknowledged;
    /** Smoothed round-trip time, initially unset. / 완만하게 보정한 왕복 시간. 초기에는 미설정. */
    private double roundTrip;
    /** Smoothed RTT variation in milliseconds. / 밀리초 단위로 보정한 RTT 편차. */
    private double variation;
    /** Current path retransmission timeout. / 현재 경로의 재전송 타임아웃. */
    private long rto = INITIAL_RTO;

    /** Initializes congestion for a DATA chunk size and network address family. / DATA 청크 크기와 네트워크 주소군으로 혼잡 상태를 초기화한다.
     * @param maximumChunk maximum encoded DATA chunk size / 인코딩한 최대 DATA 청크 크기
     * @param ipv6 whether the selected path is IPv6 / 선택 경로가 IPv6인지 여부 */
    SctpCongestion(int maximumChunk, boolean ipv6) {
        if (maximumChunk < 1) {
            throw new IllegalArgumentException("Missing SCTP path chunk size");
        }
        this.maximumChunk = maximumChunk;
        int initial = ipv6 ? INITIAL_IPV6 : INITIAL_IPV4;
        window = Math.min(4L * maximumChunk, Math.max(2L * maximumChunk, initial));
    }

    /** Returns the current limit on in-flight DATA chunk bytes. / 미확인 DATA 청크 바이트의 현재 한도를 반환한다.
     * @return congestion window in bytes / 바이트 단위 혼잡 윈도 */
    long window() {
        return window;
    }

    /** Returns the current retransmission wait. / 현재 재전송 대기 시간을 반환한다.
     * @return timeout in milliseconds / 밀리초 단위 타임아웃 */
    long rto() {
        return rto;
    }

    /** Adjusts the congestion accounting unit when the path budget changes. / 경로 한도가 바뀌면 혼잡 회계 단위를 조정한다.
     * @param chunk padded DATA chunk size / 패딩 포함 DATA 청크 크기 */
    void updateChunkSize(int chunk) {
        maximumChunk = chunk;
        window = Math.max(chunk, window);
    }

    /** Tracks newly acknowledged DATA and increases a fully used congestion window. / 새 DATA 확인을 추적하고 가득 사용한 혼잡 윈도를 키운다.
     * @param previousFlight flight size before processing the SACK / SACK 처리 전 미확인 크기
     * @param newlyAcknowledged bytes acknowledged for the first time / 처음으로 확인된 바이트
     * @param remainingFlight flight size after processing the SACK / SACK 처리 뒤 미확인 크기
     * @param inRecovery whether fast or timeout recovery is still active / 빠른 복구 또는 시간 초과 복구 진행 여부 */
    void acknowledge(long previousFlight, long newlyAcknowledged, long remainingFlight, boolean inRecovery) {
        if (newlyAcknowledged > 0 && !inRecovery) {
            if (window <= threshold) {
                if (previousFlight >= window) {
                    window += Math.min(newlyAcknowledged, maximumChunk);
                }
            } else {
                bytesAcknowledged += newlyAcknowledged;
                if (previousFlight < window) {
                    bytesAcknowledged = Math.min(bytesAcknowledged, window);
                } else if (bytesAcknowledged >= window) {
                    bytesAcknowledged -= window;
                    window += maximumChunk;
                }
            }
        }
        if (remainingFlight == 0) {
            bytesAcknowledged = 0;
        }
    }

    /** Applies the first fast loss notification of a recovery episode. / 복구 구간의 최초 빠른 유실 통지를 적용한다. */
    void fastLoss() {
        threshold = Math.max(window / 2, 4L * maximumChunk);
        window = Math.min(window, threshold);
        bytesAcknowledged = 0;
    }

    /** Enters slow start and backs off the retransmission timer. / 느린 시작에 들어가고 재전송 타이머를 늘린다. */
    void timeout() {
        threshold = Math.max(window / 2, 4L * maximumChunk);
        window = maximumChunk;
        bytesAcknowledged = 0;
        rto = Math.min(MAX_RTO, rto * 2);
    }

    /** Uses an unambiguous RTT sample selected by the sender. / 송신기가 선택한 모호하지 않은 RTT 표본을 적용한다.
     * @param sample RTT in milliseconds / 밀리초 단위 RTT */
    void sample(long sample) {
        if (sample <= 0) {
            return;
        }
        if (roundTrip == 0) {
            roundTrip = sample;
            variation = sample / 2.0;
        } else {
            variation = 0.75 * variation + 0.25 * Math.abs(roundTrip - sample);
            roundTrip = 0.875 * roundTrip + 0.125 * sample;
        }
        rto = Math.max(INITIAL_RTO, Math.min(MAX_RTO, (long) Math.ceil(roundTrip + 4.0 * Math.max(1, variation))));
    }
}
