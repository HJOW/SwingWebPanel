package org.duckdns.hjow.swingwebpanel.media.image;

import java.io.ByteArrayInputStream;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Decodes the primary monochrome bitmap of WBMP type 0. / WBMP 형식 0의 기본 단색 비트맵을 복원한다. */
final class WbmpDecoder implements ImageDecoder {
    /** MIME type of the WAP bitmap. / WAP 비트맵의 MIME 타입. */
    static final String MIME = "image/vnd.wap.wbmp";

    /** Creates the type 0 decoder. / 형식 0 디코더를 만든다. */
    WbmpDecoder() {
    }

    /** Returns the short format name. / 형식의 짧은 이름을 반환한다. */
    public String getFormatName() {
        return "wbmp";
    }

    /** Returns the standard MIME type. / 표준 MIME 타입을 반환한다. */
    public String[] getMimeTypes() {
        return new String[] { MIME };
    }

    /** Recognizes a complete type 0 bitmap using the dimensions and byte count. / 치수와 바이트 수를 대조해 완전한 형식 0 비트맵을 인식한다. */
    public boolean accepts(byte[] data) {
        if (data == null || data.length < 5 || data[0] != 0 || data[1] != 0) {
            return false;
        }
        try {
            Header.read(data).validateLength(data.length);
            return true;
        } catch (MediaException invalid) {
            return false;
        }
    }

    /** Restores the main image in top-down, most-significant-bit-first order. / 기본 이미지를 위에서 아래로, 상위 비트부터 복원한다. */
    public DecodedImage decode(byte[] data, DecodeLimits limits) throws MediaException {
        Header header = Header.read(data);
        limits.checkImageSize(header.width, header.height);
        long pixelCount = header.width * header.height;
        if (pixelCount > Integer.MAX_VALUE) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "WBMP pixel count exceeds array capacity");
        }
        header.validateLength(data.length);
        int width = (int) header.width;
        int height = (int) header.height;
        int stride = (int) header.rowBytes;
        int tailMask = (1 << ((8 - width % 8) % 8)) - 1;
        int[] pixels = new int[(int) pixelCount];
        for (int y = 0; y < height; y++) { // 각 행의 빈 패딩 비트를 확인하고 픽셀을 위에서 아래로 읽는다.
            PixelOps.checkCancelled();
            int offset = header.offset + y * stride;
            if ((data[offset + stride - 1] & tailMask) != 0) {
                throw corrupt("nonzero scanline padding");
            }
            for (int x = 0; x < width; x++) { // 상위 비트부터 흰색 1과 검정 0을 대응시킨다.
                int bits = data[offset + (x >>> 3)] & 255;
                pixels[y * width + x] = (bits & (128 >>> (x & 7))) == 0 ? 0xFF000000 : 0xFFFFFFFF;
            }
        }
        return new DecodedImage(width, height, pixels);
    }

    /** Reads a canonical unsigned WAP multi-byte integer. / 정준 WAP 부호 없는 가변 길이 정수를 읽는다. */
    private static long readInteger(ByteArrayInputStream input) throws MediaException {
        long value = 0;
        for (int i = 0; i < 5; i++) { // 32비트에는 최대 다섯 옥텟이 필요하며 첫 옥텟에서 불필요한 0을 확인한다.
            int b = input.read();
            if (b < 0 || i == 0 && b == 128) {
                throw corrupt("truncated or noncanonical multi-byte integer");
            }
            value = (value << 7) | (b & 127);
            if (b < 128) {
                if (value > 0xFFFFFFFFL) {
                    throw corrupt("multi-byte integer exceeds 32 bits");
                }
                return value;
            }
        }
        throw corrupt("unterminated multi-byte integer");
    }

    /** Creates a format-specific error for damaged data. / 손상 자료에 대한 형식별 오류를 만든다. */
    private static MediaException corrupt(String detail) {
        return new MediaException(MediaException.Kind.CORRUPT, "WBMP: " + detail);
    }

    /** Holds the dimension and position of the main bitmap. / 기본 비트맵의 크기와 위치를 저장한다. */
    private static final class Header {
        /** Canvas width in pixels. / 픽셀 단위 이미지 가로 크기. */
        final long width;
        /** Canvas height in pixels. / 픽셀 단위 이미지 세로 크기. */
        final long height;
        /** Byte count of a padded row. / 패딩을 포함한 행의 바이트 수. */
        final long rowBytes;
        /** Start position of the bitmap. / 비트맵의 시작 위치. */
        final int offset;

        /** Records the validated canvas and bitmap layout. / 검증한 이미지와 비트맵 배치를 기록한다. */
        private Header(long width, long height, long rowBytes, int offset) {
            this.width = width;
            this.height = height;
            this.rowBytes = rowBytes;
            this.offset = offset;
        }

        /** Validates the type, reserved byte and layout of the bitmap data. / 형식·예약 바이트·비트맵 자료의 배치를 검증한다. */
        static Header read(byte[] data) throws MediaException {
            ByteArrayInputStream input = new ByteArrayInputStream(data);
            if (readInteger(input) != 0) {
                throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "unsupported WBMP type");
            }
            if (input.read() != 0) {
                throw corrupt("invalid fixed header");
            }
            long width = readInteger(input);
            long height = readInteger(input);
            return new Header(width, height, (width + 7) >>> 3, data.length - input.available());
        }

        /** Checks the main bitmap and any subsequent complete frames. / 기본 비트맵과 뒤따르는 완전한 프레임의 길이를 확인한다. */
        void validateLength(int length) throws MediaException {
            long frameBytes = rowBytes * height;
            long available = length - offset;
            if (frameBytes == 0 || available < frameBytes || available % frameBytes != 0 || available / frameBytes > 16) {
                throw corrupt("bitmap size does not match the dimensions");
            }
        }
    }
}
