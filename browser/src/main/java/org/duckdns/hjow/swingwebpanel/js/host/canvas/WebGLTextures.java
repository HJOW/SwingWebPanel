package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.HashSet;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.num.Float16;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.ElementType;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrayObject;

/** Validates texture state and supplies initialized bytes to the device.
 * 텍스처 상태를 검증하고 초기화한 자료를 장치에 전달한다. */
final class WebGLTextures {
    /** Texture budget in bytes. / 텍스처 바이트 한도다. */
    private static final int BUDGET = 67108864;
    /** Context owner. / 소유 컨텍스트다. */
    private final WebGLContext gl;
    /** Pixel storage settings. / 화소 저장 설정이다. */
    private final WebGLPixels pixels;
    /** Image source lookup. / 이미지 원본 조회 담당이다. */
    private final CanvasBindings bindings;
    /** Bindings by unit and target. / 단위와 대상별 바인딩이다. */
    private final Texture[][] units;
    /** Active unit index. / 활성 단위 인덱스다. */
    private int active;
    /** Temporary bindings for incomplete textures. / 미완성 텍스처의 임시 바인딩이다. */
    private final int[] hidden = new int[32];
    /** Device copies used for a single draw. / 한 번 그리기에 쓰는 장치 복사본이다. */
    private final int[] copies = new int[32];
    /** Number of temporary replacements. / 임시 교체 수다. */
    private int changed;
    /** Bytes reserved by all levels. / 모든 단계에서 예약한 바이트다. */
    private int reserved;
    /** Live texture count. / 살아 있는 텍스처 수다. */
    private int count;

    /** Textures collected in this generation. / 현재 세대에서 수거된 텍스처 큐다. */
    private final ReferenceQueue<Texture> collected = new ReferenceQueue<Texture>();
    /** Keeps deletion records alive without rooting script objects. / 스크립트 객체를 붙잡지 않고 삭제 기록을 유지한다. */
    private final Set<Allocation> allocations = new HashSet<Allocation>();

    /** Keeps the device name and level metadata until release.
     * 해제할 때까지 장치 이름과 단계별 크기 정보를 보관한다. */
    private static final class Allocation extends WeakReference<Texture> {
        /** Device name or zero after explicit deletion. / 장치 이름이며 명시적으로 삭제한 뒤에는 0이다. */
        int name;
        /** Metadata only, with no references back to the script. / 스크립트를 참조하지 않는 메타데이터다. */
        final Level[] levels;

        /** Tracks a new device texture. / 새 장치 텍스처를 추적한다.
         * @param t script handle / 스크립트 핸들 */
        Allocation(Texture t) {
            super(t, t.owner.collected);
            name = t.id;
            levels = t.levels;
        }
    }

    /** Retires an allocation once, on the context's command stream.
     * 문맥 명령열에서 할당 하나를 한 번만 회수한다.
     * @param entry allocation / 할당 정보 */
    private void release(Allocation entry) {
        if (!allocations.remove(entry)) return;
        if (entry.name != 0) gl.object(51, entry.name, 0, null);
        count--;
        // 연결되어 있던 모든 면과 밉 단계의 예약량을 차감한다.
        for (Level level : entry.levels) reserved -= charge(level);
        entry.clear();
    }

    /** Drains unreachable handles before reserving more storage.
     * 새 저장소를 예약하기 전에 도달할 수 없는 핸들을 회수한다. */
    private void reclaim() {
        Allocation entry;
        // 바인딩과 프레임버퍼가 보유한 객체는 이 큐에 들어오지 않는다.
        while ((entry = (Allocation)collected.poll()) != null) release(entry);
    }

    /** One texture and its defined mip levels. / 한 텍스처와 정의한 밉 단계다. */
    static final class Texture extends JsObject {
        /** Context that allocated this object. / 객체를 할당한 컨텍스트다. */
        final WebGLTextures owner;
        /** Nonzero device name until deletion. / 삭제 전의 0이 아닌 장치 이름이다. */
        int id;
        /** Record for this device allocation. / 이 장치 할당의 회수 기록이다. */
        final Allocation allocation;
        /** Initial binding target. / 처음 연결한 대상이다. */
        int target;
        /** Retained attachment count. / 연결 참조 수다. */
        int refs;
        /** Minification filter. / 축소 필터다. */
        int min = 0x2702;
        /** Magnification filter. / 확대 필터다. */
        int mag = 0x2601;
        /** Wrapping along S. / S축 반복 방식이다. */
        int wrapS = 0x2901;
        /** Wrapping along T. / T축 반복 방식이다. */
        int wrapT = 0x2901;
        /** First sampled level. / 표본을 읽는 첫 단계다. */
        int base;
        /** Last permitted level. / 허용하는 마지막 단계다. */
        int max = 1000;
        /** Immutable level count, or zero for mutable storage. / 불변 단계 수이며 가변 저장소에서 0이다. */
        int immutable;

        /** Computes the clamped first level. / 범위를 제한한 첫 단계를 구한다.
         * @return effective base / 유효 시작 단계 */
        int first() { return immutable == 0 ? base : Math.min(base, immutable - 1); }

        /** Computes the clamped last level. / 범위를 제한한 마지막 단계를 구한다.
         * @return effective maximum / 유효 마지막 단계 */
        int last() { return immutable == 0 ? max : Math.max(first(), Math.min(max, immutable - 1)); }
        /** Depth comparison mode. / 깊이 비교 모드다. */
        int compare;
        /** Minimum level of detail. / 최소 세부 단계다. */
        float minLod = -1000;
        /** Maximum level of detail. / 최대 세부 단계다. */
        float maxLod = 1000;
        /** Thirteen levels per face. / 면마다 열세 단계다. */
        final Level[] levels = new Level[78];
        /** Checks all cube base faces without requiring a sampling mip chain.
         * 표본 읽기용 밉 체인을 요구하지 않고 큐브의 기본 여섯 면을 확인한다.
         * @return true for a complete cube base / 기본 여섯 면이 완전하면 참 */
        boolean cubeComplete() {
            Level base = levels[0];
            if (base == null || base.width <= 0 || base.width != base.height) return false;
            // 너비, 높이와 저장 형식이 모든 면에서 같아야 한다.
            for (int face = 1; face < 6; face++) {
                Level next = levels[face * 13];
                if (next == null || next.width != base.width || next.height != base.height
                        || next.storage != base.storage || next.type != base.type) return false;
            }
            return true;
        }

        /** Creates the script handle. / 스크립트 핸들을 만든다.
         * @param owner owner / 소유자
         * @param proto prototype / 프로토타입
         * @param id name / 이름 */
        Texture(WebGLTextures owner, JsObject proto, int id) {
            super(proto);
            this.owner = owner;
            this.id = id;
            allocation = id == 0 ? null : new Allocation(this);
            if (allocation != null) owner.allocations.add(allocation);
        }
    }

    /** Metadata for an initialized level. / 초기화한 단계의 정보다. */
    static final class Level {
        /** Width in pixels. / 화소 너비다. */
        final int width;
        /** Height in pixels. / 화소 높이다. */
        final int height;
        /** Pixel format. / 화소 형식이다. */
        final int format;
        /** Element type. / 원소 종류다. */
        final int type;
        /** Records a storage level. / 저장 단계 하나를 기록한다.
         * @param w width / 너비
         * @param h height / 높이
         * @param format format / 형식
         * @param type type / 종류 */
        Level(int w, int h, int format, int type) {
            this(w, h, format, type, format);
        }
        /** Internal storage format. / 내부 저장 형식이다. */
        final int storage;

        /** Records the transfer and storage formats separately. / 전송 형식과 저장 형식을 구분해 기록한다.
         * @param w width / 너비
         * @param h height / 높이
         * @param format transfer format / 전송 형식
         * @param type transfer type / 전송 종류
         * @param storage internal format / 내부 형식 */
        Level(int w, int h, int format, int type, int storage) {
            this(w, h, format, type, storage, 1);
        }

        /** Slice count. / 층 수다. */
        final int depth;

        /** Records a texture volume or array. / 입체 또는 배열 텍스처를 기록한다.
         * @param w width / 너비
         * @param h height / 높이
         * @param format transfer format / 전송 형식
         * @param type transfer type / 전송 종류
         * @param storage internal format / 내부 형식
         * @param depth slice count / 층 수 */
        Level(int w, int h, int format, int type, int storage, int depth) {
            this.depth = depth;
            this.storage = storage;
            width = w;
            height = h;
            this.format = format;
            this.type = type;
        }
    }

