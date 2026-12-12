package org.duckdns.hjow.swingwebpanel;

import java.awt.BorderLayout;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocketFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.core.MediaResponseBody;
import org.duckdns.hjow.swingwebpanel.download.DownloadControl;
import org.duckdns.hjow.swingwebpanel.download.DownloadHandle;
import org.duckdns.hjow.swingwebpanel.download.DownloadRequest;
import org.duckdns.hjow.swingwebpanel.download.SwingDownloadDialog;
import org.duckdns.hjow.swingwebpanel.download.SwingDownloadHandler;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaSpool;
import org.duckdns.hjow.swingwebpanel.media.playback.AudioOutputFactory;
import org.duckdns.hjow.swingwebpanel.media.playback.JavaSoundOutputFactory;
import org.duckdns.hjow.swingwebpanel.media.playback.MediaInfo;
import org.duckdns.hjow.swingwebpanel.media.playback.MediaPlayer;
import org.duckdns.hjow.swingwebpanel.media.playback.PlaybackListener;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoProvider;
import org.duckdns.hjow.swingwebpanel.net.CancelToken;
import org.duckdns.hjow.swingwebpanel.net.DefaultSslConfigurer;
import org.duckdns.hjow.swingwebpanel.net.FetchLimits;
import org.duckdns.hjow.swingwebpanel.net.OptionalTlsModule;
import org.duckdns.hjow.swingwebpanel.net.ProgressListener;
import org.duckdns.hjow.swingwebpanel.net.RequestHeaders;
import org.duckdns.hjow.swingwebpanel.net.RequestPurpose;
import org.duckdns.hjow.swingwebpanel.net.ResourceFetcher;
import org.duckdns.hjow.swingwebpanel.net.ResourceRequest;
import org.duckdns.hjow.swingwebpanel.net.ResourceResponse;
import org.duckdns.hjow.swingwebpanel.net.SchemePolicy;
import org.duckdns.hjow.swingwebpanel.net.SslConfigurer;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;
import org.duckdns.hjow.swingwebpanel.player.PlayerEvent;
import org.duckdns.hjow.swingwebpanel.player.PlayerListener;

/** Owns an independently usable Swing media player and its requests. / 독립적으로 사용하는 Swing 미디어 재생기와 요청을 관리한다. */
public abstract class MediaPlayerPanel extends JPanel {
    /** Serialization version. / 직렬화 버전. */
    private static final long serialVersionUID = 1L;

    /** State committed by the Swing component. / Swing 컴포넌트가 확정한 상태. */
    public enum State {
        /** No source selected. / 원본을 지정하지 않았다. */
        IDLE,
        /** Reading or decoding the source. / 원본을 읽거나 복호한다. */
        LOADING,
        /** Ready at the initial position. / 처음 위치에서 재생을 준비했다. */
        READY,
        /** Playback has started. / 재생을 시작했다. */
        PLAYING,
        /** Playback is paused. / 재생을 일시정지했다. */
        PAUSED,
        /** Playback reached the end. / 재생이 끝에 닿았다. */
        ENDED,
        /** The source or the output device failed. / 원본 처리 또는 출력 장치에 실패했다. */
        ERROR,
        /** The component was disposed. / 컴포넌트를 폐기했다. */
        DISPOSED
    }

    /** Cookie jar selected by the host. / 호스트가 선택한 쿠키 저장소. */
    private final CookieJar cookies;
    /** Resource transport shared with downloads. / 다운로드와 함께 사용하는 전송 계층. */
    private final ResourceFetcher fetcher;
    /** Swing download owner. / Swing 다운로드 소유자. */
    private final SwingDownloadHandler downloads;
    /** Request headers set by the host. / 호스트가 설정한 요청 헤더. */
    private final RequestHeaders headers = new RequestHeaders();
    /** Registered listeners and lifecycle lock. / 등록 리스너 목록 및 수명 잠금. */
    private final CopyOnWriteArrayList<PlayerListener> listeners = new CopyOnWriteArrayList<PlayerListener>();
    /** Swing player controls. / Swing 플레이어 조작부. */
    private final PlayerControls controls;
    /** Error message displayed above the controls. / 조작부 위에 표시할 오류 설명. */
    private final JLabel message = new JLabel();
    /** Picture surface, present on a video component. / 비디오 컴포넌트에 있는 화면 표시 영역. */
    private final VideoSurface picture;
    /** Active source and callback identity. / 현재 원본과 콜백 식별자. */
    private volatile Source active;
    /** Current committed state. / 현재 확정 상태. */
    private volatile State state = State.IDLE;
    /** Current error message. / 현재 오류 설명. */
    private volatile String error = "";
    /** Whether disposal has begun. / 폐기를 시작했는지 여부. */
    private volatile boolean disposed;
    /** Selected request User-Agent. / 선택한 요청 User-Agent. */
    private volatile String userAgent = ResourceRequest.DEFAULT_USER_AGENT;
    /** Optional TLS implementation selected by the host. / 호스트가 선택한 TLS 구현. */
    private volatile SSLSocketFactory tlsFactory;
    /** Optional video provider for subsequent sources. / 이후 원본에 사용할 선택 비디오 공급자. */
    private volatile VideoProvider videoProvider;
    /** Sound level from zero to one. / 0에서 1까지의 음량. */
    private volatile double volume = 1.0;
    /** Whether output is muted. / 출력을 음소거했는지 여부. */
    private volatile boolean muted;
    /** Whether playback repeats. / 재생 반복 여부. */
    private volatile boolean loop;
    /** Visibility of the whole control bar. / 조작부 전체를 표시하는지 여부. */
    private volatile boolean controlsVisible = true;
    /** Visibility of the download button. / 다운로드 단추를 표시하는지 여부. */
    private volatile boolean downloadVisible = true;

