package org.duckdns.hjow.swingwebpanel.core;

import org.duckdns.hjow.swingwebpanel.DisplayCaptureRequest;
import org.duckdns.hjow.swingwebpanel.CredentialRequest;
import org.duckdns.hjow.swingwebpanel.credential.CredentialStore;

import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Vector;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.content.ContentClassifier;
import org.duckdns.hjow.swingwebpanel.FileReadLimits;
import org.duckdns.hjow.swingwebpanel.ScriptExecutionPolicy;
import org.duckdns.hjow.swingwebpanel.content.ContentKind;
import org.duckdns.hjow.swingwebpanel.content.ContentType;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.NotificationRequest;
import org.duckdns.hjow.swingwebpanel.js.host.BrowsingContext;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.js.host.structured.ClonedValue;
import org.duckdns.hjow.swingwebpanel.js.host.structured.HostMessageValues;
import org.duckdns.hjow.swingwebpanel.media.capture.JavaSoundCapture;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider;
import org.duckdns.hjow.swingwebpanel.net.BlobUrlStore;
import org.duckdns.hjow.swingwebpanel.net.CancelToken;
import org.duckdns.hjow.swingwebpanel.net.CancelledException;
import org.duckdns.hjow.swingwebpanel.net.ContentSecurityPolicy;
import org.duckdns.hjow.swingwebpanel.net.CookieStore;
import org.duckdns.hjow.swingwebpanel.net.RequestHeaders;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.SchemePolicy;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;
import org.duckdns.hjow.swingwebpanel.storage.LocalStorageManager;
import org.duckdns.hjow.swingwebpanel.storage.SessionStorage;
import org.duckdns.hjow.swingwebpanel.storage.StorageEntry;

/**
 * All state of one browser component: user agent, extra headers, JavaScript flag, the confirmed page, history, status text and
 * progress. It is the heart of the behavior described in <code>docs/API_CONTRACT.md</code>; {@code SwingWebPanel} is only a thin
 * Swing wrapper around it. Every method may be called from any thread. Navigation is asynchronous: a request number is
 * taken, a {@link PageLoader} runs on the component's document thread, and the result is committed only if its number is
 * still the current one. The confirmed page (URL, source, history position) is replaced in one step, so readers never see a
 * half-updated state. Observers are told on the event dispatch thread.
 * <p>
 * 브라우저 컴포넌트 하나의 모든 상태: User-Agent, 추가 헤더, JavaScript 설정, 확정된 페이지, 이력, 상태 메시지, 진행률.
 * <code>docs/API_CONTRACT.md</code> 에 적힌 동작의 핵심이며 {@code SwingWebPanel} 은 이것을 감싼 얇은 Swing 껍데기이다.
 * 모든 메서드는 어느 스레드에서나 호출할 수 있다. 이동은 비동기이다: 요청 번호를 받고, {@link PageLoader} 가 컴포넌트의 문서 스레드에서
 * 실행되며, 결과의 번호가 여전히 현재일 때만 확정한다. 확정된 페이지(URL, 원문, 이력 위치)는 한 번에 교체되므로 읽는 쪽이 반쯤 바뀐
 * 상태를 볼 수 없다. 관찰자에게는 이벤트 디스패치 스레드에서 알린다.
 */
public final class BrowserSession implements FormSubmitSink {

    /**
     * Default user agent used when none was set (API contract 5.1).
     * <p>
     * 지정하지 않았을 때 쓰는 기본 User-Agent(API 계약 5.1).
     */
    public static final String DEFAULT_USER_AGENT = Version.DEFAULT_USER_AGENT;

    /**
     * Guards the confirmed page, the history and the navigation start.
     * <p>
     * 확정된 페이지, 이력, 이동 시작을 보호하는 잠금.
     */
    private final Object lock = new Object();

    /** Shared-memory cluster token for this component. / 이 컴포넌트의 공유 메모리 클러스터 토큰. */
    private final Object sharedMemoryCluster = new Object();

    /**
     * Strategy that loads pages.
     * <p>
     * 페이지를 읽는 전략.
     */
    private final PageLoader loader;
    /** The component's registered object URLs when standard services are attached. / 표준 서비스가 연결된 컴포넌트의 등록 객체 URL. */
    private volatile BlobUrlStore blobUrls;

    /**
     * Shares the resource loader's object URL store with navigation.
     * <p>
     * 리소스 로더의 객체 URL 저장소를 이동에 연결한다.
     *
     * @param store the store for this component / 이 컴포넌트의 저장소
     */
    void bindBlobUrls(BlobUrlStore store) {
        blobUrls = store;
    }

    /**
     * Request numbering and the document thread.
     * <p>
     * 요청 번호 발급과 문서 스레드.
     */
    private final NavigationController nav;

    /** Opens new windows for the pages, or null if the component has none (plan item P31-08). / 페이지를 위해 새 창을 연다. 컴포넌트에 없으면 null(계획 P31-08). */
    private volatile WindowOpener windowOpener;

    /** True if a window that a page asks for without an action of the user is not opened (API contract 5.28). / 페이지가 사용자의 조작 없이 요청한 창을 열지 않으면 true(API 계약 5.28). */
    private volatile boolean popupBlocking = true;

    /** The time (system clock, milliseconds) until which the last action of the user counts as an activation; 0 if none or consumed. / 사용자의 마지막 조작이 활성화로 인정되는 시각(시스템 시계, 밀리초). 없거나 소비했으면 0. */
    private long activationUntil;
    /** The page whose top-level document is in fullscreen, or null; guarded by the session lock. / 최상위 문서가 전체 화면인 페이지. 없으면 null. 세션 잠금으로 보호한다. */
    private PageRuntime fullscreenPage;
    /** What tells the component about a fullscreen change. / 전체 화면 변경을 컴포넌트에 알리는 것. */
    private Runnable fullscreenHandler;
    /** The page whose pointer lock is active, or null. / 포인터 잠금이 켜진 페이지. 없으면 null. */
    private PageRuntime pointerLockPage;
    /** Host input controller implementing component-local pointer lock. / 컴포넌트 영역 포인터 잠금을 구현하는 호스트 입력 제어기. */
    private PointerLockHandler pointerLockHandler;
    /** Whether the host has granted notifications for this component. / 이 컴포넌트가 알림을 허용했으면 true. */
    private volatile boolean notificationsEnabled;

    /** Origin-partitioned virtual file system owned by this component. / 이 컴포넌트가 소유한 오리진별 가상 파일 시스템. */
    private final org.duckdns.hjow.swingwebpanel.storage.FileSystemStore files = new org.duckdns.hjow.swingwebpanel.storage.FileSystemStore();
    /** Host display for granted notifications. / 허용된 알림의 호스트 표시부. */
    private volatile NotificationHandler notificationHandler;

    /** Adapter that lets the component present a one-time display capture selection. / 컴포넌트가 일회성 화면 캡처를 선택하게 하는 어댑터. */
    private volatile DisplayCaptureHandler displayCaptureHandler;

    /** The Swing host's display capture selection callback. / Swing 호스트의 화면 캡처 선택 콜백. */
    public interface DisplayCaptureHandler {
        /** Tells whether the containing Swing window is focused. / 문서를 담은 Swing 창에 포커스가 있는지 반환한다. */
        boolean hasFocus();

        /** Offers the request to the host chooser. / 호스트 선택 창에 요청을 제안한다. */
        void choose(DisplayCaptureRequest request);
    }

    /** Opens a host-operated account consent interface. / 호스트가 조작하는 계정 동의 화면을 연다. */
    public interface CredentialHandler {
        /** Offers an account choice or storage consent to the user. / 사용자에게 계정 선택 또는 저장 동의를 제안한다. */
        void choose(CredentialRequest request);
    }

    /**
     * Displays a granted page notification on the host.
     * <p>
     * 허용된 페이지 알림을 호스트에 표시한다.
     */
    public interface NotificationHandler {
        /** Displays a request on its Swing host. / Swing 호스트에 요청을 표시한다.
         * @param request notification request / 알림 요청 */
        void show(NotificationRequest request);
    }

    /**
     * Receives pointer-lock requests from a page and releases the current lock.
     * <p>
     * 페이지의 포인터 잠금 요청을 받고 현재 잠금을 푼다.
     */
    public interface PointerLockHandler {
        /** Locks on the element and returns whether the host accepted. / 요소에 잠그고 호스트가 받아들였는지 반환한다.
         * @param target locked element / 잠글 요소
         * @return true if accepted / 받아들였으면 true */
        boolean lock(Element target);
        /** Releases the component's pointer state. / 컴포넌트의 포인터 상태를 푼다. */
        void unlock();
    }

    /** How long an action of the user allows a page to open a window, in milliseconds (the transient activation duration). / 사용자의 조작이 페이지의 창 열기를 허용하는 시간(밀리초, 일시적 활성화 시간). */
    private static final long ACTIVATION_MILLIS = 5000L;

    /** The context of the document that opened this window with <code>window.open</code>, or null. / <code>window.open</code> 으로 이 창을 연 문서의 문맥. 없으면 null. */
    private volatile BrowsingContext opener;

    /** The target name that this window was opened with, or the empty string. / 이 창을 열 때 준 대상 이름. 없으면 빈 문자열. */
    private volatile String windowName = "";

    /** The windows that can reach each other through their openers; a window starts alone. / opener 를 통해 서로 닿을 수 있는 창들. 창은 혼자로 시작한다. */
    private volatile WindowGroup group = new WindowGroup();

    /** True while the window shows the first empty document of a window that a page opened. / 페이지가 연 창의 처음 빈 문서를 보이는 동안 true. */
    private volatile boolean initialDocument;

    /** The opener policy value that the first empty document took over from the opening window. / 처음 빈 문서가 여는 창에서 이어받은 opener 정책 값. */
    private volatile String creatorOpenerPolicy = "unsafe-none";

    /** The origin address that the first empty document took over. / 처음 빈 문서가 이어받은 오리진 주소. */
    private volatile String creatorOriginUrl;

    /**
     * Observer of state changes, or null.
     * <p>
     * 상태 변경 관찰자. 없으면 null.
     */
    private volatile SessionListener listener;

    /**
     * The dispatcher that receives the console output of the pages of this session, or null when nobody listens (a session without a
     * component); then the pages keep the default console, which writes to standard output.
     * <p>
     * 이 세션의 페이지가 쓰는 콘솔 출력을 받는 통지기. 듣는 쪽이 없으면(컴포넌트 없는 세션) null 이며, 그러면 페이지는 표준 출력에 쓰는
     * 기본 콘솔을 그대로 둔다.
     */
    private volatile ConsoleDispatcher consoles;

    /** Dispatcher shared by documents of the component. / 컴포넌트의 문서들이 공유하는 메시지 통지기. */
    private volatile WebMessageDispatcher webMessages;

    /**
     * Installs the component's dispatcher for its subsequent documents.
     * <p>
     * 이후 문서에 적용할 컴포넌트 통지기를 설치한다.
     *
     * @param dispatcher component message dispatcher / 컴포넌트 메시지 통지기
     */
    public void setWebMessageDispatcher(WebMessageDispatcher dispatcher) {
        webMessages = dispatcher;
    }

    /** Returns the dispatcher for installed documents. / 설치한 문서의 메시지 통지기를 반환한다. */
    WebMessageDispatcher webMessageDispatcher() {
        return webMessages;
    }

    /**
     * Sets the dispatcher that receives the console output of the pages of this session; pages created later use it.
     * <p>
     * 이 세션의 페이지가 쓰는 콘솔 출력을 받는 통지기를 지정한다. 그 뒤에 만들어지는 페이지가 사용한다.
     *
     * @param dispatcher the dispatcher or null / 통지기 또는 null
     */
    public void setConsoleDispatcher(ConsoleDispatcher dispatcher) {
        this.consoles = dispatcher;
    }

    /**
     * Returns the dispatcher of the console output, or null.
     * <p>
     * 콘솔 출력의 통지기를 반환한다. 없으면 null.
     *
     * @return the dispatcher or null / 통지기 또는 null
     */
    ConsoleDispatcher consoleDispatcher() {
        return consoles;
    }

    /**
     * Cookies of this component; they survive <code>clean()</code> and are forgotten by <code>dispose()</code>.
     * <p>
     * 이 컴포넌트의 쿠키. <code>clean()</code> 후에도 유지되고 <code>dispose()</code> 로 잊는다.
     */
    private final CookieStore cookies;

    /**
     * The sessionStorage of this component (one area per origin, in memory).
     * <p>
     * 이 컴포넌트의 sessionStorage(오리진마다 영역 하나, 메모리).
     */
    private final SessionStorage sessionStorage = new SessionStorage();

    /**
     * The state of the mouse pointer (buttons, active document, pointer capture), shared by the input handler and the scripts of the pages.
     * <p>
     * 마우스 포인터의 상태(버튼, 활성 문서, 포인터 캡처). 입력 처리기와 페이지의 스크립트가 공유한다.
     */
    private final PagePointers pointers = new PagePointers();

    /**
     * Whether the documents count as visible to the user (the component is on the screen); it starts true and follows the showing state of the
     * component after its first change.
     * <p>
     * 문서를 사용자에게 보이는 것으로 치는지(컴포넌트가 화면에 있는지). true 로 시작하며 컴포넌트의 보임 상태가 처음 바뀐 뒤부터 그것을 따른다.
     */
    private volatile boolean documentVisible = true;

    /**
     * Whether the host says that it has a network connection (<code>navigator.onLine</code>); it starts true.
     * <p>
     * 호스트가 네트워크 연결이 있다고 하는지(<code>navigator.onLine</code>). true 로 시작한다.
     */
    private volatile boolean online = true;

    /**
     * The process-wide localStorage manager.
     * <p>
     * 프로세스 공용 localStorage 관리자.
     */
    private final LocalStorageManager localStorage;
    /** Service Workers scoped to this component and its cookie and networking state. / 이 컴포넌트의 쿠키 및 네트워크 상태에 속하는 Service Worker. */
    private final org.duckdns.hjow.swingwebpanel.js.worker.ServiceWorkerRegistry serviceWorkers =
            new org.duckdns.hjow.swingwebpanel.js.worker.ServiceWorkerRegistry();

    /** Returns this component's Service Worker registry for its documents. / 이 컴포넌트 문서에 Service Worker 등록부를 반환한다. */
    public org.duckdns.hjow.swingwebpanel.js.worker.ServiceWorkerRegistry serviceWorkers() {
        return serviceWorkers;
    }

    /**
     * Receives navigations that must be downloaded, or null.
     * <p>
     * 다운로드해야 하는 이동을 받는 핸들러. 없으면 null.
     */
    private volatile DownloadHandler downloadHandler;

    /** System clipboard writer installed by the component. / 컴포넌트가 설치한 시스템 클립보드 쓰기. */
    private volatile ClipboardSink clipboardSink;
    /** System clipboard reader installed by the component. / 컴포넌트가 설치한 시스템 클립보드 읽기. */
    private volatile ClipboardSource clipboardSource;

    /**
     * Extra request headers (user agent excluded).
     * <p>
     * 추가 요청 헤더(User-Agent 제외).
     */
    private final RequestHeaders headers = new RequestHeaders();

    /**
     * The history; its last confirmed position is the current page.
     * <p>
     * 이력. 확정된 현재 위치가 현재 페이지이다.
     */
    private final History history = new History(PageSnapshot.blank());

    /**
     * The confirmed page.
     * <p>
     * 확정된 페이지.
     */
    private volatile PageSnapshot current = PageSnapshot.blank();

    /** The top-level browsing context of this component across document changes. / 문서가 바뀌어도 유지되는 컴포넌트 최상위 브라우징 문맥. */
    private final TopContext topContext = new TopContext(this);

    /**
     * Additional text appended to the User-Agent sent in requests.
     * <p>
     * 요청에 실어 보내는 User-Agent의 추가값.
     */
    private volatile String userAgent = "";

    /**
     * JavaScript flag.
     * <p>
     * JavaScript 설정.
     */
    private volatile boolean javascriptEnabled = true;
    /** Host CSP captured when a top-level navigation starts. / 최상위 탐색이 시작할 때 확보하는 호스트 CSP. */
    private volatile String hostContentSecurityPolicy = "";
    /** Current host restriction on script execution. / 현재 호스트의 스크립트 실행 제한. */
    private volatile ScriptExecutionPolicy scriptExecutionPolicy = ScriptExecutionPolicy.DEFAULT;
    /** Limits captured when the user begins a file selection or drop. / 사용자가 파일 선택이나 드롭을 시작할 때 확보하는 한도. */
    private volatile FileReadLimits fileReadLimits = FileReadLimits.DEFAULT;
    /** Per-origin camera and microphone grants, guarded by the session lock. / 세션 잠금으로 보호하는 오리진별 카메라 및 마이크 권한. */
    private final Map<Origin, Integer> mediaCaptureGrants = new HashMap<Origin, Integer>();
    /** Component provider for newly opened capture devices. / 새로 여는 캡처 장치의 컴포넌트 공급자. */
    private volatile MediaCaptureProvider mediaCaptureProvider = JavaSoundCapture.INSTANCE;
    /** Private component salt used by origin-scoped device identifiers. / 오리진별 장치 식별자에 쓰는 컴포넌트 비공개 salt. */
    private final String mediaDeviceIdSalt = java.util.UUID.randomUUID().toString();
    /** Host-supplied credential storage, absent by default. / 호스트가 제공한 자격 증명 저장소. 기본값은 없음. */
    private volatile CredentialStore credentialStore;
    /** Host's account consent handler. / 호스트의 계정 동의 처리기. */
    private volatile CredentialHandler credentialHandler;
    /** Origins whose documents explicitly disabled silent access. / 문서가 묵시적 접근을 명시적으로 막은 오리진. */
    private final Set<String> blockedSilentCredentials = new HashSet<String>();

    /**
     * The request number of the navigation that produced the confirmed page. While it is still the current request number nothing else is
     * loading, so a navigation inside the page keeps the page's own request (and so the page's scripts) alive. Guarded by the lock.
     * <p>
     * 확정된 페이지를 만든 이동의 요청 번호. 이것이 아직 현재 요청 번호이면 다른 읽기가 진행 중이지 않으므로, 페이지 안의 이동은 페이지 자신의
     * 요청(과 그 스크립트)을 살려 둔다. 잠금으로 보호한다.
     */
    private volatile int confirmedRequestId = -1;

    /** Current and still-parsing script hosts, guarded by lock. / lock으로 보호하는 현재 및 파싱 중 스크립트 호스트. */
    private final Set<PageRuntime> runtimes = new HashSet<PageRuntime>();

    /** Most recently installed top-level script runtime, guarded by lock. / 최근 설치한 최상위 스크립트 환경. lock으로 보호한다. */
    private PageRuntime installedMessageRuntime;

    /** Navigation id of the installed message runtime. / 설치한 메시지 환경의 이동 번호. */
    private int installedMessageRequest;

    /**
     * Status bar text.
     * <p>
     * 상태바 메시지.
     */
    private volatile String statusText = "";

    /** Optional hover overlay, leaving the loading status intact. / 로딩 상태를 보존하는 선택적 링크 호버 표시. */
    private volatile String hoverText;

    /** Counts requested navigations, even before their pages commit. / 페이지 확정 전까지 포함한 이동 요청 횟수. */
    private volatile long navigationCount;

    /**
     * Progress: 0 to 100 or -1 when indeterminate.
     * <p>
     * 진행률: 0~100, 불확정이면 -1.
     */
    private volatile int progress = 100;

    /**
     * The progress at which a confirmed page starts to load its resources: the body (0 to 50) was received and parsed.
     * <p>
     * 확정된 페이지가 리소스를 로딩하기 시작하는 진행률: 본문(0~50)을 받아 해석했다.
     */
    private static final int LOAD_START_PERCENT = 50;

    /**
     * The highest progress while resources are still loading; the progress reaches 100 only when everything ended.
     * <p>
     * 리소스를 아직 로딩하는 동안의 최고 진행률. 모두 끝나야만 100 에 이른다.
     */
    private static final int LOAD_END_PERCENT = 94;

    /**
     * True once a {@link PageView} reports the loading of confirmed pages to this session; without a view nobody could finish the progress
     * of a page after confirmation, so the progress ends at confirmation.
     * <p>
     * {@link PageView} 가 확정된 페이지의 로딩을 이 세션에 보고하면 true. 뷰가 없으면 확정 뒤에 페이지의 진행률을 마무리할 곳이 없으므로
     * 진행률은 확정 때 끝난다.
     */
    private volatile boolean viewAttached;

    /**
     * Asked before a form is sent again, or null.
     * <p>
     * 폼을 다시 보내기 전에 묻는 확인기. 없으면 null.
     */
    private volatile ResubmitConfirmer resubmitConfirmer;

    /**
     * Guards the progress of the loading after a page was confirmed ({@link #loadTracked}, {@link #loadDone}, {@link #loadPercent}).
     * <p>
     * 페이지가 확정된 뒤의 로딩 진행률({@link #loadTracked}, {@link #loadDone}, {@link #loadPercent})을 보호한다.
     */
    private final Object loadLock = new Object();

    /**
     * The document whose loading progress is being reported (compared by identity), or null.
     * <p>
     * 로딩 진행률을 보고 중인 문서(동일성으로 비교). 없으면 null.
     */
    private Object loadTracked;

