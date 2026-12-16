package org.duckdns.hjow.swingwebpanel.core;

import java.util.List;
import java.io.IOException;
import java.io.OutputStream;
import org.duckdns.hjow.swingwebpanel.content.ContentClassifier;
import org.duckdns.hjow.swingwebpanel.content.ContentDecision;
import org.duckdns.hjow.swingwebpanel.content.ContentKind;
import org.duckdns.hjow.swingwebpanel.content.ContentType;
import org.duckdns.hjow.swingwebpanel.content.PdfProvider;
import org.duckdns.hjow.swingwebpanel.content.error.ErrorPage;
import org.duckdns.hjow.swingwebpanel.content.error.ErrorPageBuilder;
import org.duckdns.hjow.swingwebpanel.content.error.ErrorKind;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameUrls;
import org.duckdns.hjow.swingwebpanel.content.xhtml.XmlDecoder;
import org.duckdns.hjow.swingwebpanel.content.xhtml.XmlText;
import org.duckdns.hjow.swingwebpanel.html.DecodedText;
import org.duckdns.hjow.swingwebpanel.html.EncodingSniffer;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.AudioDecoders;
import org.duckdns.hjow.swingwebpanel.media.audio.OptionalAudioUnavailableException;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaSpool;
import org.duckdns.hjow.swingwebpanel.media.streaming.AdaptiveFormat;
import org.duckdns.hjow.swingwebpanel.media.streaming.AdaptiveStream;
import org.duckdns.hjow.swingwebpanel.media.audio.PcmSource;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoProvider;
import org.duckdns.hjow.swingwebpanel.net.CookieStore;
import org.duckdns.hjow.swingwebpanel.net.ContentSecurityPolicy;
import org.duckdns.hjow.swingwebpanel.net.CrossOriginPolicy;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.FailureKind;
import org.duckdns.hjow.swingwebpanel.net.FrameEmbeddingPolicy;
import org.duckdns.hjow.swingwebpanel.net.HttpCache;
import org.duckdns.hjow.swingwebpanel.net.MimeTypes;
import org.duckdns.hjow.swingwebpanel.net.ProgressListener;
import org.duckdns.hjow.swingwebpanel.net.RequestPurpose;
import org.duckdns.hjow.swingwebpanel.net.ResourceFetcher;
import org.duckdns.hjow.swingwebpanel.net.ResourceRequest;
import org.duckdns.hjow.swingwebpanel.net.ResourceResponse;
import org.duckdns.hjow.swingwebpanel.net.ResponseHandler;
import org.duckdns.hjow.swingwebpanel.net.SchemePolicy;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/**
 * The page loader of the component: it connects the navigation machinery to the network layer. Addresses of the kinds http, https, ftp and
 * classpath are fetched with the component's user agent, extra headers and cookies through a {@link ResourceFetcher}; the result becomes
 * a {@link PageSnapshot} that keeps the received source text unchanged. Failures become error pages (server errors keep the server's
 * own body), responses that must be saved as files are reported with {@link DownloadRequiredException}, and images, audio and video
 * addresses are wrapped into a tiny generated document (as desktop browsers do). <code>about:blank</code>, <code>about:text</code> and
 * addresses with forbidden schemes are answered by the {@link DefaultPageLoader} without any connection.
 * <p>
 * 컴포넌트의 페이지 로더: 이동 장치를 네트워크 계층에 연결한다. http, https, ftp, classpath 주소는 컴포넌트의 User-Agent, 추가 헤더,
 * 쿠키로 {@link ResourceFetcher} 를 통해 가져오며, 결과는 수신 원문을 그대로 보관하는 {@link PageSnapshot} 이 된다. 실패는 오류 페이지가 되고
 * (서버 오류는 서버 자신의 본문을 유지), 파일로 저장해야 하는 응답은 {@link DownloadRequiredException} 으로 알리며, 이미지/오디오/비디오 주소는
 * (데스크톱 브라우저처럼) 작은 생성 문서로 감싼다. <code>about:blank</code>, <code>about:text</code>, 금지된 스킴의 주소는 연결 없이
 * {@link DefaultPageLoader} 가 처리한다.
 */
public final class NetworkPageLoader implements PageLoader, CacheOwner {

    /**
     * Share of the progress bar used for receiving the document body; the rest is reserved for parsing and sub-resources.
     * <p>
     * 문서 본문 수신에 쓰는 진행 막대의 비율. 나머지는 파싱과 하위 리소스를 위해 남겨 둔다.
     */
    private static final int BODY_PROGRESS_SHARE = 50;

    /**
     * Number of leading body bytes that the content decision looks at (enough to see an XHTML root element behind a long DOCTYPE).
     * <p>
     * 콘텐츠 판정이 보는 본문 앞부분의 바이트 수(긴 DOCTYPE 뒤의 XHTML 루트 요소를 볼 수 있는 크기).
     */
    private static final int HEAD_LENGTH = 4096;
    /** Encoded source budget for a PDF response. / PDF 응답의 인코딩 원본 한도. */
    private static final long PDF_LIMIT = 1024L * 1024 * 1024;

