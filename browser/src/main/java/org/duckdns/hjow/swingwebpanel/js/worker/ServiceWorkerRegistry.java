package org.duckdns.hjow.swingwebpanel.js.worker;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import org.duckdns.hjow.swingwebpanel.js.ModuleRequest;
import org.duckdns.hjow.swingwebpanel.js.host.ScriptText;
import org.duckdns.hjow.swingwebpanel.net.FailureKind;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.RequestDocument;
import org.duckdns.hjow.swingwebpanel.net.RequestPurpose;
import org.duckdns.hjow.swingwebpanel.net.ResourceFetcher;
import org.duckdns.hjow.swingwebpanel.net.ResourceRequest;
import org.duckdns.hjow.swingwebpanel.net.ResourceResponse;

/** Component-owned Service Worker registration records, independent of any Window realm. / Window 렐름에서 독립적인 컴포넌트 소유 Service Worker 등록 기록. */
public final class ServiceWorkerRegistry implements ResourceFetcher.Interceptor {
    /** Largest number of registrations in one component. / 컴포넌트 하나에 허용하는 최대 등록 수. */
    private static final int MAX_REGISTRATIONS = 128;
    /** Registrations keyed by their normalized scope URLs. / 정규화한 스코프 URL을 키로 쓰는 등록. */
    private final Map<String, Registration> registrations = new LinkedHashMap<String, Registration>();
    /** Controller chosen at the creation of a live resource requester. / 활성 리소스 요청자를 만들 때 선택한 컨트롤러. */
    private final Map<RequestDocument, Version> controllers = new WeakHashMap<RequestDocument, Version>();
    /** Live secure Window bindings, removed on document close. / 문서가 닫힐 때 제거하는 보안 Window 바인딩. */
    private final Map<RequestDocument, ServiceWorkerApi> clients = new LinkedHashMap<RequestDocument, ServiceWorkerApi>();
    /** Whether the component allows script execution. / 컴포넌트가 스크립트 실행을 허용하는지 여부. */
    private volatile boolean scripting = true;

    /** Creates an empty registry for a component. / 컴포넌트의 빈 등록부를 만든다. */
    public ServiceWorkerRegistry() {
    }

    /** Applies the host script setting while retaining installed registration metadata. / 설치한 등록 메타데이터를 보존하며 호스트 스크립트 설정을 적용한다. */
    public void setScripting(boolean enabled) {
        scripting = enabled;
        if (!enabled) {
            List<Version> stopping = new ArrayList<Version>();
            synchronized (this) {
                for (Registration registration : registrations.values()) { // 실행될 수 있는 세 수명 슬롯의 버전을 모은다.
                    if (registration.active != null) {
                        stopping.add(registration.active);
                    }
                    if (registration.installing != null) {
                        stopping.add(registration.installing);
                    }
                    if (registration.waiting != null) {
                        stopping.add(registration.waiting);
                    }
                }
            }
            for (Version version : stopping) { // 등록부 잠금 밖에서 각 스레드를 정지한다.
                version.stop();
            }
        }
    }

    /** Captures the controlling version for a newly created secure document. / 새 보안 문서의 제어 버전을 기록한다. */
    public synchronized void control(RequestDocument client, String address) {
        Registration registration = match(address, true);
        Version current = registration == null ? null : registration.active;
        if (client != null && current != null && "activated".equals(current.state)) {
            controllers.put(client, current);
        }
    }

    /** Attaches script bindings to the controller chosen by the network client. / 네트워크 클라이언트에서 선택한 컨트롤러에 스크립트 바인딩을 연결한다. */
    synchronized Version attach(RequestDocument document, ServiceWorkerApi binding) {
        if (document == null) {
            return null;
        }
        clients.put(document, binding);
        return controllers.get(document);
    }

    /** Removes a closed client and wakes waiting versions after the last client leaves. / 종료한 클라이언트를 제거하고 마지막 클라이언트가 나가면 대기 워커를 깨운다. */
    void detach(RequestDocument document, ServiceWorkerApi binding) {
        List<ServiceWorkerRuntime> waiting = new ArrayList<ServiceWorkerRuntime>();
        List<Registration> cleared = new ArrayList<Registration>();
        synchronized (this) {
            if (clients.get(document) != binding) {
                return;
            }
            clients.remove(document);
            Version former = controllers.remove(document);
            Iterator<Registration> entries = registrations.values().iterator();
            while (former != null && entries.hasNext()) { // 마지막 제어 문서가 떠나면 해제 등록을 지우거나 갱신을 깨운다.
                Registration registration = entries.next();
                if (registration.active == former && !hasLiveController(former)) {
                    if (registration.uninstalling) {
                        entries.remove();
                        cleared.add(registration);
                    } else if (registration.waiting != null && registration.waiting.runtime != null) {
                        waiting.add(registration.waiting.runtime);
                    }
                }
            }
        }
        for (Registration registration : cleared) { // 종료 콜백은 잠금 밖에서 실행한다.
            registration.redundant();
        }
        for (ServiceWorkerRuntime runtime : waiting) { // 등록부 잠금 밖에서 활성화 조건을 다시 확인한다.
            runtime.checkActivation();
        }
    }

