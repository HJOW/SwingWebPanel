package org.duckdns.hjow.swingwebpanel.layout;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.css.cascade.MathPresentationalHints;
import org.duckdns.hjow.swingwebpanel.css.props.Prop;
import org.duckdns.hjow.swingwebpanel.css.values.LengthContext;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.dom.Node;

/**
 * Tracks the core operator of a MathML box and resolves its contextual spacing.
 * MathML 상자의 핵심 연산자를 추적하고 문맥에 따른 간격을 계산한다.
 */
final class MathOperatorSpacing {

    /** MathML Core elements with a first operand that can supply an operator. 첫 항에서 핵심 연산자를 얻을 수 있는 MathML Core 요소. */
    private static final Set<String> SCRIPTS = new HashSet<String>(Arrays.asList(
            "msub", "msup", "msubsup", "munder", "mover", "munderover", "mmultiscripts"));
    /** Known nongrouping MathML elements, excluding the scripted elements. 첨자 요소를 제외한 알려진 MathML 비그룹 요소. */
    private static final Set<String> NON_GROUPING = new HashSet<String>(Arrays.asList(
            "mi", "mn", "mo", "mtext", "ms", "mspace", "mfrac", "msqrt", "mroot", "mtable", "mtr", "mtd"));

    /** The original mo box whose style and attributes govern this operator. 이 연산자의 스타일과 속성을 정하는 원본 mo 상자. */
    private final LayoutBox core;
    /** Present only when the row containing the operator adds spacing. 연산자가 들어 있는 행에서 간격을 더할 때 true. */
    private boolean spaced;
    /** Whether space at inline start is physically on the right. 인라인 시작의 간격이 물리적으로 오른쪽인지 여부. */
    private boolean rtl;
    /** Category selected by the surrounding row and any explicit form. 바깥 행과 명시적인 형태가 정한 범주. */
    private MathOperators.Category category;
    /** The normalized text if the core contains no elements. 핵심 요소에 자식 요소가 없을 때 정규화한 텍스트. */
    private String content;
    /** Whether display glyph selection has been attempted for this box. 이 상자에서 표시형 글리프 선택을 시도했는지 여부. */
    private boolean variantChecked;
    /** Selected display-operator variant when available. 사용할 수 있는 경우 선택한 표시형 연산자 변형. */
    private MathOperatorStretch largeVariant;
    /** Cached width of block-axis constructions, or NaN when absent. 블록 방향 변형·조립의 캐시 너비. 없으면 NaN. */
    private double blockWidth = Double.NaN;
    /** Whether the preferred width has already been looked up. 선호 너비를 이미 조회했는지 여부. */
    private boolean blockWidthChecked;

    /**
     * Associates a layout box with the innermost mo. 배치 상자를 가장 안쪽 mo 요소와 연결한다.
     * @param core the operator's own box / 연산자 자체의 상자
     */
    private MathOperatorSpacing(LayoutBox core) {
        this.core = core;
    }

    /**
     * Classifies a math box after its children are constructed and configures its in-flow children.
     * 자식이 생성된 뒤 수식 상자를 분류하고 정상 흐름의 자식에 연산자 형태를 지정한다.
     * @param box the newly built box / 새로 만든 상자
     */
    static void prepare(LayoutBox box) {
        if (!(box.node instanceof Element) || !MathLayout.isRow(box) || box.items == null) {
            return;
        }
        Element element = (Element) box.node;
        if (!Namespaces.MATHML.equals(element.getNamespaceURI())) {
            return;
        }
        String name = element.getLocalName();
        if ("mo".equals(name)) {
            box.mathOperator = new MathOperatorSpacing(box);
            box.mathOperator.configure(MathOperators.Form.INFIX, false, false);
            return;
        }
        if ("mtext".equals(name) || "mspace".equals(name)) {
            box.mathSpaceLike = true;
            return;
        }

        boolean scripted = SCRIPTS.contains(name);
        boolean grouping = !scripted && !NON_GROUPING.contains(name);
        boolean cell = "mtd".equals(name);
        LayoutBox first = null;
        LayoutBox last = null;
        LayoutBox firstAtomic = null;
        int count = 0;
        // 공백처럼 동작하는 상자는 형태의 첫째·마지막 항을 셀 때 제외한다.
        for (InlineItem item : box.items) {
            if (item.kind == InlineItem.Kind.ATOMIC) {
                LayoutBox child = item.box;
                if (firstAtomic == null) {
                    firstAtomic = child;
                }
                if (!child.mathSpaceLike) {
                    if (count == 0) {
                        first = child;
                    }
                    last = child;
                    count++;
                }
            } else if (item.kind != InlineItem.Kind.TEXT || item.text.trim().length() != 0) {
                count++;
                last = null;
            }
        }
        box.mathSpaceLike = grouping && count == 0;
        LayoutBox candidate = grouping && count == 1 ? first : ((scripted || "mfrac".equals(name)) ? firstAtomic : null);
        if (candidate != null && candidate.mathOperator != null) {
            box.mathOperator = new MathOperatorSpacing(candidate.mathOperator.core);
            box.mathOperator.configure(MathOperators.Form.INFIX, false, false);
        }

        boolean sqrt = "msqrt".equals(name);
        boolean row = sqrt || box.math == null;
        boolean spaced = row && (box.mathOperator == null || "math".equals(name));
        boolean rtl = box.style.isKeyword(Prop.DIRECTION, "rtl");
        // 정상 흐름의 포장된 연산자에만 문맥에 맞는 형태와 바깥 간격을 지정한다.
        for (InlineItem item : box.items) {
            if (item.kind != InlineItem.Kind.ATOMIC || item.box.mathOperator == null) {
                continue;
            }
            LayoutBox child = item.box;
            MathOperators.Form implied = MathOperators.Form.INFIX;
            if ((grouping || sqrt || cell) && count > 1) {
                if (child == first) {
                    implied = MathOperators.Form.PREFIX;
                } else if (child == last) {
                    implied = MathOperators.Form.POSTFIX;
                }
            } else if (scripted && child != firstAtomic) {
                implied = MathOperators.Form.POSTFIX;
            }
            child.mathOperator.configure(implied, spaced, rtl);
        }
    }

