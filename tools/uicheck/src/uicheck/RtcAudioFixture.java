package uicheck;

import java.io.File;
import java.util.Collection;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.sound.sampled.AudioFormat;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider;
import org.duckdns.hjow.swingwebpanel.media.playback.AudioOutput;
import org.duckdns.hjow.swingwebpanel.media.playback.AudioOutputFactory;
import org.duckdns.hjow.swingwebpanel.storage.StorageEntry;

/** Verifies two-way browser audio on a local signaling server using only synthetic devices. / 로컬 시그널링 서버에서 합성 장치만으로 브라우저 오디오 왕복을 확인한다. */
public final class RtcAudioFixture {
    /** G.711 sample rate. / G.711 표본율. */
    private static final int RATE = 8000;
    /** Whether the Java output detected Chromium's tone. / Java 출력이 Chromium 톤을 검출했는지 여부. */
    private static final AtomicBoolean HEARD = new AtomicBoolean();

    /** Prevents command-line tool construction. / 명령줄 도구 생성을 막는다. */
    private RtcAudioFixture() {
    }

    /** Serves an isolated local fixture and verifies both received tones. / 격리한 로컬 시험을 제공하고 양쪽 수신 톤을 검증한다.
     * @param args seconds to wait for the external peer / 독립 피어를 기다릴 초
     * @throws Exception if the exchange or closure cannot be verified / 왕복이나 닫힘을 확인할 수 없을 때 */
    public static void main(String[] args) throws Exception {
        if (args.length != 1) {
            throw new IllegalArgumentException("Usage: RtcAudioFixture SECONDS");
        }
        int seconds = Integer.parseInt(args[0]);
        if (seconds < 1 || seconds > 180) {
            throw new IllegalArgumentException("Fixture seconds must be from 1 to 180");
        }
        EchoServer server = new EchoServer(new File("tools/uicheck/pages"));
        SwingWebPanel panel = new SwingWebPanel() {
            /** Swing serialization version. / Swing 직렬화 버전. */
            private static final long serialVersionUID = 1L;

            /** Creates a synthetic output for the reception assertion. / 수신 확인용 합성 출력을 만든다.
             * @return output factory that never opens the system device / 시스템 장치를 열지 않는 출력 팩터리 */
            @Override
            protected AudioOutputFactory createAudioOutputFactory() {
                return outputFactory();
            }
        };
        try {
            server.start();
            System.out.println("[serve] " + server.base());
            panel.setMediaCaptureProvider(new MediaCaptureProvider() {
                /** Provides a synthetic 740 Hz source. / 740 Hz 합성 출처를 제공한다.
                 * @return synthetic PCM source / 합성 PCM 출처 */
                public Audio openAudio() {
                    return new Tone();
                }

                /** Reports that this test has no camera. / 이 시험에 카메라가 없음을 알려 준다.
                 * @return null for no video / 비디오가 없어서 null */
                public Video openVideo() {
                    return null;
                }
            });
            panel.setMediaCapturePermission(server.base(), false, true);
            panel.setPage(server.base() + "rtc-audio-swing.html");
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
            while (System.nanoTime() < deadline) { // 양쪽 톤 확인과 닫힘을 같은 실행에서 기다린다.
                if (HEARD.get() && "received-and-closed".equals(server.rtcStatus("native")) && wasClosed(panel.getSessionStorage())) {
                    System.out.println("[rtc-audio] both test tones verified and both peers closed");
                    return;
                }
                Thread.sleep(100);
            }
            throw new IllegalStateException("Audio fixture did not verify both directions and closure");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Reuses the same tone detector in standalone and bundled audio verification. / 독립 및 번들 오디오 검증에 같은 톤 검출기를 재사용한다.
     * @return output factory with no system device / 시스템 장치를 열지 않는 출력 팩터리 */
    static AudioOutputFactory outputFactory() {
        return new AudioOutputFactory() {
            /** Opens a tone detector for the negotiated PCM format. / 협상 PCM 형식의 톤 검출기를 연다.
             * @param rate requested sample rate / 요청 표본율
             * @param channels requested channel count / 요청 채널 수
             * @return synthetic device / 합성 장치 */
            public AudioOutput open(int rate, int channels) {
                if (rate != RATE || channels != 1) {
                    throw new IllegalArgumentException("Expected 8000 Hz mono RTP audio");
                }
                return new Detector();
            }
        };
    }

    /** Reports the result of measuring the synthetic Chromium tone. / Chromium 합성 톤의 측정 결과를 알려 준다.
     * @return true after detecting the 440 Hz tone / 440 Hz 톤을 검출했으면 true */
    static boolean heardChromium() {
        return HEARD.get();
    }

    /** Checks the Swing page's final peer and track state. / Swing 페이지의 최종 피어·트랙 상태를 검사한다.
     * @param values session storage entries / 세션 저장소 항목
     * @return true if the page closed its audio path and track / 페이지가 오디오 경로·트랙을 닫았으면 true */
    private static boolean wasClosed(Collection<StorageEntry> values) {
        for (StorageEntry entry : values) { // 이 시험에 지정한 닫힘 성공 상태를 찾는다.
            if ("rtc.audio".equals(entry.getKey()) && "closed".equals(entry.getValue())) {
                return true;
            }
        }
        return false;
    }

    /** Synthetic paced microphone with no system access. / 시스템 접근 없이 실제 속도를 따르는 합성 마이크. */
    static final class Tone implements MediaCaptureProvider.Audio {
        /** Whether the input has ended. / 입력이 종료됐는지 여부. */
        private boolean closed;
        /** Next sample counter for the 740 Hz tone. / 740 Hz 톤의 다음 표본 카운터. */
        private long frames;

        /** Returns the synthetic input label. / 합성 입력 이름을 반환한다.
         * @return human-readable fixture label / 읽기 쉬운 시험 이름 */
        public String getLabel() {
            return "Synthetic 740 Hz";
        }

        /** Returns the wire input format. / 전송 입력 형식을 반환한다.
         * @return mono signed little-endian PCM / 부호 있는 모노 리틀 엔디언 PCM */
        public AudioFormat getFormat() {
            return new AudioFormat(RATE, 16, 1, true, false);
        }

        /** Paces and generates one block of the test tone. / 시험 톤 블록 하나를 실제 속도로 생성한다.
         * @param target PCM destination / PCM 대상
         * @return PCM byte count or minus one on closure / PCM 바이트 수 또는 종료 시 -1 */
        public synchronized int read(byte[] target) {
            try {
                if (!closed) {
                    wait(target.length * 1000L / (2 * RATE));
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return -1;
            }
            if (closed) {
                return -1;
            }
            for (int i = 0; i < target.length; i += 2) { // 페이로드 전체에 고정 주파수 사인파를 쓴다.
                int sample = (int) (9000 * Math.sin(2.0 * Math.PI * 740 * frames++ / RATE));
                target[i] = (byte) sample;
                target[i + 1] = (byte) (sample >> 8);
            }
            return target.length;
        }

        /** Ends synthetic capture and unblocks reads. / 합성 캡처를 끝내고 읽기를 깨운다. */
        public synchronized void close() {
            closed = true;
            notifyAll();
        }
    }

    /** Discards output samples after measuring them for Chromium's synthetic 440 Hz tone. / 출력 표본에서 Chromium의 합성 440 Hz 톤을 측정한 뒤 버린다. */
    private static final class Detector implements AudioOutput {
        /** Samples in the current measurement window. / 현재 측정 창의 표본 수. */
        private int count;
        /** In-phase coefficient for the known frequency. / 알려진 주파수의 동상 계수. */
        private double sine;
        /** Quadrature coefficient for the known frequency. / 알려진 주파수의 직교 계수. */
        private double cosine;
        /** Whether a measurement has been reported for diagnosis. / 진단용 측정값을 한 번 기록했는지 여부. */
        private boolean reported;

        /** Measures the frequency component of the next output block. / 다음 출력 블록의 주파수 성분을 측정한다.
         * @param data little-endian PCM / 리틀 엔디언 PCM
         * @param offset byte offset / 바이트 위치
         * @param length byte count / 바이트 수
         * @return consumed byte count / 소비 바이트 수 */
        public int write(byte[] data, int offset, int length) {
            for (int i = offset; !HEARD.get() && i < offset + length; i += 2) { // 직교 성분의 두 합을 한 측정 창에서 구한다.
                int sample = (data[i + 1] << 8) | (data[i] & 255);
                double phase = 2.0 * Math.PI * 440 * count / RATE;
                sine += sample * Math.sin(phase);
                cosine += sample * Math.cos(phase);
                if (++count == RATE / 4) {
                    double amplitude = 2 * Math.hypot(sine, cosine) / count;
                    if (!reported) {
                        System.out.println("[rtc-audio] first 440 Hz measurement " + Math.round(amplitude));
                        reported = true;
                    }
                    if (amplitude > 700) {
                        HEARD.set(true);
                        System.out.println("[rtc-audio] Swing received Chromium 440 Hz");
                    }
                    count = 0;
                    sine = 0;
                    cosine = 0;
                }
            }
            return length;
        }

        /** Reports an output without a device queue. / 장치 큐가 없음을 알려 준다.
         * @return zero queued frames / 0개의 대기 프레임 */
        public long getQueuedFrames() {
            return 0;
        }

        /** Starts the no-device fixture. / 장치 없는 시험 출력을 시작한다. */
        public void start() {
        }

        /** Stops the no-device fixture. / 장치 없는 시험 출력을 정지한다. */
        public void stop() {
        }

        /** Clears measurement of the current window. / 현재 창의 측정값을 지운다. */
        public void flush() {
            count = 0;
            sine = 0;
            cosine = 0;
        }

        /** Ends the no-device fixture. / 장치 없는 시험 출력을 종료한다. */
        public void close() {
            flush();
        }
    }
}
