package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sound.sampled.AudioFormat;
import org.duckdns.hjow.swingwebpanel.DisplayCaptureRequest;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Verifies the secure media capture request API. / 보안 미디어 캡처 요청 API를 검증한다. */
public final class MediaDevicesApiTest {
    /** Creates the browser API suite. / 브라우저 API 시험 모음을 만든다. */
    public MediaDevicesApiTest() {
    }

    /** Checks anonymity, type branding, policy filtering, and change delivery after capture. / 익명 정보, 타입 브랜드, 권한 정책과 캡처 후 변경 통지를 확인한다. */
    public void testCaptureDeviceEnumerationAndChange() throws Exception {
        WebFixture fixture = new WebFixture("https://example.test/", "<p>Devices</p>");
        CatalogProvider catalog = new CatalogProvider(new SyntheticCamera());
        catalog.devices = Arrays.asList(new MediaCaptureProvider.Device(true, "video", "paired", "Test camera"),
                new MediaCaptureProvider.Device(false, "mic", "paired", "Test mic"),
                new MediaCaptureProvider.Device(true, "other", null, "Other camera"));
        fixture.env.captureProvider = catalog;
        fixture.env.allowCamera = true;
        fixture.env.visible = false;
        try {
            fixture.js("var d=navigator.mediaDevices,state='pending',infos,changes=0;"
                    + "var read=()=>{state='pending';d.enumerateDevices().then(xs=>{infos=xs;state='done'},e=>state=e.name)};read()");
            fixture.advance(2000);
            Check.equal(0, catalog.scans.get(), "hidden document did not poll");
            Check.equal("pending", fixture.js("state"), "hidden call awaits visibility");
            fixture.env.visible = true;
            awaitScript(fixture, "state", "done");
            Check.equal("audioinput:0:0:0,videoinput:0:0:0", fixture.js("infos.map(d=>[d.kind,d.label.length,"
                    + "d.deviceId.length,d.groupId.length].join(':')).join(',')"), "pre-capture list is anonymous despite host grant");
            Check.equal("true,true,true", fixture.js("[infos[0] instanceof InputDeviceInfo,infos[0] instanceof MediaDeviceInfo,"
                    + "infos[0].getCapabilities().deviceId===undefined].join(',')"), "anonymous results have the standard brands");
            fixture.env.listCameras = false;
            fixture.js("read()");
            awaitScript(fixture, "state", "done");
            Check.equal("audioinput", fixture.js("infos.map(d=>d.kind).join(',')"), "camera policy omits camera entries");
            fixture.env.listCameras = true;
            fixture.js("d.getUserMedia({video:true}).then(s=>{s.getTracks()[0].stop();read()},e=>state=e.name);state='pending'");
            awaitScript(fixture, "state", "done");
            Check.equal("Test mic,Test camera,Other camera,true,true", fixture.js("var firstId=infos[1].deviceId;"
                    + "[infos.map(d=>d.label).join(','),firstId!==''&&firstId!=='video',"
                    + "infos[0].groupId===infos[1].groupId&&JSON.parse(JSON.stringify(infos[1])).deviceId===firstId].join(',')"),
                    "capture exposes permitted devices, groups and opaque IDs");
            fixture.js("var change;d.ondevicechange=e=>{if(e.isTrusted){changes++;change=e}};read()");
            awaitScript(fixture, "state", "done");
            Check.equal("true", fixture.js("String(firstId===infos[1].deviceId)"), "device IDs persist for repeat queries");
            catalog.devices = Collections.singletonList(catalog.devices.get(1));
            awaitScript(fixture, "String(changes)", "1");
            Check.equal("true,true,true,Test mic,0", fixture.js("[change instanceof DeviceChangeEvent,Object.isFrozen(change.devices),"
                    + "change.devices===change.devices,change.devices.map(d=>d.label).join(','),change.userInsertedDevices.length].join(',')"),
                    "change event exposes only its frozen device snapshot");
            Check.equal("true,true,Test mic", fixture.js("var evt=new DeviceChangeEvent('manual',{devices:change.devices,bubbles:true});"
                    + "[evt.bubbles,!evt.isTrusted,evt.devices[0].label].join(',')"), "constructor copies the device list");
            fixture.advance(3000);
            fixture.run();
            Check.equal("1", fixture.js("String(changes)"), "same exposed snapshot does not dispatch another event");
        } finally {
            fixture.scripts.dispose();
        }
    }

