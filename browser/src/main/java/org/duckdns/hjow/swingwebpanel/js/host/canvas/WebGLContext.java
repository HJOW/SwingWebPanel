package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import org.duckdns.hjow.swingwebpanel.NativeBridgeProvider.Surface;
import org.duckdns.hjow.swingwebpanel.NativeBridges;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.ElementType;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrays;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.js.dom.HostObject;

/** Shared WebGL state for element and offscreen canvases.
 * 요소와 오프스크린 캔버스가 공통으로 쓰는 WebGL 상태다. */
final class WebGLContext {
    /** Script interface name. / 스크립트 인터페이스 이름이다. */
    private static final String NAME = "WebGLRenderingContext";
    /** Hardware probe result for this class loader. / 클래스 로더별 가속 시험 결과다. */
    private static final Boolean[] AVAILABLE = new Boolean[2];
    /** Interface for the ES 3 device. / ES 3 장치용 인터페이스다. */
    private static final String NAME2 = "WebGL2RenderingContext";
    /** Selects ES 3 for this context and subsequent restorations.
     * 이 컨텍스트를 만들고 복원할 때 ES 3을 선택한다. */
    final boolean second;

    /** Includes core additions only on the newer interface.
     * 상위 버전의 인터페이스에만 새 코어 항목을 포함한다.
     * @param second true for WebGL 2 / WebGL 2이면 참
     * @param common shared entries / 공통 항목
     * @param extra WebGL 2 additions / WebGL 2 추가 항목
     * @return interface entries / 인터페이스 항목 */
    private static String[] versionEntries(boolean second, String[] common, String[] extra) {
        if (!second) return common;
        String[] result = new String[common.length + extra.length];
        System.arraycopy(common, 0, result, 0, common.length);
        System.arraycopy(extra, 0, result, common.length, extra.length);
        return result;
    }

    /** Selects the matching independent script prototype. / 독립적인 스크립트 프로토타입을 선택한다.
     * @return context interface name / 컨텍스트 인터페이스 이름 */
    String interfaceName() { return second ? NAME2 : NAME; }
    /** Canvas that owns the context. / 컨텍스트를 소유한 캔버스다. */
    private final CanvasSurface canvas;
    /** Accelerated drawing buffer. / 가속 그리기 버퍼다. */
    private final CanvasGraphics graphics;
    /** Requested attributes. / 요청한 속성이다. */
    private final Attributes attributes;
    /** Current color for clear. / 지우기에 쓸 현재 색이다. */
    private final float[] color = new float[4];
    /** Current scissor rectangle. / 현재 자르기 영역이다. */
    private int[] box;
    /** Script task queue and current permission. / 스크립트 작업 큐와 현재 권한이다. */
    private final CanvasHost host;
    /** Image resolver retained across restorations. / 복원 후에도 사용할 이미지 처리기다. */
    private final CanvasBindings bindings;
    /** Stable loss simulation extension. / 손실 모의 확장 객체다. */
    private JsObject extension;
    /** Simulated loss requires explicit restoration. / 모의 손실 시 명시적 복원이 필요하다. */
    private boolean simulated;
    /** A canceled event permits restoration. / 이벤트 취소 시 복원을 허용한다. */
    private boolean restorable;
    /** Pending context loss error. / 남아 있는 컨텍스트 손실 오류다. */
    private boolean reportLoss;
    /** Whether scissoring is active. / 자르기 활성 여부다. */
    private boolean clipped;
    /** First outstanding error. / 아직 소비하지 않은 첫 오류다. */
    private int error;
    /** Program and shader state. / 프로그램과 셰이더 상태다. */
    private WebGLPrograms programs;
    /** Vertex and index state. / 정점과 인덱스 상태다. */
    WebGLBuffers buffers;
    /** Pixel transfer settings. / 화소 전송 설정이다. */
    private WebGLPixels pixels;
    /** Textures and texture units. / 텍스처와 텍스처 단위다. */
    WebGLTextures textures;
    /** Unit sampling overrides in WebGL 2. / WebGL 2 단위별 표본 설정이다. */
    WebGLSamplers samplers;
    /** Asynchronous result namespace. / 비동기 결과 이름 공간이다. */
    private WebGLQueries queries;
    /** User drawing targets. / 사용자 그리기 대상이다. */
    WebGLFramebuffers frames;
    /** Rasterization state. / 래스터화 상태다. */
    private WebGLState state;

    /** Reports the actual numeric range of a shader stage. / 셰이더 단계의 실제 수 범위를 보고한다. */
    private static final class Precision extends JsObject {
        /** Exposes a fresh read-only precision report. / 읽기 전용 정밀도 결과를 만든다.
         * @param bridge script bridge / 스크립트 브리지
         * @param v minimum, maximum, precision / 최소, 최대, 정밀도 */
        Precision(DomBridge bridge, int[] v) {
            super(bridge.getInterface("WebGLShaderPrecisionFormat").getPrototype());
            defineData("rangeMin", Js.num(v[0]), false, true, false);
            defineData("rangeMax", Js.num(v[1]), false, true, false);
            defineData("precision", Js.num(v[2]), false, true, false);
        }
    }

    /** Converted Web IDL settings. / 변환한 Web IDL 설정이다. */
    private static final class Attributes {
        /** Whether to allow transparency. / 투명도 허용 여부다. */
        final boolean alpha;
        /** Requested multisampling. / 멀티샘플 요청 여부다. */
        final boolean antialias;
        /** Allocated samples per pixel, or zero. / 실제 화소당 표본 수 또는 0이다. */
        int samples;
        /** Depth attachment. / 깊이 버퍼 사용 여부다. */
        final boolean depth;
        /** Stencil attachment. / 스텐실 버퍼 사용 여부다. */
        final boolean stencil;
        /** Premultiplied colors. / 알파를 미리 곱한 색인지 여부다. */
        final boolean premultiplied;
        /** Drawing buffer retention. / 그리기 버퍼 보존 여부다. */
        final boolean preserve;
        /** Requested power preference. / 전력 선호 설정이다. */
        final String power;
        /** Reads options before claiming the context. / 컨텍스트 선택 전에 설정을 읽는다.
         * @param value options dictionary / 설정 사전 */
        Attributes(JsValue value) {
            if (!(value instanceof JsObject) && !value.isUndefined() && !value.isNull()) {
                throw JsException.typeError("Expected WebGLContextAttributes");
            }
            JsObject o = value instanceof JsObject ? (JsObject) value : null;
            alpha = flag(o, "alpha", true);
            antialias = flag(o, "antialias", true);
            depth = flag(o, "depth", true);
            flag(o, "desynchronized", false);
            flag(o, "failIfMajorPerformanceCaveat", false);
            JsValue p = o == null ? Js.UNDEFINED : o.get("powerPreference");
            power = p.isUndefined() ? "default" : Ops.toString(p);
            if (!"default".equals(power) && !"low-power".equals(power) && !"high-performance".equals(power)) {
                throw JsException.typeError("Invalid WebGLPowerPreference");
            }
            premultiplied = flag(o, "premultipliedAlpha", true);
            preserve = flag(o, "preserveDrawingBuffer", false);
            stencil = flag(o, "stencil", false);
        }
        /** Converts an optional flag. / 선택 플래그를 변환한다.
         * @param o options / 설정
         * @param key property / 속성
         * @param fallback default / 기본값
         * @return converted value / 변환한 값 */
        private boolean flag(JsObject o, String key, boolean fallback) {
            JsValue v = o == null ? Js.UNDEFINED : o.get(key);
            return v.isUndefined() ? fallback : Ops.toBoolean(v);
        }
        /** Describes actual buffers in a fresh object. / 실제 버퍼 구성을 새 객체로 설명한다.
         * @param realm script realm / 스크립트 영역
         * @return settings / 설정 */
        JsObject snapshot(JsRealm realm) {
            JsObject o = realm.newObject();
            o.defineData("alpha", Js.bool(alpha), true, true, true);
            o.defineData("premultipliedAlpha", Js.bool(premultiplied), true, true, true);
            o.defineData("preserveDrawingBuffer", Js.bool(preserve), true, true, true);
            o.defineData("powerPreference", Js.str(power), true, true, true);
            // 기본 프레임버퍼에 실제로 할당한 보조 버퍼를 보고한다.
            o.defineData("depth", Js.bool(depth), true, true, true);
            o.defineData("stencil", Js.bool(stencil), true, true, true);
            o.defineData("antialias", Js.bool(samples > 0), true, true, true);
            // 아직 구현하지 않은 선택 속성은 꺼짐으로 알린다.
            for (String key : new String[] { "desynchronized", "failIfMajorPerformanceCaveat" }) {
                o.defineData(key, Js.bool(false), true, true, true);
            }
            return o;
        }
    }

    /** Keeps the element alive while its script context is reachable.
     * 스크립트 컨텍스트를 참조하는 동안 요소를 보관한다. */
    private static final class Wrapper extends HostObject {
        /** Canvas in the caller's realm. / 호출 영역의 캔버스다. */
        final JsValue element;
        /** Wraps a context. / 컨텍스트를 감싼다.
         * @param bridge DOM bridge / DOM 브리지
         * @param proto prototype / 프로토타입
         * @param context state / 상태 */
        Wrapper(DomBridge bridge, JsObject proto, WebGLContext context) {
            super(bridge, proto, context);
            element = bridge.toJs(context.canvas.getOwner());
        }
    }

