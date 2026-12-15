package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.concurrent.TimeUnit;

import org.duckdns.hjow.swingwebpanel.net.rtc.RtcHostTransport;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies public WebRTC data channels on document tasks. / 문서 작업에서 공개 WebRTC 데이터 채널을 검증한다. */
public final class RtcDataChannelApiTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public RtcDataChannelApiTest() {
    }

    /** Checks interface brands, initial options, and close before negotiations. / 인터페이스 브랜드, 초기 옵션과 협상 전 닫힘을 검사한다. */
    public void testChannelOptionsAndBrandedEvents() {
        WebFixture fixture = new WebFixture();
        try {
            Check.equal("function,function,function", fixture.js("[typeof RTCDataChannel,typeof RTCDataChannelEvent,"
                    + "typeof RTCPeerConnection.prototype.createDataChannel].join(',')"), "data channel interface names");
            Check.equal("function,function,function,function", fixture.js("[typeof RTCIceTransport,typeof RTCDtlsTransport,"
                    + "typeof RTCSctpTransport,typeof RTCIceCandidatePair].join(',')"), "transport interface names");
            if (!RtcHostTransport.isDtlsAvailable()) {
                return;
            }
            Check.equal("true,connecting,test,p,false,false,blob,true,true,true", fixture.js("var pc = new RTCPeerConnection();"
                    + "var ch = pc.createDataChannel('test',{protocol:'p',ordered:false});"
                    + "[ch instanceof RTCDataChannel,ch.readyState,ch.label,ch.protocol,ch.ordered,ch.negotiated,"
                    + "ch.binaryType,ch.id===null,ch.maxPacketLifeTime===null,ch.maxRetransmits===null].join(',')"), "initial channel options");
            Check.equal("true", fixture.js("String(pc.sctp===null)"), "no SCTP association exists before data negotiation");
            Check.equal("true,true,true,false", fixture.js("var e=new RTCDataChannelEvent('test',{channel:ch,bubbles:true});"
                    + "[e instanceof Event,e.channel===ch,e.bubbles,e.isTrusted].join(',')"), "constructible untrusted RTCDataChannelEvent");
            Check.equal("true", fixture.js("try {RTCDataChannel.prototype.send.call({},'m');false}catch(e){e instanceof TypeError}"),
                    "wrong method receiver is rejected");
            Check.equal("InvalidStateError", fixture.js("try {ch.send('m');'sent'}catch(e){e.name}"), "connecting send is rejected");
            Check.equal("TypeError", fixture.js("try {pc.createDataChannel('invalid',{negotiated:true});'ok'}catch(e){e.name}"),
                    "externally negotiated channel requires an explicit ID");
            Check.equal("TypeError", fixture.js("try {pc.createDataChannel('invalid',{maxPacketLifeTime:100,maxRetransmits:2});"
                    + "'ok'}catch(e){e.name}"), "partial reliability options are mutually exclusive");
            Check.equal("2,true,true,0", fixture.js("var t=pc.createDataChannel('time',{maxPacketLifeTime:65538.75});"
                    + "var r=pc.createDataChannel('retry',{maxRetransmits:null});"
                    + "[t.maxPacketLifeTime,t.maxRetransmits===null,r.maxPacketLifeTime===null,r.maxRetransmits].join(',')"),
                    "partial reliability dictionary values use unsigned short conversion");
            Check.equal("true", fixture.js("Object.getOwnPropertyDescriptor(RTCDataChannel.prototype,'maxRetransmits').set===undefined"
                    + " && Object.getOwnPropertyDescriptor(RTCDataChannel.prototype,'maxPacketLifeTime').set===undefined"),
                    "both policy properties are read-only");
            Check.equal("arraybuffer,4294967295", fixture.js("ch.binaryType='arraybuffer';ch.bufferedAmountLowThreshold=-1;"
                    + "[ch.binaryType,ch.bufferedAmountLowThreshold].join(',')"), "mutable channel properties use their Web IDL conversions");
            Check.equal("closing", fixture.js("var closeCount=0;ch.onclose=()=>closeCount++;ch.close();ch.readyState"), "closing transition");
            fixture.run();
            Check.equal("closed,1", fixture.js("[ch.readyState,closeCount].join(',')"), "pending channel closes once");
        } finally {
            fixture.scripts.dispose();
        }
    }

    /** Sends data in both directions on ordered timed and unordered retry-limited channels. / 순차 수명 및 비순차 재시도 한도 채널에서 양방향으로 전송한다.
     * @throws Exception if waiting for negotiation is interrupted / 협상 대기가 중단되면 */
    public void testPartialReliabilityPoliciesAndDelivery() throws Exception {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("Optional TLS module is needed for partial reliability data");
        }
        WebFixture f = new WebFixture();
        try {
            f.js("var a=new RTCPeerConnection(),b=new RTCPeerConnection(),peers={},received={},failures=[];"
                    + "var timed=a.createDataChannel('time',{maxPacketLifeTime:'4000'});"
                    + "var retries=b.createDataChannel('retry',{ordered:false,maxRetransmits:0});"
                    + "function onRemote(e){var c=e.channel;peers[c.label]=c;"
                    + "c.binaryType='arraybuffer';c.onmessage=m=>{received[c.label]=new Uint8Array(m.data).join('.');"
                    + "c.send(c.label);};}"
                    + "a.ondatachannel=onRemote;b.ondatachannel=onRemote;"
                    + "timed.onmessage=e=>received.timedReply=e.data;retries.onmessage=e=>received.retryReply=e.data;"
                    + "a.onnegotiationneeded=()=>a.createOffer().then(o=>a.setLocalDescription(o))"
                    + ".then(()=>b.setRemoteDescription(a.localDescription)).then(()=>b.createAnswer())"
                    + ".then(o=>b.setLocalDescription(o)).then(()=>a.setRemoteDescription(b.localDescription))"
                    + ".catch(e=>failures.push(e.name));");
            await(f, "timed.readyState==='open' && retries.readyState==='open' && !!peers.time && !!peers.retry",
                    "partial channels opened in both directions");
            Check.equal("4000,true,true,true,0,false", f.js("[peers.time.maxPacketLifeTime,peers.time.maxRetransmits===null,"
                    + "peers.time.ordered,peers.retry.maxPacketLifeTime===null,peers.retry.maxRetransmits,peers.retry.ordered].join(',')"),
                    "remote wrappers report the DCEP option values");
            f.js("timed.send(new Uint8Array([2,4]));retries.send(new Uint8Array([3,8]));");
            await(f, "!!received.timedReply && !!received.retryReply", "binary sends and text replies arrived");
            Check.equal("2.4,3.8,time,retry", f.js("[received.time,received.retry,received.timedReply,received.retryReply].join(',')"),
                    "both policies carry binary and text");
            f.js("timed.close();retries.close();");
            await(f, "timed.readyState==='closed' && retries.readyState==='closed' && peers.time.readyState==='closed'"
                    + " && peers.retry.readyState==='closed'", "both partial channels closed");
            Check.equal("", f.js("failures.join(',')"), "negotiation reported no error");
        } finally {
            f.scripts.dispose();
        }
    }

    /** Sends trusted string and typed-array events on two real Java 6 peers. / 실제 Java 6 피어 두 개에서 신뢰 문자열·형식화 배열 이벤트를 주고받는다.
     * @throws Exception if waiting for the negotiated path is interrupted / 협상한 경로 대기 중 중단 시 */
    public void testDataChannelMessagesAndGracefulClose() throws Exception {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("Optional TLS module is needed for public RTCDataChannel data");
        }
        WebFixture fixture = new WebFixture();
        try {
            fixture.js("var a=new RTCPeerConnection(),b=new RTCPeerConnection(),remote,flags=[],errors=[],messages=[],low=0;"
                    + "var ch=a.createDataChannel('채널',{protocol:'sample'});"
                    + "ch.binaryType='arraybuffer';ch.onmessage=e=>messages.push(new Uint8Array(e.data).join('.'));"
                    + "ch.onbufferedamountlow=e=>{if(e.isTrusted)low++};"
                    + "b.ondatachannel=e=>{remote=e.channel;flags.push(e instanceof RTCDataChannelEvent,e.isTrusted,remote.readyState);"
                    + "remote.onmessage=m=>{messages.push(m.data,m instanceof MessageEvent,m.isTrusted);"
                    + "remote.send(new Uint8Array([8,9,10,11]).subarray(1,3));}};"
                    + "a.onnegotiationneeded=()=>a.createOffer().then(o=>a.setLocalDescription(o)).then(()=>b.setRemoteDescription(a.localDescription))"
                    + ".then(()=>b.createAnswer()).then(o=>b.setLocalDescription(o)).then(()=>a.setRemoteDescription(b.localDescription))"
                    + ".catch(e=>errors.push(e.name));");
            await(fixture, "ch.readyState==='open' && !!remote && remote.readyState==='open'", "public peers negotiated the data channel");
            Check.equal("true,true,true,true,true,true,true,true", fixture.js("var sctp=a.sctp,dtls=sctp.transport,ice=dtls.iceTransport;"
                    + "var pair=ice.getSelectedCandidatePair();[sctp instanceof RTCSctpTransport,dtls instanceof RTCDtlsTransport,"
                    + "ice instanceof RTCIceTransport,pair instanceof RTCIceCandidatePair,pair.local instanceof RTCIceCandidate,"
                    + "ice.getSelectedCandidatePair()===pair,a.sctp===sctp,a.sctp.transport.iceTransport===ice].join(',')"),
                    "each negotiated layer has its brand and stable identity");
            Check.equal("connected,connected,completed,complete,controlling,rtp,65536,true", fixture.js("[sctp.state,dtls.state,"
                    + "ice.state,ice.gatheringState,ice.role,ice.component,sctp.maxMessageSize,sctp.maxChannels>0].join(',')"),
                    "live layer states, role and negotiated message bounds");
            Check.equal("true,true,true,true,true,true", fixture.js("var local=ice.getLocalParameters(),peer=ice.getRemoteParameters();"
                    + "var cert=dtls.getRemoteCertificates()[0];[ice.getLocalCandidates()[0].port===pair.local.port,"
                    + "ice.getRemoteCandidates()[0].port===pair.remote.port,local.usernameFragment!==peer.usernameFragment,"
                    + "peer.password.length>0,cert instanceof ArrayBuffer,cert!==dtls.getRemoteCertificates()[0]].join(',')"),
                    "candidate lists, peer credentials and isolated DER snapshots");
            Check.equal("true,true,open", fixture.js("flags.join(',')"), "remote channel event was trusted, branded and already open");
            Check.equal("1,1,sample", fixture.js("[ch.id,remote.id,remote.protocol].join(',')"), "same odd ID from DTLS server");
            Check.equal("6", fixture.js("ch.send('한글');ch.bufferedAmount"), "synchronous send accounts for UTF-8 bytes");
            await(fixture, "messages.length===4 && low===1", "both directions and buffer notification");
            Check.equal("한글,true,true,9.10", fixture.js("messages.join(',')"), "string and typed array view arrived");
            fixture.js("remote.onmessage=e=>{if(e.data instanceof Blob)e.data.arrayBuffer().then(x=>messages.push(new Uint8Array(x).join('.')))};"
                    + "ch.send(new Blob([new Uint8Array([3,7])]));");
            await(fixture, "messages.length===5", "Blob send and default Blob receive");
            Check.equal("3.7", fixture.js("messages[4]"), "Blob bytes arrived");
            Check.equal("closing", fixture.js("ch.close();ch.readyState"), "close state before reset");
            await(fixture, "ch.readyState==='closed' && remote.readyState==='closed'", "both channel directions reset");
            Check.equal("connected,connected", fixture.js("[a.connectionState,b.connectionState].join(',')"),
                    "closing the channel did not close the peers");
            Check.equal("", fixture.js("errors.join(',')"), "negotiation did not report errors");
            fixture.js("var finalStates=[];sctp.onstatechange=()=>finalStates.push(sctp.state);"
                    + "dtls.onstatechange=()=>finalStates.push(dtls.state);ice.onstatechange=()=>finalStates.push(ice.state);a.close()");
            fixture.run();
            Check.equal("closed,closed,closed,true,true,closed,closed,closed", fixture.js("[sctp.state,dtls.state,ice.state,"
                    + "ice.getSelectedCandidatePair()===null,dtls.getRemoteCertificates().length===1].concat(finalStates).join(',')"),
                    "closing publishes each layer's final state and preserves the authenticated certificate snapshot");
        } finally {
            fixture.scripts.dispose();
        }
    }

    /** Replaces ICE credentials via either public restart entry point. / 두 공개 재시작 진입점에서 ICE 인증 정보를 교체한다.
     * @throws Exception if waiting for the UDP path is interrupted / UDP 경로 대기가 중단되면 */
    public void testPublicRestartAndNewChannelOnReplacementPath() throws Exception {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("Optional TLS module is needed for ICE restart");
        }
        WebFixture f = new WebFixture();
        try {
            f.js("var a=new RTCPeerConnection(),b=new RTCPeerConnection(),c=a.createDataChannel('first'),r,err=[],replies=[];"
                    + "function handshake(offer){return a.setLocalDescription(offer).then(()=>b.setRemoteDescription(a.localDescription))"
                    + ".then(()=>b.createAnswer()).then(answer=>b.setLocalDescription(answer)).then(()=>a.setRemoteDescription(b.localDescription));}"
                    + "function ufrag(d){return d.sdp.match(/a=ice-ufrag:([^\\r\\n]+)/)[1]}"
                    + "a.onnegotiationneeded=()=>a.createOffer().then(handshake).catch(e=>err.push(e.name));"
                    + "b.ondatachannel=e=>{r=e.channel;r.onmessage=m=>r.send('reply '+m.data);};");
            await(f, "c.readyState==='open' && !!r", "initial data channel connected");
            Check.equal("true", f.js("var first=a.currentLocalDescription, oldRemote=r, initialSctp=a.sctp;"
                    + "typeof a.restartIce==='function'"),
                    "restartIce is exposed");
            f.js("var newCred=false; a.createOffer({iceRestart:true}).then(o=>{newCred=ufrag(o)!==ufrag(first);"
                    + "return a.setLocalDescription(o)}).then(()=>a.setLocalDescription({type:'rollback'})).catch(e=>err.push(e.name));");
            await(f, "newCred && a.signalingState==='stable'", "per-offer restart generated fresh credentials and rolled back");
            Check.equal("true", f.js("c.readyState==='open' && ufrag(first)===ufrag(a.currentLocalDescription)"),
                    "rollback preserved the selected data channel and credentials");
            f.js("var second=null; a.restartIce();");
            await(f, "ufrag(first)!==ufrag(a.currentLocalDescription) && a.connectionState==='connected'"
                    + " && b.connectionState==='connected' && c.readyState==='closed' && oldRemote.readyState==='closed'",
                    "restartIce selected a newly authenticated SCTP path");
            Check.equal("true,closed", f.js("[a.sctp!==initialSctp,initialSctp.state].join(',')"),
                    "a replacement ICE socket exposes its new association and closes the previous view");
            f.js("second=a.createDataChannel('second');second.onopen=()=>second.send('restart');"
                    + "second.onmessage=e=>replies.push(e.data);");
            await(f, "replies.length===1", "new channel carried data after restart");
            Check.equal("reply restart", f.js("replies[0]"), "application data on the fresh context");
            Check.equal("", f.js("err.join(',')"), "restart has no description error");
        } finally {
            f.scripts.dispose();
        }
    }

    /** Runs document tasks until a condition is true or the real UDP deadline expires. / 조건이 참이거나 실제 UDP 기한에 도달할 때까지 문서 작업을 실행한다.
     * @param fixture page fixture / 페이지 시험 환경
     * @param condition script expression / 스크립트 식
     * @param detail expected behavior / 기대 동작
     * @throws InterruptedException if waiting was interrupted / 대기가 중단되면 */
    private static void await(WebFixture fixture, String condition, String detail) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
        // 실제 UDP 처리 시간과 수동 문서 시계를 함께 진행한다.
        while (!"true".equals(fixture.js(condition)) && System.nanoTime() < deadline) {
            fixture.advance(25);
            Thread.sleep(10);
        }
        Check.equal("true", fixture.js(condition), detail);
    }
}
