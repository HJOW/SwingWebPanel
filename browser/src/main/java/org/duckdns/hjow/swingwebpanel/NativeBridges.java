package org.duckdns.hjow.swingwebpanel;

/** Resolves the optional platform provider on the browser class path.
 * 브라우저 클래스 경로에서 선택형 플랫폼 공급자를 찾는다. */
public final class NativeBridges {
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

    /** Opens an allowed hardware target independently of video.
     * 비디오와 독립적으로 허용된 하드웨어 대상을 연다.
     * @param enabled panel preference / 패널 설정
     * @param major ES version / ES 버전
     * @param width pixel width / 화소 너비
     * @param height pixel height / 화소 높이
     * @return initialized target or null / 초기화한 대상 또는 null */
    public static NativeBridgeProvider.Surface openGraphics(boolean enabled, int major, int width, int height) {
        return graphics(find(enabled), major, width, height);
    }

    /** Contains graphics linkage failures within one request. / 그래픽 연결 실패를 요청 하나로 한정한다.
     * @param bridge resolved module / 확인한 모듈
     * @param major ES version / ES 버전
     * @param width pixel width / 화소 너비
     * @param height pixel height / 화소 높이
     * @return hardware target or null / 하드웨어 대상 또는 null */
    static NativeBridgeProvider.Surface graphics(NativeBridgeProvider bridge, int major, int width, int height) {
        try {
            return bridge instanceof NativeBridgeProvider.Graphics
                    ? ((NativeBridgeProvider.Graphics) bridge).openGraphics(major, width, height) : null;
        } catch (RuntimeException ex) {
            return null;
        } catch (LinkageError ex) {
            return null;
        }
    }

    /** Probes only the media service, keeping linkage failures local.
     * 미디어 서비스만 조회하고 연결 실패를 격리한다.
     * @param bridge allowed provider or null / 허용된 공급자 또는 null
     * @return available video provider / 사용 가능한 비디오 공급자 */
    static org.duckdns.hjow.swingwebpanel.media.playback.VideoProvider video(NativeBridgeProvider bridge) {
        try {
            return bridge instanceof NativeBridgeProvider.Video ? ((NativeBridgeProvider.Video) bridge).videoProvider() : null;
        } catch (RuntimeException ex) {
            return null;
        } catch (LinkageError ex) {
            return null;
        }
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
