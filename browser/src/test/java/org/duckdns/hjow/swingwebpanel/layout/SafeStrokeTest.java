package org.duckdns.hjow.swingwebpanel.layout;

import java.awt.BasicStroke;
import java.awt.Shape;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Stroking of degenerate closed subpaths, which the renderer of OpenJDK 6 cannot do by itself.
 * <p>
 * OpenJDK 6 의 렌더러가 스스로 하지 못하는, 퇴화한 닫힌 부분 경로의 획 만들기.
 */
public class SafeStrokeTest {
    /**
     * Creates the suite.
     * <p>
     * 스위트를 만든다.
     */
    public SafeStrokeTest() {
    }

    /**
     * A move followed by a close paints a dot with round caps and nothing with butt caps.
     * <p>
     * 이동 뒤 닫기는 둥근 끝이면 점을 찍고 평평한 끝이면 아무것도 찍지 않는다.
     */
    public void testMoveAndClose() {
        Path2D.Float p = new Path2D.Float();
        p.moveTo(20, 50);
        p.closePath();
        Rectangle2D round = SafeStroke.outline(new BasicStroke(12f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_MITER), p).getBounds2D();
        Check.isTrue(Math.abs(round.getWidth() - 12) < 1 && Math.abs(round.getHeight() - 12) < 1, "the dot has the stroke width: " + round);
        Check.isTrue(round.contains(20, 50), "the dot is at the point");
        Shape butt = SafeStroke.outline(new BasicStroke(12f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER), p);
        Check.isTrue(butt.getBounds2D().isEmpty(), "butt caps paint nothing: " + butt.getBounds2D());
    }

    /**
     * Zero-length segments before a close, and a segment after an empty close, do not fail.
     * <p>
     * 닫기 앞의 길이 0 선분, 빈 닫기 뒤의 선분은 실패하지 않는다.
     */
    public void testZeroLengthAndFollowingSegments() {
        BasicStroke stroke = new BasicStroke(4f, BasicStroke.CAP_SQUARE, BasicStroke.JOIN_ROUND);
        Path2D.Float zero = new Path2D.Float();
        zero.moveTo(10, 10);
        zero.lineTo(10, 10);
        zero.quadTo(10, 10, 10, 10);
        zero.closePath();
        SafeStroke.outline(stroke, zero);
        Path2D.Float then = new Path2D.Float();
        then.moveTo(10, 10);
        then.closePath();
        then.lineTo(30, 10);
        Rectangle2D b = SafeStroke.outline(stroke, then).getBounds2D();
        Check.isTrue(b.getMaxX() > 31 && b.getMinX() < 9, "the following line is stroked: " + b);
    }

    /**
     * Zero-length lines and dashes keep their round or square caps.
     * <p>
     * 길이 0 인 선과 점선은 둥근 끝이나 사각 끝 모양을 유지한다.
     */
    public void testZeroLengthCaps() {
        Path2D.Float point = new Path2D.Float();
        point.moveTo(20, 20);
        point.lineTo(20, 20);
        // 두 끝 모양은 선 굵기 크기의 점을 남긴다.
        for (int cap : new int[] { BasicStroke.CAP_ROUND, BasicStroke.CAP_SQUARE }) {
            Rectangle2D b = SafeStroke.outline(new BasicStroke(12f, cap, BasicStroke.JOIN_MITER), point).getBounds2D();
            Check.isTrue(Math.abs(b.getWidth() - 12) < 1 && Math.abs(b.getHeight() - 12) < 1, "cap " + cap + " paints a mark: " + b);
        }
        Path2D.Float line = new Path2D.Float();
        line.moveTo(10, 40);
        line.lineTo(70, 40);
        BasicStroke dotted = new BasicStroke(8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_MITER, 4f, new float[] { 0f, 14f }, 0f);
        Shape dots = SafeStroke.outline(dotted, line);
        Check.isTrue(dots.contains(10, 40) && dots.contains(24, 40), "a dot at each dash start: " + dots.getBounds2D());
        Check.isFalse(dots.contains(17, 40), "gaps between the dots");
    }

    /**
     * The fallback itself keeps the closing segments of subpaths that have a length.
     * <p>
     * 대체 경로는 길이가 있는 부분 경로의 닫기를 유지한다.
     */
    public void testFallbackKeepsRealCloses() {
        Path2D.Float triangle = new Path2D.Float();
        triangle.moveTo(0, 0);
        triangle.lineTo(20, 0);
        triangle.lineTo(20, 20);
        triangle.closePath();
        BasicStroke stroke = new BasicStroke(2f);
        Shape direct = stroke.createStrokedShape(triangle);
        Shape fallback = SafeStroke.repaired(stroke, triangle, false);
        Check.equal(direct.getBounds2D().toString(), fallback.getBounds2D().toString(), "the same outline");
        Check.isTrue(fallback.intersects(9, 9, 2, 2), "the closing diagonal is stroked");
    }
}