    /**
     * The document whose loading ended; later reports for it are ignored, so a script that starts an image after the load event does not
     * bring the progress back.
     * <p>
     * 로딩이 끝난 문서. 이 문서에 대한 이후의 보고는 무시하므로, load 이벤트 뒤에 스크립트가 이미지를 시작해도 진행률이 되돌아가지 않는다.
     */
    private Object loadDone;

    /**
     * The progress of the document being tracked; it never decreases while the page loads.
     * <p>
     * 추적 중인 문서의 진행률. 페이지를 로딩하는 동안 줄어들지 않는다.
     */
    private int loadPercent;

    /**
     * Set once the session was disposed.
     * <p>
     * 세션이 폐기되면 true.
     */
    private volatile boolean disposed;

    /**
     * True if the cookie store belongs to a jar that other components share; it is then left alone at dispose.
     * <p>
     * 쿠키 저장소가 다른 컴포넌트와 공유하는 저장소이면 true. 이때는 폐기할 때 건드리지 않는다.
     */
    private volatile boolean cookiesShared;

    /**
     * Whether scripts may close the window of a component that the host created (API contract 5.23).
     * <p>
     * 호스트가 만든 컴포넌트의 창을 스크립트가 닫을 수 있는지 여부(API 계약 5.23).
     */
    private volatile boolean rootWindowClosingEnabled;

    /**
     * True if web content created this window (the "is created by web content" flag of the HTML Standard): scripts may then close it
     * whatever {@link #rootWindowClosingEnabled} says, and closing it never ends the program.
     * <p>
     * 웹 콘텐츠가 이 창을 만들었으면 true(HTML 표준의 "is created by web content" 표시). 이때는 {@link #rootWindowClosingEnabled} 와 상관없이
     * 스크립트가 닫을 수 있고, 닫아도 프로그램을 끝내지 않는다.
     */
    private volatile boolean createdByWebContent;

    /**
     * True while a script closes the window (the "is closing" flag of the HTML Standard); written under {@link #lock}. It belongs to
     * the window, not to a page: a navigation of the page does not clear it.
     * <p>
     * 스크립트가 창을 닫는 동안 true(HTML 표준의 "is closing" 표시). {@link #lock} 을 쥐고 쓴다. 페이지가 아니라 창의 상태이므로 페이지의 이동으로는
     * 풀리지 않는다.
     */
    private volatile boolean windowClosing;

    /**
     * Serial of the accepted close request; a host action that cancels the closing changes it, so that the queued work of the old
     * request does nothing. Guarded by {@link #lock}.
     * <p>
     * 받아들인 닫기 요청의 일련번호. 닫기를 취소하는 호스트 조작이 이 값을 바꾸므로 옛 요청의 대기 작업은 아무것도 하지 않는다. {@link #lock} 으로 보호한다.
     */
    private int closeSerial;

    /**
     * Receives the accepted close requests of this window, or null.
     * <p>
     * 이 창의 받아들인 닫기 요청을 받는 처리기. 없으면 null.
     */
    private volatile WindowCloseHandler closeHandler;

    /**
     * Progress sink handed to loaders.
     * <p>
     * 로더에 건네는 진행률 대상.
     */
    private final ProgressSink sink = new ProgressSink() {
        /**
         * Applies a report if its request is still current.
         * <p>
         * 요청이 여전히 현재이면 보고를 반영한다.
         *
         * @param requestId  request number / 요청 번호
         * @param statusText status text / 상태 메시지
         * @param progress   progress / 진행률
         */
        public void report(int requestId, String statusText, int progress) {
            if (nav.isCurrent(requestId) && !disposed) {
                updateStatus(statusText, progress);
            }
        }
    };

    /**
     * Creates a session with its own cookie store.
     * <p>
     * 자기만의 쿠키 저장소를 가진 세션을 만든다.
     *
     * @param loader   strategy that loads pages, not null / 페이지를 읽는 전략(null 불가)
     * @param listener observer or null / 관찰자 또는 null
     */
    public BrowserSession(PageLoader loader, SessionListener listener) {
        this(loader, listener, new CookieStore());
    }

    /**
     * Creates a session that uses the given cookie store (the same store that its page loader uses).
     * <p>
     * 주어진 쿠키 저장소(페이지 로더가 쓰는 것과 같은 저장소)를 쓰는 세션을 만든다.
     *
     * @param loader   strategy that loads pages, not null / 페이지를 읽는 전략(null 불가)
     * @param listener observer or null / 관찰자 또는 null
     * @param cookies  cookie store of the component, not null / 컴포넌트의 쿠키 저장소(null 불가)
     */
    public BrowserSession(PageLoader loader, SessionListener listener, CookieStore cookies) {
        this(loader, listener, cookies, LocalStorageManager.getInstance());
    }

    /**
     * Creates a session with its own cookie store and a given localStorage manager (used by tests to avoid touching the process-wide one).
     * <p>
     * 쿠키 저장소와 주어진 localStorage 관리자를 쓰는 세션을 만든다(시험이 프로세스 공용 관리자를 건드리지 않도록 쓴다).
     *
     * @param loader   strategy that loads pages, not null / 페이지를 읽는 전략(null 불가)
     * @param listener observer or null / 관찰자 또는 null
     * @param cookies  cookie store of the component, not null / 컴포넌트의 쿠키 저장소(null 불가)
     * @param local    localStorage manager, not null / localStorage 관리자(null 불가)
     */
    public BrowserSession(PageLoader loader, SessionListener listener, CookieStore cookies, LocalStorageManager local) {
        this(loader, listener, cookies, local, null);
    }

    /**
     * Creates a session that runs its document tasks on a given document loop: the session of a window that a page opened shares the
     * loop of its opener (plan item P31-08-a).
     * <p>
     * 주어진 문서 루프에서 문서 작업을 실행하는 세션을 만든다: 페이지가 연 창의 세션은 여는 창의 루프를 함께 쓴다(계획 P31-08-a).
     *
     * @param loader   strategy that loads pages, not null / 페이지를 읽는 전략(null 불가)
     * @param listener observer or null / 관찰자 또는 null
     * @param cookies  cookie store of the component, not null / 컴포넌트의 쿠키 저장소(null 불가)
     * @param local    localStorage manager, not null / localStorage 관리자(null 불가)
     * @param loop     the document loop to share, or null for a loop of its own / 함께 쓸 문서 루프. 자기 루프이면 null
     */
    public BrowserSession(PageLoader loader, SessionListener listener, CookieStore cookies, LocalStorageManager local, DocumentLoop loop) {
        if (loader == null || cookies == null || local == null) {
            throw new IllegalArgumentException("loader, cookies and localStorage manager must not be null");
        }
        this.loader = loader;
        this.listener = listener;
        this.cookies = cookies;
        this.localStorage = local;
        this.nav = new NavigationController(loop);
        group.add(this);
    }

    /**
     * Returns the document loop of this session, so that a window opened by one of its pages can share it.
     * <p>
     * 이 세션의 문서 루프를 반환한다. 이 세션의 페이지가 연 창이 함께 쓸 수 있게 한다.
     *
     * @return the loop / 루프
     */
    public DocumentLoop documentLoop() {
        return nav.loop();
    }

    /**
     * Sets what opens new windows for the pages of this session.
     * <p>
     * 이 세션의 페이지를 위해 새 창을 여는 것을 정한다.
     *
     * @param opener the opener, or null if no window can be opened / 여는 것. 창을 열 수 없으면 null
     */
    public void setWindowOpener(WindowOpener opener) {
        windowOpener = opener;
    }

    /**
     * Turns the popup blocker on or off (API contract 5.28).
     * <p>
     * 팝업 차단을 켜거나 끈다(API 계약 5.28).
     *
     * @param enabled true to block windows that a page asks for without an action of the user / 페이지가 사용자의 조작 없이 요청한 창을
     *                막으려면 true
     * @return true if the value changed / 값이 바뀌었으면 true
     */
    public boolean setPopupBlockingEnabled(boolean enabled) {
        checkAlive();
        synchronized (lock) {
            if (popupBlocking == enabled) {
                return false;
            }
            popupBlocking = enabled;
            return true;
        }
    }

    /**
     * Tells whether the popup blocker is on.
     * <p>
     * 팝업 차단이 켜져 있는지 알려 준다.
     *
     * @return true if on / 켜져 있으면 true
     */
    public boolean isPopupBlockingEnabled() {
        return popupBlocking;
    }

    /**
     * Notes an action of the user in a page of this window (a press of a mouse button or a key): for a few seconds a page may open one
     * window (the transient activation of the HTML Standard, kept per window).
     * <p>
     * 이 창의 페이지에서 일어난 사용자의 조작(마우스 단추나 키를 누름)을 기록한다: 몇 초 동안 페이지가 창 하나를 열 수 있다(HTML 표준의 일시적
     * 활성화. 창마다 보관한다).
     */
    public void noteUserActivation() {
        synchronized (lock) {
            activationUntil = System.currentTimeMillis() + ACTIVATION_MILLIS;
        }
    }

    /**
     * Uses up the activation of the last action of the user, if it is still valid: one action opens one window.
     * <p>
     * 사용자의 마지막 조작의 활성화가 아직 유효하면 소비한다: 조작 한 번이 창 하나를 연다.
     *
     * @return true if there was a valid activation / 유효한 활성화가 있었으면 true
     */
    public boolean consumeUserActivation() {
        synchronized (lock) {
            boolean valid = hasTransientUserActivation();
            activationUntil = 0;
            return valid;
        }
    }

    /** Reads current transient user activation without consuming it. / 사용자의 일시적 활성화를 소모하지 않고 읽는다. */
    public boolean hasTransientUserActivation() {
        synchronized (lock) {
            return activationUntil != 0 && System.currentTimeMillis() <= activationUntil;
        }
    }

    /**
     * Records the fullscreen state of the top-level document of a page and tells the component when it changes.
     * <p>
     * 페이지 최상위 문서의 전체 화면 상태를 기록하고 바뀌면 컴포넌트에 알린다.
     *
     * @param page   the page that reports / 알리는 페이지
     * @param active true if its document is in fullscreen / 그 문서가 전체 화면이면 true
     */
    void reportFullscreen(PageRuntime page, boolean active) {
        Runnable handler;
        synchronized (lock) {
            boolean before = fullscreenPage != null;
            if (active) {
                fullscreenPage = page;
            } else if (fullscreenPage == page) {
                // 다른 페이지가 이미 차지한 상태는 건드리지 않는다.
                fullscreenPage = null;
            }
            handler = before == (fullscreenPage != null) ? null : fullscreenHandler;
        }
        if (handler != null) {
            handler.run();
        }
    }

    /**
     * Tells whether the top-level document is in fullscreen.
     * <p>
     * 최상위 문서가 전체 화면인지 알려 준다.
     *
     * @return true in fullscreen / 전체 화면이면 true
     */
    public boolean isFullscreen() {
        synchronized (lock) {
            return fullscreenPage != null;
        }
    }

    /**
     * Fully leaves fullscreen for the host or the Escape key; nothing happens outside fullscreen. It may be called from any thread.
     * <p>
     * 호스트나 Esc 키를 위해 전체 화면을 완전히 끝낸다. 전체 화면이 아니면 아무것도 하지 않는다. 어느 스레드에서나 부를 수 있다.
     */
    public void exitFullscreen() {
        final PageRuntime page;
        synchronized (lock) {
            page = fullscreenPage;
        }
        if (page == null) {
            return;
        }
        submitDocumentTask(new Runnable() {
            /** Leaves fullscreen on the document queue. / 문서 큐에서 전체 화면을 끝낸다. */
            public void run() {
                page.fullyExitFullscreen();
            }
        });
    }

    /**
     * Sets what tells the component that the fullscreen state changed. It is called on any thread.
     * <p>
     * 전체 화면 상태가 바뀌었음을 컴포넌트에 알리는 것을 정한다. 어느 스레드에서나 불린다.
     *
     * @param handler the handler / 처리기
     */
    public void setFullscreenHandler(Runnable handler) {
        synchronized (lock) {
            fullscreenHandler = handler;
        }
    }

    /** Requests pointer lock in the component.
     * @param page requesting page / 요청한 페이지
     * @param target element receiving movement events / 이동 이벤트를 받을 요소
     * @return true if the host accepted / 호스트가 받아들였으면 true */
    boolean requestPointerLock(PageRuntime page, Element target) {
        PointerLockHandler handler;
        synchronized (lock) {
            if (pointerLockPage != null && pointerLockPage != page) {
                return false;
            }
            handler = pointerLockHandler;
        }
        if (handler == null || !handler.lock(target)) {
            return false;
        }
        synchronized (lock) {
            pointerLockPage = page;
        }
        return true;
    }

    /** Releases pointer lock and forgets the page that owns it. / 포인터 잠금을 풀고 소유 페이지를 잊는다.
     * @param page page asking for release / 해제를 요청한 페이지 */
    void releasePointerLock(PageRuntime page) {
        PointerLockHandler handler;
        boolean owned;
        synchronized (lock) {
            owned = pointerLockPage == page;
            if (owned) {
                pointerLockPage = null;
            }
            handler = pointerLockHandler;
        }
        if (owned && handler != null) {
            handler.unlock();
        }
    }

    /** Tells whether a page owns pointer lock. / 어떤 페이지가 포인터 잠금을 소유했는지 알려 준다.
     * @return true while pointer lock is active / 포인터 잠금이 켜졌으면 true */
    public boolean isPointerLocked() {
        synchronized (lock) {
            return pointerLockPage != null;
        }
    }

    /** Ends pointer lock as a user close request. / 사용자 닫기 요청으로 포인터 잠금을 끝낸다. */
    public void exitPointerLock() {
        final PageRuntime page;
        synchronized (lock) {
            page = pointerLockPage;
        }
        if (page != null) {
            submitDocumentTask(new Runnable() {
                /** Ends the lock on the document queue. / 문서 큐에서 잠금을 끝낸다. */
                public void run() {
                    page.fullyExitPointerLock();
                }
            });
        }
    }

    /** Sets the component input handler for pointer lock. / 포인터 잠금의 컴포넌트 입력 처리기를 지정한다.
     * @param handler host handler or null / 호스트 처리기 또는 null */
    public void setPointerLockHandler(PointerLockHandler handler) {
        synchronized (lock) {
            pointerLockHandler = handler;
        }
    }

    /** Enables or disables the component-level notification permission. / 컴포넌트 수준 알림 권한을 켜거나 끈다.
     * @param enabled true to grant / 허용하려면 true */
    public void setNotificationsEnabled(boolean enabled) {
        notificationsEnabled = enabled;
    }

    /** Returns the component-level notification permission. / 컴포넌트 수준 알림 권한을 반환한다.
     * @return true if granted / 허용했으면 true */
    public boolean isNotificationsEnabled() {
        return notificationsEnabled;
    }

    /** Updates the host permission while the component session is open. / 컴포넌트 세션이 열려 있는 동안 호스트 권한을 변경한다. */
    public void setFileSystemApiEnabled(boolean enabled) {
        synchronized (lock) {
            if (disposed) { // 세션 폐기와 설정 동작을 같은 잠금으로 직렬화한다.
                throw new IllegalStateException("the component is disposed");
            }
            files.setEnabled(enabled);
        }
    }

    /** Returns the host's legacy FileSystem API setting. / 호스트의 레거시 FileSystem API 설정을 반환한다. */
    public boolean isFileSystemApiEnabled() {
        return files.isEnabled();
    }

    /** Returns the origin-partitioned file store of this component. / 이 컴포넌트의 오리진별 파일 저장소를 반환한다. */
    org.duckdns.hjow.swingwebpanel.storage.FileSystemStore fileSystemStore() {
        return files;
    }

    /** Sets the Swing display adapter. / Swing 표시 어댑터를 지정한다.
     * @param handler host display or null / 호스트 표시. 없으면 null */
    public void setNotificationHandler(NotificationHandler handler) {
        notificationHandler = handler;
    }

    /** Offers a notification to the host. / 호스트에 알림을 제안한다.
     * @param request notification request / 알림 요청 */
    public void showNotification(NotificationRequest request) {
        NotificationHandler handler = notificationHandler;
        if (!notificationsEnabled || handler == null) {
            request.error();
            return;
        }
        handler.show(request);
    }

    /** Connects the Swing chooser to the session. / 세션에 Swing 선택 창을 연결한다. */
    public void setDisplayCaptureHandler(DisplayCaptureHandler handler) {
        displayCaptureHandler = handler;
    }

    /** Checks focus through the component's Swing adapter. / 컴포넌트의 Swing 어댑터로 포커스를 확인한다. */
    public boolean isDisplayCaptureFocused() {
        DisplayCaptureHandler handler = displayCaptureHandler;
        return handler != null && handler.hasFocus();
    }

    /** Offers the choice to the component's chooser, or rejects if it has no adapter. / 컴포넌트 선택 창에 요청을 넘기거나 선택 어댑터가 없으면 거절한다. */
    public void chooseDisplayCapture(DisplayCaptureRequest request) {
        DisplayCaptureHandler handler = displayCaptureHandler;
        if (handler == null) {
            request.reject();
        } else {
            handler.choose(request);
        }
    }

    /**
     * Returns the context of the document that opened this window.
     * <p>
     * 이 창을 연 문서의 문맥을 반환한다.
     *
     * @return the context, or null if this window has no opener / 문맥. 이 창에 opener 가 없으면 null
     */
    BrowsingContext openerContext() {
        return opener;
    }

    /**
     * Tells whether this window and another one are in the same browsing context group, so that their scripts may reach each other.
     * <p>
     * 이 창과 다른 창이 같은 브라우징 문맥 그룹에 있어 스크립트가 서로 닿을 수 있는지 알려 준다.
     *
     * @param other the session of the other window / 다른 창의 세션
     * @return true if they share a group / 그룹이 같으면 true
     */
    boolean sharesGroupWith(BrowserSession other) {
        return other == this || other != null && other.group == group;
    }

    /**
     * Applies the Cross-Origin-Opener-Policy of the response of a top-level navigation before its document is built (WHATWG HTML
     * 7.1.3): if the policy of the response and the one of the shown document require it, this window leaves its browsing context
     * group. It then has no opener, the windows that it opened and the window that opened it see it as closed, and target names no
     * longer find it. A window without related windows has nothing to cut.
     * <p>
     * 최상위 이동의 응답이 가진 Cross-Origin-Opener-Policy 를 문서를 만들기 전에 적용한다(WHATWG HTML 7.1.3): 응답의 정책과 보이는 문서의
     * 정책이 요구하면 이 창은 브라우징 문맥 그룹을 떠난다. 그러면 opener 가 없고, 이 창이 연 창과 이 창을 연 창이 이 창을 닫힌 것으로 보며,
     * 대상 이름으로도 찾지 못한다. 관계가 있는 창이 없으면 끊을 것이 없다.
     *
     * @param request the navigation / 이동
     * @param loaded  the response / 응답
     */
    void applyOpenerPolicy(NavigationRequest request, PageSnapshot loaded) {
        if (request == null || request.getFrame() != null || loaded == null) {
            return;
        }
        String next = loaded.getCrossOriginPolicy().getOpener();
        String nextUrl = loaded.getBaseUrl() != null ? loaded.getBaseUrl() : loaded.getUrl();
        synchronized (lock) {
            boolean initial = initialDocument;
            initialDocument = false;
            // 관계가 있는 창이 없으면(여는 창도, 같은 그룹의 다른 창도 없음) 할 일이 없다.
            if (disposed || opener == null && group.members().size() <= 1) {
                return;
            }
            String now;
            String nowUrl;
            if (initial) {
                now = creatorOpenerPolicy;
                nowUrl = creatorOriginUrl;
            } else {
                PageDocument page = current.getDocument();
                now = current.getCrossOriginPolicy().getOpener();
                nowUrl = page instanceof HtmlPageDocument ? ((HtmlPageDocument) page).getDocument().getOriginUrl() : current.getUrl();
            }
            if (!org.duckdns.hjow.swingwebpanel.net.CrossOriginPolicy.requiresGroupSwitch(initial, now, nowUrl == null ? null : Origin.of(nowUrl),
                    next, nextUrl == null ? null : Origin.of(nextUrl))) {
                return;
            }
            opener = null;
            group.remove(this);
            group = new WindowGroup();
            group.add(this);
        }
    }

    /**
     * Returns the target name that this window was opened with.
     * <p>
     * 이 창을 열 때 준 대상 이름을 반환한다.
     *
     * @return the name, or the empty string / 이름. 없으면 빈 문자열
     */
    String windowName() {
        return windowName;
    }

    /**
     * Finds an open window of the group of this window by its name, for a link target or <code>window.open</code>.
     * <p>
     * 링크의 target 이나 <code>window.open</code> 을 위해, 이 창의 그룹에서 이름으로 열린 창을 찾는다.
     *
     * @param name the target name / 대상 이름
     * @return the top-level context of that window, or null / 그 창의 최상위 문맥. 없으면 null
     */
    BrowsingContext findWindow(String name) {
        if (name == null || name.length() == 0) {
            return null;
        }
        List<BrowserSession> members = group.members();
        // 그룹의 창마다 열 때의 이름이나 지금의 window.name 을 비교한다.
        for (int i = 0; i < members.size(); i++) {
            BrowserSession s = members.get(i);
            if (s != this && !s.disposed && !s.windowClosing && (name.equals(s.windowName) || name.equals(s.topContext.getName()))) {
                return s.topContext;
            }
        }
        return null;
    }

