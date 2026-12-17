package org.duckdns.hjow.swingwebpanel.wasm;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.wasm.js.WasmBufferSource;

/** Checks BufferSource copying for the JS binding. / JS 바인딩의 BufferSource 복사를 확인한다. */
public final class WasmBufferSourceTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmBufferSourceTest() {
    }

    /** Runs the BufferSource checks. / BufferSource 검사를 실행한다.
     * @param args unused command arguments / 사용하지 않는 명령행 인수 */
    public static void main(String[] args) {
        JsRealm realm = JsRealm.create();
        expect(realm, "new Uint8Array([1,2,3,4])", new byte[] { 1, 2, 3, 4 });
        // 뷰가 덮는 범위만 복사한다.
        expect(realm, "new Uint8Array([9,1,2,3,9]).subarray(1,4)", new byte[] { 1, 2, 3 });
        expect(realm, "new DataView(new Uint8Array([7,8,9,10]).buffer, 1, 2)", new byte[] { 8, 9 });
        expect(realm, "new ArrayBuffer(0)", new byte[0]);
        // 복사본은 원본과 독립이다.
        JsValue source = realm.evaluateScript("var shared = new Uint8Array([5,6]); shared", "buffer.js");
        byte[] copy = WasmBufferSource.copy(source);
        realm.evaluateScript("shared[0] = 99", "buffer.js");
        if (copy[0] != 5) {
            throw new AssertionError("Copy is not independent");
        }
        // BufferSource 가 아닌 값은 TypeError 다.
        try {
            WasmBufferSource.copy(realm.evaluateScript("({})", "buffer.js"));
            throw new AssertionError("Plain object accepted");
        } catch (JsException expected) {
            // Web IDL TypeError
        }
        System.out.println("WebAssembly buffer source OK");
    }

    /** Evaluates a source and compares the copied bytes. / 원본을 실행해 복사 바이트를 비교한다.
     * @param realm realm / realm
     * @param source expression / 식
     * @param expected expected bytes / 기대 바이트 */
    private static void expect(JsRealm realm, String source, byte[] expected) {
        byte[] actual = WasmBufferSource.copy(realm.evaluateScript(source, "buffer.js"));
        if (actual.length != expected.length) {
            throw new AssertionError(source + " length " + actual.length);
        }
        for (int index = 0; index < expected.length; index++) {
            if (actual[index] != expected[index]) {
                throw new AssertionError(source + " byte " + index);
            }
        }
    }
}
