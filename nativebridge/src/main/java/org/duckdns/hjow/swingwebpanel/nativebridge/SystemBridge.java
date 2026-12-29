package org.duckdns.hjow.swingwebpanel.nativebridge;

import java.util.Locale;
import org.duckdns.hjow.swingwebpanel.NativeBridgeProvider;

/** Selects packaged libraries by process ABI without initializing JNI.
 * JNI 초기화 전에 프로세스 ABI에 맞는 내장 라이브러리를 선택한다. */
public final class SystemBridge implements NativeBridgeProvider.Video, NativeBridgeProvider.Graphics {
    /** Opens one hardware surface without probing video. / 비디오를 탐색하지 않고 하드웨어 표면 하나를 연다.
     * @param major ES major version / ES 주 버전
     * @param width pixel width / 화소 너비
     * @param height pixel height / 화소 높이
     * @return independent surface or null / 독립 표면 또는 null */
    public Surface openGraphics(int major, int width, int height) {
        // 헤드리스 JVM은 장치에 접근하지 않는다.
        if (java.awt.GraphicsEnvironment.isHeadless() || initialize() != null) return null;
        return SystemGraphics.open(major, width, height);
    }

    /** Caches media discovery only after the first permitted video request.
     * 허용된 비디오 요청이 처음 들어온 뒤에만 미디어 조회 결과를 저장한다. */
    private static final class VideoServices {
        /** Shared stateless provider. / 패널 상태를 보관하지 않는 공통 공급자다. */
        static final SystemVideoProvider INSTANCE = SystemVideoProvider.create();

        /** Prevents construction. / 생성을 막는다. */
        private VideoServices() { }
    }

    /** Returns a provider only when a system decoder is registered.
     * 시스템 디코더가 등록된 경우에만 공급자를 반환한다.
     * @return installed video service or null / 설치된 영상 서비스 또는 null */
    public org.duckdns.hjow.swingwebpanel.media.playback.VideoProvider videoProvider() {
        return VideoServices.INSTANCE;
    }

    /** Creates a provider without loading native code. / 네이티브 로딩 없이 공급자를 만든다. */
    public SystemBridge() { }

    /** Looks up the current JVM target. / 현재 JVM의 대상을 조회한다.
     * @return resource path or null / 자원 경로 또는 null */
    public String libraryResource() {
        return resource(System.getProperty("os.name", ""), System.getProperty("os.arch", ""));
    }

    /** Loads JNI on demand without initializing either optional subsystem.
     * 그래픽과 미디어 초기화 전에 필요할 때만 JNI를 로딩한다.
     * @return null on success or a diagnostic / 성공 시 null 또는 실패 사유 */
    public String initialize() {
        return NativeBridgeLoader.INSTANCE.initialize(libraryResource());
    }

    /** Maps only supported system and architecture names to fixed resource paths.
     * 지원하는 시스템과 아키텍처 이름만 고정 자원 경로에 대응시킨다.
     * @param system operating system / 운영체제
     * @param machine JVM architecture / JVM 아키텍처
     * @return packaged library name or null / 내장 라이브러리 이름 또는 null */
    static String resource(String system, String machine) {
        String arch = machine.toLowerCase(Locale.ENGLISH);
        if ("amd64".equals(arch) || "x86_64".equals(arch)) {
            arch = "x64";
        } else if ("aarch64".equals(arch)) {
            arch = "arm64";
        }
        // 알 수 없는 아키텍처를 자원 이름에 섞지 않는다.
        if (!"x64".equals(arch) && !"arm64".equals(arch)) {
            return null;
        }
        if (system.startsWith("Windows ")) {
            return "native/windows-" + arch + "/swpbridge.dll";
        }
        return "Linux".equals(system) ? "native/linux-" + arch + "/libswpbridge.so" : null;
    }
}
