package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.sound.sampled.AudioFormat;
import org.duckdns.hjow.swingwebpanel.js.host.WebRequestSource;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider.Audio;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider.Input;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider.Video;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcLiveVideo;

/** Reads one granted input on its own worker and publishes only the latest video picture. / 허용한 입력 하나를 전용 작업자에서 읽고 최신 영상 화면만 게시한다. */
final class CaptureFeed implements Runnable, WebRequestSource.Call {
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
    /** Set once by the thread that ends the capture. / 캡처를 종료하는 스레드가 한 번 설정한다. */
    private final AtomicBoolean closed = new AtomicBoolean();
    /** Most recent picture while video capture is live. / 활성 영상 캡처의 최신 화면. */
    private volatile RtcLiveVideo.Picture picture;
    /** Whether at least one sample or picture was captured. / 샘플이나 화면을 하나 이상 캡처했는지 여부. */
    private volatile boolean seen;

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
        }
    }

    /** Reads current camera frames and overwrites the prior snapshot. / 현재 카메라 화면을 읽고 이전 스냅샷을 교체한다.
     * @param device opened video input / 열린 비디오 입력
     * @throws IOException if capturing fails / 캡처에 실패했을 때 */
    private void readVideo(Video device) throws IOException {
        long start = System.nanoTime();
        // 화면 하나만 유지해 느린 문서나 화면 갱신이 카메라 버퍼를 늘리지 않게 한다.
        while (!closed.get()) {
            BufferedImage next = device.readFrame();
            if (next == null || closed.get()) {
                return;
            }
            picture = new RtcLiveVideo.Picture(next, (System.nanoTime() - start) / 1000000000.0);
            seen = true;
            update.run();
        }
    }

    /** Releases this source once and invalidates its views. / 출처를 한 번만 해제하고 뷰를 무효화한다. */
    public void cancel() {
        if (closed.compareAndSet(false, true)) {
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
