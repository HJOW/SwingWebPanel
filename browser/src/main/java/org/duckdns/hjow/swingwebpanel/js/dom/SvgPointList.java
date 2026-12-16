package org.duckdns.hjow.swingwebpanel.js.dom;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.dom.DomPoint;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.media.image.svg.SvgImage;

/** Reflects the points of SVG polygons and polylines as live DOMPoint values. / SVG 다각형과 꺾은선의 점을 실시간 DOMPoint 값으로 반영한다. */
final class SvgPointList extends SvgReflectedList<DomPoint> {
    /** The SVG shapes exposing the SVGAnimatedPoints mixin. / SVGAnimatedPoints 믹스인을 노출하는 SVG 도형. */
    private static final String[] SHAPES = {"polygon", "polyline"};

    /** Binds an editable or animated points list to its shape. / 쓰기 가능 또는 애니메이션 점 목록을 도형에 연결한다. */
    SvgPointList(Element element, boolean readOnly) {
        super(element, "points", readOnly, DomPoint.class);
    }

    /** Installs SVGPointList and the two SVGAnimatedPoints views. / SVGPointList 및 두 SVGAnimatedPoints 뷰를 설치한다. */
    static void install(DomBridge bridge) {
        bridge.addClassifier(new DomBridge.Classifier() {
            /** Classifies a native point list. / 네이티브 점 목록을 분류한다. */
            public String classify(Object target) {
                return target instanceof SvgPointList ? "SVGPointList" : null;
            }
        });
        SvgReflectedList.install(bridge, "SVGPointList", SvgPointList.class);
        for (String tag : SHAPES) { // 다각형 및 꺾은선에 점 목록과 읽기 전용 뷰를 등록한다.
            JsObject prototype = bridge.getInterface(SvgDomBindings.elementInterface(tag)).getPrototype();
            bind(bridge, prototype, tag, "points", false);
            bind(bridge, prototype, tag, "animatedPoints", true);
        }
    }

    /** Binds one stable list accessor to a shape prototype. / 도형 프로토타입에 동일성을 유지하는 목록 접근자를 연결한다. */
    private static void bind(DomBridge bridge, JsObject prototype, String tag, String name, final boolean readOnly) {
        SvgElementReflections.install(bridge, prototype, name, new SvgElementReflections.Reflector() {
            /** Creates a live view of the points attribute. / points 속성의 실시간 뷰를 만든다. */
            Object make(Element element) {
                return new SvgPointList(element, readOnly);
            }
        }, tag);
    }

    /** Parses complete SVG point coordinate pairs. / SVG 점의 완전한 좌표 쌍을 해석한다. */
    List<DomPoint> parse(String raw) {
        List<DomPoint> values = new ArrayList<DomPoint>();
        double[] coordinates = SvgImage.parseNumberValues(raw);
        if (coordinates != null) {
            for (int i = 1; i < coordinates.length; i += 2) { // SVG 도형처럼 완전한 좌표 쌍만 사용한다.
                values.add(new Point(coordinates[i - 1], coordinates[i]));
            }
        }
        return values;
    }

    /** Applies a sampled point while preserving the exposed point object. / 노출한 점 객체를 유지하면서 표본 좌표를 적용한다. */
    void update(DomPoint item, DomPoint sample) {
        ((Point) item).sampleFrom(sample);
    }

    /** Serializes the x and y components. / x 및 y 성분을 직렬화한다. */
    String spelling(DomPoint point) {
        return Ops.toString(Js.num(point.getX())) + "," + Ops.toString(Js.num(point.getY()));
    }

    /** Attaches an SVG point or copies a DOM point to represent the list item. / SVG 점을 연결하거나 DOM 점을 복사해 목록 항목을 나타낸다. */
    DomPoint attach(DomPoint point) {
        double x = point.getX();
        double y = point.getY();
        validate(x);
        validate(y);
        Point value = point instanceof Point && ((Point) point).list == null ? (Point) point : new Point(x, y);
        value.list = this;
        return value;
    }

    /** Detaches a point while retaining its coordinates. / 좌표를 보존하며 점을 분리한다. */
    void detach(DomPoint point) {
        ((Point) point).list = null;
    }

    /** Checks the finite SVG coordinate grammar. / 유한 SVG 좌표 문법을 확인한다. */
    private static void validate(double value) {
        if (Double.isInfinite(value) || Double.isNaN(value)) {
            throw JsException.typeError("An SVG point coordinate must be finite");
        }
    }

    /** A DOM point with optional live membership of an SVG point list. / SVG 점 목록에 선택적으로 실시간 연결되는 DOM 점. */
    static final class Point extends DomPoint {
        /** Owning SVG point list, or null after detachment. / 소유 SVG 점 목록. 분리되면 null. */
        private SvgPointList list;

        /** Creates a detached 2D point. / 분리 2D 점을 만든다. */
        Point(double x, double y) {
            super(x, y, 0, 1);
        }

        /** Sets sampled coordinates without writing an attribute. / 속성에 쓰지 않고 표본 좌표를 저장한다. */
        void sampleFrom(DomPoint sample) {
            super.setX(sample.getX());
            super.setY(sample.getY());
        }

        /** Reads the current x coordinate. / 현재 x 좌표를 읽는다. */
        public double getX() {
            sync();
            return super.getX();
        }

        /** Reads the current y coordinate. / 현재 y 좌표를 읽는다. */
        public double getY() {
            sync();
            return super.getY();
        }

        /** Sets and reflects the x coordinate. / x 좌표를 설정하고 반영한다. */
        public void setX(double value) {
            prepare();
            validate(value);
            super.setX(value);
            if (list != null) {
                list.write();
            }
        }

        /** Sets and reflects the y coordinate. / y 좌표를 설정하고 반영한다. */
        public void setY(double value) {
            prepare();
            validate(value);
            super.setY(value);
            if (list != null) {
                list.write();
            }
        }

        /** Sets the DOM point's non-reflected z coordinate. / DOM 점의 반영하지 않는 z 좌표를 설정한다. */
        public void setZ(double value) {
            prepare();
            super.setZ(value);
        }

        /** Sets the DOM point's non-reflected w coordinate. / DOM 점의 반영하지 않는 w 좌표를 설정한다. */
        public void setW(double value) {
            prepare();
            super.setW(value);
        }

        /** Detects detachment after a direct XML change. / XML 직접 변경 뒤 분리 여부를 감지한다. */
        private void sync() {
            if (list != null) {
                list.refresh();
            }
        }

        /** Synchronizes ownership and checks that changes are allowed. / 소유 목록을 동기화하고 변경을 허용하는지 확인한다. */
        private void prepare() {
            sync();
            if (list != null) {
                list.requireWritable();
            }
        }
    }
}
