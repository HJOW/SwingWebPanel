package org.duckdns.hjow.swingwebpanel.core;

import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.storage.StorageEntry;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/**
 * The browser rules of module scripts through the real component and real HTTP (plan item P15-04-c): JavaScript MIME type, CORS across
 * origins, cookies that follow the credentials mode, relative imports that resolve against the URL after a redirect, and modules that are
 * requested and evaluated once. A second local server on another port is the other origin.
 * <p>
 * 실제 컴포넌트와 실제 HTTP 로 모듈 스크립트의 브라우저 규칙을 확인하는 시험(계획 P15-04-c): JavaScript MIME 타입, 오리진 사이의 CORS,
 * 자격 증명 모드를 따르는 쿠키, 리디렉션 뒤의 URL을 기준으로 해석되는 상대 import, 한 번만 요청되고 평가되는 모듈. 다른 포트의 두 번째 로컬 서버가
 * 다른 오리진이다.
 */
public class ModuleScriptHttpTest {

    /**
     * Creates the suite (required by the runner).
     * <p>
     * 스위트를 만든다(실행기가 필요로 함).
     */
    public ModuleScriptHttpTest() {
    }

    /** Distinguishes classic scripts with the same diagnostic label and uses a redirected classic script's base.
     * 진단용 이름이 같은 일반 스크립트를 구분하고 리디렉션한 일반 스크립트의 기준 주소를 사용한다.
     * @throws Exception on failure / 실패 시 */
    public void testClassicScriptCallbacksKeepDistinctImportSettings() throws Exception {
        TestHttpServer page = new TestHttpServer();
        TestHttpServer other = new TestHttpServer();
        SwingWebPanel panel = newPanel();
        try {
            page.start();
            other.start();
            other.routeFixed("/timer.js", TestHttpServer.Response.ok("text/javascript", "export let value=11;")
                    .header("Access-Control-Allow-Origin", page.url("")).header("Access-Control-Allow-Credentials", "true"));
            other.routeFixed("/event.js", TestHttpServer.Response.ok("text/javascript", "export let value=12;")
                    .header("Access-Control-Allow-Origin", "*"));
            page.routeFixed("/classic", TestHttpServer.Response.redirect(302, "/moved/classic.js"));
            page.routeFixed("/moved/classic.js", TestHttpServer.Response.ok("text/javascript",
                    "window.addEventListener('load',function(){import('./relative.js').then(function(m){sessionStorage.relativeImport=m.value;});});"));
            page.routeFixed("/moved/relative.js", TestHttpServer.Response.ok("text/javascript", "export let value=13;"));
            page.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><head>"
                    + "<script nonce='Allow' crossorigin='use-credentials' referrerpolicy='origin'>setTimeout(function(){import('"
                    + other.url("/timer.js") + "').then(function(m){sessionStorage.classicTimer=m.value;});},0);</script>"
                    + "<script nonce='Allow' referrerpolicy='no-referrer'>document.addEventListener('runimport',function(){import('"
                    + other.url("/event.js") + "').then(function(m){sessionStorage.classicEvent=m.value;});});</script>"
                    + "<script nonce='Allow' src='/classic'></script>"
                    + "<script nonce='Allow'>window.addEventListener('load',function(){document.dispatchEvent(new Event('runimport'));});</script>")
                    .header("Content-Security-Policy", "script-src 'nonce-Allow'").header("Set-Cookie", "sid=classic; Path=/"));
            panel.setPage(page.url("/page"));
            awaitValue(panel, "classicTimer", "11");
            awaitValue(panel, "classicEvent", "12");
            awaitValue(panel, "relativeImport", "13");
            Check.equal("sid=classic", other.last("/timer.js").header("Cookie"), "first inline script's timer retains include");
            Check.equal(page.url("/"), other.last("/timer.js").header("Referer"), "first inline script retains origin policy");
            Check.isNull(other.last("/event.js").header("Cookie"), "second inline script does not include cross-origin credentials");
            Check.isNull(other.last("/event.js").header("Referer"), "second inline script retains no-referrer");
            Check.equal(page.url("/moved/classic.js"), page.last("/moved/relative.js").header("Referer"), "relative import uses the external final address");
        } finally {
            panel.dispose();
            page.stop();
            other.stop();
        }
    }

    /** Snapshots a timer's dynamic import before a later meta is installed while retaining the module's fetch options.
     * 타이머의 동적 가져오기를 이후 meta 설치 전에 확보하면서 모듈의 가져오기 설정을 유지한다.
     * @throws Exception on failure / 실패 시 */
    public void testDynamicImportFromModuleTimerCapturesPolicyAtTheCall() throws Exception {
        TestHttpServer page = new TestHttpServer();
        TestHttpServer other = new TestHttpServer();
        SwingWebPanel panel = newPanel();
        try {
            page.start();
            other.start();
            String origin = page.url("");
            other.routeFixed("/before.js", TestHttpServer.Response.ok("text/javascript", "export let value=9;")
                    .header("Access-Control-Allow-Origin", origin).header("Access-Control-Allow-Credentials", "true"));
            other.routeFixed("/after.js", TestHttpServer.Response.ok("text/javascript", "export let value=10;")
                    .header("Access-Control-Allow-Origin", origin).header("Access-Control-Allow-Credentials", "true"));
            page.routeFixed("/timer-module", TestHttpServer.Response.ok("text/javascript",
                    "window.addEventListener('load',function(){setTimeout(function(){"
                    + "var earlier=import('" + other.url("/before.js") + "');"
                    + "var meta=document.createElement('meta');meta.setAttribute('http-equiv','content-security-policy');"
                    + "meta.setAttribute('content',\"script-src 'none'\");document.head.appendChild(meta);"
                    + "earlier.then(function(m){sessionStorage.timerFirst=m.value;},function(){sessionStorage.timerFirst='failed';});"
                    + "import('" + other.url("/after.js") + "').then(function(){sessionStorage.timerSecond='wrong';},"
                    + "function(){sessionStorage.timerSecond='blocked';});},0);});").header("Referrer-Policy", "origin"));
            page.routeFixed("/page", TestHttpServer.Response.html(
                    "<!doctype html><script type='module' src='/timer-module' crossorigin='use-credentials'></script>")
                    .header("Set-Cookie", "sid=module-timer; Path=/"));
            panel.setPage(page.url("/page"));
            awaitValue(panel, "timerFirst", "9");
            awaitValue(panel, "timerSecond", "blocked");
            Check.equal("sid=module-timer", other.last("/before.js").header("Cookie"), "timer inherits the source module's credentials mode");
            Check.equal(page.url("/"), other.last("/before.js").header("Referer"), "timer inherits the source module's response policy");
            Check.equal(0, other.count("/after.js"), "the subsequent call is blocked before networking");
        } finally {
            panel.dispose();
            page.stop();
            other.stop();
        }
    }

    /** Uses the immediate referrer's final address and response policy for static dependencies.
     * 정적 의존 요청에 직접 참조한 스크립트의 최종 주소와 응답 정책을 사용한다.
     * @throws Exception on failure / 실패 시 */
    public void testStaticModuleReferrerUsesTheImportingResponse() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = newPanel();
        try {
            server.routeFixed("/entry", TestHttpServer.Response.redirect(302, "/version/main.js"));
            server.routeFixed("/version/main.js", TestHttpServer.Response.ok("text/javascript",
                    "import {value} from './child.js';sessionStorage.policyGraph=value;").header("Referrer-Policy", "unsafe-url"));
            server.routeFixed("/version/child.js", TestHttpServer.Response.ok("text/javascript",
                    "import settings from './value.json' with {type:'json'};export let value=settings.value;")
                    .header("Referrer-Policy", "unsafe-url, no-referrer"));
            server.routeFixed("/version/value.json", TestHttpServer.Response.ok("application/json", "{\"value\":7}"));
            server.routeFixed("/other.js", TestHttpServer.Response.ok("text/javascript",
                    "import './other-child';sessionStorage.attributeGraph='loaded';"));
            server.routeFixed("/other-child", TestHttpServer.Response.ok("text/javascript", "export let value=8;"));
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><head>"
                    + "<script type='module' src='/entry' referrerpolicy='no-referrer'></script>"
                    + "<script id='origin' type='module' src='/other.js' referrerpolicy='origin'></script>"
                    + "<script>document.getElementById('origin').setAttribute('referrerpolicy','unsafe-url');</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            awaitValue(panel, "policyGraph", "7");
            awaitValue(panel, "attributeGraph", "loaded");
            Check.isNull(server.last("/entry").header("Referer"), "entry uses the script attribute");
            Check.isNull(server.last("/version/main.js").header("Referer"), "the entry redirect preserves its request's policy");
            Check.equal(server.url("/version/main.js"), server.last("/version/child.js").header("Referer"),
                    "the child uses the redirected importer's final URL and response policy");
            Check.isNull(server.last("/version/value.json").header("Referer"), "the child's response changes its own import policy");
            Check.equal(server.url("/"), server.last("/other.js").header("Referer"), "the other entry uses its original attribute");
            Check.equal(server.url("/"), server.last("/other-child").header("Referer"), "with no header, the script's option is inherited");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Inherits the captured CSP and script metadata through successive module imports.
     * 모듈 가져오기가 이어져도 확보한 CSP와 스크립트 메타데이터를 상속한다.
     * @throws Exception on failure / 실패 시 */
    public void testStaticImportsInheritThePreparedDocumentPolicy() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = newPanel();
        try {
            server.routeFixed("/early", TestHttpServer.Response.ok("text/javascript",
                    "import {value} from '/early-child';sessionStorage.earlyGraph=value;"));
            server.routeFixed("/early-child", TestHttpServer.Response.ok("text/javascript", "export let value=2;"));
            server.routeFixed("/late", TestHttpServer.Response.ok("text/javascript",
                    "import {value} from '/middle';sessionStorage.lateGraph=value;"));
            server.routeFixed("/middle", TestHttpServer.Response.ok("text/javascript",
                    "import config from '/leaf.json' with {type:'json'};export let value=config.value;"));
            server.routeFixed("/leaf.json", TestHttpServer.Response.ok("application/json", "{\"value\":3}"));
            server.routeFixed("/inline-child", TestHttpServer.Response.ok("text/javascript", "export let value=4;"));
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><head>"
                    + "<script type='module' src='/early'></script>"
                    + "<meta http-equiv='content-security-policy' content=\"script-src 'nonce-Allow'\">"
                    + "<script type='module' nonce='Allow' src='/late'></script>"
                    + "<script type='module' nonce='Allow'>import {value} from '/inline-child';sessionStorage.inlineGraph=value;</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            awaitValue(panel, "earlyGraph", "2");
            awaitValue(panel, "lateGraph", "3");
            awaitValue(panel, "inlineGraph", "4");
            Check.equal(1, server.count("/early-child"), "the earlier graph uses its original document policy");
            Check.equal(1, server.count("/middle"), "the external entry nonce applies to its first dependency");
            Check.equal(1, server.count("/leaf.json"), "the same metadata reaches a transitive JSON dependency");
            Check.equal(1, server.count("/inline-child"), "the inline element supplies its nonce to the dependency");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Uses module credentials captured before parser-deferred elements are edited.
     * 파서가 지연하는 모듈 요소를 편집하기 전에 확보한 자격 증명을 사용한다.
     * @throws Exception on failure / 실패 시 */
    public void testModuleCredentialsAreCapturedBeforeDeferredExecution() throws Exception {
        TestHttpServer page = new TestHttpServer();
        TestHttpServer other = new TestHttpServer();
        SwingWebPanel panel = newPanel();
        try {
            page.start();
            other.start();
            String origin = page.url("");
            other.routeFixed("/external-child", TestHttpServer.Response.ok("text/javascript", "export let value=2;")
                    .header("Access-Control-Allow-Origin", origin).header("Access-Control-Allow-Credentials", "true"));
            other.routeFixed("/inline-child", TestHttpServer.Response.ok("text/javascript", "export let value=3;")
                    .header("Access-Control-Allow-Origin", origin).header("Access-Control-Allow-Credentials", "true"));
            page.routeFixed("/entry", TestHttpServer.Response.ok("text/javascript",
                    "import {value} from '" + other.url("/external-child") + "';sessionStorage.externalValue=value;"));
            page.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><head>"
                    + "<script id='ext' type='module' src='/entry' crossorigin='use-credentials'></script>"
                    + "<script id='inl' type='module' crossorigin='use-credentials'>import {value} from '" + other.url("/inline-child")
                    + "';sessionStorage.inlineValue=value;</script>"
                    + "<script>document.getElementById('ext').setAttribute('crossorigin','anonymous');"
                    + "document.getElementById('inl').setAttribute('crossorigin','anonymous');</script>")
                    .header("Set-Cookie", "sid=prepared; Path=/"));
            panel.setPage(page.url("/page"));
            awaitValue(panel, "externalValue", "2");
            awaitValue(panel, "inlineValue", "3");
            Check.equal("sid=prepared", other.last("/external-child").header("Cookie"), "external module keeps its submitted credentials mode");
            Check.equal("sid=prepared", other.last("/inline-child").header("Cookie"), "inline module keeps its preparation credentials mode");
        } finally {
            panel.dispose();
            page.stop();
            other.stop();
        }
    }

    /**
     * Creates the component on the EDT.
     * <p>
     * EDT 에서 컴포넌트를 만든다.
     *
     * @return the component / 컴포넌트
     * @throws Exception if the EDT fails / EDT 가 실패하면
     */
    private static SwingWebPanel newPanel() throws Exception {
        final SwingWebPanel[] result = new SwingWebPanel[1];
        SwingUtilities.invokeAndWait(new Runnable() {
            /**
             * Creates the component.
             * <p>
             * 컴포넌트를 만든다.
             */
            public void run() {
                result[0] = new SwingWebPanel();
                result[0].setSize(300, 180);
            }
        });
        return result[0];
    }

    /**
     * Reads a value that a script stored in the sessionStorage of the component.
     * <p>
     * 스크립트가 컴포넌트의 sessionStorage 에 저장한 값을 읽는다.
     *
     * @param panel the component / 컴포넌트
     * @param key   the key / 키
     * @return the value or null / 값 또는 null
     */
    private static String value(SwingWebPanel panel, String key) {
        // 복사한 저장소 항목에서 키를 찾는다.
        for (StorageEntry entry : panel.getSessionStorage()) {
            if (key.equals(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    /**
     * Waits until a stored value equals the expected one.
     * <p>
     * 저장된 값이 기대한 값이 될 때까지 기다린다.
     *
     * @param panel    the component / 컴포넌트
     * @param key      the key / 키
     * @param expected the value / 기대 값
     * @throws Exception if interrupted / 인터럽트되면
     */
    private static void awaitValue(SwingWebPanel panel, String key, String expected) throws Exception {
        long end = System.currentTimeMillis() + 60000;
        // 스크립트가 값을 저장할 때까지 짧게 쉬며 확인한다.
        while (!expected.equals(value(panel, key)) && System.currentTimeMillis() < end) {
            Thread.sleep(5);
        }
        Check.equal(expected, value(panel, key), "stored value " + key);
    }

    /**
     * Waits until the component confirmed a page.
     * <p>
     * 컴포넌트가 페이지를 확정할 때까지 기다린다.
     *
     * @param panel the component / 컴포넌트
     * @param url   the URL / URL
     * @throws Exception if interrupted / 인터럽트되면
     */
    private static void awaitPage(SwingWebPanel panel, String url) throws Exception {
        long end = System.currentTimeMillis() + 60000;
        // 페이지가 확정될 때까지 짧게 쉬며 확인한다.
        while (!url.equals(panel.getPage()) && System.currentTimeMillis() < end) {
            Thread.sleep(5);
        }
        Check.equal(url, panel.getPage(), "confirmed page");
    }

    /**
     * Builds a script that appends a name to the stored log.
     * <p>
     * 이름을 저장된 기록에 덧붙이는 스크립트를 만든다.
     *
     * @param name the name / 이름
     * @return the script text / 스크립트 텍스트
     */
    private static String mark(String name) {
        return "sessionStorage.setItem('log',(sessionStorage.getItem('log')||'')+'" + name + ",');";
    }

    /**
     * Returns the markup of a module script element that records its load and error events.
     * <p>
     * load 와 error 이벤트를 기록하는 모듈 script 요소의 마크업을 반환한다.
     *
     * @param src   the module URL / 모듈 URL
     * @param name  the name that identifies it in the log / 기록에서 식별하는 이름
     * @param extra more attributes or "" / 더 붙일 속성 또는 ""
     * @return the markup / 마크업
     */
    private static String moduleTag(String src, String name, String extra) {
        return "<script type=module src='" + src + "' " + extra + " onload=\"" + mark("load-" + name) + "\" onerror=\"" + mark("error-" + name)
                + "\"></script>";
    }

    /**
     * P15-04-c: a module must be served with a JavaScript MIME type; a page that answers with another type is an error and does not run.
     * <p>
     * P15-04-c: 모듈은 JavaScript MIME 타입으로 제공되어야 한다. 다른 타입으로 응답한 페이지는 오류이며 실행되지 않는다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testModuleMimeTypeIsEnforced() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = newPanel();
        try {
            server.routeFixed("/ok.js", TestHttpServer.Response.ok("text/javascript; charset=utf-8", mark("ok")));
            server.routeFixed("/plain.js", TestHttpServer.Response.ok("text/plain", mark("plain")));
            server.routeFixed("/html.js", TestHttpServer.Response.ok("text/html", mark("html")));
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html>" + moduleTag("ok.js", "ok", "") + moduleTag("plain.js", "plain", "")
                    + moduleTag("html.js", "html", "")));
            server.start();
            panel.setPage(server.url("/page"));
            awaitPage(panel, server.url("/page"));
            String log = "," + value(panel, "log");
            Check.isTrue(log.indexOf(",ok,") >= 0 && log.indexOf(",load-ok,") >= 0, "the JavaScript module ran and fired load: " + log);
            Check.isTrue(log.indexOf(",error-plain,") >= 0 && log.indexOf(",plain,") < 0, "text/plain is refused: " + log);
            Check.isTrue(log.indexOf(",error-html,") >= 0 && log.indexOf(",html,") < 0, "text/html is refused: " + log);
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /**
     * P15-04-c: a module from another origin needs the server's CORS permission; without it nothing runs and error is fired.
     * <p>
     * P15-04-c: 다른 오리진의 모듈은 서버의 CORS 허용이 필요하다. 허용이 없으면 아무것도 실행되지 않고 error 가 발생한다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testCrossOriginModuleNeedsCors() throws Exception {
        TestHttpServer page = new TestHttpServer();
        TestHttpServer other = new TestHttpServer();
        SwingWebPanel panel = newPanel();
        try {
            other.routeFixed("/denied.js", TestHttpServer.Response.ok("text/javascript", mark("denied")));
            other.routeFixed("/open.js", TestHttpServer.Response.ok("text/javascript", mark("open")).header("Access-Control-Allow-Origin", "*"));
            other.start();
            page.routeFixed("/page", TestHttpServer.Response.html("<!doctype html>" + moduleTag(other.url("/denied.js"), "denied", "")
                    + moduleTag(other.url("/open.js"), "open", "")));
            page.start();
            panel.setPage(page.url("/page"));
            awaitPage(panel, page.url("/page"));
            String log = "," + value(panel, "log");
            Check.isTrue(log.indexOf(",error-denied,") >= 0 && log.indexOf(",denied,") < 0, "a cross-origin module without CORS is blocked: " + log);
            Check.isTrue(log.indexOf(",open,") >= 0 && log.indexOf(",load-open,") >= 0, "a module that allows every origin runs: " + log);
            Check.isTrue(log.indexOf(",error-open,") < 0, "no error for the allowed module: " + log);
        } finally {
            panel.dispose();
            page.stop();
            other.stop();
        }
    }

    /**
     * P15-04-c: cookies go to the page's own origin, but only to another origin when the script asks for credentials, and then the server
     * has to allow credentials explicitly.
     * <p>
     * P15-04-c: 쿠키는 페이지 자신의 오리진에는 가고, 다른 오리진에는 스크립트가 자격 증명을 요청할 때만 가며, 그때는 서버가 자격 증명을 명시적으로
     * 허용해야 한다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testCookiesFollowTheCredentialsMode() throws Exception {
        TestHttpServer page = new TestHttpServer();
        TestHttpServer other = new TestHttpServer();
        SwingWebPanel panel = newPanel();
        try {
            other.start();
            page.start();
            String origin = page.url("/page").substring(0, page.url("/page").length() - "/page".length());
            page.routeFixed("/own.js", TestHttpServer.Response.ok("text/javascript", mark("own")));
            other.routeFixed("/anon.js", TestHttpServer.Response.ok("text/javascript", mark("anon")).header("Access-Control-Allow-Origin", "*"));
            other.routeFixed("/cred.js", TestHttpServer.Response.ok("text/javascript", mark("cred")).header("Access-Control-Allow-Origin", origin)
                    .header("Access-Control-Allow-Credentials", "true"));
            other.routeFixed("/cred-wild.js", TestHttpServer.Response.ok("text/javascript", mark("credwild")).header("Access-Control-Allow-Origin", "*"));
            page.routeFixed("/page", TestHttpServer.Response.html("<!doctype html>" + moduleTag("own.js", "own", "")
                    + moduleTag(other.url("/anon.js"), "anon", "") + moduleTag(other.url("/cred.js"), "cred", "crossorigin=use-credentials")
                    + moduleTag(other.url("/cred-wild.js"), "credwild", "crossorigin=use-credentials")).header("Set-Cookie", "sid=42; Path=/"));
            panel.setPage(page.url("/page"));
            awaitPage(panel, page.url("/page"));
            String log = "," + value(panel, "log");
            Check.equal("sid=42", page.last("/own.js").header("Cookie"), "the page's own origin gets the cookie");
            Check.isNull(other.last("/anon.js").header("Cookie"), "another origin gets no cookie by default");
            Check.equal("sid=42", other.last("/cred.js").header("Cookie"), "credentials were requested, so the cookie is sent");
            Check.isTrue(log.indexOf(",cred,") >= 0 && log.indexOf(",anon,") >= 0, "both allowed modules ran: " + log);
            Check.isTrue(log.indexOf(",error-credwild,") >= 0 && log.indexOf(",credwild,") < 0,
                    "a wildcard origin does not allow credentials: " + log);
        } finally {
            panel.dispose();
            page.stop();
            other.stop();
        }
    }

    /**
     * P15-04-c: the relative imports of a redirected module resolve against the URL that served it, and shared and cyclic modules are
     * requested and evaluated once.
     * <p>
     * P15-04-c: 리디렉션된 모듈의 상대 import 는 그 모듈을 제공한 URL을 기준으로 해석되고, 공유 모듈과 순환 모듈은 한 번만 요청되어 평가된다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testRedirectedModuleResolvesImportsAndGraphsRunOnce() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = newPanel();
        try {
            server.routeFixed("/r/entry.js", TestHttpServer.Response.redirect(302, "/real/entry.js"));
            server.routeFixed("/real/entry.js", TestHttpServer.Response.ok("text/javascript", "import './dep.js'; import '/shared.js';" + mark("entry")));
            server.routeFixed("/real/dep.js", TestHttpServer.Response.ok("text/javascript", "import '/shared.js';" + mark("dep")));
            server.routeFixed("/r/dep.js", TestHttpServer.Response.ok("text/javascript", mark("WRONG")));
            server.routeFixed("/shared.js", TestHttpServer.Response.ok("text/javascript", mark("shared")));
            server.routeFixed("/cyc/a.js", TestHttpServer.Response.ok("text/javascript", "import './b.js';" + mark("a")));
            server.routeFixed("/cyc/b.js", TestHttpServer.Response.ok("text/javascript", "import './a.js';" + mark("b")));
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html>" + moduleTag("r/entry.js", "entry", "")
                    + moduleTag("r/entry.js", "entry2", "") + moduleTag("cyc/a.js", "a", "")));
            server.start();
            panel.setPage(server.url("/page"));
            awaitPage(panel, server.url("/page"));
            String log = value(panel, "log");
            Check.isTrue(log.startsWith("shared,dep,entry,"), "dependencies ran before the importing module: " + log);
            Check.isTrue(log.indexOf("WRONG") < 0, "the import was not resolved against the requested URL: " + log);
            Check.equal(1, server.count("/real/dep.js"), "the dependency was requested once");
            Check.equal(1, server.count("/shared.js"), "the shared module was requested once");
            Check.equal(1, server.count("/r/entry.js"), "the entry module was requested once for two script elements");
            Check.isTrue(log.indexOf("b,a,") > 0, "the cycle ran b before a: " + log);
            Check.isTrue(log.indexOf("load-entry,") >= 0 && log.indexOf("load-entry2,") >= 0, "both script elements fired load: " + log);
            Check.equal(1, countOf(log, "entry,"), "the entry module ran once");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /**
     * Imports an actual JSON response with UTF-8 decoding and a cache shared across import forms.
     * <p>
     * 실제 JSON 응답을 UTF-8로 디코딩하고 정적·동적 가져오기에서 캐시를 공유하는지 확인한다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testJsonModuleTypeAndCache() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = newPanel();
        try {
            server.routeFixed("/data", TestHttpServer.Response.ok("application/problem+json; charset=iso-8859-1",
                    (char) 0xfeff + "{\"message\":\"한국\"}").header("Cache-Control", "no-store"));
            server.routeFixed("/code", TestHttpServer.Response.ok("text/javascript", "export default 9;"));
            server.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><script type=module>"
                    + "import data from './data' with {type:'json'};data.changed=true;"
                    + "const opts={with:{type:'json'}};"
                    + "const kind=e=>e.name;"
                    + "Promise.all([import('./data',opts).then(m=>[m.default.message,m.default===data,m.default.changed]),"
                    + "import('./data').catch(kind),import('./code',opts).catch(kind),import('./code').then(m=>m.default)])"
                    + ".then(results=>sessionStorage.setItem('json',results.join(':')));</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            awaitValue(panel, "json", "한국,true,true:TypeError:TypeError:9");
            Check.equal(2, server.count("/data"), "two request types, one JSON fetch shared by both forms");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /**
     * Applies CORS and same-origin credentials through a redirect to a JSON endpoint.
     * <p>
     * JSON 응답으로 리디렉션될 때 CORS와 동일 오리진 자격 증명 규칙을 적용한다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testJsonModuleCorsThroughRedirect() throws Exception {
        TestHttpServer page = new TestHttpServer();
        TestHttpServer other = new TestHttpServer();
        SwingWebPanel panel = newPanel();
        try {
            other.routeFixed("/open", TestHttpServer.Response.ok("text/json", "\"open\"").header("Access-Control-Allow-Origin", "*"));
            other.routeFixed("/closed", TestHttpServer.Response.ok("application/json", "\"closed\""));
            other.start();
            page.routeFixed("/redirect", TestHttpServer.Response.redirect(302, other.url("/open")));
            page.routeFixed("/page", TestHttpServer.Response.html("<!doctype html><script type=module>"
                    + "import data from './redirect' with {type:'json'};"
                    + "import('" + other.url("/closed") + "',{with:{type:'json'}})"
                    + ".catch(e=>sessionStorage.setItem('cors',data+':'+e.name));</script>")
                    .header("Set-Cookie", "mod=42; Path=/"));
            page.start();
            panel.setPage(page.url("/page"));
            awaitValue(panel, "cors", "open:TypeError");
            Check.equal("mod=42", page.last("/redirect").header("Cookie"), "cookie on the first same-origin hop");
            Check.isNull(other.last("/open").header("Cookie"), "no cookie on the cross-origin redirect");
        } finally {
            panel.dispose();
            page.stop();
            other.stop();
        }
    }

    /**
     * Counts the whole-word occurrences of an item in a comma separated log (an item ends with a comma).
     * <p>
     * 쉼표로 이은 기록에서 항목이 나타난 횟수를 센다(항목은 쉼표로 끝난다).
     *
     * @param log  the log / 기록
     * @param item the item with its trailing comma / 쉼표가 붙은 항목
     * @return the count / 횟수
     */
    private static int countOf(String log, String item) {
        int n = 0;
        // 기록을 쉼표로 나눈 항목과 비교하여 센다.
        String[] parts = log.split(",");
        for (int i = 0; i < parts.length; i++) {
            if ((parts[i] + ",").equals(item)) {
                n++;
            }
        }
        return n;
    }
}
