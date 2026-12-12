package org.duckdns.hjow.swingwebpanel.net.rtc.rtp;

/** Tracks the most recent 64 authenticated media or control indexes. / 최근 인증한 미디어 또는 제어 인덱스 64개를 추적한다. */
final class SrtpReplayWindow {
    /** The highest sequence index, or negative before traffic. / 가장 높은 순번 인덱스 또는 트래픽 전 음수. */
    private long highest = -1;
    /** Bitmap indexed by distance from the newest packet. / 최신 패킷과의 거리로 위치를 찾는 비트맵. */
    private long bits;

    /** Creates an empty replay window. / 빈 재생 창을 만든다. */
    SrtpReplayWindow() {
    }

    /** Reports the current authenticated maximum. / 현재 인증을 마친 최댓값을 반환한다.
     * @return highest index or negative for an empty window / 가장 높은 인덱스 또는 창이 비었을 때 음수 */
    long highest() {
        return highest;
    }

    /** Checks whether the index is too old or already present. / 인덱스가 너무 오래되었거나 이미 기록되었는지 확인한다.
     * @param index candidate packet index / 후보 패킷 인덱스
     * @return true if the index has not been seen and fits / 본 적 없고 범위에 드는 인덱스이면 true */
    boolean accepts(long index) {
        long distance = highest - index;
        return distance < 0 || (distance < 64 && (bits & (1L << distance)) == 0);
    }

    /** Records an index after authentication. / 인증을 끝낸 인덱스를 기록한다.
     * @param index authenticated index / 인증한 인덱스 */
    void record(long index) {
        if (index > highest) { // 새 최댓값에 맞춰 비트 위치를 옮기고 창 밖 기록을 버린다.
            long advance = index - highest;
            bits = advance >= 64 ? 1 : (bits << advance) | 1;
            highest = index;
        } else {
            bits |= 1L << (highest - index);
        }
    }
}
