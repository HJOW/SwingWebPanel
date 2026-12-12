package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;

/** Applies an aligned PDF image mask in bounded device-space tiles. / 좌표를 맞춘 PDF 이미지 마스크를 장치 공간의 제한된 타일에서 적용한다. */
final class PdfMaskedImage {
    /** Side length of a reused mask composition tile. / 재사용하는 마스크 합성 타일의 변 길이. */
    private static final int TILE = 96;

    /** Disallows construction of the static mask compositor. / 정적 마스크 합성기의 인스턴스 생성을 막는다. */
    private PdfMaskedImage() {
    }

    /** Draws the base and mask on the same unit square with independent sample grids. / 각각의 샘플 격자를 쓰는 원본과 마스크를 같은 단위 사각형 위에 그린다.
     * @param output page-space canvas with the caller's clip and opacity / 호출자의 자르기와 불투명도를 적용한 쪽 공간 그리기 대상
     * @param unitToPage transformation from the image unit square to page space / 이미지 단위 사각형에서 쪽 공간으로의 변환
     * @param base base image pixels / 원본 이미지 화소
     * @param baseInterpolate whether to interpolate base pixels / 원본 화소를 보간할지 여부
     * @param mask image carrying alpha derived from the user mask / 사용자 마스크에서 구한 알파를 가진 이미지
     * @param maskInterpolate whether to interpolate alpha samples / 알파 샘플을 보간할지 여부
     * @param content shared page work budget / 공용 쪽 작업 예산
     * @param offset caller source location / 호출자 원본 위치
     * @throws IOException on cancellation or excessive device pixel work / 중단 또는 과도한 장치 화소 작업 시
     */
    static void paint(Graphics2D output, AffineTransform unitToPage, BufferedImage base, boolean baseInterpolate, BufferedImage mask,
            boolean maskInterpolate, PdfContent content, long offset) throws IOException {
        AffineTransform unitToDevice = output.getTransform();
        unitToDevice.concatenate(unitToPage);
        Rectangle bounds = unitToDevice.createTransformedShape(new Rectangle2D.Double(0, 0, 1, 1)).getBounds();
        output.setTransform(new AffineTransform());
        Rectangle clip = output.getClipBounds();
        if (clip == null) {
            return;
        }
        bounds = bounds.intersection(clip);
        if (bounds.isEmpty()) {
            return;
        }
        content.chargeImage(4L * bounds.width * bounds.height, offset);
        BufferedImage tile = new BufferedImage(TILE, TILE, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D surface = tile.createGraphics();
        AffineTransform baseMatrix = placement(unitToDevice, base);
        AffineTransform maskMatrix = placement(unitToDevice, mask);
        try {
            // 제한한 장치 구간을 타일로 나누고 합성용 이미지 하나를 재사용한다.
            for (int y = bounds.y; y < bounds.y + bounds.height; y += TILE) {
                int height = Math.min(TILE, bounds.y + bounds.height - y);
                // 각 장치 타일에서 원본과 마스크를 각자의 해상도와 필터로 샘플링한다.
                for (int x = bounds.x; x < bounds.x + bounds.width; x += TILE) {
                    PdfInput.checkInterrupted();
                    int width = Math.min(TILE, bounds.x + bounds.width - x);
                    surface.setComposite(AlphaComposite.Clear);
                    surface.fillRect(0, 0, TILE, TILE);
                    surface.setComposite(AlphaComposite.SrcOver);
                    draw(surface, base, baseMatrix, baseInterpolate, x, y);
                    surface.setComposite(AlphaComposite.DstIn);
                    draw(surface, mask, maskMatrix, maskInterpolate, x, y);
                    output.drawImage(tile, x, y, x + width, y + height, 0, 0, width, height, null);
                }
            }
        } finally {
            surface.dispose();
            tile.flush();
        }
    }

    /** Maps the top-left image pixels to the device-space unit square. / 왼쪽 위가 원점인 이미지 화소를 장치 공간의 단위 사각형으로 보낸다.
     * @param unit transform of the unit square / 단위 사각형의 변환
     * @param image source image / 원본 이미지
     * @return pixel placement transform / 화소 배치 변환
     */
    private static AffineTransform placement(AffineTransform unit, BufferedImage image) {
        AffineTransform transform = new AffineTransform(unit);
        transform.translate(0, 1);
        transform.scale(1.0 / image.getWidth(), -1.0 / image.getHeight());
        return transform;
    }

    /** Draws one transformed image relative to a tile origin. / 타일 원점에 상대적인 위치에서 변환한 이미지 하나를 그린다.
     * @param surface tile graphics / 타일 그래픽
     * @param image source pixels / 원본 화소
     * @param device image-to-device transform / 이미지에서 장치로의 변환
     * @param interpolate whether to interpolate pixels / 화소를 보간할지 여부
     * @param x tile's horizontal origin / 타일 가로 원점
     * @param y tile's vertical origin / 타일 세로 원점
     */
    private static void draw(Graphics2D surface, BufferedImage image, AffineTransform device, boolean interpolate, int x, int y) {
        AffineTransform local = AffineTransform.getTranslateInstance(-x, -y);
        local.concatenate(device);
        surface.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                interpolate ? RenderingHints.VALUE_INTERPOLATION_BILINEAR : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        surface.drawImage(image, local, null);
    }
}
