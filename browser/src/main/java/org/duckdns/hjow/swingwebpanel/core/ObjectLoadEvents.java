package org.duckdns.hjow.swingwebpanel.core;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.HtmlObjectData;

/** Queues element events for object responses that do not create a browsing context.
 * 브라우징 문맥을 만들지 않는 object 응답의 요소 이벤트를 예약한다. */
final class ObjectLoadEvents {
    /** A terminal configuration, checked again when its event is delivered.
     * 이벤트 전달 시 다시 확인하는 완료 구성. */
    static final class Result {
        /** Element that selected this result. / 이 결과를 선택한 요소. */
        final Element element;
        /** Resolved data attribute. / 해석한 data 속성. */
        final String url;
        /** Raw MIME hint or null. / 원래 MIME 힌트 또는 null. */
        final String type;
        /** True when the type was required to match. / 타입이 일치해야 했으면 true. */
        final boolean mustMatch;
        /** True for a usable bitmap. / 사용할 비트맵이 있으면 true. */
        final boolean success;

        /** Captures the element's terminal state at scan time. / 검사 시점의 요소 완료 상태를 보관한다.
         * @param element selected element / 선택된 요소
         * @param url resolved data URL / 해석한 data 주소
         * @param type declared MIME hint or null / 선언한 MIME 힌트 또는 null
         * @param mustMatch whether the type must match / 타입 일치가 필요한지 여부
         * @param success true if the bitmap is usable / 비트맵을 사용할 수 있으면 true */
        Result(Element element, String url, String type, boolean mustMatch, boolean success) {
            this.element = element;
            this.url = url;
            this.type = type;
            this.mustMatch = mustMatch;
            this.success = success;
        }

        /** Compares completed selections of the same element. / 같은 요소의 완료 선택을 비교한다.
         * @param other previous selection or null / 앞서 선택한 결과 또는 null
         * @return true if the previously selected result still applies / 이전 선택 결과가 여전히 적용되면 true */
        boolean same(Result other) {
            return other != null && success == other.success && mustMatch == other.mustMatch && url.equals(other.url)
                    && sameType(other.type);
        }

        /** Checks for stale removal, address or type before delivery. / 전달 전 제거, 주소 및 타입 변경을 확인한다.
         * @return true if the selection still applies / 선택 결과가 여전히 적용되면 true */
        boolean current() {
            return element.isConnected() && url.equals(HtmlObjectData.address(element)) && sameType(element.getAttribute("type"))
                    && mustMatch == element.hasAttribute("typemustmatch");
        }

        /** Compares raw types including a missing attribute. / 속성이 없는 경우를 포함해 원래 타입을 비교한다.
         * @param value another type hint / 다른 타입 힌트
         * @return true when the raw values match / 원래 값이 같으면 true */
        private boolean sameType(String value) {
            return type == null ? value == null : type.equals(value);
        }
    }

    /** Parent document and event host. / 부모 문서와 이벤트 호스트. */
    private final FrameSet owner;
    /** Terminal results from the latest scan, owned by the document queue. / 문서 큐가 소유하는 최근 검사의 완료 결과. */
    private Map<Element, Result> results = new IdentityHashMap<Element, Result>();
    /** Number of queued events delaying the parent's load. / 부모 load를 지연시키는 예약 이벤트 수. */
    private final AtomicInteger pending = new AtomicInteger();

    /** Binds delivery to the owner's document queue. / 소유자의 문서 큐에 전달을 연결한다.
     * @param owner containing frame set / 포함하는 프레임 집합 */
    ObjectLoadEvents(FrameSet owner) {
        this.owner = owner;
    }

    /** Updates terminal elements and queues only newly selected results in tree order.
     * 완료 요소를 갱신하고 새로 선택한 결과를 트리 순서로 예약한다.
     * @param selected bitmap and failure results / 비트맵 및 실패 결과 */
    void update(List<Result> selected) {
        Map<Element, Result> previous = results;
        results = new IdentityHashMap<Element, Result>();
        // 같은 완료 구성을 다시 검사하더라도 이미 예약하거나 보낸 이벤트는 반복하지 않는다.
        for (int i = 0; i < selected.size(); i++) {
            Result result = selected.get(i);
            Result old = previous.get(result.element);
            if (result.same(old)) {
                results.put(result.element, old);
            } else {
                results.put(result.element, result);
                post(result);
            }
        }
    }

    /** Reports whether an object event is still ahead of document load. / 문서 load보다 먼저 전달할 object 이벤트가 남았는지 알려 준다.
     * @return true when an event is queued / 이벤트가 예약됐으면 true */
    boolean hasPending() {
        return pending.get() > 0;
    }

    /** Posts one trusted event with selection validation on the document queue.
     * 문서 큐에 선택 결과를 다시 확인하는 신뢰된 이벤트 하나를 예약한다.
     * @param result the configuration to notify / 알릴 구성 */
    private void post(final Result result) {
        pending.incrementAndGet();
        if (!owner.tree.session.submitDocumentTask(new Runnable() {
            /** Delivers the event if the element still selects this resource. / 요소가 여전히 이 리소스를 선택하면 이벤트를 전달한다. */
            public void run() {
                try {
                    if (!owner.isClosed() && results.get(result.element) == result && result.current()) {
                        Event event = new Event(result.success ? "load" : "error", false, false);
                        if (owner.runtime != null) {
                            owner.runtime.scripts().dispatchTrustedEvent(result.element, event);
                        } else {
                            result.element.dispatchTrustedEvent(event);
                        }
                    }
                } finally {
                    pending.decrementAndGet();
                    owner.presentation.resourceChanged(false);
                }
            }
        })) {
            pending.decrementAndGet();
        }
    }
}
