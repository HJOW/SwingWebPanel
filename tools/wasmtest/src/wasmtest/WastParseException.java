package wasmtest;

/**
 * A failure while reading or running a .wast script, with the source position
 * when it is known.
 * .wast 스크립트를 읽거나 실행하다 실패한 것을 나타내며, 알 수 있으면 원본 위치를
 * 함께 담는다.
 */
public class WastParseException extends RuntimeException {
    /** Serial version of the exception. / 예외의 직렬화 버전. */
    private static final long serialVersionUID = 1L;

    /**
     * Creates an exception with a message.
     * 메시지로 예외를 만든다.
     *
     * @param message reason / 이유
     */
    public WastParseException(String message) {
        super(message);
    }

    /**
     * Creates an exception at a source line and column.
     * 원본 줄·열 위치로 예외를 만든다.
     *
     * @param message reason / 이유
     * @param line one-based line / 1부터의 줄
     * @param column one-based column / 1부터의 열
     */
    public WastParseException(String message, int line, int column) {
        super(message + " (" + line + ":" + column + ")");
    }
}
