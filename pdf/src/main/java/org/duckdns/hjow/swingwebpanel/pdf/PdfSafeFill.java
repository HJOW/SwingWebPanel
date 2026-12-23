package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Composite;
import java.awt.CompositeContext;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.awt.image.ColorModel;
import java.awt.image.Raster;
import java.awt.image.RasterFormatException;
import java.awt.image.WritableRaster;

/**
 * Fills and draws paths while avoiding two faults of the renderer of OpenJDK 6. It throws <code>NullPointerException</code> when a path is
 * filled with an empty clip, and <code>RasterFormatException</code> when an anti-aliased shape reaches the right or bottom edge of the image
 * under a composite of the application such as the PDF blend modes. Use {@link #fill} and {@link #draw} in place of the methods of
 * <code>Graphics2D</code>.
 * <p>
 * OpenJDK 6 렌더러의 결함 두 가지를 피하며 경로를 채우고 긋는다. 그 렌더러는 빈 클립에서 경로를 채우면 <code>NullPointerException</code> 을,
 * PDF 혼합 모드처럼 응용 프로그램의 합성기를 쓰면서 안티앨리어싱 도형이 그림의 오른쪽이나 아래 끝에 닿으면 <code>RasterFormatException</code> 을
 * 던진다. <code>Graphics2D</code> 의 메서드 대신 {@link #fill} 과 {@link #draw} 를 쓴다.
 */
final class PdfSafeFill {
    /** Whether this JRE fails on application composites at the image edge. 이 JRE 가 그림 끝에서 응용 합성기에 실패하는지 여부. */
    private static final boolean EDGE_FAULT = detectEdgeFault();

    /** No instances. 인스턴스를 만들지 않는다. */
    private PdfSafeFill() {
    }

    /**
     * Fills a shape.
     * <p>
     * 도형을 채운다.
     *
     * @param target  the graphics / 그래픽스
     * @param surface the image the graphics paints into, or null if unknown / 그래픽스가 칠하는 그림. 모르면 null
     * @param shape   the shape in user space / 사용자 공간의 도형
     */
    static void fill(Graphics2D target, BufferedImage surface, Shape shape) {
        paint(target, surface, shape, false);
    }

    /**
     * Draws the outline of a shape with the current stroke.
     * <p>
     * 현재 획으로 도형의 외곽선을 긋는다.
     *
     * @param target  the graphics / 그래픽스
     * @param surface the image the graphics paints into, or null if unknown / 그래픽스가 칠하는 그림. 모르면 null
     * @param shape   the shape in user space / 사용자 공간의 도형
     */
    static void draw(Graphics2D target, BufferedImage surface, Shape shape) {
        paint(target, surface, shape, true);
    }

    /**
     * Paints a shape, going through a temporary image if this JRE would fail with the current composite.
     * <p>
     * 도형을 칠한다. 현재 합성기로 이 JRE 가 실패할 수 있으면 임시 그림을 거친다.
     *
     * @param target  the graphics / 그래픽스
     * @param surface the image the graphics paints into, or null / 그래픽스가 칠하는 그림. 없으면 null
     * @param shape   the shape in user space / 사용자 공간의 도형
     * @param stroke  true to draw the outline / 외곽선을 그으면 true
     */
    private static void paint(Graphics2D target, BufferedImage surface, Shape shape, boolean stroke) {
        Rectangle clip = target.getClipBounds();
        if (clip != null && clip.isEmpty()) {
            return;
        }
        // 크기는 그림에서 읽는다. BufferedImage 의 GraphicsConfiguration 경계는 같은 종류의 첫 그림 크기를 돌려줄 수 있다.
        boolean through = EDGE_FAULT && surface != null && target.getComposite() instanceof PdfBlendComposite
                && target.getRenderingHint(RenderingHints.KEY_ANTIALIASING) == RenderingHints.VALUE_ANTIALIAS_ON;
        if (through) {
            paintThroughImage(target, new Rectangle(surface.getWidth(), surface.getHeight()), shape, stroke);
        } else if (stroke) {
            target.draw(shape);
        } else {
            target.fill(shape);
        }
    }

