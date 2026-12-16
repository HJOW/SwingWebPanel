package org.duckdns.hjow.swingwebpanel;

import java.awt.GraphicsEnvironment;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.core.Version;
import org.duckdns.hjow.swingwebpanel.MediaPlayerPanel.State;
import org.duckdns.hjow.swingwebpanel.download.DownloadControl;
import org.duckdns.hjow.swingwebpanel.download.DownloadHandle;
import org.duckdns.hjow.swingwebpanel.download.DownloadRequest;
import org.duckdns.hjow.swingwebpanel.download.DownloadState;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaSpool;
import org.duckdns.hjow.swingwebpanel.media.audio.testkit.AudioKit;
import org.duckdns.hjow.swingwebpanel.media.playback.AudioOutputFactory;
import org.duckdns.hjow.swingwebpanel.media.playback.FakeOutputs;
import org.duckdns.hjow.swingwebpanel.player.AudioPlayer;
import org.duckdns.hjow.swingwebpanel.player.PlayerEvent;
import org.duckdns.hjow.swingwebpanel.player.PlayerListener;
import org.duckdns.hjow.swingwebpanel.player.VideoPlayer;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Verifies the standalone audio component with deterministic output. / 결정적인 출력으로 독립 오디오 컴포넌트를 검증한다. */
public final class AudioPlayerIntegrationTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public AudioPlayerIntegrationTest() {
    }

    /** Verifies the video component can open without the optional module. / 선택 모듈이 없어도 비디오 컴포넌트를 열 수 있음을 검증한다.
     * @throws Exception if waiting for Swing fails / Swing 대기에 실패하면 */
    public void testVideoModuleOmitted() throws Exception {
        if (VideoPlayer.isVideoModuleAvailable()) {
            Check.skip("Run on the browser-only classpath for the missing module case.");
        }
        VideoPlayer player = new VideoPlayer();
        try {
            try {
                player.setVideoModuleEnabled(true);
                throw new AssertionError("The missing video provider was enabled");
            } catch (IllegalStateException expected) {
                Check.contains(expected.getMessage(), "module is unavailable", "missing-module diagnostic");
            }
            player.setSource("classpath://media/not-loaded.webm");
            awaitState(player, State.ERROR);
            Check.contains(player.getErrorMessage(), "Video playback is disabled", "the standalone surface shows the fallback");
        } finally {
            player.dispose();
        }
    }

    /** Exercises file playback, seeking and disposal. / 파일 재생, 탐색과 폐기를 검증한다.
     * @throws Exception if the fixture or playback fails / 시험 자료나 재생이 실패하면 */
    public void testFilePlaybackAndLifecycle() throws Exception {
        File wav = File.createTempFile("standalone-audio-", ".wav");
        TestPlayer player = new TestPlayer(null, null);
        final AtomicInteger callbacks = new AtomicInteger();
        final AtomicInteger wrongThread = new AtomicInteger();
        try {
            FileOutputStream out = new FileOutputStream(wav);
            try {
                out.write(wave());
            } finally {
                out.close();
            }
            Check.equal(State.IDLE, player.getState(), "initial state");
            Check.isTrue(Double.isNaN(player.getDuration()), "initial duration is unknown");
            player.addPlayerListener(new PlayerListener() {
                /** Records the event and its dispatch thread. / 이벤트와 전달 스레드를 기록한다.
                 * @param event state transition / 상태 변화 */
                public void stateChanged(PlayerEvent event) {
                    callbacks.incrementAndGet();
                    if (!SwingUtilities.isEventDispatchThread()) {
                        wrongThread.incrementAndGet();
                    }
                }
            });
            player.setVolume(0.4);
            player.setMuted(true);
            player.setLoop(true);
            player.setControlsVisible(false);
            player.setDownloadButtonVisible(false);
            player.setSource(wav);
            player.seek(0.5);
            player.play();
            awaitState(player, State.PLAYING);
            Check.equal(3.0, player.getDuration(), "WAV duration");
            Check.isTrue(player.getPosition() >= 0.5, "playback honors the pending seek");
            Check.equal(0.4, player.getVolume(), "selected volume");
            Check.isTrue(player.isMuted() && player.isLoop(), "mute and repeat persist across load");
            Check.isTrue(!player.isControlsVisible() && !player.isDownloadButtonVisible(), "individual controls can be hidden");
            FakeOutputs.Out output = player.outputs.await(0);
            output.awaitQueued(1);
            output.consume(400);
            player.pause();
            awaitState(player, State.PAUSED);
            Check.isTrue(player.getPosition() > 0.5, "the fake output moves the clock");
            player.seek(1.5);
            flushEdt();
            Check.equal(1.5, player.getPosition(), "paused seek changes the clock");
            player.stop();
            awaitState(player, State.READY);
            Check.equal(0.0, player.getPosition(), "stop returns to the beginning");
            Check.isTrue(callbacks.get() >= 4, "listeners received the transitions");
            Check.equal(0, wrongThread.get(), "listener runs on the EDT");
            player.dispose();
            player.dispose();
            flushEdt();
            Check.equal(State.DISPOSED, player.getState(), "disposal is repeatable");
            Check.equal(null, player.getSource(), "disposal clears the active source");
            long end = System.currentTimeMillis() + 5000;
            // 비동기 폐기가 디코더 스레드의 출력 장치까지 닫는 것을 기다린다.
            while (output.closeCalls() == 0 && System.currentTimeMillis() < end) {
                Thread.sleep(10);
            }
            Check.equal(1, output.closeCalls(), "audio output closed once");
            try {
                player.play();
                throw new AssertionError("Disposed player accepted playback");
            } catch (IllegalStateException expected) {
                // 폐기 뒤에는 변경을 거부해야 한다.
            }
        } finally {
            player.dispose();
            wav.delete();
        }
    }

    /** Checks shared cookies, outgoing headers and the saved response. / 공유 쿠키와 요청 헤더, 저장한 응답을 검증한다.
     * @throws Exception if a request or the download fails / 요청이나 다운로드가 실패하면 */
    public void testHttpAndDownload() throws Exception {
        if (GraphicsEnvironment.isHeadless()) {
            Check.skip("Swing download popup requires a display.");
        }
        final byte[] audio = wave();
        CookieJar cookies = new CookieJar();
        File target = File.createTempFile("standalone-save-", ".wav");
        Check.isTrue(target.delete(), "reserve a new path for the download");
        TestPlayer player = new TestPlayer(cookies, target);
        TestHttpServer server = new TestHttpServer();
        try {
            final AtomicInteger requests = new AtomicInteger();
            final AtomicInteger withCookie = new AtomicInteger();
            server.route("/tone.wav", new TestHttpServer.Handler() {
                /** Serves audio and records the intended request settings. / 오디오를 제공하고 원하는 요청 설정을 기록한다.
                 * @param request HTTP request / HTTP 요청
                 * @return typed WAV response / WAV 형식 응답 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) {
                    if (Version.userAgent("standalone-test").equals(request.header("User-Agent")) && "present".equals(request.header("X-Player"))) {
                        requests.incrementAndGet();
                    }
                    if ("player=shared".equals(request.header("Cookie"))) {
                        withCookie.incrementAndGet();
                    }
                    return new TestHttpServer.Response(200).bytes("audio/wav", audio)
                            .header("Set-Cookie", "player=shared; Path=/").header("Content-Disposition", "inline; filename=saved.wav");
                }
            });
            server.start();
            player.setUserAgent("standalone-test");
            player.addHeaders(Collections.singletonMap("X-Player", "present"));
            player.addHeaders(Collections.singletonMap("user-agENT", "ignored"));
            Check.equal(1, player.getHeaders().size(), "additional headers exclude User-Agent");
            player.setSource(server.url("/tone.wav"));
            awaitState(player, State.READY);
            Check.equal("player=shared", cookies.getCookies(), "the response populates the host's shared jar");
            player.download();
            long end = System.currentTimeMillis() + 10000;
            // Swing 다운로드 완료가 통지될 때까지 저장 파일을 열지 않는다.
            while (player.saved == null && System.currentTimeMillis() < end) {
                Thread.sleep(10);
            }
            Check.equal(DownloadState.COMPLETED, player.saved, "the shared Swing downloader saves the audio");
            Check.equal("saved.wav", player.suggestedName, "response filename is preserved");
            Check.isTrue(Arrays.equals(audio, read(target)), "the saved bytes match the response");
            Check.equal(2, requests.get(), "both playback and download send the configured headers");
            Check.equal(1, withCookie.get(), "the subsequent download uses the shared cookie");
            Check.equal(State.READY, player.getState(), "download leaves playback alone");
        } finally {
            player.dispose();
            server.stop();
            target.delete();
        }
    }

    /** Starts playing a partially received WAV and cancels it on replacement. / 일부만 수신한 WAV를 재생하고 원본 교체 때 취소한다.
     * @throws Exception if streaming or playback fails / 스트림 또는 재생이 실패하면 */
    public void testProgressivePlaybackAndReplacement() throws Exception {
        final int preview = 65536;
        final int first = MediaSpool.MEMORY_LIMIT + 65536;
        final byte[] audio = AudioKit.wav(1, 1, 8000, 16, new byte[first + 65536], -1);
        final CountDownLatch sendUntilSpooling = new CountDownLatch(1);
        final CountDownLatch sendRest = new CountDownLatch(1);
        Set<String> initialSpools = spools();
        TestHttpServer server = new TestHttpServer();
        TestPlayer player = new TestPlayer(null, null);
        try {
            server.routeFixed("/progressive.wav", new TestHttpServer.Response(200).header("Content-Type", "audio/wav")
                    .streamedBy(new TestHttpServer.Streamer() {
                        /** Holds the end of the response until after replacement. / 원본을 교체할 때까지 응답의 끝을 보류한다.
                         * @param sink outgoing body / 보낼 본문
                         * @throws Exception if the socket is closed or the test is interrupted / 소켓이 닫히거나 시험이 인터럽트되면 */
                        public void produce(TestHttpServer.Sink sink) throws Exception {
                            sink.write(audio, 0, preview);
                            // 재생을 확인한 뒤에만 디스크 스풀로 넘어갈 수 있게 본문을 더 보낸다.
                            if (!sendUntilSpooling.await(20, TimeUnit.SECONDS)) {
                                return;
                            }
                            sink.write(audio, preview, first - preview);
                            if (sendRest.await(20, TimeUnit.SECONDS)) {
                                sink.write(audio, first, audio.length - first);
                            }
                        }
                    }, audio.length));
            server.routeFixed("/replacement.wav", new TestHttpServer.Response(200).bytes("audio/wav", wave()));
            server.start();
            player.setSource(server.url("/progressive.wav"));
            player.play();
            awaitState(player, State.PLAYING);
            FakeOutputs.Out original = player.outputs.await(0);
            original.awaitQueued(1);
            sendUntilSpooling.countDown();
            Set<String> sourceSpools = awaitSpools(initialSpools);
            Check.equal(1L, sendRest.getCount(), "playback began before the transfer completed");
            player.setSource(server.url("/replacement.wav"));
            awaitState(player, State.READY);
            long end = System.currentTimeMillis() + 5000;
            // 실제 출력이 닫히고 수신 중 만들었던 임시 파일이 제거될 때까지 기다린다.
            while ((original.closeCalls() == 0 || !Collections.disjoint(sourceSpools, spools())) && System.currentTimeMillis() < end) {
                Thread.sleep(10);
            }
            Check.equal(1, original.closeCalls(), "replacement closed the old output");
            Check.isTrue(Collections.disjoint(sourceSpools, spools()), "replacement removed the partial spool");
            sendRest.countDown();
            Check.equal(server.url("/replacement.wav"), player.getSource(), "only the replacement is current");
            Check.equal(3.0, player.getDuration(), "the replacement duration is independent");
        } finally {
            sendUntilSpooling.countDown();
            sendRest.countDown();
            player.dispose();
            server.stop();
        }
    }

    /** Releases the output when an active response ends prematurely. / 재생 중인 응답이 일찍 끝나면 출력을 해제한다.
     * @throws Exception if streaming or playback fails / 스트림 또는 재생이 실패하면 */
    public void testProgressiveTruncation() throws Exception {
        final int first = MediaSpool.MEMORY_LIMIT + 65536;
        final byte[] audio = AudioKit.wav(1, 1, 8000, 16, new byte[first + 65536], -1);
        final CountDownLatch truncate = new CountDownLatch(1);
        TestHttpServer server = new TestHttpServer();
        TestPlayer player = new TestPlayer(null, null);
        try {
            server.routeFixed("/truncated.wav", new TestHttpServer.Response(200).header("Content-Type", "audio/wav")
                    .streamedBy(new TestHttpServer.Streamer() {
                        /** Finishes without sending the declared number of bytes. / 선언한 바이트 수보다 적게 보내고 끝낸다.
                         * @param sink outgoing body / 보낼 본문
                         * @throws Exception if sending or waiting fails / 전송 또는 대기에 실패하면 */
                        public void produce(TestHttpServer.Sink sink) throws Exception {
                            sink.write(audio, 0, first);
                            truncate.await(20, TimeUnit.SECONDS);
                        }
                    }, audio.length));
            server.start();
            player.setSource(server.url("/truncated.wav"));
            player.play();
            awaitState(player, State.PLAYING);
            FakeOutputs.Out output = player.outputs.await(0);
            truncate.countDown();
            awaitState(player, State.ERROR);
            Check.isTrue(player.getErrorMessage().length() != 0, "early EOF reports a transfer failure");
            long end = System.currentTimeMillis() + 5000;
            // 실패 결과와 별개로 출력 스레드가 장치를 닫기를 기다린다.
            while (output.closeCalls() == 0 && System.currentTimeMillis() < end) {
                Thread.sleep(10);
            }
            Check.equal(1, output.closeCalls(), "truncation releases the output");
        } finally {
            truncate.countDown();
            player.dispose();
            server.stop();
        }
    }

    /** Retries the current source after an output device becomes available. / 출력 장치를 사용할 수 있게 되면 현재 원본 재생을 재시도한다.
     * @throws Exception if the state or output fails / 상태 또는 출력이 실패하면 */
    public void testOutputFailureAndRecovery() throws Exception {
        TestHttpServer server = new TestHttpServer();
        TestPlayer player = new TestPlayer(null, null);
        try {
            server.routeFixed("/device.wav", new TestHttpServer.Response(200).bytes("audio/wav", wave()));
            server.start();
            player.outputs.failure = new MediaException(MediaException.Kind.ACCESS_FAILED, "No test audio device");
            player.setSource(server.url("/device.wav"));
            player.play();
            awaitState(player, State.ERROR);
            Check.contains(player.getErrorMessage(), "No test audio device", "device error is visible to the host");
            Check.equal(3.0, player.getDuration(), "the source remains ready for another device");
            player.outputs.failure = null;
            player.play();
            awaitState(player, State.PLAYING);
            Check.equal("", player.getErrorMessage(), "success clears the device error");
            Check.equal(2, player.outputs.openCalls, "the component retried the Java Sound factory");
        } finally {
            player.dispose();
            server.stop();
        }
    }

    /** Finds temporary media files used by the streaming transport. / 스트림 전송에 사용하는 미디어 임시 파일을 찾는다.
     * @return spool filenames / 스풀 파일명 집합 */
    private static Set<String> spools() {
        Set<String> files = new HashSet<String>();
        String[] names = new File(System.getProperty("java.io.tmpdir")).list();
        if (names != null) {
            // 시험 전부터 있던 다른 파일은 결과에서 제외할 수 있도록 파일명을 따로 모은다.
            for (String name : names) {
                if (name.startsWith("swingwebpanel-media-") && name.endsWith(".part")) {
                    files.add(name);
                }
            }
        }
        return files;
    }

    /** Waits for the receiver to create a new file after reading past the memory limit. / 수신 측이 메모리 한도를 넘어 새 파일을 만들 때까지 기다린다.
     * @param baseline files present before the request / 요청 전부터 있던 파일
     * @return newly created spool names / 새로 생성된 스풀 파일명
     * @throws InterruptedException if the test is interrupted / 시험이 인터럽트되면 */
    private static Set<String> awaitSpools(Set<String> baseline) throws InterruptedException {
        long end = System.currentTimeMillis() + 10000;
        // 서버의 쓰기 완료와 수신 측의 임시 파일 생성은 별개다.
        do {
            Set<String> created = spools();
            created.removeAll(baseline);
            if (!created.isEmpty()) {
                return created;
            }
            Thread.sleep(10);
        } while (System.currentTimeMillis() < end);
        throw new AssertionError("the receiver did not create an active spool for the partial transfer");
    }

    /** Returns a three-second PCM WAV fixture. / 3초 분량 PCM WAV 시험 자료를 반환한다.
     * @return encoded WAV / 인코딩된 WAV */
    private static byte[] wave() {
        return AudioKit.wav(1, 1, 8000, 16, new byte[48000], -1);
    }

    /** Reads the saved download for comparison. / 저장한 다운로드를 읽어 비교한다.
     * @param file saved file / 저장 파일
     * @return file bytes / 파일 바이트
     * @throws Exception if reading fails / 파일을 읽지 못하면 */
    private static byte[] read(File file) throws Exception {
        FileInputStream input = new FileInputStream(file);
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] block = new byte[4096];
            int size;
            // 저장한 바이트 전체를 원본과 비교한다.
            while ((size = input.read(block)) != -1) {
                bytes.write(block, 0, size);
            }
            return bytes.toByteArray();
        } finally {
            input.close();
        }
    }

    /** Waits for an asynchronous EDT state. / 비동기로 확정되는 EDT 상태를 기다린다.
     * @param player test component / 시험 컴포넌트
     * @param expected expected state / 기대하는 상태
     * @throws Exception if waiting is interrupted / 기다리다 인터럽트되면 */
    private static void awaitState(MediaPlayerPanel player, State expected) throws Exception {
        long end = System.currentTimeMillis() + 10000;
        // 다른 스레드의 전송·복호와 EDT 상태 갱신이 끝날 때까지 기다린다.
        while (player.getState() != expected && System.currentTimeMillis() < end) {
            Thread.sleep(10);
        }
        Check.equal(expected, player.getState(), "player state; error=" + player.getErrorMessage());
        flushEdt();
    }

    /** Waits for previously queued Swing commands. / 앞서 올린 Swing 명령이 끝날 때까지 기다린다.
     * @throws Exception when the EDT could not be reached / EDT에 접근하지 못하면 */
    private static void flushEdt() throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Marks the queue boundary. / 대기열 경계를 표시한다. */
            public void run() {
            }
        });
    }

    /** Provides deterministic output and captures a Swing download. / 결정적인 출력을 제공하고 Swing 다운로드를 기록한다. */
    private static final class TestPlayer extends AudioPlayer {
        /** Serialization version. / 직렬화 버전. */
        private static final long serialVersionUID = 1L;
        /** Gated audio output factory. / 소비량을 정할 수 있는 오디오 출력 팩터리. */
        private final FakeOutputs outputs = new FakeOutputs(4096);
        /** Destination selected in the test. / 시험에서 선택한 저장 위치. */
        private final File destination;
        /** Terminal download state. / 다운로드 종료 상태. */
        private volatile DownloadState saved;
        /** Suggested filename from the response. / 응답이 제안한 파일명. */
        private volatile String suggestedName;

        /** Creates a player for the fixture. / 시험용 재생기를 만든다.
         * @param jar optional shared jar / 선택적 공유 쿠키 저장소
         * @param destination chosen download file / 선택한 다운로드 파일 */
        TestPlayer(CookieJar jar, File destination) {
            super(jar);
            this.destination = destination;
        }

        /** Returns the gated output. / 소비량을 지정할 수 있는 출력을 반환한다.
         * @return test output factory / 시험 출력 팩터리 */
        protected AudioOutputFactory createAudioOutputFactory() {
            return outputs;
        }

        /** Selects the test destination and observes the result. / 시험 저장 위치를 지정하고 결과를 확인한다.
         * @param request download information / 다운로드 정보
         * @param control transfer controller / 전송 제어기
         * @return recording download handle / 기록용 다운로드 핸들 */
        protected DownloadHandle createDownloadPopup(DownloadRequest request, DownloadControl control) {
            suggestedName = request.getFileName();
            control.changeTarget(destination);
            return new DownloadHandle() {
                /** Accepts the saved path notification. / 저장 경로 알림을 받는다.
                 * @param target current target / 현재 저장 위치 */
                public void setTarget(File target) {
                }

                /** Accepts the progress report. / 진행률 보고를 받는다.
                 * @param done bytes received / 받은 바이트
                 * @param total full length / 전체 길이 */
                public void setProgress(long done, long total) {
                }

                /** Records the terminal transfer state. / 완료 전송 상태를 기록한다.
                 * @param state transfer state / 전송 상태
                 * @param message status line / 상태 문구 */
                public void setState(DownloadState state, String message) {
                    if (state == DownloadState.COMPLETED || state == DownloadState.FAILED || state == DownloadState.CANCELLED) {
                        saved = state;
                    }
                }

                /** Returns the chosen destination. / 선택한 저장 위치를 반환한다.
                 * @param current existing suggestion / 기존 제안 경로
                 * @return chosen destination / 선택한 저장 위치 */
                public File chooseTarget(File current) {
                    return destination;
                }

                /** Allows replacing the test destination. / 시험 저장 위치를 덮어쓰도록 허용한다.
                 * @param existing file already present / 기존 파일
                 * @return true for the test / 시험이므로 true */
                public boolean confirmOverwrite(File existing) {
                    return true;
                }

                /** Releases the recording popup. / 기록용 팝업을 해제한다. */
                public void dispose() {
                }
            };
        }
    }
}
