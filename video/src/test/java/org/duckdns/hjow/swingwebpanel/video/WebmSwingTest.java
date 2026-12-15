package org.duckdns.hjow.swingwebpanel.video;

import java.awt.Graphics2D;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sound.sampled.AudioFormat;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.MediaPlayerPanel.State;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider;
import org.duckdns.hjow.swingwebpanel.media.playback.AudioOutput;
import org.duckdns.hjow.swingwebpanel.media.playback.AudioOutputFactory;
import org.duckdns.hjow.swingwebpanel.media.streaming.MediaSegments;
import org.duckdns.hjow.swingwebpanel.player.VideoPlayer;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Exercises the packaged video module through the public browser component. / 공개 브라우저 컴포넌트에서 배포용 영상 모듈을 검증한다. */
public final class WebmSwingTest {

    /** Creates the suite. / 시험 모음을 만든다. */
    public WebmSwingTest() {
    }

    /** Records selected-module VP8 and Vorbis, then plays the joined Blob through the browser. / 선택 모듈에서 VP8과 Vorbis를 녹화하고 합친 Blob을 브라우저로 재생한다. */
    public void testMediaRecorderVp8CaptureAndReplay() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            server.routeFixed("/record", TestHttpServer.Response.html("<style>body{margin:0}video{width:64px;height:48px;display:block}</style>"
                    + "<video id=v></video><script>const v=document.getElementById('v'),chunks=[];"
                    + "v.onerror=()=>document.title='error:'+v.error.message;"
                    + "v.onloadeddata=()=>{v.currentTime=.15;};"
                    + "v.onseeked=()=>document.title=[v.videoWidth,v.videoHeight,v.videoTracks.length,v.audioTracks.length].join(':');"
                    + "navigator.mediaDevices.getUserMedia({audio:true,video:true}).then(s=>{const type='video/webm;codecs=vp8,vorbis';"
                    + "if(!MediaRecorder.isTypeSupported(type)){document.title='unsupported';return;}"
                    + "const r=new MediaRecorder(s,{mimeType:type});r.onerror=e=>document.title=e.error.name;"
                    + "r.onstart=()=>setTimeout(()=>r.stop(),400);"
                    + "r.ondataavailable=e=>chunks.push(e.data);"
                    + "r.onstop=()=>{s.getTracks().forEach(t=>t.stop());"
                    + "if(chunks.filter(b=>b.size>0).length<2){document.title='missing slices';return;}"
                    + "v.src=URL.createObjectURL(new Blob(chunks,{type:r.mimeType}));};r.start(100);"
                    + "}).catch(e=>document.title=e.name);</script>"));
            server.start();
            panel.setVideoModuleEnabled(true);
            panel.setMediaCapturePermission(server.url("/record"), true, true);
            panel.setMediaCaptureProvider(new MediaCaptureProvider() {
                /** Supplies synthetic PCM. / 합성 PCM을 제공한다. */
                public Audio openAudio() {
                    return new RecorderMicrophone();
                }

                /** Supplies synthetic frames. / 합성 화면을 제공한다. */
                public Video openVideo() {
                    return new RecorderCamera();
                }
            });
            panel.setPage(server.url("/record"));
            title(panel, "32:24:1:1");
            awaitTrackColor(panel, 16, "recorded red VP8 track");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Device lifetime and limited-rate synthetic capture. / 장치 수명과 일정한 속도의 합성 캡처. */
    private abstract static class RecorderInput implements MediaCaptureProvider.Input {
        /** Whether the browser released this device. / 브라우저가 이 장치를 해제했는지 여부. */
        private volatile boolean closed;

        /** Paces capture and checks for release. / 캡처 간격을 맞추고 해제를 확인한다. */
        boolean next(long delay) throws IOException {
            try {
                Thread.sleep(delay);
            } catch (InterruptedException interrupted) {
                throw new IOException(interrupted);
            }
            return !closed;
        }

        /** Labels the synthetic capture source. / 합성 캡처 출처의 이름을 반환한다. */
        public String getLabel() {
            return "VP8 recording fixture";
        }

        /** Releases capture. / 캡처를 해제한다. */
        public void close() {
            closed = true;
        }
    }

    /** Supplies silent 16 kHz mono PCM. / 16 kHz 모노 무음 PCM을 공급한다. */
    private static final class RecorderMicrophone extends RecorderInput implements MediaCaptureProvider.Audio {
        /** Returns the native capture format. / 장치 캡처 형식을 반환한다. */
        public AudioFormat getFormat() {
            return new AudioFormat(16000, 16, 1, true, false);
        }

        /** Supplies one capture block each period. / 매 주기 캡처 블록 하나를 공급한다. */
        public int read(byte[] buffer) throws IOException {
            return next(20) ? buffer.length : -1;
        }
    }

    /** Supplies immutable red test images. / 변경하지 않는 빨간색 시험 이미지를 공급한다. */
    private static final class RecorderCamera extends RecorderInput implements MediaCaptureProvider.Video {
        /** Color sentinel used to verify playback. / 재생을 확인하기 위한 색 표본. */
        private final BufferedImage red = new BufferedImage(32, 24, BufferedImage.TYPE_INT_RGB);

        /** Draws the test color once. / 시험 색을 한 번 그린다. */
        RecorderCamera() {
            Graphics2D graphics = red.createGraphics();
            try {
                graphics.setColor(Color.RED);
                graphics.fillRect(0, 0, red.getWidth(), red.getHeight());
            } finally {
                graphics.dispose();
            }
        }

        /** Supplies another timestamped camera image. / 다음 타임스탬프를 매길 카메라 이미지를 공급한다. */
        public BufferedImage readFrame() throws IOException {
            return next(30) ? red : null;
        }
    }

    /** Plays, seeks and paints an independently embedded video. / 독립 컴포넌트에서 영상을 재생·탐색하고 그린다.
     * @throws Exception on playback or Swing failure / 재생 또는 Swing 실패 시 */
    public void testIndependentVideoPictureAndSeek() throws Exception {
        VideoPlayer player = new VideoPlayer();
        TestHttpServer server = new TestHttpServer();
        try {
            String address = "classpath://media/av1-hidden.webm";
            player.setControlsVisible(false);
            player.setSource(address);
            awaitState(player, State.ERROR);
            Check.contains(player.getErrorMessage(), "Video playback is disabled", "disabled module reports a visible message");
            BufferedImage fallback = paintPlayer(player);
            Check.isTrue(different(fallback, new BufferedImage(192, 96, BufferedImage.TYPE_INT_RGB), 37, 61) > 0,
                    "the fallback text is painted on the surface");
            Check.isTrue(VideoPlayer.isVideoModuleAvailable(), "the optional module is present on the classpath");
            player.setVideoModuleEnabled(true);
            player.setSource(address);
            awaitState(player, State.READY);
            BufferedImage start = paintPlayer(player);
            Check.equal(0xff000000, start.getRGB(10, 30), "wider surface has a left letterbox bar");
            Check.equal(0xff000000, start.getRGB(170, 30), "wider surface has a right letterbox bar");
            player.seek(1.15);
            long end = System.currentTimeMillis() + 6000;
            BufferedImage sought;
            // 정지한 상태에서 탐색하여 실제 영상의 화소가 바뀌는지 확인한다.
            do {
                sought = paintPlayer(player);
                if (different(sought, start, 5, 88) > 200) {
                    break;
                }
                Thread.sleep(15);
            } while (System.currentTimeMillis() < end);
            Check.isTrue(different(sought, start, 5, 88) > 200, "seek paints a different AV1 frame");
            Check.isTrue(player.getPosition() >= 1.1, "seek position follows the video timeline");
            player.setVideoModuleEnabled(false);
            player.play();
            awaitState(player, State.PLAYING);
            player.pause();
            awaitState(player, State.PAUSED);
            Check.isTrue(!player.isVideoModuleEnabled(), "disable is applied to subsequent sources");
            player.setVideoModuleEnabled(true);
            server.routeFixed("/unsupported.webm", new TestHttpServer.Response(200)
                    .bytes("video/webm; codecs=unknown", videoFixture("/media/av1-hidden.webm")));
            server.start();
            player.setSource(server.url("/unsupported.webm"));
            awaitState(player, State.ERROR);
            Check.contains(player.getErrorMessage(), "Unsupported video format", "an unsupported declared codec shows a placeholder");
        } finally {
            player.dispose();
            server.stop();
        }
    }

