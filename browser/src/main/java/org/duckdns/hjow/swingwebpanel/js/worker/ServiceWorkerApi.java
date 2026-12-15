package org.duckdns.hjow.swingwebpanel.js.worker;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.EventListener;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
import org.duckdns.hjow.swingwebpanel.dom.MessageEvent;
import org.duckdns.hjow.swingwebpanel.js.ConsoleRecord;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.ModuleRequest;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseCapability;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseInterop;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.js.dom.DomExceptionObjects;
import org.duckdns.hjow.swingwebpanel.js.host.BrowsingContext;
import org.duckdns.hjow.swingwebpanel.js.host.HostEnvironment;
import org.duckdns.hjow.swingwebpanel.js.host.ModuleScriptSource.Credentials;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.js.host.Scheduler;
import org.duckdns.hjow.swingwebpanel.js.host.ScriptText;
import org.duckdns.hjow.swingwebpanel.js.host.structured.ClonedValue;
import org.duckdns.hjow.swingwebpanel.js.worker.ServiceWorkerRegistry.Registration;
import org.duckdns.hjow.swingwebpanel.js.worker.ServiceWorkerRegistry.Version;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.RequestDocument;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/** Window-side registration and lifecycle interface for the component's service workers. / 컴포넌트 Service Worker의 Window 등록 및 수명 주기 인터페이스. */
public final class ServiceWorkerApi {
    /** Page owning these wrappers and promises. / 래퍼와 프라미스의 소유 페이지. */
    private final PageScripts page;
    /** Host services used during registration and script execution. / 등록과 스크립트 실행 중 사용하는 호스트 서비스. */
    private final HostEnvironment environment;
    /** Registry shared with other pages of the component. / 컴포넌트의 다른 페이지와 공유하는 등록부. */
    private final ServiceWorkerRegistry registry;
    /** Requesting document's origin. / 요청 문서의 오리진. */
    private final Origin origin;
    /** Shared identity of this Window's resource requester. / 이 Window의 리소스 요청자와 공유하는 식별자. */
    private final RequestDocument document;
    /** Stable, nonpredictable identifier of the Window's service worker client. / Window의 서비스 워커 클라이언트에 사용하는 예측 불가능한 고정 식별자. */
    private final String clientId = java.util.UUID.randomUUID().toString();
    /** Page-side structured clone transfer context. / 페이지 쪽 구조화 복제 전달 문맥. */
    private final PageContext messaging;
    /** Owning script realm. / 소유 스크립트 렐름. */
    private final JsRealm realm;
    /** Wrapper and event operations. / 래퍼 및 이벤트 연산. */
    private final DomBridge bridge;
    /** Stable ServiceWorkerContainer target. / 동일하게 유지하는 ServiceWorkerContainer 대상. */
    private final ContainerTarget container = new ContainerTarget();
    /** Open registration wrappers in this realm. / 현재 렐름의 등록 래퍼. */
    private final Map<Registration, RegistrationTarget> registrations = new HashMap<Registration, RegistrationTarget>();
    /** Worker-version wrappers in this realm. / 현재 렐름의 워커 버전 래퍼. */
    private final Map<Version, WorkerTarget> versions = new HashMap<Version, WorkerTarget>();
    /** Worker loops initially started by this page. / 처음에 이 페이지가 시작한 워커 루프. */
    private final Map<Version, WorkerScope> owned = new LinkedHashMap<Version, WorkerScope>();
    /** Ready promise, resolved on the first active matching registration. / 활성 등록이 처음 일치하면 완료하는 ready 프라미스. */
    private final PromiseCapability ready;
    /** Version controlling this document if it had an active registration on creation. / 문서 생성 시 활성 등록이 있었다면 이 문서를 제어하는 버전. */
    private volatile Version controller;
    /** Whether this page can still receive service worker callbacks. / 이 페이지가 아직 Service Worker 콜백을 받을 수 있는지 여부. */
    private volatile boolean closed;
    /** Whether Window service worker messages can be dispatched. / Window 서비스 워커 메시지를 전달할 수 있는지 여부. */
    private boolean messageQueueStarted;
    /** Whether a task already owns the pending deliveries. / 작업에 이미 대기 메시지 전달을 예약했는지 여부. */
    private boolean messageFlushScheduled;
    /** Deliveries held during the initial document parsing stage. / 초기 문서 파싱 동안 보류하는 메시지. */
    private final java.util.ArrayList<Runnable> messages = new java.util.ArrayList<Runnable>();

