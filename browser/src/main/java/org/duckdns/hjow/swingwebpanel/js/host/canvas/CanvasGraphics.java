package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import org.duckdns.hjow.swingwebpanel.NativeBridgeProvider.Surface;

/** Publishes accelerated frames into the same snapshots as other canvas modes.
 * 가속 프레임을 다른 캔버스 모드와 같은 스냅샷에 게시한다. */
public final class CanvasGraphics {
    /** Destination and lifetime lock. / 출력 대상이자 수명 잠금이다. */
    private final CanvasSurface canvas;
    /** Device, cleared on loss or disposal. / 손실 또는 폐기 시 비우는 장치다. */
    private volatile Surface device;
    /** Whether colors have already been multiplied by alpha. / 색에 알파를 미리 곱했는지 여부다. */
    private final boolean premultiplied;
    /** True until the next script-side copy of the drawing buffer.
     * 다음 스크립트 쪽 그리기 버퍼 복사 전까지 참이다. */
    private boolean dirty;

    /** Attaches a device of the canvas dimensions. / 캔버스 크기의 장치를 연결한다.
     * @param canvas target canvas / 대상 캔버스
     * @param device isolated device / 독립 장치
     * @param premultiplied color convention / 색 저장 방식 */
    CanvasGraphics(CanvasSurface canvas, Surface device, boolean premultiplied) {
        this.canvas = canvas;
        this.device = device;
        this.premultiplied = premultiplied;
    }

    /** Returns the loss state. / 손실 여부를 반환한다.
     * @return true if unavailable / 사용할 수 없으면 참 */
    public boolean isLost() {
        return device == null;
    }

    /** Retires a live device when its provider reports capacity pressure.
     * 공급자가 한도 초과를 확인한 경우 활성 장치를 종료한다.
     * @param w new width / 새 너비
     * @param h new height / 새 높이
     * @return true when retired / 종료 시 참 */
    boolean retireFor(int w, int h) {
        synchronized (canvas) {
            if (!(device instanceof org.duckdns.hjow.swingwebpanel.NativeBridgeProvider.Reclaimable)) return false;
            if (!((org.duckdns.hjow.swingwebpanel.NativeBridgeProvider.Reclaimable) device).retireFor(w, h)) return false;
            release();
            canvas.evictPixels();
            return true;
        }
    }



    /** Releases the device without waiting for the driver. / 드라이버를 기다리지 않고 장치를 해제한다. */
    void release() {
        if (device == null) return;
        dirty = false;
        device.close();
        device = null;
        if (!canvas.isDisposed() && canvas.webgl != null) canvas.webgl.lost();
    }

    /** Replaces a failed device under the canvas lock. / 캔버스 잠금에서 손실한 장치를 교체한다.
     * @param next freshly initialized device / 새로 초기화한 장치 */
    void restore(Surface next) {
        device = next;
        canvas.restorePixels();
    }

    /** Clears and replaces the target on a dimension change. / 크기가 바뀌면 대상을 교체하고 지운다. */
    void reset() {
        dirty = false;
        // 크기가 0인 축에는 최소 버퍼만 두고 문서에는 빈 캔버스를 노출한다.
        if (device != null && (!canvas.scalable()
                || !device.resize(canvas.drawingWidth(), canvas.drawingHeight()))) release();
    }

    /** Updates the GPU clip rectangle. / GPU 자르기 영역을 갱신한다.
     * @param enabled clip flag / 잘림 여부
     * @param x horizontal offset / 가로 위치
     * @param y bottom offset / 아래 위치
     * @param w width / 너비
     * @param h height / 높이 */
    public void scissor(boolean enabled, int x, int y, int w, int h) {
        synchronized (canvas) {
            if (device != null && !device.scissor(enabled, x, y, w, h)) release();
        }
    }

    /** Clears the rectangle and publishes the complete frame. / 영역을 지우고 전체 화면을 게시한다.
     * @param r red / 빨강
     * @param g green / 초록
     * @param b blue / 파랑
     * @param a alpha / 알파 */
    public void clear(float r, float g, float b, float a) {
        synchronized (canvas) {
            if (device == null) return;
            if (!device.clear(r, g, b, canvas.isOpaque() ? 1 : a)) {
                release();
                return;
            }
            changed();
        }
    }

    /** Runs a validated command. / 검증한 명령을 실행한다.
     * @param operation command code / 명령 번호
     * @param values arguments and result / 인수와 결과
     * @param data optional data / 선택 자료
     * @param text optional text / 선택 문자열
     * @return error code or zero / 오류 또는 0 */
    int command(int operation, int[] values, byte[] data, String text) {
        synchronized (canvas) {
            // 사용자 프레임버퍼를 연결하기 전에 읽을 수 있는 기본 버퍼의 변경분을 저장한다.
            if (operation == 62 && values[0] != 0) resolve();
            if (device == null) return -1;
            int status = device.command(operation, values, data, text);
            if (status < 0 || status == 0x507) release();
            else if (status == 0 && (operation == 22 || operation == 23 || operation == 110 || operation == 111 || operation == 72 || operation == 129 || operation == 149)
                    && (canvas.webgl == null || !canvas.webgl.frames.custom())) changed();
            return status;
        }
    }

    /** Gets a compiler or linker diagnostic. / 컴파일러 또는 링커 진단을 얻는다.
     * @param program true for programs / 프로그램이면 참
     * @param id object name / 객체 이름
     * @return diagnostic / 진단 */
    String log(boolean program, int id) {
        synchronized (canvas) {
            return device == null ? null : device.log(program, id);
        }
    }

    /** Queues one publication per turn, preserving standalone surface behavior.
     * 작업마다 한 번 게시를 예약하고 독립 표면은 바로 갱신한다. */
    private void changed() {
        dirty = true;
        if (canvas.webgl == null) resolve();
        else canvas.webgl.requestComposite();
    }

    /** Resolves the latest drawing buffer on the script thread under the surface lock.
     * 표면 잠금 안에서 스크립트 스레드가 최신 그리기 버퍼를 읽는다. */
    void resolve() {
        if (!dirty || device == null) return;
        dirty = false;
        CanvasBitmap bitmap = canvas.bitmap();
        if (bitmap.isEmpty()) return;
        int[] pixels = bitmap.pixels();
        if (!device.read(pixels)) {
            release();
            bitmap.clear();
        }
        if (canvas.isOpaque()) {
            // alpha:false의 색은 투명도와 무관하게 유지한다.
            for (int i = 0; i < pixels.length; i++) pixels[i] |= 0xff000000;
        } else if (premultiplied) {
            // Swing의 TYPE_INT_ARGB에는 알파를 곱하기 전의 색을 쓴다.
            for (int i = 0; i < pixels.length; i++) {
                int c = pixels[i];
                int a = c >>> 24;
                if (a == 0) pixels[i] = 0;
                else if (a < 255) pixels[i] = (a << 24) | (straight(c >> 16, a) << 16)
                        | (straight(c >> 8, a) << 8) | straight(c, a);
            }
        }
        canvas.markChanged();
    }

    /** Converts a premultiplied channel. / 알파를 곱한 색 성분을 변환한다.
     * @param channel shifted pixel / 이동한 화소
     * @param alpha nonzero alpha / 0이 아닌 알파
     * @return straight channel / 알파를 분리한 성분 */
    private static int straight(int channel, int alpha) {
        return Math.min(255, ((channel & 255) * 255 + alpha / 2) / alpha);
    }
}
