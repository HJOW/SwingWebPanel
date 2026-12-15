package org.duckdns.hjow.swingwebpanel.js.dom;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.DomPoint;
import org.duckdns.hjow.swingwebpanel.dom.DomRect;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.host.HostEnvironment;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.svg.SvgImage;
import org.duckdns.hjow.swingwebpanel.media.image.svg.SvgTextMetric;

/** SVGTextContentElement measurement methods backed by the glyph renderer. / 글리프 렌더러를 사용하는 SVGTextContentElement 측정 메서드. */
final class SvgTextQueries {
    /** Native text content elements that inherit the measurement methods. / 측정 메서드를 상속하는 네이티브 텍스트 콘텐츠 요소. */
    private static final String[] CONTENT = {"text", "tspan", "textPath", "tref", "altGlyph"};
    /** Native elements inheriting the positioning members. / 위치 멤버를 상속하는 네이티브 요소. */
    private static final String[] POSITIONED = {"text", "tspan", "tref", "altGlyph"};
    /** DOM bridge of the owning realm. / 소유 렐름의 DOM 브리지. */
    private final DomBridge bridge;

    /** Associates the text queries with one realm. / 텍스트 질의를 렐름 하나와 연결한다. */
    SvgTextQueries(DomBridge bridge) {
        this.bridge = bridge;
    }

    /** Installs the measurement, live length and rotation value APIs. / 측정과 실시간 길이 및 회전 값 API를 설치한다. */
    void install(final HostEnvironment environment) {
        SvgLengthList.install(bridge, environment, POSITIONED);
        JsObject p = bridge.getInterface("SVGTextContentElement").getPrototype();
        SvgElementReflections.install(bridge, p, "textLength", new SvgElementReflections.Reflector() {
            /** Creates a live text-length reflector with a computed default. / 계산 기본값을 갖는 실시간 텍스트 길이 반영을 만든다. */
            Object make(Element owner) {
                return new SvgAnimatedLength(owner, "textLength", environment, "0");
            }
        }, CONTENT);
        SvgElementReflections.install(bridge, bridge.getInterface("SVGTextPositioningElement").getPrototype(), "rotate",
                new SvgElementReflections.Reflector() {
                    /** Creates the reflected rotation value list. / 반영 회전 값 목록을 만든다. */
                    Object make(Element owner) {
                        return new SvgAnimatedNumbers(owner, "rotate");
                    }
                }, POSITIONED);
        method(p, "getNumberOfChars", 0, new Query(0) {
            /** Returns the addressable character count. / 주소 가능한 문자 수를 반환한다. */
            JsValue run(List<SvgTextMetric> metrics, JsValue[] arguments) {
                return Js.num(metrics.size());
            }
        });
        method(p, "getComputedTextLength", 0, new Query(0) {
            /** Sums the rendered typographic advances. / 렌더링한 글자의 진행 너비를 합한다. */
            JsValue run(List<SvgTextMetric> metrics, JsValue[] arguments) {
                return Js.num(length(metrics, 0, metrics.size()));
            }
        });
        method(p, "getSubStringLength", 2, new Query(2) {
            /** Measures the selected character range. / 선택 문자 범위를 측정한다. */
            JsValue run(List<SvgTextMetric> metrics, JsValue[] arguments) {
                int start = index(metrics, arguments[0]);
                int end = (int) Math.min(metrics.size(), start + Ops.toUint32(arguments[1]));
                return Js.num(length(metrics, start, end));
            }
        });
        method(p, "getStartPositionOfChar", 1, new CharacterQuery(0));
        method(p, "getEndPositionOfChar", 1, new CharacterQuery(1));
        method(p, "getExtentOfChar", 1, new CharacterQuery(2));
        method(p, "getRotationOfChar", 1, new CharacterQuery(3));
        method(p, "selectSubString", 2, new Query(2) {
            /** Selects the source DOM range corresponding to rendered UTF-16 units. / 렌더링한 UTF-16 단위에 해당하는 원본 DOM 범위를 선택한다. */
            JsValue run(List<SvgTextMetric> metrics, JsValue[] arguments) {
                int start = index(metrics, arguments[0]);
                double count = Ops.toNumber(arguments[1]);
                if (count < 0) {
                    throw DomException.indexSize("SVG text character count must be nonnegative");
                }
                int end = (int) Math.min(metrics.size(), start + Ops.toUint32(Js.num(count)));
                SvgTextMetric anchor = metrics.get(start);
                if (anchor.source != null && anchor.source.isConnected()) {
                    if (end == start) { // 길이 0은 시작 문자 앞에 접힌 선택을 만든다.
                        anchor.source.getOwnerDocument().getSelection().collapse(anchor.source, anchor.sourceOffset);
                    } else {
                        SvgTextMetric focus = metrics.get(end - 1);
                        anchor.source.getOwnerDocument().getSelection().setBaseAndExtent(anchor.source, anchor.sourceOffset,
                                focus.source, focus.sourceOffset + 1);
                    }
                }
                return Js.UNDEFINED;
            }
        });
        method(p, "getCharNumAtPosition", 0, new Query(0) {
            /** Finds the last character cell under a local point. / 로컬 점을 덮은 마지막 문자 셀을 찾는다. */
            JsValue run(List<SvgTextMetric> metrics, JsValue[] arguments) {
                JsValue point = Js.arg(arguments, 0);
                if (!(point instanceof JsObject) && !point.isNullOrUndefined()) {
                    throw JsException.typeError("A DOMPointInit dictionary is required");
                }
                double x = coordinate(point, "x");
                double y = coordinate(point, "y");
                for (int i = metrics.size() - 1; i >= 0; i--) { // 겹친 문자 셀은 나중에 그린 항목부터 살핀다.
                    if (metrics.get(i).leading && metrics.get(i).bounds.contains(x, y)) {
                        return Js.num(i);
                    }
                }
                return Js.num(-1);
            }
        });
    }

