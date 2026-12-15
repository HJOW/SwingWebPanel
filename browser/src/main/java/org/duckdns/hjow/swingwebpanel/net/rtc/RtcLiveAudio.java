package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.playback.AudioOutput;
import org.duckdns.hjow.swingwebpanel.media.playback.AudioOutputFactory;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.G711Payload;

/** Dispatches received PCM to live media element outputs on one worker. / 작업자 하나에서 수신 PCM을 실시간 미디어 요소 출력에 전달한다. */
public final class RtcLiveAudio implements Runnable {
    /** Transport that owns the authenticated PCM. / 인증 PCM을 소유한 전송. */
    private final RtcHostTransport transport;
    /** Notification for the document's track state. / 문서 트랙 상태를 갱신하는 통지. */
    private final Runnable changed;
    /** Concurrent output requests, one per interested element. / 관심 요소마다 하나씩 등록하는 동시 출력 요청. */
    private final CopyOnWriteArrayList<Playback> listeners = new CopyOnWriteArrayList<Playback>();
    /** Active PCM observers independent of playback devices. / 재생 장치와 독립된 PCM 관찰자. */
    private final CopyOnWriteArrayList<RtcAudioPacketizer.Consumer> recording = new CopyOnWriteArrayList<RtcAudioPacketizer.Consumer>();
    /** Shared termination flag. / 공유 종료 플래그. */
    private final AtomicBoolean closed = new AtomicBoolean();
    /** Whether the remote peer has sent an audio block. / 원격 피어가 오디오 블록을 보냈는지 여부. */
    private volatile boolean ready;

    /** Starts a worker for the receiving route. / 수신 경로에 대한 작업자를 시작한다.
     * @param transport negotiated network receiver / 협상한 네트워크 수신기
     * @param changed optional document notification / 선택 문서 통지 */
    RtcLiveAudio(RtcHostTransport transport, Runnable changed) {
        this.transport = transport;
        this.changed = changed;
        Thread worker = new Thread(this, "swingwebpanel-rtc-audio");
        worker.setDaemon(true);
        worker.start();
    }

    /** Reports whether the live source has produced audio. / 실시간 출처에 오디오가 도착했는지 반환한다.
     * @return true after the first verified block / 첫 검증 블록이 도착한 뒤 true */
    public boolean isReady() {
        return ready;
    }

    /** Reports that the source has ended. / 출처가 끝났는지 반환한다.
     * @return true after closure / 닫힌 뒤 true */
    public boolean isEnded() {
        return closed.get();
    }

    /** Creates an initially paused playback request. / 처음에 일시정지된 재생 요청을 만든다.
     * @param factory component output factory / 컴포넌트 출력 팩터리
     * @param failure output-open failure callback / 출력 개방 실패 콜백
     * @return playback connection, or null if the source has ended / 재생 연결, 출처가 끝났으면 null */
    public synchronized Playback listen(AudioOutputFactory factory, Runnable failure) {
        if (closed.get()) {
            return null;
        }
        Playback playback = new Playback(factory, failure);
        listeners.add(playback);
        return playback;
    }

    /** Adds a recording observer to the authenticated audio route. / 인증 오디오 경로에 녹음 관찰자를 추가한다. */
    public synchronized void subscribeRecording(RtcAudioPacketizer.Consumer consumer) {
        if (!closed.get()) {
            recording.addIfAbsent(consumer);
        }
    }

    /** Removes a recording observer without changing audio playback. / 오디오 재생을 유지하며 녹음 관찰자를 제거한다. */
    public void unsubscribeRecording(RtcAudioPacketizer.Consumer consumer) {
        recording.remove(consumer);
    }

    /** Stops future output and wakes listeners through the normal end notification. / 이후 출력과 재생을 멈추고 종료 통지로 수신기를 깨운다. */
    public void close() {
        if (closed.compareAndSet(false, true)) {
            synchronized (this) {
                recording.clear();
            }
            for (Playback playback : listeners) { // 종료 이후에는 현재 출력에도 새 데이터를 쓰지 않는다.
                playback.close();
            }
            if (changed != null) {
                changed.run();
            }
        }
    }

