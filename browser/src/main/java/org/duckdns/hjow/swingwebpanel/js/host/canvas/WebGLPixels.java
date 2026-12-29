package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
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
    /** Row lengths and skips for pack and unpack, followed by image skips and height.
     * 읽기·업로드의 행 길이와 건너뛸 행·화소, 이어서 건너뛸 이미지 수와 높이다. */
    final int[] layout = new int[8];
    /** Flip uploaded rows. / 업로드 행 반전 여부다. */
    boolean flip;
    /** Premultiply uploaded colors. / 업로드 색에 알파를 미리 곱할지 여부다. */
    boolean multiply;
    /** Browser color conversion policy. / 브라우저 색 변환 설정이다. */
    int conversion = 0x9244;

    /** Creates default packing state. / 기본 정렬 상태를 만든다.
     * @param gl owner / 소유자
     * @param canvas drawing surface / 그리기 표면 */
    WebGLPixels(WebGLContext gl, CanvasSurface canvas) {
        this.gl = gl;
        this.canvas = canvas;
    }

    /** Finds an ES 3 row layout setting. / ES 3 행 배치 설정을 찾는다.
     * @param key storage parameter / 저장 매개변수
     * @return slot or minus one / 슬롯 또는 -1 */
    private int slot(int key) {
        if (!gl.second) return -1;
        if (key >= 0xd02 && key <= 0xd04) return key - 0xd02;
        if (key >= 0xcf2 && key <= 0xcf4) return key - 0xcf2 + 3;
        return key == 0x806d ? 6 : key == 0x806e ? 7 : -1;
    }

    /** Checks aligned rows against the available bytes without overflowing products.
     * 곱셈이 넘치지 않게 정렬된 행과 사용 가능한 바이트 수를 확인한다.
     * @param reading pack instead of unpack / 읽기 여부
     * @param w width / 너비
     * @param h height / 높이
     * @param unit bytes per pixel / 화소당 바이트
     * @param available accessible bytes / 사용할 수 있는 바이트
     * @return byte offset and pitch, or null on failure / 시작 위치와 행 간격 또는 실패 시 null */
    int[] rows(boolean reading, int w, int h, int unit, int available) {
        return rows(reading, w, h, unit, available, -1);
    }

    /** Validates the last row of the last slice before computing byte strides.
     * 바이트 간격 계산 전에 마지막 층의 마지막 행까지 확인한다.
     * @param reading pack direction / 읽기 여부
     * @param w width / 너비
     * @param h height / 높이
     * @param unit bytes per pixel / 화소당 바이트
     * @param available accessible bytes / 사용 가능 바이트
     * @param depth slices or minus one for 2D / 층 수 또는 2D의 경우 -1
     * @return offset and row and slice strides / 시작 위치와 행 및 층 간격 */
    int[] rows(boolean reading, int w, int h, int unit, int available, int depth) {
        int i = reading ? 0 : 3, alignment = reading ? pack : unpack;
        long width = layout[i] == 0 ? w : layout[i];
        long row = (long) w * unit, pitch = (width * unit + alignment - 1) / alignment * alignment;
        long count = (long) layout[i + 1] + h - 1, skip = (long) layout[i + 2] * unit;
        long image = layout[7] == 0 ? h : layout[7];
        long first = depth < 0 ? 0 : layout[6] * image;
        if (depth > 0) count += first + (depth - 1L) * image;
        if (available < 0 || width < (long)layout[i + 2] + w || depth >= 0 && image < (long)layout[4] + h
                || depth != 0 && w > 0 && h > 0 && (skip + row > available || count > (available - skip - row) / pitch)) {
            gl.fail(0x502);
            return null;
        }
        if (w == 0 || h == 0 || depth == 0) return new int[3];
        return new int[] { (int)((first + layout[i + 1]) * pitch + skip), h == 1 ? 0 : (int)pitch,
                depth <= 1 ? 0 : (int)(image * pitch) };
    }

    /** Queries a pixel parameter. / 화소 매개변수를 조회한다.
     * @param key parameter / 매개변수
     * @return value or Java null for another dispatcher / 결과 또는 다른 처리기용 null */
    JsValue get(int key) {
        int index = slot(key);
        if (index >= 0) return Js.num(layout[index]);
        switch (key) {
            case 0x0d05: return Js.num(pack);
            case 0x0cf5: return Js.num(unpack);
            case 0x9240: return Js.bool(flip);
            case 0x9241: return Js.bool(multiply);
            case 0x9243: return Js.num(conversion);
            case 0x8b9b: case 0x8b9a: {
                WebGLTextures.Level target = gl.second && gl.frames.customRead() ? gl.frames.source() : null;
                int kind = target == null ? 0 : WebGLFormats.integer(target.storage);
                if (key == 0x8b9b) return Js.num(kind == 0 ? 0x1908 : 0x8d99);
                return Js.num(kind == 0 ? 0x1401 : kind == 1 ? 0x1404 : 0x1405);
            }
            default: return null;
        }
    }

    /** Sets pixel storage parameters without changing driver row alignment.
     * 드라이버의 행 정렬을 변경하지 않고 화소 저장 매개변수를 지정한다.
     * @param key parameter / 매개변수
     * @param value setting / 설정 */
    void set(int key, int value) {
        int index = slot(key);
        if (index >= 0) {
            if (value < 0) gl.fail(0x501);
            else layout[index] = value;
        } else if (key == 0x0d05 || key == 0x0cf5) {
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
        if (gl.frames.customRead()) return gl.frames.source();
        return new WebGLTextures.Level(canvas.drawingWidth(), canvas.drawingHeight(),
                canvas.isOpaque() ? 0x1907 : 0x1908, 0x1401);
    }

    /** Copies the intersection of an RGBA rectangle with the current framebuffer.
     * 요청한 RGBA 사각형과 현재 프레임버퍼가 교차하는 영역만 복사한다.
     * @param args readPixels arguments / readPixels 인수 */
    void read(JsValue[] args) {
        int x = Ops.toInt32(args[0]), y = Ops.toInt32(args[1]);
        int w = Ops.toInt32(args[2]), h = Ops.toInt32(args[3]);
        int format = Ops.toInt32(args[4]), type = Ops.toInt32(args[5]);
        if (w < 0 || h < 0) {
            gl.fail(0x501);
            return;
        }
        WebGLTextures.Level target = gl.second && gl.frames.customRead() ? gl.frames.source() : null;
        int kind = target == null ? 0 : WebGLFormats.integer(target.storage);
        boolean packed = target != null && target.storage == 0x8059 && type == 0x8368 && format == 0x1908;
        int unit = kind == 0 && !packed ? 1 : 4, bpp = kind == 0 ? 4 : 16;
        if (kind == 0 ? !packed && (format != 0x1908 || type != 0x1401)
                : format != 0x8d99 || type != (kind == 1 ? 0x1404 : 0x1405)) {
            boolean color = format >= 0x1906 && format <= 0x1908 || format == 0x1903 || format == 0x8227
                    || format == 0x8d94 || format == 0x8228 || format == 0x8d98 || format == 0x8d99;
            boolean value = type >= 0x1400 && type <= 0x1406 || type == 0x140b || type == 0x8033
                    || type == 0x8034 || type == 0x8363 || type == 0x8368 || type == 0x8c3b;
            gl.fail((gl.second ? color && value : format == 0x1907 || type == 0x1406) ? 0x502 : 0x500);
            return;
        }
        boolean offsetOnly = gl.second && !(args[6] instanceof JsObject) && !args[6].isNullOrUndefined();
        long offset = offsetOnly ? WebGLBuffers.offset(args[6]) : gl.second && args.length > 7 ? Ops.toUint32(args[7]) : 0;
        WebGLBuffers.Buffer pbo = gl.second ? gl.buffers.bound(0x88eb) : null;
        byte[] output;
        int start, length;
        if (offsetOnly) {
            if (offset < 0 || pbo == null || gl.buffers.busy(pbo) || offset % unit != 0) {
                gl.fail(offset < 0 ? 0x501 : 0x502);
                return;
            }
            output = pbo.bytes;
            start = (int)offset;
            length = output.length - start;
        } else {
            if (!(args[6] instanceof TypedArrayObject)) {
                if (args[6].isNullOrUndefined()) gl.fail(0x501);
                else throw JsException.typeError("Expected a pixel array");
                return;
            }
            TypedArrayObject array = (TypedArrayObject) args[6];
            offset *= unit;
            if (offset > array.getByteLength()) {
                gl.fail(0x501);
                return;
            }
            if (pbo != null || array.getType() != WebGLFormats.element(type) && !(unit == 1 && array.getType() == ElementType.UINT8_CLAMPED)
                    || array.getBuffer().isDetached() || array.isOutOfBounds()) {
                gl.fail(0x502);
                return;
            }
            output = array.getBuffer().getData();
            start = array.getByteOffset() + (int)offset;
            length = array.getByteLength() - (int)offset;
        }
        if (!gl.frames.ready(true) || w == 0 || h == 0) return;
        int[] rows = rows(true, w, h, bpp, length);
        if (rows == null) return;
        start += rows[0];
        int stride = rows[1];
        int left = Math.max(0, x), bottom = Math.max(0, y);
        WebGLTextures.Level color = gl.frames.customRead() ? gl.frames.source() : null;
        int right = (int) Math.min(color == null ? canvas.drawingWidth() : color.width, (long)x + w);
        int top = (int) Math.min(color == null ? canvas.drawingHeight() : color.height, (long)y + h);
        int width = Math.max(0, right - left), height = Math.max(0, top - bottom);
        byte[] data = null;
        if (width > 0 && height > 0) {
            if ((long) width * height * bpp > 67108864) {
                gl.fail(0x505);
                return;
            }
            data = new byte[width * height * bpp];
            if (unit == 4) {
                if (!gl.vertex(128, new int[] { left, bottom, width, height, format, type }, data)) return;
            } else if (!gl.vertex(40, new int[] { left, bottom, width, height }, data)) return;
            if (color == null && canvas.isOpaque()) {
                // 불투명 기본 버퍼의 알파는 영역 안에서만 255다.
                for (int i = 3; i < data.length; i += 4) data[i] = (byte)255;
            }
        }
        if (data == null) return;
        if (pbo != null) pbo.version++;
        // 프레임버퍼 밖 화소와 행 패딩은 기존 값 그대로 두고 교차 영역의 행만 쓴다.
        for (int i = 0; i < height; i++) {
            int pos = start + (int)(((long)bottom - y + i) * stride + ((long)left - x) * bpp);
            System.arraycopy(data, i * width * bpp, output, pos, width * bpp);
        }
    }
}
