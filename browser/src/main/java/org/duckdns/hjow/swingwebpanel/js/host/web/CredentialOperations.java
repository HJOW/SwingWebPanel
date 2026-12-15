package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.duckdns.hjow.swingwebpanel.CredentialRequest;
import org.duckdns.hjow.swingwebpanel.credential.CredentialRecord;
import org.duckdns.hjow.swingwebpanel.credential.CredentialStore;
import org.duckdns.hjow.swingwebpanel.credential.CredentialStore.SilentAccess;
import org.duckdns.hjow.swingwebpanel.js.IteratorRecord;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.js.host.BrowsingContext;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.js.host.WebRequestSource;
import org.duckdns.hjow.swingwebpanel.net.Origin;

/** Performs origin-bound credential lookup and consent without blocking the document or EDT. /
 * 문서·EDT를 차단하지 않고 오리진이 지정된 자격 증명을 조회한 뒤 사용자 동의를 받는다. */
final class CredentialOperations {
    /** Largest group of concurrent pending account operations from one document. / 한 문서가 동시에 대기시킬 수 있는 최대 계정 작업 수. */
    private static final int MAX_PENDING = 16;
    /** Document requesting the operation. / 작업을 요청한 문서. */
    private final PageScripts page;
    /** Owner's asynchronous services. / 소유 문서의 비동기 서비스. */
    private final WebApis api;
    /** Document origin. / 문서 오리진. */
    private final Origin origin;
    /** Serialized storage partition. / 직렬화된 저장소 구획. */
    private final String scope;
    /** Installs branded script wrappers for the owner. / 소유 문서의 브랜드 스크립트 래퍼를 설치한다. */
    private final CredentialApi credentials;
    /** Outstanding reads, writes and consent prompts. / 진행 중인 읽기·쓰기·동의 요청 수. */
    private final AtomicInteger pending = new AtomicInteger();

    /** Captures the active document and its origin binding. / 활성 문서와 오리진 바인딩을 보관한다. */
    CredentialOperations(PageScripts page, WebApis api, Origin origin, CredentialApi credentials) {
        this.page = page;
        this.api = api;
        this.origin = origin;
        this.credentials = credentials;
        scope = origin.serialize();
    }

    /** Requests a matching credential using the requested level of user mediation. / 요청한 사용자 중재 수준으로 일치하는 자격 증명을 요청한다. */
    JsValue get(JsValue argument, WebApis caller) {
        requireActive(caller);
        JsObject values = credentials.dictionary(argument, true);
        Query options = new Query(values);
        JsValue source = values.get("signal");
        AbortSignal signal = (AbortSignal) DomBridge.targetOf(source, AbortSignal.class);
        if (signal == null && source != Js.UNDEFINED) {
            throw JsException.typeError("Credential request signal must be an AbortSignal");
        }
        if (signal != null && signal.isAborted()) {
            return Promises.rejected(caller.realm(), signal.getReason());
        }
        if (!options.password && !options.federated) {
            return Promises.resolved(caller.realm(), Js.NULL);
        }
        requireOrigin(caller);
        CredentialStore store = page.getEnvironment().getCredentialStore();
        if (store == null) {
            return Promises.resolved(caller.realm(), Js.NULL);
        }
        Job job = new Job(caller, store, signal);
        job.read(options);
        return job.result.promise;
    }

    /** Requests user approval before giving a record to the host store. / 레코드를 호스트 저장소에 넘기기 전에 사용자 승인을 요청한다. */
    JsValue store(CredentialApi.Value credential, WebApis caller) {
        requireActive(caller);
        requireOrigin(caller);
        if (!origin.equals(credential.origin)) {
            throw caller.domError("NotAllowedError", "The credential belongs to another origin");
        }
        CredentialStore store = page.getEnvironment().getCredentialStore();
        if (store == null) {
            return Promises.resolved(caller.realm(), Js.UNDEFINED);
        }
        Job job = new Job(caller, store, null);
        job.prompt(Collections.singletonList(credential.record), true);
        return job.result.promise;
    }

    /** Prevents automatic credential use before consulting the persistent host preference. /
     * 호스트의 영속 설정을 확인하기 전에 자동 자격 증명 접근을 차단한다. */
    JsValue prevent(WebApis caller) {
        requireActive(caller);
        requireOrigin(caller);
        page.getEnvironment().preventSilentCredentials(scope);
        CredentialStore store = page.getEnvironment().getCredentialStore();
        if (!(store instanceof SilentAccess)) {
            return Promises.resolved(caller.realm(), Js.UNDEFINED);
        }
        Job job = new Job(caller, store, null);
        job.prevent();
        return job.result.promise;
    }

