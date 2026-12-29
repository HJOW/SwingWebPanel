package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.js.host.canvas.WebGLTextures.Texture;
import org.duckdns.hjow.swingwebpanel.js.host.canvas.WebGLTextures.Level;

/** Tracks WebGL attachments and validates the current framebuffer before use.
 * WebGL 연결 상태를 추적하고 사용 전 현재 프레임버퍼를 검사한다. */
final class WebGLFramebuffers {
    /** Owning context. / 소유 컨텍스트다. */
    private final WebGLContext gl;
    /** Texture namespace. / 텍스처 이름 공간이다. */
    private final WebGLTextures textures;
    /** Current user framebuffer. / 현재 사용자 프레임버퍼다. */
    private Frame frame;
    /** Current source of pixel reads. / 현재 화소 읽기 대상이다. */
    private Frame reader;
    /** Maximum color attachment count. / 최대 색상 연결 수다. */
    private final int colors;
    /** Maximum simultaneous outputs. / 최대 동시 출력 수다. */
    private final int outputs;
    /** Default read selection. / 기본 읽기 선택이다. */
    private int backRead = 0x405;
    /** Default draw selection. / 기본 그리기 선택이다. */
    private int backDraw = 0x405;
    /** Bound renderbuffer. / 바인딩한 렌더버퍼다. */
    private Render render;
    /** Combined live object count. / 전체 활성 객체 수다. */
    private int count;
    /** Reserved renderbuffer bytes. / 렌더버퍼 예약량이다. */
    private int bytes;

    /** Shared bookkeeping for two distinct script interfaces. / 두 스크립트 인터페이스의 공통 기록이다. */
    private static class Handle extends JsObject {
        /** Owning framebuffer namespace. / 프레임버퍼 이름 공간의 소유자다. */
        final WebGLFramebuffers owner;
        /** Device name. / 장치 이름이다. */
        final int id;
        /** First bind occurred. / 최초 바인딩 여부다. */
        boolean bound;
        /** Deletion requested. / 삭제 요청 여부다. */
        boolean deleted;
        /** Stores a new handle. / 새 핸들을 저장한다.
         * @param owner owner / 소유자
         * @param proto prototype / 프로토타입
         * @param id device name / 장치 이름 */
        Handle(WebGLFramebuffers owner, JsObject proto, int id) {
            super(proto);
            this.owner = owner;
            this.id = id;
        }
    }

    /** Framebuffer attachments. / 프레임버퍼 연결 목록이다. */
    static final class Frame extends Handle {
        /** Color, depth, stencil and combined slots. / 색, 깊이, 스텐실, 결합 슬롯이다. */
        final JsObject[] slots = new JsObject[19];
        /** Target face at each attachment. / 연결별 텍스처 면이다. */
        final int[] faces = new int[19];
        /** Selected mip levels. / 선택한 밉맵 단계다. */
        final int[] levels = new int[19];
        /** Slice indices at the selected mip levels. / 선택한 밉 단계 내의 층 번호다. */
        final int[] layers = new int[19];
        /** Color source or NONE. / 색상 원본 또는 NONE이다. */
        int source = 0x8ce0;
        /** Enabled color locations. / 활성 색상 위치 비트다. */
        int mask = 1;
        /** Starts with empty attachments. / 빈 연결 목록으로 시작한다.
         * @param owner owner / 소유자
         * @param proto prototype / 프로토타입
         * @param id name / 이름 */
        Frame(WebGLFramebuffers owner, JsObject proto, int id) { super(owner, proto, id); }
    }

    /** Renderbuffer storage metadata. / 렌더버퍼 저장 정보다. */
    static final class Render extends Handle {
        /** Allocated storage. / 할당된 저장 공간이다. */
        Level level = new Level(0, 0, 0x8056, 0);
        /** Actual sample count. / 실제 표본 수다. */
        int samples;
        /** Current byte reservation. / 현재 예약한 바이트다. */
        int reserved;
        /** References from framebuffers. / 프레임버퍼에서 참조하는 수다. */
        int refs;
        /** Starts without storage. / 저장 공간 없이 시작한다.
         * @param owner owner / 소유자
         * @param proto prototype / 프로토타입
         * @param id name / 이름 */
        Render(WebGLFramebuffers owner, JsObject proto, int id) { super(owner, proto, id); }
    }

    /** Starts on the default target. / 기본 대상에서 시작한다.
     * @param gl owner / 소유자
     * @param textures texture owner / 텍스처 소유자 */
    WebGLFramebuffers(WebGLContext gl, WebGLTextures textures) {
        this.gl = gl;
        this.textures = textures;
        colors = gl.second ? gl.shaderLimit(0x8cdf) : 1;
        outputs = gl.second ? gl.shaderLimit(0x8824) : 1;
    }

    /** Reads global bindings. / 전역 바인딩을 읽는다.
     * @param key parameter / 항목
     * @return value or Java null / 값 또는 Java null */
    JsValue get(int key) {
        if (gl.second && key == 0xc02) return Js.num(reader == null ? backRead : reader.source);
        if (gl.second && key >= 0x8825 && key < 0x8825 + outputs) {
            int i = key - 0x8825;
            if (frame == null) return Js.num(i == 0 ? backDraw : 0);
            return Js.num((frame.mask & 1 << i) == 0 ? 0 : 0x8ce0 + i);
        }
        if (gl.second && key == 0x8caa) return reader == null ? Js.NULL : reader;
        if (key == 0x8ca6) return frame == null ? Js.NULL : frame;
        if (key == 0x8ca7) return render == null ? Js.NULL : render;
        if (key == 0x84e8) return Js.num(Math.min(4096, gl.object(73, key, 0, null)));
        return null;
    }

    /** Tests the current binding. / 현재 바인딩을 확인한다.
     * @return true for user targets / 사용자 대상이면 참 */
    boolean custom() { return frame != null; }