    /** Checks whether this version still controls an attached live Window, under the registry lock. / 등록부 잠금 상태에서 버전이 활성 Window를 제어하는지 확인한다. */
    private boolean hasLiveController(Version version) {
        for (RequestDocument document : clients.keySet()) { // 연결한 각 창의 현재 컨트롤러를 확인한다.
            if (controllers.get(document) == version) {
                return true;
            }
        }
        return false;
    }

    /** Lists same-origin windows, optionally including those without this controller. / 같은 오리진 창을 나열하며 필요하면 이 워커가 제어하지 않는 창을 포함한다. */
    synchronized List<ServiceWorkerApi> scopeClients(Origin origin, Version version, boolean includeUncontrolled) {
        List<ServiceWorkerApi> result = new ArrayList<ServiceWorkerApi>();
        for (Map.Entry<RequestDocument, ServiceWorkerApi> entry : clients.entrySet()) { // 오리진 및 제어 버전 조건에 맞는 창만 노출한다.
            if (origin.isSameOrigin(entry.getValue().clientOrigin())
                    && (includeUncontrolled || controllers.get(entry.getKey()) == version)) {
                result.add(entry.getValue());
            }
        }
        return result;
    }

    /** Assigns an active worker to eligible live windows in its matching scope. / 활성 워커를 해당 스코프에 속하는 적격 창에 지정한다. */
    boolean claim(Registration registration, Version version) {
        List<ServiceWorkerApi> changed = new ArrayList<ServiceWorkerApi>();
        synchronized (registration) {
            synchronized (this) {
                if (registrations.get(registration.policy.scope) != registration || registration.removed
                        || registration.uninstalling || registration.active != version) {
                    return false;
                }
                for (Map.Entry<RequestDocument, ServiceWorkerApi> entry : clients.entrySet()) { // 이 등록이 선택되는 창의 컨트롤러를 업데이트한다.
                    ServiceWorkerApi client = entry.getValue();
                    if (registration.policy.origin.isSameOrigin(client.clientOrigin())
                            && match(client.clientUrl(), false) == registration && controllers.get(entry.getKey()) != version) {
                        controllers.put(entry.getKey(), version);
                        changed.add(client);
                    }
                }
            }
        }
        for (ServiceWorkerApi client : changed) { // 등록부 밖에서 각 창의 알림을 예약한다.
            client.changeController(version);
        }
        return true;
    }

    /** Attempts waiting-to-active transition and keeps controlled documents attached during forced updates. / 대기 워커 활성화를 시도하며 강제 갱신에서 제어 문서를 계속 연결한다. */
    boolean activate(Registration registration, Version version, boolean force) {
        List<ServiceWorkerApi> changed = new ArrayList<ServiceWorkerApi>();
        Version previous;
        synchronized (registration) {
            synchronized (this) {
                previous = registration.active;
                if (registrations.get(registration.policy.scope) != registration || registration.removed || registration.uninstalling
                        || registration.waiting != version || !"installed".equals(version.state)
                        || (!force && previous != null && hasLiveController(previous))) {
                    return false;
                }
                registration.waiting = null;
                registration.active = version;
                version.state = "activating";
                for (Map.Entry<RequestDocument, Version> entry : controllers.entrySet()) { // 이전 워커의 제어 문서는 강제 갱신 버전으로 이어진다.
                    if (entry.getValue() == previous) {
                        entry.setValue(version);
                        ServiceWorkerApi client = clients.get(entry.getKey());
                        if (client != null) {
                            changed.add(client);
                        }
                    }
                }
            }
        }
        if (previous != null) {
            previous.terminate();
        }
        for (ServiceWorkerApi client : changed) { // 렐름 이벤트는 등록 및 워커 잠금 밖으로 전달한다.
            client.changeController(version);
        }
        return true;
    }

    /** Notifies live matching Window bindings that a worker completed activation. / 활성화를 마친 워커를 일치하는 활성 Window 바인딩에 알린다. */
    void active(Registration registration) {
        List<ServiceWorkerApi> windows;
        synchronized (this) {
            windows = new ArrayList<ServiceWorkerApi>(clients.values());
        }
        for (ServiceWorkerApi client : windows) { // 각 창이 자기 문서에서 준비 상태를 독립적으로 확인한다.
            client.registrationActivated(registration);
        }
    }

