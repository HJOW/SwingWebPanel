package org.duckdns.hjow.swingwebpanel.media.image;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** An image decoder that interprets a resource URL's fragment. / 리소스 URL의 프래그먼트를 해석하는 이미지 디코더. */
public interface FragmentImageDecoder extends ImageDecoder {
    /** Decodes an image for the percent-decoded fragment. / 퍼센트 디코딩한 프래그먼트에 맞추어 이미지를 해독한다.
     * @param data encoded image bytes / 인코딩된 이미지 바이트
     * @param limits decoding limits / 해독 한도
     * @param fragment resource fragment / 리소스 프래그먼트
     * @return decoded image / 해독한 이미지
     * @throws MediaException if decoding fails / 해독이 실패한 경우 */
    DecodedImage decode(byte[] data, DecodeLimits limits, String fragment) throws MediaException;
}
