package org.duckdns.hjow.swingwebpanel.core;

import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.ElementCollection;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.js.host.HostEnvironment;
import org.duckdns.hjow.swingwebpanel.js.host.MediaRequestSource;
import org.duckdns.hjow.swingwebpanel.js.host.Scheduler;
import org.duckdns.hjow.swingwebpanel.js.host.UnscriptedMedia;
import org.duckdns.hjow.swingwebpanel.js.host.WebRequestSource;
import org.duckdns.hjow.swingwebpanel.media.playback.AudioOutputFactory;
import org.duckdns.hjow.swingwebpanel.net.CancelToken;

/**
 * Connects the audio of a script-disabled document to its view and document queue.
 * <p>
 * 스크립트가 비활성인 문서의 오디오를 그 뷰와 문서 큐에 연결한다.
 */
final class PageAudio extends HostEnvironment implements MediaRequestSource {

    /** The visual and resource state of the page. / 페이지의 시각·리소스 상태. */
    private final PagePresentation presentation;
    /** The component providing audio output and viewport dimensions. / 오디오 출력과 뷰포트 크기를 제공하는 컴포넌트. */
    private final PageView view;
    /** Owning frame, or null on a top-level page. / 소유 프레임. 최상위 문서이면 null. */
    private final FrameContext frame;
    /** The automatic-features permission for this document, fixed when it is created. / 이 문서를 만들 때 고정하는 자동 기능 권한. */
    private final boolean autoplayAllowed;
    /** Document-scoped callbacks. / 문서 수명에 귀속된 콜백. */
    private final DocumentScheduler scheduler;
    /** Cancellation for the lifetime of track requests. / 트랙 요청의 수명에 해당하는 취소 토큰. */
    private final CancelToken trackCancellation = new CancelToken();
    /** Origin-checked service for WebVTT resources. / WebVTT 리소스의 오리진을 검사하는 요청 서비스. */
    private final WebRequestSource tracks;
    /** Parser-created audio elements to discover on confirmation. / 페이지 확정 때 살펴볼 파서 생성 오디오 요소. */
    private final ElementCollection elements;
    /** Parser-created videos to discover on confirmation. / 페이지 확정 때 살펴볼 파서 생성 영상 요소. */
    private final ElementCollection videos;
    /** Shared media state machine without a script realm. / 스크립트 렐름을 이용하지 않는 공통 미디어 상태 기계. */
    final UnscriptedMedia media;

    /**
     * Prepares media without starting requests on the parsing thread.
     * <p>
     * 파서 스레드에서 요청을 시작하지 않고 미디어를 준비한다.
     * @param session the owning component session / 소유 컴포넌트 세션
     * @param view the component view / 컴포넌트 뷰
     * @param presentation the confirmed page's resources / 확정될 페이지의 리소스
     * @param frame the owning frame or null / 소유 프레임 또는 null
     * @param elements the parsed audio elements / 파싱한 오디오 요소
     * @param videos the parsed video elements / 파싱한 영상 요소
     * @param originUrl the document's origin URL / 문서의 오리진 URL
     * @param requests copied page request settings / 복사한 페이지 요청 설정
     */
    private PageAudio(BrowserSession session, PageView view, PagePresentation presentation, FrameContext frame, ElementCollection elements,
            ElementCollection videos, String originUrl, PageRequestContext requests) {
        this.view = view;
        this.frame = frame;
        autoplayAllowed = frame == null || frame.flags().allowsScripts();
        this.presentation = presentation;
        this.elements = elements;
        this.videos = videos;
        scheduler = new DocumentScheduler(session);
        tracks = view.createTrackRequests(requests, originUrl, trackCancellation, presentation);
        media = new UnscriptedMedia(this);
        presentation.setMediaControlSource(media);
    }

    /**
     * Prepares the unscripted host if the DOM contains audio. / DOM에 오디오가 있으면 스크립트 없는 호스트를 준비한다.
     * @param session the component session / 컴포넌트 세션
     * @param view the component view / 컴포넌트 뷰
     * @param presentation the document's presentation and resources / 문서의 표현과 리소스
     * @param frame the owning frame or null / 소유 프레임 또는 null
     * @param document the parsed document / 파싱된 문서
     * @param requests copied page request settings / 복사한 페이지 요청 설정
     * @return the media host or null / 미디어 호스트 또는 null
     */
    static PageAudio prepare(BrowserSession session, PageView view, PagePresentation presentation, FrameContext frame, Document document,
            PageRequestContext requests) {
        ElementCollection elements = document.getElementsByTagNameNS(Namespaces.HTML, "audio");
        ElementCollection videos = document.getElementsByTagNameNS(Namespaces.HTML, "video");
        return elements.getLength() == 0 && (videos.getLength() == 0 || view.getVideoProvider() == null)
                ? null : new PageAudio(session, view, presentation, frame, elements, videos, document.getOriginUrl(), requests);
    }

