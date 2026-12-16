package org.duckdns.hjow.swingwebpanel.js.dom;

import org.duckdns.hjow.swingwebpanel.css.cascade.StyleResolver;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.host.HostEnvironment;
import org.duckdns.hjow.swingwebpanel.media.image.svg.SvgImage;
import org.duckdns.hjow.swingwebpanel.media.image.svg.SvgLength;

/**
 * Reflects a scalar SVG length with writable base and read-only animated values.
 * 스칼라 SVG 길이를 쓰기 가능한 기본값과 읽기 전용 애니메이션 값으로 반영한다.
 */
final class SvgAnimatedLength {

    /** Unit suffixes in the SVGLength constant order, with no suffix assigned to UNKNOWN. SVGLength 상수 순서의 단위 접미사. UNKNOWN의 접미사는 없다. */
    private static final String[] UNITS = {null, "", "%", "em", "ex", "px", "cm", "mm", "in", "pt", "pc"};
    /** SVG element owning the attribute. 특성을 소유한 SVG 요소. */
    private final Element owner;
    /** Reflected attribute name. 반영하는 특성 이름. */
    private final String attribute;
    /** CSS viewport and font metrics, if available. 쓸 수 있는 CSS 뷰포트와 글꼴 치수. */
    private final HostEnvironment env;
    /** Percentage axis: horizontal, vertical or normalized diagonal. / 백분율의 기준인 가로·세로·정규화 대각선 축. */
    private final int axis;
    /** Default for an absent or invalid attribute. 특성이 없거나 잘못됐을 때의 기본값. */
    private final SvgLength initial;
    /** Value of an SVGLength detached from any content attribute. / 콘텐츠 속성에서 분리된 SVGLength 값. */
    private SvgLength detached;
    /** List containing a detached length that was subsequently attached. / 분리 길이가 나중에 연결된 목록. */
    private SvgLengthList list;
    /** Writable base value. 쓰기 가능한 기본값. */
    private final Value base = new Value(false);
    /** Read-only value, equal to the base value without animation. 애니메이션이 없을 때 기본값과 같은 읽기 전용 값. */
    private final Value animated = new Value(true);

    /**
     * Binds one SVG dimension or position to a pair of length objects.
     * SVG 치수 또는 위치 하나를 길이 객체 한 쌍과 연결한다.
     * @param owner the SVG element / SVG 요소
     * @param attribute the reflected attribute / 반영할 특성
     * @param env the page environment or null / 페이지 환경. 없으면 null
     * @param defaultValue default length spelling / 기본 길이 표기
     */
    SvgAnimatedLength(Element owner, String attribute, HostEnvironment env, String defaultValue) {
        this.owner = owner;
        this.attribute = attribute;
        this.env = env;
        axis = "r".equals(attribute) || "fr".equals(attribute) ? 2 : attribute.endsWith("Y") || "y".equals(attribute) || "cy".equals(attribute)
                || "ry".equals(attribute) || "fy".equals(attribute) || "y1".equals(attribute) || "y2".equals(attribute)
                || "height".equals(attribute) || "markerHeight".equals(attribute) ? 1 : 0;
        initial = SvgLength.parse(defaultValue);
    }

    /**
     * Returns the live base length. 변경할 수 있는 실시간 기본 길이를 반환한다.
     * @return base length / 기본 길이
     */
    public Value getBaseVal() {
        return base;
    }

    /**
     * Returns the live read-only length. 읽기 전용 실시간 길이를 반환한다.
     * @return animated length / 애니메이션 길이
     */
    public Value getAnimVal() {
        return animated;
    }

    /**
     * Gets the reflected length or the initial value if it is absent or invalid.
     * 현재 반영한 길이를 구하며 없거나 잘못됐으면 초기값을 반환한다.
     * @return the current scalar length / 현재 스칼라 길이
     */
    private SvgLength current() {
        if (list != null) {
            list.refresh();
        }
        if (owner == null) {
            return detached == null ? initial : detached;
        }
        SvgLength length = SvgLength.parse(owner.getAttributeNS(null, attribute));
        if (length == null && "radialGradient".equals(owner.getLocalName()) && ("fx".equals(attribute) || "fy".equals(attribute))) {
            length = SvgLength.parse(owner.getAttributeNS(null, "fx".equals(attribute) ? "cx" : "cy"));
        }
        if (length == null && "textLength".equals(attribute)) {
            try {
                length = SvgLength.parse(Double.toString(SvgTextQueries.measuredLength(owner)));
            } catch (org.duckdns.hjow.swingwebpanel.media.MediaException unavailable) {
                return initial;
            }
        }
        return length == null ? initial : length;
    }