    /**
     * Opens a new window for a <code>window.open</code> call of a page of this session (plan item P31-08). No window is opened if
     * the component cannot show one, or if the popup blocker is on and the user did nothing that allows it; the host is told about a
     * blocked window. The new window shares the document loop of this one and knows the caller as its opener, unless the features say
     * <code>noopener</code> or the calling script runs while its document is still being parsed (then the window is independent and
     * the call gives null, like <code>noopener</code>).
     * <p>
     * 이 세션의 페이지가 부른 <code>window.open</code> 을 위해 새 창을 연다(계획 P31-08). 컴포넌트가 창을 보일 수 없거나, 팝업 차단이 켜져 있는데
     * 그것을 허용하는 사용자의 조작이 없었으면 창을 열지 않는다. 차단한 창은 호스트에 알린다. 새 창은 이 창의 문서 루프를 함께 쓰고 호출한 쪽을
     * opener 로 안다. 단, 기능에 <code>noopener</code> 가 있거나 호출한 스크립트가 문서를 아직 읽는 중에 실행되면 창은 독립적이고 호출은
     * <code>noopener</code> 처럼 null 을 준다.
     *
     * @param caller   the context of the calling document / 호출한 문서의 문맥
     * @param name     the target name / 대상 이름
     * @param href     the absolute address or the empty string / 절대 주소 또는 빈 문자열
     * @param features the window features text / 창 기능 문자열
     * @return the top-level context of the new window, or null / 새 창의 최상위 문맥. 없으면 null
     */
    BrowsingContext openWindowFromScript(BrowsingContext caller, String name, String href, String features) {
        WindowOpener o = windowOpener;
        org.duckdns.hjow.swingwebpanel.dom.Document doc = caller == null ? null : caller.getDocument();
        if (disposed || o == null || doc == null) {
            return null;
        }
        OpenRequest request = new OpenRequest(OpenRequest.SCRIPT, href, name, features, doc.getUrl(), caller, doc.getOriginUrl(), doc.getBaseUri(),
                null, "");
        if (!o.canOpenWindows()) {
            return null;
        }
        // 사용자의 조작 한 번은 창 하나를 연다. 차단을 꺼 두어도 활성화는 소비한다.
        boolean activated = consumeUserActivation();
        if (popupBlocking && !activated) {
            o.popupBlocked(request);
            return null;
        }
        // 여는 창과 같은 스레드에서 실행될 수 있을 때만 관계를 맺는다. 읽는 중인 문서의 스크립트는 로더 스레드에서 실행된다.
        boolean related = !request.isNoOpener() && nav.isDocumentThread();
        BrowserSession child = o.openFromScript(request, related ? nav.loop() : null);
        if (child == null) {
            return null;
        }
        child.startAsOpenedWindow(this, request, related);
        return related ? child.topContext : null;
    }

    /**
     * Offers a link, a form submission or a choice of the user that needs a new window to the host of the component.
     * <p>
     * 새 창이 필요한 링크, 폼 제출, 사용자의 선택을 컴포넌트의 호스트에 제안한다.
     *
     * @param request  what was asked for / 요청한 것
     * @param fallback what to do if the host does not take it (run on the event dispatch thread), or null / 호스트가 받지 않으면 할
     *                 일(이벤트 디스패치 스레드에서 실행). 없으면 null
     */
    void openWindowFromLink(OpenRequest request, final Runnable fallback) {
        WindowOpener o = windowOpener;
        if (disposed) {
            return;
        }
        if (o == null) {
            if (fallback != null) {
                SwingUtilities.invokeLater(fallback);
            }
            return;
        }
        o.openFromLink(request, fallback);
    }

    /**
     * Makes this new session the window that a page opened (plan item P31-08): the window counts as created by web content, takes over
     * the settings of the window that opened it, and gets its scriptable first <code>about:blank</code> document at once. A related
     * window also gets the opener, the group and a copy of the session storage. Then the requested address is loaded. It is called by
     * the opening session right after the component of the new window was created.
     * <p>
     * 이 새 세션을 페이지가 연 창으로 만든다(계획 P31-08): 창은 웹 콘텐츠가 만든 것으로 치고, 자신을 연 창의 설정을 이어받으며, 스크립트를 실행할
     * 수 있는 처음 <code>about:blank</code> 문서를 곧바로 가진다. 관계가 있는 창은 opener, 그룹, sessionStorage 의 복사본도 받는다. 그 뒤 요청한
     * 주소를 읽는다. 새 창의 컴포넌트를 만든 직후에 여는 세션이 부른다.
     *
     * @param from    the session that opened the window / 창을 연 세션
     * @param request what was asked for / 요청한 것
     * @param related true if the window keeps a connection to its opener / 창이 여는 창과 관계를 유지하면 true
     */
    public void startAsOpenedWindow(BrowserSession from, OpenRequest request, boolean related) {
        synchronized (lock) {
            createdByWebContent = request.getKind() != OpenRequest.USER;
            windowName = request.getTarget();
            popupBlocking = from.popupBlocking;
            javascriptEnabled = from.javascriptEnabled;
            hostContentSecurityPolicy = from.hostContentSecurityPolicy;
            scriptExecutionPolicy = from.scriptExecutionPolicy;
            userAgent = from.userAgent;
            headers.addAll(from.headers.toMap());
        }
        if (related) {
            synchronized (lock) {
                opener = request.getOpener();
                group.remove(this);
                group = from.group;
                group.add(this);
                // 처음 빈 문서는 창을 연 쪽의 opener 정책과 오리진을 이어받는다(첫 이동의 COOP 판정에 쓴다).
                creatorOpenerPolicy = from.current.getCrossOriginPolicy().getOpener();
                creatorOriginUrl = request.getOriginUrl();
            }
            sessionStorage.copyFrom(from.sessionStorage);
            installInitialDocument(request.getOriginUrl(), request.getBaseUri(), request.getInheritedPolicy());
        }
        String url = request.getUrl();
        if (url.length() == 0 || "about:blank".equals(url)) {
            return;
        }
        SchemePolicy.Kind kind = SchemePolicy.classify(url);
        if (kind == SchemePolicy.Kind.JAVASCRIPT) {
            BrowsingContext initiator = request.getOpener();
            if (related && initiator != null) {
                PageScripts source = initiator.getScripts();
                PageScripts target = topContext.getScripts();
                // 최초 빈 문서는 생성자의 불투명 오리진도 공유한다.
                if (source != null && source.permitsJavascriptNavigation(canonical(url))) {
                    navigateJavascript(url, target, target);
                }
            }
            return;
        }
        if (kind == SchemePolicy.Kind.INVALID || kind == SchemePolicy.Kind.ABOUT_TEXT || kind == SchemePolicy.Kind.BLOCKED || kind == SchemePolicy.Kind.DATA
                || !NavigationPolicy.allowed(request.getDocumentUrl(), url)) {
            return;
        }
        synchronized (lock) {
            // 처음 빈 문서는 이력에 남지 않는다: 첫 이동이 그 항목을 대신한다.
            BlobUrlStore sourceStore = from.blobUrls;
            BlobUrlStore.Entry openedBlob = sourceStore == null || kind != SchemePolicy.Kind.BLOB
                    ? null : sourceStore.resolve(url, null, null, true);
            startLocked(NavigationType.REPLACE, canonical(url.trim()), null, null, false, null, -1, request.getPost(), null,
                    request.getInheritedPolicy(), openedBlob);
        }
    }

    /**
     * Gives this window its first document at once, on the calling thread: an empty <code>about:blank</code> document that can run
     * scripts and has the origin and the base address of the document that opened the window (WHATWG HTML 7.3.1). The script that
     * called <code>window.open</code> can therefore use the document of the window as soon as the call returns.
     * <p>
     * 이 창에 첫 문서를 호출한 스레드에서 곧바로 준다: 스크립트를 실행할 수 있고, 창을 연 문서의 오리진과 기준 주소를 가진 빈
     * <code>about:blank</code> 문서(WHATWG HTML 7.3.1). 그래서 <code>window.open</code> 을 부른 스크립트는 호출이 돌아오자마자 창의 문서를 쓸
     * 수 있다.
     *
     * @param originUrl the origin address to inherit / 물려받을 오리진 주소
     * @param baseUri   the base address to inherit / 물려받을 기준 주소
     * @param csp       the policy to inherit / 물려받을 정책
     */
    private void installInitialDocument(String originUrl, String baseUri, ContentSecurityPolicy csp) {
        if (!(loader instanceof ParsingPageLoader)) {
            return;
        }
        NavigationRequest request;
        synchronized (lock) {
            if (disposed) {
                return;
            }
            NavigationController.Ticket ticket = nav.begin();
            request = new NavigationRequest(ticket.id, NavigationType.REPLACE, "about:blank", null, null, false, null, -1, requestUserAgent(), headers.copy(),
                    javascriptEnabled, ticket.token, sink, null, null).withInheritedOrigin(originUrl, baseUri)
                    .withHostContentSecurityPolicy(hostContentSecurityPolicy).withScriptExecutionPolicy(scriptExecutionPolicy);
        }
        PageSnapshot snapshot;
        try {
            PageSnapshot source = PageSnapshot.loaded("about:blank", "", "text/html", baseUri, 200).withContentSecurityPolicy(csp);
            snapshot = ((ParsingPageLoader) loader).attachInitial(source, request);
        } catch (RuntimeException e) {
            return;
        }
        if (snapshot != null) {
            commit(request, snapshot);
            initialDocument = true;
        }
    }

    /**
     * Returns the sessionStorage of this component (for the script layer).
     * <p>
     * 이 컴포넌트의 sessionStorage 를 반환한다(스크립트 계층용).
     *
     * @return sessionStorage / sessionStorage
     */
    public SessionStorage getSessionStorageStore() {
        return sessionStorage;
    }

    /**
     * Returns the cluster token shared by this component's documents and workers.
     * <p>
     * 이 컴포넌트의 문서와 Worker가 공유하는 클러스터 토큰을 반환한다.
     *
     * @return the standalone identity token / 독립 식별 토큰
     */
    Object sharedMemoryCluster() {
        return sharedMemoryCluster;
    }

    /**
     * Returns the component's stable top-level context.
     * <p>
     * 컴포넌트의 고정 최상위 문맥을 반환한다.
     *
     * @return the top-level context / 최상위 문맥
     */
    TopContext topContext() {
        return topContext;
    }

    /**
     * Returns the state of the mouse pointer of this component (for the input handler and the script layer).
     * <p>
     * 이 컴포넌트의 마우스 포인터 상태를 반환한다(입력 처리기와 스크립트 계층용).
     *
     * @return the pointer state / 포인터 상태
     */
    PagePointers getPointers() {
        return pointers;
    }

    /**
     * Returns the process-wide localStorage manager (for the script layer).
     * <p>
     * 프로세스 공용 localStorage 관리자를 반환한다(스크립트 계층용).
     *
     * @return manager / 관리자
     */
    public LocalStorageManager getLocalStorageManager() {
        return localStorage;
    }

    /**
     * Returns a read-only copy of all localStorage items of all origins (API contract 5.17).
     * <p>
     * 모든 오리진의 모든 localStorage 항목의 읽기 전용 복사본을 반환한다(API 계약 5.17).
     *
     * @return entries sorted by origin and key / 오리진, 키 순으로 정렬된 항목
     */
    public List<StorageEntry> getLocalStorage() {
        return disposed ? new ArrayList<StorageEntry>() : localStorage.entries();
    }

    /**
     * Returns a read-only copy of all sessionStorage items of all origins of this component (API contract 5.17).
     * <p>
     * 이 컴포넌트의 모든 오리진의 모든 sessionStorage 항목의 읽기 전용 복사본을 반환한다(API 계약 5.17).
     *
     * @return entries sorted by origin and key / 오리진, 키 순으로 정렬된 항목
     */
    public List<StorageEntry> getSessionStorage() {
        return sessionStorage.entries();
    }

    /**
     * Returns all cookies of this component as "name=value; name=value" (API contract 5.16).
     * <p>
     * 이 컴포넌트의 모든 쿠키를 "name=value; name=value" 로 반환한다(API 계약 5.16).
     *
     * @return cookies, empty if none / 쿠키. 없으면 빈 문자열
     */
    public String getCookies() {
        // 폐기된 컴포넌트는 빈 상태를 알려 준다. 공유 저장소는 폐기 때 비우지 않으므로 여기서 가린다.
        return disposed && cookiesShared ? "" : cookies.getCookies();
    }

    /**
     * Tells the session that its cookie store is shared with other components, so that disposing this session must not clear it.
     * <p>
     * 쿠키 저장소를 다른 컴포넌트와 공유함을 세션에 알린다. 이 세션을 폐기할 때 저장소를 비우면 안 된다.
     *
     * @param shared true if the store is shared / 저장소를 공유하면 true
     */
    public void setCookiesShared(boolean shared) {
        cookiesShared = shared;
    }

    /**
     * Installs the handler that receives navigations which must be downloaded; null removes it.
     * <p>
     * 다운로드해야 하는 이동을 받는 핸들러를 설치한다. null 이면 제거한다.
     *
     * @param handler handler or null / 핸들러 또는 null
     */
    public void setDownloadHandler(DownloadHandler handler) {
        this.downloadHandler = handler;
    }

    /**
     * Shares the component's clipboard service with its document runtimes.
     * <p>
     * 컴포넌트의 클립보드 서비스를 문서 런타임과 공유한다.
     *
     * @param writer plain text writer / 일반 텍스트 쓰기
     * @param reader clipboard reader / 클립보드 읽기
     */
    public void setClipboard(ClipboardSink writer, ClipboardSource reader) {
        clipboardSink = writer;
        clipboardSource = reader;
    }

    /**
     * Executes a plain text clipboard operation on the Swing event thread.
     * <p>
     * Swing 이벤트 스레드에서 일반 텍스트 클립보드 작업을 실행한다.
     *
     * @param write text to write or null to read / 쓸 텍스트. 읽으면 null
     * @return the text, or an empty string after a write or when there is no text / 읽은 텍스트. 쓰기 뒤나 텍스트가 없으면 빈 문자열
     * @throws Exception when the clipboard is unavailable / 클립보드를 사용할 수 없으면
     */
    String clipboardText(String write) throws Exception {
        // 쓰기는 일반 텍스트 종류만 전달하며 읽기는 플랫폼의 문자열 형식만 요청한다.
        if (write != null) {
            ClipboardSink writer = clipboardSink;
            if (writer == null) {
                throw new IllegalStateException("Clipboard is unavailable");
            }
            writer.write(write, null);
            return "";
        }
        ClipboardSource reader = clipboardSource;
        if (reader == null) {
            throw new IllegalStateException("Clipboard is unavailable");
        }
        Transferable data = reader.read();
        if (data == null || !data.isDataFlavorSupported(DataFlavor.stringFlavor)) {
            return "";
        }
        Object value = data.getTransferData(DataFlavor.stringFlavor);
        return value instanceof String ? (String) value : "";
    }

    /**
     * Throws if the session was disposed.
     * <p>
     * 세션이 폐기되었으면 예외를 던진다.
     *
     * @throws IllegalStateException if disposed / 폐기되었을 때
     */
    private void checkAlive() {
        if (disposed) {
            throw new IllegalStateException("component is disposed");
        }
    }

    /**
     * Sets the user agent used by later requests.
     * <p>
     * 이후 요청에 쓸 User-Agent 를 지정한다.
     *
     * @param agent User-Agent extra text without CR/LF / CR/LF가 없는 User-Agent 추가값
     * @throws IllegalArgumentException for an invalid value / 잘못된 값일 때
     * @throws IllegalStateException    if disposed / 폐기되었을 때
     */
    public void setUserAgent(String agent) {
        checkAlive();
        userAgent = Version.normalizeAgentExtra(agent);
    }

    /**
     * Returns the user agent (the last value that was set, or the default).
     * <p>
     * User-Agent에 붙이는 추가값을 반환한다(기본 빈 문자열).
     *
     * @return extra text / 추가값
     */
    public String getUserAgent() {
        return userAgent;
    }

    /** Resolves the full header for request snapshots. / 요청 스냅샷에 담을 전체 헤더 값을 만든다.
     * @return complete User-Agent / 전체 User-Agent */
    String requestUserAgent() {
        return Version.userAgent(userAgent);
    }

    /**
     * Adds extra headers with overwrite semantics (API contract 5.15).
     * <p>
     * 추가 헤더를 덮어쓰기 방식으로 더한다(API 계약 5.15).
     *
     * @param newHeaders header map / 헤더 맵
     * @throws IllegalArgumentException for null maps or invalid names/values / null 맵이나 잘못된 이름/값일 때
     * @throws IllegalStateException    if disposed / 폐기되었을 때
     */
    public void addHeaders(Map<String, String> newHeaders) {
        checkAlive();
        headers.addAll(newHeaders);
    }

    /**
     * Returns a copy of the extra headers (the user agent is not included).
     * <p>
     * 추가 헤더의 복사본을 반환한다(User-Agent 는 포함되지 않음).
     *
     * @return header copy / 헤더 복사본
     */
    public Map<String, String> getHeaders() {
        return headers.toMap();
    }

    /** Changes the host CSP for future navigations. / 이후 탐색에 사용할 호스트 CSP를 변경한다.
     * @param text host CSP text / 호스트 CSP 문자열 */
    public void setHostContentSecurityPolicy(String text) {
        synchronized (lock) {
            checkAlive();
            hostContentSecurityPolicy = ContentSecurityPolicy.validateHostPolicy(text);
        }
    }

    /** Reads the current host CSP setting. / 현재 호스트 CSP 설정을 읽는다.
     * @return policy text or empty / 정책 문자열 또는 빈 문자열 */
    public String getHostContentSecurityPolicy() {
        return hostContentSecurityPolicy;
    }

    /** Sets the limits for future file reads. / 이후 파일 읽기의 한도를 설정한다.
     * @param limits immutable limit values / 불변 한도 값 */
    public void setFileReadLimits(FileReadLimits limits) {
        synchronized (lock) {
            checkAlive();
            if (limits == null) {
                throw new IllegalArgumentException("File read limits must not be null");
            }
            fileReadLimits = limits;
        }
    }

    /** Returns the current file limits as one setting. / 현재 파일 한도를 한 설정으로 반환한다.
     * @return the immutable limits / 불변 한도 */
    public FileReadLimits getFileReadLimits() {
        return fileReadLimits;
    }

    /** Sets the host grant for subsequent capture requests in an origin. / 오리진의 이후 캡처 요청에 적용할 호스트 권한을 설정한다.
     * @param address a trustworthy origin or one of its URLs / 신뢰 가능한 오리진이나 해당 오리진의 URL
     * @param camera whether the origin can request a camera / 오리진이 카메라를 요청할 수 있는지 여부
     * @param microphone whether the origin can request a microphone / 오리진이 마이크를 요청할 수 있는지 여부
     * @throws IllegalArgumentException if the address has no trustworthy origin / 신뢰 가능한 오리진이 없는 주소인 경우
     * @throws IllegalStateException if disposed / 폐기된 경우 */
    public void setMediaCapturePermission(String address, boolean camera, boolean microphone) {
        Origin origin = Origin.ofAbsoluteMessageUrl(address);
        if (!origin.isPotentiallyTrustworthy() && !UrlUtil.SCHEME_CLASSPATH.equals(origin.getScheme())) {
            throw new IllegalArgumentException("Expected a trustworthy media capture origin");
        }
        synchronized (lock) {
            checkAlive();
            int grant = mediaCaptureMask(camera, microphone);
            if (grant == 0) {
                mediaCaptureGrants.remove(origin);
            } else {
                mediaCaptureGrants.put(origin, Integer.valueOf(grant));
            }
        }
    }

    /** Changes the provider used by future capture requests. / 이후 캡처 요청에 사용할 공급자를 바꾼다.
     * @param provider provider or null to restore Java Sound / 공급자, Java Sound를 복원하면 null */
    public void setMediaCaptureProvider(MediaCaptureProvider provider) {
        synchronized (lock) {
            checkAlive();
            mediaCaptureProvider = provider == null ? JavaSoundCapture.INSTANCE : provider;
        }
    }

    /** Installs a host storage provider for subsequent credential requests. / 이후 자격 증명 요청에 쓰는 호스트 저장소를 설치한다. */
    public void setCredentialStore(CredentialStore store) {
        synchronized (lock) {
            checkAlive();
            credentialStore = store;
        }
    }

    /** Returns the current credential provider. / 현재 자격 증명 공급자를 반환한다. */
    CredentialStore credentialStore() {
        return credentialStore;
    }

    /** Sets the host handler that presents user mediation. / 사용자 동의를 표시하는 호스트 처리기를 지정한다. */
    public void setCredentialHandler(CredentialHandler handler) {
        synchronized (lock) {
            checkAlive();
            credentialHandler = handler;
        }
    }