    /**
     * Starts media only for the confirmed document. / 확정된 문서의 미디어만 시작한다.
     * @param snapshot the owning confirmed snapshot / 소유 확정 스냅샷
     * @param loadElements whether to preload elements as for a fresh document / 새 문서처럼 요소를 미리 로드할지 여부
     * @return true while the snapshot is active / 스냅샷이 활성 상태이면 true
     */
    boolean activate(PageSnapshot snapshot, boolean loadElements) {
        if (!scheduler.activate(snapshot)) {
            return false;
        }
        // 현재 문서에서 스크립트를 끄면 종료한 미디어를 자동으로 다시 로드하지 않는다. 사용자가 컨트롤에서 시작할 수 있다.
        if (loadElements) {
            media.start(elements);
            if (view.getVideoProvider() != null) {
                media.start(videos);
            }
        }
        return true;
    }

    /** Releases document callbacks and media. / 문서 콜백과 미디어를 해제한다. */
    void close() {
        scheduler.close();
        trackCancellation.cancel();
        media.close();
    }

    /** Returns the scheduler for this document. / 이 문서의 스케줄러를 반환한다. */
    public Scheduler getScheduler() {
        return scheduler;
    }

    /** Returns the component output factory. / 컴포넌트의 출력 팩터리를 반환한다. */
    public AudioOutputFactory getAudioOutputFactory() {
        return view.getAudioOutputFactory();
    }

    /** Returns the component's video provider. / 컴포넌트의 비디오 공급자를 반환한다. */
    public org.duckdns.hjow.swingwebpanel.media.playback.VideoProvider getVideoProvider() {
        return view.getVideoProvider();
    }

    /** Checks the frame's sandboxed automatic-features flag. / 프레임의 자동 기능 샌드박스 제한을 확인한다. */
    public boolean allowsMediaAutoplay() {
        return autoplayAllowed;
    }

    /** Returns the media request service. / 미디어 요청 서비스를 반환한다. */
    public MediaRequestSource getMediaRequestSource() {
        return this;
    }

    /** Returns the caption request service. / 자막 요청 서비스를 반환한다.
     * @return the request service / 요청 서비스 */
    public WebRequestSource getWebRequestSource() {
        return tracks;
    }

    /**
     * Uses the common page request layer. / 공통 페이지 요청 계층을 사용한다.
     * @param absoluteUrl the resource address / 리소스 주소
     * @param callback the result receiver / 결과를 받을 객체
     * @return the cancellation handle / 취소 핸들
     */
    public Request request(String absoluteUrl, Callback callback) {
        return presentation.requestMedia(absoluteUrl, callback);
    }

    /** Returns the width in CSS pixels. / CSS 픽셀 단위 너비를 반환한다. */
    public int getViewportWidth() {
        return frame == null ? view.viewportWidth() : frame.viewportWidth();
    }

    /** Returns the height in CSS pixels. / CSS 픽셀 단위 높이를 반환한다. */
    public int getViewportHeight() {
        return frame == null ? view.viewportHeight() : frame.viewportHeight();
    }

    /**
     * Reports a result to the renderer. / 리소스 결과를 렌더러에 보고한다.
     * @param absoluteUrl the resource address / 리소스 주소
     * @param error the failure reason or null / 실패 이유 또는 null
     */
    public void mediaStateChanged(String absoluteUrl, String error) {
        presentation.mediaState(absoluteUrl, error);
    }

    /**
     * Redraws the media controls. / 미디어 컨트롤을 다시 그린다.
     * @param target the audio element that changed / 상태가 바뀐 오디오 요소
     */
    public void mediaControlsChanged(Element target) {
        presentation.canvasChanged();
    }

    /** Requests a new report when media stops delaying the load. / 미디어의 로드 지연이 끝나면 다시 보고하도록 요청한다. */
    public void pageLoaded() {
        presentation.loadChanged();
    }
}
