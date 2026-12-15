package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.WellKnownSymbols;
import org.duckdns.hjow.swingwebpanel.js.builtins.stringarray.ArrayIteratorObject;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.ArrayBufferObject;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrays;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.js.dom.DomExceptionObjects;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.js.host.web.ClearKeyObjects.Access;
import org.duckdns.hjow.swingwebpanel.js.host.web.ClearKeyObjects.Encrypted;
import org.duckdns.hjow.swingwebpanel.js.host.web.ClearKeyObjects.Keys;
import org.duckdns.hjow.swingwebpanel.js.host.web.ClearKeyObjects.Message;
import org.duckdns.hjow.swingwebpanel.js.host.web.ClearKeyObjects.Session;
import org.duckdns.hjow.swingwebpanel.js.host.web.ClearKeyObjects.Statuses;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Secure Window API for Encrypted Media Extensions Clear Key sessions. / 보안 Window의 EME Clear Key 세션 API. */
final class ClearKeyApi {
    /** Owning document. / 소유 문서. */
    final PageScripts page;
    /** Document realm and task facade. / 문서 렐름 및 작업 연결. */
    final WebApis web;
    /** Live keys created by the document. / 문서가 만든 살아 있는 키 모음. */
    private final Set<Keys> keysCreated = Collections.newSetFromMap(new WeakHashMap<Keys, Boolean>());
    /** Elements whose association change is awaiting its task. / 연결 변경 작업을 기다리는 요소들. */
    private final Set<Element> attaching = Collections.newSetFromMap(new WeakHashMap<Element, Boolean>());

    /** Creates a Clear Key installer for this Window. / 이 Window의 Clear Key 설치기를 만든다.
     * @param page document / 문서
     * @param web installed Web APIs / 설치한 웹 API */
    ClearKeyApi(PageScripts page, WebApis web) {
        this.page = page;
        this.web = web;
    }

    /** Installs the key system entry point and native interfaces. / 키 시스템 진입점과 네이티브 인터페이스를 설치한다.
     * @param navigator Window navigator / Window navigator */
    void install(JsObject navigator) {
        final DomBridge bridge = web.bridge();
        JsRealm realm = web.realm();
        bridge.addPriorityClassifier(new DomBridge.Classifier() {
            /** Classifies the Clear Key host objects. / Clear Key 호스트 객체를 분류한다.
             * @param target Java object / Java 객체
             * @return interface name or null / 인터페이스 이름 또는 null */
            public String classify(Object target) {
                if (target instanceof Access) {
                    return "MediaKeySystemAccess";
                }
                if (target instanceof Keys) {
                    return "MediaKeys";
                }
                if (target instanceof Session) {
                    return "MediaKeySession";
                }
                if (target instanceof Statuses) {
                    return "MediaKeyStatusMap";
                }
                if (target instanceof Encrypted) {
                    return "MediaEncryptedEvent";
                }
                return target instanceof Message ? "MediaKeyMessageEvent" : null;
            }
        });
        JsObject access = bridge.defineInterface("MediaKeySystemAccess", null, Access.class, new String[] { "a:keySystem" }).getPrototype();
        JsObject keys = bridge.defineInterface("MediaKeys", null, Keys.class, new String[0]).getPrototype();
        JsObject session = bridge.defineInterface("MediaKeySession", "EventTarget", Session.class,
                new String[] { "a:sessionId", "a:expiration", "a:closed", "a:keyStatuses" }).getPrototype();
        JsObject statuses = bridge.defineInterface("MediaKeyStatusMap", null, Statuses.class, new String[] { "a:size" }).getPrototype();
        bridge.getEventHandlers().define(session, Session.class, new String[] { "message", "keystatuseschange" });
        installMessageEvent(bridge);
        installEncryptedEvent(bridge);
        JsObject media = bridge.getInterface("HTMLMediaElement").getPrototype();
        bridge.getEventHandlers().define(media, Element.class, new String[] { "encrypted", "waitingforkey" });
        Natives.getter(realm, media, "mediaKeys", this, "mediaKeys");
        Natives.method(realm, media, "setMediaKeys", 1, this, "setMediaKeys");
        Natives.method(realm, navigator, "requestMediaKeySystemAccess", 2, this, "requestAccess");
        Natives.method(realm, access, "getConfiguration", 0, this, "configuration");
        Natives.method(realm, access, "createMediaKeys", 0, this, "createKeys");
        Natives.method(realm, keys, "createSession", 0, this, "createSession");
        Natives.method(realm, keys, "setServerCertificate", 1, this, "serverCertificate");
        Natives.method(realm, session, "generateRequest", 2, this, "generateRequest");
        Natives.method(realm, session, "update", 1, this, "update");
        Natives.method(realm, session, "close", 0, this, "close");
        Natives.method(realm, session, "load", 1, this, "load");
        Natives.method(realm, session, "remove", 0, this, "remove");
        Natives.method(realm, statuses, "get", 1, this, "statusGet");
        Natives.method(realm, statuses, "has", 1, this, "statusHas");
        Natives.method(realm, statuses, "keys", 0, this, "statusKeys");
        Natives.method(realm, statuses, "values", 0, this, "statusValues");
        Natives.method(realm, statuses, "entries", 0, this, "statusEntries");
        Natives.method(realm, statuses, "forEach", 1, this, "statusEach");
        statuses.defineData(WellKnownSymbols.ITERATOR, statuses.get("entries"), true, false, true);
    }