    /** Offers consent to the host or declines when no UI is available. / 호스트에 동의를 요청하며 화면이 없으면 거절한다. */
    void chooseCredential(CredentialRequest request) {
        CredentialHandler handler = credentialHandler;
        if (handler == null) {
            request.reject();
        } else {
            handler.choose(request);
        }
    }

    /** Remembers an origin's request to require future mediation. / 이후 동의를 요구하는 오리진의 요청을 기록한다. */
    void preventSilentCredentials(String origin) {
        synchronized (lock) {
            if (!disposed) {
                blockedSilentCredentials.add(origin);
            }
        }
    }

    /** Checks the component's override before consulting the host's persistent preference. / 호스트의 영속 설정보다 먼저 컴포넌트의 접근 제한을 확인한다. */
    boolean blocksSilentCredentials(String origin) {
        synchronized (lock) {
            return disposed || blockedSilentCredentials.contains(origin);
        }
    }

    /** Gets the component's current capture provider. / 컴포넌트의 현재 캡처 공급자를 가져온다.
     * @return provider used for new requests / 새 요청에 사용할 공급자 */
    MediaCaptureProvider mediaCaptureProvider() {
        return mediaCaptureProvider;
    }

    /** Gets the private salt used by this component's documents. / 이 컴포넌트의 문서에서 쓰는 비공개 salt를 가져온다. */
    String mediaDeviceIdSalt() {
        return mediaDeviceIdSalt;
    }

    /** Checks that the request fits a current per-origin host grant. / 요청이 현재 오리진의 호스트 권한에 맞는지 확인한다.
     * @param origin requesting document origin / 요청 문서 오리진
     * @param camera whether a camera is requested / 카메라 요청 여부
     * @param microphone whether a microphone is requested / 마이크 요청 여부
     * @return true when every requested kind is granted / 요청한 종류를 모두 허용하면 true */
    boolean allowsMediaCapture(Origin origin, boolean camera, boolean microphone) {
        synchronized (lock) {
            int requested = mediaCaptureMask(camera, microphone);
            Integer granted = mediaCaptureGrants.get(origin);
            return !disposed && requested != 0 && granted != null && (granted.intValue() & requested) == requested;
        }
    }

    /** Encodes the two capture kinds as independent flags. / 캡처 종류 두 개를 독립된 플래그로 표현한다.
     * @param camera whether camera capture is included / 카메라 캡처 포함 여부
     * @param microphone whether microphone capture is included / 마이크 캡처 포함 여부
     * @return combined capture flags / 합친 캡처 플래그 */
    private static int mediaCaptureMask(boolean camera, boolean microphone) {
        return (camera ? 1 : 0) | (microphone ? 2 : 0);
    }

    /** Installs a policy and cancels active runtimes that it no longer permits.
     * 실행 정책을 설치하고 더 이상 허용하지 않는 활성 런타임을 취소한다.
     * @param policy the new settings / 새 설정 */
    public void setScriptExecutionPolicy(ScriptExecutionPolicy policy) {
        List<PageRuntime> stop = new ArrayList<PageRuntime>();
        synchronized (lock) {
            checkAlive();
            if (policy == null) {
                throw new IllegalArgumentException("Script execution policy must not be null");
            }
            scriptExecutionPolicy = policy;
            // 취소할 현재 런타임을 먼저 확보하고 새 런타임 등록에는 새 정책을 사용한다.
            for (PageRuntime runtime : runtimes) {
                if (!policy.permits(runtime.scriptAddress())) {
                    stop.add(runtime);
                }
            }
        }
        // 문서 작업 스레드의 잠금을 기다리지 않고 워커와 예약한 작업도 함께 취소한다.
        for (PageRuntime runtime : stop) {
            runtime.disableScripts();
        }
    }

    /** Reads the current host policy. / 현재 호스트 실행 정책을 반환한다.
     * @return immutable script execution options / 불변 스크립트 실행 설정 */
    public ScriptExecutionPolicy getScriptExecutionPolicy() {
        return scriptExecutionPolicy;
    }

    /** Checks the current controls before allowing a new script environment.
     * 새 스크립트 환경을 허용하기 전에 현재 설정을 검사한다.
     * @param address actual address used for the execution decision / 실행 판정에 사용하는 실제 주소
     * @return true when both settings allow scripts / 두 설정 모두 실행을 허용하면 true */
    boolean permitsScriptExecution(String address) {
        return javascriptEnabled && scriptExecutionPolicy.permits(address);
    }

    /**
     * Sets the JavaScript flag. Disabling cancels current and parsing hosts; enabling applies only to new pages.
     * <p>
     * JavaScript 설정을 바꾼다. 끄면 현재·파싱 중 호스트를 취소하며 켜면 새 페이지부터 적용한다.
     *
     * @param enabled new value / 새 값
     * @throws IllegalStateException if disposed / 폐기되었을 때
     */
    public void setJavascriptEnabled(boolean enabled) {
        List<PageRuntime> stop;
        synchronized (lock) {
            checkAlive();
            javascriptEnabled = enabled;
            stop = enabled ? null : new ArrayList<PageRuntime>(runtimes);
            // 스크립트를 끄는 것은 닫기를 취소하는 호스트 조작이다.
            if (!enabled) {
                cancelWindowCloseLocked();
            }
        }
        serviceWorkers.setScripting(enabled);
        if (stop != null) {
            // 실행 잠금을 기다리지 않고 현재 페이지와 아직 확정되지 않은 페이지를 모두 중단한다.
            for (PageRuntime runtime : stop) {
                runtime.disableScripts();
            }
        }
    }

    /** Registers only a still-current, enabled host, including parsing pages. / 파싱 중 페이지까지 포함해 현재·허용 상태인 호스트만 등록한다.
     * @param runtime new page host / 새 페이지 호스트
     * @param requestId navigation serial / 이동 번호
     * @return whether registration succeeded / 등록 성공 여부 */
    boolean registerRuntime(PageRuntime runtime, int requestId) {
        synchronized (lock) {
            if (disposed || !permitsScriptExecution(runtime.scriptAddress()) || runtime.isClosed() || !nav.isCurrent(requestId)) {
                return false;
            }
            runtimes.add(runtime);
            // 프레임 설치는 Java 발신의 최상위 수신 문서를 바꾸지 않는다.
            if (runtime.getBrowsingContext() == topContext) {
                installedMessageRuntime = runtime;
                installedMessageRequest = requestId;
            }
            return true;
        }
    }

    /**
     * Captures one target before copying the caller's value and schedules the message.
     * <p>
     * 호출자의 값을 복사하기 전에 수신 문서 하나를 정하고 메시지 작업을 예약한다.
     *
     * @param message supported Java message data / 지원하는 Java 메시지 데이터
     * @param targetOrigin a wildcard or an absolute URL / 와일드카드 또는 절대 주소
     * @throws IllegalArgumentException for invalid origin or data / 잘못된 주소 또는 값이면
     * @throws IllegalStateException when disposed / 폐기되었으면
     */
    public void postMessage(Object message, String targetOrigin) {
        PageRuntime target;
        synchronized (lock) {
            checkAlive();
            target = messageRuntime();
        }
        Origin origin = "*".equals(targetOrigin) ? null : Origin.ofAbsoluteMessageUrl(targetOrigin);
        ClonedValue copied = HostMessageValues.fromJava(message);
        // 복사 중 이동이 일어나도 잡아 둔 문서의 큐에만 보낸다.
        if (target != null) {
            target.postHostMessage(copied, origin);
        }
    }

    /**
     * Returns the top-level runtime that receives a message now: the installed one, or the one of the confirmed document.
     * <p>
     * 지금 메시지를 받는 최상위 실행 환경을 반환한다: 설치된 것, 없으면 확정 문서의 것.
     *
     * @return the runtime, or null when scripts cannot run / 실행 환경. 스크립트를 실행할 수 없으면 null
     */
    PageRuntime messageTargetRuntime() {
        synchronized (lock) {
            return disposed ? null : messageRuntime();
        }
    }

    /**
     * Selects the installed top-level runtime, falling back to the confirmed document.
     * The caller holds the session lock.
     * <p>
     * 설치된 최상위 실행 환경을 택하며, 없으면 확정 문서를 확인한다. 호출자가 세션 잠금을 쥔다.
     *
     * @return one target, or null when scripts cannot run / 수신 환경 하나. 스크립트를 실행할 수 없으면 null
     */
    private PageRuntime messageRuntime() {
        if (!javascriptEnabled) {
            return null;
        }
        if (installedMessageRuntime != null && nav.isCurrent(installedMessageRequest) && !installedMessageRuntime.isClosed()) {
            return installedMessageRuntime;
        }
        PageDocument page = current.getDocument();
        return page instanceof HtmlPageDocument ? ((HtmlPageDocument) page).runtime() : null;
    }

    /**
     * Reports a change of the viewport (the size of the visible area or the scroll position) to the pages with scripts: they get the
     * <code>resize</code> and <code>scroll</code> events and their media query lists are evaluated again. It may be called on any thread; the
     * events run on the document queue.
     * <p>
     * 뷰포트(보이는 영역의 크기나 스크롤 위치)의 변화를 스크립트가 있는 페이지에 알린다: 페이지는 <code>resize</code>, <code>scroll</code> 이벤트를
     * 받고 미디어 질의 목록이 다시 평가된다. 어느 스레드에서나 부를 수 있고 이벤트는 문서 큐에서 실행된다.
     *
     * @param resized  true if the viewport size changed / 뷰포트 크기가 바뀌었으면 true
     * @param scrolled true if the scroll position changed / 스크롤 위치가 바뀌었으면 true
     */
    public void viewportChanged(boolean resized, boolean scrolled) {
        List<PageRuntime> live;
        synchronized (lock) {
            if (disposed || runtimes.isEmpty()) {
                return;
            }
            live = new ArrayList<PageRuntime>(runtimes);
        }
        // 등록된 페이지마다 문서 큐에 이벤트 전달을 맡긴다.
        for (PageRuntime runtime : live) {
            runtime.viewportChanged(resized, scrolled);
        }
    }

    /**
     * Tells whether the documents count as visible to the user.
     * <p>
     * 문서를 사용자에게 보이는 것으로 치는지 알려 준다.
     *
     * @return true while visible / 보이는 동안 true
     */
    boolean isDocumentVisible() {
        return documentVisible;
    }

    /**
     * Tells whether the host says that it is online.
     * <p>
     * 호스트가 연결되어 있다고 하는지 알려 준다.
     *
     * @return true while online / 연결된 동안 true
     */
    public boolean isOnline() {
        return online;
    }

    /**
     * Tells the pages whether the component is on the screen (Page Visibility: <code>document.visibilityState</code> becomes <code>visible</code> or
     * <code>hidden</code> and <code>visibilitychange</code> fires at the document). A call that does not change the state does nothing. It may be called on any
     * thread; the events run on the document queue.
     * <p>
     * 컴포넌트가 화면에 있는지 페이지에 알린다(Page Visibility: <code>document.visibilityState</code> 가 <code>visible</code> 또는 <code>hidden</code> 이 되고 문서에
     * <code>visibilitychange</code> 가 발생한다). 상태가 바뀌지 않는 호출은 아무것도 하지 않는다. 어느 스레드에서나 부를 수 있고 이벤트는 문서 큐에서 실행된다.
     *
     * @param visible true if the component is shown / 컴포넌트가 보이면 true
     */
    public void setDocumentVisible(boolean visible) {
        if (documentVisible == visible) {
            return;
        }
        documentVisible = visible;
        // 살아 있는 페이지마다 가시성이 바뀌었음을 알린다.
        for (PageRuntime runtime : liveRuntimes()) {
            runtime.lifecycleChanged(0);
        }
    }

    /**
     * Tells the pages whether the host has a network connection (<code>navigator.onLine</code>; the <code>online</code> and <code>offline</code> events fire at the window of
     * the pages). A call that does not change the state does nothing. It may be called on any thread; the events run on the document queue.
     * <p>
     * 호스트에 네트워크 연결이 있는지 페이지에 알린다(<code>navigator.onLine</code>. 페이지의 window 에 <code>online</code>, <code>offline</code> 이벤트가 발생한다).
     * 상태가 바뀌지 않는 호출은 아무것도 하지 않는다. 어느 스레드에서나 부를 수 있고 이벤트는 문서 큐에서 실행된다.
     *
     * @param value true if the host is online / 호스트가 연결되어 있으면 true
     */
    public void setOnline(boolean value) {
        if (online == value) {
            return;
        }
        online = value;
        // 살아 있는 페이지마다 네트워크 상태가 바뀌었음을 알린다.
        for (PageRuntime runtime : liveRuntimes()) {
            runtime.lifecycleChanged(1);
        }
    }

    /**
     * Returns a copy of the list of the registered page hosts.
     * <p>
     * 등록된 페이지 호스트 목록의 복사본을 반환한다.
     *
     * @return the hosts / 호스트
     */
    private List<PageRuntime> liveRuntimes() {
        synchronized (lock) {
            if (disposed || runtimes.isEmpty()) {
                return new ArrayList<PageRuntime>();
            }
            return new ArrayList<PageRuntime>(runtimes);
        }
    }

    /**
     * Lets the page that is shown now run its unloading events (<code>beforeunload</code>, <code>pagehide</code>, <code>unload</code>) before it is replaced by a blank page
     * (<code>clean()</code>, <code>dispose()</code>). It waits for the handlers on the calling thread (at most {@link #UNLOAD_WAIT_MS}), because the page is closed right
     * afterwards; a page without such handlers costs nothing. A navigation does the same without waiting, when the old page is cancelled.
     * <p>
     * 지금 보이는 페이지가 빈 페이지로 바뀌기(<code>clean()</code>, <code>dispose()</code>) 전에 언로드 이벤트(<code>beforeunload</code>, <code>pagehide</code>,
     * <code>unload</code>)를 실행하게 한다. 직후에 페이지를 닫으므로 호출한 스레드에서 핸들러를 기다린다(최대 {@link #UNLOAD_WAIT_MS}). 그런 핸들러가 없는
     * 페이지는 비용이 없다. 이동은 옛 페이지가 취소될 때 기다리지 않고 같은 일을 한다.
     */
    private void unloadCurrentPage() {
        PageSnapshot shown;
        synchronized (lock) {
            shown = current;
        }
        if (shown != null && shown.getDocument() instanceof HtmlPageDocument) {
            ((HtmlPageDocument) shown.getDocument()).unloadNow(UNLOAD_WAIT_MS);
        }
    }

    /**
     * The longest time in milliseconds that <code>clean()</code> and <code>dispose()</code> wait for the unloading handlers of the page.
     * <p>
     * <code>clean()</code> 과 <code>dispose()</code> 가 페이지의 언로드 핸들러를 기다리는 가장 긴 시간(밀리초).
     */
    static final long UNLOAD_WAIT_MS = 500;

    /** Removes a cancelled host without waiting for script cleanup. / 스크립트 해제를 기다리지 않고 취소된 호스트를 제거한다.
     * @param runtime cancelled host / 취소된 호스트 */
    void unregisterRuntime(PageRuntime runtime) {
        synchronized (lock) {
            runtimes.remove(runtime);
            if (installedMessageRuntime == runtime) {
                installedMessageRuntime = null;
            }
        }
    }

    /**
     * Returns the JavaScript flag.
     * <p>
     * JavaScript 설정을 반환한다.
     *
     * @return true if enabled / 켜져 있으면 true
     */
    public boolean isJavascriptEnabled() {
        return javascriptEnabled;
    }

    /**
     * Starts loading an address (API contract 5.2). An address that differs from the shown page only in the fragment is a navigation inside the same document:
     * the page is not requested again and does not hear its unloading events, the history gets an entry, the target scrolls into view and <code>hashchange</code>
     * fires. The same address as the shown one is loaded again as a new entry.
     * <p>
     * 주소 읽기를 시작한다(API 계약 5.2). 보이는 페이지와 프래그먼트만 다른 주소는 같은 문서 안의 이동이다. 페이지를 다시 요청하지 않고 언로드 이벤트도 듣지
     * 않으며, 이력에 항목을 추가하고, 대상이 보이도록 스크롤하며, <code>hashchange</code> 가 발생한다. 보이는 페이지와 완전히 같은 주소는 새 항목으로 다시 읽는다.
     *
     * @param url absolute http, https, ftp, classpath or about:blank address / 절대 http, https, ftp, classpath 또는 about:blank 주소
     * @throws IllegalArgumentException for null, blank, relative, unparsable and about:text addresses / null, 공백, 상대, 해석 불가, about:text 주소일 때
     * @throws IllegalStateException    if disposed / 폐기되었을 때
     */
    public void setPage(String url) {
        checkAlive();
        SchemePolicy.Kind kind = SchemePolicy.classify(url);
        if (kind == SchemePolicy.Kind.INVALID) {
            throw new IllegalArgumentException("not an absolute address: " + url);
        }
        if (kind == SchemePolicy.Kind.ABOUT_TEXT) {
            throw new IllegalArgumentException("about:text cannot be navigated to; use setContent");
        }
        String target = url.trim();
        if (kind != SchemePolicy.Kind.BLOCKED) {
            target = canonical(target);
        }
        synchronized (lock) {
            // 호스트가 시작한 이동은 스크립트가 예약한 창 닫기를 취소한다.
            cancelWindowCloseLocked();
            // 현재 문서와 프래그먼트만 다른 주소는 같은 문서 안의 이동이다(문서를 다시 받지 않고 언로드 이벤트도 없다).
            // 주소가 완전히 같은 연속 이동은 계약대로 별도 항목으로 다시 읽고, 그 밖에도 새 페이지를 요청한다.
            if (kind == SchemePolicy.Kind.BLOCKED || target.equals(current.getUrl()) || !startFragmentLocked(target, false)) {
                startLocked(NavigationType.NAVIGATE, target, null, null, false, null, -1);
            }
        }
    }

    /**
     * Normalizes an accepted address (dot segments, default ports...); falls back to the trimmed text on failure.
     * <p>
     * 받아들인 주소를 정규화한다(점 세그먼트, 기본 포트 등). 실패하면 공백만 지운 문자열을 쓴다.
     *
     * @param url trimmed address / 공백을 지운 주소
     * @return canonical address / 정규화한 주소
     */
    private static String canonical(String url) {
        try {
            String n = UrlUtil.normalize(url);
            return n == null ? url : n;
        } catch (RuntimeException e) {
            return url;
        }
    }

    /**
     * Shows content given by the host (API contract 5.10).
     * <p>
     * 호스트가 준 콘텐츠를 보여 준다(API 계약 5.10).
     *
     * @param content     source text kept unchanged; empty is allowed / 그대로 보관하는 원문(빈 문자열 허용)
     * @param contentType MIME type, parameters and case are normalized / MIME 타입(매개변수와 대소문자는 정규화)
     * @throws IllegalArgumentException for null values or an unsupported MIME type / null 이거나 지원하지 않는 MIME 타입일 때
     * @throws IllegalStateException    if disposed / 폐기되었을 때
     */
    public void setContent(String content, String contentType) {
        checkAlive();
        if (content == null) {
            throw new IllegalArgumentException("content must not be null");
        }
        if (contentType == null) {
            throw new IllegalArgumentException("contentType must not be null");
        }
        String mime = ContentClassifier.requireSetContentMime(contentType);
        // 호스트가 시작한 이동은 스크립트가 예약한 창 닫기를 취소한다.
        synchronized (lock) {
            cancelWindowCloseLocked();
        }
        start(NavigationType.SET_CONTENT, SchemePolicy.ABOUT_TEXT, content, mime, false, null, -1);
    }

    /**
     * Goes back n entries; does nothing if exactly n entries back do not exist (API contract 5.5).
     * <p>
     * 이력을 n 칸 뒤로 이동한다. 정확히 n 칸 뒤가 없으면 아무 동작도 하지 않는다(API 계약 5.5).
     *
     * @param n number of entries / 칸 수
     * @throws IllegalStateException if disposed / 폐기되었을 때
     */
    public void back(int n) {
        back(n, true);
    }

    /**
     * Goes back for the host or for a script of the page. Only a move that the host started cancels a closing of the window that a
     * script requested (API contract 5.23).
     * <p>
     * 호스트 또는 페이지의 스크립트를 위해 뒤로 이동한다. 호스트가 시작한 이동만 스크립트가 요청한 창 닫기를 취소한다(API 계약 5.23).
     *
     * @param n    number of entries / 칸 수
     * @param host true if the host asked / 호스트가 요청했으면 true
     */
    private void back(int n, boolean host) {
        checkAlive();
        if (n <= 0) {
            return;
        }
        synchronized (lock) {
            int target = history.index() - n;
            if (target < 0) {
                return;
            }
            if (host) {
                cancelWindowCloseLocked();
            }
            // 같은 문서 안의 항목(프래그먼트만 다른 항목)이면 다시 읽지 않고 현재 문서에서 이동한다.
            if (!startTraversalLocked(history.get(target), target)) {
                startLocked(NavigationType.HISTORY, null, null, null, false, history.get(target), target);
            }
        }
    }

