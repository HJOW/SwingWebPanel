package org.duckdns.hjow.swingwebpanel.core;

import java.awt.geom.AffineTransform;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import org.duckdns.hjow.swingwebpanel.dom.html.HtmlMarqueeElement;
import org.duckdns.hjow.swingwebpanel.layout.LayoutBox;
import org.duckdns.hjow.swingwebpanel.layout.LayoutResult;

/** Samples visible marquees on the document queue and stores their current visual layout.
 * 문서 큐에서 보이는 marquee를 계산하고 현재 시각 위치를 배치에 보관한다. */
final class MarqueePresentation {
    /** Current layout box paired with the longer-lived motion of its DOM element.
     * 현재 배치 상자와 더 오래 유지되는 DOM 요소의 이동 상태 쌍. */
    private static final class Track {
        /** Current principal box. / 현재 주 상자. */
        final LayoutBox box;
        /** Playback settings of the box's owner. / 상자 소유자의 재생 설정. */
        final HtmlMarqueeElement element;
        /** Movement across successive layouts. / 여러 번의 배치에 걸쳐 유지되는 이동. */
        final MarqueeMotion motion;

        /** Binds measured geometry to the element. / 측정한 치수를 요소에 연결한다.
         * @param box measured box / 측정한 상자
         * @param element owner / 소유자
         * @param motion retained position / 보관 위치 */
        Track(LayoutBox box, HtmlMarqueeElement element, MarqueeMotion motion) {
            this.box = box;
            this.element = element;
            this.motion = motion;
        }
    }

    /** Owner of boundary tasks, or null for a standalone layout. / 경계 작업의 소유자. 단독 배치면 null. */
    private final PageMarqueeEvents events;

    /** Kept during temporary removal or display:none without retaining disconnected elements. / 분리한 요소를 붙잡지 않고 임시 분리나 display:none 동안 유지하는 이동 상태. */
    private final Map<HtmlMarqueeElement, MarqueeMotion> motions = new WeakHashMap<HtmlMarqueeElement, MarqueeMotion>();
    /** Visible tracks of the last geometry, in tree order. / 마지막 치수에 나타난 트랙을 트리 순서대로 보관한다. */
    private final List<Track> tracks = new ArrayList<Track>();
    /** Retained natural geometry. / 보관한 자연 배치. */
    private LayoutResult geometry;
    /** Last layout with applied visual offsets. / 마지막으로 시각 이동을 적용한 배치. */
    private LayoutResult visual;
    /** Earliest pending frame or NO_FRAME. / 가장 이른 예약 프레임 또는 NO_FRAME. */
    private long deadline = MarqueeMotion.NO_FRAME;

    /** Starts with no sampled geometry. / 계산해 둔 배치 없이 시작한다.
     * @param events page event queue, or null for a standalone layout / 페이지 이벤트 큐. 단독 배치면 null */
    MarqueePresentation(PageMarqueeEvents events) {
        this.events = events;
    }

    /** Samples the current time and updates visual offsets only when necessary.
     * 현재 시각을 계산하고 필요한 경우에만 시각 이동량을 갱신한다.
     * @param layout current unshifted layout / 이동하기 전 현재 배치
     * @param now current monotonic time in milliseconds / 현재 단조 시각(밀리초)
     * @return geometry with the current marquee offsets / 현재 marquee 이동량이 적용된 배치 */
    LayoutResult update(LayoutResult layout, long now) {
        boolean changed = geometry != layout;
        if (changed) {
            bindGeometry(layout, now);
        }
        deadline = MarqueeMotion.NO_FRAME;
        // 예약된 시각에 도달한 요소만 한 프레임 전진시킨다.
        for (Track track : tracks) {
            HtmlMarqueeElement element = track.element;
            MarqueeMotion motion = track.motion;
            double x = motion.x();
            double y = motion.y();
            MarqueeMotion.Boundary boundary = motion.advance(now, element.isTurnedOn(), element.getScrollAmount(),
                    element.getScrollInterval(), element.getLoop());
            if (boundary == MarqueeMotion.Boundary.FINISH) {
                element.stop();
            }
            if (events != null) {
                events.boundary(element, boundary);
            }
            changed |= x != motion.x() || y != motion.y();
            deadline = Math.min(deadline, motion.nextFrame());
        }
        if (changed) {
            Map<LayoutBox, AffineTransform> offsets = new IdentityHashMap<LayoutBox, AffineTransform>();
            // 모든 현재 트랙을 한 스냅샷에 넣어 중첩된 위치와 각 클립이 같은 시각을 사용하게 한다.
            for (Track track : tracks) {
                offsets.put(track.box, AffineTransform.getTranslateInstance(track.motion.x(), track.motion.y()));
            }
            visual = layout.withContentTranslations(offsets);
        }
        return visual;
    }

