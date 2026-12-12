package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;

/**
 * Reports a PDF failure that can be distinguished from an ordinary transport error.
 * 일반적인 전송 오류와 구분할 수 있는 PDF 처리 실패를 알린다.
 */
public final class PdfException extends IOException {

    /** Serialization identifier. / 직렬화 식별자. */
    private static final long serialVersionUID = 1L;

    /** Classifies failures for callers choosing a recovery action. / 호출자가 복구 방법을 고를 때 사용하는 실패 종류. */
    public enum Kind {
        /** The input is truncated or malformed. / 입력이 잘렸거나 형식이 잘못되었다. */
        INVALID_FORMAT,
        /** The document exceeds a processing limit. / 문서가 처리 한도를 초과했다. */
        LIMIT_EXCEEDED,
        /** The document requires a feature the reader cannot process. / 문서에 처리할 수 없는 기능이 필요하다. */
        UNSUPPORTED_FEATURE,
        /** A password is missing or could not unlock the document. / 암호가 없거나 입력한 암호로 문서를 열 수 없다. */
        PASSWORD_REQUIRED
    }

    /** Reason the read or render operation stopped. / 읽기 또는 렌더링을 중단한 사유. */
    private final Kind kind;
    /** Whether a damaged index may be scanned for a replacement. / 손상된 인덱스를 대체하기 위한 검색을 할 수 있는지 여부. */
    private final boolean indexRecoveryAllowed;

    /**
     * Creates a failure with a stable category and a diagnostic message.
     * 일정한 실패 종류와 진단 메시지로 예외를 만든다.
     * @param kind category for programmatic handling / 프로그램에서 검사할 실패 종류
     * @param message diagnostic details / 진단 메시지
     */
    PdfException(Kind kind, String message) {
        this(kind, message, kind == Kind.INVALID_FORMAT);
    }

    /** Creates a failure with explicit recovery policy. / 복구 가능 여부를 지정한 오류를 만든다.
     * @param kind failure category / 오류 종류
     * @param message diagnostic details / 진단 메시지
     * @param indexRecoveryAllowed whether the index reader may fall back to scanning / 인덱스 해석기가 파일 검색을 시도할 수 있는지 여부
     */
    PdfException(Kind kind, String message, boolean indexRecoveryAllowed) {
        super(message);
        this.kind = kind;
        this.indexRecoveryAllowed = indexRecoveryAllowed;
    }

    /**
     * Returns the category of this PDF failure.
     * 이 PDF 처리 실패의 종류를 반환한다.
     * @return failure category / 실패 종류
     */
    public Kind getKind() {
        return kind;
    }

    /** Tells whether the file may be scanned after the failure arose in its cross-reference section. / 교차 참조 구역에서 이 오류가 난 경우 파일을 검색해도 되는지 알려 준다.
     * @return true when recovery is allowed / 복구를 시도할 수 있으면 true
     */
    boolean allowsIndexRecovery() {
        return indexRecoveryAllowed;
    }
}
