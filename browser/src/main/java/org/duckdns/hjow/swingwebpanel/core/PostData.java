package org.duckdns.hjow.swingwebpanel.core;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.dom.html.FormSubmission;
import org.duckdns.hjow.swingwebpanel.net.RequestBody;

/**
 * Form submission data for an outgoing POST or an already loaded page. The outgoing request carries the entire body.
 * The page's history copy drops bodies larger than {@link #MAX_RETAINED_BYTES}. Instances are immutable.
 * <p>
 * 전송할 POST 또는 응답을 받은 페이지의 폼 제출 정보. 전송하는 요청에는 본문 전체를 담는다.
 * 페이지 이력의 복사본에는 {@link #MAX_RETAINED_BYTES}보다 큰 본문을 저장하지 않는다. 인스턴스는 불변이다.
 */
public final class PostData {

    /**
     * The largest body that is kept for sending the form again: 4 MiB. A bigger body (for example an upload of a large file) is dropped
     * once it was sent, so that a history of many submissions does not hold large uploads in memory.
     * <p>
     * 폼을 다시 보내려고 보관하는 가장 큰 본문: 4 MiB. 더 큰 본문(예: 큰 파일 업로드)은 한 번 보낸 뒤 버리므로, 제출이 많은 이력이 큰 업로드를 메모리에
     * 붙잡지 않는다.
     */
    public static final int MAX_RETAINED_BYTES = 4 * 1024 * 1024;

    /**
     * The media type of the body, for example <code>application/x-www-form-urlencoded</code> or <code>multipart/form-data; boundary=...</code>.
     * <p>
     * 본문의 미디어 타입. 예: <code>application/x-www-form-urlencoded</code>, <code>multipart/form-data; boundary=...</code>.
     */
    private final String contentType;

    /**
     * The body, or null if it was too large to keep.
     * <p>
     * 본문. 보관하기에 너무 컸으면 null.
     */
    private final byte[] body;

    /** Repeatable source for an outgoing multipart request, or null. / 전송할 multipart 요청을 반복해 쓸 수 있는 원본 또는 null. */
    private final RequestBody streamingBody;

    /**
     * The address of the page that contained the form (sent as the referrer), or null.
     * <p>
     * 폼이 있던 페이지의 주소(참조 주소로 보낸다). 없으면 null.
     */
    private final String referrer;

    /**
     * Creates the data of an outgoing submission, including its complete body.
     * <p>
     * 본문 전체를 포함하는 전송용 제출 데이터를 만든다.
     *
     * @param contentType the media type of the body / 본문의 미디어 타입
     * @param body        the body, not null / 본문(null 불가)
     * @param referrer    the address of the page with the form, or null / 폼이 있던 페이지의 주소. 없으면 null
     * @throws IllegalArgumentException if the body is null / 본문이 null 이면
     */
    public PostData(String contentType, byte[] body, String referrer) {
        this(contentType, copyBody(body), null, referrer);
    }

    /** Creates a submission from already owned bytes or a streaming source. / 이미 소유한 바이트나 스트리밍 원본으로 제출 데이터를 만든다.
     * @param contentType MIME type / MIME 타입
     * @param body owned bytes or null / 소유한 바이트 또는 null
     * @param streamingBody repeatable body source or null / 반복 가능한 본문 원본 또는 null
     * @param referrer source page URL / 폼이 있던 페이지 주소 */
    private PostData(String contentType, byte[] body, RequestBody streamingBody, String referrer) {
        this.contentType = contentType == null ? "application/x-www-form-urlencoded" : contentType;
        this.body = body;
        this.streamingBody = streamingBody;
        this.referrer = referrer;
    }

    /** Copies a constructor caller's request bytes. / 생성자 호출자의 요청 바이트를 복사한다.
     * @param body bytes supplied by the caller / 호출자가 전달한 바이트
     * @return a private copy / 비공개 복사본 */
    private static byte[] copyBody(byte[] body) {
        if (body == null) {
            throw new IllegalArgumentException("body must not be null");
        }
        return body.clone();
    }

    /** Captures the form body for the first request without materializing a multipart upload. / multipart 업로드를 배열로 만들지 않고 첫 요청의 본문을 확보한다.
     * @param submission the form submission / 폼 제출 정보
     * @param referrer source page URL / 폼이 있던 페이지 주소
     * @return outgoing submission data / 전송할 제출 정보 */
    static PostData outgoing(FormSubmission submission, String referrer) {
        RequestBody stream = submission.getStreamingBody();
        if (stream != null) {
            return new PostData(submission.getContentType(), null, stream, referrer);
        }
        byte[] bytes = submission.getBody();
        return new PostData(submission.getContentType(), bytes == null ? new byte[0] : bytes, null, referrer);
    }

    /** Returns the representation a displayed page may keep. / 표시한 페이지가 보관할 제출 정보를 반환한다.
     * @return submission data without an oversized body / 보관 한도를 적용한 제출 정보 */
    PostData forHistory() {
        if (streamingBody == null && (body == null || isResendable())) {
            return this;
        }
        byte[] retained = null;
        // 스트리밍 원본은 이력에 남기지 않으며 작은 본문만 배열로 복사한다.
        if (isResendable()) {
            try {
                retained = streamingBody.toByteArray();
            } catch (IOException e) {
                // 이미 받은 응답은 보존하고 재전송만 사용할 수 없게 한다.
                return new PostData(contentType, null, null, referrer);
            }
        }
        return new PostData(contentType, retained, null, referrer);
    }

    /**
     * Returns the media type of the body.
     * <p>
     * 본문의 미디어 타입을 반환한다.
     *
     * @return the media type / 미디어 타입
     */
    public String getContentType() {
        return contentType;
    }

    /**
     * Returns a copy of the body.
     * <p>
     * 본문의 복사본을 반환한다.
     *
     * @return the body, or null if it was too large to keep / 본문. 보관하기에 너무 컸으면 null
     */
    public byte[] getBody() {
        if (streamingBody != null) {
            try {
                return streamingBody.toByteArray();
            } catch (IOException e) {
                throw new IllegalStateException("Could not read the form body", e);
            }
        }
        return body == null ? null : body.clone();
    }

    /** Returns the body source while building the outgoing request. / 전송 요청을 구성할 때 본문 원본을 반환한다.
     * @return streaming body or null / 스트리밍 본문 또는 null */
    RequestBody getStreamingBody() {
        return streamingBody;
    }

    /**
     * Tells whether the form can be sent again under the history retention policy.
     * <p>
     * 이력 보관 정책에 따라 폼을 다시 보낼 수 있는지 알려 준다.
     *
     * @return true if the body was kept / 본문을 보관했으면 true
     */
    public boolean isResendable() {
        if (streamingBody != null) {
            return streamingBody.getLength() <= MAX_RETAINED_BYTES;
        }
        return body != null && body.length <= MAX_RETAINED_BYTES;
    }

    /**
     * Returns the address of the page that contained the form.
     * <p>
     * 폼이 있던 페이지의 주소를 반환한다.
     *
     * @return the address, or null / 주소. 없으면 null
     */
    public String getReferrer() {
        return referrer;
    }
}
