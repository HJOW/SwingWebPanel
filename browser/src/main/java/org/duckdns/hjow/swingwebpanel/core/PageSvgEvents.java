package org.duckdns.hjow.swingwebpanel.core;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.EventListener;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
import org.duckdns.hjow.swingwebpanel.dom.KeyboardEvent;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.dom.SvgTimeEvent;
import org.duckdns.hjow.swingwebpanel.dom.SvgTimeline;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.js.host.Scheduler;
import org.duckdns.hjow.swingwebpanel.media.image.svg.SvgAnimationTime;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/** Queues SVG time events on the owning document thread after the current rendering pass. / 현재 그리기 뒤 SVG 시간 이벤트를 소유 문서 스레드에 예약한다. */
final class PageSvgEvents implements Document.SvgTimingListener {
    /** Event-base, syncbase or repeat reference followed by an optional offset. / 이벤트 기준·동기 기준·반복 참조와 선택적 오프셋. */
    private static final Pattern REFERENCE = Pattern.compile("(?:(.+)\\.)?([A-Za-z_][A-Za-z0-9_-]*?)(?:\\((\\d+)\\))?(?:\\s*([+-]\\s*\\d.*))?");
    /** Access key character and optional offset. / 접근 키 문자와 선택 오프셋. */
    private static final Pattern ACCESS_KEY = Pattern.compile("accessKey\\((.)\\)(?:\\s*([+-]\\s*\\d.*))?");

    /** Owning document. / 소유 문서. */
    private final Document document;
    /** Optional document task owner for pages without script hosts. / 스크립트 호스트 없는 페이지의 선택적 문서 작업 소유자. */
    private final BrowserSession session;
    /** Callback requesting a fresh SVG display list. / 새 SVG 표시 목록을 요청하는 콜백. */
    private final Runnable repaint;
    /** Event bindings by animation node. / 애니메이션 노드별 이벤트 바인딩. */
    private final Map<Element, Binding> bindings = new IdentityHashMap<Element, Binding>();
    /** Optional script event dispatcher. / 선택적 스크립트 이벤트 전달기. */
    private PageScripts scripts;
    /** Parser-aware scheduler when a script host is attached. / 스크립트 호스트 연결 시 쓰는 파서 연동 스케줄러. */
    private Scheduler scheduler;
    /** Whether navigation has retired this document's events. / 페이지 이동으로 이 문서의 이벤트 전달이 폐기되었는지 여부. */
    private volatile boolean closed;

    /** Creates a dispatcher tied to one presentation. / 표현 상태 하나에 연결된 전달기를 만든다. */
    PageSvgEvents(BrowserSession session, Document document, Runnable repaint) {
        this.session = session;
        this.document = document;
        this.repaint = repaint;
    }

    /** Updates the script dispatcher and its task scheduler together. / 스크립트 전달기와 작업 스케줄러를 함께 갱신한다. */
    void setScripts(PageScripts scripts, Scheduler scheduler) {
        this.scripts = scripts;
        this.scheduler = scheduler;
    }

