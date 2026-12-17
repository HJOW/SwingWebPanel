package org.duckdns.hjow.swingwebpanel.wasm.validate;

/**
 * Raised when a decoded WebAssembly module breaks a validation rule
 * (Core §3). It is separate from {@code WasmMalformedException}, which is for
 * undecodable bytes.
 * <p>
 * 해석한 WebAssembly 모듈이 검증 규칙(Core §3)을 어길 때 던진다.
 * 해석할 수 없는 바이트에 쓰는 {@code WasmMalformedException} 과 구분한다.
 */
public class WasmValidationException extends RuntimeException {
    /** Serial version of the exception. / 예외의 직렬화 버전. */
    private static final long serialVersionUID = 1L;

    /**
     * Creates an exception with a reason.
     * 이유와 함께 예외를 만든다.
     *
     * @param message human readable reason / 사람이 읽을 수 있는 이유
     */
    public WasmValidationException(String message) {
        super(message);
    }
}
