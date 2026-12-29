package org.duckdns.hjow.swingwebpanel;

/**
 * Optional platform service. Resolve the target without opening a device.
 * 선택 플랫폼 서비스다. 장치를 열기 전에 대상 플랫폼을 확인한다.
 */
public interface NativeBridgeProvider {
    /** Returns the relative library resource name, or null for an unsupported process.
     * 지원하는 프로세스의 라이브러리 자원 상대 이름을 반환한다.
     * @return resource path or null / 자원 경로 또는 미지원 시 null */
    String libraryResource();

    /** Provides system media independently of GPU initialization.
     * GPU 초기화와 독립적인 시스템 미디어를 제공한다. */
    interface Video extends NativeBridgeProvider {
        /** Discovers installed media services, without retaining a panel.
         * 패널을 보관하지 않고 설치된 미디어 서비스를 찾는다.
         * @return provider or null when unavailable / 공급자 또는 미지원 시 null */
        org.duckdns.hjow.swingwebpanel.media.playback.VideoProvider videoProvider();
    }
}
