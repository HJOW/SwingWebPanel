package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.awt.image.BufferedImage;
import java.net.InetAddress;
import java.security.SecureRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.js.host.HostEnvironment;
import org.duckdns.hjow.swingwebpanel.js.host.PageFixture.ManualScheduler;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.js.host.Scheduler;
import org.duckdns.hjow.swingwebpanel.js.host.web.MediaStreamApi;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoDecoder;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoProvider;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoProvider;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoSource;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies document-thread MediaStream events from an authenticated peer. / 인증 피어에서 문서 스레드로 전달된 MediaStream 이벤트를 검증한다. */
public final class RtcMediaStreamTest {
    /** Decoder probe for handing a picture to the document and observing closure. / 문서에 화면을 넘기고 닫힘을 확인하는 시험 복호기. */
    static final class Probe implements LiveVideoProvider, LiveVideoDecoder {
        /** True if the media worker released this decoder. / 미디어 작업이 이 복호기를 해제했으면 true. */
        final AtomicBoolean closed = new AtomicBoolean();

        /** Creates the decoder probe. / 시험 복호기를 만든다. */
        Probe() {
        }

        /** Returns the provider's sole live decoder. / 공급자의 단일 실시간 복호기를 반환한다. */
        public LiveVideoDecoder openVp8Stream() {
            return this;
        }

        /** Reports no file formats for this live probe. / 이 실시간 시험 복호기에는 파일 형식이 없다고 알린다. */
        public String canPlayType(String type) {
            return "";
        }

        /** Fails file playback if the stream accidentally uses the URL-data entry point. / 스트림이 URL 데이터 진입점을 잘못 쓰면 파일 재생을 실패시킨다. */
        public VideoSource open(MediaData encoded) throws MediaException {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "Live video only");
        }

        /** Returns a visible image for the test RTP frame. / 시험 RTP 화면에 대해 표시 이미지를 반환한다. */
        public BufferedImage decode(byte[] encoded, boolean discontinuous) {
            return new BufferedImage(16, 12, BufferedImage.TYPE_INT_RGB);
        }

