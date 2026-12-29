package org.duckdns.hjow.swingwebpanel.nativebridge;

import java.io.File;
import java.io.FileInputStream;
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
