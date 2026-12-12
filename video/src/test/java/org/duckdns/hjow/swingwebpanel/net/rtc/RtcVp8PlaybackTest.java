package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.media.audio.ArrayByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.webm.WebmFile;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoDecoder;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Type;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.video.WebmVideoProvider;

/** Tests decoded VP8 pictures received over the selected SRTP socket. / 선택 SRTP 소켓으로 받은 VP8 화면을 복호해 검증한다. */
public final class RtcVp8PlaybackTest {
    /** Initial RTP timestamp chosen to exercise rollover. / RTP 타임스탬프 넘김을 시험할 초기 값. */
    private static final long BASE = 0xfffff000L;
    /** Clock ticks per picture in the real fixture. / 실제 시험 자료의 화면당 시계 틱. */
    private static final int TICKS = 7500;

    /** Creates the suite. / 시험 모음을 만든다. */
    public RtcVp8PlaybackTest() {
    }

    /** Decodes actual WebM frames sent by a Java 6 peer and recovers after a sequence gap. / Java 6 피어가 보낸 실제 WebM 화면을 복호하고 순번 공백 뒤에 복구한다.
     * @throws Exception if the transport, fixture or decoder fails / 전송, 자료 또는 복호기에 실패할 때 */
    public void testRealFixtureOverNegotiatedSrtp() throws Exception {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("Run with the optional swingwebpanel-tls13.jar to test live VP8 and DTLS together");
        }
        byte[] fixture = fixture();
        WebmFile.Track track = WebmFile.parseVideoSource(new ArrayByteSource(fixture), 100).getTracks().get(0);
        Check.equal("V_VP8", track.getCodecId(), "fixture contains VP8");
        InetAddress loopback = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
        SecureRandom random = new SecureRandom();
        RtcHostTransport sender = new RtcHostTransport(loopback, random);
        try {
            RtcHostTransport receiver = new RtcHostTransport(loopback, random);
            try {
                long source = negotiate(sender, receiver);
                WebmVideoProvider provider = new WebmVideoProvider();
                RtcLiveVideo live = receiver.openVideoPlayback(provider, null);
                LiveVideoDecoder expected = provider.openVp8Stream();
                try {
                    waitConnected(sender);
                    waitConnected(receiver);
                    byte[] key = packet(fixture, track, 0);
                    int next = send(sender, source, 12, 0, key);
                    compare(expected.decode(key, true), waitPicture(live, 0).getImage());
                    byte[] inter = packet(fixture, track, 1);
                    next = send(sender, source, next, 1, inter);
                    compare(expected.decode(inter, false), waitPicture(live, 1).getImage());
                    next = send(sender, source, next + 1, 3, packet(fixture, track, 3));
                    waitPictureLoss(sender);
                    Check.equal(Double.valueOf(TICKS / 90000.0), Double.valueOf(live.getPicture().getSeconds()),
                            "damaged references did not replace the last displayed picture");
                    byte[] recovery = packet(fixture, track, 6);
                    send(sender, source, next, 6, recovery);
                    compare(expected.decode(recovery, true), waitPicture(live, 6).getImage());
                    sender.close();
                    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                    while (!live.isEnded() && System.nanoTime() - deadline < 0) { // 닫힘 통지 뒤 복호 스레드 정리를 기다린다.
                        Thread.sleep(10);
                    }
                    Check.isTrue(live.isEnded(), "remote close ended the live video track");
                    Check.equal(null, live.getPicture(), "last image cleared on shutdown");
                } finally {
                    expected.close();
                    live.close();
                }
            } finally {
                receiver.close();
            }
        } finally {
            sender.close();
        }
    }

    /** Exchanges and applies video-only SDP on the two transports. / 두 전송에서 영상 전용 SDP를 교환하고 적용한다.
     * @param sender media sender / 미디어 송신자
     * @param receiver media receiver / 미디어 수신자
     * @return SDP source identifier / SDP 출처 식별자 */
    private static long negotiate(RtcHostTransport sender, RtcHostTransport receiver) {
        String offer = sender.createVideoOffer(1, true, false, true);
        SdpDescription sdp = SdpDescription.parse(offer);
        String answer = receiver.createVideoAnswer(1, sdp, false, false, true);
        RtcSignalingSession left = new RtcSignalingSession(true);
        RtcSignalingSession right = new RtcSignalingSession(true);
        left.setLocal(Type.OFFER, offer);
        right.setRemote(Type.OFFER, offer);
        right.setLocal(Type.ANSWER, answer);
        left.setRemote(Type.ANSWER, answer);
        Check.isTrue(sender.connect(left.getCurrentLocal(), left.getCurrentRemote()), "ICE selected by video offer");
        Check.isTrue(receiver.connect(right.getCurrentLocal(), right.getCurrentRemote()), "ICE selected by video answer");
        return RtcVp8Sdp.read(sdp, -1).source;
    }

    /** Sends one original compressed frame in small VP8 RTP fragments. / 원래 압축 화면 하나를 작은 VP8 RTP 조각으로 보낸다.
     * @param sender secured sender / 보호 송신자
     * @param source RTP SSRC / RTP SSRC
     * @param sequence first RTP sequence / 첫 RTP 순번
     * @param frame picture index for timestamp generation / 타임스탬프 생성용 화면 위치
     * @param data complete compressed frame / 완전한 압축 화면
     * @return next available sequence / 다음 사용 가능한 순번
     * @throws Exception if secure sending fails / 보호 송신에 실패할 때 */
    private static int send(RtcHostTransport sender, long source, int sequence, int frame, byte[] data) throws Exception {
        for (int offset = 0; offset < data.length; offset += 400) { // 압축 화면을 400바이트 이하의 조각으로 분할한다.
            int length = Math.min(400, data.length - offset);
            int type = offset + length == data.length ? 0xe0 : 96;
            byte[] packet = ByteBuffer.allocate(13 + length).put((byte) 0x80).put((byte) type).putShort((short) sequence++)
                    .putInt((int) (BASE + frame * TICKS)).putInt((int) source).put((byte) (offset == 0 ? 0x10 : 0))
                    .put(data, offset, length).array();
            sender.sendVideo(packet);
        }
        return sequence;
    }

    /** Waits for ICE and DTLS authentication to finish. / ICE와 DTLS 인증이 끝날 때까지 기다린다.
     * @param route peer route / 피어 경로
     * @throws InterruptedException if interrupted / 작업이 중단되면 */
    private static void waitConnected(RtcHostTransport route) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        while (!"connected".equals(route.getDtlsState()) && System.nanoTime() - deadline < 0) { // DTLS 비행이 오가는 동안 기다린다.
            Thread.sleep(10);
        }
        Check.equal("connected", route.getDtlsState(), "authenticated video path");
    }

    /** Waits for a particular frame in the unwrapped media clock. / 순번 넘김을 풀어 낸 미디어 시계에서 특정 화면을 기다린다.
     * @param live current receiving stream / 현재 수신 스트림
     * @param index frame index / 화면 위치
     * @return the matching visible picture / 해당 표시 화면
     * @throws InterruptedException if interrupted / 작업이 중단되면 */
    private static RtcLiveVideo.Picture waitPicture(RtcLiveVideo live, int index) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        double expected = index * TICKS / 90000.0;
        while (System.nanoTime() - deadline < 0) { // 복호 스레드가 해당 미디어 시각을 표시할 때까지 기다린다.
            RtcLiveVideo.Picture picture = live.getPicture();
            if (picture != null && picture.getSeconds() == expected) {
                return picture;
            }
            Thread.sleep(10);
        }
        throw new AssertionError("No decoded VP8 picture at " + expected);
    }

    /** Waits for authenticated reverse-path picture loss feedback. / 인증한 역방향 화면 손실 피드백을 기다린다.
     * @param sender VP8 sender receiving feedback / 피드백을 받는 VP8 송신자
     * @throws InterruptedException if interrupted / 작업이 중단되면 */
    private static void waitPictureLoss(RtcHostTransport sender) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() - deadline < 0) { // 인증한 피드백이 도착할 때까지 확인한다.
            if (sender.consumePictureLoss()) {
                return;
            }
            Thread.sleep(10);
        }
        throw new AssertionError("No protected PLI after VP8 frame loss");
    }

    /** Compares all decoded SDR pixels with the direct module output. / 모든 복호 SDR 픽셀을 모듈의 직접 출력과 비교한다.
     * @param expected direct VP8 decoding result / 직접 VP8 복호 결과
     * @param actual decoded live image / 복호한 실시간 이미지 */
    private static void compare(BufferedImage expected, BufferedImage actual) {
        int width = expected.getWidth();
        int height = expected.getHeight();
        Check.equal(width, actual.getWidth(), "live width");
        Check.equal(height, actual.getHeight(), "live height");
        Check.isTrue(Arrays.equals(expected.getRGB(0, 0, width, height, null, 0, width),
                actual.getRGB(0, 0, width, height, null, 0, width)), "live and direct VP8 pixels are identical");
    }

    /** Returns one compressed frame from its original WebM track. / 원래 WebM 트랙에서 압축 화면 하나를 반환한다.
     * @param fixture WebM bytes / WebM 바이트
     * @param track video packet offsets / 영상 패킷 위치
     * @param index frame index / 화면 위치
     * @return independent frame bytes / 독립 화면 바이트 */
    private static byte[] packet(byte[] fixture, WebmFile.Track track, int index) {
        int at = track.getOffset(index);
        return Arrays.copyOfRange(fixture, at, at + track.getSize(index));
    }

    /** Reads the existing VP8 motion and audio fixture. / 기존 VP8 움직임·오디오 시험 자료를 읽는다.
     * @return complete WebM bytes / 완전한 WebM 바이트
     * @throws Exception on input failure / 입력에 실패할 때 */
    private static byte[] fixture() throws Exception {
        InputStream input = RtcVp8PlaybackTest.class.getResourceAsStream("/media/vp8-motion-opus.webm");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try {
            byte[] chunk = new byte[4096];
            int count;
            while ((count = input.read(chunk)) >= 0) { // 기존 클래스패스 WebM 자료를 끝까지 읽는다.
                output.write(chunk, 0, count);
            }
            return output.toByteArray();
        } finally {
            input.close();
        }
    }
}