        /** Records deterministic decoder teardown. / 결정적인 복호기 해제를 기록한다. */
        public void close() {
            closed.set(true);
        }
    }

    /** Creates the suite. / 시험 모음을 만든다. */
    public RtcMediaStreamTest() {
    }

    /** Relays received pictures, trusted events and remote shutdown to a real Window's track. / 실제 Window 트랙에 수신 화면·신뢰 이벤트·원격 종료를 전달한다.
     * @throws Exception if transport or event delivery fails / 전송 또는 이벤트 전달에 실패할 때 */
    public void testAuthenticatedStreamReachesDocumentTrack() throws Exception {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("The optional swingwebpanel-tls13.jar is needed for a negotiated peer track");
        }
        final ManualScheduler scheduler = new ManualScheduler();
        final Probe probe = new Probe();
        PageScripts page = new PageScripts(new Document(true, "text/html"), new HostEnvironment() {
            /** Schedules the media callback on the test document queue. / 미디어 콜백을 시험 문서 큐에 예약한다. */
            public Scheduler getScheduler() {
                return scheduler;
            }

            /** Selects the live decoder probe. / 실시간 시험 복호기를 선택한다. */
            public VideoProvider getVideoProvider() {
                return probe;
            }
        });
        try {
            page.completeParsing();
            scheduler.advance(0);
            InetAddress address = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
            SecureRandom random = new SecureRandom();
            RtcHostTransport sender = new RtcHostTransport(address, random);
            try {
                RtcHostTransport receiver = new RtcHostTransport(address, random);
                try {
                    long source = RtcSelectedDtlsTest.negotiateVideo(sender, receiver, true);
                    MediaStreamApi.Stream stream = page.receiveRtcVideo(receiver);
                    Check.equal(stream, page.receiveRtcVideo(receiver), "one stream and decoder per document peer");
                    page.getRealm().getGlobalObject().createDataProperty("incoming", page.getBridge().wrap(stream));
                    Check.equal("true,true", js(page, "var track=incoming.getVideoTracks()[0],log=[];"
                            + "track.onunmute=e=>log.push(e.type+':'+e.isTrusted);"
                            + "track.onended=e=>log.push(e.type+':'+e.isTrusted);"
                            + "[incoming.active,track.muted].join(',')"), "receiving track starts muted");
                    Check.equal("true,f,false,none", js(page, "var v=document.createElement('video'), playing='f';v.preload='auto';"
                            + "v.srcObject=incoming;v.preload='metadata';v.play().then(()=>playing='t');"
                            + "[v.srcObject===incoming,playing,v.paused,v.preload].join(',')"), "current live source and pending playback");
                    RtcSelectedDtlsTest.await(sender, "connected");
                    RtcSelectedDtlsTest.await(receiver, "connected");
                    sender.sendVideo(RtcSelectedDtlsTest.vp8(source, 0, true));
                    waitFor(page, scheduler, "track.muted", "false");
                    Check.equal("16,12,unmute:true", js(page, "var s=track.getSettings();[s.width,s.height,log.join('|')].join(',')"),
                            "trusted unmute and dimensions");
                    waitFor(page, scheduler, "playing", "t");
                    Check.equal("16,12,Infinity,0,0,1,1", js(page, "v.currentTime=700;v.playbackRate=3;"
                            + "[v.videoWidth,v.videoHeight,v.duration,v.seekable.length,v.buffered.length,v.playbackRate,"
                            + "v.played.length].join(',')"), "live picture and unseekable presentation");
                    Check.equal("true", js(page, "v.pause();var pausedTime=v.currentTime;v.currentTime=700;v.currentTime===pausedTime"),
                            "live clock pauses and ignores seeks");
                    Check.equal("true,,", js(page, "v.src='https://example.test/clip.webm';"
                            + "[v.srcObject===incoming,v.currentSrc,v.error].join(',')"), "assigned stream stays preferred");
                    Check.equal("true", js(page, "try { v.srcObject={} ; false } catch(e) {e instanceof TypeError}"), "type checking");
                    sender.close();
                    waitFor(page, scheduler, "track.readyState", "ended");
                    Check.equal("false,unmute:true|ended:true", js(page, "[incoming.active,log.join('|')].join(',')"), "trusted end");
                    Check.isTrue(probe.closed.get(), "the closed peer released the optional decoder");
                    Check.equal(null, stream.getVideoPicture(), "closed stream releases its decoded picture");
                    Check.equal("true", js(page, "v.ended"), "the assigned element notices the live end");
                    Check.equal("true,auto", js(page, "v.srcObject=null;[v.srcObject===null,v.preload].join(',')"),
                            "clearing live source restores reflected URL and preload");
                    waitFor(page, scheduler, "v.currentSrc", "https://example.test/clip.webm");
                } finally {
                    receiver.close();
                }
            } finally {
                sender.close();
            }
        } finally {
            page.dispose();
        }
    }

    /** Evaluates one small expression on the real document. / 실제 문서에서 짧은 식 하나를 실행한다.
     * @param page host script context / 호스트 스크립트 문맥
     * @param source JavaScript source / JavaScript 원문
     * @return string form of script completion / 스크립트 완료 값의 문자열 형태 */
    private static String js(PageScripts page, String source) {
        return page.evaluate(source, "media-stream-test");
    }

    /** Drains document tasks until a track transition is observable. / 트랙 전이가 보일 때까지 문서 작업을 실행한다.
     * @param page script owner / 스크립트 소유자
     * @param scheduler driving manual scheduler / 진행시키는 수동 예약기
     * @param expression state query / 상태 조회식
     * @param expected expected string result / 기대 문자열 결과
     * @throws InterruptedException if interrupted / 작업이 중단되면 */
    private static void waitFor(PageScripts page, ManualScheduler scheduler, String expression, String expected)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() - deadline < 0) { // 수신 작업이 렐름으로 게시하는 동안 문서 큐를 진행한다.
            scheduler.advance(0);
            if (expected.equals(js(page, expression))) {
                return;
            }
            Thread.sleep(10);
        }
        Check.equal(expected, js(page, expression), "media state published to the document");
    }
}