    /** Verifies the independent video's shared clock and sound-device cleanup. / 독립 영상의 공유 시계와 출력 장치 해제를 검증한다.
     * @throws Exception on playback failure / 재생 실패 시 */
    public void testIndependentVideoAudioClock() throws Exception {
        final RecordingOutput recording = new RecordingOutput();
        VideoPlayer player = new VideoPlayer() {
            /** Serialization version. / 직렬화 버전. */
            private static final long serialVersionUID = 1L;

            /** Provides an immediate test device. / 즉시 소비하는 시험 장치를 제공한다.
             * @return audio output factory / 오디오 출력 팩터리 */
            protected AudioOutputFactory createAudioOutputFactory() {
                return new AudioOutputFactory() {
                    /** Returns the recording output. / 기록용 출력을 반환한다.
                     * @param rate sample rate / 표본율
                     * @param channels channel count / 채널 수
                     * @return shared recording output / 공유 기록 출력 */
                    public AudioOutput open(int rate, int channels) {
                        return recording;
                    }
                };
            }
        };
        try {
            player.setVideoModuleEnabled(true);
            player.setSource("classpath://media/vp9-seek-opus.webm");
            player.play();
            awaitState(player, State.ENDED);
            Check.isTrue(recording.nonzero.get() > 1000, "decoded Opus is sent to the independent player's audio device");
            Check.isTrue(player.getDuration() > 0 && player.getPosition() >= player.getDuration() - 0.1,
                    "the combined clock reached the end of the source");
        } finally {
            player.dispose();
        }
        long end = System.currentTimeMillis() + 5000;
        // 출력 장치의 해제는 재생 스레드에서 끝난다.
        while (recording.closed.get() == 0 && System.currentTimeMillis() < end) {
            Thread.sleep(10);
        }
        Check.equal(1, recording.closed.get(), "disposing the standalone component closed the sound device");
    }

    /** Waits for the independent player's state. / 독립 재생기의 상태를 기다린다.
     * @param player independent video component / 독립 비디오 컴포넌트
     * @param expected state to wait for / 기다릴 상태
     * @throws InterruptedException if interrupted / 인터럽트되면 */
    private static void awaitState(VideoPlayer player, State expected) throws InterruptedException {
        long end = System.currentTimeMillis() + 8000;
        // 비동기 원본과 재생 결과가 EDT에서 확정되기를 기다린다.
        while (player.getState() != expected && System.currentTimeMillis() < end) {
            Thread.sleep(10);
        }
        Check.equal(expected, player.getState(), "independent video state and error " + player.getErrorMessage());
    }