    /** Checks the response policy and cancellation of real page discovery on navigation. / 응답 정책과 실제 문서가 이동할 때 탐색을 취소하는지 확인한다. */
    public void testCaptureEnumerationPolicyAndNavigation() throws Exception {
        TestHttpServer site = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(400, 300);
        final AtomicBoolean delay = new AtomicBoolean();
        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch released = new CountDownLatch(1);
        final CountDownLatch interrupted = new CountDownLatch(1);
        CatalogProvider catalog = new CatalogProvider(null) {
            /** Holds the second enumeration until navigation interrupts it. / 문서 이동이 중단할 때까지 두 번째 열거를 대기한다. */
            @Override
            public List<Device> listDevices() {
                if (delay.get()) {
                    entered.countDown();
                    try {
                        released.await();
                    } catch (InterruptedException cancelled) {
                        interrupted.countDown();
                    }
                }
                return super.listDevices();
            }
        };
        catalog.devices = Arrays.asList(new MediaCaptureProvider.Device(false, "audio", null, "Microphone"),
                new MediaCaptureProvider.Device(true, "video", null, "Camera"));
        try {
            String html = "<script>navigator.mediaDevices.enumerateDevices().then(xs=>"
                    + "sessionStorage.setItem('devices',xs.map(d=>d.kind).join(',')));</script>";
            site.routeFixed("/policy", TestHttpServer.Response.html(html).header("Permissions-Policy", "camera=()"));
            site.routeFixed("/pending", TestHttpServer.Response.html(html));
            site.start();
            panel.setMediaCaptureProvider(catalog);
            panel.setPage(site.url("/policy"));
            FrameTestSupport.awaitStored(panel, "devices", "audioinput");
            delay.set(true);
            panel.setPage(site.url("/pending"));
            Check.isTrue(entered.await(8, TimeUnit.SECONDS), "page began device discovery");
            panel.setPage("about:blank");
            Check.isTrue(interrupted.await(8, TimeUnit.SECONDS), "navigation interrupted device discovery");
        } finally {
            released.countDown();
            panel.dispose();
            site.stop();
        }
    }

    /** Drives the manual document loop while waiting for device-worker delivery. / 장치 작업 결과를 기다리며 수동 문서 루프를 진행한다. */
    private static void awaitScript(WebFixture fixture, String expression, String expected) throws Exception {
        long deadline = System.currentTimeMillis() + 5000L;
        String current;
        do { // 작업자 결과가 도착하고 프라미스 반응이 실행되기까지 문서 큐를 진행한다.
            fixture.advance(50);
            current = fixture.js(expression);
            if (expected.equals(current)) {
                return;
            }
            Thread.sleep(15L);
        } while (System.currentTimeMillis() < deadline);
        Check.equal(expected, current, expression);
    }

