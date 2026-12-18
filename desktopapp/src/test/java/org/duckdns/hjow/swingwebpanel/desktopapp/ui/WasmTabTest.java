package org.duckdns.hjow.swingwebpanel.desktopapp.ui;

/**
 * Runs a small WebAssembly function in a desktop tab and in its Worker. With the <code>desktop-wasm</code> profile the optional module
 * is on the class path; without it the page must not see a <code>WebAssembly</code> object and other scripts keep working.
 * <p>
 * 데스크톱 탭과 그 Worker에서 작은 WebAssembly 함수를 실행한다. <code>desktop-wasm</code> 프로필이면 선택 모듈이 클래스패스에 있고,
 * 없으면 페이지에 <code>WebAssembly</code> 객체가 없어야 하며 다른 스크립트는 그대로 동작해야 한다.
 */
public final class WasmTabTest extends WindowCase {

    /** Provider class of the optional module. / 선택 모듈의 공급자 클래스. */
    private static final String PROVIDER = "org.duckdns.hjow.swingwebpanel.wasm.js.WasmJsProvider";

    /**
     * Module exporting <code>answer</code>, which returns 42.
     * <code>answer</code> 를 내보내며 그 함수는 42 를 반환한다.
     */
    private static final String MODULE = "0,97,115,109,1,0,0,0,1,5,1,96,0,1,127,3,2,1,0,7,10,1,6,97,110,115,119,101,114,0,0,"
            + "10,6,1,4,0,65,42,11";

    /** Creates the test case. / 시험 사례를 만든다. */
    public WasmTabTest() {
    }

    /**
     * Calls the module in the tab and in a Worker, or sees that both lack WebAssembly.
     * <p>
     * 탭과 Worker에서 모듈을 호출하거나, 둘 다 WebAssembly가 없음을 확인한다.
     *
     * @throws Exception on failure / 실패 시
     */
    public void testModuleRunsInTabAndWorker() throws Exception {
        if (skipped()) {
            return;
        }
        boolean present = isPresent();
        String run = "function run(){if(typeof WebAssembly!=='object'){return Promise.resolve(typeof WebAssembly);}"
                + "return WebAssembly.instantiate(new Uint8Array([" + MODULE + "])).then(function(r){"
                + "return r.instance.exports.answer();});}";
        String worker = run + "run().then(function(v){postMessage(v);},function(e){postMessage(String(e));});";
        pages.serve("/worker.js", worker);
        pages.serve("/wasm", "<!doctype html><title>loading</title><script>" + run
                + "var w=new Worker('/worker.js');w.onmessage=function(e){run().then(function(v){"
                + "document.title='wasm:'+v+':'+e.data;w.terminate();});};</" + "script>");
        final String address = pages.startServer(0) + "/wasm";
        onEdt(new Runnable() {
            /** Opens the page in the shown tab. / 보이는 탭에서 페이지를 연다. */
            public void run() {
                window.getPanel().setPage(address);
            }
        });
        awaitTab(0, present ? "wasm:42:42" : "wasm:undefined:undefined");
    }

    /**
     * Tells whether the optional module is on the class path.
     * <p>
     * 선택 모듈이 클래스패스에 있는지 알려 준다.
     *
     * @return true if present / 있으면 true
     */
    private static boolean isPresent() {
        try {
            Class.forName(PROVIDER, false, WasmTabTest.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException absent) {
            return false;
        }
    }
}
