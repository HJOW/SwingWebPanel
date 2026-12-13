package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Type;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.G711Payload;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.RtpPacket;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies G.711 sample clocks and a connected audio RTP route. / G.711 표본 시계와 연결한 오디오 RTP 경로를 검증한다. */
public final class RtcAudioTransportTest {
    /** Creates the audio transport suite. / 오디오 전송 시험 모음을 만든다. */
    public RtcAudioTransportTest() {
    }

    /** Verifies independent wrapping clocks and the first RTP marker. / 독립적으로 랩하는 시계와 첫 RTP 마커를 검증한다. */
    public void testSequenceAndTimestampWrap() {
        RtcG711Transport audio = new RtcG711Transport(4, -1, 98, G711Payload.PCMA, true, true, 65535, 0xfffffff0L);
        try {
            byte[] first = audio.packet(new short[160]);
            byte[] second = audio.packet(new short[20]);
            byte[] third = audio.packet(new short[10]);
            RtpPacket a = RtpPacket.parse(first, 0, first.length);
            RtpPacket b = RtpPacket.parse(second, 0, second.length);
            RtpPacket c = RtpPacket.parse(third, 0, third.length);
            Check.isTrue(a.hasMarker() && a.getSequence() == 65535, "initial segment marker and sequence");
            Check.isTrue(!b.hasMarker() && b.getSequence() == 0, "sequence wraps independently");
            Check.equal(Long.valueOf(144), Long.valueOf(b.getTimestamp()), "timestamp wraps with the first payload's length");
            Check.equal(Long.valueOf(164), Long.valueOf(c.getTimestamp()), "timestamp advances by actual sample count");
        } finally {
            audio.close();
        }
    }

