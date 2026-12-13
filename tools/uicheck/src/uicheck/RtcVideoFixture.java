package uicheck;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider;
import org.duckdns.hjow.swingwebpanel.media.playback.AudioOutputFactory;
import org.duckdns.hjow.swingwebpanel.storage.StorageEntry;

/** Verifies protected bidirectional browser video with synthetic cameras. / 합성 카메라로 보호 브라우저 영상의 양방향 전송을 검증한다. */
public final class RtcVideoFixture {
    /** Test camera and video display width. / 시험 카메라와 영상 표시 너비. */
    private static final int WIDTH = 192;
    /** Test camera and video display height. / 시험 카메라와 영상 표시 높이. */
    private static final int HEIGHT = 128;

    /** Prevents construction of this command-line entry point. / 명령줄 진입점의 생성을 막는다. */
    private RtcVideoFixture() {
    }

    /** Opens a local Swing fixture and waits for the independent browser to finish. / 로컬 Swing 시험을 열고 독립 브라우저가 끝내기를 기다린다.
     * @param args seconds to wait for verification and optional bundle mode / 검증을 기다릴 초와 선택 번들 모드
     * @throws Exception if setup, exchange or closure fails / 설정·왕복 또는 닫힘에 실패하면 발생 */
    public static void main(String[] args) throws Exception {
        if (args.length != 1 && (args.length != 2 || !"bundle".equals(args[1]) && !"bundle-offer".equals(args[1])
                && !"bundle-pcma".equals(args[1]))) {
            throw new IllegalArgumentException("Usage: RtcVideoFixture SECONDS [bundle|bundle-offer|bundle-pcma]");
        }
        int seconds = Integer.parseInt(args[0]);
        if (seconds < 1 || seconds > 180) {
            throw new IllegalArgumentException("Fixture seconds must be from 1 to 180");
        }
        final boolean bundled = args.length == 2;
        String mode = bundled ? "?" + args[1] : "";
        final SwingWebPanel panel = new SwingWebPanel() {
            /** Swing serialization version. / Swing 직렬화 버전. */
            private static final long serialVersionUID = 1L;

            /** Uses the frequency detector as the bundled fixture's audio output. / 번들 시험에서는 주파수 검출기를 오디오 출력으로 사용한다.
             * @return test or standard output factory / 시험 또는 표준 출력 팩터리 */
            @Override
            protected AudioOutputFactory createAudioOutputFactory() {
                return bundled ? RtcAudioFixture.outputFactory() : super.createAudioOutputFactory();
            }
        };
        final Camera camera = new Camera();
        EchoServer server = new EchoServer(new File("tools/uicheck/pages"));
        try {
            panel.setVideoModuleEnabled(true);
            panel.setMediaCaptureProvider(new MediaCaptureProvider() {
                /** Provides a synthetic microphone in the combined mode. / 조합 모드에서는 합성 마이크를 제공한다.
                 * @return synthetic PCM source or null / 합성 PCM 출처 또는 null */
                public Audio openAudio() {
                    return bundled ? new RtcAudioFixture.Tone() : null;
                }

                /** Opens the immutable synthetic camera. / 불변 합성 카메라를 연다.
                 * @return timed camera / 시간에 맞춰 화면을 내는 카메라 */
                public Video openVideo() {
                    return camera;
                }
            });
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Sizes the actual Swing renderer before loading the document. / 문서를 읽기 전에 실제 Swing 렌더러의 크기를 정한다. */
                public void run() {
                    panel.setSize(WIDTH, HEIGHT);
                    panel.doLayout();
                }
            });
            server.start();
            panel.setMediaCapturePermission(server.base(), true, bundled);
            panel.setPage(server.base() + "rtc-video-swing.html" + mode);
            System.out.println("[serve] " + server.base());
            System.out.println("[rtc-video] open " + server.base() + "rtc-video-native.html" + mode);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
            boolean painted = false;
            boolean verified = false;
            while (System.nanoTime() < deadline) { // Swing의 Chromium 픽셀과 두 피어의 닫힘을 같은 실행에서 확인한다.
                if (!painted && paintedBlue(panel)) {
                    System.out.println("[rtc-video] Swing displayed Chromium's blue picture");
                    painted = true;
                }
                boolean audioReady = !bundled || RtcAudioFixture.heardChromium();
                if (!verified && painted && audioReady) {
                    server.rtcPlaybackVerified();
                    verified = true;
                }
                if (verified && camera.closed.get() && "received-and-closed".equals(server.rtcStatus("native")) && wasClosed(panel)) {
                    System.out.println(bundled ? "[rtc-video] BUNDLE audio and video verified in both directions and closed"
                            : "[rtc-video] both VP8 pictures verified and both peers closed");
                    return;
                }
                Thread.sleep(100);
            }
            throw new IllegalStateException("Video fixture did not verify both directions and closure");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Checks a painted pixel well inside Chromium's blue video field. / Chromium의 파란 영상 영역 안쪽에서 실제로 그린 픽셀을 확인한다.
     * @param panel live Swing document / 실시간 Swing 문서
     * @return true once Chromium's synthetic color reaches Swing painting / Chromium의 합성 색상이 Swing 그리기에 도달하면 true
     * @throws Exception if rendering cannot be observed on the EDT / EDT 렌더링을 관찰할 수 없으면 발생 */
    private static boolean paintedBlue(final SwingWebPanel panel) throws Exception {
        final AtomicBoolean blue = new AtomicBoolean();
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Renders to a disposable Java RGB image. / 임시 Java RGB 이미지에 그린다. */
            public void run() {
                BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics = image.createGraphics();
                try {
                    panel.paint(graphics);
                } finally {
                    graphics.dispose();
                }
                Color color = new Color(image.getRGB(84, 72));
                blue.set(color.getBlue() > 170 && color.getRed() < 70 && color.getGreen() >= 50 && color.getGreen() < 130);
            }
        });
        return blue.get();
    }

    /** Checks the settled Swing track and peer state. / 확정된 Swing 트랙·피어 상태를 검사한다.
     * @param panel live test page / 실시간 시험 페이지
     * @return true after explicit disposal in the page / 페이지의 명시적 종료 뒤 true */
    private static boolean wasClosed(SwingWebPanel panel) {
        for (StorageEntry entry : panel.getSessionStorage()) { // 이 시험의 닫힘 결과만 읽는다.
            if ("rtc.video".equals(entry.getKey()) && "closed".equals(entry.getValue())) {
                return true;
            }
        }
        return false;
    }

    /** Timed static color source that never touches a physical camera. / 물리 카메라에 접근하지 않는 시간 기반 정적 색상 출처. */
    private static final class Camera implements MediaCaptureProvider.Video {
        /** Immutable input picture. / 불변 입력 화면. */
        private final BufferedImage picture = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        /** Shows the lifetime of the capture input. / 캡처 입력의 수명을 표시한다. */
        private final AtomicBoolean closed = new AtomicBoolean();

        /** Draws the red and green regions that Chromium will verify. / Chromium이 검증할 빨강과 녹색 영역을 그린다. */
        Camera() {
            Graphics2D draw = picture.createGraphics();
            try {
                draw.setColor(new Color(0xe03026));
                draw.fillRect(0, 0, WIDTH / 2, HEIGHT);
                draw.setColor(new Color(0x26d036));
                draw.fillRect(WIDTH / 2, 0, WIDTH / 2, HEIGHT);
            } finally {
                draw.dispose();
            }
        }

        /** Gives the synthetic input a stable name. / 합성 입력에 고정 이름을 준다.
         * @return fixture input label / 시험 입력 이름 */
        public String getLabel() {
            return "Synthetic red and green camera";
        }

        /** Waits for the next synthetic frame or closure. / 다음 합성 화면이나 종료를 기다린다.
         * @return next immutable picture or null on closure / 다음 불변 화면. 종료 시 null */
        public synchronized BufferedImage readFrame() {
            try {
                if (!closed.get()) {
                    wait(60L);
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return null;
            }
            return closed.get() ? null : picture;
        }

        /** Closes the test camera and wakes its reader. / 시험 카메라를 닫고 읽기 작업자를 깨운다. */
        public synchronized void close() {
            closed.set(true);
            notifyAll();
        }
    }
}
