package org.duckdns.hjow.swingwebpanel.media.image;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.media.image.jpegxr.JpegXrEncoder;
import org.duckdns.hjow.swingwebpanel.media.image.webp.WebpLosslessEncoder;

/** Supplies WebP and JPEG XR canvas encoding from the image module. / 이미지 모듈에서 WebP와 JPEG XR 캔버스 인코딩을 제공한다. */
public final class OptionalCanvasImageEncoder implements CanvasImageEncoder {
    /** Creates the image module's canvas encoder. / 이미지 모듈의 캔버스 인코더를 만든다. */
    public OptionalCanvasImageEncoder() {
    }

    /** Applies format-specific quality options and encodes the supplied pixels. / 형식별 품질을 적용해 주어진 화소를 인코딩한다. */
    public byte[] encode(String mime, int width, int height, int[] pixels, double quality) throws IOException {
        if ("image/webp".equals(mime)) {
            return WebpLosslessEncoder.encode(width, height, pixels, quality >= 0 && quality <= 1 ? quality : 0.8);
        }
        if ("image/vnd.ms-photo".equals(mime) || "image/jxr".equals(mime)) {
            // 요청 품질과 알파를 JPEG XR 인코더로 전달한다.
            return JpegXrEncoder.encode(width, height, pixels, quality);
        }
        return null;
    }
}