    /**
     * Goes forward n entries; does nothing if exactly n entries forward do not exist (API contract 5.5).
     * <p>
     * 이력을 n 칸 앞으로 이동한다. 정확히 n 칸 앞이 없으면 아무 동작도 하지 않는다(API 계약 5.5).
     *
     * @param n number of entries / 칸 수
     * @throws IllegalStateException if disposed / 폐기되었을 때
     */
    public void forward(int n) {
        forward(n, true);
    }

    /**
     * Goes forward for the host or for a script of the page. Only a move that the host started cancels a closing of the window that a
     * script requested (API contract 5.23).
     * <p>
     * 호스트 또는 페이지의 스크립트를 위해 앞으로 이동한다. 호스트가 시작한 이동만 스크립트가 요청한 창 닫기를 취소한다(API 계약 5.23).
     *
     * @param n    number of entries / 칸 수
     * @param host true if the host asked / 호스트가 요청했으면 true
     */
    private void forward(int n, boolean host) {
        checkAlive();
        if (n <= 0) {
            return;
        }
        synchronized (lock) {
            long target = (long) history.index() + n;
            if (target >= history.size()) {
                return;
            }
            if (host) {
                cancelWindowCloseLocked();
            }
            if (!startTraversalLocked(history.get((int) target), (int) target)) {
                startLocked(NavigationType.HISTORY, null, null, null, false, history.get((int) target), (int) target);
            }
        }
    }

    /**
     * Shows a short message in the status text without changing the progress (used for downloads, which never change the page, the
     * history or the progress). Does nothing after disposal.
     * <p>
     * 진행률을 바꾸지 않고 상태 메시지에 짧은 문구를 보인다(페이지, 이력, 진행률을 바꾸지 않는 다운로드가 쓴다). 폐기된 뒤에는 아무것도 하지 않는다.
     *
     * @param text the message / 메시지
     */
    public void setStatusMessage(String text) {
        if (!disposed && text != null) {
            final String oldText;
            final String visibleText;
            synchronized (this) {
                oldText = getStatusText();
                statusText = text;
                visibleText = getStatusText();
            }
            fireStatusText(oldText, visibleText);
        }
    }

    /**
     * Starts a navigation that the page itself asked for (the default action of a link, <code>location.assign</code>,
     * <code>location.replace</code>, assigning <code>location.href</code>). An address that differs from the current page only in the
     * fragment is a navigation inside the same document: the page is not requested again, the history gets an entry (or the current entry
     * changes for <code>replace</code>), the target scrolls into view and <code>hashchange</code> fires. Addresses outside the allowed
     * schemes are ignored. Never throws, also after disposal.
     * <p>
     * 페이지가 스스로 요청한 이동을 시작한다(링크의 기본 동작, <code>location.assign</code>, <code>location.replace</code>,
     * <code>location.href</code> 대입). 현재 페이지와 프래그먼트만 다른 주소는 같은 문서 안의 이동이다. 페이지를 다시 요청하지 않고, 이력에 항목을
     * 추가하며(<code>replace</code> 이면 현재 항목을 바꾼다), 대상이 보이도록 스크롤하고, <code>hashchange</code> 를 보낸다. 허용된 스킴 밖의
     * 주소는 무시한다. 폐기된 뒤에도 예외를 던지지 않는다.
     *
     * @param url     absolute target address / 절대 대상 주소
     * @param replace true to replace the current history entry / 현재 이력 항목을 바꾸려면 true
     */
    void navigateFromPage(String url, boolean replace) {
        if (SchemePolicy.classify(url) == SchemePolicy.Kind.JAVASCRIPT) {
            PageScripts target = topContext.getScripts();
            navigateJavascript(url, target, target);
            return;
        }
        PageSnapshot source = current;
        PageDocument html = source.getDocument();
        org.duckdns.hjow.swingwebpanel.dom.Document document = html instanceof HtmlPageDocument ? ((HtmlPageDocument) html).getDocument() : null;
        navigateFromPage(url, replace, document == null ? source.getContentSecurityPolicy() : document.getContentSecurityPolicy());
    }

    /** Starts a web navigation with the initiating document's policy for local responses.
     * 로컬 응답에 적용할 시작 문서의 정책으로 웹 탐색을 시작한다.
     * @param url absolute target address / 절대 대상 주소
     * @param replace whether to replace the history entry / 이력 항목을 교체하는지 여부
     * @param initiatorPolicy initiating document policy or null / 시작 문서의 정책 또는 null */
    void navigateFromPage(String url, boolean replace, ContentSecurityPolicy initiatorPolicy) {
        if (disposed || url == null) {
            return;
        }
        SchemePolicy.Kind kind = SchemePolicy.classify(url);
        if (kind == SchemePolicy.Kind.INVALID || kind == SchemePolicy.Kind.ABOUT_TEXT || kind == SchemePolicy.Kind.BLOCKED
                || kind == SchemePolicy.Kind.JAVASCRIPT) {
            return;
        }
        String target = canonical(url.trim());
        synchronized (lock) {
            if (disposed) {
                return;
            }
            // data 문서의 해시 이동은 허용하지만 페이지가 시작한 새 최상위 data 탐색은 막는다.
            if (!startFragmentLocked(target, replace) && kind != SchemePolicy.Kind.DATA) {
                startLocked(replace ? NavigationType.REPLACE : NavigationType.NAVIGATE, target, null, null, false, null, -1, null, null,
                        initiatorPolicy, null);
            }
        }
    }

    /** Evaluates a page-initiated javascript URL in the stable top context. / 페이지가 시작한 javascript URL을 고정 최상위 문맥에서 평가한다.
     * @param url executable address / 실행 주소
     * @param source requesting document scripts / 요청 문서의 스크립트 환경
     * @param target target document scripts / 대상 문서의 스크립트 환경 */
    void navigateJavascript(String url, final PageScripts source, final PageScripts target) {
        if (target == null || !(target.getEnvironment() instanceof PageRuntime)) {
            return;
        }
        final String address = canonical(url);
        final int requestId = nav.currentId();
        final Runnable evaluation = new Runnable() {
            /** Runs after the requesting script and gives precedence to later navigations. / 요청 스크립트 다음에 실행하며 뒤의 탐색을 우선한다. */
            public void run() {
                if (disposed || !nav.isCurrent(requestId) || topContext.getScripts() != target
                        || !FrameNavigator.permitsJavascriptNavigation(source, target, address)) {
                    return;
                }
                String html = target.evaluateJavascriptNavigation(address);
                if (html != null) {
                    synchronized (lock) {
                        if (!disposed && nav.isCurrent(requestId) && topContext.getScripts() == target) {
                            org.duckdns.hjow.swingwebpanel.dom.Document document = target.getDocument();
                            PageSnapshot generated = current.javascriptReplacement(html, document.getOriginUrl(), document.getContentSecurityPolicy());
                            startLocked(NavigationType.REPLACE, null, null, null, false, generated, -1);
                        }
                    }
                }
            }
        };
        ((PageRuntime) target.getEnvironment()).afterConfirmation(new Runnable() {
            /** Queues evaluation after the target entered the session. / 대상이 세션에 확정된 뒤 평가를 예약한다. */
            public void run() {
                submitDocumentTask(evaluation);
            }
        });
    }

    /**
     * Starts the download of a link with the <code>download</code> attribute (same origin): the response is saved as a file whatever its type
     * and the page, the URL and the history stay as they are. An address outside the allowed schemes is ignored. Never throws, also after
     * disposal.
     * <p>
     * <code>download</code> 속성이 있는 링크(같은 오리진)의 다운로드를 시작한다: 응답은 형식과 관계없이 파일로 저장되며 페이지, URL, 이력은 그대로이다.
     * 허용된 스킴 밖의 주소는 무시한다. 폐기된 뒤에도 예외를 던지지 않는다.
     *
     * @param url  absolute address of the file / 파일의 절대 주소
     * @param name the suggested file name (empty for none) / 제안하는 파일 이름(없으면 빈 문자열)
     */
    void downloadFromPage(String url, String name) {
        if (disposed || url == null) {
            return;
        }
        SchemePolicy.Kind kind = SchemePolicy.classify(url);
        if (kind == SchemePolicy.Kind.INVALID || kind == SchemePolicy.Kind.ABOUT_TEXT || kind == SchemePolicy.Kind.BLOCKED
                || kind == SchemePolicy.Kind.JAVASCRIPT) {
            return;
        }
        String target = canonical(url.trim());
        synchronized (lock) {
            if (disposed) {
                return;
            }
            startLocked(NavigationType.NAVIGATE, target, null, null, false, null, -1, null, name == null ? "" : name);
        }
    }

    /**
     * Sends a captured object URL to the download manager without starting a navigation.
     * <p>
     * 이동을 시작하지 않고 확보한 객체 URL을 다운로드 관리자에게 넘긴다.
     *
     * @param url the clicked URL / 클릭한 URL
     * @param name link's suggested name, or null / 링크가 제안한 이름 또는 null
     * @param blob the entry resolved in the initiating document's scope / 시작 문서의 범위에서 확인한 객체
     */
    void downloadBlobFromPage(String url, String name, BlobUrlStore.Entry blob) {
        synchronized (lock) {
            if (!disposed) {
                enqueueBlobDownloadLocked(canonical(url), name, blob, DownloadRequiredException.Reason.LINK_DOWNLOAD);
            }
        }
    }

    /**
     * Shares a local download with the Swing handler, preserving the current document and progress.
     * <p>
     * 현재 문서와 진행률을 유지하면서 로컬 다운로드를 Swing 처리기에 넘긴다.
     *
     * @param url the requested URL / 요청 URL
     * @param name suggested file name, if any / 제안 파일명. 없으면 null
     * @param blob the captured data / 확보한 데이터
     * @param reason why the response is being saved / 응답을 저장하는 이유
     */
    private void enqueueBlobDownloadLocked(String url, String name, BlobUrlStore.Entry blob, DownloadRequiredException.Reason reason) {
        final NavigationRequest request = new NavigationRequest(nav.currentId(), NavigationType.NAVIGATE, url, null, null,
                false, null, -1, requestUserAgent(), headers.copy(), javascriptEnabled, new CancelToken(), FRAME_SINK, null, name).withBlobUrlEntry(blob);
        final DownloadRequiredException download = new DownloadRequiredException(url, url, blobMime(blob),
                NetworkPageLoader.attachmentName(name), blob.length(), reason);
        SwingUtilities.invokeLater(new Runnable() {
            /** Hands off the captured bytes without holding the session lock. / 세션 잠금 없이 확보한 바이트를 넘긴다. */
            public void run() {
                handleDownload(request, download);
            }
        });
    }

    /**
     * Returns the media type of a blob navigation.
     * <p>
     * 객체 URL 이동의 미디어 타입을 반환한다.
     *
     * @param blob captured blob / 확보한 객체
     * @return media type, with the loader's binary default / 로더의 기본 바이너리 타입을 포함한 미디어 타입
     */
    private static String blobMime(BlobUrlStore.Entry blob) {
        return blob.getMimeType().length() == 0 ? "application/octet-stream" : ContentType.parse(blob.getMimeType()).getMime();
    }

    /** Discards the progress of the navigations of frames, whose status the page itself reports. / 프레임 이동의 진행률은 버린다. 페이지 자체가 상태를 보고한다. */
    private static final ProgressSink FRAME_SINK = new ProgressSink() {
        /**
         * Ignores the report.
         * <p>
         * 보고를 무시한다.
         *
         * @param requestId  the request / 요청
         * @param statusText the status text / 상태 문구
         * @param progress   the progress / 진행률
         */
        public void report(int requestId, String statusText, int progress) {
            return;
        }
    };

    /**
     * Builds the request that loads a nested browsing context with the settings of the component (user agent, extra headers, JavaScript flag).
     * The request carries the number of the navigation of the page that owns the frame, so it ends together with that page.
     * <p>
     * 컴포넌트의 설정(User-Agent, 추가 헤더, JavaScript 설정)으로 중첩 브라우징 문맥을 로드하는 요청을 만든다. 요청은 프레임을 소유한 페이지의 이동 번호를
     * 가지므로 그 페이지와 함께 끝난다.
     *
     * @param requestId the navigation number of the owning page / 소유 페이지의 이동 번호
     * @param url       the address to load / 로드할 주소
     * @param force     true to bypass the caches / 캐시를 우회하려면 true
     * @param cancel    the cancellation token of this load / 이 로드의 취소 토큰
     * @param frame     the frame / 프레임
     * @param post      the form body or null / 폼 본문 또는 null
     * @param scripting false if the sandbox forbids scripts / 샌드박스가 스크립트를 막으면 false
     * @return the request / 요청
     */
    NavigationRequest frameRequest(int requestId, String url, boolean force, CancelToken cancel, FrameContext frame, PostData post,
            boolean scripting) {
        synchronized (lock) {
            return new NavigationRequest(requestId, NavigationType.NAVIGATE, url, null, null, force, null, -1, requestUserAgent(), headers.copy(),
                    scripting && javascriptEnabled, cancel, FRAME_SINK, post, null).withFrame(frame)
                    .withHostContentSecurityPolicy(frame.owner.presentation.hostContentSecurityPolicy)
                    .withScriptExecutionPolicy(frame.owner.presentation.scriptExecutionPolicy);
        }
    }

    /**
     * Queues a read (a network load of a frame) on the loader threads of the component.
     * <p>
     * 컴포넌트의 읽기 스레드에 읽기(프레임의 네트워크 로드)를 올린다.
     *
     * @param work the work / 작업
     * @return false if the component was shut down / 컴포넌트가 종료되었으면 false
     */
    boolean submitRead(Runnable work) {
        return nav.submit(work);
    }

    /**
     * Tells whether a navigation number is still the current one of the component.
     * <p>
     * 이동 번호가 컴포넌트의 현재 번호인지 알려 준다.
     *
     * @param id the number / 번호
     * @return true if current / 현재이면 true
     */
    boolean isCurrentRequest(int id) {
        return nav.isCurrent(id);
    }

    /**
     * Hands the response of a frame that has to be saved as a file to the download handling of the component; the frame keeps its document.
     * <p>
     * 파일로 저장해야 하는 프레임의 응답을 컴포넌트의 다운로드 처리에 넘긴다. 프레임은 문서를 그대로 둔다.
     *
     * @param request  the request of the frame / 프레임의 요청
     * @param download the description of the download / 다운로드 설명
     */
    void frameDownload(NavigationRequest request, DownloadRequiredException download) {
        handleDownload(request, download);
    }

    /** Opens the common download flow without making a page navigation.
     * 페이지를 이동하지 않고 공통 다운로드 흐름을 연다.
     * @param expected top-level page containing the media / 미디어를 포함한 최상위 페이지
     * @param media original document response metadata / 미디어 문서의 원 응답 정보
     * @param blob captured local object data, if any / 확보한 로컬 객체 데이터. 없을 수 있음 */
    void downloadMedia(final PageSnapshot expected, StandaloneMedia media, BlobUrlStore.Entry blob) {
        downloadMedia(expected, media, blob, null, media.length);
    }

    /** Opens the download flow with the exact bytes held by a PDF view. / PDF 뷰가 보관한 정확한 바이트로 다운로드를 시작한다.
     * @param expected top-level page containing the media / 미디어를 포함한 최상위 페이지
     * @param media original document response metadata / 미디어 문서의 원 응답 정보
     * @param blob optional captured local object / 선택적으로 확보한 로컬 객체
     * @param original captured response, or null to fetch / 확보한 응답. 가져오려면 null
     * @param length transfer size / 전송 크기 */
    void downloadMedia(final PageSnapshot expected, StandaloneMedia media, BlobUrlStore.Entry blob,
            final DownloadRequiredException.Original original, long length) {
        final NavigationRequest request;
        synchronized (lock) {
            if (disposed || current != expected) {
                if (original != null) {
                    original.close();
                }
                return;
            }
            request = new NavigationRequest(nav.currentId(), NavigationType.NAVIGATE, media.address, null, null,
                    false, null, -1, requestUserAgent(), headers.copy(), javascriptEnabled, new CancelToken(), FRAME_SINK, null, null)
                    .withBlobUrlEntry(blob);
        }
        final DownloadRequiredException download = new DownloadRequiredException(media.address, media.address, media.mime,
                media.disposition, length, DownloadRequiredException.Reason.MEDIA_DOWNLOAD);
        download.useOriginal(original);
        SwingUtilities.invokeLater(new Runnable() {
            /** Shows the download popup when the action still belongs to the page. / 여전히 해당 페이지의 동작이면 다운로드 창을 연다. */
            public void run() {
                try {
                    if (getSnapshot() == expected) {
                        handleDownload(request, download);
                    }
                } finally {
                    // 핸들러가 없거나 이전 페이지의 요청이면 원본 보관을 여기서 놓는다.
                    DownloadRequiredException.Original untaken = download.takeOriginal();
                    if (untaken != null) {
                        untaken.close();
                    }
                }
            }
        });
    }

    /**
     * Reloads the current page for a script (<code>location.reload()</code>). Does nothing after disposal.
     * <p>
     * 스크립트를 위해 현재 페이지를 다시 읽는다(<code>location.reload()</code>). 폐기된 뒤에는 아무것도 하지 않는다.
     */
    void reloadFromPage() {
        if (!disposed) {
            refresh(false, false);
        }
    }

    /**
     * Moves in the history for a script (<code>history.go</code>, <code>back</code>, <code>forward</code>); 0 reloads, and an impossible
     * distance does nothing. Does nothing after disposal.
     * <p>
     * 스크립트를 위해 이력에서 이동한다(<code>history.go</code>, <code>back</code>, <code>forward</code>). 0 이면 새로고침이고 불가능한 거리는
     * 아무것도 하지 않는다. 폐기된 뒤에는 아무것도 하지 않는다.
     *
     * @param delta number of entries, negative for back / 칸 수(뒤로는 음수)
     */
    void historyGoFromPage(final int delta) {
        if (disposed) {
            return;
        }
        if (delta == 0) {
            refresh(false, false);
            return;
        }
        // 이동할 위치는 문서 큐가 이 작업에 닿았을 때 정한다. 앞서 요청한 같은 문서 안의 이동(location.hash 등)이 먼저 이력에 반영되어야
        // 스크립트가 본 순서대로 뒤로/앞으로 이동한다(세션 이력 이동은 문서 큐에서 직렬로 처리한다는 규격의 순서).
        nav.submitDocumentTask(new Runnable() {
            /**
             * Moves in the history once the earlier in-document navigations have been applied.
             * <p>
             * 앞선 문서 안의 이동이 반영된 뒤 이력에서 이동한다.
             */
            public void run() {
                if (disposed) {
                    return;
                }
                try {
                    if (delta < 0) {
                        back(-delta, false);
                    } else {
                        forward(delta, false);
                    }
                } catch (IllegalStateException e) {
                    // 그 사이 컴포넌트가 폐기되었으면 이동하지 않는다.
                    return;
                }
            }
        });
    }

    /**
     * Applies <code>history.pushState</code> or <code>replaceState</code> of the confirmed page: the entry of the page gets the new URL and
     * the state object, and for <code>pushState</code> the old entry stays behind it and the forward entries are dropped. The document is not
     * requested again and no navigation starts. A pushed or replaced entry is a plain GET entry, so a form submission that the entry
     * represented is forgotten (HTML5 2014 REC 5.5.2). Never throws, also after disposal.
     * <p>
     * 확정된 페이지의 <code>history.pushState</code>, <code>replaceState</code> 를 적용한다: 페이지의 항목이 새 URL과 상태 객체를 갖고,
     * <code>pushState</code> 이면 이전 항목이 그 뒤에 남으며 앞쪽 항목은 버려진다. 문서를 다시 요청하지 않고 이동도 시작하지 않는다. 푸시하거나 바꾼
     * 항목은 일반 GET 항목이므로 항목이 나타내던 폼 제출은 잊는다(HTML5 2014 REC 5.5.2). 폐기된 뒤에도 예외를 던지지 않는다.
     *
     * @param state   the serialized state object or null / 직렬화된 상태 객체 또는 null
     * @param url     the new absolute URL (the same document origin) / 새 절대 URL(문서와 같은 오리진)
     * @param replace true to replace the current entry, false to add one / 현재 항목을 바꾸려면 true, 추가하려면 false
     */
    void updateHistoryFromPage(ClonedValue state, String url, boolean replace) {
        if (disposed || url == null) {
            return;
        }
        String target = canonical(url);
        List<PageSnapshot> dropped = null;
        PageSnapshot base;
        String oldUrl;
        synchronized (lock) {
            base = current;
            if (disposed || !(base.getDocument() instanceof HtmlPageDocument)) {
                return;
            }
            oldUrl = base.getUrl();
            if (replace) {
                base.changeLocation(target, state, null);
                history.replaceCurrent(base);
            } else {
                // 지금 항목은 문서 없는 복사본으로 남기고, 문서를 가진 현재 스냅샷이 새 항목이 된다.
                history.set(history.index(), base.withoutDocument());
                base.changeLocation(target, state, null);
                dropped = history.push(base);
            }
        }
        if (dropped != null) {
            // 앞쪽 이력에서 지워진 항목의 살아 있는 객체도 해제한다.
            for (PageSnapshot d : dropped) {
                d.dispose();
            }
        }
        fireFragmentChanged(oldUrl, base, null);
    }