    /** Builds the player with a private or shared cookie jar. / 전용 또는 공유 쿠키 저장소로 재생기를 만든다.
     * @param jar cookie jar, null for a new private jar / 쿠키 저장소. 새 전용 저장소를 만들려면 null */
    protected MediaPlayerPanel(CookieJar jar) {
        this(jar, false);
    }

    /** Builds an independent audio or video player. / 독립 오디오 또는 비디오 재생기를 만든다.
     * @param jar optional host cookie jar / 선택적 호스트 쿠키 저장소
     * @param video whether to show a video surface / 영상 표시 영역을 보일지 여부 */
    protected MediaPlayerPanel(CookieJar jar, boolean video) {
        super(new BorderLayout());
        cookies = jar == null ? new CookieJar() : jar;
        fetcher = new ResourceFetcher(new SslConfigurer() {
            /** Uses the player SSL hook. / 플레이어의 SSL 훅을 사용한다.
             * @param connection HTTPS connection / HTTPS 연결
             * @throws IOException if SSL setup fails / SSL 설정에 실패하면 */
            public void configureSsl(HttpsURLConnection connection) throws IOException {
                MediaPlayerPanel.this.configureSsl(connection);
            }
        }, FetchLimits.DEFAULT, getClass().getClassLoader());
        downloads = new SwingDownloadHandler(this, fetcher, cookies.store(), null) {
            /** Gives the host a chance to replace the popup. / 호스트가 팝업을 대체할 수 있게 한다.
             * @param request download information / 다운로드 정보
             * @param control transfer controller / 전송 제어기
             * @return popup handle / 팝업 핸들 */
            protected DownloadHandle createDownloadPopup(DownloadRequest request, DownloadControl control) {
                return MediaPlayerPanel.this.createDownloadPopup(request, control);
            }
        };
        controls = new PlayerControls(this);
        picture = video ? new VideoSurface(this) : null;
        if (picture == null) {
            message.setVisible(false);
            add(message, BorderLayout.NORTH);
        } else {
            add(picture, BorderLayout.CENTER);
        }
        add(controls, BorderLayout.SOUTH);
        controls.update();
    }

    /** Selects an absolute media address. / 절대 미디어 주소를 선택한다.
     * @param address supported media URL / 지원하는 미디어 URL */
    public final void setSource(String address) {
        checkAlive();
        SchemePolicy.Kind kind = SchemePolicy.classify(address);
        // 독립 재생기에는 문서에 귀속된 about 및 blob 주소가 없다.
        switch (kind) {
        case HTTP:
        case HTTPS:
        case FTP:
        case FILE:
        case CLASSPATH:
            break;
        default:
            throw new IllegalArgumentException("Unsupported or invalid media address: " + address);
        }
        final String normalized = UrlUtil.normalize(address);
        final String agent = userAgent;
        final RequestHeaders requestHeaders = headers.copy();
        final VideoProvider selectedVideo = videoProvider;
        submit(new Runnable() {
            /** Installs and starts the new source. / 새 원본을 설치하고 읽기 시작한다. */
            public void run() {
                open(normalized, agent, requestHeaders, selectedVideo);
            }
        });
    }

    /** Selects a local media file. / 로컬 미디어 파일을 선택한다.
     * @param file local file / 로컬 파일 */
    public final void setSource(File file) {
        checkAlive();
        if (file == null) {
            throw new IllegalArgumentException("file must not be null");
        }
        setSource(file.toURI().toASCIIString());
    }

    /** Returns the selected address. / 선택된 주소를 반환한다.
     * @return address or null / 주소 또는 null */
    public final String getSource() {
        Source source = active;
        return disposed || source == null ? null : source.address;
    }

