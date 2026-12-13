package org.duckdns.hjow.swingwebpanel.js.host.web;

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

/** Installs the peer's candidate event interface. / 피어의 후보 이벤트 인터페이스를 설치한다. */
final class RtcIceCandidateEventApi {
    /** Window services providing the event wrapper and realm. / 이벤트 래퍼와 렐름을 제공하는 Window 서비스. */
    private final WebApis api;

    /** Creates the event interface installer. / 이벤트 인터페이스 설치기를 만든다.
     * @param api Window services / Window 서비스 */
    RtcIceCandidateEventApi(WebApis api) {
        this.api = api;
    }

    /** Defines the event subclass and script constructor. / 이벤트 하위 클래스와 스크립트 생성자를 정의한다. */
    void install() {
        final DomBridge bridge = api.bridge();
        bridge.addPriorityClassifier(new DomBridge.Classifier() {
            /** Recognizes peer candidate events. / 피어 후보 이벤트를 식별한다. */
            public String classify(Object target) {
                return target instanceof CandidateEvent ? "RTCPeerConnectionIceEvent" : null;
            }
        });
        final JsObject prototype = bridge.defineInterface("RTCPeerConnectionIceEvent", "Event", CandidateEvent.class,
                new String[] { "a:candidate", "a:url" }).getPrototype();
        JsRealm realm = api.realm();
        NativeFunction constructor = new NativeFunction(realm, realm.getFunctionPrototype(), "RTCPeerConnectionIceEvent", 1,
                new NativeFunction.Call() {
                    /** Ensures that only construction creates an event. / 생성자 호출만 이벤트를 만들도록 한다. */
                    public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                        throw JsException.typeError("RTCPeerConnectionIceEvent must be constructed with new");
                    }
                }, new NativeFunction.Construct() {
                    /** Captures initialization flags and candidate. / 초기화 플래그와 후보를 확보한다. */
                    public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                        Natives.requireArgs(args, 1, "constructor", "RTCPeerConnectionIceEvent");
                        String type = Ops.toString(args[0]);
                        JsValue value = Js.arg(args, 1);
                        JsObject init;
                        if (value == Js.NULL || value.isUndefined()) {
                            init = new JsObject(null);
                        } else if (value instanceof JsObject) {
                            init = (JsObject) value;
                        } else {
                            throw JsException.typeError("RTCPeerConnectionIceEventInit must be an object");
                        }
                        boolean bubbles = Ops.toBoolean(init.get("bubbles"));
                        boolean cancelable = Ops.toBoolean(init.get("cancelable"));
                        boolean composed = Ops.toBoolean(init.get("composed"));
                        JsValue candidate = RtcIceCandidateApi.eventCandidate(init.get("candidate"));
                        JsValue url = init.get("url");
                        CandidateEvent event = new CandidateEvent(type, candidate,
                                url == Js.NULL || url.isUndefined() ? null : Ops.toString(url), bubbles, cancelable);
                        event.setComposed(composed);
                        HostObject wrapper = bridge.wrap(event);
                        wrapper.setPrototypeOf(Ops.getPrototypeFromConstructor(r, newTarget, prototype));
                        return wrapper;
                    }
                });
        bridge.setConstructor("RTCPeerConnectionIceEvent", constructor);
    }

    /** A DOM event carrying an ICE candidate or completion. / ICE 후보 또는 수집 완료를 전달하는 DOM 이벤트. */
    public static final class CandidateEvent extends Event {
        /** The attached Window candidate or JavaScript null. / 첨부한 Window 후보 또는 JavaScript null. */
        private final JsValue candidate;
        /** Optional discovery server URL. / 선택 탐색 서버 URL. */
        private final String url;

        /** Captures the candidate event fields and flags. / 후보 이벤트 필드와 플래그를 보관한다.
         * @param type event type / 이벤트 유형
         * @param candidate attached candidate or JavaScript null / 첨부 후보 또는 JavaScript null
         * @param url optional server URI / 선택 서버 URI
         * @param bubbles whether the event bubbles / 버블 여부
         * @param cancelable whether the event can be canceled / 취소 가능 여부 */
        CandidateEvent(String type, JsValue candidate, String url, boolean bubbles, boolean cancelable) {
            super(type, bubbles, cancelable);
            this.candidate = candidate;
            this.url = url;
        }

        /** Returns the attached candidate. / 첨부한 후보를 반환한다.
         * @return candidate or JavaScript null / 후보 또는 JavaScript null */
        public JsValue getCandidate() {
            return candidate;
        }

        /** Returns the discovery server URL. / 탐색 서버 URL을 반환한다.
         * @return server URL or null / 서버 URL 또는 null */
        public String getUrl() {
            return url;
        }
    }
}