    /**
     * Returns the number of entries that <code>history.length</code> reports to the page. Before the page is confirmed its own entry is not in
     * the history yet: a navigation adds one entry (and drops the forward entries), the other kinds reuse an entry.
     * <p>
     * <code>history.length</code> 가 페이지에 알리는 항목 수를 반환한다. 페이지가 확정되기 전에는 자기 항목이 아직 이력에 없다. 새 이동은 항목 하나를
     * 추가하고(앞쪽 항목은 버림) 다른 종류는 항목을 재사용한다.
     *
     * @param confirmed true if the page is confirmed / 페이지가 확정되었으면 true
     * @param type      the kind of the navigation that produced the page / 페이지를 만든 이동의 종류
     * @return the number of entries / 항목 수
     */
    int historyLength(boolean confirmed, NavigationType type) {
        synchronized (lock) {
            if (!confirmed && (type == NavigationType.NAVIGATE || type == NavigationType.SET_CONTENT)) {
                return history.index() + 2;
            }
            return history.size();
        }
    }

    /**
     * Starts a navigation inside the confirmed document if the target differs from the current address only in the fragment (the caller
     * holds the lock). The current page keeps its document; only its URL and the history change, on the document thread.
     * <p>
     * 대상이 현재 주소와 프래그먼트만 다르면 확정된 문서 안의 이동을 시작한다(호출자가 잠금을 쥐고 있다). 현재 페이지는 문서를 그대로
     * 유지하며 문서 스레드에서 URL과 이력만 바뀐다.
     *
     * @param target  the canonical target address / 정규화한 대상 주소
     * @param replace true to replace the current entry / 현재 항목을 바꾸려면 true
     * @return true if the navigation was handled inside the document / 문서 안의 이동으로 처리했으면 true
     */
    private boolean startFragmentLocked(final String target, final boolean replace) {
        final PageSnapshot base = current;
        if (!(base.getDocument() instanceof HtmlPageDocument) || !NavigationPolicy.hasFragment(target)
                || !NavigationPolicy.sameDocument(base.getUrl(), target)) {
            return false;
        }
        // 주소가 완전히 같으면(프래그먼트도 같으면) 항목을 더하지 않고 스크롤만 다시 한다.
        final boolean sameEntry = replace || target.equals(base.getUrl());
        navigationCount++;
        final int id = claimRequestLocked();
        boolean queued = nav.submitDocumentTask(new Runnable() {
            /**
             * Changes the URL and the history on the document thread.
             * <p>
             * 문서 스레드에서 URL과 이력을 바꾼다.
             */
            public void run() {
                commitFragment(id, base, target, sameEntry, null, -1);
            }
        });
        if (!queued) {
            nav.cancelCurrent();
        }
        return true;
    }

    /**
     * Returns the request number for a navigation inside the confirmed document (the caller holds the lock). When nothing else is loading,
     * that is the number of the request that produced the page, so the page and its scripts stay alive; when another navigation is in
     * flight, that navigation is cancelled by starting a new request.
     * <p>
     * 확정된 문서 안의 이동에 쓸 요청 번호를 반환한다(호출자가 잠금을 쥐고 있다). 다른 읽기가 없으면 페이지를 만든 요청의 번호이므로 페이지와 그
     * 스크립트가 살아 있고, 다른 이동이 진행 중이면 새 요청을 시작하여 그 이동을 취소한다.
     *
     * @return the request number / 요청 번호
     */
    private int claimRequestLocked() {
        if (nav.currentId() == confirmedRequestId) {
            return confirmedRequestId;
        }
        return nav.begin().id;
    }

    /**
     * Starts the move to a history entry of the same loaded document (the entries differ in the fragment, or in the address and state that
     * <code>history.pushState</code> gave them); the caller holds the lock. The entries of one document share the document identifier, so
     * the document is never requested again for such a move.
     * <p>
     * 같은 문서의 이력 항목(프래그먼트가 다르거나 <code>history.pushState</code> 가 준 주소와 상태가 다른 항목)으로의 이동을 시작한다. 호출자가 잠금을
     * 쥐고 있다. 한 문서의 항목은 문서 식별자를 공유하므로 이런 이동에서는 문서를 다시 요청하지 않는다.
     *
     * @param entry       the target entry / 대상 항목
     * @param targetIndex its position / 그 위치
     * @return true if handled inside the document / 문서 안의 이동으로 처리했으면 true
     */
    private boolean startTraversalLocked(final PageSnapshot entry, final int targetIndex) {
        final PageSnapshot base = current;
        if (!(base.getDocument() instanceof HtmlPageDocument) || entry.getDocumentId() != base.getDocumentId()) {
            return false;
        }
        final String target = entry.getUrl();
        navigationCount++;
        final int id = claimRequestLocked();
        boolean queued = nav.submitDocumentTask(new Runnable() {
            /**
             * Moves inside the document on the document thread.
             * <p>
             * 문서 스레드에서 문서 안의 이동을 한다.
             */
            public void run() {
                commitFragment(id, base, target, true, entry, targetIndex);
            }
        });
        if (!queued) {
            nav.cancelCurrent();
        }
        return true;
    }

    /**
     * Applies a navigation inside the document on the document thread: the current snapshot (and its document) takes the new URL, the
     * history records it, and the observer scrolls to the target.
     * <p>
     * 문서 안의 이동을 문서 스레드에서 적용한다: 현재 스냅샷(과 그 문서)이 새 URL을 갖고, 이력에 기록되며, 관찰자가 대상으로 스크롤한다.
     *
     * @param id          request number / 요청 번호
     * @param base        the page that the move started from / 이동을 시작한 페이지
     * @param target      the new URL / 새 URL
     * @param sameEntry   true if the current entry is replaced instead of a new one being added / 새 항목을 더하지 않고 현재 항목을 바꾸면 true
     * @param entry       the history entry that a traversal moves to (its URL and state become those of the page), or null / 이력 이동이 향하는
     *                    항목(그 URL과 상태가 페이지의 것이 된다). 이동이 아니면 null
     * @param targetIndex the history position to move to, or -1 for a navigation / 이동할 이력 위치. 이동이면 -1
     */
    private void commitFragment(int id, PageSnapshot base, String target, boolean sameEntry, PageSnapshot entry, int targetIndex) {
        List<PageSnapshot> dropped = null;
        String oldUrl;
        ClonedValue state;
        boolean popState;
        synchronized (lock) {
            if (disposed || !nav.isCurrent(id) || current != base) {
                return;
            }
            oldUrl = base.getUrl();
            if (targetIndex >= 0) {
                // 이력 이동: 지금 항목은 문서 없는 복사본으로 남기고 대상 위치로 옮긴 뒤 그 자리에 문서를 가진 현재 스냅샷을 둔다.
                // 대상 항목의 URL, 상태, 폼 제출이 페이지의 것이 된다(항목이 다르므로 popstate 를 보낸다).
                history.set(history.index(), base.withoutDocument());
                history.moveTo(targetIndex);
                state = entry.getHistoryState();
                base.changeLocation(entry.getUrl(), state, entry.getPost());
                history.replaceCurrent(base);
                popState = true;
            } else if (sameEntry) {
                // 같은 주소로 다시 가는 이동은 항목을 그대로 두고, 주소가 다른 replace 는 상태 없는 새 항목으로 바꾼다.
                boolean sameUrl = target.equals(oldUrl);
                state = sameUrl ? base.getHistoryState() : null;
                base.changeLocation(target, state, sameUrl ? base.getPost() : null);
                history.replaceCurrent(base);
                popState = !sameUrl;
            } else {
                // 프래그먼트 이동이 만드는 새 항목은 상태가 없다.
                history.set(history.index(), base.withoutDocument());
                state = null;
                base.changeLocation(target, null, null);
                dropped = history.push(base);
                popState = true;
            }
        }
        double[] where = ((HtmlPageDocument) base.getDocument()).locationChanged(oldUrl, base.getUrl(), state, popState);
        if (dropped != null) {
            // 앞쪽 이력에서 지워진 항목의 살아 있는 객체도 해제한다.
            for (PageSnapshot d : dropped) {
                d.dispose();
            }
        }
        fireFragmentChanged(oldUrl, base, where);
        updateStatus("Done", 100);
    }

    /**
     * Notifies the observer of a navigation inside the document.
     * <p>
     * 관찰자에게 문서 안의 이동을 알린다.
     *
     * @param oldUrl   the URL before / 이전 URL
     * @param snapshot the page with its new URL / 새 URL을 가진 페이지
     * @param where    the target box in document coordinates or null / 문서 좌표의 대상 상자. 없으면 null
     */
    private void fireFragmentChanged(final String oldUrl, final PageSnapshot snapshot, final double[] where) {
        final SessionListener l = listener;
        if (l == null) {
            return;
        }
        SwingUtilities.invokeLater(new Runnable() {
            /**
             * Notifies the URL change and the scroll target on the EDT.
             * <p>
             * EDT 에서 URL 변경과 스크롤 대상을 알린다.
             */
            public void run() {
                l.fragmentChanged(oldUrl, snapshot, where);
                if (!oldUrl.equals(snapshot.getUrl())) {
                    l.pageChanged(oldUrl, snapshot.getUrl());
                }
            }
        });
    }

    /**
     * Forwards a scroll request of a script to the component (on the EDT), see {@link SessionListener#scrollRequested(double, double)}.
     * <p>
     * 스크립트의 스크롤 요청을 컴포넌트에 전달한다(EDT 에서). {@link SessionListener#scrollRequested(double, double)} 참조.
     *
     * @param x the x in document pixels / 문서 픽셀의 x
     * @param y the y in document pixels / 문서 픽셀의 y
     */
    void requestScroll(final double x, final double y) {
        final SessionListener l = listener;
        if (l == null || disposed) {
            return;
        }
        SwingUtilities.invokeLater(new Runnable() {
            /**
             * Passes the request to the listener on the EDT.
             * <p>
             * EDT 에서 리스너에 요청을 넘긴다.
             */
            public void run() {
                if (!disposed) {
                    l.scrollRequested(x, y);
                }
            }
        });
    }

    /**
     * Reloads the current page (API contract 5.8).
     * <p>
     * 현재 페이지를 다시 읽는다(API 계약 5.8).
     *
     * @param force true to bypass caches / 캐시를 우회하려면 true
     * @throws IllegalStateException if disposed / 폐기되었을 때
     */
    public void refresh(boolean force) {
        refresh(force, true);
    }

    /**
     * Reloads the page for the host or for a script of the page. Only a reload that the host started cancels a closing of the window
     * that a script requested (API contract 5.23).
     * <p>
     * 호스트 또는 페이지의 스크립트를 위해 페이지를 다시 읽는다. 호스트가 시작한 새로고침만 스크립트가 요청한 창 닫기를 취소한다(API 계약 5.23).
     *
     * @param force true to bypass caches / 캐시를 우회하려면 true
     * @param host  true if the host asked / 호스트가 요청했으면 true
     */
    private void refresh(boolean force, boolean host) {
        checkAlive();
        if (host) {
            synchronized (lock) {
                cancelWindowCloseLocked();
            }
        }
        PageSnapshot shown = current;
        // 폼 제출이 만든 페이지는 자동으로 다시 보내지 않고 사용자가 동의한 뒤에만 다시 보낸다.
        if (shown.getPost() != null) {
            resubmit(shown, force);
            return;
        }
        synchronized (lock) {
            PageSnapshot cur = current;
            startLocked(NavigationType.REFRESH, null, null, null, force, cur, history.index());
        }
    }

    /**
     * Installs the confirmer that is asked before a form is sent again (a refresh of a page that a <code>POST</code> produced). Without
     * one the form is never sent again.
     * <p>
     * 폼을 다시 보내기 전에(<code>POST</code> 가 만든 페이지의 새로고침) 묻는 확인기를 설치한다. 없으면 폼을 다시 보내지 않는다.
     *
     * @param confirmer the confirmer or null / 확인기 또는 null
     */
    public void setResubmitConfirmer(ResubmitConfirmer confirmer) {
        this.resubmitConfirmer = confirmer;
    }

    /**
     * Sends the form of a shown page again if the user agrees: the question is asked on the event dispatch thread, a form whose body was
     * too large to keep is never sent again, and nothing is sent when the user went elsewhere in the meantime.
     * <p>
     * 사용자가 동의하면 보이는 페이지의 폼을 다시 보낸다: 질문은 이벤트 디스패치 스레드에서 하고, 본문이 너무 커서 보관하지 않은 폼은 다시 보내지
     * 않으며, 그 사이 사용자가 다른 곳으로 갔으면 아무것도 보내지 않는다.
     *
     * @param page  the page that a form produced / 폼이 만든 페이지
     * @param force true to bypass caches / 캐시를 우회하려면 true
     */
    private void resubmit(final PageSnapshot page, final boolean force) {
        final PostData data = page.getPost();
        final ResubmitConfirmer asker = resubmitConfirmer;
        if (!data.isResendable()) {
            setStatusMessage("The form cannot be sent again: its data was too large to keep");
            return;
        }
        if (asker == null) {
            setStatusMessage("The form was not sent again: no confirmation is available");
            return;
        }
        SwingUtilities.invokeLater(new Runnable() {
            /**
             * Asks the user and sends the form again on a yes.
             * <p>
             * 사용자에게 묻고 승낙하면 폼을 다시 보낸다.
             */
            public void run() {
                if (disposed) {
                    return;
                }
                boolean yes;
                try {
                    yes = asker.confirmResubmit(page.getUrl());
                } catch (RuntimeException e) {
                    yes = false;
                }
                if (!yes) {
                    setStatusMessage("The form was not sent again");
                    return;
                }
                synchronized (lock) {
                    // 묻는 동안 다른 페이지로 이동했거나 폐기되었으면 보내지 않는다.
                    if (disposed || current != page) {
                        return;
                    }
                    startLocked(NavigationType.REFRESH, null, null, null, force, page, history.index(), data, null);
                }
            }
        });
    }

    /**
     * Receives a form submission of the page and starts the navigation that it asks for (the {@link FormSubmitSink} contract; the call
     * arrives on the document thread of the page and does not block it).
     * <p>
     * 페이지의 폼 제출을 받아 그것이 요구하는 이동을 시작한다({@link FormSubmitSink} 계약. 호출은 페이지의 문서 스레드에서 오며 이 스레드를 막지 않는다).
     *
     * @param submission the submission / 제출 정보
     */
    public void submit(org.duckdns.hjow.swingwebpanel.dom.html.FormSubmission submission) {
        submitForm(submission);
    }

    /**
     * Starts the navigation that a form submission asks for (called by the form host of the page on the document thread). A
     * <code>GET</code> is an ordinary navigation to the address with the query; a <code>POST</code> sends the body to an http or https
     * address and the page that answers keeps the submission, so that the history shows it from its stored source and a refresh asks the
     * user. The navigation policy of links applies: only the allowed schemes, never from a network page to the class path. The
     * <code>target</code> is not used (there is one browsing context). Never throws, also after disposal.
     * <p>
     * 폼 제출이 요구하는 이동을 시작한다(페이지의 폼 호스트가 문서 스레드에서 부른다). <code>GET</code> 은 쿼리가 붙은 주소로의 일반 이동이고,
     * <code>POST</code> 는 http/https 주소로 본문을 보내며 응답한 페이지는 제출을 보관하여 이력은 저장한 원문으로 보여 주고 새로고침은 사용자에게
     * 묻는다. 링크의 이동 정책이 적용된다: 허용된 스킴만, 네트워크 페이지에서 클래스패스로는 가지 않는다. <code>target</code> 은 쓰지 않는다(브라우징
     * 문맥이 하나다). 폐기된 뒤에도 예외를 던지지 않는다.
     *
     * @param submission the submission / 제출 정보
     */
    void submitForm(org.duckdns.hjow.swingwebpanel.dom.html.FormSubmission submission) {
        if (disposed || submission == null || submission.getUrl() == null) {
            return;
        }
        String url = submission.getUrl().trim();
        SchemePolicy.Kind kind = SchemePolicy.classify(url);
        if (kind == SchemePolicy.Kind.JAVASCRIPT) {
            navigateFromPage(url, false);
            return;
        }
        if (kind == SchemePolicy.Kind.INVALID || kind == SchemePolicy.Kind.ABOUT_TEXT || kind == SchemePolicy.Kind.BLOCKED || kind == SchemePolicy.Kind.DATA
                || !NavigationPolicy.allowed(current.getUrl(), url)) {
            return;
        }
        boolean post = org.duckdns.hjow.swingwebpanel.dom.html.FormSubmission.POST.equals(submission.getMethod());
        if (post && kind != SchemePolicy.Kind.HTTP && kind != SchemePolicy.Kind.HTTPS) {
            setStatusMessage("A form can only be sent with POST to an http or https address");
            return;
        }
        String target = canonical(url);
        PostData data = null;
        if (post) {
            data = PostData.outgoing(submission, current.getUrl());
        }
        synchronized (lock) {
            if (disposed) {
                return;
            }
            // GET 이 현재 문서의 프래그먼트로만 가는 경우는 같은 문서 안의 이동이다. 그 밖에는 새 페이지를 요청한다.
            if (post || !startFragmentLocked(target, false)) {
                startLocked(NavigationType.NAVIGATE, target, null, null, false, null, -1, data, null);
            }
        }
    }

    /**
     * Cancels the running navigation, if any, and resets progress (extension method).
     * <p>
     * 진행 중인 이동이 있으면 취소하고 진행률을 되돌린다(확장 메서드).
     *
     * @throws IllegalStateException if disposed / 폐기되었을 때
     */
    public void stop() {
        checkAlive();
        synchronized (lock) {
            nav.cancelCurrent();
        }
        updateStatus("", 100);
    }

    /**
     * Starts a navigation (takes the lock).
     * <p>
     * 이동을 시작한다(잠금을 잡는다).
     *
     * @param type        navigation type / 이동 종류
     * @param url         target URL / 대상 URL
     * @param content     source for set-content / set-content 의 원문
     * @param mime        MIME type for set-content / set-content 의 MIME 타입
     * @param force       bypass caches / 캐시 우회
     * @param restore     stored entry or null / 보관된 항목 또는 null
     * @param targetIndex history position or -1 / 이력 위치 또는 -1
     */
    private void start(NavigationType type, String url, String content, String mime, boolean force, PageSnapshot restore, int targetIndex) {
        synchronized (lock) {
            startLocked(type, url, content, mime, force, restore, targetIndex);
        }
    }

    /**
     * Starts a navigation while holding the lock: takes a request number, cancels the previous work and queues the load.
     * <p>
     * 잠금을 잡은 채 이동을 시작한다: 요청 번호를 받고 이전 작업을 취소한 뒤 읽기를 대기열에 넣는다.
     *
     * @param type        navigation type / 이동 종류
     * @param url         target URL, or null to take it from the stored entry / 대상 URL. 보관된 항목에서 가져오려면 null
     * @param content     source for set-content / set-content 의 원문
     * @param mime        MIME type for set-content / set-content 의 MIME 타입
     * @param force       bypass caches / 캐시 우회
     * @param restore     stored entry or null / 보관된 항목 또는 null
     * @param targetIndex history position or -1 / 이력 위치 또는 -1
     */
    private void startLocked(NavigationType type, String url, String content, String mime, boolean force, PageSnapshot restore,
            int targetIndex) {
        startLocked(type, url, content, mime, force, restore, targetIndex, null, null);
    }

    /**
     * Starts a navigation while holding the lock, optionally sending a form (<code>POST</code>) or saving the response as a file.
     * <p>
     * 잠금을 잡은 채 이동을 시작한다. 폼을 보내거나(<code>POST</code>) 응답을 파일로 저장할 수 있다.
     *
     * @param type        navigation type / 이동 종류
     * @param url         target URL, or null to take it from the stored entry / 대상 URL. 보관된 항목에서 가져오려면 null
     * @param content     source for set-content / set-content 의 원문
     * @param mime        MIME type for set-content / set-content 의 MIME 타입
     * @param force       bypass caches / 캐시 우회
     * @param restore     stored entry or null / 보관된 항목 또는 null
     * @param targetIndex history position or -1 / 이력 위치 또는 -1
     * @param post        the form to send or null / 보낼 폼 또는 null
     * @param downloadName the suggested file name to save the response as a file (empty for none), or null / 응답을 파일로 저장할 때 제안하는 이름(없으면 빈 문자열). 일반 이동이면 null
     */
    private void startLocked(NavigationType type, String url, String content, String mime, boolean force, PageSnapshot restore,
            int targetIndex, PostData post, String downloadName) {
        startLocked(type, url, content, mime, force, restore, targetIndex, post, downloadName, null, null);
    }

