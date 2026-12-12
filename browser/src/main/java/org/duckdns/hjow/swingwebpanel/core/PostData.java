package org.duckdns.hjow.swingwebpanel.core;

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
        if (body == null) {
            throw new IllegalArgumentException("body must not be null");
        }
        this.contentType = contentType == null ? "application/x-www-form-urlencoded" : contentType;
        this.body = body.clone();
        this.referrer = referrer;
    }

    /** Copies only the metadata of a submission to keep with the page. / 페이지와 함께 보관할 제출 메타데이터만 복사한다.
     * @param original the outgoing submission / 전송용 제출 데이터 */
    private PostData(PostData original) {
        this.contentType = original.contentType;
        this.body = null;
        this.referrer = original.referrer;
    }

    /** Returns the representation a displayed page may keep. / 표시한 페이지가 보관할 제출 정보를 반환한다.
     * @return submission data without an oversized body / 보관 한도를 적용한 제출 정보 */
    PostData forHistory() {
        return body != null && body.length > MAX_RETAINED_BYTES ? new PostData(this) : this;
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
        return body == null ? null : body.clone();
    }

    /**
     * Tells whether the form can be sent again under the history retention policy.
     * <p>
     * 이력 보관 정책에 따라 폼을 다시 보낼 수 있는지 알려 준다.
     *
     * @return true if the body was kept / 본문을 보관했으면 true
     */
    public boolean isResendable() {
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
