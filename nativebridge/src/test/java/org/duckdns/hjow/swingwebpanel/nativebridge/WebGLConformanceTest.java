package org.duckdns.hjow.swingwebpanel.nativebridge;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.duckdns.hjow.swingwebpanel.ConsoleEvent;
import org.duckdns.hjow.swingwebpanel.ConsoleListener;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer.Response;

/** Opt-in integration test serving an unmodified local Khronos SDK over loopback.
 * 로컬 Khronos SDK 원본을 루프백으로 제공하는 선택 통합 시험이다. */
public final class WebGLConformanceTest implements TestHttpServer.Handler {
    /** Pinned archive prefix. / 고정한 압축 파일 접두사다. */
    private static final String ROOT = "WebGL-2b9666b8a8d14939e0f3133b6b1e74f0e41b8d4b/sdk/";
    /** Archive opened only for this test. / 이 시험에서만 여는 압축 파일이다. */
    private ZipFile sdk;
    /** Requested version number. / 요청한 버전 번호다. */
    private int version;
    /** Matching cases in harness order. / 시험 순서에 맞춘 대상 목록이다. */
    private final List<String> cases = new ArrayList<String>();

    /** Top-level task limit for separate diagnostics, zero for original frame tests.
     * 진단 전용 최상위 작업 한도다. 0이면 원본 프레임 시험이다. */
    private final long taskMillis = Long.getLong("swp.khronos.diagnosticTaskMs", 0L).longValue();
    /** Only the selected page receives the diagnostic receiver. / 선택한 페이지에만 진단 수신부를 넣는다. */
    private volatile String diagnostic;

    /** Creates a suite. / 시험 모음을 만든다. */
    public WebGLConformanceTest() { }

    /** Checks the original NPOT video through the system reader before the browser test.
     * 브라우저 시험 전에 원본 비거듭제곱 영상을 시스템 판독기로 확인한다.
     * @throws Exception on decoding failure / 복호 실패 시 */
    public void testBridgeWindowsNpot() throws Exception {
        String path = System.getProperty("swp.khronos.zip");
        if (path == null || !System.getProperty("os.name").startsWith("Windows ")) Check.skip("Requires SDK and Windows");
        Check.isNull(new SystemBridge().initialize(), "JNI ready");
        sdk = new ZipFile(path);
        byte[] movie;
        try {
            movie = read("tests/resources/npot-video-1920x1080.mp4");
        } finally {
            sdk.close();
        }
        org.duckdns.hjow.swingwebpanel.media.audio.MediaData data =
                org.duckdns.hjow.swingwebpanel.media.audio.MediaData.of(movie);
        try {
            SystemVideoSource source = SystemVideoSource.open(data);
            try {
                java.awt.image.BufferedImage frame = source.frameAt(0);
                Check.equal(1920, frame.getWidth(), "video width");
                Check.equal(1080, frame.getHeight(), "video height");
            } finally {
                source.close();
            }
        } finally {
            data.release();
        }
    }



