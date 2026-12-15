package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.net.rtc.IceCandidate;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcHostTransport;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunAddress;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage;
import org.duckdns.hjow.swingwebpanel.net.rtc.stun.StunMessage.MessageClass;
import org.duckdns.hjow.swingwebpanel.net.rtc.turn.TurnTestServer;
import org.duckdns.hjow.swingwebpanel.testing.AssertionFailure;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks the public peer interface and disabled video behavior. / 공개 피어 인터페이스와 비디오 비활성 동작을 확인한다. */
public final class RtcPeerConnectionApiTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public RtcPeerConnectionApiTest() {
    }

    /** Checks empty sender/receiver state, direction changes and inactive SDP after stop. /
     * 비어 있는 송수신기 상태, 방향 변경, 중지 후 비활성 SDP를 확인한다. */
    public void testAddTransceiverCreatesStableMediaAndDirections() throws Exception {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("Optional TLS module is needed for transceivers");
        }
        WebFixture fixture = new WebFixture();
        try {
            Check.equal("true,true,true,true,true,audio,true,recvonly,true", fixture.js(
                    "var peer=new RTCPeerConnection(),t=peer.addTransceiver('audio',{direction:'recvonly'});"
                    + "[t instanceof RTCRtpTransceiver,t.sender.track===null,t.mid===null,peer.getTransceivers()[0]===t,"
                    + "peer.getReceivers()[0]===t.receiver,t.receiver.track.kind,t.receiver.track.muted,t.direction,t.currentDirection===null].join(',')"),
                    "pre-negotiation transceiver, sender and muted receiver");
            fixture.js("var offer='';peer.createOffer().then(o=>offer=o.sdp)");
            waitFor(fixture, "offer.includes('m=audio')&&offer.includes('a=recvonly')");
            fixture.js("t.direction='sendonly';offer='';peer.createOffer().then(o=>offer=o.sdp)");
            waitFor(fixture, "offer.includes('m=audio')&&offer.includes('a=sendonly')");
            Check.equal("TypeError,NotSupportedError,NotSupportedError", fixture.js("var errors=[];"
                    + "try{t.direction='bad'}catch(e){errors.push(e.name)};"
                    + "try{peer.addTransceiver('audio')}catch(e){errors.push(e.name)};"
                    + "try{peer.addTransceiver('video')}catch(e){errors.push(e.name)};errors.join(',')"), "invalid direction and unavailable media sections");
            Check.equal("stopped,true,ended", fixture.js("t.stop();t.stop();[t.direction,t.currentDirection===null,t.receiver.track.readyState].join(',')"),
                    "stopping is idempotent and stops the receiver immediately");
            fixture.js("offer='';peer.createOffer().then(o=>offer=o.sdp)");
            waitFor(fixture, "offer.includes('m=audio')&&offer.includes('a=inactive')");
        } finally {
            fixture.scripts.dispose();
        }
    }

    /** Validates TURN URLs and credentials in the public constructor. / 공개 생성자에서 TURN URL과 인증 정보를 검증한다. */
    public void testInvalidTurnConfiguration() {
        WebFixture fixture = new WebFixture();
        try {
            Check.equal("InvalidAccessError,SyntaxError,NotSupportedError,TypeError", fixture.js(
                    "function rtcError(config){try{var peer=new RTCPeerConnection(config);peer.close();return 'ok'}"
                    + "catch(e){return e.name}};"
                    + "[rtcError({iceServers:[{urls:'turn:relay.invalid'}]}),"
                    + "rtcError({iceServers:[{urls:'turn:relay.invalid?transport=other',username:'u',credential:'p'}]}),"
                    + "rtcError({iceServers:[{urls:'turn:relay.invalid?transport=tcp',username:'u',credential:'p'}]}),"
                    + "rtcError({iceTransportPolicy:'unknown'})].join(',')"), "public configuration errors");
        } finally {
            fixture.scripts.dispose();
        }
    }

    /** Sends a public data channel message through an authenticated configured relay. / 공개 데이터 채널 메시지를 인증한 설정 릴레이로 보낸다.
     * @throws Exception when local networking or negotiation fails / 로컬 네트워크 또는 협상이 실패할 때 */
    public void testPublicRelayConfigurationAndData() throws Exception {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("The optional TLS module is needed for a public peer");
        }
        WebFixture fixture = new WebFixture();
        TurnTestServer rejecting = null;
        TurnTestServer accepting = null;
        try {
            String host = hostAddress(fixture);
            InetAddress address = InetAddress.getByName(host);
            rejecting = new TurnTestServer(address);
            accepting = new TurnTestServer(address);
            String wrong = "turn:" + host + ":" + rejecting.address().getPort();
            String right = "turn:" + host + ":" + accepting.address().getPort() + "?transport=udp";
            fixture.js("var a=new RTCPeerConnection({iceTransportPolicy:'relay',iceServers:"
                    + "[{urls:'" + wrong + "',username:'user',credential:'wrong'},"
                    + "{urls:['" + right + "'],username:'user',credential:'pass'}]});"
                    + "var b=new RTCPeerConnection(),ch=a.createDataChannel('relay'),received='',problem='',relayEvent;"
                    + "a.onicecandidate=e=>{if(e.candidate&&e.candidate.candidate)relayEvent=e};"
                    + "b.ondatachannel=e=>e.channel.onmessage=m=>received=m.data;"
                    + "a.createOffer().then(o=>a.setLocalDescription(o)).then(()=>b.setRemoteDescription(a.localDescription))"
                    + ".then(()=>b.setLocalDescription()).then(()=>a.setRemoteDescription(b.localDescription)).catch(e=>problem=e.name);");
            try {
                waitFor(fixture, "ch.readyState==='open' || problem!==''");
            } catch (AssertionFailure timeout) {
                throw new AssertionError(fixture.js("[a.signalingState,a.iceGatheringState,a.iceConnectionState,a.connectionState,"
                        + "b.signalingState,b.iceConnectionState,b.connectionState,problem].join(' | ')"));
            }
            Check.equal("", fixture.js("problem"), "relay-only negotiation succeeds");
            Check.isTrue(rejecting.rejectedAuthentication(), "the constructor's first credentials were rejected");
            String candidate = fixture.js("a.localDescription.sdp.split('\\r\\n').filter(x=>x.startsWith('a=candidate:')).join('\\n')");
            Check.equal(accepting.relayed(), IceCandidate.parse(candidate).getEndpoint(), "the public SDP advertises only the successful relay");
            Check.equal(null, IceCandidate.parse(candidate).getRelatedAddress(), "the public SDP hides the related address");
            Check.equal(right + "," + right + ",udp,true", fixture.js("[relayEvent.url,relayEvent.candidate.url,"
                    + "relayEvent.candidate.relayProtocol,relayEvent.isTrusted].join(',')"), "TURN event retains its discovery URI");
            fixture.js("ch.send('TURN')");
            waitFor(fixture, "received==='TURN'");
            InetSocketAddress oldAllocation = accepting.latestAllocation();
            fixture.js("var restart='';a.createOffer({iceRestart:true}).then(o=>restart=o.sdp)");
            waitFor(fixture, "restart.length>0");
            Check.isFalse(oldAllocation.equals(accepting.latestAllocation()), "public ICE restart allocates on a fresh socket");
            Check.equal("true", fixture.js("restart.includes('typ relay')&&!restart.includes('typ host')"
                    + "&&restart.match(/a=ice-ufrag:[^\\r]+/)[0]!==a.localDescription.sdp.match(/a=ice-ufrag:[^\\r]+/)[0]"),
                    "public ICE restart retains relay policy with new ICE credentials");
            fixture.js("a.close();b.close()");
            Check.isTrue(accepting.awaitDeletion(), "public close releases the TURN allocation");
        } finally {
            fixture.scripts.dispose();
            if (accepting != null) {
                accepting.close();
            }
            if (rejecting != null) {
                rejecting.close();
            }
        }
    }

    /** Checks local candidates and completion for ordinary, restarted and discarded descriptions. / 일반·재시작·폐기 설명의 로컬 후보와 완료를 검사한다.
     * @throws Exception if document tasks do not complete / 문서 작업이 완료되지 않는 경우 */
    public void testCandidateEventsAndGenerationLifetime() throws Exception {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("The optional TLS module is needed for a public peer");
        }
        WebFixture fixture = new WebFixture();
        try {
            fixture.js("var p=new RTCPeerConnection(),events=[];p.onicecandidate=e=>events.push(e);p.setLocalDescription()");
            waitFor(fixture, "events.length===3");
            Check.equal("true,true,true,0,true,true", fixture.js("[events.every(e=>e instanceof RTCPeerConnectionIceEvent&&e.isTrusted),"
                    + "events[0].candidate.type==='host',events[0].candidate instanceof RTCIceCandidate,events[0].candidate.sdpMLineIndex,"
                    + "events[1].candidate.candidate==='',events[2].candidate===null].join(',')"), "host candidate, end marker and null");
            fixture.js("var reapplied=false;p.setLocalDescription({type:'rollback'}).then(()=>p.setLocalDescription()).then(()=>reapplied=true)");
            waitFor(fixture, "reapplied");
            fixture.run();
            Check.equal("3", fixture.js("events.length"), "same ICE generation is not reported twice");
            fixture.js("p.setLocalDescription({type:'rollback'}).then(()=>p.createOffer({iceRestart:true})).then(o=>p.setLocalDescription(o))");
            waitFor(fixture, "events.length===6");
            Check.equal("true,true", fixture.js("[events[0].candidate.usernameFragment!==events[3].candidate.usernameFragment,"
                    + "events[5].candidate===null].join(',')"), "restart has a distinct generation and completion");
            fixture.js("var q=new RTCPeerConnection(),afterClose=0;q.onicecandidate=()=>{afterClose++;q.close()};q.setLocalDescription();"
                    + "var r=new RTCPeerConnection(),rolled=0;r.onicecandidate=()=>{rolled++;r.setLocalDescription({type:'rollback'})};"
                    + "r.setLocalDescription();");
            waitFor(fixture, "afterClose===1&&rolled===1&&r.signalingState==='stable'");
            fixture.run();
            Check.equal("1,1", fixture.js("[afterClose,rolled].join(',')"), "close and rollback suppress pending completion notifications");
        } finally {
            fixture.scripts.dispose();
        }
    }

    /** Negotiates candidate-free descriptions and adds candidates from public events. / 후보 없는 설명을 협상하고 공개 이벤트의 후보를 추가한다.
     * @throws Exception if document tasks or real UDP fail / 문서 작업 또는 실제 UDP에 실패할 때 */
    public void testPublicTrickleCandidatesAndData() throws Exception {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("The optional TLS module is needed for a public peer");
        }
        WebFixture fixture = new WebFixture();
        try {
            Check.equal("true", fixture.js("var a=new RTCPeerConnection(),b=new RTCPeerConnection(),errors=[];"
                    + "a.addIceCandidate(null).catch(e=>errors.push(e.name));a.canTrickleIceCandidates===null"), "unknown remote Trickle state");
            fixture.run();
            fixture.js("var left=[],right=[],signaled=false,received='',problem='';"
                    + "a.onicecandidate=e=>{if(e.candidate)left.push(e.candidate)};"
                    + "b.onicecandidate=e=>{if(e.candidate)right.push(e.candidate)};"
                    + "var ch=a.createDataChannel('trickle');b.ondatachannel=e=>e.channel.onmessage=m=>received=m.data;"
                    + "function strip(d){return {type:d.type,sdp:d.sdp.split('\\r\\n').filter("
                    + "s=>!s.startsWith('a=candidate:')&&s!=='a=end-of-candidates').join('\\r\\n')}};"
                    + "a.setLocalDescription().then(()=>b.setRemoteDescription(strip(a.localDescription)))"
                    + ".then(()=>b.setLocalDescription()).then(()=>a.setRemoteDescription(strip(b.localDescription)))"
                    + ".then(()=>signaled=true).catch(e=>problem=e.name);");
            waitFor(fixture, "signaled&&left.length===2&&right.length===2");
            Check.equal("true,true,checking,checking", fixture.js("[a.canTrickleIceCandidates,b.canTrickleIceCandidates,"
                    + "a.iceConnectionState,b.iceConnectionState].join(',')"), "both peers wait with empty ICE checklists");
            fixture.js("var added=false;"
                    + "a.addIceCandidate({candidate:right[0].candidate}).catch(e=>errors.push(e.name))"
                    + ".then(()=>a.addIceCandidate({candidate:right[0].candidate,sdpMid:'missing'}).catch(e=>errors.push(e.name)))"
                    + ".then(()=>a.addIceCandidate(right[0])).then(()=>a.addIceCandidate(right[0])).then(()=>a.addIceCandidate(null))"
                    + ".then(()=>added=true).catch(e=>problem=e.name);"
                    + "b.addIceCandidate(left[0].toJSON()).then(()=>b.addIceCandidate(left[1])).catch(e=>problem=e.name);");
            waitFor(fixture, "(added&&ch.readyState==='open')||problem!==''");
            Check.equal("", fixture.js("problem"), "trickled candidates establish the channel");
            Check.equal("InvalidStateError,TypeError,OperationError", fixture.js("errors.join(',')"), "promise errors preserve negotiation");
            Check.equal("1,true,true", fixture.js("[(a.remoteDescription.sdp.match(/a=candidate:/g)||[]).length,"
                    + "a.remoteDescription.sdp.includes('a=end-of-candidates'),b.remoteDescription.sdp.includes('a=end-of-candidates')].join(',')"),
                    "both completion markers are stored and duplicate candidates are coalesced");
            fixture.js("ch.send('trickle')");
            waitFor(fixture, "received==='trickle'");
        } finally {
            fixture.scripts.dispose();
        }
    }

    /** Checks branded access, missing optional modules and Promise-based signaling. / 브랜드 검사, 선택 모듈 누락 및 프라미스 기반 시그널링을 검사한다. */
    public void testOptionalVideoAndPeerLifecycle() {
        WebFixture fixture = new WebFixture();
        try {
            Check.equal("function,true", fixture.js("[typeof RTCPeerConnection,typeof RTCTrackEvent==='function'].join(',')"),
                    "Window's RTC interfaces are present");
            Check.equal("true", fixture.js("try{RTCPeerConnection.prototype.createOffer.call({}); false}catch(e){e instanceof TypeError}"),
                    "public method detects a non-peer receiver");
            if (!RtcHostTransport.isDtlsAvailable()) {
                Check.equal("NotSupportedError", fixture.js("try {new RTCPeerConnection();'created'}catch(e){e.name}"),
                        "peer does not open without the TLS module");
                return;
            }
            Check.equal("true,new,stable,0", fixture.js("var p=new RTCPeerConnection(),value='';"
                    + "[p instanceof EventTarget,p.connectionState,p.signalingState,p.getReceivers().length].join(',')"),
                    "new peer starts without a remote track");
            fixture.js("p.createOffer({offerToReceiveVideo:true}).catch(e=>value=e.name)");
            fixture.run();
            Check.equal("NotSupportedError", fixture.js("value"), "video cannot be negotiated with its module disabled");
            fixture.js("p.createOffer().then(o=>p.setLocalDescription(o))");
            fixture.run();
            Check.equal("have-local-offer,true,true,new", fixture.js("[p.signalingState,p.localDescription instanceof RTCSessionDescription,"
                    + "p.pendingLocalDescription.sdp.indexOf('webrtc-datachannel')>=0,p.connectionState].join(',')"),
                    "data-only description and pending preview");
            Check.equal("closed,closed,closed", fixture.js("p.close();[p.signalingState,p.connectionState,p.iceConnectionState].join(',')"),
                    "close releases the candidate and stops tasks");
        } finally {
            fixture.scripts.dispose();
        }
    }

    /** Tests configured STUN servers, duplicate mappings and a new generation on a live document. / 실제 문서의 설정 STUN 서버, 중복 매핑과 새 세대를 검증한다.
     * @throws Exception on fixture or network failure / 시험 장치 또는 네트워크 실패 시 */
    public void testConfiguredStunGatheringAndRestart() throws Exception {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("The optional TLS module is needed for a public peer");
        }
        WebFixture fixture = new WebFixture();
        DatagramSocket primary = new DatagramSocket(0);
        DatagramSocket duplicate = new DatagramSocket(0);
        try {
            String host = hostAddress(fixture);
            fixture.js("var p=new RTCPeerConnection({iceServers:[{urls:['stun:" + host + ":" + primary.getLocalPort()
                    + "','stun:" + host + ":" + duplicate.getLocalPort() + "']}]});"
                    + "var first='',next='',tick=false; p.setLocalDescription().then(()=>first=p.localDescription.sdp);"
                    + "setTimeout(()=>tick=true,0);");
            fixture.run();
            DatagramPacket initial = receive(primary);
            Check.equal("true,gathering,0", fixture.js("[tick,p.iceGatheringState,first.length].join(',')"),
                    "an ordinary document timer runs during STUN collection");
            reply(primary, initial, 41000);
            DatagramPacket second = receive(duplicate);
            Check.equal(initial.getSocketAddress(), second.getSocketAddress(), "both servers observe the same base endpoint");
            reply(duplicate, second, 41000);
            waitFor(fixture, "first.length>0");
            Check.equal("1,complete", fixture.js("[(first.match(/typ srflx/g)||[]).length,p.iceGatheringState].join(',')"),
                    "duplicate mapped endpoint appears once in complete SDP");
            Check.isTrue(fixture.js("first").contains("192.0.2.37 41000 typ srflx raddr " + host
                    + " rport " + initial.getPort()), "SDP has the mapped address and actual base port");
            fixture.js("p.setLocalDescription({type:'rollback'}).then(()=>p.createOffer({iceRestart:true})).then(o=>next=o.sdp);");
            fixture.run();
            DatagramPacket restart = receive(primary);
            Check.isTrue(restart.getPort() != initial.getPort(), "restart gathers using a fresh socket port");
            reply(primary, restart, 41001);
            reply(duplicate, receive(duplicate), 41001);
            waitFor(fixture, "next.length>0");
            Check.isTrue(fixture.js("next").contains("192.0.2.37 41001 typ srflx"), "the new generation includes its newly gathered mapping");
            Check.equal("true", fixture.js("first.match(/a=ice-ufrag:[^\\r]+/)[0]!==next.match(/a=ice-ufrag:[^\\r]+/)[0]"),
                    "new mapping is associated with new ICE credentials");
        } finally {
            fixture.scripts.dispose();
            primary.close();
            duplicate.close();
        }
    }

    /** Uses the base candidate after timeout and releases a pending socket on close. / 시간 초과 뒤 기반 후보를 사용하고 닫을 때 대기 소켓을 해제한다.
     * @throws Exception on fixture or network failure / 시험 장치 또는 네트워크 실패 시 */
    public void testSilentStunServerAndClose() throws Exception {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("The optional TLS module is needed for a public peer");
        }
        WebFixture fixture = new WebFixture();
        DatagramSocket silent = new DatagramSocket(0);
        try {
            String url = "'stun:" + hostAddress(fixture) + ":" + silent.getLocalPort() + "'";
            fixture.js("var p=new RTCPeerConnection({iceServers:[{urls:" + url + "}]});"
                    + "var answer='';p.createOffer().then(o=>answer=o.sdp);");
            fixture.run();
            receive(silent);
            waitFor(fixture, "answer.length>0");
            Check.equal("true", fixture.js("answer.includes('typ host')&&!answer.includes('typ srflx')"),
                    "a silent server leaves the base candidate usable");
            fixture.js("var q=new RTCPeerConnection({iceServers:[{urls:" + url + "}]});"
                    + "var delivered=false; q.createOffer().then(()=>delivered=true);");
            fixture.run();
            DatagramPacket packet;
            do { // 먼저 끝난 세대의 수신 큐에 남은 재전송을 버린다.
                packet = receive(silent);
            } while (fixture.js("answer").contains(" " + packet.getPort() + " typ host"));
            fixture.js("q.close()");
            DatagramSocket rebound = new DatagramSocket(packet.getSocketAddress());
            rebound.close();
            fixture.advance(100);
            Check.equal("false", fixture.js("delivered"), "a closed peer abandons the pending description");
        } finally {
            fixture.scripts.dispose();
            silent.close();
        }
    }

    /** Determines which local host address the document will use. / 문서가 사용할 로컬 호스트 주소를 알아낸다.
     * @param fixture test document / 시험 문서
     * @return numeric local address suitable for the local STUN server / 로컬 STUN 서버에 쓸 숫자 주소 */
    private static String hostAddress(WebFixture fixture) {
        fixture.js("var probePeer=new RTCPeerConnection();var probe='';probePeer.createOffer().then("
                + "o=>{probe=o.sdp.split('\\r\\n').find(line=>line.startsWith('a=candidate:'));probePeer.close();});");
        fixture.run();
        return IceCandidate.parse(fixture.js("probe")).getAddress();
    }

    /** Waits for a document condition while UDP work proceeds independently. / UDP 작업이 별도로 실행되는 동안 문서 조건을 기다린다.
     * @param fixture test document / 시험 문서
     * @param condition JavaScript success expression / 성공을 나타내는 JavaScript 식
     * @throws InterruptedException if the runner was interrupted / 실행 스레드가 중단되면 */
    private static void waitFor(WebFixture fixture, String condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(7);
        while (!"true".equals(fixture.js(condition)) && deadline - System.nanoTime() > 0) { // 수동 문서 시계와 실제 UDP 스레드를 함께 진행한다.
            fixture.advance(25);
            Thread.sleep(10);
        }
        Check.equal("true", fixture.js(condition), "asynchronous ICE condition: " + condition);
    }

    /** Waits for one bare STUN Binding request from a candidate socket. / 후보 소켓의 STUN Binding 요청 하나를 기다린다.
     * @param socket fixture server socket / 시험용 서버 소켓
     * @return received datagram with the observed endpoint / 관측 끝점이 포함된 수신 데이터그램
     * @throws IOException on an unavailable request / 요청을 읽을 수 없을 때 */
    private static DatagramPacket receive(DatagramSocket socket) throws IOException {
        socket.setSoTimeout(3000);
        byte[] wire = new byte[1024];
        DatagramPacket packet = new DatagramPacket(wire, wire.length);
        socket.receive(packet);
        return packet;
    }

    /** Answers a Binding probe with a fixed documentation address and a chosen port. / 고정 문서용 주소와 선택 포트로 Binding 조회에 응답한다.
     * @param socket fixture server socket / 시험용 서버 소켓
     * @param received request with its actual source / 실제 출처를 담은 요청
     * @param port mapped port / 매핑 포트
     * @throws IOException on test response failure / 시험 응답 실패 시 */
    private static void reply(DatagramSocket socket, DatagramPacket received, int port) throws IOException {
        StunMessage request = StunMessage.parse(received.getData(), received.getOffset(), received.getLength());
        Check.equal(MessageClass.REQUEST, request.getMessageClass(), "Binding request");
        Check.equal(0, request.getAttributes().size(), "bare Binding request");
        byte[] id = request.getTransactionId();
        byte[] response = new StunMessage.Builder(StunMessage.BINDING, MessageClass.SUCCESS_RESPONSE, id)
                .add(StunAddress.XOR_MAPPED_ADDRESS, StunAddress.encodeXor(new InetSocketAddress("192.0.2.37", port), id)).encode();
        socket.send(new DatagramPacket(response, response.length, received.getSocketAddress()));
    }
}
