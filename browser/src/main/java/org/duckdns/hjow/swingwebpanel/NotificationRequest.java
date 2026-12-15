package org.duckdns.hjow.swingwebpanel;

/**
 * Immutable data of a page notification passed to the Swing host. The host may call {@link #clicked()} or {@link #closed()}
 * when the corresponding user action happens. A host that creates a window may set a Java close action with
 * {@link #setCloseAction(Runnable)}; closing from JavaScript uses that action.
 * <p>
 * 페이지 알림을 Swing 호스트에 넘기는 변경할 수 없는 자료. 호스트는 사용자의 해당 조작이 생기면 {@link #clicked()} 나
 * {@link #closed()} 를 부를 수 있다. 창을 만드는 호스트는 {@link #setCloseAction(Runnable)} 로 Java 닫기 동작을 지정할 수 있고
 * JavaScript 의 닫기에서 그 동작을 쓴다.
 */
public final class NotificationRequest {
    /** Notification of the script target. / 스크립트 대상에 보내는 통지. */
    public interface Action {
        /** Sends the show event. / show 이벤트를 보낸다. */
        void shown();
        /** Sends the click event. / click 이벤트를 보낸다. */
        void clicked();
        /** Sends the close event. / close 이벤트를 보낸다. */
        void closed();
        /** Sends the error event. / error 이벤트를 보낸다. */
        void error();
    }

    /** Requesting origin. / 요청 오리진. */
    private final String origin;
    /** Notification title. / 알림 제목. */
    private final String title;
    /** Notification body. / 알림 본문. */
    private final String body;
    /** Notification tag. / 알림 태그. */
    private final String tag;
    /** Icon address. / 아이콘 주소. */
    private final String icon;
    /** Text direction. / 글 방향. */
    private final String dir;
    /** Language tag. / 언어 태그. */
    private final String lang;
    /** Script callback actions. / 스크립트 콜백 동작. */
    private final Action action;
    /** Host close operation. / 호스트 닫기 동작. */
    private volatile Runnable closeAction;
    /** Whether the host or script closed the request. / 호스트나 스크립트가 요청을 닫았으면 true. */
    private volatile boolean closed;

    /** Creates the request.
     * @param origin requesting origin / 요청 오리진
     * @param title title / 제목
     * @param body body / 본문
     * @param tag tag / 태그
     * @param icon icon / 아이콘
     * @param dir direction / 방향
     * @param lang language / 언어
     * @param action script callbacks / 스크립트 콜백 */
    public NotificationRequest(String origin, String title, String body, String tag, String icon, String dir, String lang, Action action) {
        this.origin = origin;
        this.title = title;
        this.body = body;
        this.tag = tag;
        this.icon = icon;
        this.dir = dir;
        this.lang = lang;
        this.action = action;
    }

    /** Returns the origin. / 오리진을 반환한다.
     * @return origin / 오리진 */
    public String getOrigin() { return origin; }
    /** Returns the title. / 제목을 반환한다.
     * @return title / 제목 */
    public String getTitle() { return title; }
    /** Returns the body. / 본문을 반환한다.
     * @return body / 본문 */
    public String getBody() { return body; }
    /** Returns the tag. / 태그를 반환한다.
     * @return tag / 태그 */
    public String getTag() { return tag; }
    /** Returns the icon address. / 아이콘 주소를 반환한다.
     * @return address / 주소 */
    public String getIcon() { return icon; }
    /** Returns the direction. / 방향을 반환한다.
     * @return dir / 방향 */
    public String getDir() { return dir; }
    /** Returns the language. / 언어를 반환한다.
     * @return language / 언어 */
    public String getLang() { return lang; }

    /** Tells the page that the host displayed the notification. / 호스트가 알림을 표시했음을 페이지에 알린다. */
    public void shown() {
        if (!closed) {
            action.shown();
        }
    }

    /** Tells the page that the user clicked the notification. / 사용자가 알림을 눌렀음을 페이지에 알린다. */
    public void clicked() {
        if (!closed) {
            action.clicked();
        }
    }

    /** Tells the page that display failed. / 표시가 실패했음을 페이지에 알린다. */
    public void error() {
        if (!closed) {
            closed = true;
            action.error();
        }
    }

    /** Tells the page that the host closed the notification. / 호스트가 알림을 닫았음을 페이지에 알린다. */
    public void closed() {
        if (!closed) {
            closed = true;
            action.closed();
        }
    }

    /** Sets how JavaScript <code>Notification.close()</code> closes the host display. / JavaScript 의 <code>Notification.close()</code>
     * 가 호스트 표시를 닫는 방법을 지정한다.
     * @param close Java close operation / Java 닫기 동작 */
    public void setCloseAction(Runnable close) {
        closeAction = close;
        if (closed && close != null) {
            close.run();
        }
    }

    /** Closes the host display and sends the close event once. / 호스트 표시를 닫고 close 이벤트를 한 번 보낸다. */
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        Runnable close = closeAction;
        if (close != null) {
            close.run();
        }
        action.closed();
    }
}
