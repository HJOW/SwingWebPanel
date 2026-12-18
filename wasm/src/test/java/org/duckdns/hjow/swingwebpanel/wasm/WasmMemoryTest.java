package org.duckdns.hjow.swingwebpanel.wasm;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.wasm.js.WasmMemoryObject;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.LinearMemory;

/** Checks WebAssembly.Memory construction and buffer sharing. / WebAssembly.Memory 생성과 버퍼 공유를 확인한다. */
public final class WasmMemoryTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmMemoryTest() {
    }

    /** Runs the memory checks. / 메모리 검사를 실행한다.
     * @param args unused command arguments / 사용하지 않는 명령행 인수 */
    public static void main(String[] args) {
        JsRealm realm = JsRealm.create();
        realm.evaluateScript("var mem = new WebAssembly.Memory({ initial: 1, maximum: 2 })", "memory.js");
        expect(realm, "mem.buffer.byteLength", "65536");
        expect(realm, "mem.buffer === mem.buffer", "true");
        expect(realm, "mem instanceof WebAssembly.Memory", "true");
        // JS 쓰기를 Core 가 읽고 Core 쓰기를 JS 가 읽는다.
        realm.evaluateScript("new Uint8Array(mem.buffer)[0] = 42", "memory.js");
        JsObject wrapper = (JsObject) realm.evaluateScript("mem", "memory.js");
        LinearMemory memory = ((WasmMemoryObject) wrapper).getMemory();
        if (memory.load8(0) != 42) {
            throw new AssertionError("JS write is not visible to Core");
        }
        memory.store8(1, 7);
        expect(realm, "new Uint8Array(mem.buffer)[1]", "7");
        // 증가하면 이전 버퍼는 분리되고 새 버퍼가 만들어진다.
        expect(realm, "var oldBuffer = mem.buffer; mem.grow(1)", "1");
        expect(realm, "oldBuffer.byteLength", "0");
        expect(realm, "mem.buffer.byteLength", "131072");
        expect(realm, "mem.buffer === oldBuffer", "false");
        // 최대를 넘는 증가는 RangeError
        expectThrown(realm, "mem.grow(1)", "RangeError");
        // 0 페이지 증가는 버퍼를 바꾸지 않는다.
        realm.evaluateScript("var zeroMem = new WebAssembly.Memory({ initial: 1, maximum: 2 });"
                + "var zeroBuffer = zeroMem.buffer;", "memory.js");
        expect(realm, "zeroMem.grow(0)", "1");
        expect(realm, "zeroMem.buffer === zeroBuffer", "true");
        expect(realm, "zeroBuffer.byteLength", "65536");
        // 실패한 증가는 버퍼를 유지한다.
        expectThrown(realm, "zeroMem.grow(2)", "RangeError");
        expect(realm, "zeroMem.buffer === zeroBuffer", "true");
        expect(realm, "new Uint8Array(zeroBuffer).length", "65536");
        // Wasm 쪽 memory.grow 도 같은 래퍼의 버퍼를 갱신한다.
        defineBytes(realm, "growBytes", growModule());
        realm.evaluateScript("var growInstance = new WebAssembly.Instance(new WebAssembly.Module(growBytes), {});"
                + "var growMem = growInstance.exports.mem; var growBuffer = growMem.buffer;", "memory.js");
        expect(realm, "growInstance.exports.grow()", "1");
        expect(realm, "growBuffer.byteLength", "0");
        expect(realm, "growMem.buffer.byteLength", "131072");
        // 모드별 버퍼 캐시, 전환 시 분리와 데이터 보존
        realm.evaluateScript("var modeMem = new WebAssembly.Memory({ initial: 1, maximum: 2 });"
                + "new Uint8Array(modeMem.buffer)[3] = 9;", "memory.js");
        expect(realm, "modeMem.toFixedLengthBuffer() === modeMem.toFixedLengthBuffer()", "true");
        expect(realm, "modeMem.toResizableBuffer() === modeMem.toResizableBuffer()", "true");
        expect(realm, "modeMem.toFixedLengthBuffer() === modeMem.toResizableBuffer()", "false");
        expect(realm, "modeMem.toResizableBuffer().maxByteLength", "131072");
        realm.evaluateScript("var modeResizable = modeMem.toResizableBuffer();"
                + "var modeFixed = modeMem.toFixedLengthBuffer();", "memory.js");
        expect(realm, "modeResizable.byteLength", "0");
        expect(realm, "new Uint8Array(modeFixed)[3]", "9");
        expectThrown(realm, "WebAssembly.Memory.prototype.toResizableBuffer.call({})", "TypeError");
        // 가변 버퍼의 resize 가 실제 메모리 증가로 이어진다.
        realm.evaluateScript("var resizeMem = new WebAssembly.Memory({ initial: 1, maximum: 3 });"
                + "var resizeBuffer = resizeMem.toResizableBuffer();"
                + "var tracking = new Uint8Array(resizeBuffer);"
                + "var fixedView = new Uint8Array(resizeBuffer, 0, 8);"
                + "tracking[0] = 5;", "memory.js");
        realm.evaluateScript("resizeBuffer.resize(131072)", "memory.js");
        expect(realm, "resizeBuffer.byteLength", "131072");
        expect(realm, "tracking.length", "131072");
        expect(realm, "fixedView.length", "8");
        expect(realm, "tracking[0]", "5");
        // 64KiB 배수가 아니거나, 줄이거나, 최대를 넘으면 RangeError
        expectThrown(realm, "resizeBuffer.resize(65537)", "RangeError");
        expectThrown(realm, "resizeBuffer.resize(65536)", "RangeError");
        expectThrown(realm, "resizeBuffer.resize(262144)", "RangeError");
        expect(realm, "resizeMem.toFixedLengthBuffer().byteLength", "131072");
        // 설명자 오류
        expectThrown(realm, "new WebAssembly.Memory({})", "TypeError");
        expectThrown(realm, "new WebAssembly.Memory({ initial: 65537 })", "RangeError");
        expectThrown(realm, "new WebAssembly.Memory({ initial: 1, maximum: 65537 })", "RangeError");
        expectThrown(realm, "new WebAssembly.Memory({ initial: 2, maximum: 1 })", "RangeError");
        // 2.0 의 MemoryDescriptor 에 shared 는 없으므로 무시한다.
        expect(realm, "new WebAssembly.Memory({ initial: 1, shared: true, maximum: 2 }).buffer instanceof ArrayBuffer", "true");
        expectThrown(realm, "WebAssembly.Memory({ initial: 1 })", "TypeError");
        expectThrown(realm, "Object.getOwnPropertyDescriptor(WebAssembly.Memory.prototype, 'buffer').get.call({})",
                "TypeError");
        System.out.println("WebAssembly memory OK");
    }

    /** Evaluates an expression and compares its string result. / 식을 실행해 문자열 결과를 비교한다.
     * @param realm realm / realm
     * @param source expression / 식
     * @param expected expected text / 기대 텍스트 */
    private static void expect(JsRealm realm, String source, String expected) {
        String actual = Ops.toString(realm.evaluateScript(source, "memory.js"));
        if (!expected.equals(actual)) {
            throw new AssertionError(source + " was " + actual);
        }
    }

    /** Runs a source and checks the name of the thrown error. / 원본을 실행해 던진 오류의 이름을 확인한다.
     * @param realm realm / realm
     * @param source script / 스크립트
     * @param expected expected error name / 기대 오류 이름 */
    private static void expectThrown(JsRealm realm, String source, String expected) {
        try {
            realm.evaluateScript(source, "memory.js");
            throw new AssertionError("Expected " + expected);
        } catch (JsException failure) {
            JsObject value = failure.getValue(realm) instanceof JsObject
                    ? (JsObject) failure.getValue(realm) : null;
            String actual = value != null ? Ops.toString(value.get("name", value)) : Ops.toString(failure.getValue(realm));
            if (!expected.equals(actual)) {
                throw new AssertionError("Expected " + expected + " but was " + actual);
            }
        }
    }

    /** Defines a global Uint8Array with bytes. / 바이트로 전역 Uint8Array 를 정의한다.
     * @param realm realm / realm
     * @param name global name / 전역 이름
     * @param bytes bytes / 바이트 */
    private static void defineBytes(JsRealm realm, String name, byte[] bytes) {
        StringBuilder source = new StringBuilder("new Uint8Array([");
        // 바이트를 쉼표로 이어 배열 리터럴을 만든다.
        for (int index = 0; index < bytes.length; index++) {
            if (index > 0) {
                source.append(',');
            }
            source.append(bytes[index] & 0xff);
        }
        source.append("])");
        realm.getGlobalObject().defineOwnProperty(name,
                org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor.data(
                    realm.evaluateScript(source.toString(), "memory.js"), true, false, true));
    }

    /** Module exporting a memory and a function that grows it. / 메모리와 그 메모리를 늘리는 함수를 내보내는 모듈.
     * @return module bytes / 모듈 바이트 */
    private static byte[] growModule() {
        return concat(WasmSampleModules.EMPTY_MODULE,
                new byte[] { 1, 5, 1, 0x60, 0, 1, 0x7f },
                new byte[] { 3, 2, 1, 0 },
                new byte[] { 5, 3, 1, 0, 1 },
                new byte[] { 7, 14, 2, 3, 'm', 'e', 'm', 2, 0, 4, 'g', 'r', 'o', 'w', 0, 0 },
                new byte[] { 10, 8, 1, 6, 0, 0x41, 1, 0x40, 0, 0x0b });
    }

    /** Concatenates byte arrays. / 바이트 배열을 잇는다.
     * @param parts parts / 부분
     * @return joined bytes / 이은 바이트 */
    private static byte[] concat(byte[]... parts) {
        int length = 0;
        // 조각들의 전체 길이를 구한다.
        for (int index = 0; index < parts.length; index++) {
            length += parts[index].length;
        }
        byte[] result = new byte[length];
        int position = 0;
        // 조각을 순서대로 이어 붙인다.
        for (int index = 0; index < parts.length; index++) {
            System.arraycopy(parts[index], 0, result, position, parts[index].length);
            position += parts[index].length;
        }
        return result;
    }
}
