package org.duckdns.hjow.swingwebpanel.core;

import java.io.IOException;
import java.io.OutputStream;

/**
 * Thrown by a {@link PageLoader} when the response of a main document navigation must be downloaded as a file instead of being shown
 * (API contract section 7): the server marked it as an attachment, or its type is not a displayable document. The page, the URL, the
 * history and the progress of the component stay unchanged. The session passes the exception to its {@link DownloadHandler}.
 * <p>
 * 주 문서 이동의 응답을 보여 주는 대신 파일로 내려받아야 할 때 {@link PageLoader} 가 던진다(API 계약 7절): 서버가 첨부 파일로 표시했거나
 * 표시할 수 있는 문서 형식이 아닌 경우이다. 컴포넌트의 페이지, URL, 이력, 진행률은 바뀌지 않는다. 세션은 이 예외를 {@link DownloadHandler} 에 넘긴다.
 */
public final class DownloadRequiredException extends Exception {

    /**
     * Serialization version id.
     * <p>
     * 직렬화 버전 식별자.
     */
    private static final long serialVersionUID = 1L;

    /**
     * Why the response is downloaded.
     * <p>
     * 응답을 내려받는 이유.
     */
    public enum Reason {
        /**
         * The response has a Content-Disposition of type attachment.
         * <p>
         * 응답의 Content-Disposition 이 attachment 이다.
         */
        ATTACHMENT,
        /**
         * The MIME type cannot be shown as a document.
         * <p>
         * MIME 타입을 문서로 보여 줄 수 없다.
         */
        NOT_DISPLAYABLE,
        /**
         * The link that led to the response has the <code>download</code> attribute (same origin).
         * <p>
         * 응답으로 이끈 링크에 <code>download</code> 속성이 있다(같은 오리진).
         */
        LINK_DOWNLOAD,
        /** The user chose to save a displayed media document. / 사용자가 표시된 미디어 문서의 저장을 선택했다. */
        MEDIA_DOWNLOAD
    }

    /**
     * Address the user asked for.
     * <p>
     * 사용자가 요청한 주소.
     */
    private final String url;

    /**
     * Final address after redirects.
     * <p>
     * 리디렉션 이후 최종 주소.
     */
    private final String finalUrl;

    /**
     * MIME type of the response, lower case, possibly empty.
     * <p>
     * 응답의 소문자 MIME 타입. 비어 있을 수 있다.
     */
    private final String mimeType;

    /**
     * Raw value of the Content-Disposition header, or null.
     * <p>
     * Content-Disposition 헤더의 원래 값. 없으면 null.
     */
    private final String contentDisposition;

    /**
     * Declared size in bytes, or -1 if unknown.
     * <p>
     * 선언된 크기(바이트). 모르면 -1.
     */
    private final long length;

    /**
     * Why the response is downloaded.
     * <p>
     * 응답을 내려받는 이유.
     */
    private final Reason reason;

    /** Optional original response retained until the download worker takes it. / 다운로드 작업자가 인수할 때까지 보관하는 선택적 원 응답. */
    private transient Original original;

    /** A pinned original response that can be saved without fetching it again. / 다시 가져오지 않고 저장할 수 있는 확보한 원 응답. */
    public interface Original {
        /** Writes the original bytes to the download sink. / 원본 바이트를 다운로드 출력에 쓴다.
         * @param output destination stream / 대상 스트림
         * @throws IOException on read, write or cancellation failure / 읽기·쓰기 실패 또는 취소 시 */
        void writeTo(OutputStream output) throws IOException;

        /** Releases this download's hold on the original. / 이 다운로드가 보관한 원본을 놓는다. */
        void close();
    }

    /**
     * Creates the exception.
     * <p>
     * 예외를 만든다.
     *
     * @param url                requested address / 요청한 주소
     * @param finalUrl           final address / 최종 주소
     * @param mimeType           MIME type / MIME 타입
     * @param contentDisposition Content-Disposition value or null / Content-Disposition 값 또는 null
     * @param length             declared size or -1 / 선언된 크기 또는 -1
     * @param reason             reason for the download / 내려받는 이유
     */
    public DownloadRequiredException(String url, String finalUrl, String mimeType, String contentDisposition, long length, Reason reason) {
        super("download required: " + finalUrl + " (" + reason + ")");
        this.url = url;
        this.finalUrl = finalUrl;
        this.mimeType = mimeType;
        this.contentDisposition = contentDisposition;
        this.length = length;
        this.reason = reason;
    }

    /** Sets the response retained by an explicit save command. / 명시 저장 명령에서 보관한 응답을 설정한다.
     * @param response owned original / 소유한 원본 */
    synchronized void useOriginal(Original response) {
        original = response;
    }

    /** Transfers the original response to the download worker exactly once. / 원 응답을 다운로드 작업자에게 한 번 인계한다.
     * @return owned original or null / 소유한 원본 또는 null */
    public synchronized Original takeOriginal() {
        Original response = original;
        original = null;
        return response;
    }

    /**
     * Returns the requested address.
     * <p>
     * 요청한 주소를 반환한다.
     *
     * @return address / 주소
     */
    public String getUrl() {
        return url;
    }

    /**
     * Returns the final address.
     * <p>
     * 최종 주소를 반환한다.
     *
     * @return address / 주소
     */
    public String getFinalUrl() {
        return finalUrl;
    }

    /**
     * Returns the MIME type.
     * <p>
     * MIME 타입을 반환한다.
     *
     * @return MIME type / MIME 타입
     */
    public String getMimeType() {
        return mimeType;
    }

    /**
     * Returns the raw Content-Disposition header value, or null.
     * <p>
     * Content-Disposition 헤더의 원래 값을 반환한다. 없으면 null.
     *
     * @return header value or null / 헤더 값 또는 null
     */
    public String getContentDisposition() {
        return contentDisposition;
    }

    /**
     * Returns the declared size in bytes, or -1.
     * <p>
     * 선언된 크기(바이트)를 반환한다. 모르면 -1.
     *
     * @return size or -1 / 크기 또는 -1
     */
    public long getLength() {
        return length;
    }

    /**
     * Returns why the response is downloaded.
     * <p>
     * 응답을 내려받는 이유를 반환한다.
     *
     * @return reason / 이유
     */
    public Reason getReason() {
        return reason;
    }
}