    /** Queues a trusted, non-bubbling TimeEvent for a still-connected element. / 아직 연결된 요소에 버블링 없는 신뢰 TimeEvent를 예약한다. */
    public void timeEvent(final Element element, final String type, final int detail, final double seconds) {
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
                SvgTimeEvent timing = new SvgTimeEvent(type, host == null ? null : host.getWindow(), detail, seconds);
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

    /** Updates event bindings after changes to the timing source or document references. / 시간 원본 또는 문서 참조 변경 뒤 이벤트 바인딩을 갱신한다. */
    public void observeAnimation(Element animation) {
        if (closed) {
            return;
        }
        long version = document.getMutationVersion();
        Binding old = bindings.get(animation);
        if (old != null && old.version == version) {
            return;
        }
        if (old != null) {
            old.detach();
        }
        Binding binding = new Binding(version);
        bind(animation, binding, animation.getAttributeNS(null, "begin"), true);
        bind(animation, binding, animation.getAttributeNS(null, "end"), false);
        bindings.put(animation, binding);
    }

    /** Removes listeners of animations detached from this document. / 이 문서에서 분리한 애니메이션 리스너를 제거한다. */
    void prune() {
        for (Iterator<Map.Entry<Element, Binding>> it = bindings.entrySet().iterator(); it.hasNext();) { // 제거 또는 입양된 애니메이션을 정리한다.
            Map.Entry<Element, Binding> entry = it.next();
            if (entry.getKey().getOwnerDocument() != document || !entry.getKey().isConnected()) {
                entry.getValue().detach();
                it.remove();
            }
        }
    }

    /** Installs recognized entries of a SMIL begin or end timing list. / SMIL 시작·종료 시간 목록에서 해석할 수 있는 항목을 설치한다. */
    private void bind(Element animation, Binding binding, String text, boolean begin) {
        if (text == null) {
            return;
        }
        for (String entry : text.split(";")) { // 하나의 타이밍 목록에서 유효한 이벤트 참조를 각각 처리한다.
            String token = entry.trim();
            Matcher key = ACCESS_KEY.matcher(token);
            if (key.matches()) {
                double offset = key.group(2) == null ? 0 : SvgAnimationTime.seconds(key.group(2), true);
                if (!Double.isNaN(offset)) {
                    binding.register(new TimingReference(animation, document, "keydown", begin, offset, 0, key.group(1)));
                }
                continue;
            }
            Matcher match = REFERENCE.matcher(token);
            if (!match.matches() || "indefinite".equals(match.group(2))) {
                continue;
            }
            Element source = match.group(1) == null ? defaultSource(animation) : document.getElementById(match.group(1));
            String type = match.group(2);
            boolean timed = "begin".equals(type) || "end".equals(type) || "repeat".equals(type);
            if (source == null || timed && source == animation || match.group(3) != null && !"repeat".equals(type)) {
                continue;
            }
            double offset = match.group(4) == null ? 0 : SvgAnimationTime.seconds(match.group(4), true);
            if (Double.isNaN(offset)) {
                continue;
            }
            int repeat = 0;
            if (match.group(3) != null) {
                try {
                    repeat = Integer.parseInt(match.group(3));
                    if (repeat <= 0) {
                        continue;
                    }
                } catch (NumberFormatException invalid) {
                    continue;
                }
            }
            binding.register(new TimingReference(animation, source, timed ? type + "Event" : type, begin, offset, repeat, null));
        }
    }

    /** Resolves an unqualified event against the animation's target. / 대상이 명시되지 않은 이벤트를 애니메이션 대상에 연결한다. */
    private Element defaultSource(Element animation) {
        String href = animation.getAttributeNS(null, "href");
        if (href == null) {
            href = animation.getAttributeNS(Namespaces.XLINK, "href");
        }
        return href == null ? animation.getParentElement()
                : href.startsWith("#") ? document.getElementById(UrlUtil.percentDecode(href.substring(1))) : null;
    }

    /** Holds removable listener registrations for one animation node. / 애니메이션 노드 하나의 해제 가능한 리스너 등록을 보관한다. */
    private final class Binding {
        /** Document version in which references were resolved. / 참조를 해석한 문서 버전. */
        final long version;
        /** Registered DOM listeners. / 등록한 DOM 리스너. */
        final List<TimingReference> listeners = new ArrayList<TimingReference>();

        /** Records the current document version. / 현재 문서 버전을 기록한다. */
        Binding(long version) {
            this.version = version;
        }

        /** Installs one listener and retains it for later removal. / 리스너 하나를 설치하고 나중에 해제할 수 있도록 보관한다. */
        void register(TimingReference reference) {
            reference.source.addEventListener(reference.type, reference);
            listeners.add(reference);
        }

        /** Detaches all listeners from their corresponding sources. / 대응하는 원본에서 모든 리스너를 해제한다. */
        void detach() {
            for (TimingReference listener : listeners) { // 이전 이벤트 연결을 하나씩 제거한다.
                listener.source.removeEventListener(listener.type, listener);
            }
        }
    }

    /** Turns a received DOM event into a begin or end instance time. / 수신한 DOM 이벤트를 시작 또는 종료 인스턴스 시각으로 바꾼다. */
    private final class TimingReference implements EventListener {
        /** Animation receiving an instance time. / 인스턴스 시각을 받는 애니메이션. */
        final Element animation;
        /** Node that delivers this event. / 이 이벤트를 전달하는 노드. */
        final EventTarget source;
        /** Native DOM event name. / 네이티브 DOM 이벤트 이름. */
        final String type;
        /** Whether the instance starts the animation. / 인스턴스로 애니메이션을 시작하는지 여부. */
        final boolean begin;
        /** Offset from the source event in seconds. / 원본 이벤트 기준의 초 단위 오프셋. */
        final double offset;
        /** Expected repeat index or zero to accept any. / 기대하는 반복 번호 또는 모두 허용하는 0. */
        final int repeat;
        /** Required trusted keyboard key, or null for an event reference. / 필요한 신뢰 키보드 키. 일반 이벤트 참조이면 null. */
        final String key;

        /** Binds the animation to a typed source event. / 애니메이션을 지정한 원본 이벤트에 연결한다. */
        TimingReference(Element animation, EventTarget source, String type, boolean begin, double offset, int repeat, String key) {
            this.animation = animation;
            this.source = source;
            this.type = type;
            this.begin = begin;
            this.offset = offset;
            this.repeat = repeat;
            this.key = key;
        }

        /** Adds the original synchronized event time or the current presentation time. / 원본 동기 이벤트 시각 또는 현재 표현 시각을 추가한다. */
        public void handleEvent(Event event) {
            if (closed || !animation.isConnected() || animation.getOwnerDocument() != document) {
                return;
            }
            if (key != null && (!(event instanceof KeyboardEvent) || !event.isTrusted() || !key.equals(((KeyboardEvent) event).getKey()))) {
                return;
            }
            SvgTimeEvent timing = event instanceof SvgTimeEvent ? (SvgTimeEvent) event : null;
            if (repeat != 0 && (timing == null || timing.getDetail() != repeat)) {
                return;
            }
            SvgTimeline clock = SvgAnimationTime.timeline(animation);
            if (clock != null) {
                double seconds = timing == null ? Double.NaN : timing.getPresentationTime();
                if (Double.isNaN(seconds) || !(source instanceof Element) || SvgAnimationTime.timeline((Element) source) != clock) {
                    clock.addInstanceTime(animation, offset, begin);
                } else {
                    clock.addAbsoluteInstanceTime(animation, seconds + offset, begin);
                }
                repaint.run();
            }
        }
    }

    /** Rejects already queued events after retirement. / 폐기 후 이미 대기 중인 이벤트를 거부한다. */
    void close() {
        closed = true;
    }

    /** Releases all event sources when the document presentation ends. / 문서 표현이 끝날 때 모든 이벤트 원본을 해제한다. */
    void release() {
        for (Binding binding : bindings.values()) { // 문서에 추가한 네이티브 이벤트 리스너를 모두 분리한다.
            binding.detach();
        }
        bindings.clear();
        setScripts(null, null);
    }
}