    /** Queues a navigation with an optional policy for a captured local response.
     * 캡처한 로컬 응답에 적용할 선택 정책을 포함해 탐색을 예약한다.
     * @param type kind of navigation / 탐색의 종류
     * @param url target URL / 대상 URL
     * @param content inline content or null / 인라인 원문 또는 null
     * @param mime inline MIME or null / 인라인 MIME 또는 null
     * @param force true to bypass the cache / 캐시를 우회하면 true
     * @param restore stored snapshot or null / 저장 원문 또는 null
     * @param targetIndex history position or -1 / 이력 위치 또는 -1
     * @param post form body or null / 폼 본문 또는 null
     * @param downloadName suggested filename or null / 제안한 파일 이름 또는 null
     * @param initiatorPolicy web initiator's policy or null / 웹 시작 문서의 정책 또는 null
     * @param openedBlob object URL accepted from the window that opened this one / 현재 창을 연 창에서 받아들인 객체 URL */
    private void startLocked(NavigationType type, String url, String content, String mime, boolean force, PageSnapshot restore,
            int targetIndex, PostData post, String downloadName, ContentSecurityPolicy initiatorPolicy, BlobUrlStore.Entry openedBlob) {
        String target = url;

        String text = content;
        String textMime = mime;
        // 이력/새로고침은 보관된 항목에서 주소와(텍스트면) 원문을 가져온다.
        if (restore != null && target == null) {
            target = restore.getUrl();
            if (restore.getKind() == PageKind.TEXT) {
                text = restore.getContent();
                textMime = restore.getMimeType();
            }
        }
        // URL을 검증한 뒤에 nav.begin이 기존 생성 문서의 수명을 끝내도 읽을 바이트를 유지한다.
        BlobUrlStore store = blobUrls;
        BlobUrlStore.Entry blob = openedBlob;
        String javascriptOrigin = restore != null && type != NavigationType.REFRESH ? restore.javascriptOrigin() : null;
        if (blob == null && javascriptOrigin == null && store != null && "blob".equals(UrlUtil.getScheme(target))) {
            blob = store.resolve(target, null, null, true);
        }
        // 이미 확인된 바이너리 객체를 저장할 때는 현재 문서의 이동 번호와 실행 범위를 그대로 유지한다.
        boolean displaysPdf = loader instanceof ParsingPageLoader && ((ParsingPageLoader) loader).displaysPdf();
        if (blob != null && post == null && ContentClassifier.kindOfMime(blobMime(blob), displaysPdf) == ContentKind.DOWNLOAD) {
            enqueueBlobDownloadLocked(target, downloadName, blob, DownloadRequiredException.Reason.NOT_DISPLAYABLE);
            return;
        }
        NavigationController.Ticket ticket = nav.begin();
        navigationCount++;
        ContentSecurityPolicy localPolicy = blob == null ? null : restore == null ? initiatorPolicy : restore.getContentSecurityPolicy();
        final NavigationRequest request = new NavigationRequest(ticket.id, type, target, text, textMime, force, restore, targetIndex,
                requestUserAgent(), headers.copy(), javascriptEnabled, ticket.token, sink, post, downloadName).withBlobUrlEntry(blob).withLocalPolicy(localPolicy)
                .withHostContentSecurityPolicy(hostContentSecurityPolicy).withScriptExecutionPolicy(scriptExecutionPolicy);
        if (javascriptOrigin != null) {
            request.withInheritedOrigin(javascriptOrigin, restore.getBaseUrl());
        }
        updateStatus("Loading " + target, 0);
        boolean queued = nav.submit(new Runnable() {
            /**
             * Loads the page on the document thread and commits it if the request is still current.
             * <p>
             * 문서 스레드에서 페이지를 읽고 요청이 여전히 현재이면 확정한다.
             */
            public void run() {
                runNavigation(request);
            }
        });
        if (!queued) {
            nav.cancelCurrent();
        }
    }

    /**
     * Runs the loading part of one navigation on a loader thread, then hands the result to the document thread.
     * <p>
     * 이동 하나의 읽기 부분을 읽기 스레드에서 실행하고 결과를 문서 스레드에 넘긴다.
     *
     * @param request the request / 요청
     */
    private void runNavigation(NavigationRequest request) {
        if (!nav.isCurrent(request.getId())) {
            return;
        }
        PageSnapshot snapshot;
        try {
            snapshot = loader.load(request);
            if (snapshot == null) {
                throw new IllegalStateException("page loader returned null");
            }
        } catch (CancelledException e) {
            return;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        } catch (DownloadRequiredException e) {
            handleDownload(request, e);
            return;
        } catch (Throwable t) {
            if (request.getCancelToken().isCancelled()) {
                return;
            }
            snapshot = PageSnapshot.error(request.getUrl() == null ? "about:blank" : request.getUrl(),
                    "<!DOCTYPE html><html><body><h1>Error</h1><p>" + HtmlText.escape(String.valueOf(t)) + "</p></body></html>", "text/html", 500);
        }
        final PageSnapshot loaded = snapshot;
        final NavigationRequest finished = request;
        // 확정은 컴포넌트의 단일 문서 스레드에서 직렬로 수행한다. 문서 스레드가 이미 종료되었으면 읽은 페이지를 버린다.
        boolean queued = nav.submitDocumentTask(new Runnable() {
            /**
             * Confirms the loaded page on the document thread.
             * <p>
             * 문서 스레드에서 읽은 페이지를 확정한다.
             */
            public void run() {
                commit(finished, loaded);
            }
        });
        if (!queued) {
            loaded.dispose();
        }
    }

    /**
     * Handles a navigation whose response must be downloaded: the page, URL and history stay as they are (API contract section 7).
     * The installed {@link DownloadHandler} gets the download; without one the status text reports it.
     * <p>
     * 응답을 내려받아야 하는 이동을 처리한다: 페이지, URL, 이력은 그대로 둔다(API 계약 7절). 설치된 {@link DownloadHandler} 가 다운로드를 받고,
     * 없으면 상태 메시지로 알린다.
     *
     * @param request  the navigation request / 이동 요청
     * @param download description of the download / 다운로드 설명
     */
    private void handleDownload(NavigationRequest request, DownloadRequiredException download) {
        if (disposed || !nav.isCurrent(request.getId())) {
            return;
        }
        DownloadHandler h = downloadHandler;
        if (h == null) {
            reportDownloadStatus(request, download, "Download required: " + download.getFinalUrl() + " (download is not available in this build)");
            return;
        }
        // 폼 제출(POST)의 응답을 파일로 저장하려면 폼을 한 번 더 보내야 하므로 사용자가 동의해야 한다.
        if (request.getPost() != null) {
            askAndDownload(h, request, download);
            return;
        }
        reportDownloadStatus(request, download, "Download: " + download.getFinalUrl());
        try {
            h.downloadRequired(request, download);
        } catch (RuntimeException e) {
            reportDownloadStatus(request, download, "Download failed: " + e);
        }
    }

    /**
     * Reports the handoff while preserving active page progress for a local object or displayed media.
     * <p>
     * 로컬 객체나 표시한 미디어를 넘길 때 페이지의 진행률을 보존하며 상태를 보고한다.
     *
     * @param request download source request / 다운로드 출처 요청
     * @param download response description and download cause / 응답 설명과 다운로드 이유
     * @param message download status / 다운로드 상태
     */
    private void reportDownloadStatus(NavigationRequest request, DownloadRequiredException download, String message) {
        if (request.getBlobUrlEntry() == null && download.getReason() != DownloadRequiredException.Reason.MEDIA_DOWNLOAD) {
            updateStatus(message, 100);
        } else {
            setStatusMessage(message);
        }
    }

    /**
     * Saves the response of a form submission as a file after the user agreed that the form is sent a second time (the first response was
     * dropped because it has to be downloaded, and the transfer asks for the response again).
     * <p>
     * 폼 제출의 응답을 사용자가 폼을 두 번째로 보내는 데 동의한 뒤 파일로 저장한다(첫 응답은 내려받아야 하므로 버려졌고, 전송이 응답을 다시 요청한다).
     *
     * @param h        the download handler / 다운로드 핸들러
     * @param request  the navigation that sent the form / 폼을 보낸 이동
     * @param download the description of the response / 응답의 설명
     */
    private void askAndDownload(final DownloadHandler h, final NavigationRequest request, final DownloadRequiredException download) {
        final ResubmitConfirmer asker = resubmitConfirmer;
        if (asker == null || !request.getPost().isResendable()) {
            updateStatus("The response of the form cannot be saved: the form would have to be sent again", 100);
            return;
        }
        SwingUtilities.invokeLater(new Runnable() {
            /**
             * Asks the user and starts the download on a yes.
             * <p>
             * 사용자에게 묻고 승낙하면 다운로드를 시작한다.
             */
            public void run() {
                if (disposed) {
                    return;
                }
                boolean yes;
                try {
                    yes = asker.confirmResubmit(download.getUrl());
                } catch (RuntimeException e) {
                    yes = false;
                }
                if (!yes) {
                    setStatusMessage("The response of the form was not saved");
                    return;
                }
                updateStatus("Download: " + download.getFinalUrl(), 100);
                try {
                    h.downloadRequired(request, download);
                } catch (RuntimeException e) {
                    updateStatus("Download failed: " + e, 100);
                }
            }
        });
    }


    /**
     * Confirms a loaded page if its request is still current; otherwise the page is discarded.
     * <p>
     * 읽은 페이지의 요청이 여전히 현재이면 확정하고, 아니면 폐기한다.
     *
     * @param request  request that produced the page / 페이지를 만든 요청
     * @param snapshot the loaded page / 읽은 페이지
     */
    private void commit(NavigationRequest request, PageSnapshot snapshot) {
        PageSnapshot old;
        List<PageSnapshot> dropped = null;
        synchronized (lock) {
            if (disposed || !nav.isCurrent(request.getId())) {
                snapshot.dispose();
                return;
            }
            old = current;
            // 이력 이동과 새로고침으로 다시 읽은 문서는 그 항목의 상태 객체(history.state)를 이어받는다.
            if ((request.getType() == NavigationType.HISTORY || request.getType() == NavigationType.REFRESH) && request.getRestore() != null) {
                snapshot.setHistoryState(request.getRestore().getHistoryState());
            }
            // 이동 종류에 따라 이력에 기록하는 방법이 다르다.
            switch (request.getType()) {
            case NAVIGATE:
            case SET_CONTENT:
                history.set(history.index(), old.withoutDocument());
                dropped = history.push(snapshot);
                break;
            case HISTORY:
                history.set(history.index(), old.withoutDocument());
                history.moveTo(request.getTargetIndex());
                history.replaceCurrent(snapshot);
                break;
            default:
                history.replaceCurrent(snapshot);
                break;
            }
            current = snapshot;
            confirmedRequestId = request.getId();
        }
        old.dispose();
        if (snapshot.getDocument() instanceof HtmlPageDocument) {
            ((HtmlPageDocument) snapshot.getDocument()).activate(snapshot);
        }
        if (dropped != null) {
            // 앞쪽 이력에서 지워진 항목의 살아 있는 객체도 해제한다.
            for (PageSnapshot d : dropped) {
                d.dispose();
            }
        }
        firePageConfirmed(old, snapshot);
        if (snapshot.getKind() == PageKind.ERROR) {
            updateStatus("Error " + snapshot.getStatusCode(), 100);
        } else if (tracksLoad(snapshot)) {
            // 스타일시트, 이미지, 스크립트가 남아 있을 수 있는 문서는 뷰가 배치를 마치고 알려 줄 때까지 진행률을 끝내지 않는다.
            beginLoadProgress(snapshot);
        } else {
            updateStatus("Done", 100);
        }
    }

    /**
     * Tells whether the loading of a confirmed page continues after confirmation and is reported by the view: a document of the component
     * with page-owned resources, while a view is attached.
     * <p>
     * 확정된 페이지의 로딩이 확정 뒤에도 이어지고 뷰가 보고하는지 알려 준다: 뷰가 붙어 있는 동안 페이지 소유 리소스가 있는 컴포넌트의 문서.
     *
     * @param snapshot the confirmed page / 확정된 페이지
     * @return true if the progress ends later / 진행률이 나중에 끝나면 true
     */
    private boolean tracksLoad(PageSnapshot snapshot) {
        Object doc = snapshot.getDocument();
        return viewAttached && doc instanceof HtmlPageDocument && ((HtmlPageDocument) doc).getPresentation() != null;
    }

    /**
     * Marks that a view is attached and will report the loading of confirmed pages ({@link #pageLoadProgress}).
     * <p>
     * 뷰가 붙어 확정된 페이지의 로딩을 보고할 것임을 표시한다({@link #pageLoadProgress}).
     */
    void attachView() {
        viewAttached = true;
    }

    /**
     * Starts the progress after confirmation at the point where the body was received (50), unless the view already reported more.
     * <p>
     * 본문 수신이 끝난 지점(50)에서 확정 뒤의 진행률을 시작한다. 뷰가 이미 더 많이 보고했으면 그대로 둔다.
     *
     * @param snapshot the confirmed page / 확정된 페이지
     */
    private void beginLoadProgress(PageSnapshot snapshot) {
        Object doc = ((HtmlPageDocument) snapshot.getDocument()).loadToken();
        synchronized (loadLock) {
            // 뷰의 보고가 이 메서드보다 먼저 도착했으면(끝났거나 진행 중) 되돌리지 않는다.
            if (loadDone == doc || loadTracked == doc || snapshot != current || disposed) {
                return;
            }
            loadTracked = doc;
            loadPercent = LOAD_START_PERCENT;
            updateStatus("Loading resources (0/0)", LOAD_START_PERCENT);
        }
    }

    /**
     * Receives the loading state of the confirmed page from its view after each layout: how many page resources (stylesheets, images) ended
     * of the started ones, and whether the scripts finished (the window <code>load</code> event). The progress runs from 50 to 94 with the
     * ended share of the resources and becomes "Done" (100) when everything ended, a failed resource counting as ended. Reports of a page
     * that is no longer current, of an error page and of a page whose loading already ended are ignored.
     * <p>
     * 확정된 페이지의 뷰가 배치할 때마다 보내는 로딩 상태를 받는다: 시작한 페이지 리소스(스타일시트, 이미지) 중 몇 개가 끝났는지와 스크립트가
     * 끝났는지(window <code>load</code> 이벤트). 진행률은 끝난 리소스 비율에 따라 50에서 94까지 가고, 모두 끝나면(실패한 리소스도 끝난 것으로 센다)
     * "Done"(100)이 된다. 더 이상 현재가 아닌 페이지, 오류 페이지, 이미 로딩이 끝난 페이지의 보고는 무시한다.
     *
     * @param snapshot the page the view shows / 뷰가 보여 주는 페이지
     * @param finished the number of resources that ended / 끝난 리소스 수
     * @param started  the number of resources that were started / 시작한 리소스 수
     * @param scripts  true if the scripts of the page finished loading / 페이지의 스크립트 로딩이 끝났으면 true
     */
    void pageLoadProgress(PageSnapshot snapshot, int finished, int started, boolean scripts) {
        if (!(snapshot.getDocument() instanceof HtmlPageDocument) || snapshot.getKind() == PageKind.ERROR) {
            return;
        }
        // 이전 문서를 붙잡지 않도록 문서 자체가 아니라 문서마다 하나인 작은 표식으로 비교한다.
        Object doc = ((HtmlPageDocument) snapshot.getDocument()).loadToken();
        synchronized (loadLock) {
            // 더 새로운 이동이 진행 중이면 상태와 진행률은 그 이동의 것이다. 이전 페이지의 늦은 보고가 그것을 덮어쓰면 안 된다.
            if (disposed || snapshot != current || loadDone == doc || nav.currentId() != confirmedRequestId) {
                return;
            }
            if (loadTracked != doc) {
                loadTracked = doc;
                loadPercent = LOAD_START_PERCENT;
            }
            // 리소스와 스크립트가 모두 끝나면 로딩이 끝난다.
            if (scripts && finished >= started) {
                loadDone = doc;
                updateStatus("Done", 100);
                return;
            }
            // 끝나지 않은 스크립트는 리소스 한 개로 센다. 그러면 마지막 리소스가 끝나도 94 를 넘지 않는다.
            int total = started + (scripts ? 0 : 1);
            int percent = LOAD_START_PERCENT + (LOAD_END_PERCENT - LOAD_START_PERCENT) * finished / total;
            // 진행률은 줄어들지 않는다.
            if (percent < loadPercent) {
                percent = loadPercent;
            }
            loadPercent = percent;
            updateStatus("Loading resources (" + finished + "/" + started + ")", percent);
        }
    }

    /**
     * Returns the URL of the confirmed page.
     * <p>
     * 확정된 페이지의 URL 을 반환한다.
     *
     * @return URL / URL
     */
    public String getPage() {
        return current.getUrl();
    }

    /**
     * Returns the source text of the confirmed page.
     * <p>
     * 확정된 페이지의 원문을 반환한다.
     *
     * @return source text / 원문
     */
    public String getContent() {
        return current.getContent();
    }

    /**
     * Returns the MIME type of the confirmed page.
     * <p>
     * 확정된 페이지의 MIME 타입을 반환한다.
     *
     * @return MIME type / MIME 타입
     */
    public String getMimeType() {
        return current.getMimeType();
    }

    /**
     * Returns the title of the confirmed page.
     * <p>
     * 확정된 페이지의 제목을 반환한다.
     *
     * @return title, empty if unknown / 제목(모르면 빈 문자열)
     */
    public String getTitle() {
        return current.getTitle();
    }

    /**
     * Takes over the title of the live top-level document after a script changed <code>document.title</code>, and announces it like the
     * title of a new page. A page that is not the confirmed one yet is not accepted; its host tries again later.
     * <p>
     * 스크립트가 <code>document.title</code> 을 바꾼 뒤 살아 있는 최상위 문서의 제목을 받아들이고, 새 페이지의 제목처럼 알린다. 아직 확정된 페이지가
     * 아니면 받지 않으며 그 호스트가 나중에 다시 시도한다.
     *
     * @param runtime the host of the page whose title changed / 제목이 바뀐 페이지의 호스트
     * @param title   the new title / 새 제목
     * @return true if the page is the confirmed one (or the session is gone), false if it has to be tried again / 페이지가 확정된
     *         페이지이면(또는 세션이 없어졌으면) true, 다시 시도해야 하면 false
     */
    boolean titleFromPage(PageRuntime runtime, String title) {
        final String old;
        final String now = title == null ? "" : title;
        synchronized (lock) {
            if (disposed) {
                return true;
            }
            PageSnapshot shown = current;
            // 확정된 페이지의 문서가 이 호스트의 것일 때만 제목을 받는다.
            if (!(shown.getDocument() instanceof HtmlPageDocument) || ((HtmlPageDocument) shown.getDocument()).runtime() != runtime) {
                return false;
            }
            old = shown.getTitle();
            if (old.equals(now)) {
                return true;
            }
            shown.changeTitle(now);
        }
        final SessionListener l = listener;
        if (l != null) {
            SwingUtilities.invokeLater(new Runnable() {
                /** Announces the new title on the EDT. / EDT 에서 새 제목을 알린다. */
                public void run() {
                    l.titleChanged(old, now);
                }
            });
        }
        return true;
    }

    /**
     * Returns the confirmed page snapshot.
     * <p>
     * 확정된 페이지 스냅샷을 반환한다.
     *
     * @return snapshot / 스냅샷
     */
    public PageSnapshot getSnapshot() {
        return current;
    }

    /** Returns the request number associated with the confirmed main document. / 확정된 최상위 문서의 요청 번호를 반환한다.
     * @return diagnostic navigation number or -1 before navigation / 진단용 탐색 번호. 이동 전에는 -1 */
    public int getConfirmedRequestId() {
        return confirmedRequestId;
    }

    /**
     * Returns a copy of all history URLs.
     * <p>
     * 모든 이력 URL 의 복사본을 반환한다.
     *
     * @return URLs, oldest first / URL 목록(오래된 것이 앞)
     */
    public Vector<String> getHistories() {
        return history.urls();
    }

    /**
     * Returns the current history position (0 based).
     * <p>
     * 현재 이력 위치(0 기반)를 반환한다.
     *
     * @return position / 위치
     */
    public int getHistoryIndex() {
        return history.index();
    }

    /**
     * Returns the status bar text.
     * <p>
     * 상태바 메시지를 반환한다.
     *
     * @return status text / 상태 메시지
     */
    public String getStatusText() {
        String hover = hoverText;
        return hover == null ? statusText : hover;
    }

    /**
     * Returns the navigation serial so default actions can detect a listener-initiated move before it commits.
     * <p>리스너가 시작한 이동을 확정 전에도 기본 동작이 감지하도록 이동 번호를 반환한다.
     * @return number of started navigations / 시작한 이동 수
     */
    public long getNavigationCount() {
        return navigationCount;
    }

    /**
     * Sets or clears a link-hover overlay without changing progress or losing the underlying load status.
     * <p>진행률이나 원래 로딩 상태를 잃지 않고 링크 호버 표시를 설정·해제한다.
     * @param href hovered address, or null to restore loading status / 호버 주소. null이면 원래 상태 복원
     */
    public void setHoverText(String href) {
        String before;
        String after;
        synchronized (this) {
            before = getStatusText();
            hoverText = disposed ? null : href;
            after = getStatusText();
        }
        fireStatusText(before, after);
    }

    /**
     * Returns the progress value: 0 to 100, or -1 when indeterminate.
     * <p>
     * 진행률을 반환한다: 0~100, 불확정이면 -1.
     *
     * @return progress / 진행률
     */
    public int getProgress() {
        return progress;
    }

