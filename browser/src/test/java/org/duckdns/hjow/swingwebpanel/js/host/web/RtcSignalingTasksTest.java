package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.net.DatagramSocket;
import java.net.InetAddress;
import java.security.SecureRandom;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.EventListener;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoProvider;
import org.duckdns.hjow.swingwebpanel.net.rtc.IceHostConnection;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcDataSdpWriter;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcDataSdp;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcHostTransport;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.State;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Type;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks description task, event and Promise order in a real script realm. / 실제 스크립트 렐름에서 설명 작업과 이벤트·프라미스 순서를 확인한다. */
public final class RtcSignalingTasksTest {
    /** Remote peer's test parameters. / 원격 피어의 시험 매개변수. */
    private static final RtcDataSdpWriter REMOTE = writer(2, "far2");
    /** Remote peer's test offer. / 원격 피어의 시험 제안. */
    private static final String REMOTE_OFFER = REMOTE.createOffer(1);
    /** Remote peer's test answer to a single-section operation. / 단일 섹션 작업에 대한 원격 피어의 시험 응답. */
    private static final String REMOTE_ANSWER = REMOTE_OFFER.replace("setup:actpass", "setup:active");

    /** Bundles a real document, signaling events and a manually advanced document clock. / 실제 문서와 시그널링 이벤트, 수동으로 진행하는 문서 시계를 묶는다. */
    private static final class PeerFixture {
        /** Page and controllable scheduler. / 페이지와 제어 가능한 스케줄러. */
        final WebFixture web = new WebFixture();
        /** Document-owned signaling events. / 문서 소유의 시그널링 이벤트. */
        final EventTarget peer = new EventTarget() { };
        /** Chain under test. / 시험할 체인. */
        final RtcSignalingTasks tasks;

        /** Records every trusted signaling state event in the page log. / 모든 신뢰 시그널링 상태 이벤트를 페이지 로그에 기록한다. */
        PeerFixture() {
            this(null);
        }

        /** Connects the optional transport and records state events in the page log. / 선택 전송을 연결하고 상태 이벤트를 페이지 로그에 기록한다.
         * @param transport actual local peer transport or null / 실제 로컬 피어 전송 또는 null */
        PeerFixture(RtcHostTransport transport) {
            tasks = transport == null ? new RtcSignalingTasks(web.scripts, peer, writer(1, "near1")) : new RtcSignalingTasks(web.scripts, peer, transport);
            web.js("window.log = []");
            peer.addEventListener("signalingstatechange", new EventListener() {
                /** Records the updated state. / 변경된 상태를 기록한다. */
                public void handleEvent(Event event) {
                    Check.isTrue(event.isTrusted(), "event is trusted");
                    Check.equal(peer, event.getTarget(), "peer is the event target");
                    web.scripts.getRealm().getGlobalObject().defineData("eventState", Js.str(tasks.getState().getValue()), true, true, true);
                    web.js("log.push(eventState)");
                }
            });
        }

        /** Submits a description from a document task and names its Promise for script assertions. / 문서 작업에서 설명을 제출하고 스크립트 검증용 프라미스 이름을 지정한다.
         * @param name Promise property name / 프라미스 속성 이름
         * @param remote sets remote description if true / 원격 설명 설정 여부
         * @param type description type / 설명 유형
         * @param text original description / 설명 원문 */
        void submit(final String name, final boolean remote, final Type type, final String text) {
            web.scripts.runTask(new Runnable() {
                /** Places the returned Promise on the page global. / 반환된 프라미스를 페이지 전역 객체에 둔다. */
                public void run() {
                    web.scripts.getRealm().getGlobalObject().createDataProperty(name, tasks.setDescription(remote, type, text));
                }
            });
        }

        /** Requests a generated description on the page. / 페이지에서 생성한 설명을 요청한다.
         * @param name global Promise property / 전역 프라미스 속성
         * @param type offer or answer / 제안 또는 응답 */
        void create(final String name, final Type type) {
            web.scripts.runTask(new Runnable() {
                /** Stores the generated description promise. / 생성할 설명의 프라미스를 저장한다. */
                public void run() {
                    web.scripts.getRealm().getGlobalObject().createDataProperty(name, tasks.createDescription(type));
                }
            });
        }
    }

