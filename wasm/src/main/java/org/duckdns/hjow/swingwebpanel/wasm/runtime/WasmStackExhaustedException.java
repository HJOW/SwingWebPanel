package org.duckdns.hjow.swingwebpanel.wasm.runtime;

/**
 * Trap raised when the call stack limit is exceeded. JavaScript embedders report it like their own stack overflow.
 * <p>
 * 호출 스택 한도를 넘을 때의 트랩이다. JavaScript 임베더는 자체 스택 넘침과 같이 보고한다.
 */
public final class WasmStackExhaustedException extends WasmTrapException {
    /** Serialization version. / 직렬화 버전. */
    private static final long serialVersionUID = 1L;

    /**
     * Creates the trap.
     * 트랩을 만든다.
     *
     * @param message message / 메시지
     */
    public WasmStackExhaustedException(String message) {
        super(message);
    }
}