    /** Checks simultaneous color, depth or stencil output. / 색상·깊이·스텐실 출력과 겹치는지 확인한다.
     * @param texture sampled texture / 읽을 텍스처
     * @param min minification filter / 축소 필터
     * @return true on overlap / 겹치면 참 */
    boolean writes(Texture texture, int min) {
        if (frame == null) return false;
        int first = texture.first();
        int last = min == 0x2600 || min == 0x2601 ? first : texture.last();
        // 쓰기 마스크나 깊이 검사 사용 여부와 무관하게 읽는 범위 안의 피드백을 금지한다.
        for (int i = 0; i < frame.slots.length; i++) {
            if (frame.slots[i] == texture && frame.levels[i] >= first && frame.levels[i] <= last) return true;
        }
        return false;
    }

    /** Checks whether copying would read the destination image.
     * 복사 대상 이미지를 원본으로 읽는지 확인한다.
     * @param t destination texture / 대상 텍스처
     * @param face texture face / 텍스처 면
     * @param level mip level / 밉 단계
     * @param layer array or volume slice / 배열 또는 입체의 층
     * @return true on overlap / 겹치면 참 */
    boolean reads(Texture t, int face, int level, int layer) {
        if (reader == null || reader.source == 0) return false;
        int i = colorSlot(reader.source - 0x8ce0);
        return reader.slots[i] == t && reader.faces[i] == face
                && reader.levels[i] == level && reader.layers[i] == layer;
    }

    /** Identifies a non-default pixel source. / 사용자 읽기 대상인지 확인한다.
     * @return true for a user binding / 사용자 바인딩이면 참 */
    boolean customRead() { return reader != null; }

    /** Gets the current read image. / 현재 읽기 이미지를 구한다.
     * @return image metadata or null / 이미지 정보 또는 null */
    Level source() {
        return reader == null || reader.source == 0 ? null : level(reader, colorSlot(reader.source - 0x8ce0));
    }

    /** Maps a color index past the auxiliary slots. / 보조 슬롯을 건너뛰어 색상 번호를 매핑한다.
     * @param index color index / 색상 번호
     * @return attachment slot / 연결 슬롯 */
    private static int colorSlot(int index) { return index == 0 ? 0 : index + 3; }

    /** Maps slots to device attachments. / 슬롯을 장치의 연결 지점으로 변환한다.
     * @param i slot / 슬롯
     * @return attachment enum / 연결 지점 */
    private static int attachment(int i) {
        return i == 0 ? 0x8ce0 : i == 1 ? 0x8d00 : i == 2 ? 0x8d20 : i == 3 ? 0x821a : 0x8ce0 + i - 3;
    }

    /** Resolves a slot against current storage after redefinition.
     * 저장 공간을 재정의한 뒤 현재 슬롯의 정보를 구한다.
     * @param slot attachment index / 연결 인덱스
     * @return current level / 현재 단계 */
    Level level(int slot) { return level(frame, slot); }

    /** Gets an image from a specific binding. / 지정 바인딩에서 이미지를 구한다.
     * @param frame target / 대상
     * @param slot attachment index / 연결 번호
     * @return current image / 현재 이미지 */
    private Level level(Frame frame, int slot) {
        JsObject item = frame.slots[slot];
        if (item instanceof Texture) {
            int face = frame.faces[slot];
            return ((Texture)item).levels[(((Texture)item).target == 0x8513 ? (face - 0x8515) * 13 : 0) + frame.levels[slot]];
        }
        return item == null ? null : ((Render)item).level;
    }

    /** Applies WebGL restrictions before checking the device. / 장치 조회 전에 WebGL 제한을 적용한다.
     * @param read use the read binding / 읽기 바인딩 사용 여부
     * @return framebuffer status / 프레임버퍼 상태 */
    private int status(boolean read) {
        Frame frame = read ? reader : this.frame;
        if (frame == null) return 0x8cd5;
        Level base = null;
        int auxiliary = 0, count = -1;
        // 서로 다른 깊이·스텐실 연결은 장치 지원과 무관하게 금지된다.
        for (int i = 0; i < colors + 3; i++) {
            boolean color = i == 0 || i > 3;
            if (frame.slots[i] == null) continue;
            // 큐브의 일부 면만 존재하면 특정 면을 출력 대상으로 선택해도 완성되지 않는다.
            if (frame.slots[i] instanceof Texture && ((Texture)frame.slots[i]).target == 0x8513
                    && !((Texture) frame.slots[i]).cubeComplete()) return 0x8cd6;
            // 같은 이미지를 다른 색상 연결에도 지정하면 프레임버퍼를 사용할 수 없다.
            if (gl.second && color) {
                // 같은 텍스처라도 서로 다른 면·단계·층은 별개의 이미지다.
                for (int j = 0; j < i; j++) {
                    if ((j == 0 || j > 3) && frame.slots[j] == frame.slots[i]
                            && (!(frame.slots[i] instanceof Texture) || frame.faces[j] == frame.faces[i]
                            && frame.levels[j] == frame.levels[i] && frame.layers[j] == frame.layers[i])) return 0x8cdd;
                }
            }
            Level l = level(frame, i);
            if (l == null || l.width == 0 || l.height == 0 || frame.slots[i] instanceof Texture && frame.layers[i] >= l.depth) return 0x8cd6;
            int samples = frame.slots[i] instanceof Render ? ((Render)frame.slots[i]).samples : 0;
            if (count >= 0 && count != samples) return 0x8d56;
            count = samples;
            // 실수 텍스처의 색 출력 확장은 별도이며 현재는 표본 읽기만 지원한다.
            int integer = WebGLFormats.integer(l.storage);
            if (color && integer == 0 && (l.type == 0x1406 || l.type == 0x140b || l.type == 0x1400)) return 0x8cd6;
            if (integer != 0 && WebGLFormats.find(l.storage)[1] == 0x8d98) return 0x8cd6;
            int f = l.format;
            if (color && (l.storage == 0x8c41 || l.storage == 0x8c3a || l.storage == 0x8c3d)) return 0x8cd6;
            if (color && integer == 0 && f != 0x8229 && f != 0x822b && f != 0x8059
                    && f != 0x1903 && f != 0x8227 && f != 0x8051 && f != 0x8058 && f != 0x1908 && f != 0x1907 && f != 0x8056 && f != 0x8057 && f != 0x8d62 && f != 0x8c42 && f != 0x8c43) return 0x8cd6;
            if (gl.second) {
                boolean combined = l.storage == 0x88f0 || l.storage == 0x8cad || l.storage == 0x84f9;
                if (i == 1 && !combined && !WebGLFormats.depth(l.storage)) return 0x8cd6;
                if (i == 2 && !combined && f != 0x8d48) return 0x8cd6;
                if (i == 2 && frame.slots[1] != null && (frame.slots[1] != frame.slots[2]
                        || frame.slots[i] instanceof Texture && (frame.layers[1] != frame.layers[2]
                        || frame.levels[1] != frame.levels[2] || frame.faces[1] != frame.faces[2]))) return 0x8cdd;
            } else {
                if (i != 0 && f != (i == 1 ? 0x81a5 : i == 2 ? 0x8d48 : 0x84f9)) return 0x8cd6;
                if (i != 0 && ++auxiliary > 1) return 0x8cdd;
            }
            if (base != null && (base.width != l.width || base.height != l.height)) return 0x8cd9;
            base = l;
        }
        return base == null ? 0x8cd7 : gl.object(70, read && gl.second ? 0x8ca8 : 0x8d40, 0, null);
    }