    /**
     * Allows or forbids scripts to close the window of a component that the host created (API contract 5.23). Forbidding it cancels a
     * closing of such a window that is under way.
     * <p>
     * 호스트가 만든 컴포넌트의 창을 스크립트가 닫는 것을 허용하거나 막는다(API 계약 5.23). 막으면 진행 중인 그런 창의 닫기를 취소한다.
     *
     * @param enabled true to allow / 허용하려면 true
     * @return the previous value / 이전 값
     * @throws IllegalStateException if disposed / 폐기되었을 때
     */
    public boolean setRootWindowClosingEnabled(boolean enabled) {
        synchronized (lock) {
            checkAlive();
            boolean old = rootWindowClosingEnabled;
            rootWindowClosingEnabled = enabled;
            // 설정을 끄면 호스트가 만든 창의 예약된 닫기를 취소한다. 웹 콘텐츠가 만든 창은 이 설정과 무관하다.
            if (!enabled && !createdByWebContent) {
                cancelWindowCloseLocked();
            }
            return old;
        }
    }

    /**
     * Tells whether scripts may close the window of a component that the host created.
     * <p>
     * 호스트가 만든 컴포넌트의 창을 스크립트가 닫을 수 있는지 알려 준다.
     *
     * @return true if allowed / 허용이면 true
     */
    public boolean isRootWindowClosingEnabled() {
        return rootWindowClosingEnabled;
    }

    /**
     * Marks the window as created by web content (a popup of <code>window.open</code> or a window that a link opened); the component
     * that the host created itself keeps the default. Call it before the first page runs.
     * <p>
     * 창을 웹 콘텐츠가 만든 것으로 표시한다(<code>window.open</code> 의 팝업이나 링크가 연 창). 호스트가 직접 만든 컴포넌트는 기본값을 유지한다.
     * 첫 페이지가 실행되기 전에 부른다.
     *
     * @param value true if web content created the window / 웹 콘텐츠가 창을 만들었으면 true
     */
    void setCreatedByWebContent(boolean value) {
        createdByWebContent = value;
    }

    /**
     * Tells whether web content created this window.
     * <p>
     * 웹 콘텐츠가 이 창을 만들었는지 알려 준다.
     *
     * @return true if web content created it / 웹 콘텐츠가 만들었으면 true
     */
    boolean isCreatedByWebContent() {
        return createdByWebContent;
    }

    /** Receives the print requests of the scripts of the pages on the event dispatch thread, or null. / 페이지 스크립트의 인쇄 요청을 이벤트 디스패치 스레드에서 받는다. 없으면 null. */
    private volatile Runnable printHandler;

    /**
     * Sets the receiver of the print requests of the scripts (<code>window.print()</code>). It is called on the event dispatch thread.
     * <p>
     * 스크립트의 인쇄 요청(<code>window.print()</code>)을 받을 처리기를 정한다. 이벤트 디스패치 스레드에서 호출된다.
     *
     * @param handler the receiver or null / 처리기 또는 null
     */
    public void setPrintHandler(Runnable handler) {
        printHandler = handler;
    }

    /**
     * Passes a print request of a script to the receiver, later on the event dispatch thread; without a receiver nothing happens.
     * <p>
     * 스크립트의 인쇄 요청을 나중에 이벤트 디스패치 스레드에서 처리기에 넘긴다. 처리기가 없으면 아무 일도 없다.
     */
    void printFromPage() {
        final Runnable handler = printHandler;
        if (handler == null || disposed) {
            return;
        }
        SwingUtilities.invokeLater(new Runnable() {
            /** Tells the receiver unless the session ended meanwhile. / 그 사이 세션이 끝나지 않았으면 처리기에 알린다. */
            public void run() {
                if (!disposed) {
                    handler.run();
                }
            }
        });
    }

    /**
     * Sets the receiver of the accepted close requests of this window. It is called on the event dispatch thread after the unloading
     * events of the page ran.
     * <p>
     * 이 창의 받아들인 닫기 요청을 받을 처리기를 정한다. 페이지의 언로드 이벤트가 실행된 뒤 이벤트 디스패치 스레드에서 호출된다.
     *
     * @param handler the receiver or null / 처리기 또는 null
     */
    public void setWindowCloseHandler(WindowCloseHandler handler) {
        closeHandler = handler;
    }

    /**
     * Tells whether a script closes the window (<code>window.closed</code> is then true although the page still runs).
     * <p>
     * 스크립트가 창을 닫는 중인지 알려 준다(이때 페이지는 아직 실행 중이지만 <code>window.closed</code> 는 true 이다).
     *
     * @return true while closing / 닫는 중이면 true
     */
    public boolean isWindowClosing() {
        return windowClosing;
    }

    /**
     * Ends a closing that a script requested, because the host acted on the component. The caller holds {@link #lock}.
     * <p>
     * 호스트가 컴포넌트를 조작했으므로 스크립트가 요청한 닫기를 끝낸다. 호출자가 {@link #lock} 을 쥔다.
     */
    private void cancelWindowCloseLocked() {
        if (windowClosing) {
            windowClosing = false;
            closeSerial++;
        }
    }

    /**
     * Runs the steps of <code>window.close()</code> for a script (WHATWG HTML 7.2.2.1, API contract 5.23). A window that web content
     * created follows the standard: the caller must be familiar with it and its sandbox must allow navigating it. The window of a
     * component that the host created is closed only if the host allowed it and only for a document of the same component: the top-level
     * document itself, or a frame of the same origin that may navigate the top. An accepted request makes the window closing at once and
     * queues the closing behind the task of the caller.
     * <p>
     * 스크립트를 위해 <code>window.close()</code> 의 단계를 실행한다(WHATWG HTML 7.2.2.1, API 계약 5.23). 웹 콘텐츠가 만든 창은 표준을 따른다:
     * 호출한 쪽이 창과 familiar 관계이고 그 샌드박스가 창의 이동을 허용해야 한다. 호스트가 만든 컴포넌트의 창은 호스트가 허용했을 때만, 그리고 같은
     * 컴포넌트의 문서(최상위 문서 자신, 또는 최상위를 이동시킬 수 있는 같은 오리진의 프레임)를 위해서만 닫는다. 받아들인 요청은 창을 곧바로 닫는 중으로
     * 만들고 호출한 작업 뒤에 닫기를 예약한다.
     *
     * @param caller the context of the calling script, or null when unknown / 호출한 스크립트의 문맥. 모르면 null
     * @return null if accepted or silently ignored, otherwise the reason for the console of the caller / 받았거나 조용히 무시했으면 null.
     *         아니면 호출한 쪽의 콘솔에 알릴 이유
     */
    String closeWindowFromPage(BrowsingContext caller) {
        if (disposed || windowClosing) {
            return null;
        }
        String refused = createdByWebContent ? refuseStandardClose(caller) : refuseRootClose(caller);
        if (refused != null) {
            return refused;
        }
        final int serial;
        synchronized (lock) {
            // 판정하는 사이 폐기되었거나 다른 호출이 먼저 닫기를 시작했으면 아무것도 하지 않는다.
            if (disposed || windowClosing) {
                return null;
            }
            windowClosing = true;
            serial = ++closeSerial;
        }
        // 파싱 중인 페이지의 스크립트는 로더 스레드에서 실행되므로 문서 큐의 순서만으로는 호출한 작업 뒤가 보장되지 않는다.
        final Runnable callerTask = org.duckdns.hjow.swingwebpanel.js.host.PageScripts.taskEndBarrier();
        boolean queued = nav.submitDocumentTask(new Runnable() {
            /** Closes the window after the task of the caller and its microtasks. / 호출한 작업과 그 마이크로태스크 뒤에 창을 닫는다. */
            public void run() {
                callerTask.run();
                finishWindowClose(serial);
            }
        });
        if (!queued) {
            synchronized (lock) {
                if (serial == closeSerial) {
                    cancelWindowCloseLocked();
                }
            }
        }
        return null;
    }

    /**
     * Tells why a script may not close the window of a component that the host created, or null if it may.
     * <p>
     * 호스트가 만든 컴포넌트의 창을 스크립트가 닫을 수 없는 이유를 알려 준다. 닫을 수 있으면 null.
     *
     * @param caller the context of the calling script / 호출한 스크립트의 문맥
     * @return the reason or null / 이유 또는 null
     */
    private String refuseRootClose(BrowsingContext caller) {
        if (!rootWindowClosingEnabled) {
            return "Scripts may close only the windows that were opened by them.";
        }
        // 닫으면 프로그램이 끝나므로 같은 컴포넌트의 문서가 부른 경우만 받는다.
        if (caller == null || caller.getTop() != topContext) {
            return "window.close() was ignored: a script of another window may not close the window of the component.";
        }
        if (caller != topContext) {
            if (!Origin.of(caller.getOriginUrl()).isSameOrigin(Origin.of(topContext.getOriginUrl()))) {
                return "window.close() was ignored: a cross-origin frame may not close the window of the component.";
            }
            if (!caller.mayNavigate(topContext)) {
                return "window.close() was ignored: the sandbox of the frame does not allow it to navigate the top-level window.";
            }
        }
        return null;
    }

    /**
     * Tells why a script may not close a window that web content created, or null if it may (the conditions of the HTML Standard: the
     * caller is familiar with the window and its sandbox allows navigating the window).
     * <p>
     * 웹 콘텐츠가 만든 창을 스크립트가 닫을 수 없는 이유를 알려 준다. 닫을 수 있으면 null(HTML 표준의 조건: 호출한 쪽이 창과 familiar 관계이고 그
     * 샌드박스가 창의 이동을 허용한다).
     *
     * @param caller the context of the calling script / 호출한 스크립트의 문맥
     * @return the reason or null / 이유 또는 null
     */
    private String refuseStandardClose(BrowsingContext caller) {
        if (caller == null) {
            return "window.close() was ignored: the calling document is unknown.";
        }
        // familiar: 호출한 문서의 최상위가 이 창이거나, 두 문서가 같은 오리진이다.
        boolean familiar = caller.getTop() == topContext
                || Origin.of(caller.getOriginUrl()).isSameOrigin(Origin.of(topContext.getOriginUrl()));
        // 브라우징 문맥 그룹이 갈라진 창(COOP)의 스크립트에게 이 창은 닫힌 창이다.
        if (caller.getTop() instanceof TopContext && !((TopContext) caller.getTop()).sharesGroupWith(this)) {
            return "window.close() was ignored: the calling document is not allowed to close this window.";
        }
        BrowsingContext from = opener;
        // 이 창이 다른 창이 연 창이면, 그 여는 창과 familiar 관계인 문서도 이 창과 familiar 관계이다(오리진이 달라도 여는 창은 자기 팝업을 닫는다).
        if (!familiar && from != null) {
            familiar = caller == from || caller.getTop() == from
                    || Origin.of(caller.getOriginUrl()).isSameOrigin(Origin.of(from.getOriginUrl()));
        }
        if (!familiar) {
            return "window.close() was ignored: the calling document is not allowed to close this window.";
        }
        if (caller != topContext && !caller.mayNavigate(topContext)) {
            return "window.close() was ignored: the sandbox of the calling document does not allow it to navigate this window.";
        }
        return null;
    }

    /**
     * Closes the window for an accepted request, on the document thread: the unloading events of the shown page run once, then the close
     * handler is called on the event dispatch thread. A request that the host cancelled in the meantime does nothing.
     * <p>
     * 받아들인 요청에 따라 문서 스레드에서 창을 닫는다: 보이는 페이지의 언로드 이벤트를 한 번 실행한 뒤 이벤트 디스패치 스레드에서 닫기 처리기를 부른다.
     * 그 사이 호스트가 취소한 요청은 아무것도 하지 않는다.
     *
     * @param serial the serial of the request / 요청의 일련번호
     */
    private void finishWindowClose(final int serial) {
        if (!isCloseCurrent(serial)) {
            return;
        }
        // 문서 스레드이므로 언로드 이벤트는 곧바로 실행된다. 이후의 clean()/dispose() 는 같은 페이지에 다시 보내지 않는다.
        unloadCurrentPage();
        final WindowCloseHandler handler = closeHandler;
        final boolean web = createdByWebContent;
        if (handler == null) {
            return;
        }
        SwingUtilities.invokeLater(new Runnable() {
            /** Performs the closing unless the host cancelled it. / 호스트가 취소하지 않았으면 닫는 동작을 수행한다. */
            public void run() {
                if (isCloseCurrent(serial)) {
                    handler.closeWindow(web);
                }
            }
        });
    }

    /**
     * Tells whether the close request with the given serial is still the one under way.
     * <p>
     * 주어진 일련번호의 닫기 요청이 아직 진행 중인 요청인지 알려 준다.
     *
     * @param serial the serial of the request / 요청의 일련번호
     * @return true if still current / 아직 유효하면 true
     */
    private boolean isCloseCurrent(int serial) {
        synchronized (lock) {
            return !disposed && windowClosing && serial == closeSerial;
        }
    }

    /**
     * Cancels everything, shows the blank page, resets the history and clears this component's caches and storage
     * (API contract 5.13). User agent, headers, JavaScript flag and listeners are kept.
     * <p>
     * 모든 작업을 취소하고 빈 페이지를 보여 주며 이력을 초기화하고 이 컴포넌트의 캐시와 저장소를 비운다(API 계약 5.13).
     * User-Agent, 헤더, JavaScript 설정, 리스너는 유지한다.
     *
     * @throws IllegalStateException if disposed / 폐기되었을 때
     */
    public void clean() {
        checkAlive();
        resetToBlank(true);
    }

    /**
     * Resets to the blank page without checking the disposed flag.
     * <p>
     * 폐기 여부를 확인하지 않고 빈 페이지로 되돌린다.
     */
    private void resetToBlank(boolean clearLocalStorage) {
        // 보이던 페이지의 언로드 이벤트를 먼저 실행한다(잠금 밖에서 기다린다).
        unloadCurrentPage();
        PageSnapshot old;
        List<PageSnapshot> dropped;
        synchronized (lock) {
            // 페이지를 비우는 것은 닫기를 취소하는 호스트 조작이다.
            cancelWindowCloseLocked();
            nav.cancelCurrent();
            hoverText = null;
            old = current;
            current = PageSnapshot.blank();
            dropped = history.reset(PageSnapshot.blank());
            sessionStorage.clear();
            files.clear();
            serviceWorkers.clear();
            // 프로세스 공용 localStorage 는 다른 컴포넌트도 쓴다. 그것을 남기는 폐기(disposeKeepingStorage)에서는 지우지 않는다.
            if (clearLocalStorage) {
                localStorage.clearAll();
                localStorage.getIndexedDb().clear();
                localStorage.getCacheStorage().clear();
            }
            // 로더가 컴포넌트의 캐시(HTTP 캐시 등)를 가지고 있으면 함께 비운다.
            if (loader instanceof CacheOwner) {
                ((CacheOwner) loader).clearCache();
            }
        }
        old.dispose();
        // 이력에 있던 나머지 항목의 살아 있는 객체를 해제한다. 현재 항목은 위에서 이미 해제했으므로 건너뛴다.
        for (PageSnapshot d : dropped) {
            if (d != old) {
                d.dispose();
            }
        }
        firePageConfirmed(old, current);
        updateStatus("", 100);
    }

    /**
     * Disposes the session: cleans up, stops the document thread, forgets headers and the observer. Calling it again does nothing.
     * <p>
     * 세션을 폐기한다: 정리하고, 문서 스레드를 멈추며, 헤더와 관찰자를 잊는다. 다시 호출해도 아무 일도 없다.
     */
    public void dispose() {
        dispose(false);
    }

    /**
     * Disposes the session like {@link #dispose()}, optionally leaving the process-wide localStorage as it is: a window that a page
     * opened, or a tab of a browser, goes away without taking the stored data of the other windows with it (API contract 5.28).
     * <p>
     * {@link #dispose()} 처럼 세션을 폐기하되, 원하면 프로세스 공용 localStorage 를 그대로 둔다: 페이지가 연 창이나 브라우저의 탭이 다른 창의
     * 저장 데이터를 함께 가져가지 않고 사라진다(API 계약 5.28).
     *
     * @param keepLocalStorage true to leave localStorage untouched / localStorage 를 건드리지 않으려면 true
     */
    public void dispose(boolean keepLocalStorage) {
        synchronized (lock) {
            if (disposed) {
                return;
            }
        }
        resetToBlank(!keepLocalStorage);
        synchronized (lock) {
            disposed = true;
            files.setEnabled(false);
            mediaCaptureGrants.clear();
            mediaCaptureProvider = JavaSoundCapture.INSTANCE;
        }
        nav.shutdown();
        headers.clear();
        // 다른 컴포넌트와 공유하는 저장소는 남긴다.
        if (!cookiesShared) {
            cookies.clear();
        }
        listener = null;
    }

    /**
     * Tells whether the session was disposed.
     * <p>
     * 세션이 폐기되었는지 알려 준다.
     *
     * @return true if disposed / 폐기되었으면 true
     */
    public boolean isDisposed() {
        return disposed;
    }

    /**
     * Waits until the document thread has no queued work (for tests and diagnostics).
     * <p>
     * 문서 스레드의 대기 작업이 없어질 때까지 기다린다(시험과 진단용).
     *
     * @param timeoutMs maximum wait / 최대 대기 시간(밀리초)
     * @return true if idle in time / 제때 비었으면 true
     */
    public boolean awaitIdle(long timeoutMs) {
        return nav.awaitIdle(timeoutMs);
    }

    /**
     * Queues internal DOM/style/layout work on this session's single document thread. Work must check that its page is
     * still current before reading the DOM and before publishing results; it must never wait for the EDT.
     * <p>
     * 내부 DOM·스타일·배치 작업을 세션의 단일 문서 스레드에 넣는다. 작업은 DOM 접근 전과 게시 전에 자기 페이지가 여전히 현재인지 확인하며 EDT를 기다리면 안 된다.
     * @param work internal work, not null / 내부 작업(null 불가)
     * @return false after disposal or executor shutdown / 폐기 또는 실행기 종료 후에는 false
     * @throws IllegalArgumentException for null / null이면
     */
    public boolean submitDocumentTask(Runnable work) {
        if (work == null) {
            throw new IllegalArgumentException("document work must not be null");
        }
        return !disposed && nav.submitDocumentTask(work);
    }

    /**
     * Tells whether the calling thread is the document thread of this component, which owns the DOM of every document of the page.
     * <p>
     * 호출한 스레드가 이 컴포넌트의 문서 스레드(페이지의 모든 문서의 DOM 을 소유함)인지 알려 준다.
     *
     * @return true on the document thread / 문서 스레드이면 true
     */
    boolean isDocumentThread() {
        return nav.isDocumentThread();
    }

    /**
     * Changes the status text and progress and notifies the observer of real changes.
     * <p>
     * 상태 메시지와 진행률을 바꾸고 실제로 달라진 것을 관찰자에게 알린다.
     *
     * @param text  new status text / 새 상태 메시지
     * @param value new progress / 새 진행률
     */
    private void updateStatus(final String text, final int value) {
        final String oldText;
        final String visibleText;
        final int oldValue;
        synchronized (this) {
            oldText = getStatusText();
            oldValue = progress;
            statusText = text;
            progress = value;
            visibleText = getStatusText();
        }
        final SessionListener l = listener;
        if (l == null) {
            return;
        }
        fireStatusText(oldText, visibleText);
        if (oldValue != value) {
            SwingUtilities.invokeLater(new Runnable() {
                /**
                 * Notifies the progress change on the EDT.
                 * <p>
                 * EDT 에서 진행률 변경을 알린다.
                 */
                public void run() {
                    l.progressChanged(oldValue, value);
                }
            });
        }
    }

    /**
     * Announces a visible status change on the EDT.
     * <p>보이는 상태 변경을 EDT에서 알린다.
     * @param before previous visible status / 이전 표시 상태
     * @param after new visible status / 새 표시 상태
     */
    private void fireStatusText(final String before, final String after) {
        final SessionListener observer = listener;
        if (observer != null && !before.equals(after)) {
            SwingUtilities.invokeLater(new Runnable() {
                /** Delivers the visible text without waiting for Swing. / Swing을 기다리지 않고 표시 문자열을 전달한다. */
                public void run() {
                    observer.statusTextChanged(before, after);
                }
            });
        }
    }

    /**
     * Notifies the observer that a page was confirmed, plus URL and title changes.
     * <p>
     * 관찰자에게 페이지 확정과 URL, 제목 변경을 알린다.
     *
     * @param old      the page that was replaced / 교체된 이전 페이지
     * @param snapshot the confirmed page / 확정된 페이지
     */
    private void firePageConfirmed(final PageSnapshot old, final PageSnapshot snapshot) {
        final SessionListener l = listener;
        if (l == null) {
            return;
        }
        final String oldUrl = old.getUrl();
        final String oldTitle = old.getTitle();
        SwingUtilities.invokeLater(new Runnable() {
            /**
             * Notifies the page, URL and title changes on the EDT.
             * <p>
             * EDT 에서 페이지, URL, 제목 변경을 알린다.
             */
            public void run() {
                l.pageConfirmed(oldUrl, snapshot);
                if (!oldUrl.equals(snapshot.getUrl())) {
                    l.pageChanged(oldUrl, snapshot.getUrl());
                }
                if (!oldTitle.equals(snapshot.getTitle())) {
                    l.titleChanged(oldTitle, snapshot.getTitle());
                }
            }
        });
    }
}
