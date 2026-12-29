package org.duckdns.hjow.swingwebpanel.nativebridge;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;

/** Exercises local GStreamer pipelines on Linux.
 * Linux에서 로컬 GStreamer 파이프라인을 시험한다. */
public final class LinuxVideoTest {
    /** Creates the suite. / 시험 모음을 생성한다. */
    public LinuxVideoTest() { }

    /** Finds a local fixture only on supported machines. / 지원 장치에서 로컬 표본을 찾는다.
     * @param name fixture name / 표본 이름
     * @param mask required components / 필요한 요소
     * @return test file / 시험 파일 */
    private static File fixture(String name, int mask) {
        File file = new File("build/fixtures", name);
        int flags = NativeBridgeLoader.decoderFlags();
        if (!"Linux".equals(System.getProperty("os.name")) || (flags & mask) != mask || !file.isFile()) {
            Check.skip("Requires GStreamer and " + name);
        }
        return file;
    }

    /** Checks frame color after seeking. / 탐색 후 영상의 색상을 확인한다.
     * @param time timestamp / 시각
     * @param red expected dominant channel / 빨강 여부 */
    private static void color(long time, boolean red) {
        int[] pixels = new int[160 * 96];
        Check.equal(0, NativeBridgeLoader.linuxFrame(time, pixels), "frame at " + time);
        int value = pixels[48 * 160 + 80];
        int r = (value >>> 16) & 255;
        int b = value & 255;
        Check.isTrue(red ? r > 220 && b < 30 : b > 220 && r < 30, "RGB " + Integer.toHexString(value));
    }

    /** Measures a short interval of the stereo PCM output. / 스테레오 PCM의 짧은 구간을 측정한다.
     * @param frame sample offset / 샘플 위치
     * @return peak amplitude / 최대 진폭 */
    private static int peak(long frame) {
        byte[] block = new byte[480 * 4];
        Check.equal(0, NativeBridgeLoader.linuxAudio(frame, block), "PCM at " + frame);
        int peak = 0;
        // 부호 있는 16비트 샘플의 절댓값을 구한다.
        for (int i = 0; i < block.length; i += 2) {
            int sample = (block[i + 1] << 8) | (block[i] & 255);
            peak = Math.max(peak, Math.abs(sample));
        }
        return peak;
    }

    /** Checks the independent PCM clock, including a seek after the last sample.
     * 마지막 샘플 뒤의 탐색을 포함해 독립 PCM 시계를 확인한다.
     * @throws Exception on fixture error / 표본 오류 시 */
    public void testBridgeLinuxPCM() throws Exception {
        File file = fixture("pulses-vp8.webm", 2048 | 4 | 64);
        long[] meta = new long[5];
        try {
            Check.equal(0, NativeBridgeLoader.linuxOpen(null, file.getAbsolutePath().getBytes("UTF-8"), meta), "open");
            Check.equal(48000, (int)meta[3], "rate");
            Check.equal(2, (int)meta[4], "stereo");
            Check.isTrue(peak(0) < 100, "starts silent");
            Check.isTrue(peak(32000) > 5000, "tone");
            Check.equal(0, NativeBridgeLoader.linuxFrame(15000000L, new int[160 * 96]), "seek picture");
            Check.isTrue(peak(32480) > 5000, "independent audio");
            Check.isTrue(peak(76000) < 100, "ends silent");
            Check.isTrue(peak(95999) < 100, "tail");
            Check.isTrue(peak(36000) > 5000, "reverse seek");
            Check.isTrue(NativeBridgeLoader.linuxAudio(0, new byte[3]) < 0, "unaligned");
        } finally {
            NativeBridgeLoader.linuxClose();
        }
    }

    /** Verifies cancellation and independent audio and video owners.
     * 취소와 영상·음성 소유자 분리를 검증한다.
     * @throws Exception on media failure / 미디어 실패 시 */
    public void testBridgeLinuxClose() throws Exception {
        File file = fixture("pulses-vp8.webm", 2048 | 4 | 64);
        MediaData data = MediaData.of(NativeLibraryImage.read(new FileInputStream(file)));
        final SystemVideoSource first = SystemVideoSource.open(data);
        SystemVideoSource second = null;
        try {
            second = SystemVideoSource.open(data);
            final java.util.concurrent.CountDownLatch started = new java.util.concurrent.CountDownLatch(1);
            final Throwable[] error = new Throwable[1];
            Thread reader = new Thread(new Runnable() {
                public void run() {
                    try {
                        first.frameAt(0);
                        started.countDown();
                        // 동시 종료와 반복 탐색이 겹치게 한다.
                        for (int i = 0; i < 50; i++) first.frameAt(i % 2 == 0 ? 1.5 : 0.1);
                    } catch (MediaException ex) {
                        if (ex.getKind() != MediaException.Kind.CANCELLED) error[0] = ex;
                    } catch (Throwable ex) {
                        error[0] = ex;
                    }
                }
            });
            reader.start();
            Check.isTrue(started.await(5, java.util.concurrent.TimeUnit.SECONDS), "reader started");
            first.close();
            reader.join(5000);
            Check.isFalse(reader.isAlive(), "reader stopped");
            Check.isNull(error[0], "expected cancellation");
            Check.isTrue(second.hasAudio(), "still has audio");
            Check.equal(160, second.frameAt(1.25).getWidth(), "independent pipeline");
            second.seekToFrame(second.getFrameCount() - 1);
            byte[] pcm = new byte[64];
            Check.equal(4, second.read(pcm, 3, 60), "last frame");
            Check.equal(-1, second.read(pcm, 3, 60), "end");
        } finally {
            first.close();
            if (second != null) second.close();
            data.release();
        }
        // 전용 작업 스레드의 종료를 확인한다.
        for (Thread thread : Thread.getAllStackTraces().keySet()) {
            Check.isFalse(thread.isAlive() && "swingwebpanel-gst-reader".equals(thread.getName()), "worker leaked");
        }
    }

