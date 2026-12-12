package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.net.DatagramSocket;
import java.net.InetAddress;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Type;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises optional DTLS on the same UDP socket used for real ICE checks. / 실제 ICE 검사에 쓴 소켓에서 선택 DTLS를 시험한다. */
public final class RtcSelectedDtlsTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public RtcSelectedDtlsTest() {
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
        RtcHostTransport offerer = new RtcHostTransport(address, random, true);
        try {
            RtcHostTransport answerer = new RtcHostTransport(address, random, true);
            try {
                Check.equal(null, offerer.mediaKeys(), "SRTP keys unavailable before DTLS");
                negotiate(offerer, answerer, false);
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
    private static void await(RtcHostTransport transport, String wanted) throws InterruptedException {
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
