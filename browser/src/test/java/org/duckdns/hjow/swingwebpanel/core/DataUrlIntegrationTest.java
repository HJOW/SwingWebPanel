package org.duckdns.hjow.swingwebpanel.core;

import java.net.URLEncoder;
import javax.xml.bind.DatatypeConverter;
import org.duckdns.hjow.swingwebpanel.ConsoleEvent;
import org.duckdns.hjow.swingwebpanel.ConsoleListener;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.media.audio.testkit.AudioKit;
import org.duckdns.hjow.swingwebpanel.storage.StorageEntry;
import org.duckdns.hjow.swingwebpanel.testing.AssertionFailure;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Loads data URL resources in the real Swing browser and checks document isolation. / 실제 Swing 브라우저에서 data 리소스와 문서 격리를 확인한다. */
public final class DataUrlIntegrationTest {

    /** Creates the suite. / 시험 모음을 만든다. */
    public DataUrlIntegrationTest() {
    }

    /** Creates a UTF-8 data URL for literal text. / 글을 담은 UTF-8 데이터 URL을 만든다.
     * @param type MIME type / MIME 타입
     * @param text content / 내용
     * @return data URL / 데이터 URL
     * @throws Exception on encoding failure / 인코딩 실패 시 */
    private static String data(String type, String text) throws Exception {
        return "data:" + type + ";charset=UTF-8," + URLEncoder.encode(text, "UTF-8").replace("+", "%20");
    }

