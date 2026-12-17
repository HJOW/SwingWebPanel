package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValidatedModule;

/**
 * JS wrapper of a compiled {@code WebAssembly.Module} (WebAssembly JS Interface
 * §5.1). It keeps an internal copy of the binary and the validated module, so
 * later changes to the source buffer cannot affect it.
 * <p>
 * 컴파일한 {@code WebAssembly.Module} 의 JS 래퍼(WebAssembly JS Interface §5.1)이다.
 * 바이너리의 내부 사본과 검증한 모듈을 보관하므로 원본 버퍼가 나중에 바뀌어도 영향을
 * 받지 않는다.
 */
public final class WasmModuleObject extends JsObject {

    /** Internal copy of the module bytes. / 모듈 바이트의 내부 사본. */
    private final byte[] bytes;

    /** Decoded and validated module. / 해석·검증한 모듈. */
    private final ValidatedModule validated;

    /**
     * Creates a module wrapper.
     * 모듈 래퍼를 만든다.
     *
     * @param prototype prototype from {@code newTarget}
     * @param bytes     internal byte copy / 내부 바이트 사본
     * @param validated validated module / 검증한 모듈
     */
    public WasmModuleObject(JsObject prototype, byte[] bytes, ValidatedModule validated) {
        super(prototype);
        this.bytes = bytes.clone();
        this.validated = validated;
    }

    /**
     * Returns a copy of the stored binary.
     * 보관한 바이너리의 사본을 반환한다.
     *
     * @return module bytes / 모듈 바이트
     */
    public byte[] getBytes() {
        return bytes.clone();
    }

    /**
     * Returns the validated module used to create instances.
     * 인스턴스를 만들 때 쓰는 검증한 모듈을 반환한다.
     *
     * @return validated module / 검증한 모듈
     */
    public ValidatedModule getValidatedModule() {
        return validated;
    }
}
