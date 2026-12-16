package org.duckdns.hjow.swingwebpanel.media.image;

import java.io.IOException;

/** Serializes canvas pixels in one of the optional image formats. / 선택 이미지 형식 중 하나로 캔버스 화소를 직렬화한다. */
public interface CanvasImageEncoder {
    /** Returns encoded bytes or null if the requested MIME type is unavailable. / 인코딩 바이트를 반환하고 요청 MIME 타입이 지원되지 않으면 null을 반환한다. */
    byte[] encode(String mime, int width, int height, int[] pixels, double quality) throws IOException;
}
