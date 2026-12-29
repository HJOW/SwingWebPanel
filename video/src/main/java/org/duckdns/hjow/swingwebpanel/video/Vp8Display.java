package org.duckdns.hjow.swingwebpanel.video;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8Frame;

/** Converts a visible VP8 picture to its display image. / 표시할 VP8 화면을 디스플레이 이미지로 변환한다. */
final class Vp8Display {
    /** Prevents creation of this image conversion helper. / 이 이미지 변환 보조 클래스의 생성을 막는다. */
    private Vp8Display() {
    }

    /** Converts visible samples to RGB and applies the declared key-frame scale. / 표시 표본을 RGB로 바꾸고 키 프레임의 표시 배율을 적용한다.
     * @param frame decoded frame / 복호 프레임
     * @param displayWidth scaled display width / 배율을 적용한 표시 너비
     * @param displayHeight scaled display height / 배율을 적용한 표시 높이
     * @param color decoded YUV matrix and range / 복호 YUV 행렬 및 범위
     * @return RGB image with display dimensions / 표시 크기의 RGB 이미지
     * @throws MediaException if the decoding thread is interrupted / 복호 스레드가 중단되면 발생 */
    static BufferedImage image(Vp8Frame frame, int displayWidth, int displayHeight, YuvColor color) throws MediaException {
        return image(frame, displayWidth, displayHeight, color, null);
    }

    /** Combines a visible VP8 picture with its full-range alpha plane before scaling.
     * 화면 크기 조정 전에 VP8 표시 화면과 전체 범위 알파 평면을 합친다.
     * @param frame color frame / 색상 프레임
     * @param displayWidth scaled width / 표시 너비
     * @param displayHeight scaled height / 표시 높이
     * @param color color conversion / 색 변환
     * @param alpha optional alpha frame / 선택적 알파 프레임
     * @return display pixels / 표시 화소
     * @throws MediaException on interruption or mismatched planes / 중단되거나 평면 크기가 다른 경우 */
    static BufferedImage image(Vp8Frame frame, int displayWidth, int displayHeight, YuvColor color, Vp8Frame alpha)
            throws MediaException {
        int width = frame.getWidth();
        int height = frame.getHeight();
        if (alpha != null && (alpha.getWidth() != width || alpha.getHeight() != height)) {
            throw new MediaException(MediaException.Kind.CORRUPT, "Mismatched WebM alpha dimensions");
        }
        byte[] mask = alpha == null ? null : alpha.copyYuv420();
        int format = mask == null ? BufferedImage.TYPE_INT_RGB : BufferedImage.TYPE_INT_ARGB;
        int chromaWidth = (width + 1) >> 1;
        int lumaLength = width * height;
        int vStart = lumaLength + chromaWidth * ((height + 1) >> 1);
        byte[] yuv = frame.copyYuv420();
        int[] pixels = new int[lumaLength];
        for (int row = 0; row < height; row++) { // 한 행의 휘도에 대응하는 색차 표본을 사용한다.
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "VP8 color conversion was cancelled");
            }
            int at = row * width;
            int chromaRow = (row >> 1) * chromaWidth;
            for (int column = 0; column < width; column++) { // 디스플레이의 RGB 채널을 계산한다.
                int c = chromaRow + (column >> 1);
                pixels[at + column] = color.rgb(yuv[at + column] & 255, yuv[lumaLength + c] & 255, yuv[vStart + c] & 255);
                if (mask != null) pixels[at + column] |= mask[at + column] << 24;
            }
        }
        BufferedImage image = new BufferedImage(width, height, format);
        image.setRGB(0, 0, width, height, pixels, 0, width);
        if (width == displayWidth && height == displayHeight) {
            return image;
        }
        BufferedImage scaled = new BufferedImage(displayWidth, displayHeight, format);
        Graphics2D graphics = scaled.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(image, 0, 0, displayWidth, displayHeight, null);
        } finally {
            graphics.dispose();
        }
        return scaled;
    }
}
