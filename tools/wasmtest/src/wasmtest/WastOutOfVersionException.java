package wasmtest;

/**
 * Marks script content that belongs to a WebAssembly proposal outside the
 * pinned Core 2.0 snapshot, such as tags, GC reference types, module
 * definition/instance forms or tail calls. The runner skips the command and
 * records it separately from a failure.
 * <p>
 * 고정한 Core 2.0 스냅샷 밖의 제안에 속하는 스크립트 내용을 나타낸다. tag, GC 참조
 * 타입, 모듈 definition/instance 형식, 꼬리 호출 등이다. 실행기는 그 명령을 건너뛰고
 * 실패와 따로 기록한다.
 */
public class WastOutOfVersionException extends WastParseException {
    /** Serial version of the exception. / 예외의 직렬화 버전. */
    private static final long serialVersionUID = 1L;

    /**
     * Creates an exception naming the unsupported feature.
     * 지원하지 않는 기능을 적은 예외를 만든다.
     *
     * @param feature proposal feature / 제안 기능
     */
    public WastOutOfVersionException(String feature) {
        super("Out of pinned version: " + feature);
    }
}
