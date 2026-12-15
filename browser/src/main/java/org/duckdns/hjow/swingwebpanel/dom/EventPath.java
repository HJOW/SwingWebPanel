package org.duckdns.hjow.swingwebpanel.dom;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The event path snapshot and its shadow boundary information. / 이벤트 경로 스냅샷과 섀도 경계 정보. */
final class EventPath {
    /** One listener target and the event values exposed there. / 리스너가 연결된 대상과 그 위치에서 보이는 이벤트 값. */
    static final class Entry {
        /** Target whose listeners may run. / 리스너를 실행할 수 있는 대상. */
        final EventTarget invocation;
        /** Original target after retargeting to this listener. / 이 리스너에 맞춰 다시 지정한 원래 대상. */
        final EventTarget target;
        /** Related target after retargeting to this listener. / 이 리스너에 맞춰 다시 지정한 관련 대상. */
        final EventTarget related;
        /** Closed roots that protect this entry. / 이 항목을 외부에서 숨기는 닫힌 루트. */
        final List<ShadowRoot> closed;

        /** Captures the event values as they are visible from the listener. / 리스너가 볼 수 있는 이벤트 값을 저장한다. */
        Entry(EventTarget invocation, EventTarget original, EventTarget related) {
            this.invocation = invocation;
            this.target = retarget(original, invocation);
            this.related = retarget(related, invocation);
            this.closed = closedRoots(invocation);
        }
    }

    /** Utility class. / 정적 경로 연산 전용 클래스. */
    private EventPath() {
    }

    /** Captures each listener target before any event handler can mutate the tree. / 이벤트 핸들러가 트리를 바꾸기 전에 경로의 각 대상을 저장한다. */
    static List<Entry> build(EventTarget origin, Event event) {
        List<Entry> entries = new ArrayList<Entry>();
        EventTarget related = event.originalRelatedTarget();
        EventTarget current = origin;
        EventTarget previousTarget = origin;
        // 슬롯과 섀도 호스트를 포함하는 전달 경로를 따라 올라간다.
        while (current != null && entries.size() < 100000) {
            Entry entry = new Entry(current, origin, related);
            if (entry.related == entry.target && (entry.target != previousTarget || current == origin && related != origin)) {
                break;
            }
            entries.add(entry);
            previousTarget = entry.target;
            current = current.getEventParent(event);
        }
        return entries;
    }

    /** Exposes the nearest shadow host visible from the listener. / 리스너에서 관찰할 수 있는 가장 가까운 섀도 호스트를 노출한다. */
    private static EventTarget retarget(EventTarget original, EventTarget listener) {
        EventTarget target = original;
        ShadowRoot root = shadowRoot(target);
        // 리스너가 현재 트리 밖에 있으면 이 트리의 호스트로 대상을 옮긴다.
        while (root != null && !within(listener, root)) {
            target = root.getHost();
            root = shadowRoot(target);
        }
        return target;
    }

    /** Tests whether the listener is in the given shadow-including subtree. / 리스너가 섀도를 포함하는 하위 트리 안에 있는지 확인한다. */
    private static boolean within(EventTarget listener, ShadowRoot root) {
        ShadowRoot outer = shadowRoot(listener);
        // 리스너를 포함하는 중첩 루트를 안에서 바깥으로 검사한다.
        while (outer != null) {
            if (outer == root) {
                return true;
            }
            outer = shadowRoot(outer.getHost());
        }
        return false;
    }

    /** Returns the shadow tree of a target, if any. / 대상이 속한 섀도 트리가 있으면 반환한다. */
    static ShadowRoot shadowRoot(EventTarget target) {
        if (!(target instanceof Node) || !((Node) target).document().hasShadowTrees()) {
            return null;
        }
        Node root = ((Node) target).getRootNode();
        return root instanceof ShadowRoot ? (ShadowRoot) root : null;
    }

    /** Records the closed roots containing a listener or path entry. / 리스너 또는 경로 항목을 포함하는 닫힌 루트를 기록한다. */
    private static List<ShadowRoot> closedRoots(EventTarget invocation) {
        List<ShadowRoot> closed = Collections.emptyList();
        // 중첩된 루트를 따라 올라가며 닫힌 루트만 기록한다.
        for (ShadowRoot root = shadowRoot(invocation); root != null; root = shadowRoot(root.getHost())) {
            if ("closed".equals(root.getMode())) {
                if (closed.isEmpty()) {
                    closed = new ArrayList<ShadowRoot>();
                }
                closed.add(root);
            }
        }
        return closed;
    }

    /** Lists the path entries visible to the current listener, target first. / 현재 리스너가 볼 수 있는 경로를 대상부터 나열한다. */
    static List<EventTarget> visible(List<Entry> entries, EventTarget currentTarget) {
        if (currentTarget == null) {
            return new ArrayList<EventTarget>();
        }
        List<ShadowRoot> accessible = Collections.emptyList();
        // 현재 리스너가 속한 닫힌 경계를 나타내는 스냅샷을 찾는다.
        for (Entry entry : entries) {
            if (entry.invocation == currentTarget) {
                accessible = entry.closed;
                break;
            }
        }
        List<EventTarget> path = new ArrayList<EventTarget>();
        // 리스너가 들어 있지 않은 닫힌 루트의 요소·루트·슬롯을 경로에서 숨긴다.
        for (Entry entry : entries) {
            if (accessible.containsAll(entry.closed)) {
                path.add(entry.invocation);
            }
        }
        return path;
    }
}
