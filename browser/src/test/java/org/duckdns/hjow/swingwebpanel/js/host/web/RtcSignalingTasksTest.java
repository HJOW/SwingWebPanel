package org.duckdns.hjow.swingwebpanel.js.host.web;

import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.EventListener;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcDataSdpWriter;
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
        final RtcSignalingTasks tasks = new RtcSignalingTasks(web.scripts, peer, writer(1, "near1"));

        /** Records every trusted signaling state event in the page log. / 모든 신뢰 시그널링 상태 이벤트를 페이지 로그에 기록한다. */
        PeerFixture() {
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

    /** Creates an SDP writer for one test endpoint. / 시험 엔드포인트 하나의 SDP 작성기를 만든다.
     * @param id session identifier / 세션 식별자
     * @param username test ICE username fragment / 시험 ICE 사용자 이름 조각
     * @return writer for a test endpoint / 시험 엔드포인트 작성기 */
    private static RtcDataSdpWriter writer(long id, String username) {
        return new RtcDataSdpWriter(id, username, "mqyWsAjvtKwTGnvhPztQ9mIf", new byte[32], "0123456789abcdefghij", 5000, 65536);
    }
}
