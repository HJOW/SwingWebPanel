package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.wasm.binary.ModuleReader;
import org.duckdns.hjow.swingwebpanel.wasm.binary.WasmMalformedException;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValidatedModule;
import org.duckdns.hjow.swingwebpanel.wasm.validate.ModuleValidator;
import org.duckdns.hjow.swingwebpanel.wasm.validate.WasmValidationException;

/**
 * Implements {@code WebAssembly.validate(bytes)} (WebAssembly JS Interface §5):
 * copies the BufferSource, decodes and validates it, and returns a Boolean.
 * A malformed or invalid module is false; a non-BufferSource argument is a
 * TypeError. Nothing is instantiated, so a start function never runs.
 * <p>
 * {@code WebAssembly.validate(bytes)}(WebAssembly JS Interface §5)를 구현한다:
 * BufferSource 를 복사해 해석·검증하고 Boolean 을 반환한다. 잘못된 모듈은 false,
 * BufferSource 가 아닌 인수는 TypeError 다. 인스턴스화하지 않으므로 시작 함수가
 * 실행되지 않는다.
 */
public final class WasmValidate {

    /** Prevents construction of the stateless utility. / 상태 없는 유틸리티의 인스턴스 생성을 막는다. */
    private WasmValidate() {
    }

    /**
     * Validates one BufferSource argument.
     * BufferSource 인수 하나를 검증한다.
     *
     * @param realm    realm of the policy / 정책의 realm
     * @param argument bytes to validate / 검증할 바이트
     * @return true when decoding and validation both succeed / 해석과 검증이 모두 성공하면 true
     */
    public static boolean validate(org.duckdns.hjow.swingwebpanel.js.JsRealm realm, JsValue argument) {
        org.duckdns.hjow.swingwebpanel.js.JsRealm.WasmCompilationPolicy policy = realm.getWasmCompilationPolicy();
        if (policy != null && !policy.permitsCompilation()) {
            throw org.duckdns.hjow.swingwebpanel.wasm.js.WasmErrors.compileError(realm,
                    "WebAssembly compilation was blocked by Content Security Policy");
        }
        byte[] bytes = WasmBufferSource.copy(argument);
        try {
            ValidatedModule validated = ModuleValidator.validate(new ModuleReader(bytes).readModule());
            return validated != null;
        } catch (WasmMalformedException malformed) {
            return false;
        } catch (WasmValidationException invalid) {
            return false;
        } catch (JsException failure) {
            throw failure;
        }
    }
}