    /** Reads bounded audio bursts and drives active audio outputs. / 한정된 오디오 묶음을 읽고 활성 오디오 출력을 구동한다. */
    public void run() {
        try {
            long reportedAt = 0;
            // UDP 수신기는 네트워크 잠금을 잡은 채 장치에 쓰지 않는다.
            while (!closed.get() && transport.canReceiveAudio()) {
                RtcAudioBlock[] blocks = transport.drainAudio();
                long now = System.nanoTime();
                if (blocks.length != 0 && (!ready || now - reportedAt >= 250000000L)) {
                    ready = true;
                    reportedAt = now;
                    if (changed != null) {
                        changed.run();
                    }
                }
                for (RtcAudioPacketizer.Consumer consumer : recording) { // 장치의 일시정지·음량과 별개로 수신 표본을 녹음기에 넘긴다.
                    for (RtcAudioBlock block : blocks) { // 인증을 마친 블록의 독립 복사본을 전달한다.
                        consumer.audioPacket(block.getSamples());
                    }
                }
                for (Playback playback : listeners) { // 요소 출력과 그 상태를 오디오 작업자에서만 처리한다.
                    if (playback.released.get()) {
                        playback.releaseOutput();
                        listeners.remove(playback);
                    } else {
                        playback.render(blocks);
                    }
                }
                Thread.sleep(10);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } finally {
            close();
            synchronized (this) {
                for (Playback playback : listeners) { // 종료 시 남은 출력 연결을 모두 해제한다.
                    playback.releaseOutput();
                }
                listeners.clear();
            }
        }
    }

    /** One independently pausable output of the received stream. / 수신 스트림에서 독립적으로 일시정지할 수 있는 출력 하나. */
    public static final class Playback {
        /** Audio driver used exclusively by the worker. / 작업자만 사용하는 오디오 드라이버. */
        private final AudioOutputFactory factory;
        /** Optional notification of device errors. / 선택 장치 오류 통지. */
        private final Runnable failure;
        /** Whether the element has removed this output. / 요소가 출력을 제거했는지 여부. */
        private final AtomicBoolean released = new AtomicBoolean();
        /** Whether the element intends to play the stream. / 요소의 재생 의사. */
        private volatile boolean playing;
        /** Output gain set by the document. / 문서에서 지정한 출력 이득. */
        private volatile double gain = 1;
        /** The open driver, owned by the receive worker. / 수신 작업자가 소유한 열린 드라이버. */
        private AudioOutput output;
        /** Whether this request reported an output opening failure. / 이 요청이 출력 개방 실패를 보고했는지 여부. */
        private boolean failed;

        /** Stores the output policy before any device opening. / 장치를 열기 전에 출력 정책을 보관한다.
         * @param factory component factory / 컴포넌트 팩터리
         * @param failure optional failure callback / 선택 실패 콜백 */
        Playback(AudioOutputFactory factory, Runnable failure) {
            this.factory = factory;
            this.failure = failure;
        }

        /** Updates the audio element playback state. / 오디오 요소의 재생 상태를 갱신한다.
         * @param playing whether the element is playing / 요소가 재생 중인지 여부
         * @param gain combined mute and volume gain / 음소거와 음량을 결합한 이득 */
        public void configure(boolean playing, double gain) {
            this.gain = gain;
            this.playing = playing;
        }

        /** Schedules release on the receive worker. / 수신 작업자에 해제를 예약한다. */
        public void close() {
            released.set(true);
        }

        /** Writes received audio with volume applied and no unbounded output queue. / 음량을 적용한 수신 오디오를 한정된 출력 큐에 쓴다.
         * @param blocks decoded input from this worker turn / 이 작업 차례에 복호한 입력 */
        private void render(RtcAudioBlock[] blocks) {
            if (!playing || gain == 0) {
                releaseOutput();
                return;
            }
            if (failed || blocks.length == 0) {
                return;
            }
            try {
                if (output == null) {
                    if (factory == null) {
                        failed();
                        return;
                    }
                    output = factory.open(G711Payload.CLOCK_RATE, 1);
                    output.start();
                }
                for (RtcAudioBlock block : blocks) { // 최근 도착한 블록만 즉시 장치에 기록한다.
                    if (released.get() || !playing || gain == 0) {
                        break;
                    }
                    short[] samples = block.getSamples();
                    double volume = gain;
                    byte[] bytes = new byte[samples.length * 2];
                    for (int i = 0; i < samples.length; i++) { // 장치와 같은 리틀 엔디언 PCM 순서로 기록한다.
                        int sample = (int) Math.round(samples[i] * volume);
                        bytes[2 * i] = (byte) sample;
                        bytes[2 * i + 1] = (byte) (sample >> 8);
                    }
                    output.write(bytes, 0, bytes.length);
                }
            } catch (MediaException unavailable) {
                failed();
            } catch (RuntimeException unavailable) {
                failed();
            }
        }

        /** Reports one playback failure and releases the device, leaving the peer intact. / 피어를 유지한 채 장치를 해제하고 재생 실패를 한 번 보고한다. */
        private void failed() {
            failed = true;
            releaseOutput();
            if (failure != null) {
                failure.run();
            }
        }

        /** Closes the active output on the receive worker. / 수신 작업자에서 활성 출력을 닫는다. */
        private void releaseOutput() {
            if (output != null) {
                AudioOutput current = output;
                output = null;
                try {
                    current.close();
                } catch (RuntimeException ignored) {
                    // 장치 닫기 실패로 다른 오디오 요소의 수신을 막지 않는다.
                }
            }
        }
    }
}