    /** Binds the initial dimensions. / 초기 크기를 연결한다.
     * @param host owning script queue / 소유 스크립트 큐
     * @param bindings image source resolver / 이미지 원본 처리기
     * @param canvas owning canvas / 소유 캔버스
     * @param graphics hardware target / 하드웨어 대상
     * @param attributes options / 설정
     * @param second true for WebGL 2 / WebGL 2이면 참 */
    private WebGLContext(CanvasHost host, CanvasBindings bindings, CanvasSurface canvas, CanvasGraphics graphics, Attributes attributes, boolean second) {
        this.second = second;
        this.host = host;
        this.bindings = bindings;
        this.canvas = canvas;
        this.graphics = graphics;
        this.attributes = attributes;
        initialize();
    }

    /** Replaces all object namespaces so stale handles cannot name new resources.
     * 이전 핸들이 새 자원을 가리키지 못하도록 객체 이름 공간을 모두 교체한다. */
    private void initialize() {
        java.util.Arrays.fill(color, 0);
        clipped = false;
        reportLoss = false;
        simulated = false;
        restorable = false;
        error = 0;
        programs = new WebGLPrograms(this);
        state = new WebGLState(this);
        this.buffers = new WebGLBuffers(this, canvas);
        this.pixels = new WebGLPixels(this, canvas);
        this.textures = new WebGLTextures(this, pixels, bindings);
        this.frames = new WebGLFramebuffers(this, textures);
        if (second) {
            samplers = new WebGLSamplers(this, textures.unitCount());
            queries = new WebGLQueries(this, host);
        }
        box = new int[] { 0, 0, canvas.drawingWidth(), canvas.drawingHeight() };
    }

    /** Opens a clean drawing buffer. / 초기화된 그리기 버퍼를 연다.
     * @param canvas surface / 표면
     * @param a creation attributes / 생성 속성
     * @param second require ES 3 / ES 3 필요 여부
     * @return ready device or null / 준비된 장치 또는 null */
    private static Surface open(CanvasSurface canvas, Attributes a, boolean second) {
        if (!canvas.scalable()) return null;
        // ES 3 장치에서는 WebGL 1의 sRGB 저장도 하드웨어로 처리한다.
        Surface device = NativeBridges.openGraphics(true, second || supported(3) ? 3 : 2, canvas.drawingWidth(), canvas.drawingHeight());
        if (device == null && !second && supported(3)) {
            device = NativeBridges.openGraphics(true, 2, canvas.drawingWidth(), canvas.drawingHeight());
        }
        if (device == null) return null;
        int[] setup = { a.depth ? 1 : 0, a.stencil ? 1 : 0, a.alpha ? 0 : 1 };
        if (device.command(a.antialias ? 150 : 60, setup, null, null) != 0) {
            device.close();
            return null;
        }
        a.samples = setup[0];
        return device;
    }

    /** Gets the default framebuffer sample count. / 기본 프레임버퍼의 표본 수를 구한다.
     * @return samples per pixel / 화소당 표본 수 */
    int backSamples() { return attributes.samples; }

    /** One pending composite per script turn. / 스크립트 작업당 한 번 예약하는 합성이다. */
    private Runnable composite;

    /** Preserves the published image while clearing only the next drawing buffer.
     * 게시한 그림은 보존하고 다음 그리기 버퍼만 초기화한다. */
    void requestComposite() {
        if (composite != null || host.isDisposed()) return;
        composite = new Runnable() {
            /** Clears attached canvases after synchronous reads. / 동기 읽기 후 연결된 캔버스를 비운다. */
            public void run() {
                synchronized (canvas) {
                    if (composite != this) return;
                    composite = null;
                    if (host.isDisposed() || canvas.isDisposed() || graphics.isLost()) return;
                    // 여러 번 그려도 화면에 내보낼 최종 화소는 한 번만 읽는다.
                    graphics.resolve();
                    if (graphics.isLost() || attributes.preserve) return;
                    Object owner = canvas.getOwner();
                    if (owner instanceof OffscreenCanvasValue) owner = ((OffscreenCanvasValue) owner).placeholder();
                    // 문서에 연결되지 않은 캔버스는 화면에 합성하지 않는다.
                    if (!(owner instanceof Element) || !((Element) owner).isConnected()) return;
                    canvas.snapshot();
                    if (graphics.command(105, new int[2], null, null) != 0) {
                        graphics.release();
                        return;
                    }
                    // 버전을 바꾸지 않아 렌더러는 방금 저장한 불변 그림을 유지한다.
                    if (canvas.isOpaque()) canvas.bitmap().fillOpaqueBlack();
                    else canvas.bitmap().clear();
                }
            }
        };
        try {
            host.postCanvasTask(composite);
        } catch (RuntimeException closing) {
            // 종료 중인 큐는 새 작업을 거부할 수 있다.
            composite = null;
        }
    }

    /** Enqueues loss or restoration in the original script environment.
     * 원래 스크립트 환경에 손실 또는 복원 작업을 예약한다.
     * @param restore true for restoration / 복원 시 참 */
    private void enqueue(final boolean restore) {
        if (host.isDisposed()) return;
        try {
            host.postCanvasTask(new Runnable() {
                /** Dispatches without holding the canvas lock. / 캔버스 잠금을 풀고 전달한다. */
                public void run() {
                    if (host.isDisposed() || canvas.isDisposed() || !graphics.isLost()) return;
                    Object owner = canvas.getOwner();
                    if (!(owner instanceof EventTarget)) return;
                    EventTarget target = (EventTarget)owner;
                    if (!restore) {
                        // 이벤트 처리 자체가 끝나기 전에는 복원을 시작하지 않는다.
                        restorable = !target.dispatchTrustedEvent(new WebGLContextEvent("webglcontextlost", false, true, ""));
                        if (restorable && !simulated) enqueue(true);
                        return;
                    }
                    synchronized (canvas) {
                        if (!restorable || !host.graphicsEnabled() || canvas.isDisposed() || !graphics.isLost()) return;
                        Surface device = open(canvas, attributes, second);
                        if (device == null) return;
                        graphics.restore(device);
                        bindings.trackDevice(graphics);
                        initialize();
                    }
                    if (!graphics.isLost()) target.dispatchTrustedEvent(new WebGLContextEvent("webglcontextrestored", false, true, ""));
                }
            });
        } catch (RuntimeException closing) {
            // 문서나 워커 작업 큐가 종료된 경우 장치는 해제한 채로 둔다.
            restorable = false;
        }
    }

    /** Marks a newly lost device while holding the canvas lock.
     * 캔버스 잠금에서 새로 발생한 장치 손실을 기록한다. */
    void lost() {
        composite = null;
        error = 0;
        reportLoss = true;
        restorable = false;
        enqueue(false);
    }

    /** Checks the live vertex namespace. / 활성 정점 이름 공간을 확인한다.
     * @param owner extension owner / 확장 소유자
     * @return true for the current live namespace / 현재 활성 이름 공간이면 참 */
    boolean active(WebGLBuffers owner) { return !graphics.isLost() && buffers == owner; }

    /** Exposes only tested extension objects. / 검증한 확장 객체만 노출한다.
     * @param r script realm / 스크립트 영역
     * @param name extension name / 확장 이름
     * @return extension object or null / 확장 객체 또는 null */
    private JsValue extension(JsRealm r, String name) {
        if (!"WEBGL_lose_context".equalsIgnoreCase(name)) return Js.NULL;
        // 유니코드 대소문자 동치가 아닌 ASCII 일치만 허용한다.
        for (int i = 0; i < name.length(); i++) if (name.charAt(i) > 127) return Js.NULL;
        if (extension != null) return extension;
        extension = r.newObject();
        // 이 확장만 손실 전후에 같은 객체로 유지한다.
        for (final String method : new String[] { "loseContext", "restoreContext" }) {
            extension.defineData(method, r.newFunction(method, 0, new NativeFunction.Call() {
                /** Simulates device loss or requests recovery. / 장치 손실을 모의하거나 복원을 요청한다. */
                public JsValue call(JsRealm realm, JsValue self, JsValue[] args) {
                    if (self != extension) throw JsException.typeError("Illegal invocation");
                    synchronized (canvas) {
                        if ("loseContext".equals(method)) {
                            if (graphics.isLost()) extensionError();
                            else {
                                simulated = true;
                                graphics.release();
                            }
                        } else if (!simulated || !graphics.isLost() || !restorable) extensionError();
                        else enqueue(true);
                    }
                    return Js.UNDEFINED;
                }
            }), true, true, true);
        }
        return extension;
    }

    /** Probes only when explicitly enabled by the host. / 호스트가 허용할 때만 조사한다.
     * @param version requested ES major version / 요청한 ES 주 버전
     * @return true for a verified device / 검증한 장치이면 참 */
    private static synchronized boolean supported(int version) {
        if (AVAILABLE[version - 2] == null) {
            Surface probe = NativeBridges.openGraphics(true, version, 1, 1);
            AVAILABLE[version - 2] = Boolean.valueOf(probe != null);
            if (probe != null) probe.close();
        }
        return AVAILABLE[version - 2].booleanValue();
    }

