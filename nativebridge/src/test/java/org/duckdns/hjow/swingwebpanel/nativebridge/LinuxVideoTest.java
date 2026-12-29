package org.duckdns.hjow.swingwebpanel.nativebridge;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import org.duckdns.hjow.swingwebpanel.testing.Check;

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
