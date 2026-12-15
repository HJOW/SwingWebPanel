package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrays;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.encryption.ProtectionHeaders;

/** Clear Key session objects and private key storage used by media playback.
 * 미디어 재생에서 사용하는 Clear Key 세션 객체와 비공개 키 저장소. */
public final class ClearKeyObjects {
    /** Standard key system name. / 표준 키 시스템 이름. */
    public static final String SYSTEM = "org.w3.clearkey";
    /** Upper bound on simultaneous temporary sessions. / 동시 임시 세션 수의 상한. */
    private static final int MAX_SESSIONS = 32;

    /** Prevents construction. / 객체 생성을 막는다. */
    private ClearKeyObjects() {
    }

    /** MediaKeySystemAccess with only the selected supported configuration. / 선택한 지원 구성만 가진 MediaKeySystemAccess. */
    public static final class Access {
        /** Owning bindings. / 소유 바인딩. */
        final ClearKeyApi api;
        /** Snapshot of the selected configuration. / 선택 구성의 스냅샷. */
        final ClearKeyConfiguration configuration;

        /** Creates an access handle for one selected configuration. / 선택 구성 하나의 접근 핸들을 만든다.
         * @param api owning bindings / 소유 바인딩
         * @param configuration selected configuration / 선택 구성 */
        Access(ClearKeyApi api, ClearKeyConfiguration configuration) {
            this.api = api;
            this.configuration = configuration;
        }

        /** Returns the negotiated system name. / 협의된 시스템 이름을 반환한다.
         * @return Clear Key system name / Clear Key 시스템 이름 */
        public String getKeySystem() {
            return SYSTEM;
        }
    }

    /** MediaKeys object shared only by sessions of one approved access. / 접근 하나에서 허용한 세션끼리만 공유하는 MediaKeys 객체. */
    public static final class Keys {
        /** Document bindings owning this configuration. / 이 구성을 소유한 문서 바인딩. */
        final ClearKeyApi api;
        /** Approved Clear Key configuration. / 승인한 Clear Key 구성. */
        final ClearKeyConfiguration configuration;
        /** Open or recently created sessions, guarded by this object. / 열려 있거나 새로 만든 세션. 이 객체로 보호한다. */
        private final List<Session> sessions = new ArrayList<Session>();
        /** Attached element identity. / 연결한 요소의 식별자. */
        private WeakReference<Object> element;
        /** Callback for changed usable keys. / 사용 가능한 키 변경의 콜백. */
        private WeakReference<Runnable> changed;
        /** Whether the document that owns these keys has closed. / 키 소유 문서가 닫혔는지 여부. */
        private boolean destroyed;

        /** Creates empty MediaKeys. / 빈 MediaKeys를 만든다.
         * @param api owning bindings / 소유 바인딩
         * @param configuration approved configuration / 승인 구성 */
        Keys(ClearKeyApi api, ClearKeyConfiguration configuration) {
            this.api = api;
            this.configuration = configuration;
        }

        /** Creates a temporary session bounded by this MediaKeys instance. / 이 MediaKeys의 한도 안에서 임시 세션을 만든다.
         * @return registered session / 등록한 세션 */
        synchronized Session createSession() {
            if (destroyed) {
                throw api.web.bridge().domError(org.duckdns.hjow.swingwebpanel.dom.DomException.invalidState("MediaKeys are closed"));
            }
            if (sessions.size() >= MAX_SESSIONS) {
                throw api.web.bridge().domError(new org.duckdns.hjow.swingwebpanel.dom.DomException(
                        "QuotaExceededError", (short) 22, "Too many Clear Key sessions"));
            }
            Session session = new Session(this);
            sessions.add(session);
            return session;
        }

        /** Finds a usable key in the registered sessions without exposing their owned arrays. / 등록 세션에서 배열을 노출하지 않고 사용할 키를 찾는다.
         * @param id binary key identifier / 이진 키 식별자
         * @return independent key bytes or null / 독립 키 바이트 또는 null */
        public byte[] keyFor(byte[] id) {
            List<Session> copy;
            synchronized (this) {
                if (destroyed) {
                    return null;
                }
                copy = new ArrayList<Session>(sessions);
            }
            String encoded = CryptoApi.base64Url(id);
            for (int i = copy.size() - 1; i >= 0; i--) { // 가장 최근 세션부터 현재 사용할 수 있는 키를 확인한다.
                byte[] key = copy.get(i).key(encoded);
                if (key != null) {
                    return key;
                }
            }
            return null;
        }