    /** Returns the earliest frame time of the current geometry. / 현재 치수에서 가장 이른 프레임 시각을 반환한다.
     * @return monotonic milliseconds or NO_FRAME / 단조 시각 밀리초 또는 NO_FRAME */
    long deadline() {
        return deadline;
    }

    /** Releases layout and retained motions at document retirement. / 문서 폐기 때 배치와 보관한 이동 상태를 해제한다. */
    void clear() {
        geometry = null;
        visual = null;
        tracks.clear();
        motions.clear();
        deadline = MarqueeMotion.NO_FRAME;
    }

    /** Discovers visible boxes and pauses tracks that no longer have content geometry.
     * 보이는 상자를 찾고 더 이상 콘텐츠 치수가 없는 트랙을 일시 정지한다.
     * @param layout new geometry / 새 치수
     * @param now current time / 현재 시각 */
    private void bindGeometry(LayoutResult layout, long now) {
        geometry = layout;
        Map<HtmlMarqueeElement, Boolean> seen = new IdentityHashMap<HtmlMarqueeElement, Boolean>();
        List<Track> next = new ArrayList<Track>();
        List<LayoutBox> pending = new ArrayList<LayoutBox>();
        if (layout.getRoot() != null) {
            pending.add(layout.getRoot());
        }
        // 그리기 트리를 앞에서부터 훑어 각 요소의 주 상자 하나를 찾는다.
        while (!pending.isEmpty()) {
            LayoutBox box = pending.remove(pending.size() - 1);
            if (box.isClipsContent() && box.getPseudo() == null && box.getNode() instanceof HtmlMarqueeElement) {
                HtmlMarqueeElement element = (HtmlMarqueeElement) box.getNode();
                if (!seen.containsKey(element) && bindBox(box, element, next)) {
                    seen.put(element, Boolean.TRUE);
                }
            }
            List<LayoutBox> children = box.getChildren();
            // 스택에서 첫 번째 자식을 먼저 읽도록 뒤에서부터 넣는다.
            for (int i = children.size() - 1; i >= 0; i--) {
                pending.add(children.get(i));
            }
        }
        // 사라진 상자는 복귀할 때까지 시계를 멈추고 누적 반복과 위치를 유지한다.
        for (Track track : tracks) {
            if (!seen.containsKey(track.element)) {
                track.motion.advance(now, false, 0, 0, -1);
            }
        }
        tracks.clear();
        tracks.addAll(next);
    }

    /** Measures a nonempty marquee and attaches its current box to its motion.
     * 비어 있지 않은 marquee를 측정하고 현재 상자를 그 이동에 연결한다.
     * @param box candidate box / 후보 상자
     * @param element marquee element / marquee 요소
     * @param next tracks in the new layout / 새 배치의 트랙들
     * @return true when there is a visible animation axis / 보이는 이동 축이 있으면 true */
    private boolean bindBox(LayoutBox box, HtmlMarqueeElement element, List<Track> next) {
        String direction = element.getAttribute("direction");
        boolean vertical = MarqueeMotion.isVertical(direction);
        double viewport = vertical ? box.getContentHeight() : box.getContentWidth();
        double[] span = box.getChildSpan(vertical);
        if (viewport <= 0 || span == null) {
            return false;
        }
        MarqueeMotion motion = motions.get(element);
        if (motion == null) {
            motion = new MarqueeMotion();
            motions.put(element, motion);
        }
        motion.configure(element.getAttribute("behavior"), direction, viewport, span[0], span[1]);
        next.add(new Track(box, element, motion));
        return true;
    }
}
