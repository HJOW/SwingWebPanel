package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.DisplayCaptureRequest;
import org.duckdns.hjow.swingwebpanel.CredentialRequest;
import org.duckdns.hjow.swingwebpanel.credential.CredentialStore;
import org.duckdns.hjow.swingwebpanel.css.selector.CssSelectorEngine;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.html.HtmlMarkupSupport;
import org.duckdns.hjow.swingwebpanel.html.HtmlParser;
import org.duckdns.hjow.swingwebpanel.js.ConsoleHook;
import org.duckdns.hjow.swingwebpanel.js.host.HostEnvironment;
import org.duckdns.hjow.swingwebpanel.js.host.MediaRequestSource;
import org.duckdns.hjow.swingwebpanel.js.host.PageFixture;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.js.host.Scheduler;
import org.duckdns.hjow.swingwebpanel.js.host.StreamingWebRequestSource;
import org.duckdns.hjow.swingwebpanel.js.host.WebRequest;
import org.duckdns.hjow.swingwebpanel.js.host.WebRequestSource;
import org.duckdns.hjow.swingwebpanel.js.host.WebResponse;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider;
import org.duckdns.hjow.swingwebpanel.media.playback.AudioOutputFactory;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoProvider;

/**
 * A test page for the web request APIs: a real {@link PageScripts} over a small document, a manual clock, and a fake
 * {@link WebRequestSource} whose requests are recorded and answered by the test itself, on the test thread, so that every order of events
 * is deterministic. {@link #run()} lets the page process what was queued. Console output is recorded.
 * <p>
 * 웹 요청 API 시험용 페이지: 작은 문서 위의 실제 {@link PageScripts}, 수동 시계, 요청을 기록하고 시험이 직접 시험 스레드에서 응답하는 가짜
 * {@link WebRequestSource}. 모든 이벤트 순서가 결정적이다. {@link #run()} 은 줄 선 일을 페이지가 처리하게 한다. 콘솔 출력은 기록된다.
 */
final class WebFixture {

    /**
     * A request that the page started and the way to answer it.
     * <p>
     * 페이지가 시작한 요청과 그 응답 방법.
     */
    static final class Started implements WebRequestSource.Call {
        /** The request. / 요청. */
        final WebRequest request;

        /** The receiver. / 받는 쪽. */
        final WebRequestSource.Callback callback;

        /** True after cancel. / 취소된 뒤에는 true. */
        boolean cancelled;

        /**
         * Creates the record.
         * <p>
         * 기록을 만든다.
         *
         * @param request  the request / 요청
         * @param callback the receiver / 받는 쪽
         */
        Started(WebRequest request, WebRequestSource.Callback callback) {
            this.request = request;
            this.callback = callback;
        }

        /**
         * Records the cancellation.
         * <p>
         * 취소를 기록한다.
         */
        public void cancel() {
            cancelled = true;
        }
    }

    /**
     * A started stream that the test answers by hand (the streaming counterpart of {@link Started}).
     * <p>
     * 시험이 직접 답하는 시작된 스트림({@link Started} 의 스트리밍 짝).
     */
    static final class StreamStarted implements WebRequestSource.Call {
        /** The request. / 요청. */
        final WebRequest request;

        /** The receiver of the stream. / 스트림을 받는 쪽. */
        final StreamingWebRequestSource.Listener listener;

        /** True after the page cancelled the stream. / 페이지가 스트림을 취소했으면 true. */
        boolean cancelled;

        /**
         * Creates the record.
         * <p>
         * 기록을 만든다.
         *
         * @param request  the request / 요청
         * @param listener the receiver / 받는 쪽
         */
        StreamStarted(WebRequest request, StreamingWebRequestSource.Listener listener) {
            this.request = request;
            this.listener = listener;
        }

        /**
         * Records the cancellation.
         * <p>
         * 취소를 기록한다.
         */
        public void cancel() {
            cancelled = true;
        }
    }

    /**
     * The environment of the test page.
     * <p>
     * 시험 페이지의 환경.
     */
    static final class Env extends HostEnvironment {
        /** The manual clock. / 수동 시계. */
        final PageFixture.ManualScheduler scheduler = new PageFixture.ManualScheduler();

        /** The requests started so far. / 지금까지 시작한 요청. */
        final List<Started> started = new ArrayList<Started>();

        /** The streams started so far. / 지금까지 시작한 스트림. */
        final List<StreamStarted> streams = new ArrayList<StreamStarted>();

        /** False to simulate a request service that cannot stream. / 스트리밍할 수 없는 요청 서비스를 흉내 내려면 false. */
        boolean streaming = true;

        /** False to simulate a host without a request service. / 요청 서비스가 없는 호스트를 흉내 내려면 false. */
        boolean hasSource = true;