    /** Checks that the originating document still owns its browsing context. / 발급 문서가 여전히 브라우징 문맥을 소유하는지 확인한다. */
    private boolean active() {
        BrowsingContext context = page.getEnvironment().getBrowsingContext();
        return api.active() && (context == null || context.getMessageScripts() == page);
    }

    /** Rejects inactive documents before any consent or store call. / 동의나 저장소 호출 전에 비활성 문서를 거절한다. */
    private void requireActive(WebApis caller) {
        if (!active()) {
            throw caller.domError("InvalidStateError", "The document is not fully active");
        }
    }

    /** Applies the same-origin-with-ancestors credential-store rule. / 자격 증명 저장소의 조상 동일 오리진 규칙을 적용한다. */
    private void requireOrigin(WebApis caller) {
        if (origin.isOpaque()) {
            throw caller.domError("NotAllowedError", "Credential storage requires a document origin");
        }
        BrowsingContext context = page.getEnvironment().getBrowsingContext();
        for (BrowsingContext ancestor = context == null ? null : context.getParent(); ancestor != null; ancestor = ancestor.getParent()) {
            // 허용된 HTTPS 문서라도 다른 오리진의 조상에 삽입되면 계정 조회나 저장을 막는다.
            if (!origin.equals(Origin.of(ancestor.getOriginUrl()))) {
                throw caller.domError("NotAllowedError", "Credential storage requires same-origin ancestors");
            }
        }
    }

    /** Filter and mediation requested by one navigator.credentials.get call. / 한 navigator.credentials.get 호출의 필터와 중재 방식. */
    private final class Query {
        /** Whether password credentials are requested. / 암호 자격 증명을 요청했는지 여부. */
        final boolean password;
        /** Whether federated credential metadata is requested. / 연합 자격 증명 정보를 요청했는지 여부. */
        final boolean federated;
        /** Requested mediation enum. / 요청한 중재 열거값. */
        final String mediation;
        /** Requested identity provider origins, if specified. / 지정 요청한 인증 공급자 오리진. */
        final Set<String> providers;
        /** Requested identity provider protocols, if specified. / 지정 요청한 연합 공급자 프로토콜. */
        final Set<String> protocols;

        /** Converts the request dictionary on the script thread. / 스크립트 스레드에서 요청 사전을 변환한다. */
        Query(JsObject values) {
            password = Ops.toBoolean(values.get("password"));
            JsValue federation = values.get("federated");
            federated = !federation.isUndefined();
            JsObject query = credentials.dictionary(federation, true);
            providers = strings(query.get("providers"), true);
            protocols = strings(query.get("protocols"), false);
            JsValue selected = values.get("mediation");
            mediation = selected == Js.UNDEFINED ? "optional" : Ops.toString(selected);
            if (!"optional".equals(mediation) && !"silent".equals(mediation) && !"required".equals(mediation)
                    && !"conditional".equals(mediation)) {
                throw JsException.typeError("Invalid credential mediation mode");
            }
        }

        /** Checks the credential type and relevant federation provider or protocol. / 자격 증명 유형과 연합 공급자 또는 프로토콜이 일치하는지 확인한다. */
        boolean matches(CredentialRecord record) {
            if (record.getPassword() != null) {
                return password;
            }
            return federated && (providers.contains(record.getProvider()) || protocols.contains(record.getProtocol()));
        }
    }

    /** Converts the optional provider or protocol request sequence. / 선택 공급자 또는 프로토콜 요청 열을 변환한다. */
    private Set<String> strings(JsValue values, boolean origins) {
        Set<String> result = new HashSet<String>();
        if (values != Js.UNDEFINED) {
            IteratorRecord iterator = IteratorRecord.from(api.realm(), values);
            try {
                JsValue value;
                while ((value = iterator.stepValue()) != null) { // 공급자만 오리진으로 정규화해 비교한다.
                    String text = Natives.usv(value);
                    result.add(origins ? CredentialApi.provider(text) : text);
                }
            } catch (JsException invalid) {
                iterator.closeOnError();
                throw invalid;
            }
        }
        return result;
    }