    /** Reads one entry without extracting filesystem paths. / 파일 경로를 풀지 않고 항목 하나를 읽는다.
     * @param path relative SDK path / SDK 상대 경로
     * @return bytes or null / 바이트 또는 null
     * @throws Exception on invalid data / 자료 오류 시 */
    private byte[] read(String path) throws Exception {
        ZipEntry entry = sdk.getEntry(ROOT + path);
        if (entry == null || entry.isDirectory()) return null;
        InputStream stream = sdk.getInputStream(entry);
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            // 압축 해제한 단일 자료는 32MiB까지 읽는다.
            while ((n = stream.read(buffer)) != -1) {
                if (bytes.size() + n > 33554432) throw new IllegalArgumentException(path);
                bytes.write(buffer, 0, n);
            }
            return bytes.toByteArray();
        } finally {
            stream.close();
        }
    }

    /** Serves SDK entries without changing test scripts. / 시험 스크립트를 바꾸지 않고 SDK 항목을 제공한다.
     * @param request local request / 로컬 요청
     * @return response / 응답
     * @throws Exception on archive errors / 압축 파일 오류 시 */
    public Response handle(TestHttpServer.Request request) throws Exception {
        String name = request.path.substring(1);
        byte[] data = read(name);
        if (data == null) return new Response(404);
        if (name.equals(diagnostic)) {
            // 보조 진단에만 원본 스크립트 앞에 보고 수신부를 넣는다. SDK 압축 파일과 시험 스크립트는 그대로 둔다.
            String html = new String(data, "UTF-8");
            int at = html.indexOf("<script");
            if (at < 0) return new Response(400);
            return Response.html(html.substring(0, at) + receiver() + html.substring(at));
        }
        String type = name.endsWith(".html") ? "text/html; charset=UTF-8"
                : name.endsWith(".js") ? "application/javascript; charset=UTF-8"
                : name.endsWith(".css") ? "text/css" : name.endsWith(".png") ? "image/png"
                : name.endsWith(".jpg") || name.endsWith(".jpeg") ? "image/jpeg"
                : name.endsWith(".webm") ? "video/webm" : name.endsWith(".mp4") ? "video/mp4"
                : name.endsWith(".svg") ? "image/svg+xml" : name.endsWith(".gif") ? "image/gif"
                : name.endsWith(".txt") ? "text/plain; charset=UTF-8" : "application/octet-stream";
        return new Response(200).bytes(type, data);
    }

    /** Compares numeric version components. / 버전 숫자 구성 요소를 비교한다.
     * @param value dotted version / 점으로 구분한 버전
     * @return sortable number / 정렬 가능한 번호 */
    private int number(String value) {
        String[] parts = value.split("\\.");
        int n = 0;
        // 세 자리 버전까지 비교한다.
        for (int i = 0; i < 3; i++) n = 100 * n + (i < parts.length ? Integer.parseInt(parts[i]) : 0);
        return n;
    }

    /** Walks nested lists with the inherited min/max rule from webgl-test-harness.js.
     * webgl-test-harness.js의 최소·최대 버전 상속 규칙으로 하위 목록을 읽는다.
     * @param path list path / 목록 경로
     * @param min inherited minimum / 상속한 최소 버전
     * @param max inherited maximum / 상속한 최대 버전
     * @param depth nesting / 중첩 단계
     * @throws Exception on missing or invalid lists / 목록 누락 또는 오류 시 */
    private void list(String path, int min, int max, int depth) throws Exception {
        if (depth > 20) throw new IllegalArgumentException(path);
        byte[] raw = read(path);
        if (raw == null) throw new IllegalArgumentException("Missing list " + path);
        String base = path.substring(0, path.lastIndexOf('/') + 1);
        // 하위 항목이 버전을 지정하면 상위 기본값을 덮어쓴다.
        for (String line : new String(raw, "UTF-8").split("\n")) {
            line = line.trim();
            if (line.length() <= 4 || line.startsWith("//") || line.startsWith("#") || line.startsWith(";")) continue;
            int low = min, high = max;
            // 느린 항목도 전체 개수에 포함한다.
            while (line.startsWith("--")) {
                String[] opt = line.split("\\s+", 3);
                if ("--slow".equals(opt[0])) line = line.substring(6).trim();
                else {
                    if ("--min-version".equals(opt[0])) low = number(opt[1]);
                    else if ("--max-version".equals(opt[0])) high = number(opt[1]);
                    else throw new IllegalArgumentException(line);
                    line = opt[2];
                }
            }
            if (line.endsWith(".txt")) list(base + line, low, high, depth + 1);
            else if (version >= low && version <= high) cases.add(base + line);
        }
    }

    /** Creates a loopback test address. / 루프백 시험 주소를 만든다.
     * @param path SDK test / SDK 시험
     * @return path and options / 경로와 선택값 */
    private String address(String path) {
        String url = "/" + path.replace(" ", "%20");
        // 공통 시험의 기본 컨텍스트도 SDK의 버전 선택 규칙에 맞춘다.
        if (version >= 20000) url += (url.indexOf('?') < 0 ? "?" : "&") + "webglVersion=2";
        // SDK 자체 옵션으로 통과한 검사마다 생성하는 DOM 노드를 생략할 수 있다.
        if (Boolean.getBoolean("swp.khronos.quiet")) url += (url.indexOf('?') < 0 ? "?" : "&") + "quiet=1";
        return url;
    }

    /** Receives SDK reports in a private scope. / 독립 범위에서 SDK 보고를 받는다.
     * @return callback script / 콜백 스크립트 */
    private String receiver() {
        return "<script>(function(){var passed=0,failed=0,skipped=0,first='',done=false;"
                + "window.webglTestHarness={reportResults:function(path,ok,msg,skip){"
                + "if(skip)skipped++;else if(ok)passed++;else{failed++;if(first.length<3500)first+=(first?' | ':'')+String(msg).slice(0,260)}"
                + "var n=passed+failed+skipped;if(!done&&(!ok||n<32||n%100==0||n<1000&&n%8==0))"
                + "document.title='RUN '+passed+' '+failed+' '+skipped+' '+String(msg).slice(0,140)+' '+first},"
                + "notifyFinished:function(){if(done)failed++;done=true;"
                // unit.js는 요약에 함수 이름만 보내므로 같은 출처의 실패 본문을 별도로 기록한다.
                + "if(failed&&first.length<600)try{var f=document.getElementsByTagName('iframe')[0],"
                + "h=f.contentDocument.getElementsByTagName('h3');for(var i=0;i<h.length&&i<64&&first.length<1200;i++)"
                + "if(h[i].textContent.indexOf('FAIL:')===0)first+=' | '+h[i].parentNode.textContent.slice(0,400)}catch(e){}"
                + "document.title=(failed?'FAIL':skipped?'SKIP':passed?'PASS':'EMPTY')+' '+passed+' '+failed+' '+skipped+' '+first}};"
                + "})();</script>";
    }

    /** Loads a single isolated frame and waits for its completion callback.
     * 격리한 프레임을 하나 열고 완료 콜백을 기다린다.
     * @param server loopback server / 루프백 서버
     * @param path test path / 시험 경로
     * @param index sequence number / 일련번호
     * @return result text / 결과 문자열
     * @throws Exception on cancellation / 취소 시 */
    private String run(TestHttpServer server, String path, int index) throws Exception {
        String route = "/case-" + index;
        String url = address(path);
        if (taskMillis == 0) {
            String src = url.replace("&", "&amp;").replace("'", "&#39;");
            server.routeFixed(route, Response.html("<!doctype html>" + receiver()
                    + "<iframe width='640' height='480' src='" + src + "'></iframe>"));
        } else {
            route = url;
            diagnostic = path.split("[?]", 2)[0];
        }
        final String local = server.url(route);
        SwingWebPanel panel = taskMillis == 0 ? new SwingWebPanel() : new SwingWebPanel() {
            /** Extends only the selected local document. / 선택한 로컬 문서의 한도만 늘린다.
             * @param url final address / 최종 주소
             * @return limit in milliseconds / 밀리초 한도 */
            protected long getScriptTaskTimeLimitMillis(String url) {
                return local.equals(url) ? taskMillis : super.getScriptTaskTimeLimitMillis(url);
            }
        };
        final StringBuffer error = new StringBuffer();
        final long stall = Long.getLong("swp.khronos.stallMs", 0L).longValue();
        if (stall < 0 || stall > 3600000) throw new IllegalArgumentException("stallMs");
        final java.util.concurrent.atomic.AtomicBoolean aborted = new java.util.concurrent.atomic.AtomicBoolean();
        try {
            panel.addConsoleListener(new ConsoleListener() {
                /** Records a bounded diagnostic. / 제한한 길이의 진단을 기록한다.
                 * @param event console entry / 콘솔 항목 */
                public void consoleMessage(ConsoleEvent event) {
                    if (event.getKind() == ConsoleEvent.Kind.SCRIPT_ABORTED) aborted.set(true);
                    if (error.length() < 400 && ("ERROR".equals(String.valueOf(event.getLevel()))
                            || String.valueOf(event.getKind()).indexOf("ERROR") >= 0)) {
                        error.append(event.getLineNumber()).append(' ').append(event.getMessage()).append(' ');
                    }
                }
            });
            panel.setVideoModuleEnabled(Boolean.getBoolean("swp.khronos.video"));
            panel.setSize(800, 600);
            panel.setPage(local);
            long end = System.nanoTime() + Long.getLong("swp.khronos.ms", 15000L).longValue() * 1000000L;
            long progress = System.nanoTime();
            String last = "";
            boolean stopped = false;
            // 제목은 부모의 완료 콜백에서만 기록한다.
            while (System.nanoTime() < end) {
                String title = panel.getTitle();
                if (title.startsWith("PASS ")) return title;
                if (title.startsWith("FAIL ") || title.startsWith("SKIP ") || title.startsWith("EMPTY ")) return title + " " + error;
                if (stall > 0) {
                    // 중간 보고가 계속 바뀌면 페이지 전체의 상한까지 기다린다.
                    if (title.startsWith("RUN ") && !last.equals(title)) {
                        progress = System.nanoTime();
                        last = title;
                    }
                    // 중단 뒤에 오는 최종 실패 보고도 받을 수 있게 잠시 기다린다.
                    if (!stopped && aborted.get()) {
                        stopped = true;
                        progress = System.nanoTime();
                    }
                    long quiet = stopped ? Math.min(3000L, stall) : stall;
                    if (System.nanoTime() - progress >= quiet * 1000000L) break;
                }
                Thread.sleep(25);
            }
            return "TIMEOUT " + panel.getTitle() + " " + panel.getStatusText() + " " + error;
        } finally {
            diagnostic = null;
            panel.disposeKeepingStorage();
        }
    }

    /** Runs the selected subset and fails on skipped, empty or incomplete reports.
     * 선택한 범위를 실행하며 건너뜀, 빈 결과와 미완료도 통과로 보지 않는다.
     * @throws Exception on invalid archive or interruption / 압축 파일 오류 또는 중단 시 */
    public void testBridgeKhronos() throws Exception {
        String path = System.getProperty("swp.khronos.zip");
        if (path == null) Check.skip("Set swp.khronos.zip to the pinned WebGL archive");
        if (taskMillis < 0 || taskMillis > 600000) throw new IllegalArgumentException("diagnosticTaskMs");
        version = number(System.getProperty("swp.khronos.version", "1.0.3"));
        Pattern pattern = Pattern.compile(System.getProperty("swp.khronos.cases", ".*"));
        sdk = new ZipFile(new File(path));
        TestHttpServer server = new TestHttpServer();
        int selected = 0, passed = 0;
        try {
            list("tests/00_test_list.txt", 0, Integer.MAX_VALUE, 0);
            server.route("/*", this);
            server.start();
            System.out.println("Khronos version=" + version + " total=" + cases.size()
                    + " quiet=" + Boolean.getBoolean("swp.khronos.quiet")
                    + " video=" + Boolean.getBoolean("swp.khronos.video") + " diagnosticTaskMs=" + taskMillis);
            boolean inventory = Boolean.getBoolean("swp.khronos.list");
            int start = Integer.getInteger("swp.khronos.start", 0).intValue();
            int stop = Integer.getInteger("swp.khronos.stop", cases.size()).intValue();
            int index = -1;
            // 선택 조건은 목록의 전체 판정과 구분해 기록한다.
            for (String name : cases) {
                index++;
                if (index < start || index >= stop || !pattern.matcher(name).find()) continue;
                if (inventory) {
                    System.out.println("LIST " + index + " " + name);
                    continue;
                }
                selected++;
                System.out.println("START " + index + " " + name);
                String result = run(server, name, selected).replace('\n', ' ').replace('\r', ' ');
                System.out.println((taskMillis == 0 ? "SDK " : "DIAGNOSTIC ") + name + " " + result);
                if (result.startsWith("PASS ")) passed++;
            }
            if (inventory) Check.skip("List only");
        } finally {
            server.stop();
            sdk.close();
        }
        System.out.println("Khronos selected=" + selected + " passed=" + passed + " unselected=" + (cases.size() - selected));
        Check.isTrue(selected > 0, "nonempty selection");
        Check.equal(selected, passed, "completed without failures or skips");
    }
}
