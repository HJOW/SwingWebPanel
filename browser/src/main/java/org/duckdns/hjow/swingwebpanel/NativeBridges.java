package org.duckdns.hjow.swingwebpanel;

/** Resolves the optional platform provider on the browser class path.
 * 브라우저 클래스 경로에서 선택형 플랫폼 공급자를 찾는다. */
final class NativeBridges {
    /** Provider entry point. / 공급자 진입점이다. */
    private static final String PROVIDER = "org.duckdns.hjow.swingwebpanel.nativebridge.SystemBridge";

    /** Prevents construction. / 생성을 막는다. */
    private NativeBridges() { }

    /** Checks permission before touching the optional class.
     * 선택 클래스에 접근하기 전에 사용 설정을 확인한다.
     * @param enabled panel preference / 패널 사용 설정
     * @return supported provider or null / 지원 공급자 또는 null */
    static NativeBridgeProvider find(boolean enabled) {
        return enabled ? resolve(PROVIDER) : null;
    }

    /** Resolves one implementation, isolating absent or incompatible modules.
     * 구현 하나를 찾고 모듈 누락과 호환 오류를 격리한다.
     * @param name implementation class / 구현 클래스 이름
     * @return supported provider or null / 지원 공급자 또는 null */
    static NativeBridgeProvider resolve(String name) {
        try {
            NativeBridgeProvider bridge = Class.forName(name, false, NativeBridges.class.getClassLoader())
                    .asSubclass(NativeBridgeProvider.class).newInstance();
            return bridge.libraryResource() == null ? null : bridge;
        } catch (Exception ex) {
            return null;
        } catch (LinkageError ex) {
            return null;
        }
    }
}