    /** Starts playback when ready. / 준비되면 재생을 시작한다. */
    public final void play() {
        submit(new Runnable() {
            /** Records the start request and starts an already decoded source. / 재생 요청을 기록하고 복호된 원본을 재생한다. */
            public void run() {
                Source source = active;
                if (source != null && !source.player.isClosed() && (state != State.ERROR || source.ready)) {
                    source.playRequested = true;
                    if (source.ready) {
                        source.player.play();
                    }
                }
            }
        });
    }

    /** Pauses playback at the current position. / 현재 위치에서 일시정지한다. */
    public final void pause() {
        pause(false);
    }

    /** Stops playback and seeks to the beginning. / 재생을 멈추고 처음 위치로 탐색한다. */
    public final void stop() {
        pause(true);
    }

    /** Pauses the renderer and optionally rewinds the source. / 렌더러를 일시정지하고 선택적으로 원본을 되감는다.
     * @param rewind whether to return to the start / 처음으로 돌아갈지 여부 */
    private void pause(final boolean rewind) {
        submit(new Runnable() {
            /** Applies the pause and, if requested, the rewind. / 일시정지와 요청한 되감기를 적용한다. */
            public void run() {
                Source source = active;
                if (source == null) {
                    return;
                }
                source.playRequested = false;
                source.player.pause();
                // 원본 준비 중에도 정지 요청은 앞서 저장한 탐색을 처음 위치로 바꾼다.
                if (rewind) {
                    source.seek(0);
                    if (source.ready && state != State.ERROR) {
                        changeState(State.READY, "");
                    }
                } else if (state == State.PLAYING) {
                    changeState(State.PAUSED, "");
                }
            }
        });
    }

    /** Selects a position in seconds. / 초 단위 위치를 선택한다.
     * @param seconds finite, nonnegative position / 음수가 아닌 유한한 위치 */
    public final void seek(final double seconds) {
        checkAlive();
        if (seconds < 0 || Double.isNaN(seconds) || Double.isInfinite(seconds)) {
            throw new IllegalArgumentException("seek position must be finite and nonnegative");
        }
        submit(new Runnable() {
            /** Applies or remembers the seek. / 탐색을 적용하거나 기억한다. */
            public void run() {
                Source source = active;
                if (source != null) {
                    source.seek(seconds);
                    if (state == State.ENDED) {
                        changeState(State.PAUSED, "");
                    } else {
                        controls.update();
                    }
                }
            }
        });
    }

    /** Returns the playback position in seconds. / 재생 위치를 초 단위로 반환한다.
     * @return current position or zero / 현재 위치 또는 0 */
    public final double getPosition() {
        Source source = active;
        return disposed || source == null ? 0 : source.player.getPosition();
    }

    /** Returns the current media duration in seconds. / 미디어 길이를 초 단위로 반환한다.
     * @return duration or NaN when unknown / 길이. 알 수 없으면 NaN */
    public final double getDuration() {
        Source source = active;
        return disposed || source == null ? Double.NaN : source.player.getDuration();
    }

    /** Selects a volume from zero to one. / 0에서 1까지의 음량을 선택한다.
     * @param value finite volume / 지정할 유한한 음량 */
    public final void setVolume(final double value) {
        checkAlive();
        if (Double.isNaN(value) || value < 0 || value > 1) {
            throw new IllegalArgumentException("volume must be between zero and one");
        }
        submit(new Runnable() {
            /** Applies the volume to the output and the controls. / 출력과 조작부에 음량을 적용한다. */
            public void run() {
                volume = value;
                if (active != null) {
                    active.player.setVolume(value);
                }
                controls.update();
            }
        });
    }

    /** Returns the selected volume. / 선택한 음량을 반환한다.
     * @return volume from zero to one / 0에서 1까지의 음량 */
    public final double getVolume() {
        return volume;
    }

    /** Enables or disables muted playback. / 음소거 재생을 켜거나 끈다.
     * @param value true to mute / 음소거하려면 true */
    public final void setMuted(final boolean value) {
        submit(new Runnable() {
            /** Applies the mute setting. / 음소거 설정을 적용한다. */
            public void run() {
                muted = value;
                if (active != null) {
                    active.player.setMuted(value);
                }
                controls.update();
            }
        });
    }

    /** Checks whether output is muted. / 출력의 음소거 여부를 확인한다.
     * @return true when muted / 음소거했으면 true */
    public final boolean isMuted() {
        return muted;
    }

    /** Enables or disables repeat playback. / 반복 재생을 켜거나 끈다.
     * @param value true to repeat / 반복하려면 true */
    public final void setLoop(final boolean value) {
        submit(new Runnable() {
            /** Applies the repeat setting. / 반복 설정을 적용한다. */
            public void run() {
                loop = value;
                if (active != null) {
                    active.player.setLoop(value);
                }
            }
        });
    }