    /** Creates an empty set of units. / 빈 단위 목록을 만든다.
     * @param gl owner / 소유자
     * @param pixels storage state / 저장 상태
     * @param bindings image resolver / 이미지 조회 담당 */
    WebGLTextures(WebGLContext gl, WebGLPixels pixels, CanvasBindings bindings) {
        this.gl = gl;
        this.pixels = pixels;
        floatCaps = gl.object(106, 0, 0, null);
        this.bindings = bindings;
        units = new Texture[Math.max(1, Math.min(32, gl.object(58, 0x8b4d, 0, null)))][gl.second ? 4 : 2];
    }

    /** Device support for float storage and linear filtering. / 장치의 실수 저장·선형 필터 지원 표시다. */
    private final int floatCaps;
    /** Activated float storage extension. / 활성화한 실수 저장 확장이다. */
    private JsObject floating;
    /** Activated float linear sampling extension. / 활성화한 실수 선형 표본 확장이다. */
    private JsObject linear;
    /** WebGL 1 sRGB storage extension. / WebGL 1 sRGB 저장 확장이다. */
    private JsObject srgb;

    /** Reports the Windows Radeon ES 3 driver flag. / Windows Radeon ES 3 드라이버 표시를 반환한다.
     * @return true for the Radeon compatibility path / Radeon 호환 경로면 참 */
    boolean radeon() { return (floatCaps & 8) != 0; }

    /** Checks whether sRGB renderbuffer and encoding queries are enabled.
     * sRGB 렌더버퍼와 색 부호화 조회가 허용되는지 확인한다.
     * @return true when enabled / 활성화했으면 참 */
    boolean hasSrgb() { return srgb != null || gl.second && (floatCaps & 4) != 0; }

    /** Lists extensions backed by this device. / 이 장치에서 지원하는 확장을 열거한다.
     * @param realm script realm / 스크립트 영역
     * @return extension names / 확장 이름 */
    JsValue extensions(org.duckdns.hjow.swingwebpanel.js.JsRealm realm) {
        java.util.List<JsValue> names = new java.util.ArrayList<JsValue>();
        names.add(Js.str("WEBGL_lose_context"));
        if (!gl.second) names.add(Js.str("OES_vertex_array_object"));
        if (!gl.second && (floatCaps & 1) != 0) names.add(Js.str("OES_texture_float"));
        if ((floatCaps & 2) != 0) names.add(Js.str("OES_texture_float_linear"));
        if (!gl.second && (floatCaps & 4) != 0) names.add(Js.str("EXT_sRGB"));
        return realm.newArray(names.toArray(new JsValue[names.size()]));
    }

    /** Enables device-specific float support for this namespace.
     * 현재 이름 공간에서 장치별 실수 텍스처 기능을 활성화한다.
     * @param realm script realm / 스크립트 영역
     * @param name extension name / 확장 이름
     * @return extension object or null / 확장 객체 또는 null */
    JsValue enable(org.duckdns.hjow.swingwebpanel.js.JsRealm realm, String name) {
        if (!gl.second && "EXT_sRGB".equalsIgnoreCase(name) && (floatCaps & 4) != 0) {
            if (srgb == null) {
                srgb = realm.newObject();
                srgb.defineData("SRGB_EXT", Js.num(0x8c40), false, true, false);
                srgb.defineData("SRGB_ALPHA_EXT", Js.num(0x8c42), false, true, false);
                srgb.defineData("SRGB8_ALPHA8_EXT", Js.num(0x8c43), false, true, false);
                srgb.defineData("FRAMEBUFFER_ATTACHMENT_COLOR_ENCODING_EXT", Js.num(0x8210), false, true, false);
            }
            return srgb;
        }
        if (!gl.second && "OES_texture_float".equalsIgnoreCase(name) && (floatCaps & 1) != 0) {
            if (floating == null) floating = realm.newObject();
            return floating;
        }
        if ("OES_texture_float_linear".equalsIgnoreCase(name) && (floatCaps & 2) != 0) {
            if (linear == null) linear = realm.newObject();
            return linear;
        }
        return Js.NULL;
    }

    /** Returns the exposed unit limit. / 노출한 텍스처 단위 한도를 반환한다.
     * @return available slots / 사용 가능한 슬롯 수 */
    int unitCount() { return units.length; }

    /** Checks the full cube and mip chain, including WebGL 1 NPOT restrictions.
     * WebGL 1의 비거듭제곱 제한을 포함해 큐브와 밉 체인 전체를 검사한다.
     * @param t bound texture / 바인딩한 텍스처
     * @param sampler optional unit settings / 단위별 선택 설정
     * @return whether sampling is valid / 표본 읽기 가능 여부 */
    private boolean complete(Texture t, WebGLSamplers.Sampler sampler) {
        int min = sampler == null ? t.min : (int)sampler.values[1];
        int mag = sampler == null ? t.mag : (int)sampler.values[0];
        int compare = sampler == null ? t.compare : (int)sampler.values[5];
        int first = t.first(), last = t.last();
        if (first > 12 || first > last) return false;
        Level base = t.levels[first];
        if (base == null || base.width == 0 || base.height == 0 || base.depth == 0) return false;
        // 깊이 비교의 선형 필터는 실수 색상 텍스처 확장과 독립적이다.
        boolean depth = gl.second && WebGLFormats.depth(base.storage);
        boolean floating = gl.second ? !depth && WebGLFormats.fullFloat(base.storage) : base.type == 0x1406;
        if ((floating && linear == null || WebGLFormats.integer(base.storage) != 0 || depth && compare == 0)
                && (mag != 0x2600 || min != 0x2600 && min != 0x2700)) return false;
        boolean mips = min != 0x2600 && min != 0x2601;
        if (!gl.second && (Integer.bitCount(base.width) != 1 || Integer.bitCount(base.height) != 1)
                && (mips || t.wrapS != 0x812f || t.wrapT != 0x812f)) return false;
        // 모든 면에서 축소 필터가 읽을 수 있는 단계를 확인한다.
        for (int i = 0; i < (t.target == 0x8513 ? 6 : 1); i++) {
            int w = base.width, h = base.height, d = base.depth;
            // 배열의 층 수는 유지하고 입체 텍스처의 깊이는 매 단계에서 줄인다.
            for (int j = first; ; j++) {
                Level l = t.levels[i * 13 + j];
                if (l == null || l.width != w || l.height != h || l.depth != d || l.storage != base.storage || l.type != base.type) return false;
                if (!mips || j == last || w == 1 && h == 1 && (t.target != 0x806f || d == 1)) break;
                if (t.target == 0x806f) d = Math.max(1, d / 2);
                w = Math.max(1, w / 2);
                h = Math.max(1, h / 2);
            }
        }
        return true;
    }

    /** Counts sampled levels for a mutable RGBA8 texture with a missing prefix on affected drivers.
     * 일부 드라이버에서 앞 단계가 비어 있는 가변 RGBA8 텍스처의 표본 범위를 계산한다.
     * @param t complete texture / 완성된 텍스처
     * @param min effective minification filter / 유효 축소 필터
     * @return level count, zero if no copy is needed / 단계 수이며 복사가 필요 없으면 0 */
    private int partial(Texture t, int min) {
        if (!radeon() || !gl.second || t.target != 0x0de1 || t.immutable != 0
                || t.base == 0 || t.base == t.max || min == 0x2600 || min == 0x2601) return 0;
        Level base = t.levels[t.base];
        if (base.type != 0x1401 || base.storage != 0x1908 && base.storage != 0x8058) return 0;
        int end = Math.min(t.max, t.base + 31 - Integer.numberOfLeadingZeros(Math.max(base.width, base.height)));
        if (end == t.base) return 0;
        // 앞 단계가 일치하는 연속 체인은 장치가 그대로 축소할 수 있다.
        for (int i = t.base - 1; i >= 0; i--) {
            Level previous = t.levels[i], next = t.levels[i + 1];
            if (previous == null || previous.storage != base.storage || previous.type != base.type
                    || Math.max(1, previous.width / 2) != next.width || Math.max(1, previous.height / 2) != next.height) {
                return end - t.base + 1;
            }
        }
        return 0;
    }

