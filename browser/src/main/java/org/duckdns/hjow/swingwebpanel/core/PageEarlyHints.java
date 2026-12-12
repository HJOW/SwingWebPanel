package org.duckdns.hjow.swingwebpanel.core;

import java.io.IOException;
import java.io.OutputStream;
import java.util.List;
import java.util.concurrent.Executor;
import org.duckdns.hjow.swingwebpanel.net.CancelToken;
import org.duckdns.hjow.swingwebpanel.net.ContentSecurityPolicy;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.CookieStore;
import org.duckdns.hjow.swingwebpanel.net.CrossOriginPolicy;
import org.duckdns.hjow.swingwebpanel.net.FailureKind;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.ResourceFetcher;
import org.duckdns.hjow.swingwebpanel.net.ResourceResponse;
import org.duckdns.hjow.swingwebpanel.net.ResponseHandler;

/** Stages the first 103 response in each same-origin portion of a navigation until a document can use it.
 * 탐색에서 같은 오리진이 이어지는 구간의 첫 103 응답을 문서가 쓸 수 있을 때까지 준비한다. */
final class PageEarlyHints implements CancelToken.Hook {
    /** Navigation whose cancellation owns the staged network work. / 준비 중인 네트워크 작업의 취소를 소유한 탐색. */
    private final NavigationRequest navigation;
    /** Component transfers and cache. / 컴포넌트의 전송과 캐시. */
    private final ResourceFetcher fetcher;
    /** Component cookies. / 컴포넌트 쿠키. */
    private final CookieStore cookies;
    /** Executor shared with ordinary subresources. / 일반 하위 리소스와 공유하는 실행기. */
    private final Executor workers;
    /** First 103 head of this origin, guarded by this object. / 이 오리진의 첫 103 머리이며 이 객체로 보호한다. */
    private ResourceResponse first;
    /** Started preload work still owned by the navigation, guarded by this object. / 아직 탐색이 소유한 선행 작업이며 이 객체로 보호한다. */
    private PageLinkPreloads staged;

    /** Links staged requests to the navigation before the first response is read.
     * 첫 응답을 읽기 전에 준비 요청을 탐색에 연결한다.
     * @param navigation owner navigation / 소유 탐색
     * @param fetcher component fetcher / 컴포넌트 가져오기 객체
     * @param cookies cookie jar / 쿠키 저장소
     * @param workers subresource executor / 하위 리소스 실행기 */
    PageEarlyHints(NavigationRequest navigation, ResourceFetcher fetcher, CookieStore cookies, Executor workers) {
        this.navigation = navigation;
        this.fetcher = fetcher;
        this.cookies = cookies;
        this.workers = workers;
        navigation.getCancelToken().addHook(this);
    }

    /** Adds informational observation to the navigation's final response handling.
     * 탐색의 최종 응답 처리에 정보 응답 관찰을 더한다.
     * @param finalHandler original download and body handler / 원래의 다운로드와 본문 처리기
     * @return combined observer / 합친 관찰자 */
    ResponseHandler.EarlyHintsObserver observe(final ResponseHandler finalHandler) {
        return new ResponseHandler.EarlyHintsObserver() {
            /** Starts eligible preloads from the first 103. / 첫 103에서 적용 가능한 선행 요청을 시작한다.
             * @param head received head / 받은 머리 */
            public void onEarlyHints(ResourceResponse head) {
                start(head);
            }

            /** Retires hints on a change of origin. / 오리진이 바뀌면 힌트를 폐기한다. */
            public void onEarlyHintsOriginChanged() {
                onCancel();
            }

            /** Delegates final body handling. / 최종 본문 처리를 전달한다.
             * @param head final response / 최종 응답
             * @return body sink or null / 본문 목적지 또는 null
             * @throws IOException if the handler cancels reading / 처리기가 읽기를 중단하면 */
            public OutputStream onResponse(ResourceResponse head) throws IOException {
                return finalHandler.onResponse(head);
            }
        };
    }

    /** Starts the first eligible hint set using the interim response address as the base.
     * 정보 응답 주소를 기준으로 첫 힌트 집합에서 적용 가능한 요청을 시작한다.
     * @param head interim response / 정보 응답 */
    private synchronized void start(ResourceResponse head) {
        if (first != null || navigation.getCancelToken().isCancelled()) {
            return;
        }
        first = head;
        FrameContext frame = navigation.getFrame();
        // 다운로드와 불투명 오리진 프레임은 정보 응답을 건너뛰고 최종 응답만 사용한다.
        if (navigation.isDownload() || frame != null && !frame.flags().allowsSameOrigin()) {
            return;
        }
        String source = head.getFinalUrl();
        if (frame != null && !navigation.permitsHostEmbedding(source, Origin.of(source))) {
            return;
        }
        List<HttpLinkPreload> hints = HttpLinkPreload.parse(head.getHeaders("Link"), source);
        if (!hints.isEmpty()) {
            PageRequestContext context = new PageRequestContext(navigation, CrossOriginPolicy.from(head));
            PageResources resources = new PageResources(fetcher, cookies, source, context, workers, null);
            staged = new PageLinkPreloads(null, null, resources, null);
            ContentSecurityPolicy csp = ContentSecurityPolicy.parse(head.getHeaders("Content-Security-Policy"), source);
            staged.earlyHeaders(hints, source, ContentSecurityPolicy.withHostPolicy(
                    csp, navigation.getHostContentSecurityPolicy(), source, Origin.of(source)));
        }
    }

    /** Keeps staged work only when the final response may consume it with the same policy.
     * 최종 응답이 같은 정책으로 소비할 수 있는 준비 작업만 유지한다.
     * @param response completed navigation response / 완료한 탐색 응답 */
    synchronized void finish(ResourceResponse response) {
        // 다른 삽입 정책에서는 이미 시작한 응답의 자격 증명 결정을 이월하지 않는다. CSP는 실제 소비 요청에서 다시 검사한다.
        if (staged != null && (response.getFailureKind() != FailureKind.NONE
                || !Origin.of(first.getFinalUrl()).isSameOrigin(Origin.of(response.getFinalUrl()))
                || CrossOriginPolicy.from(first).getEmbedder() != CrossOriginPolicy.from(response).getEmbedder())) {
            onCancel();
        }
    }

    /** Hands the staged state to the document once. / 준비 상태를 문서에 한 번 인계한다.
     * @param originUrl the committed document's origin address / 확정 문서의 오리진 주소
     * @return the staged hints or null / 준비한 힌트 또는 null */
    synchronized PageLinkPreloads take(String originUrl) {
        if (staged == null || navigation.getCancelToken().isCancelled() || !Origin.of(first.getFinalUrl()).isSameOrigin(Origin.of(originUrl))) {
            return null;
        }
        PageLinkPreloads hints = staged;
        staged = null;
        first = null;
        return hints;
    }

    /** Cancels requests that have not reached a document. / 문서에 전달하지 않은 요청을 취소한다. */
    public synchronized void onCancel() {
        if (staged != null) {
            staged.discard();
            staged = null;
        }
        first = null;
    }

    /** Releases the navigation hook and any work that was not handed over.
     * 탐색 훅과 문서에 인계하지 않은 작업을 해제한다. */
    void close() {
        navigation.getCancelToken().removeHook(this);
        onCancel();
    }
}
