package org.duckdns.hjow.swingwebpanel.wasm;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.Ops;

/** Checks that the realm WebAssembly compilation policy gates compilation. / realm 의 WebAssembly 컴파일 정책이 컴파일을 제어하는지 확인한다. */
public final class WasmCspTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmCspTest() {
    }

    /** Runs the policy checks. / 정책 검사를 실행한다.
     * @param args unused command arguments / 사용하지 않는 명령행 인수 */
    public static void main(String[] args) {
        JsRealm realm = JsRealm.create();
        final int[] calls = { 0 };
        // 차단 정책: 컴파일은 CompileError 이고 정책은 호출된다.
        realm.setWasmCompilationPolicy(new JsRealm.WasmCompilationPolicy() {
            public boolean permitsCompilation() {
                calls[0]++;
                return false;
            }
        });
        expectBlocked(realm, "new WebAssembly.Module(new Uint8Array([0,97,115,109,1,0,0,0]))");
        expectBlocked(realm, "WebAssembly.validate(new Uint8Array([0,97,115,109,1,0,0,0]))");
        if (calls[0] < 2) {
            throw new AssertionError("Policy was not consulted");
        }
        // 보고 전용(허용) 정책: 컴파일은 계속된다.
        realm.setWasmCompilationPolicy(new JsRealm.WasmCompilationPolicy() {
            public boolean permitsCompilation() {
                calls[0]++;
                return true;
            }
        });
        realm.evaluateScript("var allowed = new WebAssembly.Module(new Uint8Array([0,97,115,109,1,0,0,0]))", "csp.js");
        expect(realm, "allowed instanceof WebAssembly.Module", "true");
        expect(realm, "WebAssembly.validate(new Uint8Array([0,97,115,109,1,0,0,0]))", "true");
        // 정책이 없으면 허용이다.
        realm.setWasmCompilationPolicy(null);
        expect(realm, "WebAssembly.validate(new Uint8Array([0,97,115,109,1,0,0,0]))", "true");
        System.out.println("WebAssembly CSP OK");
    }

    /** Asserts that a source is blocked with a CompileError. / 원본이 CompileError 로 차단되는지 확인한다.
     * @param realm realm / realm
     * @param source script / 스크립트 */
    private static void expectBlocked(JsRealm realm, String source) {
        try {
            realm.evaluateScript(source, "csp.js");
            throw new AssertionError("Expected CompileError");
        } catch (JsException failure) {
            JsObject value = failure.getValue(realm) instanceof JsObject
                    ? (JsObject) failure.getValue(realm) : null;
            String name = value != null ? Ops.toString(value.get("name", value)) : Ops.toString(failure.getValue(realm));
            if (!"CompileError".equals(name)) {
                throw new AssertionError("Expected CompileError but was " + name);
            }
        }
    }

    /** Evaluates an expression and compares its string result. / 식을 실행해 문자열 결과를 비교한다.
     * @param realm realm / realm
     * @param source expression / 식
     * @param expected expected text / 기대 텍스트 */
    private static void expect(JsRealm realm, String source, String expected) {
        String actual = Ops.toString(realm.evaluateScript(source, "csp.js"));
        if (!expected.equals(actual)) {
            throw new AssertionError(source + " was " + actual);
        }
    }
}
