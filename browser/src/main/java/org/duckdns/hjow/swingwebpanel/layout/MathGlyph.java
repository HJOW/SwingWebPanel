package org.duckdns.hjow.swingwebpanel.layout;

import java.awt.Shape;
import java.awt.font.GlyphVector;

/**
 * A shaped OpenType math glyph with its advance dimensions.
 * 진행 치수를 갖는 OpenType 수식 글리프의 윤곽이다.
 */
final class MathGlyph {

    /** The native or assembled outline in glyph coordinates. 글리프 좌표계의 원래 또는 조립 윤곽. */
    final Shape outline;
    /** The advance along the inline axis. 인라인 축의 진행 너비. */
    final double inlineSize;
    /** The height along the block axis. 블록 축의 높이. */
    final double blockSize;
    /** Position metrics of the chosen glyph or assembly. 선택한 글리프 또는 조립 윤곽의 위치 치수. */
    final MathGlyphPosition position;

    /**
     * Stores the outline and dimensions. 윤곽과 치수를 보관한다.
     * @param outline the glyph path / 글리프 경로
     * @param inlineSize its advance width / 진행 너비
     * @param blockSize its block dimension / 블록 높이
     * @param position its placement metrics / 위치 치수
     */
    MathGlyph(Shape outline, double inlineSize, double blockSize, MathGlyphPosition position) {
        this.outline = outline;
        this.inlineSize = inlineSize;
        this.blockSize = blockSize;
        this.position = position;
    }

    /**
     * Selects or assembles a stretched glyph from the selected font when supported.
     * 선택된 글꼴이 지원하면 늘인 글리프를 고르거나 조립한다.
     * @param metrics the selected font and MATH data / 선택한 글꼴과 MATH 데이터
     * @param original the original glyph ID / 원본 글리프 ID
     * @param inline whether to stretch inline / 인라인 축으로 늘이는지 여부
     * @param target the requested extent in CSS pixels / CSS 픽셀 단위의 목표 크기
     * @return the shaped glyph or null if no construction was usable / 그릴 글리프. 쓸 수 없으면 null
     */
    static MathGlyph stretch(MathFontMetrics metrics, int original, boolean inline, double target) {
        if (metrics.data == null || !metrics.data.hasConstruction(original, inline)) {
            return null;
        }
        MathGlyph glyph = nativeGlyph(metrics, original);
        if (!glyph.outline.getBounds2D().isEmpty() && (inline ? glyph.inlineSize : glyph.blockSize) >= target) {
            return glyph;
        }
        int variant = metrics.data.variant(original, inline, target, metrics.font.getSize2D(), false);
        // 사용할 수 없는 변형은 조립 기록으로 대체한다.
        if (variant >= 0 && variant < metrics.font.getNumGlyphs() && variant != metrics.font.getMissingGlyphCode()) {
            MathGlyph alternate = nativeGlyph(metrics, variant);
            if (!alternate.outline.getBounds2D().isEmpty()) {
                return alternate;
            }
        }
        MathGlyphAssembly assembly = metrics.data.assembly(original, inline);
        MathGlyph assembled = assembly == null ? null : assembly.shape(metrics.font, inline, target);
        if (assembled != null) {
            return assembled;
        }
        // 조립할 수 없으면 크기가 부족해도 기록된 가장 큰 변형을 시도한다.
        int largest = metrics.data.variant(original, inline, Double.POSITIVE_INFINITY, metrics.font.getSize2D(), true);
        if (largest >= 0 && largest != variant && largest < metrics.font.getNumGlyphs()
                && largest != metrics.font.getMissingGlyphCode()) {
            MathGlyph alternate = nativeGlyph(metrics, largest);
            return alternate.outline.getBounds2D().isEmpty() ? null : alternate;
        }
        return null;
    }

    /**
     * Returns the preferred width of a glyph with block-axis constructions.
     * 블록 방향 변형·조립을 가진 글리프의 선호 너비를 구한다.
     * @param metrics selected font and data / 선택한 글꼴과 데이터
     * @param original the original glyph ID / 원본 글리프 ID
     * @return the preferred width, or NaN when no construction is available / 선호 너비. 쓸 수 있는 기록이 없으면 NaN
     */
    static double preferredWidth(MathFontMetrics metrics, int original) {
        if (metrics.data == null || !metrics.data.hasConstruction(original, false)) {
            return Double.NaN;
        }
        double width = nativeGlyph(metrics, original).inlineSize;
        int glyphs = metrics.font.getNumGlyphs();
        // 세로 변형 글리프 중 진행 너비의 최댓값을 선택한다.
        for (int id : metrics.data.variantIds(original, false)) {
            if (id >= 0 && id < glyphs) {
                width = Math.max(width, nativeGlyph(metrics, id).inlineSize);
            }
        }
        MathGlyphAssembly assembly = metrics.data.assembly(original, false);
        return assembly == null ? width : Math.max(width, assembly.width(metrics.font));
    }

    /**
     * Reads the selected glyph's native outline and advance.
     * 선택한 글리프의 원래 윤곽과 진행 너비를 구한다.
     * @param metrics the selected font metrics / 선택한 글꼴 치수
     * @param id glyph ID / 글리프 ID
     * @return native glyph dimensions / 원래 글리프 치수
     */
    static MathGlyph nativeGlyph(MathFontMetrics metrics, int id) {
        GlyphVector vector = metrics.font.createGlyphVector(FontResolver.FRC, new int[] { id });
        Shape outline = vector.getGlyphOutline(0);
        return new MathGlyph(outline, vector.getGlyphMetrics(0).getAdvanceX(), outline.getBounds2D().getHeight(), MathGlyphPosition.of(metrics, id));
    }
}
