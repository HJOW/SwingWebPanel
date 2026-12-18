package org.duckdns.hjow.swingwebpanel.wasm;

import org.duckdns.hjow.swingwebpanel.wasm.binary.ModuleReader;
import org.duckdns.hjow.swingwebpanel.wasm.binary.WasmMalformedException;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValidatedModule;
import org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.ExecutionLimits;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.FunctionInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Instantiation;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Interpreter;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.ModuleInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.ModuleLinker;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Store;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmInstantiationException;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmTrapException;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmValue;
import org.duckdns.hjow.swingwebpanel.wasm.validate.ModuleValidator;
import org.duckdns.hjow.swingwebpanel.wasm.validate.WasmValidationException;

/**
 * End-to-end checks of decode, validate and instantiate: a real byte module
 * returns 42 through its export, and each failure stage is distinguished.
 * 해석·검증·인스턴스화의 종단 시험이다: 실제 바이트 모듈이 내보내기로 42를 반환하고
 * 각 실패 단계가 구별되는지 확인한다.
 */
public final class WasmInstantiationTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmInstantiationTest() {
    }

    /**
     * Runs the round-trip and failure-stage checks.
     * 왕복과 실패 단계 검사를 실행한다.
     */
    public static void run() {
        // 정상 왕복: 해석 -> 검증 -> 인스턴스화 -> 내보낸 함수 호출
        Store store = new Store();
        WasmModule decoded = new ModuleReader(WasmSampleModules.CONST42_EXPORT_MODULE).readModule();
        ValidatedModule validated = ModuleValidator.validate(decoded);
        ModuleInstance instance = Instantiation.instantiate(validated, store, new ModuleLinker(), ExecutionLimits.DEFAULT);
        FunctionInstance answer = Instantiation.exportedFunction(instance, "answer");
        WasmValue[] result = new Interpreter(store, ExecutionLimits.DEFAULT).invoke(answer, new WasmValue[0]);
        if (result.length != 1 || result[0].asI32() != 42) {
            throw new AssertionError("Minimal Core round trip");
        }
        // 해석 실패
        expectMalformed(WasmSampleModules.TRUNCATED_HEADER);
        // 검증 실패: () -> () 함수가 i32 를 남긴다.
        byte[] invalid = concat(WasmSampleModules.EMPTY_MODULE,
                new byte[] { 1, 4, 1, 0x60, 0, 0 },
                new byte[] { 3, 2, 1, 0 },
                new byte[] { 10, 6, 1, 4, 0, 0x41, 1, 0x0b });
        expectInvalid(invalid);
        // 연결 실패: m.f 함수 가져오기를 제공하지 않는다.
        byte[] unlinkable = concat(WasmSampleModules.EMPTY_MODULE,
                new byte[] { 1, 4, 1, 0x60, 0, 0 },
                new byte[] { 2, 7, 1, 1, 'm', 1, 'f', 0, 0 });
        expectUnlinkable(unlinkable);
        // 실행 트랩: 내보낸 함수가 unreachable 을 실행한다.
        byte[] trapping = concat(WasmSampleModules.EMPTY_MODULE,
                new byte[] { 1, 4, 1, 0x60, 0, 0 },
                new byte[] { 3, 2, 1, 0 },
                new byte[] { 7, 5, 1, 1, 'g', 0, 0 },
                new byte[] { 10, 5, 1, 3, 0, 0, 0x0b });
        Store trapStore = new Store();
        WasmModule trapModule = new ModuleReader(trapping).readModule();
        ModuleInstance trapInstance = Instantiation.instantiate(ModuleValidator.validate(trapModule),
                trapStore, new ModuleLinker(), ExecutionLimits.DEFAULT);
        try {
            new Interpreter(trapStore, ExecutionLimits.DEFAULT).invoke(
                    Instantiation.exportedFunction(trapInstance, "g"), new WasmValue[0]);
            throw new AssertionError("Trap expected");
        } catch (WasmTrapException expectedTrap) {
            // unreachable 은 실행 트랩이다.
        }
    }

    /** Asserts a decode failure. / 해석 실패를 확인한다. */
    private static void expectMalformed(byte[] bytes) {
        try {
            new ModuleReader(bytes).readModule();
            throw new AssertionError("Malformed module accepted");
        } catch (WasmMalformedException expected) {
            return;
        }
    }

    /** Asserts a validation failure after successful decoding. / 해석 성공 뒤 검증 실패를 확인한다. */
    private static void expectInvalid(byte[] bytes) {
        try {
            ModuleValidator.validate(new ModuleReader(bytes).readModule());
            throw new AssertionError("Invalid module accepted");
        } catch (WasmValidationException expected) {
            return;
        }
    }

    /** Asserts a link failure after successful validation. / 검증 성공 뒤 연결 실패를 확인한다. */
    private static void expectUnlinkable(byte[] bytes) {
        try {
            ValidatedModule validated = ModuleValidator.validate(new ModuleReader(bytes).readModule());
            Instantiation.instantiate(validated, new Store(), new ModuleLinker(), ExecutionLimits.DEFAULT);
            throw new AssertionError("Unlinkable module accepted");
        } catch (WasmInstantiationException expected) {
            return;
        }
    }

    /** Concatenates byte arrays for test inputs. / 시험 입력을 위해 바이트 배열을 이어 붙인다. */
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