    /** Defines the MediaEncryptedEvent constructor and accessors. / MediaEncryptedEvent 생성자와 접근자를 정의한다. */
    private void installEncryptedEvent(final DomBridge bridge) {
        final DomBridge.InterfaceInfo info = bridge.defineInterface("MediaEncryptedEvent", "Event", Encrypted.class,
                new String[] { "a:initDataType", "a:initData" });
        NativeFunction constructor = new NativeFunction(web.realm(), bridge.getInterface("Event").getConstructor(),
                "MediaEncryptedEvent", 1, new NativeFunction.Call() {
                    /** Rejects a constructor call without new. / new를 사용하지 않은 생성자 호출을 거부한다. */
                    public JsValue call(JsRealm realm, JsValue self, JsValue[] args) {
                        throw JsException.typeError("MediaEncryptedEvent requires new");
                    }
                }, new NativeFunction.Construct() {
                    /** Creates the event from an optional initialization dictionary. / 선택 초기화 사전으로 이벤트를 만든다. */
                    public JsObject construct(JsRealm realm, JsValue[] args, JsObject target) {
                        Natives.requireArgs(args, 1, "MediaEncryptedEvent", "Window");
                        JsValue dictionary = Js.arg(args, 1);
                        if (!dictionary.isNull() && !dictionary.isUndefined() && !(dictionary instanceof JsObject)) {
                            throw JsException.typeError("Invalid MediaEncryptedEvent initialization");
                        }
                        JsObject options = dictionary instanceof JsObject ? (JsObject) dictionary : null;
                        JsValue type = options == null ? Js.UNDEFINED : options.get("initDataType");
                        JsValue data = options == null ? Js.NULL : options.get("initData");
                        if (!data.isUndefined() && !data.isNull()
                                && (!(data instanceof ArrayBufferObject) || ((ArrayBufferObject) data).isShared())) {
                            throw JsException.typeError("MediaEncryptedEvent initData requires an ArrayBuffer");
                        }
                        boolean bubbles = options != null && Ops.toBoolean(options.get("bubbles"));
                        boolean cancelable = options != null && Ops.toBoolean(options.get("cancelable"));
                        Encrypted event = new Encrypted(Ops.toString(args[0]), bubbles, cancelable,
                                type.isUndefined() ? "" : Ops.toString(type), data instanceof JsObject ? (JsObject) data : null);
                        JsObject result = bridge.wrap(event);
                        result.setPrototypeOf(Ops.getPrototypeFromConstructor(realm, target, info.getPrototype()));
                        return result;
                    }
                });
        bridge.setConstructor("MediaEncryptedEvent", constructor);
    }

    /** Returns the element's current MediaKeys object. / 요소의 현재 MediaKeys 객체를 반환한다. */
    JsValue mediaKeys(JsValue self, JsValue[] args) {
        return web.bridge().toJs(page.mediaKeys(mediaElement(self)));
    }