        /** Optional immediate reply for blocking reads. / 동기 읽기용 선택적 즉시 응답이다. */
        WebResponse immediate;

        /** False to switch scripts off. / 스크립트를 끄려면 false. */
        boolean scripting = true;

        /** Whether the test page has the isolated capability. / 시험 페이지에 격리 권한이 있는지 여부. */
        boolean isolated;
        /** Optional video module for the test page. / 시험 페이지의 선택 비디오 모듈. */
        VideoProvider videoProvider;
        /** Optional synthetic device provider for this test page. / 시험 페이지의 선택 합성 장치 공급자. */
        MediaCaptureProvider captureProvider;
        /** Whether this fixture grants its origin a synthetic camera. / 시험 오리진에 합성 카메라를 허용할지 여부. */
        boolean allowCamera;
        /** Whether the document is visible to the user. / 문서가 사용자에게 보이는지 여부. */
        boolean visible = true;
        /** Whether the document's policy permits listing cameras. / 문서 권한 정책이 카메라 열거를 허용하는지 여부. */
        boolean listCameras = true;
        /** Whether the document has transient activation for screen selection. / 문서에 화면 선택용 일시적 활성화가 있는지 여부. */
        boolean displayActivation;
        /** Whether the test display window is focused. / 시험 화면 창에 포커스가 있는지 여부. */
        boolean displayFocus;
        /** Whether the test response's display policy authorizes capture. / 시험 응답의 화면 정책이 캡처를 허용하는지 여부. */
        boolean allowDisplay;
        /** The last one-time chooser request from the fixture document. / 시험 문서의 최근 일회성 선택 요청. */
        DisplayCaptureRequest displayRequest;
        /** Optional fixture credential storage. / 선택 시험 자격 증명 저장소. */
        CredentialStore credentialStore;
        /** The last account consent request. / 최근 계정 동의 요청. */
        CredentialRequest credentialRequest;
        /** Whether the origin requested credential mediation. / 오리진이 자격 증명 중재를 요청했는지 여부. */
        boolean preventSilent;
        /** Last published origin told to the host. / 호스트에 알린 최근 공개 오리진. */
        String credentialSharedOrigin;
        /** Optional non-system PCM output. / 선택 비시스템 PCM 출력. */
        AudioOutputFactory audioOutputFactory;
        /** Optional media resource server for tests that open direct media. / 직접 재생 시험의 선택 미디어 리소스 서버. */
        MediaRequestSource mediaRequests;

        /** Gets the test media resource provider. / 시험 미디어 리소스 공급자를 반환한다. */
        public MediaRequestSource getMediaRequestSource() {
            return mediaRequests;
        }

        /** Returns the test output driver when configured. / 설정이 있을 때 시험 출력 드라이버를 반환한다.
         * @return optional fixture output / 선택 시험 출력 */
        public AudioOutputFactory getAudioOutputFactory() {
            return audioOutputFactory;
        }

        /** Returns the fixture activation flag. / 시험 활성화 표시를 반환한다. */
        public boolean hasTransientUserActivation() { return displayActivation; }

        /** Returns the fixture focus flag. / 시험 포커스 표시를 반환한다. */
        public boolean isDisplayCaptureFocused() { return displayFocus; }

        /** Returns the fixture display permission. / 시험 화면 캡처 권한을 반환한다. */
        public boolean allowsDisplayCapture() { return allowDisplay; }

        /** Records the request for the test to answer. / 시험에서 답할 요청을 보관한다. */
        public void chooseDisplayCapture(DisplayCaptureRequest request) { displayRequest = request; }

        /** Gets the optional credential backend. / 선택 자격 증명 백엔드를 반환한다. */
        public CredentialStore getCredentialStore() { return credentialStore; }

        /** Records an account choice for the test to accept or decline. / 시험에서 승인하거나 거절할 계정 선택을 보관한다. */
        public void chooseCredential(CredentialRequest request) { credentialRequest = request; }

        /** Records that silent access was blocked. / 묵시적 접근을 차단했음을 기록한다. */
        public void preventSilentCredentials(String origin) { preventSilent = true; }

        /** Gets the simulated component's blocking flag. / 모의 컴포넌트의 접근 차단 표시를 반환한다. */
        public boolean blocksSilentCredentials(String origin) { return preventSilent; }

        /** Records the share notification for inspection. / 시험에서 확인할 공유 알림을 기록한다. */
        public void credentialShared(String origin) { credentialSharedOrigin = origin; }

        /** Grants the requested synthetic devices in capture-enabled fixtures. / 캡처를 켠 시험에서 요청한 합성 장치를 허용한다.
         * @param camera camera request / 카메라 요청
         * @param microphone microphone request / 마이크 요청
         * @return true if the fixture grants the kinds requested / 시험이 요청한 종류를 허용하면 true */
        public boolean allowsMediaCapture(boolean camera, boolean microphone) {
            return captureProvider != null && (!camera || allowCamera) && (camera || microphone);
        }

