package org.duckdns.hjow.swingwebpanel.core;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.html.HtmlMarqueeElement;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.js.host.Scheduler;

/** Queues trusted marquee events on their document's task queue. / marquee의 신뢰된 이벤트를 소유 문서 작업 큐에 올린다. */
final class PageMarqueeEvents implements Document.MarqueeCreationListener {
    /** Component that owns the document task queue, or null in a standalone presentation.
     * 문서 작업 큐를 소유하는 컴포넌트. 단독 표현에서는 null. */
    private final BrowserSession session;
    /** Document whose active lifetime owns the tasks. / 활성 수명이 작업을 소유하는 문서. */
    private Document document;
    /** Initial creations of a script-free page held until confirmation. / 스크립트 없는 페이지에서 확정까지 보관하는 초기 생성. */
    private final List<HtmlMarqueeElement> initial = new ArrayList<HtmlMarqueeElement>();
    /** Script event dispatcher, or null for a script-free page. / 스크립트 이벤트 전달기. 스크립트 없는 페이지는 null. */
    private PageScripts scripts;
    /** Existing parser-aware task scheduler, if the document has a script host. / 문서에 스크립트 호스트가 있으면 쓰는 기존 파서 연동 작업 스케줄러. */
    private Scheduler scheduler;
    /** Whether the view now owns the document. / 문서를 뷰가 소유하는지 여부. */
    private boolean active;
    /** Set on any thread when the page is retired. / 페이지 폐기 시 어느 스레드에서나 설정하는 표시. */
    private volatile boolean closed;

    /** Creates a queue before the parser constructs elements. / 파서가 요소를 만들기 전에 큐를 만든다.
     * @param session document task owner, or null for a standalone presentation / 문서 작업 소유자. 단독 표현이면 null
     * @param document owning document / 소유 문서 */
    PageMarqueeEvents(BrowserSession session, Document document) {
        this.session = session;
        this.document = document;
    }

    /** Installs the dispatcher with realm and microtask handling. / 렐름과 마이크로태스크를 처리하는 전달기를 설치한다.
     * @param scripts document script host or null / 문서 스크립트 호스트 또는 null
     * @param scheduler document task scheduler or null / 문서 작업 스케줄러 또는 null */
    void setScripts(PageScripts scripts, Scheduler scheduler) {
        this.scripts = scripts;
        this.scheduler = scheduler;
    }

    /** Saves or schedules the creation event independently of display and connectivity.
     * 표시와 연결 여부에 관계없이 생성 이벤트를 보관하거나 예약한다.
     * @param element newly created marquee / 새로 생성된 marquee */
    public void created(HtmlMarqueeElement element) {
        if (closed) {
            return;
        }
        if (active || scheduler != null) {
            enqueue(element, "start");
        } else {
            initial.add(element);
        }
    }

    /** Gives ownership to the confirmed view and queues the initial starts in creation order.
     * 확정된 뷰에 소유권을 주고 초기 start를 생성 순서대로 큐에 넣는다. */
    void activate() {
        if (active || closed) {
            return;
        }
        active = true;
        // 생성마다 별도 작업으로 전달해 각 리스너의 마이크로태스크 검사점을 보존한다.
        for (HtmlMarqueeElement element : initial) {
            enqueue(element, "start");
        }
        initial.clear();
    }

    /** Queues a finite playback boundary. / 유한 재생의 경계 이벤트를 예약한다.
     * @param element marquee reaching the boundary / 경계에 도달한 marquee
     * @param boundary reported boundary / 전달받은 경계 */
    void boundary(HtmlMarqueeElement element, MarqueeMotion.Boundary boundary) {
        if (active && boundary != MarqueeMotion.Boundary.NONE) {
            enqueue(element, boundary == MarqueeMotion.Boundary.BOUNCE ? "bounce" : boundary == MarqueeMotion.Boundary.FINISH ? "finish" : "start");
        }
    }

    /** Posts one simple event and checks its document again when it is delivered.
     * 단순 이벤트 한 건을 예약하고 전달할 때 소유 문서를 다시 확인한다.
     * @param element event target / 이벤트 대상
     * @param type event type / 이벤트 유형 */
    private void enqueue(final HtmlMarqueeElement element, final String type) {
        if (closed) {
            return;
        }
        Runnable task = new Runnable() {
            /** Fires a nonbubbling, noncancelable event for this document. / 이 문서에 버블링과 취소가 없는 이벤트를 보낸다. */
            public void run() {
                // 폐기되거나 다른 문서로 입양된 대상에 이전 문서의 작업을 보내지 않는다.
                if (closed || element.getOwnerDocument() != document) {
                    return;
                }
                Event event = new Event(type, false, false);
                PageScripts host = scripts;
                if (host != null) {
                    host.dispatchTrustedEvent(element, event);
                } else {
                    element.dispatchTrustedEvent(event);
                }
            }
        };
        // 스크립트 문서에서는 기존 파서 연동 큐를 써서 생성과 다른 대기 작업의 순서를 보존한다.
        Scheduler current = scheduler;
        if (current != null) {
            current.post(task, 0);
        } else if (session != null) {
            session.submitDocumentTask(task);
        }
    }

    /** Stops already queued event tasks as soon as navigation retires the page. / 이동이 페이지를 폐기하는 즉시 예약된 이벤트 작업을 막는다. */
    void close() {
        closed = true;
    }

    /** Releases initial candidates after the parser has returned. / 파서가 반환한 뒤 초기 후보를 해제한다. */
    void release() {
        initial.clear();
        scripts = null;
        scheduler = null;
        document = null;
    }
}
