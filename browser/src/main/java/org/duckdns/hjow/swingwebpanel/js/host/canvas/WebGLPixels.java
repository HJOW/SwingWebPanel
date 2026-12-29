package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrayObject;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.ElementType;

/** Controls pixel row layouts and reads unmodified device color components.
 * 화소 행 배치를 관리하고 장치 색 성분을 변환 없이 읽는다. */
final class WebGLPixels {
    /** Owning context. / 소유 컨텍스트다. */
    private final WebGLContext gl;
    /** Canvas dimensions and alpha mode. / 캔버스 크기와 알파 모드다. */
    private final CanvasSurface canvas;
    /** Destination row alignment. / 출력 행 정렬이다. */
    private int pack = 4;
    /** Upload row alignment. / 업로드 행 정렬이다. */
    int unpack = 4;
    /** Flip uploaded rows. / 업로드 행 반전 여부다. */
    boolean flip;
    /** Premultiply uploaded colors. / 업로드 색에 알파를 미리 곱할지 여부다. */
    boolean multiply;
    /** Browser color conversion policy. / 브라우저 색 변환 설정이다. */
    private int conversion = 0x9244;

    /** Creates default packing state. / 기본 정렬 상태를 만든다.
     * @param gl owner / 소유자
     * @param canvas drawing surface / 그리기 표면 */
    WebGLPixels(WebGLContext gl, CanvasSurface canvas) {
        this.gl = gl;
        this.canvas = canvas;
    }

    /** Queries a pixel parameter. / 화소 매개변수를 조회한다.
     * @param key parameter / 매개변수
     * @return value or Java null for another dispatcher / 결과 또는 다른 처리기용 null */
    JsValue get(int key) {
        switch (key) {
            case 0x0d05: return Js.num(pack);
            case 0x0cf5: return Js.num(unpack);
            case 0x9240: return Js.bool(flip);
            case 0x9241: return Js.bool(multiply);
            case 0x9243: return Js.num(conversion);
            case 0x8b9b: return Js.num(0x1908);
            case 0x8b9a: return Js.num(0x1401);
            default: return null;
        }
    }

    /** Sets pixel storage parameters without changing driver row alignment.
     * 드라이버의 행 정렬을 변경하지 않고 화소 저장 매개변수를 지정한다.
     * @param key parameter / 매개변수
     * @param value setting / 설정 */
    void set(int key, int value) {
        if (key == 0x0d05 || key == 0x0cf5) {
            if (value != 1 && value != 2 && value != 4 && value != 8) gl.fail(0x501);
            else if (key == 0x0d05) pack = value;
            else unpack = value;
        } else if (key == 0x9240) flip = value != 0;
        else if (key == 0x9241) multiply = value != 0;
        else if (key == 0x9243 && (value == 0 || value == 0x9244)) conversion = value;
        else gl.fail(0x500);
    }

    /** Describes the current readable target after completeness validation.
     * 완전성 검사를 마친 현재 읽기 대상의 크기와 형식을 구한다.
     * @return readable color storage / 읽을 색상 저장 공간 */
    WebGLTextures.Level source() {
        if (gl.frames.custom()) return gl.frames.level(0);
        return new WebGLTextures.Level(Math.max(1, canvas.getWidth()), Math.max(1, canvas.getHeight()),
                canvas.isOpaque() ? 0x1907 : 0x1908, 0x1401);
    }

    /** Reads an RGBA rectangle with zero fill for coordinates outside the target.
     * 대상 밖 좌표를 0으로 채우고 RGBA 사각형을 읽는다.
     * @param args readPixels arguments / readPixels 인수 */
    void read(JsValue[] args) {
        int x = Ops.toInt32(args[0]), y = Ops.toInt32(args[1]);
        int w = Ops.toInt32(args[2]), h = Ops.toInt32(args[3]);
        int format = Ops.toInt32(args[4]), type = Ops.toInt32(args[5]);
        if (w < 0 || h < 0) {
            gl.fail(0x501);
            return;
        }
        if (format != 0x1908 || type != 0x1401) {
            gl.fail(format == 0x1907 || type == 0x1406 ? 0x502 : 0x500);
            return;
        }
        if (!(args[6] instanceof TypedArrayObject)) {
            if (args[6].isNullOrUndefined()) gl.fail(0x501);
            else throw JsException.typeError("Expected a pixel array");
            return;
        }
        TypedArrayObject array = (TypedArrayObject) args[6];
        if (array.getType() != ElementType.UINT8 && array.getType() != ElementType.UINT8_CLAMPED
                || array.getBuffer().isDetached() || array.isOutOfBounds()) {
            gl.fail(0x502);
            return;
        }
        if (!gl.frames.ready(true) || w == 0 || h == 0) return;
        long row = (long) w * 4;
        long stride = (row + pack - 1) / pack * pack;
        int length = array.getByteLength();
        // 선행 행 수와 마지막 행 크기를 나누어 검사해 long 곱셈 한계도 넘지 않는다.
        if (row > length || h - 1 > (length - row) / stride) {
            gl.fail(0x502);
            return;
        }
        int left = Math.max(0, x), bottom = Math.max(0, y);
        WebGLTextures.Level color = gl.frames.custom() ? gl.frames.level(0) : null;
        int right = (int) Math.min(color == null ? Math.max(1, canvas.getWidth()) : color.width, (long)x + w);
        int top = (int) Math.min(color == null ? Math.max(1, canvas.getHeight()) : color.height, (long)y + h);
        int width = Math.max(0, right - left), height = Math.max(0, top - bottom);
        byte[] data = null;
        if (width > 0 && height > 0) {
            if ((long) width * height > 16777216) {
                gl.fail(0x505);
                return;
            }
            data = new byte[width * height * 4];
            if (!gl.vertex(40, new int[] { left, bottom, width, height }, data)) return;
            if (color == null && canvas.isOpaque()) {
                // 불투명 기본 버퍼의 알파는 영역 안에서만 255다.
                for (int i = 3; i < data.length; i += 4) data[i] = (byte)255;
            }
        }
        byte[] output = array.getBuffer().getData();
        int start = array.getByteOffset();
        // 대상 뷰의 행 패딩과 양쪽 바이트는 그대로 둔다.
        for (int i = 0; i < h; i++) {
            int pos = start + (int)(i * stride);
            Arrays.fill(output, pos, pos + (int)row, (byte)0);
            long line = (long)y + i - bottom;
            if (data != null && line >= 0 && line < height) {
                System.arraycopy(data, (int)line * width * 4, output, pos + (left - x) * 4, width * 4);
            }
        }
    }
}
