package org.duckdns.hjow.swingwebpanel;

import java.io.File;
import java.io.FileInputStream;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoEncoder;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoProvider;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoSource;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks discovery with only the bridge installed. / 브리지만 설치한 구성을 확인한다. */
public final class BridgeClasspathTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public BridgeClasspathTest() { }

    /** Reads the AV1 reference when the optional Java video provider is present.
     * 자바 비디오 공급자가 있을 때 AV1 참조 영상을 읽는다.
     * @throws Exception on failure / 실패 시 */
    public void testBridgeWebmFallback() throws Exception {
        if (!SwingWebPanel.isVideoModuleAvailable(false)) {
            Check.skip("Additional video JAR required");
        }
        VideoProvider provider = SwingWebPanel.loadVideoProvider();
        Check.isTrue(provider instanceof LiveVideoEncoder, "live service retained");
        File file = new File("../video/src/test/resources/media/av1-hidden.webm");
        byte[] bytes = new byte[(int) file.length()];
        java.io.DataInputStream input = new java.io.DataInputStream(new FileInputStream(file));
        try {
            input.readFully(bytes);
        } finally {
            input.close();
        }
        MediaData data = MediaData.of(bytes);
        try {
            VideoSource source = provider.open(data);
            try {
                Check.equal(64, source.frameAt(0.125).getWidth(), "AV1 picture");
                System.out.println("AV1 selected " + source.getClass().getName());
            } finally {
                source.close();
            }
        } finally {
            data.release();
        }
    }

    /** Opens a local fixture through the browser's package-level selector.
     * 브라우저 패키지의 공급자 선택을 거쳐 로컬 표본을 연다.
     * @param data test resource / 시험 리소스
     * @return selected source / 선택한 재생 소스
     * @throws Exception on media failure / 미디어 오류 시 */
    public static VideoSource open(MediaData data) throws Exception {
        return SwingWebPanel.loadVideoProvider().open(data);
    }

    /** Loads the service without initializing JNI. / JNI 초기화 없이 서비스를 로드한다. */
    public void testBridgeDiscovery() {
        Check.isNull(NativeBridges.find(false), "disabled");
        String resource = new org.duckdns.hjow.swingwebpanel.nativebridge.SystemBridge().libraryResource();
        Check.equal(Boolean.valueOf(resource != null), Boolean.valueOf(NativeBridges.find(true) != null), "supported process");
    }
}
