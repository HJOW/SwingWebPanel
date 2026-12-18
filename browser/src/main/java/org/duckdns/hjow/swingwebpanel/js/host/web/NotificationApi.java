package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.NotificationRequest;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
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
import org.duckdns.hjow.swingwebpanel.js.dom.HostObject;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.js.host.structured.ClonedValue;
import org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredClone;
import org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredCloneException;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/**
 * Notifications API with a host permission and a Swing display extension point. Permission is denied by default and
 * {@link org.duckdns.hjow.swingwebpanel.SwingWebPanel#setNotificationsEnabled(boolean)} opts the component in.
 * <p>
 * 호스트 권한과 Swing 표시 확장 지점을 쓰는 Notifications API. 기본값은 거부이며
 * {@link org.duckdns.hjow.swingwebpanel.SwingWebPanel#setNotificationsEnabled(boolean)} 로 컴포넌트에 허용해야 한다.
 */
public final class NotificationApi {
    /** Notification event names. / 알림 이벤트 이름. */
    private static final String[] EVENTS = { "click", "show", "error", "close" };

    /** Java event target behind a script Notification. / 스크립트 Notification 뒤의 Java 이벤트 대상. */
    static final class Target extends EventTarget {
        /** Notification title. / 알림 제목. */
        final String title;
        /** Text direction. / 글 방향. */
        final String dir;
        /** Language tag. / 언어 태그. */
        final String lang;
        /** Notification body. / 알림 본문. */
        final String body;
        /** Notification tag. / 알림 태그. */
        final String tag;
        /** Icon address. / 아이콘 주소. */
        final String icon;
        /** Structured-cloned data. / 구조화 복제한 자료. */
        final ClonedValue data;
        /** Host request, or null after failure. / 호스트 요청. 실패하면 null. */
        NotificationRequest request;

        /** Creates the target. / 대상을 만든다. */
        Target(String title, String dir, String lang, String body, String tag, String icon, ClonedValue data) {
            this.title = title;
            this.dir = dir;
            this.lang = lang;
            this.body = body;
            this.tag = tag;
            this.icon = icon;
            this.data = data;
        }
    }

    /** Owning page. / 소유 페이지. */
    private final PageScripts page;
    /** Notification prototype. / Notification 프로토타입. */
    private JsObject prototype;
    /** Open requests of this page. / 이 페이지의 열린 요청. */
    private final List<NotificationRequest> open = new ArrayList<NotificationRequest>();

    /** Creates the installer. / 설치기를 만든다.
     * @param page owning page / 소유 페이지 */
    public NotificationApi(PageScripts page) {
        this.page = page;
    }