    /** Creates bindings for a secure Window and its component registry. / 보안 Window와 컴포넌트 등록부의 바인딩을 만든다. */
    private ServiceWorkerApi(PageScripts page, ServiceWorkerRegistry registry, Origin origin) {
        this.page = page;
        this.environment = page.getEnvironment();
        this.messaging = new PageContext(page);
        this.registry = registry;
        this.origin = origin;
        this.document = environment.getServiceWorkerClient();
        realm = page.getRealm();
        bridge = page.getBridge();
        ready = PromiseInterop.newCapability(realm);
    }

    /** Installs navigator.serviceWorker when the component provides a secure HTTP(S) context. / 컴포넌트가 보안 HTTP(S) 문맥을 제공하면 navigator.serviceWorker를 설치한다. */
    public static ServiceWorkerApi install(PageScripts page, JsObject navigator) {
        HostEnvironment environment = page.getEnvironment();
        ServiceWorkerRegistry registry = environment.getServiceWorkers();
        String address = page.getDocument().getOriginUrl();
        Origin origin = Origin.of(address);
        String scheme = origin.getScheme();
        BrowsingContext current = environment.getBrowsingContext();
        if (registry == null || !("http".equals(scheme) || "https".equals(scheme))
                || !HostEnvironment.isSecureContext(address, current == null ? null : current.getParent())) {
            return null;
        }
        ServiceWorkerApi api = new ServiceWorkerApi(page, registry, origin);
        api.install(navigator);
        return api;
    }

    /** Connects interface prototypes and initial controller state. / 인터페이스 프로토타입과 초기 컨트롤러 상태를 연결한다. */
    private void install(JsObject navigator) {
        bridge.addClassifier(new DomBridge.Classifier() {
            /** Selects the wrapper for each Service Worker event target. / Service Worker 이벤트 대상마다 래퍼를 선택한다. */
            public String classify(Object value) {
                if (value instanceof ContainerTarget) {
                    return "ServiceWorkerContainer";
                }
                if (value instanceof RegistrationTarget) {
                    return "ServiceWorkerRegistration";
                }
                return value instanceof WorkerTarget ? "ServiceWorker" : null;
            }
        });
        JsObject containerPrototype = bridge.defineInterface("ServiceWorkerContainer", "EventTarget", ContainerTarget.class, new String[0]).getPrototype();
        JsObject registrationPrototype = bridge.defineInterface("ServiceWorkerRegistration", "EventTarget", RegistrationTarget.class, new String[0]).getPrototype();
        JsObject workerPrototype = bridge.defineInterface("ServiceWorker", "EventTarget", WorkerTarget.class, new String[0]).getPrototype();
        bridge.getEventHandlers().define(containerPrototype, ContainerTarget.class, new String[] {"controllerchange", "message", "messageerror"});
        bridge.getEventHandlers().define(registrationPrototype, RegistrationTarget.class, new String[] {"updatefound"});
        bridge.getEventHandlers().define(workerPrototype, WorkerTarget.class, new String[] {"error", "statechange"});
        bindContainer(containerPrototype);
        bindRegistration(registrationPrototype);
        bindWorker(workerPrototype);
        navigator.defineData("serviceWorker", bridge.wrap(container), false, true, true);
        page.getDocument().addEventListener("DOMContentLoaded", new EventListener() {
            /** Enables document messages at the parsing checkpoint. / 파싱 체크포인트에 문서 메시지 전달을 시작한다. */
            public void handleEvent(Event event) {
                startMessages();
            }
        }, false, true, false);
        controller = registry.attach(document, this);
        Registration initial = registry.match(page.getDocument().getOriginUrl(), true);
        if (initial != null && controller != null) {
            restart(initial, controller);
        }
        notifyReady();
    }