        /** Associates this MediaKeys with a single media element. / MediaKeys를 미디어 요소 하나에 연결한다.
         * @param owner element identity / 요소 식별자
         * @param onChanged notification after key changes / 키가 바뀐 후의 알림
         * @return true if the binding was accepted / 연결을 받아들였으면 true */
        public synchronized boolean attach(Object owner, Runnable onChanged) {
            Object current = element == null ? null : element.get();
            if (destroyed || current != null && current != owner) {
                return false;
            }
            element = new WeakReference<Object>(owner);
            changed = new WeakReference<Runnable>(onChanged);
            return true;
        }

        /** Releases this element's association. / 이 요소의 연결을 해제한다.
         * @param owner element identity / 요소 식별자 */
        public synchronized void detach(Object owner) {
            if (element != null && element.get() == owner) {
                element = null;
                changed = null;
            }
        }

        /** Checks that an element belongs to the document that created these keys. / 이 키를 만든 문서에 속한 요소인지 확인한다. */
        public boolean belongsTo(PageScripts page) {
            return api.page == page;
        }

        /** Clears live keys and releases all sessions when their document closes. / 소유 문서를 닫을 때 실제 키를 지우고 모든 세션을 해제한다. */
        synchronized void destroy() {
            destroyed = true;
            element = null;
            changed = null;
            for (Session session : sessions) { // 남아 있는 모든 임시 세션의 키를 메모리에서 지운다.
                session.clearKeys();
            }
            sessions.clear();
        }

        /** Forgets a closed session. / 닫힌 세션을 잊는다.
         * @param session closed session / 닫힌 세션 */
        private synchronized void release(Session session) {
            sessions.remove(session);
        }

        /** Notifies a player after the available key set changed. / 사용할 키 집합이 바뀐 뒤 재생기에 알린다. */
        private void changed() {
            Runnable callback;
            synchronized (this) {
                callback = changed == null ? null : changed.get();
            }
            if (callback != null) {
                callback.run();
            }
        }
    }

    /** MediaKeySession for a temporary Clear Key JWK Set. / 임시 Clear Key JWK Set의 MediaKeySession. */
    public static final class Session extends EventTarget {
        /** Owning MediaKeys. / 소유 MediaKeys. */
        final Keys owner;
        /** Stable closed promise. / 정체성을 유지하는 closed 프라미스. */
        final Promises.Deferred closedPromise;
        /** Live view of installed key statuses. / 설치된 키 상태의 살아 있는 뷰. */
        private final Statuses statuses;
        /** Key bytes guarded by the session monitor. / 세션 모니터로 보호하는 키 바이트. */
        private final Map<String, byte[]> installed = new LinkedHashMap<String, byte[]>();
        /** Session ID assigned when a license request succeeds. / 라이선스 요청이 성공하면 배정하는 세션 ID. */
        private String id = "";
        /** Whether a request or load operation was attempted. / 요청이나 저장 세션 로드를 시도했는지 여부. */
        boolean initialized;
        /** Whether the session may accept a license update. / 세션이 라이선스 갱신을 받을 수 있는지 여부. */
        boolean callable;
        /** Whether a close operation is already queued. / 종료 작업이 대기 중인지 여부. */
        boolean closing;
        /** Whether the session has been closed. / 세션이 닫혔는지 여부. */
        boolean closed;

        /** Creates a temporary uninitialized session. / 초기화하지 않은 임시 세션을 만든다.
         * @param owner owning MediaKeys object / 소유 MediaKeys 객체 */
        Session(Keys owner) {
            this.owner = owner;
            closedPromise = Promises.create(owner.api.web.realm());
            statuses = new Statuses(this);
        }

        /** Returns the identifier, empty before initialization. / 초기화 전까지 비어 있는 세션 식별자를 반환한다.
         * @return identifier / 식별자 */
        public String getSessionId() {
            return id;
        }

        /** Returns NaN because temporary Clear Key has no expiry time. / 임시 Clear Key에는 만료 시각이 없어 NaN을 반환한다.
         * @return NaN / NaN */
        public double getExpiration() {
            return Double.NaN;
        }

