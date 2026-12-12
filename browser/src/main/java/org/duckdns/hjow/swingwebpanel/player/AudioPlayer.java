package org.duckdns.hjow.swingwebpanel.player;

import org.duckdns.hjow.swingwebpanel.CookieJar;
import org.duckdns.hjow.swingwebpanel.MediaPlayerPanel;

/** Plays supported audio sources as an independently embeddable Swing component. / 지원 오디오를 재생하는 독립 Swing 컴포넌트다. */
public class AudioPlayer extends MediaPlayerPanel {
    /** Serialization version. / 직렬화 버전. */
    private static final long serialVersionUID = 1L;

    /** Creates a player with its own cookie storage. / 전용 쿠키 저장소를 가진 재생기를 만든다. */
    public AudioPlayer() {
        this(null);
    }

    /** Creates a player using a host-selected cookie jar. / 호스트가 선택한 쿠키 저장소로 재생기를 만든다.
     * @param jar private or shared cookie jar, or null to create one / 전용 또는 공유 쿠키 저장소. 새로 만들려면 null */
    public AudioPlayer(CookieJar jar) {
        super(jar);
    }
}