    /**
     * Sets operator form and whether the row adds its spacing. 연산자 형태와 행의 간격 적용 여부를 지정한다.
     * @param implied form inferred from in-flow siblings / 정상 흐름의 형제에서 추정한 형태
     * @param addSpace whether the row includes operator margins / 행에 연산자 간격을 포함하는지 여부
     * @param rtl whether inline start is at the right / 오른쪽이 인라인 시작인지 여부
     */
    private void configure(MathOperators.Form implied, boolean addSpace, boolean rtl) {
        Element element = (Element) core.node;
        String attr = element.getAttributeNS(null, "form");
        MathOperators.Form explicit = null;
        if ("prefix".equalsIgnoreCase(attr)) {
            explicit = MathOperators.Form.PREFIX;
        } else if ("postfix".equalsIgnoreCase(attr)) {
            explicit = MathOperators.Form.POSTFIX;
        } else if ("infix".equalsIgnoreCase(attr)) {
            explicit = MathOperators.Form.INFIX;
        }
        content = element.getTextContent().trim().replaceAll("[\\t\\n\\r\\f ]+", " ");
        // 자식 요소가 있는 mo는 텍스트 전용 사전 항목으로 취급하지 않는다.
        for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element) {
                content = "";
                break;
            }
        }
        this.spaced = addSpace;
        this.rtl = rtl;
        this.category = MathOperators.lookup(content, explicit == null ? implied : explicit, explicit != null);
        this.variantChecked = false;
        this.largeVariant = null;
        this.blockWidthChecked = false;
        this.blockWidth = Double.NaN;
    }

    /**
     * Resolves space in the given physical direction. 주어진 물리 방향의 연산자 간격을 계산한다.
     * @param layouter reference sizes of the current layout / 현재 배치의 길이 기준
     * @param left whether to resolve the physical left margin / 물리적 왼쪽 여백을 구하면 true
     * @return additional margin in pixels / 픽셀 단위의 추가 여백
     */
    double space(BlockLayouter layouter, boolean left) {
        if (!spaced) {
            return 0;
        }
        boolean start = left != rtl;
        double normal = (start ? category.left : category.right) * core.style.fontSizePx() / 18;
        LengthContext context = layouter.mathLengths(core.style);
        return MathPresentationalHints.operatorLength((Element) core.node, start ? "lspace" : "rspace", context, normal);
    }

    /**
     * Builds a block stretch operation when the core can stretch and has a drawable single glyph.
     * 핵심 연산자가 늘어날 수 있고 그릴 글리프 하나가 있으면 블록 늘이기 정보를 만든다.
     * @return a block stretch operation or null / 블록 늘이기 정보. 없으면 null
     */
    MathOperatorStretch blockStretch() {
        return stretch(false);
    }

    /**
     * Builds a horizontal stretch operation for inline-axis glyphs. 인라인 축의 글리프에 가로 늘이기 정보를 만든다.
     * @return a stretch operation or null / 늘이기 정보. 없으면 null
     */
    MathOperatorStretch inlineStretch() {
        return stretch(true);
    }

    /**
     * Finds a stretchy single glyph of the requested intrinsic axis. 요청 방향으로 늘어나는 단일 글리프를 찾는다.
     * @param inline whether to select the inline axis / 인라인 축을 선택하는지 여부
     * @return a stretch operation or null / 늘이기 정보. 없으면 null
     */
    private MathOperatorStretch stretch(boolean inline) {
        Element element = (Element) core.node;
        if (!flag(element, "stretchy", category.stretchy) || content.codePointCount(0, content.length()) != 1
                || MathOperators.stretchesInline(content) != inline) {
            return null;
        }
        return MathOperatorStretch.create(core, content, flag(element, "symmetric", category.symmetric));
    }

    /**
     * Returns the active width imposed on the core by the current inline stretch. 현재 가로 늘이기가 핵심 연산자에 적용한 너비를 반환한다.
     * @return active inline width, or NaN / 활성 인라인 너비. 없으면 NaN
     */
    double activeInlineSize() {
        MathOperatorStretch sized = sizing();
        double active = sized == null ? Double.NaN : sized.inlineSize();
        if (!Double.isNaN(active)) {
            return active;
        }
        if (!blockWidthChecked) {
            blockWidthChecked = true;
            MathOperatorStretch stretch = blockStretch();
            blockWidth = stretch == null ? Double.NaN : stretch.preferredBlockWidth();
        }
        return blockWidth;
    }

    /**
     * Obtains an active stretched glyph or a selected display variant for the core.
     * 핵심 연산자의 활성 늘이기 글리프 또는 선택한 표시형 변형을 얻는다.
     * @return the operation or null when ordinary text layout applies / 글리프 정보. 일반 텍스트 배치면 null
     */
    MathOperatorStretch sizing() {
        if (core.mathStretch != null) {
            return core.mathStretch;
        }
        MathOperatorSpacing inner = core.mathOperator;
        if (inner != this) {
            return inner == null ? null : inner.sizing();
        }
        if (!variantChecked) {
            variantChecked = true;
            Element node = (Element) core.node;
            if (core.style.isKeyword(Prop.MATH_STYLE, "normal") && content.codePointCount(0, content.length()) == 1
                    && flag(node, "largeop", category.largeOp) && !flag(node, "stretchy", category.stretchy)) {
                largeVariant = MathOperatorStretch.displayOperator(core, content);
            }
        }
        return largeVariant;
    }

    /**
     * Reports whether the supplied box is the origin of the operator text. 지정한 상자가 연산자 텍스트의 원본인지 알려 준다.
     * @param box the box to check / 확인할 상자
     * @return true when this box owns the text / 텍스트를 직접 담으면 true
     */
    boolean isCore(LayoutBox box) {
        return core == box;
    }

    /**
     * Returns the actual text-bearing operator box. 연산자 텍스트를 직접 담은 상자를 반환한다.
     * @return the core operator box / 핵심 연산자 상자
     */
    LayoutBox coreBox() {
        return core;
    }

    /**
     * Determines whether limits move to the side in compact math. compact 수식에서 한계를 옆으로 옮기는지 확인한다.
     * @return the effective movablelimits flag / 적용할 movablelimits 값
     */
    boolean movableLimits() {
        return flag((Element) core.node, "movablelimits", category.movableLimits);
    }

    /**
     * Determines whether the embellished operator has the largeop property.
     * 포장된 연산자의 largeop 속성이 유효한지 확인한다.
     * @return the effective largeop flag / 적용할 largeop 값
     */
    boolean largeOperator() {
        return flag((Element) core.node, "largeop", category.largeOp);
    }

    /**
     * Returns the location metrics of the operator's currently selected outline.
     * 연산자에서 현재 선택한 윤곽의 위치 치수를 반환한다.
     * @return the core glyph placement metrics / 핵심 글리프의 위치 치수
     */
    MathGlyphPosition position() {
        MathOperatorStretch shaped = sizing();
        return shaped == null ? MathGlyphPosition.of(core, content) : shaped.position();
    }

    /**
     * Reads a boolean MathML attribute or uses the dictionary value if invalid or absent.
     * MathML 불리언 속성을 읽고 없거나 잘못되면 사전 값을 사용한다.
     * @param element the core operator element / 핵심 연산자 요소
     * @param name the attribute name / 속성 이름
     * @param fallback the dictionary value / 사전 값
     * @return the effective flag / 적용할 불리언 값
     */
    private static boolean flag(Element element, String name, boolean fallback) {
        String value = element.getAttributeNS(null, name);
        if ("true".equalsIgnoreCase(value)) {
            return true;
        }
        return !"false".equalsIgnoreCase(value) && fallback;
    }
}