    /** Checks whether playback repeats. / 재생 반복 여부를 확인한다.
     * @return true when repeating / 반복하면 true */
    public final boolean isLoop() {
        return loop;
    }

    /** Shows or hides the Swing control bar. / Swing 조작부를 표시하거나 숨긴다.
     * @param visible true to show the controls / 조작부를 표시하려면 true */
    public final void setControlsVisible(final boolean visible) {
        submit(new Runnable() {
            /** Applies the control bar visibility. / 조작부의 표시 여부를 적용한다. */
            public void run() {
                controlsVisible = visible;
                controls.setVisible(visible);
            }
        });
    }

    /** Checks the control bar visibility. / 조작부의 표시 설정을 확인한다.
     * @return true if shown / 표시하면 true */
    public final boolean isControlsVisible() {
        return controlsVisible;
    }

    /** Shows or hides the download button. / 다운로드 단추를 표시하거나 숨긴다.
     * @param visible true to show the button / 단추를 표시하려면 true */
    public final void setDownloadButtonVisible(final boolean visible) {
        submit(new Runnable() {
            /** Applies the button visibility. / 단추의 표시 여부를 적용한다. */
            public void run() {
                downloadVisible = visible;
                controls.update();
            }
        });
    }

    /** Checks the download button visibility setting. / 다운로드 단추의 표시 설정을 확인한다.
     * @return true if enabled for display / 표시하도록 설정했으면 true */
    public final boolean isDownloadButtonVisible() {
        return downloadVisible;
    }

    /** Opens the standard download popup for the selected address. / 선택한 주소의 공통 다운로드 팝업을 연다. */
    public final void download() {
        submit(new Runnable() {
            /** Starts a download using current settings and available response metadata. / 현재 설정과 응답 정보로 다운로드를 시작한다. */
            public void run() {
                Source source = active;
                if (source != null) {
                    downloads.start(source.downloadRequest());
                }
            }
        });
    }

    /** Returns the committed playback state. / 확정된 재생 상태를 반환한다.
     * @return current state / 현재 상태 */
    public final State getState() {
        return disposed ? State.DISPOSED : state;
    }

    /** Returns the currently reported error. / 현재 보고된 오류를 반환한다.
     * @return error text or an empty string / 오류 설명 또는 빈 문자열 */
    public final String getErrorMessage() {
        return disposed ? "" : error;
    }

    /** Registers a listener for committed EDT transitions. / EDT에서 확정한 전환의 리스너를 등록한다.
     * @param listener listener to add / 등록할 리스너 */
    public final void addPlayerListener(PlayerListener listener) {
        synchronized (listeners) {
            checkAlive();
            if (listener == null) {
                throw new IllegalArgumentException("listener must not be null");
            }
            listeners.add(listener);
        }
    }

    /** Removes one registration of a player listener. / 재생기 리스너의 등록을 하나 제거한다.
     * @param listener listener to remove / 제거할 리스너 */
    public final void removePlayerListener(PlayerListener listener) {
        checkAlive();
        listeners.remove(listener);
    }

    /** Sets the User-Agent for subsequent requests. / 이후 요청의 User-Agent를 지정한다.
     * @param agent nonblank User-Agent without line breaks / 줄바꿈 없는 비어 있지 않은 User-Agent */
    public final void setUserAgent(String agent) {
        checkAlive();
        if (agent == null || agent.trim().length() == 0 || agent.indexOf('\r') >= 0 || agent.indexOf('\n') >= 0) {
            throw new IllegalArgumentException("user agent must not be blank or contain CR or LF");
        }
        userAgent = agent;
    }

    /** Returns the selected User-Agent. / 선택한 User-Agent를 반환한다.
     * @return User-Agent / User-Agent */
    public final String getUserAgent() {
        return userAgent;
    }

    /** Merges additional request headers. / 추가 요청 헤더를 병합한다.
     * @param values String names and values / 문자열 이름과 값 */
    public final void addHeaders(Map<String, String> values) {
        checkAlive();
        headers.addAll(values);
    }

    /** Returns a copy of the additional request headers. / 추가 요청 헤더의 복사본을 반환한다.
     * @return copy excluding User-Agent / User-Agent를 제외한 복사본 */
    public final Map<String, String> getHeaders() {
        return headers.toMap();
    }

    /** Checks whether the optional TLS module is loadable. / 선택 TLS 모듈을 불러올 수 있는지 확인한다.
     * @return true when available / 사용 가능하면 true */
    public static boolean isTls13ModuleAvailable() {
        return OptionalTlsModule.isAvailable();
    }

