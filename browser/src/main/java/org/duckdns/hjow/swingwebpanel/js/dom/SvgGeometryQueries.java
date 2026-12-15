package org.duckdns.hjow.swingwebpanel.js.dom;

import java.awt.Shape;
import java.awt.geom.PathIterator;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.DomPoint;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.svg.SvgImage;

/** Exposes SVG geometry queries using the same outlines as painting. / 그리기와 같은 윤곽을 사용하는 SVG 기하 질의를 공개한다. */
final class SvgGeometryQueries {
    /** Elements inheriting SVGGeometryElement in SVG 2. / SVG 2에서 SVGGeometryElement를 상속하는 요소. */
    private static final String[] SHAPES = {"path", "rect", "circle", "ellipse", "line", "polyline", "polygon"};
    /** Flattening tolerance in local SVG user units. / 로컬 SVG 사용자 단위의 평탄화 허용 오차. */
    private static final double TOLERANCE = 0.01;
    /** DOM bridge for conversion of geometry objects and errors. / 기하 객체·오류를 변환하는 DOM 브리지. */
    private final DomBridge bridge;

    /** Binds this geometry installer to a realm. / 기하 설치기를 렐름에 연결한다. */
    SvgGeometryQueries(DomBridge bridge) {
        this.bridge = bridge;
    }

    /** Installs the SVGGeometryElement operations and the pathLength property. / SVGGeometryElement 연산과 pathLength 프로퍼티를 설치한다. */
    void install() {
        JsObject prototype = bridge.getInterface("SVGGeometryElement").getPrototype();
        SvgElementReflections.install(bridge, prototype, "pathLength", new SvgElementReflections.Reflector() {
            /** Reflects the path calibration attribute. / 경로 길이 보정 속성을 반영한다. */
            Object make(Element owner) {
                return new SvgAnimatedScalar(owner, "pathLength", SvgAnimatedScalar.Kind.NUMBER, "0", -1, null);
            }
        }, SHAPES);
        method(prototype, "getTotalLength", 0, new Query(false) {
            /** Returns the total length in user units. / 총 길이를 사용자 단위로 반환한다. */
            JsValue run(Shape shape, JsValue[] args) {
                return Js.num(trace(shape, Double.POSITIVE_INFINITY).length);
            }
        });
        method(prototype, "getPointAtLength", 1, new Query(false) {
            /** Returns the point at the clamped local distance. / 제한한 로컬 거리의 점을 반환한다. */
            JsValue run(Shape shape, JsValue[] args) {
                float distance = SvgAnimatedScalar.finiteFloat(Js.arg(args, 0));
                if (shape == null || shape.getPathIterator(null).isDone()) {
                    throw DomException.invalidState("The SVG element has no path geometry");
                }
                PathPoint point = trace(shape, Math.max(0, distance));
                return bridge.toJs(new DomPoint(point.x, point.y, 0, 1));
            }
        });
        method(prototype, "isPointInFill", 0, new Contains(false));
        method(prototype, "isPointInStroke", 0, new Contains(true));
    }

    /** Publishes a native method with its WebIDL length. / WebIDL 인수 길이에 맞춰 네이티브 메서드를 공개한다. */
    private void method(JsObject prototype, String name, int length, Query query) {
        prototype.defineData(name, bridge.getRealm().newFunction(name, length, query), true, true, true);
    }

    /** Runs a single shape query after checking the receiver. / 수신자를 확인한 뒤 도형 질의 하나를 실행한다. */
    private abstract class Query implements NativeFunction.Call {
        /** Whether this operation needs the stroked outline. / 이 연산이 선으로 그린 윤곽을 필요로 하는지 여부. */
        private final boolean stroke;

        /** Chooses the kind of outline to query. / 조회할 윤곽 종류를 선택한다. */
        Query(boolean stroke) {
            this.stroke = stroke;
        }