        /** Returns the document visibility flag. / 문서의 가시성 표시를 반환한다. */
        public boolean isDocumentVisible() {
            return visible;
        }

        /** Returns the selected fixture permission for camera enumeration. / 지정한 카메라 열거 시험 권한을 반환한다. */
        public boolean allowsMediaDeviceEnumeration(boolean camera) {
            return !camera || listCameras;
        }

        /** Returns the current synthetic device provider. / 현재 합성 장치 공급자를 반환한다.
         * @return configured provider or null / 설정한 공급자 또는 null */
        public MediaCaptureProvider getMediaCaptureProvider() {
            return captureProvider;
        }

        /** Returns the currently enabled test video module. / 현재 켠 시험 비디오 모듈을 반환한다. */
        public VideoProvider getVideoProvider() {
            return videoProvider;
        }

        /** Returns the mocked isolation capability. / 시험용 격리 권한을 반환한다. */
        public boolean isCrossOriginIsolated() {
            return isolated;
        }

        /**
         * Returns the manual scheduler.
         * <p>
         * 수동 스케줄러를 반환한다.
         *
         * @return the scheduler / 스케줄러
         */
        public Scheduler getScheduler() {
            return scheduler;
        }

        /**
         * Returns the fake request service.
         * <p>
         * 가짜 요청 서비스를 반환한다.
         *
         * @return the service or null / 서비스 또는 null
         */
        public WebRequestSource getWebRequestSource() {
            if (!hasSource) {
                return null;
            }
            if (streaming) {
                return new StreamingSource();
            }
            return new WebRequestSource() {
                public Call start(WebRequest request, Callback callback) {
                    Started s = new Started(request, callback);
                    started.add(s);
                    if (immediate != null) callback.onComplete(immediate);
                    return s;
                }
            };
        }

        /**
         * A request service that also streams; it records what the page starts.
         * <p>
         * 스트리밍도 하는 요청 서비스. 페이지가 시작하는 것을 기록한다.
         */
        private final class StreamingSource implements WebRequestSource, StreamingWebRequestSource {
            /**
             * Records an ordinary request.
             * <p>
             * 보통 요청을 기록한다.
             *
             * @param request  the request / 요청
             * @param callback the receiver / 받는 쪽
             * @return the handle / 핸들
             */
            public Call start(WebRequest request, Callback callback) {
                Started s = new Started(request, callback);
                started.add(s);
                return s;
            }

            /**
             * Records a stream.
             * <p>
             * 스트림을 기록한다.
             *
             * @param request  the request / 요청
             * @param listener the receiver / 받는 쪽
             * @return the handle / 핸들
             */
            public Call startStream(WebRequest request, StreamingWebRequestSource.Listener listener) {
                StreamStarted s = new StreamStarted(request, listener);
                streams.add(s);
                return s;
            }
        }

        /**
         * Returns the scripting flag.
         * <p>
         * 스크립트 사용 표시를 반환한다.
         *
         * @return true if scripts run / 스크립트를 실행하면 true
         */
        public boolean isScriptingEnabled() {
            return scripting;
        }
    }

    /** The environment. / 환경. */
    final Env env = new Env();

    /** The page scripts. / 페이지 스크립트. */
    final PageScripts scripts;

    /** The console lines of the page. / 페이지의 콘솔 줄. */
    final List<String> console = new ArrayList<String>();

    /**
     * Loads a page.
     * <p>
     * 페이지를 로드한다.
     *
     * @param url  the page URL / 페이지 URL
     * @param html the markup / 마크업
     */
    WebFixture(String url, String html) {
        this(url, html, false);
    }

    /**
     * Loads a page with the specified isolation capability.
     * <p>
     * 지정한 격리 권한으로 페이지를 로드한다.
     *
     * @param url page URL / 페이지 URL
     * @param html page markup / 페이지 마크업
     * @param isolated whether shared memory is available / 공유 메모리를 사용할 수 있는지 여부
     */
    private WebFixture(String url, String html, boolean isolated) {
        env.isolated = isolated;
        Document doc = Document.createHtmlDocument();
        doc.setMarkupSupport(new HtmlMarkupSupport());
        CssSelectorEngine.install(doc);
        doc.setUrl(url);
        scripts = new PageScripts(doc, env);
        scripts.getRealm().setConsole(new ConsoleHook() {
            public void message(String level, String text) {
                console.add(level + ": " + text);
            }
        });
        HtmlParser parser = new HtmlParser(doc, html);
        parser.setScripting(true);
        parser.setListener(scripts.createParserListener());
        scripts.parsingStarted();
        parser.run();
        scripts.completeParsing();
        run();
    }