    /** Enables the optional TLS module for future connections. / 이후 연결에 선택 TLS 모듈을 켠다.
     * @param enabled whether to enable it / 켤지 여부 */
    public final void setTls13ModuleEnabled(boolean enabled) {
        synchronized (listeners) {
            checkAlive();
            if (enabled == (tlsFactory != null)) {
                return;
            }
            SSLSocketFactory factory = enabled ? OptionalTlsModule.load() : null;
            // 선택 모듈을 쓸 수 없을 때는 기존 설정을 교체하지 않는다.
            if (enabled && factory == null) {
                throw new IllegalStateException("The optional swingwebpanel-tls13 module is unavailable.");
            }
            tlsFactory = factory;
        }
    }

    /** Checks the TLS module setting. / TLS 모듈 설정을 확인한다.
     * @return true if enabled / 켰으면 true */
    public final boolean isTls13ModuleEnabled() {
        return !disposed && tlsFactory != null;
    }

    /** Configures a new HTTPS connection. / 새 HTTPS 연결을 설정한다.
     * @param connection connection to configure / 설정할 연결
     * @throws IOException if configuration fails / 설정에 실패하면 */
    protected void configureSsl(HttpsURLConnection connection) throws IOException {
        DefaultSslConfigurer.INSTANCE.configureSsl(connection);
        SSLSocketFactory factory = tlsFactory;
        if (factory != null) {
            connection.setSSLSocketFactory(factory);
        }
    }

    /** Selects the optional video provider for later source changes. / 나중에 바뀌는 원본에 사용할 선택 비디오 공급자를 정한다.
     * @param enabled whether to load the module / 모듈을 불러올지 여부 */
    protected final void setVideoEnabled(boolean enabled) {
        synchronized (listeners) {
            checkAlive();
            if (enabled == (videoProvider != null)) {
                return;
            }
            VideoProvider provider = enabled ? SwingWebPanel.loadVideoProvider() : null;
            // 모듈을 불러올 수 없으면 기존 설정을 유지한다.
            if (enabled && provider == null) {
                throw new IllegalStateException("The optional swingwebpanel-video module is unavailable.");
            }
            videoProvider = provider;
        }
    }

    /** Checks the optional video provider setting. / 선택 비디오 공급자의 설정을 확인한다.
     * @return true when enabled for new sources / 새 원본에 대해 활성화됐으면 true */
    protected final boolean isVideoEnabled() {
        return !disposed && videoProvider != null;
    }

    /** Reads the current picture to be painted without modification. / 그리기에 사용할 현재 화면을 변경 없이 읽는다.
     * @return read-only picture, or null until decoded / 읽기 전용 화면. 복호 전에는 null */
    BufferedImage currentPicture() {
        Source source = active;
        return disposed || source == null ? null : source.player.getVideoFrame();
    }

    /** Provides the output used by a newly opened source. / 새로 연 원본에 사용할 출력을 제공한다.
     * @return Java Sound output factory by default / 기본값은 Java Sound 출력 팩터리 */
    protected AudioOutputFactory createAudioOutputFactory() {
        return new JavaSoundOutputFactory();
    }

    /** Creates the standard Swing popup on the EDT. / EDT에서 공통 Swing 팝업을 만든다.
     * @param request download metadata / 다운로드 정보
     * @param control transfer controller / 전송 제어기
     * @return download popup handle / 다운로드 팝업 핸들 */
    protected DownloadHandle createDownloadPopup(DownloadRequest request, DownloadControl control) {
        return new SwingDownloadDialog(SwingUtilities.getWindowAncestor(this), request, control);
    }

    /** Releases the player and any outstanding download. / 재생기와 진행 중인 다운로드를 해제한다. */
    public final void dispose() {
        synchronized (listeners) {
            if (disposed) {
                return;
            }
            disposed = true;
            tlsFactory = null;
            videoProvider = null;
            listeners.clear();
        }
        SwingUtilities.invokeLater(new Runnable() {
            /** Detaches the source and the Swing controls. / 원본과 Swing 조작부 연결을 해제한다. */
            public void run() {
                closeActive();
                downloads.dispose();
                changeState(State.DISPOSED, "");
            }
        });
    }

    /** Checks whether this component still accepts changes. / 컴포넌트가 변경을 계속 받을 수 있는지 검사한다. */
    protected final void checkAlive() {
        if (disposed) {
            throw new IllegalStateException("The player component was disposed.");
        }
    }

    /** Queues an ordinary player command. / 일반 재생기 명령을 EDT에 올린다.
     * @param command EDT operation / EDT 작업 */
    private void submit(final Runnable command) {
        checkAlive();
        SwingUtilities.invokeLater(new Runnable() {
            /** Runs the command while the component is active. / 컴포넌트가 살아 있는 동안 명령을 실행한다. */
            public void run() {
                if (!disposed) {
                    command.run();
                }
            }
        });
    }

