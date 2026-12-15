package org.duckdns.hjow.swingwebpanel.js.worker;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.MessageEvent;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.ModuleRequest;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseCapability;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseInterop;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.js.dom.DomExceptionObjects;
import org.duckdns.hjow.swingwebpanel.js.host.ModuleFetchOptions;
import org.duckdns.hjow.swingwebpanel.js.host.ScriptSource;
import org.duckdns.hjow.swingwebpanel.js.host.ScriptText;
import org.duckdns.hjow.swingwebpanel.js.host.structured.ClonedValue;
import org.duckdns.hjow.swingwebpanel.js.host.web.WebApis;
import org.duckdns.hjow.swingwebpanel.net.CancelToken;
import org.duckdns.hjow.swingwebpanel.net.FailureKind;
import org.duckdns.hjow.swingwebpanel.net.ResourceRequest;
import org.duckdns.hjow.swingwebpanel.net.ResourceResponse;

/** Drives the script evaluation, install and activate phases on a Service Worker thread. / Service Worker 스레드에서 스크립트 평가와 설치·활성화 단계를 진행한다. */
final class ServiceWorkerRuntime {
    /** Maximum time allowed for one event's lifetime promises. / 이벤트 하나의 수명 연장 프라미스에 허용하는 최대 시간. */
    private static final long LIFETIME_MS = 30000;
    /** Callbacks transferring worker state to the registration. / 워커 상태를 등록 객체로 전달하는 콜백. */
    interface Listener {
        /** Indicates that an entry script was successfully loaded and checked. / 진입 스크립트의 가져오기와 검사 성공을 알린다. */
        boolean loaded(ScriptText entry);
        /** Checks the fetched static graph before any candidate module is evaluated. / 후보 모듈 평가 전에 가져온 정적 그래프를 확인한다. */
        boolean graphLoaded(Map<ModuleRequest, ScriptText> modules);
        /** Indicates that the script was evaluated, before install dispatch. / 설치 전달 전에 스크립트 평가 완료를 알린다. */
        void installing();
        /** Indicates that installation succeeded and requests permission to activate. / 설치 성공을 알리고 활성화 허가를 요청한다. */
        void installed(boolean skipWaiting);
        /** Indicates that the activating event finished. / 활성화 이벤트가 끝났음을 알린다. */
        void activated();
        /** Requests early activation of an already installed worker. / 이미 설치된 워커를 일찍 활성화하도록 요청한다. */
        void skipWaiting();
        /** Rechecks activation when a controlled client closes. / 제어 문서가 닫히면 활성화 가능 여부를 다시 확인한다. */
        void checkActivation();
        /** Reports a failed lifecycle operation. / 실패한 수명 주기 연산을 알린다. */
        void failed(String name, String reason);
        /** Indicates that the runtime was terminated. / 런타임이 종료됐음을 알린다. */
        void stopped();
    }