    /** Detects active integer attachments before clearing color with a floating-point value.
     * 실수 색상으로 지우기 전에 활성 정수 연결을 찾는다.
     * @return true for at least one integer output / 정수 출력이 하나라도 있으면 참 */
    boolean integerDraw() {
        if (frame == null) return false;
        // drawBuffers에서 비활성화한 색상 연결은 지우기 대상이 아니다.
        for (int i = 0; i < outputs; i++) {
            if ((frame.mask & 1 << i) == 0) continue;
            Level target = level(colorSlot(i));
            if (target != null && WebGLFormats.integer(target.storage) != 0) return true;
        }
        return false;
    }



    /** Compares enabled color locations and shader output types before drawing.
     * 그리기 전에 활성 색상 위치와 셰이더 출력 형식을 비교한다.
     * @param p current executable / 실행 프로그램
     * @return true for matching outputs / 출력이 일치하면 참 */
    boolean compatible(WebGLPrograms.Program p) {
        if (p == null || !p.linked) return false;
        int active = frame == null ? (backDraw == 0 ? 0 : 1) : frame.mask;
        // 저장소가 없는 위치는 쓰지 않으므로 출력 선언을 요구하지 않는다.
        for (int i = 0; i < outputs; i++) {
            int bit = 1 << i;
            if ((active & bit) == 0) continue;
            Level target = frame == null ? null : level(colorSlot(i));
            if (frame != null && target == null) continue;
            int kind = target == null ? 0 : WebGLFormats.integer(target.storage);
            if ((p.colors & bit) == 0 || (kind == 1) != ((p.signedColors & bit) != 0)
                    || (kind == 2) != ((p.unsignedColors & bit) != 0)) {
                gl.fail(0x502);
                return false;
            }
        }
        return true;
    }

    /** Prevents read or draw on an incomplete target. / 미완성 대상의 읽기와 그리기를 차단한다.
     * @param read true for color readback / 색상 읽기이면 참
     * @return whether usable / 사용 가능 여부 */
    boolean ready(boolean read) {
        if (status(read) != 0x8cd5) gl.fail(0x506);
        else if (read && (reader == null ? backRead == 0 : source() == null || samples(true) != 0)) gl.fail(0x502);
        else return true;
        return false;
    }

    /** Releases deferred storage once all other targets let go.
     * 다른 대상이 모두 해제된 뒤 지연한 저장 공간을 반환한다.
     * @param r renderbuffer / 렌더버퍼 */
    private void release(Render r) {
        if (r.deleted && r.refs == 0) {
            gl.object(66, r.id, 0, null);
            bytes -= r.reserved;
            count--;
        }
    }

    /** Replaces a retained attachment. / 참조한 연결 하나를 교체한다.
     * @param f framebuffer / 프레임버퍼
     * @param index slot / 슬롯
     * @param value new attachment / 새 연결 */
    private void replace(Frame f, int index, JsObject value) {
        JsObject old = f.slots[index];
        if (old == value) return;
        f.slots[index] = value;
        if (old instanceof Texture) textures.reference((Texture)old, -1);
        if (old instanceof Render) {
            Render r = (Render)old;
            r.refs--;
            release(r);
        }
        if (value instanceof Texture) textures.reference((Texture)value, 1);
        if (value instanceof Render) ((Render)value).refs++;
    }

    /** Detaches a deleted texture from the current target. / 현재 대상에서 삭제한 텍스처를 분리한다.
     * @param t texture / 텍스처 */
    void detach(Texture t) {
        detach(frame, t);
        if (reader != frame) detach(reader, t);
    }

    /** Drops references in one bound framebuffer. / 연결된 한 대상에서 참조를 제거한다.
     * @param frame bound frame / 바인딩된 대상
     * @param t texture / 텍스처 */
    private void detach(Frame frame, Texture t) {
        if (frame == null) return;
        // 현재 대상에서는 드라이버도 삭제한 텍스처의 모든 연결을 해제한다.
        for (int i = 0; i < frame.slots.length; i++) if (frame.slots[i] == t) replace(frame, i, null);
    }

    /** Synchronizes separate WebGL slots with two physical attachment points.
     * 논리 슬롯을 물리 깊이·스텐실 연결 두 개와 동기화한다. */
    private void auxiliary() {
        Render both = (Render)frame.slots[3];
        Render d = both != null ? both : (Render)frame.slots[1];
        Render s = both != null ? both : (Render)frame.slots[2];
        gl.object(68, 0x8d00, d == null ? 0 : d.id, null);
        gl.object(68, 0x8d20, s == null ? 0 : s.id, null);
    }

