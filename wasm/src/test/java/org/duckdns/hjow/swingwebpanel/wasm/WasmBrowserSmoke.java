package org.duckdns.hjow.swingwebpanel.wasm;

import java.util.concurrent.atomic.AtomicInteger;

import org.duckdns.hjow.swingwebpanel.ConsoleEvent;
import org.duckdns.hjow.swingwebpanel.ConsoleListener;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;

/** Runs a real document and Worker with the chosen product JARs. / 선택한 제품 JAR로 실제 문서와 Worker를 실행한다. */
public final class WasmBrowserSmoke {
    /** Class name used to verify which product JARs were supplied. / 제품 JAR 구성 확인에 사용하는 클래스 이름. */
    private static final String MODULE_CLASS = "org.duckdns.hjow.swingwebpanel.wasm.binary.WasmModuleHeader";

    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmBrowserSmoke() {
    }

    /** Writes a script source as a JavaScript string literal. / 스크립트 원본을 JavaScript 문자열 리터럴로 쓴다.
     * @param source script / 스크립트
     * @return quoted literal / 따옴표로 감싼 리터럴 */
    private static String quote(String source) {
        return '"' + source.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }

    /** Checks that module promises of a left page no longer run its script. / 떠난 페이지의 모듈 프라미스가 그 스크립트를 더 실행하지 않는지 확인한다.
     * @param panel panel / 패널
     * @param run module running script / 모듈 실행 스크립트
     * @throws InterruptedException if the wait is interrupted / 대기가 인터럽트되면 */
    private static void checkNavigationStopsJobs(SwingWebPanel panel, String run) throws InterruptedException {
        final AtomicInteger ticks = new AtomicInteger();
        panel.addConsoleListener(new ConsoleListener() {
            /** Counts the ticks of the first page. / 첫 페이지의 반복 횟수를 센다.
             * @param event console output / 콘솔 출력 */
            public void consoleMessage(ConsoleEvent event) {
                if ("tick".equals(event.getMessage())) {
                    ticks.incrementAndGet();
                }
            }
        });
        panel.setContent("<!doctype html><script>" + run
                + "function loop(){run().then(function(){console.log('tick');setTimeout(loop,5);});}loop();</script>",
                "text/html");
        long end = System.nanoTime() + 15000000000L;
        // 첫 페이지의 반복이 몇 번 돌 때까지 기다린다.
        while (ticks.get() < 3 && System.nanoTime() < end) {
            Thread.sleep(10);
        }
        if (ticks.get() < 3) {
            throw new AssertionError("Module loop did not start");
        }
        panel.setContent("<!doctype html><title>next</title>", "text/html");
        // 새 문서가 확정될 때까지 기다린다.
        while (!"next".equals(panel.getTitle()) && System.nanoTime() < end) {
            Thread.sleep(10);
        }
        Thread.sleep(300);
        int stopped = ticks.get();
        Thread.sleep(500);
        if (!"next".equals(panel.getTitle()) || ticks.get() != stopped) {
            throw new AssertionError("Disposed realm kept running");
        }
    }

    /** Runs a module in the document and the Worker when the JAR is present, and checks ordinary scripts without it. / JAR 가 있으면 문서와 Worker에서 모듈을 실행하고, 없으면 일반 스크립트만 검사한다.
     * @param args one argument indicating presence of the optional JAR / 선택 JAR 유무를 나타내는 인수 하나
     * @throws InterruptedException if the browser wait is interrupted / 브라우저 대기가 인터럽트되면 */
    public static void main(String[] args) throws InterruptedException {
        StringBuilder module = new StringBuilder();
        // 시험 모듈의 바이트를 배열 리터럴로 옮긴다.
        for (int index = 0; index < WasmSampleModules.CONST42_EXPORT_MODULE.length; index++) {
            module.append(index == 0 ? "" : ",").append(WasmSampleModules.CONST42_EXPORT_MODULE[index] & 0xff);
        }
        // 모듈이 없으면 실행하지 않고 "none" 을 돌려준다.
        String run = "function run(){if(typeof WebAssembly!=='object'){return Promise.resolve('none');}"
                + "return WebAssembly.instantiate(new Uint8Array([" + module + "])).then(function(r){"
                + "return r.instance.exports.answer();});}";
        boolean available;
        try {
            Class.forName(MODULE_CLASS, false, SwingWebPanel.class.getClassLoader());
            available = true;
        } catch (ClassNotFoundException absent) {
            available = false;
        }
        if (available != "present".equals(args[0])) {
            throw new AssertionError("Wrong WebAssembly JAR class path");
        }
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setContent("<!doctype html><p id='value'>21</p><script>" + run
                    + "var url=URL.createObjectURL(new Blob([" + quote(run
                            + "run().then(function(v){postMessage(typeof WebAssembly + ':' + v);},"
                            + "function(e){postMessage(String(e));});")
                    + "],{type:'text/javascript'}));"
                    + "var worker=new Worker(url);"
                    + "worker.onmessage=function(e){run().then(function(v){"
                    + "document.title=[typeof WebAssembly,v,document.getElementById('value').textContent,e.data].join(':');"
                    + "worker.terminate();URL.revokeObjectURL(url);},function(x){document.title=String(x);});};"
                    + "worker.onerror=function(){document.title='worker error';};</script>", "text/html");
            String expected = "present".equals(args[0]) ? "object:42:21:object:42" : "undefined:none:21:undefined:none";
            long end = System.nanoTime() + 15000000000L;
            // 실제 문서의 DOM 조회와 Worker 메시지 콜백이 끝날 때까지 기다린다.
            while (!expected.equals(panel.getTitle()) && !"worker error".equals(panel.getTitle()) && System.nanoTime() < end) {
                Thread.sleep(20);
            }
            if (!expected.equals(panel.getTitle())) {
                throw new AssertionError("Browser window/worker result: " + panel.getTitle());
            }
            if (available) {
                checkNavigationStopsJobs(panel, run);
            }
            System.out.println("Browser and Worker OK (wasm JAR " + args[0] + ")");
        } finally {
            panel.dispose();
        }
    }
}