    /** Audio validation uses the playback size limit. / 오디오 판정에 재생 크기 한도를 적용한다. */
    private static final DecodeLimits AUDIO_LIMITS = new DecodeLimits(DecodeLimits.DEFAULT_MAX_PIXELS, MediaSpool.MAX_BYTES,
            DecodeLimits.DEFAULT_MAX_FRAMES, DecodeLimits.DEFAULT_MAX_TOTAL_PIXELS);

    /**
     * Fetcher for all schemes.
     * <p>
     * 모든 스킴을 가져오는 가져오기 객체.
     */
    private final ResourceFetcher fetcher;

    /**
     * Cookie store of the component.
     * <p>
     * 컴포넌트의 쿠키 저장소.
     */
    private final CookieStore cookies;

    /**
     * Loader for the addresses that need no network.
     * <p>
     * 네트워크가 필요 없는 주소를 처리하는 로더.
     */
    private final DefaultPageLoader local = new DefaultPageLoader();

    /**
     * Creates the loader.
     * <p>
     * 로더를 만든다.
     *
     * @param fetcher fetcher with the component's SSL hook, not null / 컴포넌트의 SSL 훅이 연결된 가져오기 객체(null 불가)
     * @param cookies cookie store of the component, not null / 컴포넌트의 쿠키 저장소(null 불가)
     */
    public NetworkPageLoader(ResourceFetcher fetcher, CookieStore cookies) {
        if (fetcher == null || cookies == null) {
            throw new IllegalArgumentException("fetcher and cookies must not be null");
        }
        this.fetcher = fetcher;
        this.cookies = cookies;
    }

    /**
     * Removes everything from the HTTP cache of the component (used by clean and dispose).
     * <p>
     * 컴포넌트의 HTTP 캐시를 모두 비운다(clean 과 dispose 가 쓴다).
     */
    public void clearCache() {
        HttpCache c = fetcher.getCache();
        if (c != null) {
            c.clear();
        }
    }

    /**
     * Chooses the cache mode of a navigation: a forced refresh bypasses the cache (P01-09), a move in the history prefers the stored copy
     * (P19-01), everything else follows the HTTP caching rules.
     * <p>
     * 이동의 캐시 모드를 정한다. 강제 새로고침은 캐시를 우회하고(P01-09), 이력 이동은 저장본을 우선하며(P19-01), 나머지는 HTTP 캐시 규칙을 따른다.
     *
     * @param request the navigation / 이동 요청
     * @return the cache mode / 캐시 모드
     */
    static ResourceRequest.CacheMode cacheModeFor(NavigationRequest request) {
        if (request.isForce()) {
            return ResourceRequest.CacheMode.FORCE_RELOAD;
        }
        if (request.getType() == NavigationType.HISTORY) {
            return ResourceRequest.CacheMode.PREFER_CACHE;
        }
        return ResourceRequest.CacheMode.DEFAULT;
    }

    /**
     * Loads a page.
     * <p>
     * 페이지를 읽는다.
     *
     * @param request what to load / 읽을 대상
     * @return the confirmed page / 확정된 페이지
     * @throws DownloadRequiredException if the response must be downloaded / 응답을 내려받아야 할 때
     * @throws Exception                 on cancellation / 취소되었을 때
     */
    public PageSnapshot load(final NavigationRequest request) throws Exception {
        return load(request, null, null, null);
    }

