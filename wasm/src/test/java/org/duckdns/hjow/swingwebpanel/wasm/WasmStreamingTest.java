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
        adapt(realm);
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
        // compileStreaming: 본문을 한 번 소비해 컴파일한다.
        realm.evaluateScript("var bodyCalls = 0;"
                + "var okResponse = { status: 200, headers: { 'content-type': 'application/wasm' },"
                + "  arrayBuffer: function() { bodyCalls++; return Promise.resolve(new Uint8Array([0,97,115,109,1,0,0,0]).buffer); } };"
                + "var compiled = null; var compiledError = null;"
                + "WebAssembly.compileStreaming(okResponse).then(function(m){ compiled = m; }, function(e){ compiledError = e; });",
                "stream.js");
        org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseJobs.drain(realm);
        expect(realm, "compiled instanceof WebAssembly.Module", "true");
        expect(realm, "bodyCalls", "1");
        // Promise<Response> 입력
        realm.evaluateScript("var promised = null;"
                + "WebAssembly.compileStreaming(Promise.resolve(okResponse)).then(function(m){ promised = m; });",
                "stream.js");
        org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseJobs.drain(realm);
        expect(realm, "promised instanceof WebAssembly.Module", "true");
        // MIME 오류는 TypeError, 잘못된 바이트는 CompileError, 본문 거부는 그 이유를 전달한다.
        realm.evaluateScript("var failures = [];"
                + "var badMime = { status: 200, headers: { 'content-type': 'text/plain' }, arrayBuffer: function() { return Promise.resolve(new ArrayBuffer(0)); } };"
                + "var badBytes = { status: 200, headers: { 'content-type': 'application/wasm' }, arrayBuffer: function() { return Promise.resolve(new Uint8Array([0,97,115]).buffer); } };"
                + "var reason = { why: 'body' };"
                + "var badBody = { status: 200, headers: { 'content-type': 'application/wasm' }, arrayBuffer: function() { return Promise.reject(reason); } };"
                + "var seenReason = null;"
                + "WebAssembly.compileStreaming(badMime).then(null, function(e){ failures.push(e.name); });"
                + "WebAssembly.compileStreaming(badBytes).then(null, function(e){ failures.push(e.name); });"
                + "WebAssembly.compileStreaming(badBody).then(null, function(e){ failures.push(e === reason ? 'reason' : 'other'); });",
                "stream.js");
        org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseJobs.drain(realm);
        expect(realm, "failures.join(',')", "TypeError,CompileError,reason");
        // instantiateStreaming 은 {module, instance} 로 resolve 한다.
        realm.evaluateScript("var instantiated = null; var instantiateError = null;"
                + "var instResponse = { status: 200, headers: { 'content-type': 'application/wasm' },"
                + "  arrayBuffer: function() { return Promise.resolve(new Uint8Array([0,97,115,109,1,0,0,0]).buffer); } };"
                + "WebAssembly.instantiateStreaming(instResponse, {}).then(function(v){ instantiated = v; }, function(e){ instantiateError = e; });",
                "stream.js");
        org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseJobs.drain(realm);
        expect(realm, "instantiated.module instanceof WebAssembly.Module", "true");
        expect(realm, "instantiated.instance instanceof WebAssembly.Instance", "true");
        // 가져오기 오류는 reject 된다.
        realm.evaluateScript("var linkError = null;"
                + "var importResponse = { status: 200, headers: { 'content-type': 'application/wasm' },"
                + "  arrayBuffer: function() { return Promise.resolve(new Uint8Array([0,97,115,109,1,0,0,0,1,4,1,96,0,0,2,7,1,1,109,1,102,0,0]).buffer); } };"
                + "WebAssembly.instantiateStreaming(importResponse, {}).then(null, function(e){ linkError = e.name; });",
                "stream.js");
        org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseJobs.drain(realm);
        expect(realm, "linkError", "TypeError");
        // 폐기된 realm 에서는 본문이 도착해도 완료 작업이 실행되지 않는다.
        JsRealm discarded = JsRealm.create();
        adapt(discarded);
        discarded.evaluateScript("var discResult = 'pending'; var resolveBody;"
                + "var discResponse = { status: 200, headers: { 'content-type': 'application/wasm' },"
                + "  arrayBuffer: function() { return new Promise(function(resolve) { resolveBody = resolve; }); } };"
                + "WebAssembly.compileStreaming(discResponse).then(function(){ discResult = 'resolved'; },"
                + " function(){ discResult = 'rejected'; });",
                "stream.js");
        // 본문 소비가 시작된 뒤에 realm 을 폐기한다.
        org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseJobs.drain(discarded);
        discarded.discard();
        discarded.evaluateScript("resolveBody(new Uint8Array([0,97,115,109,1,0,0,0]).buffer)", "stream.js");
        org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseJobs.drain(discarded);
        expect(discarded, "discResult", "pending");
        System.out.println("WebAssembly streaming pre-check OK");
    }

    /** Installs a test host that treats plain objects with a status as Response objects. / status 가 있는 일반 객체를 Response 로 보는 시험 호스트를 설치한다.
     * @param realm realm / realm */
    private static void adapt(final JsRealm realm) {
        realm.setWasmResponseAdapter(new JsRealm.WasmResponseAdapter() {
            /** Reads the duck-typed response. / 덕 타이핑한 응답을 읽는다. */
            public JsRealm.WasmResponse adapt(final org.duckdns.hjow.swingwebpanel.js.JsValue value) {
                if (!(value instanceof org.duckdns.hjow.swingwebpanel.js.JsObject)) {
                    return null;
                }
                final org.duckdns.hjow.swingwebpanel.js.JsObject object =
                        (org.duckdns.hjow.swingwebpanel.js.JsObject) value;
                return new JsRealm.WasmResponse() {
                    /** Reads headers['content-type']. / headers['content-type'] 를 읽는다. */
                    public String contentType() {
                        org.duckdns.hjow.swingwebpanel.js.JsValue headers = object.get("headers", object);
                        if (!(headers instanceof org.duckdns.hjow.swingwebpanel.js.JsObject)) {
                            return null;
                        }
                        org.duckdns.hjow.swingwebpanel.js.JsValue type =
                                ((org.duckdns.hjow.swingwebpanel.js.JsObject) headers).get("content-type", headers);
                        return type.isUndefined() ? null : Ops.toString(type);
                    }

                    /** Reads type. / type 을 읽는다. */
                    public boolean isCorsSameOrigin() {
                        return !"opaque".equals(Ops.toString(object.get("type", object)));
                    }

                    /** Reads status. / status 를 읽는다. */
                    public int status() {
                        return (int) Ops.toNumber(object.get("status", object));
                    }

                    /** Calls arrayBuffer(). / arrayBuffer() 를 호출한다. */
                    public org.duckdns.hjow.swingwebpanel.js.JsValue arrayBuffer() {
                        return Ops.invoke(realm, object, "arrayBuffer", new org.duckdns.hjow.swingwebpanel.js.JsValue[0]);
                    }
                };
            }
        });
    }

    /** Evaluates an expression and compares its string result. / 식을 실행해 문자열 결과를 비교한다.
     * @param realm realm / realm
     * @param source expression / 식
     * @param expected expected text / 기대 텍스트 */
    private static void expect(JsRealm realm, String source, String expected) {
        String actual = Ops.toString(realm.evaluateScript(source, "stream.js"));
        if (!expected.equals(actual)) {
            throw new AssertionError(source + " was " + actual);
        }
    }

    /** Asserts that the response passes the pre-check. / 응답이 선검사를 통과하는지 확인한다.
     * @param realm realm / realm
     * @param source response expression / 응답 식 */
    private static void accepted(JsRealm realm, String source) {
        WasmStreaming.check(realm, realm.evaluateScript(source, "stream.js"));
    }

    /** Asserts that the response is rejected with a TypeError. / 응답이 TypeError 로 거부되는지 확인한다.
     * @param realm realm / realm
     * @param source response expression / 응답 식 */
    private static void rejected(JsRealm realm, String source) {
        try {
            WasmStreaming.check(realm, realm.evaluateScript(source, "stream.js"));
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