    /** Checks secure exposure, receiver branding and the shape of validation failures. / 보안 노출, 수신 객체 브랜드와 검증 실패 형태를 확인한다. */
    public void testSecureMediaDevicesAndPromiseFailures() {
        WebFixture secure = new WebFixture("https://example.test/", "<p>Secure</p>");
        WebFixture insecure = new WebFixture();
        try {
            Check.equal("undefined,undefined", insecure.js("[typeof MediaDevices,typeof navigator.mediaDevices].join(',')"),
                    "insecure Window has no MediaDevices interface");
            Check.equal("true,true,true", secure.js("var d=navigator.mediaDevices;"
                    + "[d instanceof MediaDevices,d instanceof EventTarget,d===navigator.mediaDevices].join(',')"),
                    "secure navigator exposes a stable branded media devices object");
            secure.js("var results=[];function check(p){p.catch(e=>results.push(e.name));}"
                    + "check(d.getUserMedia());check(d.getUserMedia({audio:false,video:false}));"
                    + "check(d.getUserMedia(true));check(d.getUserMedia.call({}, {audio:true}));"
                    + "check(d.getUserMedia({video:{}}));");
            secure.run();
            Check.equal("TypeError,TypeError,TypeError,TypeError,NotAllowedError", secure.js("results.join(',')"),
                    "validation and host denials reject promises");
        } finally {
            secure.scripts.dispose();
            insecure.scripts.dispose();
        }
    }

    /** Checks display capture validation, gesture, focus, and policy before any chooser is created. / 선택 창을 만들기 전에 화면 캡처 입력·활성화·포커스·권한을 확인한다. */
    public void testDisplayCaptureRequiresGestureAndPermission() {
        WebFixture page = new WebFixture("https://example.test/", "<p>Capture</p>");
        try {
            page.js("var d=navigator.mediaDevices,out=[];function capture(p){p.catch(e=>out.push(e.name));}"
                    + "capture(d.getDisplayMedia.call({}));capture(d.getDisplayMedia({video:false}));"
                    + "capture(d.getDisplayMedia({video:{width:{exact:20}}}));capture(d.getDisplayMedia({video:{advanced:[]}}));"
                    + "capture(d.getDisplayMedia());");
            page.run();
            Check.equal("TypeError,TypeError,TypeError,TypeError,InvalidStateError", page.js("out.join(',')"), "initial validation");
            page.env.displayActivation = true;
            page.js("capture(d.getDisplayMedia())");
            page.run();
            Check.equal("InvalidStateError", page.js("out.pop()"), "a gesture without focus is insufficient");
            page.env.displayFocus = true;
            page.js("capture(d.getDisplayMedia())");
            page.run();
            Check.equal("NotAllowedError", page.js("out.pop()"), "policy denial is distinct");
            Check.isNull(page.env.displayRequest, "denied requests do not create a chooser");
            page.env.allowDisplay = true;
            page.js("capture(d.getDisplayMedia({video:{width:{max:320,ideal:640},frameRate:12},audio:true}))");
            DisplayCaptureRequest first = page.env.displayRequest;
            Check.isTrue(first != null && first.isPending(), "grant and gesture create a pending choice");
            Check.equal(320, first.getWidthLimit(), "maximum bounds the preferred width");
            Check.equal(12, first.getFrameRate(), "requested frame rate");
            first.reject();
            page.run();
            Check.equal("NotAllowedError", page.js("out.pop()"), "declining ends the first request");
            page.js("capture(d.getDisplayMedia())");
            Check.isTrue(first != page.env.displayRequest, "every request requires its own choice");
        } finally {
            page.scripts.dispose();
        }
    }

    /** Closes a pending display selection and a source returned after the document was disposed. / 문서 폐기 때 대기 중인 선택과 늦게 반환한 입력을 닫는다. */
    public void testDisplayCaptureCancellationClosesLateSource() {
        WebFixture page = new WebFixture("https://example.test/", "<p>Capture</p>");
        final AtomicBoolean dismissed = new AtomicBoolean();
        final SyntheticCamera source = new SyntheticCamera();
        page.env.displayActivation = true;
        page.env.displayFocus = true;
        page.env.allowDisplay = true;
        try {
            page.js("navigator.mediaDevices.getDisplayMedia()");
            DisplayCaptureRequest pending = page.env.displayRequest;
            pending.onCancel(new Runnable() {
                /** Records the cancelled selection. / 취소된 선택을 기록한다. */
                public void run() { dismissed.set(true); }
            });
            page.scripts.dispose();
            Check.isTrue(dismissed.get() && !pending.isPending(), "document disposal dismisses the chooser");
            pending.approve(source);
            Check.equal(0L, source.closed.getCount(), "a late selection releases its camera handle");
        } finally {
            page.scripts.dispose();
        }
    }