    /** Schedules a single association change on the document event loop. / 문서 이벤트 루프에 연결 변경 하나를 예약한다. */
    JsValue setMediaKeys(JsValue self, JsValue[] args) {
        try {
            final Element element = mediaElement(self);
            Natives.requireArgs(args, 1, "setMediaKeys", "HTMLMediaElement");
            JsValue value = args[0];
            final Keys keys = value.isNull() || value.isUndefined() ? null : (Keys) target(value, Keys.class);
            if (keys != null && !keys.belongsTo(page)) {
                return rejected("InvalidStateError", "MediaKeys belong to a different document");
            }
            if (attaching.contains(element)) {
                return rejected("InvalidStateError", "The media key association is changing");
            }
            if (page.mediaKeys(element) == keys) {
                return Promises.resolved(web.realm(), Js.UNDEFINED);
            }
            final Promises.Deferred result = Promises.create(web.realm());
            attaching.add(element);
            web.post(new Runnable() {
                /** Applies a key association and settles its promise. / 키 연결을 적용하고 프라미스를 확정한다. */
                public void run() {
                    attaching.remove(element);
                    if (page.associateMediaKeys(element, keys)) {
                        result.resolve(Js.UNDEFINED);
                    } else {
                        result.reject(error("QuotaExceededError", "MediaKeys are attached to another element"));
                    }
                }
            });
            return result.promise;
        } catch (JsException failure) {
            return Promises.rejected(web.realm(), failure.getValue(web.realm()));
        }
    }

    /** Validates a media receiver belonging to this document. / 이 문서에 속한 미디어 수신자를 검증한다. */
    private Element mediaElement(JsValue self) {
        Element element = (Element) target(self, Element.class);
        if (element.getOwnerDocument() != page.getDocument() || !page.isMediaElement(element)) {
            throw JsException.typeError("Illegal HTMLMediaElement receiver");
        }
        return element;
    }

    /** Destroys remaining temporary keys and pending associations. / 남은 임시 키와 대기 연결을 해제한다. */
    void dispose() {
        for (Keys keys : keysCreated) { // 문서가 아직 참조하는 키의 모든 표본 암호 값을 지운다.
            keys.destroy();
        }
        keysCreated.clear();
        attaching.clear();
    }

    /** Defines the MediaKeyMessageEvent constructor and properties. / MediaKeyMessageEvent 생성자와 속성을 정의한다.
     * @param bridge DOM bridge / DOM 브리지 */
    private void installMessageEvent(final DomBridge bridge) {
        final DomBridge.InterfaceInfo info = bridge.defineInterface("MediaKeyMessageEvent", "Event", Message.class,
                new String[] { "a:messageType", "a:message" });
        NativeFunction made = new NativeFunction(web.realm(), bridge.getInterface("Event").getConstructor(), "MediaKeyMessageEvent", 2,
                new NativeFunction.Call() {
                    /** Rejects a constructor invocation without new. / new를 사용하지 않은 생성자 호출을 거부한다.
                     * @param realm current realm / 현재 렐름
                     * @param self receiver / 수신자
                     * @param args arguments / 인수
                     * @return never / 반환하지 않음 */
                    public JsValue call(JsRealm realm, JsValue self, JsValue[] args) {
                        throw JsException.typeError("MediaKeyMessageEvent requires new");
                    }
                }, new NativeFunction.Construct() {
                    /** Creates a message event from an initialization dictionary. / 초기화 사전으로 메시지 이벤트를 생성한다.
                     * @param realm current realm / 현재 렐름
                     * @param args event name and dictionary / 이벤트 이름과 사전
                     * @param target active constructor / 현재 생성자
                     * @return event object / 이벤트 객체 */
                    public JsObject construct(JsRealm realm, JsValue[] args, JsObject target) {
                        if (args.length < 2 || !(args[1] instanceof JsObject)) {
                            throw JsException.typeError("MediaKeyMessageEvent requires a type and an initialization dictionary");
                        }
                        String name = Ops.toString(args[0]);
                        JsObject opts = (JsObject) args[1];
                        String type = Ops.toString(opts.get("messageType"));
                        if (!"license-request".equals(type) && !"license-renewal".equals(type) && !"license-release".equals(type)
                                && !"individualization-request".equals(type)) {
                            throw JsException.typeError("Invalid MediaKeyMessageType");
                        }
                        JsValue message = opts.get("message");
                        if (!(message instanceof ArrayBufferObject) || ((ArrayBufferObject) message).isShared()) {
                            throw JsException.typeError("MediaKeyMessageEvent requires an ArrayBuffer");
                        }
                        Message event = new Message(name, Ops.toBoolean(opts.get("bubbles")), Ops.toBoolean(opts.get("cancelable")), type,
                                (JsObject) message);
                        JsObject result = bridge.wrap(event);
                        result.setPrototypeOf(Ops.getPrototypeFromConstructor(realm, target, info.getPrototype()));
                        return result;
                    }
                });
        bridge.setConstructor("MediaKeyMessageEvent", made);
    }