    /** Validates sampler aliases and temporarily unbinds incomplete textures.
     * 샘플러 중복을 검사하고 미완성 텍스처를 일시 해제한다.
     * @param p current program / 현재 프로그램
     * @return whether the draw may proceed / 그릴 수 있는지 여부 */
    boolean prepare(WebGLPrograms.Program p) {
        if (p == null || !p.linked) return false;
        if (p.samplers.length == 0) return true;
        int[] targets = new int[units.length], types = new int[units.length];
        byte[] data = new byte[64];
        java.nio.ByteBuffer value = java.nio.ByteBuffer.wrap(data).order(java.nio.ByteOrder.nativeOrder());
        // 활성 샘플러만 확인하여 사용하지 않는 바인딩은 간섭하지 않게 한다.
        for (int i = 0; i < p.samplers.length; i += 2) {
            if (!gl.vertex(33, new int[] { p.id, p.samplers[i] }, data)) return false;
            int unit = value.getInt(0);
            int type = p.samplers[i + 1], target = WebGLFormats.sampler(type);
            if (unit < 0 || unit >= units.length || types[unit] != 0 && types[unit] != type || target > units[unit].length) {
                gl.fail(0x502);
                return false;
            }
            targets[unit] = target;
            types[unit] = type;
            Texture t = units[unit][target - 1];
            // 정수 샘플러와 실제 저장소의 부호는 기본 단계에서 판정한다.
            WebGLSamplers.Sampler sampler = gl.second ? gl.samplers.bound(unit) : null;
            if (t != null && complete(t, sampler)) {
                int compare = sampler == null ? t.compare : (int)sampler.values[5];
                int kind = type >= 0x8dd2 ? 2 : type >= 0x8dca ? 1 : 0;
                int storage = t.levels[t.first()].storage;
                boolean shadow = type == 0x8b62 || type == 0x8dc4 || type == 0x8dc5;
                if (WebGLFormats.integer(storage) != kind || shadow != (WebGLFormats.depth(storage) && compare != 0)) {
                    gl.fail(0x502);
                    return false;
                }
                // 불완전한 텍스처는 아래에서 읽기 대상에서 빠지므로 실제 피드백이 없다.
                if (gl.frames.writes(t, sampler == null ? t.min : (int)sampler.values[1])) {
                    gl.fail(0x502);
                    return false;
                }
            }
        }
        // 불완전한 텍스처는 장치가 임의 크기 텍스처를 지원하더라도 검정만 읽게 한다.
        for (int i = 0; i < targets.length; i++) {
            if (targets[i] == 0) continue;
            Texture t = units[i][targets[i] - 1];
            if (t == null) continue;
            WebGLSamplers.Sampler sampler = gl.second ? gl.samplers.bound(i) : null;
            boolean usable = complete(t, sampler);
            int levels = usable ? partial(t, sampler == null ? t.min : (int)sampler.values[1]) : 0;
            if (usable && levels == 0) continue;
            hidden[changed++] = 4 * i + targets[i] - 1;
            if (!gl.vertex(53, new int[] { 0x84c0 + i, 0 }, null)) {
                restore();
                return false;
            }
            if (levels > 0) {
                int shared = 0;
                // 동일 원본을 여러 단위에서 읽을 때 임시 저장소는 한 번만 만들고 역순 복구 시 마지막에 해제한다.
                for (int j = 0; j < changed - 1; j++) {
                    int pair = hidden[j];
                    if (copies[j] != 0 && units[pair / 4][pair % 4] == t) {
                        shared = copies[j];
                        break;
                    }
                }
                if (shared != 0) {
                    if (!gl.vertex(52, new int[] { t.target, shared }, null)) {
                        restore();
                        return false;
                    }
                    continue;
                }


                Level base = t.levels[t.base];
                int[] values = { t.base, levels, base.width, base.height, Float.floatToIntBits(t.minLod), Float.floatToIntBits(t.maxLod) };
                if (!gl.vertex(160, values, null)) {
                    restore();
                    return false;
                }
                copies[changed - 1] = values[0];
            } else if (!gl.vertex(52, new int[] { t.target, 0 }, null)) {
                restore();
                return false;
            }
        }
        return true;
    }

    /** Restores the caller's bindings even if drawing failed. / 그리기 실패 시에도 호출자 바인딩을 복원한다. */
    void restore() {
        if (changed == 0) return;
        // 원래 활성 단위는 마지막에 복구한다.
        while (changed > 0) {
            int pair = hidden[--changed];
            Texture t = units[pair / 4][pair % 4];
            gl.object(53, 0x84c0 + pair / 4, 0, null);
            gl.object(52, t.target, t.id, null);
            if (copies[changed] != 0) {
                gl.object(51, copies[changed], 0, null);
                copies[changed] = 0;
            }
        }
        gl.object(53, 0x84c0 + active, 0, null);
    }

    /** Reads texture state. / 텍스처 상태를 읽는다.
     * @param key parameter / 매개변수
     * @return result or Java null for unrelated keys / 결과 또는 다른 항목이면 null */
    JsValue get(int key) {
        if (key == 0x84e0) return Js.num(0x84c0 + active);
        if (gl.second && key == 0x8919) {
            WebGLSamplers.Sampler sampler = gl.samplers.bound(active);
            return sampler == null ? Js.NULL : sampler;
        }

        if (key == 0x8069 || key == 0x8514 || gl.second && (key == 0x806a || key == 0x8c1d)) {
            Texture t = units[active][key == 0x8069 ? 0 : key == 0x8514 ? 1 : key == 0x806a ? 2 : 3];
            return t == null ? Js.NULL : t;
        }
        if (key == 0x8b4d) return Js.num(units.length);
        if (key == 0x0d33 || key == 0x851c) return Js.num(Math.min(4096, gl.object(58, key, 0, null)));
        if (key == 0x8872 || key == 0x8b4c) return Js.num(Math.min(units.length, gl.object(58, key, 0, null)));
        return null;
    }

    /** Maps each legal binding point to its own slot. / 연결 대상별 슬롯을 찾는다.
     * @param target binding point / 연결 대상
     * @return slot or minus one / 슬롯 또는 -1 */
    private int point(int target) {
        if (target == 0x0de1) return 0;
        if (target == 0x8513) return 1;
        if (gl.second && target == 0x806f) return 2;
        return gl.second && target == 0x8c1a ? 3 : -1;
    }

    /** Resolves the bound target. / 연결한 대상을 확인한다.
     * @param target binding target / 대상
     * @return bound object or null / 연결 객체 또는 null */
    private Texture binding(int target) {
        if (point(target) < 0) {
            gl.fail(0x500);
            return null;
        }
        Texture texture = units[active][point(target)];
        if (texture == null) gl.fail(0x502);
        return texture;
    }

    /** Accounts for one level. / 한 단계의 크기를 계산한다.
     * @param level existing level or null / 이전 단계 또는 null
     * @return byte charge / 예약량 */
    private int charge(Level level) {
        if (level == null) return 0;
        // 크기가 지정된 내부 형식은 전송 원소가 아닌 실제 저장 형식으로 계산한다.
        int size = level.storage == level.format && level.type == 0x1406 ? 16 : WebGLFormats.reserve(level.storage);
        // 크기가 지정된 8비트 RGB는 알파가 없는 논리 채널 세 개를 예약한다.
        if (level.storage == 0x8051 || level.storage == 0x8c41 || level.storage == 0x8d7d || level.storage == 0x8d8f) size = 3;
        long bytes = (long)level.width * level.height * level.depth * size;
        return (int)Math.min(BUDGET + 1, bytes);
    }