        /** Returns the stable close promise. / 정체성을 유지하는 종료 프라미스를 반환한다.
         * @return closed promise / 종료 프라미스 */
        public JsObject getClosed() {
            return closedPromise.promise;
        }

        /** Returns the stable key status map. / 정체성을 유지하는 키 상태 맵을 반환한다.
         * @return live key statuses / 살아 있는 키 상태 */
        public Statuses getKeyStatuses() {
            return statuses;
        }

        /** Finishes initialization and delivers the license request event. / 초기화를 끝내고 라이선스 요청 이벤트를 전달한다.
         * @param data encoded request / 인코딩 요청
         * @param promise generateRequest result / generateRequest 결과 */
        void requested(byte[] data, Promises.Deferred promise) {
            id = UUID.randomUUID().toString();
            callable = true;
            promise.resolve(Js.UNDEFINED);
            queue(new Message("message", false, false, "license-request", TypedArrays.newArrayBuffer(owner.api.web.realm(), data)));
        }

        /** Installs one validated license atomically and publishes a key status change. / 검증한 라이선스를 원자적으로 설치하고 키 상태 변경을 알린다.
         * @param values fully checked keys / 모두 검증한 키
         * @param promise update result / 갱신 결과 */
        void install(Map<String, byte[]> values, Promises.Deferred promise) {
            synchronized (this) {
                Set<String> next = new java.util.HashSet<String>(installed.keySet());
                next.addAll(values.keySet());
                if (next.size() > ProtectionHeaders.MAX_KEYS) {
                    promise.reject(owner.api.error("QuotaExceededError", "Too many Clear Key values in the session"));
                    return;
                }
                for (Map.Entry<String, byte[]> entry : values.entrySet()) { // 교체된 키의 기존 배열을 지우고 새 바이트를 연결한다.
                    byte[] old = installed.put(entry.getKey(), entry.getValue());
                    if (old != null) {
                        Arrays.fill(old, (byte) 0);
                    }
                }
            }
            promise.resolve(Js.UNDEFINED);
            queue(new Event("keystatuseschange", false, false));
            owner.changed();
        }

        /** Removes usable keys, clears the status view and settles the close promises. / 키를 제거하고 상태를 비운 뒤 종료 프라미스를 확정한다.
         * @param promise close() result / close()의 결과 */
        void finish(Promises.Deferred promise) {
            closed = true;
            callable = false;
            boolean hadKeys = clearKeys();
            owner.release(this);
            closedPromise.resolve(Js.UNDEFINED);
            promise.resolve(Js.UNDEFINED);
            if (hadKeys) {
                queue(new Event("keystatuseschange", false, false));
                owner.changed();
            }
        }

        /** Removes license contents while leaving this session callable. / 세션을 호출할 수 있는 상태로 두고 라이선스 내용을 제거한다.
         * @param promise remove result / remove 결과 */
        void remove(Promises.Deferred promise) {
            boolean hadKeys = clearKeys();
            promise.resolve(Js.UNDEFINED);
            if (hadKeys) {
                queue(new Event("keystatuseschange", false, false));
                owner.changed();
            }
        }

        /** Clears private key bytes and reports whether the key map changed. / 비공개 키 바이트를 지우고 키 맵 변경 여부를 반환한다.
         * @return true if there were usable keys / 사용할 수 있는 키가 있었으면 true */
        private synchronized boolean clearKeys() {
            boolean hadKeys = !installed.isEmpty();
            for (byte[] key : installed.values()) { // 세션이 소유한 키 바이트를 지운다.
                Arrays.fill(key, (byte) 0);
            }
            installed.clear();
            return hadKeys;
        }

        /** Queues a session event on the owning page loop. / 소유 문서 루프에 세션 이벤트를 예약한다.
         * @param event trusted event / 신뢰 이벤트 */
        private void queue(final Event event) {
            owner.api.web.post(new Runnable() {
                /** Dispatches the session event. / 세션 이벤트를 전달한다. */
                public void run() {
                    owner.api.page.dispatchTrustedEvent(Session.this, event);
                }
            });
        }

        /** Returns a worker-owned copy of a currently usable key. / 현재 사용 가능한 키의 작업 스레드용 복사본을 반환한다.
         * @param name canonical ID / 정규 키 식별자
         * @return copied key or null / 복사한 키 또는 null */
        private synchronized byte[] key(String name) {
            byte[] key = installed.get(name);
            return key == null ? null : key.clone();
        }

