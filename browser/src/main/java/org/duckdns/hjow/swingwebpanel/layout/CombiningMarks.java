package org.duckdns.hjow.swingwebpanel.layout;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.font.GlyphVector;

/**
 * Measures and draws text with combining marks on a JRE whose layout engine loses such text: with the <code>Monospaced</code> font of
 * OpenJDK 6 on Linux, <code>getStringBounds</code> returns no width for a base character with a combining mark, and drawing overlaps the
 * following characters. Where the measured width is smaller than that of the base characters, the glyphs are placed one by one without the
 * layout engine and each mark is drawn over its base.
 * <p>
 * 배치 엔진이 결합 문자가 있는 텍스트를 잃는 JRE 에서 그런 텍스트를 재고 그린다. Linux 의 OpenJDK 6 에서 <code>Monospaced</code> 글꼴은 결합
 * 부호가 붙은 기본 글자의 <code>getStringBounds</code> 너비를 0 으로 돌려주고 뒤 글자와 겹쳐 그린다. 잰 너비가 기본 글자들의 너비보다 작으면 배치
 * 엔진 없이 글리프를 하나씩 놓고 부호를 기본 글자 위에 그린다.
 */
public final class CombiningMarks {
    /** Bypasses a Windows JRE 6 crash before measuring marked text.
     * Windows JRE 6에서 결합 문자를 재기 전에 배치 엔진의 충돌을 피한다. */
    private static final boolean MANUAL_MARKS = "1.6".equals(System.getProperty("java.specification.version"))
            && System.getProperty("os.name", "").startsWith("Windows");

    /** No instances. 인스턴스를 만들지 않는다. */
    private CombiningMarks() {
    }

    /**
     * Tells whether the JRE loses a part of the width of a text with combining marks.
     * <p>
     * JRE 가 결합 문자가 있는 텍스트의 너비 일부를 잃는지 알려 준다.
     *
     * @param f the font / 글꼴
     * @param s the text / 텍스트
     * @return true if {@link #draw} and {@link #advance} must place the glyphs / {@link #draw} 와 {@link #advance} 가 글리프를 직접 놓아야 하면 true
     */
    public static boolean isLost(Font f, String s) {
        // 문제가 있는 환경에서 그리기 경로를 선택할 때도 배치 엔진을 부르지 않는다.
        return hasMark(s) && (MANUAL_MARKS || f.getStringBounds(s, FontResolver.FRC).getWidth() < baseAdvance(f, s) - 0.5);
    }

    /**
     * Returns the advance of a text that the JRE can lay out itself (no complex script), replacing a lost width.
     * <p>
     * JRE 가 스스로 배치할 수 있는 텍스트(복합 문자 체계가 아닌 것)의 진행 너비를 반환하며, 잃은 너비는 바로잡는다.
     *
     * @param f the font / 글꼴
     * @param s the text / 텍스트
     * @return the advance in pixels / 진행 너비(px)
     */
    public static double advance(Font f, String s) {
        if (!hasMark(s)) {
            return f.getStringBounds(s, FontResolver.FRC).getWidth();
        }
        double base = baseAdvance(f, s);
        // 6u45의 fontmanager.dll이 기본 글자와 결합 부호를 함께 잴 때 JVM을 종료할 수 있다.
        if (MANUAL_MARKS) {
            return base;
        }
        double width = f.getStringBounds(s, FontResolver.FRC).getWidth();
        return width < base - 0.5 ? base : width;
    }

    /**
     * Draws a text with its baseline origin at (x, baseline), placing every base character itself and its marks over it.
     * <p>
     * 기준선 원점이 (x, baseline) 인 텍스트를 그린다. 기본 글자를 직접 놓고 부호를 그 위에 그린다.
     *
     * @param g             the graphics / 그래픽스
     * @param s             the text / 텍스트
     * @param f             the font / 글꼴
     * @param x             left edge / 왼쪽 가장자리
     * @param baseline      baseline y / 기준선 y
     * @param letterSpacing extra space after every base character / 모든 기본 글자 뒤의 간격
     * @param wordSpacing   extra space after every space / 모든 공백 뒤의 간격
     */
    public static void draw(Graphics2D g, String s, Font f, double x, double baseline, double letterSpacing, double wordSpacing) {
        double pen = x;
        double base = 0;
        double baseX = x;
        int i = 0;
        // 코드 포인트를 차례로 그리며 부호는 앞 기본 글자의 자리에 겹친다.
        while (i < s.length()) {
            int cp = s.codePointAt(i);
            GlyphVector glyph = f.createGlyphVector(FontResolver.FRC, Character.toChars(cp));
            double width = glyph.getGlyphMetrics(0).getAdvance();
            if (isMark(cp)) {
                // 폭이 있는 부호 글리프는 기본 글자 칸에, 폭이 0 인 부호 글리프는 기본 글자 뒤에 두면 글자 위에 놓인다.
                g.drawGlyphVector(glyph, (float) (width > 0 ? baseX : baseX + base), (float) baseline);
            } else {
                g.drawGlyphVector(glyph, (float) pen, (float) baseline);
                baseX = pen;
                base = width;
                pen += width + letterSpacing + (cp == ' ' ? wordSpacing : 0);
            }
            i += Character.charCount(cp);
        }
    }

    /**
     * Returns the sum of the advances of the glyphs that are not combining marks.
     * <p>
     * 결합 부호가 아닌 글리프의 진행 너비 합을 반환한다.
     *
     * @param f the font / 글꼴
     * @param s the text / 텍스트
     * @return the advance / 진행 너비
     */
    private static double baseAdvance(Font f, String s) {
        double sum = 0;
        int i = 0;
        // 부호를 뺀 코드 포인트의 너비를 더한다.
        while (i < s.length()) {
            int cp = s.codePointAt(i);
            if (!isMark(cp)) {
                sum += f.createGlyphVector(FontResolver.FRC, Character.toChars(cp)).getGlyphMetrics(0).getAdvance();
            }
            i += Character.charCount(cp);
        }
        return sum;
    }

    /**
     * Tells whether a text has a combining mark.
     * <p>
     * 텍스트에 결합 부호가 있는지 알려 준다.
     *
     * @param s the text / 텍스트
     * @return true if it has one / 있으면 true
     */
    private static boolean hasMark(String s) {
        // 결합 부호가 하나라도 있는지 찾는다.
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0x0300 && isMark(c)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Tells whether a code point is a combining mark.
     * <p>
     * 코드 포인트가 결합 부호인지 알려 준다.
     *
     * @param cp the code point / 코드 포인트
     * @return true if it is a mark / 부호이면 true
     */
    private static boolean isMark(int cp) {
        int type = Character.getType(cp);
        return type == Character.NON_SPACING_MARK || type == Character.ENCLOSING_MARK || type == Character.COMBINING_SPACING_MARK;
    }
}