    /** Registration URL validation and scope state. / 등록 URL 검증 및 스코프 상태. */
    private final ServiceWorkerScopePolicy policy;
    /** Whether to bypass the HTTP cache for the entry update. / 진입 스크립트 업데이트가 HTTP 캐시를 우회하는지 여부. */
    private final boolean forceReload;
    /** Whether imported dependencies also bypass the HTTP cache. / 가져오는 의존성도 HTTP 캐시를 우회하는지 여부. */
    private final boolean forceImports;
    /** Results sink used by the owning registration/controller. / 소유 등록·컨트롤러가 사용하는 결과 수신자. */
    private final Listener listener;
    /** True after skipWaiting was requested by the script. / 스크립트가 skipWaiting을 요청한 뒤 true. */
    private boolean skipWaiting;
    /** Preloaded entry retained when restarting an already installed worker. / 이미 설치한 워커를 재시작할 때 사용하도록 보관한 진입 파일. */
    private final ScriptText restartEntry;
    /** Registry of this service worker and its live Window clients. / 이 서비스 워커와 활성 Window 클라이언트의 등록부. */
    private final ServiceWorkerRegistry registry;
    /** Registration that owns this service worker. / 이 서비스 워커를 소유하는 등록. */
    private final ServiceWorkerRegistry.Registration registration;
    /** Version represented by this runtime. / 이 런타임을 나타내는 버전. */
    private final ServiceWorkerRegistry.Version version;
    /** Static responses recorded while the candidate module graph loads. / 후보 모듈 그래프를 불러오는 동안 기록한 정적 응답. */
    private final Map<ModuleRequest, ScriptText> graph = new LinkedHashMap<ModuleRequest, ScriptText>();
    /** Lifetime of network requests owned by the running worker. / 실행 중인 워커가 소유한 네트워크 요청의 수명. */
    private final CancelToken networkLifetime = new CancelToken();
    /** Worker that owns the JavaScript realm and event loop. / 자바스크립트 렐름과 이벤트 루프를 소유한 워커. */
    private WorkerScope worker;
    /** Worker Fetch APIs for converting request and response objects. / 요청과 응답 객체를 변환하는 Worker Fetch API. */
    private WebApis web;
    /** Outstanding resource requests waiting for this worker to reply. / 이 워커의 응답을 기다리는 리소스 요청. */
    private final Set<Reply> replies = new LinkedHashSet<Reply>();
    /** Releases request threads after activation, restart or termination. / 활성화, 재시작 또는 종료 뒤 요청 스레드를 깨운다. */
    private final CountDownLatch activated = new CountDownLatch(1);
    /** Whether the worker loop has terminated. / 워커 루프가 종료됐는지 여부. */
    private boolean stopped;

    /** Binds a new worker runtime to its registration policy and lifecycle results. / 새 워커 런타임을 등록 정책과 수명 주기 결과에 연결한다. */
    ServiceWorkerRuntime(ServiceWorkerScopePolicy policy, boolean forceReload, Listener listener, ScriptText restartEntry,
            ServiceWorkerRegistry registry, ServiceWorkerRegistry.Registration registration, ServiceWorkerRegistry.Version version) {
        this.policy = policy;
        this.forceReload = forceReload;
        this.forceImports = "none".equals(registration.updateViaCache);
        this.listener = listener;
        this.restartEntry = restartEntry;
        this.registry = registry;
        this.registration = registration;
        this.version = version;
    }

    /** Returns the cancellation token shared by direct worker requests. / 워커가 직접 요청하는 작업들이 공유하는 취소 토큰을 반환한다. */
    CancelToken networkLifetime() {
        return networkLifetime;
    }

    /** Retrieves the entry script and validates its allowed scope before it can run. / 진입 스크립트를 가져와 실행 전에 허용 스코프를 확인한다. */
    ScriptText fetchEntry(ScriptSource source, ModuleFetchOptions options) throws IOException {
        if (restartEntry != null) {
            return restartEntry;
        }
        if (!(source instanceof ScriptSource.WithServiceWorkerEntry)) {
            throw new IOException("The environment cannot fetch a Service Worker entry");
        }
        ScriptText entry = ((ScriptSource.WithServiceWorkerEntry) source).fetchServiceWorkerEntry(policy.script, options, forceReload);
        policy.checkResponse(entry.getUrl(), entry.getServiceWorkerAllowed(), false);
        return listener.loaded(entry) ? entry : null;
    }

    /** Retrieves and records a dependency, or reuses the stored response when restarting. / 의존 파일을 가져와 기록하거나 재시작 시 보관한 응답을 재사용한다. */
    ScriptText fetchModule(ScriptSource source, ModuleRequest request, ModuleFetchOptions options, String referrer) throws IOException {
        if (restartEntry != null) {
            ScriptText previous = version.modules.get(request);
            if (previous == null) {
                throw new IOException("Missing installed Service Worker module " + request);
            }
            return previous;
        }
        if (!(source instanceof ScriptSource.WithServiceWorkerEntry)) {
            throw new IOException("The environment cannot fetch a Service Worker dependency");
        }
        ScriptText response = ((ScriptSource.WithServiceWorkerEntry) source).fetchServiceWorkerModule(request, options, referrer, forceImports);
        graph.put(request, response);
        return response;
    }