    /** Generates and accounts for the complete mip chain. / 전체 밉 체인을 만들고 크기를 반영한다.
     * @param texture bound texture / 연결한 텍스처 */
    private void generate(Texture texture) {
        int startLevel = texture.first(), endLevel = texture.last();
        if (startLevel > 12 || startLevel > endLevel) {
            gl.fail(0x502);
            return;
        }
        int faces = texture.target == 0x8513 ? 6 : 1;
        Level[] next = texture.levels.clone();
        int total = reserved;
        // 큐브의 모든 면이 같은 기본 크기와 형식을 가져야 한다.
        for (int i = 0; i < faces; i++) {
            int start = i * 13 + startLevel;
            Level base = next[start];
            // WebGL 1의 EXT_sRGB 형식에서는 ES 3 드라이버가 허용해도 자동 밉맵을 생성하지 않는다.
            if (base == null || WebGLFormats.integer(base.storage) != 0 || WebGLFormats.depth(base.storage)
                    || base.storage == 0x8c3a || base.storage == 0x8c3d || base.type == 0x1406 || base.type == 0x140b || base.type == 0x1400
                    || base.width == 0 || base.height == 0 || base.depth == 0 || base.storage == 0x8c41
                    || !gl.second && (base.format == 0x8c40 || base.format == 0x8c42
                    || Integer.bitCount(base.width) != 1 || Integer.bitCount(base.height) != 1)
                    || base.width != next[startLevel].width || base.height != next[startLevel].height
                    || base.storage != next[startLevel].storage || base.type != next[startLevel].type) {
                gl.fail(0x502);
                return;
            }
            // 각 축이 1이 될 때까지 반씩 줄인다.
            for (int level = 1; startLevel + level <= Math.min(12, endLevel)
                    && ((base.width >> (level - 1)) > 1 || (base.height >> (level - 1)) > 1
                    || texture.target == 0x806f && (base.depth >> (level - 1)) > 1); level++) {
                Level mip = new Level(Math.max(1, base.width >> level), Math.max(1, base.height >> level), base.format, base.type, base.storage,
                        texture.target == 0x806f ? Math.max(1, base.depth >> level) : base.depth);
                total += charge(mip) - charge(next[start + level]);
                next[start + level] = mip;
            }
        }
        // 1×1 배열의 층 수는 밉맵 축이 아니다. 생성할 단계가 없으면 장치 명령도 생략한다.
        Level first = next[startLevel];
        if (startLevel == endLevel) return;
        if (first.width == 1 && first.height == 1 && (texture.target != 0x806f || first.depth == 1)) return;
        if (total > BUDGET) gl.fail(0x505);
        else if (gl.vertex(57, new int[] { texture.target, 0 }, null)) {
            reserved = total;
            System.arraycopy(next, 0, texture.levels, 0, next.length);
        }
    }

    /** Returns the byte size for a valid WebGL 1 color pair.
     * 유효한 WebGL 1 색 형식 조합의 바이트 크기를 반환한다.
     * @param format color format / 색 형식
     * @param type element type / 원소 형식
     * @return bytes per pixel or zero / 화소당 바이트 또는 0 */
    private int size(int format, int type) {
        if (srgb != null && (format == 0x8c40 || format == 0x8c42)) {
            if (type == 0x1401) return format == 0x8c40 ? 3 : 4;
            gl.fail(0x502);
            return 0;
        }
        if (type == 0x1406 && floating != null) return size(format, 0x1401) * 4;
        if (type == 0x1401) {
            if (format == 0x1908) return 4;
            if (format == 0x1907) return 3;
            if (format == 0x190a) return 2;
            if (format == 0x1906 || format == 0x1909) return 1;
        } else if (type == 0x8363 || type == 0x8033 || type == 0x8034) {
            if (format == (type == 0x8363 ? 0x1907 : 0x1908)) return 2;
            gl.fail(0x502);
            return 0;
        }
        gl.fail(gl.second && WebGLFormats.transfer(format, type) ? 0x502 : 0x500);
        return 0;
    }

    /** Encodes a normalized byte in a signless floating-point field.
     * 정규화한 바이트를 부호 없는 실수 필드로 변환한다.
     * @param channel color channel / 색 성분
     * @param bits fraction bits / 가수 비트 수
     * @return encoded value / 인코딩한 값 */
    private static int mini(int channel, int bits) {
        if (channel == 0) return 0;
        double value = channel / 255.0;
        int exponent = 0;
        // 0이 아닌 8비트 입력은 모두 정규수 범위다.
        while (value < 1.0) {
            value *= 2;
            exponent--;
        }
        return ((15 + exponent) << bits) + (int)Math.rint((value - 1.0) * (1 << bits));
    }

    /** Stores a normalized DOM channel as a little-endian float.
     * DOM 성분을 정규화하고 리틀 엔디언 실수로 저장한다.
     * @param out target / 출력
     * @param pos byte position / 바이트 위치
     * @param value channel / 성분
     * @return next position / 다음 위치 */
    private static int channel(byte[] out, int pos, int value) {
        int bits = Float.floatToRawIntBits(value / 255f);
        // 네 바이트 모두 한도 안에 할당한 연속 출력에 기록한다.
        for (int j = 0; j < 4; j++) out[pos++] = (byte)(bits >>> (j * 8));
        return pos;
    }

    /** Copies typed input into a tightly packed buffer. / 형식 배열을 연속 버퍼에 복사한다.
     * @param input source / 원본
     * @param format external format / 외부 형식
     * @param w width / 너비
     * @param h height / 높이
     * @param bpp bytes per pixel / 화소당 바이트
     * @param type element type / 원소 형식
     * @param sub partial update / 부분 갱신 여부
     * @param depth slice count or minus one for 2D / 층 수 또는 2D의 경우 -1
     * @param offset starting element or buffer byte / 시작 원소 또는 버퍼 바이트
     * @return initialized bytes or null / 초기화한 자료 또는 null */
    private byte[] typed(JsValue input, int format, int w, int h, int bpp, int type, boolean sub, long offset, int depth) {
        int slices = depth < 0 ? 1 : depth;
        if (depth >= 0 && !input.isNullOrUndefined() && (pixels.flip || pixels.multiply)) {
            gl.fail(0x502);
            return null;
        }
        WebGLBuffers.Buffer pbo = gl.second ? gl.buffers.bound(0x88ec) : null;
        int row = w * bpp, start, length;
        byte[] data;
        if (pbo != null || gl.second && !(input instanceof JsObject) && !input.isNullOrUndefined()) {
            if (pbo == null || input instanceof JsObject || input.isNullOrUndefined() || gl.buffers.busy(pbo)
                    || pixels.flip || pixels.multiply) {
                gl.fail(0x502);
                return null;
            }
            int unit = WebGLFormats.element(type).getSize();
            if (offset < 0 || offset % unit != 0) {
                gl.fail(offset < 0 ? 0x501 : 0x502);
                return null;
            }
            start = (int)offset;
            data = pbo.bytes;
            length = data.length - start;
        } else if (input.isNullOrUndefined()) {
            if (!sub) return new byte[row * h * slices];
            gl.fail(0x501);
            return null;
        } else {
            if (type == 0x8dad) {
                gl.fail(sub ? 0x500 : 0x502);
                return null;
            }
            if (!(input instanceof TypedArrayObject)) throw JsException.typeError("Expected texture array");
            TypedArrayObject view = (TypedArrayObject) input;
            boolean compatible = type == 0x1401 ? view.getType() == ElementType.UINT8 || view.getType() == ElementType.UINT8_CLAMPED
                    : view.getType() == WebGLFormats.element(type);
            long skip = offset * view.getType().getSize();
            if (view.getBuffer().isDetached() || view.isOutOfBounds() || !compatible || skip > view.getByteLength()) {
                gl.fail(0x502);
                return null;
            }
            data = view.getBuffer().getData();
            start = view.getByteOffset() + (int)skip;
            length = view.getByteLength() - (int)skip;
        }
        int[] rows = pixels.rows(false, w, h, bpp, length, depth);
        if (rows == null) return null;
        byte[] result = new byte[row * h * slices];
        if (result.length == 0) return result;
        // 층 사이의 패딩은 전송할 자료에서 제외한다.
        for (int z = 0; z < slices; z++) {
            int origin = start + rows[0] + z * rows[2];
            // 마지막 행 뒤의 패딩은 필요하지 않다.
            for (int i = 0; i < h; i++) {
                int pos = (z * h + (pixels.flip ? h - i - 1 : i)) * row;
                System.arraycopy(data, origin + rows[1] * i, result, pos, row);
            }
        }
        // ES 3.0 §3.8.3의 깊이 변환은 실수 형식에도 적용한다. 스텐실과 원본 버퍼는 보존한다.
        if (format == 0x1902 && type == 0x1406 || format == 0x84f9 && type == 0x8dad) {
            java.nio.ByteBuffer packed = java.nio.ByteBuffer.wrap(result).order(java.nio.ByteOrder.nativeOrder());
            // 각 화소의 첫 번째 32비트가 깊이 성분이다.
            for (int i = 0; i < result.length; i += bpp) {
                float value = packed.getFloat(i);
                if (value < 0 || value > 1) packed.putFloat(i, value < 0 ? 0f : 1f);
            }
        }

        boolean hasAlpha = format == 0x1908 || format == 0x190a || format == 0x8c42 || format == 0x8d99;
        if (pixels.multiply && hasAlpha && type == 0x140b) {
            java.nio.ByteBuffer packed = java.nio.ByteBuffer.wrap(result).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            // 반정밀도 값을 정규화하지 않고 색 성분에 알파를 곱한다.
            for (int i = 0; i < result.length; i += bpp) {
                double a = Float16.decode(packed.getShort(i + bpp - 2) & 65535);
                // 알파 앞의 모든 색 성분을 갱신한다.
                for (int j = i; j < i + bpp - 2; j += 2) {
                    packed.putShort(j, (short)Float16.encode(Float16.decode(packed.getShort(j) & 65535) * a));
                }
            }
        }
        if (pixels.multiply && hasAlpha && type == 0x1406) {
            java.nio.ByteBuffer packed = java.nio.ByteBuffer.wrap(result).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            // 정규화 범위를 넘는 실수 성분도 자르지 않고 알파를 곱한다.
            for (int i = 0; i < result.length; i += bpp) {
                float a = packed.getFloat(i + bpp - 4);
                // 마지막 알파 성분은 그대로 둔다.
                for (int j = i; j < i + bpp - 4; j += 4) packed.putFloat(j, packed.getFloat(j) * a);
            }
        }
        if (pixels.multiply && type == 0x8368 && format == 0x1908) {
            java.nio.ByteBuffer packed = java.nio.ByteBuffer.wrap(result).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            // 상위 두 비트의 알파를 아래쪽 세 성분에 적용한다.
            for (int i = 0; i < result.length; i += 4) {
                int color = packed.getInt(i), a = color >>> 30, word = a << 30;
                // 채널 사이의 올림은 각 성분에서 차단한다.
                for (int j = 0; j < 30; j += 10) word |= ((color >>> j & 1023) * a + 1) / 3 << j;
                packed.putInt(i, word);
            }
        }
        if (pixels.multiply && (type == 0x8033 || type == 0x8034)) {
            java.nio.ByteBuffer packed = java.nio.ByteBuffer.wrap(result).order(java.nio.ByteOrder.nativeOrder());
            // 5551의 알파는 한 비트이고 4444의 각 채널은 0부터 15까지다.
            for (int i = 0; i < result.length; i += 2) {
                int color = packed.getShort(i) & 0xffff;
                if (type == 0x8034) {
                    if ((color & 1) == 0) packed.putShort(i, (short) 0);
                } else {
                    int alpha = color & 15, word = alpha;
                    // 성분 하나씩 반올림하여 원래 자리로 되돌린다.
                    for (int shift = 4; shift <= 12; shift += 4) {
                        word |= (((color >>> shift & 15) * alpha + 7) / 15) << shift;
                    }
                    packed.putShort(i, (short) word);
                }
            }
        }
        if (pixels.multiply && hasAlpha && type == 0x1401) {
            // RGBA 또는 휘도와 알파 조합에만 투명도를 곱한다.
            for (int i = 0; i < result.length; i += bpp) {
                int a = result[i + bpp - 1] & 255;
                // 알파 이외의 성분만 갱신한다.
                for (int j = 0; j < bpp - 1; j++) result[i + j] = (byte)(((result[i + j] & 255) * a + 127) / 255);
            }
        }
        return result;
    }

