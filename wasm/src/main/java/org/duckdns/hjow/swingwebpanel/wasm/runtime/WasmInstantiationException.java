package org.duckdns.hjow.swingwebpanel.wasm.runtime;

/**
 * Raised when a validated module cannot be instantiated: a missing or
 * mismatched import, or an invalid constant expression during allocation
 * (Core §4.5.2–3). Traps that happen while applying segments or running the
 * start function use {@link WasmTrapException}.
 * <p>
 * 검증한 모듈을 인스턴스화할 수 없을 때 던진다: 빠졌거나 맞지 않는 가져오기,
 * 할당 중의 잘못된 상수 식(Core §4.5.2–3)이다. 세그먼트 적용이나 시작 함수 실행
 * 중의 트랩은 {@link WasmTrapException} 을 쓴다.
 */
public class WasmInstantiationException extends RuntimeException {
    /** Serial version of the exception. / 예외의 직렬화 버전. */
    private static final long serialVersionUID = 1L;

    /**
     * Creates an exception with a reason.
     * 이유와 함께 예외를 만든다.
     *
     * @param message human readable reason / 사람이 읽을 수 있는 이유
     */
    public WasmInstantiationException(String message) {
        super(message);
    }
}