        /** Takes a snapshot of only the installed identifiers. / 설치된 식별자만 복사해 반환한다.
         * @return canonical identifiers in insertion order / 삽입 순서의 정규 식별자 */
        private synchronized List<String> keyIds() {
            return new ArrayList<String>(installed.keySet());
        }

        /** Checks a canonical identifier without copying its key. / 키를 복사하지 않고 정규 식별자가 있는지 확인한다.
         * @param name canonical key ID / 정규 키 식별자
         * @return whether the session has installed the key / 세션에 키가 설치됐으면 true */
        private synchronized boolean hasKey(String name) {
            return installed.containsKey(name);
        }
    }

    /** Initialization data encountered by a media element. / 미디어 요소에서 발견한 초기화 데이터. */
    public static final class Encrypted extends Event {
        /** Standard initialization data type, empty for an opaque response. / 표준 초기화 데이터 유형. 불투명 응답이면 빈 문자열. */
        private final String type;
        /** Initialization data buffer or null. / 초기화 데이터 버퍼 또는 null. */
        private final JsObject data;

        /** Creates the event with its inherited Event flags. / 이벤트와 Event 공통 플래그를 만든다. */
        public Encrypted(String name, boolean bubbles, boolean cancelable, String type, JsObject data) {
            super(name, bubbles, cancelable);
            this.type = type;
            this.data = data;
        }

        /** Returns the initialization data type. / 초기화 데이터 유형을 반환한다. */
        public String getInitDataType() {
            return type;
        }

        /** Returns the initialization buffer or null. / 초기화 버퍼 또는 null을 반환한다. */
        public JsObject getInitData() {
            return data;
        }
    }

    /** MediaKeyStatusMap linked to a temporary session. / 임시 세션에 연결한 MediaKeyStatusMap. */
    public static final class Statuses {
        /** Owning session. / 소유 세션. */
        private final Session session;

        /** Creates the stable status view. / 정체성을 유지하는 상태 뷰를 만든다.
         * @param session owning temporary session / 소유 임시 세션 */
        Statuses(Session session) {
            this.session = session;
        }

        /** Returns current keys count. / 현재 키 수를 반환한다.
         * @return map size / 맵 크기 */
        public int getSize() {
            return session.keyIds().size();
        }

        /** Finds a stored status by binary identifier. / 이진 식별자로 보관한 상태를 찾는다.
         * @param id binary key ID / 이진 키 ID
         * @return true if usable / 사용 가능하면 true */
        boolean has(byte[] id) {
            return session.hasKey(CryptoApi.base64Url(id));
        }

        /** Returns a list of all currently installed identifiers. / 현재 설치된 모든 식별자의 목록을 반환한다.
         * @return snapshot of canonical key IDs / 정규 키 ID 스냅샷 */
        List<String> ids() {
            return session.keyIds();
        }
    }

    /** Event carrying a Clear Key license message. / Clear Key 라이선스 메시지를 담은 이벤트. */
    public static final class Message extends Event {
        /** Requested processing type. / 요청 처리 유형. */
        private final String type;
        /** Encoded message exposed as an ArrayBuffer. / ArrayBuffer로 노출되는 인코딩 메시지. */
        private final JsObject message;

        /** Creates a branded key message event. / 브랜드 있는 키 메시지 이벤트를 만든다.
         * @param name event name / 이벤트 이름
         * @param bubbles event bubbling / 버블링
         * @param cancelable cancelability / 취소 가능 여부
         * @param type message type / 메시지 유형
         * @param message UTF-8 or binary message / UTF-8 또는 이진 메시지 */
        Message(String name, boolean bubbles, boolean cancelable, String type, JsObject message) {
            super(name, bubbles, cancelable);
            this.type = type;
            this.message = message;
        }

        /** Returns the message type. / 메시지 유형을 반환한다.
         * @return type string / 유형 문자열 */
        public String getMessageType() {
            return type;
        }

        /** Returns the message buffer. / 메시지 버퍼를 반환한다.
         * @return ArrayBuffer / ArrayBuffer 객체 */
        public JsObject getMessage() {
            return message;
        }
    }
}