    /** Converts a top-down canvas image into the requested GL color layout.
     * 위에서 시작하는 캔버스 이미지를 요청한 GL 색 배치로 변환한다.
     * @param image source image / 원본 이미지
     * @param format color format / 색 형식
     * @param type component type / 성분 형식
     * @param bpp byte width / 바이트 너비
     * @param w selected width / 선택한 너비
     * @param h selected height / 선택한 높이
     * @param depth slice count or minus one for 2D / 층 수 또는 2D의 경우 -1
     * @param bitmap true for an ImageBitmap source / ImageBitmap 원본이면 참
     * @return packed data / 연속 자료 */
    private byte[] convert(CanvasImage image, int format, int type, int bpp, int w, int h, int depth, boolean bitmap) {
        // ImageBitmap에는 생성 시의 방향과 알파 정책을 사용하며 UNPACK 상태를 중복 적용하지 않는다.
        boolean flip = !bitmap && pixels.flip;
        boolean multiply = bitmap ? image.multiplyOnUpload : pixels.multiply;
        int left = pixels.layout[5], top = pixels.layout[4];
        int slices = depth < 0 ? 1 : depth;
        int pitch = pixels.layout[7] == 0 ? h : pixels.layout[7];
        long start = top + (depth < 0 ? 0L : (long)pixels.layout[6] * pitch);
        if (left > image.getWidth() - w || slices > 0 && start + (slices - 1L) * pitch > image.getHeight() - h) {
            gl.fail(0x502);
            return null;
        }
        byte[] out = new byte[w * h * slices * bpp];
        if (out.length == 0) return out;
        int[] colors = !bitmap && pixels.conversion == 0 ? image.sourcePixels : image.getPixels();
        // 행 방향과 색상 변환을 원본에 영향을 주지 않는 배열에서 수행한다.
        for (int row = 0; row < h * slices; row++) {
            int y = (int)start + row / h * pitch + row % h;
            if (flip) y = image.getHeight() - 1 - y;
            int pos = row * w * bpp;
            // 각 화소를 대상 형식의 성분 순서로 변환한다.
            for (int x = 0; x < w; x++) {
                int argb = colors[y * image.getWidth() + left + x], a = argb >>> 24;
                int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
                if (multiply) {
                    r = (r * a + 127) / 255;
                    g = (g * a + 127) / 255;
                    b = (b * a + 127) / 255;
                }
                if (type == 0x8368 || type == 0x8c3b) {
                    int word = type == 0x8368 ? (r * 1023 + 127) / 255 | (g * 1023 + 127) / 255 << 10
                            | (b * 1023 + 127) / 255 << 20 | (a * 3 + 127) / 255 << 30
                            : mini(r, 6) | mini(g, 6) << 11 | mini(b, 5) << 22;
                    // 하위 바이트부터 한 워드를 쓴다.
                    for (int j = 0; j < 4; j++) out[pos++] = (byte)(word >>> (8 * j));
                } else if (type == 0x140b || format == 0x1903 || format == 0x8227) {
                    int count = bpp / WebGLFormats.element(type).getSize();
                    // RED·RG는 알파 대신 앞쪽 성분만 저장한다.
                    for (int j = 0; j < count; j++) {
                        int value = j == 0 ? r : j == 1 ? g : j == 2 ? b : a;
                        if (type == 0x1406) pos = channel(out, pos, value);
                        else if (type == 0x140b) {
                            int bits = Float16.encode(value / 255.0);
                            out[pos++] = (byte)bits;
                            out[pos++] = (byte)(bits >> 8);
                        } else out[pos++] = (byte)value;
                    }
                } else if (type == 0x1406) {
                    if (format == 0x1907 || format == 0x1908) {
                        pos = channel(out, pos, r);
                        pos = channel(out, pos, g);
                        pos = channel(out, pos, b);
                    } else if (format != 0x1906) pos = channel(out, pos, r);
                    if (format != 0x1907 && format != 0x1909) pos = channel(out, pos, a);
                } else if (type != 0x1401) {
                    int word = type == 0x8363 ? (r >> 3 << 11) | (g >> 2 << 5) | (b >> 3)
                            : type == 0x8033 ? (r >> 4 << 12) | (g >> 4 << 8) | (b >> 4 << 4) | (a >> 4)
                            : (r >> 3 << 11) | (g >> 3 << 6) | (b >> 3 << 1) | (a >> 7);
                    out[pos++] = (byte)word;
                    out[pos++] = (byte)(word >> 8);
                } else {
                    if (format == 0x1907 || format == 0x1908) {
                        out[pos++] = (byte)r;
                        out[pos++] = (byte)g;
                        out[pos++] = (byte)b;
                    } else if (format != 0x1906) out[pos++] = (byte)r;
                    if (format != 0x1907 && format != 0x1909) out[pos++] = (byte)a;
                }
            }
        }
        return out;
    }

