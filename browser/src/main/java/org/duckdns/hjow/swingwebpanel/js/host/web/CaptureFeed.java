package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.sound.sampled.AudioFormat;
import org.duckdns.hjow.swingwebpanel.js.host.WebRequestSource;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider.Audio;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider.Display;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider.Input;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider.Video;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcAudioPacketizer;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcLiveVideo;

/** Reads one granted input on its own worker and publishes only the latest video picture. / 허용한 입력 하나를 전용 작업자에서 읽고 최신 영상 화면만 게시한다. */
final class CaptureFeed implements Runnable, WebRequestSource.Call, RtcAudioPacketizer.Consumer {
    /** Consumes the device's native PCM bytes on the capture worker. / 캡처 작업자에서 장치의 원래 PCM 바이트를 소비한다. */
    interface PcmConsumer {
        /** Receives a borrowed block valid for the duration of this call. / 이 호출 동안만 유효한 대여 블록을 받는다. */
        void pcm(byte[] data, int length);
    }

    /** Consumes a captured picture on the input worker. / 입력 작업자에서 캡처 화면을 소비한다. */
    interface VideoConsumer {
        /** Receives an immutable picture and its monotonic time. / 불변 화면과 해당 단조 시각을 받는다.
         * @param picture latest RGB frame / 최신 RGB 프레임
         * @param capturedAt monotonic capture nanoseconds / 나노초 단위 단조 캡처 시각 */
        void videoFrame(BufferedImage picture, long capturedAt);
    }
    /** Document that owns the input. / 입력을 소유하는 문서. */
    private final WebApis api;
    /** Capture device closed when its final track stops. / 마지막 트랙을 정지할 때 닫는 캡처 장치. */
    private final Input input;
    /** Observer that moves updates to the document thread. / 갱신을 문서 스레드에 넘기는 관찰자. */
    private final Runnable update;
    /** Cached device label. / 보관한 장치 이름. */
    final String label;
    /** Audio format or null for a video device. / 오디오 형식. 영상 장치면 null. */
    final AudioFormat audioFormat;
    /** Optional display metadata. / 선택적인 디스플레이 메타데이터. */
    final Display display;
    /** Set once by the thread that ends the capture. / 캡처를 종료하는 스레드가 한 번 설정한다. */
    private final AtomicBoolean closed = new AtomicBoolean();
    /** Most recent picture while video capture is live. / 활성 영상 캡처의 최신 화면. */
    private volatile RtcLiveVideo.Picture picture;
    /** Whether at least one sample or picture was captured. / 샘플이나 화면을 하나 이상 캡처했는지 여부. */
    private volatile boolean seen;
    /** Live audio consumers queried on the capture thread. / 캡처 스레드에서 조회하는 실시간 오디오 소비자. */
    private final CopyOnWriteArrayList<RtcAudioPacketizer.Consumer> audioConsumers =
            new CopyOnWriteArrayList<RtcAudioPacketizer.Consumer>();
    /** Recorder consumers that preserve the device rate and channels. / 장치 표본화율과 채널을 보존하는 녹음 소비자. */
    private final CopyOnWriteArrayList<PcmConsumer> pcmConsumers = new CopyOnWriteArrayList<PcmConsumer>();
    /** Consumers of future frames on a video input. / 비디오 입력의 이후 화면을 받는 소비자. */
    private final CopyOnWriteArrayList<VideoConsumer> videoConsumers = new CopyOnWriteArrayList<VideoConsumer>();

    /** Captures input metadata before starting the capture worker. / 캡처 작업자를 시작하기 전에 입력 메타데이터를 보관한다.
     * @param api owning document APIs / 소유 문서 API
     * @param input opened device / 열린 장치
     * @param update notification callback / 통지 콜백 */
    CaptureFeed(WebApis api, Input input, Runnable update) {
        this.api = api;
        this.input = input;
        this.update = update;
        String name = input.getLabel();
        label = name == null ? "" : name;
        display = input instanceof Display ? (Display) input : null;
        if (input instanceof Audio) {
            AudioFormat format = ((Audio) input).getFormat();
            if (format == null || format.getSampleRate() <= 0 || format.getChannels() < 1 || format.getFrameSize() < 1
                    || format.getFrameSize() > 256) {
                throw new IllegalArgumentException("Invalid PCM capture format");
            }
            audioFormat = format;
        } else {
            audioFormat = null;
        }
    }

    /** Registers cancellation with the page before reading the device. / 장치를 읽기 전에 페이지에 취소를 등록한다. */
    void start() {
        api.track(this);
        if (!closed.get()) {
            Thread worker = new Thread(this, "swingwebpanel-capture-read");
            worker.setDaemon(true);
            worker.start();
        }
    }

    /** Returns the latest retained image of a live video source. / 실시간 비디오 입력의 최신 보관 화면을 반환한다.
     * @return picture or null if unavailable / 화면, 사용할 수 없으면 null */
    RtcLiveVideo.Picture picture() {
        return closed.get() ? null : picture;
    }

    /** Returns whether a frame or sample was produced. / 화면이나 샘플을 생성했는지 반환한다.
     * @return true after the first capture / 처음 캡처한 뒤 true */
    boolean hasData() {
        return seen;
    }

    /** Returns whether the device ended or was closed. / 장치 입력이 끝났거나 닫혔는지 반환한다.
     * @return true on termination / 종료 시 true */
    boolean isClosed() {
        return closed.get();
    }

    /** Subscribes a peer to future packetized audio. / 이후 패킷화한 오디오를 피어에 연결한다.
     * @param consumer peer PCM consumer / 피어 PCM 소비자 */
    synchronized void subscribeAudio(RtcAudioPacketizer.Consumer consumer) {
        if (closed.get() || !RtcAudioPacketizer.supports(audioFormat)) {
            throw new IllegalStateException("The local audio capture is not available for RTP");
        }
        audioConsumers.addIfAbsent(consumer);
    }

