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
}