    /** Requests the first supported Clear Key configuration. / 첫 지원 Clear Key 구성을 요청한다.
     * @param self Navigator receiver / Navigator 수신자
     * @param args key system and candidate configurations / 키 시스템과 후보 구성
     * @return access promise / 접근 프라미스 */
    JsValue requestAccess(JsValue self, JsValue[] args) {
        try {
            Natives.requireArgs(args, 2, "requestMediaKeySystemAccess", "Navigator");
            String system = Ops.toString(args[0]);
            if (system.length() == 0) {
                return rejectedType("A key system name is required");
            }
            ClearKeyConfiguration approved = ClearKeyConfiguration.select(web.realm(), args[1]);
            if (!ClearKeyObjects.SYSTEM.equals(system) || approved == null) {
                return rejected("NotSupportedError", "No supported Clear Key configuration");
            }
            return Promises.resolved(web.realm(), web.bridge().toJs(new Access(this, approved)));
        } catch (JsException e) {
            return Promises.rejected(web.realm(), e.getValue(web.realm()));
        }
    }

    /** Returns a copy of the approved configuration. / 승인 구성의 복사본을 반환한다.
     * @param self access handle / 접근 핸들
     * @param args unused arguments / 사용하지 않는 인수
     * @return configuration dictionary / 구성 사전 */
    JsValue configuration(JsValue self, JsValue[] args) {
        Access access = (Access) target(self, Access.class);
        return access.configuration.result(web.realm());
    }

    /** Creates MediaKeys from approved access. / 승인 접근으로 MediaKeys를 만든다.
     * @param self access handle / 접근 핸들
     * @param args unused arguments / 사용하지 않는 인수
     * @return MediaKeys promise / MediaKeys 프라미스 */
    JsValue createKeys(JsValue self, JsValue[] args) {
        Access access = (Access) target(self, Access.class);
        Keys keys = new Keys(access.api, access.configuration);
        access.api.keysCreated.add(keys);
        return Promises.resolved(web.realm(), web.bridge().toJs(keys));
    }

    /** Creates a temporary session. / 임시 세션을 만든다.
     * @param self MediaKeys receiver / MediaKeys 수신자
     * @param args optional session type / 선택 세션 유형
     * @return new session / 새 세션 */
    JsValue createSession(JsValue self, JsValue[] args) {
        Keys keys = (Keys) target(self, Keys.class);
        JsValue requested = Js.arg(args, 0);
        String type = requested.isUndefined() ? "temporary" : Ops.toString(requested);
        if (!"temporary".equals(type) && !"persistent-license".equals(type)) {
            throw JsException.typeError("Invalid MediaKeySessionType");
        }
        if (!"temporary".equals(type)) {
            throw web.bridge().domError(org.duckdns.hjow.swingwebpanel.dom.DomException.notSupported("Persistent Clear Key sessions are unavailable"));
        }
        return web.bridge().toJs(keys.createSession());
    }

    /** Reports that Clear Key has no server certificate mechanism. / Clear Key에서 서버 인증서를 사용하지 않음을 반환한다.
     * @param self MediaKeys receiver / MediaKeys 수신자
     * @param args certificate bytes / 인증서 바이트
     * @return promise for false / false로 이행하는 프라미스 */
    JsValue serverCertificate(JsValue self, JsValue[] args) {
        target(self, Keys.class);
        try {
            buffer(Js.arg(args, 0));
            return Promises.resolved(web.realm(), Js.FALSE);
        } catch (JsException e) {
            return Promises.rejected(web.realm(), e.getValue(web.realm()));
        }
    }