    /** Deletes an object and restores the default binding if necessary.
     * 객체를 삭제하고 필요한 경우 기본 바인딩을 복구한다.
     * @param h live object / 활성 객체 */
    private void remove(Handle h) {
        h.deleted = true;
        if (h instanceof Frame) {
            if (frame == h || reader == h) {
                int target = frame == reader ? 0x8d40 : frame == h ? 0x8ca9 : 0x8ca8;
                gl.object(62, 0, target, null);
                if (frame == h) frame = null;
                if (reader == h) reader = null;
            }
            gl.object(63, h.id, 0, null);
            // 각 슬롯은 독립적으로 참조한다.
            for (int i = 0; i < colors + 3; i++) replace((Frame)h, i, null);
            count--;
        } else {
            if (render == h) {
                gl.object(65, 0, 0, null);
                render = null;
            }
            Render r = (Render)h;
            // 분리 중간에 마지막 참조가 사라지지 않도록 임시 참조를 잡는다.
            r.refs++;
            if (frame != null) {
                // 현재 프레임버퍼에서만 자동으로 분리한다.
                for (int i = 0; i < colors + 3; i++) {
                    if (frame.slots[i] == h) {
                        replace(frame, i, null);
                        if (gl.second) gl.object(68, attachment(i), 0, null);
                        else if (i == 0) gl.object(68, 0x8ce0, 0, null);
                        else auxiliary();
                    }
                }
            }
            if (reader != null && reader != frame) {
                // 읽기 전용으로 연결된 대상에서도 지연 삭제한 렌더버퍼를 분리한다.
                for (int i = 0; i < reader.slots.length; i++) {
                    if (reader.slots[i] != h) continue;
                    replace(reader, i, null);
                    gl.vertex(143, new int[] { attachment(i), 0, 0x8d41, 0, 0 }, null);
                }
            }
            r.refs--;
            release(r);
        }
    }

    /** Clears a typed draw buffer or depth and stencil planes.
     * 지정된 형식의 그리기 버퍼 또는 깊이와 스텐실 평면을 지운다.
     * @param name operation / 연산
     * @param args script values / 스크립트 값 */
    void clear(String name, JsValue[] args) {
        int kind = name.endsWith("uiv") ? 1 : name.endsWith("iv") ? 0 : name.endsWith("fv") ? 2 : 3;
        int target = Ops.toInt32(args[0]), index = Ops.toInt32(args[1]);
        boolean color = target == 0x1800;
        if (kind == 3 ? target != 0x84f9 : !color && !(target == 0x1801 && kind == 2 || target == 0x1802 && kind == 0)) {
            gl.fail(0x500);
            return;
        }
        if (index < 0 || index >= (color ? gl.shaderLimit(0x8824) : 1)) {
            gl.fail(0x501);
            return;
        }
        int[] values = { kind, target, index, 0, 0, 0, 0, 0 };
        if (kind == 3) {
            values[3] = Float.floatToRawIntBits((float)Ops.toNumber(args[2]));
            values[4] = Ops.toInt32(args[3]);
        } else {
            if (!(args[2] instanceof JsObject)) throw JsException.typeError("Expected a clear value sequence");
            JsObject array = (JsObject)args[2];
            long first = args.length > 3 ? Ops.toUint32(args[3]) : 0;
            int n = color ? 4 : 1;
            if (first + n > Ops.toLength(array.get("length"))) {
                gl.fail(0x501);
                return;
            }
            // 스크립트의 형식 변환이 끝난 후 연결된 대상의 형식을 다시 확인한다.
            for (int i = 0; i < n; i++) {
                JsValue value = array.get(Long.toString(first + i));
                values[3 + i] = kind == 2 ? Float.floatToRawIntBits((float)Ops.toNumber(value)) : Ops.toInt32(value);
            }
        }
        if (color && (custom() ? (frame.mask & 1 << index) != 0 : index == 0 && backDraw != 0)) {
            Level level = custom() ? level(colorSlot(index)) : null;
            int storage = level == null ? 0 : WebGLFormats.integer(level.storage);
            if ((!custom() || level != null) && storage != (kind == 2 ? 0 : kind + 1)) {
                gl.fail(0x502);
                return;
            }
        }
        gl.vertex(129, values, null);
    }



    /** Gets the sample count at a framebuffer binding. / 프레임버퍼의 표본 수를 조회한다.
     * @param read use the read binding / 읽기 바인딩 사용 여부
     * @return samples per pixel or zero / 화소당 표본 수 또는 0 */
    int samples(boolean read) {
        Frame f = read ? reader : frame;
        if (f == null) return gl.backSamples();
        // 완전한 대상의 연결은 모두 동일한 표본 수를 가진다.
        for (JsObject slot : f.slots) if (slot instanceof Render) return ((Render)slot).samples;
        return 0;
    }

    /** Queries device sample counts for renderable formats. / 렌더링 가능한 형식별 장치 표본 수를 조회한다.
     * @param format storage format / 저장 형식
     * @return supported counts or null on error / 지원 개수 또는 오류 시 null */
    int[] supported(int format) {
        int[] desc = WebGLFormats.find(format);
        if (format != 0x8d48 && (desc == null || desc[1] == 0x8d98 || desc[2] == 0x1400 && WebGLFormats.integer(format) == 0
                || format == 0x8c41 || format == 0x8c3a || format == 0x8c3d || !WebGLFormats.depth(format)
                && (desc[2] == 0x1406 || desc[2] == 0x140b))) {
            gl.fail(0x500);
            return null;
        }
        if (WebGLFormats.integer(format) != 0) return new int[0];
        int[] values = new int[16];
        values[0] = format;
        if (!gl.vertex(147, values, null)) return null;
        return java.util.Arrays.copyOfRange(values, 1, 1 + values[0]);
    }