    /** Loads a navigation with optional observation of 103 response headers.
     * 선택적인 103 응답 헤더 관찰과 함께 탐색을 읽는다.
     * @param request what to load / 읽을 대상
     * @param earlyHints staged hints or null / 준비 중인 힌트 또는 null
     * @param video current optional video provider or null / 현재 선택 비디오 공급자 또는 null
     * @param pdf selected optional PDF provider or null / 선택한 PDF 공급자 또는 null
     * @return the confirmed page / 확정된 페이지
     * @throws Exception when the transfer is cancelled or becomes a download / 전송을 취소했거나 다운로드이면 */
    PageSnapshot load(final NavigationRequest request, PageEarlyHints earlyHints, VideoProvider video, final PdfProvider pdf) throws Exception {
        // 폼 제출(POST)이 만든 페이지는 이력 이동에서 폼을 다시 보내지 않고 저장한 원문으로 다시 보여 준다.
        PageSnapshot stored = request.getRestore();
        if (request.getType() == NavigationType.HISTORY && request.getPost() == null && stored != null && stored.getPost() != null) {
            return restoreStored(stored);
        }
        final String url = request.getUrl();
        if (!SchemePolicy.isFetchAllowed(url)) {
            return local.load(request);
        }
        final DownloadRequiredException[] download = new DownloadRequiredException[1];
        // 객체 URL의 최상위 이동만 File API의 파티션 예외를 적용한다.
        RequestPurpose purpose = request.getFrame() == null ? RequestPurpose.DOCUMENT : RequestPurpose.FRAME;
        ResourceRequest req = new ResourceRequest(url).setUserAgent(request.getUserAgent()).setExtraHeaders(request.getHeaders())
                .setCookies(cookies).setPurpose(purpose)
                .setRequestDocument(request.requestDocument(url))
                .setBlobUrlEntry(request.getBlobUrlEntry())
                .setInitiator(request.getFileFrameInitiator())
                .setCacheMode(cacheModeFor(request))
                .setCancelToken(request.getCancelToken()).setProgressListener(new ProgressListener() {
                    /**
                     * Maps body progress to the first half of the progress bar; unknown totals are indeterminate.
                     * <p>
                     * 본문 진행률을 진행 막대의 앞쪽 절반으로 바꾼다. 전체를 모르면 불확정이다.
                     *
                     * @param received bytes received / 받은 바이트
                     * @param total    total bytes or -1 / 전체 바이트 또는 -1
                     */
                    public void onProgress(long received, long total) {
                        int percent = total > 0 ? (int) Math.min(BODY_PROGRESS_SHARE, received * BODY_PROGRESS_SHARE / total) : -1;
                        request.report("Loading " + url, percent);
                    }
                });
        FrameContext frame = request.getFrame();
        if (frame != null) {
            PageRuntime ownerRuntime = frame.owner.runtime;
            ContentSecurityPolicy parentPolicy = request.getFrameSourcePolicy();
            req.setPurpose(RequestPurpose.FRAME).setEmbedderOrigin(Origin.of(frame.owner.document.getOriginUrl()))
                    .setNavigationDestination(frame.element.getLocalName())
                    .setSkipServiceWorker(!frame.flags().allowsSameOrigin()
                            || !org.duckdns.hjow.swingwebpanel.js.host.HostEnvironment.isSecureContext(url, frame.getParent()))
                    .setEmbedderPolicy(frame.owner.presentation.embedderPolicy())
                    .setContentSecurityPolicy(parentPolicy);
            if (parentPolicy != null) {
                req.setCspViolationListener(ownerRuntime == null ? frame.owner.presentation.cspViolationListener()
                        : ownerRuntime.scripts().resourceViolationListener(frame.element));
            }
        }
        applyPost(req, request.getPost());
        final MediaResponseBody media = new MediaResponseBody(null, request.getCancelToken());
        ResponseHandler bodyHandler = new ResponseHandler() {
            /**
             * Stops the request when the response must be downloaded instead of shown.
             * <p>
             * 응답을 보여 주는 대신 내려받아야 하면 요청을 중단한다.
             *
             * @param head response head / 응답 머리
             * @return spool for large media or null / 큰 미디어의 스풀 또는 null
             * @throws IOException to abort when a download is required / 내려받아야 할 때 중단하려고 던진다
             */
            public OutputStream onResponse(ResourceResponse head) throws IOException {
                // download 속성이 있는 같은 오리진 링크는 응답의 형식과 관계없이 저장한다. 오류 응답은 저장하지 않고 오류 페이지로 보인다.
                DownloadRequiredException.Reason reason = request.isDownload() && head.getStatus() < 400
                        ? DownloadRequiredException.Reason.LINK_DOWNLOAD : reasonFor(head, pdf != null);
                if (reason != null) {
                    download[0] = new DownloadRequiredException(url, head.getFinalUrl(), head.getMimeType(),
                            dispositionFor(head, request), head.getDeclaredLength(), reason);
                    throw new IOException("download required");
                }
                if (!head.isHttpError()) {
                    ContentKind kind = ContentClassifier.kindOfMime(head.getMimeType(), pdf != null);
                    if (kind == ContentKind.PDF) {
                        return media.onResponse(head, PDF_LIMIT);
                    }
                    if (kind == ContentKind.AUDIO || kind == ContentKind.VIDEO) {
                        return media.onResponse(head);
                    }
                }
                return null;
            }
        };
        try {
            ResourceResponse response = fetcher.fetch(req, earlyHints == null ? bodyHandler : earlyHints.observe(bodyHandler));
            request.getCancelToken().throwIfCancelled();
            if (download[0] != null) {
                throw download[0];
            }
            return finishResponse(request, response, media, earlyHints, video, pdf);
        } finally {
            media.discard();
        }
    }

