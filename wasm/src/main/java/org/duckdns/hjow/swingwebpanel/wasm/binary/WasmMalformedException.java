package org.duckdns.hjow.swingwebpanel.wasm.binary;

/**
 * Base exception for a WebAssembly module that could not be decoded.
 * It is thrown only for malformed binary or text input, never for a Java
 * implementation failure.
 * <p>
 * WebAssembly 모듈을 해석할 수 없을 때 던지는 해석 단계 예외의 기본형이다.
 * 바이너리나 텍스트 입력이 잘못된 경우에만 쓰며 Java 구현 실패에는 쓰지 않는다.
 */
public class WasmMalformedException extends RuntimeException {
    /** Serial version of the exception. / 예외의 직렬화 버전. */
    private static final long serialVersionUID = 1L;

    /** Absolute byte offset related to the failure, or -1. / 실패와 관련된 절대 바이트 위치 또는 -1. */
    private final int offset;

    /**
     * Creates an exception with a message and no byte offset.
     * 바이트 위치 없이 메시지만 있는 예외를 만든다.
     *
     * @param message human readable reason / 사람이 읽을 수 있는 이유
     */
    public WasmMalformedException(String message) {
        this(message, -1);
    }

    /**
     * Creates an exception with a message and the absolute byte offset where
     * decoding stopped.
     * 해석이 멈춘 절대 바이트 위치와 메시지로 예외를 만든다.
     *
     * @param message human readable reason / 사람이 읽을 수 있는 이유
     * @param offset absolute byte offset or -1 / 절대 바이트 위치 또는 -1
     */
    public WasmMalformedException(String message, int offset) {
        super(offset >= 0 ? message + " (byte " + offset + ")" : message);
        this.offset = offset;
    }

    /**
     * Returns the absolute byte offset related to the failure.
     * 실패와 관련된 절대 바이트 위치를 반환한다.
     *
     * @return offset or -1 when unknown / 모를 때는 -1
     */
    public int getOffset() {
        return offset;
    }
}
