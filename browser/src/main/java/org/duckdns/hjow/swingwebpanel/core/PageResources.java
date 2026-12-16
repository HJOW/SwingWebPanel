package org.duckdns.hjow.swingwebpanel.core;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.duckdns.hjow.swingwebpanel.content.ContentClassifier;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameUrls;
import org.duckdns.hjow.swingwebpanel.css.cssom.FontFaceRule;
import org.duckdns.hjow.swingwebpanel.css.cssom.LoadedStyleSheet;
import org.duckdns.hjow.swingwebpanel.css.cssom.StyleSheetDecoder;
import org.duckdns.hjow.swingwebpanel.css.cssom.StyleSheetLoader;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.js.host.CorsImageRequestSource;
import org.duckdns.hjow.swingwebpanel.js.host.MediaRequestSource;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.js.host.web.SubresourceIntegrity;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaSpool;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSourceException;
import org.duckdns.hjow.swingwebpanel.media.audio.Bytes;
import org.duckdns.hjow.swingwebpanel.media.streaming.AdaptiveFormat;
import org.duckdns.hjow.swingwebpanel.media.streaming.AdaptiveStream;
import org.duckdns.hjow.swingwebpanel.media.streaming.StreamingInput;
import org.duckdns.hjow.swingwebpanel.net.RequestHeaders;
import org.duckdns.hjow.swingwebpanel.media.image.DecodedImage;
import org.duckdns.hjow.swingwebpanel.media.image.ImageDecoders;
import org.duckdns.hjow.swingwebpanel.net.BlobUrlStore;
import org.duckdns.hjow.swingwebpanel.net.CancelToken;
import org.duckdns.hjow.swingwebpanel.net.ContentSecurityPolicy;
import org.duckdns.hjow.swingwebpanel.net.ContentType;
import org.duckdns.hjow.swingwebpanel.net.CookieStore;
import org.duckdns.hjow.swingwebpanel.net.CrossOriginPolicy;
import org.duckdns.hjow.swingwebpanel.net.FailureKind;
import org.duckdns.hjow.swingwebpanel.net.FrameEmbeddingPolicy;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.OriginPolicy;
import org.duckdns.hjow.swingwebpanel.net.RequestPurpose;
import org.duckdns.hjow.swingwebpanel.net.ResourceFetcher;
import org.duckdns.hjow.swingwebpanel.net.ResourceRequest;
import org.duckdns.hjow.swingwebpanel.net.ResourceResponse;
import org.duckdns.hjow.swingwebpanel.net.ResourceTiming;
import org.duckdns.hjow.swingwebpanel.net.ResponseHandler;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;
import org.duckdns.hjow.swingwebpanel.render.CanvasSource;
import org.duckdns.hjow.swingwebpanel.render.ImageResource;
import org.duckdns.hjow.swingwebpanel.render.ImageSelection;
import org.duckdns.hjow.swingwebpanel.render.CorsImageSource;
import org.duckdns.hjow.swingwebpanel.render.FrameSource;
import org.duckdns.hjow.swingwebpanel.render.ImageSource;
import org.duckdns.hjow.swingwebpanel.render.ObjectImageSource;

/**
 * Nonblocking per-page resource states on the common request layer. Reads schedule bounded background work and return
 * pending states; completion asks the document queue to rebuild. No worker reads or modifies the DOM. Encoded responses
 * use the component HTTP cache, while decoded states live only as long as this page (P09-07-b).
 * <p>공통 요청 계층 위의 페이지별 비동기 리소스 상태. 조회는 제한된 백그라운드 작업을 예약하고 대기 상태를 돌려준다. 완료 시 문서 큐에 재배치를 요청한다.
 * 작업자는 DOM을 읽거나 바꾸지 않는다. 인코딩 응답은 컴포넌트 HTTP 캐시를 쓰며 디코딩 상태는 이 페이지 수명에만 보관한다.
 */
