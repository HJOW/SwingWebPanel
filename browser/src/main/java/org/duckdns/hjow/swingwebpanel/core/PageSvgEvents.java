package org.duckdns.hjow.swingwebpanel.core;

import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.SvgTimeEvent;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.js.host.Scheduler;

/** Queues SVG time events on the owning document thread after the current rendering pass. / 현재 그리기 뒤 SVG 시간 이벤트를 소유 문서 스레드에 예약한다. */
final class PageSvgEvents implements Document.SvgTimingListener {
    /** Owning document. / 소유 문서. */
    private final Document document;
    /** Optional document task owner for pages without script hosts. / 스크립트 호스트 없는 페이지의 선택적 문서 작업 소유자. */
    private final BrowserSession session;
    /** Optional script event dispatcher. / 선택적 스크립트 이벤트 전달기. */
    private PageScripts scripts;
    /** Parser-aware scheduler when a script host is attached. / 스크립트 호스트 연결 시 쓰는 파서 연동 스케줄러. */
    private Scheduler scheduler;
    /** Whether navigation has retired this document's events. / 페이지 이동으로 이 문서의 이벤트 전달이 폐기되었는지 여부. */
    private volatile boolean closed;

    /** Creates a dispatcher tied to one presentation. / 표현 상태 하나에 연결된 전달기를 만든다. */
    PageSvgEvents(BrowserSession session, Document document) {
        this.session = session;
        this.document = document;
    }

    /** Updates the script dispatcher and its task scheduler together. / 스크립트 전달기와 작업 스케줄러를 함께 갱신한다. */
    void setScripts(PageScripts scripts, Scheduler scheduler) {
        this.scripts = scripts;
        this.scheduler = scheduler;
    }

    /** Queues a trusted, non-bubbling TimeEvent for a still-connected element. / 아직 연결된 요소에 버블링 없는 신뢰 TimeEvent를 예약한다. */
    public void timeEvent(final Element element, final String type, final int detail) {
        if (closed) {
            return;
        }
        Runnable event = new Runnable() {
            /** Dispatches the event after confirming the original document is still active. / 원본 문서가 계속 활성인지 확인하고 이벤트를 전달한다. */
            public void run() {
                if (closed || element.getOwnerDocument() != document || !element.isConnected()) {
                    return;
                }
                PageScripts host = scripts;
                SvgTimeEvent timing = new SvgTimeEvent(type, host == null ? null : host.getWindow(), detail);
                if (host == null) {
                    element.dispatchTrustedEvent(timing);
                } else {
                    host.dispatchTrustedEvent(element, timing);
                }
            }
        };
        if (scheduler != null) {
            scheduler.post(event, 0);
        } else if (session != null) {
            session.submitDocumentTask(event);
        }
    }

    /** Rejects already queued events after retirement. / 폐기 후 이미 대기 중인 이벤트를 거부한다. */
    void close() {
        closed = true;
    }
}
