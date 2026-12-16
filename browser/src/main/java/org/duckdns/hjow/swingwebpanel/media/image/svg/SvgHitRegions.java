package org.duckdns.hjow.swingwebpanel.media.image.svg;

import java.awt.BasicStroke;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Evaluates SVG rectangle queries against the renderer's hit-sensitive regions. / 렌더러의 히트 감응 영역으로 SVG 사각형 질의를 평가한다. */
final class SvgHitRegions {
    /** SVG renderer supplying local style, geometry and transforms. / 로컬 스타일·기하·좌표 변환을 제공하는 SVG 렌더러. */
    private final SvgRenderer renderer;
    /** Rectangle in the reference SVG root's user space. / 기준 SVG 루트의 사용자 좌표계에 있는 사각형. */
    private final Rectangle2D rectangle;
    /** Whether every point of the region must be inside the rectangle. / 영역의 모든 점이 사각형 안에 있어야 하는지 여부. */
    private final boolean enclosure;
    /** Conversion from the outer viewport to the query root's coordinates. / 바깥 뷰포트에서 질의 루트 좌표계로의 변환. */
    private AffineTransform toQueryRoot;
    /** Matches in document order. / 문서 순서의 일치 항목. */
    private final List<SvgElement> matches = new ArrayList<SvgElement>();

    /** Prepares the fixed rectangle and operation for one traversal. / 한 순회에 사용할 고정 사각형과 연산을 준비한다. */
    SvgHitRegions(SvgRenderer renderer, Rectangle2D rectangle, boolean enclosure) {
        this.renderer = renderer;
        this.rectangle = rectangle;
        this.enclosure = enclosure;
    }

    /** Returns matching rendered descendants in document order. / 일치하는 렌더링 자손을 문서 순서로 반환한다. */
    List<SvgElement> descendants(SvgElement root) throws MediaException {
        double bounds = rectangle.getMinX() + rectangle.getMinY() + rectangle.getMaxX() + rectangle.getMaxY();
        if (rectangle.isEmpty() || Double.isNaN(bounds) || Double.isInfinite(bounds)) {
            return matches;
        }
        try {
            AffineTransform rootMatrix = renderer.viewportTransform(root, 0, 0, true);
            if (rootMatrix != null) {
                toQueryRoot = rootMatrix.createInverse();
                visit(root);
            }
        } catch (NoninvertibleTransformException e) {
            // 역변환할 수 없는 좌표계에는 그려지는 영역이 없다.
        } catch (SvgRenderer.Abort failure) {
            throw failure.media;
        }
        return matches;
    }

    /** Visits only children that contribute to the rendered geometry. / 렌더링 기하에 참여하는 자식만 순회한다. */
    private void visit(SvgElement element) throws MediaException {
        renderer.tick();
        SvgStyle style = renderer.resolveLocalStyle(element);
        if (!element.isSvg() || !style.displayed() || !renderer.conditionsPass(element)) {
            return;
        }
        if (element.is("svg") || element.is("g") || element.is("a") || element.is("switch")) {
            boolean conditional = element.is("switch");
            for (SvgElement child : element.children) { // switch는 조건을 통과한 첫 그래픽만 그린다.
                if (conditional && (!child.isSvg() || !SvgRenderer.isGraphicalName(child.name) || !renderer.conditionsPass(child))) {
                    continue;
                }
                visit(child);
                if (conditional) {
                    break;
                }
            }
        } else {
            Area region = region(element, style);
            if (!region.isEmpty()) {
                AffineTransform transform = renderer.viewportTransform(element, 0, 0, true);
                if (transform != null) {
                    transform.preConcatenate(toQueryRoot);
                    region.transform(transform);
                    if (contains(region)) {
                        matches.add(element);
                    }
                }
            }
        }
    }

    /** Builds the local shape selected by the SVG pointer-events value. / SVG pointer-events 값이 선택한 로컬 도형을 만든다. */
    private Area region(SvgElement element, SvgStyle style) {
        Area result = new Area();
        String events = style.keyword("pointer-events");
        if (events == null || "auto".equals(events)) {
            events = "visiblepainted";
        }
        if ("none".equals(events) || (events.startsWith("visible") && !style.visible())) {
            return result;
        }
        Shape shape = element.is("path") ? renderer.pathOf(element, style).shape : renderer.basicShape(element, style);
        if (element.is("text")) {
            shape = SvgText.clipShape(renderer, element, style);
        } else if (element.is("image") || element.is("foreignObject") || element.is("use")) {
            shape = SvgBounds.bbox(renderer, element, style);
        }
        if (shape == null) {
            return result;
        }
        if ("bounding-box".equals(events)) {
            Rectangle2D box = SvgBounds.shapeBounds(shape);
            return box == null ? result : new Area(box);
        }
        boolean painted = events.endsWith("painted");
        boolean fill = painted ? style.paint("fill").kind != SvgPaint.NONE : !events.endsWith("stroke");
        boolean stroke = painted ? style.paint("stroke").kind != SvgPaint.NONE : !events.endsWith("fill");
        if (fill) {
            if ("evenodd".equals(style.keyword("fill-rule"))) {
                java.awt.geom.Path2D.Double evenOdd = new java.awt.geom.Path2D.Double(java.awt.geom.Path2D.WIND_EVEN_ODD);
                evenOdd.append(shape, false);
                shape = evenOdd;
            }
            result.add(new Area(shape));
        }
        if (stroke) {
            BasicStroke pen = renderer.strokeOf(style);
            if (pen != null) {
                result.add(new Area(pen.createStrokedShape(shape)));
            }
        }
        return result;
    }

    /** Tests partial intersection or complete enclosure of a nonempty shape. / 비어 있지 않은 도형의 일부 교차 또는 전체 포함을 검사한다. */
    private boolean contains(Area region) {
        if (region.isEmpty()) {
            return false;
        }
        if (enclosure) {
            region.subtract(new Area(rectangle));
            return region.isEmpty();
        }
        region.intersect(new Area(rectangle));
        return !region.isEmpty();
    }
}
