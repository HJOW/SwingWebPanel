package org.duckdns.hjow.swingwebpanel.js.dom;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.js.host.HostEnvironment;
import org.duckdns.hjow.swingwebpanel.media.image.svg.SvgImage;
import org.duckdns.hjow.swingwebpanel.media.image.svg.SvgLength;

/** Reflects an SVG list of position lengths, preserving each unit. / 단위를 보존하면서 SVG 위치 길이 목록을 반영한다. */
final class SvgLengthList extends SvgReflectedList<SvgAnimatedLength.Value> {
    /** Viewport and style environment used for position lengths. / 위치 길이에 사용하는 뷰포트 및 스타일 환경. */
    final HostEnvironment environment;

    /** Binds one text positioning coordinate list. / 텍스트 위치 좌표 목록 하나를 연결한다. */
    SvgLengthList(Element owner, String attribute, boolean readOnly, HostEnvironment environment) {
        super(owner, attribute, readOnly, SvgAnimatedLength.Value.class);
        this.environment = environment;
    }

    /** Parses the lengths with the same grammar as the SVG renderer. / SVG 렌더러와 같은 문법으로 길이를 해석한다. */
    List<SvgAnimatedLength.Value> parse(String raw) {
        List<SvgAnimatedLength.Value> items = new ArrayList<SvgAnimatedLength.Value>();
        SvgLength[] lengths = SvgImage.parseLengthValues(raw);
        if (lengths != null) {
            for (SvgLength length : lengths) { // 원래 단위의 길이 객체를 유지한다.
                SvgAnimatedLength entry = new SvgAnimatedLength(null, attribute, environment, "0");
                entry.getBaseVal().setValueAsString(Double.toString(length.getMagnitude()) + length.getUnit());
                items.add(entry.getBaseVal());
            }
        }
        return items;
    }

    /** Retains the existing length item while changing its sampled value. / 기존 길이 항목을 유지하면서 표본값을 변경한다. */
    void update(SvgAnimatedLength.Value item, SvgAnimatedLength.Value sample) {
        item.sampleFrom(sample);
    }

    /** Returns the unitful SVG spelling of one length. / 길이 하나의 단위를 보존한 SVG 표기를 반환한다. */
    String spelling(SvgAnimatedLength.Value value) {
        return value.getValueAsString();
    }

    /** Attaches the length to this coordinate list. / 길이를 이 좌표 목록에 연결한다. */
    SvgAnimatedLength.Value attach(SvgAnimatedLength.Value value) {
        return value.attach(this);
    }

    /** Detaches the length without changing its value. / 값을 변경하지 않고 길이를 분리한다. */
    void detach(SvgAnimatedLength.Value value) {
        value.detach();
    }

    /** An SVGAnimatedLengthList with writable and animated list views. / 쓰기 가능 및 애니메이션 목록 뷰를 갖는 SVGAnimatedLengthList. */
    static final class Animated {
        /** Base list view. / 기본 목록 뷰. */
        private final SvgLengthList base;
        /** Read-only animated list view. / 읽기 전용 애니메이션 목록 뷰. */
        private final SvgLengthList animated;

        /** Creates views for one reflected coordinate attribute. / 반영 좌표 속성 하나의 뷰를 만든다. */
        Animated(Element owner, String attribute, HostEnvironment env) {
            base = new SvgLengthList(owner, attribute, false, env);
            animated = new SvgLengthList(owner, attribute, true, env);
        }

        /** Returns the writable base list. / 쓰기 가능한 기본 목록을 반환한다. */
        public SvgLengthList getBaseVal() {
            return base;
        }

        /** Returns the read-only animated list. / 읽기 전용 애니메이션 목록을 반환한다. */
        public SvgLengthList getAnimVal() {
            return animated;
        }
    }

    /** Registers list types and all native text positioning length members. / 목록 타입과 모든 네이티브 텍스트 위치 길이 멤버를 등록한다. */
    static void install(DomBridge bridge, final HostEnvironment environment, String... tags) {
        bridge.addClassifier(new DomBridge.Classifier() {
            /** Chooses the SVG length list wrapper. / SVG 길이 목록 래퍼를 선택한다. */
            public String classify(Object target) {
                if (target instanceof SvgLengthList) {
                    return "SVGLengthList";
                }
                return target instanceof Animated ? "SVGAnimatedLengthList" : null;
            }
        });
        SvgReflectedList.install(bridge, "SVGLengthList", SvgLengthList.class);
        bridge.defineInterface("SVGAnimatedLengthList", null, Animated.class, new String[] {"a:baseVal", "a:animVal"});
        for (final String coordinate : new String[] {"x", "y", "dx", "dy"}) { // 네 위치 속성에 각기 별도의 목록을 설치한다.
            SvgElementReflections.install(bridge, bridge.getInterface("SVGTextPositioningElement").getPrototype(), coordinate,
                    new SvgElementReflections.Reflector() {
                        /** Creates the stable writable and animated coordinate lists. / 동일성을 유지할 기본 및 애니메이션 좌표 목록을 만든다. */
                        Object make(Element owner) {
                            return new Animated(owner, coordinate, environment);
                        }
                    }, tags);
        }
    }
}
