package org.duckdns.hjow.swingwebpanel.nativebridge;

import java.io.File;
import java.io.FileInputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.MediaPlayerPanel.State;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.player.VideoPlayer;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.playback.AudioOutputFactory;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies system decoding with generated color fixtures.
 * 생성한 색상 표본으로 시스템 복호를 확인한다. */
public final class WindowsVideoTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public WindowsVideoTest() { }

    /** Finds test data and checks JNI availability. / 시험 자료와 JNI 가용성을 확인한다.
     * @param name file name / 파일 이름
     * @return local sample / 지역 표본 */
    private static File fixture(String name) {
        File file = new File("build/fixtures", name);
        if (!System.getProperty("os.name").startsWith("Windows ") || !file.isFile()) {
            Check.skip("Run nativebridge/fixtures.bat on Windows first");
        }
        Check.isNull(new SystemBridge().initialize(), "JNI ready");
        return file;
    }

    /** Checks return status. / 반환 코드를 확인한다.
     * @param status HRESULT value / 시스템 코드 */
    private static void success(int status) {
        Check.equal(0, status, "HRESULT " + Integer.toHexString(status));
    }

    /** Reads a frame and checks its center. / 화면을 읽고 가운데 화소를 확인한다.
     * @param time presentation time / 표시 시각
     * @param red true for the first second / 첫 1초이면 참 */
    private static void picture(long time, boolean red) {
        int[] data = new int[160 * 96];
        success(NativeBridgeLoader.windowsFrame(time, data));
        int color = data[48 * 160 + 80];
        int r = (color >>> 16) & 255;
        int b = color & 255;
        Check.isTrue(red ? r > 220 && b < 30 : b > 220 && r < 30, "RGB " + Integer.toHexString(color));
    }

    /** Finds the loudest signed stereo sample in a time interval.
     * 구간 내 스테레오 음원의 최대 크기 샘플을 찾는다.
     * @param block PCM bytes / PCM 바이트
     * @param offset initial byte / 첫 바이트
     * @param frames sample count / 샘플 수
     * @return index of maximum amplitude / 진폭이 가장 큰 위치 */
    private static int pulse(byte[] block, int offset, int frames) {
        int peak = 0;
        int best = -1;
        // 왼쪽 채널의 리틀 엔디언 샘플을 검사한다.
        for (int i = 0; i < frames; i++) {
            int pos = offset + i * 4;
            int value = Math.abs((block[pos + 1] << 8) | (block[pos] & 255));
            if (value > peak) {
                best = i;
                peak = value;
            }
        }
        Check.isTrue(peak > 1000, "pulse amplitude " + peak);
        return best;
    }

    /** Checks two timed audio pulses and independent picture seeking.
     * 시간축의 두 신호와 독립 영상 탐색을 확인한다.
     * @throws Exception on fixture errors / 표본 오류 시 */
    public void testBridgeWindowsAudio() throws Exception {
        File file = fixture("pulses.mp4");
        long[] meta = new long[5];
        try {
            success(NativeBridgeLoader.windowsOpen(null, file.getAbsolutePath(), meta));
            Check.equal(48000, meta[3], "rate");
            Check.equal(2, meta[4], "channels");
            byte[] pcm = new byte[48000 * 4 + 8];
            success(NativeBridgeLoader.windowsAudio(0, pcm, 4, 4096));
            picture(15500000L, false);
            success(NativeBridgeLoader.windowsAudio(1024, pcm, 4100, 48000 * 4 - 4096));
            int first = pulse(pcm, 4, 48000);
            Check.near(9600, first, 2200, "first pulse");
            success(NativeBridgeLoader.windowsAudio(48000, pcm, 4, 48000 * 4));
            Check.near(first, pulse(pcm, 4, 48000), 4, "second pulse");
            success(NativeBridgeLoader.windowsAudio(4800, pcm, 4, 12000 * 4));
            Check.near(first - 4800, pulse(pcm, 4, 12000), 4, "pulse after reverse seek");
            Check.isTrue(NativeBridgeLoader.windowsAudio(0, pcm, 3, 13) < 0, "unaligned");
            Check.isTrue(NativeBridgeLoader.windowsAudio(0, pcm, pcm.length - 1, 4) < 0, "bounds");
        } finally {
            NativeBridgeLoader.windowsClose();
        }
    }

    /** Verifies that queries combine container, profile and audio support.
     * 컨테이너, 프로파일과 음성을 함께 판정하는지 확인한다. */
    public void testBridgeVideoDeclarations() {
        SystemVideoProvider h264 = new SystemVideoProvider(SystemVideoProvider.AVC);
        Check.equal("maybe", h264.canPlayType("video/mp4; codecs=avc1.42E01E"), "AVC");
        Check.equal("", h264.canPlayType("video/mp4; codecs=avc1.ff001f"), "unknown profile");
        Check.equal("", h264.canPlayType("video/mp4; codecs=\"avc1.64001f,mp4a.40.2\""), "missing audio");
        Check.equal("", h264.canPlayType("video/webm; codecs=avc1.42e01e"), "wrong container");
        Check.equal("", h264.canPlayType("video/mp4; codecs=hvc1.1.6.L93.B0"), "missing HEVC");
        SystemVideoProvider hevc = new SystemVideoProvider(SystemVideoProvider.HEVC | SystemVideoProvider.AAC);
        Check.equal("maybe", hevc.canPlayType("video/mp4; codecs=\"hvc1.1.6.L93.B0,mp4a.40.2\""), "HEVC and AAC");
        Check.equal("", hevc.canPlayType("video/mp4; codecs=mp4a.40.2"), "no declared video");
        Check.equal("", hevc.canPlayType("video/webm"), "no WebM decoders");
    }

    /** Exercises HTML media and the standalone player against the same local HTTP fixture.
     * 같은 지역 HTTP 표본으로 HTML 미디어와 독립 플레이어를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWindowsPanel() throws Exception {
        exerciseComponents(fixture("colors.mp4"), "video/mp4", "/movie.mp4");
    }

    /** Loads the same file through both public components. / 같은 파일을 두 공개 컴포넌트에서 불러온다.
     * @param file test data / 시험 파일
     * @param type server MIME type / 서버 MIME 형식
     * @param path local server path / 지역 서버 경로
     * @throws Exception on failure / 실패 시 */
    static void exerciseComponents(File file, String type, String path) throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        VideoPlayer player = new VideoPlayer();
        try {
            byte[] data = NativeLibraryImage.read(new FileInputStream(file));
            server.routeFixed(path, new TestHttpServer.Response(200).bytes(type, data));
            server.start();
            String url = server.url(path);
            Check.isTrue(SwingWebPanel.isVideoModuleAvailable(), "registered system video");
            panel.setVideoModuleEnabled(true);
            panel.setContent("<video id=v><source src='" + url + "' type='" + type + "'></video>"
                    + "<script>var v=document.getElementById('v');v.onloadeddata=function(){v.currentTime=1.5};"
                    + "v.onseeked=function(){document.title=v.videoWidth+'x'+v.videoHeight};"
                    + "v.onerror=function(){document.title='error'}</script>", "text/html");
            long end = System.currentTimeMillis() + 8000;
            // 메타데이터와 영상 탐색이 모두 완료되기를 기다린다.
            while (!"160x96".equals(panel.getTitle()) && !"error".equals(panel.getTitle()) && System.currentTimeMillis() < end) {
                Thread.sleep(20);
            }
            Check.equal("160x96", panel.getTitle(), "HTML source and seek, requests=" + server.count(path)
                    + " progress=" + panel.getProgress() + " status=" + panel.getStatusText());
            Check.equal(1, server.count(path), "no native URL request");
            player.setVideoModuleEnabled(true);
            player.setSource(url);
            await(player, State.READY);
            Check.near(2.0, player.getDuration(), 0.05, "player duration");
            player.seek(1.25);
            player.play();
            await(player, State.PLAYING);
            player.pause();
            await(player, State.PAUSED);
            Check.isTrue(player.getPosition() >= 1.2, "player sought");
            Check.equal(2, server.count(path), "one request per component");
            panel.clean();
            Check.isTrue(panel.isVideoModuleEnabled(), "clean keeps settings");
        } finally {
            player.dispose();
            panel.disposeKeepingStorage();
            server.stop();
        }
    }

    /** Waits for a state change. / 상태 변경을 기다린다.
     * @param player standalone player / 독립 플레이어
     * @param state expected state / 기대 상태
     * @throws Exception on interruption / 대기 중단 시 */
    private static void await(VideoPlayer player, State state) throws Exception {
        long end = System.currentTimeMillis() + 5000;
        // 오류가 발생하면 즉시 원인을 표시한다.
        while (player.getState() != state && player.getState() != State.ERROR && System.currentTimeMillis() < end) {
            Thread.sleep(10);
        }
        Check.equal(state, player.getState(), "player " + player.getErrorMessage());
    }

    /** Checks muted video timing and device reconnection without a sound card.
     * 사운드 카드 없이 음소거 영상의 시계 진행과 장치 재연결을 확인한다.
     * @throws Exception on test failure / 시험 실패 시 */
    public void testBridgeWindowsMutedVideo() throws Exception {
        File clip = fixture("pulses.mp4");
        TestHttpServer server = new TestHttpServer();
        final java.util.concurrent.atomic.AtomicInteger attempts = new java.util.concurrent.atomic.AtomicInteger();
        SwingWebPanel panel = new SwingWebPanel() {
            /** Simulates a missing device on every attempt. / 매번 장치 부재를 재현한다.
             * @return no audio output / 음성 출력 없음 */
            protected AudioOutputFactory createAudioOutputFactory() {
                attempts.incrementAndGet();
                return null;
            }
        };
        try {
            server.routeFixed("/clip.mp4", new TestHttpServer.Response(200).bytes("video/mp4",
                    NativeLibraryImage.read(new FileInputStream(clip))));
            server.routeFixed("/index.html", TestHttpServer.Response.html("<video id=v></video><canvas id=c></canvas>"
                    + "<script>var v=document.getElementById('v'),ok=false;v.muted=true;"
                    + "v.onerror=function(){document.title=ok?'retried':'early failure'};"
                    + "v.ontimeupdate=function(){if(!ok&&v.currentTime>.05){"
                    + "var p=document.getElementById('c').getContext('2d');p.drawImage(v,0,0);"
                    + "ok=p.getImageData(80,48,1,1).data[0]>200;if(ok)v.muted=false}};"
                    + "v.src='/clip.mp4';v.play()</script>"));
            server.start();
            panel.setVideoModuleEnabled(true);
            panel.setPage(server.url("/index.html"));
            long end = System.currentTimeMillis() + 7000;
            // 음소거 중에 화소를 확인한 뒤 소리를 켜서 다시 실패할 때까지 기다린다.
            while (panel.getTitle().length() == 0 && System.currentTimeMillis() < end) Thread.sleep(20);
            Check.equal("retried", panel.getTitle(), "video advances before unmute");
            Check.equal(2, attempts.get(), "one output retry");
        } finally {
            panel.disposeKeepingStorage();
            server.stop();
        }
    }

    /** Tests an unknown audio sample entry and a truncated movie.
     * 미지원 오디오 표본 항목과 잘린 동영상을 시험한다.
     * @throws Exception on unexpected media errors / 예상하지 않은 미디어 오류 시 */
    public void testBridgeWindowsUnknownAudio() throws Exception {
        byte[] data = NativeLibraryImage.read(new FileInputStream(fixture("pulses.mp4")));
        int entry = new String(data, "ISO-8859-1").lastIndexOf("mp4a");
        Check.isTrue(entry > 0, "audio sample description");
        data[entry] = 'x';
        MediaData unknown = MediaData.of(data);
        try {
            SystemVideoSource source = SystemVideoSource.open(unknown);
            try {
                Check.isFalse(source.hasAudio(), "unknown audio must be silent");
                Check.isTrue((source.frameAt(0).getRGB(80, 48) & 0xff0000) > 0xdc0000, "picture remains available");
            } finally {
                source.close();
            }
        } finally {
            unknown.release();
        }
        MediaData truncated = MediaData.of(java.util.Arrays.copyOf(data, data.length / 2));
        try {
            SystemVideoSource.open(truncated).close();
            Check.fail("truncated movie");
        } catch (MediaException failure) {
            Check.equal(MediaException.Kind.CORRUPT, failure.getKind(), "truncated input: " + failure.getMessage());
        } finally {
            truncated.release();
        }
    }

    /** Compares Main 10 SDR output against the reference RGB streams.
     * Main 10 SDR 출력을 참조 RGB 스트림과 비교한다.
     * @throws Exception on playback failure / 재생 실패 시 */
    public void testBridgeWindowsAv1Color() throws Exception {
        fixture("colors.mp4");
        if ((NativeBridgeLoader.decoderFlags() & SystemVideoProvider.AV1) == 0) Check.skip("AV1 unavailable");
        // 제한 범위와 전체 범위 영상을 각각 확인한다.
        for (String name : new String[] { "av1-main10", "av1-main10-full" }) {
            File dir = new File("../video/src/test/resources/media");
            File file = new File(dir, name + ".webm");
            byte[] reference = NativeLibraryImage.read(new java.util.zip.GZIPInputStream(
                    new FileInputStream(new File(dir, name + ".rgb.gz"))));
            MediaData data = MediaData.of(NativeLibraryImage.read(new FileInputStream(file)));
            try {
                SystemVideoSource source = SystemVideoSource.open(data);
                try {
                    int offset = 0;
                    // 10fps 전 구간에서 시스템 복호 후 변환한 RGB를 모두 대조한다.
                    for (int i = 0; offset < reference.length; i++) {
                        java.awt.image.BufferedImage frame = source.frameAt(i / 10.0 + 0.05);
                        // 표시 순서대로 모든 행을 방문한다.
                        for (int y = 0; y < frame.getHeight(); y++) {
                            // 한 화소를 24비트 정수로 묶어 첫 차이를 찾는다.
                            for (int x = 0; x < frame.getWidth(); x++) {
                                int rgb = ((reference[offset] & 255) << 16) | ((reference[offset + 1] & 255) << 8)
                                        | (reference[offset + 2] & 255);
                                offset += 3;
                                if ((frame.getRGB(x, y) & 0xffffff) != rgb) {
                                    Check.equal(rgb, frame.getRGB(x, y) & 0xffffff, name + " " + i + " " + x + "," + y);
                                }
                            }
                        }
                    }
                } finally {
                    source.close();
                }
            } finally {
                data.release();
            }
        }
    }

    /** Compares installed decoders with generated AVC fixtures and HEVC declarations.
     * 설치된 디코더와 생성한 AVC 표본 및 HEVC 선언의 응답을 비교한다.
     * @throws Exception on fixture errors / 표본 오류 시 */
    public void testBridgeWindowsDeclarations() throws Exception {
        fixture("colors.mp4");
        SystemVideoProvider system = SystemVideoProvider.create();
        Check.notNull(system, "system video");
        int flags = NativeBridgeLoader.decoderFlags();
        String hevc = (flags & SystemVideoProvider.HEVC) == 0 ? "" : "maybe";
        Check.equal(hevc, system.canPlayType("video/mp4; codecs=hvc1.1.6.L93.B0"), "HEVC Main");
        Check.equal(hevc, system.canPlayType("video/mp4; codecs=hev1.2.4.L120.B0"), "HEVC Main 10");
        System.out.println("Windows HEVC flags=" + flags + " response=[" + hevc + "]");
        // 설치된 인코더가 만든 두 표본에서 실제 프로파일과 레벨을 읽는다.
        for (String name : new String[] { "colors.mp4", "pulses.mp4" }) {
            byte[] bytes = NativeLibraryImage.read(new FileInputStream(fixture(name)));
            int index = new String(bytes, "ISO-8859-1").indexOf("avcC");
            Check.isTrue(index >= 0 && index + 8 <= bytes.length && bytes[index + 4] == 1, "fixture avcC");
            StringBuilder codecs = new StringBuilder("avc1.");
            // avcC의 세 바이트를 각각 두 자리 16진수로 선언한다.
            for (int i = index + 5; i <= index + 7; i++)
                codecs.append(Integer.toHexString(256 | (bytes[i] & 255)).substring(1));
            if ("pulses.mp4".equals(name)) codecs.append(",mp4a.40.2");
            String response = system.canPlayType("video/mp4; codecs=\"" + codecs + "\"");
            Check.equal("maybe", response, name);
            MediaData data = MediaData.of(bytes);
            try {
                SystemVideoSource source = SystemVideoSource.open(data);
                try {
                    Check.notNull(source.frameAt(0), name);
                    System.out.println("Windows opened " + name + " " + codecs + " response=" + response);
                } finally {
                    source.close();
                }
            } finally {
                data.release();
            }
        }
    }

    /** Compares system readers against repository WebM fixtures.
     * 저장소의 WebM 자료로 시스템 판독기의 실제 열기 결과를 확인한다.
     * @throws Exception on fixture errors / 표본 오류 시 */
    public void testBridgeWindowsWebmProbe() throws Exception {
        fixture("colors.mp4");
        SystemVideoProvider system = SystemVideoProvider.create();
        Check.notNull(system, "system video");
        int flags = NativeBridgeLoader.decoderFlags();
        // Windows의 코덱 등록과 컨테이너 지원은 다를 수 있어 실제 화면도 요청한다.
        for (String name : new String[] { "selectable-vp8.webm", "vp9-seek.webm", "av1-hidden.webm" }) {
            String codec = name.startsWith("selectable") ? "vp8" : name.startsWith("vp9") ? "vp9" : "av01";
            int bit = "vp8".equals(codec) ? SystemVideoProvider.VP8
                    : "vp9".equals(codec) ? SystemVideoProvider.VP9 : SystemVideoProvider.AV1;
            String response = system.canPlayType("video/webm; codecs=" + codec);
            Check.equal((flags & bit) == 0 ? "" : "maybe", response, name);
            System.out.println("Windows declared " + name + " response=[" + response + "]");
            File file = new File("../video/src/test/resources/media", name);
            byte[] bytes = NativeLibraryImage.read(new FileInputStream(file));
            MediaData data = MediaData.of(bytes);
            try {
                SystemVideoSource source = SystemVideoSource.open(data);
                try {
                    Check.notNull(source.frameAt(0), name);
                    System.out.println("Windows opened " + name);
                } finally {
                    source.close();
                }
            } catch (MediaException failure) {
                Check.equal(MediaException.Kind.UNSUPPORTED_FORMAT, failure.getKind(), name + " " + failure.getMessage());
                System.out.println(name + " " + failure.getKind() + " " + failure.getMessage());
            } finally {
                data.release();
            }
        }
    }

    /** Checks independent workers, silent and PCM clocks and close races.
     * 작업자 분리, 무음과 PCM 시간축, 동시 종료를 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWindowsSources() throws Exception {
        MediaData silent = MediaData.of(NativeLibraryImage.read(new FileInputStream(fixture("colors.mp4"))));
        MediaData sound = MediaData.of(NativeLibraryImage.read(new FileInputStream(fixture("pulses.mp4"))));
        final SystemVideoSource one = SystemVideoSource.open(silent);
        SystemVideoSource two = null;
        try {
            two = SystemVideoSource.open(sound);
            Check.isTrue(two.hasAudio() && !one.hasAudio(), "audio isolation");
            Check.equal(1000, one.getSampleRate(), "silent clock");
            Check.equal(48000, two.getSampleRate(), "audio clock");
            byte[] buffer = new byte[48000];
            one.seekToFrame(one.getFrameCount() - 5);
            Check.equal(10, one.read(buffer, 0, 200), "silent tail");
            Check.equal(-1, one.read(buffer, 0, 200), "end");
            two.seekToFrame(4800);
            Check.equal(buffer.length, two.read(buffer, 0, buffer.length), "PCM length");
            Check.near(4800, pulse(buffer, 0, 12000), 2200, "PCM after seek");
            final CountDownLatch reading = new CountDownLatch(1);
            final Throwable[] failure = new Throwable[1];
            Thread reader = new Thread(new Runnable() {
                public void run() {
                    try {
                        one.frameAt(0);
                        reading.countDown();
                        // 다른 스레드가 닫을 때까지 여러 위치를 번갈아 요청한다.
                        for (int i = 0; i < 100; i++) {
                            one.frameAt(i % 2 == 0 ? 1.5 : 0.1);
                        }
                    } catch (MediaException ex) {
                        if (ex.getKind() != MediaException.Kind.CANCELLED) {
                            failure[0] = ex;
                        }
                    } catch (Throwable ex) {
                        failure[0] = ex;
                    }
                }
            });
            reader.start();
            Check.isTrue(reading.await(5, TimeUnit.SECONDS), "reading started");
            one.close();
            reader.join(5000);
            Check.isFalse(reader.isAlive(), "reader stopped");
            Check.isNull(failure[0], "close race");
            Check.isTrue((two.frameAt(1.5).getRGB(80, 48) & 255) > 220, "other source alive");
            try {
                one.frameAt(0);
                Check.fail("closed reader");
            } catch (MediaException expected) {
                Check.equal(MediaException.Kind.CANCELLED, expected.getKind(), "closed state");
            }
        } finally {
            one.close();
            if (two != null) two.close();
            sound.release();
            silent.release();
        }
        // 시험에서 생성한 전용 작업자가 종료되었는지 확인한다.
        for (Thread thread : Thread.getAllStackTraces().keySet()) {
            Check.isFalse(thread.isAlive() && "swingwebpanel-mf-reader".equals(thread.getName()), "worker leaked");
        }
    }

    /** Tests local streams, backwards seeks, wrong array lengths and repeated close.
     * 지역 스트림과 역방향 탐색, 잘못된 배열 길이와 중복 닫기를 시험한다.
     * @throws Exception on fixture errors / 표본 오류 시 */
    public void testBridgeWindowsPictures() throws Exception {
        File file = fixture("colors.mp4");
        byte[] data = NativeLibraryImage.read(new FileInputStream(file));
        // 같은 표본을 메모리와 파일에서 각각 연다.
        for (boolean memory : new boolean[] { true, false }) {
            long[] meta = new long[5];
            try {
                success(NativeBridgeLoader.windowsOpen(memory ? data : null, memory ? null : file.getAbsolutePath(), meta));
                Check.equal(160, meta[0], "width");
                Check.equal(96, meta[1], "height");
                Check.equal(0, meta[3], "silent track");
                Check.equal(0, meta[4], "silent channels");
                Check.near(2.0, meta[2] / 10000000.0, 0.05, "seconds");
                picture(0, true);
                picture(15000000L, false);
                picture(2000000L, true);
                Check.isTrue(NativeBridgeLoader.windowsFrame(1, new int[2]) < 0, "short array rejected");
            } finally {
                NativeBridgeLoader.windowsClose();
                NativeBridgeLoader.windowsClose();
            }
            Check.isTrue(NativeBridgeLoader.windowsFrame(0, new int[160 * 96]) < 0, "closed");
        }
    }
}