    /** Creates the test suite. / 시험 모음을 만든다. */
    public RtcSignalingTasksTest() {
    }

    /** Generates and applies receive-only VP8 descriptions on the document task queue. / 문서 작업 대기열에서 수신 전용 VP8 설명을 생성하고 적용한다.
     * @throws Exception if a present optional provider or transport fails / 사용 가능한 선택 공급자나 전송에 실패할 때 */
    public void testVideoSdpAndTrackOnDocumentTasks() throws Exception {
        Class<?> video;
        try {
            video = Class.forName("org.duckdns.hjow.swingwebpanel.video.WebmVideoProvider");
        } catch (ClassNotFoundException e) {
            Check.skip("The optional video module is needed for receiving a VP8 track");
            return;
        }
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("The optional TLS module is needed for receiving a VP8 track");
        }
        InetAddress address = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
        SecureRandom random = new SecureRandom();
        RtcHostTransport local = new RtcHostTransport(address, random);
        try {
            RtcHostTransport remote = new RtcHostTransport(address, random);
            try {
                final PeerFixture f = new PeerFixture(local);
                f.web.env.videoProvider = video.asSubclass(LiveVideoProvider.class).newInstance();
                f.tasks.setMediaReceiver(new RtcSignalingTasks.MediaReceiver() {
                    /** Lets signaling choose the incoming track for this test. / 이 시험의 수신 트랙은 시그널링이 만들도록 한다. */
                    public MediaStreamApi.Track track(boolean audio) {
                        return null;
                    }

                    /** Publishes the stream identified by negotiation for the document assertion. / 문서 검증을 위해 협상 스트림을 게시한다. */
                    public void received(MediaStreamApi.Stream stream) {
                        f.web.scripts.getRealm().getGlobalObject().createDataProperty("incoming", f.web.scripts.getBridge().wrap(stream));
                    }
                });
                f.tasks.requestVideo();
                f.create("draft", Type.OFFER);
                f.web.js("draft.then(o=>window.receiveOffer=o.sdp)");
                f.web.run();
                Check.contains(f.web.js("receiveOffer"), "a=recvonly", "active video receive offer");
                f.submit("remoteVideo", true, Type.OFFER, remote.createVideoOffer(1, true, false, true));
                f.web.run();
                f.create("answerVideo", Type.ANSWER);
                f.web.js("answerVideo.then(o=>window.receiveAnswer=o.sdp)");
                f.web.run();
                String answer = f.web.js("receiveAnswer");
                Check.contains(answer, "m=video 9", "accepted video answer");
                Check.contains(answer, "a=recvonly", "compatible answer direction");
                f.submit("localVideo", false, Type.ANSWER, answer);
                f.web.run();
                Check.equal(State.STABLE, f.tasks.getState(), "final video answer applied");
                Check.equal("video,true", f.web.js("[incoming.getVideoTracks()[0].kind,incoming.active].join(',')"),
                        "receive track presented by the document task");
                f.web.scripts.dispose();
            } finally {
                remote.close();
            }
        } finally {
            local.close();
        }
    }

    /** Runs a failed answer between two valid operations without blocking the queue. / 올바른 두 작업 사이에 실패한 응답을 실행해도 큐가 멈추지 않는지 확인한다. */
    public void testPromiseAndStateEventOrderAfterFailure() {
        PeerFixture f = new PeerFixture();
        f.submit("offer", false, Type.OFFER, "");
        f.submit("bad", true, Type.ANSWER, "invalid");
        f.submit("answer", true, Type.ANSWER, REMOTE_ANSWER);
        f.web.js("offer.then(() => log.push('offer')); bad.catch(e => log.push((e instanceof RTCError) + ':' + e.errorDetail + ':' + e.sdpLineNumber));"
                + "answer.then(() => log.push('answer'));");
        Check.equal(State.STABLE, f.tasks.getState(), "no description applied before queued tasks");
        f.web.run();
        Check.equal("have-local-offer|offer|true:sdp-syntax-error:1|stable|answer", f.web.js("log.join('|')"),
                "event before its settlement and recovery before the next operation");
    }

    /** Captures both states of an implicit rollback ahead of the queued answer. / 대기 중인 응답 전 암시적 롤백의 두 상태를 확인한다. */
    public void testGlareRollbackIsASeparateDocumentStage() {
        PeerFixture f = new PeerFixture();
        f.submit("local", false, Type.OFFER, "");
        f.submit("remote", true, Type.OFFER, REMOTE_OFFER);
        f.submit("answer", false, Type.ANSWER, "");
        f.web.js("local.then(() => log.push('local')); remote.then(() => log.push('remote')); answer.then(() => log.push('answer'));");
        f.web.run();
        Check.equal("have-local-offer|local|stable|have-remote-offer|remote|stable|answer", f.web.js("log.join('|')"),
                "remote offer follows observable rollback and precedes the local answer");
    }

    /** Closes from the first event and stops settlement and queued delivery. / 첫 이벤트에서 닫아 확정과 다음 작업을 중단한다. */
    public void testCloseDuringStateEventStopsOperations() {
        final PeerFixture f = new PeerFixture();
        f.peer.addEventListener("signalingstatechange", new EventListener() {
            /** Closes the peer before settling the in-flight operation. / 진행 중인 작업의 확정 전에 피어를 닫는다. */
            public void handleEvent(Event event) {
                f.tasks.close();
            }
        });
        f.submit("offer", false, Type.OFFER, "");
        f.submit("answer", true, Type.ANSWER, REMOTE_ANSWER);
        f.web.js("offer.then(() => log.push('offer'), () => log.push('error')); answer.then(() => log.push('answer'));");
        f.web.run();
        Check.equal(State.CLOSED, f.tasks.getState(), "closed inside state event");
        f.submit("closed", true, Type.OFFER, REMOTE_OFFER);
        f.web.js("closed.catch(e => log.push(e.name))");
        Check.equal("have-local-offer|InvalidStateError", f.web.js("log.join('|')"), "only new calls reject after close");
    }

    /** Prevents delivery when the owning page goes away. / 소유 문서가 없어지면 작업 전달을 막는다. */
    public void testDisposingDocumentDropsPendingDescription() {
        PeerFixture f = new PeerFixture();
        f.submit("offer", false, Type.OFFER, "");
        f.web.scripts.dispose();
        f.web.run();
        Check.equal(State.STABLE, f.tasks.getState(), "disposed document applied no late description");
    }

    /** Verifies the last generated local SDP must match exactly and stable state returns after a valid answer. / 생성한 로컬 SDP 원문 일치 조건과 올바른 응답 뒤의 안정 상태를 검증한다. */
    public void testLocalDescriptionRejectsModifiedSdp() {
        PeerFixture f = new PeerFixture();
        f.create("offer", Type.OFFER);
        f.web.js("offer.then(v => window.generated = v.sdp)");
        f.web.run();
        String sdp = f.web.js("generated");
        Check.isTrue(sdp.indexOf("a=ice-ufrag:near1") >= 0, "local offer uses local transport credentials");
        Check.equal(State.STABLE, f.tasks.getState(), "creation does not apply the offer");
        f.submit("changed", false, Type.OFFER, sdp.replace("a=sctp-port:5000", "a=sctp-port:5001"));
        f.submit("local", false, Type.OFFER, sdp);
        f.submit("remote", true, Type.ANSWER, REMOTE_ANSWER);
        f.web.js("changed.catch(e => log.push(e.name)); local.then(() => log.push('local')); remote.then(() => log.push('remote'));");
        f.web.run();
        Check.equal("InvalidModificationError|have-local-offer|local|stable|remote", f.web.js("log.join('|')"),
                "edited offer rejected, exact offer applied and answered");
    }

    /** Infers an omitted local type at execution time, including after a queued remote offer. / 대기한 원격 제안 뒤에도 실행 시점에 생략한 로컬 유형을 추론한다. */
    public void testInfersLocalAnswerInOperationOrder() {
        PeerFixture f = new PeerFixture();
        f.create("earlyAnswer", Type.ANSWER);
        f.submit("remote", true, Type.OFFER, REMOTE_OFFER);
        f.create("madeAnswer", Type.ANSWER);
        f.submit("local", false, null, "");
        f.web.js("earlyAnswer.catch(e => log.push(e.name)); remote.then(() => log.push('remote'));"
                + "madeAnswer.then(d => log.push(d.type)); local.then(() => log.push('local'));");
        f.web.run();
        Check.equal("InvalidStateError|have-remote-offer|remote|answer|stable|local", f.web.js("log.join('|')"),
                "implicit answer follows the remote offer and uses the same chain");
    }

    /** Drives a real transport from each document, then releases both candidate sockets. / 각 문서에서 실제 전송을 구동하고 양쪽 후보 소켓을 해제한다.
     * @throws Exception on a socket or wait failure / 소켓이나 대기에 실패했을 때 */
    public void testDocumentsOwnTheirNegotiatedUdpTransports() throws Exception {
        InetAddress loopback = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
        SecureRandom random = new SecureRandom();
        RtcHostTransport left = new RtcHostTransport(loopback, new byte[32], random);
        try {
            RtcHostTransport right = new RtcHostTransport(loopback, new byte[32], random);
            try {
                final PeerFixture offerer = new PeerFixture(left);
                PeerFixture answerer = new PeerFixture(right);
                offerer.create("offer", Type.OFFER);
                String offer = generated(offerer, "offer");
                offerer.submit("local", false, Type.OFFER, offer);
                answerer.submit("bad", true, Type.OFFER, offer.replace("a=setup:actpass", "a=setup:passive"));
                answerer.web.js("bad.catch(e => log.push(e.name))");
                answerer.web.run();
                Check.equal(State.STABLE, answerer.tasks.getState(), "invalid transport attributes do not commit");
                Check.equal("OperationError", answerer.web.js("log.join('|')"), "invalid transport rejects the description task");
                answerer.submit("remote", true, Type.OFFER, offer);
                answerer.create("answer", Type.ANSWER);
                String answer = generated(answerer, "answer");
                Check.equal(IceHostConnection.State.NEW, right.getIceState(), "preliminary descriptions do not start UDP");
                answerer.submit("local", false, Type.ANSWER, answer);
                offerer.submit("remote", true, Type.ANSWER, answer);
                offerer.web.run();
                answerer.web.run();
                awaitConnected(left);
                awaitConnected(right);
                Check.equal(right.getLocalAddress(), left.getSelectedAddress(), "document offers drive UDP nomination");
                Check.equal(left.getLocalAddress(), right.getSelectedAddress(), "document answers drive UDP nomination");
                offerer.web.scripts.runTask(new Runnable() {
                    /** Closes the peer from its own document. / 피어를 소유한 문서에서 닫는다. */
                    public void run() {
                        offerer.tasks.close();
                    }
                });
                answerer.web.scripts.requestDisposal();
                assertPortReleased(left);
                assertPortReleased(right);
            } finally {
                right.close();
            }
        } finally {
            left.close();
        }
    }

    /** Rolls back a pending restart and later retires the previous selected ports. / 대기 재시작을 롤백하고 이후 이전 선택 포트를 해제한다.
     * @throws Exception if negotiation or port release fails / 협상 또는 포트 해제 실패 시 */
    public void testRestartOwnershipAndRollback() throws Exception {
        InetAddress loopback = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
        SecureRandom random = new SecureRandom();
        RtcHostTransport left = new RtcHostTransport(loopback, new byte[32], random);
        RtcHostTransport right = new RtcHostTransport(loopback, new byte[32], random);
        PeerFixture a = new PeerFixture(left);
        PeerFixture b = new PeerFixture(right);
        try {
            exchange(a, b);
            awaitConnected(left);
            awaitConnected(right);
            a.tasks.requestIceRestart();
            a.submit("draft", false, Type.OFFER, "");
            a.web.run();
            RtcDataSdp pending = RtcDataSdp.read(a.tasks.pendingDescription(false).getSdp(), true);
            Check.isFalse(left.getLocalAddress().equals(pending.getCandidates().get(0).getEndpoint()),
                    "an unconfirmed restart has a fresh port");
            a.submit("rollback", false, Type.ROLLBACK, "");
            a.web.run();
            Check.isTrue(a.tasks.wantsIceRestart(), "persistent restart request survives rollback");
            DatagramSocket freed = new DatagramSocket(pending.getCandidates().get(0).getEndpoint());
            freed.close();
            Check.equal(left, a.tasks.applicationTransport(), "previous route survives rollback");
            exchange(a, b);
            RtcHostTransport newLeft = a.tasks.getTransport();
            RtcHostTransport newRight = b.tasks.getTransport();
            Check.isTrue(newLeft != left && newRight != right, "both offerer and answerer use fresh generations");
            Check.equal(left, a.tasks.applicationTransport(), "old route stays available before activation");
            Check.equal(right, b.tasks.applicationTransport(), "answerer's old route also remains active");
            awaitConnected(newLeft);
            awaitConnected(newRight);
            a.tasks.refreshTransport();
            b.tasks.refreshTransport();
            Check.equal(newRight.getLocalAddress(), newLeft.getSelectedAddress(), "new candidate pair selected");
            Check.equal(newLeft, a.tasks.applicationTransport(), "activated route replaces prior route");
            Check.isFalse(a.tasks.wantsIceRestart(), "committed replacement clears restart request");
            assertPortReleased(left);
            assertPortReleased(right);
        } finally {
            a.web.scripts.dispose();
            b.web.scripts.dispose();
        }
    }

    /** Applies one generated offer-answer exchange on two independent document queues. / 독립 문서 큐 두 개에서 생성한 제안과 응답을 한 번 적용한다.
     * @param a offerer's document / 제안자의 문서
     * @param b answerer's document / 응답자의 문서 */
    private static void exchange(PeerFixture a, PeerFixture b) {
        a.submit("localDraft", false, Type.OFFER, "");
        a.web.run();
        b.submit("remoteDraft", true, Type.OFFER, a.tasks.pendingDescription(false).getSdp().getText());
        b.submit("answerDraft", false, Type.ANSWER, "");
        b.web.run();
        a.submit("remoteFinal", true, Type.ANSWER, b.tasks.currentDescription(false).getSdp().getText());
        a.web.run();
    }

    /** Captures the promise's generated SDP from the actual document. / 실제 문서 프라미스가 생성한 SDP를 확보한다.
     * @param fixture page containing the operation / 작업이 있는 페이지
     * @param property name of the promise / 프라미스 이름
     * @return generated SDP / 생성한 SDP */
    private static String generated(PeerFixture fixture, String property) {
        fixture.web.js(property + ".then(d => window.generated = d.sdp)");
        fixture.web.run();
        return fixture.web.js("generated");
    }

    /** Awaits nomination in the peer's own network thread. / 피어의 네트워크 스레드에서 지명될 때까지 기다린다.
     * @param transport the document's peer transport / 문서의 피어 전송
     * @throws InterruptedException if interrupted / 대기가 중단되면 */
    private static void awaitConnected(RtcHostTransport transport) throws InterruptedException {
        long start = System.nanoTime();
        while (transport.getIceState() == IceHostConnection.State.CHECKING && System.nanoTime() - start < TimeUnit.SECONDS.toNanos(5)) {
            Thread.sleep(10); // 실제 UDP 작업에서 지명 상태를 게시할 때까지 기다린다.
        }
        Check.equal(IceHostConnection.State.CONNECTED, transport.getIceState(), "transport connected");
    }

    /** Verifies that disposal or peer closure releases a UDP port. / 문서 폐기나 피어 종료로 UDP 포트가 해제되는지 검증한다.
     * @param transport closed peer transport / 닫힌 피어 전송
     * @throws Exception when the port is still bound / 포트가 여전히 바인딩돼 있으면 */
    private static void assertPortReleased(RtcHostTransport transport) throws Exception {
        Check.equal(IceHostConnection.State.CLOSED, transport.getIceState(), "peer transport disposed");
        DatagramSocket socket = new DatagramSocket(transport.getLocalAddress());
        try {
            Check.equal(transport.getLocalAddress().getPort(), socket.getLocalPort(), "returned local socket port");
        } finally {
            socket.close();
        }
    }

    /** Creates an SDP writer for one test endpoint. / 시험 엔드포인트 하나의 SDP 작성기를 만든다.
     * @param id session identifier / 세션 식별자
     * @param username test ICE username fragment / 시험 ICE 사용자 이름 조각
     * @return writer for a test endpoint / 시험 엔드포인트 작성기 */
    private static RtcDataSdpWriter writer(long id, String username) {
        return new RtcDataSdpWriter(id, username, "mqyWsAjvtKwTGnvhPztQ9mIf", new byte[32], "0123456789abcdefghij", 5000, 65536);
    }
}
