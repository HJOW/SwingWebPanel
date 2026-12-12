package org.duckdns.hjow.swingwebpanel.js.host.web;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests the RTCError constructor and Web IDL details. / RTCError 생성자와 Web IDL 오류 정보를 시험한다. */
public final class RtcErrorApiTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public RtcErrorApiTest() {
    }

    /** Checks DOMException inheritance and an error with a source line. / DOMException 상속과 원본 줄을 가진 오류를 확인한다. */
    public void testInheritanceAndSyntaxErrorDetails() {
        WebFixture f = new WebFixture();
        Check.equal("true|true|true|true|OperationError|bad SDP|0|sdp-syntax-error|17|true|true",
                f.js("var e = new RTCError({errorDetail:'sdp-syntax-error',sdpLineNumber:17}, 'bad SDP');"
                        + "[e instanceof RTCError, e instanceof DOMException, e instanceof Error, Object.getPrototypeOf(RTCError)===DOMException,"
                        + "e.name, e.message, e.code, e.errorDetail, e.sdpLineNumber, e.sctpCauseCode === null,"
                        + "e.receivedAlert === null && e.sentAlert === null].join('|')"), "DOMException and WebRTC details");
    }

    /** Applies the integer conversion and rejects invalid constructors and getters. / 정수 변환을 적용하고 잘못된 생성자와 getter를 거부한다. */
    public void testRequiredEnumAndNumberConversions() {
        WebFixture f = new WebFixture();
        Check.equal("4294967295|15|-1|0|undefined",
                f.js("var e = new RTCError({errorDetail:'dtls-failure',receivedAlert:-1,sentAlert:4294967311,"
                        + "sctpCauseCode:4294967295,sdpLineNumber:null});"
                        + "[e.receivedAlert,e.sentAlert,e.sctpCauseCode,e.sdpLineNumber,"
                        + "typeof Object.getOwnPropertyDescriptor(RTCError.prototype,'errorDetail').set].join('|')"), "IDLenum and integer fields");
        Check.equal("TypeError,TypeError,TypeError,TypeError,TypeError",
                f.js("[() => RTCError({errorDetail:'dtls-failure'}), () => new RTCError(), () => new RTCError({}),"
                        + "() => new RTCError({errorDetail:'wrong'}), () => RTCError.prototype.errorDetail]"
                        + ".map(fn=>{try {fn();return 'ok'} catch(e){return e.name}}).join()"), "required and branded error conversion");
    }
}