    /**
     * Resolves a length from the SVG viewport and the associated element's font.
     * SVG 뷰포트와 연관 요소의 글꼴을 사용해 길이를 계산한다.
     * @param length the scalar length / 스칼라 길이
     * @param element the element whose font is referenced / 글꼴을 참조할 요소
     * @return user units / 사용자 단위
     */
    private double absolute(SvgLength length, Element element) {
        String unit = length.getUnit();
        HostEnvironment metrics = list == null ? env : list.environment;
        int direction = list == null ? axis : "y".equals(list.attribute) || "dy".equals(list.attribute) ? 1 : 0;
        double viewportWidth = metrics == null ? 300 : metrics.getViewportWidth();
        double viewportHeight = metrics == null ? 150 : metrics.getViewportHeight();
        double percent = 0;
        if ("%".equals(unit)) {
            if (direction == 2) {
                double x = percentBase(element, 0, viewportWidth);
                double y = percentBase(element, 1, viewportHeight);
                percent = Math.hypot(x, y) / Math.sqrt(2);
            } else {
                percent = percentBase(element, direction, direction == 0 ? viewportWidth : viewportHeight);
            }
        }
        double fontSize = 16;
        // 글꼴에 상대적인 길이만 계산 스타일을 조회한다.
        if (element != null && metrics != null && ("em".equals(unit) || "ex".equals(unit) || "ch".equals(unit))) {
            StyleResolver styles = metrics.getStyleResolver();
            if (styles != null) {
                fontSize = styles.getComputedStyle(element).fontSizePx();
            }
        }
        return length.toPx(fontSize, percent, viewportWidth, viewportHeight);
    }

    /**
     * Finds the SVG viewport reference along the attribute's axis.
     * 특성 방향의 SVG 뷰포트 기준 크기를 찾는다.
     * @param element the element whose viewport is used / 뷰포트의 기준 요소
     * @param direction horizontal or vertical axis / 가로 또는 세로 방향
     * @param outer inherited page size on this axis / 해당 방향에서 상속한 페이지 크기
     * @return size that represents 100 percent / 100%에 해당하는 크기
     */
    private double percentBase(Element element, int direction, double outer) {
        double scale = 1;
        // 조상의 viewBox 또는 명시 크기를 기준으로 하고 백분율인 조상은 상위 기준까지 추적한다.
        for (Element svg = element == null ? null : SvgDomBindings.ownerOf(element); svg != null; svg = SvgDomBindings.ownerOf(svg)) {
            double[] viewBox = SvgImage.parseViewBoxValues(svg.getAttributeNS(null, "viewBox"));
            if (viewBox != null) {
                return scale * viewBox[2 + direction];
            }
            SvgLength size = SvgLength.parse(svg.getAttributeNS(null, direction == 0 ? "width" : "height"));
            if (size == null) {
                continue;
            }
            if ("%".equals(size.getUnit())) {
                scale *= size.getMagnitude() / 100;
            } else {
                return scale * absolute(size, svg);
            }
        }
        return scale * outer;
    }

    /**
     * Looks up an SVGLength unit type used by an explicit conversion.
     * 명시적으로 바꿀 SVGLength 단위 타입의 접미사를 찾는다.
     * @param type SVGLength unit number / SVGLength 단위 번호
     * @return supported unit suffix / 지원하는 단위 접미사
     */
    private static String unit(int type) {
        if (type <= 0 || type >= UNITS.length) {
            throw DomException.notSupported("Unknown SVG length unit");
        }
        return UNITS[type];
    }

    /** One live SVGLength with a fixed write policy. 쓰기 정책이 정해진 실시간 SVGLength. */
    final class Value {

        /** Uses this detached value or copies a value already owned by a property or list. / 분리 값을 사용하거나 프로퍼티 또는 목록에 속한 값을 복사한다. */
        Value attach(SvgLengthList target) {
            SvgLength value = current();
            if (owner != null || list != null || readOnly) {
                SvgAnimatedLength copy = new SvgAnimatedLength(null, target.attribute, target.environment, "0");
                copy.detached = value;
                copy.list = target;
                return copy.base;
            }
            detached = value;
            list = target;
            return this;
        }

        /** Releases a list reference while preserving the detached value. / 분리 값을 보존하고 목록 참조를 끊는다. */
        void detach() {
            list = null;
        }

        /** Replaces this animated list item's detached scalar cache. / 애니메이션 목록 항목이 보관한 분리 스칼라 값을 교체한다. */
        void sampleFrom(Value sample) {
            detached = sample.current();
        }

        /** Returns the native or list owner used to resolve units. / 단위 해석에 사용하는 네이티브 또는 목록 소유 요소를 반환한다. */
        private Element context() {
            return list == null ? owner : list.owner;
        }
        /** Whether setters must throw NoModificationAllowedError. 설정자가 NoModificationAllowedError를 던져야 하는지 여부. */
        private final boolean readOnly;