    /** Allocates initialized storage with a per-context limit. / 컨텍스트 한도 내에서 초기화한 공간을 할당한다.
     * @param args storage arguments / 저장 인수
     * @param multi accepts a sample count / 표본 수 지정 여부 */
    private void storage(JsValue[] args, boolean multi) {
        int requested = multi ? Ops.toInt32(args[1]) : 0;
        int pos = multi ? 2 : 1;
        int format = Ops.toInt32(args[pos]), w = Ops.toInt32(args[pos + 1]), h = Ops.toInt32(args[pos + 2]);
        int limit = Math.min(4096, gl.object(73, 0x84e8, 0, null));
        if (render == null) gl.fail(0x502);
        else if (format == 0x8c43 && !textures.hasSrgb()) gl.fail(0x500);
        else if (w < 0 || h < 0 || w > limit || h > limit || requested < 0) gl.fail(0x501);
        else {
            int chosen = 0;
            if (requested != 0) {
                if (format == 0x84f9) {
                    gl.fail(0x502);
                    return;
                }
                int[] options = supported(format);
                if (options == null) return;
                // 요청 이상으로 지원하는 가장 작은 표본 수를 예약한다.
                for (int option : options) {
                    if (option >= requested && (chosen == 0 || chosen > option)) chosen = option;
                }
                if (chosen == 0) {
                    gl.fail(0x502);
                    return;
                }
            }
            long cost = (long)WebGLFormats.reserve(format) * w * h * Math.max(1, chosen);
            if (bytes - render.reserved + cost > 67108864) gl.fail(0x505);
            else {
                int[] command = { format, w, h, chosen };
                if (chosen == 0 ? !gl.vertex(67, new int[] { format, w, h }, null) : !gl.vertex(148, command, null)) return;
                render.samples = chosen == 0 ? 0 : command[0];
                render.level = new Level(w, h, format, 0);
                bytes += (int)cost - render.reserved;
                render.reserved = (int)cost;
            }
        }
    }

    /** Returns the size, type or color encoding of an attached image.
     * 연결한 이미지의 성분 크기·형식 또는 색 인코딩을 반환한다.
     * @param read read binding / 읽기 바인딩 여부
     * @param point attachment / 연결 지점
     * @param key property / 속성
     * @return numeric value or null / 숫자 또는 null */
    private JsValue component(boolean read, int point, int key) {
        int[] values = { read ? 0x8ca8 : 0x8ca9, point, key };
        return gl.vertex(146, values, null) ? Js.num(values[0]) : Js.NULL;
    }

    /** Queries or replaces an attachment. / 연결 하나를 조회하거나 교체한다.
     * @param name method / 메소드
     * @param args arguments / 인수
     * @param read use the read target / 읽기 대상 사용 여부
     * @return query result / 조회 결과 */
    private JsValue attach(String name, JsValue[] args, boolean read) {
        Frame frame = read ? reader : this.frame;
        boolean layered = name.endsWith("TextureLayer");
        int point = Ops.toInt32(args[1]), key = layered ? 0 : Ops.toInt32(args[2]);
        int slot = point >= 0x8ce0 && point < 0x8ce0 + colors ? colorSlot(point - 0x8ce0) : point == 0x8d00 ? 1 : point == 0x8d20 ? 2 : point == 0x821a ? 3 : -1;
        boolean texture = layered || name.endsWith("Texture2D");
        int index = texture ? Ops.toInt32(args[layered ? 3 : 4]) : 0;
        int layer = layered ? Ops.toInt32(args[4]) : 0;
        // 빈 연결의 상태보다 잘못된 질의 열거값을 먼저 검사한다.
        if (gl.second && name.startsWith("get") && !(key >= 0x8210 && key <= 0x8217 || key >= 0x8cd0 && key <= 0x8cd4)) {
            gl.fail(0x500);
            return Js.NULL;
        }


        if (frame == null && gl.second && name.startsWith("get")) {
            if (point != 0x405 && point != 0x1801 && point != 0x1802) gl.fail(0x500);
            else if (key == 0x8cd0) return Js.num(gl.hasPlane(point) ? 0x8218 : 0);
            else if (!gl.hasPlane(point) && key == 0x8cd1) return Js.NULL;
            else if (!gl.hasPlane(point)) gl.fail(0x502);
            else if (key < 0x8210 || key > 0x8217) gl.fail(0x500);
            else return component(read, point == 0x405 ? 0x8ce0 : point == 0x1801 ? 0x8d00 : 0x8d20, key);
            return Js.NULL;
        }
        if (frame == null) gl.fail(0x502);
        else if (slot < 0) gl.fail(0x500);
        else if (name.startsWith("get")) {
            if (gl.second && slot == 3) {
                if (frame.slots[1] != frame.slots[2]) {
                    gl.fail(0x502);
                    return Js.NULL;
                }
                slot = 1;
            }
            JsObject o = frame.slots[slot];
            if (key == 0x8cd0) return Js.num(o == null ? 0 : o instanceof Texture ? 0x1702 : 0x8d41);
            if (o == null && gl.second && key == 0x8cd1) return Js.NULL;
            if (o == null) gl.fail(gl.second ? 0x502 : 0x500);
            else if (key == 0x8cd1) return o;
            else if (gl.second && key >= 0x8210 && key <= 0x8217) {
                if (point == 0x821a && key == 0x8211) gl.fail(0x502);
                else return component(read, point, key);
            }
            else if (key == 0x8210 && textures.hasSrgb()) {
                Level attached = level(frame, slot);
                int format = attached == null ? 0 : attached.storage;
                return Js.num(format == 0x8c40 || format == 0x8c42 || format == 0x8c43 ? 0x8c40 : 0x2601);
            }
            else if (o instanceof Texture && key == 0x8cd2) return Js.num(frame.levels[slot]);
            else if (o instanceof Texture && key == 0x8cd3) return Js.num(((Texture)o).target == 0x8513 ? frame.faces[slot] : 0);
            else if (gl.second && o instanceof Texture && key == 0x8cd4) return Js.num(frame.layers[slot]);
            else gl.fail(0x500);
        } else if (texture) {
            JsValue value = args[layered ? 2 : 3];
            Texture t = value instanceof Texture ? (Texture)value : null;
            // WebGL 2의 분리는 이미지 단계를 조회하지 않는다.
            if (gl.second && t == null) {
                index = 0;
                layer = 0;
            }
            if (layered && t != null) key = t.target;
            int limit = layered && key == 0x806f ? gl.object(101, 0x8073, 0, null) : 4096;
            int layers = layered && key == 0x8c1a ? gl.object(101, 0x88ff, 0, null) : limit;
            if (index < 0 || index > (gl.second ? 12 : 0) || (limit >> index) == 0 || layer < 0 || layer >= layers) gl.fail(0x501);
            else if (!layered && key != 0xde1 && (key < 0x8515 || key > 0x851a)) gl.fail(0x500);
            else if (!gl.second && slot != 0 || t != null && (t.owner != textures || t.id == 0
                    || (layered ? key != 0x806f && key != 0x8c1a : t.target != (key == 0xde1 ? key : 0x8513)))) gl.fail(0x502);
            else if (read ? gl.vertex(143, new int[] { point, t == null ? 0 : t.id, key, index, layer }, null)
                    : layered ? gl.vertex(133, new int[] { point, t == null ? 0 : t.id, index, layer }, null)
                    : gl.second ? gl.vertex(130, new int[] { point, t == null ? 0 : t.id, key, index }, null)
                    : gl.vertex(69, new int[] { point, t == null ? 0 : t.id, key }, null)) {
                // ES 3의 결합 연결은 그림자 슬롯 없이 두 연결 지점을 동시에 변경한다.
                for (int i = slot == 3 ? 1 : slot; i <= (slot == 3 ? 2 : slot); i++) {
                    replace(frame, i, t);
                    frame.faces[i] = key;
                    frame.levels[i] = index;
                    frame.layers[i] = layer;
                }
            }
        } else {
            Render r = args[3] instanceof Render ? (Render)args[3] : null;
            if (key != 0x8d41) gl.fail(0x500);
            else if (r != null && (r.owner != this || r.deleted || !r.bound)) gl.fail(0x502);
            else if (gl.second) {
                if (read ? gl.vertex(143, new int[] { point, r == null ? 0 : r.id, 0x8d41, 0, 0 }, null)
                        : gl.vertex(68, new int[] { point, r == null ? 0 : r.id }, null)) {
                    replace(frame, slot == 3 ? 1 : slot, r);
                    if (slot == 3) replace(frame, 2, r);
                }
            } else {
                replace(frame, slot, r);
                if (slot == 0) gl.object(68, point, r == null ? 0 : r.id, null);
                else auxiliary();
            }
        }
        return name.startsWith("get") ? Js.NULL : Js.UNDEFINED;
    }