    /** Selects a hardware context without changing an existing canvas mode.
     * 기존 모드를 바꾸지 않고 하드웨어 컨텍스트를 선택한다.
     * @param bindings image source resolver / 이미지 원본 처리기
     * @param host canvas services / 캔버스 서비스
     * @param bridge DOM bridge / DOM 브리지
     * @param canvas surface / 표면
     * @param options creation dictionary / 생성 사전
     * @param second request WebGL 2 / WebGL 2 요청 여부
     * @return wrapper or null / 래퍼 또는 null */
    static JsValue select(CanvasBindings bindings, CanvasHost host, DomBridge bridge, CanvasSurface canvas, JsValue options, boolean second) {
        synchronized (canvas) {
            if (canvas.webgl != null) return canvas.webgl.second == second ? bridge.toJs(canvas.webgl) : Js.NULL;
            if (canvas.hasContext() || canvas.isDisposed() || !host.graphicsEnabled()) return Js.NULL;
        }
        Attributes attributes = new Attributes(options);
        install(host, bridge, bridge.getRealm());
        // 회수 중에는 다른 캔버스에 접근하므로 현재 표면의 잠금을 내려놓는다.
        for (int attempt = 0; attempt < 2; attempt++) {
            int width;
            int height;
            synchronized (canvas) {
                // 속성 접근자나 회수 대기 중의 문서 종료로 상태가 달라질 수 있다.
                if (canvas.webgl != null) return canvas.webgl.second == second ? bridge.toJs(canvas.webgl) : Js.NULL;
                if (canvas.hasContext() || canvas.isDisposed() || !host.graphicsEnabled()
                        || bridge.getInterface(second ? NAME2 : NAME) == null || !canvas.scalable()) return Js.NULL;
                Surface device = open(canvas, attributes, second);
                if (device != null) {
                    CanvasGraphics target = canvas.attachGraphics(device, attributes.alpha, attributes.premultiplied);
                    if (target == null) return Js.NULL;
                    // DOM 요소가 먼저 사라져도 문맥을 소유한 영역에서 표면을 정리한다.
                    bindings.track(canvas);
                    if (canvas.isDisposed()) return Js.NULL;
                    canvas.webgl = new WebGLContext(host, bindings, canvas, target, attributes, second);
                    bindings.trackDevice(target);
                    return bridge.toJs(canvas.webgl);
                }
                width = canvas.drawingWidth();
                height = canvas.drawingHeight();
            }
            if (attempt != 0 || !bindings.retireDevice(width, height)) break;
        }
        return Js.NULL;
    }

    /** Installs the device-dependent interface. / 장치에 따라 인터페이스를 설치한다.
     * @param host canvas services / 캔버스 서비스
     * @param bridge DOM bridge / DOM 브리지
     * @param realm script realm / 스크립트 영역 */
    static void install(CanvasHost host, DomBridge bridge, JsRealm realm) {
        if (!host.graphicsEnabled() || bridge.getInterface(NAME) != null || !supported(2)) return;
        WebGLContextEvent.install(bridge, realm);
        bridge.defineInterface("WebGLObject", null, JsObject.class, new String[0]);
        bridge.defineInterface("WebGLUniformLocation", null, WebGLUniforms.Location.class, new String[0]);
        bridge.defineInterface("WebGLActiveInfo", null, WebGLUniforms.Active.class, new String[0]);
        bridge.defineInterface("WebGLShaderPrecisionFormat", null, Precision.class, new String[0]);
        bridge.defineInterface("WebGLTexture", "WebGLObject", WebGLTextures.Texture.class, new String[0]);
        bridge.defineInterface("WebGLFramebuffer", "WebGLObject", WebGLFramebuffers.Frame.class, new String[0]);
        bridge.defineInterface("WebGLRenderbuffer", "WebGLObject", WebGLFramebuffers.Render.class, new String[0]);
        bridge.defineInterface("WebGLBuffer", "WebGLObject", WebGLBuffers.Buffer.class, new String[0]);
        bridge.defineInterface("WebGLVertexArrayObjectOES", "WebGLObject", WebGLBuffers.VertexArray.class, new String[0]);
        bridge.defineInterface("WebGLShader", "WebGLObject", WebGLPrograms.Shader.class, new String[0]);
        bridge.defineInterface("WebGLProgram", "WebGLObject", WebGLPrograms.Program.class, new String[0]);
        installVersion(bridge, realm, false);
        if (supported(3)) {
            bridge.defineInterface("WebGLSync", "WebGLObject", WebGLQueries.Sync.class, new String[0]);
            bridge.defineInterface("WebGLQuery", "WebGLObject", WebGLQueries.Query.class, new String[0]);
            bridge.defineInterface("WebGLSampler", "WebGLObject", WebGLSamplers.Sampler.class, new String[0]);
            bridge.defineInterface("WebGLTransformFeedback", "WebGLObject", WebGLBuffers.Feedback.class, new String[0]);
            bridge.defineInterface("WebGLVertexArrayObject", "WebGLObject", WebGLBuffers.VertexArray.class, new String[0]);
            installVersion(bridge, realm, true);
        }
    }

