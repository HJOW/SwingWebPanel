package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.awt.image.BufferedImage;
import java.net.InetAddress;
import java.security.SecureRandom;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.sound.sampled.AudioFormat;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider;
import org.duckdns.hjow.swingwebpanel.media.playback.FakeOutputs;
import org.duckdns.hjow.swingwebpanel.media.playback.LiveVideoEncoder;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcAudioBlock;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcHostTransport;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcSignalingSession.Type;
import org.duckdns.hjow.swingwebpanel.net.rtc.SdpDescription;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises Window microphone tracks on a negotiated audio connection. / 협상된 오디오 연결에서 Window 마이크 트랙을 시험한다. */
public final class RtcAudioSenderApiTest {
    /** Finds a numeric host candidate in the local offer. / 로컬 제안에서 숫자 호스트 후보를 찾는다. */
    private static final Pattern HOST = Pattern.compile("(?mi)^a=candidate:\\S+\\s+1\\s+udp\\s+\\d+\\s+([^\\s]+)");

    /** Creates the public sender test suite. / 공개 송신기 시험 모음을 만든다. */
    public RtcAudioSenderApiTest() {
    }

    /** Sends synthetic captured PCM through the public sender and checks audio disable and close. / 공개 송신기로 합성 캡처 PCM을 보내 비활성 및 닫힘을 확인한다.
     * @throws Exception if negotiation or packet verification fails / 협상 또는 패킷 검증에 실패하면 */
    public void testAudioTrackSendsToNegotiatedPeer() throws Exception {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("Optional DTLS module is required for protected audio");
        }
        WebFixture f = new WebFixture("https://example.test/", "<p>Microphone sender</p>");
        final Microphone microphone = new Microphone();
        f.env.captureProvider = microphoneProvider(microphone);
        RtcHostTransport remote = null;
        try {
            f.js("var pc=new RTCPeerConnection(),track,sender,transceiver,offer,errors=[];"
                    + "pc.onnegotiationneeded=()=>pc.setLocalDescription().then(()=>offer=pc.localDescription.sdp).catch(e=>errors.push(e.name));"
                    + "navigator.mediaDevices.getUserMedia({audio:true}).then(s=>{track=s.getAudioTracks()[0];"
                    + "transceiver=pc.addTransceiver(track,{direction:'sendonly',streams:[s]});sender=transceiver.sender})"
                    + ".catch(e=>errors.push(e.name));");
            await(f, "typeof offer==='string' || errors.length>0");
            Check.equal("", f.js("errors.join(',')"), "capture and local negotiation succeeded");
            Check.equal("true,true,true", f.js("[sender instanceof RTCRtpSender,sender.track===track,pc.getSenders()[0]===sender].join(',')"),
                    "branded sender describes the captured track");
            Check.equal("InvalidAccessError", f.js("try{pc.addTrack(track);'ok'}catch(e){e.name}"), "duplicate track is rejected");
            String offered = f.js("offer");
            Check.isTrue(offered.indexOf("a=sendonly") >= 0 && offered.indexOf("a=msid:") >= 0, "capture transceiver advertises direction and stream");
            Matcher candidate = HOST.matcher(offered);
            Check.isTrue(candidate.find(), "the offer provides a local host candidate");
            remote = new RtcHostTransport(InetAddress.getByName(candidate.group(1)), new SecureRandom());
            RtcSignalingSession signals = new RtcSignalingSession(true);
            String answer = remote.createAudioAnswer(2, SdpDescription.parse(offered), false, false, true);
            signals.setRemote(Type.OFFER, offered);
            signals.setLocal(Type.ANSWER, answer);
            Check.isTrue(remote.connect(signals.getCurrentLocal(), signals.getCurrentRemote()), "the receiver starts the selected audio path");
            f.scripts.getRealm().getGlobalObject().defineData("answerSdp", Js.str(answer), true, true, true);
            f.js("pc.setRemoteDescription({type:'answer',sdp:answerSdp}).catch(e=>errors.push(e.name));");
            await(f, "pc.connectionState==='connected'");
            Check.equal("", f.js("errors.join(',')"), "the audio answer was accepted");
            Check.equal("true,connected,true", f.js("[sender.transport instanceof RTCDtlsTransport,sender.transport.state,"
                    + "pc.sctp===null].join(',')"), "audio sender exposes its DTLS transport without a data association");
            Check.isTrue(awaitSample(f, remote, 988), "PCM reached the remote protected route");
            f.js("track.enabled=false");
            Check.isTrue(awaitSample(f, remote, 0), "disabled track sends silence on its clock");
            Check.equal("live", f.js("pc.close();track.readyState"), "peer close leaves microphone track live");
            f.js("track.stop();");
            Check.isTrue(microphone.closed.await(5, TimeUnit.SECONDS), "track stop releases the device");
        } finally {
            f.scripts.dispose();
            if (remote != null) {
                remote.close();
            }
        }
    }

    /** Verifies receiving track state, audio element gain, pause, and peer close. / 수신 트랙 상태, 오디오 요소 음량, 일시정지와 피어 닫힘을 검증한다.
     * @throws Exception if public negotiation or playback verification fails / 공개 협상 또는 재생 검증이 실패하면 */
    public void testRemoteTrackPlaysInAudioElement() throws Exception {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("Optional DTLS module is required for protected audio");
        }
        WebFixture f = new WebFixture("https://example.test/", "<audio id=out></audio>");
        final Microphone microphone = new Microphone();
        FakeOutputs outputs = new FakeOutputs();
        f.env.audioOutputFactory = outputs;
        f.env.captureProvider = microphoneProvider(microphone);
        try {
            f.js("var a=new RTCPeerConnection(),b=new RTCPeerConnection(),el=document.getElementById('out'),"
                    + "track,received,receivedEvent,ended=false,played=false,errors=[];"
                    + "var t=b.addTransceiver('audio',{direction:'recvonly'}),early=t.receiver.track,clone=early.clone();"
                    + "b.ontrack=e=>{receivedEvent=e;received=e.track;received.onended=()=>ended=true;"
                    + "el.srcObject=e.streams[0];el.volume=.5;el.play().then(()=>played=true).catch(e=>errors.push(e.name));};"
                    + "a.onnegotiationneeded=()=>a.setLocalDescription().then(()=>b.setRemoteDescription(a.localDescription))"
                    + ".then(()=>b.setLocalDescription()).then(()=>a.setRemoteDescription(b.localDescription)).catch(e=>errors.push(e.name));"
                    + "navigator.mediaDevices.getUserMedia({audio:true}).then(s=>{track=s.getAudioTracks()[0];a.addTrack(track,s)})"
                    + ".catch(e=>errors.push(e.name));");
            await(f, "played || errors.length>0");
            Check.equal("", f.js("errors.join(',')"), "public negotiation and audio play resolved");
            Check.equal("audio,false,8000,true", f.js("[received.kind,received.muted,received.getSettings().sampleRate,"
                    + "b.getReceivers()[0].track===received].join(',')"), "received track and format");
            Check.equal("true,connected", f.js("var receiver=b.getReceivers()[0];"
                    + "[receiver.transport instanceof RTCDtlsTransport,receiver.transport.state].join(',')"),
                    "audio receiver exposes the authenticated DTLS transport");
            Check.equal("true,true,true,true,recvonly,sendonly", f.js("[early===received,receivedEvent.receiver===t.receiver,"
                    + "receivedEvent.transceiver===t,!clone.muted,t.currentDirection,a.getTransceivers()[0].currentDirection].join(',')"),
                    "the configured receiver and its clone receive media and negotiated directions");
            FakeOutputs.Out first = outputs.await(0);
            first.awaitWritten(320);
            byte[] pcm = first.written();
            Check.equal(494, (pcm[0] & 255) | (pcm[1] << 8), "remote element plays the captured PCM at half volume");
            f.js("el.pause()");
            Thread.sleep(40);
            Check.equal(1, first.closeCalls(), "pause closes the device queue");
            f.js("el.volume=1;el.play()");
            FakeOutputs.Out next = outputs.await(1);
            next.awaitWritten(320);
            pcm = next.written();
            Check.equal(988, (pcm[0] & 255) | (pcm[1] << 8), "resumed element plays future audio at full volume");
            f.js("b.close()");
            await(f, "ended && el.ended && received.readyState==='ended'");
        } finally {
            f.scripts.dispose();
        }
        Check.isTrue(microphone.closed.await(5, TimeUnit.SECONDS), "page disposal releases the capture device");
    }

    /** Plays tracks from a single negotiated audio/video stream in a video element. / 협상한 단일 오디오·비디오 스트림의 트랙을 비디오 요소에서 재생한다.
     * @throws Exception if negotiation, playback or teardown fails / 협상·재생 또는 정리가 실패하면 발생 */
    public void testBundledVideoElementPlaysSoundAndPicture() throws Exception {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("Optional DTLS module is required for protected media");
        }
        Class<? extends LiveVideoEncoder> video;
        try {
            video = Class.forName("org.duckdns.hjow.swingwebpanel.video.WebmVideoProvider").asSubclass(LiveVideoEncoder.class);
        } catch (ClassNotFoundException unavailable) {
            Check.skip("Optional video module is required for VP8 capture");
            return;
        }
        WebFixture f = new WebFixture("https://example.test/", "<video id=out></video>");
        final Microphone microphone = new Microphone();
        final Camera camera = new Camera();
        FakeOutputs outputs = new FakeOutputs();
        f.env.audioOutputFactory = outputs;
        f.env.videoProvider = video.newInstance();
        f.env.allowCamera = true;
        f.env.captureProvider = new MediaCaptureProvider() {
            /** Supplies the synthetic microphone. / 합성 마이크를 제공한다.
             * @return timed PCM source / 시간 기반 PCM 출처 */
            public Audio openAudio() {
                return microphone;
            }

            /** Supplies the synthetic camera. / 합성 카메라를 제공한다.
             * @return timed video source / 시간 기반 영상 출처 */
            public Video openVideo() {
                return camera;
            }
        };
        try {
            f.js("var a=new RTCPeerConnection(),b=new RTCPeerConnection(),out=document.getElementById('out'),"
                    + "sent,events=[],played=false,errors=[];"
                    + "b.ontrack=e=>{events.push(e);if(events.length===1){out.srcObject=e.streams[0];"
                    + "out.play().then(()=>played=true).catch(err=>errors.push(err.name));}};"
                    + "a.onnegotiationneeded=()=>a.setLocalDescription().then(()=>b.setRemoteDescription(a.localDescription))"
                    + ".then(()=>b.setLocalDescription()).then(()=>a.setRemoteDescription(b.localDescription)).catch(e=>errors.push(e.name));"
                    + "navigator.mediaDevices.getUserMedia({audio:true,video:true}).then(s=>{sent=s;"
                    + "for(var track of s.getTracks())a.addTrack(track,s)}).catch(e=>errors.push(e.name));");
            await(f, "(played && out.videoWidth===24 && events.length===2) || errors.length>0");
            Check.equal("", f.js("errors.join(',')"), "bundled negotiation and audio/video playback succeeded");
            Check.equal("2,2,true,true,true", f.js("[a.getSenders().length,b.getReceivers().length,"
                    + "events[0].streams[0]===events[1].streams[0],out.srcObject.id===sent.id,"
                    + "out.srcObject.getAudioTracks()[0].id===sent.getAudioTracks()[0].id].join(',')"), "two tracks share the negotiated stream and IDs");
            FakeOutputs.Out output = outputs.await(0);
            output.awaitWritten(320);
            byte[] pcm = output.written();
            Check.equal(988, (pcm[0] & 255) | (pcm[1] << 8), "a video element receives the associated protected G.711 PCM");
            f.js("out.srcObject.getVideoTracks()[0].stop()");
            await(f, "out.videoWidth===0 && out.srcObject.active && !out.ended");
            f.js("b.close();a.close();sent.getTracks().forEach(t=>t.stop())");
            await(f, "out.ended && events.every(e=>e.track.readyState==='ended')");
        } finally {
            f.scripts.dispose();
        }
        Check.isTrue(camera.closed.await(5, TimeUnit.SECONDS) && microphone.closed.await(5, TimeUnit.SECONDS), "both devices were closed");
    }

    /** A paced synthetic camera used by the bundled stream test. / 번들 스트림 시험의 시간 기반 합성 카메라. */
    private static final class Camera implements MediaCaptureProvider.Video {
        /** Unique source picture reused immutably. / 불변으로 재사용하는 고유 출처 화면. */
        private final BufferedImage picture = new BufferedImage(24, 20, BufferedImage.TYPE_INT_RGB);
        /** Capture reader end signal. / 캡처 읽기 종료 신호. */
        private final CountDownLatch closed = new CountDownLatch(1);

        /** Prepares the synthetic camera. / 합성 카메라를 준비한다. */
        Camera() {
        }

        /** Returns the input label shown to script. / 스크립트에 표시할 입력 이름을 반환한다.
         * @return test camera label / 시험 카메라 이름 */
        public String getLabel() {
            return "Synthetic camera";
        }

        /** Provides the next picture on a bounded cadence. / 정해진 간격에 맞춰 다음 화면을 제공한다.
         * @return synthetic picture or null if ended / 합성 화면. 끝났으면 null */
        public BufferedImage readFrame() {
            try {
                return closed.await(35, TimeUnit.MILLISECONDS) ? null : picture;
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return null;
            }
        }

        /** Releases the reader. / 읽기 작업자를 해제한다. */
        public void close() {
            closed.countDown();
        }
    }

    /** Gives one test page a provider backed only by the supplied synthetic microphone. / 지정한 합성 마이크만 제공하는 시험 페이지 공급자를 만든다.
     * @param microphone mock input / 모의 입력
     * @return fixture provider / 시험 공급자 */
    private static MediaCaptureProvider microphoneProvider(final Microphone microphone) {
        return new MediaCaptureProvider() {
            /** Returns the fixture microphone without opening system input. / 시스템 입력을 열지 않고 시험 마이크를 반환한다.
             * @return synthetic microphone / 합성 마이크 */
            public Audio openAudio() {
                return microphone;
            }

            /** Reports that this fixture supplies no video. / 이 시험이 비디오를 공급하지 않음을 나타낸다.
             * @return null for an unavailable input / 사용할 수 없어 null */
            public Video openVideo() {
                return null;
            }
        };
    }

    /** Advances document operations while real workers negotiate UDP and capture. / 실제 작업자가 UDP 및 캡처를 처리하는 동안 문서 작업을 진행한다.
     * @param fixture running page / 실행 페이지
     * @param condition JavaScript completion condition / JavaScript 완료 조건
     * @throws InterruptedException if interrupted / 중단되면 */
    private static void await(WebFixture fixture, String condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
        // 실제 워커와 수동 문서 시계를 함께 진행한다.
        while (!"true".equals(fixture.js(condition)) && System.nanoTime() < deadline) {
            fixture.advance(25);
            Thread.sleep(10);
        }
        Check.equal("true", fixture.js(condition), condition);
    }

    /** Searches the peer's authenticated audio for a sample value before the test timeout. / 시험 제한 시간 안에 피어의 인증 오디오에서 표본 값을 찾는다.
     * @param fixture running document / 실행 문서
     * @param remote receiving peer / 수신 피어
     * @param expected expected decoded sample / 예상 복호 표본
     * @return true once the sample arrives / 표본이 도착하면 true
     * @throws InterruptedException if interrupted / 중단되면 */
    private static boolean awaitSample(WebFixture fixture, RtcHostTransport remote, int expected) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) { // 선택 RTP 경로를 지속적으로 구동한다.
            for (RtcAudioBlock block : remote.drainAudio()) { // 수신한 블록의 첫 모노 표본을 확인한다.
                if (block.getSamples()[0] == expected) {
                    return true;
                }
            }
            fixture.advance(25);
            Thread.sleep(10);
        }
        return false;
    }

    /** Supplies repeated PCM blocks without using a real microphone. / 실제 마이크를 사용하지 않고 PCM 블록을 반복해 공급한다. */
    private static final class Microphone implements MediaCaptureProvider.Audio {
        /** Device close latch. / 장치 닫힘 래치. */
        private final CountDownLatch closed = new CountDownLatch(1);

        /** Returns a fixture name. / 시험 이름을 반환한다.
         * @return label / 이름 */
        public String getLabel() {
            return "Synthetic microphone";
        }

        /** Returns signed mono capture PCM format. / 부호 있는 모노 캡처 PCM 형식을 반환한다.
         * @return fixture format / 시험 형식 */
        public AudioFormat getFormat() {
            return new AudioFormat(8000, 16, 1, true, false);
        }

        /** Produces a constant PCM block paced as actual capture. / 실제 캡처 속도로 일정한 PCM 블록을 생성한다.
         * @param target caller's PCM buffer / 호출자 PCM 버퍼
         * @return block byte count or minus one on end / 블록 바이트 수 또는 종료 시 -1 */
        public int read(byte[] target) {
            try {
                if (closed.await(20, TimeUnit.MILLISECONDS)) {
                    return -1;
                }
            } catch (InterruptedException ended) {
                Thread.currentThread().interrupt();
                return -1;
            }
            for (int i = 0; i < target.length; i += 2) { // little-endian 988 표본으로 전체 블록을 채운다.
                target[i] = (byte) 988;
                target[i + 1] = (byte) (988 >>> 8);
            }
            return target.length;
        }

        /** Stops future synthetic PCM reads. / 이후 합성 PCM 읽기를 정지한다. */
        public void close() {
            closed.countDown();
        }
    }
}
