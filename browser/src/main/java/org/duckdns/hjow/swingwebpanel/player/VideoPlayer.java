package org.duckdns.hjow.swingwebpanel.player;

import org.duckdns.hjow.swingwebpanel.CookieJar;
import org.duckdns.hjow.swingwebpanel.MediaPlayerPanel;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;

/** Plays video from the optional module in a Swing component. / 선택 모듈의 비디오를 Swing 컴포넌트에서 재생한다. */
public class VideoPlayer extends MediaPlayerPanel {
    /** Serialization version. / 직렬화 버전. */
    private static final long serialVersionUID = 1L;

    /** Creates a player with its own cookie storage. / 전용 쿠키 저장소를 가진 재생기를 만든다. */
    public VideoPlayer() {
        this(null);
    }

    /** Creates a player with a host-selected cookie jar. / 호스트가 선택한 쿠키 저장소로 재생기를 만든다.
     * @param jar private or shared cookie jar, or null to create one / 전용 또는 공유 쿠키 저장소. 새로 만들려면 null */
    public VideoPlayer(CookieJar jar) {
        super(jar, true);
    }

    /** Checks whether the optional CPU video module is available. / 선택 CPU 비디오 모듈을 사용할 수 있는지 확인한다.
     * @return true when the provider can be loaded / 공급자를 불러올 수 있으면 true */
    public static boolean isVideoModuleAvailable() {
        return SwingWebPanel.isVideoModuleAvailable();
    }

    /** Enables or disables the module for later sources. / 이후 원본에 사용할 모듈을 켜거나 끈다.
     * @param enabled whether to enable the optional module / 선택 모듈을 켤지 여부
     * @throws IllegalStateException when disposed or enabling an unavailable module / 폐기됐거나 사용할 수 없는 모듈을 켰을 때 */
    public final void setVideoModuleEnabled(boolean enabled) {
        setVideoEnabled(enabled);
    }

    /** Checks whether later sources can use video decoding. / 이후 원본이 비디오 복호를 사용하는지 확인한다.
     * @return true if enabled, false by default and after disposal / 켰으면 true. 기본값과 폐기 뒤에는 false */
    public final boolean isVideoModuleEnabled() {
        return isVideoEnabled();
    }
}