    /** Checks the selected subresource before uploading. / 업로드 전에 선택한 하위 자원을 확인한다.
     * @param bridge realm / 영역
     * @param sub partial upload / 부분 업로드
     * @param volume uses a slice count / 층 수 사용 여부
     * @param args script arguments / 스크립트 인수 */
    private void upload(DomBridge bridge, boolean sub, JsValue[] args, boolean volume) {
        boolean dom = !volume && args.length == (sub ? 7 : 6);
        if (!dom && args.length < 9) throw JsException.typeError("Invalid texture overload");
        int face = Ops.toInt32(args[0]), level = Ops.toInt32(args[1]);
        int internal = sub ? 0 : Ops.toInt32(args[2]);
        int x = sub ? Ops.toInt32(args[2]) : 0, y = sub ? Ops.toInt32(args[3]) : 0;
        int z = volume && sub ? Ops.toInt32(args[4]) : 0;
        int index = sub ? (volume ? 5 : 4) : 3;
        int w = dom ? 0 : Ops.toInt32(args[index]), h = dom ? 0 : Ops.toInt32(args[index + 1]);
        int depth = volume ? Ops.toInt32(args[index + 2]) : 1;
        int border = dom || sub ? 0 : Ops.toInt32(args[volume ? 6 : 5]);
        int at = dom ? (sub ? 4 : 3) : volume ? (sub ? 8 : 7) : 6;
        int format = Ops.toInt32(args[at]), type = Ops.toInt32(args[at + 1]);
        JsValue source = args[at + 2];
        boolean explicit = !dom && gl.second && source instanceof JsObject && !(source instanceof TypedArrayObject)
                && !(source instanceof org.duckdns.hjow.swingwebpanel.js.builtins.typed.DataViewObject);
        long offset = !gl.second || dom ? 0 : source instanceof TypedArrayObject && args.length > at + 3 ? Ops.toUint32(args[at + 3])
                : !(source instanceof JsObject) && !source.isNullOrUndefined() ? WebGLBuffers.offset(source) : 0;
        CanvasImage image = null;
        if (dom || explicit) {
            if (gl.second && gl.buffers.bound(0x88ec) != null) {
                gl.fail(0x502);
                return;
            }
            try {
                if (org.duckdns.hjow.swingwebpanel.js.host.web.BlobBytes.bytes(source) != null) {
                    throw JsException.typeError("Blob is not a texture source");
                }
                image = bindings.bitmapSource(source);
                if (!image.isOriginClean()) throw DomException.security("Cross-origin texture source");
            } catch (DomException ex) {
                if ("SecurityError".equals(ex.getName())) throw bridge.domError(ex);
                gl.fail(0x501);
                return;
            }
            if (dom) {
                w = image.getWidth();
                h = image.getHeight();
            }
            // 고유 길이가 없는 SVG는 업로드하는 순간의 요소 치수를 사용한다.
            if (dom && image.defaultViewport) {
                org.duckdns.hjow.swingwebpanel.dom.Element element = (org.duckdns.hjow.swingwebpanel.dom.Element)
                        DomBridge.targetOf(source, org.duckdns.hjow.swingwebpanel.dom.Element.class);
                if (element != null) {
                    w = CanvasImage.viewportDimension(element, "width");
                    h = CanvasImage.viewportDimension(element, "height");
                }
            }
        }
        boolean cube = face >= 0x8515 && face <= 0x851a;
        if (volume ? point(face) < 2 : !cube && face != 0x0de1) {
            gl.fail(0x500);
            return;
        }
        int bpp = -1;
        if (!gl.second) {
            bpp = size(format, type);
            if (bpp == 0) return;
            if (!sub && internal != format) {
                gl.fail(0x502);
                return;
            }
        }
        int limit = face == 0x806f ? Math.min(4096, gl.object(101, 0x8073, 0, null)) : 4096;
        int layers = face == 0x8c1a ? Math.min(4096, gl.object(101, 0x88ff, 0, null)) : limit >> level;
        if (level < 0 || level > 12 || border != 0 || w < 0 || h < 0 || w > (limit >> level) || h > (limit >> level)
                || volume && ((limit >> level) == 0 || z < 0 || depth < 0 || depth > layers)
                || x < 0 || y < 0 || !sub && cube && w != h
                || !gl.second && !sub && level > 0 && (Integer.bitCount(w) > 1 || Integer.bitCount(h) > 1)) {
            gl.fail(0x501);
            return;
        }
        Texture texture = binding(cube ? 0x8513 : face);
        if (texture == null) return;
        int slot = (cube ? (face - 0x8515) * 13 : 0) + level;
        Level old = texture.levels[slot];
        if (!sub && texture.immutable != 0) {
            gl.fail(0x502);
            return;
        }
        if (gl.second) {
            int storage = sub && old != null ? old.storage : internal;
            if (!WebGLFormats.transfer(format, type) || image != null && storage == 0x906f) {
                gl.fail(0x500);
                return;
            }
            bpp = WebGLFormats.bytes(storage, format, type, image != null);
            // 정의되지 않은 내부 형식과 알려진 형식 사이의 조합 오류를 구분한다.
            if (!sub && bpp < 0 && (storage < 0x1906 || storage > 0x190a)) {
                gl.fail(0x501);
                return;
            }


            if (bpp < 0 && storage == format) bpp = size(format, type);
            if (bpp <= 0 || face == 0x806f && WebGLFormats.depth(storage)) {
                gl.fail(0x502);
                return;
            }
        }
        if (sub && (old == null || format != old.format || type != old.type && old.storage == old.format)) {
            gl.fail(0x502);
            return;
        }
        if (sub && (x > old.width - w || y > old.height - h || z > old.depth - depth)) {
            gl.fail(0x501);
            return;
        }
        Level next = sub ? old : new Level(w, h, format, type, internal, depth);
        int total = reserved - charge(old) + charge(next);
        long required = (long)w * h * depth * bpp;
        // 입력 버퍼 자체가 모자란 경우 장치 메모리 한도보다 먼저 전송 오류를 보고한다.
        if (gl.second && source instanceof TypedArrayObject) {
            TypedArrayObject view = (TypedArrayObject)source;
            if (required > view.getByteLength() - offset * view.getType().getSize()) {
                gl.fail(0x502);
                return;
            }
        }
        if (total > BUDGET || required > BUDGET) {
            gl.fail(0x505);
            return;
        }
        // 최대 크기와 저장 예산을 확인한 뒤에만 표시용 래스터를 확대한다.
        if (dom && (w != image.getWidth() || h != image.getHeight())) {
            int[] pixels = w == 0 || h == 0 ? new int[0] : BitmapOps.render(image, 0, 0,
                    image.getWidth(), image.getHeight(), w, h, false, BitmapOps.HIGH);
            image = new CanvasImage(w, h, pixels, true);
        }
        // DOM 입력은 동일한 RGB(A) 성분 순서로 전달하고 장치의 표본 추출 시 선형화한다.
        int channels = format == 0x8c40 ? 0x1907 : format == 0x8c42 ? 0x1908 : format;
        if (channels == 0x8d94) channels = 0x1903;
        else if (channels == 0x8228) channels = 0x8227;
        else if (channels == 0x8d98) channels = 0x1907;
        else if (channels == 0x8d99) channels = 0x1908;
        byte[] bytes = image != null ? convert(image, channels, type, bpp, w, h, volume ? depth : -1, DomBridge.targetOf(source, ImageBitmapValue.class) != null)
                : typed(source, format, w, h, bpp, type, sub, offset, volume ? depth : -1);
        // 일부 ES 장치가 ALPHA 실수 저장을 거부하므로 실제 저장은 동일한 (0,0,0,A) 표본을 갖는 RGBA로 한다.
        if (bytes != null && format == 0x1906 && type == 0x1406) {
            byte[] expanded = new byte[bytes.length * 4];
            // 원래 실수 비트를 유지하며 알파 성분에만 복사한다.
            for (int i = 0; i < bytes.length; i += 4) System.arraycopy(bytes, i, expanded, 4 * i + 12, 4);
            bytes = expanded;
            format = 0x1908;
        }
        int[] command = { face, level, x, y, w, h, format, type };
        // 일부 ES 장치는 나머지 면이 없으면 첫 면 이외의 전체 교체도 부분 갱신으로 처리하지 못한다.
        // 기존 크기와 형식이 일치하는 전체 면일 때만 같은 저장 형식으로 다시 정의한다.
        boolean replaceFace = sub && texture.immutable == 0 && cube && x == 0 && y == 0 && w == old.width && h == old.height;
        int op = sub && !replaceFace ? 56 : 55;
        if (volume) {
            op = sub ? 132 : 131;
            command = new int[] { face, level, x, y, w, h, format, type, sub || next.storage == next.format ? 0 : next.storage, z, depth };
        } else if (op == 55 && next.storage != next.format) {
            op = 113;
            command = new int[] { face, level, x, y, w, h, format, type, next.storage };
        }
        if (bytes != null && gl.vertex(op, command, bytes)) {
            texture.levels[slot] = next;
            reserved = total;
        }
    }