    /** Checks component grants, frame policy and requests through a detached Window. / 컴포넌트 권한, 프레임 정책과 분리한 Window의 요청을 확인한다.
     * @throws Exception if the local pages cannot be loaded / 로컬 페이지를 로드할 수 없을 때 */
    public void testCapturePolicyInActiveAndDetachedDocuments() throws Exception {
        TestHttpServer site = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(400, 300);
        try {
            site.routeFixed("/child", TestHttpServer.Response.html("<p>Child</p>"));
            site.routeFixed("/capture", TestHttpServer.Response.html(
                    "<iframe id=frame src=/child allow=\"microphone 'none'\"></iframe>"
                    + "<script>const put=(key,p)=>p.catch(e=>sessionStorage.setItem(key,e.name));"
                    + "window.onload=()=>{const child=document.getElementById('frame');"
                    + "const d=navigator.mediaDevices,f=child.contentWindow.navigator.mediaDevices;"
                    + "put('granted-audio',d.getUserMedia({audio:true}));"
                    + "put('blocked-video',d.getUserMedia({video:true}));"
                    + "put('blocked-frame',d.getUserMedia.call(f,{audio:true}));"
                    + "setTimeout(()=>{child.remove();put('detached',d.getUserMedia.call(f,{audio:true}));},0);};</script>")
                    .header("Permissions-Policy", "camera=(), microphone=(self)"));
            site.start();
            panel.setMediaCaptureProvider(new FixtureProvider(null, null));
            panel.setMediaCapturePermission(site.url("/capture"), true, true);
            panel.setPage(site.url("/capture"));
            FrameTestSupport.awaitStored(panel, "granted-audio", "NotFoundError");
            FrameTestSupport.awaitStored(panel, "blocked-video", "NotAllowedError");
            FrameTestSupport.awaitStored(panel, "blocked-frame", "NotAllowedError");
            FrameTestSupport.awaitStored(panel, "detached", "InvalidStateError");
        } finally {
            panel.dispose();
            site.stop();
        }
    }

    /** Checks captured frame and sample metadata, cloning, and final device close. / 캡처 화면과 샘플의 메타데이터, 트랙 복제 및 마지막 장치 닫힘을 확인한다.
     * @throws Exception if the local fixture fails or is interrupted / 로컬 시험이 실패하거나 중단되면 */
    public void testSyntheticCaptureAndTrackLifetime() throws Exception {
        TestHttpServer site = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(400, 300);
        final SyntheticCamera camera = new SyntheticCamera();
        final SyntheticMicrophone microphone = new SyntheticMicrophone();
        try {
            site.routeFixed("/capture", TestHttpServer.Response.html("<video autoplay id=v></video><script>"
                    + "navigator.mediaDevices.getUserMedia({video:true,audio:true}).then(s=>{"
                    + "const a=s.getAudioTracks()[0],c=s.getVideoTracks()[0],copy=c.clone(),v=document.getElementById('v');"
                    + "let attempts=0;const done=()=>{if(c.muted||a.muted||v.videoWidth!==24){"
                    + "if(attempts++<100)setTimeout(done,30);else sessionStorage.setItem('captured',"
                    + "[c.muted,a.muted,v.videoWidth,v.readyState].join(','));return;}"
                    + "const audio=a.getSettings(), video=c.getSettings(), height=v.videoHeight;"
                    + "c.stop();a.stop();sessionStorage.setItem('captured',[s.getTracks().length,a.kind,c.kind,"
                    + "audio.sampleRate,video.width,height,copy.readyState,s.active].join(','));copy.stop();};"
                    + "v.srcObject=s;done();"
                    + "}).catch(e=>sessionStorage.setItem('captured',e.name));</script>"));
            site.start();
            panel.setMediaCaptureProvider(new FixtureProvider(microphone, camera));
            panel.setMediaCapturePermission(site.url("/capture"), true, true);
            panel.setPage(site.url("/capture"));
            FrameTestSupport.awaitStored(panel, "captured", "2,audio,video,8000,24,12,live,false");
            Check.isTrue(camera.closed.await(5, TimeUnit.SECONDS), "stopping the last clone releases the video source");
            Check.isTrue(microphone.closed.await(5, TimeUnit.SECONDS), "stopping the audio track releases its source");
        } finally {
            panel.dispose();
            site.stop();
        }
    }