    /** Validates initialization and queues the Clear Key license request. / 초기화를 검사하고 Clear Key 라이선스 요청을 예약한다.
     * @param self key session / 키 세션
     * @param args initialization data type and bytes / 초기화 데이터 유형과 바이트
     * @return promise for request generation / 요청 생성 프라미스 */
    JsValue generateRequest(JsValue self, JsValue[] args) {
        final Session session = (Session) target(self, Session.class);
        try {
            Natives.requireArgs(args, 2, "generateRequest", "MediaKeySession");
            String type = Ops.toString(args[0]);
            byte[] data = buffer(args[1]);
            if (session.initialized || session.closing || session.closed) {
                return rejected("InvalidStateError", "MediaKeySession is already initialized or closed");
            }
            session.initialized = true;
            if (type.length() == 0 || data.length == 0) {
                return rejectedType("Initialization type and bytes must be nonempty");
            }
            if (!session.owner.configuration.permits(type)) {
                return rejected("NotSupportedError", "Unsupported Clear Key initialization data type");
            }
            Set<String> ids = ClearKeyMessages.identifiers(web.realm(), type, data);
            final byte[] message = ClearKeyMessages.request(ids);
            final Promises.Deferred promise = Promises.create(web.realm());
            web.post(new Runnable() {
                /** Completes generation before dispatching the license message event. / 라이선스 메시지 이벤트를 전달하기 전에 요청 생성을 완료한다. */
                public void run() {
                    if (session.closed || session.closing) {
                        promise.reject(error("InvalidStateError", "MediaKeySession is closing"));
                    } else {
                        session.requested(message, promise);
                    }
                }
            });
            return promise.promise;
        } catch (MediaException e) {
            return e.getKind() == MediaException.Kind.UNSUPPORTED_FORMAT ? rejected("NotSupportedError", e.getMessage()) : rejectedType(e.getMessage());
        } catch (JsException e) {
            return Promises.rejected(web.realm(), e.getValue(web.realm()));
        }
    }

    /** Installs valid JWK keys for the initialized temporary session. / 초기화한 임시 세션에 유효 JWK 키를 설치한다.
     * @param self key session / 키 세션
     * @param args JWK Set snapshot source / JWK Set 스냅샷 출처
     * @return promise for the installation / 키 설치 프라미스 */
    JsValue update(JsValue self, JsValue[] args) {
        final Session session = (Session) target(self, Session.class);
        try {
            byte[] data = buffer(Js.arg(args, 0));
            if (!session.callable || session.closing || session.closed) {
                return rejected("InvalidStateError", "MediaKeySession is not callable");
            }
            final Map<String, byte[]> keys = ClearKeyMessages.license(web.realm(), data);
            Arrays.fill(data, (byte) 0);
            final Promises.Deferred promise = Promises.create(web.realm());
            web.post(new Runnable() {
                /** Commits the already validated license on the document loop. / 검증 완료한 라이선스를 문서 루프에서 확정한다. */
                public void run() {
                    if (session.closed) {
                        promise.reject(error("InvalidStateError", "MediaKeySession is closed"));
                    } else {
                        session.install(keys, promise);
                    }
                }
            });
            return promise.promise;
        } catch (JsException e) {
            return Promises.rejected(web.realm(), e.getValue(web.realm()));
        }
    }

    /** Closes a callable session and deletes its temporary keys. / 호출 가능한 세션을 종료하고 임시 키를 삭제한다.
     * @param self key session / 키 세션
     * @param args unused arguments / 사용하지 않는 인수
     * @return close promise / 종료 프라미스 */
    JsValue close(JsValue self, JsValue[] args) {
        final Session session = (Session) target(self, Session.class);
        if (session.closed || session.closing) {
            return session.getClosed();
        }
        if (!session.callable) {
            return rejected("InvalidStateError", "MediaKeySession is not callable");
        }
        session.closing = true;
        final Promises.Deferred promise = Promises.create(web.realm());
        web.post(new Runnable() {
            /** Clears key bytes and resolves closure. / 키 바이트를 지우고 종료를 이행한다. */
            public void run() {
                session.finish(promise);
            }
        });
        return promise.promise;
    }