    /** Dispatches an eligible same-origin request to its current controller. / 해당하는 같은 오리진 요청을 현재 컨트롤러에 전달한다. */
    public ResourceResponse intercept(ResourceRequest request) {
        RequestPurpose purpose = request.getPurpose();
        if (!scripting || purpose == RequestPurpose.SERVICE_WORKER_SCRIPT || purpose == RequestPurpose.DOWNLOAD
                || purpose == RequestPurpose.CSP_REPORT || purpose == RequestPurpose.CSP_REPORT_CORS) {
            return null;
        }
        if (javax.swing.SwingUtilities.isEventDispatchThread() || request.getCancelToken() != null && request.getCancelToken().isCancelled()) {
            return null;
        }
        Version version;
        synchronized (this) {
            if (purpose == RequestPurpose.DOCUMENT || purpose == RequestPurpose.FRAME) {
                Registration registration = match(request.getUrl(), true);
                version = registration == null ? null : registration.active;
            } else {
                version = controllers.get(request.getRequestDocument());
            }
        }
        if (version == null || !"activated".equals(version.state)) {
            return null;
        }
        // 스크립트 Fetch는 원래 모드를 보존해 교차 오리진 가로채기를 처리한다. 나머지 리소스는 같은 오리진으로 제한한다.
        if (request.getFetchMode() == null && !version.policy.origin.isSameOrigin(Origin.of(request.getUrl()))) {
            return null;
        }
        ServiceWorkerRuntime runtime = version.runtime;
        if (runtime == null) {
            return null;
        }
        try {
            return runtime.intercept(request);
        } catch (InterruptedException canceled) {
            Thread.currentThread().interrupt();
            return ResourceResponse.failure(request.getUrl(), FailureKind.IO, "Service Worker request was interrupted");
        }
    }

    /** Returns the existing scope registration or allocates a new entry. / 기존 스코프 등록을 반환하거나 새 항목을 할당한다. */
    synchronized Registration register(ServiceWorkerScopePolicy policy, String updateViaCache) {
        Registration registration = registrations.get(policy.scope);
        if (registration == null) {
            if (registrations.size() >= MAX_REGISTRATIONS) {
                throw new ServiceWorkerScopePolicy.Rejection("QuotaExceededError", "Too many Service Worker registrations");
            }
            registration = new Registration(policy, updateViaCache);
            registrations.put(policy.scope, registration);
        }
        registration.uninstalling = false;
        return registration;
    }

    /** Lists registrations visible to an origin. / 오리진에 보이는 등록을 나열한다. */
    synchronized List<Registration> forOrigin(Origin origin) {
        List<Registration> result = new ArrayList<Registration>();
        for (Registration registration : registrations.values()) { // 같은 오리진의 등록만 조회한다.
            if (!registration.uninstalling && origin.isSameOrigin(registration.policy.origin)) {
                result.add(registration);
            }
        }
        return result;
    }

    /** Selects the longest applicable scope, optionally requiring an active version. / 가장 긴 일치 스코프를 선택하며 필요하면 활성 버전이 있는지 검사한다. */
    synchronized Registration match(String client, boolean activeOnly) {
        Registration longest = null;
        for (Registration registration : registrations.values()) { // URL 접두어가 일치하는 등록에서 가장 구체적인 스코프를 선택한다.
            if (!registration.uninstalling && (!activeOnly || registration.active != null) && registration.policy.covers(client)
                    && (longest == null || registration.policy.scope.length() > longest.policy.scope.length())) {
                longest = registration;
            }
        }
        return longest;
    }

    /** Hides a registration from new clients and retains its worker until existing documents leave. / 새 클라이언트에서 등록을 숨기고 기존 문서가 떠날 때까지 워커를 유지한다. */
    boolean unregister(Registration registration) {
        synchronized (this) {
            if (registrations.get(registration.policy.scope) != registration || registration.uninstalling) {
                return false;
            }
            if (registration.active != null && hasLiveController(registration.active)) {
                registration.uninstalling = true;
                return true;
            }
            registrations.remove(registration.policy.scope);
        }
        registration.redundant();
        return true;
    }

    /** Removes all registrations and worker loops in the component. / 컴포넌트의 모든 등록과 워커 루프를 제거한다. */
    public void clear() {
        List<Registration> old;
        synchronized (this) {
            old = new ArrayList<Registration>(registrations.values());
            registrations.clear();
            controllers.clear();
            clients.clear();
        }
        for (Registration registration : old) { // 등록부 잠금 바깥에서 워커를 정리한다.
            registration.redundant();
        }
    }