    /** Checks MediaStream membership and media track changes on a real page. / 실제 페이지에서 스트림 구성원과 미디어 트랙 변경을 확인한다.
     * @throws Exception when the local fixture fails / 로컬 시험이 실패할 때 */
    public void testCaptureMediaElementTrackLists() throws Exception {
        TestHttpServer site = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(400, 300);
        try {
            site.routeFixed("/tracks", TestHttpServer.Response.html("<video id=v></video><script>"
                    + "const v=document.getElementById('v'),al=v.audioTracks,vl=v.videoTracks,events=[];"
                    + "for(const list of [al,vl]){list.onaddtrack=e=>events.push(e.isTrusted&&e instanceof TrackEvent?'add':'invalid');"
                    + "list.onchange=()=>events.push('change');list.onremovetrack=()=>events.push('remove');}"
                    + "navigator.mediaDevices.getUserMedia({video:true,audio:true}).then(s=>{"
                    + "const a=s.getAudioTracks()[0],c=s.getVideoTracks()[0],copy=c.clone();s.addTrack(copy);v.srcObject=s;"
                    + "const tryTracks=()=>{if(al.length!==1||vl.length!==2){setTimeout(tryTracks,10);return;}"
                    + "const first=vl[0],second=vl.getTrackById(copy.id),audio=al.getTrackById(a.id);"
                    + "const initial=[first.id===c.id,audio instanceof AudioTrack,second instanceof VideoTrack,vl.selectedIndex,audio.enabled,"
                    + "new TrackEvent('x',{track:audio}).track===audio,audio.label===a.label].join(',');"
                    + "audio.enabled=false;second.selected=true;"
                    + "const selected=[audio.enabled,first.selected,second.selected,vl.selectedIndex,a.enabled,c.enabled].join(',');"
                    + "s.removeTrack(c);setTimeout(()=>{const removed=[vl.length,vl.selectedIndex,events.join('|')].join(',');"
                    + "v.srcObject=null;setTimeout(()=>{first.selected=true;"
                    + "sessionStorage.setItem('tracks',[initial,selected,removed,al===v.audioTracks,vl===v.videoTracks,al.length,vl.length].join(';'));"
                    + "a.stop();c.stop();copy.stop();},20);},20);};tryTracks();"
                    + "}).catch(e=>sessionStorage.setItem('tracks',e.name));</script>"));
            site.start();
            panel.setMediaCaptureProvider(new FixtureProvider(new SyntheticMicrophone(), new SyntheticCamera()));
            panel.setMediaCapturePermission(site.url("/tracks"), true, true);
            panel.setPage(site.url("/tracks"));
            FrameTestSupport.awaitStored(panel, "tracks",
                    "true,true,true,0,true,true,true;false,false,true,1,true,true;1,0,add|add|add|change|change|remove;true;true;0;0");
        } finally {
            panel.dispose();
            site.stop();
        }
    }