    /** Checks final policies before making a document from the received response.
     * 수신 응답을 문서로 바꾸기 전에 최종 정책을 검사한다.
     * @param request navigation request / 이동 요청
     * @param response received response / 수신 응답
     * @param media body receiver for media responses / 미디어 응답 본문 수신기
     * @param earlyHints provisional responses, if any / 준비 중인 선행 응답. 없을 수 있음
     * @param video current optional video provider or null / 현재 선택 비디오 공급자 또는 null
     * @param pdf selected optional PDF provider or null / 선택한 PDF 공급자 또는 null
     * @return page source with applied response settings / 응답 설정이 적용된 페이지 원문
     * @throws IOException when an encoded response cannot be opened / 인코딩된 응답을 열지 못하면
     * @throws DownloadRequiredException if the response asks for download / 응답이 다운로드 대상이면 */
    private static PageSnapshot finishResponse(NavigationRequest request, ResourceResponse response, MediaResponseBody media,
            PageEarlyHints earlyHints, VideoProvider video, PdfProvider pdf) throws IOException, DownloadRequiredException {
        FrameContext frame = request.getFrame();
        // 최종 응답의 정책은 캐시 응답에도 적용한다. 거부하면 원문과 선행 응답을 파서에 전달하지 않는다.
        if (frame != null && response.getFailureKind() == FailureKind.NONE
                && !FrameEmbeddingPolicy.from(response).check(request.getFrameAncestors(),
                        frame.owner.tree.view.embeddingCspReports(response.getStatus(), request.getUserAgent()))) {
            if (earlyHints != null) {
                earlyHints.onCancel();
            }
            ErrorPage denied = ErrorPageBuilder.failure(ErrorKind.LOAD_FAILED, response.getFinalUrl(), "Blocked by the document's embedding policy");
            return PageSnapshot.error(FrameUrls.ABOUT_BLANK, denied.getHtml(), denied.getMimeType(), denied.getStatus())
                    .withTitle(denied.getHeading());
        }
        if (earlyHints != null) {
            earlyHints.finish(response);
        }
        PageSnapshot loaded = withResponsePolicies(toSnapshot(request.getUrl(), response, media, video, pdf), response);
        if (response.getBlobUrlEntry() != null) {
            loaded = loaded.withContentSecurityPolicy(request.getLocalPolicy());
        }
        // 리디렉션을 거치지 않은 응답만 폼 제출이 만든 페이지로 기억한다. 리디렉션 뒤의 페이지는 일반 GET 페이지이다.
        if (request.getPost() != null && response.getRedirects().isEmpty() && response.getFailureKind() == FailureKind.NONE) {
            loaded = loaded.withPost(request.getPost());
        }
        return loaded;
    }

    /** Decodes the object response using its selected markup type and final URL.
     * object 응답을 선정된 마크업 타입과 최종 주소로 디코딩한다.
     * @param requested original resource URL / 처음 리소스 주소
     * @param response loaded response / 읽은 응답
     * @param mime selected HTML or XML MIME type / 선택한 HTML 또는 XML MIME 타입
     * @return reusable source without a live document / 살아 있는 문서를 붙이지 않은 재사용 가능 원문 */
    static PageSnapshot objectDocument(String requested, ResourceResponse response, String mime) {
        String finalUrl = response.getFinalUrl() == null ? requested : response.getFinalUrl();
        String[] decoded = decodeBody(response.getBody(), response.getCharset(), mime);
        return withResponsePolicies(PageSnapshot.loaded(finalUrl, decoded[0], mime, finalUrl, response.getStatus())
                .withEncoding(decoded[1]), response);
    }

    /** Applies response policies shared by navigation and embedded document sources.
     * 탐색과 임베디드 문서 원문에 공통인 응답 정책을 적용한다.
     * @param source decoded source / 디코딩한 원문
     * @param response response headers / 응답 헤더
     * @return source with response settings / 응답 설정을 붙인 원문 */
    private static PageSnapshot withResponsePolicies(PageSnapshot source, ResourceResponse response) {
        PageSnapshot loaded = source.withCrossOriginPolicy(CrossOriginPolicy.from(response));
        String scheme = UrlUtil.getScheme(loaded.getUrl());
        // 전송에 실패해 만든 페이지와 HTTP가 아닌 응답에서는 선언적 응답 헤더를 적용하지 않는다.
        if (response.getFailureKind() == FailureKind.NONE && ("http".equals(scheme) || "https".equals(scheme))) {
            List<String> defaults = response.getHeaders("Default-Style");
            // CSSOM 6.2.1: 같은 이름의 헤더를 순서대로 적용한 결과는 아직 시트가 없으므로 마지막 값이다.
            String defaultStyle = defaults.isEmpty() ? null : defaults.get(defaults.size() - 1);
            List<HttpLinkPreload> preloads = HttpLinkPreload.parse(response.getHeaders("Link"), loaded.getUrl());
            ContentSecurityPolicy csp = ContentSecurityPolicy.parse(response.getHeaders("Content-Security-Policy"),
                    response.getHeaders("Content-Security-Policy-Report-Only"), response.getHeaders("Reporting-Endpoints"), loaded.getUrl());
            loaded = loaded.withHttpPragmas(MetaRefresh.parse(response.getHeader("Refresh"), loaded.getUrl()), defaultStyle, preloads, csp);
        }
        return loaded;
    }

    /**
     * Builds the page of a history entry that a form submission produced, from the stored source: the form is not sent again.
     * <p>
     * 폼 제출이 만든 이력 항목의 페이지를 저장한 원문으로 만든다. 폼을 다시 보내지 않는다.
     *
     * @param stored the stored entry / 저장한 항목
     * @return a new page with the same source / 같은 원문의 새 페이지
     */
    private static PageSnapshot restoreStored(PageSnapshot stored) {
        PageSnapshot page;
        if (stored.getKind() == PageKind.MEDIA) {
            page = PageSnapshot.media(stored.getUrl(), stored.getContent(), stored.getTitle(), stored.getStatusCode())
                    .withStandaloneMedia(stored.standaloneMedia());
        } else if (stored.getKind() == PageKind.ERROR) {
            page = PageSnapshot.error(stored.getUrl(), stored.getContent(), stored.getMimeType(), stored.getStatusCode());
        } else {
            page = PageSnapshot.loaded(stored.getUrl(), stored.getContent(), stored.getMimeType(), stored.getBaseUrl(), stored.getStatusCode());
        }
        return page.withEncoding(stored.getEncoding()).withTitle(stored.getTitle()).withPost(stored.getPost())
                .withCrossOriginPolicy(stored.getCrossOriginPolicy())
                .withHttpPragmas(stored.getHttpRefresh(), stored.getHttpDefaultStyle(), stored.getHttpPreloads(), stored.getContentSecurityPolicy());
    }

