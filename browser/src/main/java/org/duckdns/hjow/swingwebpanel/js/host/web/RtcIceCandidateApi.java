package org.duckdns.hjow.swingwebpanel.js.host.web;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.net.rtc.IceCandidate;

/** Installs the Window candidate value interface. / Window의 후보 값 인터페이스를 설치한다. */
final class RtcIceCandidateApi {
    /** Copy of input properties kept out of script reach. / 스크립트가 접근할 수 없는 입력 속성의 복사본. */
    private static final class CandidateObject extends JsObject {
        /** Values that back the branded getters. / 브랜드가 있는 게터의 내부 값. */
        final JsObject fields;

        /** Saves the captured candidate values on a branded object. / 확보한 후보 값을 브랜드 객체에 보관한다.
         * @param prototype result prototype / 결과 프로토타입
         * @param fields private field object / 비공개 필드 객체 */
        CandidateObject(JsObject prototype, JsObject fields) {
            super(prototype);
            this.fields = fields;
        }
    }

    /** Realm that owns the interface. / 인터페이스를 소유하는 렐름. */
    private final JsRealm realm;
    /** Prototype for candidate values in this Window. / 이 Window의 후보 값 프로토타입. */
    private JsObject prototype;

    /** Creates the candidate installer. / 후보 설치기를 만든다.
     * @param realm owning Window realm / 소유 Window 렐름 */
    RtcIceCandidateApi(JsRealm realm) {
        this.realm = realm;
    }

