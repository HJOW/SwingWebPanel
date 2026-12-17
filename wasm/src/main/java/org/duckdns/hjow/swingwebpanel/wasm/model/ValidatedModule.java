package org.duckdns.hjow.swingwebpanel.wasm.model;

import org.duckdns.hjow.swingwebpanel.wasm.validate.ValidationContext;

/**
 * A module that has passed validation, together with the index spaces checked
 * for it. Instantiation only accepts this type, so unvalidated bytes cannot
 * reach the runtime.
 * <p>
 * 검증을 통과한 모듈과 그 모듈에 대해 확인한 인덱스 공간을 묶은 것이다.
 * 인스턴스화는 이 타입만 받으므로 검증하지 않은 바이트가 실행 단계에 도달할 수 없다.
 */
public final class ValidatedModule {
    /** Validated module. / 검증한 모듈. */
    private final WasmModule module;

    /** Checked index spaces. / 확인한 인덱스 공간. */
    private final ValidationContext context;

    /**
     * Creates a validated module.
     * 검증한 모듈을 만든다.
     *
     * @param module validated module / 검증한 모듈
     * @param context checked index spaces / 확인한 인덱스 공간
     */
    public ValidatedModule(WasmModule module, ValidationContext context) {
        this.module = module;
        this.context = context;
    }

    /**
     * Returns the validated module.
     * 검증한 모듈을 반환한다.
     *
     * @return module / 모듈
     */
    public WasmModule getModule() {
        return module;
    }

    /**
     * Returns the checked index spaces.
     * 확인한 인덱스 공간을 반환한다.
     *
     * @return validation context / 검증 문맥
     */
    public ValidationContext getContext() {
        return context;
    }
}