    /** Removes one peer's subscription. / 피어 하나의 구독을 해제한다.
     * @param consumer peer PCM consumer / 피어 PCM 소비자 */
    void unsubscribeAudio(RtcAudioPacketizer.Consumer consumer) {
        audioConsumers.remove(consumer);
    }

    /** Subscribes an independent raw PCM reader without changing the RTP path. / RTP 경로를 유지하면서 독립 원본 PCM 판독기를 구독시킨다. */
    synchronized void subscribePcm(PcmConsumer consumer) {
        if (closed.get() || audioFormat == null) {
            throw new IllegalStateException("Audio capture is closed");
        }
        pcmConsumers.addIfAbsent(consumer);
    }

    /** Removes an independent raw audio reader. / 독립 원본 오디오 판독기 하나를 제거한다. */
    void unsubscribePcm(PcmConsumer consumer) {
        pcmConsumers.remove(consumer);
    }

    /** Subscribes a peer to uncompressed capture frames. / 압축되지 않은 캡처 화면을 피어에 연결한다.
     * @param consumer peer video consumer / 피어의 화면 소비자 */
    synchronized void subscribeVideo(VideoConsumer consumer) {
        if (closed.get() || !(input instanceof Video)) {
            throw new IllegalStateException("The local video source is not available for RTP");
        }
        videoConsumers.addIfAbsent(consumer);
    }

    /** Removes one video subscriber while keeping the input live. / 입력을 유지하며 비디오 구독자 하나를 제거한다.
     * @param consumer peer video consumer / 피어 화면 소비자 */
    void unsubscribeVideo(VideoConsumer consumer) {
        videoConsumers.remove(consumer);
    }

    /** Runs the chosen blocking read loop and always releases the device. / 선택한 블로킹 읽기 반복을 실행하고 항상 장치를 해제한다. */
    public void run() {
        try {
            if (input instanceof Audio) {
                readAudio((Audio) input);
            } else {
                readVideo((Video) input);
            }
        } catch (IOException stopped) {
            // 장치 입력이 끝나면 문서 상태를 ended로 바꾼다.
        } catch (RuntimeException stopped) {
            // 공급자 오류도 장치를 정리하고 종료한다.
        } finally {
            cancel();
        }
    }

    /** Reads whole PCM frames until the microphone stops. / 마이크가 멈출 때까지 완전한 PCM 프레임을 읽는다.
     * @param device opened audio input / 열린 오디오 입력
     * @throws IOException if capturing fails / 캡처에 실패했을 때 */
    private void readAudio(Audio device) throws IOException {
        int frames = Math.max(1, Math.min(4096, (int) (audioFormat.getSampleRate() / 50)));
        byte[] block = new byte[frames * audioFormat.getFrameSize()];
        RtcAudioPacketizer packetizer = null;
        // 소스 종료 또는 비정상 길이를 받기까지 일정 크기의 PCM 버퍼를 재사용한다.
        while (!closed.get()) {
            int count = device.read(block);
            if (count <= 0 || count > block.length || count % audioFormat.getFrameSize() != 0) {
                return;
            }
            if (!seen) {
                seen = true;
                update.run();
            }
            for (PcmConsumer consumer : pcmConsumers) { // RTP 재표본화에 앞서 캡처한 원본 PCM을 전달한다.
                consumer.pcm(block, count);
            }
            if (audioConsumers.isEmpty()) {
                packetizer = null;
            } else {
                if (packetizer == null) {
                    packetizer = new RtcAudioPacketizer(audioFormat, this);
                }
                packetizer.push(block, count);
            }
        }
    }

    /** Delivers a read-only packet block to the subscribers. / 읽기 전용 패킷 블록을 구독자에 전달한다.
     * @param samples new PCM payload / 새 PCM 페이로드 */
    public void audioPacket(short[] samples) {
        for (RtcAudioPacketizer.Consumer consumer : audioConsumers) { // 캡처 스레드가 구독 스냅샷에 전달한다.
            consumer.audioPacket(samples);
        }
    }

    /** Reads current capture frames and overwrites the prior snapshot. / 현재 캡처 화면을 읽고 이전 스냅샷을 교체한다.
     * @param device opened video input / 열린 비디오 입력
     * @throws IOException if capturing fails / 캡처에 실패했을 때 */
    private void readVideo(Video device) throws IOException {
        long start = System.nanoTime();
        // 화면 하나만 유지해 느린 문서나 화면 갱신이 캡처 버퍼를 늘리지 않게 한다.
        while (!closed.get()) {
            BufferedImage next = device.readFrame();
            if (next == null || closed.get()) {
                return;
            }
            long capturedAt = System.nanoTime();
            picture = new RtcLiveVideo.Picture(next, (capturedAt - start) / 1000000000.0);
            seen = true;
            update.run();
            for (VideoConsumer consumer : videoConsumers) { // 프레임 대기열 없이 현재 구독 스냅샷에 넘긴다.
                consumer.videoFrame(next, capturedAt);
            }
        }
    }

    /** Releases this source once and invalidates its views. / 출처를 한 번만 해제하고 뷰를 무효화한다. */
    public void cancel() {
        if (closed.compareAndSet(false, true)) {
            synchronized (this) {
                audioConsumers.clear();
                pcmConsumers.clear();
                videoConsumers.clear();
            }
            picture = null;
            try {
                input.close();
            } catch (RuntimeException ignored) {
                // 공급자의 닫기 오류와 무관하게 종료 상태와 통지를 처리한다.
            } finally {
                api.untrack(this);
                update.run();
            }
        }
    }
}