    /** Checks if a pair of blit attachments names the same image.
     * 프레임버퍼 복사 시 양쪽에서 같은 이미지를 사용하는지 확인한다.
     * @param src read slot / 읽기 슬롯
     * @param dst draw slot / 쓰기 슬롯
     * @return true if identical / 동일하면 참 */
    private boolean identical(int src, int dst) {
        if (reader == null || frame == null) return reader == frame;
        JsObject item = reader.slots[src];
        return item != null && item == frame.slots[dst] && (!(item instanceof Texture)
                || reader.faces[src] == frame.faces[dst] && reader.levels[src] == frame.levels[dst]
                && reader.layers[src] == frame.layers[dst]);
    }

    /** Resolves unsized color storage for multisample comparisons.
     * 멀티샘플 비교에 사용할 색상 저장 형식을 구한다.
     * @param level color image / 색상 이미지
     * @return sized format / 크기 지정 형식 */
    private int sized(Level level) {
        if (level.storage == 0x1908) return level.type == 0x8033 ? 0x8056 : level.type == 0x8034 ? 0x8057 : 0x8058;
        if (level.storage == 0x1907) return level.type == 0x8363 ? 0x8d62 : 0x8051;
        return level.storage;
    }

    /** Copies color, depth and stencil planes between complete targets.
     * 완성된 두 대상 사이에서 색상·깊이·스텐실 평면을 복사한다.
     * @param args source and destination rectangles, mask and filter / 두 사각형·마스크·필터 */
    private void blit(JsValue[] args) {
        int[] v = new int[10];
        // 상태 조회 전에 좌표와 필터 인수를 모두 변환한다.
        for (int i = 0; i < v.length; i++) v[i] = Ops.toInt32(args[i]);
        int mask = v[8], filter = v[9];
        if (filter != 0x2600 && filter != 0x2601) {
            gl.fail(0x500);
            return;
        }
        if ((mask & ~0x4500) != 0) {
            gl.fail(0x501);
            return;
        }
        // 뒤집힌 사각형을 허용하되 차의 절댓값을 64비트로 확인한다.
        for (int i = 0; i < 8; i += 4) {
            if (Math.abs((long)v[i + 2] - v[i]) > Integer.MAX_VALUE || Math.abs((long)v[i + 3] - v[i + 1]) > Integer.MAX_VALUE) {
                gl.fail(0x501);
                return;
            }
        }
        if (status(true) != 0x8cd5 || status(false) != 0x8cd5) {
            gl.fail(0x506);
            return;
        }
        if (samples(false) != 0 || samples(true) != 0 && (v[0] != v[4] || v[1] != v[5] || v[2] != v[6] || v[3] != v[7])
                || (mask & 0x500) != 0 && filter != 0x2600
                || (mask & 0x100) != 0 && identical(1, 1) || (mask & 0x400) != 0 && identical(2, 2)) {
            gl.fail(0x502);
            return;
        }
        if ((mask & 0x4000) != 0) {
            if (reader == null ? backRead == 0 : source() == null) {
                gl.fail(0x502);
                return;
            }
            int selected = reader == null ? 0 : colorSlot(reader.source - 0x8ce0);
            int active = frame == null ? (backDraw == 0 ? 0 : 1) : frame.mask;
            // 하나의 읽기 원본과 활성화된 모든 출력의 동일성을 비교한다.
            for (int i = 0; i < outputs; i++) {
                if ((active & 1 << i) == 0) continue;
                Level destination = frame == null ? gl.backColor() : level(colorSlot(i));
                if (destination == null) continue;
                if (identical(selected, colorSlot(i)) || samples(true) != 0 && sized(reader == null ? gl.backColor() : source()) != sized(destination)) {
                    gl.fail(0x502);
                    return;
                }
            }
        }
        // 역방향 출력은 원본과 대상의 같은 축 끝점을 함께 교환해 동일한 대응 관계를 유지한다.
        for (int axis = 0; axis < 2; axis++) {
            if (v[4 + axis] <= v[6 + axis]) continue;
            // 두 사각형의 방향을 함께 바꾼다.
            for (int j = axis; j <= axis + 4; j += 4) {
                int tmp = v[j];
                v[j] = v[j + 2];
                v[j + 2] = tmp;
            }
        }
        if (mask == 0 || !gl.vertex(149, v.clone(), null)) return;
        if (filter == 0x2601 && samples(true) == 0 && mask == 0x4000) {
            Level bounds = reader == null ? gl.backColor() : source();
            // 경계에 걸친 선형 보간 표본은 가장자리 텍셀 중심까지 고정한다.
            int[][] horizontal = edges(v, 0, bounds.width), vertical = edges(v, 1, bounds.height);
            if (horizontal == null && vertical == null) return;
            // 두 축이 모두 잘린 모서리는 마지막에 다시 채운다.
            for (int i = -1; i < (horizontal == null ? 0 : horizontal.length); i++) {
                // 한 축만 고정하면 나머지 축에는 본래 보간을 유지한다.
                for (int j = -1; j < (vertical == null ? 0 : vertical.length); j++) {
                    if (i < 0 && j < 0) continue;
                    int[] strip = v.clone();
                    if (i >= 0) edge(strip, 0, horizontal[i]);
                    if (j >= 0) edge(strip, 1, vertical[j]);
                    if (!gl.vertex(149, strip, null)) return;
                }
            }
        }
    }

