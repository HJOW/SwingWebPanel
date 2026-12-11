package org.duckdns.hjow.swingwebpanel.layout;

import java.awt.Font;
import java.awt.Shape;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.nio.ByteBuffer;

/**
 * A validated sequence of OpenType math glyph parts and the connector geometry used to join them.
 * 유효성을 확인한 OpenType 수식 글리프 부품과 연결부의 기하이다.
 */
final class MathGlyphAssembly {

    /** Maximum number of parts drawn for one glyph. 글리프 한 개에 그릴 수 있는 최대 부품 수. */
    private static final int MAX_PARTS = 4096;
    /** Maximum number of original parts accepted in one construction. 조립 기록 하나에서 읽는 원래 부품 수 상한. */
    private static final int MAX_RECORDS = 1024;
    /** The parts in font order. 글꼴 순서의 부품. */
    private final Part[] parts;
    /** Smallest connector overlap in design units. 디자인 단위의 최소 연결부 겹침. */
    private final int minimumOverlap;
    /** Number of design units in one em. em당 디자인 단위 수. */
    private final int unitsPerEm;
    /** Assembly-wide italic correction in design units. 디자인 단위의 조립 기울임 보정. */
    private final int italic;

    /** One glyph part with its two connectors, advance and extender flag. 연결부 두 개와 진행 치수 및 반복 여부를 갖는 글리프 부품. */
    private static final class Part {
        /** Part glyph ID. 부품 글리프 ID. */
        final int id;
        /** Start connector length. 시작 연결부 길이. */
        final int start;
        /** End connector length. 끝 연결부 길이. */
        final int end;
        /** Full design-unit advance. 디자인 단위의 전체 진행 길이. */
        final int advance;
        /** Whether the part can repeat or be omitted. 반복 또는 생략할 수 있는 부품인지 여부. */
        final boolean extender;

        /**
         * Reads one validated range of the assembly table. 조립 표의 범위를 확인한 한 부품을 읽는다.
         * @param table the bounded MATH table / 범위가 제한된 MATH 표
         * @param pos the record position / 레코드 위치
         */
        Part(ByteBuffer table, int pos) {
            id = table.getShort(pos) & 0xffff;
            start = table.getShort(pos + 2) & 0xffff;
            end = table.getShort(pos + 4) & 0xffff;
            advance = table.getShort(pos + 6) & 0xffff;
            extender = (table.getShort(pos + 8) & 1) != 0;
        }
    }

    /**
     * Holds the input parts and design-space parameters. 입력 부품과 디자인 단위의 변수를 보관한다.
     * @param parts the validated parts / 검증한 부품
     * @param minimumOverlap smallest allowed overlap / 최소 허용 겹침
     * @param unitsPerEm design units per em / em당 디자인 단위
     * @param italic assembly italic correction / 조립 기울임 보정
     */
    private MathGlyphAssembly(Part[] parts, int minimumOverlap, int unitsPerEm, int italic) {
        this.parts = parts;
        this.minimumOverlap = minimumOverlap;
        this.unitsPerEm = unitsPerEm;
        this.italic = italic;
    }

    /**
     * Reads an assembly subtable and rejects out-of-range connector lengths.
     * 조립 부표를 읽고 부품 길이를 벗어난 연결부는 거부한다.
     * @param table the bounded MATH table / 범위가 제한된 MATH 표
     * @param at position of the assembly record / 조립 레코드 위치
     * @param minimumOverlap smallest allowed overlap / 최소 허용 겹침
     * @param unitsPerEm design units per em / em당 디자인 단위
     * @return the assembly or null if invalid / 조립 기록. 잘못됐으면 null
     */
    static MathGlyphAssembly read(ByteBuffer table, int at, int minimumOverlap, int unitsPerEm) {
        if (at < 0 || at > table.limit() - 6) {
            return null;
        }
        int count = table.getShort(at + 4) & 0xffff;
        if (count == 0 || count > MAX_RECORDS || at + 6 > table.limit() - count * 10) {
            return null;
        }
        Part[] parts = new Part[count];
        int growth = 0;
        // 연결부의 범위와 반복 부품이 실제로 늘이는 길이를 확인한다.
        for (int i = 0; i < count; i++) {
            Part part = new Part(table, at + 6 + i * 10);
            if (part.start > part.advance || part.end > part.advance) {
                return null;
            }
            parts[i] = part;
            if (part.extender) {
                growth += part.advance - minimumOverlap;
            }
        }
        return growth > 0 ? new MathGlyphAssembly(parts, minimumOverlap, unitsPerEm, table.getShort(at)) : null;
    }

