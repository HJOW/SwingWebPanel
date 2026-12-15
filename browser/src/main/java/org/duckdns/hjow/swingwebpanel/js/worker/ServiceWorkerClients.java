package org.duckdns.hjow.swingwebpanel.js.worker;

import java.util.ArrayList;
import java.util.List;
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
import org.duckdns.hjow.swingwebpanel.js.dom.DomExceptionObjects;
import org.duckdns.hjow.swingwebpanel.net.Origin;

/** Exposes same-origin live Window clients to a Service Worker. / 같은 오리진의 활성 Window 클라이언트를 서비스 워커에 노출한다. */
final class ServiceWorkerClients {
    /** Prevents instances outside the static installation. / 정적 설치 외의 인스턴스 생성을 막는다. */
    private ServiceWorkerClients() {
    }

    /** Installs Client, WindowClient and the worker's Clients object. / Client, WindowClient 및 워커의 Clients 객체를 설치한다. */
    static void install(final WorkerScope scope, final ServiceWorkerRegistry registry, final ServiceWorkerRegistry.Registration registration,
            final ServiceWorkerRegistry.Version version) {
        final DomBridge bridge = scope.getBridge();
        final JsRealm realm = scope.getRealm();
        final Origin origin = version.policy.origin;
        final ClientCollection collection = new ClientCollection();
        bridge.addPriorityClassifier(new DomBridge.Classifier() {
            /** Resolves the clients and collection host interfaces. / 클라이언트와 컬렉션의 호스트 인터페이스를 고른다. */
            public String classify(Object value) {
                return value instanceof Client ? "WindowClient" : value instanceof ClientCollection ? "Clients" : null;
            }
        });
        JsObject client = bridge.defineInterface("Client", null, Client.class, new String[] {"a:id", "a:url", "a:type", "a:frameType"}).getPrototype();
        bridge.defineInterface("WindowClient", "Client", Client.class, new String[0]);
        JsObject clients = bridge.defineInterface("Clients", null, ClientCollection.class, new String[0]).getPrototype();
        client.defineData("postMessage", realm.newFunction("postMessage", 1, new NativeFunction.Call() {
            /** Sends a structured clone message to the represented Window. / 이 객체가 나타내는 Window에 구조화 복제 메시지를 보낸다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Client target = (Client) DomBridge.targetOf(self, Client.class);
                if (target == null) {
                    throw JsException.typeError("Illegal invocation");
                }
                ScriptUtil.requireArgs(args, 1, "execute 'postMessage' on 'Client'");
                target.window.receive(version, Messages.serialize(scope, args[0], Js.arg(args, 1)));
                return Js.UNDEFINED;
            }
        }), true, true, true);
        clients.defineData("get", realm.newFunction("get", 1, new NativeFunction.Call() {
            /** Finds a same-origin client by its opaque identifier. / 같은 오리진의 클라이언트를 불투명 식별자로 찾는다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                require(self, collection);
                ScriptUtil.requireArgs(args, 1, "execute 'get' on 'Clients'");
                String id = Ops.toString(args[0]);
                PromiseCapability result = PromiseInterop.newCapability(r);
                for (ServiceWorkerApi target : registry.scopeClients(origin, version, true)) { // 같은 오리진의 활성 클라이언트만 식별자로 검색한다.
                    if (target.clientId().equals(id)) {
                        result.resolve(bridge.wrap(new Client(target)));
                        return result.getPromise();
                    }
                }
                result.resolve(Js.UNDEFINED);
                return result.getPromise();
            }
        }), true, true, true);
        clients.defineData("matchAll", realm.newFunction("matchAll", 0, new NativeFunction.Call() {
            /** Enumerates Window clients according to the type and control filters. / 타입과 제어 필터에 맞는 Window 클라이언트를 나열한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                require(self, collection);
                JsValue input = Js.arg(args, 0);
                PromiseCapability result = PromiseInterop.newCapability(r);
                if (!input.isNullOrUndefined() && !(input instanceof JsObject)) {
                    result.reject(JsException.typeError("ClientQueryOptions must be a dictionary").getValue(r));
                    return result.getPromise();
                }
                JsObject options = input instanceof JsObject ? (JsObject) input : r.newObject();
                boolean include = Ops.toBoolean(options.get("includeUncontrolled"));
                JsValue value = options.get("type");
                String type = value.isUndefined() ? "window" : Ops.toString(value);
                List<JsValue> found = new ArrayList<JsValue>();
                if ("window".equals(type) || "all".equals(type)) {
                    for (ServiceWorkerApi target : registry.scopeClients(origin, version, include)) { // 현재 필터를 통과하는 창마다 스냅샷 래퍼를 만든다.
                        found.add(bridge.wrap(new Client(target)));
                    }
                } else if (!"worker".equals(type) && !"sharedworker".equals(type)) {
                    result.reject(JsException.typeError("Invalid Service Worker client type: " + type).getValue(r));
                    return result.getPromise();
                }
                result.resolve(r.newArray(found));
                return result.getPromise();
            }
        }), true, true, true);
        clients.defineData("claim", realm.newFunction("claim", 0, new NativeFunction.Call() {
            /** Claims the applicable windows when the worker is active. / 워커가 활성일 때 해당 창의 제어를 인수한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                require(self, collection);
                PromiseCapability result = PromiseInterop.newCapability(r);
                if (registry.claim(registration, version)) {
                    result.resolve(Js.UNDEFINED);
                } else {
                    result.reject(DomExceptionObjects.create(bridge, "InvalidStateError", "The Service Worker is not active"));
                }
                return result.getPromise();
            }
        }), true, true, true);
        realm.getGlobalObject().defineData("clients", bridge.wrap(collection), false, true, true);
    }

    /** Checks the branded Clients receiver. / Clients 내부 타입이 있는 수신자인지 확인한다. */
    private static void require(JsValue value, ClientCollection collection) {
        if (DomBridge.targetOf(value, ClientCollection.class) != collection) {
            throw JsException.typeError("Illegal invocation");
        }
    }

    /** The unique Clients target of one Service Worker realm. / 서비스 워커 렐름 하나의 고유 Clients 대상. */
    private static final class ClientCollection {
        /** Creates the empty target used to brand Clients calls. / Clients 호출의 내부 타입을 확인할 빈 대상을 만든다. */
        ClientCollection() {
        }
    }

    /** Holds the stable identity and immutable metadata of one Window client. / 한 Window 클라이언트의 고정 식별자와 불변 메타데이터를 보관한다. */
    public static final class Client {
        /** Window reachable by the worker on the same origin. / 워커가 같은 오리진에서 닿을 수 있는 Window. */
        final ServiceWorkerApi window;
        /** Snapshot of the document address. / 문서 주소의 스냅샷. */
        private final String url;

        /** Takes the client's address snapshot in the worker realm. / 워커 렐름에서 클라이언트 주소의 스냅샷을 만든다. */
        Client(ServiceWorkerApi window) {
            this.window = window;
            this.url = window.clientUrl();
        }

        /** Returns the client's opaque ID. / 클라이언트의 불투명 ID를 반환한다. */
        public String getId() { return window.clientId(); }
        /** Returns the document address snapshot. / 문서 주소의 스냅샷을 반환한다. */
        public String getUrl() { return url; }
        /** Returns the exposed client category. / 공개한 클라이언트 종류를 반환한다. */
        public String getType() { return "window"; }
        /** Returns the client's type of frame embedding. / 클라이언트의 프레임 삽입 종류를 반환한다. */
        public String getFrameType() { return window.isNested() ? "nested" : "top-level"; }
    }
}
