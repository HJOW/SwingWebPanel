package org.duckdns.hjow.swingwebpanel.media.image;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Extends the shared PNG scanline decoder with animation chunks. / 공용 PNG 행 디코더에 애니메이션 청크 처리를 추가한다. */
interface PngAnimation {
    /** Starts collecting the chunks of a new PNG image. / 새 PNG 이미지의 청크 수집을 시작한다. */
    PngAnimation newImage();

    /** Accepts a checked ancillary chunk before or after the default image data. / 기본 이미지 데이터 앞뒤의 검증된 보조 청크를 받는다. */
    void readChunk(int type, byte[] data, int start, int length, boolean afterImage, boolean truncated) throws MediaException;

    /** Returns the rendered animation or null if the default image should be used. / 합성한 애니메이션을 반환하며 기본 이미지를 쓸 경우 null을 반환한다. */
    DecodedImage compose(byte[] data, PngDecoder.Parsed png, DecodeLimits limits) throws MediaException;
}