    /**
     * Makes a request a <code>POST</code> of the stored form data (the method, the body with its media type, and the page that contained
     * the form as the referrer); a request without form data stays a <code>GET</code>.
     * <p>
     * 요청을 저장한 폼 데이터의 <code>POST</code> 로 만든다(메서드, 미디어 타입이 있는 본문, 폼이 있던 페이지를 참조 주소로). 폼 데이터가 없는 요청은
     * <code>GET</code> 으로 남는다.
     *
     * @param req  the request / 요청
     * @param post the form data or null / 폼 데이터 또는 null
     * @throws IOException if the request carries only history metadata / 이력용 메타데이터만 요청에 들어 있으면 발생
     */
    private static void applyPost(ResourceRequest req, PostData post) throws IOException {
        if (post == null) {
            return;
        }
        req.setMethod("POST");
        if (post.getStreamingBody() != null) {
            req.setStreamingBody(post.getStreamingBody(), post.getContentType());
        } else {
            byte[] body = post.getBody();
            // 본문이 없는 이력 항목이 요청으로 전달되어도 GET으로 바꾸지 않는다.
            if (body == null) {
                throw new IOException("The form body is unavailable");
            }
            req.setBody(body, post.getContentType());
        }
        if (post.getReferrer() != null) {
            req.setReferrer(post.getReferrer());
        }
    }


    /**
     * Returns the Content-Disposition for a download: the header of the response, or, when the response has none that names a file and the
     * link suggested a name with its <code>download</code> attribute, an attachment header that carries that name (the server's name wins).
     * <p>
     * 다운로드의 Content-Disposition 을 반환한다: 응답의 헤더. 응답에 파일 이름이 있는 헤더가 없고 링크가 <code>download</code> 속성으로 이름을
     * 제안했으면 그 이름을 담은 attachment 헤더(서버가 준 이름이 우선한다).
     *
     * @param head    the response head / 응답 머리
     * @param request the navigation / 이동
     * @return the header value or null / 헤더 값 또는 null
     */
    private static String dispositionFor(ResourceResponse head, NavigationRequest request) {
        String header = head.getHeader("Content-Disposition");
        String name = request.getDownloadName();
        if (name.length() == 0 || header != null && header.toLowerCase().indexOf("filename") >= 0) {
            return header;
        }
        return attachmentName(name);
    }

