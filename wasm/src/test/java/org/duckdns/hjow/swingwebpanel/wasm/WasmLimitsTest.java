package org.duckdns.hjow.swingwebpanel.wasm;

import java.io.ByteArrayOutputStream;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;
import org.duckdns.hjow.swingwebpanel.js.ScriptAbortedException;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.ArrayBufferObject;
import org.duckdns.hjow.swingwebpanel.wasm.js.WasmLimits;
import org.duckdns.hjow.swingwebpanel.wasm.js.WasmValidate;

/**
 * Checks the implementation limits of the JavaScript API (WebAssembly JS Interface §7) and the runtime resource
 * limits: stack depth, cancellation, task time, memory and table growth, and prototypes across realms.
 * <p>
 * JavaScript API 의 구현 한도(WebAssembly JS Interface §7)와 실행 자원 한도(호출 깊이, 취소, 작업 시간,
 * 메모리·테이블 증가), realm 사이의 프로토타입을 확인한다.
 */
public final class WasmLimitsTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmLimitsTest() {
    }

    /** Runs the checks. / 검사를 실행한다.
     * @param args unused command arguments / 사용하지 않는 명령행 인수 */
    public static void main(String[] args) {
        structuralLimits();
        runtimeLimits();
        realmPrototypes();
        System.out.println("WebAssembly limits OK (module size over 1 GiB is not exercised)");
    }

    /** Checks every structural limit just inside and just over it where the input stays small. / 입력이 작은 구조 한도를 경계 안팎에서 확인한다. */
    private static void structuralLimits() {
        JsRealm realm = JsRealm.create();
        accept(realm, types(1, WasmLimits.MAX_PARAMETERS, 0));
        reject(realm, types(1, WasmLimits.MAX_PARAMETERS + 1, 0));
        accept(realm, types(1, 0, WasmLimits.MAX_RESULTS));
        reject(realm, types(1, 0, WasmLimits.MAX_RESULTS + 1));
        accept(realm, types(WasmLimits.MAX_TYPES, 0, 0));
        reject(realm, types(WasmLimits.MAX_TYPES + 1, 0, 0));
        accept(realm, functions(1, WasmLimits.MAX_LOCALS, 0));
        reject(realm, functions(1, WasmLimits.MAX_LOCALS + 1, 0));
        accept(realm, functions(1, 0, WasmLimits.MAX_FUNCTION_SIZE - 2));
        reject(realm, functions(1, 0, WasmLimits.MAX_FUNCTION_SIZE - 1));
        reject(realm, functions(WasmLimits.MAX_FUNCTIONS + 1, 0, 0));
        accept(realm, imports(WasmLimits.MAX_IMPORTS));
        reject(realm, imports(WasmLimits.MAX_IMPORTS + 1));
        accept(realm, exports(WasmLimits.MAX_EXPORTS));
        reject(realm, exports(WasmLimits.MAX_EXPORTS + 1));
        reject(realm, globals(WasmLimits.MAX_GLOBALS + 1));
        accept(realm, dataSegments(WasmLimits.MAX_DATA_SEGMENTS));
        reject(realm, dataSegments(WasmLimits.MAX_DATA_SEGMENTS + 1));
        reject(realm, tables(WasmLimits.MAX_TABLES + 1, 0));
        accept(realm, tables(1, WasmLimits.MAX_TABLE_SIZE));
        reject(realm, tables(1, WasmLimits.MAX_TABLE_SIZE + 1));
    }

    /** Checks runtime resource limits. / 실행 자원 한도를 확인한다. */
    private static void runtimeLimits() {
        JsRealm realm = JsRealm.create();
        // 메모리와 테이블의 생성·증가 한도.
        error(realm, "new WebAssembly.Memory({ initial: 65536 })", "RangeError");
        error(realm, "new WebAssembly.Memory({ initial: 0, maximum: 1 }).grow(2)", "RangeError");
        error(realm, "new WebAssembly.Table({ element: 'anyfunc', initial: " + (WasmLimits.MAX_TABLE_SIZE + 1) + " })",
                "RangeError");
        error(realm, "new WebAssembly.Table({ element: 'anyfunc', initial: 1 }).grow(" + WasmLimits.MAX_TABLE_SIZE + ")",
                "RangeError");
        expect(realm, "new WebAssembly.Table({ element: 'anyfunc', initial: 1 }).length", "1");
        // 무한 재귀는 RangeError, 무한 반복은 시간 한도로 중단된다.
        define(realm, "recurse", loopModule(true));
        define(realm, "spin", loopModule(false));
        error(realm, "new WebAssembly.Instance(new WebAssembly.Module(recurse)).exports.f()", "RangeError");
        realm.getLimits().setMaxTimeMillis(200);
        long started = System.currentTimeMillis();
        try {
            realm.evaluateScript("new WebAssembly.Instance(new WebAssembly.Module(spin)).exports.f()", "limits.js");
            throw new AssertionError("Endless loop returned");
        } catch (ScriptAbortedException expected) {
            if (expected.getReason() != ScriptAbortedException.Reason.TIME_LIMIT) {
                throw new AssertionError("Unexpected reason " + expected.getReason());
            }
        }
        if (System.currentTimeMillis() - started > 10000) {
            throw new AssertionError("The time limit was not applied");
        }
        realm.getLimits().setMaxTimeMillis(0);
        realm.getLimits().cancel();
        try {
            realm.evaluateScript("new WebAssembly.Instance(new WebAssembly.Module(spin)).exports.f()", "limits.js");
            throw new AssertionError("Cancelled realm executed");
        } catch (ScriptAbortedException expected) {
            // 취소된 realm 은 실행하지 않는다.
        }
    }

    /** Checks new.target prototypes from another realm (the WPT proto-from-ctor-realm cases). / 다른 realm 의 new.target 프로토타입을 확인한다(WPT proto-from-ctor-realm 사례). */
    private static void realmPrototypes() {
        JsRealm first = JsRealm.create();
        JsRealm second = JsRealm.create();
        second.evaluateScript("var target = function () {}; target.prototype = 1;", "other.js");
        first.getGlobalObject().defineOwnProperty("target", PropertyDescriptor.data(
                second.getGlobalObject().get("target", second.getGlobalObject()), true, false, true));
        first.getGlobalObject().defineOwnProperty("other", PropertyDescriptor.data(
                second.getGlobalObject().get("WebAssembly", second.getGlobalObject()), true, false, true));
        String[] cases = { "Module:new Uint8Array([0,97,115,109,1,0,0,0])", "Memory:{initial:0}",
            "Table:{element:'anyfunc',initial:0}", "Global:{value:'i32'}", "CompileError:''", "LinkError:''",
            "RuntimeError:''" };
        // 프로토타입이 객체가 아니면 new.target 의 realm 내장 프로토타입을 쓴다.
        for (int index = 0; index < cases.length; index++) {
            int colon = cases[index].indexOf(':');
            String name = cases[index].substring(0, colon);
            expect(first, "Object.getPrototypeOf(Reflect.construct(WebAssembly." + name + ", ["
                    + cases[index].substring(colon + 1) + "], target)) === other." + name + ".prototype", "true");
        }
    }

    /** Requires a module to compile. / 모듈이 컴파일되어야 한다.
     * @param realm realm / realm
     * @param bytes module / 모듈 */
    private static void accept(JsRealm realm, byte[] bytes) {
        if (!WasmValidate.validate(realm, buffer(realm, bytes))) {
            throw new AssertionError("Module within the limit was rejected (" + bytes.length + " bytes)");
        }
    }

    /** Requires a module over a limit to be rejected. / 한도를 넘는 모듈은 거부되어야 한다.
     * @param realm realm / realm
     * @param bytes module / 모듈 */
    private static void reject(JsRealm realm, byte[] bytes) {
        if (WasmValidate.validate(realm, buffer(realm, bytes))) {
            throw new AssertionError("Module over the limit was accepted (" + bytes.length + " bytes)");
        }
        define(realm, "tooLarge", bytes);
        error(realm, "new WebAssembly.Module(tooLarge)", "CompileError");
    }

    /** Wraps bytes in an ArrayBuffer of the realm. / 바이트를 realm 의 ArrayBuffer 로 감싼다.
     * @param realm realm / realm
     * @param bytes bytes / 바이트
     * @return buffer / 버퍼 */
    private static ArrayBufferObject buffer(JsRealm realm, byte[] bytes) {
        return new ArrayBufferObject(realm.getIntrinsic("%ArrayBufferPrototype%"), bytes);
    }

    /** Defines a global buffer. / 전역 버퍼를 정의한다.
     * @param realm realm / realm
     * @param name name / 이름
     * @param bytes bytes / 바이트 */
    private static void define(JsRealm realm, String name, byte[] bytes) {
        realm.getGlobalObject().defineOwnProperty(name, PropertyDescriptor.data(buffer(realm, bytes), true, false, true));
    }

    /** Requires a script to throw the named error. / 스크립트가 이름의 오류를 던져야 한다.
     * @param realm realm / realm
     * @param source script / 스크립트
     * @param name error name / 오류 이름 */
    private static void error(JsRealm realm, String source, String name) {
        try {
            realm.evaluateScript(source, "limits.js");
        } catch (JsException failure) {
            Object value = failure.getValue(realm);
            String actual = value instanceof JsObject
                    ? Ops.toString(((JsObject) value).get("name", (JsObject) value)) : String.valueOf(value);
            if (!name.equals(actual)) {
                throw new AssertionError(source + " threw " + actual);
            }
            return;
        }
        throw new AssertionError(source + " did not throw");
    }

    /** Compares the string result of an expression. / 식의 문자열 결과를 비교한다.
     * @param realm realm / realm
     * @param source expression / 식
     * @param expected expected / 기대 */
    private static void expect(JsRealm realm, String source, String expected) {
        String actual = Ops.toString(realm.evaluateScript(source, "limits.js"));
        if (!expected.equals(actual)) {
            throw new AssertionError(source + " was " + actual);
        }
    }

    /** Builds a module exporting an endless recursion or loop as {@code f}. / 끝없는 재귀나 반복을 {@code f} 로 내보내는 모듈을 만든다.
     * @param recursive true for recursion / 재귀이면 true
     * @return module / 모듈 */
    private static byte[] loopModule(boolean recursive) {
        ByteArrayOutputStream module = header();
        section(module, 1, new byte[] { 1, 0x60, 0, 0 });
        section(module, 3, new byte[] { 1, 0 });
        section(module, 7, new byte[] { 1, 1, 'f', 0, 0 });
        byte[] body = recursive ? new byte[] { 0, 0x10, 0, 0x0b } : new byte[] { 0, 0x03, 0x40, 0x0c, 0, 0x0b, 0x0b };
        ByteArrayOutputStream code = new ByteArrayOutputStream();
        u32(code, 1);
        u32(code, body.length);
        code.write(body, 0, body.length);
        section(module, 10, code.toByteArray());
        return module.toByteArray();
    }

    /** Builds a type section. / 타입 섹션을 만든다.
     * @param count types / 타입 수
     * @param parameters parameters per type / 타입당 매개변수 수
     * @param results results per type / 타입당 결과 수
     * @return module / 모듈 */
    private static byte[] types(int count, int parameters, int results) {
        ByteArrayOutputStream section = new ByteArrayOutputStream();
        u32(section, count);
        // 같은 시그니처를 반복한다.
        for (int index = 0; index < count; index++) {
            section.write(0x60);
            u32(section, parameters);
            repeat(section, 0x7f, parameters);
            u32(section, results);
            repeat(section, 0x7f, results);
        }
        ByteArrayOutputStream module = header();
        section(module, 1, section.toByteArray());
        return module.toByteArray();
    }

    /** Builds functions with locals and a body of nop instructions. / 지역 변수와 nop 몸체를 가진 함수를 만든다.
     * @param count functions / 함수 수
     * @param locals i32 locals / i32 지역 변수 수
     * @param nops nop instructions per body / 몸체당 nop 수
     * @return module / 모듈 */
    private static byte[] functions(int count, int locals, int nops) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        if (locals == 0) {
            body.write(0);
        } else {
            body.write(1);
            u32(body, locals);
            body.write(0x7f);
        }
        repeat(body, 0x01, nops);
        body.write(0x0b);
        ByteArrayOutputStream declarations = new ByteArrayOutputStream();
        u32(declarations, count);
        repeat(declarations, 0, count);
        ByteArrayOutputStream code = new ByteArrayOutputStream();
        u32(code, count);
        byte[] one = body.toByteArray();
        // 같은 몸체를 함수 수만큼 넣는다.
        for (int index = 0; index < count; index++) {
            u32(code, one.length);
            code.write(one, 0, one.length);
        }
        ByteArrayOutputStream module = header();
        section(module, 1, new byte[] { 1, 0x60, 0, 0 });
        section(module, 3, declarations.toByteArray());
        section(module, 10, code.toByteArray());
        return module.toByteArray();
    }

    /** Builds global imports. / 전역 import 를 만든다.
     * @param count imports / import 수
     * @return module / 모듈 */
    private static byte[] imports(int count) {
        ByteArrayOutputStream section = new ByteArrayOutputStream();
        u32(section, count);
        // 이름이 같아도 import 는 유효하다.
        for (int index = 0; index < count; index++) {
            section.write(1);
            section.write('m');
            section.write(1);
            section.write('g');
            section.write(3);
            section.write(0x7f);
            section.write(0);
        }
        ByteArrayOutputStream module = header();
        section(module, 2, section.toByteArray());
        return module.toByteArray();
    }

    /** Builds exports of one global under distinct names. / 전역 하나를 다른 이름으로 내보낸다.
     * @param count exports / export 수
     * @return module / 모듈 */
    private static byte[] exports(int count) {
        ByteArrayOutputStream section = new ByteArrayOutputStream();
        u32(section, count);
        // 이름은 16진 번호다.
        for (int index = 0; index < count; index++) {
            byte[] name = Integer.toHexString(index).getBytes(java.nio.charset.Charset.forName("UTF-8"));
            u32(section, name.length);
            section.write(name, 0, name.length);
            section.write(3);
            section.write(0);
        }
        ByteArrayOutputStream module = header();
        section(module, 6, new byte[] { 1, 0x7f, 0, 0x41, 0, 0x0b });
        section(module, 7, section.toByteArray());
        return module.toByteArray();
    }

    /** Builds globals. / 전역을 만든다.
     * @param count globals / 전역 수
     * @return module / 모듈 */
    private static byte[] globals(int count) {
        ByteArrayOutputStream section = new ByteArrayOutputStream();
        u32(section, count);
        // i32 상수 전역을 반복한다.
        for (int index = 0; index < count; index++) {
            section.write(0x7f);
            section.write(0);
            section.write(0x41);
            section.write(0);
            section.write(0x0b);
        }
        ByteArrayOutputStream module = header();
        section(module, 6, section.toByteArray());
        return module.toByteArray();
    }

    /** Builds passive data segments. / 수동 데이터 세그먼트를 만든다.
     * @param count segments / 세그먼트 수
     * @return module / 모듈 */
    private static byte[] dataSegments(int count) {
        ByteArrayOutputStream section = new ByteArrayOutputStream();
        u32(section, count);
        // 빈 수동 세그먼트를 반복한다.
        for (int index = 0; index < count; index++) {
            section.write(1);
            section.write(0);
        }
        ByteArrayOutputStream module = header();
        section(module, 11, section.toByteArray());
        return module.toByteArray();
    }

    /** Builds tables. / 테이블을 만든다.
     * @param count tables / 테이블 수
     * @param minimum initial size / 초기 크기
     * @return module / 모듈 */
    private static byte[] tables(int count, int minimum) {
        ByteArrayOutputStream section = new ByteArrayOutputStream();
        u32(section, count);
        // funcref 테이블을 반복한다.
        for (int index = 0; index < count; index++) {
            section.write(0x70);
            section.write(0);
            u32(section, minimum);
        }
        ByteArrayOutputStream module = header();
        section(module, 4, section.toByteArray());
        return module.toByteArray();
    }

    /** Starts a module with the magic and version. / 매직과 버전으로 모듈을 시작한다.
     * @return stream / 스트림 */
    private static ByteArrayOutputStream header() {
        ByteArrayOutputStream module = new ByteArrayOutputStream();
        byte[] header = { 0, 'a', 's', 'm', 1, 0, 0, 0 };
        module.write(header, 0, header.length);
        return module;
    }

    /** Appends a section. / 섹션을 붙인다.
     * @param module module / 모듈
     * @param id section id / 섹션 번호
     * @param payload payload / 본문 */
    private static void section(ByteArrayOutputStream module, int id, byte[] payload) {
        module.write(id);
        u32(module, payload.length);
        module.write(payload, 0, payload.length);
    }

    /** Writes an unsigned LEB128 value. / 부호 없는 LEB128 값을 쓴다.
     * @param out stream / 스트림
     * @param value value / 값 */
    private static void u32(ByteArrayOutputStream out, int value) {
        int rest = value;
        // 7비트씩 쓴다.
        while (true) {
            int next = rest & 0x7f;
            rest >>>= 7;
            out.write(rest == 0 ? next : next | 0x80);
            if (rest == 0) {
                return;
            }
        }
    }

    /** Writes a repeated byte. / 같은 바이트를 반복해 쓴다.
     * @param out stream / 스트림
     * @param value byte / 바이트
     * @param count repetitions / 반복 수 */
    private static void repeat(ByteArrayOutputStream out, int value, int count) {
        // 지정한 횟수만큼 쓴다.
        for (int index = 0; index < count; index++) {
            out.write(value);
        }
    }
}
