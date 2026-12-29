package org.duckdns.hjow.swingwebpanel.layout;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Width and drawing of text with combining marks, including the monospaced font for which OpenJDK 6 on Linux reports no width.
 * <p>
 * Linux 의 OpenJDK 6 이 너비를 0 으로 알리는 고정폭 글꼴을 포함한, 결합 문자 텍스트의 너비와 그리기.
 */
public class CombiningMarksTest {
    /** Rejects calls that would enter the affected font layout engine.
     * 문제가 있는 글꼴 배치 엔진으로 진입하는 호출을 검출한다. */
    public void testMarkedWidthAvoidsWindowsSixLayout() {
        if (!"1.6".equals(System.getProperty("java.specification.version"))
                || !System.getProperty("os.name", "").startsWith("Windows")) {
            return;
        }
        Font font = new Font(Font.MONOSPACED, Font.PLAIN, 20) {
            /** Rejects marked strings. / 결합 문자열 측정을 거부한다. */
            public java.awt.geom.Rectangle2D getStringBounds(String text, java.awt.font.FontRenderContext context) {
                if (MARKED.equals(text)) throw new AssertionError("unsafe native layout");
                return super.getStringBounds(text, context);
            }
        };
        Check.isTrue(CombiningMarks.isLost(font, MARKED), "manual drawing required");
        Check.isTrue(!CombiningMarks.isLost(font, "ea"), "plain text unchanged");
        Check.isTrue(Math.abs(CombiningMarks.advance(font, MARKED) - CombiningMarks.advance(font, "ea")) < 0.5,
                "same advance for the two base glyphs");
    }

    /** The test text: e and a with combining marks. 시험 텍스트: 결합 부호가 있는 e 와 a. */
    private static final String MARKED = "e" + (char) 0x301 + "a" + (char) 0x308;

    /**
     * Creates the suite.
     * <p>
     * 스위트를 만든다.
     */
    public CombiningMarksTest() {
    }

    /**
     * A text with marks is at least as wide as its base characters.
     * <p>
     * 부호가 있는 텍스트는 적어도 기본 글자만큼 넓다.
     */
    public void testAdvanceKeepsTheBaseWidth() {
        // 논리 글꼴마다 확인한다.
        for (String family : new String[] { Font.MONOSPACED, Font.SERIF, Font.SANS_SERIF }) {
            Font f = new Font(family, Font.PLAIN, 20);
            double base = CombiningMarks.advance(f, "ea");
            double marked = CombiningMarks.advance(f, MARKED);
            Check.isTrue(marked > base - 0.5, family + ": " + marked + " < " + base);
        }
    }

    /**
     * The fallback drawing paints both characters side by side.
     * <p>
     * 대체 그리기는 두 글자를 나란히 칠한다.
     */
    public void testDrawPaintsBothCharacters() {
        Font f = new Font(Font.MONOSPACED, Font.PLAIN, 20);
        BufferedImage image = new BufferedImage(100, 40, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setColor(Color.BLACK);
        CombiningMarks.draw(g, MARKED, f, 10, 28, 0, 0);
        g.dispose();
        int right = -1;
        // 칠해진 화소의 가장 오른쪽 열을 찾는다.
        for (int x = 0; x < 100; x++) {
            for (int y = 0; y < 40; y++) {
                if ((image.getRGB(x, y) >>> 24) > 64) {
                    right = x;
                }
            }
        }
        double one = CombiningMarks.advance(f, "e");
        Check.isTrue(right > 10 + one, "the second character is to the right of the first: " + right);
        Check.isTrue(right < 10 + 2 * one + 2, "the marks take no own cell: " + right);
    }
}
