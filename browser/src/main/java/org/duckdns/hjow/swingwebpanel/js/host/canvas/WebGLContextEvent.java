package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.js.dom.HostObject;

/** Describes a WebGL device transition. / WebGL 장치 상태 변경을 나타낸다. */
public final class WebGLContextEvent extends Event {
    /** Exposed interface name. / 노출할 인터페이스 이름이다. */
    private static final String NAME = "WebGLContextEvent";
    /** Diagnostic text. / 진단 메시지다. */
    private final String message;

    /** Creates a context event. / 컨텍스트 이벤트를 만든다.
     * @param type event name / 이벤트 이름
     * @param bubbles propagation / 전파 여부
     * @param cancelable allows cancellation / 취소 가능 여부
     * @param message diagnostic text / 진단 메시지 */
    WebGLContextEvent(String type, boolean bubbles, boolean cancelable, String message) {
        super(type, bubbles, cancelable);
        this.message = message;
    }

    /** Returns the status message. / 상태 메시지를 반환한다.
     * @return message / 메시지 */
    public String getStatusMessage() { return message; }

    /** Installs the constructor and specific event classifier before the generic one.
     * 일반 이벤트 분류보다 먼저 적용할 분류기와 생성자를 설치한다.
     * @param bridge DOM bridge / DOM 브리지
     * @param realm script realm / 스크립트 영역 */
    static void install(final DomBridge bridge, JsRealm realm) {
        final DomBridge.InterfaceInfo info = bridge.defineInterface(NAME, "Event", WebGLContextEvent.class,
                new String[] { "a:statusMessage" });
        bridge.addPriorityClassifier(new DomBridge.Classifier() {
            /** Identifies these events. / 이 종류의 이벤트를 구분한다.
             * @param target object / 객체
             * @return interface name / 인터페이스 이름 */
            public String classify(Object target) { return target instanceof WebGLContextEvent ? NAME : null; }
        });
        bridge.setConstructor(NAME, new NativeFunction(realm, bridge.getInterface("Event").getConstructor(), NAME, 1,
                new NativeFunction.Call() {
            /** Rejects plain calls. / 일반 호출을 거부한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                throw JsException.typeError("WebGLContextEvent requires new");
            }
        }, new NativeFunction.Construct() {
            /** Converts event options. / 이벤트 설정을 변환한다. */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                if (args.length < 1) throw JsException.typeError("Expected event type");
                String type = Ops.toString(args[0]);
                JsValue init = Js.arg(args, 1);
                if (!init.isNullOrUndefined() && !init.isObject()) throw JsException.typeError("Expected event dictionary");
                JsObject o = init.isObject() ? (JsObject)init : r.newObject();
                boolean bubbles = Ops.toBoolean(o.get("bubbles"));
                boolean cancel = Ops.toBoolean(o.get("cancelable"));
                boolean composed = Ops.toBoolean(o.get("composed"));
                JsValue value = o.get("statusMessage");
                WebGLContextEvent e = new WebGLContextEvent(type, bubbles, cancel, value.isUndefined() ? "" : Ops.toString(value));
                e.setComposed(composed);
                HostObject w = bridge.wrap(e);
                w.setPrototypeOf(Ops.getPrototypeFromConstructor(r, newTarget, info.getPrototype()));
                return w;
            }
        }));
    }
}
