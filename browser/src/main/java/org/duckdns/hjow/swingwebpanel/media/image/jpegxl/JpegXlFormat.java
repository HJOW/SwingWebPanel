package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Identifies JPEG XL resources without decoding their pixels.
 * <p>
 * 화소를 복호하지 않고 JPEG XL 자료를 식별한다.
 */
public final class JpegXlFormat {
    /** Registered media type. / 등록된 미디어 유형. */
    public static final String MIME = "image/jxl";

    /** Required 12-byte container signature box. / 필수 12바이트 컨테이너 서명 상자. */
    private static final byte[] SIGNATURE = { 0, 0, 0, 12, 'J', 'X', 'L', ' ', 13, 10, (byte) 0x87, 10 };

    /** Length of the leading signature box. / 맨 앞 서명 상자의 길이. */
    static final int SIGNATURE_LENGTH = SIGNATURE.length;

    /** Keeps format recognition separate from decoding. / 형식 식별을 복호와 분리한다. */
    private JpegXlFormat() {
    }

    /** Checks either JPEG XL signature. / 두 JPEG XL 서명 중 하나인지 검사한다.
     * @param data leading file bytes / 파일의 앞부분 바이트
     * @return true for a codestream or container signature / 코드스트림이나 컨테이너 서명이면 true */
    public static boolean matches(byte[] data) {
        return data != null && (hasCodestreamMarker(data) || hasContainerSignature(data));
    }

    /** Checks the start marker of a bare codestream. / 독립 코드스트림의 시작 표식을 검사한다.
     * @param data leading file bytes / 파일의 앞부분 바이트
     * @return true for the codestream marker / 코드스트림 표식이면 true */
    static boolean hasCodestreamMarker(byte[] data) {
        return data.length >= 2 && (data[0] & 0xff) == 0xff && data[1] == 0x0a;
    }

    /** Checks the fixed container signature box. / 고정 컨테이너 서명 상자를 검사한다.
     * @param data leading file bytes / 파일의 앞부분 바이트
     * @return true for the complete container signature / 완전한 컨테이너 서명이면 true */
    static boolean hasContainerSignature(byte[] data) {
        if (data.length < SIGNATURE.length) {
            return false;
        }
        // 서명 상자의 모든 바이트를 확인한다.
        for (int i = 0; i < SIGNATURE.length; i++) {
            if (data[i] != SIGNATURE[i]) {
                return false;
            }
        }
        return true;
    }

    /** Reports a JPEG XL image for which the registry has no decoder. / 등록부에 JPEG XL 디코더가 없음을 나타낸다. */
    public static final class Unsupported extends MediaException {
        /** Serialization version identifier. / 직렬화 버전 식별자. */
        private static final long serialVersionUID = 1L;

        /** Identifies JPEG XL in the decoding failure. / 복호 실패에 JPEG XL 형식을 표시한다. */
        public Unsupported() {
            super(Kind.UNSUPPORTED_FORMAT, "JPEG XL decoding is unavailable");
        }
    }
}