    /** Computes the fallback length of an uncalibrated text element. / 보정 속성이 없는 텍스트 요소의 기본 길이를 계산한다. */
    static double measuredLength(Element owner) throws MediaException {
        List<SvgTextMetric> metrics = SvgImage.textMetricsOf(owner);
        return length(metrics, 0, metrics.size());
    }

    /** Publishes a checked native text method. / 검증한 네이티브 텍스트 메서드를 공개한다. */
    private void method(JsObject prototype, String name, int arity, Query query) {
        prototype.defineData(name, bridge.getRealm().newFunction(name, arity, query), true, true, true);
    }

    /** Sums a contiguous set of the measured character advances. / 연속한 문자 범위의 측정 진행 너비를 합한다. */
    private static double length(List<SvgTextMetric> metrics, int start, int end) {
        double advance = 0;
        for (int i = start; i < end; i++) { // 문자마다 글리프 진행 거리와 해당 간격을 더한다.
            SvgTextMetric metric = metrics.get(i);
            advance += metric.advance + (i + 1 < end ? metric.gapAfter : 0);
        }
        return advance;
    }

    /** Converts one addressable character index. / 주소 가능한 문자 인덱스 하나를 변환한다. */
    private static int index(List<SvgTextMetric> metrics, JsValue value) {
        long ordinal = Ops.toUint32(value);
        if (ordinal >= metrics.size()) {
            throw DomException.indexSize("SVG text character index is out of range");
        }
        return (int) ordinal;
    }

    /** Gets a coordinate of a DOMPointInit dictionary. / DOMPointInit 사전에서 좌표 하나를 구한다. */
    private static double coordinate(JsValue point, String name) {
        JsValue value = point instanceof JsObject ? ((JsObject) point).get(name) : Js.UNDEFINED;
        return value.isUndefined() ? 0 : Ops.toNumber(value);
    }

    /** Adapts one DOM method to the SVG character layout. / DOM 메서드 하나를 SVG 문자 배치에 연결한다. */
    private abstract class Query implements NativeFunction.Call {
        /** Minimum number of WebIDL arguments. / WebIDL 최소 인수 수. */
        private final int required;

        /** Declares the required argument count. / 필수 인수 수를 지정한다. */
        Query(int required) {
            this.required = required;
        }

        /** Validates the receiver, builds the metrics and evaluates the method. / 수신자를 검증하고 메트릭을 만든 뒤 메서드를 계산한다. */
        public JsValue call(JsRealm realm, JsValue receiver, JsValue[] arguments) {
            Element element = SvgElementReflections.require(receiver, CONTENT);
            if (arguments.length < required) {
                throw JsException.typeError("Missing SVG text method arguments");
            }
            try {
                return run(SvgImage.textMetricsOf(element), arguments);
            } catch (MediaException failure) {
                throw bridge.domError(DomException.invalidState(failure.getMessage()));
            } catch (DomException failure) {
                throw bridge.domError(failure);
            }
        }

        /** Reads the method's value from the measured character run. / 측정 문자 구간에서 메서드의 값을 구한다. */
        abstract JsValue run(List<SvgTextMetric> metrics, JsValue[] arguments);
    }

    /** Provides one position, bounds or rotation query at a character index. / 문자 인덱스에서 위치·경계·회전 중 하나를 조회한다. */
    private final class CharacterQuery extends Query {
        /** Query selection: start, end, bounds or rotation. / 조회 선택값. 시작·끝·경계·회전 중 하나. */
        private final int member;

        /** Selects one result from a character item. / 문자 항목에서 결과 하나를 선택한다. */
        CharacterQuery(int member) {
            super(1);
            this.member = member;
        }

        /** Creates the detached DOM geometry object or returns a scalar. / 분리 DOM 기하 객체를 만들거나 스칼라를 반환한다. */
        JsValue run(List<SvgTextMetric> metrics, JsValue[] arguments) {
            SvgTextMetric item = metrics.get(index(metrics, arguments[0]));
            if (member == 2) {
                Rectangle2D r = item.bounds;
                return bridge.toJs(new DomRect(r.getX(), r.getY(), r.getWidth(), r.getHeight()));
            }
            if (member == 3) {
                return Js.num(item.rotation);
            }
            Point2D point = member == 0 ? item.start : item.end;
            return bridge.toJs(new DomPoint(point.getX(), point.getY(), 0, 1));
        }
    }
}