    /** Binds separate peer interfaces, sharing resource types and implementation.
     * 자원 종류와 구현을 공유하되 두 인터페이스는 서로 독립적으로 등록한다.
     * @param bridge document bindings / 문서 바인딩
     * @param realm script environment / 스크립트 환경
     * @param second true for WebGL 2 / WebGL 2이면 참 */
    private static void installVersion(DomBridge bridge, JsRealm realm, final boolean second) {
        String type = second ? NAME2 : NAME;
        DomBridge.InterfaceInfo info = bridge.defineInterface(type, null, WebGLContext.class, new String[0]);
        bridge.setFactory(type, new DomBridge.Factory() {
            /** Wraps one context. / 컨텍스트 하나를 감싼다. */
            public HostObject create(DomBridge owner, JsObject prototype, Object context) {
                return new Wrapper(owner, prototype, (WebGLContext) context);
            }
        });
        JsObject proto = info.getPrototype();
        // 각 텍스처 단위의 열거값은 장치 한도와 별도로 정의한다.
        for (int i = 0; i < 32; i++) {
            proto.defineData("TEXTURE" + i, Js.num(0x84c0 + i), false, true, false);
            info.getConstructor().defineData("TEXTURE" + i, Js.num(0x84c0 + i), false, true, false);
        }
        // 생성자와 프로토타입에 동일한 상수를 설치한다.
        for (String pair : versionEntries(second, new String[] { "COLOR_BUFFER_BIT:4000", "DEPTH_BUFFER_BIT:100", "STENCIL_BUFFER_BIT:400",
                "RED_BITS:d52", "GREEN_BITS:d53", "BLUE_BITS:d54", "ALPHA_BITS:d55", "DEPTH_BITS:d56", "STENCIL_BITS:d57",
                "CURRENT_VERTEX_ATTRIB:8626", "MAX_VIEWPORT_DIMS:d3a", "SUBPIXEL_BITS:d50", "COMPRESSED_TEXTURE_FORMATS:86a3",
                "UNSIGNED_INT:1405", "DEPTH_COMPONENT:1902", "MAX_VERTEX_UNIFORM_VECTORS:8dfb", "MAX_VARYING_VECTORS:8dfc",
                "MAX_FRAGMENT_UNIFORM_VECTORS:8dfd", "SHADING_LANGUAGE_VERSION:8b8c", "VENDOR:1f00", "RENDERER:1f01", "VERSION:1f02",
                "LOW_FLOAT:8df0", "MEDIUM_FLOAT:8df1", "HIGH_FLOAT:8df2", "LOW_INT:8df3", "MEDIUM_INT:8df4", "HIGH_INT:8df5",
                "FRAMEBUFFER:8d40", "RENDERBUFFER:8d41", "FRAMEBUFFER_BINDING:8ca6", "RENDERBUFFER_BINDING:8ca7",
                "TEXTURE:1702", "COLOR_ATTACHMENT0:8ce0", "DEPTH_ATTACHMENT:8d00", "STENCIL_ATTACHMENT:8d20",
                "DEPTH_STENCIL_ATTACHMENT:821a", "FRAMEBUFFER_COMPLETE:8cd5", "FRAMEBUFFER_INCOMPLETE_ATTACHMENT:8cd6",
                "FRAMEBUFFER_INCOMPLETE_MISSING_ATTACHMENT:8cd7", "FRAMEBUFFER_INCOMPLETE_DIMENSIONS:8cd9",
                "FRAMEBUFFER_UNSUPPORTED:8cdd", "FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE:8cd0", "FRAMEBUFFER_ATTACHMENT_OBJECT_NAME:8cd1",
                "FRAMEBUFFER_ATTACHMENT_TEXTURE_LEVEL:8cd2", "FRAMEBUFFER_ATTACHMENT_TEXTURE_CUBE_MAP_FACE:8cd3",
                "MAX_RENDERBUFFER_SIZE:84e8", "RENDERBUFFER_WIDTH:8d42", "RENDERBUFFER_HEIGHT:8d43", "RENDERBUFFER_INTERNAL_FORMAT:8d44",
                "RENDERBUFFER_RED_SIZE:8d50", "RENDERBUFFER_GREEN_SIZE:8d51", "RENDERBUFFER_BLUE_SIZE:8d52",
                "RENDERBUFFER_ALPHA_SIZE:8d53", "RENDERBUFFER_DEPTH_SIZE:8d54", "RENDERBUFFER_STENCIL_SIZE:8d55",
                "RGBA4:8056", "RGB5_A1:8057", "RGB565:8d62", "DEPTH_COMPONENT16:81a5", "STENCIL_INDEX8:8d48", "DEPTH_STENCIL:84f9",
                "SCISSOR_TEST:c11", "NO_ERROR:0", "INVALID_ENUM:500", "INVALID_VALUE:501", "INVALID_OPERATION:502",
                "SCISSOR_BOX:c10", "COLOR_CLEAR_VALUE:c22", "COLOR_WRITEMASK:c23", "DEPTH_RANGE:b70", "DEPTH_TEST:b71",
                "DEPTH_WRITEMASK:b72", "DEPTH_CLEAR_VALUE:b73", "DEPTH_FUNC:b74", "STENCIL_TEST:b90", "STENCIL_CLEAR_VALUE:b91",
                "STENCIL_FUNC:b92", "STENCIL_VALUE_MASK:b93", "STENCIL_FAIL:b94", "STENCIL_PASS_DEPTH_FAIL:b95",
                "STENCIL_PASS_DEPTH_PASS:b96", "STENCIL_REF:b97", "STENCIL_WRITEMASK:b98", "STENCIL_BACK_FUNC:8800",
                "STENCIL_BACK_FAIL:8801", "STENCIL_BACK_PASS_DEPTH_FAIL:8802", "STENCIL_BACK_PASS_DEPTH_PASS:8803",
                "STENCIL_BACK_REF:8ca3", "STENCIL_BACK_VALUE_MASK:8ca4", "STENCIL_BACK_WRITEMASK:8ca5",
                "CULL_FACE:b44", "CULL_FACE_MODE:b45", "FRONT_FACE:b46", "FRONT:404", "BACK:405", "FRONT_AND_BACK:408",
                "CW:900", "CCW:901", "NEVER:200", "LESS:201", "EQUAL:202", "LEQUAL:203", "GREATER:204", "NOTEQUAL:205",
                "GEQUAL:206", "ALWAYS:207", "KEEP:1e00", "REPLACE:1e01", "INCR:1e02", "DECR:1e03", "INVERT:150a",
                "INCR_WRAP:8507", "DECR_WRAP:8508", "ZERO:0", "ONE:1",
                "DITHER:bd0", "BLEND:be2", "BLEND_COLOR:8005", "BLEND_EQUATION:8009", "BLEND_EQUATION_RGB:8009",
                "BLEND_EQUATION_ALPHA:883d", "BLEND_SRC_RGB:80c9", "BLEND_DST_RGB:80c8", "BLEND_SRC_ALPHA:80cb", "BLEND_DST_ALPHA:80ca",
                "FUNC_ADD:8006", "FUNC_SUBTRACT:800a", "FUNC_REVERSE_SUBTRACT:800b",
                "SRC_COLOR:300", "ONE_MINUS_SRC_COLOR:301", "SRC_ALPHA:302", "ONE_MINUS_SRC_ALPHA:303",
                "DST_ALPHA:304", "ONE_MINUS_DST_ALPHA:305", "DST_COLOR:306", "ONE_MINUS_DST_COLOR:307", "SRC_ALPHA_SATURATE:308",
                "CONSTANT_COLOR:8001", "ONE_MINUS_CONSTANT_COLOR:8002", "CONSTANT_ALPHA:8003", "ONE_MINUS_CONSTANT_ALPHA:8004",
                "POLYGON_OFFSET_FILL:8037", "POLYGON_OFFSET_FACTOR:8038", "POLYGON_OFFSET_UNITS:2a00", "LINE_WIDTH:b21",
                "ALIASED_POINT_SIZE_RANGE:846d", "ALIASED_LINE_WIDTH_RANGE:846e", "SAMPLE_ALPHA_TO_COVERAGE:809e",
                "SAMPLE_COVERAGE:80a0", "SAMPLE_BUFFERS:80a8", "SAMPLES:80a9", "SAMPLE_COVERAGE_VALUE:80aa",
                "SAMPLE_COVERAGE_INVERT:80ab", "GENERATE_MIPMAP_HINT:8192", "DONT_CARE:1100", "FASTEST:1101", "NICEST:1102",
                "OUT_OF_MEMORY:505", "INVALID_FRAMEBUFFER_OPERATION:506", "CONTEXT_LOST_WEBGL:9242",
                "VERTEX_SHADER:8b31", "FRAGMENT_SHADER:8b30", "COMPILE_STATUS:8b81", "LINK_STATUS:8b82",
                "VALIDATE_STATUS:8b83", "DELETE_STATUS:8b80", "SHADER_TYPE:8b4f", "CURRENT_PROGRAM:8b8d",
                "ATTACHED_SHADERS:8b85", "ACTIVE_ATTRIBUTES:8b89", "ACTIVE_UNIFORMS:8b86",
                "ARRAY_BUFFER:8892", "ELEMENT_ARRAY_BUFFER:8893", "ARRAY_BUFFER_BINDING:8894", "ELEMENT_ARRAY_BUFFER_BINDING:8895",
                "STATIC_DRAW:88e4", "STREAM_DRAW:88e0", "DYNAMIC_DRAW:88e8", "BUFFER_SIZE:8764", "BUFFER_USAGE:8765",
                "FLOAT:1406", "BYTE:1400", "UNSIGNED_BYTE:1401", "SHORT:1402", "UNSIGNED_SHORT:1403",
                "POINTS:0", "LINES:1", "LINE_LOOP:2", "LINE_STRIP:3", "TRIANGLES:4", "TRIANGLE_STRIP:5", "TRIANGLE_FAN:6",
                "MAX_VERTEX_ATTRIBS:8869", "VERTEX_ATTRIB_ARRAY_BUFFER_BINDING:889f", "VERTEX_ATTRIB_ARRAY_ENABLED:8622",
                "VERTEX_ATTRIB_ARRAY_SIZE:8623", "VERTEX_ATTRIB_ARRAY_STRIDE:8624", "VERTEX_ATTRIB_ARRAY_TYPE:8625",
                "VERTEX_ATTRIB_ARRAY_NORMALIZED:886a", "VERTEX_ATTRIB_ARRAY_POINTER:8645", "VIEWPORT:ba2",
                "FLOAT_VEC2:8b50", "FLOAT_VEC3:8b51", "FLOAT_VEC4:8b52", "INT:1404", "INT_VEC2:8b53", "INT_VEC3:8b54",
                "INT_VEC4:8b55", "BOOL:8b56", "BOOL_VEC2:8b57", "BOOL_VEC3:8b58", "BOOL_VEC4:8b59",
                "FLOAT_MAT2:8b5a", "FLOAT_MAT3:8b5b", "FLOAT_MAT4:8b5c", "SAMPLER_2D:8b5e", "SAMPLER_CUBE:8b60",
                "RGBA:1908", "RGB:1907", "ALPHA:1906", "LUMINANCE:1909", "LUMINANCE_ALPHA:190a", "NONE:0",
                "PACK_ALIGNMENT:d05", "UNPACK_ALIGNMENT:cf5", "UNPACK_FLIP_Y_WEBGL:9240", "UNPACK_PREMULTIPLY_ALPHA_WEBGL:9241",
                "UNPACK_COLORSPACE_CONVERSION_WEBGL:9243", "BROWSER_DEFAULT_WEBGL:9244",
                "IMPLEMENTATION_COLOR_READ_TYPE:8b9a", "IMPLEMENTATION_COLOR_READ_FORMAT:8b9b",
                "TEXTURE_2D:de1", "TEXTURE_CUBE_MAP:8513", "TEXTURE_CUBE_MAP_POSITIVE_X:8515", "TEXTURE_CUBE_MAP_NEGATIVE_X:8516",
                "TEXTURE_CUBE_MAP_POSITIVE_Y:8517", "TEXTURE_CUBE_MAP_NEGATIVE_Y:8518", "TEXTURE_CUBE_MAP_POSITIVE_Z:8519",
                "TEXTURE_CUBE_MAP_NEGATIVE_Z:851a", "TEXTURE_BINDING_2D:8069", "TEXTURE_BINDING_CUBE_MAP:8514", "ACTIVE_TEXTURE:84e0",
                "MAX_TEXTURE_SIZE:d33", "MAX_CUBE_MAP_TEXTURE_SIZE:851c", "MAX_TEXTURE_IMAGE_UNITS:8872",
                "MAX_VERTEX_TEXTURE_IMAGE_UNITS:8b4c", "MAX_COMBINED_TEXTURE_IMAGE_UNITS:8b4d",
                "TEXTURE_MAG_FILTER:2800", "TEXTURE_MIN_FILTER:2801", "TEXTURE_WRAP_S:2802", "TEXTURE_WRAP_T:2803",
                "NEAREST:2600", "LINEAR:2601", "NEAREST_MIPMAP_NEAREST:2700", "LINEAR_MIPMAP_NEAREST:2701",
                "NEAREST_MIPMAP_LINEAR:2702", "LINEAR_MIPMAP_LINEAR:2703", "REPEAT:2901", "CLAMP_TO_EDGE:812f",
                "MIRRORED_REPEAT:8370", "UNSIGNED_SHORT_4_4_4_4:8033", "UNSIGNED_SHORT_5_5_5_1:8034", "UNSIGNED_SHORT_5_6_5:8363" },
                new String[] { "READ_BUFFER:c02", "UNPACK_ROW_LENGTH:cf2", "UNPACK_SKIP_ROWS:cf3", "UNPACK_SKIP_PIXELS:cf4",
                "PACK_ROW_LENGTH:d02", "PACK_SKIP_ROWS:d03", "PACK_SKIP_PIXELS:d04", "COLOR:1800", "DEPTH:1801",
                "STENCIL:1802", "RED:1903", "RGB8:8051", "RGBA8:8058", "RGB10_A2:8059", "TEXTURE_BINDING_3D:806a",
                "UNPACK_SKIP_IMAGES:806d", "UNPACK_IMAGE_HEIGHT:806e", "TEXTURE_3D:806f", "TEXTURE_WRAP_R:8072",
                "MAX_3D_TEXTURE_SIZE:8073", "UNSIGNED_INT_2_10_10_10_REV:8368", "MAX_ELEMENTS_VERTICES:80e8",
                "MAX_ELEMENTS_INDICES:80e9", "TEXTURE_MIN_LOD:813a", "TEXTURE_MAX_LOD:813b", "TEXTURE_BASE_LEVEL:813c",
                "TEXTURE_MAX_LEVEL:813d", "MIN:8007", "MAX:8008", "DEPTH_COMPONENT24:81a6", "MAX_TEXTURE_LOD_BIAS:84fd",
                "TEXTURE_COMPARE_MODE:884c", "TEXTURE_COMPARE_FUNC:884d", "CURRENT_QUERY:8865", "QUERY_RESULT:8866",
                "QUERY_RESULT_AVAILABLE:8867", "STREAM_READ:88e1", "STREAM_COPY:88e2", "STATIC_READ:88e5",
                "STATIC_COPY:88e6", "DYNAMIC_READ:88e9", "DYNAMIC_COPY:88ea", "SAMPLER_3D:8b5f", "SAMPLER_2D_SHADOW:8b62",
                "FRAGMENT_SHADER_DERIVATIVE_HINT:8b8b", "PIXEL_PACK_BUFFER:88eb", "PIXEL_UNPACK_BUFFER:88ec",
                "PIXEL_PACK_BUFFER_BINDING:88ed", "PIXEL_UNPACK_BUFFER_BINDING:88ef", "SRGB:8c40", "SRGB8:8c41",
                "SRGB8_ALPHA8:8c43", "COMPARE_REF_TO_TEXTURE:884e", "RGBA32F:8814", "RGB32F:8815", "RGBA16F:881a",
                "RGB16F:881b", "VERTEX_ATTRIB_ARRAY_INTEGER:88fd", "MAX_ARRAY_TEXTURE_LAYERS:88ff",
                "TEXTURE_2D_ARRAY:8c1a", "TEXTURE_BINDING_2D_ARRAY:8c1d", "R11F_G11F_B10F:8c3a",
                "UNSIGNED_INT_10F_11F_11F_REV:8c3b", "RGB9_E5:8c3d", "UNSIGNED_INT_5_9_9_9_REV:8c3e",
                "TRANSFORM_FEEDBACK_BUFFER_MODE:8c7f", "MAX_TRANSFORM_FEEDBACK_SEPARATE_COMPONENTS:8c80",
                "TRANSFORM_FEEDBACK_VARYINGS:8c83", "TRANSFORM_FEEDBACK_BUFFER_START:8c84",
                "TRANSFORM_FEEDBACK_BUFFER_SIZE:8c85", "TRANSFORM_FEEDBACK_PRIMITIVES_WRITTEN:8c88",
                "RASTERIZER_DISCARD:8c89", "MAX_TRANSFORM_FEEDBACK_INTERLEAVED_COMPONENTS:8c8a",
                "MAX_TRANSFORM_FEEDBACK_SEPARATE_ATTRIBS:8c8b", "INTERLEAVED_ATTRIBS:8c8c", "SEPARATE_ATTRIBS:8c8d",
                "TRANSFORM_FEEDBACK_BUFFER:8c8e", "TRANSFORM_FEEDBACK_BUFFER_BINDING:8c8f", "RGBA32UI:8d70",
                "RGB32UI:8d71", "RGBA16UI:8d76", "RGB16UI:8d77", "RGBA8UI:8d7c", "RGB8UI:8d7d", "RGBA32I:8d82",
                "RGB32I:8d83", "RGBA16I:8d88", "RGB16I:8d89", "RGBA8I:8d8e", "RGB8I:8d8f", "RED_INTEGER:8d94",
                "RGB_INTEGER:8d98", "RGBA_INTEGER:8d99", "SAMPLER_2D_ARRAY:8dc1", "SAMPLER_2D_ARRAY_SHADOW:8dc4",
                "SAMPLER_CUBE_SHADOW:8dc5", "INT_SAMPLER_2D:8dca", "INT_SAMPLER_3D:8dcb", "INT_SAMPLER_CUBE:8dcc",
                "INT_SAMPLER_2D_ARRAY:8dcf", "UNSIGNED_INT_SAMPLER_2D:8dd2", "UNSIGNED_INT_SAMPLER_3D:8dd3",
                "UNSIGNED_INT_SAMPLER_CUBE:8dd4", "UNSIGNED_INT_SAMPLER_2D_ARRAY:8dd7", "DEPTH_COMPONENT32F:8cac",
                "DEPTH32F_STENCIL8:8cad", "FLOAT_32_UNSIGNED_INT_24_8_REV:8dad",
                "FRAMEBUFFER_ATTACHMENT_COLOR_ENCODING:8210", "FRAMEBUFFER_ATTACHMENT_COMPONENT_TYPE:8211",
                "FRAMEBUFFER_ATTACHMENT_RED_SIZE:8212", "FRAMEBUFFER_ATTACHMENT_GREEN_SIZE:8213",
                "FRAMEBUFFER_ATTACHMENT_BLUE_SIZE:8214", "FRAMEBUFFER_ATTACHMENT_ALPHA_SIZE:8215",
                "FRAMEBUFFER_ATTACHMENT_DEPTH_SIZE:8216", "FRAMEBUFFER_ATTACHMENT_STENCIL_SIZE:8217",
                "FRAMEBUFFER_DEFAULT:8218", "UNSIGNED_INT_24_8:84fa", "DEPTH24_STENCIL8:88f0", "UNSIGNED_NORMALIZED:8c17",
                "DRAW_FRAMEBUFFER_BINDING:8ca6", "READ_FRAMEBUFFER:8ca8", "DRAW_FRAMEBUFFER:8ca9",
                "READ_FRAMEBUFFER_BINDING:8caa", "RENDERBUFFER_SAMPLES:8cab", "FRAMEBUFFER_ATTACHMENT_TEXTURE_LAYER:8cd4",
                "FRAMEBUFFER_INCOMPLETE_MULTISAMPLE:8d56", "MAX_SAMPLES:8d57", "HALF_FLOAT:140b", "RG:8227",
                "RG_INTEGER:8228", "R8:8229", "RG8:822b", "R16F:822d", "R32F:822e", "RG16F:822f", "RG32F:8230",
                "R8I:8231", "R8UI:8232", "R16I:8233", "R16UI:8234", "R32I:8235", "R32UI:8236", "RG8I:8237", "RG8UI:8238",
                "RG16I:8239", "RG16UI:823a", "RG32I:823b", "RG32UI:823c", "VERTEX_ARRAY_BINDING:85b5", "R8_SNORM:8f94",
                "RG8_SNORM:8f95", "RGB8_SNORM:8f96", "RGBA8_SNORM:8f97", "SIGNED_NORMALIZED:8f9c",
                "COPY_READ_BUFFER:8f36", "COPY_WRITE_BUFFER:8f37", "COPY_READ_BUFFER_BINDING:8f36",
                "COPY_WRITE_BUFFER_BINDING:8f37", "UNIFORM_BUFFER:8a11", "UNIFORM_BUFFER_BINDING:8a28",
                "UNIFORM_BUFFER_START:8a29", "UNIFORM_BUFFER_SIZE:8a2a", "MAX_VERTEX_UNIFORM_BLOCKS:8a2b",
                "MAX_FRAGMENT_UNIFORM_BLOCKS:8a2d", "MAX_COMBINED_UNIFORM_BLOCKS:8a2e",
                "MAX_UNIFORM_BUFFER_BINDINGS:8a2f", "MAX_UNIFORM_BLOCK_SIZE:8a30",
                "MAX_COMBINED_VERTEX_UNIFORM_COMPONENTS:8a31", "MAX_COMBINED_FRAGMENT_UNIFORM_COMPONENTS:8a33",
                "UNIFORM_BUFFER_OFFSET_ALIGNMENT:8a34", "ACTIVE_UNIFORM_BLOCKS:8a36", "UNIFORM_TYPE:8a37",
                "UNIFORM_SIZE:8a38", "UNIFORM_BLOCK_INDEX:8a3a", "UNIFORM_OFFSET:8a3b", "UNIFORM_ARRAY_STRIDE:8a3c",
                "UNIFORM_MATRIX_STRIDE:8a3d", "UNIFORM_IS_ROW_MAJOR:8a3e", "UNIFORM_BLOCK_BINDING:8a3f",
                "UNIFORM_BLOCK_DATA_SIZE:8a40", "UNIFORM_BLOCK_ACTIVE_UNIFORMS:8a42",
                "UNIFORM_BLOCK_ACTIVE_UNIFORM_INDICES:8a43", "UNIFORM_BLOCK_REFERENCED_BY_VERTEX_SHADER:8a44",
                "UNIFORM_BLOCK_REFERENCED_BY_FRAGMENT_SHADER:8a46", "INVALID_INDEX:ffffffff",
                "MAX_SERVER_WAIT_TIMEOUT:9111", "OBJECT_TYPE:9112", "SYNC_CONDITION:9113", "SYNC_STATUS:9114",
                "SYNC_FLAGS:9115", "SYNC_FENCE:9116", "SYNC_GPU_COMMANDS_COMPLETE:9117", "UNSIGNALED:9118",
                "SIGNALED:9119", "ALREADY_SIGNALED:911a", "TIMEOUT_EXPIRED:911b", "CONDITION_SATISFIED:911c",
                "WAIT_FAILED:911d", "SYNC_FLUSH_COMMANDS_BIT:1", "VERTEX_ATTRIB_ARRAY_DIVISOR:88fe",
                "ANY_SAMPLES_PASSED:8c2f", "ANY_SAMPLES_PASSED_CONSERVATIVE:8d6a", "SAMPLER_BINDING:8919",
                "RGB10_A2UI:906f", "INT_2_10_10_10_REV:8d9f", "TRANSFORM_FEEDBACK:8e22", "TRANSFORM_FEEDBACK_PAUSED:8e23",
                "TRANSFORM_FEEDBACK_ACTIVE:8e24", "TRANSFORM_FEEDBACK_BINDING:8e25", "TEXTURE_IMMUTABLE_FORMAT:912f",
                "MAX_ELEMENT_INDEX:8d6b", "TEXTURE_IMMUTABLE_LEVELS:82df", "TIMEOUT_IGNORED:-1",
                "MAX_CLIENT_WAIT_TIMEOUT_WEBGL:9247", "DRAW_BUFFER0:8825", "DRAW_BUFFER1:8826", "COLOR_ATTACHMENT1:8ce1",
                "DRAW_BUFFER2:8827", "COLOR_ATTACHMENT2:8ce2", "DRAW_BUFFER3:8828", "COLOR_ATTACHMENT3:8ce3",
                "DRAW_BUFFER4:8829", "COLOR_ATTACHMENT4:8ce4", "DRAW_BUFFER5:882a", "COLOR_ATTACHMENT5:8ce5",
                "DRAW_BUFFER6:882b", "COLOR_ATTACHMENT6:8ce6", "DRAW_BUFFER7:882c", "COLOR_ATTACHMENT7:8ce7",
                "DRAW_BUFFER8:882d", "COLOR_ATTACHMENT8:8ce8", "DRAW_BUFFER9:882e", "COLOR_ATTACHMENT9:8ce9",
                "DRAW_BUFFER10:882f", "COLOR_ATTACHMENT10:8cea", "DRAW_BUFFER11:8830", "COLOR_ATTACHMENT11:8ceb",
                "DRAW_BUFFER12:8831", "COLOR_ATTACHMENT12:8cec", "DRAW_BUFFER13:8832", "COLOR_ATTACHMENT13:8ced",
                "DRAW_BUFFER14:8833", "COLOR_ATTACHMENT14:8cee", "DRAW_BUFFER15:8834", "COLOR_ATTACHMENT15:8cef",
                "MAX_DRAW_BUFFERS:8824", "MAX_COLOR_ATTACHMENTS:8cdf",
                "MAX_VERTEX_OUTPUT_COMPONENTS:9122", "MAX_FRAGMENT_INPUT_COMPONENTS:9125",
                "MAX_VERTEX_UNIFORM_COMPONENTS:8b4a", "MAX_FRAGMENT_UNIFORM_COMPONENTS:8b49",
                "MAX_VARYING_COMPONENTS:8b4b", "MIN_PROGRAM_TEXEL_OFFSET:8904", "MAX_PROGRAM_TEXEL_OFFSET:8905",
                "UNSIGNED_INT_VEC2:8dc6", "UNSIGNED_INT_VEC3:8dc7", "UNSIGNED_INT_VEC4:8dc8",
                "FLOAT_MAT2x3:8b65", "FLOAT_MAT2x4:8b66", "FLOAT_MAT3x2:8b67", "FLOAT_MAT3x4:8b68", "FLOAT_MAT4x2:8b69", "FLOAT_MAT4x3:8b6a" })) {
            String key = pair.substring(0, pair.indexOf(':'));
            JsValue value = Js.num(Long.parseLong(pair.substring(key.length() + 1), 16));
            proto.defineData(key, value, false, true, false);
            info.getConstructor().defineData(key, value, false, true, false);
        }
        // 캔버스와 크기는 매번 현재 상태에서 조회한다.
        for (final String key : new String[] { "canvas", "drawingBufferWidth", "drawingBufferHeight" }) {
            proto.defineAccessor(key, realm.newFunction("get " + key, 0, new NativeFunction.Call() {
                /** Reads one property. / 속성 하나를 읽는다. */
                public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                    WebGLContext state = receiver(self, second);
                    if ("canvas".equals(key)) return ((Wrapper) self).element;
                    int size = "drawingBufferWidth".equals(key) ? state.canvas.drawingWidth() : state.canvas.drawingHeight();
                    return Js.num(state.graphics.isLost() ? 0 : Math.max(1, size));
                }
            }), null, true, true);
        }
        // Web IDL의 필수 인수 수와 함수 length를 함께 지정한다.
        for (String entry : versionEntries(second, new String[] { "getContextAttributes0", "isContextLost0", "clearColor4", "clear1",
                "enable1", "disable1", "isEnabled1", "scissor4", "getError0", "getSupportedExtensions0", "getExtension1",
                "clearDepth1", "clearStencil1", "colorMask4", "depthMask1", "depthRange2", "depthFunc1",
                "frontFace1", "cullFace1", "stencilMask1", "stencilMaskSeparate2", "stencilOp3", "stencilOpSeparate4",
                "stencilFunc3", "stencilFuncSeparate4", "blendColor4", "blendEquation1", "blendEquationSeparate2",
                "blendFunc2", "blendFuncSeparate4", "lineWidth1", "polygonOffset2", "sampleCoverage2", "hint2", "flush0", "finish0",
                "createShader1", "shaderSource2", "compileShader1", "getShaderInfoLog1", "getShaderSource1",
                "isShader1", "getShaderParameter2", "deleteShader1", "createProgram0", "attachShader2", "detachShader2",
                "deleteProgram1", "getAttachedShaders1", "getProgramInfoLog1", "isProgram1", "getProgramParameter2",
                "linkProgram1", "validateProgram1", "useProgram1", "bindAttribLocation3", "getAttribLocation2", "getParameter1",
                "createBuffer0", "bindBuffer2", "bufferData3", "bufferSubData3", "isBuffer1", "deleteBuffer1",
                "getBufferParameter2", "vertexAttribPointer6", "enableVertexAttribArray1", "disableVertexAttribArray1",
                "getVertexAttrib2", "getVertexAttribOffset2", "drawArrays3", "drawElements4", "viewport4",
                "vertexAttrib1f2", "vertexAttrib2f3", "vertexAttrib3f4", "vertexAttrib4f5", "getShaderPrecisionFormat2",
                "vertexAttrib1fv2", "vertexAttrib2fv2", "vertexAttrib3fv2", "vertexAttrib4fv2",
                "getActiveAttrib2", "getActiveUniform2", "getUniformLocation2", "getUniform2",
                "uniform1f2", "uniform2f3", "uniform3f4", "uniform4f5", "uniform1i2", "uniform2i3", "uniform3i4", "uniform4i5",
                "uniform1fv2", "uniform2fv2", "uniform3fv2", "uniform4fv2", "uniform1iv2", "uniform2iv2", "uniform3iv2", "uniform4iv2",
                "uniformMatrix2fv3", "uniformMatrix3fv3", "uniformMatrix4fv3", "pixelStorei2", "readPixels7",
                "createFramebuffer0", "bindFramebuffer2", "deleteFramebuffer1", "isFramebuffer1", "checkFramebufferStatus1",
                "createRenderbuffer0", "bindRenderbuffer2", "deleteRenderbuffer1", "isRenderbuffer1", "renderbufferStorage4",
                "getRenderbufferParameter2", "getFramebufferAttachmentParameter3", "framebufferRenderbuffer4", "framebufferTexture2D5",
                "createTexture0", "bindTexture2", "activeTexture1", "deleteTexture1", "isTexture1", "texParameteri3", "texParameterf3",
                "copyTexImage2D8", "copyTexSubImage2D8", "compressedTexImage2D7", "compressedTexSubImage2D8",
                "getTexParameter2", "generateMipmap1", "texImage2D6", "texSubImage2D7" },
                new String[] { "fenceSync2", "isSync1", "deleteSync1", "clientWaitSync3", "waitSync3", "getSyncParameter2",
                "compressedTexImage3D8", "compressedTexSubImage3Da", "createQuery0", "deleteQuery1", "isQuery1", "beginQuery2", "endQuery1",
                "getQuery2", "getQueryParameter2", "createSampler0", "deleteSampler1", "bindSampler2", "isSampler1",
                "getSamplerParameter2", "samplerParameteri3", "samplerParameterf3", "invalidateFramebuffer2", "invalidateSubFramebuffer6", "blitFramebuffera", "getInternalformatParameter3", "renderbufferStorageMultisample5", "readBuffer1", "drawBuffers1", "copyTexSubImage3D9", "texStorage2D5", "texStorage3D6", "framebufferTextureLayer5", "texImage3Da", "texSubImage3Db", "clearBufferiv3", "clearBufferuiv3", "clearBufferfv3", "clearBufferfi4",
                "createTransformFeedback0", "bindTransformFeedback2", "deleteTransformFeedback1", "isTransformFeedback1",
                "beginTransformFeedback1", "pauseTransformFeedback0", "resumeTransformFeedback0", "endTransformFeedback0",
                "transformFeedbackVaryings3", "getTransformFeedbackVarying2",
                "uniformBlockBinding3", "getUniformBlockIndex2", "getUniformIndices2", "getActiveUniforms3",
                "getActiveUniformBlockParameter3", "getActiveUniformBlockName2", "bindBufferBase3", "bindBufferRange5", "getIndexedParameter2",
                "getBufferSubData3", "copyBufferSubData5", "vertexAttribDivisor2", "drawArraysInstanced4", "drawElementsInstanced5", "drawRangeElements6",
                "vertexAttribI4i5", "vertexAttribI4ui5", "vertexAttribI4iv2", "vertexAttribI4uiv2",
                "vertexAttribIPointer5", "createVertexArray0", "deleteVertexArray1", "isVertexArray1", "bindVertexArray1",
                "getFragDataLocation2", "uniform1ui2", "uniform2ui3", "uniform3ui4", "uniform4ui5",
                "uniform1uiv2", "uniform2uiv2", "uniform3uiv2", "uniform4uiv2",
                "uniformMatrix2x3fv3", "uniformMatrix2x4fv3", "uniformMatrix3x2fv3", "uniformMatrix3x4fv3", "uniformMatrix4x2fv3", "uniformMatrix4x3fv3" })) {
            final int count = Character.digit(entry.charAt(entry.length() - 1), 16);
            final String name = entry.substring(0, entry.length() - 1);
            proto.defineData(name, realm.newFunction(name, count, new NativeFunction.Call() {
                /** Validates the receiver and dispatches. / 수신자를 확인한 뒤 실행한다. */
                public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                    WebGLContext state = receiver(self, second);
                    if (args.length < count) throw JsException.typeError("Not enough arguments for " + name);
                    return state.call(r, name, args, ((Wrapper) self).getBridge());
                }
            }), true, true, true);
        }
    }

    /** Checks the receiver brand. / 수신자 종류를 확인한다.
     * @param self receiver / 수신자
     * @param second required interface / 필요한 인터페이스
     * @return context / 컨텍스트 */
    private static WebGLContext receiver(JsValue self, boolean second) {
        WebGLContext context = (WebGLContext) DomBridge.targetOf(self, WebGLContext.class);
        if (context == null || context.second != second || !(self instanceof Wrapper)) throw JsException.typeError("Illegal invocation");
        return context;
    }

    /** Gets the color storage of the default target.
     * 기본 렌더링 대상의 색상 저장 정보를 반환한다.
     * @return current color description / 현재 색상 정보 */
    WebGLTextures.Level backColor() {
        return new WebGLTextures.Level(canvas.drawingWidth(), canvas.drawingHeight(), attributes.alpha ? 0x1908 : 0x1907, 0x1401);
    }



    /** Tests whether the default buffer includes a depth or stencil image.
     * 기본 버퍼에 깊이 또는 스텐실 이미지가 있는지 확인한다.
     * @param point BACK, DEPTH or STENCIL / 색상·깊이·스텐실
     * @return true if present / 있으면 참 */
    boolean hasPlane(int point) {
        return point == 0x405 || (point == 0x1801 ? attributes.depth : attributes.stencil);
    }



    /** Returns the same resource limit to GLSL and getParameter.
     * GLSL과 getParameter에 같은 자원 상한을 반환한다.
     * @param key supported resource enum / 지원하는 자원 열거 값
     * @return script-visible maximum / 스크립트에 노출하는 상한 */
    int shaderLimit(int key) {
        if (second) {
            switch (key) {
                case 0x8b49: case 0x8b4a:
                    // 스크립트와 셰이더의 성분 수를 같은 벡터 예산으로 제한한다.
                    return Math.min(object(101, key, 0, null), 4 * WebGLUniforms.vectorLimit(this, key == 0x8b49 ? 0x8dfd : 0x8dfb));
                case 0x8824: case 0x8cdf:
                    return Math.min(16, object(101, key, 0, null));
                case 0x8b4b: case 0x9122: case 0x9125: case 0x8904: case 0x8905:
                    return object(101, key, 0, null);
                default: break;
            }
        }
        if (key == 0x8824) return 1;
        if (key == 0x8dfb || key == 0x8dfd) return WebGLUniforms.vectorLimit(this, key);
        if (key == 0x8dfc) return object(101, key, 0, null);
        return Ops.toInt32(key == 0x8869 ? buffers.parameter(null, key) : textures.get(key));
    }



    /** Records an invalid loss extension request even after device loss under the canvas lock.
     * 캔버스 잠금에서 장치 손실 뒤에도 손실 확장 요청의 오류를 기록한다. */
    private void extensionError() {
        if (error == 0) error = 0x502;
    }

    /** Records an error for getError. / getError로 조회할 오류를 기록한다.
     * @param code GL error / GL 오류 */
    void fail(int code) {
        synchronized (canvas) {
            if (error == 0 && !graphics.isLost()) error = code;
        }
    }

    /** Dispatches an object command. / 객체 명령을 전달한다.
     * @param operation operation number / 명령 번호
     * @param first object or type / 객체 또는 종류
     * @param second argument / 인수
     * @param text optional text / 선택 원문
     * @return operation result / 실행 결과 */
    int object(int operation, int first, int second, String text) {
        int[] values = { first, second };
        int status = graphics.command(operation, values, null, text);
        if (status > 0) fail(status);
        return status == 0 ? values[0] : 0;
    }

    /** Executes a vertex operation and publishes successful draws.
     * 정점 명령을 처리하고 성공한 그리기를 게시한다.
     * @param op operation / 명령
     * @param values arguments / 인수
     * @param data bytes / 바이트
     * @return true on success / 성공 시 참 */
    boolean vertex(int op, int[] values, byte[] data) {
        boolean draw = op == 22 || op == 23 || op == 110 || op == 111;
        if ((draw || op == 72 || op == 129) && !frames.ready(false)) return false;
        if (draw && (!state.canDraw(programs.selected()) || !textures.prepare(programs.selected()))) return false;
        int status;
        try {
            status = graphics.command(op, values, data, null);
        } finally {
            if (draw) textures.restore();
        }
        if (status > 0) fail(status);
        return status == 0;
    }

    /** Reads the driver log. / 드라이버 로그를 읽는다.
     * @param program true for programs / 프로그램이면 참
     * @param id driver object / 드라이버 객체
     * @return diagnostic / 진단 */
    String log(boolean program, int id) {
        String result = graphics.log(program, id);
        return result == null ? "" : result;
    }

    /** Makes an inert typed object in the lost namespace, without touching the driver.
     * 장치 호출 없이 손실된 이름 공간에 동작하지 않는 지정 형식의 객체를 만든다.
     * @param bridge script interfaces / 스크립트 인터페이스
     * @param name creation command / 생성 명령
     * @param args call arguments / 호출 인수
     * @return object valid only for type checks / 형식 검사에만 유효한 객체 */
    private JsValue lostObject(DomBridge bridge, String name, JsValue[] args) {
        if ("createVertexArray".equals(name)) {
            return new WebGLBuffers.VertexArray(bridge.getInterface("WebGLVertexArrayObject").getPrototype(), buffers);
        }
        JsObject proto = bridge.getInterface("WebGL" + name.substring(6)).getPrototype();
        // 복원하면 소유자 객체를 교체하므로 이 핸들은 영구적으로 바인딩할 수 없다.
        if ("createQuery".equals(name)) return new WebGLQueries.Query(queries, proto, 0);
        if ("createSampler".equals(name)) return new WebGLSamplers.Sampler(samplers, proto, 0);
        if ("createTransformFeedback".equals(name)) return new WebGLBuffers.Feedback(proto, buffers);
        if ("createBuffer".equals(name)) return new WebGLBuffers.Buffer(proto, buffers);
        if ("createTexture".equals(name)) return new WebGLTextures.Texture(textures, proto, 0);
        if ("createFramebuffer".equals(name)) return new WebGLFramebuffers.Frame(frames, proto, 0);
        if ("createRenderbuffer".equals(name)) return new WebGLFramebuffers.Render(frames, proto, 0);
        if ("createProgram".equals(name)) return new WebGLPrograms.Program(programs, proto, 0);
        if ("createShader".equals(name)) return new WebGLPrograms.Shader(programs, proto, 0, Ops.toInt32(args[0]));
        return Js.NULL;
    }

    /** Executes a validated operation. / 검증한 연산을 실행한다.
     * @param r realm / 스크립트 영역
     * @param name method / 메서드
     * @param args arguments / 인수
     * @param bridge owning realm bridge / 소유 영역의 브리지
     * @return script result / 스크립트 결과 */
    private JsValue call(JsRealm r, String name, JsValue[] args, DomBridge bridge) {
        if ("getContextAttributes".equals(name)) return graphics.isLost() ? Js.NULL : attributes.snapshot(r);
        if ("isContextLost".equals(name)) return Js.bool(graphics.isLost());
        if ("getError".equals(name)) {
            synchronized (canvas) {
                if (reportLoss) {
                    reportLoss = false;
                    return Js.num(0x9242);
                }
                int result = error;
                error = 0;
                return Js.num(result);
            }
        }
        if (graphics.isLost()) {
            if (name.startsWith("is")) return Js.FALSE;
            if ("getAttribLocation".equals(name) || "getFragDataLocation".equals(name)) return Js.num(-1);
            if ("getUniformBlockIndex".equals(name)) return Js.num(4294967295L);
            if ("checkFramebufferStatus".equals(name)) return Js.num(0x8cdd);
            if ("getVertexAttribOffset".equals(name)) return Js.num(0);
            if ("clientWaitSync".equals(name)) return Js.num(0x911d);
            if ("fenceSync".equals(name)) return new WebGLQueries.Sync(queries, bridge.getInterface("WebGLSync").getPrototype(), 0);
            if (name.startsWith("create")) return lostObject(bridge, name, args);
            return name.startsWith("get") ? Js.NULL : Js.UNDEFINED;
        }
        if ("getInternalformatParameter".equals(name)) {
            int target = Ops.toInt32(args[0]), format = Ops.toInt32(args[1]), param = Ops.toInt32(args[2]);
            if (target != 0x8d41 || param != 0x80a9) {
                fail(0x500);
                return Js.NULL;
            }
            // 비트 폭을 생략한 RGB(A)의 조회만 기본 8비트 저장 형식으로 해석한다.
            int[] samples = frames.supported(format == 0x1908 ? 0x8058 : format == 0x1907 ? 0x8051 : format);
            return samples == null ? Js.NULL : WebGLState.vector(r, null, samples);
        }
        if ("getSupportedExtensions".equals(name)) return textures.extensions(r);
        if ("getExtension".equals(name)) {
            String ext = Ops.toString(args[0]);
            if (!second && "OES_vertex_array_object".equalsIgnoreCase(ext) && ext.matches("[a-zA-Z_]+")) return buffers.arrays(bridge);
            if ((ext.regionMatches(true, 0, "OES_texture_", 0, 12) || "EXT_sRGB".equalsIgnoreCase(ext))
                    && ext.matches("[a-zA-Z_]+")) return textures.enable(r, ext);
            return extension(r, ext);
        }
        if ("clearColor".equals(name)) {
            float[] next = new float[4];
            // 인수 변환 중 예외가 나면 기존 색을 유지한다.
            for (int i = 0; i < 4; i++) {
                double value = Ops.toNumber(args[i]);
                next[i] = value > 0 ? (float) Math.min(1, value) : 0;
            }
            System.arraycopy(next, 0, color, 0, 4);
        } else if (name.startsWith("clearBuffer")) {
            frames.clear(name, args);
        } else if ("clear".equals(name)) {
            int bits = Ops.toInt32(args[0]);
            if ((bits & ~0x4500) != 0) fail(0x501);
            else if (second && (bits & 0x4000) != 0 && frames.integerDraw()) fail(0x502);


            else vertex(72, new int[] { bits, Float.floatToIntBits(color[0]), Float.floatToIntBits(color[1]),
                    Float.floatToIntBits(color[2]), Float.floatToIntBits(color[3]) }, null);
        } else if ("scissor".equals(name)) {
            int x = Ops.toInt32(args[0]), y = Ops.toInt32(args[1]), w = Ops.toInt32(args[2]), h = Ops.toInt32(args[3]);
            if (w < 0 || h < 0) fail(0x501);
            else {
                box[0] = x;
                box[1] = y;
                box[2] = w;
                box[3] = h;
                graphics.scissor(clipped, x, y, w, h);
            }
        } else if ("enable".equals(name) || "disable".equals(name) || "isEnabled".equals(name)) {
            int cap = Ops.toInt32(args[0]);
            if (cap != 0xc11) {
                return state.capability(name, cap);
            } else {
                if ("isEnabled".equals(name)) return Js.bool(clipped);
                clipped = "enable".equals(name);
                graphics.scissor(clipped, box[0], box[1], box[2], box[3]);
            }
        } else {
            // 나머지 연산은 준비된 컨텍스트에서만 처리한다.
            if ("getShaderPrecisionFormat".equals(name)) {
                int[] v = { Ops.toInt32(args[0]), Ops.toInt32(args[1]), 0 };
                return vertex(102, v, null) ? new Precision(bridge, v) : Js.NULL;
            }
            if (state.call(name, args)) return Js.UNDEFINED;
            if ("pixelStorei".equals(name)) {
                pixels.set(Ops.toInt32(args[0]), Ops.toInt32(args[1]));
                return Js.UNDEFINED;
            }
            if ("readPixels".equals(name)) {
                pixels.read(args);
                return Js.UNDEFINED;
            }
            if ("getParameter".equals(name)) {
                int key = Ops.toInt32(args[0]);
                if (key == 0x8b8d) return programs.current();
                if (second && (key == 0x8824 || key == 0x8cdf || key == 0x9122 || key == 0x9125
                        || key == 0x8904 || key == 0x8905 || key >= 0x8b49 && key <= 0x8b4b)) return Js.num(shaderLimit(key));
                // 장치 식별 문자열은 직접 노출하지 않는다.
                if (key == 0x1f00) return Js.str("SwingWebPanel");
                if (key == 0x1f01) return Js.str("WebGL hardware renderer");
                if (key == 0x1f02) return Js.str(second ? "WebGL 2.0 (SwingWebPanel)" : "WebGL 1.0 (SwingWebPanel)");
                if (key == 0x8b8c) return Js.str(second ? "WebGL GLSL ES 3.00 (SwingWebPanel)" : "WebGL GLSL ES 1.0 (SwingWebPanel)");
                if (key == 0x86a3) return TypedArrays.newTypedArray(r, ElementType.UINT32,
                        TypedArrays.newArrayBuffer(r, new byte[0]), 0, 0);
                if (key == 0x8dfb || key == 0x8dfd) return Js.num(WebGLUniforms.vectorLimit(this, key));
                if (key == 0xd50 || key == 0x8dfc) return Js.num(object(101, key, 0, null));
                if (key == 0xd3a) {
                    int[] limits = { key, 0 };
                    return vertex(101, limits, null) ? WebGLState.vector(r, null, limits) : Js.NULL;
                }
                if (key >= 0xd52 && key <= 0xd57) return Js.num(object(73, key, 0, null));
                if (key == 0xc11) return Js.bool(clipped);
                if (key == 0xc10) return WebGLState.vector(r, null, box);
                if (key == 0xc22) return WebGLState.vector(r, color, null);
                JsValue value = state.get(r, key);
                if (value != null) return value;
                JsValue frame = frames.get(key);
                if (frame != null) return frame;
                JsValue pixel = pixels.get(key);
                if (pixel != null) return pixel;
                JsValue texture = textures.get(key);
                if (texture != null) return texture;
                return buffers.parameter(r, key);
            }
            if (name.indexOf("Sync") >= 0) return queries.sync(bridge, name, args);
            if (name.indexOf("Query") >= 0) return queries.call(bridge, name, args);
            if (name.indexOf("ampler") >= 0) return samplers.call(bridge, name, args);
            if (name.indexOf("ramebuffer") >= 0 || name.indexOf("enderbuffer") >= 0
                    || "readBuffer".equals(name) || "drawBuffers".equals(name)) return frames.call(bridge, name, args);
            if (name.endsWith("TransformFeedback") || "getIndexedParameter".equals(name) || name.indexOf("Buffer") >= 0 || name.startsWith("buffer") || name.indexOf("VertexAttrib") >= 0
                    || name.endsWith("VertexArray") || name.startsWith("vertexAttrib") || name.startsWith("draw") || "viewport".equals(name)) {
                return buffers.call(bridge, name, args, programs);
            }
            if (name.startsWith("compressedTex") || name.startsWith("copyTex") || name.endsWith("Texture")
                    || name.startsWith("tex") || "getTexParameter".equals(name) || "generateMipmap".equals(name)) {
                return textures.call(bridge, name, args);
            }
            return programs.call(bridge, name, args);
        }
        return Js.UNDEFINED;
    }
}