    /**
     * Builds a compound outline using equal overlap and the minimum extender repetitions.
     * 동일한 연결부 겹침과 최소 반복 횟수를 적용해 합성 윤곽을 만든다.
     * @param font the source font / 원본 글꼴
     * @param inline whether the parts grow horizontally / 가로로 늘이는 부품인지 여부
     * @param target target extent in pixels / 픽셀 단위의 목표 치수
     * @return a compound glyph or null if its parts are unusable / 합성 글리프. 부품을 쓸 수 없으면 null
     */
    MathGlyph shape(Font font, boolean inline, double target) {
        double unit = font.getSize2D() / unitsPerEm;
        double targetUnits = target / unit;
        int fixedCount = 0;
        int repeatCount = 0;
        int fixedAdvance = 0;
        int repeatAdvance = 0;
        // 고정 부품과 반복 부품을 나누어 전체 길이와 반복당 증가량을 얻는다.
        for (Part part : parts) {
            if (part.extender) {
                repeatCount++;
                repeatAdvance += part.advance;
            } else {
                fixedCount++;
                fixedAdvance += part.advance;
            }
        }
        double growth = repeatAdvance - minimumOverlap * (double) repeatCount;
        double needed = (targetUnits - fixedAdvance + minimumOverlap * (fixedCount - 1)) / growth;
        int repetitions = Math.max(fixedCount == 0 ? 1 : 0, (int) Math.ceil(needed));
        long count = fixedCount + (long) repetitions * repeatCount;
        if (count > MAX_PARTS) {
            return null;
        }
        double advance = fixedAdvance + (double) repetitions * repeatAdvance;
        double overlap = count <= 1 ? 0 : (advance - targetUnits) / (count - 1);
        int maxOverlap = Integer.MAX_VALUE;
        int previousEnd = -1;
        // 실제로 배치하는 부품 사이에서만 쓸 수 있는 겹침의 상한을 정한다.
        for (Part part : parts) {
            int times = part.extender ? repetitions : 1;
            if (times == 0) {
                continue;
            }
            if (previousEnd >= 0) {
                maxOverlap = Math.min(maxOverlap, Math.min(previousEnd, part.start));
            }
            if (times > 1) {
                maxOverlap = Math.min(maxOverlap, Math.min(part.start, part.end));
            }
            previousEnd = part.end;
        }
        // 첫·끝 바깥 연결부는 길이 0을 허용하되 실제로 만나는 연결부는 겹쳐야 한다.
        if (maxOverlap < minimumOverlap) {
            return null;
        }
        overlap = Math.max(minimumOverlap, Math.min(maxOverlap, overlap));
        double extent = (advance - overlap * (count - 1)) * unit;
        double offset = 0;
        double width = 0;
        Path2D.Double path = new Path2D.Double();
        // 가로 부품은 왼쪽에서 오른쪽으로, 세로 부품은 아래에서 위로 배치한다.
        for (Part part : parts) {
            int times = part.extender ? repetitions : 1;
            if (times == 0) {
                continue;
            }
            if (part.id >= font.getNumGlyphs() || part.id == font.getMissingGlyphCode()) {
                return null;
            }
            GlyphVector vector = font.createGlyphVector(FontResolver.FRC, new int[] { part.id });
            Shape piece = vector.getGlyphOutline(0);
            width = Math.max(width, vector.getGlyphMetrics(0).getAdvanceX());
            double bottom = piece.getBounds2D().getMaxY();
            // 반복 부품에는 동일한 윤곽을 재사용한다.
            for (int i = 0; i < times; i++) {
                double x = inline ? offset : 0;
                double y = inline ? 0 : -offset - bottom;
                path.append(AffineTransform.getTranslateInstance(x, y).createTransformedShape(piece), false);
                offset += (part.advance - overlap) * unit;
            }
        }
        Rectangle2D bounds = path.getBounds2D();
        if (bounds.isEmpty()) {
            return null;
        }
        MathGlyphPosition position = new MathGlyphPosition(italic * unit, Double.NaN);
        return inline ? new MathGlyph(path, extent, bounds.getHeight(), position) : new MathGlyph(path, width, extent, position);
    }

    /**
     * Returns the maximum inline glyph advance of a vertical assembly.
     * 세로 조립 부품 글리프의 최대 인라인 진행 너비를 반환한다.
     * @param font the source font / 원본 글꼴
     * @return maximum advance / 최대 진행 너비
     */
    double width(Font font) {
        double width = 0;
        // 범위를 벗어난 글리프는 너비 계산에서 제외한다.
        for (Part part : parts) {
            if (part.id < font.getNumGlyphs() && part.id != font.getMissingGlyphCode()) {
                GlyphVector vector = font.createGlyphVector(FontResolver.FRC, new int[] { part.id });
                width = Math.max(width, vector.getGlyphMetrics(0).getAdvanceX());
            }
        }
        return width;
    }
}
