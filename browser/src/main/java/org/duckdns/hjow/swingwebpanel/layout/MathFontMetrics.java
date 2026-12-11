package org.duckdns.hjow.swingwebpanel.layout;

import java.awt.Font;

/**
 * Combines the selected formula font with any available OpenType math metrics.
 * 선택한 수식 글꼴과 읽을 수 있는 OpenType 수식 치수를 함께 다룬다.
 */
final class MathFontMetrics {

    /** The Java2D font selected for the formula. 수식에 선택한 Java2D 글꼴. */
    final Font font;
    /** OpenType data of that font, or null when unavailable. 해당 글꼴의 OpenType 데이터. 없으면 null. */
    final MathFontData data;

    /**
     * Stores the selected font and its math data. 선택한 글꼴과 수식 데이터를 보관한다.
     * @param font the selected Java2D font / 선택한 Java2D 글꼴
     * @param data the font's math data or null / 글꼴의 수식 데이터. 없으면 null
     */
    MathFontMetrics(Font font, MathFontData data) {
        this.font = font;
        this.data = data;
    }

    /**
     * Resolves a metric or uses the supplied fallback. 치수를 계산하며 없으면 주어진 대체값을 쓴다.
     * @param name metric to resolve / 계산할 치수
     * @param fallback CSS pixel value used in the absence of MATH / MATH가 없을 때의 CSS 픽셀 값
     * @return the metric in CSS pixels / CSS 픽셀 단위 치수
     */
    double value(MathFontData.Metric name, double fallback) {
        return data == null ? fallback : data.value(name, font.getSize2D());
    }

    /**
     * Obtains the height of the Latin x glyph for fallback calculations. 대체 계산에 쓸 라틴 소문자 x의 높이를 얻는다.
     * @return glyph height in CSS pixels / CSS 픽셀 단위 글리프 높이
     */
    double xHeight() {
        return font.createGlyphVector(FontResolver.FRC, "x").getVisualBounds().getHeight();
    }

    /**
     * Resolves the math axis above the alphabetic baseline. 알파벳 기준선 위의 수학 축을 구한다.
     * @return axis height in CSS pixels / CSS 픽셀 단위 수학 축의 높이
     */
    double axis() {
        return data == null ? xHeight() / 2 : data.value(MathFontData.Metric.AXIS_HEIGHT, font.getSize2D());
    }

    /**
     * Reads the font's underline thickness for fallback spacing and rules. 대체 간격과 선에 쓰는 글꼴의 밑줄 굵기를 읽는다.
     * @return rule thickness in CSS pixels / CSS 픽셀 단위 선 굵기
     */
    double defaultRule() {
        return font.getLineMetrics("x", FontResolver.FRC).getUnderlineThickness();
    }
}
