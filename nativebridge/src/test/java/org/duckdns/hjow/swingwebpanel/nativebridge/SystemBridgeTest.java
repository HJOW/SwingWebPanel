package org.duckdns.hjow.swingwebpanel.nativebridge;

import java.awt.image.BufferedImage;
import java.io.FileInputStream;
import java.io.File;
import java.util.Collections;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.playback.TrackPlayback;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoSource;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests platform selection independently of installed codecs. / 코덱 설치와 무관하게 플랫폼 선택을 시험한다. */
public final class SystemBridgeTest {
    /** Switches a native VP8 track without advancing its clock.
     * 시간축을 바꾸지 않고 시스템 VP8 영상 트랙을 전환한다.
     * @throws Exception on playback failures / 재생 오류 시 */
    public void testBridgeSwitchVideoTracks() throws Exception {
        SystemVideoProvider service = SystemVideoProvider.create();
        if (service == null || service.canPlayType("video/webm; codecs=vp8").length() == 0) {
            Check.skip("VP8 unavailable");
        }
        File file = new File("../video/src/test/resources/media/selectable-vp8.webm");
        MediaData data =
                MediaData.of(NativeLibraryImage.read(new FileInputStream(file)));
        TrackPlayback selection = new TrackPlayback();
        try {
            VideoSource video = service.openTracks(data, selection);
            try {
                Check.equal(2, selection.tracks().size(), "two video tracks");
                // 첫 영상을 다시 선택해 역방향 전환까지 확인한다.
                for (int index : new int[] { 0, 1, 0 }) {
                    selection.choose(Collections.<String>emptySet(), selection.tracks().get(index).id);
                    BufferedImage frame = video.frameAt(0.31);
                    int rgb = frame.getRGB(frame.getWidth() / 2, frame.getHeight() / 2);
                    Check.isTrue(((rgb >> (index == 0 ? 16 : 0)) & 255) > 180, "track " + index + " " + Integer.toHexString(rgb));
                }
                selection.choose(Collections.<String>emptySet(), null);
                Check.isNull(video.frameAt(0.31), "unselected");
            } finally {
                video.close();
            }
        } finally {
            data.release();
        }
    }

    /** Creates the suite. / 시험 모음을 만든다. */
    public SystemBridgeTest() { }

    /** Checks supported targets and exclusions. / 지원 대상과 제외 대상을 확인한다. */
    public void testPlatforms() {
        Check.equal("native/windows-x64/swpbridge.dll", SystemBridge.resource("Windows 10", "amd64"), "win");
        Check.equal("native/windows-arm64/swpbridge.dll", SystemBridge.resource("Windows 11", "aarch64"), "win arm");
        Check.equal("native/linux-x64/libswpbridge.so", SystemBridge.resource("Linux", "x86_64"), "linux");
        Check.equal("native/linux-arm64/libswpbridge.so", SystemBridge.resource("Linux", "ARM64"), "linux arm");
        Check.isNull(SystemBridge.resource("Darwin", "amd64"), "other OS");
        Check.isNull(SystemBridge.resource("Linux", "x86"), "32 bit");
        Check.isNull(SystemBridge.resource("Linux", "../arm64"), "unknown");
    }
}
