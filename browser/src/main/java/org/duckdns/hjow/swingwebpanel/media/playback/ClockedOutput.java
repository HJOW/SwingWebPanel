package org.duckdns.hjow.swingwebpanel.media.playback;

/**
 * A bounded output for the silent timeline of a video without an audio track.
 * <p>
 * 음성 트랙이 없는 영상의 무음 시간축을 위한 제한된 출력.
 */
final class ClockedOutput implements AudioOutput {

    /** Frames consumed per second. / 초당 소비할 프레임 수. */
    private final int rate;
    /** One interleaved frame in bytes. / 인터리브 프레임 하나의 바이트 수. */
    private final int frameBytes;
    /** Queued frames measured at the last clock update. / 마지막 시계 갱신 시점의 큐 프레임 수. */
    private double queued;
    /** Last playback clock update. / 마지막 재생 시계 갱신 시각. */
    private long updated;
    /** Whether the clock is running. / 시계가 움직이는지 여부. */
    private boolean running;

    /** Sets the sample format of the clock stream. / 시계 스트림의 표본 형식을 설정한다.
     * @param rate sample rate / 표본화율
     * @param channels channel count / 채널 수
     */
    ClockedOutput(int rate, int channels) {
        this.rate = rate;
        frameBytes = channels * 2;
    }

    /** Advances the clock to the current monotonic time. / 시계를 현재 단조 시각으로 옮긴다. */
    private void update() {
        long now = System.nanoTime();
        if (running) {
            queued = Math.max(0.0, queued - (now - updated) * (rate / 1000000000.0));
        }
        updated = now;
    }

    /** Accepts up to 40 milliseconds of silent frames. / 최대 40밀리초의 무음 프레임을 받는다. */
    public synchronized int write(byte[] data, int offset, int length) {
        update();
        int count = Math.min(length / frameBytes, rate / 25 - (int) Math.ceil(queued));
        queued += count;
        return count * frameBytes;
    }

    /** Returns the frames the clock still has to consume. / 시계가 소비할 프레임 수를 반환한다. */
    public synchronized long getQueuedFrames() {
        update();
        return (long) Math.ceil(queued);
    }

    /** Starts advancing the silent timeline. / 무음 시간축의 진행을 시작한다. */
    public synchronized void start() {
        update();
        running = true;
    }

    /** Stops the clock and preserves the queue. / 시계를 멈추고 큐를 보존한다. */
    public synchronized void stop() {
        update();
        running = false;
    }

    /** Drops pending frames during a seek. / 탐색할 때 대기 중인 프레임을 버린다. */
    public synchronized void flush() {
        update();
        queued = 0.0;
    }

    /** Clears the silent output. / 무음 출력을 비운다. */
    public synchronized void close() {
        stop();
        queued = 0.0;
    }
}
