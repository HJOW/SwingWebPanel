package org.duckdns.hjow.swingwebpanel.css.cascade;

import java.util.HashMap;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.css.props.Prop;
import org.duckdns.hjow.swingwebpanel.css.props.PropertyRegistry;
import org.duckdns.hjow.swingwebpanel.css.values.CssCalc;
import org.duckdns.hjow.swingwebpanel.css.values.CssColor;
import org.duckdns.hjow.swingwebpanel.css.values.CssKeyword;
import org.duckdns.hjow.swingwebpanel.css.values.CssLength;
import org.duckdns.hjow.swingwebpanel.css.values.CssPercentage;
import org.duckdns.hjow.swingwebpanel.css.values.CssValue;
import org.duckdns.hjow.swingwebpanel.css.values.LengthContext;
import org.duckdns.hjow.swingwebpanel.dom.Element;

/**
 * Presentation attributes of MathML Core, parsed as individual CSS values before entering the cascade.
 * 캐스케이드에 넣기 전에 각각의 CSS 값으로 파싱하는 MathML Core 표현 속성이다.
 */
public final class MathPresentationalHints {

    /** Prevents construction of the attribute helpers. 속성 도우미의 인스턴스 생성을 막는다. */
    private MathPresentationalHints() {
    }

    /**
     * Returns presentation hints for an element already known to be MathML.
     * MathML로 확인된 요소의 표현 힌트를 반환한다.
     * @param element the MathML element / MathML 요소
     * @return CSS declarations or null when no valid attribute is present / CSS 선언. 유효한 속성이 없으면 null
     */
    static String hintsFor(Element element) {
        StringBuilder out = new StringBuilder();
        String dir = element.getAttributeNS(null, "dir");
        if ("ltr".equalsIgnoreCase(dir) || "rtl".equalsIgnoreCase(dir)) {
            LegacyAttributes.add(out, "direction", CssKeyword.lower(dir));
        }
        addColor(out, element, "mathcolor", "color", Prop.COLOR);
        addColor(out, element, "mathbackground", "background-color", Prop.BACKGROUND_COLOR);
        CssValue size = length(element, "mathsize", true);
        if (size != null) {
            LegacyAttributes.add(out, "font-size", size.toCssText());
        }
        String displayStyle = element.getAttributeNS(null, "displaystyle");
        if ("true".equalsIgnoreCase(displayStyle) || "false".equalsIgnoreCase(displayStyle)) {
            LegacyAttributes.add(out, "math-style", "true".equalsIgnoreCase(displayStyle) ? "normal" : "compact");
        }
        String scriptLevel = element.getAttributeNS(null, "scriptlevel");
        // 정수의 접두 부호만 상대 깊이로 해석하고 그 밖의 CSS 구문은 받지 않는다.
        if (scriptLevel != null && scriptLevel.matches("[+-]?[0-9]+")) {
            char sign = scriptLevel.charAt(0);
            String depth = sign == '+' || sign == '-' ? "add(" + scriptLevel + ")" : scriptLevel;
            LegacyAttributes.add(out, "math-depth", depth);
        }
        if ("mi".equals(element.getLocalName()) && "normal".equalsIgnoreCase(element.getAttributeNS(null, "mathvariant"))) {
            LegacyAttributes.add(out, "text-transform", "none");
        }
        if ("mspace".equals(element.getLocalName())) {
            CssValue width = length(element, "width", false);
            CssValue height = length(element, "height", false);
            CssValue depth = length(element, "depth", false);
            if (width != null) {
                LegacyAttributes.add(out, "width", width.toCssText());
            }
            if (height != null && depth != null) {
                LegacyAttributes.add(out, "height", "calc(" + height.toCssText() + " + " + depth.toCssText() + ")");
            } else if (height != null || depth != null) {
                LegacyAttributes.add(out, "height", (height == null ? depth : height).toCssText());
            }
        }
        return out.length() == 0 ? null : out.toString();
    }

    /**
     * Resolves the requested ascent of an mspace from its height attribute.
     * mspace의 height 속성에서 요청한 ascent를 계산한다.
     * @param element the mspace element / mspace 요소
     * @param context reference sizes for relative lengths / 상대 길이의 기준 크기
     * @return a non-negative ascent in pixels / 픽셀 단위의 음이 아닌 ascent
     */
    public static double spaceAscent(Element element, LengthContext context) {
        return resolvedLength(length(element, "height", false), context, 0);
    }

    /**
     * Resolves the fraction rule thickness, using the default as the percentage base.
     * 기본 굵기를 백분율 기준으로 삼아 분수선의 굵기를 계산한다.
     * @param element the fraction element / 분수 요소
     * @param context reference sizes for relative lengths / 상대 길이의 기준 크기
     * @param normal the default rule thickness / 기본 선 굵기
     * @return a non-negative rule thickness in pixels / 픽셀 단위의 음이 아닌 선 굵기
     */
    public static double fractionThickness(Element element, LengthContext context, double normal) {
        return resolvedLength(length(element, "linethickness", true), context, normal);
    }

