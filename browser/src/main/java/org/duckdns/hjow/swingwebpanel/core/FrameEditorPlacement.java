package org.duckdns.hjow.swingwebpanel.core;

import java.awt.Point;
import java.awt.geom.Rectangle2D;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.layout.LayoutBox;
import org.duckdns.hjow.swingwebpanel.render.ControlSnapshot;
import org.duckdns.hjow.swingwebpanel.render.RenderedPage;

/** Resolves a frame editor into the top document and clips it to each frame viewport.
 * 프레임 편집기를 최상위 문서 좌표로 바꾸고 각 프레임 뷰포트에 맞게 자른다. */
final class FrameEditorPlacement {
    /** Control as drawn in its own document. / 자기 문서에서 그려진 컨트롤. */
    final ControlSnapshot control;
    /** Translation from the control document to the top document. / 컨트롤 문서에서 최상위 문서로의 이동량. */
    final double x, y;
    /** Visible part of the editor in top document coordinates. / 최상위 문서 좌표의 편집기 가시 영역. */
    final Rectangle2D.Double visible;

    /** Creates an immutable placement. / 불변 배치 정보를 만든다.
     * @param control drawn control / 그려진 컨트롤
     * @param x horizontal translation / 가로 이동량
     * @param y vertical translation / 세로 이동량
     * @param visible clipped bounds / 잘린 영역 */
    private FrameEditorPlacement(ControlSnapshot control, double x, double y, Rectangle2D.Double visible) {
        this.control = control;
        this.x = x;
        this.y = y;
        this.visible = visible;
    }

    /** Finds the control and walks outward through the rendered frame hierarchy. / 컨트롤을 찾고 렌더링된 프레임 계층을 바깥으로 따라간다.
     * @param frame owning frame / 소유 프레임
     * @param element edited control / 편집할 컨트롤
     * @return placement or null if the frame is not rendered / 배치 정보. 프레임이 렌더링되지 않았으면 null */
    static FrameEditorPlacement find(FrameContext frame, Element element) {
        if (frame == null || frame.isClosed()) {
            return null;
        }
        RenderedPage inner = frame.lastRendered();
        ControlSnapshot control = inner == null ? null : inner.getControl(element);
        if (control == null) {
            return null;
        }
        double dx = 0;
        double dy = 0;
        Rectangle2D.Double clip = new Rectangle2D.Double(control.getX(), control.getY(), control.getMainWidth(), control.getHeight());
        FrameContext current = frame;
        // 각 프레임의 스크롤을 빼고 부모 콘텐츠 상자로 옮긴 뒤 해당 뷰포트에 맞게 자른다.
        while (current != null) {
            if (current.isClosed() || current.owner.isClosed()) {
                return null;
            }
            FrameContext parent = current.owner.owner;
            RenderedPage rendered = parent == null ? current.owner.tree.view.getRenderedPage() : parent.lastRendered();
            List<LayoutBox> boxes = rendered == null ? null : rendered.getLayout().getBoxes(current.element);
            if (boxes == null || boxes.isEmpty()) {
                return null;
            }
            LayoutBox box = boxes.get(0);
            Point scroll = current.scrollPosition();
            double tx = box.getContentX() - scroll.x;
            double ty = box.getContentY() - scroll.y;
            dx += tx;
            dy += ty;
            clip.x += tx;
            clip.y += ty;
            Rectangle2D.intersect(clip, new Rectangle2D.Double(box.getContentX(), box.getContentY(),
                    box.getContentWidth(), box.getContentHeight()), clip);
            if (clip.isEmpty()) {
                return null;
            }
            current = parent;
        }
        return new FrameEditorPlacement(control, dx, dy, clip);
    }
}