    /** Defines the public constructor and its read-only attributes. / 공개 생성자와 읽기 전용 속성을 정의한다.
     * @param global Window global object / Window 전역 객체 */
    void install(JsObject global) {
        prototype = Natives.defineClass(realm, global, "RTCIceCandidate", 0, null, new NativeFunction.Construct() {
            /** Copies the dictionary, then derives candidate fields when valid. / 사전을 복사한 뒤 유효한 경우 후보 필드를 파생한다. */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                JsObject fields = readInit(Js.arg(args, 0));
                if (fields.get("sdpMLineIndex") == Js.NULL && fields.get("sdpMid") == Js.NULL) {
                    throw JsException.typeError("RTCIceCandidate requires sdpMid or sdpMLineIndex");
                }
                derive(fields);
                return new CandidateObject(Ops.getPrototypeFromConstructor(r, newTarget, prototype), fields);
            }
        }).prototype;
        String[] attributes = {"candidate", "sdpMid", "sdpMLineIndex", "foundation", "component", "priority",
            "address", "protocol", "port", "type", "tcpType", "relatedAddress", "relatedPort", "usernameFragment", "relayProtocol", "url"};
        for (final String name : attributes) { // 각 게터에 같은 수신 객체 브랜드 검사를 적용한다.
            NativeFunction getter = new NativeFunction(realm, realm.getFunctionPrototype(), "get " + name, 0, new NativeFunction.Call() {
                /** Looks up an attribute on a branded receiver. / 브랜드가 맞는 수신 객체에서 속성을 조회한다. */
                public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                    JsValue field = Natives.self(self, CandidateObject.class).fields.get(name);
                    return field.isUndefined() ? Js.NULL : field;
                }
            }, null);
            prototype.defineAccessor(name, getter, null, true, true);
        }
        Natives.method(realm, prototype, "toJSON", 0, this, "toJson");
    }

    /** Copies and converts the dictionary in Web IDL member order. / Web IDL 멤버 순서에 따라 사전을 복사하고 변환한다.
     * @param input optional RTCIceCandidateInit value / 선택 RTCIceCandidateInit 값
     * @return private snapshot with four initialized fields / 필드 네 개를 초기화한 비공개 스냅샷 */
    static JsObject readInit(JsValue input) {
        JsObject init;
        if (input == Js.NULL || input.isUndefined()) {
            init = new JsObject(null);
        } else if (input instanceof JsObject) {
            init = (JsObject) input;
        } else {
            throw JsException.typeError("RTCIceCandidateInit must be an object");
        }
        JsObject fields = new JsObject(null);
        JsValue candidate = init.get("candidate");
        fields.createDataProperty("candidate", candidate.isUndefined() ? Js.str("") : Js.str(Ops.toString(candidate)));
        JsValue index = init.get("sdpMLineIndex");
        fields.createDataProperty("sdpMLineIndex", index == Js.NULL || index.isUndefined() ? Js.NULL : Js.num(Ops.toUint16(index)));
        fields.createDataProperty("sdpMid", nullableString(init.get("sdpMid")));
        fields.createDataProperty("usernameFragment", nullableString(init.get("usernameFragment")));
        return fields;
    }

    /** Converts the optional nullable string members. / 선택한 nullable 문자열 멤버를 변환한다.
     * @param value dictionary field / 사전 필드
     * @return converted string or JavaScript null / 변환한 문자열 또는 JavaScript null */
    private static JsValue nullableString(JsValue value) {
        return value == Js.NULL || value.isUndefined() ? Js.NULL : Js.str(Ops.toString(value));
    }

    /** Derives attributes only if the complete candidate is valid. / 후보 전체가 유효할 때만 속성을 파생한다.
     * @param fields private field snapshot / 비공개 필드 스냅샷 */
    private static void derive(JsObject fields) {
        String source = Ops.toString(fields.get("candidate"));
        if (source.length() == 0) {
            return;
        }
        IceCandidate candidate;
        try {
            candidate = IceCandidate.parse(source);
        } catch (IllegalArgumentException invalid) {
            // 생성자에서는 잘못된 후보 원문을 보존하고 파생 속성을 채우지 않는다.
            return;
        }
        String protocol = candidate.getTransport();
        String type = candidate.getType();
        String tcpType = candidate.getTcpType();
        if (candidate.getComponent() > 2 || (!"udp".equals(protocol) && !"tcp".equals(protocol))
                || (!"host".equals(type) && !"srflx".equals(type) && !"prflx".equals(type) && !"relay".equals(type))
                || (tcpType != null && !"active".equals(tcpType) && !"passive".equals(tcpType) && !"so".equals(tcpType))) {
            return;
        }
        fields.createDataProperty("foundation", Js.str(candidate.getFoundation()));
        fields.createDataProperty("component", Js.str(candidate.getComponent() == 1 ? "rtp" : "rtcp"));
        fields.createDataProperty("priority", Js.num(candidate.getPriority()));
        fields.createDataProperty("address", Js.str(candidate.getAddress()));
        fields.createDataProperty("protocol", Js.str(protocol));
        fields.createDataProperty("port", Js.num(candidate.getPort()));
        fields.createDataProperty("type", Js.str(type));
        if (tcpType != null) {
            fields.createDataProperty("tcpType", Js.str(tcpType));
        }
        if (candidate.getRelatedAddress() != null) {
            fields.createDataProperty("relatedAddress", Js.str(candidate.getRelatedAddress()));
        }
        if (candidate.getRelatedPort() >= 0) {
            fields.createDataProperty("relatedPort", Js.num(candidate.getRelatedPort()));
        }
    }

    /** Converts a nullable RTCIceCandidate interface value. / nullable RTCIceCandidate 인터페이스 값을 변환한다.
     * @param value candidate or null / 후보 또는 null
     * @return candidate with its original identity or null / 원래 정체성을 보존한 후보 또는 null */
    static JsValue eventCandidate(JsValue value) {
        if (value.isUndefined() || value == Js.NULL) {
            return Js.NULL;
        }
        return Natives.self(value, CandidateObject.class);
    }

    /** Creates the candidate associated with a local ICE event. / 로컬 ICE 이벤트와 연결된 후보를 만든다.
     * @param text SDP candidate text or empty completion marker / SDP 후보 텍스트 또는 빈 완료 표시
     * @param mid media identifier / 미디어 식별자
     * @param index media line index / 미디어 줄 색인
     * @param fragment ICE username fragment / ICE 사용자 이름 조각
     * @param local optional candidate with discovery metadata / 탐색 메타데이터가 있는 선택 후보
     * @return branded local candidate / 브랜드가 있는 로컬 후보 */
    JsValue wrapLocal(String text, String mid, int index, String fragment, IceCandidate local) {
        return wrap(text, Js.str(mid), Js.num(index), Js.str(fragment), local);
    }

    /** Creates a transport candidate without media section metadata. / 미디어 섹션 메타데이터 없이 전송 후보를 만든다. */
    JsValue forTransport(IceCandidate candidate, String fragment, boolean local) {
        return wrap(candidate.getText(), Js.NULL, Js.NULL, fragment == null ? Js.NULL : Js.str(fragment), local ? candidate : null);
    }

    /** Wraps signaled text and already initialized IDL fields. / 시그널링 문자열과 초기화한 IDL 필드를 감싼다. */
    private JsValue wrap(String text, JsValue mid, JsValue index, JsValue fragment, IceCandidate local) {
        JsObject fields = new JsObject(null);
        fields.createDataProperty("candidate", Js.str(text));
        fields.createDataProperty("sdpMid", mid);
        fields.createDataProperty("sdpMLineIndex", index);
        fields.createDataProperty("usernameFragment", fragment);
        derive(fields);
        if (local != null && local.getDiscoveryUri() != null) {
            fields.createDataProperty("url", Js.str(local.getDiscoveryUri()));
            if ("relay".equals(local.getType())) {
                fields.createDataProperty("relayProtocol", Js.str("udp"));
            }
        }
        return new CandidateObject(prototype, fields);
    }

    /** Makes a fresh dictionary without the parsed attributes. / 파생 속성을 제외한 새 사전을 만든다.
     * @param self branded candidate / 브랜드가 있는 후보
     * @param args unused arguments / 사용하지 않는 인수
     * @return independent RTCIceCandidateInit object / 독립 RTCIceCandidateInit 객체 */
    public JsValue toJson(JsValue self, JsValue[] args) {
        JsObject fields = Natives.self(self, CandidateObject.class).fields;
        JsObject result = realm.newObject();
        result.createDataProperty("candidate", fields.get("candidate"));
        result.createDataProperty("sdpMid", fields.get("sdpMid"));
        result.createDataProperty("sdpMLineIndex", fields.get("sdpMLineIndex"));
        result.createDataProperty("usernameFragment", fields.get("usernameFragment"));
        return result;
    }
}
