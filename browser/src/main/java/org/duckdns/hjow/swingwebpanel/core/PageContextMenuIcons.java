package org.duckdns.hjow.swingwebpanel.core;

import java.awt.image.BufferedImage;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.media.image.DecodedImage;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;
import org.duckdns.hjow.swingwebpanel.render.ImageResource;

/** Loads legacy menu icons through the owning document's image pipeline.
 * 옛 메뉴 아이콘을 소유 문서의 이미지 처리 경로로 읽는다. */
final class PageContextMenuIcons {

    /** Maximum natural or scaled extent in Swing pixels. / 자연 또는 축소 크기의 최대 Swing 픽셀 수. */
    private static final int MAX_EDGE = 16;

    /** Receives a decoded menu icon on the EDT. / EDT에서 디코딩한 메뉴 아이콘을 받는다. */
    interface Receiver {
        /** Installs a successfully loaded icon. / 성공적으로 읽은 아이콘을 설치한다.
         * @param icon menu icon / 메뉴 아이콘 */
        void iconReady(Icon icon);
    }

    /** Static image support only. / 정적 이미지 지원만 한다. */
    private PageContextMenuIcons() {
    }

    /** Resolves and requests an icon through the normal image cache. / 아이콘 주소를 해석해 일반 이미지 캐시에서 요청한다.
     * @param presentation owning presentation, if available / 소유 문서의 화면 표시 상태. 없을 수 있음
     * @param base copied document base URL / 복사한 문서 기준 URL
     * @param value icon attribute / 아이콘 속성
     * @param receiver receives a decoded image on the EDT / EDT에서 디코딩한 아이콘을 받는 쪽 */
    static void load(PagePresentation presentation, String base, String value, final Receiver receiver) {
        String ref = value.trim();
        if (presentation == null || ref.length() == 0) {
            return;
        }
        String url;
        try {
            url = UrlUtil.resolve(base, ref);
        } catch (IllegalArgumentException invalid) {
            return;
        }
        presentation.requestImage(url, new PageResources.ImageWaiter() {
            /** Publishes a bounded first-frame image after successful decoding.
             * 디코딩에 성공하면 크기를 제한한 첫 프레임 이미지를 전달한다.
             * @param resource final image state / 최종 이미지 상태 */
            public void imageDone(ImageResource resource) {
                DecodedImage image = resource.getImage();
                if (image != null) {
                    final BufferedImage bitmap = thumbnail(image);
                    SwingUtilities.invokeLater(new Runnable() {
                        /** Installs the menu icon on the EDT. / EDT에서 메뉴 아이콘을 설치한다. */
                        public void run() {
                            receiver.iconReady(new ImageIcon(bitmap));
                        }
                    });
                }
            }
        });
    }

    /** Samples only the small destination image and preserves aspect ratio and alpha.
     * 작은 결과 이미지 픽셀만 표본으로 고르며 종횡비와 투명도를 보존한다.
     * @param image decoded first-frame source / 디코딩한 첫 프레임 원본
     * @return bounded bitmap / 크기를 제한한 비트맵 */
    private static BufferedImage thumbnail(DecodedImage image) {
        int w = image.getWidth();
        int h = image.getHeight();
        double scale = Math.min(1.0, (double) MAX_EDGE / Math.max(w, h));
        int width = Math.max(1, (int) Math.round(w * scale));
        int height = Math.max(1, (int) Math.round(h * scale));
        BufferedImage bitmap = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        int[] pixels = image.getFrames().get(0).getArgb();
        // 결과 픽셀 중심에 대응하는 원본 픽셀을 복사하며 자연 크기의 중간 비트맵은 만들지 않는다.
        for (int y = 0; y < height; y++) {
            int row = (int) ((y + 0.5) * h / height) * w;
            // 같은 행의 열을 표본으로 고른다.
            for (int x = 0; x < width; x++) {
                int column = (int) ((x + 0.5) * w / width);
                bitmap.setRGB(x, y, pixels[row + column]);
            }
        }
        return bitmap;
    }
}