    /** Publishes the completed dependency set or stops an unchanged candidate before evaluation. / 완성한 의존성 집합을 게시하거나 변경 없는 후보를 평가 전에 종료한다. */
    boolean graphLoaded() {
        return restartEntry != null || listener.graphLoaded(graph);
    }

    /** Installs the service-specific interfaces on the Worker global. / Worker 전역에 Service Worker 전용 인터페이스를 설치한다. */
    void install(WorkerScope scope, WebApis web) {
        worker = scope;
        this.web = web;
        final DomBridge bridge = scope.getBridge();
        final JsRealm realm = scope.getRealm();
        final JsObject global = realm.getGlobalObject();
        bridge.addPriorityClassifier(new DomBridge.Classifier() {
            /** Recognizes extendable lifecycle events before the base Event classifier. / 기본 Event 분류기에 앞서 수명 연장 이벤트를 분류한다. */
            public String classify(Object value) {
                if (value instanceof FetchEvent) {
                    return "FetchEvent";
                }
                if (value instanceof ExtendableMessage) {
                    return "ExtendableMessageEvent";
                }
                return value instanceof Extendable ? "ExtendableEvent" : null;
            }
        });
        JsObject eventPrototype = bridge.defineInterface("ExtendableEvent", "Event", Extendable.class, new String[0]).getPrototype();
        eventPrototype.defineBuiltin("waitUntil", realm.newFunction("waitUntil", 1, new NativeFunction.Call() {
            /** Adds a promise to an active event's lifetime. / 활성 이벤트 수명에 프라미스를 추가한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                ScriptUtil.requireArgs(args, 1, "execute 'waitUntil' on 'ExtendableEvent'");
                Extendable event = (Extendable) DomBridge.targetOf(self, Extendable.class);
                if (event == null) {
                    throw JsException.typeError("Illegal invocation");
                }
                event.extend(args[0], bridge);
                return Js.UNDEFINED;
            }
        }));
        NativeFunction factory = new NativeFunction(realm, "ExtendableEvent", 1, null, new NativeFunction.Construct() {
            /** Creates an untrusted extendable event without a worker lifetime. / 워커 수명에 연결하지 않은 비신뢰 수명 연장 이벤트를 만든다. */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                ScriptUtil.requireArgs(args, 1, "construct 'ExtendableEvent'");
                Extendable event = new Extendable(org.duckdns.hjow.swingwebpanel.js.Ops.toString(args[0]), r, null);
                event.closed = true;
                return bridge.wrap(event);
            }
        });
        bridge.setConstructor("ExtendableEvent", factory);
        bridge.defineInterface("ExtendableMessageEvent", "ExtendableEvent", ExtendableMessage.class,
                new String[] {"a:data", "a:origin", "a:lastEventId", "a:source", "a:ports"});
        ServiceWorkerClients.install(scope, registry, registration, version);
        JsObject fetchPrototype = bridge.defineInterface("FetchEvent", "ExtendableEvent", FetchEvent.class, new String[0]).getPrototype();
        fetchPrototype.defineAccessor("request", realm.newFunction("get request", 0, new NativeFunction.Call() {
            /** Returns the captured Fetch request in the service worker realm. / Service Worker 렐름에서 기록한 Fetch 요청을 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return requireFetchEvent(self).request;
            }
        }), null, true, true);
        fetchPrototype.defineBuiltin("respondWith", realm.newFunction("respondWith", 1, new NativeFunction.Call() {
            /** Claims the intercepted request and observes its response promise. / 가로챈 요청의 응답을 맡고 응답 프라미스를 관찰한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                ScriptUtil.requireArgs(args, 1, "execute 'respondWith' on 'FetchEvent'");
                requireFetchEvent(self).respond(args[0], bridge);
                return Js.UNDEFINED;
            }
        }));
        bridge.getEventHandlers().defineBound(global, scope.getGlobal(), new String[] {"install", "activate", "fetch", "message", "messageerror"});
        global.defineBuiltin("skipWaiting", realm.newFunction("skipWaiting", 0, new NativeFunction.Call() {
            /** Requests early activation of the installing or waiting service worker. / 설치 중이거나 대기 중인 서비스 워커의 조기 활성화를 요청한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                skipWaiting = true;
                listener.skipWaiting();
                PromiseCapability promise = PromiseInterop.newCapability(r);
                promise.resolve(Js.UNDEFINED);
                return promise.getPromise();
            }
        }));
    }

    /** Checks the receiver of a FetchEvent member. / FetchEvent 멤버의 수신자를 확인한다. */
    private static FetchEvent requireFetchEvent(JsValue self) {
        FetchEvent event = (FetchEvent) DomBridge.targetOf(self, FetchEvent.class);
        if (event == null) {
            throw JsException.typeError("Illegal invocation");
        }
        return event;
    }

    /** Schedules an extendable message event in the worker's own realm. / 워커 자체 렐름에 수명 연장 메시지 이벤트를 예약한다. */
    void receive(final ServiceWorkerApi client, final ClonedValue payload) {
        final WorkerScope target = worker;
        if (target != null && policy.origin.isSameOrigin(client.clientOrigin())) {
            target.post(new Runnable() {
                /** Reconstitutes the message and sends it with a same-origin WindowClient source. / 메시지를 복원하고 같은 오리진 WindowClient 출처와 전달한다. */
                public void run() {
                    MessageEvent message = Messages.event(target, payload, client.clientOrigin().serialize(), new ServiceWorkerClients.Client(client));
                    ExtendableMessage event = new ExtendableMessage(target.getRealm(), message);
                    event.dispatchingEvent = true;
                    target.getGlobal().dispatchTrustedEvent(event);
                    event.dispatchingEvent = false;
                    finishDispatch(event);
                }
            });
        }
    }

    /** Dispatches a request on the worker thread and waits only on the calling network thread. / 워커 스레드에서 요청을 전달하고 호출 네트워크 스레드에서만 기다린다. */
    ResourceResponse intercept(final ResourceRequest request) throws InterruptedException {
        CancelToken cancel = request.getCancelToken();
        long limit = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(LIFETIME_MS);
        while (activated.getCount() != 0 && (cancel == null || !cancel.isCancelled())) { // 재시작 평가를 기다리되 취소 요청도 처리한다.
            if (System.nanoTime() >= limit) {
                return null;
            }
            activated.await(20, TimeUnit.MILLISECONDS);
        }
        if (cancel != null && cancel.isCancelled()) {
            return null;
        }
        final Reply reply = new Reply(request.getUrl());
        synchronized (replies) {
            if (stopped) {
                return null;
            }
            replies.add(reply);
        }
        if (cancel != null) {
            cancel.addHook(reply);
        }
        try {
            if (worker.schedule(new Runnable() {
                /** Dispatches the interceptable FetchEvent without invoking script on the network thread. / 네트워크 스레드에서 스크립트를 호출하지 않고 응답을 가로챌 FetchEvent를 전달한다. */
                public void run() {
                    if (reply.latch.getCount() == 0) {
                        return;
                    }
                    FetchEvent event = new FetchEvent(ServiceWorkerRuntime.this, request, web.serviceWorkerRequest(request), reply);
                    event.dispatchingEvent = true;
                    worker.getGlobal().dispatchTrustedEvent(event);
                    event.dispatchingEvent = false;
                    if (!event.responded) {
                        reply.finish(null);
                    }
                    event.finishIfReady();
                }
            }, 0) == null) {
                return null;
            }
            if (!reply.latch.await(LIFETIME_MS, TimeUnit.MILLISECONDS)) {
                reply.complete(null);
            }
            return reply.response;
        } finally {
            synchronized (replies) {
                replies.remove(reply);
            }
            if (cancel != null) {
                cancel.removeHook(reply);
            }
        }
    }

    /** Schedules installation after initial script evaluation and its microtasks. / 초기 스크립트와 마이크로태스크 평가가 끝나면 설치를 예약한다. */
    void evaluated(WorkerScope scope) {
        if (restartEntry != null) {
            listener.activated();
            activated.countDown();
            return;
        }
        listener.installing();
        scope.post(new Runnable() {
            /** Dispatches install in its own Service Worker task. / 독립 Service Worker 작업으로 install 이벤트를 보낸다. */
            public void run() {
                dispatch("install", new EventResult() {
                    /** Reports the result after all waitUntil promises settle. / waitUntil 프라미스 전체 실행 후 결과를 알린다. */
                    public void complete(boolean success) {
                        if (success) {
                            listener.installed(skipWaiting);
                        } else {
                            fail("TypeError", "Service Worker installation failed");
                        }
                    }
                });
            }
        });
    }

    /** Starts activation on the worker loop. / 워커 루프에서 활성화를 시작한다. */
    void activate() {
        final WorkerScope scope = worker;
        if (scope != null) {
            scope.post(new Runnable() {
                /** Dispatches activate and observes its lifetime promises. / activate를 보내고 수명 연장 프라미스를 확인한다. */
                public void run() {
                    dispatch("activate", new EventResult() {
                        /** Publishes the activated worker after the dispatched event completes. / 전달 이벤트 종료 후 활성 워커를 게시한다. */
                        public void complete(boolean success) {
                            listener.activated();
                            activated.countDown();
                        }
                    });
                }
            });
        }
    }

    /** Notifies the owning registration that its waiting conditions may have changed. / 대기 조건이 바뀌었을 수 있음을 소유 등록에 알린다. */
    void checkActivation() {
        listener.checkActivation();
    }

    /** Dispatches a lifecycle event and observes its completion from the same event loop. / 같은 이벤트 루프에서 수명 주기 이벤트를 보내고 완료를 확인한다. */
    private void dispatch(String name, EventResult result) {
        final Extendable event = new Extendable(name, worker.getRealm(), result);
        event.dispatchingEvent = true;
        worker.getGlobal().dispatchTrustedEvent(event);
        event.dispatchingEvent = false;
        finishDispatch(event);
    }

    /** Finishes dispatch while bounding the time of the promised lifetime extensions. / 약속한 수명 연장 시간의 상한을 적용하며 이벤트 전달을 완료한다. */
    private void finishDispatch(final Extendable event) {
        event.finishIfReady();
        if (!event.closed) {
            worker.schedule(new Runnable() {
                /** Bounds the lifetime of a registration waiting for never-settled promises. / 끝나지 않는 프라미스를 기다리는 등록의 수명을 제한한다. */
                public void run() {
                    event.finish(false);
                }
            }, LIFETIME_MS);
        }
    }

    /** Reports an initial script or lifecycle failure to the registration. / 초기 스크립트 또는 수명 주기 실패를 등록에 보고한다. */
    void fail(String name, String reason) {
        listener.failed(name, reason);
    }

    /** Notifies the owning registration after its worker loop stops. / 워커 루프가 정지하면 소유 등록에 알린다. */
    void stopped() {
        networkLifetime.cancel();
        version.stopped(this);
        ArrayList<Reply> closing;
        synchronized (replies) {
            stopped = true;
            closing = new ArrayList<Reply>(replies);
            replies.clear();
        }
        activated.countDown();
        for (Reply reply : closing) { // 종료된 워커의 응답을 기다리는 네트워크 스레드를 즉시 깨운다.
            reply.onCancel();
        }
        listener.stopped();
    }

    /** Completion of an extendable worker event. / 수명 연장 가능한 워커 이벤트의 완료. */
    private interface EventResult {
        /** Called once after event dispatch and lifetime promises. / 이벤트 전달과 수명 프라미스 이후 한 번 호출된다. */
        void complete(boolean success);
    }

    /** Service Worker event with a dynamically extended lifetime. / 동적으로 수명을 연장할 수 있는 Service Worker 이벤트. */
    public static class Extendable extends Event {
        /** Realm where the event's promises run. / 이벤트의 프라미스가 실행되는 렐름. */
        private final JsRealm realm;
        /** Completion receiver or null for a script-created event. / 완료 수신자. 스크립트에서 만든 이벤트이면 null. */
        private final EventResult result;
        /** Number of unresolved promises added to the event. / 이벤트에 추가된 미해결 프라미스 수. */
        private int pending;
        /** Whether the event is still dispatching its listener chain. / 이벤트가 아직 리스너에 전달되는 중인지 여부. */
        boolean dispatchingEvent;
        /** Whether completion has been delivered. / 완료가 전달됐는지 여부. */
        private boolean closed;
        /** Whether an extension rejected or a listener threw. / 수명 연장이 거부됐거나 리스너가 예외를 던졌는지 여부. */
        private boolean failed;

        /** Creates the event and its optional lifecycle receiver. / 이벤트와 선택 수명 주기 수신자를 만든다. */
        Extendable(String name, JsRealm realm, EventResult result) {
            super(name, false, false);
            this.realm = realm;
            this.result = result;
        }

        /** Tracks a lifetime promise until it settles in the event's realm. / 이벤트 렐름에서 확정될 때까지 수명 연장 프라미스를 추적한다. */
        void extend(JsValue promise, DomBridge bridge) {
            if (closed || !dispatchingEvent && pending == 0) {
                throw new JsException(DomExceptionObjects.create(bridge, "InvalidStateError", "The Service Worker event is no longer active"));
            }
            pending++;
            PromiseInterop.await(realm, promise, callback(true), callback(false));
        }

        /** Creates a promise reaction that updates the pending lifetime count. / 대기 수명 연장 수를 갱신하는 프라미스 반응을 만든다. */
        private JsValue callback(final boolean success) {
            return realm.newFunction("", 1, new NativeFunction.Call() {
                /** Records the promise completion and closes the event when there are no more pending promises. / 프라미스 완료를 기록하고 대기가 없으면 이벤트를 끝낸다. */
                public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                    pending--;
                    failed |= !success;
                    finishIfReady();
                    return Js.UNDEFINED;
                }
            });
        }

        /** Records an uncaught event handler error. / 이벤트 처리기의 잡히지 않은 오류를 기록한다. */
        public void listenerThrew() {
            failed = true;
        }

        /** Completes an event once its dispatch and all registered lifetime promises have ended. / 이벤트 전달과 등록된 수명 프라미스 전체가 끝나면 이벤트를 완료한다. */
        void finishIfReady() {
            if (!dispatchingEvent && pending == 0) {
                finish(!failed);
            }
        }

        /** Publishes completion at most once. / 완료를 한 번만 통지한다. */
        void finish(boolean success) {
            if (!closed) {
                closed = true;
                if (result != null) {
                    result.complete(success);
                }
            }
        }
    }

    /** A service worker message carrying structured data and optional transferred ports. / 구조화한 자료와 선택 전달 포트를 담은 서비스 워커 메시지. */
    public static final class ExtendableMessage extends Extendable {
        /** Realm-local structured message after deserialization. / 역직렬화한 렐름의 구조화 메시지. */
        private final MessageEvent message;

        /** Records the message and establishes its worker lifetime. / 메시지를 보관하고 워커 수명에 연결한다. */
        ExtendableMessage(JsRealm realm, MessageEvent message) {
            super(message.getType(), realm, null);
            this.message = message;
        }

        /** Returns the deserialized payload. / 역직렬화한 내용을 반환한다. */
        public Object getData() { return message.getData(); }
        /** Returns the sender's serialized origin. / 보낸 쪽의 직렬화한 오리진을 반환한다. */
        public String getOrigin() { return message.getOrigin(); }
        /** Returns the last event identifier. / 마지막 이벤트 식별자를 반환한다. */
        public String getLastEventId() { return message.getLastEventId(); }
        /** Returns the sending WindowClient. / 보낸 WindowClient를 반환한다. */
        public Object getSource() { return message.getSource(); }
        /** Returns transferred message ports in transfer-list order. / 전달 목록의 순서대로 메시지 포트를 반환한다. */
        public java.util.List<?> getPorts() { return message.getPorts(); }
    }

    /** Intercepted resource request and its response promise. / 가로챈 리소스 요청과 응답 프라미스. */
    private static final class FetchEvent extends Extendable {
        /** Worker bindings owning the event. / 이벤트를 소유한 워커 바인딩. */
        private final ServiceWorkerRuntime runtime;
        /** Native request carrying the client mode and redirect policy. / 클라이언트 모드와 리디렉션 정책을 담은 네이티브 요청. */
        private final ResourceRequest source;
        /** Request wrapper exposed to listeners. / 리스너에 공개하는 요청 래퍼. */
        final JsValue request;
        /** Cross-thread result of network processing. / 네트워크 처리의 스레드 간 결과. */
        private final Reply reply;
        /** Whether a listener supplied a response. / 리스너가 응답을 제공했는지 여부. */
        boolean responded;

        /** Associates the event with the pending request and its realm. / 이벤트를 대기 요청과 해당 렐름에 연결한다. */
        FetchEvent(ServiceWorkerRuntime runtime, ResourceRequest source, JsValue request, Reply reply) {
            super("fetch", runtime.worker.getRealm(), null);
            this.runtime = runtime;
            this.source = source;
            this.request = request;
            this.reply = reply;
        }

        /** Selects one promise as the sole response for this request. / 이 요청의 유일한 응답으로 프라미스 하나를 선택한다. */
        void respond(JsValue value, DomBridge bridge) {
            if (responded || !dispatchingEvent) {
                throw new JsException(DomExceptionObjects.create(bridge, "InvalidStateError", "respondWith requires an active fetch dispatch"));
            }
            responded = true;
            stopImmediatePropagation();
            JsRealm receiver = runtime.worker.getRealm();
            PromiseCapability converted = PromiseInterop.newCapability(receiver);
            converted.resolve(value);
            JsValue response = converted.getPromise();
            extend(response, bridge);
            PromiseInterop.await(receiver, response, receiver.newFunction("", 1, new NativeFunction.Call() {
                /** Validates the resolved response and transfers it to the network caller. / 완료한 응답을 검증하고 네트워크 호출자에 전달한다. */
                public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                    runtime.web.readServiceWorkerResponse(source, args[0], reply);
                    return Js.UNDEFINED;
                }
            }), receiver.newFunction("", 1, new NativeFunction.Call() {
                /** Reports a failed respondWith promise as a network failure. / 거부된 respondWith 프라미스를 네트워크 실패로 알린다. */
                public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                    reply.complete(null);
                    return Js.UNDEFINED;
                }
            }));
        }
    }

    /** Transfers one response or fallback signal to the resource-fetching thread. / 응답 또는 네트워크 대체 신호를 리소스 요청 스레드에 전달한다. */
    private static final class Reply implements WebApis.ServiceResponse, CancelToken.Hook {
        /** The intercepted resource URL. / 가로챈 리소스 URL. */
        final String address;
        /** Completion barrier observed by the resource thread. / 리소스 스레드가 관찰하는 완료 신호. */
        final CountDownLatch latch = new CountDownLatch(1);
        /** Response on completion, or null to use the ordinary fallback. / 완료된 응답이며 null이면 일반 네트워크 경로를 사용한다. */
        volatile ResourceResponse response;

        /** Determines the URL to report in responses and synthetic failures. / 응답 또는 합성 실패에 기록할 URL을 정한다. */
        Reply(String address) {
            this.address = address;
        }

        /** Completes the request once with a response or a failure. / 응답 또는 실패로 요청을 한 번 완료한다. */
        public void complete(ResourceResponse result) {
            finish(result == null ? ResourceResponse.failure(address, FailureKind.IO, "The Service Worker did not produce a usable Response") : result);
        }

        /** Aborts the intercepted request when the owning network call is canceled. / 소유 네트워크 호출이 취소됐을 때 가로챈 요청을 중단한다. */
        public void onCancel() {
            finish(ResourceResponse.failure(address, FailureKind.CANCELLED, "Service Worker request canceled"));
        }

        /** Publishes the outcome exactly once. / 결과를 한 번만 게시한다. */
        synchronized void finish(ResourceResponse result) {
            if (latch.getCount() != 0) {
                response = result;
                latch.countDown();
            } else if (result != null) {
                result.discardWorkerStream();
            }
        }
    }
}