    /** Rejects loading persisted state into a temporary session. / 임시 세션에 영속 상태를 읽는 요청을 거부한다.
     * @param self temporary key session / 임시 키 세션
     * @param args session ID / 세션 ID
     * @return rejected load promise / 거절한 로드 프라미스 */
    JsValue load(JsValue self, JsValue[] args) {
        Session session = (Session) target(self, Session.class);
        if (session.initialized || session.closing || session.closed) {
            return rejected("InvalidStateError", "MediaKeySession is already initialized or closed");
        }
        session.initialized = true;
        return rejectedType("Temporary sessions cannot load saved licenses");
    }

    /** Removes a temporary license without closing the session. / 세션을 닫지 않고 임시 라이선스를 제거한다.
     * @param self key session / 키 세션
     * @param args unused arguments / 사용하지 않는 인수
     * @return remove promise / 삭제 프라미스 */
    JsValue remove(JsValue self, JsValue[] args) {
        final Session session = (Session) target(self, Session.class);
        if (!session.callable || session.closing || session.closed) {
            return rejected("InvalidStateError", "MediaKeySession is not callable");
        }
        final Promises.Deferred promise = Promises.create(web.realm());
        web.post(new Runnable() {
            /** Removes stored keys in the session task. / 세션 작업에서 저장한 키를 제거한다. */
            public void run() {
                session.remove(promise);
            }
        });
        return promise.promise;
    }

    /** Gets the current status of a binary key ID. / 이진 키 식별자의 현재 상태를 가져온다.
     * @param self status map receiver / 상태 맵 수신자
     * @param args binary key ID / 이진 키 식별자
     * @return usable or undefined / usable 또는 undefined */
    JsValue statusGet(JsValue self, JsValue[] args) {
        Statuses map = (Statuses) target(self, Statuses.class);
        return map.has(buffer(Js.arg(args, 0))) ? Js.str("usable") : Js.UNDEFINED;
    }

    /** Tests whether the current session knows a usable ID. / 현재 세션에 입력 키 식별자가 설치됐는지 확인한다.
     * @param self status map receiver / 상태 맵 수신자
     * @param args binary key ID / 이진 키 식별자
     * @return membership flag / 소속 플래그 */
    JsValue statusHas(JsValue self, JsValue[] args) {
        Statuses map = (Statuses) target(self, Statuses.class);
        return Js.bool(map.has(buffer(Js.arg(args, 0))));
    }

    /** Iterates over binary key identifiers. / 이진 키 식별자를 순회한다.
     * @param self status map receiver / 상태 맵 수신자
     * @param args unused arguments / 사용하지 않는 인수
     * @return keys iterator / 키 이터레이터 */
    JsValue statusKeys(JsValue self, JsValue[] args) {
        return iterator(self, ArrayIteratorObject.KEYS);
    }

    /** Iterates over statuses. / 키 상태를 순회한다.
     * @param self status map receiver / 상태 맵 수신자
     * @param args unused arguments / 사용하지 않는 인수
     * @return values iterator / 값 이터레이터 */
    JsValue statusValues(JsValue self, JsValue[] args) {
        return iterator(self, ArrayIteratorObject.VALUES);
    }

    /** Iterates over key ID and status tuples. / 키 식별자와 상태 쌍을 순회한다.
     * @param self status map receiver / 상태 맵 수신자
     * @param args unused arguments / 사용하지 않는 인수
     * @return entries iterator / 항목 이터레이터 */
    JsValue statusEntries(JsValue self, JsValue[] args) {
        return iterator(self, ArrayIteratorObject.ENTRIES);
    }

