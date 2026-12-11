package org.duckdns.hjow.swingwebpanel.layout;

import org.duckdns.hjow.swingwebpanel.css.props.Prop;

/**
 * Positional metrics of a single shaped math glyph.
 * 조형한 수식 글리프 하나의 위치 치수이다.
 */
final class MathGlyphPosition {

    /** Fallback when a box has no glyph metrics. 상자의 글리프 치수가 없을 때 쓰는 대체값. */
    private static final MathGlyphPosition EMPTY = new MathGlyphPosition(0, Double.NaN);
    /** Italic correction in CSS pixels. CSS 픽셀 단위의 기울임 보정. */
    final double italic;
    /** Top accent attachment in CSS pixels, or NaN. CSS 픽셀 단위의 위쪽 장식 접점. 없으면 NaN. */
    final double topAccent;

    /**
     * Stores the glyph's placement values. 글리프의 위치 치수를 보관한다.
     * @param italic italic correction / 기울임 보정
     * @param topAccent top accent attachment / 위쪽 장식 접점
     */
    MathGlyphPosition(double italic, double topAccent) {
        this.italic = italic;
        this.topAccent = topAccent;
    }

    /**
     * Reads placement metrics for the chosen glyph ID in a font.
     * 글꼴에서 선택한 글리프 ID의 위치 치수를 읽는다.
     * @param font selected font and MATH data / 선택한 글꼴과 MATH 데이터
     * @param glyph glyph ID / 글리프 ID
     * @return position metrics with fallbacks / 대체값을 포함한 위치 치수
     */
    static MathGlyphPosition of(MathFontMetrics font, int glyph) {
        if (font.data == null) {
            return EMPTY;
        }
        double size = font.font.getSize2D();
        return new MathGlyphPosition(font.data.italicCorrection(glyph, size), font.data.topAccent(glyph, size));
    }

    /**
     * Finds the drawn operator variant or the styled single character of an operand.
     * 항에서 그리는 연산자 변형이나 스타일을 적용한 한 글자를 찾는다.
     * @param box the operand / 항
     * @return its glyph metrics or fallbacks / 글리프 치수 또는 대체값
     */
    static MathGlyphPosition of(LayoutBox box) {
        if (box.mathOperator != null) {
            return box.mathOperator.position();
        }
        if (box.items == null || (!MathLayout.isElement(box, "mi") && !MathLayout.isElement(box, "mn")
                && !MathLayout.isElement(box, "mtext") && !MathLayout.isElement(box, "ms"))) {
            return EMPTY;
        }
        InlineItem text = null;
        // 요소나 줄바꿈을 포함하거나 두 조각 이상인 항에는 단일 글리프 보정을 적용하지 않는다.
        for (InlineItem item : box.items) {
            if (item.kind != InlineItem.Kind.TEXT) {
                return EMPTY;
            }
            if (item.text.trim().length() == 0) {
                continue;
            }
            if (text != null) {
                return EMPTY;
            }
            text = item;
        }
        if (text == null) {
            return EMPTY;
        }
        return of(box, TextTransform.apply(text.text, text.style.keyword(Prop.TEXT_TRANSFORM)).trim());
    }

    /**
     * Resolves the selected font and glyph for an already transformed token.
     * 이미 변환된 토큰에서 선택된 글꼴과 글리프를 찾는다.
     * @param box the token box / 토큰 상자
     * @param text transformed token text / 변환된 토큰 텍스트
     * @return glyph placement metrics or fallbacks / 글리프 위치 치수 또는 대체값
     */
    static MathGlyphPosition of(LayoutBox box, String text) {
        if (text.codePointCount(0, text.length()) != 1) {
            return EMPTY;
        }
        MathFontMetrics font = FontResolver.math(box.style, text);
        if (font.data == null || !font.font.canDisplay(text.codePointAt(0))) {
            return EMPTY;
        }
        int glyph = font.font.createGlyphVector(FontResolver.FRC, text).getGlyphCode(0);
        return of(font, glyph);
    }

    /**
     * Finds the single text fragment holding the operand's shaped glyph.
     * 항에서 조형된 글리프를 담은 단일 텍스트 조각을 찾는다.
     * @param box the laid-out operand / 배치한 항
     * @return the text fragment or null / 텍스트 조각. 없으면 null
     */
    static LayoutBox fragment(LayoutBox box) {
        LayoutBox core = box.mathOperator == null ? box : box.mathOperator.coreBox();
        if (core.children.size() != 1) {
            return null;
        }
        LayoutBox line = core.children.get(0);
        if (line.type != LayoutBox.Type.LINE || line.children.size() != 1) {
            return null;
        }
        LayoutBox text = line.children.get(0);
        return text.type == LayoutBox.Type.TEXT ? text : null;
    }
}
