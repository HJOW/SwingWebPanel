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

    /** Provides hardware surfaces independently of media discovery.
     * 미디어 탐색과 독립적으로 하드웨어 표면을 제공한다. */
    interface Graphics extends NativeBridgeProvider {
        /** Opens an isolated drawing target on a verified GPU. / 가속을 확인한 GPU에서 독립 대상을 연다.
         * @param major OpenGL ES major version / OpenGL ES 주 버전
         * @param width pixel width / 화소 너비
         * @param height pixel height / 화소 높이
         * @return target or null / 대상 또는 null */
        Surface openGraphics(int major, int width, int height);
    }

    /** Owns an isolated graphics context. / 독립된 그래픽 컨텍스트를 소유한다. */
    interface Surface {
        /** Clears the active rectangle. / 활성 영역을 지운다.
         * @param r red / 빨강
         * @param g green / 초록
         * @param b blue / 파랑
         * @param a alpha / 알파
         * @return success / 성공 여부 */
        boolean clear(float r, float g, float b, float a);

        /** Updates clipping in bottom-origin coordinates. / 아래를 기준으로 잘림 영역을 갱신한다.
         * @param enabled clip flag / 잘림 여부
         * @param x left offset / 왼쪽 위치
         * @param y bottom offset / 아래 위치
         * @param width rectangle width / 영역 너비
         * @param height rectangle height / 영역 높이
         * @return success / 성공 여부 */
        boolean scissor(boolean enabled, int x, int y, int width, int height);

        /** Initializes a new drawing buffer. / 새 그리기 버퍼를 초기화한다.
         * @param width pixel width / 화소 너비
         * @param height pixel height / 화소 높이
         * @return success / 성공 여부 */
        boolean resize(int width, int height);

        /** Reads an entire top-down ARGB frame. / ARGB 화면 전체를 위에서 아래로 읽는다.
         * @param argb exact-sized output / 크기가 일치하는 출력 배열
         * @return success / 성공 여부 */
        boolean read(int[] argb);

        /** Releases this context on its owner thread. / 소유 스레드에서 이 컨텍스트를 해제한다. */
        void close();
    }

    /** Provides system media independently of GPU initialization.
     * GPU 초기화와 독립적인 시스템 미디어를 제공한다. */
    interface Video extends NativeBridgeProvider {
        /** Discovers installed media services, without retaining a panel.
         * 패널을 보관하지 않고 설치된 미디어 서비스를 찾는다.
         * @return provider or null when unavailable / 공급자 또는 미지원 시 null */
        org.duckdns.hjow.swingwebpanel.media.playback.VideoProvider videoProvider();
    }
}
