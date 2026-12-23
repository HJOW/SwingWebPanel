package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * The workaround path of {@link PdfSafeFill} paints what a direct fill paints, on an image of any size.
 * <p>
 * {@link PdfSafeFill} 의 우회 경로는 어떤 크기의 그림에서도 직접 채우기와 같은 것을 칠한다.
 */
public final class PdfSafeFillTest {
    /** Creates the suite. 시험 모음을 만든다. */
    public PdfSafeFillTest() {
    }

    /**
     * Blend painting through a temporary image equals direct painting; an image created earlier with another size does not matter.
     * <p>
     * 임시 그림을 거친 혼합 그리기는 직접 그리기와 같고, 먼저 만든 다른 크기의 그림은 영향을 주지 않는다.
     */
    public void testThroughImageEqualsDirectFill() {
        BufferedImage small = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
        small.createGraphics().dispose();
        Rectangle2D inside = new Rectangle2D.Double(20.25, 12.5, 30, 10);
        BufferedImage direct = paint(inside, false);
        BufferedImage through = paint(inside, true);
        // 모든 화소의 채널을 비교한다. 덮임을 알파에 먼저 곱하므로 가장자리에서 2 이내의 반올림 차이가 있다.
        for (int y = 0; y < direct.getHeight(); y++) {
            for (int x = 0; x < direct.getWidth(); x++) {
                // 알파와 색 채널을 하나씩 비교한다.
                for (int shift = 0; shift <= 24; shift += 8) {
                    int difference = (direct.getRGB(x, y) >>> shift & 255) - (through.getRGB(x, y) >>> shift & 255);
                    Check.isTrue(Math.abs(difference) <= 2, "pixel " + x + "," + y + " channel " + shift + " differs by " + difference);
                }
            }
        }
        BufferedImage edge = paint(new Ellipse2D.Double(40, 10, 60, 40), true);
        Check.isTrue((edge.getRGB(63, 27) >>> 24) > 0, "painted up to the right and bottom edge");
    }

    /**
     * Fills a shape with a Screen composite over a colored 64 x 28 image.
     * <p>
     * 색이 있는 64 x 28 그림 위에 Screen 합성으로 도형을 채운다.
     *
     * @param shape   the shape / 도형
     * @param through true for the temporary image path / 임시 그림 경로이면 true
     * @return the image / 그림
     */
    private static BufferedImage paint(java.awt.Shape shape, boolean through) {
        BufferedImage image = new BufferedImage(64, 28, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setColor(new Color(40, 80, 120, 160));
            g.fillRect(0, 0, 64, 28);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setComposite(PdfBlendComposite.create(PdfBlendMode.SCREEN, .5f, new PdfContent(null), 0));
            g.setColor(new Color(200, 60, 30));
            if (through) {
                PdfSafeFill.paintThroughImage(g, new Rectangle(64, 28), shape, false);
            } else {
                g.fill(shape);
            }
        } finally {
            g.dispose();
        }
        return image;
    }
}