    /**
     * Resolves an operator length relative to the supplied default. 제공한 기본값을 기준으로 연산자의 길이를 계산한다.
     * @param element the core mo element / 핵심 mo 요소
     * @param attribute a spacing or size attribute / 간격 또는 크기 속성
     * @param context reference sizes from the core operator / 핵심 연산자의 길이 기준
     * @param normal default or percentage base in pixels / 기본값 또는 백분율 기준. 픽셀 단위
     * @return a signed length in pixels / 부호 있는 픽셀 길이
     */
    public static double operatorLength(Element element, String attribute, LengthContext context, double normal) {
        return signedLength(length(element, attribute, true), context, normal);
    }

    /**
     * Resolves an attribute length against its context or uses the default.
     * 속성 길이를 문맥에서 계산하며 유효한 길이가 없으면 기본값을 사용한다.
     * @param value parsed length or null / 파싱한 길이. 없으면 null
     * @param context reference sizes for relative lengths / 상대 길이의 기준 크기
     * @param normal default and percentage base / 기본값 및 백분율 기준
     * @return the resolved non-negative length / 계산한 음이 아닌 길이
     */
    private static double resolvedLength(CssValue value, LengthContext context, double normal) {
        return Math.max(0, signedLength(value, context, normal));
    }

    /**
     * Resolves a signed length and falls back when it is missing or nonfinite.
     * 부호 있는 길이를 계산하며 값이 없거나 유한하지 않으면 기본값을 사용한다.
     * @param value parsed length or null / 파싱한 길이. 없으면 null
     * @param context reference sizes for relative lengths / 상대 길이의 기준값
     * @param normal default and percentage base / 기본값 및 백분율 기준
     * @return signed length / 부호 있는 길이
     */
    private static double signedLength(CssValue value, LengthContext context, double normal) {
        double px = normal;
        if (value instanceof CssLength) {
            px = ((CssLength) value).toPx(context);
        } else if (value instanceof CssPercentage) {
            px = ((CssPercentage) value).getValue() * normal / 100;
        } else if (value instanceof CssCalc) {
            px = ((CssCalc) value).resolve(context, normal);
        }
        return Double.isNaN(px) || Double.isInfinite(px) ? normal : px;
    }

    /**
     * Appends a parsed color, without treating attribute text as a declaration list.
     * 속성 문자열을 선언 목록으로 해석하지 않고 파싱한 색을 추가한다.
     * @param out receives the CSS declaration / CSS 선언을 받는 곳
     * @param element the source element / 원본 요소
     * @param attribute the local attribute name / 속성의 로컬 이름
     * @param property the corresponding color property / 대응하는 색 속성
     * @param id the property's id / 속성 ID
     */
    private static void addColor(StringBuilder out, Element element, String attribute, String property, int id) {
        CssValue color = parse(element, attribute, property, id);
        if (color instanceof CssColor || (color instanceof CssKeyword && !((CssKeyword) color).isCssWide())) {
            LegacyAttributes.add(out, property, color.toCssText());
        }
    }

    /**
     * Reads a length or length-percentage from a MathML attribute.
     * MathML 속성에서 길이 또는 길이·백분율을 읽는다.
     * @param element the source element / 원본 요소
     * @param attribute the attribute name / 속성 이름
     * @param allowPercent whether the attribute also accepts percentages / 백분율도 허용하면 true
     * @return the length value, or null / 길이 값. 없으면 null
     */
    private static CssValue length(Element element, String attribute, boolean allowPercent) {
        // vertical-align의 문법에서 부호 있는 길이를 검사한 뒤 정렬 키워드를 제외한다.
        CssValue value = parse(element, attribute, "vertical-align", Prop.VERTICAL_ALIGN);
        if (value instanceof CssLength || (allowPercent && value instanceof CssPercentage)) {
            return value;
        }
        if (value instanceof CssCalc && (allowPercent || !((CssCalc) value).hasPercentage())) {
            return value;
        }
        return null;
    }

    /**
     * Parses the entire attribute as one property value.
     * 속성 원문 전체를 한 가지 CSS 속성 값으로 파싱한다.
     * @param element the source element / 원본 요소
     * @param attribute the attribute to read / 읽을 속성
     * @param property the property supplying its grammar / 문법을 제공하는 CSS 속성
     * @param id the property's id / 속성 ID
     * @return the parsed value or null / 파싱한 값. 실패하면 null
     */
    private static CssValue parse(Element element, String attribute, String property, int id) {
        String raw = element.getAttributeNS(null, attribute);
        if (raw == null || raw.length() == 0) {
            return null;
        }
        Map<Integer, CssValue> values = new HashMap<Integer, CssValue>();
        return PropertyRegistry.getInstance().parse(property, raw, values) == PropertyRegistry.OK ? values.get(Integer.valueOf(id)) : null;
    }
}
