package org.duckdns.hjow.swingwebpanel.js;

/**
 * A host object that structured clone can copy through a snapshot, such as a
 * {@code WebAssembly.Module}. The browser's clone machinery knows only this
 * interface, so an optional module can participate without the browser
 * depending on it.
 * <p>
 * 구조적 복제가 스냅샷을 통해 복사할 수 있는 호스트 객체이다. 예:
 * {@code WebAssembly.Module}. 브라우저의 복제기는 이 인터페이스만 알므로 선택
 * 모듈이 브라우저에 의존시키지 않고 참여할 수 있다.
 */
public interface CloneableHostObject {
    /**
     * Creates a snapshot that can be restored in another realm of the same
     * agent cluster.
     * 같은 에이전트 클러스터의 다른 realm 에서 복원할 수 있는 스냅샷을 만든다.
     *
     * @param realm source realm, or null when no realm is available / 원본 realm, 없으면 null
     * @return the snapshot / 스냅샷
     */
    CloneSnapshot createCloneSnapshot(JsRealm realm);
}
