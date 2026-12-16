package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.BrowserSession;
import org.duckdns.hjow.swingwebpanel.core.HtmlPageDocument;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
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

    /** Paints an actual protected VP8 frame through video.srcObject and the Swing display list. / 보호 VP8 실제 화면을 video.srcObject와 Swing 디스플레이 리스트로 그린다.
     * @throws Exception if negotiation or rendering fails / 협상이나 렌더링에 실패할 때 */
    public void testLiveVideoElementPaintsInSwing() throws Exception {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("Run with the optional swingwebpanel-tls13.jar to render a negotiated stream");
        }
        byte[] fixture = fixture();
        WebmFile.Track track = WebmFile.parseVideoSource(new ArrayByteSource(fixture), 100).getTracks().get(0);
        byte[] first = packet(fixture, track, 0);
        LiveVideoDecoder decoder = new WebmVideoProvider().openVp8Stream();
        BufferedImage expected;
        try {
            expected = decoder.decode(first, true);
        } finally {
            decoder.close();
        }
        final SwingWebPanel panel = createPanel();
        try {
            String html = "<!doctype html><style>html,body{margin:0}video{width:96px;height:70px;display:block}</style><video id=v></video>";
            panel.setContent(html, "text/html");
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
            while (!html.equals(panel.getContent()) && System.nanoTime() - deadline < 0) { // 실제 Swing 문서의 설치를 기다린다.
                Thread.sleep(10);
            }
            Check.equal(html, panel.getContent(), "video document installed on Swing");
            String offer = createPublicOffer(panel);
            SdpDescription sdp = SdpDescription.parse(offer);
            String candidate = sdp.getMedia().get(0).getAttributes("candidate").get(0);
            InetAddress address = IceCandidate.parse(candidate).getEndpoint().getAddress();
            RtcHostTransport sender = new RtcHostTransport(address, new SecureRandom());
            try {
                String answer = sender.createVideoAnswer(1, sdp, false, true, false);
                evaluate(panel, "pc.setLocalDescription({type:'offer',sdp:receiveOffer})"
                        + ".then(()=>pc.setRemoteDescription({type:'answer',sdp:remoteSdp})).then(()=>applied=true)", answer);
                RtcSignalingSession remote = new RtcSignalingSession(true);
                remote.setRemote(Type.OFFER, offer);
                remote.setLocal(Type.ANSWER, answer);
                Check.isTrue(sender.connect(remote.getCurrentLocal(), remote.getCurrentRemote()), "sender starts selected ICE path");
                waitConnected(sender);
                awaitScript(panel, "pc.connectionState", "connected");
                Check.equal("true,true,true,stable,true", evaluate(panel, "[applied,trackEvent,pc.getReceivers().length===1,"
                        + "pc.signalingState,/a=sendonly/.test(pc.currentRemoteDescription.sdp)].join(',')", null),
                        "public peer and trusted incoming track");
                long source = RtcVp8Sdp.read(SdpDescription.parse(answer), -1).source;
                send(sender, source, 190, 0, first);
                BufferedImage rendered = null;
                deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
                while (System.nanoTime() - deadline < 0) { // 실제 EDT가 디코딩 화면을 그릴 때까지 표본 픽셀을 읽는다.
                    rendered = paint(panel);
                    if (matches(expected, rendered)) {
                        break;
                    }
                    Thread.sleep(15);
                }
                Check.isTrue(rendered != null && matches(expected, rendered), "Swing rendered the decoded VP8 sample pixels");
                restartPublicVideo(panel, sender, packet(fixture, track, 6));
                Check.equal("closed", evaluate(panel, "pc.close();pc.connectionState", null), "script peer closes the selected route");
            } finally {
                sender.close();
            }
        } finally {
            panel.dispose();
        }
    }

    /** Negotiates fresh ICE credentials and verifies restored Swing pixels on the same public peer. / 같은 공개 피어의 새 ICE 인증 정보를 협상하고 돌아온 Swing 픽셀을 검증한다.
     * @param panel current video document / 현재 영상 문서
     * @param sender prior video sender / 이전 영상 송신자
     * @param key next independent VP8 keyframe / 새 독립 VP8 키 화면
     * @throws Exception if the new path cannot paint / 새 경로에서 그리지 못하는 경우 */
    private static void restartPublicVideo(SwingWebPanel panel, RtcHostTransport sender, byte[] key) throws Exception {
        evaluate(panel, "var lastVideoTrack=pc.getReceivers()[0].track; var renewedOffer='', renewedApplied=false;"
                + "pc.createOffer({iceRestart:true}).then(o=>renewedOffer=o.sdp)", null);
        awaitScript(panel, "Boolean(renewedOffer)", "true");
        String offer = evaluate(panel, "renewedOffer", null);
        SdpDescription sdp = SdpDescription.parse(offer);
        RtcHostTransport replacement = sender.newGeneration();
        try {
            Check.isFalse(sender.getLocalAddress().equals(replacement.getLocalAddress()), "replacement uses a fresh UDP candidate");
            String answer = replacement.createVideoAnswer(2, sdp, false, true, false);
            evaluate(panel, "pc.setLocalDescription({type:'offer',sdp:renewedOffer})"
                    + ".then(()=>pc.setRemoteDescription({type:'answer',sdp:remoteSdp})).then(()=>renewedApplied=true)", answer);
            RtcSignalingSession remote = new RtcSignalingSession(true);
            remote.setRemote(Type.OFFER, offer);
            remote.setLocal(Type.ANSWER, answer);
            Check.isTrue(replacement.connect(remote.getCurrentLocal(), remote.getCurrentRemote()), "replacement ICE handshake starts");
            waitConnected(replacement);
            awaitScript(panel, "renewedApplied && pc.connectionState==='connected' && pc.getReceivers()[0].track===lastVideoTrack"
                    + " && lastVideoTrack.readyState==='live' && pc.getReceivers()[0].transport.iceTransport.getSelectedCandidatePair()"
                    + " && pc.getReceivers()[0].transport.iceTransport.getSelectedCandidatePair().remote.port==="
                    + replacement.getLocalAddress().getPort(), "true");
            long source = RtcVp8Sdp.read(SdpDescription.parse(answer), -1).source;
            send(replacement, source, 200, 0, key);
            LiveVideoDecoder decoder = new WebmVideoProvider().openVp8Stream();
            BufferedImage expected;
            try {
                expected = decoder.decode(key, true);
            } finally {
                decoder.close();
            }
            BufferedImage actual = null;
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
            // 재시작 뒤의 새 키 화면이 같은 Swing 비디오 요소에 그려질 때까지 기다린다.
            while (System.nanoTime() - deadline < 0) {
                actual = paint(panel);
                if (matches(expected, actual)) {
                    break;
                }
                Thread.sleep(15);
            }
            Check.isTrue(actual != null && matches(expected, actual), "new protected keyframe rendered on the existing Swing video element");
        } finally {
            replacement.close();
        }
    }

    /** Creates the video-enabled component on the EDT. / EDT에서 비디오를 켠 컴포넌트를 만든다.
     * @return sized Swing component / 크기를 지정한 Swing 컴포넌트
     * @throws Exception if the Swing setup fails / Swing 설정에 실패할 때 */
    private static SwingWebPanel createPanel() throws Exception {
        final SwingWebPanel[] result = new SwingWebPanel[1];
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Enables the actual optional video provider. / 실제 선택 비디오 공급자를 켠다. */
            public void run() {
                SwingWebPanel panel = new SwingWebPanel();
                panel.setSize(160, 120);
                panel.setVideoModuleEnabled(true);
                result[0] = panel;
            }
        });
        return result[0];
    }

    /** Creates a public script peer and waits for a receive-only offer. / 공개 스크립트 피어를 만들고 수신 전용 제안을 기다린다.
     * @param panel actual Swing component / 실제 Swing 컴포넌트
     * @return generated video offer / 생성한 영상 제안
     * @throws Exception if the document does not create a peer offer / 문서가 피어 제안을 만들지 못할 때 */
    private static String createPublicOffer(SwingWebPanel panel) throws Exception {
        evaluate(panel, "var pc=new RTCPeerConnection(),receiveOffer='',applied=false,trackEvent=false;"
                + "pc.ontrack=e=>{trackEvent=e.isTrusted&&e instanceof RTCTrackEvent&&e.track===e.receiver.track"
                + "&&Object.isFrozen(e.streams)&&e.transceiver.currentDirection==='recvonly';"
                + "var v=document.getElementById('v');v.srcObject=e.streams[0];v.play();};"
                + "pc.createOffer({offerToReceiveVideo:true}).then(o=>receiveOffer=o.sdp);", null);
        awaitScript(panel, "Boolean(receiveOffer)", "true");
        return evaluate(panel, "receiveOffer", null);
    }

    /** Waits for a property in the live document. / 실시간 문서의 속성을 기다린다.
     * @param panel Swing component / Swing 컴포넌트
     * @param script JavaScript state query / JavaScript 상태 조회식
     * @param expected expected string result / 기대 문자열
     * @throws Exception if waiting or evaluation fails / 대기 또는 평가에 실패할 때 */
    private static void awaitScript(SwingWebPanel panel, String script, String expected) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        while (System.nanoTime() - deadline < 0) { // 비동기 문서 작업이 프라미스와 연결 상태를 완성할 때까지 확인한다.
            if (expected.equals(evaluate(panel, script, null))) {
                return;
            }
            Thread.sleep(20);
        }
        Check.equal(expected, evaluate(panel, script, null), "waited for document state");
    }

    /** Evaluates JavaScript on the real component's document queue. / 실제 컴포넌트의 문서 큐에서 JavaScript를 평가한다.
     * @param panel actual Swing component / 실제 Swing 컴포넌트
     * @param expression JavaScript to evaluate / 평가할 JavaScript
     * @param remoteSdp optional separately captured remote description / 별도로 확보한 선택 원격 설명
     * @return returned script value as text / 스크립트 반환값의 문자열
     * @throws Exception if the document task fails / 문서 작업에 실패할 때 */
    private static String evaluate(SwingWebPanel panel, final String expression, final String remoteSdp) throws Exception {
        Field field = SwingWebPanel.class.getDeclaredField("session");
        field.setAccessible(true);
        final BrowserSession session = (BrowserSession) field.get(panel);
        final CountDownLatch done = new CountDownLatch(1);
        final Throwable[] failure = new Throwable[1];
        final String[] result = new String[1];
        Check.isTrue(session.submitDocumentTask(new Runnable() {
            /** Attaches the real document source without public test hooks. / 공개 시험 훅 없이 실제 문서의 출처를 연결한다. */
            public void run() {
                try {
                    Field runtime = HtmlPageDocument.class.getDeclaredField("runtime");
                    runtime.setAccessible(true);
                    Object current = runtime.get(session.getSnapshot().getDocument());
                    Field scripts = current.getClass().getDeclaredField("scripts");
                    scripts.setAccessible(true);
                    PageScripts page = (PageScripts) scripts.get(current);
                    if (remoteSdp != null) {
                        page.getRealm().getGlobalObject().createDataProperty("remoteSdp", Js.str(remoteSdp));
                    }
                    result[0] = page.evaluate(expression, "live-video-test");
                } catch (Throwable error) {
                    failure[0] = error;
                } finally {
                    done.countDown();
                }
            }
        }), "media attachment entered the current document queue");
        Check.isTrue(done.await(5, TimeUnit.SECONDS), "media attachment completed");
        Check.equal(null, failure[0], "media attachment on Swing");
        return result[0];
    }

    /** Captures one standard Swing paint. / 일반 Swing 그리기 한 회를 캡처한다.
     * @param panel sized component / 크기를 지정한 컴포넌트
     * @return rendered image / 렌더링 이미지
     * @throws Exception if EDT painting fails / EDT 그리기에 실패할 때 */
    private static BufferedImage paint(final SwingWebPanel panel) throws Exception {
        final BufferedImage rendered = new BufferedImage(160, 120, BufferedImage.TYPE_INT_RGB);
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Renders the component using its normal painting entry point. / 일반 그리기 진입점으로 컴포넌트를 렌더링한다. */
            public void run() {
                Graphics2D graphics = rendered.createGraphics();
                try {
                    panel.paint(graphics);
                } finally {
                    graphics.dispose();
                }
            }
        });
        return rendered;
    }

    /** Compares interior pixels at the video's natural presentation size. / 영상의 원래 표시 크기에서 내부 픽셀을 비교한다.
     * @param expected reference frame / 참조 화면
     * @param actual Swing paint image / Swing 그리기 이미지
     * @return true when the same picture is painted / 같은 화면이 그려졌으면 true */
    private static boolean matches(BufferedImage expected, BufferedImage actual) {
        return expected.getRGB(8, 8) == actual.getRGB(8, 8) && expected.getRGB(40, 32) == actual.getRGB(40, 32)
                && expected.getRGB(80, 52) == actual.getRGB(80, 52);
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
