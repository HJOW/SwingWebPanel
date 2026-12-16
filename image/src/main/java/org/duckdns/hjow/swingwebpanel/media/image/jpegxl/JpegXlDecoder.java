package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.DecodedImage;
import org.duckdns.hjow.swingwebpanel.media.image.ImageDecoder;

/** Decodes JPEG XL still images and animations for the image registry. / 이미지 등록부에서 JPEG XL 정지 영상과 애니메이션을 복호한다. */
public final class JpegXlDecoder implements ImageDecoder {
    /** Creates a stateless decoder. / 요청 상태를 보관하지 않는 복호기를 만든다. */
    public JpegXlDecoder() {
    }

    /** Returns the diagnostic format name. / 진단용 형식 이름을 반환한다. */
    public String getFormatName() {
        return "jpegxl";
    }

    /** Returns the registered JPEG XL media type. / 등록된 JPEG XL 미디어 유형을 반환한다. */
    public String[] getMimeTypes() {
        return new String[] {JpegXlFormat.MIME};
    }

    /** Identifies bare and boxed JPEG XL. / 독립 코드스트림과 상자 컨테이너를 식별한다. */
    public boolean accepts(byte[] head) {
        return JpegXlFormat.matches(head);
    }

    /** Decodes the frames and applies orientation under the supplied limits. / 지정한 한도 안에서 프레임을 복호하고 표시 방향을 적용한다. */
    public DecodedImage decode(byte[] data, DecodeLimits limits) throws MediaException {
        return JpegXlModularImage.decode(data, limits);
    }
}
