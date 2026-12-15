package org.duckdns.hjow.swingwebpanel.js.dom;

import java.util.Locale;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.media.image.svg.SvgImage;

/** Binds SVG marker angles and the root's detached SVGAngle factory. / SVG 마커 각도와 SVG 루트의 분리 SVGAngle 생성 메서드를 연결한다. */
final class SvgAnimatedAngle {
    /** The writable view of marker orientation. / 쓰기 가능한 마커 방향 뷰. */
    private final Angle base;
    /** The read-only view of marker orientation. / 읽기 전용 마커 방향 뷰. */
    private final Angle animated;

    /** Associates a pair of angles with one marker. / 각도 뷰 한 쌍을 마커 하나와 연결한다. */
    SvgAnimatedAngle(Element marker) {
        base = new Angle(marker, false);
        animated = new Angle(marker, true);
    }

    /** Gets the writable base angle. / 쓰기 가능한 기본 각도를 반환한다. */
    public Angle getBaseVal() {
        return base;
    }

    /** Gets the read-only animated angle. / 읽기 전용 애니메이션 각도를 반환한다. */
    public Angle getAnimVal() {
        return animated;
    }

    /** Publishes SVGAngle, orientation reflection and its native operations. / SVGAngle·방향 반영·네이티브 연산을 공개한다. */
    static void install(final DomBridge bridge) {
        bridge.addClassifier(new DomBridge.Classifier() {
            /** Determines the SVG angle wrapper type. / SVG 각도 래퍼 타입을 판정한다. */
            public String classify(Object target) {
                if (target instanceof SvgAnimatedAngle) {
                    return "SVGAnimatedAngle";
                }
                return target instanceof Angle ? "SVGAngle" : null;
            }
        });
        bridge.defineInterface("SVGAnimatedAngle", null, SvgAnimatedAngle.class, new String[] {"a:baseVal", "a:animVal"});
        bridge.defineInterface("SVGAngle", null, Angle.class, new String[] {"a:unitType", "a:value=", "a:valueInSpecifiedUnits=",
            "a:valueAsString=", "m:newValueSpecifiedUnits(int,double)", "m:convertToSpecifiedUnits(int)",
            "c:SVG_ANGLETYPE_UNKNOWN=0", "c:SVG_ANGLETYPE_UNSPECIFIED=1", "c:SVG_ANGLETYPE_DEG=2", "c:SVG_ANGLETYPE_RAD=3", "c:SVG_ANGLETYPE_GRAD=4"});
        DomBridge.InterfaceInfo marker = bridge.getInterface("SVGMarkerElement");
        for (String spec : new String[] {"c:SVG_MARKER_ORIENT_UNKNOWN=0", "c:SVG_MARKER_ORIENT_AUTO=1", "c:SVG_MARKER_ORIENT_ANGLE=2",
            "c:SVG_MARKER_ORIENT_AUTO_START_REVERSE=3", "r:orient:orient:string"}) { // 방향 값을 마커 IDL의 상수와 문자열 속성으로 등록한다.
            MemberInstaller.install(bridge, marker, spec);
        }
        JsObject prototype = marker.getPrototype();
        SvgElementReflections.install(bridge, prototype, "orientType", new SvgElementReflections.Reflector() {
            /** Reflects orientation keywords, mapping a numeric orientation to ANGLE. / 방향 키워드를 반영하고 숫자 방향은 ANGLE로 대응한다. */
            Object make(Element owner) {
                return new SvgAnimatedScalar(owner, "orient", SvgAnimatedScalar.Kind.ENUMERATION, "0", -1,
                        new String[] {"auto", "0", "auto-start-reverse"});
            }
        }, "marker");
        SvgElementReflections.install(bridge, prototype, "orientAngle", new SvgElementReflections.Reflector() {
            /** Reflects a live pair of marker angles. / 실시간 마커 각도 쌍을 반영한다. */
            Object make(Element owner) {
                return new SvgAnimatedAngle(owner);
            }
        }, "marker");
        prototype.defineData("setOrientToAuto", bridge.getRealm().newFunction("setOrientToAuto", 0, new NativeFunction.Call() {
            /** Aligns the marker with the path direction. / 마커를 경로 방향에 맞춘다. */
            public JsValue call(JsRealm realm, JsValue receiver, JsValue[] args) {
                SvgElementReflections.require(receiver, "marker").setAttributeNS(null, "orient", "auto");
                return Js.UNDEFINED;
            }
        }), true, true, true);
        prototype.defineData("setOrientToAngle", bridge.getRealm().newFunction("setOrientToAngle", 1, new NativeFunction.Call() {
            /** Copies an SVGAngle to the marker's orientation. / SVGAngle을 마커 방향에 복사한다. */
            public JsValue call(JsRealm realm, JsValue receiver, JsValue[] args) {
                Element owner = SvgElementReflections.require(receiver, "marker");
                Angle angle = (Angle) DomBridge.targetOf(Js.arg(args, 0), Angle.class);
                if (angle == null) {
                    throw JsException.typeError("An SVGAngle is required");
                }
                owner.setAttributeNS(null, "orient", angle.getValueAsString());
                return Js.UNDEFINED;
            }
        }), true, true, true);
        bridge.getInterface("SVGSVGElement").getPrototype().defineData("createSVGAngle",
                bridge.getRealm().newFunction("createSVGAngle", 0, new NativeFunction.Call() {
                    /** Returns a writable, detached angle of zero degrees. / 0도인 쓰기 가능 분리 각도를 반환한다. */
                    public JsValue call(JsRealm realm, JsValue receiver, JsValue[] args) {
                        SvgElementReflections.require(receiver, "svg");
                        return bridge.toJs(new Angle(null, false));
                    }
                }), true, true, true);
    }