    /** Tests audio authentication, reordering and duplicate rejection across the timestamp wrap. / 타임스탬프 랩에서 오디오 인증·재정렬·중복 거부를 시험한다.
     * @throws IOException if the fixture handshake fails / 시험 핸드셰이크에 실패하면 */
    public void testProtectedReorderAndAuthentication() throws IOException {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("Optional DTLS module is required for protected audio");
        }
        RtcDtlsTransport client = new RtcDtlsTransport();
        RtcDtlsTransport server = new RtcDtlsTransport();
        RtcG711Transport sent = new RtcG711Transport(4, 5, 8, G711Payload.PCMA, true, false, 30, 0xffffffffL);
        RtcG711Transport received = new RtcG711Transport(5, 4, 8, G711Payload.PCMA, false, true, 5, 6);
        try {
            client.prepare(true, new byte[][] { server.fingerprint() }, true);
            server.prepare(false, new byte[][] { client.fingerprint() }, true);
            server.start(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 6001));
            byte[][] records = client.start(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 6002));
            // 동기식 왕복으로 실제 DTLS 핸드셰이크 메시지를 서로 전달한다.
            for (int i = 0; records.length != 0 && i < 16; i++) {
                RtcDtlsTransport receiver = (i & 1) == 0 ? server : client;
                List<byte[]> outgoing = new ArrayList<byte[]>();
                for (byte[] record : records) { // 한 비행의 모든 데이터그램을 같은 끝점에 전달한다.
                    outgoing.addAll(Arrays.asList(receiver.receive(record)));
                }
                records = outgoing.toArray(new byte[outgoing.size()][]);
            }
            Check.isTrue(sent.activate(client) && received.activate(server), "uses authenticated direction keys");
            byte[] earlier = sent.protect(sent.packet(new short[] { 8 }));
            byte[] later = sent.protect(sent.packet(new short[] { 24 }));
            byte[] forged = earlier.clone();
            forged[forged.length - 1] ^= 1;
            received.receive(forged, 1);
            Check.equal(0, received.drain().length, "authentication failure cannot publish PCM");
            received.receive(later, 2);
            received.receive(earlier, 3);
            received.receive(later, 4);
            RtcAudioBlock[] queue = received.drain();
            Check.equal(2, queue.length, "replay is suppressed");
            Check.equal(Long.valueOf(0xffffffffL), Long.valueOf(queue[0].getTimestamp()), "earlier timestamp restored");
            Check.equal(24, queue[1].getSamples()[0], "A-law samples follow the original RTP clock");
        } finally {
            sent.close();
            received.close();
            client.close();
            server.close();
        }
    }

    /** Sends G.711 over actual authenticated UDP in both directions. / 실제 인증 UDP로 G.711을 양방향 전송한다.
     * @throws Exception on signaling or transport errors / 시그널링 또는 전송 오류 시 */
    public void testAudioOnSelectedDtlsPath() throws Exception {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("Optional DTLS module is required for protected audio");
        }
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        RtcHostTransport left = new RtcHostTransport(loopback, new SecureRandom());
        RtcHostTransport right = new RtcHostTransport(loopback, new SecureRandom());
        try {
            RtcSignalingSession a = new RtcSignalingSession(true);
            RtcSignalingSession b = new RtcSignalingSession(true);
            String offer = left.createAudioOffer(1, true, true);
            String answer = right.createAudioAnswer(1, SdpDescription.parse(offer), false, true, true);
            a.setLocal(Type.OFFER, offer);
            b.setRemote(Type.OFFER, offer);
            b.setLocal(Type.ANSWER, answer);
            a.setRemote(Type.ANSWER, answer);
            Check.isTrue(left.connect(a.getCurrentLocal(), a.getCurrentRemote()), "offerer checks the audio path");
            Check.isTrue(right.connect(b.getCurrentLocal(), b.getCurrentRemote()), "answerer checks the audio path");
            RtcSelectedDtlsTest.await(left, "connected");
            RtcSelectedDtlsTest.await(right, "connected");
            Check.isTrue(left.canReceiveAudio() && right.canReceiveAudio(), "both audio directions were negotiated");
            Check.equal("0", right.getAudioMid(), "expected audio MID");
            Check.equal(null, right.getVideoMid(), "audio does not publish a video MID");
            left.sendAudio(new short[] { 988, -988, 0 });
            RtcAudioBlock forward = awaitAudio(right);
            Check.equal(988, forward.getSamples()[0], "offerer audio was expanded");
            Check.equal(-988, forward.getSamples()[1], "negative sample arrived in order");
            left.sendAudio(new short[] { 0, 988 });
            Check.equal(Long.valueOf((forward.getTimestamp() + 3) & 0xffffffffL),
                    Long.valueOf(awaitAudio(right).getTimestamp()), "timestamp advances across actual protected packets");
            right.sendAudio(new short[] { -32124 });
            Check.equal(-32124, awaitAudio(left).getSamples()[0], "answerer audio arrived with the reverse SRTP key");
            right.close();
            Check.isTrue(!right.canReceiveAudio() && right.drainAudio().length == 0, "closing releases receive transport");
            try {
                right.sendAudio(new short[] { 5 });
                throw new AssertionError("Audio send after closing was accepted");
            } catch (IOException expected) {
                // 닫힌 보호 경로에는 음성 데이터를 보낼 수 없다.
            }
        } finally {
            left.close();
            right.close();
        }
    }

    /** Waits for one authenticated audio packet in the loopback test. / 루프백 시험에서 인증 오디오 패킷 하나를 기다린다.
     * @param peer receiving peer / 수신 피어
     * @return next decoded block / 다음 복호 블록
     * @throws InterruptedException if waiting is interrupted / 대기 중 중단되면 */
    private static RtcAudioBlock awaitAudio(RtcHostTransport peer) throws InterruptedException {
        long start = System.nanoTime();
        // 수신 네트워크 스레드가 새 미디어 블록을 게시할 때까지 기다린다.
        while (System.nanoTime() - start < TimeUnit.SECONDS.toNanos(3)) {
            RtcAudioBlock[] blocks = peer.drainAudio();
            if (blocks.length != 0) {
                return blocks[0];
            }
            Thread.sleep(10);
        }
        throw new AssertionError("No authenticated audio block");
    }
}
