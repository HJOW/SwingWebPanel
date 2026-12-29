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

    /** Optional capacity management for surfaces in one script environment.
     * 한 스크립트 환경 안에서 표면 한도를 관리하는 선택 기능이다. */
    interface Reclaimable extends Surface {
        /** Retires this surface only when the new allocation would exceed the device budget.
         * 새 할당이 장치 한도를 초과하는 경우에만 이 표면을 종료한다.
         * @param width new target width / 새 대상 너비
         * @param height new target height / 새 대상 높이
         * @return true if retired / 종료 요청 시 참 */
        boolean retireFor(int width, int height);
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

        /** Executes a validated rendering command on this device.
         * 검증한 렌더링 명령을 이 장치에서 실행한다.
         * @param operation bridge operation code / 브리지 명령 번호
         * @param values parameters, first slot receives the result / 매개변수와 첫 칸의 반환값
         * @param data optional binary data / 선택 바이너리 자료
         * @param text optional shader text or identifier / 선택 셰이더 원문 또는 이름
         * @return GL error, zero on success or negative for device loss / GL 오류, 성공 시 0, 손실 시 음수 */
        int command(int operation, int[] values, byte[] data, String text);

        /** Reads a bounded driver diagnostic. / 길이 제한이 있는 드라이버 진단을 읽는다.
         * @param program true for programs / 프로그램이면 참
         * @param id object name / 객체 이름
         * @return compiler or linker diagnostic / 컴파일 또는 링크 진단 */
        String log(boolean program, int id);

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