    /** A cancelable account operation, with work on a bounded set of per-document workers. /
     * 문서마다 개수를 제한한 작업자에서 실행하며 취소할 수 있는 계정 작업. */
    private final class Job implements WebRequestSource.Call {
        /** The request's result realm. / 요청 결과의 렐름. */
        private final WebApis caller;
        /** Store selected by the initiating document. / 시작 문서가 선택한 저장소. */
        private final CredentialStore store;
        /** Optional script abort signal. / 선택 스크립트 중단 신호. */
        private final AbortSignal signal;
        /** Promise in the request's result realm. / 요청 결과 렐름의 프라미스. */
        final Promises.Deferred result;
        /** Current work thread or null. / 현재 작업 스레드 또는 null. */
        private Thread worker;
        /** Pending user consent or null. / 대기 중 사용자 동의 또는 null. */
        private CredentialRequest consent;
        /** Whether completion, cancellation or abort already won. / 완료·취소·중단이 먼저 적용되었는지 여부. */
        private volatile boolean done;
        /** Abort algorithm removed when the operation terminates. / 작업 종료 때 제거하는 중단 알고리즘. */
        private final Runnable onAbort = new Runnable() {
            /** Rejects with the signal reason and dismisses any host UI. / 신호의 사유로 거절하고 호스트 동의 화면을 닫는다. */
            public void run() {
                finish(signal.getReason(), true);
            }
        };

        /** Registers a credential operation with the document that owns the store and UI. /
         * 저장소와 동의 화면을 소유한 문서에 자격 증명 작업을 등록한다. */
        Job(WebApis caller, CredentialStore store, AbortSignal signal) {
            this.caller = caller;
            this.store = store;
            this.signal = signal;
            result = Promises.create(caller.realm());
            if (pending.incrementAndGet() > MAX_PENDING) {
                pending.decrementAndGet();
                throw caller.domError("OperationError", "Too many pending credential operations");
            }
            api.track(this);
            if (signal != null) {
                synchronized (this) {
                    if (!done) {
                        signal.addAlgorithm(onAbort);
                    }
                }
                if (signal.isAborted()) {
                    onAbort.run();
                }
            }
        }

        /** Loads and filters the store snapshot and checks whether consent is necessary. / 저장된 스냅샷을 읽고 일치 계정을 고른 뒤 동의 필요 여부를 검사한다. */
        void read(final Query options) {
            work(new Io() {
                /** Finds matching accounts off the page thread. / 문서 스레드 밖에서 일치하는 계정을 찾는다. */
                public void run() throws IOException {
                    List<CredentialRecord> found = store.load(scope);
                    final List<CredentialRecord> matches = new ArrayList<CredentialRecord>();
                    if (found != null) {
                        for (CredentialRecord item : found) { // 자격 증명 유형과 공급자 조건에 맞는 계정만 문서에 전달한다.
                            if (item != null && options.matches(item)) {
                                matches.add(item);
                            }
                        }
                    }
                    final boolean silent = matches.size() == 1 && !page.getEnvironment().blocksSilentCredentials(scope)
                            && store instanceof SilentAccess && ("silent".equals(options.mediation) || "optional".equals(options.mediation))
                            && ((SilentAccess) store).permitsSilentAccess(scope);
                    api.post(new Runnable() {
                        /** Rechecks current origin policy before exposing account metadata. / 계정을 공개하기 전에 현재 오리진의 권한을 재확인한다. */
                        public void run() {
                            if (!usable()) {
                                finish(Js.NULL, false);
                            } else if (silent && !page.getEnvironment().blocksSilentCredentials(scope)) {
                                share(matches.get(0));
                            } else if (matches.isEmpty() || "silent".equals(options.mediation) || "conditional".equals(options.mediation)) {
                                finish(Js.NULL, false);
                            } else {
                                prompt(matches, false);
                            }
                        }
                    });
                }
            });
        }

        /** Revokes an origin's host-managed silent access opt-in. / 오리진에 대한 호스트 묵시적 접근 허용을 철회한다. */
        void prevent() {
            work(new Io() {
                /** Updates the host preference. / 호스트 동의 설정을 갱신한다. */
                public void run() throws IOException {
                    ((SilentAccess) store).preventSilentAccess(scope);
                    finish(Js.UNDEFINED, false);
                }
            });
        }