    /** Installs the container's commands and ready/controller attributes. / 컨테이너 명령과 ready/controller 속성을 설치한다. */
    private void bindContainer(JsObject prototype) {
        method(prototype, "register", 1, new Command() {
            /** Validates and starts a registration. / 등록을 검증하고 시작한다. */
            public JsValue run(JsValue self, JsValue[] args) {
                require(self, ContainerTarget.class);
                ScriptUtil.requireArgs(args, 1, "execute 'register' on 'ServiceWorkerContainer'");
                JsValue options = Js.arg(args, 1);
                JsValue scope = option(options, "scope");
                ServiceWorkerScopePolicy policy = ServiceWorkerScopePolicy.resolve(origin, page.getDocument().getBaseUri(),
                        Ops.toString(args[0]), scope.isUndefined() ? null : Ops.toString(scope));
                boolean module = "module".equals(enumOption(options, "type", "classic", "classic", "module"));
                String cache = enumOption(options, "updateViaCache", "imports", "imports", "all", "none");
                return begin(policy, module, cache, false);
            }
        });
        method(prototype, "getRegistration", 0, new Command() {
            /** Returns the registration matching the selected same-origin client URL. / 선택한 같은 오리진 클라이언트 URL에 일치하는 등록을 반환한다. */
            public JsValue run(JsValue self, JsValue[] args) {
                require(self, ContainerTarget.class);
                JsValue address = Js.arg(args, 0);
                String url = address.isUndefined() ? page.getDocument().getOriginUrl()
                        : UrlUtil.resolve(page.getDocument().getBaseUri(), Ops.toString(address));
                if (!origin.isSameOrigin(Origin.of(url))) {
                    throw error("SecurityError", "The client URL must match the document origin");
                }
                Registration match = registry.match(url, false);
                return resolved(match == null ? Js.UNDEFINED : registration(match));
            }
        });
        method(prototype, "getRegistrations", 0, new Command() {
            /** Lists registrations for this origin. / 이 오리진의 등록을 나열한다. */
            public JsValue run(JsValue self, JsValue[] args) {
                require(self, ContainerTarget.class);
                List<JsValue> result = new ArrayList<JsValue>();
                for (Registration item : registry.forOrigin(origin)) { // 등록별로 현재 렐름의 동일한 래퍼를 반환한다.
                    result.add(registration(item));
                }
                return resolved(realm.newArray(result));
            }
        });
        getter(prototype, "ready", new Command() {
            /** Returns the realm's ready promise. / 렐름의 ready 프라미스를 반환한다. */
            public JsValue run(JsValue self, JsValue[] args) {
                require(self, ContainerTarget.class);
                notifyReady();
                return ready.getPromise();
            }
        });
        getter(prototype, "controller", new Command() {
            /** Returns the worker that controls this document. / 문서를 제어하는 워커를 반환한다. */
            public JsValue run(JsValue self, JsValue[] args) {
                require(self, ContainerTarget.class);
                return worker(controller);
            }
        });
        prototype.defineBuiltin("startMessages", realm.newFunction("startMessages", 0, new NativeFunction.Call() {
            /** Starts queued client messages when a controller supplies them. / 컨트롤러가 전송할 때 대기한 클라이언트 메시지를 시작한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                require(self, ContainerTarget.class);
                startMessages();
                return Js.UNDEFINED;
            }
        }));
    }

    /** Installs scope, version slots, update and unregister. / 스코프, 버전 슬롯, update 및 unregister를 설치한다. */
    private void bindRegistration(JsObject prototype) {
        getter(prototype, "scope", new Command() {
            /** Returns the scope as an absolute URL. / 스코프를 절대 URL로 반환한다. */
            public JsValue run(JsValue self, JsValue[] args) {
                return Js.str(require(self, RegistrationTarget.class).record.policy.scope);
            }
        });
        getter(prototype, "updateViaCache", new Command() {
            /** Returns the stored update policy. / 저장한 업데이트 정책을 반환한다. */
            public JsValue run(JsValue self, JsValue[] args) {
                return Js.str(require(self, RegistrationTarget.class).record.updateViaCache);
            }
        });
        String[] slots = {"installing", "waiting", "active"};
        for (int i = 0; i < slots.length; i++) { // 각 단계의 현재 버전을 조회하는 읽기 전용 속성을 만든다.
            final String name = slots[i];
            getter(prototype, name, new Command() {
                /** Returns a version slot or null. / 버전 슬롯 또는 null을 반환한다. */
                public JsValue run(JsValue self, JsValue[] args) {
                    Registration record = require(self, RegistrationTarget.class).record;
                    return worker("installing".equals(name) ? record.installing : "waiting".equals(name) ? record.waiting : record.active);
                }
            });
        }
        method(prototype, "update", 0, new Command() {
            /** Updates the latest worker of this registration. / 이 등록의 최신 워커를 갱신한다. */
            public JsValue run(JsValue self, JsValue[] args) {
                Registration record = require(self, RegistrationTarget.class).record;
                Version version = record.newest();
                if (record.removed || version == null) {
                    throw error("InvalidStateError", "The Service Worker registration is empty");
                }
                return begin(version.policy, version.module, record.updateViaCache, true);
            }
        });
        method(prototype, "unregister", 0, new Command() {
            /** Removes this registration and its worker loops. / 이 등록 및 워커 루프를 제거한다. */
            public JsValue run(JsValue self, JsValue[] args) {
                Registration record = require(self, RegistrationTarget.class).record;
                return resolved(Js.bool(registry.unregister(record)));
            }
        });
    }

    /** Installs worker state, script URL and messaging. / 워커 상태, 스크립트 URL 및 메시징을 설치한다. */
    private void bindWorker(JsObject prototype) {
        getter(prototype, "scriptURL", new Command() {
            /** Returns the worker entry URL. / 워커 진입 주소를 반환한다. */
            public JsValue run(JsValue self, JsValue[] args) {
                return Js.str(require(self, WorkerTarget.class).version.policy.script);
            }
        });
        getter(prototype, "state", new Command() {
            /** Returns the current lifecycle phase. / 현재 수명 주기 단계를 반환한다. */
            public JsValue run(JsValue self, JsValue[] args) {
                return Js.str(require(self, WorkerTarget.class).version.state);
            }
        });
        prototype.defineBuiltin("postMessage", realm.newFunction("postMessage", 1, new NativeFunction.Call() {
            /** Clones a client message to the currently running worker. / 클라이언트 메시지를 실행 중인 워커에 복제한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Version version = require(self, WorkerTarget.class).version;
                ScriptUtil.requireArgs(args, 1, "execute 'postMessage' on 'ServiceWorker'");
                if ("redundant".equals(version.state) || version.scope == null) {
                    throw error("InvalidStateError", "The Service Worker is not running");
                }
                ServiceWorkerRuntime runtime = version.runtime;
                if (runtime != null) {
                    runtime.receive(ServiceWorkerApi.this, Messages.serialize(messaging, args[0], Js.arg(args, 1)));
                }
                return Js.UNDEFINED;
            }
        }));
    }

    /** Begins installing a version using the creator's fetch and scheduler services. / 생성자의 요청 및 스케줄러 서비스로 버전 설치를 시작한다. */
    private JsValue begin(ServiceWorkerScopePolicy policy, boolean module, String cache, boolean update) {
        if (closed) {
            throw error("InvalidStateError", "The document is no longer active");
        }
        Registration record = registry.register(policy, cache);
        final Version version = new Version(policy, module);
        synchronized (record) {
            if (record.installing != null || record.waiting != null) {
                Version pending = record.newest();
                if (!pending.policy.script.equals(policy.script) || pending.module != module) {
                    throw error("InvalidStateError", "A Service Worker update is already in progress for this scope");
                }
                return resolved(registration(record));
            }
            if (!update && record.active != null && record.active.policy.script.equals(policy.script)
                    && record.active.module == module && cache.equals(record.updateViaCache)) {
                return resolved(registration(record));
            }
            record.updateViaCache = cache;
            record.installing = version;
        }
        PromiseCapability promise = PromiseInterop.newCapability(realm);
        start(record, version, promise, update || !"all".equals(cache), null);
        return promise.getPromise();
    }

    /** Restarts a stopped active worker without reinstalling its cached script. / 동작을 멈춘 활성 워커를 캐시 진입 파일로 재설치 없이 시작한다. */
    private void restart(Registration record, Version version) {
        if (version != null && version.entry != null && "activated".equals(version.state)) {
            synchronized (version) {
                // 기존 워커는 네트워크 연결을 문서와 별도로 소유하므로 활성 문서가 달라져도 유지한다.
                if (version.scope == null) {
                    start(record, version, PromiseInterop.newCapability(realm), false, version.entry);
                }
            }
        }
    }

    /** Returns the Window client's stable service worker identifier. / Window 클라이언트의 서비스 워커 고정 식별자를 반환한다. */
    String clientId() {
        return clientId;
    }

    /** Returns the creating document's effective security origin. / 문서를 만든 유효 보안 오리진을 반환한다. */
    Origin clientOrigin() {
        return origin;
    }

    /** Returns the Window's current document URL. / Window의 현재 문서 URL을 반환한다. */
    String clientUrl() {
        return page.getDocument().getUrl();
    }

    /** Returns whether the Window lives inside another browsing context. / Window가 다른 브라우징 문맥 안에 있는지 반환한다. */
    boolean isNested() {
        return document != null && document.frame != 0;
    }

    /** Queues a transferred message for this active window. / 이 활성 창에 전달하는 메시지를 대기시킨다. */
    void receive(final Version sender, final ClonedValue payload) {
        if (!origin.isSameOrigin(sender.policy.origin)) {
            return;
        }
        post(new Runnable() {
            /** Queues or dispatches the ordered realm-local message event. / 순서에 맞는 렐름의 메시지 이벤트를 예약하거나 전달한다. */
            public void run() {
                Runnable delivery = new Runnable() {
                    /** Dispatches with the worker source and transferred optional ports. / 워커 출처와 선택 전달 포트를 사용해 메시지를 전달한다. */
                    public void run() {
                        MessageEvent event = Messages.event(messaging, payload, sender.policy.origin.serialize(), worker(sender));
                        container.dispatchTrustedEvent(event);
                    }
                };
                if (messages.size() < 256) {
                    messages.add(delivery);
                    scheduleMessages();
                }
            }
        });
    }

    /** Starts the client message queue and schedules all held messages in order. / 클라이언트 메시지 큐를 시작하고 보류한 메시지를 순서대로 예약한다. */
    private void startMessages() {
        messageQueueStarted = true;
        scheduleMessages();
    }

    /** Schedules one message dispatch task and keeps later messages behind buffered ones. / 메시지 전달 작업 하나를 예약하고 이후 메시지는 기존 버퍼 뒤에 둔다. */
    private void scheduleMessages() {
        if (!messageQueueStarted || messageFlushScheduled || messages.isEmpty()) {
            return;
        }
        messageFlushScheduled = true;
        post(new Runnable() {
            /** Delivers one queued message before scheduling the next task. / 대기 메시지 하나를 전달한 뒤 다음 작업을 예약한다. */
            public void run() {
                messageFlushScheduled = false;
                messages.remove(0).run();
                scheduleMessages();
            }
        });
    }

    /** Switches the Window's current worker and reports controllerchange. / Window의 현재 워커를 바꾸고 controllerchange를 보고한다. */
    void changeController(Version version) {
        controller = version;
        post(new Runnable() {
            /** Dispatches a trusted controller change on the client task loop. / 클라이언트 작업 루프에서 신뢰 컨트롤러 변경을 전달한다. */
            public void run() {
                container.dispatchTrustedEvent(new Event("controllerchange"));
            }
        });
    }

    /** Schedules ready resolution when an applicable registration finishes activation. / 적용되는 등록이 활성화를 마치면 ready 완료를 예약한다. */
    void registrationActivated(Registration registration) {
        if (registration.policy.covers(page.getDocument().getOriginUrl())) {
            post(new Runnable() {
                /** Rechecks the active registration for this document. / 이 문서의 활성 등록을 다시 확인한다. */
                public void run() {
                    notifyReady();
                }
            });
        }
    }

    /** Creates an isolated worker loop for installing or resuming a registration. / 등록 설치 또는 재개를 위한 격리 워커 루프를 만든다. */
    private void start(Registration record, Version version, PromiseCapability promise, boolean reload, ScriptText entry) {
        Startup startup = new Startup(record, version, promise);
        ServiceWorkerRuntime runtime = new ServiceWorkerRuntime(version.policy, reload, startup, entry, registry, record, version);
        WorkerScope worker = new WorkerScope(environment, startup, WorkerRegistry.of(environment).hubFor(origin), version.policy.script,
                "", false, version.module, Credentials.SAME_ORIGIN, origin, page.getDocument().getContentSecurityPolicy());
        worker.useServiceWorker(runtime);
        synchronized (owned) {
            if (closed) {
                startup.stopped();
                throw error("AbortError", "The document was closed");
            }
            owned.put(version, worker);
            version.scope = worker;
            version.runtime = runtime;
        }
        worker.start();
    }

    /** Returns a local wrapper for a registration record. / 등록 기록의 현재 렐름 래퍼를 반환한다. */
    private JsObject registration(Registration record) {
        RegistrationTarget target = registrations.get(record);
        if (target == null) {
            target = new RegistrationTarget(record);
            registrations.put(record, target);
        }
        return bridge.wrap(target);
    }

    /** Returns a local wrapper around a worker version, or null if the slot is empty. / 워커 버전의 현재 렐름 래퍼를 반환하며 빈 슬롯이면 null이다. */
    private JsValue worker(Version version) {
        if (version == null) {
            return Js.NULL;
        }
        WorkerTarget target = versions.get(version);
        if (target == null) {
            target = new WorkerTarget(version);
            versions.put(version, target);
        }
        return bridge.wrap(target);
    }

    /** Resolves ready once an active registration matches the document. / 문서에 맞는 활성 등록이 생기면 ready를 완료한다. */
    private void notifyReady() {
        Registration match = registry.match(page.getDocument().getOriginUrl(), true);
        if (match != null && "activated".equals(match.active.state)) {
            ready.resolve(registration(match));
        }
    }

    /** Posts a callback from a worker thread to the page's task loop. / 워커 스레드에서 페이지 작업 루프로 콜백을 예약한다. */
    private void post(final Runnable task) {
        Scheduler scheduler = environment.getScheduler();
        if (!closed && scheduler != null) {
            scheduler.post(new Runnable() {
                /** Executes the callback under the page's script limits. / 페이지 스크립트 한도 안에서 콜백을 실행한다. */
                public void run() {
                    if (!closed) {
                        page.runTask(task);
                    }
                }
            }, 0);
        }
    }

    /** Releases this page's worker threads while retaining completed registration records. / 완료된 등록 기록을 유지하면서 페이지의 워커 스레드를 해제한다. */
    public void close() {
        Map<Version, WorkerScope> stopping;
        synchronized (owned) {
            closed = true;
            stopping = new LinkedHashMap<Version, WorkerScope>(owned);
            owned.clear();
        }
        registry.detach(document, this);
        for (Map.Entry<Version, WorkerScope> version : stopping.entrySet()) { // 이 페이지가 시작했고 교체되지 않은 실행기만 멈춘다.
            if ("parsed".equals(version.getKey().state) || "installing".equals(version.getKey().state)) {
                version.getKey().stop(version.getValue());
            }
        }
    }

    /** Locates a host target of the required Web IDL interface. / 필요한 Web IDL 인터페이스의 호스트 대상을 찾는다. */
    private static <T> T require(JsValue self, Class<T> type) {
        Object target = DomBridge.targetOf(self, type);
        if (target == null) {
            throw JsException.typeError("Illegal invocation");
        }
        return type.cast(target);
    }

    /** Reads one optional Web IDL dictionary attribute. / 선택 Web IDL 딕셔너리 속성 하나를 읽는다. */
    private static JsValue option(JsValue options, String name) {
        if (options.isNullOrUndefined()) {
            return Js.UNDEFINED;
        }
        if (!(options instanceof JsObject)) {
            throw JsException.typeError("Service Worker options must be an object");
        }
        return ((JsObject) options).get(name);
    }

    /** Converts and checks a case-sensitive Service Worker option. / 대소문자를 구분하는 Service Worker 옵션을 변환하고 검사한다. */
    private static String enumOption(JsValue options, String name, String defaultValue, String... accepted) {
        JsValue input = option(options, name);
        String value = input.isUndefined() ? defaultValue : Ops.toString(input);
        for (String item : accepted) { // 선언된 열거 값만 허용한다.
            if (item.equals(value)) {
                return value;
            }
        }
        throw JsException.typeError("Invalid Service Worker option " + name);
    }

    /** One script operation with Web IDL argument conversions. / Web IDL 인수 변환을 사용하는 스크립트 연산 하나. */
    private interface Command {
        /** Runs the bound implementation. / 바인딩된 구현을 실행한다. */
        JsValue run(JsValue self, JsValue[] args);
    }

    /** Defines a promise-returning operation and rejects Web IDL conversion failures. / 프라미스 반환 연산을 정의하고 Web IDL 변환 실패를 거부한다. */
    private void method(JsObject prototype, String name, int length, final Command command) {
        prototype.defineBuiltin(name, realm.newFunction(name, length, new NativeFunction.Call() {
            /** Invokes the operation and translates registration failures into rejections. / 연산을 호출하고 등록 실패를 프라미스 거부로 변환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                try {
                    return command.run(self, args);
                } catch (ServiceWorkerScopePolicy.Rejection failure) {
                    return rejected(error(failure.name, failure.getMessage()));
                } catch (JsException failure) {
                    return rejected(failure);
                } catch (IllegalArgumentException malformed) {
                    return rejected(JsException.typeError("Invalid Service Worker URL"));
                }
            }
        }));
    }

    /** Defines a read-only Web IDL attribute. / 읽기 전용 Web IDL 속성을 정의한다. */
    private void getter(JsObject prototype, String name, final Command command) {
        prototype.defineAccessor(name, realm.newFunction("get " + name, 0, new NativeFunction.Call() {
            /** Reads the selected attribute with its interface brand check. / 인터페이스 브랜드를 확인한 뒤 선택 속성을 읽는다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return command.run(self, args);
            }
        }), null, true, true);
    }

    /** Resolves a promise in the owning realm. / 소유 렐름에서 프라미스를 완료한다. */
    private JsValue resolved(JsValue value) {
        PromiseCapability promise = PromiseInterop.newCapability(realm);
        promise.resolve(value);
        return promise.getPromise();
    }

    /** Rejects a promise in the owning realm. / 소유 렐름에서 프라미스를 거부한다. */
    private JsValue rejected(JsException failure) {
        PromiseCapability promise = PromiseInterop.newCapability(realm);
        promise.reject(failure.getValue(realm));
        return promise.getPromise();
    }

    /** Creates a checked Web API error. / 검사한 웹 API 오류를 만든다. */
    private JsException error(String name, String text) {
        return "TypeError".equals(name) ? JsException.typeError(text) : new JsException(DomExceptionObjects.create(bridge, name, text));
    }

    /** Container target for controller and message events. / 컨트롤러 및 메시지 이벤트의 컨테이너 대상. */
    private static final class ContainerTarget extends EventTarget {
        /** Creates the Window's container target. / Window 컨테이너 대상을 만든다. */
        ContainerTarget() {
        }
    }

    /** Registration target local to the window realm. / Window 렐름에 속하는 등록 대상. */
    private static final class RegistrationTarget extends EventTarget {
        /** Registration shared with its worker. / 워커와 공유하는 등록. */
        final Registration record;

        /** Wraps the component-level registration record. / 컴포넌트 등록 기록을 감싼다. */
        RegistrationTarget(Registration record) {
            this.record = record;
        }
    }

    /** ServiceWorker event target in the Window realm. / Window 렐름의 ServiceWorker 이벤트 대상. */
    private static final class WorkerTarget extends EventTarget {
        /** Worker version represented by this target. / 이 대상이 표현하는 워커 버전. */
        final Version version;

        /** Keeps the same version object across state transitions. / 상태 변경 뒤에도 같은 버전 객체를 보관한다. */
        WorkerTarget(Version version) {
            this.version = version;
        }
    }

    /** Bridges a single registration startup's results from the worker thread to the page. / 개별 등록의 시작 결과를 워커 스레드에서 페이지로 연결한다. */
    private final class Startup implements WorkerParent, ServiceWorkerRuntime.Listener {
        /** Registration being updated. / 갱신 중인 등록. */
        private final Registration record;
        /** Candidate version for this startup. / 이 시작의 후보 버전. */
        private final Version version;
        /** Promise returned to the author who submitted the update. / 업데이트를 제출한 작성자에게 반환한 프라미스. */
        private final PromiseCapability promise;

        /** Stores the registration and promise before the new thread starts. / 새 스레드 시작 전에 등록과 프라미스를 보관한다. */
        Startup(Registration record, Version version, PromiseCapability promise) {
            this.record = record;
            this.version = version;
            this.promise = promise;
        }

        /** Skips byte-identical classic entries and retains changed entry text for later reuse. / 바이트가 같은 일반 진입 원문은 건너뛰고 변경한 원문을 재사용하도록 보관한다. */
        public boolean loaded(ScriptText entry) {
            version.entry = entry;
            if (version.module) {
                synchronized (record) {
                    return record.installing == version && !record.removed;
                }
            }
            return changed();
        }

        /** Stores each verified module response before comparing with the active graph. / 검증한 모듈 응답을 각각 보관한 뒤 활성 그래프와 대조한다. */
        public boolean graphLoaded(Map<ModuleRequest, ScriptText> modules) {
            version.modules = java.util.Collections.unmodifiableMap(new LinkedHashMap<ModuleRequest, ScriptText>(modules));
            return changed();
        }

        /** Checks source equality before evaluating a version and resolves an unchanged update. / 버전 평가 전에 원문 일치 여부를 확인하고 갱신 변화가 없으면 완료한다. */
        private boolean changed() {
            synchronized (record) {
                Version active = record.active;
                if (record.installing != version || record.removed) {
                    return false;
                }
                if (active == null || active.entry == null || active.module != version.module || !active.policy.script.equals(version.policy.script)
                        || !active.entry.sameSource(version.entry) || !sameModules(active.modules, version.modules)) {
                    return true;
                }
                record.installing = null;
                version.state = "redundant";
            }
            post(new Runnable() {
                /** Resolves the update with the unchanged existing registration. / 기존 등록으로 변경 사항 없는 업데이트를 완료한다. */
                public void run() {
                    promise.resolve(registration(record));
                }
            });
            return false;
        }

        /** Compares URL, type and byte identity of every static dependency. / 모든 정적 의존 모듈의 URL, 타입 및 바이트 동일성을 비교한다. */
        private boolean sameModules(Map<ModuleRequest, ScriptText> left, Map<ModuleRequest, ScriptText> right) {
            if (left.size() != right.size()) {
                return false;
            }
            for (Map.Entry<ModuleRequest, ScriptText> dependency : left.entrySet()) { // 각 요청 키에 대응하는 최종 리소스 원문이 같은지 확인한다.
                if (!dependency.getValue().sameSource(right.get(dependency.getKey()))) {
                    return false;
                }
            }
            return true;
        }

        /** Resolves register and reports updatefound before the terminal state events. / 종료 상태 이벤트에 앞서 register를 완료하고 updatefound를 알린다. */
        public void installing() {
            version.state = "installing";
            post(new Runnable() {
                /** Delivers the registration and update notification on the page. / 등록과 업데이트 알림을 페이지에 전달한다. */
                public void run() {
                    promise.resolve(registration(record));
                    registrations.get(record).dispatchTrustedEvent(new Event("updatefound"));
                }
            });
        }

        /** Waits behind an existing controller, or proceeds to activation. / 기존 컨트롤러 뒤에서 기다리거나 활성화를 진행한다. */
        public void installed(boolean skipWaiting) {
            synchronized (record) {
                if (record.removed || record.installing != version) {
                    return;
                }
                record.installing = null;
                record.waiting = version;
            }
            state("installed");
            activate(skipWaiting);
        }

        /** Activates a waiting version after skipWaiting. / skipWaiting 이후 대기 버전을 활성화한다. */
        public void skipWaiting() {
            activate(true);
        }

        /** Rechecks an installed version after a controlled Window has closed. / 제어 Window가 닫힌 뒤 설치 버전의 활성화 가능 여부를 다시 확인한다. */
        public void checkActivation() {
            activate(false);
        }

        /** Switches the active registration slot and queues its activate event. / 활성 등록 슬롯을 교체하고 activate 이벤트를 예약한다. */
        private void activate(boolean force) {
            ServiceWorkerRuntime runtime = version.runtime;
            if (runtime == null || !registry.activate(record, version, force)) {
                return;
            }
            state("activating");
            runtime.activate();
        }

        /** Publishes the final active state and notifies the ready promise. / 마지막 활성 상태를 게시하고 ready 프라미스에 알린다. */
        public void activated() {
            state("activated");
            registry.active(record);
        }

        /** Reports a script-load or install failure and retains a prior active worker. / 스크립트 로드 또는 설치 실패를 알리고 이전 활성 워커를 보존한다. */
        public void failed(final String name, final String reason) {
            synchronized (record) {
                if (record.installing == version) {
                    record.installing = null;
                } else if (record.waiting == version) {
                    record.waiting = null;
                }
                if (record.active == null && record.installing == null && record.waiting == null) {
                    registry.unregister(record);
                }
            }
            state("redundant");
            version.stop();
            post(new Runnable() {
                /** Rejects the author-visible registration promise if it was still pending. / 아직 대기 중이었다면 작성자에게 보이는 등록 프라미스를 거부한다. */
                public void run() {
                    promise.reject(error(name, reason).getValue(realm));
                }
            });
        }

        /** Cleans the candidate registration if its page closed during installation. / 설치 도중 페이지가 닫히면 후보 등록을 정리한다. */
        public void stopped() {
            synchronized (owned) {
                owned.remove(version);
            }
            if ("parsed".equals(version.state) || "installing".equals(version.state)) {
                failed("AbortError", "The installing Service Worker stopped");
            }
        }

        /** Sets the state and posts its event to the page that requested registration. / 상태를 설정하고 등록 요청 페이지에 이벤트를 예약한다. */
        private void state(String name) {
            version.state = name;
            post(new Runnable() {
                /** Sends statechange if a script obtained the version target. / 스크립트가 버전 대상을 얻었다면 statechange를 보낸다. */
                public void run() {
                    WorkerTarget target = versions.get(version);
                    if (target != null) {
                        target.dispatchTrustedEvent(new Event("statechange"));
                    }
                }
            });
        }

        /** Reports an unavailable entry through the registration promise. / 입수할 수 없는 진입 파일을 등록 프라미스로 알린다. */
        public void loadFailed(String reason) {
            failed("TypeError", reason);
        }

        /** Receives internal messages from the underlying Worker bridge. / 기반 Worker 연결에서 내부 메시지를 받는다. */
        public void messageFromWorker(ClonedValue data) {
        }

        /** Reports an uncaught worker error on its version handle. / 잡히지 않은 워커 오류를 버전 핸들에서 알린다. */
        public void errorFromWorker(String message, String filename, int line, int column) {
            post(new Runnable() {
                /** Delivers the worker error event in the page realm. / 페이지 렐름에 워커 오류 이벤트를 보낸다. */
                public void run() {
                    WorkerTarget target = versions.get(version);
                    if (target != null) {
                        target.dispatchTrustedEvent(new Event("error"));
                    }
                }
            });
        }

        /** Forwards worker console entries to the page's developer console. / 워커 콘솔 항목을 페이지의 개발자 콘솔로 전달한다. */
        public void console(ConsoleRecord console) {
            ConsoleRecord.deliver(realm.getConsole(), console);
        }
    }
}
