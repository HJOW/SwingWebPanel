package org.duckdns.hjow.swingwebpanel;

import java.awt.image.BufferedImage;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoDecoder;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoEncoder;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoProvider;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoProvider;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoSource;
import org.duckdns.hjow.swingwebpanel.media.streaming.AdaptiveFormat;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies media selection in a fresh JVM for each optional classpath.
 * 선택 모듈 구성마다 새 JVM에서 미디어 선택을 검증한다. */
public final class BridgeVideoMatrixTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public BridgeVideoMatrixTest() { }

    /** Exercises live encode and decode through the actual combined provider.
     * 실제 결합 공급자를 거쳐 실시간 부호화와 복호를 시험한다.
     * @param provider selected video provider / 선택 영상 공급자
     * @throws Exception on media failure / 미디어 오류 시 */
    private static void live(LiveVideoEncoder provider) throws Exception {
        BufferedImage picture = new BufferedImage(32, 24, BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = picture.createGraphics();
        try {
            g.setColor(java.awt.Color.RED);
            g.fillRect(0, 0, 32, 24);
        } finally {
            g.dispose();
        }
        LiveVideoDecoder decoder = provider.openVp8Stream();
        try {
            BufferedImage frame = decoder.decode(provider.encodeVp8(picture), true);
            Check.equal(32, frame.getWidth(), "VP8 width");
            Check.equal(24, frame.getHeight(), "VP8 height");
            Check.isTrue(((frame.getRGB(16, 12) >> 16) & 255) > 200, "VP8 red");
        } finally {
            decoder.close();
        }
    }

    /** Checks the installed classpath and the selected route using a known VP8 resource.
     * 설치 구성과 실제 선택 경로를 알려진 VP8 리소스로 검사한다.
     * @throws Exception on service or input failure / 서비스나 입력 오류 시 */
    public void testBridgeVideoMatrix() throws Exception {
        String expected = System.getProperty("swp.test.modules");
        NativeBridgeProvider bridge = NativeBridges.find(true);
        VideoProvider system = NativeBridges.video(bridge);
        boolean cpu = SwingWebPanel.isVideoModuleAvailable(false);
        String actual = (bridge == null ? "" : "native") + (cpu ? "video" : "");
        if (expected != null) Check.equal(expected, actual, "installed modules");
        VideoProvider selected = SwingWebPanel.loadVideoProvider();
        Check.equal(Boolean.valueOf(system != null || cpu), Boolean.valueOf(selected != null), "availability");
        Check.equal(Boolean.valueOf(cpu), Boolean.valueOf(selected instanceof LiveVideoProvider), "live decode");
        Check.equal(Boolean.valueOf(cpu), Boolean.valueOf(selected instanceof LiveVideoEncoder), "live encode");
        if (cpu) live((LiveVideoEncoder)selected);
        String vp8 = "video/webm; codecs=vp8";
        boolean nativeVp8 = system != null && system.canPlayType(vp8).length() > 0;
        Check.equal(Boolean.valueOf(nativeVp8 || cpu), Boolean.valueOf(AdaptiveFormat.DASH.canPlayType(
                "application/dash+xml; codecs=vp8", selected).length() > 0), "DASH VP8");
        Check.equal("", AdaptiveFormat.DASH.canPlayType("application/dash+xml; codecs=avc1.42E01E", selected),
                "MP4 segments unavailable");
        SwingWebPanel panel = new SwingWebPanel();
        try {
            Check.isFalse(panel.isVideoModuleEnabled(), "video initially disabled");
            Check.isTrue(panel.isNativeBridgeEnabled(), "native setting independent");
            if (selected != null) panel.setVideoModuleEnabled(true);
            panel.setNativeBridgeEnabled(false);
            Check.equal(Boolean.valueOf(cpu), Boolean.valueOf(panel.isVideoModuleEnabled()), "CPU fallback");
        } finally {
            panel.dispose();
        }
        if (!nativeVp8 && !cpu) return;
        File file = new File("../video/src/test/resources/media/selectable-vp8.webm");
        byte[] bytes = new byte[(int)file.length()];
        DataInputStream in = new DataInputStream(new FileInputStream(file));
        try {
            in.readFully(bytes);
        } finally {
            in.close();
        }
        MediaData data = MediaData.of(bytes);
        try {
            VideoSource source = selected.open(data);
            try {
                Check.equal(Boolean.valueOf(nativeVp8), Boolean.valueOf(source.getClass().getName().indexOf(".nativebridge.") >= 0),
                        "installed system playback takes precedence");
                Check.notNull(source.frameAt(0.31), "local VP8 frame");
            } finally {
                source.close();
            }
        } finally {
            data.release();
        }
    }
}