    /** Paints the actual Swing player surface. / Swing 재생기 표면을 그린다.
     * @param player independent video component / 독립 비디오 컴포넌트
     * @return painted screen / 그린 화면
     * @throws Exception if the EDT operation fails / EDT 작업이 실패하면 */
    private static BufferedImage paintPlayer(final VideoPlayer player) throws Exception {
        final BufferedImage image = new BufferedImage(192, 96, BufferedImage.TYPE_INT_RGB);
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Paints the component at a deliberately wider aspect. / 영상보다 너비가 큰 비율로 컴포넌트를 그린다. */
            public void run() {
                player.setSize(image.getWidth(), image.getHeight());
                player.doLayout();
                Graphics2D graphics = image.createGraphics();
                try {
                    player.paint(graphics);
                } finally {
                    graphics.dispose();
                }
            }
        });
        return image;
    }

    /** Exercises named codecs, the response handoff and the unsupported video fallback.
     * 선언한 코덱, 원 응답 인계와 미지원 비디오 표시를 검증한다.
     * @throws Exception on server or Swing failure / 서버 또는 Swing 오류 시 */
    public void testStandaloneVideoUsesItsOriginalResponse() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            final byte[] webm = videoFixture("/media/av1-hidden.webm");
            final AtomicInteger reads = new AtomicInteger();
            server.route("/once.webm", new TestHttpServer.Handler() {
                /** Serves a typed recording once without storing it in the HTTP cache. / 타입이 있는 영상을 HTTP 캐시 없이 한 번 내준다.
                 * @param request received HTTP request / 수신 HTTP 요청
                 * @return video response, or error on a repeated fetch / 영상 응답. 다시 가져오면 오류 */
                public TestHttpServer.Response handle(TestHttpServer.Request request) {
                    return reads.incrementAndGet() == 1
                            ? new TestHttpServer.Response(200).bytes("video/webm; codecs=\"av01.0.01M.08\"", webm)
                                    .header("Cache-Control", "no-store")
                            : new TestHttpServer.Response(410).text("text/plain", "media already transferred");
                }
            });
            server.routeFixed("/disabled.webm", new TestHttpServer.Response(200).bytes("video/webm", webm));
            server.routeFixed("/unknown.webm", new TestHttpServer.Response(200).bytes("video/webm; codecs=unknown", webm));
            server.routeFixed("/broken.webm", new TestHttpServer.Response(200).bytes("video/webm", new byte[] {1, 2, 3, 4}));
            server.routeFixed("/frame", TestHttpServer.Response.html("<!doctype html><style>body{margin:0}iframe{border:0}</style>"
                    + "<iframe id=f src='/once.webm'></iframe><script>var f=document.getElementById('f'),t=setInterval(function(){"
                    + "var d=f.contentDocument,v=d&&d.querySelector('video');if(v&&v.readyState>1){"
                    + "document.title=v.videoWidth+'x'+v.videoHeight;clearInterval(t);}"
                    + "else if(v&&v.error){document.title='Video error '+v.error.code;clearInterval(t);}},30)</script>"));
            server.start();
            panel.setPage(server.url("/disabled.webm"));
            awaitAddress(panel, server.url("/disabled.webm"));
            awaitPlaceholder(panel, "disabled video has a visible placeholder");
            panel.setVideoModuleEnabled(true);
            panel.setPage(server.url("/frame"));
            title(panel, "64x48");
            Check.equal(1, reads.get(), "the decoder uses the original navigation response");
            // 코덱 명시가 미지원이거나 헤더가 손상이면 모듈이 꺼진 때와 같은 대체 화면을 보인다.
            for (String path : new String[] {"/unknown.webm", "/broken.webm"}) {
                panel.setPage(server.url(path));
                awaitAddress(panel, server.url(path));
                awaitPlaceholder(panel, "unsupported response stays in the media document: " + path);
            }
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Waits until the requested media address commits. / 요청한 미디어 주소가 확정될 때까지 기다린다.
     * @param panel test browser / 시험 브라우저
     * @param expected expected committed address / 기대 확정 주소
     * @throws InterruptedException if the wait is interrupted / 기다리는 중 인터럽트 시 */
    private static void awaitAddress(SwingWebPanel panel, String expected) throws InterruptedException {
        long end = System.currentTimeMillis() + 8000;
        // 탐색이 확정될 때까지 이전 페이지의 렌더링을 검사하지 않는다.
        while (!expected.equals(panel.getPage()) && System.currentTimeMillis() < end) {
            Thread.sleep(20);
        }
        Check.equal(expected, panel.getPage(), "video navigation committed");
    }

    /** Reads the existing AV1 test recording. / 기존 AV1 시험 영상을 읽는다.
     * @param path class path of the fixture / 시험 자료의 클래스패스
     * @return encoded test clip / 인코딩된 시험 영상
     * @throws java.io.IOException if the fixture could not be read / 시험 자료를 읽지 못한 경우 */
    private byte[] videoFixture(String path) throws java.io.IOException {
        InputStream input = getClass().getResourceAsStream(path);
        Check.notNull(input, "video fixture is present");
        try {
            ByteArrayOutputStream result = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            // 시험 영상을 응답 본문에 옮긴다.
            while ((count = input.read(buffer)) >= 0) {
                result.write(buffer, 0, count);
            }
            return result.toByteArray();
        } finally {
            input.close();
        }
    }

    /** Waits for the renderer's placeholder border and fill. / 렌더러가 그리는 대체 표시의 경계선과 배경을 기다린다.
     * @param panel test component / 시험 컴포넌트
     * @param message assertion context / 검증 문구
     * @throws Exception if the EDT fails / EDT가 실패하면 */
    private static void awaitPlaceholder(SwingWebPanel panel, String message) throws Exception {
        long end = System.currentTimeMillis() + 5000;
        int border;
        int fill;
        // 준비 전의 흰색·검은색 화면을 제외하고 실제 대체 표시의 회색 배경과 경계선을 확인한다.
        do {
            BufferedImage image = paint(panel);
            int[] pixels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
            border = 0;
            fill = 0;
            // 뷰포트와 가로세로 비율에 따라 대체 표시의 높이가 달라지므로 전체 영역에서 두 색을 찾는다.
            for (int pixel : pixels) {
                if ((pixel & 0xffffff) == 0xa0a0a0) {
                    border++;
                } else if ((pixel & 0xffffff) == 0xf4f4f4) {
                    fill++;
                }
            }
            if (border >= 30 && fill >= 100) {
                return;
            }
            Thread.sleep(20);
        } while (System.currentTimeMillis() < end);
        Check.isTrue(border >= 30 && fill >= 100, message + " (border " + border + ", fill " + fill + ")");
    }

    /** Tests media capability, seek events, intrinsic sizes and the Swing frame.
     * 형식 판단, 탐색 이벤트, 영상 고유 크기와 Swing 표시를 검증한다.
     * @throws Exception on failure / 실패 시
     */
    public void testVideoCapabilityAndPausedSeek() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            Check.isTrue(SwingWebPanel.isVideoModuleAvailable(), "module can load");
            Check.isTrue(!panel.isVideoModuleEnabled(), "disabled by default");
            panel.setContent("<video id=v src='classpath://media/av1-hidden.webm'></video>"
                    + "<script>var v=document.getElementById('v');v.play().catch(function(e){document.title=e.name;});</script>", "text/html");
            title(panel, "NotSupportedError");
            panel.setVideoModuleEnabled(true);
            panel.setContent("<style>body{margin:0}video{width:64px;height:48px;display:block}</style>"
                    + "<video id=v src='classpath://media/av1-hidden.webm'></video>"
                    + "<script>var v=document.getElementById('v');"
                    + "v.onloadeddata=function(){v.currentTime=0.125;};"
                    + "v.onseeked=function(){document.title=v.canPlayType('video/webm;codecs=av01.0.01M.08')"
                    + "+':'+v.canPlayType('video/webm;codecs=vp9')+':'+v.canPlayType('video/webm;codecs=\"vp9.0,opus\"')"
                    + "+':'+v.canPlayType('video/webm;codecs=vp09.01.10.08')+':'+v.canPlayType('video/mp4;codecs=vp9')"
                    + "+':'+v.videoWidth+'x'+v.videoHeight+':'+v.paused;};</script>", "text/html");
            title(panel, "probably:probably:probably:::64x48:true");
            BufferedImage paint = paint(panel);
            Check.isTrue((paint.getRGB(16, 16) & 0xffffff) != (paint.getRGB(24, 16) & 0xffffff), "visible video gradient");
            panel.clean();
            Check.isTrue(panel.isVideoModuleEnabled(), "clean preserves video setting");
        } finally {
            panel.dispose();
        }
        Check.isTrue(!panel.isVideoModuleEnabled(), "dispose clears the observable setting");
    }

    /** Selects distinct paused VP8 tracks and checks the Swing pixels on the same clock.
     * 일시정지한 VP8 트랙을 교체하고 같은 시각의 Swing 화소를 확인한다.
     * @throws Exception on script, decode or Swing failure / 스크립트·복호·Swing 실패 시 */
    public void testSelectVideoTrackWhilePaused() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setVideoModuleEnabled(true);
            panel.setContent("<style>body{margin:0}video{width:64px;height:48px;display:block}</style>"
                    + "<video id=v src='classpath://media/selectable-vp8.webm'></video>"
                    + "<script>var v=document.getElementById('v'),vl=v.videoTracks,seen=0,position;"
                    + "v.onerror=function(){document.title='error';};"
                    + "vl.onaddtrack=function(e){if(e.isTrusted&&vl.getTrackById(e.track.id)===e.track)seen++;};"
                    + "v.onloadeddata=function(){v.currentTime=.32;};"
                    + "v.onseeked=function(){position=v.currentTime;document.title=[seen,vl.length,vl.selectedIndex,"
                    + "v.audioTracks.length,v.paused].join(':');};"
                    + "onmessage=function(e){if(e.data==='blue')vl[1].selected=true;else vl[1].selected=false;};"
                    + "vl.onchange=function(){document.title=[vl.selectedIndex,v.paused,v.currentTime===position].join(':');};</script>", "text/html");
            title(panel, "2:2:0:0:true");
            awaitTrackColor(panel, 16, "red track");
            panel.postMessage("blue");
            title(panel, "1:true:true");
            awaitTrackColor(panel, 0, "blue track at the same paused position");
            panel.postMessage("clear");
            title(panel, "-1:true:true");
        } finally {
            panel.dispose();
        }
    }

    /** Displays an appended WebM before end-of-stream and changes its selected track.
     * 스트림을 종료하기 전에 추가한 WebM을 표시하고 선택 트랙을 교체한다.
     * @throws Exception if the local fixture or video playback fails / 로컬 시험 또는 영상 재생이 실패하면 */
    public void testMediaSourceWebmFramesBeforeEndOfStream() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            byte[] media = videoFixture("/media/selectable-vp8.webm");
            server.routeFixed("/mse.webm", new TestHttpServer.Response(200).bytes("video/webm", media));
            server.routeFixed("/mse.mp4", new TestHttpServer.Response(200).bytes("audio/mp4", videoFixture("/media/late-source-buffer.mp4")));
            server.routeFixed("/mse", TestHttpServer.Response.html("<style>body{margin:0}video{width:64px;height:48px;display:block}</style>"
                    + "<video id=v></video><script>const v=document.getElementById('v'),s=new MediaSource();"
                    + "v.onerror=()=>document.title='media error '+v.error.code;"
                    + "s.onsourceopen=()=>{document.title='sourceopen';const b=s.addSourceBuffer('video/webm; codecs=vp8');"
                    + "b.onupdateend=()=>document.title=v.error?'media error '+v.error.code:'buffered '+b.buffered.length;"
                    + "fetch('/mse.webm').then(r=>r.arrayBuffer()).then(x=>b.appendBuffer(x)).catch(e=>document.title=e.name);};"
                    + "v.onloadeddata=()=>{document.title='loaded';v.currentTime=.31;};"
                    + "v.onseeked=()=>document.title=[s.readyState,v.videoTracks.length,v.videoTracks.selectedIndex].join(':');"
                    + "v.audioTracks.onaddtrack=()=>document.title=[s.readyState,v.videoTracks.selectedIndex,v.audioTracks.length].join(':');"
                    + "onmessage=e=>{if(e.data==='select'){v.videoTracks[1].selected=true;}else{const a=s.addSourceBuffer('audio/mp4; codecs=fLaC');"
                    + "fetch('/mse.mp4').then(r=>r.arrayBuffer()).then(x=>a.appendBuffer(x));}};v.src=URL.createObjectURL(s);</script>"));
            server.start();
            panel.setVideoModuleEnabled(true);
            panel.setPage(server.url("/mse"));
            title(panel, "open:2:0");
            awaitTrackColor(panel, 16, "red MediaSource track before end");
            panel.postMessage("select");
            awaitTrackColor(panel, 0, "blue MediaSource track before end");
            panel.postMessage("audio");
            title(panel, "open:1:1");
            awaitTrackColor(panel, 0, "independent audio buffer preserves paused video selection");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Loads and paints a DASH WebM representation through the optional video module. / 선택 영상 모듈로 DASH WebM 표현을 읽고 그린다. */
    public void testDashWebmFrames() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            byte[] bytes = videoFixture("/media/selectable-vp8.webm");
            MediaSegments parser = MediaSegments.create(true);
            List<MediaSegments.Segment> pieces = parser.append(bytes);
            pieces.addAll(parser.end());
            int init = pieces.get(0).length();
            double end = pieces.get(pieces.size() - 1).endTimestamp;
            server.routeFixed("/init.webm", new TestHttpServer.Response(200).bytes("video/webm", Arrays.copyOf(bytes, init)));
            server.routeFixed("/sample.webm", new TestHttpServer.Response(200).bytes("video/webm", Arrays.copyOfRange(bytes, init, bytes.length)));
            server.routeFixed("/stream.mpd", new TestHttpServer.Response(200).text("application/dash+xml",
                    "<MPD xmlns='urn:mpeg:dash:schema:mpd:2011' mediaPresentationDuration='PT" + end + "S'><Period>"
                    + "<AdaptationSet mimeType='video/webm' codecs='vp8'><SegmentList timescale='1000' duration='" + Math.round(end * 1000)
                    + "'><Initialization sourceURL='init.webm'/><SegmentURL media='sample.webm'/></SegmentList>"
                    + "<Representation id='image' bandwidth='100000'/></AdaptationSet></Period></MPD>"));
            server.routeFixed("/dash", TestHttpServer.Response.html("<style>body{margin:0}video{width:64px;height:48px;display:block}</style>"
                    + "<video id=v></video><script>const v=document.getElementById('v');"
                    + "v.onerror=()=>document.title='error:'+v.error.message;v.onloadeddata=()=>{v.currentTime=.31;};"
                    + "v.onseeked=()=>document.title=v.videoTracks.length+':'+v.videoTracks.selectedIndex;"
                    + "v.src='/stream.mpd';</script>"));
            server.start();
            panel.setVideoModuleEnabled(true);
            panel.setPage(server.url("/dash"));
            title(panel, "2:0");
            awaitTrackColor(panel, 16, "red selected video reaches the DASH media element");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Decodes actual VP9 and AV1 WebM streams through MediaSource. / 실제 VP9와 AV1 WebM을 MediaSource로 복호한다.
     * @throws Exception if the local server or video source fails / 로컬 서버 또는 영상 소스가 실패하면 */
    public void testMediaSourceVp9AndAv1Frames() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String[][] inputs = { { "vp9-hidden", "vp9", "80x64" }, { "av1-hidden", "av01.0.04M.08", "64x48" } };
            for (String[] input : inputs) { // 기존 독립 영상 표본을 스트리밍 응답으로 제공한다.
                String path = "/media/" + input[0] + ".webm";
                server.routeFixed(path, new TestHttpServer.Response(200).bytes("video/webm", videoFixture(path)));
                server.routeFixed("/" + input[0], TestHttpServer.Response.html("<style>body{margin:0}video{width:96px;height:72px;display:block}</style>"
                        + "<video id=v></video><script>const v=document.getElementById('v'),s=new MediaSource();"
                        + "v.onerror=()=>document.title='media error '+v.error.code;"
                        + "s.onsourceopen=()=>{const b=s.addSourceBuffer('video/webm;codecs=" + input[1] + "');"
                        + "b.onupdateend=()=>s.endOfStream();fetch('" + path + "').then(r=>r.arrayBuffer()).then(x=>b.appendBuffer(x));};"
                        + "v.onloadeddata=()=>document.title=v.videoWidth+'x'+v.videoHeight;v.src=URL.createObjectURL(s);</script>"));
            }
            server.start();
            panel.setVideoModuleEnabled(true);
            for (String[] input : inputs) { // 두 코덱 모두 실제 미디어 태스크를 거쳐 첫 화면을 그린다.
                panel.setPage(server.url("/" + input[0]));
                title(panel, input[2]);
                awaitVideoPaint(panel);
            }
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Waits until a saturated test color is displayed in the media element. / 미디어 요소에 채도가 높은 시험 색이 표시될 때까지 기다린다.
     * @param panel browser panel / 브라우저 패널
     * @param channel bit shift of the expected channel / 기대 색 채널의 비트 이동
     * @param message expectation on timeout / 시간 초과 시 기대 결과
     * @throws Exception if Swing drawing fails / Swing 그리기가 실패하면 */
    private static void awaitTrackColor(SwingWebPanel panel, int channel, String message) throws Exception {
        long end = System.nanoTime() + 6000000000L;
        int pixel;
        do { // 복호기 스레드가 현재 선택한 트랙의 화면을 EDT에 게시할 시간을 준다.
            pixel = paint(panel).getRGB(28, 16);
            int primary = (pixel >>> channel) & 255;
            int other = (pixel >>> (16 - channel)) & 255;
            if (primary >= 190 && other <= 40 && ((pixel >>> 8) & 255) <= 40) {
                return;
            }
            Thread.sleep(20);
        } while (System.nanoTime() < end);
        throw new AssertionError(message + ": last pixel " + Integer.toHexString(pixel));
    }

    /** Plays and pauses a video on the silent clock without opening a Java Sound line.
     * Java Sound 라인을 열지 않고 무음 시계로 영상을 재생하고 일시정지한다.
     * @throws Exception on failure / 실패 시
     */
    public void testVideoOnlyClock() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setVideoModuleEnabled(true);
            panel.setContent("<video id=v src='classpath://media/av1-hidden.webm'></video>"
                    + "<script>var v=document.getElementById('v'),p=-1;"
                    + "v.onloadeddata=function(){v.play();};"
                    + "v.ontimeupdate=function(){if(p<0&&v.currentTime>0.12){v.pause();p=v.currentTime;"
                    + "setTimeout(function(){document.title=(v.paused&&Math.abs(p-v.currentTime)<0.02)?'paused':'moved';},100);}};"
                    + "v.onerror=function(){document.title='error';};</script>", "text/html");
            title(panel, "paused");
        } finally {
            panel.dispose();
        }
    }

    /** Chooses a typed 10-bit SDR source, plays it, seeks while paused and paints the reference pixel.
     * 10비트 SDR 형식의 소스를 선택해 재생하고 일시정지한 상태에서 탐색해 기준 화소를 그린다.
     * @throws Exception on media, script or EDT failure / 미디어, 스크립트 또는 EDT 실패 시 */
    public void testMainTenBitSourcePlaybackAndSeek() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setVideoModuleEnabled(true);
            panel.setContent("<style>body{margin:0}video{width:64px;height:48px;display:block}</style>"
                    + "<video id=v><source src='classpath://media/av1-main10-hdr.webm' type='video/webm;codecs=av01.0.01M.10.0.110.09.16.09.0'>"
                    + "<source src='classpath://media/av1-main10.webm' type='video/webm;codecs=av01.0.01M.10'>"
                    + "<source src='classpath://media/av1-hidden.webm' type='video/webm;codecs=av01'></video>"
                    + "<script>var v=document.getElementById('v'),advanced=false;"
                    + "v.onloadeddata=function(){v.play().catch(function(e){document.title=e.name;});};"
                    + "v.ontimeupdate=function(){if(!advanced&&v.currentTime>0.12){advanced=true;v.pause();v.currentTime=0.95;}};"
                    + "v.onseeked=function(){document.title=v.currentSrc+':'+v.videoWidth+'x'+v.videoHeight+':'+v.currentTime+':'+v.paused"
                    + "+':'+v.canPlayType('video/webm;codecs=av01.0.01M.10.0.110.01.01.01.0')"
                    + "+':'+v.canPlayType('video/webm;codecs=av01.0.01M.10.0.110.09.16.09.0');};"
                    + "v.onerror=function(){document.title='error';};</script>", "text/html");
            title(panel, "classpath://media/av1-main10.webm:64x48:0.95:true:probably:");
            long until = System.nanoTime() + 8000000000L;
            int color;
            // 0.9초의 참조 화면이 게시될 때까지 실제 Swing 화소를 확인한다.
            do {
                color = paint(panel).getRGB(12, 16) & 0xffffff;
                if (color == 0x2e0026) {
                    break;
                }
                Thread.sleep(20);
            } while (System.nanoTime() < until);
            Check.equal(0x2e0026, color, "the 10-bit frame selected after the seek reached Swing painting");
        } finally {
            panel.dispose();
        }
    }

    /** Loads a direct WebM URL with scripts disabled. / 스크립트를 비활성화하고 WebM URL을 직접 연다.
     * @throws Exception on failure / 실패 시
     */
    public void testUnscriptedDirectPage() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setJavascriptEnabled(false);
            panel.setVideoModuleEnabled(true);
            String url = "classpath://media/av1-hidden.webm";
            panel.setPage(url);
            long until = System.nanoTime() + 8000000000L;
            int sample = -1;
            while (System.nanoTime() < until) { // 스크립트 없는 직접 탐색과 첫 화면이 준비될 때까지 기다린다.
                if (url.equals(panel.getPage())) {
                    BufferedImage image = paint(panel);
                    // 300×150 기본 영상은 종횡비를 유지하므로 왼쪽 검정 여백 뒤의 화소를 본다.
                    sample = image.getRGB(95, 30) & 0xffffff;
                    if (sample != 0 && sample != 0xffffff && sample == (sample & 0xff) * 0x10101) {
                        break;
                    }
                }
                Thread.sleep(20);
            }
            Check.equal(url, panel.getPage(), "direct URL");
            Check.isTrue(sample > 0 && sample != 0xffffff && sample == (sample & 0xff) * 0x10101, "video picture without script");
        } finally {
            panel.dispose();
        }
    }

    /** Clears a 4:4:4 VP9 candidate and loads the following AV1 candidate.
     * 4:4:4 VP9 후보를 건너뛰고 그 다음 AV1 후보를 로드한다.
     * @throws Exception on failure / 실패 시
     */
    public void testSourceFallback() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setVideoModuleEnabled(true);
            panel.setContent("<video id=v><source src='classpath://media/vp9-profile1.webm'>"
                    + "<source src='classpath://media/av1-hidden.webm' type='video/webm;codecs=av01'></video>"
                    + "<script>var v=document.getElementById('v');v.onloadeddata=function(){document.title=v.currentSrc;};"
                    + "v.onerror=function(){document.title='error';};</script>", "text/html");
            title(panel, "classpath://media/av1-hidden.webm");
        } finally {
            panel.dispose();
        }
    }

    /** Draws a lossless VP9 WebM frame and seeks to an independent picture.
     * 무손실 VP9 WebM을 그리고 독립 화면으로 탐색한다.
     * @throws Exception on failure / 실패 시
     */
    public void testLosslessVp9SwingSeek() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setVideoModuleEnabled(true);
            panel.setContent("<style>body{margin:0}video{width:48px;height:32px;display:block}</style>"
                    + "<video id=v><source src='classpath://media/vp9-lossless.webm' type='video/webm;codecs=vp09.00.10.08'></video>"
                    + "<script>var v=document.getElementById('v');"
                    + "v.onloadeddata=function(){v.currentTime=0.34;};"
                    + "v.onseeked=function(){document.title=v.videoWidth+'x'+v.videoHeight+':'+v.currentTime+':'+v.paused"
                    + "+':'+v.canPlayType('video/webm;codecs=vp09.02.10.10');};"
                    + "v.onerror=function(){document.title='error';};</script>", "text/html");
            title(panel, "48x32:0.34:true:maybe");
            BufferedImage image = paint(panel);
            Check.isTrue(image.getRGB(14, 12) != image.getRGB(30, 12), "the VP9 picture reached the renderer");
        } finally {
            panel.dispose();
        }
    }

    /** Selects and plays both Profile 2 depths, then compares a frame reached by backward seeking in Swing.
     * 두 Profile 2 깊이로 재생한 뒤 역방향 탐색으로 도달한 Swing 화면을 대조한다.
     * @throws Exception on media, script or EDT failure / 미디어, 스크립트 또는 EDT 실패 시 */
    public void testProfileTwoSourcesPlaybackAndSeeks() throws Exception {
        checkProfileTwoSwing(10, 0x230044);
        checkProfileTwoSwing(12, 0x220041);
    }

    /** Plays one typed high-bit-depth WebM and checks the sampled RGB after two seeks.
     * 형식을 지정한 고비트 깊이 WebM을 재생해 두 번의 탐색 뒤 RGB 표본을 확인한다.
     * @param depth sample depth, 10 or 12 / 표본 깊이 10 또는 12
     * @param expectedRgb reference color at the final timestamp / 최종 시각의 기준 색
     * @throws Exception on media, script or EDT failure / 미디어, 스크립트 또는 EDT 실패 시 */
    private static void checkProfileTwoSwing(int depth, int expectedRgb) throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String url = "classpath://media/vp9-profile2-hidden-" + depth + ".webm";
            String mime = "video/webm;codecs=vp09.02.10." + depth;
            panel.setVideoModuleEnabled(true);
            panel.setContent("<style>body{margin:0}video{width:80px;height:64px;display:block}</style>"
                    + "<video id=v><source src='classpath://media/vp9-profile1.webm'><source src='" + url + "' type='" + mime + "'></video>"
                    + "<script>var v=document.getElementById('v'),step=0;"
                    + "v.onloadeddata=function(){v.play().catch(function(e){document.title=e.name;});};"
                    + "v.ontimeupdate=function(){if(step===0&&v.currentTime>0.12){step=1;v.pause();v.currentTime=3.2;}};"
                    + "v.onseeked=function(){if(step===1){step=2;v.currentTime=0.95;return;}"
                    + "document.title=v.currentSrc+':'+v.videoWidth+'x'+v.videoHeight+':'+v.currentTime+':'+v.paused"
                    + "+':'+v.canPlayType('" + mime + ".01.01.01.01.00')"
                    + "+':'+v.canPlayType('" + mime + ".01.09.16.09.00')"
                    + "+':'+v.canPlayType('video/webm;codecs=vp09.02.10.08');};"
                    + "v.onerror=function(){document.title='error';};</script>", "text/html");
            title(panel, url + ":80x64:0.95:true:maybe::");
            long until = System.nanoTime() + 8000000000L;
            int color;
            // 이전 키 구간으로 이동한 실제 화소가 Swing에 게시될 때까지 확인한다.
            do {
                color = paint(panel).getRGB(22, 25) & 0xffffff;
                if (color == expectedRgb) {
                    break;
                }
                Thread.sleep(20);
            } while (System.nanoTime() < until);
            Check.equal(expectedRgb, color, "the Profile 2 frame after a backward seek reached Swing painting");
        } finally {
            panel.dispose();
        }
    }

    /** Draws a lossy VP9 key picture after seeking across a superblock boundary.
     * 슈퍼블록 경계가 있는 손실 VP9 키 화면을 탐색 후 그린다.
     * @throws Exception on failure / 실패 시
     */
    public void testLossyVp9SwingSeek() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setVideoModuleEnabled(true);
            panel.setContent("<style>body{margin:0}video{width:82px;height:70px;display:block}</style>"
                    + "<video id=v src='classpath://media/vp9-filter-odd-grid.webm'></video>"
                    + "<script>var v=document.getElementById('v');v.onloadeddata=function(){v.currentTime=0.17;};"
                    + "v.onseeked=function(){document.title=v.videoWidth+'x'+v.videoHeight+':'+v.currentTime;};"
                    + "v.onerror=function(){document.title='error';};</script>", "text/html");
            title(panel, "82x70:0.17");
            BufferedImage image = paint(panel);
            Check.isTrue(image.getRGB(30, 12) != image.getRGB(70, 12), "deblocked VP9 picture reached the renderer");
        } finally {
            panel.dispose();
        }
    }

    /** Seeks into both GOPs of VP9 with hidden reference frames and checks Swing painting. / 숨은 참조가 있는 VP9의 두 키 구간을 탐색하고 Swing 렌더링을 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testInterVp9SwingSeeks() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setVideoModuleEnabled(true);
            panel.setContent("<style>body{margin:0}video{width:80px;height:64px;display:block}</style>"
                    + "<video id=v src='classpath://media/vp9-hidden.webm'></video>"
                    + "<script>var v=document.getElementById('v'),seeks=0;"
                    + "v.onloadeddata=function(){v.currentTime=3.2;};"
                    + "v.onseeked=function(){if(++seeks===1){v.currentTime=1.8;}"
                    + "else{document.title=v.videoWidth+'x'+v.videoHeight+':'+v.currentTime+':'+v.paused;}};"
                    + "v.onerror=function(){document.title='error';};</script>", "text/html");
            title(panel, "80x64:1.8:true");
            BufferedImage image = paint(panel);
            Check.isTrue(image.getRGB(10, 10) != image.getRGB(56, 20), "an inter picture reached the renderer after seeking backwards");
        } finally {
            panel.dispose();
        }
    }

    /** Plays typed VP8 with module opt-in and checks the color after a backward seek. / 모듈을 켜 VP8을 선택하고 역방향 탐색 뒤 색을 확인한다.
     * @throws Exception on media or Swing failure / 미디어 또는 Swing 실패 시 발생 */
    public void testVp8SwingCapabilityAndBackwardSeek() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String clip = "classpath://media/vp8-motion-opus.webm";
            panel.setContent("<video id=v src='" + clip + "'></video>"
                    + "<script>var v=document.getElementById('v');v.play().catch(function(e){"
                    + "document.title=v.canPlayType('video/webm;codecs=vp8')+':'+e.name;});</script>", "text/html");
            title(panel, ":NotSupportedError");
            panel.setVideoModuleEnabled(true);
            panel.setContent("<style>body{margin:0}video{width:96px;height:70px;display:block}</style>"
                    + "<video id=v><source src='classpath://media/vp8-resize.webm' type='video/webm;codecs=vp8.9'>"
                    + "<source src='" + clip + "' type='video/webm;codecs=vp8.0,opus'></video>"
                    + "<script>var v=document.getElementById('v'),seeks=0;v.onloadeddata=function(){v.currentTime=0.85;};"
                    + "v.onseeked=function(){if(++seeks===1){v.currentTime=0.35;return;}"
                    + "document.title=v.currentSrc+':'+v.videoWidth+'x'+v.videoHeight+':'+v.currentTime+':'+v.paused"
                    + "+':'+v.canPlayType('video/webm;codecs=vp8')+':'+v.canPlayType('video/webm;codecs=vp8.0,opus');};"
                    + "v.onerror=function(){document.title='error';};</script>", "text/html");
            title(panel, clip + ":96x70:0.35:true:probably:probably");
            long until = System.nanoTime() + 8000000000L;
            int pixel;
            do { // 독립 복호 표본 Y=58, Cb=102, Cr=117의 BT.709 RGB가 게시될 때까지 확인한다.
                pixel = paint(panel).getRGB(22, 25) & 0xffffff;
                if (pixel == 0x1d3c00) {
                    break;
                }
                Thread.sleep(20);
            } while (System.nanoTime() < until);
            Check.equal(0x1d3c00, pixel, "VP8 interframe and its track's BT.709 color reach Swing");
        } finally {
            panel.dispose();
        }
    }

    /** Plays a combined AV1 and Opus file through the browser's audio-output hook.
     * 브라우저의 오디오 출력 훅을 통해 AV1과 Opus가 들어 있는 영상을 재생한다.
     * @throws Exception on failure / 실패 시
     */
    public void testAudioClockAndDisposal() throws Exception {
        checkAudioClockAndDisposal("av1-seek", 64);
    }

    /** Plays VP9 with Opus and checks that the shared clock completes and releases the output. / VP9과 Opus를 재생해 공유 시계 완료와 출력 해제를 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testVp9AudioClockAndDisposal() throws Exception {
        checkAudioClockAndDisposal("vp9-seek-opus", 64);
    }

    /** Plays VP8 and Opus through the shared media clock and closes its output. / 공유 시계로 VP8·Opus를 재생하고 출력을 닫는다.
     * @throws Exception on media or Swing failure / 미디어 또는 Swing 실패 시 발생 */
    public void testVp8AudioClockAndDisposal() throws Exception {
        checkAudioClockAndDisposal("vp8-motion-opus", 96);
    }

    /** Verifies playback with audio for a complete fixture. / 시험용 클립의 오디오 동반 재생을 검증한다.
     * @param name fixture basename / 시험 자료의 기본 파일명
     * @param width intrinsic video width / 영상의 고유 너비
     * @throws Exception on failure / 실패 시
     */
    private static void checkAudioClockAndDisposal(String name, int width) throws Exception {
        final RecordingOutput recording = new RecordingOutput();
        SwingWebPanel panel = new SwingWebPanel() {
            protected AudioOutputFactory createAudioOutputFactory() {
                return new AudioOutputFactory() {
                    public AudioOutput open(int rate, int channels) {
                        return recording;
                    }
                };
            }
        };
        try {
            panel.setVideoModuleEnabled(true);
            panel.setContent("<video id=v src='classpath://media/" + name + ".webm'></video>"
                    + "<script>var v=document.getElementById('v');"
                    + "v.onloadeddata=function(){v.play();};"
                    + "v.onended=function(){document.title='ended:'+v.videoWidth;};"
                    + "v.onerror=function(){document.title='error';};</script>", "text/html");
            title(panel, "ended:" + width);
            Check.isTrue(recording.nonzero.get() > 1000, "Opus PCM reached the audio output");
            panel.setPage("about:blank");
        } finally {
            panel.dispose();
        }
        Check.isTrue(recording.closed.get() > 0, "closed output");
    }

    /** An immediate test sound device that records non-silent samples. / 무음이 아닌 표본을 기록하며 즉시 소비하는 시험 출력. */
    private static final class RecordingOutput implements AudioOutput {

        /** Number of nonzero PCM bytes. / 0이 아닌 PCM 바이트 수. */
        final AtomicInteger nonzero = new AtomicInteger();
        /** Number of closed outputs. / 닫힌 출력 수. */
        final AtomicInteger closed = new AtomicInteger();

        /** Records the offered PCM. / 제안된 PCM을 기록한다. */
        public int write(byte[] data, int offset, int length) {
            for (int i = offset; i < offset + length; i++) { // 무음 이외의 실제 음성 바이트를 센다.
                if (data[i] != 0) {
                    nonzero.incrementAndGet();
                }
            }
            return length;
        }

        /** Simulates immediate delivery. / 즉시 전달을 흉내 낸다. */
        public long getQueuedFrames() {
            return 0;
        }

        /** Starts the mock device. / 모의 장치를 시작한다. */
        public void start() {
        }

        /** Stops the mock device. / 모의 장치를 멈춘다. */
        public void stop() {
        }

        /** Flushes the mock device. / 모의 장치를 비운다. */
        public void flush() {
        }

        /** Records that the device closed. / 장치가 닫혔음을 기록한다. */
        public void close() {
            closed.incrementAndGet();
        }
    }

    /** Waits for the page script to publish an outcome via its title. / 페이지 스크립트가 제목에 결과를 게시할 때까지 기다린다.
     * @param panel component / 컴포넌트
     * @param expected expected title / 예상 제목
     * @throws InterruptedException if the waiting thread is interrupted / 대기가 인터럽트되면
     */
    private static void title(SwingWebPanel panel, String expected) throws InterruptedException {
        long until = System.nanoTime() + 8000000000L;
        while (System.nanoTime() < until && !expected.equals(panel.getTitle())) { // 비동기 DOM 결과를 기다린다.
            Thread.sleep(15);
        }
        Check.equal(expected, panel.getTitle(), "page title");
    }

    /** Compares the active external cue with its hidden mode and seeks beyond its end. / 외부 활성 cue의 숨김 모드를 비교하고 끝 이후로 탐색한다.
     * @throws Exception on failure / 실패 시 */
    public void testExternalWebVttCaptionsChangeWithModeAndSeek() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        SwingWebPanel reference = new SwingWebPanel();
        try {
            panel.setVideoModuleEnabled(true);
            reference.setVideoModuleEnabled(true);
            reference.setContent("<style>body{margin:0}video{width:120px;height:80px;display:block}</style>"
                    + "<video id=v src='classpath://media/vp9-seek.webm'></video>"
                    + "<script>var v=document.getElementById('v');v.onloadeddata=function(){document.title='ready';};"
                    + "addEventListener('message',function(){v.currentTime=0.75;});"
                    + "v.onseeked=function(){document.title='seeked';};</script>", "text/html");
            panel.setPage("classpath://media/captions.html");
            title(reference, "ready");
            title(panel, "showing:1");
            BufferedImage bare = awaitVideoPaint(reference);
            awaitVideoPaint(panel);
            BufferedImage shown = awaitCaptionPaint(panel, bare, true, 60, 80);
            Check.equal(0, different(shown, bare, 5, 40), "captions leave the upper frame unchanged");
            panel.postMessage("hidden");
            title(panel, "hidden:1");
            awaitCaptionPaint(panel, bare, false, 60, 80);
            panel.postMessage("showing");
            title(panel, "showing:1");
            awaitCaptionPaint(panel, shown, false, 60, 80);
            reference.postMessage("seek");
            panel.postMessage("seek");
            title(reference, "seeked");
            title(panel, "showing:0");
            BufferedImage after = awaitCaptionPaint(reference, bare, true, 5, 40);
            awaitCaptionPaint(panel, after, false, 5, 80);
        } finally {
            reference.dispose();
            panel.dispose();
        }
    }

    /** Draws a default external caption even when the page script does not run. / 페이지 스크립트가 실행되지 않아도 기본 외부 자막을 그린다.
     * @throws Exception on failure / 실패 시 */
    public void testUnscriptedDefaultWebVttCaptions() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        SwingWebPanel reference = new SwingWebPanel();
        try {
            panel.setJavascriptEnabled(false);
            reference.setJavascriptEnabled(false);
            panel.setVideoModuleEnabled(true);
            reference.setVideoModuleEnabled(true);
            reference.setContent("<style>body{margin:0}video{width:120px;height:80px;display:block}</style>"
                    + "<video src='classpath://media/vp9-seek.webm'></video>", "text/html");
            panel.setPage("classpath://media/captions.html");
            BufferedImage bare = awaitVideoPaint(reference);
            awaitVideoPaint(panel);
            BufferedImage caption = awaitCaptionPaint(panel, bare, true, 34, 48);
            Check.equal(0, different(bare, caption, 5, 30), "same video above the subtitle");
            Check.equal(0, different(bare, caption, 50, 80), "caption stayed above the controls");
            Check.equal("", panel.getTitle(), "author script stayed disabled");
            panel.setPage("about:blank");
            long until = System.nanoTime() + 6000000000L;
            // 빈 문서로 이동한 뒤 영상과 자막이 모두 사라질 때까지 기다린다.
            while (System.nanoTime() < until && (!"about:blank".equals(panel.getPage()) || paint(panel).getRGB(50, 75) != 0xffffffff)) {
                Thread.sleep(20);
            }
            Check.equal("about:blank", panel.getPage(), "navigation left the video");
            Check.equal(0xffffffff, paint(panel).getRGB(50, 75), "new document has no media pixels");
        } finally {
            reference.dispose();
            panel.dispose();
        }
    }

    /** Moves a paused programmatic cue and removes it without changing the video frame. / 같은 일시정지 화면에서 스크립트 cue를 옮기고 제거한다.
     * @throws Exception on failure / 실패 시 */
    public void testEditingAnActiveCaptionRepaintsItsPosition() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setVideoModuleEnabled(true);
            panel.setContent("<style>body{margin:0}video{width:120px;height:80px;display:block}</style>"
                    + "<video id=v controls src='classpath://media/vp9-seek.webm'></video>"
                    + "<script>var v=document.getElementById('v'),t=v.addTextTrack('captions'),c=new VTTCue(0,1,'<u>Caption</u>');"
                    + "t.addCue(c);v.onloadeddata=function(){document.title='ready';};"
                    + "addEventListener('message',function(e){if(e.data==='show'){t.mode='showing';}"
                    + "else if(e.data==='move'){c.snapToLines=false;c.line=10;c.position=10;c.positionAlign='line-left';"
                    + "c.align='left';c.size=40;c.text='<b>Changed</b>';}else{t.removeCue(c);}document.title=e.data;});</script>", "text/html");
            title(panel, "ready");
            BufferedImage baseline = awaitVideoPaint(panel);
            panel.postMessage("show");
            title(panel, "show");
            awaitCaptionPaint(panel, baseline, true, 36, 62);
            panel.postMessage("move");
            title(panel, "move");
            awaitCaptionPaint(panel, baseline, true, 4, 25);
            awaitCaptionPaint(panel, baseline, false, 36, 62);
            panel.postMessage("remove");
            title(panel, "remove");
            awaitCaptionPaint(panel, baseline, false, 4, 25);
        } finally {
            panel.dispose();
        }
    }

    /** Waits for the first picture rather than the initial empty surface. / 초기 빈 영상 영역에서 첫 화면이 그려질 때까지 기다린다.
     * @param panel the component / 컴포넌트
     * @return the displayed frame / 표시 프레임
     * @throws Exception on failure / 실패 시 */
    private static BufferedImage awaitVideoPaint(SwingWebPanel panel) throws Exception {
        long until = System.nanoTime() + 6000000000L;
        BufferedImage image = paint(panel);
        // 영상의 질감이 있는 영역 두 점을 비교해 첫 그림 게시를 찾는다.
        while (image.getRGB(10, 10) == image.getRGB(75, 20) && System.nanoTime() < until) {
            Thread.sleep(20);
            image = paint(panel);
        }
        Check.isTrue(image.getRGB(10, 10) != image.getRGB(75, 20), "first video picture");
        return image;
    }

    /** Waits for a display list reflecting the current caption state. / 현재 자막 상태를 반영한 디스플레이 리스트를 기다린다.
     * @param panel the component / 컴포넌트
     * @param reference the comparison image / 비교 그림
     * @param changed whether pixels should change / 화소가 바뀌어야 하는지 여부
     * @param top first row to inspect / 조사할 첫 행
     * @param bottom exclusive last row / 조사할 마지막 행의 다음 행
     * @return the image that met the condition / 조건에 맞는 그림
     * @throws Exception on failure / 실패 시 */
    private static BufferedImage awaitCaptionPaint(SwingWebPanel panel, BufferedImage reference, boolean changed, int top, int bottom)
            throws Exception {
        long until = System.nanoTime() + 6000000000L;
        BufferedImage result = paint(panel);
        // 화면 명령의 비동기 교체를 기다리면서 지정한 부분의 화소를 비교한다.
        while ((different(reference, result, top, bottom) > 0) != changed && System.nanoTime() < until) {
            Thread.sleep(20);
            result = paint(panel);
        }
        Check.isTrue((different(reference, result, top, bottom) > 0) == changed, "caption paint at y=" + top + "…" + bottom);
        return result;
    }

    /** Counts changed pixels between two paintings. / 두 그림에서 달라진 화소를 센다.
     * @param before the first image / 첫 그림
     * @param after the second image / 두 번째 그림
     * @param top first row / 첫 행
     * @param bottom exclusive last row / 마지막 행의 다음 행
     * @return number of differences / 다른 화소 개수 */
    private static int different(BufferedImage before, BufferedImage after, int top, int bottom) {
        int count = 0;
        // 영상 안쪽의 화소를 행마다 비교한다.
        for (int y = top; y < bottom; y++) {
            // 컨트롤의 가장자리와 패널 바깥은 제외한다.
            for (int x = 12; x < 108; x++) {
                if (before.getRGB(x, y) != after.getRGB(x, y)) {
                    count++;
                }
            }
        }
        return count;
    }

    /** Paints the public component on the EDT. / EDT에서 공개 컴포넌트를 그린다.
     * @param panel the component / 컴포넌트
     * @return painted image / 그린 이미지
     * @throws Exception on EDT error / EDT 오류 시
     */
    private static BufferedImage paint(final SwingWebPanel panel) throws Exception {
        final BufferedImage image = new BufferedImage(130, 90, BufferedImage.TYPE_INT_RGB);
        SwingUtilities.invokeAndWait(new Runnable() {
            public void run() {
                panel.setSize(image.getWidth(), image.getHeight());
                Graphics2D g = image.createGraphics();
                try {
                    panel.paint(g);
                } finally {
                    g.dispose();
                }
            }
        });
        return image;
    }
}