    /** Calls the callback for each currently installed key status. / 설치된 키 상태마다 콜백을 호출한다.
     * @param self status map receiver / 상태 맵 수신자
     * @param args callback and thisArg / 콜백과 thisArg
     * @return undefined / undefined */
    JsValue statusEach(JsValue self, JsValue[] args) {
        Statuses map = (Statuses) target(self, Statuses.class);
        JsValue callback = Js.arg(args, 0);
        if (!callback.isCallable()) {
            throw JsException.typeError("MediaKeyStatusMap callback is not callable");
        }
        JsValue context = Js.arg(args, 1);
        for (String id : map.ids()) { // 상태·키 ID·맵 순서대로 각 콜백에 전달한다.
            Ops.call(callback, context, new JsValue[] { Js.str("usable"), idBuffer(id), self });
        }
        return Js.UNDEFINED;
    }

    /** Builds a read-only status iterator using caller-realm binary IDs. / 호출자 렐름의 이진 식별자로 상태 이터레이터를 만든다.
     * @param self status map receiver / 상태 맵 수신자
     * @param kind keys, values or entries / 키·값·항목 구분
     * @return iterator over status values / 상태 순회 이터레이터 */
    private JsObject iterator(JsValue self, int kind) {
        Statuses map = (Statuses) target(self, Statuses.class);
        List<JsValue> values = new ArrayList<JsValue>();
        for (String id : map.ids()) { // 요청한 모양에 맞춰 식별자·상태 또는 두 값의 배열을 만든다.
            JsValue status = Js.str("usable");
            if (kind == ArrayIteratorObject.VALUES) {
                values.add(status);
            } else {
                JsValue key = idBuffer(id);
                values.add(kind == ArrayIteratorObject.KEYS ? key : web.realm().newArray(Arrays.asList(key, status)));
            }
        }
        return ArrayIteratorObject.create(web.realm(), web.realm().newArray(values), ArrayIteratorObject.VALUES);
    }

    /** Copies a canonical identifier to an ArrayBuffer. / 정규 식별자를 ArrayBuffer로 복사한다.
     * @param id canonical key ID / 정규 키 식별자
     * @return ArrayBuffer key identifier / ArrayBuffer 키 식별자 */
    private ArrayBufferObject idBuffer(String id) {
        return TypedArrays.newArrayBuffer(web.realm(), CryptoApi.decodeBase64Url(id));
    }

    /** Validates and copies a small BufferSource. / 작은 BufferSource를 확인하고 복사한다.
     * @param value BufferSource member / BufferSource 멤버
     * @return independent bytes / 독립 바이트 */
    private static byte[] buffer(JsValue value) {
        if (!Natives.bufferSource(value, false)) {
            throw JsException.typeError("Expected a MediaKey BufferSource");
        }
        byte[] data = TypedArrays.copyBytes(value);
        if (data.length > ClearKeyMessages.MAX_BYTES) {
            throw JsException.typeError("MediaKey BufferSource exceeds the byte limit");
        }
        return data;
    }

    /** Validates a branded host receiver. / 호스트 수신자의 브랜드를 확인한다.
     * @param self call receiver / 호출 수신자
     * @param type expected host class / 기대 호스트 클래스
     * @return host target / 호스트 대상 */
    private static Object target(JsValue self, Class<?> type) {
        Object target = DomBridge.targetOf(self, type);
        if (target == null) {
            throw JsException.typeError("Illegal invocation");
        }
        return target;
    }

    /** Creates a DOMException in the calling realm. / 호출 렐름의 DOMException을 만든다.
     * @param name exception name / 예외 이름
     * @param message exception detail / 예외 상세
     * @return DOMException value / DOMException 값 */
    JsValue error(String name, String message) {
        return DomExceptionObjects.create(web.bridge(), name, message);
    }

    /** Creates a rejected DOMException promise. / DOMException으로 거절한 프라미스를 만든다.
     * @param name exception name / 예외 이름
     * @param message exception detail / 예외 상세
     * @return rejected promise / 거절한 프라미스 */
    private JsObject rejected(String name, String message) {
        return Promises.rejected(web.realm(), error(name, message));
    }

    /** Creates a rejected TypeError promise. / TypeError로 거절한 프라미스를 만든다.
     * @param message exception detail / 예외 상세
     * @return rejected promise / 거절한 프라미스 */
    private JsObject rejectedType(String message) {
        return Promises.rejectedTypeError(web.realm(), message);
    }
}
