package org.duckdns.hjow.swingwebpanel.js.host.web;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests the document's RTCSessionDescription Web IDL interface. / 문서의 RTCSessionDescription Web IDL 인터페이스를 시험한다. */
public final class RtcSessionDescriptionApiTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public RtcSessionDescriptionApiTest() {
    }

    /** Checks the interface brand, readonly attributes and distinct JSON results. / 인터페이스 브랜드와 읽기 전용 속성, 독립 JSON 결과를 검사한다. */
    public void testInterfaceAndSerialization() {
        WebFixture f = new WebFixture();
        Check.equal("function|1|[object RTCSessionDescription]|offer|true|true",
                f.js("var init = {type:'offer', sdp:'v=0\\r\\n'}; var d = new RTCSessionDescription(init);"
                        + "init.type = 'answer'; [typeof RTCSessionDescription, RTCSessionDescription.length, Object.prototype.toString.call(d),"
                        + " d.type, d.sdp === 'v=0\\r\\n', d instanceof RTCSessionDescription].join('|')"), "interface values and original SDP");
        Check.equal("undefined|offer|true|type,sdp",
                f.js("var a = d.toJSON(); var b = d.toJSON(); a.type = 'rollback';"
                        + "[typeof Object.getOwnPropertyDescriptor(RTCSessionDescription.prototype, 'type').set,"
                        + " b.type, a !== b && a !== d, Object.keys(b).join()].join('|')"), "readonly attributes and fresh dictionary");
        Check.equal("{\"type\":\"offer\",\"sdp\":\"v=0\\r\\n\"}", f.js("JSON.stringify(d)"), "JSON serialization preserves the captured description");
    }

    /** Checks the required enum and conversion order and accepts raw SDP text. / 필수 열거형과 변환 순서를 확인하고 원본 SDP 문자열을 허용한다. */
    public void testDescriptionDictionaryConversion() {
        WebFixture f = new WebFixture();
        Check.equal("get sdp;convert sdp;get type;convert type|pranswer|raw",
                f.js("var effects = []; var d = new RTCSessionDescription({"
                        + "get sdp(){effects.push('get sdp');return {toString(){effects.push('convert sdp');return 'raw'}}},"
                        + "get type(){effects.push('get type');return {toString(){effects.push('convert type');return 'pranswer'}}}});"
                        + "[effects.join(';'), d.type, d.sdp].join('|')"), "Web IDL dictionary conversion order");
        Check.equal("|null|unused",
                f.js("[new RTCSessionDescription({type:'answer'}).sdp, new RTCSessionDescription({type:'offer',sdp:null}).sdp,"
                        + "new RTCSessionDescription({type:'rollback',sdp:'unused'}).sdp].join('|')"), "SDP default and DOMString conversion");
    }

    /** Rejects invalid constructors, enum values and forged receivers. / 잘못된 생성자 호출·열거형 값·위조 수신 개체를 거부한다. */
    public void testConstructorAndReceiverChecks() {
        WebFixture f = new WebFixture();
        Check.equal("TypeError,TypeError,TypeError,TypeError,TypeError,TypeError,TypeError",
                f.js("[() => RTCSessionDescription({type:'offer'}), () => new RTCSessionDescription(),"
                        + "() => new RTCSessionDescription(null), () => new RTCSessionDescription({sdp:'v=0'}),"
                        + "() => new RTCSessionDescription({type:'OFFER'}), () => RTCSessionDescription.prototype.toJSON.call({type:'offer'}),"
                        + "() => RTCSessionDescription.prototype.sdp].map(fn => {try {fn();return 'ok'} catch(e){return e.name}}).join()"),
                "required initialization and Web IDL brand checks");
    }
}