    /** Installs a fresh source and starts its transport thread. / 새 원본을 설치하고 전송 스레드를 시작한다.
     * @param address normalized address / 정규화한 주소
     * @param agent request User-Agent / 요청 User-Agent
     * @param requestHeaders request header snapshot / 요청 헤더 스냅샷
     * @param selectedVideo optional provider selected at the call / 호출 시 선택한 공급자 */
    private void open(String address, String agent, RequestHeaders requestHeaders, VideoProvider selectedVideo) {
        closeActive();
        Source source = new Source(address, agent, requestHeaders, selectedVideo);
        active = source;
        // 미지원 비디오도 선택 주소로 남겨 다운로드를 제공한다.
        if (picture != null && selectedVideo == null) {
            changeState(State.ERROR, "Video playback is disabled.");
            return;
        }
        Thread worker = new Thread(source, "swingwebpanel-player-source");
        worker.setDaemon(true);
        worker.start();
        changeState(State.LOADING, "");
    }

    /** Closes the previous source before installing another one. / 새 원본을 설치하기 전에 이전 원본을 닫는다. */
    private void closeActive() {
        final Source previous = active;
        active = null;
        // 네트워크 연결의 종료 훅을 EDT 바깥에서 실행한다.
        if (previous != null) {
            previous.player.closeAsync();
            Thread cancellation = new Thread(new Runnable() {
                /** Cancels the old request away from Swing. / Swing 밖에서 이전 요청을 취소한다. */
                public void run() {
                    previous.token.cancel();
                }
            }, "swingwebpanel-player-cancel");
            cancellation.setDaemon(true);
            cancellation.start();
        }
    }

    /** Updates Swing controls and notifies registered listeners. / Swing 조작부를 갱신하고 등록한 리스너에 알린다.
     * @param next new state / 새 상태
     * @param detail error or empty text / 오류 설명 또는 빈 문자열 */
    private void changeState(State next, String detail) {
        State previous = state;
        error = detail == null ? "" : detail;
        state = next;
        if (picture == null) {
            message.setText(error);
            message.setVisible(error.length() != 0);
        } else {
            picture.showMessage(error);
            picture.repaint();
        }
        controls.update();
        // 같은 상태의 화면 갱신은 상태 전환 이벤트를 보내지 않는다.
        if (previous != next) {
            PlayerEvent event = new PlayerEvent(this, previous, next, getSource(), error);
            // 통지 중에 폐기되면 남은 리스너에게는 전달하지 않는다.
            for (PlayerListener listener : listeners) {
                if (disposed) {
                    break;
                }
                listener.stateChanged(event);
            }
        }
    }

    /** Owns one source and rejects callbacks after replacement or disposal. / 원본 하나를 소유하고 교체나 폐기 뒤의 콜백을 버린다. */
    private final class Source implements Runnable, PlaybackListener.Video, MediaResponseBody.EarlyReader, ProgressListener {
        /** Normalized source address. / 정규화한 원본 주소. */
        private final String address;
        /** Selected HTTP User-Agent. / 선택한 HTTP User-Agent. */
        private final String agent;
        /** Selected request headers. / 선택한 요청 헤더. */
        private final RequestHeaders requestHeaders;
        /** Cancellation for one request. / 단일 요청의 취소 토큰. */
        private final CancelToken token = new CancelToken();
        /** Decoder and output for this source. / 원본의 디코더 및 출력. */
        private final MediaPlayer player;
        /** Video provider selected for this source. / 이 원본에서 선택한 비디오 공급자. */
        private final VideoProvider selectedVideo;
        /** Download response information without the response bytes. / 응답 바이트를 제외한 다운로드 응답 정보. */
        private volatile DownloadRequest metadata;
        /** Whether the fetch thread already started the decoder. / 전송 스레드가 디코더를 이미 열었는지 여부. */
        private boolean progressive;
        /** Play intent, set only by EDT commands. / EDT 명령으로만 지정하는 재생 의사. */
        private boolean playRequested;
        /** Whether the EDT received the decoded header. / EDT가 복호한 헤더를 전달받았는지 여부. */
        private boolean ready;
        /** Deferred seek before the decoder is ready. / 준비 전 보류한 탐색 위치. */
        private double pendingSeek = Double.NaN;

