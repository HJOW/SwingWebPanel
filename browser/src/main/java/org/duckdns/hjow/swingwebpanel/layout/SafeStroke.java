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
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds stroked outlines of paths that the renderer of OpenJDK 6 cannot stroke. That renderer throws
 * <code>IllegalPathStateException</code> for a subpath that is closed without a segment of non-zero length, such as <code>M 2 2 Z</code>.
 * It also leaves out the round and square caps of zero-length subpaths and dashes, which the outlines made here keep.
 * Call {@link #outline(Stroke, Shape)} in place of <code>Stroke.createStrokedShape</code>.
 * <p>
 * OpenJDK 6 의 렌더러가 획을 만들지 못하는 경로의 외곽선을 만든다. 그 렌더러는 <code>M 2 2 Z</code> 처럼 길이가 있는 선분 없이 닫힌 부분 경로에
 * <code>IllegalPathStateException</code> 을 던진다. 또 길이가 0 인 부분 경로와 점선의 둥근·사각 끝 모양을 빠뜨리는데, 여기서 만드는 외곽선은 이를
 * 유지한다. <code>Stroke.createStrokedShape</code> 대신 {@link #outline(Stroke, Shape)} 를 부른다.
 */
public final class SafeStroke {
    /** Whether this JRE paints no cap for a zero-length subpath. 이 JRE 가 길이 0 인 부분 경로에 끝 모양을 그리지 않는지 여부. */
    private static final boolean CAPS_MISSING = detectMissingCaps();

    /** No instances. 인스턴스를 만들지 않는다. */
    private SafeStroke() {
    }

    /**
     * Returns the stroked outline of a shape. The result is the one of the stroke itself unless the stroke fails on a degenerate subpath
     * or this JRE leaves out the caps of zero-length subpaths.
     * <p>
     * 도형의 획 외곽선을 반환한다. 퇴화한 부분 경로에서 실패하거나 이 JRE 가 길이 0 인 부분 경로의 끝 모양을 빠뜨리지 않는 한 획이 직접 만든 결과와 같다.
     *
     * @param stroke the stroke / 획
     * @param shape  the path / 경로
     * @return the outline / 외곽선
     * @throws IllegalPathStateException if a stroke other than <code>BasicStroke</code> fails / <code>BasicStroke</code> 가 아닌 획이 실패하면
     */
    public static Shape outline(Stroke stroke, Shape shape) {
        if (CAPS_MISSING && stroke instanceof BasicStroke && ((BasicStroke) stroke).getEndCap() != BasicStroke.CAP_BUTT) {
            return repaired((BasicStroke) stroke, shape, true);
        }
        try {
            return stroke.createStrokedShape(shape);
        } catch (IllegalPathStateException e) {
            if (!(stroke instanceof BasicStroke)) {
                throw e;
            }
            return repaired((BasicStroke) stroke, shape, false);
        }
    }

    /**
     * Strokes a copy of the path without the closing segments of subpaths that have no length and adds the caps the renderer does not paint
     * there: a dot for a solid round-capped subpath made of a move and a close, and, if <code>zeroCaps</code> is set, a dot or a square for an
     * open subpath whose segments have no length. Zero dash lengths are then made tiny so that their caps are painted.
     * <p>
     * 길이가 없는 부분 경로의 닫기를 뺀 경로에 획을 입히고, 렌더러가 칠하지 않는 끝 모양을 더한다: 이동과 닫기만으로 된 둥근 끝 실선 부분 경로에는 점,
     * <code>zeroCaps</code> 이면 선분 길이가 모두 0 인 열린 부분 경로에 점 또는 사각형. 이때 길이 0 인 점선은 아주 짧게 만들어 끝 모양이 칠해지게 한다.
     *
     * @param stroke   the stroke / 획
     * @param shape    the path / 경로
     * @param zeroCaps whether this JRE leaves out the caps of zero-length subpaths and dashes / 이 JRE 가 길이 0 인 부분 경로와 점선의 끝 모양을 빠뜨리는지
     * @return the outline / 외곽선
     */
    static Shape repaired(BasicStroke stroke, Shape shape, boolean zeroCaps) {
        PathIterator it = shape.getPathIterator(null);
        Path2D.Double clean = new Path2D.Double(it.getWindingRule());
        List<Point2D> closedDots = new ArrayList<Point2D>();
        List<Point2D> openDots = new ArrayList<Point2D>();
        double[] c = new double[6];
        double startX = 0;
        double startY = 0;
        boolean length = false;
        boolean segments = false;
        boolean closed = false;
        // 구간을 차례로 옮기며 부분 경로에 길이가 있는지 기록한다.
        while (!it.isDone()) {
            int type = it.currentSegment(c);
            if (type == PathIterator.SEG_MOVETO) {
                if (segments && !length && !closed) {
                    openDots.add(new Point2D.Double(startX, startY));
                }
                startX = c[0];
                startY = c[1];
                length = false;
                segments = false;
                closed = false;
                clean.moveTo(c[0], c[1]);
            } else if (type == PathIterator.SEG_CLOSE) {
                if (length) {
                    clean.closePath();
                } else if (!segments && !closed) {
                    closedDots.add(new Point2D.Double(startX, startY));
                }
                closed = true;
            } else {
                int points = type == PathIterator.SEG_LINETO ? 1 : type == PathIterator.SEG_QUADTO ? 2 : 3;
                // 닫은 뒤 이어지는 선분은 새 부분 경로이므로 앞의 점은 선의 끝 모양이 덮는다.
                if (closed) {
                    if (!closedDots.isEmpty() && !segments) {
                        closedDots.remove(closedDots.size() - 1);
                    }
                    closed = false;
                    length = false;
                }
                segments = true;
                // 제어점을 포함해 시작점과 다른 점이 있으면 길이가 있는 부분 경로이다.
                for (int i = 0; i < points; i++) {
                    length |= c[2 * i] != startX || c[2 * i + 1] != startY;
                }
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
        if (segments && !length && !closed) {
            openDots.add(new Point2D.Double(startX, startY));
        }
        float[] dash = stroke.getDashArray();
        BasicStroke used = stroke;
        if (zeroCaps && dash != null) {
            // 길이 0 인 점선 조각은 아주 짧게 만들어 끝 모양이 칠해지게 한다.
            for (int i = 0; i < dash.length; i++) {
                if (dash[i] == 0) {
                    dash[i] = 0.01f;
                }
            }
            used = new BasicStroke(stroke.getLineWidth(), stroke.getEndCap(), stroke.getLineJoin(), stroke.getMiterLimit(), dash,
                    stroke.getDashPhase());
        }
        Shape result = used.createStrokedShape(clean);
        boolean round = stroke.getEndCap() == BasicStroke.CAP_ROUND;
        List<Point2D> dots = new ArrayList<Point2D>();
        if (dash == null && round) {
            dots.addAll(closedDots);
        }
        if (dash == null && zeroCaps) {
            dots.addAll(openDots);
        }
        if (dots.isEmpty()) {
            return result;
        }
        Area area = new Area(result);
        double w = stroke.getLineWidth();
        // 점마다 선 굵기를 지름(변)으로 하는 원 또는 사각형을 더한다.
        for (int i = 0; i < dots.size(); i++) {
            Point2D p = dots.get(i);
            Shape cap = round ? new Ellipse2D.Double(p.getX() - w / 2, p.getY() - w / 2, w, w)
                    : new Rectangle2D.Double(p.getX() - w / 2, p.getY() - w / 2, w, w);
            area.add(new Area(cap));
        }
        return area;
    }

    /**
     * Strokes a zero-length line with round caps and checks whether anything comes out.
     * <p>
     * 길이 0 인 선에 둥근 끝의 획을 입혀 결과가 있는지 확인한다.
     *
     * @return true if this JRE paints no cap there / 이 JRE 가 끝 모양을 그리지 않으면 true
     */
    private static boolean detectMissingCaps() {
        Path2D.Float point = new Path2D.Float();
        point.moveTo(8, 8);
        point.lineTo(8, 8);
        return new BasicStroke(4, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(point).getBounds2D().isEmpty();
    }
}
