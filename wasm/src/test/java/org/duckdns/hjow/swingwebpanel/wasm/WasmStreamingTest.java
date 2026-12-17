package org.duckdns.hjow.swingwebpanel.wasm;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.wasm.js.WasmStreaming;

/** Checks the streaming Response pre-checks: MIME, visibility and status. / 스트리밍 응답 선검사를 확인한다: MIME, 가시성, 상태. */
public final class WasmStreamingTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmStreamingTest() {
    }

    /** Runs the pre-check cases. / 선검사 사례를 실행한다.
     * @param args unused command arguments / 사용하지 않는 명령행 인수 */
    public static void main(String[] args) {
        JsRealm realm = JsRealm.create();
        // 정상 응답과 허용되는 MIME 표기
        accepted(realm, "({ type: 'default', status: 200, headers: { 'content-type': 'application/wasm' } })");
        accepted(realm, "({ status: 200, headers: { 'content-type': 'Application/WASM' } })");
        accepted(realm, "({ status: 200, headers: { 'content-type': '  application/wasm  ' } })");
        // 매개변수, 누락, 잘못된 MIME
        rejected(realm, "({ status: 200, headers: { 'content-type': 'application/wasm;charset=utf-8' } })");
        rejected(realm, "({ status: 200, headers: { 'content-type': 'application/wasm;' } })");
        rejected(realm, "({ status: 200 })");
        rejected(realm, "({ status: 200, headers: { 'content-type': 'text/plain' } })");
        // 상태와 가시성
        rejected(realm, "({ status: 404, headers: { 'content-type': 'application/wasm' } })");
        rejected(realm, "({ type: 'opaque', status: 200, headers: { 'content-type': 'application/wasm' } })");
        // Response 가 아닌 값
        rejected(realm, "1");
        System.out.println("WebAssembly streaming pre-check OK");
    }

    /** Asserts that the response passes the pre-check. / 응답이 선검사를 통과하는지 확인한다.
     * @param realm realm / realm
     * @param source response expression / 응답 식 */
    private static void accepted(JsRealm realm, String source) {
        WasmStreaming.checkResponse(realm.evaluateScript(source, "stream.js"));
    }

    /** Asserts that the response is rejected with a TypeError. / 응답이 TypeError 로 거부되는지 확인한다.
     * @param realm realm / realm
     * @param source response expression / 응답 식 */
    private static void rejected(JsRealm realm, String source) {
        try {
            WasmStreaming.checkResponse(realm.evaluateScript(source, "stream.js"));
            throw new AssertionError("Accepted: " + source);
        } catch (JsException failure) {
            if (!"TypeError".equals(Ops.toString(failure.getValue(realm) instanceof org.duckdns.hjow.swingwebpanel.js.JsObject
                    ? ((org.duckdns.hjow.swingwebpanel.js.JsObject) failure.getValue(realm)).get("name",
                        (org.duckdns.hjow.swingwebpanel.js.JsObject) failure.getValue(realm)) : failure.getValue(realm)))) {
                throw new AssertionError("Not a TypeError: " + source);
            }
        }
    }
}