        /** Shows a one-time credential chooser with account labels only. / 계정 레이블만 있는 일회성 자격 증명 선택 창을 표시한다. */
        void prompt(final List<CredentialRecord> records, final boolean storing) {
            List<String> labels = new ArrayList<String>(records.size());
            for (CredentialRecord record : records) { // 대화 상자에는 계정 식별자와 공급자만 보내며 암호를 보내지 않는다.
                labels.add(record.getProvider() == null ? record.getId() : record.getId() + " (" + record.getProvider() + ")");
            }
            CredentialRequest request = new CredentialRequest(scope, storing, labels, new CredentialRequest.Listener() {
                /** Sends the user's decision back to the protected document queue. / 사용자 결정을 보호된 문서 큐로 돌려준다. */
                public void completed(final int index) {
                    api.post(new Runnable() {
                        /** Applies only an authorized selection from the current store. / 현재 저장소에서 승인한 선택만 적용한다. */
                        public void run() {
                            if (index < 0 || !usable()) {
                                finish(storing ? Js.UNDEFINED : Js.NULL, false);
                            } else if (storing) {
                                persist(records.get(index));
                            } else {
                                share(records.get(index));
                            }
                        }
                    });
                }
            });
            synchronized (this) {
                if (done) {
                    return;
                }
                consent = request;
            }
            try {
                page.getEnvironment().chooseCredential(request);
            } catch (RuntimeException unavailable) {
                request.reject();
            }
        }

        /** Notifies the host and delivers a previously authorized account. / 호스트에 알리고 이전에 승인한 계정을 전달한다. */
        void share(CredentialRecord record) {
            page.getEnvironment().credentialShared(scope);
            finish(credentials.wrap(record), false);
        }

        /** Saves the record after the host has approved it. / 호스트에서 승인한 뒤 레코드를 저장한다. */
        void persist(final CredentialRecord record) {
            work(new Io() {
                /** Writes only to the current credential store. / 현재 자격 증명 저장소에만 쓴다. */
                public void run() throws IOException {
                    if (usable()) {
                        store.save(scope, record);
                    }
                    finish(Js.UNDEFINED, false);
                }
            });
        }

        /** Verifies that the original store and document still own this operation. / 원래 저장소와 문서가 여전히 이 작업을 소유하는지 검증한다. */
        private boolean usable() {
            return !done && active() && page.getEnvironment().getCredentialStore() == store;
        }

        /** Starts an interruptible host storage operation away from user and script threads. / 사용자·스크립트 스레드 밖에서 중단할 수 있는 저장소 작업을 시작한다. */
        private synchronized void work(final Io action) {
            if (done) {
                return;
            }
            worker = new Thread(new Runnable() {
                /** Calls the trusted host without publishing host exceptions or secrets. / 호스트 예외나 비밀을 공개하지 않으면서 신뢰하는 호스트를 호출한다. */
                public void run() {
                    try {
                        if (!done) {
                            action.run();
                        }
                    } catch (IOException failure) {
                        storageFailure();
                    } catch (RuntimeException failure) {
                        storageFailure();
                    }
                }
            }, "swingwebpanel-credential-store");
            worker.setDaemon(true);
            worker.start();
        }

        /** Posts a generic error without revealing the host's error details. / 호스트 오류 상세를 드러내지 않는 일반 오류를 전달한다. */
        private void storageFailure() {
            api.post(new Runnable() {
                /** Rejects on the document thread using the caller's error brand. / 문서 스레드에서 호출자 브랜드의 오류로 거부한다. */
                public void run() {
                    finish(caller.domError("OperationError", "The credential store could not complete the request")
                            .getValue(caller.realm()), true);
                }
            });
        }

        /** Settles the promise once and releases consent and worker state. / 프라미스를 한 번 확정하고 동의 및 작업 상태를 해제한다. */
        private void finish(final JsValue value, final boolean rejected) {
            if (stop()) {
                caller.post(new Runnable() {
                    /** Delivers the result to the calling realm. / 호출 렐름에 결과를 전달한다. */
                    public void run() {
                        if (rejected) {
                            result.reject(value);
                        } else {
                            result.resolve(value);
                        }
                    }
                });
            }
        }

        /** Cancels the operation if the originating document is discarded. / 시작 문서를 폐기하면 작업을 취소한다. */
        public void cancel() {
            stop();
        }

        /** Claims termination and dismisses pending UI while releasing ownership. / 종료 권한을 얻고 대기 화면과 소유권을 해제한다. */
        private boolean stop() {
            Thread thread;
            CredentialRequest request;
            synchronized (this) {
                if (done) {
                    return false;
                }
                done = true;
                thread = worker;
                worker = null;
                request = consent;
                consent = null;
            }
            if (signal != null) {
                signal.removeAlgorithm(onAbort);
            }
            pending.decrementAndGet();
            api.untrack(this);
            if (thread != null && thread != Thread.currentThread()) {
                thread.interrupt();
            }
            if (request != null) {
                request.cancel();
            }
            return true;
        }
    }

    /** One host storage operation. / 호스트 저장소 작업 하나. */
    private interface Io {
        /** Executes off the document thread. / 문서 스레드 밖에서 작업을 실행한다. */
        void run() throws IOException;
    }
}