    /** Checks that failure after partially opening the request closes the existing source. / 요청의 일부를 연 뒤 실패하면 기존 입력을 닫는지 확인한다.
     * @throws Exception if the local fixture fails / 로컬 시험이 실패하면 */
    public void testFailedCombinedRequestClosesOpenedInput() throws Exception {
        TestHttpServer site = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(400, 300);
        final SyntheticMicrophone microphone = new SyntheticMicrophone();
        try {
            site.routeFixed("/capture", TestHttpServer.Response.html("<script>"
                    + "navigator.mediaDevices.getUserMedia({audio:true,video:true})"
                    + ".catch(e=>sessionStorage.setItem('missing-kind',e.name));</script>"));
            site.start();
            panel.setMediaCaptureProvider(new FixtureProvider(microphone, null));
            panel.setMediaCapturePermission(site.url("/capture"), true, true);
            panel.setPage(site.url("/capture"));
            FrameTestSupport.awaitStored(panel, "missing-kind", "NotFoundError");
            Check.isTrue(microphone.closed.await(5, TimeUnit.SECONDS), "partial source was released");
        } finally {
            panel.dispose();
            site.stop();
        }
    }

    /** Checks that navigation discards and closes a result returned after opening was cancelled. / 이동으로 개방을 취소한 뒤 도착한 장치를 버리고 닫는지 확인한다.
     * @throws Exception if the local fixture fails or is interrupted / 로컬 시험이 실패하거나 중단되면 */
    public void testNavigationCancelsPendingOpen() throws Exception {
        TestHttpServer site = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(400, 300);
        final CountDownLatch opening = new CountDownLatch(1);
        final CountDownLatch interrupted = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final SyntheticCamera late = new SyntheticCamera();
        try {
            site.routeFixed("/capture", TestHttpServer.Response.html("<script>"
                    + "navigator.mediaDevices.getUserMedia({video:true}).then(()=>sessionStorage.setItem('unexpected','opened'))"
                    + ";</script>"));
            site.start();
            panel.setMediaCaptureProvider(new FixtureProvider(null, null) {
                /** Emulates an open that produces a device after receiving interruption. / 중단된 뒤에도 장치를 반환하는 개방을 흉내 낸다.
                 * @return late camera handle / 늦게 도착한 카메라 핸들
                 * @throws IOException if the fixture cannot finish / 시험을 끝낼 수 없을 때 */
                @Override
                public Video openVideo() throws IOException {
                    opening.countDown();
                    try {
                        release.await();
                    } catch (InterruptedException cancelled) {
                        interrupted.countDown();
                    }
                    return late;
                }
            });
            panel.setMediaCapturePermission(site.url("/capture"), true, false);
            panel.setPage(site.url("/capture"));
            Check.isTrue(opening.await(8, TimeUnit.SECONDS), "granted provider entered its slow open");
            panel.setPage("about:blank");
            Check.isTrue(interrupted.await(8, TimeUnit.SECONDS), "navigation interrupted the capture worker");
            Check.isTrue(late.closed.await(8, TimeUnit.SECONDS), "late device handle was closed");
        } finally {
            release.countDown();
            panel.dispose();
            site.stop();
        }
    }

    /** Supplies only synthetic sources to the permitted fixture. / 허용한 시험에 합성 입력만 공급한다. */
    private static class FixtureProvider implements MediaCaptureProvider {
        /** Fake microphone or null if missing. / 모의 마이크, 없으면 null. */
        private final Audio audio;
        /** Fake camera or null if missing. / 모의 카메라, 없으면 null. */
        private final Video video;

        /** Captures the sources for one request. / 요청 하나에 공급할 입력을 보관한다.
         * @param audio fixture microphone / 시험 마이크
         * @param video fixture camera / 시험 카메라 */
        FixtureProvider(Audio audio, Video video) {
            this.audio = audio;
            this.video = video;
        }

        /** Opens the configured microphone. / 설정한 마이크를 연다.
         * @return fixture microphone or null / 시험 마이크 또는 null */
        public Audio openAudio() {
            return audio;
        }

        /** Opens the configured camera. / 설정한 카메라를 연다.
         * @return fixture camera or null / 시험 카메라 또는 null
         * @throws IOException if the fixture implementation cannot open the camera / 시험 구현이 카메라를 열 수 없을 때 */
        public Video openVideo() throws IOException {
            return video;
        }
    }