    /** Installs the Window.Notification interface. / Window.Notification 인터페이스를 설치한다.
     * @param global window object / window 객체 */
    public void install(JsObject global) {
        final DomBridge bridge = page.getBridge();
        final JsRealm realm = page.getRealm();
        bridge.addClassifier(new DomBridge.Classifier() {
            /** Selects Notification for its Java target. / Java 대상이 Notification 인지 고른다. */
            public String classify(Object target) {
                return target instanceof Target ? "Notification" : null;
            }
        });
        DomBridge.InterfaceInfo info = bridge.defineInterface("Notification", "EventTarget", Target.class, new String[0]);
        prototype = info.getPrototype();
        bridge.getEventHandlers().define(prototype, Target.class, EVENTS);
        NativeFunction ctor = new NativeFunction(realm, realm.getFunctionPrototype(), "Notification", 1, new NativeFunction.Call() {
            /** Refuses a call without new. / new 없는 호출을 거부한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                throw JsException.typeError("Failed to construct 'Notification': Please use the 'new' operator.");
            }
        }, new NativeFunction.Construct() {
            /** Constructs and displays a notification. / 알림을 만들고 표시한다. */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                Natives.requireArgs(args, 1, "constructor", "Notification");
                String title = Natives.usv(args[0]);
                JsValue optionValue = Js.arg(args, 1);
                String[] values = options(optionValue);
                ClonedValue data;
                try {
                    JsValue initial = optionValue instanceof JsObject ? ((JsObject) optionValue).get("data") : Js.UNDEFINED;
                    // Notifications 표준의 data 는 저장소용 직렬화(StructuredSerializeForStorage)를 쓴다.
                    data = StructuredClone.serializeForStorage(r, initial, StructuredClone.DEFAULT_MAX_BYTES);
                } catch (StructuredCloneException e) {
                    throw bridge.domError(new DomException(e.getName(), DomException.DATA_CLONE_ERR, e.getMessage()));
                }
                final Target target = new Target(title, values[0], values[1], values[2], values[3], values[4], data);
                final HostObject wrapper = bridge.wrap(target);
                wrapper.setPrototypeOf(Ops.getPrototypeFromConstructor(r, newTarget, prototype));
                final NotificationRequest request = new NotificationRequest(
                        Origin.of(page.getDocument().getUrl()).serialize(), title, values[2], values[3], values[4], values[0], values[1],
                        new NotificationRequest.Action() {
                            /** Schedules the show event. / show 이벤트를 예약한다. */
                            public void shown() { deliver(target, "show"); }
                            /** Schedules the click event. / click 이벤트를 예약한다. */
                            public void clicked() { deliver(target, "click"); }
                            /** Schedules the close event. / close 이벤트를 예약한다. */
                            public void closed() { forget(target.request); deliver(target, "close"); }
                            /** Schedules the error event. / error 이벤트를 예약한다. */
                            public void error() { forget(target.request); deliver(target, "error"); }
                        });
                target.request = request;
                if (!page.getEnvironment().isNotificationPermissionGranted()) {
                    // 표시 단계에서 권한이 없으면 생성은 성공하고 error 이벤트를 보낸다.
                    deliver(target, "error");
                    return wrapper;
                }
                synchronized (open) {
                    open.add(request);
                }
                page.getEnvironment().showNotification(request);
                return wrapper;
            }
        });
        bridge.setConstructor("Notification", ctor);
        ctor.defineAccessor("permission", realm.newFunction("get permission", 0, new NativeFunction.Call() {
            /** Returns the host permission. / 호스트 권한을 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return Js.str(permission());
            }
        }), null, false, true);
        ctor.defineAccessor("maxActions", realm.newFunction("get maxActions", 0, new NativeFunction.Call() {
            /** No action buttons are exposed by the default Swing display. / 기본 Swing 표시부는 동작 단추를 노출하지 않는다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return Js.num(0);
            }
        }), null, false, true);
        ctor.defineBuiltin("requestPermission", realm.newFunction("requestPermission", 0, new NativeFunction.Call() {
            /** Requests the host permission (configured by Java, never by the page). / 페이지가 아니라 Java 로 구성한 호스트 권한을 요청한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                final JsValue result = Js.str(permission());
                final JsValue callback = Js.arg(args, 0);
                if (!callback.isUndefined() && !callback.isCallable()) {
                    throw JsException.typeError("Notification.requestPermission callback must be callable");
                }
                final PromiseCapability promise = PromiseInterop.newCapability(r);
                final JsRealm realm = r;
                r.enqueueExternalJob(new Runnable() {
                    /** Delivers the permission asynchronously. / 권한을 비동기로 전달한다. */
                    public void run() {
                        try {
                            if (callback.isCallable()) {
                                Ops.call(callback, Js.UNDEFINED, new JsValue[] { result });
                            }
                        } finally {
                            promise.resolve(result);
                        }
                    }
                });
                return promise.getPromise();
            }
        }));
        Natives.method(realm, prototype, "close", 0, this, "close");
        // 모든 표시 옵션을 같은 자료 형식과 읽기 전용 접근자로 연결한다.
        for (int i = 0; i < 8; i++) {
            final int index = i;
            final String name = new String[] { "title", "dir", "lang", "body", "tag", "icon", "data", "badge" }[i];
            prototype.defineAccessor(name, realm.newFunction("get " + name, 0, new NativeFunction.Call() {
                /** Returns an option. / 옵션을 반환한다. */
                public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                    Target target = notificationTarget(self);
                    // 옵션의 읽기 위치에 따라 원래 형식의 값을 돌려준다.
                    switch (index) {
                        case 0: return Js.str(target.title);
                        case 1: return Js.str(target.dir);
                        case 2: return Js.str(target.lang);
                        case 3: return Js.str(target.body);
                        case 4: return Js.str(target.tag);
                        case 5: return Js.str(target.icon);
                        case 6: return StructuredClone.deserialize(r, target.data);
                        default: return Js.str("");
                    }
                }
            }), null, true, true);
        }
    }

    /** Parses a NotificationOptions dictionary. / NotificationOptions 사전을 해석한다.
     * @param value options / 옵션
     * @return dir, lang, body, tag, icon, badge, image, serialized data string / ... */
    private String[] options(JsValue value) {
        JsObject o = value.isNullOrUndefined() ? null : value instanceof JsObject ? (JsObject) value : null;
        if (value != Js.UNDEFINED && !value.isNull() && o == null) {
            throw JsException.typeError("Notification options must be an object");
        }
        String dir = o == null ? "auto" : text(o.get("dir"), "auto");
        if (!"auto".equals(dir) && !"ltr".equals(dir) && !"rtl".equals(dir)) {
            throw JsException.typeError("Notification direction must be auto, ltr or rtl");
        }
        String lang = o == null ? "" : text(o.get("lang"), "");
        String body = o == null ? "" : text(o.get("body"), "");
        String tag = o == null ? "" : text(o.get("tag"), "");
        String iconValue = o == null ? "" : text(o.get("icon"), "");
        String icon = iconValue.length() == 0 ? "" : UrlUtil.resolve(page.getDocument().getBaseUri(), iconValue);
        String badge = o == null ? "" : text(o.get("badge"), "");
        String image = o == null ? "" : text(o.get("image"), "");
        return new String[] { dir, lang, body, tag, icon, badge, image };
    }

    /** Converts undefined to a default string. / undefined 를 기본 문자열로 바꾼다. */
    private static String text(JsValue value, String fallback) {
        return value == null || value.isUndefined() ? fallback : Natives.usv(value);
    }

    /** Returns the permission string. / 권한 문자열을 반환한다. */
    private String permission() {
        return page.getEnvironment().isNotificationPermissionGranted() ? "granted" : "denied";
    }

    /** Implements Notification.close(). / Notification.close() 를 구현한다. */
    JsValue close(JsValue self, JsValue[] args) {
        Target target = notificationTarget(self);
        if (target.request != null) {
            target.request.close();
        }
        return Js.UNDEFINED;
    }

    /** Unwraps the DOM host object for an instance member. / 인스턴스 멤버의 DOM 호스트 객체에서 알림 대상을 꺼낸다.
     * @param self JavaScript receiver / JavaScript 수신자
     * @return notification target / 알림 대상 */
    private static Target notificationTarget(JsValue self) {
        Target target = (Target) DomBridge.targetOf(self, Target.class);
        if (target == null) {
            throw JsException.typeError("Illegal invocation");
        }
        return target;
    }

    /** Closes host displays when the page is replaced or disposed. / 페이지를 교체하거나 폐기할 때 호스트 표시를 닫는다. */
    public void dispose() {
        List<NotificationRequest> copy;
        synchronized (open) {
            copy = new ArrayList<NotificationRequest>(open);
            open.clear();
        }
        // 열린 알림마다 Swing 표시만 닫는다. 폐기 표시가 켜졌으므로 사건은 페이지에 보내지 않는다.
        for (int i = 0; i < copy.size(); i++) {
            copy.get(i).close();
        }
    }

    /** Delivers a trusted event in the page task. / 페이지 작업에서 신뢰 이벤트를 보낸다. */
    private void deliver(final Target target, final String type) {
        if (page.isDisposed()) {
            return;
        }
        page.getRealm().enqueueExternalJob(new Runnable() {
            /** Dispatches the event once. / 이벤트를 한 번 보낸다. */
            public void run() {
                target.dispatchTrustedEvent(new Event(type, false, false));
            }
        });
    }

    /** Forgets a completed host request. / 끝난 호스트 요청을 잊는다.
     * @param request completed request / 끝난 요청 */
    private void forget(NotificationRequest request) {
        if (request != null) {
            synchronized (open) {
                open.remove(request);
            }
        }
    }
}