    /**
     * Encodes a name suggested by an anchor as a safe attachment header.
     * <p>
     * 링크가 제안한 이름을 안전한 첨부 헤더로 인코딩한다.
     *
     * @param name the suggested name / 제안한 이름
     * @return the header, or null if no name was suggested / 헤더. 제안한 이름이 없으면 null
     */
    static String attachmentName(String name) {
        if (name == null || name.length() == 0) {
            return null;
        }
        StringBuilder safe = new StringBuilder();
        // 따옴표, 역슬래시, 제어 문자를 뺀 이름만 헤더에 넣는다. 경로 구분자는 다운로드 쪽 파일 이름 정리가 처리한다.
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c >= 0x20 && c != '"' && c != '\\' && c != 0x7f) {
                safe.append(c);
            }
        }
        return "attachment; filename=\"" + safe + "\"";
    }

    /**
     * Decides from the response head whether a response has to be downloaded. A response without a usable type is decided later, when
     * the body can be looked at.
     * <p>
     * 응답 머리만 보고 응답을 내려받아야 하는지 판단한다. 쓸 만한 타입이 없는 응답은 본문을 볼 수 있을 때 나중에 판정한다.
     *
     * @param head response head / 응답 머리
     * @param pdfEnabled whether PDF display is available / PDF를 표시할 수 있는지 여부
     * @return the reason, or null if the response can be shown or is decided later / 이유. 보여 줄 수 있거나 나중에 판정하면 null
     */
    private static DownloadRequiredException.Reason reasonFor(ResourceResponse head, boolean pdfEnabled) {
        if (head.isAttachment()) {
            return DownloadRequiredException.Reason.ATTACHMENT;
        }
        if (ContentClassifier.kindOfMime(head.getMimeType(), pdfEnabled) == ContentKind.DOWNLOAD) {
            return DownloadRequiredException.Reason.NOT_DISPLAYABLE;
        }
        return null;
    }

    /**
     * Converts a finished response into a page. The content processor is chosen by {@link ContentClassifier} (also for responses without
     * a type, which are recognized from the first bytes of the body); a body that turns out not to be displayable is handed to the
     * download path.
     * <p>
     * 끝난 응답을 페이지로 바꾼다. 콘텐츠 처리기는 {@link ContentClassifier} 가 고른다(타입이 없는 응답도 본문의 첫 바이트로 알아본다). 보여 줄 수
     * 없는 것으로 밝혀진 본문은 다운로드 경로로 넘긴다.
     *
     * @param url requested address / 요청한 주소
     * @param r   the response / 응답
     * @param media media receiver / 미디어 본문 수신기
     * @param video current optional video provider or null / 현재 선택 비디오 공급자 또는 null
     * @param pdf selected optional PDF provider or null / 선택한 PDF 공급자 또는 null
     * @return the page / 페이지
     * @throws IOException if the encoded body could not be prepared / 인코딩된 본문을 준비하지 못하면
     * @throws DownloadRequiredException if the body can only be downloaded / 본문을 내려받을 수밖에 없을 때
     */
    private static PageSnapshot toSnapshot(String url, ResourceResponse r, MediaResponseBody media, VideoProvider video, PdfProvider pdf)
            throws IOException, DownloadRequiredException {
        FailureKind failure = r.getFailureKind();
        if (failure != FailureKind.NONE) {
            ErrorPage page = ErrorPageBuilder.forFailure(failure, url, r.getFailureMessage());
            return PageSnapshot.error(url, page.getHtml(), page.getMimeType(), page.getStatus()).withTitle(page.getHeading());
        }
        String finalUrl = r.getFinalUrl() == null || r.getFinalUrl().length() == 0 ? url : r.getFinalUrl();
        byte[] body = r.getBody() == null ? new byte[0] : r.getBody();
        String mime = r.getMimeType() == null ? "" : r.getMimeType();
        int status = r.getStatus();
        if (r.isHttpError()) {
            if (body.length == 0) {
                ErrorPage page = ErrorPageBuilder.http(finalUrl, status, r.getReason());
                return PageSnapshot.error(finalUrl, page.getHtml(), page.getMimeType(), page.getStatus()).withTitle(page.getHeading());
            }
            String[] text = decodeBody(body, r.getCharset(), mime.length() == 0 ? "text/html" : mime);
            return PageSnapshot.error(finalUrl, text[0], mime.length() == 0 ? "text/html" : mime, status).withEncoding(text[1]);
        }
        // FTP 디렉터리 목록은 우리가 만든 HTML 이다. 그 밖의 응답은 Content-Type 과(없으면) 본문의 첫 바이트로 처리기를 고른다.
        ContentDecision decision;
        String header = r.getHeader("Content-Type");
        if (r.isDirectoryListing()) {
            decision = ContentClassifier.classifyResponse("text/html", false, null);
        } else {
            if (header == null && mime.length() > 0) {
                header = mime;
            }
            AdaptiveFormat manifest = r.isAttachment() ? null : AdaptiveFormat.detect(header, finalUrl);
            if (manifest != null) {
                return adaptiveDocument(url, finalUrl, r, manifest, media, video);
            }
            decision = classifyDocument(finalUrl, header, r.isAttachment(), head(body), pdf != null);
        }
        switch (decision.getKind()) {
        case DOWNLOAD:
            throw new DownloadRequiredException(url, finalUrl, decision.getMime(), r.getHeader("Content-Disposition"), r.getDeclaredLength(),
                    decision.getReason() == ContentDecision.Reason.ATTACHMENT ? DownloadRequiredException.Reason.ATTACHMENT
                            : DownloadRequiredException.Reason.NOT_DISPLAYABLE);
        case AUDIO:
            return audioDocument(url, finalUrl, r, decision.getMime(), header, media);
        case IMAGE:
            return mediaPage(finalUrl, decision.getKind(), null, status);
        case VIDEO:
            return videoDocument(finalUrl, r, decision.getMime(), header, media, video);
        case PDF:
            MediaData encoded = media.finish(r);
            return PdfGeneratedDocument.create(finalUrl, status).withStandaloneMedia(new StandaloneMedia(finalUrl,
                    decision.getMime(), r.getHeader("Content-Disposition"), encoded.length(), encoded, pdf));
        default:
            String shown = decision.getDisplayMime();
            String[] decoded = decodeBody(body, decision.getCharset(),
                    "application/xhtml+xml".equals(shown) ? shown : decision.getMime());
            return PageSnapshot.loaded(finalUrl, decoded[0], shown, finalUrl, status).withEncoding(decoded[1]);
        }
    }

    /** Builds a media document that reuses the received manifest for adaptive playback. / 수신 매니페스트를 적응형 재생에 재사용하는 미디어 문서를 만든다. */
    private static PageSnapshot adaptiveDocument(String requested, String address, ResourceResponse response, AdaptiveFormat format,
            MediaResponseBody receiver, VideoProvider provider) throws IOException, DownloadRequiredException {
        MediaData data = receiver.finish(response);
        try {
            byte[] bytes = PageResources.adaptiveBytes(data, 0, -1, AdaptiveStream.MAX_MANIFEST_BYTES);
            boolean video = AdaptiveStream.usesVideo(format, new AdaptiveStream.Response(address, bytes), provider);
            PageSnapshot page = mediaPage(address, video ? ContentKind.VIDEO : ContentKind.AUDIO, video ? format.mime() : null, response.getStatus())
                    .withStandaloneMedia(new StandaloneMedia(address, format.mime(), response.getHeader("Content-Disposition"), data.length(), data));
            data = null;
            return page;
        } catch (MediaException invalid) {
            throw new DownloadRequiredException(requested, address, format.mime(), response.getHeader("Content-Disposition"),
                    response.getDeclaredLength(), DownloadRequiredException.Reason.NOT_DISPLAYABLE);
        } finally {
            if (data != null) {
                data.release();
            }
        }
    }

    /** Builds a typed video document and retains the response for a supported candidate.
     * 타입이 있는 영상 문서를 만들고 지원 후보의 원 응답을 보관한다.
     * @param address effective video address / 실제 영상 주소
     * @param response received response / 수신 응답
     * @param mime selected MIME type / 판정한 MIME 타입
     * @param header complete response type / 매개변수가 있는 응답 타입
     * @param receiver encoded body receiver / 인코딩된 본문 수신기
     * @param provider optional video provider / 선택 비디오 공급자
     * @return media snapshot / 미디어 스냅샷
     * @throws IOException when the original body cannot be read / 원 응답을 읽을 수 없으면 */
    private static PageSnapshot videoDocument(String address, ResourceResponse response, String mime, String header,
            MediaResponseBody receiver, VideoProvider provider) throws IOException {
        ContentType declared = ContentType.parse(header);
        String candidate = declared.isValid() ? declared.toString() : mime;
        PageSnapshot page = mediaPage(address, ContentKind.VIDEO, candidate, response.getStatus());
        // 선택 모듈이나 선언 코덱을 지원하지 않으면 표시용 문서와 저장 정보만 남긴다.
        MediaData encoded = provider != null && provider.canPlayType(candidate).length() != 0 ? receiver.finish(response) : null;
        return page.withStandaloneMedia(new StandaloneMedia(address, mime, response.getHeader("Content-Disposition"),
                encoded == null ? response.getDeclaredLength() : encoded.length(), encoded));
    }

    /** Builds the standalone audio document and transfers its validated response.
     * 독립 오디오 문서를 만들고 검증한 수신 응답을 문서에 넘긴다.
     * @param requested navigation URL / 이동 요청 주소
     * @param address effective media address / 실제 미디어 주소
     * @param response received response / 수신 응답
     * @param mime declared or detected MIME type / 선언 또는 판별한 MIME 타입
     * @param header full response type / 매개변수가 있는 응답 타입
     * @param receiver encoded body receiver / 인코딩된 본문 수신기
     * @return source snapshot owning the media data / 미디어 데이터를 소유한 원문 스냅샷
     * @throws IOException if the spool is unreadable / 스풀을 읽을 수 없으면
     * @throws DownloadRequiredException for invalid audio or unsupported codecs / 오디오 또는 코덱이 지원되지 않으면 */
    private static PageSnapshot audioDocument(String requested, String address, ResourceResponse response, String mime, String header,
            MediaResponseBody receiver) throws IOException, DownloadRequiredException {
        MediaData encoded = receiver.finish(response);
        String audioMime = "application/ogg".equals(mime) ? "audio/ogg" : mime;
        try {
            // 선택 오디오 공급자가 빠진 응답은 문서 안의 미지원 표시를 통해 주소를 알려 준다.
            if (!hasAudioDocument(encoded, audioMime, ContentType.parse(header).getParameter("codecs"))) {
                throw new DownloadRequiredException(requested, address, mime, response.getHeader("Content-Disposition"),
                        response.getDeclaredLength(), DownloadRequiredException.Reason.NOT_DISPLAYABLE);
            }
            PageSnapshot page = mediaPage(address, ContentKind.AUDIO, null, response.getStatus())
                    .withStandaloneMedia(new StandaloneMedia(address, audioMime, response.getHeader("Content-Disposition"), encoded.length(), encoded));
            encoded = null;
            return page;
        } finally {
            if (encoded != null) {
                encoded.release();
            }
        }
    }

    /** Checks whether to show playback controls or an unavailable optional audio document.
     * 재생 조작부와 선택 오디오 미지원 표시 중 하나를 문서에서 보여 줄 수 있는지 확인한다.
     * @param body received audio data / 수신 오디오 바이트
     * @param mime selected media type / 판정한 미디어 타입
     * @param codecs declared codecs or null / 선언된 코덱 또는 null
     * @return true for a playable or unavailable optional audio document / 재생 가능하거나 선택 모듈이 필요한 오디오 문서이면 true */
    private static boolean hasAudioDocument(MediaData body, String mime, String codecs) {
        try {
            PcmSource opened = AudioDecoders.openMedia(body, mime, AUDIO_LIMITS);
            opened.close();
            return codecs == null || AudioDecoders.canPlayType(mime + "; codecs=" + codecs).length() != 0;
        } catch (OptionalAudioUnavailableException e) {
            return true;
        } catch (MediaException e) {
            return e.getKind() == MediaException.Kind.UNSUPPORTED_FORMAT && AudioDecoders.needsOptionalModule(body, mime, codecs);
        }
    }

    /** Uses a recognized text extension when the response lacked a usable MIME type and the body looks textual.
     * 사용 가능한 MIME이 없고 본문이 텍스트로 판정되는 경우에만 알려진 텍스트 확장자를 적용한다.
     * @param address final document address / 최종 문서 주소
     * @param header declared or transport-guessed MIME type / 선언 또는 전송 계층이 추정한 MIME 타입
     * @param attachment whether the response prompts a download / 응답이 첨부 저장을 요구하는지 여부
     * @param leading leading body bytes / 본문의 앞부분
     * @param pdfEnabled whether the PDF provider is enabled / PDF 공급자가 활성화되었는지 여부
     * @return response classification / 응답 판정 */
    private static ContentDecision classifyDocument(String address, String header, boolean attachment, byte[] leading, boolean pdfEnabled) {
        ContentType type = ContentType.parse(header);
        ContentDecision decision = ContentClassifier.classifyResponse(type, attachment, leading, pdfEnabled);
        if (attachment || type.isValid() || "blob".equals(UrlUtil.getScheme(address))) {
            return decision;
        }
        ContentKind kind = decision.getKind();
        if (kind == ContentKind.PLAIN_TEXT || kind == ContentKind.HTML || kind == ContentKind.XHTML) {
            String nameType = MimeTypes.fromFileName(address);
            if ("text/plain".equals(nameType) || "text/csv".equals(nameType)
                    || "application/xml".equals(nameType) || "application/json".equals(nameType)) {
                return ContentClassifier.classifyResponse(nameType, false, leading);
            }
        }
        return decision;
    }

    /**
     * Returns the first bytes of a body for the content decision.
     * <p>
     * 콘텐츠 판정에 쓸 본문의 첫 바이트를 반환한다.
     *
     * @param body the body / 본문
     * @return up to {@link #HEAD_LENGTH} bytes / 최대 {@link #HEAD_LENGTH} 바이트
     */
    private static byte[] head(byte[] body) {
        if (body.length <= HEAD_LENGTH) {
            return body;
        }
        byte[] head = new byte[HEAD_LENGTH];
        System.arraycopy(body, 0, head, 0, HEAD_LENGTH);
        return head;
    }

    /**
     * Decodes a response body into the received source text. HTML goes through the HTML encoding sniffing (BOM, HTTP charset,
     * <code>meta</code> prescan, UTF-8 guess; plan item P07-01), XML through BOM, HTTP charset and XML declaration, and plain text through
     * BOM, HTTP charset and fallback rules. HTML declarations in a plain text response do not change its encoding.
     * <p>
     * 응답 본문을 수신 원문으로 디코딩한다. HTML 은 HTML 인코딩 판정(BOM, HTTP charset, <code>meta</code> 사전 검사, UTF-8 추측; 계획 P07-01)을,
     * XML은 BOM, HTTP charset과 XML 선언을 사용한다. 일반 텍스트는 BOM, HTTP charset과 대체 인코딩 규칙을 사용하며
     * 일반 텍스트 안의 <code>meta</code> 태그가 인코딩을 바꾸지 않는다.
     *
     * @param body    body bytes / 본문 바이트
     * @param charset charset of the Content-Type header or null / Content-Type 헤더의 문자셋 또는 null
     * @param mime    the media type of the body / 본문의 미디어 타입
     * @return the decoded text and the name of the character encoding that was used / 디코딩한 텍스트와 사용한 문자 인코딩의 이름
     */
    private static String[] decodeBody(byte[] body, String charset, String mime) {
        if (ContentType.parse(mime).isXml()) {
            XmlText text = XmlDecoder.decode(body, charset);
            if (!text.hasError()) {
                return new String[] { text.getText(), text.getEncoding() };
            }
        }
        DecodedText decoded = mime.length() == 0 || "text/html".equals(mime)
                ? EncodingSniffer.decode(body, charset) : EncodingSniffer.decodePlain(body, charset);
        return new String[] { decoded.getText(), decoded.getEncoding() };
    }

    /**
     * Wraps an image, audio or video address into a small generated document.
     * <p>
     * 이미지, 오디오, 비디오 주소를 작은 생성 문서로 감싼다.
     *
     * @param finalUrl address of the media file / 미디어 파일의 주소
     * @param mediaKind selected image, audio or video kind / 선정한 이미지·오디오·비디오 종류
     * @param videoType video type and codecs or null / 비디오 타입과 코덱 또는 null
     * @param status   HTTP status / HTTP 상태
     * @return the generated page / 생성한 페이지
     */
    private static PageSnapshot mediaPage(String finalUrl, ContentKind mediaKind, String videoType, int status) {
        String src = HtmlText.escape(finalUrl);
        String tag;
        if (mediaKind == ContentKind.IMAGE) {
            tag = "<img src=\"" + src + "\">";
        } else if (mediaKind == ContentKind.AUDIO) {
            tag = "<audio controls style=\"display:block;width:100%;max-width:640px\" src=\"" + src + "\"></audio>";
        } else {
            tag = "<video controls style=\"display:block;max-width:100%\"><source src=\"" + src
                    + "\" type=\"" + HtmlText.escape(videoType) + "\"></video>";
        }
        int slash = finalUrl.lastIndexOf('/');
        String name = slash >= 0 && slash < finalUrl.length() - 1 ? finalUrl.substring(slash + 1) : finalUrl;
        String html = "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>" + HtmlText.escape(name)
                + "</title></head><body style=\"margin:0\">" + tag + "</body></html>";
        return PageSnapshot.media(finalUrl, html, name, status);
    }
}