    /** Confirms host navigation and the data document's opaque origin. / 호스트 탐색과 data 문서의 불투명 오리진을 확인한다.
     * @throws Exception if loading fails / 로드 실패 시 */
    public void testDataUrlHostNavigation() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            String html = "<p>한글</p><script>var storage='';try{localStorage.length}catch(e){storage=e.name}"
                    + "var reader=document.createElement('script');reader.src='classpath://webaudio/chrome/scenarios.js';"
                    + "reader.onerror=function(){document.title=location.origin+':'+storage+':blocked';};"
                    + "document.head.appendChild(reader);</script>";
            panel.setPage(data("text/html", html));
            long until = System.currentTimeMillis() + 15000;
            // 메인 페이지와 제목이 확정될 때까지 기다린다.
            while (!"null:SecurityError:blocked".equals(panel.getTitle()) && System.currentTimeMillis() < until) {
                Thread.sleep(10);
            }
            Check.equal("null:SecurityError:blocked", panel.getTitle(), "data documents cannot use origin storage or classpath");
            Check.equal(html, panel.getContent(), "getContent returns the decoded original source");
        } finally {
            panel.dispose();
        }
    }

    /** Checks CSS, SVG, script, iframe, Worker, Fetch and XHR together. / CSS, SVG, 스크립트, iframe, Worker, Fetch와 XHR을 확인한다.
     * @throws Exception if loading fails / 로드 실패 시 */
    public void testDataUrlSubresources() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        TestHttpServer site = new TestHttpServer();
        final StringBuffer errors = new StringBuffer();
        panel.addConsoleListener(new ConsoleListener() {
            /** Saves browser diagnostics for failed checks. / 실패한 검증을 위해 브라우저 진단 정보를 보관한다. */
            public void consoleMessage(ConsoleEvent event) {
                errors.append(event.getMessage()).append('\n');
            }
        });
        try {
            panel.setPopupBlockingEnabled(false);
            String image = data("image/svg+xml", "<svg xmlns='http://www.w3.org/2000/svg' width='4' height='3'><rect width='4' height='3' fill='red'/></svg>");
            String worker = data("text/javascript", "postMessage(location.origin+':hello');");
            String frame = data("text/html", "<script>parent.postMessage(location.origin+':frame','*');</script>");
            String css = data("text/css", "#probe{color:rgb(34,56,78)}");
            String script = data("text/javascript", "sessionStorage.setItem('script','ran');");
            String audio = "data:audio/wav;base64," + DatatypeConverter.printBase64Binary(AudioKit.wav(1, 1, 8000, 16, new byte[1600], -1));
            site.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><meta charset=utf-8><link rel=stylesheet href='" + css + "'>"
                    + "<div id=probe>main</div><img id=img src='" + image + "'><canvas id=paint width=8 height=8></canvas>"
                    + "<script>function put(k,v){sessionStorage.setItem(k,v);}"
                    + "window.onmessage=function(e){put('frame',e.origin+':'+e.data+':'+(document.getElementById('f').contentDocument===null));};"
                    + "var w=new Worker('" + worker + "');w.onmessage=function(e){put('worker',e.data);w.terminate();};"
                    + "w.onerror=function(e){put('worker','error:'+e.message);};"
                    + "fetch('data:text/plain;base64,aGk').then(r=>r.text()).then(t=>put('fetch',t));"
                    + "var x=new XMLHttpRequest();x.open('GET','data:text/plain,hello%2Bworld');x.onload=()=>put('xhr',x.responseText);x.send();"
                    + "window.onload=function(){var img=document.getElementById('img'), c=document.getElementById('paint').getContext('2d');"
                    + "c.drawImage(img,0,0);put('svg',img.width+':'+c.getImageData(1,1,1,1).data.join(','));"
                    + "put('style',getComputedStyle(document.getElementById('probe')).color);"
                    + "put('popup',String(window.open('data:text/html,new','_blank')===null));location.href='data:text/html,replace';};"
                    + "</script><script src='" + script + "'></script><iframe id=f src='" + frame + "'></iframe>"
                    + "<audio preload=metadata src='" + audio + "' onloadedmetadata=\"put('audio',String(this.duration>0))\"></audio>"));
            site.start();
            panel.setPage(site.url("/page"));
            await(panel, "worker", "null:hello");
            await(panel, "frame", "null:null:frame:true");
            await(panel, "fetch", "hi");
            await(panel, "xhr", "hello+world");
            await(panel, "svg", "4:255,0,0,255");
            await(panel, "style", "rgb(34, 56, 78)");
            await(panel, "script", "ran");
            await(panel, "audio", "true");
            await(panel, "popup", "true");
            Check.equal(site.url("/page"), panel.getPage(), "page-initiated top-level data navigation is blocked");
        } catch (AssertionFailure failed) {
            throw new AssertionError(failed + "\n" + errors);
        } finally {
            panel.dispose();
            site.stop();
        }
    }

    /** Checks that CSP matches the data scheme and blocks it for an unrelated source list. / CSP가 data 스킴을 일치시키고 다른 출처 목록으로는 차단하는지 확인한다.
     * @throws Exception if loading fails / 로드 실패 시 */
    public void testDataUrlContentSecurityPolicy() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        TestHttpServer site = new TestHttpServer();
        try {
            String image = data("image/svg+xml", "<svg xmlns='http://www.w3.org/2000/svg' width='3' height='2'/>");
            String script = data("text/javascript", "sessionStorage.setItem('blocked','executed')");
            site.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><meta http-equiv=Content-Security-Policy content=\"img-src data:; script-src 'unsafe-inline'\">"
                    + "<script>document.addEventListener('securitypolicyviolation',function(e){"
                    + "sessionStorage.setItem('blocked',e.blockedURI);});</script><script src='" + script + "'></script>"
                    + "<img src='" + image + "' onload=\"sessionStorage.setItem('image','loaded')\">"));
            site.start();
            panel.setPage(site.url("/page"));
            await(panel, "image", "loaded");
            await(panel, "blocked", "data");
        } finally {
            panel.dispose();
            site.stop();
        }
    }

    /** Waits for a script to report a result in the host-created page. / 호스트가 만든 페이지의 스크립트가 결과를 기록할 때까지 기다린다.
     * @param panel browser panel / 브라우저 패널
     * @param key report key / 결과 키
     * @param expected expected result / 기대 결과
     * @throws Exception if interrupted / 인터럽트되면 발생 */
    private static void await(SwingWebPanel panel, String key, String expected) throws Exception {
        long until = System.currentTimeMillis() + 15000;
        // 여러 비동기 작업의 결과는 각 키로 보고된다.
        while (System.currentTimeMillis() < until) {
            for (StorageEntry entry : panel.getSessionStorage()) {
                if (key.equals(entry.getKey())) {
                    Check.equal(expected, entry.getValue(), key);
                    return;
                }
            }
            Thread.sleep(10);
        }
        Check.fail("No result for " + key);
    }
}