    /**
     * Paints the shape with its coverage into a temporary image under the normal composite, then applies the composite with that image.
     * The blend functions are linear in the source alpha, so the result is the same as painting the shape directly.
     * <p>
     * 도형을 덮임과 함께 보통 합성으로 임시 그림에 칠한 뒤 그 그림에 합성기를 적용한다. 혼합 함수는 원본 알파에 대해 선형이므로 직접 칠한 결과와 같다.
     *
     * @param target  the graphics / 그래픽스
     * @param surface the bounds of the image being painted / 칠하는 그림의 경계
     * @param shape   the shape in user space / 사용자 공간의 도형
     * @param stroke  true to draw the outline / 외곽선을 그으면 true
     */
    static void paintThroughImage(Graphics2D target, Rectangle surface, Shape shape, boolean stroke) {
        AffineTransform transform = target.getTransform();
        Shape clip = target.getClip();
        Rectangle area = transform.createTransformedShape(shape.getBounds2D()).getBounds();
        int margin = 2;
        if (stroke) {
            Stroke line = target.getStroke();
            if (line instanceof BasicStroke) {
                BasicStroke basic = (BasicStroke) line;
                double scale = Math.abs(transform.getScaleX()) + Math.abs(transform.getScaleY()) + Math.abs(transform.getShearX())
                        + Math.abs(transform.getShearY());
                double reach = basic.getLineWidth() * scale * Math.max(1, basic.getMiterLimit());
                margin += (int) Math.min(surface.width + surface.height, Math.ceil(reach));
            }
        }
        area.grow(margin, margin);
        area = area.intersection(surface);
        if (clip != null) {
            area = area.intersection(transform.createTransformedShape(clip).getBounds());
        }
        if (area.isEmpty()) {
            return;
        }
        BufferedImage cover = new BufferedImage(area.width, area.height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D painter = cover.createGraphics();
        try {
            painter.setRenderingHints(target.getRenderingHints());
            painter.setPaint(target.getPaint());
            painter.setStroke(target.getStroke());
            painter.setComposite(AlphaComposite.SrcOver);
            painter.translate(-area.x, -area.y);
            painter.transform(transform);
            if (clip != null) {
                painter.clip(clip);
            }
            if (stroke) {
                painter.draw(shape);
            } else {
                painter.fill(shape);
            }
        } finally {
            painter.dispose();
        }
        Graphics2D output = (Graphics2D) target.create();
        try {
            output.setTransform(new AffineTransform());
            output.drawImage(cover, area.x, area.y, null);
        } finally {
            output.dispose();
        }
    }

    /**
     * Tries the failing combination once on a small image.
     * <p>
     * 실패하는 조합을 작은 그림에서 한 번 시도한다.
     *
     * @return true if this JRE fails / 이 JRE 가 실패하면 true
     */
    private static boolean detectEdgeFault() {
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Graphics2D probe = image.createGraphics();
        try {
            probe.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            probe.setComposite(new Copy());
            Path2D.Float square = new Path2D.Float(new Rectangle(0, 0, 16, 16));
            probe.fill(square);
            return false;
        } catch (RasterFormatException e) {
            return true;
        } finally {
            probe.dispose();
        }
    }

    /** A composite that keeps the backdrop, used only to probe the JRE. JRE 를 확인하는 데만 쓰는, 배경을 그대로 두는 합성기. */
    private static final class Copy implements Composite, CompositeContext {
        /** Returns this context. 이 문맥을 반환한다.
         * @param source source colour model / 원본 색 모델
         * @param destination destination colour model / 대상 색 모델
         * @param hints rendering hints / 렌더링 힌트
         * @return this object / 이 객체 */
        public CompositeContext createContext(ColorModel source, ColorModel destination, RenderingHints hints) {
            return this;
        }

        /** Copies the backdrop to the output. 배경을 출력에 복사한다.
         * @param source source raster / 원본 래스터
         * @param backdrop backdrop raster / 배경 래스터
         * @param output output raster / 출력 래스터 */
        public void compose(Raster source, Raster backdrop, WritableRaster output) {
            output.setRect(backdrop);
        }

        /** Nothing to release. 해제할 것이 없다. */
        public void dispose() {
        }
    }
}