    /** Finds destination pixel centers sampling within half a texel of a clipped source edge.
     * 잘린 원본 가장자리에서 반 화소 이내를 읽는 출력 화소의 중심을 찾는다.
     * @param v blit arguments / 복사 인수
     * @param axis coordinate index / 좌표 번호
     * @param limit source extent / 원본 길이
     * @return edge texel and output span for each boundary / 각 경계의 표본과 출력 구간 */
    private int[][] edges(int[] v, int axis, int limit) {
        int a = v[axis], b = v[axis + 2], c = v[axis + 4], d = v[axis + 6];
        if (a == b || c == d || Math.min(a, b) >= 0 && Math.max(a, b) <= limit) return null;
        double scale = (double)(d - c) / (b - a);
        java.util.ArrayList<int[]> spans = new java.util.ArrayList<int[]>(2);
        // 왼쪽과 오른쪽 경계 모두 원본 범위 안에 중심이 있는 표본만 선택한다.
        for (int side = 0; side < 2; side++) {
            if (side == 0 ? Math.min(a, b) >= 0 : Math.max(a, b) <= limit) continue;
            double outer = c + ((side == 0 ? 0.0 : limit) - a) * scale;
            double inner = outer + (side == 0 ? 0.5 : -0.5) * scale;
            int first = Math.max(c, (int)Math.ceil(Math.min(outer, inner) - 0.5));
            int end = Math.min(d, (int)Math.ceil(Math.max(outer, inner) - 0.5));
            if (first < end) spans.add(new int[] { side == 0 ? 0 : limit - 1, first, end });
        }
        return spans.isEmpty() ? null : spans.toArray(new int[spans.size()][]);
    }

    /** Replaces one axis with an edge texel and its destination span.
     * 한 축을 가장자리 화소와 해당 출력 구간으로 대체한다.
     * @param v blit arguments / 복사 인수
     * @param axis coordinate index / 좌표 번호
     * @param span texel and range / 화소와 구간 */
    private void edge(int[] v, int axis, int[] span) {
        v[axis] = span[0];
        v[axis + 2] = span[0] + 1;
        v[axis + 4] = span[1];
        v[axis + 6] = span[2];
    }

    /** Selects a color source or the ordered output locations.
     * 읽기 색상 원본 또는 순서대로 나열한 출력 위치를 선택한다.
     * @param read select the source / 원본을 선택하면 참
     * @param input source or sequence / 원본 또는 출력 목록 */
    private void select(boolean read, JsValue input) {
        if (read) {
            int value = Ops.toInt32(input);
            if (value >= 0x8ce0 + colors && value < 0x8ce0 + 32) gl.fail(0x502);
            else if (value != 0 && value != 0x405 && (value < 0x8ce0 || value >= 0x8ce0 + colors)) gl.fail(0x500);
            else if (value != 0 && (reader == null) != (value == 0x405)) gl.fail(0x502);
            else if (gl.vertex(145, new int[] { value == 0x405 ? 0x8ce0 : value, 0 }, null)) {
                if (reader == null) backRead = value;
                else reader.source = value;
            }
            return;
        }
        if (!(input instanceof JsObject)) throw JsException.typeError("Expected draw buffer sequence");
        JsObject list = (JsObject)input;
        long size = (long)Ops.toLength(list.get("length"));
        if (size > outputs) {
            gl.fail(0x501);
            return;
        }
        int[] values = new int[(int)size];
        // 요소 조회 중 바인딩이 달라질 수 있어 자료를 먼저 변환한다.
        for (int i = 0; i < values.length; i++) values[i] = Ops.toInt32(list.get(Integer.toString(i)));
        if (frame == null && size != 1) {
            gl.fail(0x502);
            return;
        }
        int mask = 0;
        // 위치가 같은 색상 연결만 지정할 수 있으며 NONE은 그 위치를 끈다.
        for (int i = 0; i < values.length; i++) {
            if (values[i] == 0) continue;
            // 버퍼 열거값 자체가 잘못된 경우와 올바른 이름을 다른 위치에 사용한 경우를 구별한다.
            if (values[i] != 0x405 && (values[i] < 0x8ce0 || values[i] >= 0x8ce0 + 32)) {
                gl.fail(0x500);
                return;
            }
            if (values[i] != (frame == null ? 0x405 : 0x8ce0 + i)) {
                gl.fail(0x502);
                return;
            }
            mask |= 1 << i;
        }
        if (gl.vertex(144, new int[] { mask, values.length }, null)) {
            if (frame == null) backDraw = values[0];
            else frame.mask = mask;
        }
    }