        /** Creates the source with copies of the transport settings. / 전송 설정의 복사본으로 원본을 만든다.
         * @param address normalized address / 정규화한 주소
         * @param agent User-Agent / User-Agent
         * @param requestHeaders extra headers / 추가 헤더
         * @param selectedVideo video provider or null / 비디오 공급자 또는 null */
        Source(String address, String agent, RequestHeaders requestHeaders, VideoProvider selectedVideo) {
            this.address = address;
            this.agent = agent;
            this.requestHeaders = requestHeaders;
            this.selectedVideo = selectedVideo;
            DecodeLimits limit = DecodeLimits.DEFAULT;
            player = new MediaPlayer(createAudioOutputFactory(), this,
                    new DecodeLimits(limit.getMaxPixels(), MediaSpool.MAX_BYTES, limit.getMaxFrames(), limit.getMaxTotalPixels()), selectedVideo);
            player.setVolume(volume);
            player.setMuted(muted);
            player.setLoop(loop);
        }

        /** Fetches the source and transfers ownership to the decoder. / 원본을 받아 소유권을 디코더에 넘긴다. */
        public void run() {
            if (!isCurrent()) {
                return;
            }
            MediaResponseBody body = new MediaResponseBody(selectedVideo == null ? this : null, token);
            MediaData data = null;
            try {
                ResourceRequest request = new ResourceRequest(address).setUserAgent(agent).setExtraHeaders(requestHeaders)
                        .setCookies(cookies.store()).setPurpose(RequestPurpose.AUDIO).setCancelToken(token).setProgressListener(this);
                ResourceResponse response = fetcher.fetch(request, body);
                if (!isCurrent()) {
                    return;
                }
                if (response.isError()) {
                    String detail = response.getFailureMessage();
                    transferFailed(detail == null ? "HTTP " + response.getStatus() + " " + response.getReason() : detail);
                    return;
                }
                metadata = new DownloadRequest(response.getFinalUrl(), address, response.getMimeType(),
                        response.getHeader("Content-Disposition"), response.getDeclaredLength(), agent, requestHeaders);
                String declared = response.getHeader("Content-Type");
                // 명시된 비디오 코덱은 적용한다. 형식 미상은 컨테이너의 실제 헤더로 판별한다.
                if (selectedVideo != null && declared != null && declared.toLowerCase(java.util.Locale.ENGLISH).startsWith("video/")
                        && selectedVideo.canPlayType(declared).length() == 0) {
                    transferFailed("Unsupported video format: " + declared);
                    return;
                }
                data = body.finish(response);
                // 수신 중 연 디코더는 같은 파일을 이어서 사용하며, 그 외는 여기서 처음으로 연다.
                if (progressive) {
                    if (player.completeProgressive(data)) {
                        data = null;
                    }
                } else {
                    player.loadMedia(data, response.getMimeType());
                    data = null;
                }
            } catch (IOException failure) {
                transferFailed(failure.getMessage());
            } catch (IllegalStateException failure) {
                transferFailed(failure.getMessage());
            } finally {
                // 디코더가 받지 못한 본문도 스풀과 함께 해제한다.
                if (data != null) {
                    data.release();
                }
                body.discard();
                token.removeHook(body);
            }
        }

        /** Opens a decoder before the complete audio body arrives. / 오디오 본문을 다 받기 전에 디코더를 연다.
         * @param input reader for the unfinished body / 미완료 본문 판독기
         * @param length declared decoded length, or -1 / 선언된 디코딩 후 길이 또는 -1
         * @param mime response MIME type / 응답 MIME 타입 */
        public void start(MediaSpool.Reader input, long length, String mime) {
            boolean accepted = false;
            try {
                // 길이를 모르면 헤더 검증에 필요한 최종 입력이 완성될 때까지 기다린다.
                if (length >= 0 && isCurrent()) {
                    player.loadProgressive(input, length, mime);
                    progressive = true;
                    accepted = true;
                }
            } finally {
                if (!accepted) {
                    input.close();
                }
            }
        }

        /** Wakes a decoder waiting for the next bytes. / 다음 바이트를 기다리는 디코더를 깨운다.
         * @param received bytes received / 받은 바이트
         * @param total declared size or -1 / 선언된 크기 또는 -1 */
        public void onProgress(long received, long total) {
            if (progressive) {
                player.inputProgressed();
            }
        }

        /** Stops decoding after a broken transfer. / 전송이 실패한 뒤 복호를 멈춘다.
         * @param detail error message / 오류 설명 */
        private void transferFailed(String detail) {
            player.closeAsync();
            reportError(detail);
        }

        /** Checks the current source and component lifetime. / 현재 원본과 컴포넌트 수명을 확인한다.
         * @return true while this source owns the component / 이 원본이 현재 소유자이면 true */
        private boolean isCurrent() {
            return !disposed && active == this;
        }

        /** Posts work only for the current source. / 현재 원본에 대한 작업만 EDT에 올린다.
         * @param action callback on the EDT / EDT에서 실행할 콜백 */
        private void report(final Runnable action) {
            if (isCurrent()) {
                SwingUtilities.invokeLater(new Runnable() {
                    /** Delivers a callback if still current. / 여전히 현재 원본이면 콜백을 전달한다. */
                    public void run() {
                        if (isCurrent()) {
                            action.run();
                        }
                    }
                });
            }
        }