    /** Accounts for deleted storage retained by unbound framebuffers.
     * 바인딩하지 않은 프레임버퍼가 보관한 삭제 텍스처의 예약을 관리한다.
     * @param t texture / 텍스처
     * @param delta attachment change / 참조 변화량 */
    void reference(Texture t, int delta) {
        t.refs += delta;
        if (t.id == 0 && t.refs == 0) release(t.allocation);
    }

    /** Copies only the readable rectangle. A new level starts zeroed. A partial update
     * preserves all texels outside the intersection.
     * 읽을 수 있는 교집합만 복사한다. 새 단계는 0으로 초기화하고 부분 갱신은 교집합 밖을 유지한다.
     * @param sub partial copy / 부분 복사 여부
     * @param volume copies to a layer / 층 대상 여부
     * @param a arguments / 인수 */
    private void copy(boolean sub, boolean volume, JsValue[] a) {
        int face = Ops.toInt32(a[0]), level = Ops.toInt32(a[1]);
        int format = sub ? 0 : Ops.toInt32(a[2]);
        int dx = sub ? Ops.toInt32(a[2]) : 0, dy = sub ? Ops.toInt32(a[3]) : 0;
        int layer = volume ? Ops.toInt32(a[4]) : 0;
        int start = volume ? 5 : sub ? 4 : 3;
        int x = Ops.toInt32(a[start]), y = Ops.toInt32(a[start + 1]);
        int w = Ops.toInt32(a[start + 2]), h = Ops.toInt32(a[start + 3]);
        int border = sub ? 0 : Ops.toInt32(a[7]);
        boolean cube = face >= 0x8515 && face <= 0x851a;
        if (volume ? point(face) < 2 : !cube && face != 0xde1) {
            gl.fail(0x500);
            return;
        }
        if (level < 0 || level > 12 || layer < 0 || dx < 0 || dy < 0 || w < 0 || h < 0 || w > (4096 >> level)
                || h > (4096 >> level) || border != 0 || !sub && cube && w != h
                || !gl.second && !sub && level > 0 && (Integer.bitCount(w) > 1 || Integer.bitCount(h) > 1)) {
            gl.fail(0x501);
            return;
        }
        Texture texture = binding(cube ? 0x8513 : face);
        if (texture == null || !gl.frames.ready(true)) return;
        int slot = (cube ? (face - 0x8515) * 13 : 0) + level;
        Level old = texture.levels[slot];
        if (!sub && texture.immutable != 0 || sub && (old == null || !gl.second && old.type == 0x1406)
                || gl.frames.reads(texture, face, level, layer)) {
            gl.fail(0x502);
            return;
        }
        if (sub) {
            format = old.format;
            if (dx > old.width - w || dy > old.height - h || layer >= old.depth) {
                gl.fail(0x501);
                return;
            }
        }
        if (!sub && (format == 0x8c40 || format == 0x8c42)) {
            gl.fail(0x500);
            return;
        }
        int[] descriptor = gl.second ? WebGLFormats.find(sub ? old.storage : format) : null;
        int stride = descriptor == null ? size(format, 0x1401)
                : WebGLFormats.bytes(descriptor[0], descriptor[1], descriptor[2], false);
        if (stride <= 0) return;
        Level source = pixels.source();
        // 먼저 교집합을 확정한다. 같은 텍스처의 다른 단계를 재정의하면 원래 읽기 대상이 불완전해질 수 있다.
        int left = Math.max(x, 0), bottom = Math.max(y, 0);
        long right = Math.min((long)x + w, source.width), top = Math.min((long)y + h, source.height);
        boolean rgb = source.format == 0x1907 || source.storage == 0x8d62 || source.storage == 0x8051;
        if (rgb && (gl.second ? format == 0x1908 || format == 0x190a || format == 0x1906
                : format != 0x1907 && format != 0x1909)) {
            gl.fail(0x502);
            return;
        }
        if (!sub) {
            Level next = descriptor == null ? new Level(w, h, format, 0x1401)
                    : new Level(w, h, descriptor[1], descriptor[2], format);
            int total = reserved - charge(old) + charge(next);
            if (total > BUDGET) {
                gl.fail(0x505);
                return;
            }
            // 전체가 읽기 영역 안에 있으면 장치의 성분 정밀도와 저장 형식 검증을 그대로 적용한다.
            if (gl.second && w > 0 && h > 0 && x >= 0 && y >= 0 && x <= source.width - w && y <= source.height - h) {
                if (gl.vertex(136, new int[] { face, level, format, 0, x, y, w, h }, null)) {
                    texture.levels[slot] = next;
                    reserved = total;
                }
                return;
            }
            int[] allocation = descriptor == null ? new int[] { face, level, 0, 0, w, h, format, 0x1401 }
                    : new int[] { face, level, 0, 0, w, h, next.format, next.type, format };
            byte[] init = new byte[w * h * stride];
            boolean snapshot = gl.second && next.type == 0x1401 && next.format == 0x1908
                    && (source.storage == 0x8058 || source.storage == 0x1908) && right > left && top > bottom;
            if (snapshot) {
                int width = (int)right - left, height = (int)top - bottom;
                byte[] rgba = new byte[width * height * 4];
                if (!gl.vertex(40, new int[] { left, bottom, width, height }, rgba)) return;
                // 복사 범위 밖의 부분은 초기값을 유지한다.
                for (int i = 0; i < height; i++) {
                    System.arraycopy(rgba, i * width * 4, init, ((bottom - y + i) * w + left - x) * 4, width * 4);
                }
            }
            if (!gl.vertex(descriptor == null ? 55 : 113, allocation, init)) return;
            texture.levels[slot] = next;
            reserved = total;
            if (snapshot) return;
        }
        if (right <= left || top <= bottom) return;
        int[] copy = { face, level, dx + (left - x), dy + (bottom - y), left, bottom,
                (int)right - left, (int)top - bottom, layer };
        gl.vertex(volume ? 135 : 104, volume ? copy : java.util.Arrays.copyOf(copy, 8), null);
    }

    /** Allocates immutable, zeroed storage for the requested mip chain.
     * 요청한 밉 체인에 0으로 초기화한 불변 저장소를 할당한다.
     * @param volume true for a 3D or array target / 입체 또는 배열 대상이면 참
     * @param args script arguments / 스크립트 인수 */
    private void storage(boolean volume, JsValue[] args) {
        int target = Ops.toInt32(args[0]), levels = Ops.toInt32(args[1]), storage = Ops.toInt32(args[2]);
        int w = Ops.toInt32(args[3]), h = Ops.toInt32(args[4]), d = volume ? Ops.toInt32(args[5]) : 1;
        int[] descriptor = WebGLFormats.find(storage);
        if (descriptor == null || point(target) < 0 || volume != (point(target) >= 2)) {
            gl.fail(0x500);
            return;
        }
        boolean cube = target == 0x8513, spatial = target == 0x806f;
        int limit = spatial ? Math.min(4096, gl.object(101, 0x8073, 0, null)) : 4096;
        int layers = target == 0x8c1a ? Math.min(4096, gl.object(101, 0x88ff, 0, null)) : limit;
        if (levels < 1 || w < 1 || h < 1 || d < 1 || w > limit || h > limit || d > layers || cube && w != h) {
            gl.fail(0x501);
            return;
        }
        Texture t = binding(target);
        if (t == null) return;
        if (t.immutable != 0 || levels > 32 - Integer.numberOfLeadingZeros(Math.max(Math.max(w, h), spatial ? d : 1))
                || spatial && WebGLFormats.depth(storage)) {
            gl.fail(0x502);
            return;
        }
        Level[] next = new Level[t.levels.length];
        int total = reserved;
        // 이전의 가변 저장소 전체를 교체한다.
        for (Level old : t.levels) total -= charge(old);
        // 모든 면과 단계의 합계를 계산하고 한도를 넘으면 할당 전에 멈춘다.
        for (int i = 0; i < levels; i++) {
            Level level = new Level(Math.max(1, w >> i), Math.max(1, h >> i), descriptor[1], descriptor[2],
                    storage, spatial ? Math.max(1, d >> i) : d);
            total += charge(level) * (cube ? 6 : 1);
            if (total > BUDGET) {
                gl.fail(0x505);
                return;
            }
            // 모든 면은 같은 불변 단계 정보를 사용한다.
            for (int face = 0; face < (cube ? 6 : 1); face++) next[face * 13 + i] = level;
        }
        if (gl.vertex(134, new int[] { target, levels, storage, w, h, d, descriptor[1], descriptor[2] }, null)) {
            t.immutable = levels;
            reserved = total;
            System.arraycopy(next, 0, t.levels, 0, next.length);
        }
    }



