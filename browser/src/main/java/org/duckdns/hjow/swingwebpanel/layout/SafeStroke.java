package org.duckdns.hjow.swingwebpanel.layout;

import java.awt.BasicStroke;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.IllegalPathStateException;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds stroked outlines of paths that the renderer of OpenJDK 6 cannot stroke. That renderer throws
 * <code>IllegalPathStateException</code> for a subpath that is closed without a segment of non-zero length, such as <code>M 2 2 Z</code>.
 * Call {@link #outline(Stroke, Shape)} in place of <code>Stroke.createStrokedShape</code>.
 * <p>
 * OpenJDK 6 의 렌더러가 획을 만들지 못하는 경로의 외곽선을 만든다. 그 렌더러는 <code>M 2 2 Z</code> 처럼 길이가 있는 선분 없이 닫힌 부분 경로에
 * <code>IllegalPathStateException</code> 을 던진다. <code>Stroke.createStrokedShape</code> 대신 {@link #outline(Stroke, Shape)} 를 부른다.
 */
public final class SafeStroke {
    /** No instances. 인스턴스를 만들지 않는다. */
    private SafeStroke() {
    }

    /**
     * Returns the stroked outline of a shape. The result is the one of the stroke itself unless the stroke fails on a degenerate subpath.
     * <p>
     * 도형의 획 외곽선을 반환한다. 퇴화한 부분 경로에서 실패하지 않는 한 획이 직접 만든 결과와 같다.
     *
     * @param stroke the stroke / 획
     * @param shape  the path / 경로
     * @return the outline / 외곽선
     * @throws IllegalPathStateException if a stroke other than <code>BasicStroke</code> fails / <code>BasicStroke</code> 가 아닌 획이 실패하면
     */
    public static Shape outline(Stroke stroke, Shape shape) {
        try {
            return stroke.createStrokedShape(shape);
        } catch (IllegalPathStateException e) {
            if (!(stroke instanceof BasicStroke)) {
                throw e;
            }
            return withoutEmptyCloses((BasicStroke) stroke, shape);
        }
    }

    /**
     * Strokes a copy of the path without the closing segments of subpaths that have no length, and adds the dot that a solid round-capped
     * stroke paints for a subpath made of a move and a close only.
     * <p>
     * 길이가 없는 부분 경로의 닫기를 뺀 경로에 획을 입히고, 이동과 닫기만으로 된 부분 경로에 둥근 끝의 실선 획이 찍는 점을 더한다.
     *
     * @param stroke the stroke / 획
     * @param shape  the path / 경로
     * @return the outline / 외곽선
     */
    static Shape withoutEmptyCloses(BasicStroke stroke, Shape shape) {
        PathIterator it = shape.getPathIterator(null);
        Path2D.Double clean = new Path2D.Double(it.getWindingRule());
        List<Point2D> dots = new ArrayList<Point2D>();
        double[] c = new double[6];
        double startX = 0;
        double startY = 0;
        boolean length = false;
        boolean moved = false;
        boolean closed = false;
        // 구간을 차례로 옮기며 부분 경로에 길이가 있는지 기록한다.
        while (!it.isDone()) {
            int type = it.currentSegment(c);
            if (type == PathIterator.SEG_MOVETO) {
                startX = c[0];
                startY = c[1];
                length = false;
                moved = true;
                closed = false;
                clean.moveTo(c[0], c[1]);
            } else if (type == PathIterator.SEG_CLOSE) {
                if (length) {
                    clean.closePath();
                } else if (moved && !closed) {
                    dots.add(new Point2D.Double(startX, startY));
                }
                closed = true;
            } else {
                int points = type == PathIterator.SEG_LINETO ? 1 : type == PathIterator.SEG_QUADTO ? 2 : 3;
                // 제어점을 포함해 시작점과 다른 점이 있으면 길이가 있는 부분 경로이다.
                for (int i = 0; i < points; i++) {
                    length |= c[2 * i] != startX || c[2 * i + 1] != startY;
                }
                // 닫은 뒤 이어지는 선분은 새 부분 경로이므로 앞의 점은 선의 끝 모양이 덮는다.
                if (closed && !dots.isEmpty()) {
                    dots.remove(dots.size() - 1);
                }
                closed = false;
                moved = false;
                if (type == PathIterator.SEG_LINETO) {
                    clean.lineTo(c[0], c[1]);
                } else if (type == PathIterator.SEG_QUADTO) {
                    clean.quadTo(c[0], c[1], c[2], c[3]);
                } else {
                    clean.curveTo(c[0], c[1], c[2], c[3], c[4], c[5]);
                }
            }
            it.next();
        }
        Shape result = stroke.createStrokedShape(clean);
        if (dots.isEmpty() || stroke.getEndCap() != BasicStroke.CAP_ROUND || stroke.getDashArray() != null) {
            return result;
        }
        Area area = new Area(result);
        double w = stroke.getLineWidth();
        // 점마다 선 굵기를 지름으로 하는 원을 더한다.
        for (int i = 0; i < dots.size(); i++) {
            Point2D p = dots.get(i);
            area.add(new Area(new Ellipse2D.Double(p.getX() - w / 2, p.getY() - w / 2, w, w)));
        }
        return area;
    }
}
