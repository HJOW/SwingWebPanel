package org.duckdns.hjow.swingwebpanel.js.host.web;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.dom.DomExceptionObjects;

/** Installs RTCError, a DOMException carrying WebRTC error details. / WebRTC 오류 정보를 담은 DOMException인 RTCError를 설치한다. */
final class RtcErrorApi {
    /** Intrinsic prototype used for the peer's own failures. / 피어 자체 오류에 쓰는 내장 프로토타입. */
    private static final String PROTOTYPE = "%RTCError.prototype%";
    /** The enumerated value for an SDP syntax failure. / SDP 구문 오류의 열거형 값. */
    private static final String SDP_SYNTAX = "sdp-syntax-error";
    /** Values in the constructor's Web IDL enumeration. / 생성자 Web IDL 열거형의 값. */
    private static final String[] DETAILS = { "data-channel-failure", "dtls-failure", "fingerprint-failure", "sctp-failure",
            SDP_SYNTAX, "hardware-encoder-not-available", "hardware-encoder-error" };

    /** A branded DOMException with nullable WebRTC details. / nullable WebRTC 정보를 가진 브랜드 DOMException. */
    private static final class Value extends DomExceptionObjects.Value {
        /** Error detail enumeration value. / 오류 정보 열거형 값. */
        final JsValue detail;
        /** Optional SDP source line. / 선택적인 SDP 원본 줄. */
        final JsValue sdpLine;
        /** Optional SCTP error cause. / 선택적인 SCTP 오류 원인. */
        final JsValue sctpCause;
        /** Optional received DTLS alert. / 선택적인 수신 DTLS 경보. */
        final JsValue received;
        /** Optional sent DTLS alert. / 선택적인 송신 DTLS 경보. */
        final JsValue sent;

        /** Creates a browser operation error and captures the WebRTC details. / 브라우저 작업 오류를 만들고 WebRTC 정보를 확보한다.
         * @param prototype RTCError prototype / RTCError 프로토타입
         * @param message human-readable error / 사람이 읽을 오류 설명
         * @param detail errorDetail enum / errorDetail 열거형
         * @param sdpLine SDP line or null value / SDP 줄 또는 null 값
         * @param sctpCause SCTP cause or null value / SCTP 원인 또는 null 값
         * @param received received alert or null value / 수신 경보 또는 null 값
         * @param sent sent alert or null value / 송신 경보 또는 null 값 */
        Value(JsObject prototype, String message, String detail, JsValue sdpLine, JsValue sctpCause, JsValue received, JsValue sent) {
            super(prototype, "OperationError", message);
            this.detail = Js.str(detail);
            this.sdpLine = sdpLine;
            this.sctpCause = sctpCause;
            this.received = received;
            this.sent = sent;
        }
    }

    /** Creates the installer. / 설치기를 만든다. */
    RtcErrorApi() {
    }

