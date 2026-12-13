package org.duckdns.hjow.swingwebpanel.js.host.web;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies branded ICE candidate values in a Window. / Window의 브랜드가 있는 ICE 후보 값을 검증한다. */
public final class RtcIceCandidateApiTest {
    /** Verifies event flags, branding and preservation of the supplied candidate. / 이벤트 플래그, 브랜드, 제공한 후보의 보존을 검증한다. */
    public void testCandidateEventConstructorAndDispatch() {
        WebFixture fixture = new WebFixture();
        try {
            Check.equal("true,true,false,true,true,true,true,turn:local.invalid", fixture.js(
                    "var c=new RTCIceCandidate({sdpMid:'data'}),t=document.createElement('div'),seen;"
                    + "var ev=new RTCPeerConnectionIceEvent('icecandidate',{candidate:c,url:'turn:local.invalid',"
                    + "bubbles:true,composed:true,cancelable:true});"
                    + "t.addEventListener('icecandidate',e=>{seen=e;e.preventDefault()});"
                    + "var accepted=t.dispatchEvent(ev);"
                    + "[seen instanceof Event,seen instanceof RTCPeerConnectionIceEvent,seen.isTrusted,seen.bubbles,seen.composed,"
                    + "!accepted,seen.candidate===c,seen.url].join(',')"), "custom candidate event");
            Check.equal("true,true,true,true", fixture.js("var empty=new RTCPeerConnectionIceEvent('icecandidate');"
                    + "function invalid(f){try{f();return false}catch(e){return e instanceof TypeError}};"
                    + "[empty.candidate===null,empty.url===null,invalid(()=>new RTCPeerConnectionIceEvent('x',{candidate:{}})),"
                    + "invalid(()=>new RTCPeerConnectionIceEvent())].join(',')"), "nullable fields and invalid construction");
        } finally {
            fixture.scripts.dispose();
        }
    }

    /** Checks parsed fields and independent dictionary snapshots. / 해석한 필드 및 독립 사전 스냅샷을 확인한다. */
    public void testCandidateFieldsAndJson() {
        WebFixture fixture = new WebFixture();
        try {
            Check.equal("true,fo,rtp,100,192.0.2.9,udp,5000,relay,198.51.100.1,7000,true,true,true", fixture.js(
                    "var raw='candidate:fo  1 UDP 100 192.0.2.9 5000 typ relay raddr 198.51.100.1 rport 7000';"
                    + "var init={candidate:raw,sdpMid:'data',sdpMLineIndex:65537,usernameFragment:'abc'};"
                    + "var c=new RTCIceCandidate(init);init.candidate='';"
                    + "[c instanceof RTCIceCandidate,c.foundation,c.component,c.priority,c.address,c.protocol,c.port,c.type,"
                    + "c.relatedAddress,c.relatedPort,c.tcpType===null,c.relayProtocol===null,c.url===null].join(',')"), "derived fields");
            Check.equal("true,data,1,abc,true,true", fixture.js("var old=c.toJSON();old.sdpMid='other';var fresh=c.toJSON();"
                    + "[fresh.candidate===raw,fresh.sdpMid,fresh.sdpMLineIndex,fresh.usernameFragment,"
                    + "fresh !== old,Object.keys(fresh).length===4].join(',')"), "original candidate string and fresh dictionary");
            Check.equal("rtcp,passive,null", fixture.js("var t=new RTCIceCandidate({sdpMid:'x',"
                    + "candidate:'candidate:fo 2 tcp 100 2001:db8::1 5000 typ host tcptype passive'});"
                    + "[t.component,t.tcpType,String(t.relatedPort)].join(',')"), "TCP role and absent related port");
        } finally {
            fixture.scripts.dispose();
        }
    }

    /** Retains malformed candidate text and validates the constructor and its brand. / 잘못된 후보 원문을 보존하고 생성자와 브랜드를 검증한다. */
    public void testInvalidAndEmptyCandidateFields() {
        WebFixture fixture = new WebFixture();
        try {
            Check.equal("true,true,true,true,true", fixture.js("var bad=new RTCIceCandidate({sdpMid:'x',candidate:'invalid'});"
                    + "var empty=new RTCIceCandidate({sdpMLineIndex:0});"
                    + "var derived=new RTCIceCandidate({sdpMid:'x',candidate:'candidate:fo 3 udp 1 192.0.2.1 4000 typ host'});"
                    + "Object.prototype.priority=99;"
                    + "[bad.candidate==='invalid',bad.foundation===null,empty.candidate==='',empty.sdpMid===null,"
                    + "derived.priority===null].join(',')"), "empty and invalid derivatives stay null");
            Check.equal("true,true,true,true", fixture.js("function typeError(f){try{f();return false}catch(e){return e instanceof TypeError}};"
                    + "[typeError(()=>new RTCIceCandidate()),typeError(()=>new RTCIceCandidate({sdpMid:null,sdpMLineIndex:null})),"
                    + "typeError(()=>RTCIceCandidate({sdpMid:'x'})),typeError(()=>RTCIceCandidate.prototype.toJSON.call({}))].join(',')"),
                    "constructor and receiver validation");
            Check.equal("true", fixture.js("Object.getOwnPropertyDescriptor(RTCIceCandidate.prototype,'address').set===undefined"),
                    "candidate properties are read-only accessors");
        } finally {
            fixture.scripts.dispose();
        }
    }
}
