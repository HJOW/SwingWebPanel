package org.duckdns.hjow.swingwebpanel.js;

/**
 * Raised when a {@link CloneableHostObject} cannot be restored in the target
 * realm, for example because it belongs to another agent cluster or because
 * the value is being cloned for storage. The structured clone machinery turns
 * it into a DataCloneError.
 * <p>
 * {@link CloneableHostObject} 를 대상 realm 에서 복원할 수 없을 때 던진다(예: 다른
 * 에이전트 클러스터에 속함, 저장소용 복제). 구조적 복제기는 이를 DataCloneError 로
 * 바꾼다.
 */
public class HostCloneException extends RuntimeException {
    /** Serial version of the exception. / 예외의 직렬화 버전. */
    private static final long serialVersionUID = 1L;

    /**
     * Creates an exception with a reason.
     * 이유와 함께 예외를 만든다.
     *
     * @param message reason / 이유
     */
    public HostCloneException(String message) {
        super(message);
    }
}