    /** Supplies a mutable discovery snapshot independently of the fixture camera. / 시험 카메라와 독립적인 변경 가능 탐색 스냅샷을 제공한다. */
    private static class CatalogProvider extends FixtureProvider implements MediaCaptureProvider.Catalog {
        /** Latest discovery snapshot. / 최신 탐색 스냅샷. */
        volatile List<Device> devices = Collections.emptyList();
        /** Number of actual worker queries. / 실제 작업자 조회 수. */
        final AtomicInteger scans = new AtomicInteger();

        /** Provides one fixture camera. / 시험 카메라 하나를 제공한다. */
        CatalogProvider(Video video) {
            super(null, video);
        }

        /** Returns the current snapshot without opening a camera. / 카메라를 열지 않고 현재 스냅샷을 반환한다. */
        public List<Device> listDevices() {
            scans.incrementAndGet();
            return devices;
        }
    }

    /** Common lifetime for the blocking synthetic inputs. / 블로킹 합성 입력의 공용 수명. */
    private abstract static class FixtureInput implements MediaCaptureProvider.Input {
        /** Lets the test wait for device release. / 시험이 장치 해제를 기다릴 수 있게 한다. */
        final CountDownLatch closed = new CountDownLatch(1);
        /** Whether the initial sample or frame already arrived. / 첫 샘플이나 화면이 이미 도착했는지 여부. */
        private final AtomicBoolean supplied = new AtomicBoolean();

        /** Supplies data once, then blocks until closed. / 데이터를 한 번 공급한 뒤 닫힐 때까지 대기한다.
         * @return true for the first read / 첫 읽기이면 true
         * @throws IOException if the fixture worker is interrupted / 시험 작업자가 중단됐을 때 */
        final boolean first() throws IOException {
            if (supplied.compareAndSet(false, true)) {
                return true;
            }
            try {
                closed.await();
            } catch (InterruptedException interrupted) {
                throw new IOException(interrupted);
            }
            return false;
        }

        /** Returns a source label for the fixture. / 시험의 출처 이름을 반환한다.
         * @return fixture label / 시험 이름 */
        public final String getLabel() {
            return "Synthetic";
        }

        /** Ends the device and wakes its worker. / 장치를 종료하고 작업자를 깨운다. */
        public final void close() {
            closed.countDown();
        }
    }

    /** Provides one synthetic frame. / 합성 화면 하나를 제공한다. */
    private static final class SyntheticCamera extends FixtureInput implements MediaCaptureProvider.Video {
        /** Supplies a single frame before waiting for shutdown. / 종료 대기 전에 화면 하나를 제공한다.
         * @return synthetic frame or null at end / 합성 화면 또는 종료 시 null
         * @throws IOException if the wait was interrupted / 대기가 중단됐을 때 */
        public BufferedImage readFrame() throws IOException {
            return first() ? new BufferedImage(24, 12, BufferedImage.TYPE_INT_RGB) : null;
        }
    }

    /** Provides one synthetic PCM sample. / 합성 PCM 샘플 하나를 제공한다. */
    private static final class SyntheticMicrophone extends FixtureInput implements MediaCaptureProvider.Audio {
        /** Returns the mono fixture sample format. / 모노 시험 샘플 형식을 반환한다.
         * @return 8000 Hz sixteen-bit PCM / 8000 Hz 16비트 PCM */
        public AudioFormat getFormat() {
            return new AudioFormat(8000, 16, 1, true, false);
        }

        /** Supplies one sample before waiting for shutdown. / 종료 대기 전에 샘플 하나를 제공한다.
         * @param target PCM buffer / PCM 버퍼
         * @return two sample bytes or minus one at end / 두 샘플 바이트 또는 종료 시 -1
         * @throws IOException if the wait was interrupted / 대기가 중단됐을 때 */
        public int read(byte[] target) throws IOException {
            if (!first()) {
                return -1;
            }
            target[0] = 1;
            return 2;
        }
    }
}
