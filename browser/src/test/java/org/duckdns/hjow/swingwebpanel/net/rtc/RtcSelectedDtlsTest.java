package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Type;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.Vp8RtpAssembler;
import org.duckdns.hjow.swingwebpanel.net.rtc.turn.TurnTestServer;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises optional DTLS on the same UDP socket used for real ICE checks. / 실제 ICE 검사에 쓴 소켓에서 선택 DTLS를 시험한다. */
public final class RtcSelectedDtlsTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public RtcSelectedDtlsTest() {
    }

    /** Connects two previously empty Trickle checklists using late candidates. / 비어 있던 두 Trickle 체크리스트를 뒤늦은 후보로 연결한다.
     * @throws Exception on SDP, UDP or DTLS failures / SDP, UDP 또는 DTLS 오류 시 */
    public void testTrickleCandidatesJoinRunningChecks() throws Exception {
        requireModule();
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        RtcHostTransport left = new RtcHostTransport(loopback, new SecureRandom());
        RtcHostTransport right = new RtcHostTransport(loopback, new SecureRandom());
        DatagramSocket unused = new DatagramSocket(new InetSocketAddress(loopback, 0));
        try {
            String offer = withoutCandidates(left.getSdpWriter().createOffer(1));
            String answer = withoutCandidates(right.getSdpWriter().createAnswer(1, SdpDescription.parse(offer), false));
            RtcSignalingSession local = new RtcSignalingSession(true);
            RtcSignalingSession remote = new RtcSignalingSession(true);
            local.setLocal(Type.OFFER, offer);
            remote.setRemote(Type.OFFER, offer);
            remote.setLocal(Type.ANSWER, answer);
            local.setRemote(Type.ANSWER, answer);
            Check.isTrue(left.connect(local.getCurrentLocal(), local.getCurrentRemote()), "offerer listens before any candidate is known");
            Check.isTrue(right.connect(remote.getCurrentLocal(), remote.getCurrentRemote()), "answerer listens before any candidate is known");
            Check.equal(IceHostConnection.State.CHECKING, left.getIceState(), "empty checklist waits for candidates");
            String unusedCandidate = "candidate:unused 1 udp 2147483647 127.0.0.1 " + unused.getLocalPort() + " typ host";
            local.addRemoteCandidate(unusedCandidate, null, Integer.valueOf(0), null);
            left.updateRemoteCandidates(local.getCurrentRemote());
            unused.setSoTimeout(3000);
            DatagramPacket check = new DatagramPacket(new byte[512], 512);
            unused.receive(check);
            Check.equal(left.getLocalAddress(), check.getSocketAddress(), "running worker starts a new signaled check");
            local.addRemoteCandidate(IceCandidate.host(right.getLocalAddress()).getText(), null, Integer.valueOf(0), null);
            local.addRemoteCandidate("", null, null, null);
            remote.addRemoteCandidate(IceCandidate.host(left.getLocalAddress()).getText(), null, Integer.valueOf(0), null);
            remote.addRemoteCandidate("", null, null, null);
            left.updateRemoteCandidates(local.getCurrentRemote());
            right.updateRemoteCandidates(remote.getCurrentRemote());
            await(left, "connected");
            await(right, "connected");
            Check.equal(right.getLocalAddress(), left.getSelectedAddress(), "unreachable candidate gives way to the later candidate");
            byte[] outgoing = {1, 4, 2};
            byte[] reply = {3, 7};
            left.sendApplication(outgoing);
            right.sendApplication(reply);
            Check.isTrue(Arrays.equals(outgoing, awaitApplication(right)), "Trickle path delivers application data");
            Check.isTrue(Arrays.equals(reply, awaitApplication(left)), "Trickle path delivers the reply");
        } finally {
            left.close();
            right.close();
            unused.close();
        }
    }

    /** Strips initial ICE candidates and completion while preserving transport credentials. / 전송 인증 정보는 유지하며 초기 ICE 후보와 완료를 뺀다.
     * @param sdp generated description / 생성한 설명
     * @return description that expects trickled candidates / Trickle 후보를 기다리는 설명 */
    private static String withoutCandidates(String sdp) {
        return sdp.replaceAll("(?m)^a=(?:candidate:.*|end-of-candidates)\\r?\\n", "");
    }

    /** Authenticates both peers and exchanges DTLS application data on the nominated path. / 양쪽 피어를 인증하고 지명 경로에서 DTLS 응용 데이터를 교환한다.
     * @throws Exception on unexpected socket or handshake failure / 예상치 못한 소켓 또는 핸드셰이크 실패 시 */
    public void testRealCertificatesAndApplicationOnSelectedIcePath() throws Exception {
        requireModule();
        InetAddress loopback = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
        SecureRandom random = new SecureRandom();
        RtcHostTransport offerer = new RtcHostTransport(loopback, random);
        try {
            RtcHostTransport answerer = new RtcHostTransport(loopback, random);
            try {
                negotiate(offerer, answerer, false);
                await(offerer, "connected");
                await(answerer, "connected");
                Check.equal(null, offerer.mediaKeys(), "no SRTP keys on data-only connection");
                Check.equal(answerer.getLocalAddress(), offerer.getSelectedAddress(), "authenticated offerer uses nominated address");
                Check.equal(offerer.getLocalAddress(), answerer.getSelectedAddress(), "authenticated answerer uses nominated address");
                byte[] left = { 7, 1, 8, 0 };
                byte[] right = { 5, 9, 2 };
                offerer.sendApplication(left);
                answerer.sendApplication(right);
                Check.isTrue(Arrays.equals(left, awaitApplication(answerer)), "answerer authenticated the offerer's packet");
                Check.isTrue(Arrays.equals(right, awaitApplication(offerer)), "offerer authenticated the answerer's packet");
                offerer.close();
                await(answerer, "closed");
            } finally {
                answerer.close();
            }
        } finally {
            offerer.close();
        }
        DatagramSocket rebound = new DatagramSocket(offerer.getLocalAddress());
        rebound.close();
    }

    /** Completes ICE and DTLS between candidates with a port translation in each direction. / 양쪽에서 포트를 변환하는 후보 사이에서 ICE와 DTLS를 완료한다.
     * @throws Exception on negotiation or transport failure / 협상 또는 전송 실패 시 */
    public void testDtlsThroughTranslatedServerReflexiveCandidates() throws Exception {
        requireModule();
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        SecureRandom random = new SecureRandom();
        RtcHostTransport left = new RtcHostTransport(loopback, random);
        RtcHostTransport right = new RtcHostTransport(loopback, random);
        DatagramSocket outsideLeft = new DatagramSocket(new InetSocketAddress(loopback, 0));
        DatagramSocket outsideRight = new DatagramSocket(new InetSocketAddress(loopback, 0));
        try {
            InetSocketAddress leftMapped = (InetSocketAddress) outsideLeft.getLocalSocketAddress();
            InetSocketAddress rightMapped = (InetSocketAddress) outsideRight.getLocalSocketAddress();
            forward(outsideLeft, outsideRight, right.getLocalAddress(), left.getLocalAddress());
            forward(outsideRight, outsideLeft, left.getLocalAddress(), right.getLocalAddress());
            RtcSignalingSession offerer = new RtcSignalingSession(true);
            RtcSignalingSession answerer = new RtcSignalingSession(true);
            IceCandidate leftReflexive = IceCandidate.serverReflexive(left.getLocalAddress(), leftMapped, loopback);
            IceCandidate rightReflexive = IceCandidate.serverReflexive(right.getLocalAddress(), rightMapped, loopback);
            String offer = left.getSdpWriter().createOffer(1).replace(IceCandidate.host(left.getLocalAddress()).getText(), leftReflexive.getText());
            String answer = right.getSdpWriter().createAnswer(1, SdpDescription.parse(offer), false)
                    .replace(IceCandidate.host(right.getLocalAddress()).getText(), rightReflexive.getText());
            offerer.setLocal(Type.OFFER, offer);
            answerer.setRemote(Type.OFFER, offer);
            answerer.setLocal(Type.ANSWER, answer);
            offerer.setRemote(Type.ANSWER, answer);
            Check.equal(left.getLocalAddress().getPort(), leftReflexive.getRelatedPort(), "server-reflexive candidate retains the base port");
            Check.isTrue(left.connect(offerer.getCurrentLocal(), offerer.getCurrentRemote()), "offerer starts server-reflexive ICE");
            Check.isTrue(right.connect(answerer.getCurrentLocal(), answerer.getCurrentRemote()), "answerer starts server-reflexive ICE");
            await(left, "connected");
            await(right, "connected");
            Check.equal(rightMapped, left.getSelectedAddress(), "offerer selected the translated remote port");
            Check.equal(leftMapped, right.getSelectedAddress(), "answerer selected the translated remote port");
            byte[] leftData = { 7, 0, 9 };
            byte[] rightData = { 0, 6, 4 };
            left.sendApplication(leftData);
            right.sendApplication(rightData);
            Check.isTrue(Arrays.equals(leftData, awaitApplication(right)), "authenticated data to answerer crossed two different base ports");
            Check.isTrue(Arrays.equals(rightData, awaitApplication(left)), "authenticated data to offerer crossed two different base ports");
        } finally {
            left.close();
            right.close();
            outsideLeft.close();
            outsideRight.close();
        }
    }

    /** Nominates the TURN route if a real UDP gate drops the competing direct path. / 실제 UDP 게이트가 경쟁 직접 경로를 버리면 TURN 경로를 지명한다.
     * @throws Exception if the relay allocation or ICE and DTLS exchange fails / 릴레이 할당 또는 ICE·DTLS 교환 실패 시 */
    public void testDtlsFallsBackFromDirectToTurn() throws Exception {
        requireModule();
        TurnTestServer server = new TurnTestServer();
        InetAddress loopback = server.address().getAddress();
        SecureRandom random = new SecureRandom();
        RtcHostTransport left = new RtcHostTransport(loopback, random);
        RtcHostTransport right = new RtcHostTransport(loopback, random);
        DatagramSocket gate = new DatagramSocket(new InetSocketAddress(loopback, 0));
        try {
            InetSocketAddress ingress = (InetSocketAddress) gate.getLocalSocketAddress();
            IceCandidate relay = left.gatherRelay(server.address(), TurnTestServer.USERNAME, TurnTestServer.PASSWORD);
            Check.equal("relay", relay.getType(), "allocation becomes a relay candidate");
            Check.equal(server.relayed(), relay.getEndpoint(), "SDP candidate uses the peer-facing UDP port");
            Check.equal(left.getLocalAddress().getPort(), relay.getRelatedPort(), "TURN related transport is the observed client port");
            byte[] leftData = { 3, 1, 4, 8 };
            byte[] rightData = { 0, 5, 9 };
            gateTurnTraffic(gate, server.relayed(), right.getLocalAddress());
            String offer = left.getSdpWriter().createOffer(1);
            Check.isTrue(offer.contains(relay.getText()), "relay candidate is included in the local offer");
            IceCandidate advertised = IceCandidate.parse("gate 1 udp 300 127.0.0.1 " + ingress.getPort() + " typ relay");
            String receivedOffer = offer.replace("a=" + IceCandidate.host(left.getLocalAddress()).getText() + "\r\n", "")
                    .replace(relay.getText(), advertised.getText());
            String answer = right.getSdpWriter().createAnswer(1, SdpDescription.parse(receivedOffer), false)
                    .replace(IceCandidate.host(right.getLocalAddress()).getText(), IceCandidate.host(ingress).getText());
            RtcSignalingSession offerer = new RtcSignalingSession(true);
            RtcSignalingSession answerer = new RtcSignalingSession(true);
            offerer.setLocal(Type.OFFER, offer);
            answerer.setRemote(Type.OFFER, receivedOffer);
            answerer.setLocal(Type.ANSWER, answer);
            offerer.setRemote(Type.ANSWER, answer);
            Check.isTrue(left.connect(offerer.getCurrentLocal(), offerer.getCurrentRemote()), "offerer checks direct and TURN paths");
            Check.isTrue(right.connect(answerer.getCurrentLocal(), answerer.getCurrentRemote()), "answerer checks advertised remote relay");
            await(left, "connected");
            await(right, "connected");
            Check.isTrue(left.isUsingRelay(), "direct timeout selects the validated local relay");
            Check.isFalse(right.isUsingRelay(), "remote relay interoperates with an ordinary local host socket");
            left.sendApplication(leftData);
            right.sendApplication(rightData);
            Check.isTrue(Arrays.equals(leftData, awaitApplication(right)), "relay carries authenticated outgoing DTLS application bytes");
            Check.isTrue(Arrays.equals(rightData, awaitApplication(left)), "relay carries authenticated incoming DTLS application bytes");
            left.close();
            await(right, "closed");
            Check.isTrue(server.awaitDeletion(), "closing the selected route deletes its TURN allocation");
        } finally {
            left.close();
            right.close();
            gate.close();
            server.close();
        }
    }

    /** Prefers direct candidates when they validate even if the peer also has a local relay. / 로컬 릴레이가 있어도 직접 후보가 검증되면 직접 쌍을 우선한다.
     * @throws Exception if local negotiation fails / 로컬 협상 실패 시 */
    public void testDirectPathPreferredOverAvailableTurn() throws Exception {
        requireModule();
        TurnTestServer server = new TurnTestServer();
        RtcHostTransport left = new RtcHostTransport(server.address().getAddress(), new SecureRandom());
        RtcHostTransport right = new RtcHostTransport(server.address().getAddress(), new SecureRandom());
        try {
            left.gatherRelay(server.address(), TurnTestServer.USERNAME, TurnTestServer.PASSWORD);
            negotiate(left, right, false);
            await(left, "connected");
            await(right, "connected");
            Check.isFalse(left.isUsingRelay(), "higher-priority direct candidate wins");
            Check.equal(left.getLocalAddress(), right.getSelectedAddress(), "right authenticates direct peer source");
        } finally {
            left.close();
            right.close();
            server.close();
        }
    }

    /** Creates a local UDP topology where only the relay reaches the answerer. / 릴레이만 응답 피어에 도착하는 로컬 UDP 연결을 만든다.
     * @param gate socket advertised to both test peers / 두 시험 피어에게 알리는 소켓
     * @param relay actual TURN relay endpoint / 실제 TURN 릴레이 끝점
     * @param host actual answerer socket / 실제 응답 피어 소켓 */
    private static void gateTurnTraffic(final DatagramSocket gate, final InetSocketAddress relay, final InetSocketAddress host) {
        Thread worker = new Thread(new Runnable() {
            public void run() {
                byte[] wire = new byte[65535];
                DatagramPacket packet = new DatagramPacket(wire, wire.length);
                try {
                    while (!gate.isClosed()) { // 직접 제안자의 패킷은 버리고 릴레이와 응답자의 데이터그램만 전달한다.
                        packet.setLength(wire.length);
                        gate.receive(packet);
                        if (relay.equals(packet.getSocketAddress())) {
                            gate.send(new DatagramPacket(wire, packet.getLength(), host));
                        } else if (host.equals(packet.getSocketAddress())) {
                            gate.send(new DatagramPacket(wire, packet.getLength(), relay));
                        }
                    }
                } catch (IOException e) {
                    gate.close();
                }
            }
        }, "test-turn-only-topology");
        worker.setDaemon(true);
        worker.start();
    }

    /** Moves peer datagrams across one direction of the translation fixture. / 변환 시험 장치의 한 방향으로 피어 데이터그램을 전달한다.
     * @param receive socket at the destination's advertised mapping / 대상의 공개 매핑에서 수신하는 소켓
     * @param send socket at the source's advertised mapping / 출처의 공개 매핑에서 송신하는 소켓
     * @param source allowed base endpoint / 허용한 기반 출처
     * @param destination actual base destination / 실제 기반 대상 */
    private static void forward(final DatagramSocket receive, final DatagramSocket send,
            final InetSocketAddress source, final InetSocketAddress destination) {
        Thread worker = new Thread(new Runnable() {
            public void run() {
                byte[] wire = new byte[65535];
                DatagramPacket packet = new DatagramPacket(wire, wire.length);
                try {
                    while (!receive.isClosed()) { // 송신 피어의 매핑 포트에서만 반대편의 기반 소켓으로 내보낸다.
                        packet.setLength(wire.length);
                        receive.receive(packet);
                        if (source.equals(packet.getSocketAddress())) {
                            send.send(new DatagramPacket(wire, packet.getLength(), destination));
                        }
                    }
                } catch (IOException e) {
                    receive.close();
                }
            }
        }, "test-ice-port-translate");
        worker.setDaemon(true);
        worker.start();
    }

    /** Uses a working fallback when the highest SDP host candidate is silent. / SDP의 가장 높은 호스트 후보가 응답하지 않을 때 연결 가능한 다음 후보를 사용한다.
     * @throws Exception if the host or DTLS handshake fails / 호스트 또는 DTLS 핸드셰이크 실패 시 */
    public void testDtlsFallsBackToNextAuthenticatedHostCandidate() throws Exception {
        requireModule();
        InetAddress loopback = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
        SecureRandom random = new SecureRandom();
        RtcHostTransport left = new RtcHostTransport(loopback, random);
        try {
            RtcHostTransport right = new RtcHostTransport(loopback, random);
            DatagramSocket silent = new DatagramSocket(new InetSocketAddress(loopback, 0));
            try {
                RtcSignalingSession offerer = new RtcSignalingSession(true);
                RtcSignalingSession answerer = new RtcSignalingSession(true);
                String offer = left.getSdpWriter().createOffer(1);
                String answer = right.getSdpWriter().createAnswer(1, SdpDescription.parse(offer), false);
                String extra = "a=candidate:slow 1 udp 2147483647 127.0.0.1 " + silent.getLocalPort() + " typ host\r\n";
                answer += extra;
                offerer.setLocal(Type.OFFER, offer);
                answerer.setRemote(Type.OFFER, offer);
                answerer.setLocal(Type.ANSWER, answer);
                offerer.setRemote(Type.ANSWER, answer);
                Check.isTrue(left.connect(offerer.getCurrentLocal(), offerer.getCurrentRemote()), "offerer schedules both host checks");
                Check.isTrue(right.connect(answerer.getCurrentLocal(), answerer.getCurrentRemote()), "answerer starts host check");
                await(left, "connected");
                await(right, "connected");
                Check.equal(right.getLocalAddress(), left.getSelectedAddress(), "responsive lower-priority candidate selected");
                byte[] payload = { 1, 2, 3 };
                left.sendApplication(payload);
                Check.isTrue(Arrays.equals(payload, awaitApplication(right)), "fallback candidate carries authenticated DTLS");
            } finally {
                silent.close();
                right.close();
            }
        } finally {
            left.close();
        }
    }

    /** Rejects a certificate that does not match the SDP even after ICE selected a path. / ICE가 경로를 선택한 뒤에도 SDP와 맞지 않는 인증서를 거부한다.
     * @throws Exception on unexpected negotiation failure / 예상치 못한 협상 실패 시 */
    public void testMismatchedSdpFingerprintCannotDeliverApplicationData() throws Exception {
        requireModule();
        InetAddress loopback = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
        SecureRandom random = new SecureRandom();
        RtcHostTransport offerer = new RtcHostTransport(loopback, random);
        try {
            RtcHostTransport answerer = new RtcHostTransport(loopback, random);
            try {
                negotiate(offerer, answerer, true);
                await(offerer, "failed");
                Check.equal(0, offerer.drainApplication().length, "unauthenticated peer produced no application payload");
            } finally {
                answerer.close();
            }
        } finally {
            offerer.close();
        }
    }

    /** Confirms direction, authentication gating and closure of the selected path's media exporter. / 선택 경로 미디어 키의 방향, 인증 조건과 종료를 확인한다.
     * @throws Exception on unexpected socket or handshake failure / 예상치 못한 소켓 또는 핸드셰이크 실패 시 */
    public void testSelectedMediaKeysHaveOppositePeerDirections() throws Exception {
        requireModule();
        InetAddress address = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
        SecureRandom random = new SecureRandom();
        RtcHostTransport offerer = new RtcHostTransport(address, random);
        try {
            RtcHostTransport answerer = new RtcHostTransport(address, random);
            try {
                Check.equal(null, offerer.mediaKeys(), "SRTP keys unavailable before DTLS");
                negotiateVideo(offerer, answerer, true, true);
                await(offerer, "connected");
                await(answerer, "connected");
                RtcDtlsTransport.SrtpKeys left = offerer.mediaKeys();
                RtcDtlsTransport.SrtpKeys right = answerer.mediaKeys();
                try {
                    Check.isTrue(Arrays.equals(left.sendKey, right.receiveKey), "server media key matches client receive");
                    Check.isTrue(Arrays.equals(left.receiveKey, right.sendKey), "client media key matches server receive");
                    Check.isTrue(Arrays.equals(left.sendSalt, right.receiveSalt), "server media salt matches client receive");
                    Check.isTrue(Arrays.equals(left.receiveSalt, right.sendSalt), "client media salt matches server receive");
                    Check.isFalse(Arrays.equals(left.sendKey, left.receiveKey), "independent directional master keys");
                } finally {
                    left.clear();
                    right.clear();
                }
                offerer.close();
                await(answerer, "closed");
                Check.equal(null, offerer.mediaKeys(), "closed media path no longer exports keys");
                Check.equal(null, answerer.mediaKeys(), "remote closure ends media key export");
            } finally {
                answerer.close();
            }
        } finally {
            offerer.close();
        }
    }

    /** Gets protected VP8 and feedback through the same selected route, including loss and remote close. / 같은 선택 경로에서 보호 VP8과 피드백을 받고 유실과 원격 종료도 확인한다.
     * @throws Exception if selected media cannot be exchanged / 선택 미디어를 교환할 수 없을 때 */
    public void testVp8AndCompoundPliOnSelectedIcePath() throws Exception {
        requireModule();
        InetAddress address = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
        SecureRandom random = new SecureRandom();
        RtcHostTransport offerer = new RtcHostTransport(address, random);
        try {
            RtcHostTransport answerer = new RtcHostTransport(address, random);
            try {
                long source = negotiateVideo(offerer, answerer, false);
                await(offerer, "connected");
                await(answerer, "connected");
                offerer.sendVideo(vp8(source, 1, true));
                Check.isTrue(waitForVideo(answerer).isKeyFrame(), "initial authenticated key picture");
                offerer.sendVideo(vp8(source, 3, false));
                awaitPictureLoss(offerer);
                Check.equal(0, answerer.drainVideo().length, "inter frame after missing references was withheld");
                offerer.sendVideo(vp8(source, 4, true));
                Check.isTrue(Arrays.equals(new byte[] { 0, 42, 84 }, waitForVideo(answerer).getData()), "replacement key picture bytes");
                // 소비를 멈추고 인터 화면 다섯 개를 보내 수신 버퍼가 넘치면 복구를 요청하는지 확인한다.
                for (int i = 5; i <= 9; i++) {
                    offerer.sendVideo(vp8(source, i, false));
                }
                awaitPictureLoss(offerer);
                Check.equal(0, answerer.drainVideo().length, "slow decoder drops a whole dependency chain");
                offerer.sendVideo(vp8(source, 10, true));
                Check.isTrue(waitForVideo(answerer).isKeyFrame(), "video resumes from a fresh key frame after queue overflow");
                offerer.sendVideo(vp8(source, 11, false));
                offerer.close();
                await(answerer, "closed");
                Check.equal(0, answerer.drainVideo().length, "remote close cleared the media queue");
                Check.isFalse(answerer.consumePictureLoss(), "remote close cleared control feedback");
                DatagramSocket socket = new DatagramSocket(answerer.getLocalAddress());
                socket.close();
            } finally {
                answerer.close();
            }
        } finally {
            offerer.close();
        }
    }

    /** Checks that declining video leaves the candidate unused and does not export media keys. / 비디오 거절 뒤 후보를 사용하지 않고 미디어 키를 내보내지 않는지 확인한다.
     * @throws Exception if binding or negotiation fails / 바인딩 또는 협상에 실패할 때 */
    public void testRejectedVideoDoesNotActivateIceOrMedia() throws Exception {
        requireModule();
        InetAddress address = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
        SecureRandom random = new SecureRandom();
        RtcHostTransport left = new RtcHostTransport(address, random);
        try {
            RtcHostTransport right = new RtcHostTransport(address, random);
            try {
                RtcSignalingSession offerer = new RtcSignalingSession(true);
                String offer = left.createVideoOffer(1, true, false, true);
                String answer = right.getSdpWriter().createAnswer(1, SdpDescription.parse(offer), false);
                offerer.setLocal(Type.OFFER, offer);
                offerer.setRemote(Type.ANSWER, answer);
                Check.isFalse(left.connect(offerer.getCurrentLocal(), offerer.getCurrentRemote()), "declined video is not selected");
                Check.equal(IceHostConnection.State.NEW, left.getIceState(), "no ICE checks for a declined video section");
                Check.equal(null, left.mediaKeys(), "no SRTP on the declined candidate");
            } finally {
                right.close();
            }
        } finally {
            left.close();
        }
    }

    /** Receives complete fragmented VP8 over an authenticated UDP route. / 인증 UDP 경로에서 분할된 VP8을 완전히 받는다.
     * @throws Exception on setup, negotiation or delivery failure / 설정·협상 또는 전달 실패 시 */
    public void testVp8PacketizerSendsProtectedFragments() throws Exception {
        requireModule();
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        RtcHostTransport left = new RtcHostTransport(loopback, new SecureRandom());
        RtcHostTransport right = new RtcHostTransport(loopback, new SecureRandom());
        try {
            negotiateVideo(left, right, false);
            await(left, "connected");
            await(right, "connected");
            byte[] frame = new byte[5000];
            for (int i = 1; i < frame.length; i++) { // 여러 보호 패킷에 걸쳐 서로 다른 조각 내용을 넣는다.
                frame[i] = (byte) (i * 7);
            }
            long now = System.nanoTime();
            left.sendVideoFrame(frame, now);
            Vp8RtpAssembler.Frame first = waitForVideo(right);
            Check.isTrue(Arrays.equals(frame, first.getData()), "receiver authenticated and assembled the entire picture");
            left.sendVideoFrame(frame, now + TimeUnit.MILLISECONDS.toNanos(20));
            Vp8RtpAssembler.Frame second = waitForVideo(right);
            Check.equal(1800L, (second.getTimestamp() - first.getTimestamp()) & 0xffffffffL, "capture interval maps to 90 kHz");
            Check.equal((first.getPictureId() + 1) & 0x7fff, second.getPictureId(), "next picture after multi-UDP delivery");
            Check.isFalse(right.canSendVideo(), "receive-only peer does not send VP8");
        } finally {
            left.close();
            right.close();
        }
    }

    /** Exchanges audio and video simultaneously over one authenticated association. / 인증 연관 하나에서 오디오와 영상을 동시에 교환한다.
     * @throws Exception on setup, negotiation or media delivery failure / 설정·협상 또는 미디어 전달이 실패하면 발생 */
    public void testSharedPathExchangesBundledAudioAndVideo() throws Exception {
        requireModule();
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        RtcHostTransport left = new RtcHostTransport(loopback, new SecureRandom());
        RtcHostTransport right = new RtcHostTransport(loopback, new SecureRandom());
        try {
            RtcSignalingSession initiator = new RtcSignalingSession(true);
            RtcSignalingSession responder = new RtcSignalingSession(true);
            String offer = left.createMediaOffer(1, true, true);
            String answer = right.createMediaAnswer(1, SdpDescription.parse(offer), false, true, true);
            initiator.setLocal(Type.OFFER, offer);
            responder.setRemote(Type.OFFER, offer);
            responder.setLocal(Type.ANSWER, answer);
            initiator.setRemote(Type.ANSWER, answer);
            Check.isTrue(left.connect(initiator.getCurrentLocal(), initiator.getCurrentRemote()), "shared offerer ICE check started");
            Check.isTrue(right.connect(responder.getCurrentLocal(), responder.getCurrentRemote()), "shared answerer ICE check started");
            await(left, "connected");
            await(right, "connected");
            Check.equal("0", left.getAudioMid(), "audio tag is retained");
            Check.equal("1", right.getVideoMid(), "video has its own MID");
            byte[] leftFrame = {0, 4, 2, 6};
            byte[] rightFrame = {0, 9, 20, 8};
            left.sendAudio(new short[] {988});
            right.sendVideoFrame(rightFrame, System.nanoTime());
            left.sendVideoFrame(leftFrame, System.nanoTime());
            right.sendAudio(new short[] {-988});
            Check.equal(988, firstAudio(right), "right receives only the left PCM");
            Check.equal(-988, firstAudio(left), "left receives only the right PCM");
            Check.isTrue(Arrays.equals(leftFrame, waitForVideo(right).getData()), "right receives the separate VP8 source");
            Check.isTrue(Arrays.equals(rightFrame, waitForVideo(left).getData()), "left receives the separate VP8 source");
            left.close();
            await(right, "closed");
            Check.isFalse(right.canReceiveAudio(), "shared DTLS closure stops audio");
            Check.isFalse(right.canReceiveVideo(), "shared DTLS closure stops video");
        } finally {
            left.close();
            right.close();
        }
    }

    /** Waits for the first authenticated PCM block. / 첫 인증 PCM 블록을 기다린다.
     * @param transport negotiated media route / 협상 미디어 경로
     * @return first decoded sample / 첫 복호 표본
     * @throws InterruptedException if the test is interrupted / 시험이 중단되면 발생 */
    private static int firstAudio(RtcHostTransport transport) throws InterruptedException {
        long start = System.nanoTime();
        while (System.nanoTime() - start < TimeUnit.SECONDS.toNanos(3)) { // 선택 UDP 경로의 수신 작업자가 오디오를 처리할 때까지 기다린다.
            RtcAudioBlock[] received = transport.drainAudio();
            if (received.length > 0) {
                return received[0].getSamples()[0];
            }
            Thread.sleep(10);
        }
        throw new AssertionError("No authenticated bundled PCM block");
    }

    /** Exchanges active send-only and receive-only video descriptions on the chosen transports. / 선택한 전송에서 송신 전용과 수신 전용 영상 설명을 교환한다.
     * @param offerer RTP sender / RTP 송신자
     * @param answerer RTP receiver / RTP 수신자
     * @param reducedSize whether the offer enables reduced-size RTCP / 제안의 축소 크기 RTCP 허용 여부
     * @return offered unsigned synchronization source / 제안한 부호 없는 동기 출처 */
    static long negotiateVideo(RtcHostTransport offerer, RtcHostTransport answerer, boolean reducedSize) {
        return negotiateVideo(offerer, answerer, reducedSize, false);
    }

    /** Exchanges descriptions with an optionally private remote address in the receiver's copy of the offer. / 수신 제안 복사본에서 선택적으로 비공개 원격 주소를 사용해 설명을 교환한다.
     * @param offerer RTP sender / RTP 송신자
     * @param answerer RTP receiver / RTP 수신자
     * @param reducedSize whether the offer enables reduced-size RTCP / 제안의 축소 크기 RTCP 허용 여부
     * @param privateHost whether the candidate address is obfuscated as an mDNS name / 후보 주소를 mDNS 이름으로 가릴지 여부
     * @return offered unsigned synchronization source / 제안한 부호 없는 동기 출처 */
    private static long negotiateVideo(RtcHostTransport offerer, RtcHostTransport answerer, boolean reducedSize, boolean privateHost) {
        RtcSignalingSession left = new RtcSignalingSession(true);
        RtcSignalingSession right = new RtcSignalingSession(true);
        String offer = offerer.createVideoOffer(1, true, false, reducedSize);
        if (privateHost) {
            String host = offerer.getLocalAddress().getAddress().getHostAddress();
            offer = offer.replace(" " + host + " ", " host-for-interop.local ");
        }
        SdpDescription parsed = SdpDescription.parse(offer);
        String answer = answerer.createVideoAnswer(1, parsed, false, false, true);
        left.setLocal(Type.OFFER, offer);
        right.setRemote(Type.OFFER, offer);
        right.setLocal(Type.ANSWER, answer);
        left.setRemote(Type.ANSWER, answer);
        Check.isTrue(offerer.connect(left.getCurrentLocal(), left.getCurrentRemote()), "video offerer starts media ICE");
        Check.isTrue(answerer.connect(right.getCurrentLocal(), right.getCurrentRemote()), "video answerer starts media ICE");
        Check.equal(RtcRtpAttributes.Direction.RECEIVE, RtcVp8Sdp.read(SdpDescription.parse(answer), -1).direction, "receive-only answer");
        return RtcVp8Sdp.read(parsed, -1).source;
    }

    /** Creates a complete sample VP8 RTP picture. / 완전한 시험용 VP8 RTP 화면을 만든다.
     * @param source negotiated RTP stream identifier / 협상한 RTP 스트림 식별자
     * @param sequence outgoing RTP sequence / 송신 RTP 순번
     * @param key whether the synthetic VP8 tag describes a key picture / 합성 VP8 태그가 키 화면을 나타내는지 여부
     * @return complete synthetic RTP packet / 완전한 합성 RTP 패킷 */
    static byte[] vp8(long source, int sequence, boolean key) {
        return ByteBuffer.allocate(16).put((byte) 0x80).put((byte) 0xe0).putShort((short) sequence)
                .putInt(sequence * 3000).putInt((int) source).put((byte) 0x10)
                .put((byte) (key ? 0 : 1)).put((byte) 42).put((byte) 84).array();
    }

    /** Waits for a picture received through the selected UDP socket. / 선택 UDP 소켓으로 수신한 화면을 기다린다.
     * @param peer receiver of the video picture / 비디오 화면의 수신자
     * @return first available encoded VP8 picture / 처음 사용할 수 있는 인코딩 VP8 화면
     * @throws InterruptedException when interrupted / 중단되면 */
    private static Vp8RtpAssembler.Frame waitForVideo(RtcHostTransport peer) throws InterruptedException {
        long start = System.nanoTime();
        // UDP 수신 스레드가 VP8 화면을 재조립할 때까지 짧게 대기한다.
        while (System.nanoTime() - start < TimeUnit.SECONDS.toNanos(3)) {
            Vp8RtpAssembler.Frame[] frames = peer.drainVideo();
            if (frames.length != 0) {
                return frames[0];
            }
            Thread.sleep(10);
        }
        throw new AssertionError("No authenticated VP8 frame");
    }

    /** Waits until the sender accepts a protected picture loss report. / 송신자가 보호한 화면 손실 보고를 받을 때까지 기다린다.
     * @param peer media sender and feedback receiver / 미디어 송신자 겸 피드백 수신자
     * @throws InterruptedException when interrupted / 중단되면 */
    private static void awaitPictureLoss(RtcHostTransport peer) throws InterruptedException {
        long start = System.nanoTime();
        // 역방향 SRTCP 피드백이 도착하는 동안 대기한다.
        while (System.nanoTime() - start < TimeUnit.SECONDS.toNanos(3)) {
            if (peer.consumePictureLoss()) {
                return;
            }
            Thread.sleep(10);
        }
        throw new AssertionError("No authenticated picture loss report");
    }

    /** Reports the expected optional-module skip in browser-only Maven test runs. / 브라우저 전용 Maven 시험에서 선택 모듈이 없으면 건너뛴 사유를 알린다. */
    private static void requireModule() {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("The optional swingwebpanel-tls13.jar is needed on this test's runtime classpath");
        }
    }

    /** Exchanges SDP, optionally substituting a mismatching answer fingerprint for the offerer. / SDP를 교환하며 선택에 따라 제안자가 받는 응답 지문을 다른 값으로 바꾼다.
     * @param offerer first peer / 첫 피어
     * @param answerer second peer / 둘째 피어
     * @param mismatch whether to substitute the received fingerprint / 수신한 지문을 바꿀지 여부 */
    private static void negotiate(RtcHostTransport offerer, RtcHostTransport answerer, boolean mismatch) {
        RtcSignalingSession left = new RtcSignalingSession(true);
        RtcSignalingSession right = new RtcSignalingSession(true);
        String offer = offerer.getSdpWriter().createOffer(1);
        String answer = answerer.getSdpWriter().createAnswer(1, SdpDescription.parse(offer), false);
        left.setLocal(Type.OFFER, offer);
        right.setRemote(Type.OFFER, offer);
        right.setLocal(Type.ANSWER, answer);
        if (mismatch) { // 실제 서버 인증서와 다른 유효 형식의 SDP 지문을 합성한다.
            answer = answer.replaceFirst("(?m)^a=fingerprint:sha-256 [A-F0-9:]+",
                    "a=fingerprint:sha-256 00:00:00:00:00:00:00:00:00:00:00:00:00:00:00:00:"
                    + "00:00:00:00:00:00:00:00:00:00:00:00:00:00:00:00");
        }
        left.setRemote(Type.ANSWER, answer);
        Check.isTrue(offerer.connect(left.getCurrentLocal(), left.getCurrentRemote()), "offerer begins ICE");
        Check.isTrue(answerer.connect(right.getCurrentLocal(), right.getCurrentRemote()), "answerer begins ICE");
    }

    /** Waits for the DTLS state published by the candidate socket thread. / 후보 소켓 스레드가 DTLS 상태를 게시할 때까지 기다린다.
     * @param transport peer transport / 피어 전송
     * @param wanted expected lowercase DTLS state / 기대하는 소문자 DTLS 상태
     * @throws InterruptedException when interrupted / 중단되면 */
    static void await(RtcHostTransport transport, String wanted) throws InterruptedException {
        long start = System.nanoTime();
        while (!wanted.equals(transport.getDtlsState()) && System.nanoTime() - start < TimeUnit.SECONDS.toNanos(8)) {
            Thread.sleep(10); // 두 네트워크 스레드가 핸드셰이크를 교환하도록 기다린다.
        }
        Check.equal(wanted, transport.getDtlsState(), "DTLS state on the selected ICE route");
    }

    /** Waits for an authenticated application packet. / 인증한 응용 패킷을 기다린다.
     * @param transport receiving peer / 수신 피어
     * @return first authenticated payload / 처음 인증한 페이로드
     * @throws Exception if receiving fails or times out / 수신이 실패하거나 시간이 초과되면 */
    private static byte[] awaitApplication(RtcHostTransport transport) throws Exception {
        long start = System.nanoTime();
        while (System.nanoTime() - start < TimeUnit.SECONDS.toNanos(3)) { // 선택한 소켓의 응용 데이터가 도착할 때까지 확인한다.
            byte[][] payloads = transport.drainApplication();
            if (payloads.length > 0) {
                return payloads[0];
            }
            Thread.sleep(10);
        }
        throw new AssertionError("No authenticated application datagram");
    }
}