    /** An SVG angle with unit conversion and optional XML reflection. / 단위 변환과 선택적 XML 반영을 갖춘 SVG 각도. */
    static final class Angle {
        /** Suffixes of the legacy angle unit constants. / 레거시 각도 단위 상수의 접미사. */
        private static final String[] UNITS = {null, "", "deg", "rad", "grad"};
        /** Owner of the orientation attribute, or null when detached. / 방향 속성 소유 요소. 분리 상태는 null. */
        private final Element owner;
        /** Whether mutation is forbidden through this view. / 이 뷰에서 변경을 금지하는지 여부. */
        private final boolean readOnly;
        /** Current spelling for a detached angle. / 분리 각도의 현재 표기. */
        private String detached = "0";

        /** Associates an angle with an optional marker. / 각도를 선택한 마커와 연결한다. */
        Angle(Element owner, boolean readOnly) {
            this.owner = owner;
            this.readOnly = readOnly;
        }

        /** Returns the unit constant of the current spelling. / 현재 표기의 단위 상수를 반환한다. */
        public int getUnitType() {
            String suffix = suffix(getValueAsString());
            for (int i = 1; i < UNITS.length; i++) { // CSS 단위와 레거시 각도 단위 상수를 대조한다.
                if (UNITS[i].equals(suffix)) {
                    return i;
                }
            }
            return 0;
        }

        /** Returns the angle in degrees. / 각도를 도 단위로 반환한다. */
        public double getValue() {
            return SvgImage.parseAngle(getValueAsString())[1];
        }

        /** Assigns an angle in degrees with an unspecified unit. / 단위 표기가 없는 도 단위 각도를 할당한다. */
        public void setValue(double value) {
            write(value, "");
        }

        /** Returns the factor before the current unit. / 현재 단위 앞의 수치 부분을 반환한다. */
        public double getValueInSpecifiedUnits() {
            return SvgImage.parseAngle(getValueAsString())[0];
        }

        /** Updates the factor while retaining the current unit. / 현재 단위를 유지하며 수치 부분을 변경한다. */
        public void setValueInSpecifiedUnits(double value) {
            write(value, suffix(getValueAsString()));
        }

        /** Returns the serialized angle, using zero for an automatic orientation. / 직렬화한 각도를 반환한다. 자동 방향은 0을 사용한다. */
        public String getValueAsString() {
            String source = owner == null ? detached : owner.getAttributeNS(null, "orient");
            return SvgImage.parseAngle(source) == null ? "0" : source.trim();
        }

        /** Parses a finite angle and updates this object. / 유한 각도를 해석해 객체를 갱신한다. */
        public void setValueAsString(String value) {
            double[] parsed = SvgImage.parseAngle(value);
            if (parsed == null) {
                throw DomException.syntax("Invalid SVG angle");
            }
            write(parsed[0], suffix(value.trim()));
        }

        /** Sets the angle directly from a legacy unit and factor. / 레거시 단위와 수치 부분으로 각도를 직접 지정한다. */
        public void newValueSpecifiedUnits(int unit, double value) {
            write(value, unit(unit));
        }

        /** Converts the angle while retaining its geometric value. / 기하 각도 값을 유지하며 단위를 변환한다. */
        public void convertToSpecifiedUnits(int unit) {
            String suffix = unit(unit);
            write(getValue() / SvgImage.parseAngle("1" + suffix)[1], suffix);
        }

        /** Validates a legacy unit ID and returns the CSS suffix. / 레거시 단위 ID를 확인하고 CSS 접미사를 반환한다. */
        private static String unit(int type) {
            if (type <= 0 || type >= UNITS.length) {
                throw DomException.notSupported("Unknown SVG angle unit");
            }
            return UNITS[type];
        }

        /** Locates a suffix recognized by the shared renderer angle parser. / 공유 렌더러 각도 해석기가 인식하는 접미사를 찾는다. */
        private static String suffix(String value) {
            String lower = value.toLowerCase(Locale.ENGLISH);
            if (lower.endsWith("grad") || lower.endsWith("turn")) {
                return lower.substring(lower.length() - 4);
            }
            return lower.endsWith("deg") || lower.endsWith("rad") ? lower.substring(lower.length() - 3) : "";
        }

        /** Writes a valid SVG angle to its owner or detached state. / 유효한 SVG 각도를 소유 요소 또는 분리 상태에 쓴다. */
        private void write(double factor, String unit) {
            if (readOnly) {
                throw new DomException("NoModificationAllowedError", DomException.NO_MODIFICATION_ALLOWED_ERR, "Read-only SVG angle");
            }
            if (Double.isNaN(factor) || Double.isInfinite(factor)) {
                throw JsException.typeError("SVG angle must be finite");
            }
            String value = Ops.toString(Js.num(factor)) + unit;
            if (owner == null) {
                detached = value;
            } else {
                owner.setAttributeNS(null, "orient", value);
            }
        }
    }
}
