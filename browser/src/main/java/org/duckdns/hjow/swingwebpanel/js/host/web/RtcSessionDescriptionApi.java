package org.duckdns.hjow.swingwebpanel.js.host.web;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Description;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Type;

/** Installs the WebRTC session description interface in a document. / 문서에 WebRTC 세션 설명 인터페이스를 설치한다. */
final class RtcSessionDescriptionApi {
    /** The immutable values captured by the description constructor. / 설명 생성자가 확보한 불변 값. */
    private static final class DescriptionObject extends JsObject {
        /** Signaling description type. / 시그널링 설명 유형. */
        final Type type;
        /** Captured SDP string, including its original line endings. / 원래 줄 구분을 포함해 확보한 SDP 문자열. */
        final String sdp;

        /** Creates a branded description with captured values. / 확보한 값으로 브랜드가 있는 설명을 만든다.
         * @param prototype object prototype / 객체 프로토타입
         * @param type description type / 설명 유형
         * @param sdp original SDP text / 원본 SDP 텍스트 */
        DescriptionObject(JsObject prototype, Type type, String sdp) {
            super(prototype);
            this.type = type;
            this.sdp = sdp;
        }
    }

    /** Realm that owns the interface and its JSON results. / 인터페이스와 JSON 결과를 소유하는 렐름. */
    private final JsRealm realm;
    /** The prototype of session descriptions in this realm. / 렐름의 세션 설명 프로토타입. */
    private JsObject prototype;

    /** Creates the installer. / 설치기를 만든다.
     * @param realm owning realm / 소유 렐름 */
    RtcSessionDescriptionApi(JsRealm realm) {
        this.realm = realm;
    }

    /** Installs the legacy constructor and description members on Window. / Window에 호환 생성자와 설명 멤버를 설치한다.
     * @param global the Window object / Window 객체 */
    void install(JsObject global) {
        prototype = Natives.defineClass(realm, global, "RTCSessionDescription", 1, null, new NativeFunction.Construct() {
            /** Converts the description init dictionary and independently captures its values. / 설명 초기화 사전을 변환하고 값을 독립적으로 확보한다. */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                Natives.requireArgs(args, 1, "constructor", "RTCSessionDescription");
                JsValue value = args[0];
                JsObject proto = Ops.getPrototypeFromConstructor(r, newTarget, prototype);
                if (!(value instanceof JsObject)) { // 비어 있거나 객체가 아닌 초기화에는 필수 type이 없다.
                    throw JsException.typeError("RTCSessionDescriptionInit requires a type");
                }
                JsObject init = (JsObject) value;
                JsValue sdp = init.get("sdp"); // Web IDL 사전 멤버를 이름순으로 읽고 그 자리에서 변환한다.
                String text = sdp == Js.UNDEFINED ? "" : Ops.toString(sdp);
                Type type = descriptionType(init.get("type"));
                return new DescriptionObject(proto, type, text);
            }
        }).prototype;
        Natives.getter(realm, prototype, "type", this, "getType");
        Natives.getter(realm, prototype, "sdp", this, "getSdp");
        Natives.method(realm, prototype, "toJSON", 0, this, "toJson");
    }

    /** Wraps a stored description without calling an overridable script constructor. / 스크립트에서 바꿀 수 있는 생성자를 호출하지 않고 저장한 설명을 감싼다.
     * @param description currently applicable description or null / 현재 적용되는 설명 또는 null
     * @return branded immutable descriptor or JavaScript null / 브랜드가 있는 불변 설명 또는 JavaScript null */
    JsValue wrap(Description description) {
        return description == null ? Js.NULL : new DescriptionObject(prototype, description.getType(), description.getSdp().getText());
    }

    /** Converts an SDP type from JavaScript using the case-sensitive Web IDL enumeration. / JavaScript의 SDP 유형을 대소문자를 구분하는 Web IDL 열거형으로 변환한다.
     * @param value candidate JavaScript value / JavaScript 후보 값
     * @return supported SDP type / 지원하는 SDP 유형 */
    static Type descriptionType(JsValue value) {
        String text = Ops.toString(value);
        for (Type type : Type.values()) { // 열거형에 정확하게 일치하는 문자열을 찾는다.
            if (type.getValue().equals(text)) {
                return type;
            }
        }
        throw JsException.typeError("Invalid RTCSdpType");
    }

    /** Returns the branded object's SDP type. / 브랜드가 맞는 객체의 SDP 유형을 반환한다.
     * @param self receiver / 수신 객체
     * @param args unused arguments / 사용하지 않는 인수
     * @return description type string / 설명 유형 문자열 */
    public JsValue getType(JsValue self, JsValue[] args) {
        return Js.str(Natives.self(self, DescriptionObject.class).type.getValue());
    }

    /** Returns a branded object's original SDP. / 브랜드가 맞는 객체의 원본 SDP를 반환한다.
     * @param self receiver / 수신 객체
     * @param args unused arguments / 사용하지 않는 인수
     * @return original SDP string / 원본 SDP 문자열 */
    public JsValue getSdp(JsValue self, JsValue[] args) {
        return Js.str(Natives.self(self, DescriptionObject.class).sdp);
    }

    /** Returns a fresh object with the two description dictionary members. / 두 설명 사전 멤버를 담은 새 객체를 반환한다.
     * @param self receiver / 수신 객체
     * @param args unused arguments / 사용하지 않는 인수
     * @return independent plain object / 독립된 일반 객체 */
    public JsValue toJson(JsValue self, JsValue[] args) {
        DescriptionObject description = Natives.self(self, DescriptionObject.class);
        JsObject result = realm.newObject();
        result.createDataProperty("type", Js.str(description.type.getValue()));
        result.createDataProperty("sdp", Js.str(description.sdp));
        return result;
    }
}