        /** Resolves the renderer's outline in local coordinates. / 렌더러의 로컬 좌표 윤곽을 구한다. */
        public JsValue call(JsRealm realm, JsValue receiver, JsValue[] args) {
            Element owner = SvgElementReflections.require(receiver, SHAPES);
            try {
                return run(SvgImage.geometryOf(owner, stroke), args);
            } catch (DomException failure) {
                throw bridge.domError(failure);
            } catch (MediaException failure) {
                throw bridge.domError(DomException.invalidState(failure.getMessage()));
            }
        }

        /** Evaluates the method on the supplied outline. / 주어진 윤곽에 메서드를 계산한다. */
        abstract JsValue run(Shape shape, JsValue[] args);
    }

    /** Implements tests of a local point against the fill or stroke. / 로컬 점이 채움 또는 선에 닿는지 검사한다. */
    private final class Contains extends Query {
        /** Chooses fill or stroke geometry. / 채움 또는 선 기하를 선택한다. */
        Contains(boolean stroke) {
            super(stroke);
        }

        /** Converts the optional point dictionary and tests it against the outline. / 선택 점 사전을 변환하고 윤곽에 대해 검증한다. */
        JsValue run(Shape shape, JsValue[] args) {
            JsValue arg = Js.arg(args, 0);
            if (!(arg instanceof JsObject) && !arg.isNullOrUndefined()) {
                throw JsException.typeError("A DOMPointInit dictionary is required");
            }
            double x = coordinate(arg, "x");
            double y = coordinate(arg, "y");
            return Js.bool(shape != null && shape.contains(x, y));
        }
    }

    /** Reads an optional DOMPointInit x or y component. / 선택 DOMPointInit의 x 또는 y 성분을 읽는다. */
    private static double coordinate(JsValue point, String name) {
        JsValue value = point instanceof JsObject ? ((JsObject) point).get(name) : Js.UNDEFINED;
        return value.isUndefined() ? 0 : Ops.toNumber(value);
    }

    /** Walks the flattened outline, excluding moves between independent subpaths. / 서로 다른 하위 경로 사이의 이동을 제외하고 평탄화한 윤곽을 순회한다. */
    private static PathPoint trace(Shape shape, double distance) {
        PathPoint point = new PathPoint();
        if (shape == null) {
            return point;
        }
        PathIterator iterator = shape.getPathIterator(null, TOLERANCE);
        double[] coordinates = new double[6];
        double startX = 0;
        double startY = 0;
        double lastDrawX = 0;
        double lastDrawY = 0;
        boolean first = true;
        while (!iterator.isDone()) { // 직선과 닫는 선만 길이에 더하고 move는 다음 하위 경로의 시작점을 고른다.
            int kind = iterator.currentSegment(coordinates);
            if (kind == PathIterator.SEG_MOVETO) {
                startX = point.x = coordinates[0];
                startY = point.y = coordinates[1];
                if (first) {
                    lastDrawX = startX;
                    lastDrawY = startY;
                    first = false;
                }
            } else {
                double x = kind == PathIterator.SEG_CLOSE ? startX : coordinates[0];
                double y = kind == PathIterator.SEG_CLOSE ? startY : coordinates[1];
                double segment = Math.hypot(x - point.x, y - point.y);
                if (segment > 0 && distance <= point.length + segment) {
                    double fraction = (distance - point.length) / segment;
                    point.x += (x - point.x) * fraction;
                    point.y += (y - point.y) * fraction;
                    return point;
                }
                point.length += segment;
                point.x = x;
                point.y = y;
                lastDrawX = x;
                lastDrawY = y;
            }
            iterator.next();
        }
        point.x = lastDrawX;
        point.y = lastDrawY;
        return point;
    }

    /** One result of walking a flattened SVG path. / 평탄화한 SVG 경로 순회의 결과 하나. */
    private static final class PathPoint {
        /** Local x coordinate. / 로컬 x 좌표. */
        double x;
        /** Local y coordinate. / 로컬 y 좌표. */
        double y;
        /** Distance measured through complete segments. / 끝까지 순회한 선분의 누적 거리. */
        double length;
    }
}