    /** Installs the constructor and its branded getters in a document. / 문서에 생성자와 브랜드를 검사하는 getter를 설치한다.
     * @param realm owning realm / 소유 렐름
     * @param global Window global object / Window 전역 객체 */
    void install(JsRealm realm, JsObject global) {
        JsObject domException = (JsObject) global.get("DOMException");
        Natives.ClassDef type = Natives.defineClass(realm, global, "RTCError", 1, (JsObject) domException.get("prototype"),
                new NativeFunction.Construct() {
                    /** Captures the Web IDL dictionary and optional error message. / Web IDL 사전과 선택 오류 메시지를 확보한다. */
                    public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                        Natives.requireArgs(args, 1, "constructor", "RTCError");
                        if (!(args[0] instanceof JsObject)) { // 비어 있거나 객체가 아닌 초기화에는 필수 정보가 없다.
                            throw JsException.typeError("RTCErrorInit requires an errorDetail");
                        }
                        JsObject init = (JsObject) args[0];
                        String detail = errorDetail(init.get("errorDetail"));
                        JsValue received = number(init.get("receivedAlert"), true);
                        JsValue sctp = number(init.get("sctpCauseCode"), false);
                        JsValue sdp = number(init.get("sdpLineNumber"), false);
                        JsValue sent = number(init.get("sentAlert"), true);
                        JsValue message = Js.arg(args, 1);
                        String text = message == Js.UNDEFINED ? "" : Ops.toString(message);
                        return new Value(Ops.getPrototypeFromConstructor(r, newTarget, r.getIntrinsic(PROTOTYPE)),
                                text, detail, sdp, sctp, received, sent);
                    }
                });
        type.constructor.setPrototypeOf(domException);
        realm.setIntrinsic(PROTOTYPE, type.prototype);
        Natives.getter(realm, type.prototype, "errorDetail", this, "getDetail");
        Natives.getter(realm, type.prototype, "sdpLineNumber", this, "getSdpLine");
        Natives.getter(realm, type.prototype, "sctpCauseCode", this, "getSctpCause");
        Natives.getter(realm, type.prototype, "receivedAlert", this, "getReceived");
        Natives.getter(realm, type.prototype, "sentAlert", this, "getSent");
    }

    /** Creates the branded failure for unusable SDP syntax. / 사용할 수 없는 SDP 구문의 브랜드 오류를 만든다.
     * @param realm error realm / 오류 렐름
     * @param message parser's error text / 파서 오류 텍스트
     * @param line first failing line, numbered from one / 1부터 세는 첫 오류 줄
     * @return RTCError with the syntax error detail / 구문 오류 정보를 가진 RTCError */
    static JsObject syntaxError(JsRealm realm, String message, int line) {
        return new Value(realm.getIntrinsic(PROTOTYPE), message, SDP_SYNTAX, Js.num(line), Js.NULL, Js.NULL, Js.NULL);
    }

    /** Converts a required RTCErrorDetailType member. / 필수 RTCErrorDetailType 멤버를 변환한다.
     * @param value script input / 스크립트 입력
     * @return valid enumeration value / 유효한 열거형 값 */
    private static String errorDetail(JsValue value) {
        String text = Ops.toString(value);
        for (String detail : DETAILS) { // 열거형 값은 대소문자를 구분한다.
            if (detail.equals(text)) {
                return text;
            }
        }
        throw JsException.typeError("Invalid RTCErrorDetailType");
    }

    /** Converts a present Web IDL integer, or uses null for an absent member. / 지정된 Web IDL 정수를 변환하고 생략된 멤버는 null로 둔다.
     * @param value dictionary member / 사전 멤버
     * @param unsigned whether its type is unsigned long / unsigned long 유형인지 여부
     * @return null or a converted number / null 또는 변환한 숫자 */
    private static JsValue number(JsValue value, boolean unsigned) {
        return value == Js.UNDEFINED ? Js.NULL : Js.num(unsigned ? Ops.toUint32(value) : Ops.toInt32(value));
    }

    /** Gets the enumeration on a branded RTCError. / 브랜드가 맞는 RTCError에서 열거형 값을 읽는다.
     * @param self receiver / 수신 객체
     * @param args unused arguments / 사용하지 않는 인수
     * @return error detail / 오류 정보 */
    public JsValue getDetail(JsValue self, JsValue[] args) {
        return Natives.self(self, Value.class).detail;
    }

    /** Gets the SDP error location on a branded RTCError. / 브랜드가 맞는 RTCError에서 SDP 오류 위치를 읽는다.
     * @param self receiver / 수신 객체
     * @param args unused arguments / 사용하지 않는 인수
     * @return line or null / 줄 또는 null */
    public JsValue getSdpLine(JsValue self, JsValue[] args) {
        return Natives.self(self, Value.class).sdpLine;
    }

    /** Gets the SCTP cause on a branded RTCError. / 브랜드가 맞는 RTCError에서 SCTP 원인을 읽는다.
     * @param self receiver / 수신 객체
     * @param args unused arguments / 사용하지 않는 인수
     * @return code or null / 코드 또는 null */
    public JsValue getSctpCause(JsValue self, JsValue[] args) {
        return Natives.self(self, Value.class).sctpCause;
    }

    /** Gets the received alert on a branded RTCError. / 브랜드가 맞는 RTCError에서 수신 경보를 읽는다.
     * @param self receiver / 수신 객체
     * @param args unused arguments / 사용하지 않는 인수
     * @return received alert or null / 수신 경보 또는 null */
    public JsValue getReceived(JsValue self, JsValue[] args) {
        return Natives.self(self, Value.class).received;
    }

    /** Gets the sent alert on a branded RTCError. / 브랜드가 맞는 RTCError에서 송신 경보를 읽는다.
     * @param self receiver / 수신 객체
     * @param args unused arguments / 사용하지 않는 인수
     * @return sent alert or null / 송신 경보 또는 null */
    public JsValue getSent(JsValue self, JsValue[] args) {
        return Natives.self(self, Value.class).sent;
    }
}