    /** Compares registry results with the actual providers and playback.
     * 등록 정보와 실제 공급자 및 재생 결과를 비교한다.
     * @throws Exception on integration failure / 통합 실패 시 */
    public void testBridgeLinuxPanel() throws Exception {
        File file = fixture("colors-vp8.webm", 2048 | 4);
        SystemVideoProvider system = SystemVideoProvider.create();
        Check.notNull(system, "installed");
        Check.equal("maybe", system.canPlayType("video/webm; codecs=vp8"), "VP8");
        int flags = NativeBridgeLoader.decoderFlags();
        if ((flags & 1) == 0) {
            Check.equal("", system.canPlayType("video/mp4; codecs=avc1.42E01E"), "missing AVC");
        }
        if ((flags & 2) == 0) {
            Check.equal("", system.canPlayType("video/mp4; codecs=hvc1.1.6.L93.B0"), "missing HEVC");
        }
        SystemVideoProvider webm = new SystemVideoProvider(2048 | 8);
        Check.equal("", webm.canPlayType("video/mp4; codecs=vp09"), "missing demuxer");
        MediaData data = MediaData.of(NativeLibraryImage.read(new FileInputStream(file)));
        try {
            org.duckdns.hjow.swingwebpanel.media.playback.VideoSource source =
                    org.duckdns.hjow.swingwebpanel.BridgeClasspathTest.open(data);
            try {
                Check.isTrue(source instanceof SystemVideoSource, "system takes precedence");
            } finally {
                source.close();
            }
        } finally {
            data.release();
        }
        WindowsVideoTest.exerciseComponents(file, "video/webm", "/movie.webm");
    }

    /** Checks the missing-decoder case against an actual local MP4 sample.
     * 실제 로컬 MP4로 디코더 부재 판정을 확인한다.
     * @throws Exception on input failure / 입력 오류 시 */
    public void testBridgeLinuxMissingAvc() throws Exception {
        File file = fixture("colors.mp4", 1024 | 4);
        if ((NativeBridgeLoader.decoderFlags() & 1) != 0) Check.skip("AVC decoder present");
        MediaData data = MediaData.of(NativeLibraryImage.read(new FileInputStream(file)));
        try {
            SystemVideoSource.open(data).close();
            Check.fail("Unexpected AVC support");
        } catch (MediaException ex) {
            Check.equal(MediaException.Kind.UNSUPPORTED_FORMAT, ex.getKind(), "missing AVC");
        } finally {
            data.release();
        }
    }

    /** Checks both local file and memory, including repeated reverse seeks.
     * 파일과 메모리 입력으로 반복 역방향 탐색을 확인한다.
     * @throws Exception on fixture failure / 표본 오류 시 */
    public void testBridgeLinuxPictures() throws Exception {
        long[] meta = new long[5];
        // VP8과 VP9 표본은 1초 지점에서 빨강에서 파랑으로 바뀐다.
        for (String codec : new String[] { "vp8", "vp9" }) {
            File file = fixture("colors-" + codec + ".webm", 2048 | ("vp8".equals(codec) ? 4 : 8));
            byte[] bytes = new byte[(int)file.length()];
            DataInputStream input = new DataInputStream(new FileInputStream(file));
            try {
                input.readFully(bytes);
            } finally {
                input.close();
            }
            // 원본을 매번 다시 열고 종료한 뒤 접근이 거부되는지 확인한다.
            for (int i = 0; i < 2; i++) {
                try {
                    Check.equal(0, NativeBridgeLoader.linuxOpen(i == 0 ? bytes : null,
                            i == 1 ? file.getAbsolutePath().getBytes("UTF-8") : null, meta), codec);
                    Check.equal(160, (int)meta[0], "width");
                    Check.equal(96, (int)meta[1], "height");
                    Check.isTrue(Math.abs(meta[2] - 20000000L) < 10000L, "duration " + meta[2]);
                    Check.equal(0, (int)meta[3], "silent");
                    Check.isTrue(NativeBridgeLoader.linuxFrame(0, new int[3]) < 0, "tiny output");
                    color(0, true);
                    color(1000000L, true);
                    color(15000000L, false);
                    color(1000000L, true);
                    color(19800000L, false);
                } finally {
                    NativeBridgeLoader.linuxClose();
                    NativeBridgeLoader.linuxClose();
                }
                Check.isTrue(NativeBridgeLoader.linuxFrame(0, new int[160 * 96]) < 0, "closed");
            }
        }
        Check.isTrue(NativeBridgeLoader.linuxOpen(new byte[12], null, meta) < 0, "unknown input");
        Check.isTrue(NativeBridgeLoader.linuxOpen(null, new byte[] { 47, 0, 65 }, meta) < 0, "embedded NUL");
    }
}
