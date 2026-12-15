package org.duckdns.hjow.swingwebpanel.js.host;

import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.MutationRecord;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseCapability;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseInterop;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;

/**
 * Pointer Lock API of one page (W3C Pointer Lock 2): <code>requestPointerLock()</code>,
 * <code>document.exitPointerLock()</code>, <code>document.pointerLockElement</code> and the two pointer-lock events.
 * The host keeps the cursor over the component where the operating system permits that; otherwise movement events still
 * carry component-local relative movement. The Java limitation is documented in <code>docs/progress/html5test.md</code>.
 * <p>
 * 한 페이지의 Pointer Lock API(W3C Pointer Lock 2): <code>requestPointerLock()</code>,
 * <code>document.exitPointerLock()</code>, <code>document.pointerLockElement</code> 와 두 이벤트. 운영체제가 허용하면
 * 호스트가 커서를 컴포넌트 위에 유지하고, 그렇지 않으면 이동 이벤트에 컴포넌트 좌표계의 상대 이동량을 넣는다. Java의
 * 한계는 <code>docs/progress/html5test.md</code> 에 기록한다.
 */
final class PointerLockApi {
    /** Pointer-lock events. / 포인터 잠금 이벤트. */
    static final String[] EVENTS = { "pointerlockchange", "pointerlockerror" };

    /** Owning page. / 소유 페이지. */
    private final PageScripts page;
    /** Locked element, or null. / 잠근 요소. 없으면 null. */
    private Element locked;

    /** Creates the API. / API 를 만든다.
     * @param page owning page / 소유 페이지 */
    PointerLockApi(PageScripts page) {
        this.page = page;
    }

    /** Installs Element and Document members. / Element 와 Document 멤버를 설치한다. */
    void install() {
        final DomBridge bridge = page.getBridge();
        JsRealm realm = page.getRealm();
        JsObject element = bridge.getInterface("Element").getPrototype();
        JsObject document = bridge.getInterface("Document").getPrototype();
        element.defineBuiltin("requestPointerLock", realm.newFunction("requestPointerLock", 0, new NativeFunction.Call() {
            /** Requests pointer lock. / 포인터 잠금을 요청한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return request(r, self, Js.arg(args, 0));
            }
        }));
        document.defineBuiltin("exitPointerLock", realm.newFunction("exitPointerLock", 0, new NativeFunction.Call() {
            /** Exits pointer lock. / 포인터 잠금을 끝낸다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Document d = document(self);
                if (d != page.getDocument() || locked == null) {
                    return Js.UNDEFINED;
                }
                unlock();
                return Js.UNDEFINED;
            }
        }));
        document.defineAccessor("pointerLockElement", realm.newFunction("get pointerLockElement", 0, new NativeFunction.Call() {
            /** Returns the locked element. / 잠근 요소를 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return document(self) == page.getDocument() && locked != null ? bridge.toJs(locked) : Js.NULL;
            }
        }), null, true, true);
        bridge.getEventHandlers().define(document, Document.class, EVENTS);
        bridge.getEventHandlers().defineBound(realm.getGlobalObject(), page.getWindow(), EVENTS);
    }

    /** Requests pointer lock and returns the resolution promise. / 포인터 잠금을 요청하고 결과 프라미스를 반환한다.
     * @param realm caller realm / 호출자의 realm
     * @param self receiver / 수신자
     * @param options options dictionary / 옵션 사전
     * @return promise / 프라미스 */
    private JsValue request(JsRealm realm, JsValue self, JsValue options) {
        PromiseCapability promise = PromiseInterop.newCapability(realm);
        Element element = (Element) DomBridge.targetOf(self, Element.class);
        if (element == null) {
            reject(realm, promise, "Illegal invocation");
            return promise.getPromise();
        }
        try {
            if (!options.isNullOrUndefined()) {
                if (!options.isObject()) {
                    throw JsException.typeError("PointerLockOptions must be an object");
                }
                if (Ops.toBoolean(((JsObject) options).get("unadjustedMovement"))) {
                    throw page.getBridge().domError(DomException.notSupported("Raw mouse movement is unavailable."));
                }
            }
        } catch (JsException e) {
            promise.reject(e.getValue(realm));
            return promise.getPromise();
        }
        Document doc = element.getOwnerDocument();
        boolean allowed = doc == page.getDocument() && !page.isDisposed() && element.isConnected()
                && (locked != null || page.getEnvironment().consumeUserActivation());
        if (allowed && locked == element) {
            promise.resolve(Js.UNDEFINED);
            return promise.getPromise();
        }
        if (!allowed || !page.getEnvironment().requestPointerLock(element)) {
            fire("pointerlockerror", page.getDocument());
            reject(realm, promise, "Pointer lock request denied.");
            return promise.getPromise();
        }
        if (locked != element) {
            locked = element;
            fire("pointerlockchange", page.getDocument());
        }
        promise.resolve(Js.UNDEFINED);
        return promise.getPromise();
    }

    /** Releases a removed target. / 제거된 대상의 잠금을 푼다.
     * @param record mutation / 변경 기록 */
    void mutated(MutationRecord record) {
        if (locked != null && !locked.isConnected()) {
            unlock();
        }
    }

    /** Ends pointer lock for the host or Escape. / 호스트나 Esc 키를 위해 포인터 잠금을 끝낸다. */
    void fullyExit() {
        unlock();
    }

    /** Releases the lock and fires the change event. / 잠금을 풀고 변경 이벤트를 발생시킨다. */
    private void unlock() {
        Element old = locked;
        if (old == null) {
            return;
        }
        locked = null;
        page.getEnvironment().exitPointerLock();
        fire("pointerlockchange", page.getDocument());
    }

    /** Fires a trusted pointer-lock event. / 신뢰 포인터 잠금 이벤트를 발생시킨다.
     * @param type event type / 이벤트 종류
     * @param target event target / 이벤트 대상 */
    private void fire(String type, org.duckdns.hjow.swingwebpanel.dom.EventTarget target) {
        Event event = new Event(type, "pointerlockerror".equals(type), false);
        event.setComposed(true);
        target.dispatchTrustedEvent(event);
    }

    /** Validates a Document receiver. / Document 수신자를 검사한다.
     * @param self receiver / 수신자
     * @return document / 문서 */
    private static Document document(JsValue self) {
        Document document = (Document) DomBridge.targetOf(self, Document.class);
        if (document == null) {
            throw JsException.typeError("Illegal invocation");
        }
        return document;
    }

    /** Rejects a request with a TypeError. / TypeError 로 요청을 거부한다.
     * @param realm realm / realm
     * @param promise capability / 프라미스 기능
     * @param message reason / 이유 */
    private static void reject(JsRealm realm, PromiseCapability promise, String message) {
        promise.reject(JsException.typeError(message).getValue(realm));
    }
}
