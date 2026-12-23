package org.duckdns.hjow.swingwebpanel.media.image.svg;

import java.awt.BasicStroke;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.layout.SafeStroke;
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
                visit(root, null);
            }
        } catch (NoninvertibleTransformException e) {
            // 역변환할 수 없는 좌표계에는 그려지는 영역이 없다.
        } catch (SvgRenderer.Abort failure) {
            throw failure.media;
        }
        return matches;
    }

    /** Visits only children that contribute to the rendered geometry. / 렌더링 기하에 참여하는 자식만 순회한다. */
    private void visit(SvgElement element, Area inheritedClip) throws MediaException {
        renderer.tick();
        SvgStyle style = renderer.resolveLocalStyle(element);
        if (!element.isSvg() || !style.displayed() || !renderer.conditionsPass(element)) {
            return;
        }
        Area clip = effectiveClip(element, style, inheritedClip);
        if (clip != null && clip.isEmpty()) {
            return;
        }
        if (element.is("svg") || element.is("g") || element.is("a") || element.is("switch")) {
            boolean conditional = element.is("switch");
            for (SvgElement child : element.children) { // switch는 조건을 통과한 첫 그래픽만 그린다.
                if (conditional && (!child.isSvg() || !SvgRenderer.isGraphicalName(child.name) || !renderer.conditionsPass(child))) {
                    continue;
                }
                visit(child, clip);
                if (conditional) {
                    break;
                }
            }
        } else {
            Area region = region(element, style);
            if (!region.isEmpty()) {
                AffineTransform transform = matrix(element);
                if (transform != null) {
                    region.transform(transform);
                    if (clip != null) {
                        region.intersect(clip);
                    }
                    if (contains(region)) {
                        matches.add(element);
                    }
                }
            }
        }
    }

    /** Maps an element's local coordinates into the query root's coordinates. / 요소의 로컬 좌표를 질의 루트 좌표계에 대응시킨다. */
    private AffineTransform matrix(SvgElement element) throws MediaException {
        AffineTransform transform = renderer.viewportTransform(element, 0, 0, true);
        if (transform != null) {
            transform.preConcatenate(toQueryRoot);
        }
        return transform;
    }

    /** Intersects the inherited clip with the element's clip path in query coordinates. / 질의 좌표계에서 상속한 클립과 요소의 클립 경로를 교차시킨다. */
    private Area effectiveClip(SvgElement element, SvgStyle style, Area inherited) throws MediaException {
        SvgElement clip = renderer.lookup(style.urlProperty("clip-path"));
        if (clip == null || !clip.is("clipPath")) {
            return inherited;
        }
        Area region = SvgMasks.clipGeometry(renderer, clip, element, style, 0);
        AffineTransform transform = matrix(element);
        if (transform == null) {
            return new Area();
        }
        region.transform(transform);
        if (inherited != null) {
            region.intersect(inherited);
        }
        return region;
    }

    /** Builds the local shape selected by the SVG pointer-events value. / SVG pointer-events 값이 선택한 로컬 도형을 만든다. */
    private Area region(SvgElement element, SvgStyle style) {
        if (element.is("use")) {
            return instance(element, style);
        }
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
        } else if (element.is("image") || element.is("foreignObject")) {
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
                result.add(new Area(SafeStroke.outline(pen, shape)));
            }
        }
        return result;
    }

    /** Resolves the replaced subtree with style inherited from its use element. / use 요소에서 스타일을 상속받는 참조 하위 트리를 구한다. */
    private Area instance(SvgElement use, SvgStyle style) {
        SvgElement referenced = renderer.lookup(use.href());
        if (referenced == null || renderer.active.size() >= SvgRenderer.MAX_REFERENCE_DEPTH || !renderer.active.add(referenced)) {
            return new Area();
        }
        try {
            Area content = instanceChild(referenced, style, use);
            content.transform(AffineTransform.getTranslateInstance(SvgRenderer.lengthAttr(use, "x", style, 0, 0),
                    SvgRenderer.lengthAttr(use, "y", style, 0, 1)));
            return content;
        } finally {
            renderer.active.remove(referenced);
        }
    }

    /** Collects a referenced element's region with its own transforms. / 참조 요소의 자체 변환을 포함한 영역을 모은다. */
    private Area instanceChild(SvgElement element, SvgStyle parent, SvgElement use) {
        renderer.tick();
        Area result = new Area();
        SvgStyle style = new SvgStyle(parent, element, renderer.vpW, renderer.vpH);
        if (!element.isSvg() || !style.displayed() || !renderer.conditionsPass(element)) {
            return result;
        }
        AffineTransform transform = renderer.transformOf(element, style);
        if (transform == null) {
            return result;
        }
        if (element.is("svg") || element.is("symbol")) {
            result = instanceViewport(element, style, use);
        } else if (element.is("g") || element.is("a") || element.is("switch")) {
            result = instanceChildren(element, style);
        } else {
            result = region(element, style);
        }
        SvgElement clip = renderer.lookup(style.urlProperty("clip-path"));
        if (clip != null && clip.is("clipPath")) {
            result.intersect(SvgMasks.clipGeometry(renderer, clip, element, style, 0));
        }
        result.transform(transform);
        return result;
    }

    /** Uses the viewport dimensions and clipping of a referenced SVG or symbol. / 참조 SVG 또는 symbol의 뷰포트 치수와 클립을 사용한다. */
    private Area instanceViewport(SvgElement element, SvgStyle style, SvgElement use) {
        double x = SvgRenderer.lengthAttr(element, "x", style, 0, 0);
        double y = SvgRenderer.lengthAttr(element, "y", style, 0, 1);
        double w = SvgRenderer.lengthAttr(element, "width", style, renderer.vpW, 0);
        double h = SvgRenderer.lengthAttr(element, "height", style, renderer.vpH, 1);
        if (use != null) {
            w = SvgRenderer.lengthAttr(use, "width", style.parent, w, 0);
            h = SvgRenderer.lengthAttr(use, "height", style.parent, h, 1);
        }
        if (!(w > 0) || !(h > 0)) {
            return new Area();
        }
        double previousWidth = renderer.vpW;
        double previousHeight = renderer.vpH;
        double[] view = SvgImage.parseViewBoxValues(element.attr("viewBox"));
        renderer.vpW = view == null ? w : view[2];
        renderer.vpH = view == null ? h : view[3];
        Area result;
        try {
            result = instanceChildren(element, style);
        } finally {
            renderer.vpW = previousWidth;
            renderer.vpH = previousHeight;
        }
        AffineTransform transform = AffineTransform.getTranslateInstance(x, y);
        if (view != null) {
            transform.concatenate(SvgRenderer.viewBoxTransform(view[0], view[1], view[2], view[3],
                    element.attr("preserveAspectRatio"), w, h));
        }
        result.transform(transform);
        String overflow = style.keyword("overflow");
        if (!"visible".equals(overflow) && !"auto".equals(overflow)) {
            result.intersect(new Area(new Rectangle2D.Double(x, y, w, h)));
        }
        return result;
    }

    /** Combines the referenced container's painted children. / 참조 컨테이너에서 그려지는 자식을 합친다. */
    private Area instanceChildren(SvgElement element, SvgStyle style) {
        Area result = new Area();
        boolean conditional = element.is("switch");
        for (SvgElement child : element.children) { // switch는 조건을 통과한 첫 그래픽의 영역만 포함한다.
            if (conditional && (!child.isSvg() || !SvgRenderer.isGraphicalName(child.name) || !renderer.conditionsPass(child))) {
                continue;
            }
            result.add(instanceChild(child, style, null));
            if (conditional) {
                break;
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
