package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.net.InetAddress;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.duckdns.hjow.swingwebpanel.net.rtc.RtcHostTransport;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Type;
import org.duckdns.hjow.swingwebpanel.net.rtc.SdpDescription;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.RtcDataChannels.Channel;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.RtcDataChannels.Notification;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpAssociation.State;
import org.duckdns.hjow.swingwebpanel.net.rtc.sctp.SctpReceiver.Message;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests SCTP user messages on an authenticated ICE route. / 인증한 ICE 경로에서 SCTP 사용자 메시지를 시험한다. */
public final class RtcDataTransportTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public RtcDataTransportTest() {
    }

    /** Negotiates different SCTP ports, protects fragmented messages and closes with DTLS. / 다른 SCTP 포트를 협상하고 조각 메시지를 보호하며 DTLS와 함께 종료한다.
     * @throws Exception if negotiation or datagram exchange fails / 협상 또는 데이터그램 교환 실패 시 */
    public void testSelectedDataRouteAndMessageLimit() throws Exception {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("The optional TLS module is required for SCTP on the selected ICE route");
        }
        InetAddress loopback = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
        SecureRandom random = new SecureRandom();
        RtcHostTransport left = new RtcHostTransport(loopback, random);
        try {
            RtcHostTransport right = new RtcHostTransport(loopback, random);
            try {
                connect(left, right);
                RtcDataTransport a = left.getDataTransport();
                RtcDataTransport b = right.getDataTransport();
                Check.isTrue(!a.isClient() && b.isClient(), "SDP identifies opposite DTLS roles");
                Check.equal(4096, a.getSendLimit(), "peer's advertised max-message-size");
                Check.equal(65536, b.getSendLimit(), "default local receive limit");
                Check.isNull(a.getMaxChannels(), "SCTP channel count is unknown before establishment");
                awaitEstablished(a, b);
                Check.equal(Integer.valueOf(a.streamCount()), a.getMaxChannels(), "negotiated bidirectional stream count");
                Check.equal(a.getMaxChannels(), b.getMaxChannels(), "symmetric negotiation has matching channel limits");
                Check.equal(1, left.getRemoteCertificates().length, "optional TLS exports the peer certificate across the browser bridge");
                exchange(a, b);
                left.close();
                Check.equal(State.CLOSED, a.getState(), "owning transport closed its SCTP association");
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(4);
                // 인증된 DTLS 종료 경보를 네트워크 작업이 받아들이고 SCTP에서도 닫도록 기다린다.
                while (b.getState() != State.CLOSED && System.nanoTime() < deadline) {
                    b.pump(now());
                    Thread.sleep(10);
                }
                Check.equal(State.CLOSED, b.getState(), "peer DTLS closure stops SCTP");
            } finally {
                right.close();
            }
        } finally {
            left.close();
        }
    }

    /** Opens channels from both DTLS roles and exchanges DCEP user messages. / 양쪽 DTLS 역할에서 채널을 열고 DCEP 사용자 메시지를 교환한다.
     * @throws Exception if the selected data route fails / 선택 데이터 경로 실패 시 */
    public void testDcepChannelsAndNegotiatedIds() throws Exception {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("The optional TLS module is required for DCEP on the selected ICE route");
        }
        InetAddress loopback = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
        SecureRandom random = new SecureRandom();
        RtcHostTransport left = new RtcHostTransport(loopback, random);
        try {
            RtcHostTransport right = new RtcHostTransport(loopback, random);
            try {
                connect(left, right);
                RtcDataChannels a = new RtcDataChannels(left.getDataTransport());
                RtcDataChannels b = new RtcDataChannels(right.getDataTransport());
                Channel server = a.open("서버", "ordered", true, false, -1);
                Channel client = b.open("클라이언트", "unordered", false, false, -1);
                Channel negotiatedLeft = a.open("manual", "", true, true, 8);
                Channel negotiatedRight = b.open("manual", "", true, true, 8);
                Channel rejected = a.open("invalid parity", "", true, false, 4);
                List<Notification> leftEvents = new ArrayList<Notification>();
                List<Notification> rightEvents = new ArrayList<Notification>();
                Check.equal(-1, server.getId(), "automatic channel ID waits for negotiation");
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
                // 두 SCTP 연관과 양쪽에서 발급한 DCEP 채널을 함께 진행한다.
                while ((!server.isOpen() || !client.isOpen() || !negotiatedLeft.isOpen() || !negotiatedRight.isOpen())
                        && System.nanoTime() < deadline) {
                    leftEvents.addAll(a.update(now()));
                    rightEvents.addAll(b.update(now()));
                    Thread.sleep(10);
                }
                Check.isTrue(server.isOpen() && client.isOpen(), "DCEP acknowledged the two local opens");
                Check.equal(1, server.getId(), "server in-band channels use an odd ID");
                Check.equal(0, client.getId(), "client in-band channels use an even ID");
                Check.isTrue(negotiatedLeft.isOpen() && negotiatedRight.isOpen(), "explicit channels skip DCEP");
                Check.isTrue(rejected.isClosed(), "wrong explicit role ID is rejected");
                Channel remoteServer = notification(rightEvents, "datachannel", "서버").getChannel();
                Channel remoteClient = notification(leftEvents, "datachannel", "클라이언트").getChannel();
                Check.equal(1, remoteServer.getId(), "right receives same server ID");
                Check.equal(0, remoteClient.getId(), "left receives same client ID");
                Check.isFalse(remoteClient.isOrdered(), "unordered metadata preserved");
                Check.equal("ordered", remoteServer.getProtocol(), "protocol text preserved");
                Check.equal(null, notification(leftEvents, "datachannel", "manual"), "external negotiation does not produce datachannel");
                Check.isTrue(a.send(server, "한글"), "queued text over server channel");
                Check.isTrue(b.send(client, new byte[] { 5, 2 }), "queued binary over client channel");
                deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(4);
                // DCEP 이후 들어오는 두 방향의 사용자 메시지를 기다린다.
                while ((notification(leftEvents, "message", "클라이언트") == null || notification(rightEvents, "message", "서버") == null)
                        && System.nanoTime() < deadline) {
                    leftEvents.addAll(a.update(now()));
                    rightEvents.addAll(b.update(now()));
                    Thread.sleep(10);
                }
                Check.equal("한글", notification(rightEvents, "message", "서버").getPayload(), "peer received text message");
                Check.isTrue(Arrays.equals(new byte[] { 5, 2 }, (byte[]) notification(leftEvents, "message", "클라이언트").getPayload()),
                        "peer received binary message");
                Channel reopened = closeAndReopen(a, b, server, remoteServer, client);
                left.close();
                leftEvents.addAll(a.update(now()));
                Check.isTrue(reopened.isClosed() && remoteClient.isClosed(), "closing the route closes every channel");
                Check.isTrue(notification(leftEvents, "close", "다시 열기") != null, "route shutdown yields channel close event");
            } finally {
                right.close();
            }
        } finally {
            left.close();
        }
    }

    /** Closes a buffered channel and reuses its ID without interrupting another stream. / 송신 대기 데이터가 있는 채널을 닫고 다른 스트림을 유지하며 해당 ID를 재사용한다.
     * @param a server channel manager / 서버 채널 관리자
     * @param b client channel manager / 클라이언트 채널 관리자
     * @param local locally opened channel / 로컬에서 연 채널
     * @param remote peer's copy of that channel / 상대 쪽의 같은 채널
     * @param other unrelated channel / 다른 채널
     * @return reopened channel using the same stream ID / 같은 스트림 ID로 다시 연 채널
     * @throws Exception if transport fails / 전송 실패 시 */
    private static Channel closeAndReopen(RtcDataChannels a, RtcDataChannels b, Channel local, Channel remote, Channel other)
            throws Exception {
        byte[] payload = new byte[4096];
        payload[0] = 23;
        payload[4095] = 24;
        Check.isTrue(a.send(local, payload), "pending binary before close");
        Check.equal(4096, a.bufferedAmount(local), "queued payload amount");
        a.close(local);
        Check.isTrue(local.isClosing() && !local.isClosed(), "waits for both stream resets");
        List<Notification> received = new ArrayList<Notification>();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(4);
        // 대기 데이터 전달과 양방향 RE-CONFIG가 끝날 때까지 처리한다.
        while ((!local.isClosed() || !remote.isClosed()) && System.nanoTime() < deadline) {
            a.update(now());
            received.addAll(b.update(now()));
            Thread.sleep(10);
        }
        Check.isTrue(local.isClosed() && remote.isClosed(), "both directions reset");
        Check.isTrue(other.isOpen(), "unrelated SCTP stream remains open");
        Check.equal(0, a.bufferedAmount(local), "closed stream no longer buffers data");
        Notification message = notification(received, "message", "서버");
        Notification closed = notification(received, "close", "서버");
        Check.isTrue(message != null && closed != null && received.indexOf(message) < received.indexOf(closed), "queued message preceded peer close");
        Check.isTrue(Arrays.equals(payload, (byte[]) message.getPayload()), "close preserved fragmented payload");
        Channel reopened = a.open("다시 열기", "", true, false, local.getId());
        deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(4);
        // 닫힌 스트림의 ID로 DCEP 개설 확인을 다시 받는다.
        while (!reopened.isOpen() && System.nanoTime() < deadline) {
            a.update(now());
            b.update(now());
            Thread.sleep(10);
        }
        Check.isTrue(reopened.isOpen(), "reused the reset stream for a new channel");
        Check.equal(local.getId(), reopened.getId(), "same SCTP stream ID");
        return reopened;
    }

    /** Finds a recorded event by event type and channel label. / 이벤트 유형과 채널 이름으로 기록한 통지를 찾는다.
     * @param events recorded notifications / 기록한 통지 목록
     * @param type expected event type / 기대하는 이벤트 유형
     * @param label expected channel name / 기대하는 채널 이름
     * @return first match or null / 첫 일치 또는 null */
    private static Notification notification(List<Notification> events, String type, String label) {
        // 대상 채널과 이벤트 유형이 모두 일치한 통지를 반환한다.
        for (Notification event : events) {
            if (type.equals(event.getType()) && label.equals(event.getChannel().getLabel())) {
                return event;
            }
        }
        return null;
    }

    /** Applies final offer and answer to both authenticating route owners. / 양쪽 인증 경로 소유자에 최종 제안과 응답을 적용한다.
     * @param left offering transport / 제안한 전송
     * @param right answering transport / 응답한 전송 */
    private static void connect(RtcHostTransport left, RtcHostTransport right) {
        RtcSignalingSession offerer = new RtcSignalingSession(true);
        RtcSignalingSession answerer = new RtcSignalingSession(true);
        String offer = left.getSdpWriter().createOffer(1);
        String answer = right.getSdpWriter().createAnswer(1, SdpDescription.parse(offer), false)
                .replace("a=sctp-port:5000", "a=sctp-port:5002").replace("a=max-message-size:65536", "a=max-message-size:4096");
        offerer.setLocal(Type.OFFER, offer);
        answerer.setRemote(Type.OFFER, offer);
        answerer.setLocal(Type.ANSWER, answer);
        offerer.setRemote(Type.ANSWER, answer);
        Check.isTrue(left.connect(offerer.getCurrentLocal(), offerer.getCurrentRemote()), "offerer started ICE");
        Check.isTrue(right.connect(answerer.getCurrentLocal(), answerer.getCurrentRemote()), "answerer started ICE");
    }

    /** Advances both data transports until SCTP authenticates and opens. / SCTP가 인증되고 열릴 때까지 두 데이터 전송을 진행한다.
     * @param a SCTP transport of the offerer / 제안자의 SCTP 전송
     * @param b SCTP transport of the answerer / 응답자의 SCTP 전송
     * @throws Exception if networking fails / 네트워크 실패 시 */
    private static void awaitEstablished(RtcDataTransport a, RtcDataTransport b) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
        // 두 네트워크 소유자가 ICE, DTLS와 SCTP 초기화를 완료할 때까지 교대로 처리한다.
        while ((a.getState() != State.ESTABLISHED || b.getState() != State.ESTABLISHED) && System.nanoTime() < deadline) {
            a.pump(now());
            b.pump(now());
            Thread.sleep(10);
        }
        Check.equal(State.ESTABLISHED, a.getState(), "SCTP opened on offerer");
        Check.equal(State.ESTABLISHED, b.getState(), "SCTP opened on answerer");
    }

    /** Exchanges text and a fragmented binary message over actual DTLS packets. / 실제 DTLS 패킷으로 문자열과 조각 바이너리 메시지를 교환한다.
     * @param a offering SCTP transport / 제안자의 SCTP 전송
     * @param b answering SCTP transport / 응답자의 SCTP 전송
     * @throws Exception if networking fails / 네트워크 실패 시 */
    private static void exchange(RtcDataTransport a, RtcDataTransport b) throws Exception {
        try {
            a.send(1, 0, DcepMessage.PPID_BINARY, false, new byte[4097]);
            throw new AssertionError("peer's message limit was not enforced");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().contains("SCTP"), "message size rejection");
        }
        byte[] bytes = new byte[4096];
        bytes[0] = 8;
        bytes[bytes.length - 1] = 9;
        Check.isTrue(a.send(1, 0, DcepMessage.PPID_BINARY, false, bytes), "queued largest negotiated binary message");
        DcepMessage.Payload text = DcepMessage.text("루프백");
        Check.isTrue(b.send(1, 0, text.ppid, false, text.bytes), "queued UTF-8 reply");
        List<Message> aMessages = new ArrayList<Message>();
        List<Message> bMessages = new ArrayList<Message>();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        // 양쪽 사용자가 각각 하나의 완성 메시지를 받을 때까지 처리한다.
        while ((aMessages.isEmpty() || bMessages.isEmpty()) && System.nanoTime() < deadline) {
            aMessages.addAll(a.pump(now()));
            bMessages.addAll(b.pump(now()));
            Thread.sleep(10);
        }
        Check.equal(1, aMessages.size(), "one text message");
        Check.equal(1, bMessages.size(), "one complete binary message");
        Check.equal("루프백", DcepMessage.decodeUser(aMessages.get(0).protocol, aMessages.get(0).bytes), "authenticated reply");
        Check.isTrue(Arrays.equals(bytes, bMessages.get(0).bytes), "authenticated fragments preserved binary message");
        Check.isTrue(a.supportsPartialReliability() && b.supportsPartialReliability(), "authenticated peers negotiate the PR extension");
        Check.isTrue(a.send(1, 1, DcepMessage.PPID_BINARY, false, new byte[] {7}, -1, 0, now()), "partial message queued on the protected path");
        bMessages.clear();
        deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (bMessages.isEmpty() && System.nanoTime() < deadline) { // 부분 신뢰 메시지도 같은 인증 전송으로 이동한다.
            a.pump(now());
            bMessages.addAll(b.pump(now()));
            Thread.sleep(10);
        }
        Check.equal(1, bMessages.size(), "protected partial reliability message arrived");
        Check.equal(7, bMessages.get(0).bytes[0], "protected message retains payload");
        deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while ((a.packetSize() <= SctpPathMtu.BASE || b.packetSize() <= SctpPathMtu.BASE) && System.nanoTime() < deadline) {
            // 두 DTLS 피어의 패딩 탐색 및 정확한 반향을 처리한다.
            a.pump(now());
            b.pump(now());
            Thread.sleep(10);
        }
        Check.isTrue(a.packetSize() > SctpPathMtu.BASE && b.packetSize() > SctpPathMtu.BASE,
                "both authenticated DTLS paths confirm larger SCTP datagrams");
    }

    /** Returns monotonic time in milliseconds. / 밀리초 단위 단조 시각을 반환한다.
     * @return current SCTP time / 현재 SCTP 시각 */
    private static long now() {
        return System.nanoTime() / 1000000L;
    }
}
