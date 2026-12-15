package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.js.dom.HostObject;

/** Canvas context that replaces its image by transferring a bitmap. / 비트맵을 받아 출력 그림을 교체하는 캔버스 컨텍스트. */
final class BitmapRenderingContext {

    /** The bound canvas surface. / 연결된 캔버스 표면. */
    private final CanvasSurface surface;

    /** Binds a surface to the context. / 캔버스 표면과 컨텍스트를 연결한다.
     * @param surface canvas drawing surface / 캔버스 표면 */
    BitmapRenderingContext(CanvasSurface surface) {
        this.surface = surface;
    }

    /** Keeps the canvas reachable while JavaScript holds its context wrapper. / 스크립트가 컨텍스트 래퍼를 보유하는 동안 캔버스를 살려 둔다. */
    private static final class Wrapper extends HostObject {
        /** The context's canvas in this realm. / 이 영역에서 컨텍스트가 연결된 캔버스. */
        private final JsValue canvas;

        /** Captures the canvas without retaining it from the weak surface map. / 약한 표면 맵에서 캔버스를 잡지 않고 래퍼에 보존한다.
         * @param bridge DOM bridge / DOM 브리지
         * @param prototype context prototype / 컨텍스트 프로토타입
         * @param context Java context / Java 컨텍스트 */
        Wrapper(DomBridge bridge, JsObject prototype, BitmapRenderingContext context) {
            super(bridge, prototype, context);
            canvas = bridge.toJs(context.surface.getOwner());
        }
    }

    /** Selects and wraps a bitmap renderer for either kind of canvas. / 두 종류의 캔버스에서 비트맵 표시 컨텍스트를 골라 감싼다.
     * @param bridge current DOM bridge / 현재 DOM 브리지
     * @param surface canvas surface / 캔버스 표면
     * @param options optional settings dictionary / 선택 설정 사전
     * @return existing or new context, or null for a different context mode / 기존 또는 새 컨텍스트. 다른 모드는 null */
    static JsValue select(DomBridge bridge, CanvasSurface surface, JsValue options) {
        synchronized (surface) {
            BitmapRenderingContext context = surface.bitmapContext();
            // 모드가 이미 결정되면 속성 사전의 접근자를 실행하지 않는다.
            if (!surface.hasContext()) {
                JsValue alpha = options instanceof JsObject ? ((JsObject) options).get("alpha") : Js.UNDEFINED;
                context = surface.selectBitmapContext(alpha.isUndefined() || Ops.toBoolean(alpha));
            }
            return context == null ? Js.NULL : bridge.toJs(context);
        }
    }

    /** Installs the shared window/worker interface. / 창과 워커가 공유하는 인터페이스를 설치한다.
     * @param bridge DOM bridge / DOM 브리지
     * @param realm realm for the interface functions / 인터페이스 함수의 영역 */
    static void install(final DomBridge bridge, JsRealm realm) {
        String name = "ImageBitmapRenderingContext";
        bridge.defineInterface(name, null, BitmapRenderingContext.class, new String[0]);
        bridge.setFactory(name, new DomBridge.Factory() {
            /** Creates a wrapper with the bound canvas. / 연결된 캔버스를 보관하는 래퍼를 만든다. */
            public HostObject create(DomBridge owner, JsObject prototype, Object context) {
                return new Wrapper(owner, prototype, (BitmapRenderingContext) context);
            }
        });
        JsObject proto = bridge.getInterface(name).getPrototype();
        proto.defineAccessor("canvas", realm.newFunction("get canvas", 0, new NativeFunction.Call() {
            /** Returns the canvas that owns this context. / 이 컨텍스트를 소유한 캔버스를 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                receiver(self);
                return ((Wrapper) self).canvas;
            }
        }), null, true, true);
        proto.defineData("transferFromImageBitmap", realm.newFunction("transferFromImageBitmap", 1, new NativeFunction.Call() {
            /** Adopts the bitmap pixels or restores a blank output. / 비트맵 화소를 받거나 빈 출력으로 되돌린다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                BitmapRenderingContext context = receiver(self);
                if (args.length == 0) {
                    throw JsException.typeError("transferFromImageBitmap requires an argument");
                }
                JsValue value = args[0];
                CanvasImage image = null;
                // nullable Web IDL 인수에서 null과 undefined를 빈 출력으로 변환한다.
                if (!value.isNull() && !value.isUndefined()) {
                    ImageBitmapValue bitmap = (ImageBitmapValue) DomBridge.targetOf(value, ImageBitmapValue.class);
                    if (bitmap == null) {
                        throw JsException.typeError("The supplied value is not an ImageBitmap");
                    }
                    image = bitmap.detach();
                    if (image == null) {
                        throw bridge.domError(DomException.invalidState("The ImageBitmap has been detached"));
                    }
                }
                context.surface.replaceImage(image);
                return Js.UNDEFINED;
            }
        }), true, true, true);
    }

    /** Verifies the bitmap context brand. / 비트맵 컨텍스트 수신자의 형식을 확인한다.
     * @param self method receiver / 메서드 수신자
     * @return the wrapped context / 감싼 컨텍스트 */
    private static BitmapRenderingContext receiver(JsValue self) {
        BitmapRenderingContext context = (BitmapRenderingContext) DomBridge.targetOf(self, BitmapRenderingContext.class);
        if (context == null) {
            throw JsException.typeError("Illegal invocation");
        }
        return context;
    }
}