    /**
     * Loads an empty page at the usual test address.
     * <p>
     * 보통의 시험 주소의 빈 페이지를 로드한다.
     */
    WebFixture() {
        this(false);
    }

    /** Loads the default page with the specified capability. / 지정한 권한으로 기본 페이지를 로드한다. */
    WebFixture(boolean isolated) {
        this("http://example.test/dir/page.html", "<html><body><div id=out></div></body></html>", isolated);
    }

    /**
     * Lets the page process everything that was queued (and the timers that are due now).
     * <p>
     * 줄 선 모든 일(과 지금 기한이 된 타이머)을 페이지가 처리하게 한다.
     */
    void run() {
        env.scheduler.advance(0);
    }

    /**
     * Moves the manual clock and lets the page process what becomes due.
     * <p>
     * 수동 시계를 옮기고 기한이 된 일을 페이지가 처리하게 한다.
     *
     * @param ms the milliseconds / 밀리초
     */
    void advance(long ms) {
        env.scheduler.advance(ms);
    }

    /**
     * Runs script text as a page task and returns its completion value as a string (null if it threw).
     * <p>
     * 스크립트 텍스트를 페이지 작업으로 실행하고 완료 값을 문자열로 반환한다(던졌으면 null).
     *
     * @param code the script / 스크립트
     * @return the value or null / 값 또는 null
     */
    String js(String code) {
        return scripts.evaluate(code, "test");
    }

    /**
     * Answers the request with the given index with a complete response, on the test thread, then lets the page process it.
     * <p>
     * 주어진 순번의 요청에 완전한 응답으로 시험 스레드에서 응답한 뒤 페이지가 처리하게 한다.
     *
     * @param index    the index of the request / 요청의 순번
     * @param response the response / 응답
     */
    void answer(int index, WebResponse response) {
        env.started.get(index).callback.onComplete(response);
        run();
    }

    /**
     * Lets stream number <code>index</code> answer with a response head and runs the page tasks.
     * <p>
     * <code>index</code> 번째 스트림이 응답 머리로 답하게 하고 페이지 작업을 실행한다.
     *
     * @param index  the stream / 스트림
     * @param status the status code / 상태 코드
     * @param type   the Content-Type or null / Content-Type 또는 null
     * @return what the listener answered: true if it wants the body / 받는 쪽의 답: 본문을 원하면 true
     */
    boolean streamHead(int index, int status, String type) {
        WebResponse head = response(status, type, "");
        head.setUrl("http://example.test/dir/stream");
        boolean wanted = env.streams.get(index).listener.onHeaders(head);
        run();
        return wanted;
    }

    /**
     * Sends a piece of the body of stream number <code>index</code> (UTF-8) and runs the page tasks.
     * <p>
     * <code>index</code> 번째 스트림의 본문 조각을 보내고(UTF-8) 페이지 작업을 실행한다.
     *
     * @param index the stream / 스트림
     * @param text  the piece / 조각
     */
    void streamData(int index, String text) {
        byte[] b = Encodings.utf8(text);
        env.streams.get(index).listener.onData(b, b.length);
        run();
    }

    /**
     * Ends stream number <code>index</code> and runs the page tasks.
     * <p>
     * <code>index</code> 번째 스트림을 끝내고 페이지 작업을 실행한다.
     *
     * @param index the stream / 스트림
     * @param end   the end / 끝
     */
    void streamEnd(int index, WebResponse end) {
        env.streams.get(index).listener.onEnd(end);
        run();
    }

    /**
     * Creates an ordinary response.
     * <p>
     * 일반적인 응답을 만든다.
     *
     * @param status the status / 상태
     * @param type   the Content-Type / Content-Type
     * @param body   the body text (UTF-8) / 본문 텍스트(UTF-8)
     * @return the response / 응답
     */
    static WebResponse response(int status, String type, String body) {
        WebResponse r = new WebResponse(WebResponse.TYPE_BASIC);
        r.setStatus(status, status == 200 ? "OK" : "Status " + status);
        r.setUrl("http://example.test/dir/data");
        byte[] bytes = Encodings.utf8(body);
        r.setBody(bytes);
        r.setDeclaredLength(bytes.length);
        if (type != null) {
            r.addHeader("Content-Type", type);
        }
        r.addHeader("Content-Length", String.valueOf(bytes.length));
        return r;
    }

    /**
     * Returns the console lines joined with a bar.
     * <p>
     * 콘솔 줄을 세로줄로 이어서 반환한다.
     *
     * @return the lines / 줄들
     */
    String log() {
        StringBuilder sb = new StringBuilder();
        // 기록한 콘솔 줄을 세로줄로 잇는다.
        for (int i = 0; i < console.size(); i++) {
            if (i > 0) {
                sb.append('|');
            }
            sb.append(console.get(i));
        }
        return sb.toString();
    }
}
