package org.duckdns.hjow.swingwebpanel.video;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.media.playback.AudioOutput;
import org.duckdns.hjow.swingwebpanel.media.playback.AudioOutputFactory;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Exercises the packaged video module through the public browser component. / 공개 브라우저 컴포넌트에서 배포용 영상 모듈을 검증한다. */
public final class WebmSwingTest {

    /** Creates the suite. / 시험 모음을 만든다. */
    public WebmSwingTest() {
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
                    + "+':'+v.canPlayType('video/webm;codecs=vp9')+':'+v.videoWidth+'x'+v.videoHeight+':'+v.paused;};</script>", "text/html");
            title(panel, "probably:maybe:64x48:true");
            BufferedImage paint = paint(panel);
            Check.isTrue((paint.getRGB(16, 16) & 0xffffff) != (paint.getRGB(24, 16) & 0xffffff), "visible video gradient");
            panel.clean();
            Check.isTrue(panel.isVideoModuleEnabled(), "clean preserves video setting");
        } finally {
            panel.dispose();
        }
        Check.isTrue(!panel.isVideoModuleEnabled(), "dispose clears the observable setting");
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

    /** Clears a high-bit-depth VP9 candidate and loads the following AV1 candidate.
     * 높은 비트 깊이의 VP9 후보를 건너뛰고 그 다음 AV1 후보를 로드한다.
     * @throws Exception on failure / 실패 시
     */
    public void testSourceFallback() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setVideoModuleEnabled(true);
            panel.setContent("<video id=v><source src='classpath://media/vp9-profile2.webm'>"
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
            title(panel, "48x32:0.34:true:");
            BufferedImage image = paint(panel);
            Check.isTrue(image.getRGB(14, 12) != image.getRGB(30, 12), "the VP9 picture reached the renderer");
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

    /** Plays a combined AV1 and Opus file through the browser's audio-output hook.
     * 브라우저의 오디오 출력 훅을 통해 AV1과 Opus가 들어 있는 영상을 재생한다.
     * @throws Exception on failure / 실패 시
     */
    public void testAudioClockAndDisposal() throws Exception {
        checkAudioClockAndDisposal("av1-seek");
    }

    /** Plays VP9 with Opus and checks that the shared clock completes and releases the output. / VP9과 Opus를 재생해 공유 시계 완료와 출력 해제를 확인한다.
     * @throws Exception on failure / 실패 시
     */
    public void testVp9AudioClockAndDisposal() throws Exception {
        checkAudioClockAndDisposal("vp9-seek-opus");
    }

    /** Verifies playback with audio for a complete fixture. / 시험용 클립의 오디오 동반 재생을 검증한다.
     * @param name fixture basename / 시험 자료의 기본 파일명
     * @throws Exception on failure / 실패 시
     */
    private static void checkAudioClockAndDisposal(String name) throws Exception {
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
            title(panel, "ended:64");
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

    /** Cancels a scriptless caption transfer on navigation. / 스크립트 없는 문서의 자막 전송을 페이지 이동 때 취소한다.
     * @throws Exception on failure / 실패 시 */
    public void testUnscriptedCaptionTransferEndsOnNavigation() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch send = new CountDownLatch(1);
        final CountDownLatch disconnected = new CountDownLatch(1);
        try {
            server.start();
            server.routeFixed("/waiting", TestHttpServer.Response.html("<!doctype html><video><track kind=captions default src='/held.vtt'></video>"));
            server.routeFixed("/held.vtt", TestHttpServer.Response.ok("text/vtt", "").streamedBy(new TestHttpServer.Streamer() {
                /** Holds the file open and detects the closed connection. / 파일 전송을 열어 두고 연결이 닫히는지 확인한다.
                 * @param sink the HTTP connection / HTTP 연결
                 * @throws Exception on timeout or interruption / 시간 초과 또는 인터럽트 시 */
                public void produce(TestHttpServer.Sink sink) throws Exception {
                    sink.write("WEBVTT\n\n");
                    started.countDown();
                    if (!send.await(5, TimeUnit.SECONDS)) {
                        return;
                    }
                    byte[] buffer = new byte[32768];
                    try {
                        // 전송을 나누어 소켓이 닫힌 뒤 쓰기 실패를 관측한다.
                        for (int i = 0; i < 32 && sink.isRunning(); i++) {
                            sink.write(buffer, 0, buffer.length);
                            sink.pause(15);
                        }
                    } catch (IOException e) {
                        disconnected.countDown();
                    }
                }
            }));
            panel.setJavascriptEnabled(false);
            panel.setVideoModuleEnabled(true);
            panel.setPage(server.url("/waiting"));
            Check.isTrue(started.await(5, TimeUnit.SECONDS), "default caption request started without a script");
            panel.setPage("about:blank");
            long until = System.nanoTime() + 3000000000L;
            // 이력을 갱신한 뒤 남은 데이터 전송을 시도하도록 한다.
            while (System.nanoTime() < until && !"about:blank".equals(panel.getPage())) {
                Thread.sleep(20);
            }
            send.countDown();
            Check.isTrue(disconnected.await(5, TimeUnit.SECONDS), "leaving the document closed the caption connection");
            Check.equal("about:blank", panel.getPage(), "no late caption update restored the old document");
        } finally {
            send.countDown();
            panel.dispose();
            server.stop();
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
