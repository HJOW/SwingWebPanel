package org.duckdns.hjow.swingwebpanel.wasm;

import org.duckdns.hjow.swingwebpanel.SwingWebPanel;

/** Runs a real document and Worker with the chosen product JARs. / 선택한 제품 JAR로 실제 문서와 Worker를 실행한다. */
public final class WasmBrowserSmoke {
    /** Class name used to verify which product JARs were supplied. / 제품 JAR 구성 확인에 사용하는 클래스 이름. */
    private static final String MODULE_CLASS = "org.duckdns.hjow.swingwebpanel.wasm.binary.WasmModuleHeader";

    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmBrowserSmoke() {
    }

    /** Checks DOM and Worker scripts without exposing the incomplete module. / 미완성 모듈을 노출하지 않고 DOM과 Worker 스크립트를 검사한다.
     * @param args one argument indicating presence of the optional JAR / 선택 JAR 유무를 나타내는 인수 하나
     * @throws InterruptedException if the browser wait is interrupted / 브라우저 대기가 인터럽트되면 */
    public static void main(String[] args) throws InterruptedException {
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
            panel.setContent("<!doctype html><p id='value'>21</p><script>"
                    + "var url=URL.createObjectURL(new Blob(['postMessage(typeof WebAssembly + \":\" + 6 * 7);'],{type:'text/javascript'}));"
                    + "var worker=new Worker(url);"
                    + "worker.onmessage=function(e){document.title=[typeof WebAssembly,document.getElementById('value').textContent,e.data]"
                    + ".join(':');worker.terminate();URL.revokeObjectURL(url);};"
                    + "worker.onerror=function(){document.title='worker error';};</script>", "text/html");
            String expected = "present".equals(args[0]) ? "object:21:object:42" : "undefined:21:undefined:42";
            long end = System.nanoTime() + 15000000000L;
            // 실제 문서의 DOM 조회와 Worker 메시지 콜백이 끝날 때까지 기다린다.
            while (!expected.equals(panel.getTitle()) && !"worker error".equals(panel.getTitle()) && System.nanoTime() < end) {
                Thread.sleep(20);
            }
            if (!expected.equals(panel.getTitle())) {
                throw new AssertionError("Browser window/worker result: " + panel.getTitle());
            }
            System.out.println("Browser and Worker OK (wasm JAR " + args[0] + ")");
        } finally {
            panel.dispose();
        }
    }
}
