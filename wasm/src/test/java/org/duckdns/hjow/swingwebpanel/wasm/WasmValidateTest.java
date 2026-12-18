package org.duckdns.hjow.swingwebpanel.wasm;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsNumber;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.wasm.js.WasmValidate;

/** Checks WebAssembly.validate: valid, malformed, invalid, non-BufferSource and start traps. / WebAssembly.validate 를 확인한다: 정상, 잘못된 바이트, 검증 실패, BufferSource 아님, 시작 트랩. */
public final class WasmValidateTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmValidateTest() {
    }

    /** Runs the validate checks. / validate 검사를 실행한다.
     * @param args unused command arguments / 사용하지 않는 명령행 인수 */
    public static void main(String[] args) {
        JsRealm realm = JsRealm.create();
        // 정상 모듈
        if (!WasmValidate.validate(realm, buffer(realm, WasmSampleModules.EMPTY_MODULE))) {
            throw new AssertionError("Empty module rejected");
        }
        if (!WasmValidate.validate(realm, buffer(realm, WasmSampleModules.CONST42_EXPORT_MODULE))) {
            throw new AssertionError("Const 42 module rejected");
        }
        // 잘린 헤더는 해석 실패
        if (WasmValidate.validate(realm, buffer(realm, WasmSampleModules.TRUNCATED_HEADER))) {
            throw new AssertionError("Truncated header accepted");
        }
        // 함수 섹션이 타입 없이 함수를 선언하면 검증 실패
        byte[] invalid = concat(WasmSampleModules.EMPTY_MODULE, new byte[] { 3, 2, 1, 0 });
        if (WasmValidate.validate(realm, buffer(realm, invalid))) {
            throw new AssertionError("Invalid module accepted");
        }
        // 시작 함수가 트랩할 모듈도 validate 는 true 이고 시작 함수를 실행하지 않는다.
        byte[] trappingStart = concat(WasmSampleModules.EMPTY_MODULE,
                new byte[] { 1, 4, 1, 0x60, 0, 0 },
                new byte[] { 3, 2, 1, 0 },
                new byte[] { 8, 1, 0 },
                new byte[] { 10, 5, 1, 3, 0, 0, 0x0b });
        if (!WasmValidate.validate(realm, buffer(realm, trappingStart))) {
            throw new AssertionError("Trapping start module rejected");
        }
        // BufferSource 가 아니면 TypeError
        try {
            WasmValidate.validate(realm, JsNumber.of(1));
            throw new AssertionError("Number accepted");
        } catch (JsException expected) {
            // Web IDL TypeError
        }
        System.out.println("WebAssembly validate OK");
    }

    /** Builds a Uint8Array from bytes. / 바이트로 Uint8Array 를 만든다.
     * @param realm realm / realm
     * @param bytes bytes / 바이트
     * @return typed array value / 타입 배열 값 */
    private static JsValue buffer(JsRealm realm, byte[] bytes) {
        StringBuilder source = new StringBuilder("new Uint8Array([");
        // 바이트를 쉼표로 이어 배열 리터럴을 만든다.
        for (int index = 0; index < bytes.length; index++) {
            if (index > 0) {
                source.append(',');
            }
            source.append(bytes[index] & 0xff);
        }
        source.append("])");
        return realm.evaluateScript(source.toString(), "validate.js");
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