    /** Dispatches texture commands. / 텍스처 명령을 처리한다.
     * @param bridge realm bridge / 영역 브리지
     * @param name operation / 연산
     * @param args script arguments / 스크립트 인수
     * @return result / 결과 */
    JsValue call(DomBridge bridge, String name, JsValue[] args) {
        if (name.startsWith("tex") || name.startsWith("copyTex") || "createTexture".equals(name)
                || "generateMipmap".equals(name)) reclaim();
        if (name.startsWith("texStorage")) {
            storage(name.endsWith("3D"), args);
            return Js.UNDEFINED;
        }
        if (name.startsWith("copyTex")) {
            copy(name.startsWith("copyTexSub"), name.endsWith("3D"), args);
            return Js.UNDEFINED;
        }
        if (name.startsWith("compressedTex")) {
            boolean sub = name.startsWith("compressedTexSub");
            int index = name.endsWith("3D") ? (sub ? 9 : 7) : (sub ? 7 : 6);
            // 데이터를 읽기 전에 오버로드별 인수 변환과 픽셀 버퍼의 연결을 확인한다.
            for (int i = 0; i < index; i++) Ops.toInt32(args[i]);
            boolean view = args[index] instanceof TypedArrayObject
                    || args[index] instanceof org.duckdns.hjow.swingwebpanel.js.builtins.typed.DataViewObject;
            if (!view) {
                if (!gl.second || args.length <= index + 1) throw JsException.typeError("Expected compressed texture data");
                Ops.toInt32(args[index]);
                Ops.toInteger(args[index + 1]);
            } else if (gl.second) {
                if (args.length > index + 1) Ops.toUint32(args[index + 1]);
                if (args.length > index + 2) Ops.toUint32(args[index + 2]);
            }
            // 압축 확장이 없으므로 올바른 전송 경로에서도 활성 형식은 없다.
            boolean pbo = gl.second && gl.buffers.bound(0x88ec) != null;
            gl.fail(pbo == view ? 0x502 : 0x500);
            return Js.UNDEFINED;
        }
        if ("createTexture".equals(name)) {
            if (count >= 4096) {
                gl.fail(0x505);
                return Js.NULL;
            }
            int id = gl.object(50, 0, 0, null);
            if (id == 0) return Js.NULL;
            count++;
            return new Texture(this, bridge.getInterface("WebGLTexture").getPrototype(), id);
        }
        if (name.startsWith("texImage") || name.startsWith("texSubImage")) {
            upload(bridge, name.startsWith("texSub"), args, name.endsWith("3D"));
            return Js.UNDEFINED;
        }
        if ("activeTexture".equals(name)) {
            int unit = Ops.toInt32(args[0]) - 0x84c0;
            if (unit < 0 || unit >= units.length) gl.fail(0x500);
            else if (gl.vertex(53, new int[] { 0x84c0 + unit, 0 }, null)) active = unit;
            return Js.UNDEFINED;
        }
        if (name.endsWith("Texture")) {
            boolean bind = "bindTexture".equals(name);
            int target = bind ? Ops.toInt32(args[0]) : 0;
            JsValue v = args[bind ? 1 : 0];
            if (!v.isNullOrUndefined() && !(v instanceof Texture)) throw JsException.typeError("Expected WebGLTexture");
            Texture t = v instanceof Texture ? (Texture) v : null;
            if ("isTexture".equals(name)) return Js.bool(t != null && t.owner == this && t.id != 0 && t.target != 0);
            if (t != null && t.owner != this) gl.fail(0x502);
            else if (bind) {
                if (point(target) < 0) gl.fail(0x500);
                else if (t != null && (t.id == 0 || t.target != 0 && t.target != target)) gl.fail(0x502);
                else if (gl.vertex(52, new int[] { target, t == null ? 0 : t.id }, null)) {
                    if (t != null) t.target = target;
                    units[active][point(target)] = t;
                }
            } else if (t != null && t.id != 0) {
                gl.object(51, t.id, 0, null);
                gl.frames.detach(t);
                t.id = 0;
                t.allocation.name = 0;
                reference(t, 0);
                // 모든 단위에서 삭제한 텍스처를 해제한다.
                for (Texture[] pair : units) {
                    if (t.target != 0 && pair[point(t.target)] == t) pair[point(t.target)] = null;
                }
            }
            return Js.UNDEFINED;
        }
        int target = Ops.toInt32(args[0]);
        if ("generateMipmap".equals(name)) {
            Texture t = binding(target);
            if (t != null) generate(t);
            return Js.UNDEFINED;
        }
        int key = Ops.toInt32(args[1]);
        boolean query = "getTexParameter".equals(name);
        boolean lod = gl.second && (key == 0x813a || key == 0x813b);
        float limit = lod && !query && name.endsWith("f") ? (float)Ops.toNumber(args[2]) : 0;
        boolean level = gl.second && (key == 0x813c || key == 0x813d);
        int value = query || lod && name.endsWith("f") ? 0
                : level && name.endsWith("f") ? Math.round((float)Ops.toNumber(args[2])) : Ops.toInt32(args[2]);
        Texture texture = binding(target);
        if (texture == null) return query ? Js.NULL : Js.UNDEFINED;
        if (lod) {
            if (query) return Js.num(key == 0x813a ? texture.minLod : texture.maxLod);
            if (name.endsWith("i")) limit = value;
            if (gl.vertex(142, new int[] { target, key, Float.floatToIntBits(limit) }, null)) {
                if (key == 0x813a) texture.minLod = limit;
                else texture.maxLod = limit;
            }
            return Js.UNDEFINED;
        }
        if (gl.second && query && key == 0x912f) return Js.bool(texture.immutable != 0);
        if (gl.second && query && key == 0x82df) return Js.num(texture.immutable);
        if (level) {
            if (query) return Js.num(key == 0x813c ? texture.base : texture.max);
            if (value < 0) gl.fail(0x501);
            else if (gl.vertex(54, new int[] { target, key, value }, null)) {
                if (key == 0x813c) texture.base = value;
                else texture.max = value;
            }
            return Js.UNDEFINED;
        }
        if (gl.second && (key == 0x884c || key == 0x884d || key == 0x8072)) {
            if (query) return Js.num(gl.object(59, target, key, null));
            boolean legal = key == 0x884c ? value == 0 || value == 0x884e
                    : key == 0x884d ? value >= 0x200 && value <= 0x207
                    : value == 0x2901 || value == 0x812f || value == 0x8370;
            if (!legal) gl.fail(0x500);
            else if (gl.vertex(54, new int[] { target, key, value }, null) && key == 0x884c) texture.compare = value;
            return Js.UNDEFINED;
        }
        if (key < 0x2800 || key > 0x2803) {
            gl.fail(0x500);
            return query ? Js.NULL : Js.UNDEFINED;
        }
        if (query) return Js.num(gl.object(59, target, key, null));
        boolean valid = key == 0x2800 || key == 0x2801
                ? value == 0x2600 || value == 0x2601 || key == 0x2801 && value >= 0x2700 && value <= 0x2703
                : value == 0x2901 || value == 0x812f || value == 0x8370;
        if (!valid) gl.fail(0x500);
        else if (gl.vertex(54, new int[] { target, key, value }, null)) {
            if (key == 0x2800) texture.mag = value;
            if (key == 0x2801) texture.min = value;
            if (key == 0x2802) texture.wrapS = value;
            if (key == 0x2803) texture.wrapT = value;
        }
        return Js.UNDEFINED;
    }
}