    /** Scope record with at most one installed, installing and waiting worker. / 설치 중, 대기 중, 활성 워커를 최대 하나씩 보관하는 스코프 기록. */
    static final class Registration {
        /** Origin and scope, with the initial script URL used as the default. / 오리진과 스코프 및 기본값으로 쓰는 초기 스크립트 URL. */
        final ServiceWorkerScopePolicy policy;
        /** Chosen HTTP caching rule for updates. / 업데이트의 HTTP 캐시 규칙. */
        volatile String updateViaCache;
        /** New worker being fetched and installed. / 가져오는 중이거나 설치 중인 새 워커. */
        volatile Version installing;
        /** Installed worker that has not yet begun activation. / 아직 활성화를 시작하지 않은 설치 워커. */
        volatile Version waiting;
        /** Activating or activated worker. / 활성화 중이거나 활성화된 워커. */
        volatile Version active;
        /** Whether the registration was removed. / 등록이 제거됐는지 여부. */
        volatile boolean removed;
        /** Hidden from new clients but still needed by some controlled documents. / 새 클라이언트에는 숨겼으나 기존 제어 문서가 아직 사용하는 상태. */
        volatile boolean uninstalling;

        /** Creates a registration before any worker exists. / 워커가 생기기 전에 등록을 만든다. */
        Registration(ServiceWorkerScopePolicy policy, String updateViaCache) {
            this.policy = policy;
            this.updateViaCache = updateViaCache;
        }

        /** Returns the latest worker, preferring an update in progress. / 진행 중인 업데이트를 우선하여 최신 워커를 반환한다. */
        synchronized Version newest() {
            return installing != null ? installing : waiting != null ? waiting : active;
        }

        /** Transitions this registration and all of its versions to removed state. / 등록과 그 모든 버전을 제거 상태로 바꾼다. */
        void redundant() {
            Version[] old;
            synchronized (this) {
                removed = true;
                old = new Version[] {installing, waiting, active};
                installing = null;
                waiting = null;
                active = null;
            }
            for (Version version : old) { // 등록이 보관했던 작업을 중단한다.
                if (version != null) {
                    version.terminate();
                }
            }
        }
    }

    /** Version record shared between the creator and the worker event loop. / 생성자와 워커 이벤트 루프가 공유하는 버전 기록. */
    static final class Version {
        /** Script URL and scope policy used to fetch this version. / 이 버전 요청에 사용한 스크립트 URL과 스코프 정책. */
        final ServiceWorkerScopePolicy policy;
        /** True for a module worker. / 모듈 워커이면 true. */
        final boolean module;
        /** Current lifecycle state exposed through the ServiceWorker handle. / ServiceWorker 핸들에 노출하는 현재 수명 주기 상태. */
        volatile String state = "parsed";
        /** Validated script text retained for restarts. / 재시작을 위해 보관한 검증된 스크립트 원문. */
        volatile ScriptText entry;
        /** Validated static dependencies used to compare updates and restart a stopped version. / 갱신 대조와 중단 워커 재시작에 쓰는 검증된 정적 의존성. */
        volatile Map<ModuleRequest, ScriptText> modules = Collections.emptyMap();
        /** Running worker loop, if this version currently has one. / 이 버전이 현재 보유하고 있는 실행 워커 루프. */
        volatile WorkerScope scope;
        /** Lifecycle operations for the current loop. / 현재 루프의 수명 주기 연산. */
        volatile ServiceWorkerRuntime runtime;

        /** Records the author options for a candidate version. / 후보 버전의 작성자 옵션을 기록한다. */
        Version(ServiceWorkerScopePolicy policy, boolean module) {
            this.policy = policy;
            this.module = module;
        }

        /** Marks a version redundant and terminates its worker loop. / 버전을 폐기 상태로 표시하고 워커 루프를 종료한다. */
        void terminate() {
            state = "redundant";
            stop();
        }

        /** Stops the currently associated worker loop without discarding stored registration metadata. / 저장 등록 메타데이터는 유지하고 현재 연결된 워커 루프를 종료한다. */
        void stop() {
            stop(null);
        }

        /** Forgets only the worker loop that just ended. / 방금 종료한 워커 루프만 잊는다. */
        synchronized void stopped(ServiceWorkerRuntime ended) {
            if (runtime == ended) {
                scope = null;
                runtime = null;
            }
        }

        /** Stops a worker only if the expected loop still owns this version. / 지정한 실행기가 여전히 버전을 소유할 때만 워커를 종료한다. */
        void stop(WorkerScope expected) {
            WorkerScope worker;
            synchronized (this) {
                if (expected != null && scope != expected) {
                    return;
                }
                worker = scope;
                scope = null;
                runtime = null;
            }
            if (worker != null) {
                worker.terminate();
            }
        }
    }
}