    /** Validates a discard hint while retaining the initialized image, as permitted by WebGL 2.
     * WebGL 2가 허용하는 대로 초기화된 이미지를 유지하면서 버리기 힌트를 검증한다.
     * @param sub includes a rectangle / 사각형 지정 여부
     * @param args framebuffer and attachments / 프레임버퍼와 연결 목록 */
    private void invalidate(boolean sub, JsValue[] args) {
        int target = Ops.toInt32(args[0]);
        if (!(args[1] instanceof JsObject)) throw JsException.typeError("Expected attachment sequence");
        JsObject list = (JsObject)args[1];
        double count = Ops.toLength(list.get("length"));
        if (count > 1048576) throw JsException.rangeError("Too many attachments");
        boolean validDefault = true, validUser = true, beyond = false;
        // 요소 접근 중의 바인딩 변경을 반영하기 위해 두 대상별로 유효성을 모은다.
        for (int i = 0; i < count; i++) {
            int p = Ops.toInt32(list.get(Integer.toString(i)));
            validDefault &= p >= 0x1800 && p <= 0x1802;
            validUser &= p == 0x8d00 || p == 0x8d20 || p == 0x821a || p >= 0x8ce0 && p < 0x8ce0 + 32;
            beyond |= p >= 0x8ce0 + colors && p < 0x8ce0 + 32;
        }
        boolean negative = false;
        if (sub) {
            Ops.toInt32(args[2]);
            Ops.toInt32(args[3]);
            int width = Ops.toInt32(args[4]), height = Ops.toInt32(args[5]);
            negative = width < 0 || height < 0;
        }
        Frame f = target == 0x8ca8 ? reader : frame;
        if (target != 0x8d40 && target != 0x8ca8 && target != 0x8ca9) gl.fail(0x500);
        else if (negative) gl.fail(0x501);
        else if (f == null ? !validDefault : !validUser) gl.fail(0x500);
        else if (f != null && beyond) gl.fail(0x502);
    }

    /** Dispatches framebuffer and renderbuffer operations. / 프레임버퍼와 렌더버퍼 연산을 처리한다.
     * @param bridge script realm / 스크립트 영역
     * @param name operation / 연산
     * @param args arguments / 인수
     * @return result / 결과 */
    JsValue call(DomBridge bridge, String name, JsValue[] args) {
        if (name.startsWith("invalidate")) {
            invalidate(name.startsWith("invalidateSub"), args);
            return Js.UNDEFINED;
        }
        if ("blitFramebuffer".equals(name)) {
            blit(args);
            return Js.UNDEFINED;
        }
        if ("drawBuffers".equals(name) || "readBuffer".equals(name)) {
            select("readBuffer".equals(name), args[0]);
            return Js.UNDEFINED;
        }
        // WebIDL 객체 인수의 형식은 바인딩 상태나 장치 오류보다 먼저 확인한다.
        if ("framebufferTextureLayer".equals(name)) {
            if (!args[2].isNullOrUndefined() && !(args[2] instanceof Texture)) throw JsException.typeError("Expected WebGLTexture");
        } else if (name.startsWith("framebuffer") && !args[3].isNullOrUndefined()) {
            if ("framebufferTexture2D".equals(name)) {
                if (!(args[3] instanceof Texture)) throw JsException.typeError("Expected WebGLTexture");
            } else if (!(args[3] instanceof Render)) throw JsException.typeError("Expected WebGLRenderbuffer");
        }
        boolean fb = name.indexOf("Framebuffer") >= 0 || name.startsWith("framebuffer");
        if (name.startsWith("create")) {
            if (count >= 4096) {
                gl.fail(0x505);
                return Js.NULL;
            }
            int id = gl.object(fb ? 61 : 64, 0, 0, null);
            if (id == 0) return Js.NULL;
            count++;
            if (fb) return new Frame(this, bridge.getInterface("WebGLFramebuffer").getPrototype(), id);
            return new Render(this, bridge.getInterface("WebGLRenderbuffer").getPrototype(), id);
        }
        boolean test = name.startsWith("is"), delete = name.startsWith("delete");
        int target = test || delete ? 0 : Ops.toInt32(args[0]);
        if (!test && !delete && target != (fb ? 0x8d40 : 0x8d41)
                && !(fb && gl.second && (target == 0x8ca8 || target == 0x8ca9))) {
            gl.fail(0x500);
            if (name.startsWith("check")) return Js.num(0);
            return name.startsWith("get") ? Js.NULL : Js.UNDEFINED;
        }
        if (name.startsWith("check")) return Js.num(status(target == 0x8ca8));
        if (name.startsWith("framebuffer") || name.startsWith("getFramebuffer")) return attach(name, args, target == 0x8ca8);
        if (name.startsWith("renderbuffer")) {
            storage(args, name.endsWith("Multisample"));
            return Js.UNDEFINED;
        }
        if (name.startsWith("getRenderbuffer")) {
            int key = Ops.toInt32(args[1]);
            if (render == null) gl.fail(0x502);
            else if (key == 0x8d42) return Js.num(render.level.width);
            else if (key == 0x8d43) return Js.num(render.level.height);
            else if (key == 0x8d44) return Js.num(render.level.format);
            else if (gl.second && key == 0x8cab) return Js.num(render.samples);
            else if (key >= 0x8d50 && key <= 0x8d55) return Js.num(gl.object(71, key, 0, null));
            else gl.fail(0x500);
            return Js.NULL;
        }
        JsValue v = args[test || delete ? 0 : 1];
        if (!v.isNullOrUndefined() && !(fb ? v instanceof Frame : v instanceof Render)) throw JsException.typeError("Wrong WebGL object");
        Handle h = v instanceof Handle ? (Handle)v : null;
        if (test) return Js.bool(h != null && h.owner == this && h.bound && !h.deleted);
        if (h != null && h.owner != this) gl.fail(0x502);
        else if (delete) {
            if (h != null && !h.deleted) remove(h);
        } else if (h != null && h.deleted) gl.fail(0x502);
        else if (gl.vertex(fb ? 62 : 65, new int[] { h == null ? 0 : h.id, fb ? target : 0 }, null)) {
            if (h != null) h.bound = true;
            if (fb) {
                if (target != 0x8ca8) frame = (Frame)h;
                if (target != 0x8ca9) reader = (Frame)h;
            } else render = (Render)h;
        }
        return Js.UNDEFINED;
    }
}
