package org.duckdns.hjow.swingwebpanel.js.host.web;

import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Verifies the secure media capture request API. / 보안 미디어 캡처 요청 API를 검증한다. */
public final class MediaDevicesApiTest {
    /** Creates the browser API suite. / 브라우저 API 시험 모음을 만든다. */
    public MediaDevicesApiTest() {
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
}