        /**
         * Creates a reflected length. 반영되는 길이를 만든다.
         * @param readOnly whether this is the animated view / 애니메이션 뷰인지 여부
         */
        Value(boolean readOnly) {
            this.readOnly = readOnly;
        }

        /** Uses the active animation sample for a read-only reflected length. / 읽기 전용 반영 길이에 활성 애니메이션 표본을 사용한다. */
        private SvgLength current() {
            SvgLength value = readOnly && owner != null ? SvgLength.parse(SvgImage.animatedAttribute(owner, attribute)) : null;
            return value == null ? SvgAnimatedLength.this.current() : value;
        }

        /**
         * Returns the legacy unit constant. SVG 길이 단위 상수 값을 반환한다.
         * @return the legacy constant, or zero for other units / 단위 상수 값. 다른 단위는 0
         */
        public int getUnitType() {
            String suffix = current().getUnit();
            // SVGLength의 열 가지 전통적인 단위 중 현재 단위를 찾는다.
            for (int i = 1; i < UNITS.length; i++) {
                if (UNITS[i].equals(suffix)) {
                    return i;
                }
            }
            return 0;
        }

        /**
         * Returns the length in user units. 사용자 단위의 길이를 반환한다.
         * @return the resolved length / 계산한 길이
         */
        public double getValue() {
            return absolute(current(), context());
        }

        /**
         * Writes a user-unit length. 사용자 단위 길이를 지정한다.
         * @param value the length / 길이
         */
        public void setValue(double value) {
            checkWritable();
            write(value, "");
        }

        /**
         * Returns the numeric factor in the current unit. 현재 단위에서 수치 부분을 반환한다.
         * @return the numeric factor / 수치 부분
         */
        public double getValueInSpecifiedUnits() {
            return current().getMagnitude();
        }

        /**
         * Changes the numeric factor in the current unit. 현재 단위에서 수치 부분을 바꾼다.
         * @param value the new factor / 새 수치 부분
         */
        public void setValueInSpecifiedUnits(double value) {
            checkWritable();
            write(value, current().getUnit());
        }

        /**
         * Returns the normalized scalar value. 정규화한 스칼라 값을 반환한다.
         * @return number and unit / 수치와 단위
         */
        public String getValueAsString() {
            SvgLength length = current();
            return Ops.toString(Js.num(length.getMagnitude())) + length.getUnit();
        }

        /**
         * Writes a parsed scalar length. 해석한 스칼라 길이를 지정한다.
         * @param value a number and an optional unit / 수치와 선택적 단위
         */
        public void setValueAsString(String value) {
            checkWritable();
            SvgLength length = SvgLength.parse(value);
            if (length == null) {
                throw DomException.syntax("Invalid SVG length");
            }
            write(length.getMagnitude(), length.getUnit());
        }

        /**
         * Writes a value with an explicit legacy SVG unit. SVG 길이 단위 상수로 단위를 지정해 값을 쓴다.
         * @param type the SVGLength unit constant / SVGLength 단위 상수
         * @param value the numeric factor / 수치 부분
         */
        public void newValueSpecifiedUnits(int type, double value) {
            checkWritable();
            write(value, unit(type));
        }

        /**
         * Changes the unit while keeping the current absolute length. 현재의 절대 길이를 유지하면서 단위를 바꾼다.
         * @param type the target SVGLength unit constant / 목표 SVGLength 단위 상수
         */
        public void convertToSpecifiedUnits(int type) {
            checkWritable();
            String suffix = unit(type);
            double factor = absolute(SvgLength.parse("1" + suffix), context());
            if (factor == 0) {
                throw DomException.notSupported("The SVG length has no nonzero reference size");
            }
            write(getValue() / factor, suffix);
        }

        /** Rejects writes through the animated value. 애니메이션 값에 대한 쓰기를 거부한다. */
        private void checkWritable() {
            if (list != null) {
                list.refresh();
                if (list != null) {
                    list.requireWritable();
                }
            }
            if (readOnly) {
                throw new DomException("NoModificationAllowedError", DomException.NO_MODIFICATION_ALLOWED_ERR, "Read-only SVG length");
            }
        }

        /**
         * Serializes a finite numeric length to the reflected attribute. 유한한 수치 길이를 반영하는 특성에 직렬화한다.
         * @param value the numeric factor / 수치 부분
         * @param suffix the unit suffix / 단위 접미사
         */
        private void write(double value, String suffix) {
            if (Double.isNaN(value) || Double.isInfinite(value)) {
                throw JsException.typeError("The SVG length must be finite");
            }
            String serialized = Ops.toString(Js.num(value)) + suffix;
            if (owner == null) {
                detached = SvgLength.parse(serialized);
                if (list != null) {
                    list.write();
                }
            } else {
                owner.setAttributeNS(null, attribute, serialized);
            }
        }
    }
}
