package org.duckdns.hjow.swingwebpanel.core;

import java.awt.Component;
import java.awt.Graphics;
import java.awt.image.BufferedImage;
import javax.swing.Icon;
import org.duckdns.hjow.swingwebpanel.media.image.DecodedImage;

/** Immutable bounded Swing icon sampled from a decoded first frame. / 디코딩한 첫 프레임에서 표본을 고른 크기 제한 불변 Swing 아이콘. */
final class IconBitmap implements Icon {
    /** Private pixels never exposed to the caller. / 호출자에게 노출하지 않는 화소. */
    private final BufferedImage bitmap;

    /** Creates a small icon preserving aspect ratio and transparency. / 종횡비와 투명도를 보존한 작은 아이콘을 만든다.
     * @param image decoded source / 디코딩한 원본
     * @param maxEdge maximum Swing pixel width or height / Swing 픽셀 단위 최대 폭 또는 높이 */
    IconBitmap(DecodedImage image, int maxEdge) {
        int w = image.getWidth();
        int h = image.getHeight();
        double scale = Math.min(1.0, (double) maxEdge / Math.max(w, h));
        int width = Math.max(1, (int) Math.round(w * scale));
        int height = Math.max(1, (int) Math.round(h * scale));
        bitmap = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        int[] pixels = image.getFrames().get(0).getArgb();
        // 큰 원본의 중간 비트맵을 만들지 않고 결과 화소 중심에 대응하는 원본 화소를 복사한다.
        for (int y = 0; y < height; y++) {
            int row = (int) ((y + 0.5) * h / height) * w;
            // 같은 행에서 각 열의 표본을 고른다.
            for (int x = 0; x < width; x++) {
                int column = (int) ((x + 0.5) * w / width);
                bitmap.setRGB(x, y, pixels[row + column]);
            }
        }
    }

    /** Returns the bounded width. / 제한된 폭을 반환한다.
     * @return width in pixels / 픽셀 단위 폭 */
    public int getIconWidth() {
        return bitmap.getWidth();
    }

    /** Returns the bounded height. / 제한된 높이를 반환한다.
     * @return height in pixels / 픽셀 단위 높이 */
    public int getIconHeight() {
        return bitmap.getHeight();
    }

    /** Paints the first-frame icon at the host's coordinates. / 호스트가 준 좌표에 첫 프레임 아이콘을 그린다.
     * @param component receiving component, or null / 아이콘을 받는 컴포넌트 또는 null
     * @param graphics host graphics / 호스트 그래픽스
     * @param x left position / 왼쪽 위치
     * @param y top position / 위쪽 위치 */
    public void paintIcon(Component component, Graphics graphics, int x, int y) {
        graphics.drawImage(bitmap, x, y, null);
    }
}