        /** Selects current request information for the download dialog. / 다운로드 대화상자에 사용할 요청 정보를 선택한다.
         * @return a request for the selected source / 선택한 원본을 요청하는 정보 */
        DownloadRequest downloadRequest() {
            DownloadRequest known = metadata;
            if (known == null) {
                return new DownloadRequest(address, address, null, null, -1, userAgent, headers);
            }
            return new DownloadRequest(address, address, known.getMimeType(), known.getContentDisposition(),
                    known.getLength(), userAgent, headers);
        }

        /** Seeks now or remembers the value for decoding completion. / 지금 탐색하거나 복호 완료 때를 위해 위치를 기억한다.
         * @param seconds target in seconds / 이동할 위치(초) */
        void seek(double seconds) {
            if (!ready) {
                pendingSeek = seconds;
            } else {
                player.seek(seconds);
            }
        }

        /** Applies deferred actions after decoding the header. / 헤더를 복호한 뒤 보류한 동작을 적용한다.
         * @param info decoded media information / 복호한 미디어 정보 */
        public void loaded(MediaInfo info) {
            report(new Runnable() {
                /** Selects the initial position and announces readiness. / 처음 위치를 선택하고 준비 상태를 알린다. */
                public void run() {
                    if (player.isClosed()) {
                        return;
                    }
                    ready = true;
                    if (!Double.isNaN(pendingSeek)) {
                        player.seek(pendingSeek);
                        pendingSeek = Double.NaN;
                    }
                    if (playRequested && !player.isClosed()) {
                        player.play();
                    }
                    changeState(State.READY, "");
                }
            });
        }

        /** Reports a decoder error. / 디코더 오류를 보고한다.
         * @param failure decoder failure / 디코더 오류 */
        public void loadFailed(MediaException failure) {
            reportError(failure.getMessage());
        }

        /** Reports the first rendered output. / 실제 출력의 시작을 보고한다. */
        public void started() {
            report(new Runnable() {
                /** Announces playback if it was not paused in the meantime. / 그 사이 중지하지 않았으면 재생 시작을 알린다. */
                public void run() {
                    if (playRequested) {
                        changeState(State.PLAYING, "");
                    }
                }
            });
        }

        /** Refreshes the slider after seeking. / 탐색 뒤 슬라이더를 갱신한다. */
        public void seeked() {
            timeUpdate();
        }

        /** Refreshes the slider after a repeat. / 반복 뒤 슬라이더를 갱신한다. */
        public void looped() {
            timeUpdate();
        }

        /** Announces the end of playback. / 재생 종료를 알린다. */
        public void ended() {
            report(new Runnable() {
                /** Commits the end if the decoder still reports it. / 디코더가 여전히 종료 상태라면 확정한다. */
                public void run() {
                    if (!player.isClosed() && player.isEnded()) {
                        playRequested = false;
                        changeState(State.ENDED, "");
                    }
                }
            });
        }

        /** Refreshes the known length. / 새로 확인한 길이를 갱신한다.
         * @param seconds source duration / 원본 길이(초) */
        public void durationKnown(double seconds) {
            timeUpdate();
        }

        /** Refreshes displayed playback time. / 표시하는 재생 시간을 갱신한다. */
        public void timeUpdate() {
            report(new Runnable() {
                /** Updates the controls on the EDT. / EDT에서 조작부를 갱신한다. */
                public void run() {
                    controls.update();
                }
            });
        }

        /** Repaints the video surface when a new decoded frame is published. / 복호된 영상 화면이 새로 나오면 다시 그리기를 요청한다. */
        public void videoFrameChanged() {
            // repaint는 다른 스레드에서 호출할 수 있고 Swing이 여러 요청을 합친다.
            if (isCurrent() && picture != null) {
                picture.repaint();
            }
        }

        /** Announces a decoder or output error during playback. / 재생 중 디코더 또는 출력 오류를 알린다.
         * @param failure reason for the error / 오류 원인 */
        public void failed(MediaException failure) {
            reportError(failure.getMessage());
        }

        /** Publishes the failure while this source is still selected. / 여전히 이 원본을 사용한다면 오류를 알린다.
         * @param detail reported error message / 보고한 오류 설명 */
        private void reportError(final String detail) {
            report(new Runnable() {
                /** Shows an error and forgets the current play intent. / 오류를 표시하고 현재 재생 요청을 취소한다. */
                public void run() {
                    playRequested = false;
                    changeState(State.ERROR, detail == null || detail.length() == 0 ? "Media could not be played." : detail);
                }
            });
        }
    }
}
