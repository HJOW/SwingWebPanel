package org.duckdns.hjow.swingwebpanel.wasm;

import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.Ops;

/** Checks normal script execution using the independent engine JAR. / 독립 엔진 JAR에서 일반 스크립트 실행을 확인한다. */
public final class WasmEngineSmoke {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmEngineSmoke() {
    }

    /** Checks script evaluation and the absence of a WebAssembly global. / 스크립트 평가와 WebAssembly 전역의 부재를 확인한다.
     * @param args unused command arguments / 사용하지 않는 명령행 인수 */
    public static void main(String[] args) {
        JsRealm realm = JsRealm.create();
        String result = Ops.toString(realm.evaluateScript("typeof WebAssembly + ':' + (6 * 7)", "wasm-bootstrap.js"));
        if (!"undefined:42".equals(result)) {
            throw new AssertionError("Standalone JavaScript result: " + result);
        }
        System.out.println("Standalone engine OK");
    }
}
