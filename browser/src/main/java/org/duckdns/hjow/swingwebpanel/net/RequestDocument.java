package org.duckdns.hjow.swingwebpanel.net;

/** Identifies the document and browsing context associated with a resource request. / 리소스 요청에 대응하는 문서와 브라우징 문맥을 식별한다. */
public final class RequestDocument {
    /** Top-level navigation number within its browser. / 브라우저 안에서의 최상위 탐색 번호. */
    public final int navigation;
    /** Frame number scoped to the top-level navigation, or zero for the main document. / 최상위 탐색 아래 프레임 번호. 최상위 문서이면 0. */
    public final int frame;
    /** Document navigation within this frame, or zero at top level. / 프레임 내부 문서 탐색 번호. 최상위 문서이면 0. */
    public final int frameNavigation;
    /** Document URL as known when this request was formed. / 이 요청을 구성할 때의 문서 URL. */
    public final String url;

    /** Preserves identifiers without retaining a page or browser instance. / 페이지나 브라우저 객체를 보관하지 않고 식별자를 보존한다.
     * @param navigation top-level navigation number / 최상위 탐색 번호
     * @param frame frame number or zero / 프레임 번호 또는 0
     * @param frameNavigation document navigation number within the frame / 프레임 안의 문서 탐색 번호
     * @param url known document URL / 확인한 문서 URL */
    public RequestDocument(int navigation, int frame, int frameNavigation, String url) {
        this.navigation = navigation;
        this.frame = frame;
        this.frameNavigation = frameNavigation;
        this.url = url;
    }
}
