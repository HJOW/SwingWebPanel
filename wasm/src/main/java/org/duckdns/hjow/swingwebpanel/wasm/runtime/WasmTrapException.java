package org.duckdns.hjow.swingwebpanel.wasm.runtime;

/**
 * A WebAssembly runtime trap (Core §4.2.6): an unreachable instruction, an
 * out-of-bounds access, an indirect call failure, an integer division by zero
 * or a stack exhaustion. It unwinds the whole call stack of the invocation.
 * <p>
 * WebAssembly 실행 트랩(Core §4.2.6)이다. 도달 불가 명령, 범위 밖 접근, 간접 호출
 * 실패, 0으로 나누기, 스택 고갈을 나타낸다. 호출 한 번의 모든 호출 스택을 되감는다.
 */
public class WasmTrapException extends RuntimeException {
    /** Serial version of the exception. / 예외의 직렬화 버전. */
    private static final long serialVersionUID = 1L;

    /**
     * Creates a trap with a reason.
     * 이유와 함께 트랩을 만든다.
     *
     * @param message human readable reason / 사람이 읽을 수 있는 이유
     */
    public WasmTrapException(String message) {
        super(message);
    }
}