final class PageResources implements CorsImageSource.Responsive, CanvasSource, ObjectImageSource.ElementAware,
        FrameSource.EmbeddedDocuments, FrameSource.Printing, org.duckdns.hjow.swingwebpanel.render.MediaControlSource.VideoText,
        StyleSheetLoader {
    /**
     * Receives the final state of one image request (the script image loader of <code>img</code> elements). It is called on a worker thread, or
     * at once on the caller's thread when the state is already final, and never after the page resources were closed.
     * <p>
     * 이미지 요청 하나의 최종 상태를 받는다(<code>img</code> 요소의 스크립트 이미지 로더). 작업자 스레드에서 호출되며, 상태가 이미 확정되어 있으면
     * 호출한 스레드에서 곧바로 호출되고, 페이지 리소스를 닫은 뒤에는 호출되지 않는다.
     */
    interface ImageWaiter {
        /**
         * Reports the final state of the image.
         * <p>
         * 이미지의 최종 상태를 알린다.
         *
         * @param image the loaded or failed state (never pending) / 읽었거나 실패한 상태(진행 중이 아님)
         */
        void imageDone(ImageResource image);
    }

    /** Receives a speculative request's terminal result. / 선행 요청의 최종 결과를 받는다. */
    interface PrefetchWaiter {
        /** Reports whether there was a usable HTTP response. / 사용할 수 있는 HTTP 응답이 있었는지 알린다.
         * @param success false for network or CORS failure / 네트워크 또는 CORS 실패 시 false */
        void prefetchDone(boolean success);
    }

    /** Completion callback that only schedules document work. / 문서 작업 예약만 하는 완료 콜백. */
    interface Listener {
        /** Reports a new terminal state. / 새 최종 상태를 알린다.
         * @param stylesheet true when stylesheet collection must be repeated / 스타일시트 수집을 반복해야 하면 true */
        void resourceChanged(boolean stylesheet);
    }
    /** Maximum distinct resources per page. / 페이지별 최대 서로 다른 리소스 수. */
    private static final int MAX_ENTRIES = 256;
    /** Maximum retained decoded data per page, 64 MiB. / 페이지별 디코딩 보관 상한 64 MiB. */
    private static final long MAX_RETAINED_BYTES = 64L * 1024 * 1024;
    /** The largest web font file that a page keeps, 8 MiB. 페이지가 보관하는 웹 글꼴 파일의 최대 크기. 8 MiB. */
    private static final int MAX_FONT_BYTES = 8 * 1024 * 1024;
    /** Encoded input and decoded frame limits for browser images. / 브라우저 이미지의 입력과 디코딩 프레임 제한. */
    private static final DecodeLimits IMAGE_LIMITS = new DecodeLimits(8L * 1024 * 1024, 8L * 1024 * 1024, 256, 16L * 1024 * 1024);
    /** Shared component fetcher. / 컴포넌트 공용 가져오기 객체. */
    private final ResourceFetcher fetcher;
    /** Component cookies. / 컴포넌트 쿠키. */
    private final CookieStore cookies;
    /** Snapshot of resource settings. / 리소스 설정 스냅샷. */
    private final PageRequestContext context;
    /** Final document address used for origin and referrer. / 오리진과 참조 주소용 최종 문서 주소. */
    private final String pageUrl;
    /** Shared bounded worker executor. / 공용 제한 작업 실행기. */
    private final Executor workers;
    /** Rebuild callback without DOM access. / DOM 접근 없는 재배치 콜백. */
    private final Listener listener;
    /** The active document's request violation listener, when present. / 활성 문서의 요청 위반 리스너. 없으면 null. */
    private volatile ContentSecurityPolicy.ViolationListener cspViolations;
    /** Page listener for completed resource timings. / 완료된 리소스 시간에 대한 페이지 리스너. */
    private volatile ResourceTiming.Listener timings;

    /** Connects the resource requests to a performance timeline. / 리소스 요청을 성능 타임라인에 연결한다. */
    void setTimingListener(ResourceTiming.Listener listener) {
        timings = listener;
    }
    /** Page cancellation closes network streams and interrupts decoding. / 페이지 취소 시 네트워크 스트림을 닫고 디코딩을 인터럽트한다. */
    private final CancelToken cancel = new CancelToken();
    /** Unconsumed preload responses for this document only. / 이 문서에서 아직 소비하지 않은 선행 응답. */
    private PagePreloadCache preloads;
    /** Entries keyed by purpose and URL; guarded by this object. / 목적과 URL별 항목이며 이 객체로 잠근다. */
    private final Map<ResourceKey, Entry> entries = new HashMap<ResourceKey, Entry>();
    /** Current requests by selecting element or font face, guarded by this object. / 선택 요소나 글꼴 면의 현재 요청. 이 객체로 잠근다. */
    private final Map<Object, ResourceKey> selected = new WeakHashMap<Object, ResourceKey>();

    /** Current responsive choices, guarded by this object. / 이 객체로 보호하는 현재 반응형 이미지 선택. */
    private final Map<Element, ImageSelection.Choice> imageChoices = new WeakHashMap<Element, ImageSelection.Choice>();
    /** Active policy document, or null for response hints without a DOM. / 활성 정책 문서. DOM 없는 응답 힌트면 null. */
    private volatile Document policyDocument;
    /** The state of the media resources by URL, from the media elements; guarded by this object. / 미디어 요소가 알려 준 미디어 리소스의 URL 별 상태. 이 객체로 잠근다. */
    private final Map<String, ImageResource> mediaStates = new HashMap<String, ImageResource>();
    /** Retained decoded byte estimate, guarded by this object. / 이 객체로 보호하는 디코딩 보관 바이트 추정치. */
    private long retainedBytes;
    /** Number of fetches that were started (stylesheets and images, each address once), guarded by this object. / 시작한 가져오기 수(스타일시트와 이미지, 주소마다 한 번). 이 객체로 보호한다. */
    private int started;
    /** Number of started fetches that ended, successfully or not, guarded by this object. / 시작한 가져오기 중 성공이든 실패든 끝난 수. 이 객체로 보호한다. */
    private int finished;

    /**
     * Creates page resources without submitting work.
     * <p>작업을 제출하지 않고 페이지 리소스를 만든다.
     * @param fetcher shared fetcher / 공용 가져오기 객체
     * @param cookies component cookies / 컴포넌트 쿠키
     * @param snapshot owning page / 소유 페이지
     * @param context copied request settings / 복사한 요청 설정
     * @param workers bounded executor / 제한 실행기
     * @param listener completion callback / 완료 콜백
     */
    PageResources(ResourceFetcher fetcher, CookieStore cookies, PageSnapshot snapshot, PageRequestContext context,
            Executor workers, Listener listener) {
        this(fetcher, cookies, snapshot.getUrl(), context, workers, listener);
    }

    /** Creates resource states before a page snapshot exists. / 페이지 스냅샷 생성 전 리소스 상태를 만든다.
     * @param fetcher common request layer / 공통 요청 계층
     * @param cookies component cookies / 컴포넌트 쿠키
     * @param pageUrl final document address / 최종 문서 주소
     * @param context copied settings / 복사한 설정
     * @param workers background executor / 백그라운드 실행기
     * @param listener completion callback / 완료 콜백 */
    PageResources(ResourceFetcher fetcher, CookieStore cookies, String pageUrl, PageRequestContext context,
            Executor workers, Listener listener) {
        this.fetcher = fetcher;
        this.cookies = cookies;
        this.pageUrl = pageUrl;
        this.context = context;
        this.workers = workers;
        this.listener = listener;
        preloads = new PagePreloadCache(workers);
    }

    /** Supplies the document that provides policy for future resource requests.
     * 후속 리소스 요청에 정책을 제공하는 문서를 설정한다.
     * @param source owning document / 소유 문서 */
    void setPolicyDocument(Document source) {
        policyDocument = source;
    }

    /** Captures policy without mutating response settings. / 응답 설정을 바꾸지 않고 정책을 확보한다.
     * @return current resource policy or null / 현재 리소스 정책 또는 null */
    private ContentSecurityPolicy activePolicy() {
        Document document = policyDocument;
        return document == null ? context.contentSecurityPolicy : document.getContentSecurityPolicy();
    }

    /** Connects future requests to the document's policy violation queue.
     * 이후 요청을 문서의 정책 위반 큐와 연결한다.
     * @param listener the active document listener or null / 활성 문서 리스너 또는 null */
    void setCspViolationListener(ContentSecurityPolicy.ViolationListener listener) {
        cspViolations = listener;
    }

    /** Returns the current document's request violation listener. / 현재 문서의 요청 위반 리스너를 반환한다.
     * @return listener or null / 리스너 또는 null */
    ContentSecurityPolicy.ViolationListener cspViolationListener() {
        return cspViolations;
    }

    /** Shares the already active navigation preload cache before this document starts any requests.
     * 이 문서가 요청을 시작하기 전에 탐색의 활성 선행 응답 캐시를 공유한다.
     * @param early producer of the same-origin hints / 같은 오리진의 힌트 생성자 */
    void adoptPreloads(final PageResources early) {
        preloads.close();
        preloads = early.preloads;
        cancel.addHook(new CancelToken.Hook() {
            /** Retires outstanding 103 fetches with the document. / 문서와 함께 진행 중인 103 요청을 폐기한다. */
            public void onCancel() {
                early.cancel.cancel();
            }
        });
    }

    /** Queues a DNS or TCP hint without adding a pending document resource. / 문서의 대기 리소스 수를 늘리지 않고 DNS 또는 TCP 힌트를 예약한다. */
    boolean warmConnection(final String address, final Origin origin, final boolean credentials, final boolean preconnect) {
        if (cancel.isCancelled()) {
            return false;
        }
        try {
            workers.execute(new Runnable() {
                /** Resolves or connects outside the parser and document queues. / 파서 및 문서 큐 밖에서 이름을 조회하거나 연결한다. */
                public void run() {
                    fetcher.getHttpFetcher().prepareConnectionHint(address, origin, credentials, preconnect, cancel);
                }
            });
            return true;
        } catch (RejectedExecutionException busy) {
            return false;
        }
    }

    /**
     * The canvas pictures of the page (the script host), or null before the scripts exist.
     * <p>페이지의 캔버스 그림(스크립트 호스트). 스크립트가 생기기 전에는 null.
     */
    private volatile CanvasSource canvases;

    /** Canvas replacement of the generated PDF page, if any. / 생성 PDF 쪽의 캔버스 대체 내용. 없으면 null. */
    private volatile CanvasSource pdfCanvas;

    /** Supplies the PDF raster independently of JavaScript. / JavaScript와 독립적으로 PDF 래스터를 공급한다.
     * @param source generated canvas source / 생성 캔버스 공급원 */
    void setPdfCanvas(CanvasSource source) {
        pdfCanvas = cancel.isCancelled() ? null : source;
    }

    /**
     * Sets the source of the canvas pictures that the renderer paints.
     * <p>렌더러가 그리는 캔버스 그림의 공급원을 정한다.
     * @param source the source or null / 공급원 또는 null
     */
    void setCanvasSource(CanvasSource source) {
        // 이미 닫힌 리소스는 공급원을 받지 않는다.
        canvases = cancel.isCancelled() ? null : source;
    }

    /**
     * The state of the audio control bars (the script host), or null before the scripts exist.
     * <p>오디오 컨트롤 막대의 상태(스크립트 호스트). 스크립트가 생기기 전에는 null.
     */
    private volatile org.duckdns.hjow.swingwebpanel.render.MediaControlSource mediaControls;

    /**
     * Sets the source of the control bar states that the renderer paints.
     * <p>렌더러가 그리는 컨트롤 막대 상태의 공급원을 정한다.
     * @param source the source or null / 공급원 또는 null
     */
    void setMediaControlSource(org.duckdns.hjow.swingwebpanel.render.MediaControlSource source) {
        // 이미 닫힌 리소스는 공급원을 받지 않는다.
        mediaControls = cancel.isCancelled() ? null : source;
    }

    /** Object URL scope shared with the document script host. / 문서 스크립트 호스트와 공유하는 객체 URL 범위. */
    private volatile BlobUrlStore.Scope blobUrls;

    /**
     * Assigns the document's scope before fetching subresources.
     * <p>
     * 하위 리소스를 가져오기 전에 문서 범위를 지정한다.
     *
     * @param scope document scope / 문서 범위
     */
    void setBlobUrlScope(BlobUrlStore.Scope scope) {
        blobUrls = scope;
    }

    /**
     * Returns the state that the control bar of an audio element shows, or null if the script host has none.
     * <p>오디오 요소의 컨트롤 막대가 보여 주는 상태를 반환한다. 스크립트 호스트에 없으면 null.
     * @param media the audio element / 오디오 요소
     * @return the snapshot or null / 스냅샷 또는 null
     */
    public org.duckdns.hjow.swingwebpanel.render.MediaControlState getMediaControls(org.duckdns.hjow.swingwebpanel.dom.Element media) {
        org.duckdns.hjow.swingwebpanel.render.MediaControlSource source = mediaControls;
        org.duckdns.hjow.swingwebpanel.render.MediaControlState state = source == null ? null : source.getMediaControls(media);
        if (context.standaloneMedia != null) {
            return (state == null ? org.duckdns.hjow.swingwebpanel.render.MediaControlState.IDLE : state).withDownload();
        }
        return state;
    }

    /** Checks whether the document's media host can show this video. / 문서 미디어 호스트가 영상을 표시할 수 있는지 확인한다. */
    public boolean isVideoAvailable(org.duckdns.hjow.swingwebpanel.dom.Element media) {
        org.duckdns.hjow.swingwebpanel.render.MediaControlSource source = mediaControls;
        return source instanceof org.duckdns.hjow.swingwebpanel.render.MediaControlSource.Video
                && ((org.duckdns.hjow.swingwebpanel.render.MediaControlSource.Video) source).isVideoAvailable(media);
    }

    /** Returns the current frame from the media host. / 미디어 호스트의 현재 화면을 반환한다. */
    public java.awt.image.BufferedImage getVideoFrame(org.duckdns.hjow.swingwebpanel.dom.Element media) {
        org.duckdns.hjow.swingwebpanel.render.MediaControlSource source = mediaControls;
        return source instanceof org.duckdns.hjow.swingwebpanel.render.MediaControlSource.Video
                ? ((org.duckdns.hjow.swingwebpanel.render.MediaControlSource.Video) source).getVideoFrame(media) : null;
    }

    /** Returns the media host's current caption snapshots. / 미디어 호스트의 현재 자막 스냅샷을 반환한다.
     * @param media the video element / 영상 요소
     * @return showing captions, or an empty list / 표시 자막. 없으면 빈 목록 */
    public java.util.List<org.duckdns.hjow.swingwebpanel.render.VttCaption> getVideoCaptions(org.duckdns.hjow.swingwebpanel.dom.Element media) {
        org.duckdns.hjow.swingwebpanel.render.MediaControlSource source = mediaControls;
        return source instanceof org.duckdns.hjow.swingwebpanel.render.MediaControlSource.VideoText
                ? ((org.duckdns.hjow.swingwebpanel.render.MediaControlSource.VideoText) source).getVideoCaptions(media)
                : java.util.Collections.<org.duckdns.hjow.swingwebpanel.render.VttCaption>emptyList();
    }

    /**
     * The frames of the page (the frame set of the document), or null for a page without frames.
     * <p>페이지의 프레임들(문서의 프레임 집합). 프레임이 없는 페이지는 null.
     */
    private volatile FrameSet frames;

    /**
     * Sets the source of the frame pictures that the renderer paints.
     * <p>렌더러가 그리는 프레임 그림의 공급원을 정한다.
     * @param source the source or null / 공급원 또는 null
     */
    void setFrameSource(FrameSet source) {
        // 이미 닫힌 리소스는 공급원을 받지 않는다.
        frames = cancel.isCancelled() ? null : source;
    }

    /**
     * Returns the picture of a frame element, or null if the page has no frame for it.
     * <p>프레임 요소의 그림을 반환한다. 페이지에 그 요소의 프레임이 없으면 null.
     * @param frameElement the iframe or frame element / iframe 또는 frame 요소
     * @param width width of the content box / 콘텐츠 상자의 너비
     * @param height height of the content box / 콘텐츠 상자의 높이
     * @return the picture or null / 그림 또는 null
     */
    public org.duckdns.hjow.swingwebpanel.render.FramePicture getFrame(org.duckdns.hjow.swingwebpanel.dom.Element frameElement, double width, double height) {
        org.duckdns.hjow.swingwebpanel.render.FrameSource source = frames;
        return source == null ? null : source.getFrame(frameElement, width, height);
    }

    /** Returns a frame print preview without changing its viewport. / 프레임의 뷰포트를 바꾸지 않고 인쇄 미리보기를 반환한다.
     * @param element the frame element / 프레임 요소
     * @param width content box width / 콘텐츠 상자 너비
     * @param height content box height / 콘텐츠 상자 높이
     * @return preview or null / 미리보기 또는 null */
    public org.duckdns.hjow.swingwebpanel.render.FramePicture getFrameForPrint(Element element, double width, double height) {
        FrameSet source = frames;
        return source == null ? null : source.getFrameForPrint(element, width, height);
    }

    /** Tests if a document has been installed on an object frame.
     * object 프레임에 문서가 설치됐는지 확인한다.
     * @param element object element / object 요소
     * @return true when the context has a document / 문맥에 문서가 있으면 true */
    public boolean hasObjectDocument(org.duckdns.hjow.swingwebpanel.dom.Element element) {
        FrameSet set = frames;
        FrameContext frame = set == null ? null : set.contextOf(element);
        return frame != null && frame.page() != null;
    }

    /**
     * Returns the current picture of a canvas, or null if the script host has none.
     * <p>캔버스의 현재 그림을 반환한다. 스크립트 호스트에 없으면 null.
     * @param canvas the canvas element / 캔버스 요소
     * @return an immutable snapshot or null / 불변 스냅샷 또는 null
     */
    public org.duckdns.hjow.swingwebpanel.media.image.DecodedImage getCanvasImage(org.duckdns.hjow.swingwebpanel.dom.Element canvas) {
        CanvasSource replacement = pdfCanvas;
        // 생성 PDF 화면은 문서의 JavaScript 캔버스와 독립적으로 그린다.
        if (replacement != null) {
            org.duckdns.hjow.swingwebpanel.media.image.DecodedImage raster = replacement.getCanvasImage(canvas);
            if (raster != null) {
                return raster;
            }
        }
        CanvasSource source = canvases;
        return source == null ? null : source.getCanvasImage(canvas);
    }

    /**
     * Returns the state of an image that was already requested, without starting a request (null if it never was).
     * <p>이미 요청한 이미지의 상태를 요청을 시작하지 않고 반환한다(요청한 적이 없으면 null).
     * @param absoluteUrl image address / 이미지 주소
     * @return the state or null / 상태 또는 null
     */
    synchronized ImageResource peekImage(String absoluteUrl) {
        return peekImage(absoluteUrl, null);
    }

    /**
     * Returns the state of an image in a CORS mode that was already requested, without starting a request (null if it never was).
     * <p>
     * 이미 요청한 CORS 모드 이미지의 상태를 요청을 시작하지 않고 반환한다(요청한 적이 없으면 null).
     *
     * @param absoluteUrl image address / 이미지 주소
     * @param cors        <code>anonymous</code>, <code>use-credentials</code> or null for a plain image / <code>anonymous</code>, <code>use-credentials</code>. 일반 이미지는 null
     * @return the state or null / 상태 또는 null
     */
    synchronized ImageResource peekImage(String absoluteUrl, String cors) {
        return peekImage(null, absoluteUrl, cors);
    }

    /** Looks up an element's already selected image for canvas use. / 캔버스에서 요소가 이미 선택한 이미지를 조회한다.
     * @param element image owner or null / 이미지 소유자 또는 null
     * @param absoluteUrl image address / 이미지 주소
     * @param cors CORS mode or null / CORS 모드 또는 null
     * @return selected image state or null / 선택한 이미지 상태 또는 null */
    synchronized ImageResource peekImage(Element element, String absoluteUrl, String cors) {
        String image = imageKey(absoluteUrl, cors);
        ResourceKey key = element == null ? new ResourceKey(image, activePolicy()) : selected.get(element);
        Entry known = key == null || !image.equals(key.resource) ? null : entries.get(key);
        return known == null ? null : known.image;
    }

    /** Preserves an unchanged selection and captures policy for a newly selected resource.
     * 변경되지 않은 선정을 보존하고 새로 선택한 리소스의 정책을 확보한다.
     * @param owner element, font face, or null / 요소, 글꼴 면 또는 null
     * @param resource request key / 요청 키
     * @return source policy for that selection / 해당 선정의 소스 정책 */
    private synchronized ContentSecurityPolicy select(Object owner, String resource) {
        if (owner == null || cancel.isCancelled()) {
            return activePolicy();
        }
        ResourceKey key = selected.get(owner);
        // URL 또는 요청 속성이 바뀌면 기존 리소스와 구분해 현재 정책을 확보한다.
        if (key == null || !resource.equals(key.resource)) {
            key = new ResourceKey(resource, activePolicy());
            selected.put(owner, key);
        }
        return key.policy;
    }

    /** Starts or finds the image of a resource-owning element. / 리소스를 소유한 요소의 이미지를 시작하거나 찾는다.
     * @param element image owner or null / 이미지 소유자 또는 null
     * @param url image address / 이미지 주소
     * @param cors CORS mode or null / CORS 모드 또는 null
     * @return shared resource entry / 공유 리소스 항목 */
    private Entry imageEntry(Element element, String url, String cors) {
        return entry(url, false, false, cors, null, null, null, false, select(element, imageKey(url, cors)));
    }

    /**
     * Returns the key of the entry of an image: an image of an element with a <code>crossorigin</code> attribute is a different resource from
     * the same address fetched without CORS (the request carries <code>Origin</code> and the response is checked), and the two modes of the
     * attribute differ in the cookies, so each combination has its own entry.
     * <p>
     * 이미지 항목의 키를 반환한다: <code>crossorigin</code> 속성이 있는 요소의 이미지는 CORS 없이 가져온 같은 주소와 다른 리소스이고(요청이 <code>Origin</code> 을 싣고
     * 응답을 검사한다) 속성의 두 모드는 쿠키가 다르므로 조합마다 항목이 따로 있다.
     *
     * @param url  the image address / 이미지 주소
     * @param cors the CORS mode or null / CORS 모드. 없으면 null
     * @return the key / 키
     */
    private static String imageKey(String url, String cors) {
        return cors == null ? "img:" + url : "imgc:" + cors + ":" + url;
    }

    /**
     * Returns a cheap state of an image in a CORS mode (the renderer asks this for an <code>img</code> element with a <code>crossorigin</code>
     * attribute), starting a fetch only on its first lookup.
     * <p>
     * CORS 모드 이미지의 상태를 값싸게 반환한다(렌더러가 <code>crossorigin</code> 속성이 있는 <code>img</code> 요소에 대해 묻는다). 첫 조회에만 가져오기를 시작한다.
     *
     * @param absoluteUrl image address / 이미지 주소
     * @param cors        <code>anonymous</code> or <code>use-credentials</code> / <code>anonymous</code> 또는 <code>use-credentials</code>
     * @return immutable state / 불변 상태
     */
    public ImageResource getImage(String absoluteUrl, String cors) {
        return imageEntry(null, absoluteUrl, cors).image;
    }

    /** Returns a renderable image from the element's selected request. / 요소가 선택한 요청에서 그릴 이미지를 반환한다.
     * @param element image owner / 이미지 소유자
     * @param absoluteUrl selected image address / 선택한 이미지 주소
     * @param cors selected CORS mode or null / 선택한 CORS 모드 또는 null
     * @return immutable image state / 불변 이미지 상태 */
    public ImageResource getImage(Element element, String absoluteUrl, String cors) {
        ImageSelection.Choice current = getImageChoice(element);
        // 인쇄 등 별도 환경에서 다른 주소를 조회해도 화면의 현재 리소스 연결은 유지한다.
        if (current != null && !current.getUrl().equals(absoluteUrl)) {
            return imageEntry(null, absoluteUrl, cors).image;
        }
        return imageEntry(element, absoluteUrl, cors).image;
    }

    /**
     * Returns a cheap image state, starting a fetch only on its first lookup.
     * <p>값싸게 이미지 상태를 반환하며 첫 조회에만 가져오기를 시작한다.
     * @param absoluteUrl image address / 이미지 주소
     * @return immutable state / 불변 상태
     */
    public ImageResource getImage(String absoluteUrl) {
        return getImage(absoluteUrl, null);
    }

    /** Looks up an image requested by an HTML object using that element's resource type rules.
     * HTML object가 요청한 이미지를 해당 요소의 리소스 타입 규칙으로 조회한다.
     * @param absoluteUrl address from the data attribute / data 속성의 주소
     * @param declaredType raw type attribute, or null / 원래 type 속성 또는 null
     * @param typeMustMatch whether the response must have the declared type / 선언한 타입과 응답이 일치해야 하는지 여부
     * @return pending or terminal image state / 대기 또는 최종 이미지 상태 */
    public ImageResource getObjectImage(String absoluteUrl, String declaredType, boolean typeMustMatch) {
        return getObjectImage(null, absoluteUrl, declaredType, typeMustMatch);
    }

    /** Reads the bitmap from the object element's current selection. / object 요소가 현재 선택한 비트맵을 읽는다.
     * @param element object owner / object 소유자
     * @param absoluteUrl absolute object address / 절대 object 주소
     * @param declaredType raw type attribute or null / 원래 type 속성 또는 null
     * @param typeMustMatch whether response metadata must match / 응답 메타데이터 일치 여부
     * @return pending or terminal image state / 대기 또는 최종 이미지 상태 */
    public ImageResource getObjectImage(Element element, String absoluteUrl, String declaredType, boolean typeMustMatch) {
        return objectEntry(element, absoluteUrl, declaredType, typeMustMatch).image;
    }

    /** Gets the document source from the same request used for a possible object image.
     * object 이미지 후보와 같은 요청에서 문서 원문을 얻는다.
     * @param element object owner / object 소유자
     * @param url absolute address / 절대 주소
     * @param declaredType raw type attribute or null / 원래 type 속성 또는 null
     * @param mustMatch whether metadata must match / 메타데이터 일치 필요 여부
     * @return markup source or null / 마크업 원문 또는 null */
    ObjectDocument getObjectDocument(Element element, String url, String declaredType, boolean mustMatch) {
        return objectEntry(element, url, declaredType, mustMatch).objectDocument;
    }

    /** Gets a document resource for callers without a selecting element. / 선택 요소가 없는 호출자를 위해 문서 리소스를 얻는다.
     * @param url absolute address / 절대 주소
     * @param declaredType raw type attribute or null / 원래 type 속성 또는 null
     * @param mustMatch whether metadata must match / 메타데이터 일치 필요 여부
     * @return markup source or null / 마크업 원문 또는 null */
    ObjectDocument getObjectDocument(String url, String declaredType, boolean mustMatch) {
        return getObjectDocument(null, url, declaredType, mustMatch);
    }

    /** Finds or starts an object request with normalized type attributes.
     * 정규화한 타입 속성으로 object 요청을 찾거나 시작한다.
     * @param element object owner or null / object 소유자 또는 null
     * @param url absolute address / 절대 주소
     * @param declaredType raw type attribute or null / 원래 type 속성 또는 null
     * @param mustMatch whether metadata must match / 메타데이터 일치 필요 여부
     * @return the shared page resource entry / 페이지의 공유 리소스 항목 */
    private Entry objectEntry(Element element, String url, String declaredType, boolean mustMatch) {
        String mime = objectMime(declaredType);
        ContentSecurityPolicy policy = select(element, objectKey(url, mime, mustMatch));
        return entry(url, false, false, null, null, null, mime, mustMatch, policy);
    }

    /** Captures an object declaration before deferred layout selects its representation.
     * 지연 배치가 표현을 선택하기 전에 object 선언을 확보한다.
     * @param element object owner / object 소유자
     * @param url resolved data address or null / 해석한 data 주소 또는 null */
    synchronized void prepareObject(Element element, String url) {
        if (url == null) {
            selected.remove(element);
        } else {
            select(element, objectKey(url, objectMime(element.getAttribute("type")), element.hasAttribute("typemustmatch")));
        }
    }

    /** Prepares a parser image selection without blocking or starting layout. / 배치를 시작하거나 막지 않고 파서의 이미지 선정을 준비한다.
     * @param element image owner / 이미지 소유자
     * @param url resolved image address / 해석한 이미지 주소
     * @param cors CORS mode or null / CORS 모드 또는 null */
    void prepareImage(Element element, String url, String cors) {
        select(element, imageKey(url, cors));
    }

    /** Drops a selection whose element has no image source. / 이미지 소스가 없는 요소의 선정을 지운다.
     * @param element image owner / 이미지 소유자 */
    synchronized void clearImageSelection(Element element) {
        selected.remove(element);
        imageChoices.remove(element);
    }

    /** Publishes the choice used by the renderer. / 렌더러에서 사용할 선택을 게시한다.
     * @param element image owner / 이미지 소유자
     * @param choice current choice or null / 현재 선택 또는 null */
    synchronized void selectImageChoice(Element element, ImageSelection.Choice choice) {
        if (choice == null) {
            imageChoices.remove(element);
        } else if (!cancel.isCancelled()) {
            imageChoices.put(element, choice);
        }
    }

    /** Reads the active responsive choice. / 현재 반응형 이미지 선택을 읽는다.
     * @param element image owner / 이미지 소유자
     * @return current choice or null / 현재 선택 또는 null */
    public synchronized ImageSelection.Choice getImageChoice(Element element) {
        return imageChoices.get(element);
    }

    /** Normalizes the declared MIME type of an object. / object의 선언 MIME 타입을 정규화한다.
     * @param declaredType raw type attribute or null / 원래 type 속성 또는 null
     * @return normalized MIME type / 정규화한 MIME 타입 */
    private static String objectMime(String declaredType) {
        String mime = ContentType.parse(declaredType).getMime();
        // 잘못 선언한 타입은 선언이 없는 경우와 달리 누락된 응답 타입을 추정하지 않는다.
        if (declaredType != null && mime.length() == 0) {
            mime = ContentClassifier.OCTET_STREAM;
        }
        return mime;
    }

    /** Creates the key for an object's declared resource. / object에서 선언한 리소스의 키를 만든다.
     * @param url absolute address / 절대 주소
     * @param mime normalized MIME type / 정규화한 MIME 타입
     * @param mustMatch whether MIME metadata must match / MIME 메타데이터 일치 여부
     * @return request settings key / 요청 설정 키 */
    private static String objectKey(String url, String mime, boolean mustMatch) {
        return "object:" + mustMatch + "\n" + mime + "\n" + url;
    }

    /**
     * Reports the still-unconnected audio player explicitly; it never pretends that an address can be played.
     * <p>아직 연결하지 않은 오디오 재생기를 명시적으로 보고하며 재생 가능하다고 표시하지 않는다.
     * @param absoluteUrl audio address / 오디오 주소
     * @return unsupported state until P18 audio integration / P18 오디오 연결 전까지 미지원 상태
     */
    public ImageResource getMedia(String absoluteUrl) {
        synchronized (this) {
            ImageResource known = mediaStates.get(absoluteUrl);
            return known == null ? ImageResource.PENDING : known;
        }
    }

    /**
     * Records what a media element found out about a resource and asks the document queue to draw again: the renderer then shows the control
     * bar of a resource that can be played, and the unsupported URL with the alternative text for one that cannot.
     * <p>
     * 미디어 요소가 리소스에 대해 알아낸 것을 기록하고 문서 큐에 다시 그리게 한다: 그러면 렌더러는 재생할 수 있는 리소스에는 컨트롤 막대를, 그럴 수
     * 없는 리소스에는 미지원 URL 과 대체 텍스트를 보여 준다.
     *
     * @param absoluteUrl the absolute URL / 절대 URL
     * @param error       null if it can be played, else the reason / 재생할 수 있으면 null, 아니면 이유
     */
    void mediaState(String absoluteUrl, String error) {
        synchronized (this) {
            if (cancel.isCancelled()) {
                return;
            }
            mediaStates.put(absoluteUrl, error == null ? ImageResource.AVAILABLE : ImageResource.failed(error));
        }
        listener.resourceChanged(false);
    }

    /**
     * Returns an available stylesheet, or reports pending/failure without blocking the document queue. A terminal result
     * triggers another collection, including imports discovered in newly available sheets.
     * <p>사용 가능한 시트를 반환하거나 문서 큐를 막지 않고 대기·실패를 알린다. 최종 결과는 새 시트 안의 import까지 다시 수집하게 한다.
     * @param absoluteUrl stylesheet address / 스타일시트 주소
     * @return loaded stylesheet / 읽은 스타일시트
     * @throws IOException while pending or on failure / 대기 또는 실패 시
     */
    public LoadedStyleSheet load(String absoluteUrl) throws IOException {
        return loadStyleSheet(absoluteUrl, null, null, null, activePolicy());
    }

    /** Returns a stylesheet using the owner link's CORS settings. / 소유 링크의 CORS 설정으로 스타일시트를 반환한다.
     * @param absoluteUrl stylesheet address / 스타일시트 주소
     * @param cors CORS mode or null / CORS 모드 또는 null
     * @param integrity stylesheet integrity metadata / 스타일시트 무결성 메타데이터
     * @param nonce the owning link's CSP nonce / 소유 링크의 CSP nonce
     * @param policy the captured source policy / 확보한 소스 정책
     * @return loaded stylesheet / 읽은 스타일시트
     * @throws IOException while pending or on failure / 대기 또는 실패 시 */
    LoadedStyleSheet loadStyleSheet(String absoluteUrl, String cors, String integrity, String nonce, ContentSecurityPolicy policy) throws IOException {
        Entry state = entry(absoluteUrl, true, false, cors, integrity, nonce, null, false, policy);
        LoadedStyleSheet sheet = state.sheet;
        if (sheet != null) {
            return sheet;
        }
        throw new IOException(state.error == null ? "Stylesheet pending: " + absoluteUrl : state.error);
    }

    /**
     * Waits for one parser-blocking stylesheet on the loader thread. Disabling JS cancels only this wait; retiring the
     * page cancels its network resource as well. The EDT and confirmed document rendering never use this method.
     * <p>로더 스레드에서 파서를 막는 스타일시트 하나를 기다린다. JS 비활성화는 이 대기만 취소하며 페이지 폐기는 네트워크 리소스도 취소한다.
     * EDT와 확정 뒤 문서 렌더링은 이 메서드를 사용하지 않는다.
     * @param absoluteUrl stylesheet address / 스타일시트 주소
     * @param cors CORS mode inherited from the link, or null / 링크에서 가져온 CORS 모드 또는 null
     * @param integrity integrity metadata from the stylesheet link / 스타일시트 링크의 무결성 메타데이터
     * @param nonce the stylesheet link's CSP nonce / 스타일시트 링크의 CSP nonce
     * @param waiter script cancellation token / 스크립트 취소 토큰
     * @param policy the captured source policy / 확보한 소스 정책
     * @return completed stylesheet / 완료된 스타일시트
     * @throws IOException on failure, cancellation or interruption / 실패·취소·인터럽트 시
     */
    synchronized LoadedStyleSheet awaitStyleSheet(String absoluteUrl, String cors, String integrity, String nonce, CancelToken waiter,
            ContentSecurityPolicy policy) throws IOException {
        Entry state = entry(absoluteUrl, true, false, cors, integrity, nonce, null, false, policy);
        // CSS 완료 또는 페이지/스크립트 취소까지 기다리되 취소 토큰은 짧은 간격으로 다시 확인한다.
        while (state.sheet == null && state.error == null && !cancel.isCancelled() && !waiter.isCancelled()) {
            try {
                wait(25);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Stylesheet wait interrupted");
            }
        }
        cancel.throwIfCancelled();
        waiter.throwIfCancelled();
        if (state.sheet != null) {
            return state.sheet;
        }
        throw new IOException(state.error);
    }

    /** Reserves one resource worker for a matching load, including an object's type mode.
     * object의 타입 모드를 포함해 일치하는 로드에 리소스 작업자 하나를 예약한다.
     * @param url resource address / 리소스 주소
     * @param stylesheet stylesheet destination flag / 스타일시트 목적 표시
     * @param font font destination flag / 글꼴 목적 표시
     * @param cors origin mode or null / 오리진 모드 또는 null
     * @param integrity stylesheet integrity metadata / 스타일시트 무결성 메타데이터
     * @param nonce stylesheet nonce / 스타일시트 nonce
     * @param objectType object type, empty for missing type, null for other destinations / object 타입. 속성이 없으면 빈 문자열이고 다른 목적이면 null
     * @param typeMustMatch whether the object type must match / object 타입이 일치해야 하는지 여부
     * @param policy the captured source policy / 확보한 소스 정책
     * @return a resource entry / 리소스 항목 */
    private synchronized Entry entry(final String url, final boolean stylesheet, final boolean font, String cors, String integrity, String nonce,
            String objectType, boolean typeMustMatch, ContentSecurityPolicy policy) {
        String key;
        if (objectType != null) {
            // 같은 주소를 img로 가져왔더라도 object의 정책과 타입 판정은 별도로 적용한다.
            key = objectKey(url, objectType, typeMustMatch);
        } else {
            key = font ? fontKey(url) : stylesheet ? sheetKey(url, cors, integrity, nonce, policy) : imageKey(url, cors);
        }
        ResourceKey requestKey = new ResourceKey(key, policy);
        Entry state = entries.get(requestKey);
        if (state != null) {
            return state;
        }
        state = new Entry(policy);
        // crossorigin 속성이 있는 이미지와 스타일시트는 모드를 보관한다.
        if (!font) {
            state.cors = cors;
        }
        state.integrity = integrity;
        state.nonce = nonce;
        state.objectType = objectType;
        state.typeMustMatch = typeMustMatch;
        if (cancel.isCancelled() || url == null || entries.size() >= MAX_ENTRIES) {
            state.fail("Resource cancelled or page resource limit exceeded");
            return state;
        }
        entries.put(requestKey, state);
        final Entry pending = state;
        state.fetchStart = System.currentTimeMillis();
        try {
            workers.execute(new Runnable() {
                /** Fetches and decodes on a worker, never on the EDT or document queue. / EDT나 문서 큐 대신 작업자에서 가져오고 디코딩한다. */
                public void run() {
                    fetch(url, stylesheet, font, pending);
                }
            });
            // 작업자가 받아들여진 가져오기만 진행 중인 리소스로 센다. 이 메서드는 모니터를 잡고 있으므로 끝난 수가 먼저 늘지 않는다.
            started++;
        } catch (RejectedExecutionException e) {
            state.fail("Resource worker queue is full or closed");
        }
        return state;
    }

    /** Builds a stylesheet cache key with normalized integrity metadata. / 정규화한 무결성 메타데이터로 스타일시트 캐시 키를 만든다.
     * @param url stylesheet address / 스타일시트 주소
     * @param cors stylesheet mode / 스타일시트 모드
     * @param integrity stylesheet integrity / 스타일시트 무결성
     * @param nonce stylesheet CSP nonce / 스타일시트 CSP nonce
     * @param policy captured source policy / 확보한 소스 정책
     * @return stable key / 안정된 키 */
    private String sheetKey(String url, String cors, String integrity, String nonce, ContentSecurityPolicy policy) {
        return "css:" + cors + ":" + url + "\n" + SubresourceIntegrity.parse(integrity).identifier()
                + (policy == null || nonce == null || nonce.length() == 0 ? "" : "\n" + nonce);
    }

    /**
     * Fetches and decodes one resource, publishing a terminal state only while the page is alive.
     * <p>리소스 하나를 가져와 디코딩하고 페이지가 살아 있을 때만 최종 상태를 게시한다.
     * @param url resource URL / 리소스 URL
     * @param stylesheet stylesheet flag / 스타일시트 표시
     * @param font web font flag (P10-05) / 웹 글꼴 표시(P10-05)
     * @param target reserved state / 예약된 상태
     */
    private void fetch(String url, boolean stylesheet, boolean font, Entry target) {
        if (cancel.isCancelled()) {
            return;
        }
        final Thread worker = Thread.currentThread();
        CancelToken.Hook interrupt = new CancelToken.Hook() {
            /** Interrupts a decoder owned by this page. / 이 페이지의 디코더를 인터럽트한다. */
            public void onCancel() {
                worker.interrupt();
            }
        };
        cancel.addHook(interrupt);
        try {
            // 교차 오리진 웹 글꼴은 CORS 모드로 가져온다(CSS Fonts 4 4.3: 요청이 Origin 을 싣고 응답이 문서의 오리진을 허용해야 한다). 클래스패스 페이지는 클래스패스 글꼴만 읽는다.
            boolean crossOriginFont = font && !fontAllowed(url);
            if (crossOriginFont && pageUrl != null && pageUrl.startsWith("classpath:")) {
                throw new IOException("web fonts of a class path page must come from the class path: " + url);
            }
            String cors = target.cors;
            ResourceRequest request;
            if (target.objectType != null) {
                // object는 이미지로 끝나더라도 요청 시에는 object-src 검사를 따른다.
                request = pageRequest(url, RequestPurpose.OBJECT, target.policy).setBlobUrlEntry(context.documentMedia);
            } else if (font) {
                request = fontRequest(url, "anonymous", target.policy);
            } else if (stylesheet) {
                request = stylesheetRequest(url, cors, target.policy).setIntegrity(target.integrity).setCspMetadata(target.nonce, false);
            } else {
                request = imageRequest(url, cors, target.policy);
            }
            ResourceResponse response = consumePreload(request, true);
            if (response == null) {
                response = fetcher.fetch(request);
            }
            if (response.isError()) {
                throw new IOException(response.getStatus() + " " + response.getFailureMessage());
            }
            cancel.throwIfCancelled();
            // CORS 모드 이미지와 스타일시트는 응답이 이 문서의 오리진을 허용해야 한다.
            if (cors != null && !corsGranted(response, "use-credentials".equals(cors))) {
                throw new IOException("CORS: " + response.getFinalUrl() + " does not allow the origin of this document");
            }
            // 교차 오리진 글꼴은 응답이 문서의 오리진을 허용해야 쓸 수 있다(아니면 글꼴은 적재되지 않고 다음 패밀리를 쓴다).
            if (crossOriginFont && !corsGranted(response, false)) {
                throw new IOException("CORS: the font at " + response.getFinalUrl() + " does not allow the origin of this document");
            }
            LoadedStyleSheet sheet = null;
            ImageResource image = null;
            ObjectDocument document = null;
            long size;
            if (font) {
                // 웹 글꼴은 바이트만 보관한다(디코딩은 레이아웃이 글꼴을 쓸 때 WebFontSet 이 한다).
                byte[] bytes = response.getBody();
                if (bytes.length > MAX_FONT_BYTES) {
                    throw new IOException("web font is larger than the limit of " + MAX_FONT_BYTES + " bytes");
                }
                target.fetchDone = System.currentTimeMillis();
                target.bytes = bytes;
                size = bytes.length;
            } else if (stylesheet) {
                if (!SubresourceIntegrity.parse(target.integrity).matchesResponse(response, Origin.of(pageUrl), cors != null)) {
                    throw new IOException("stylesheet integrity verification failed: " + response.getFinalUrl());
                }
                String text = StyleSheetDecoder.decode(response.getBody(), response.getCharset(), "UTF-8");
                sheet = new LoadedStyleSheet(text, response.getFinalUrl(), response.getBlobUrlEntry() != null);
                size = (long) text.length() * 2;
            } else {
                byte[] body = response.getBody();
                String mime = target.objectType == null ? response.getMimeType()
                        : objectResourceType(response.getHeader("Content-Type"), body, target.objectType, target.typeMustMatch);
                // 문서 응답은 비트맵과 같은 요청에서 선택하며, 다운로드 응답은 하위 페이지로 실행하지 않는다.
                if (target.objectType != null && ("text/html".equals(mime) || "application/xhtml+xml".equals(mime) || "image/svg+xml".equals(mime))) {
                    if (response.isAttachment() || response.getStatus() == 204 || response.getStatus() == 205) {
                        throw new IOException("Object response cannot be rendered as a document");
                    }
                    PageSnapshot source = NetworkPageLoader.objectDocument(url, response, mime);
                    if (response.getBlobUrlEntry() != null || FrameUrls.ABOUT_BLANK.equals(source.getUrl())) {
                        source = source.withContentSecurityPolicy(target.policy);
                    }
                    if (!"about:blank".equals(source.getUrl()) && context.crossOriginPolicy.getEmbedder() != CrossOriginPolicy.Embedder.UNSAFE_NONE
                            && source.getCrossOriginPolicy().getEmbedder() == CrossOriginPolicy.Embedder.UNSAFE_NONE) {
                        throw new IOException("Object document does not meet the parent's embedder policy");
                    }
                    document = new ObjectDocument(source, response.getBlobUrlEntry(), FrameEmbeddingPolicy.from(response));
                    image = ImageResource.failed("Object resource represents a document");
                    size = (long) source.getContent().length() * 2;
                } else {
                    if (target.objectType != null && (!mime.startsWith("image/") || mime.endsWith("+xml"))) {
                        throw new IOException("Object resource type is unsupported");
                    }
                    String finalUrl = response.getFinalUrl();
                    String fragment = finalUrl == null ? null : UrlUtil.getFragment(finalUrl);
                    if (fragment == null) {
                        // 응답 URL에 조각이 없으면 요청 이미지 주소에 지정한 뷰를 사용한다.
                        fragment = UrlUtil.getFragment(url);
                    }
                    DecodedImage decoded = ImageDecoders.decode(body, mime, IMAGE_LIMITS,
                            fragment == null ? null : UrlUtil.percentDecode(fragment));
                    image = ImageResource.loaded(decoded, response.getFinalUrl(), response.getHeader("Access-Control-Allow-Origin"),
                            response.getHeader("Access-Control-Allow-Credentials"));
                    size = (long) decoded.getWidth() * decoded.getHeight() * decoded.getFrames().size() * 4;
                }
            }
            synchronized (this) {
                if (cancel.isCancelled()) {
                    return;
                }
                // 페이지 전체 보관 한도를 넘는 결과는 화면에 설치하기 전에 거부한다.
                if (size > MAX_RETAINED_BYTES - retainedBytes) {
                    throw new IOException("Decoded page resource limit exceeded");
                }
                retainedBytes += size;
                target.sheet = sheet;
                target.objectDocument = document;
                if (image != null) {
                    target.image = image;
                }
            }
        } catch (Exception e) {
            target.fail(String.valueOf(e));
        } finally {
            cancel.removeHook(interrupt);
            FrameSet set = frames;
            // 최상위 load가 리소스를 완료로 보기 전에 문서 큐에서 object 응답을 처리하도록 예약한다.
            if (target.objectType != null && set != null && !cancel.isCancelled()) {
                set.objectResponseReady();
            }
            synchronized (this) {
                // 성공이든 실패든 이 가져오기는 끝난 것으로 센다. 실패한 리소스 하나가 로딩 완료를 영원히 막지 않는다.
                // close() 가 이미 모두 끝난 것으로 센 뒤에 인터럽트된 작업자가 다시 세어 시작한 수를 넘지 않게 한다.
                if (finished < started) {
                    finished++;
                }
                notifyAll();
            }
        }
        if (!cancel.isCancelled()) {
            notifyWaiters(target);
            listener.resourceChanged(stylesheet && !font);
        }
    }

    /** Determines an object response's type under the HTML type rules.
     * HTML의 타입 규칙에 따라 object 응답에 맞는 유형을 정한다.
     * @param contentType raw response header / 원래 응답 헤더
     * @param body response body / 응답 본문
     * @param declared normalized type attribute / 정규화한 type 속성
     * @param mustMatch whether the declared type must match the response metadata / 선언한 타입이 응답 메타데이터와 일치해야 하는지 여부
     * @return selected MIME type / 선택한 MIME 타입
     * @throws IOException if required response metadata does not match / 필수 응답 메타데이터가 일치하지 않으면 */
    private static String objectResourceType(String contentType, byte[] body, String declared, boolean mustMatch) throws IOException {
        String supplied = ContentType.parse(contentType).getMime();
        // 필수 일치는 바이트로 추정한 타입을 사용하지 않고 실제 응답 메타데이터와 비교한다.
        if (mustMatch && (declared.length() == 0 || !declared.equals(supplied))) {
            throw new IOException("Object type does not match the response Content-Type");
        }
        String actual = supplied;
        if (supplied.length() == 0) {
            actual = declared.length() == 0 ? ContentClassifier.sniff(body) : declared;
        } else if (declared.startsWith("image/") && !declared.endsWith("+xml")) {
            // 이진 응답의 작성자 힌트는 이미지 처리에만 사용한다.
            String sniffed = "text/plain".equals(supplied) ? ContentClassifier.sniff(body) : supplied;
            if (ContentClassifier.OCTET_STREAM.equals(sniffed) || "text/plain".equals(supplied) && sniffed.startsWith("image/")) {
                actual = declared;
            }
        }
        return actual;
    }

    /** Builds a resource request with the settings shared by preloads and consumers. / 선행 요청과 리소스 소비에 공통으로 적용할 설정으로 요청을 만든다.
     * @param url absolute resource address / 절대 리소스 주소
     * @param purpose fetch destination and mode / 요청 목적 및 모드
     * @return configured request / 설정한 요청 */
    private ResourceRequest pageRequest(String url, RequestPurpose purpose) {
        return pageRequest(url, purpose, activePolicy());
    }

    /** Builds a resource request with the CSP captured when it was selected. / 리소스 선정 시 확보한 CSP로 요청을 구성한다.
     * @param url absolute resource address / 절대 리소스 주소
     * @param purpose fetch destination and mode / 요청 목적 및 모드
     * @param policy captured policy or null / 확보한 정책 또는 null
     * @return configured request / 설정한 요청 */
    private ResourceRequest pageRequest(String url, RequestPurpose purpose, ContentSecurityPolicy policy) {
        return new ResourceRequest(url).setUserAgent(context.userAgent).setExtraHeaders(context.headers())
                .setCookies(cookies).setCancelToken(cancel).setReferrer(pageUrl).setInitiator(Origin.of(pageUrl))
                .setRequestDocument(context.requestDocument)
                .setTimingListener(timings)
                .setBlobUrlScope(blobUrls).setEmbedderPolicy(context.crossOriginPolicy.getEmbedder()).setPurpose(purpose)
                .setContentSecurityPolicy(policy)
                .setCspViolationListener(policy == null ? null : cspViolations)
                .setCacheMode(context.force ? ResourceRequest.CacheMode.FORCE_RELOAD : ResourceRequest.CacheMode.DEFAULT);
    }

    /** Builds an image request with the exact credentials mode normal image loads use. / 일반 이미지와 같은 자격 증명 모드로 요청을 만든다.
     * @param url absolute image address / 절대 이미지 주소
     * @param cors CORS settings attribute state or null / CORS 설정 속성 상태 또는 null
     * @return configured request / 설정한 요청 */
    ResourceRequest imageRequest(String url, String cors) {
        return imageRequest(url, cors, activePolicy());
    }

    /** Builds an image request with the selected policy and credentials. / 선정한 정책과 자격 증명으로 이미지 요청을 만든다.
     * @param url absolute image address / 절대 이미지 주소
     * @param cors CORS mode or null / CORS 모드 또는 null
     * @param policy selected source policy / 선정한 소스 정책
     * @return configured request / 설정한 요청 */
    private ResourceRequest imageRequest(String url, String cors, ContentSecurityPolicy policy) {
        ResourceRequest request = pageRequest(url, cors == null ? RequestPurpose.IMAGE : RequestPurpose.IMAGE_CORS, policy)
                .setBlobUrlEntry(context.documentMedia);
        return request.setSameOriginCredentialsOnly(cors != null && !"use-credentials".equals(cors));
    }

    /** Builds a stylesheet request for a preload or its consumer. / 선행 스타일시트 또는 소비자의 요청을 만든다.
     * @param url absolute stylesheet address / 스타일시트 절대 주소
     * @param cors CORS attribute state or null / CORS 속성 상태 또는 null
     * @return configured request / 설정한 요청 */
    ResourceRequest stylesheetRequest(String url, String cors) {
        return stylesheetRequest(url, cors, activePolicy());
    }

    /** Builds a stylesheet request with the captured source policy. / 확보한 소스 정책과 함께 스타일시트 요청을 만든다.
     * @param url absolute stylesheet address / 절대 스타일시트 주소
     * @param cors CORS mode or null / CORS 모드 또는 null
     * @param policy captured source policy / 확보한 소스 정책
     * @return configured request / 설정한 요청 */
    private ResourceRequest stylesheetRequest(String url, String cors, ContentSecurityPolicy policy) {
        return pageRequest(url, cors == null ? RequestPurpose.STYLESHEET : RequestPurpose.STYLESHEET_CORS, policy)
                .setSameOriginCredentialsOnly(cors != null && !"use-credentials".equals(cors));
    }

    /** Builds a font preload or CSS Fonts request. CSS font consumers always pass anonymous. / 글꼴 선행 또는 CSS Fonts 요청을 만든다. CSS 글꼴 소비자는 항상 anonymous를 쓴다.
     * @param url absolute font address / 글꼴 절대 주소
     * @param cors CORS settings attribute state or null / CORS 설정 속성 상태 또는 null
     * @return configured request / 설정한 요청 */
    ResourceRequest fontRequest(String url, String cors) {
        return fontRequest(url, cors, activePolicy());
    }

    /** Builds a font request with the captured source policy. / 확보한 소스 정책으로 글꼴 요청을 만든다.
     * @param url absolute font address / 절대 글꼴 주소
     * @param cors CORS state or null / CORS 상태 또는 null
     * @param policy captured source policy / 확보한 소스 정책
     * @return configured request / 설정한 요청 */
    private ResourceRequest fontRequest(String url, String cors, ContentSecurityPolicy policy) {
        return pageRequest(url, cors == null ? RequestPurpose.FONT_NO_CORS : RequestPurpose.FONT, policy)
                .setSameOriginCredentialsOnly(cors != null && !"use-credentials".equals(cors));
    }

    /** Builds a script destination preload without evaluating the response. / 응답을 실행하지 않고 스크립트 목적의 선행 요청을 만든다.
     * @param url absolute script address / 스크립트 절대 주소
     * @param cors CORS mode or null / CORS 모드 또는 null
     * @return configured request / 설정한 요청 */
    ResourceRequest scriptPreloadRequest(String url, String cors) {
        return pageRequest(url, cors == null ? RequestPurpose.SCRIPT : RequestPurpose.SCRIPT_CORS)
                .setSameOriginCredentialsOnly(cors != null && !"use-credentials".equals(cors));
    }

    /** Builds an empty-destination Fetch or text track preload. / 빈 목적의 Fetch 또는 텍스트 트랙 선행 요청을 만든다.
     * @param url absolute resource address / 리소스 절대 주소
     * @param track true for a text track destination / 텍스트 트랙 목적이면 true
     * @param cors CORS attribute state or null / CORS 속성 상태 또는 null
     * @return configured request / 설정한 요청 */
    ResourceRequest webPreloadRequest(String url, boolean track, String cors) {
        RequestPurpose purpose = track ? (cors == null ? RequestPurpose.TRACK : RequestPurpose.TRACK_CORS)
                : (cors == null ? RequestPurpose.OTHER : RequestPurpose.XHR);
        return pageRequest(url, purpose)
                .setSameOriginCredentialsOnly(cors != null && !"use-credentials".equals(cors));
    }

    /** Returns an exact document preload match if present. / 정확히 일치하는 문서 선행 응답이 있으면 반환한다.
     * @param request consuming request / 소비 요청
     * @param startPending whether the resource worker should start a queued fetch / 리소스 작업자가 큐의 요청을 직접 시작해야 하는지 여부
     * @return response or null / 응답 또는 null
     * @throws IOException if awaiting the request fails / 요청 대기가 실패하면 */
    ResourceResponse consumePreload(ResourceRequest request, boolean startPending) throws IOException {
        ContentSecurityPolicy policy = request.getContentSecurityPolicy();
        // 대상이 명시적으로 거부되면 선행 응답을 기다리거나 소비하지 않는다.
        if (policy != null && !policy.permits(request, request.getUrl(), false)) {
            request.checkCspAddress(request.getUrl(), false);
            return ResourceResponse.failure(request.getUrl(), FailureKind.BLOCKED_CONTENT_SECURITY_POLICY, "Blocked by Content Security Policy");
        }
        ResourceResponse response = preloads.consume(request, startPending);
        // 앞선 정책의 리디렉션 거부는 실제 소비 요청에 적용될 정책으로 다시 판정할 수 있게 한다.
        if (response == null || response.getFailureKind() == FailureKind.BLOCKED_CONTENT_SECURITY_POLICY) {
            return null;
        }
        return policy == null ? response : policy.checkResponse(request, response);
    }

    /** Starts a typed preload without registering it as a required resource. / 필수 리소스로 등록하지 않고 목적이 있는 선행 요청을 시작한다.
     * @param request prepared request / 준비한 요청
     * @param waiter completion receiver / 완료 받는 쪽
     * @return true if scheduled / 제출되었으면 true */
    boolean preload(final ResourceRequest request, PagePreloadCache.Completion waiter) {
        return preloads.start(request, new Callable<ResourceResponse>() {
            /** Fetches a response using the same transport as its consumer. / 소비자와 같은 전송 경로로 응답을 가져온다.
             * @return fetched response / 가져온 응답 */
            public ResourceResponse call() {
                ResourceResponse response = fetcher.fetch(request);
                if (response.getFailureKind() != FailureKind.NONE) {
                    return response;
                }
                boolean cors = OriginPolicy.requiresCors(request.getPurpose());
                if (cors && !corsGranted(response, !request.isSameOriginCredentialsOnly())) {
                    return ResourceResponse.failure(request.getUrl(), FailureKind.CORS, "Preload response did not grant CORS access");
                }
                SubresourceIntegrity integrity = SubresourceIntegrity.parse(request.getIntegrity());
                // 불투명 응답은 해시의 입력으로 쓸 수 없다. 거부 결과도 소비할 때까지 보관한다.
                if (!integrity.matchesResponse(response, Origin.of(pageUrl), cors)) {
                    return ResourceResponse.failure(request.getUrl(), FailureKind.INTEGRITY, "Preload response failed integrity verification");
                }
                return response;
            }
        }, waiter);
    }

    /**
     * Tells whether the response of a CORS-mode image grants access to this document: a same-origin response always does; a cross-origin one
     * must name the origin of the document in <code>Access-Control-Allow-Origin</code> (or <code>*</code> without credentials) and, with
     * credentials, answer <code>Access-Control-Allow-Credentials: true</code>. A document with an opaque origin (a page made with
     * <code>setContent</code>) sends <code>Origin: null</code> and is granted by <code>*</code> (without credentials) and by <code>null</code>.
     * <p>
     * CORS 모드 이미지의 응답이 이 문서에 접근을 허용하는지 알려 준다: 같은 오리진의 응답은 늘 허용하고, 교차 오리진 응답은 <code>Access-Control-Allow-Origin</code> 에
     * 문서의 오리진(자격 증명이 없으면 <code>*</code> 도)을 적어야 하며 자격 증명이 있으면 <code>Access-Control-Allow-Credentials: true</code> 로 답해야 한다.
     * 불투명 오리진 문서(<code>setContent</code> 로 만든 페이지)는 <code>Origin: null</code> 을 보내며 <code>*</code>(자격 증명 없이)와 <code>null</code> 로 허용된다.
     *
     * @param response    the response / 응답
     * @param credentials true for <code>use-credentials</code> / <code>use-credentials</code> 이면 true
     * @return true if the image may be used and read / 이미지를 쓰고 읽어도 되면 true
     */
    private boolean corsGranted(ResourceResponse response, boolean credentials) {
        if (response.getBlobUrlEntry() != null) {
            return true;
        }
        Origin page = Origin.of(pageUrl);
        Origin from = Origin.of(response.getFinalUrl());
        if (from.isDataDocument() || (!page.isOpaque() && page.isSameOrigin(from))) {
            return true;
        }
        return OriginPolicy.corsAllowsDocument(page, response.getHeader("Access-Control-Allow-Origin"), response.getHeader("Access-Control-Allow-Credentials"),
                credentials);
    }

    /**
     * Returns the bytes of a web font (P10-05): the request starts when the font is asked for the first time, the result is kept by the
     * page (the same cache, the same limits and the same headers as every other resource) and the page is laid out again when it
     * arrives.
     * <p>
     * 웹 글꼴의 바이트를 반환한다(P10-05): 글꼴을 처음 물을 때 요청이 시작되고, 결과는 페이지가 보관하며(다른 리소스와 같은 캐시, 한도, 헤더) 도착하면 페이지를 다시
     * 배치한다.
     *
     * @param face selecting font rule or null / 글꼴을 선택한 규칙 또는 null
     * @param absoluteUrl the font address / 글꼴 주소
     * @return the bytes, or null while the request runs / 바이트. 요청이 진행 중이면 null
     * @throws IOException if the request failed or is not allowed / 요청이 실패했거나 허용되지 않으면
     */
    byte[] fontBytes(FontFaceRule face, String absoluteUrl) throws IOException {
        Entry state = fontEntry(face, absoluteUrl);
        if (state.error != null) {
            throw new IOException(state.error);
        }
        return state.bytes;
    }

    /**
     * Returns when the request of a web font started and when its bytes arrived (<code>font-display</code> compares them with the block and swap periods).
     * <p>
     * 웹 글꼴 요청이 언제 시작되었고 바이트가 언제 도착했는지 반환한다(<code>font-display</code> 가 block 기간, swap 기간과 비교한다).
     *
     * @param face selecting font rule or null / 글꼴을 선택한 규칙 또는 null
     * @param absoluteUrl the font address / 글꼴 주소
     * @return {start, arrival} in ms of the system clock (arrival is 0 until the bytes are there) / 시스템 시계 ms 의 {시작, 도착}(도착은 바이트가 올 때까지 0)
     */
    long[] fontTimes(FontFaceRule face, String absoluteUrl) {
        Entry state = fontEntry(face, absoluteUrl);
        return new long[] { state.fetchStart, state.fetchDone };
    }

    /** Gets the pending or completed request for a particular face source. / 특정 글꼴 면 소스의 대기 중이거나 완료된 요청을 얻는다.
     * @param face selecting rule or null / 선택한 규칙 또는 null
     * @param url font URL / 글꼴 URL
     * @return shared resource entry / 공유 리소스 항목 */
    private Entry fontEntry(FontFaceRule face, String url) {
        return entry(url, false, true, null, null, null, null, false, select(face, fontKey(url)));
    }

    /** Identifies the URL of a font independently of other resource purposes. / 다른 리소스 목적과 구별해 글꼴 URL을 식별한다.
     * @param url font URL / 글꼴 URL
     * @return resource key without policy / 정책을 붙이기 전의 리소스 키 */
    private static String fontKey(String url) {
        return "font:" + url;
    }

    /**
     * Tells whether a web font may be read from an address: only from the origin of the page (or from the class path for a class path
     * page), because a cross-origin font needs a CORS permission that this layer cannot ask for yet.
     * <p>
     * 웹 글꼴을 주소에서 읽어도 되는지 알려 준다: 페이지의 오리진(클래스패스 페이지는 클래스패스)에서만. 교차 오리진 글꼴은 이 계층이 아직 요청할 수 없는 CORS 허용이 필요하기
     * 때문이다.
     *
     * @param url the font address / 글꼴 주소
     * @return true if allowed / 허용되면 true
     */
    private boolean fontAllowed(String url) {
        if ("blob".equals(UrlUtil.getScheme(url))) {
            BlobUrlStore.Scope scope = blobUrls;
            return scope != null && scope.resolve(url) != null;
        }
        if (pageUrl != null && pageUrl.startsWith("classpath:")) {
            return url.startsWith("classpath:");
        }
        return Origin.of(pageUrl).isSameOrigin(Origin.of(url));
    }

    /**
     * Starts the load of an image (or joins the load that exists) and tells the waiter when the state is final. The same cached entry is used
     * by the renderer, so an image that the script loader fetched is not fetched again for painting.
     * <p>
     * 이미지 로드를 시작하고(이미 있으면 거기에 합류하고) 상태가 확정되면 기다리는 쪽에 알린다. 렌더러가 같은 캐시 항목을 쓰므로 스크립트 로더가
     * 가져온 이미지는 그리기를 위해 다시 가져오지 않는다.
     *
     * @param absoluteUrl the absolute URL / 절대 URL
     * @param waiter      the receiver / 받는 쪽
     */
    void requestImage(String absoluteUrl, ImageWaiter waiter) {
        requestImage(absoluteUrl, null, waiter);
    }

    /**
     * Starts the load of an image of an element that may have a <code>crossorigin</code> attribute. With a CORS mode the image is fetched in
     * CORS mode (it has an entry of its own, see {@link #imageKey}): a cross-origin response that does not grant access to this document ends
     * in an error state, so the <code>error</code> event fires and a canvas never receives its pixels; a granted one can be read back without
     * tainting a canvas.
     * <p>
     * <code>crossorigin</code> 속성이 있을 수 있는 요소의 이미지 로드를 시작한다. CORS 모드가 있으면 이미지를 CORS 모드로 가져온다(항목이 따로 있다.
     * {@link #imageKey} 참조): 이 문서에 접근을 허용하지 않는 교차 오리진 응답은 오류 상태로 끝나 <code>error</code> 이벤트가 나고 캔버스는 그 화소를 받지 못하며,
     * 허용한 응답은 캔버스를 오염시키지 않고 다시 읽을 수 있다.
     *
     * @param absoluteUrl the absolute URL / 절대 URL
     * @param cors        <code>anonymous</code> or <code>use-credentials</code>, null for no <code>crossorigin</code> attribute / <code>anonymous</code> 또는
     *                    <code>use-credentials</code>. <code>crossorigin</code> 속성이 없으면 null
     * @param waiter      the receiver / 받는 쪽
     */
    void requestImage(String absoluteUrl, String cors, ImageWaiter waiter) {
        requestImage(null, absoluteUrl, cors, waiter);
    }

    /** Starts or joins the image chosen by a specific element and registers its observer.
     * 특정 요소가 선택한 이미지를 시작하거나 합류하고 관찰자를 등록한다.
     * @param element image owner or null / 이미지 소유자 또는 null
     * @param absoluteUrl image address / 이미지 주소
     * @param cors CORS mode or null / CORS 모드 또는 null
     * @param waiter result receiver / 결과를 받는 쪽 */
    void requestImage(Element element, String absoluteUrl, String cors, ImageWaiter waiter) {
        awaitImage(imageEntry(element, absoluteUrl, cors), waiter);
    }

    /** Requests an image candidate without changing the current element binding. / 현재 요소의 선택을 변경하지 않고 새 그림 후보를 요청한다.
     * @param element image owner / 이미지 소유자
     * @param choice resolved address and density / 해석한 주소와 밀도
     * @param cors CORS mode or null / CORS 모드 또는 null
     * @param callback completed candidate receiver / 후보 완료 수신자 */
    void requestImageCandidate(final Element element, final ImageSelection.Choice choice, String cors,
            final CorsImageRequestSource.Responsive.CandidateCallback callback) {
        String url = choice.getUrl();
        final ResourceKey key = new ResourceKey(imageKey(url, cors), activePolicy());
        awaitImage(entry(url, false, false, cors, null, null, null, false, key.policy), new ImageWaiter() {
            /** Reports the result, keeping the policy captured for the candidate. / 후보가 확보한 정책을 유지해 결과를 전달한다.
             * @param image completed image state / 완료된 이미지 상태 */
            public void imageDone(ImageResource image) {
                if (image.getState() != ImageResource.State.LOADED || image.getImage() == null) {
                    callback.done(0, 0, "image failed", null);
                    return;
                }
                callback.done(image.getImage().getWidth(), image.getImage().getHeight(), null, new Runnable() {
                    /** Attaches the completed candidate to the element. / 완료된 후보를 요소에 연결한다. */
                    public void run() {
                        synchronized (PageResources.this) {
                            if (!cancel.isCancelled()) {
                                selected.put(element, key);
                                imageChoices.put(element, choice);
                            }
                        }
                    }
                });
            }
        });
    }

    /** Registers a waiter on an image entry or immediately publishes an existing result. / 이미지 항목에 수신자를 연결하거나 기존 결과를 바로 전달한다.
     * @param state image entry / 이미지 항목
     * @param waiter result receiver / 결과 수신자 */
    private void awaitImage(Entry state, ImageWaiter waiter) {
        ImageResource done = null;
        synchronized (this) {
            // 이미 끝난 항목이면 바로 알리고, 아니면 완료 때 알릴 목록에 올린다.
            if (state.image.getState() != ImageResource.State.PENDING) {
                done = state.image;
            } else {
                state.waiters.add(waiter);
            }
        }
        if (done != null) {
            waiter.imageDone(done);
        }
    }

    /** Warms the HTTP cache without including speculative work in document load progress.
     * 문서 로드 진행률에 선행 작업을 포함하지 않으면서 HTTP 캐시를 준비한다.
     * @param url HTTP(S) address / HTTP(S) 주소
     * @param cors CORS attribute state or null / CORS 속성 상태 또는 null
     * @param policy policy captured for the selected hint / 선택한 힌트의 확보된 정책
     * @param waiter result receiver / 결과를 받는 쪽 */
    void prefetch(String url, final String cors, ContentSecurityPolicy policy, final PrefetchWaiter waiter) {
        if (cancel.isCancelled()) {
            return;
        }
        final boolean credentialed = "use-credentials".equals(cors);
        final ResourceRequest request = pageRequest(url, cors == null ? RequestPurpose.PREFETCH : RequestPurpose.PREFETCH_CORS, policy)
                .setSameOriginCredentialsOnly(!credentialed);
        try {
            workers.execute(new Runnable() {
                /** Fetches a response under the same component settings and document cancellation. / 같은 컴포넌트 설정과 문서 취소를 적용해 응답을 가져온다. */
                public void run() {
                    if (cancel.isCancelled()) {
                        return;
                    }
                    boolean success = false;
                    try {
                        ResourceResponse response = fetcher.fetch(request);
                        success = response.getFailureKind() == FailureKind.NONE && (cors == null || corsGranted(response, credentialed));
                    } finally {
                        if (!cancel.isCancelled()) {
                            waiter.prefetchDone(success);
                        }
                    }
                }
            });
        } catch (RejectedExecutionException full) {
            waiter.prefetchDone(false);
        }
    }

    /**
     * Fetches the resource of an <code>audio</code> element on a thread of its own with the common request layer (user agent, extra headers,
     * cookies, SSL hook, scheme restrictions, HTTP cache; the purpose is audio, so a cross-origin resource may be played but its bytes never
     * reach a script). The result is the whole response body and its MIME type, or the reason of the failure; it is reported once, unless the
     * request or the page was cancelled. Callable from any thread. Large or size-unknown audio bodies can be spooled for playback.
     * <p>
     * <code>audio</code> 요소의 리소스를 공통 요청 계층(User-Agent, 추가 헤더, 쿠키, SSL 훅, 스키마 제한, HTTP 캐시)으로 전용 스레드에서 가져온다
     * (목적은 오디오이므로 교차 오리진 리소스도 재생할 수 있지만 바이트는 스크립트에 전달되지 않는다). 결과는 응답 본문 전체와 MIME 타입 또는 실패
     * 이유이며, 요청이나 페이지가 취소되지 않는 한 한 번 알린다. 어느 스레드에서나 부를 수 있다. 크기가 크거나 알려지지 않은 오디오 본문은 재생용 스풀에 받을 수 있다.
     *
     * @param absoluteUrl the absolute URL / 절대 URL
     * @param callback    the receiver / 받는 쪽
     * @return the handle for cancelling / 취소용 핸들
     */
    MediaRequestSource.Request requestMedia(final String absoluteUrl, final MediaRequestSource.Callback callback) {
        final CancelToken token = new CancelToken();
        final AtomicBoolean reported = new AtomicBoolean();
        final ResourceRequest request = pageRequest(absoluteUrl, RequestPurpose.AUDIO).setCancelToken(token).setBlobUrlEntry(context.documentMedia);
        // 페이지가 닫히면 이 요청도 취소되도록 연결한다.
        final CancelToken.Hook link = new CancelToken.Hook() {
            /** Cancels the request together with the page. / 페이지와 함께 요청을 취소한다. */
            public void onCancel() {
                token.cancel();
            }
        };
        if (cancel.isCancelled()) {
            token.cancel();
        } else {
            cancel.addHook(link);
        }
        Thread thread = new Thread(new Runnable() {
            /** Fetches the resource and reports the result. / 리소스를 가져와 결과를 알린다. */
            public void run() {
                MediaResponseBody audio = callback instanceof MediaRequestSource.AudioCallback
                        ? new MediaResponseBody(earlyMediaReader(callback), token) : null;
                byte[] data = null;
                MediaData encoded = null;
                String mime = null;
                String error = null;
                boolean readable = false;
                String finalUrl = absoluteUrl;
                boolean adaptive = false;
                try {
                    // 받는 쪽이 진행 상황도 원하면 전송 중에 도착한 바이트 수를 알려 준다(취소되었거나 페이지가 닫혔으면 알리지 않는다).
                    if (callback instanceof MediaRequestSource.ProgressCallback) {
                        final MediaRequestSource.ProgressCallback watcher = (MediaRequestSource.ProgressCallback) callback;
                        request.setProgressListener(new org.duckdns.hjow.swingwebpanel.net.ProgressListener() {
                            /** Passes the progress on while the request is alive. / 요청이 살아 있는 동안 진행 상황을 전달한다. */
                            public void onProgress(long received, long total) {
                                if (!token.isCancelled() && !cancel.isCancelled() && !reported.get()) {
                                    watcher.progress(received, total);
                                }
                            }
                        });
                    }
                    StandaloneMedia received = context.standaloneMedia;
                    if (audio != null && received != null && received.isFor(absoluteUrl)) {
                        if (request.checkCspAddress(absoluteUrl, false)) {
                            encoded = received.take(absoluteUrl);
                        } else {
                            error = "The document's content security policy blocked the media.";
                        }
                    }
                    // 독립 오디오 문서는 첫 재생 요청에 원래 응답을 사용한다.
                    if (encoded != null) {
                        mime = received.mime;
                        readable = Origin.of(pageUrl).isSameOrigin(Origin.of(absoluteUrl));
                    } else if (error == null) {
                        ResourceResponse response = fetcher.fetch(request, audio);
                        if (response.isError()) {
                            error = response.getStatus() + " " + response.getFailureMessage();
                        } else {
                            if (audio == null) {
                                data = response.getBody();
                            } else {
                                encoded = audio.finish(response);
                            }
                            mime = response.getMimeType();
                            readable = mayExposeMediaMetadata(response);
                            finalUrl = response.getFinalUrl();
                        }
                    }
                    if (encoded != null && callback instanceof MediaRequestSource.AdaptiveCallback) {
                        MediaRequestSource.AdaptiveCallback receiver = (MediaRequestSource.AdaptiveCallback) callback;
                        AdaptiveFormat format = AdaptiveFormat.detect(mime, finalUrl);
                        if (format == null) {
                            format = receiver.manifestHint();
                        }
                        if (format != null) {
                            adaptive = true;
                            MediaData manifest = encoded;
                            encoded = null;
                            new AdaptiveTransport(receiver, token, request.getContentSecurityPolicy()).load(format, finalUrl, manifest);
                        }
                    }
                } catch (Exception e) {
                    error = String.valueOf(e);
                } finally {
                    if (audio != null) {
                        audio.discard();
                        token.removeHook(audio);
                    }
                    cancel.removeHook(link);
                }
                try {
                    // 요청과 페이지가 살아 있을 때만 결과를 알리고 오디오 저장소의 소유권을 넘긴다.
                    if (!adaptive && !token.isCancelled() && !cancel.isCancelled() && reported.compareAndSet(false, true)) {
                        if (audio == null) {
                            callback.done(error == null ? data : null, mime, error);
                        } else {
                            MediaData owned = encoded;
                            encoded = null;
                            if (callback instanceof MediaRequestSource.OriginAudioCallback) {
                                ((MediaRequestSource.OriginAudioCallback) callback).doneAudio(owned, mime, error, readable);
                            } else {
                                ((MediaRequestSource.AudioCallback) callback).doneAudio(owned, mime, error);
                            }
                        }
                    }
                } finally {
                    if (encoded != null) {
                        encoded.release();
                    }
                }
            }
        }, "swingwebpanel-media-fetch");
        thread.setDaemon(true);
        thread.start();
        return new MediaRequestSource.Request() {
            /** Cancels the fetch; the callback is not called after this. / 가져오기를 취소한다. 이후 콜백은 호출되지 않는다. */
            public void cancel() {
                token.cancel();
                cancel.removeHook(link);
            }
        };
    }

    /** Determines whether media response metadata can reach the requesting document. / 요청 문서가 미디어 응답 메타데이터를 읽을 수 있는지 확인한다. */
    private boolean mayExposeMediaMetadata(ResourceResponse response) {
        Origin document = Origin.of(pageUrl);
        if (!document.isSameOrigin(Origin.of(response.getFinalUrl())) && !"data".equals(UrlUtil.getScheme(response.getFinalUrl()))) {
            return false;
        }
        for (String redirect : response.getRedirects()) { // 요청 도중 다른 오리진을 거친 응답은 가린다.
            if (!document.isSameOrigin(Origin.of(redirect))) {
                return false;
            }
        }
        return true;
    }

    /** Fetches adaptive segments with the same document request policies as the manifest. / 매니페스트와 같은 문서 요청 정책으로 적응형 세그먼트를 가져온다. */
    private final class AdaptiveTransport implements AdaptiveStream.Transport {
        /** Element owner callback. / 요소 소유자 콜백. */
        private final MediaRequestSource.AdaptiveCallback receiver;
        /** Parent media request token. / 부모 미디어 요청 토큰. */
        private final CancelToken token;
        /** Content security policy captured when the element selected its resource. / 요소가 리소스를 선택할 때 확보한 콘텐츠 보안 정책. */
        private final ContentSecurityPolicy policy;

        /** Binds the manifest worker to the original request. / 매니페스트 작업자를 원래 요청에 연결한다. */
        AdaptiveTransport(MediaRequestSource.AdaptiveCallback receiver, CancelToken token, ContentSecurityPolicy policy) {
            this.receiver = receiver;
            this.token = token;
            this.policy = policy;
        }

        /** Reads the initial response and forwards media snapshots or one failure. / 초기 응답을 읽고 미디어 스냅샷 또는 실패 한 번을 전달한다. */
        void load(AdaptiveFormat format, String url, MediaData data) {
            try {
                byte[] manifest;
                try {
                    manifest = adaptiveBytes(data, 0, -1, AdaptiveStream.MAX_MANIFEST_BYTES);
                } finally {
                    data.release();
                }
                AdaptiveStream.load(format, new AdaptiveStream.Response(url, manifest), this, receiver.adaptiveVideoProvider());
            } catch (MediaException failure) {
                if (!isCancelled()) {
                    receiver.adaptiveChanged(null, failure);
                }
            }
        }

        /** Follows redirects, applies CSP and verifies the response's requested byte range. / 리디렉션과 CSP를 적용하고 응답의 요청 바이트 범위를 검사한다. */
        public AdaptiveStream.Response fetch(String url, long offset, long length, final int limit) throws MediaException {
            ResourceRequest request = pageRequest(url, RequestPurpose.AUDIO, policy).setCancelToken(token);
            if (length >= 0) {
                RequestHeaders headers = request.getExtraHeaders().copy();
                Map<String, String> range = new HashMap<String, String>();
                range.put("Range", "bytes=" + offset + "-" + (offset + length - 1));
                range.put("Accept-Encoding", "identity");
                headers.addAll(range);
                request.setExtraHeaders(headers);
            }
            if (length >= 0 || limit == AdaptiveStream.MAX_MANIFEST_BYTES) {
                request.setCacheMode(ResourceRequest.CacheMode.FORCE_RELOAD);
            }
            final MediaResponseBody body = new MediaResponseBody(null, token);
            MediaData data = null;
            try {
                ResourceResponse response = fetcher.fetch(request, new ResponseHandler() {
                    /** Applies the segment size limit as response bytes arrive. / 응답 바이트가 올 때 세그먼트 크기 제한을 적용한다. */
                    public java.io.OutputStream onResponse(ResourceResponse head) throws IOException {
                        return body.onResponse(head, limit);
                    }
                });
                if (response.isError()) {
                    throw new MediaException(MediaException.Kind.ACCESS_FAILED, "Adaptive media request failed: " + response.getStatus());
                }
                data = body.finish(response);
                long sliceStart = offset;
                if (length >= 0 && response.getStatus() == 206) {
                    String contentRange = response.getHeader("Content-Range");
                    String prefix = "bytes " + offset + "-" + (offset + length - 1) + "/";
                    if (contentRange == null || !contentRange.startsWith(prefix) || data.length() != length) {
                        throw new MediaException(MediaException.Kind.CORRUPT, "Invalid adaptive media Content-Range");
                    }
                    sliceStart = 0;
                }
                return new AdaptiveStream.Response(response.getFinalUrl(), adaptiveBytes(data, sliceStart, length, limit));
            } catch (IOException failure) {
                throw new MediaException(MediaException.Kind.ACCESS_FAILED, "Adaptive media response is unreadable", failure);
            } finally {
                if (data != null) {
                    data.release();
                }
                body.discard();
            }
        }

        /** Reports cancellation of the page or original media selection. / 문서나 원본 미디어 선택이 취소됐는지 알린다. */
        public boolean isCancelled() {
            return token.isCancelled() || cancel.isCancelled();
        }

        /** Forwards an updated streaming snapshot while the selection is current. / 선택이 현재일 때 갱신한 스트리밍 스냅샷을 전달한다. */
        public void published(StreamingInput input) {
            if (!isCancelled()) {
                receiver.adaptiveChanged(input, null);
            }
        }
    }

    /** Reads a bounded owned slice from the response spool. / 응답 스풀에서 크기가 제한된 소유 바이트 구간을 읽는다. */
    static byte[] adaptiveBytes(MediaData data, long offset, long length, int limit) throws MediaException {
        long count = length < 0 ? data.length() : length;
        if (count > limit) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "Adaptive media response exceeds the limit");
        }
        if (offset > data.length() || count > data.length() - offset) {
            throw new MediaException(MediaException.Kind.CORRUPT, "Truncated adaptive media byte range");
        }
        try {
            ByteSource bytes = data.open();
            try {
                return Bytes.copy(bytes, offset, (int) count);
            } finally {
                bytes.close();
            }
        } catch (IOException failure) {
            throw new MediaException(MediaException.Kind.ACCESS_FAILED, "Adaptive response cannot be opened", failure);
        } catch (ByteSourceException failure) {
            throw failure.toMediaException();
        }
    }

    /** Applies media-src to an in-memory object attachment. / 메모리 객체 연결에 media-src를 적용한다.
     * @param url resolved object URL / 해석한 객체 URL
     * @return true when allowed by the document / 문서 정책이 허용하면 true */
    boolean allowsMediaSource(String url) {
        return !cancel.isCancelled() && pageRequest(url, RequestPurpose.AUDIO).checkCspAddress(url, false);
    }

    /** Connects browser audio to a spool before the response completes. / 응답 완료 전에 브라우저 오디오를 스풀에 연결한다.
     * @param callback optional streaming audio callback / 선택적 수신 중 오디오 콜백
     * @return receiver for the early reader, or null / 조기 판독기를 받을 수신기 또는 null */
    private static MediaResponseBody.EarlyReader earlyMediaReader(MediaRequestSource.Callback callback) {
        if (!(callback instanceof MediaRequestSource.StreamingAudioCallback)) {
            return null;
        }
        final MediaRequestSource.StreamingAudioCallback receiver = (MediaRequestSource.StreamingAudioCallback) callback;
        return new MediaResponseBody.EarlyReader() {
            /** Passes the early reader to the media element. / 조기 판독기를 미디어 요소에 전달한다.
             * @param input spooled body / 스풀 본문
             * @param length declared length or -1 / 선언된 길이 또는 -1
             * @param mime response MIME type / 응답 MIME 타입 */
            public void start(MediaSpool.Reader input, long length, String mime) {
                receiver.startedAudio(input, length, mime);
            }
        };
    }

    /**
     * Tells the waiters of an entry that its state is final; the waiters are called outside the monitor.
     * <p>
     * 항목의 상태가 확정되었음을 기다리던 쪽에 알린다. 모니터 밖에서 호출한다.
     *
     * @param state the entry / 항목
     */
    private void notifyWaiters(Entry state) {
        List<ImageWaiter> list;
        synchronized (this) {
            if (state.waiters.isEmpty()) {
                return;
            }
            list = new ArrayList<ImageWaiter>(state.waiters);
            state.waiters.clear();
        }
        // 기다리던 쪽을 하나씩 부른다. 한쪽의 예외가 다른 쪽에 영향을 주지 않게 한다.
        for (int i = 0; i < list.size(); i++) {
            try {
                list.get(i).imageDone(state.image);
            } catch (RuntimeException e) {
                // 받는 쪽의 오류는 다른 대기자에게 전파하지 않는다.
                continue;
            }
        }
    }

    /**
     * Returns how many fetches ended and how many were started (stylesheets and images of this page, each address once).
     * <p>
     * 끝난 가져오기 수와 시작한 가져오기 수를 반환한다(이 페이지의 스타일시트와 이미지, 주소마다 한 번).
     *
     * @return {finished, started} / {끝난 수, 시작한 수}
     */
    synchronized int[] activity() {
        return new int[] { finished, started };
    }

    /**
     * Tells whether a started fetch is still running.
     * <p>
     * 시작한 가져오기가 아직 진행 중인지 알려 준다.
     *
     * @return true while one is running / 진행 중인 것이 있으면 true
     */
    synchronized boolean hasPending() {
        return finished < started;
    }

    /** Cancels all page resources and drops retained states; safe from any thread. / 페이지 리소스를 모두 취소하고 보관 상태를 놓으며 어느 스레드에서나 안전하다. */
    void close() {
        cancel.cancel();
        cspViolations = null;
        timings = null;
        policyDocument = null;
        preloads.close();
        // 폐기된 페이지의 스크립트 호스트(캔버스 그림 공급원)를 붙잡지 않는다.
        canvases = null;
        pdfCanvas = null;
        frames = null;
        synchronized (this) {
            entries.clear();
            selected.clear();
            imageChoices.clear();
            retainedBytes = 0;
            // 폐기된 페이지는 더 기다릴 것이 없다.
            finished = started;
            notifyAll();
        }
    }

    /** Immutable source of a document embedded by an object. / object가 삽입하는 문서의 불변 원문. */
    static final class ObjectDocument {
        /** Decoded markup and response policies. / 디코딩한 마크업과 응답 정책. */
        final PageSnapshot source;
        /** Captured object URL entry, or null for a non-blob URL. / 캡처한 객체 URL 항목. blob 주소가 아니면 null. */
        final BlobUrlStore.Entry blob;
        /** Final response policy evaluated if the source becomes a document. / 원문을 문서로 선택할 때 평가하는 최종 응답 정책. */
        final FrameEmbeddingPolicy embeddingPolicy;

        /** Stores the source and its object URL identity. / 원문과 객체 URL의 정체성을 보관한다.
         * @param source decoded document source / 디코딩한 문서 원문
         * @param blob captured object URL entry or null / 캡처한 객체 URL 항목 또는 null
         * @param embeddingPolicy final response policy for this document / 이 문서의 최종 응답 정책 */
        ObjectDocument(PageSnapshot source, BlobUrlStore.Entry blob, FrameEmbeddingPolicy embeddingPolicy) {
            this.source = source;
            this.blob = blob;
            this.embeddingPolicy = embeddingPolicy;
        }
    }

    /** Distinguishes resource lookups under different immutable policy containers. / 서로 다른 불변 정책 컨테이너의 리소스 조회를 구분한다. */
    static final class ResourceKey {
        /** Resource address and request settings key. / 리소스 주소와 요청 설정 키. */
        private final String resource;
        /** Policy captured for the request. / 요청을 위해 확보한 정책. */
        private final ContentSecurityPolicy policy;

        /** Creates a key for a resource policy check. / 리소스 정책 검사용 키를 만든다.
         * @param resource resource and settings key / 리소스와 설정 키
         * @param policy policy captured at selection / 리소스 선정 시 확보한 정책 */
        ResourceKey(String resource, ContentSecurityPolicy policy) {
            this.resource = resource;
            this.policy = policy;
        }

        /** Uses the address key and policy identity. / 주소 키와 정책 동일성을 사용한다.
         * @return resource hash / 리소스 해시 */
        public int hashCode() {
            return resource.hashCode() * 31 + System.identityHashCode(policy);
        }

        /** Compares resources under the same policy. / 같은 정책의 리소스인지 비교한다.
         * @param other compared key / 비교 키
         * @return true for matching resource and policy / 리소스와 정책이 일치하면 true */
        public boolean equals(Object other) {
            if (!(other instanceof ResourceKey)) {
                return false;
            }
            ResourceKey key = (ResourceKey) other;
            return policy == key.policy && resource.equals(key.resource);
        }
    }

    /** Volatile terminal values published by a worker. / 작업자가 게시하는 volatile 최종 값. */
    private static final class Entry {
        /** Source policy captured at entry creation. / 항목 생성 시 확보한 소스 정책. */
        final ContentSecurityPolicy policy;
        /** Current immutable image state. / 현재 불변 이미지 상태. */
        volatile ImageResource image = ImageResource.PENDING;
        /** Document source when the object selected markup. / object가 마크업을 선택했을 때의 문서 원문. */
        volatile ObjectDocument objectDocument;
        /** Loaded stylesheet or null. / 읽은 시트 또는 null. */
        volatile LoadedStyleSheet sheet;
        /** Bytes of a loaded web font or null. 읽은 웹 글꼴의 바이트 또는 null. */
        volatile byte[] bytes;
        /** The system time in ms at which the request of a web font was started (for <code>font-display</code>). 웹 글꼴 요청을 시작한 시스템 시각(ms). <code>font-display</code> 용. */
        volatile long fetchStart;
        /** The system time in ms at which the bytes of a web font arrived, 0 until then. 웹 글꼴의 바이트가 도착한 시스템 시각(ms). 그때까지는 0. */
        volatile long fetchDone;
        /** The CORS mode of an image (anonymous or use-credentials), null for a plain image; set before the fetch starts. / 이미지의 CORS 모드(anonymous 또는 use-credentials). 일반 이미지는 null. 가져오기를 시작하기 전에 정한다. */
        volatile String cors;
        /** Optional stylesheet integrity, set before the worker starts. / 선택 스타일시트 무결성. 작업자가 시작되기 전에 정한다. */
        String integrity;
        /** The stylesheet's CSP nonce set before loading. / 로딩 전에 설정하는 스타일시트 CSP nonce. */
        String nonce;
        /** Object type before the fetch, or null for other destinations. / 가져오기 전 object 타입. 다른 목적이면 null. */
        String objectType;
        /** Whether response metadata must match the object type. / 응답 메타데이터가 object 타입과 일치해야 하는지 여부. */
        boolean typeMustMatch;
        /** Failure text, null while pending. / 실패 문자열이며 대기 중에는 null. */
        volatile String error;
        /** Receivers of the final image state; guarded by the monitor of the resources. / 최종 이미지 상태를 받을 쪽. 리소스의 모니터로 보호한다. */
        final List<ImageWaiter> waiters = new ArrayList<ImageWaiter>(2);
        /** Creates a pending entry. / 대기 항목을 만든다.
         * @param policy request policy / 요청 정책 */
        Entry(ContentSecurityPolicy policy) {
            this.policy = policy;
        }
        /** Publishes failure for either resource type. / 어느 리소스 종류든 실패를 게시한다.
         * @param message failure description / 실패 설명 */
        void fail(String message) {
            error = message;
            image = ImageResource.failed(message);
        }
    }
}
