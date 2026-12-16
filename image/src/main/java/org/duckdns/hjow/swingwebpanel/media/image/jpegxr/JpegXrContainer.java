package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Reads the first image directory of the JPEG XR tag-based file format (T.832, Annex A).
 * T.832 부속서 A의 JPEG XR 태그 기반 파일 형식에서 첫 이미지 디렉터리를 읽는다. */
final class JpegXrContainer {
    /** Optional ICC profile field of TIFF type UNDEFINED. / TIFF UNDEFINED 타입의 선택 ICC 프로파일 필드. */
    private static final int ICC_PROFILE = 0x8773;
    /** Field that identifies the pixel format by UUID. / UUID로 픽셀 형식을 나타내는 필드. */
    private static final int PIXEL_FORMAT = 0xBC01;
    /** Field that selects the primary spatial transformation. / 기본 공간 변환을 정하는 필드. */
    private static final int ORIENTATION = 0xBC02;
    /** Optional unsigned primaries, transfer, matrix and range tuple. / 선택 원색·전달·행렬·신호 범위 정보. */
    private static final int COLOR_INFO = 0xBC05;
    /** Field that carries the displayed image width. / 표시 영상의 너비를 담는 필드. */
    private static final int WIDTH = 0xBC80;
    /** Field that carries the displayed image height. / 표시 영상의 높이를 담는 필드. */
    private static final int HEIGHT = 0xBC81;
    /** Field that locates the primary stream. / 기본 스트림의 위치를 지정하는 필드. */
    private static final int IMAGE_OFFSET = 0xBCC0;
    /** Field that gives the primary stream length. / 기본 스트림의 길이를 지정하는 필드. */
    private static final int IMAGE_COUNT = 0xBCC1;
    /** Field that locates a separate alpha stream. / 별도 알파 스트림의 위치를 지정하는 필드. */
    private static final int ALPHA_OFFSET = 0xBCC2;
    /** Field that gives the separate alpha stream length. / 별도 알파 스트림의 길이를 지정하는 필드. */
    private static final int ALPHA_COUNT = 0xBCC3;
    /** Size of a directory entry in bytes. / 디렉터리 항목의 바이트 수. */
    private static final int ENTRY_SIZE = 12;
    /** Signature of a coded image stream. / 부호화 영상 스트림의 서명. */
    private static final byte[] CODED_IMAGE = { 'W', 'M', 'P', 'H', 'O', 'T', 'O', 0 };

    /** Display width after spatial transformation. / 공간 변환 후 표시 너비. */
    final int width;
    /** Display height after spatial transformation. / 공간 변환 후 표시 높이. */
    final int height;
    /** Preferred spatial transformation in the range 0 to 7. / 0부터 7 사이의 기본 공간 변환. */
    final int orientation;
    /** Pixel format UUID in file byte order. / 파일 바이트 순서로 보관한 픽셀 형식 UUID. */
    final byte[] pixelFormat;
    /** Location of the image stream, possibly with interleaved alpha. / 인라인 알파를 포함할 수 있는 이미지 스트림 위치. */
    final Stream image;
    /** Location of a separate alpha stream, or null. / 별도 알파 스트림 위치. 없으면 null. */
    final Stream alpha;
    /** Location of an embedded ICC profile, or null. / 내장 ICC 프로파일 위치. 없으면 null. */
    final Stream icc;
    /** Packed PTM color bytes in file order, or zero for the unspecified defaults. / 파일 순서인 PTM 색 바이트. 미지정 기본값은 0. */
    final int colorInfo;

    /** Refers to a validated range in the original file. / 원본 파일의 검증한 범위를 가리킨다. */
    static final class Stream {
        /** Offset of the coded image. / 부호화 영상의 시작 위치. */
        final int offset;
        /** Number of encoded bytes. / 부호화 바이트 수. */
        final int length;

        /** Stores a stream range. / 스트림 범위를 보관한다.
         * @param offset offset in the file / 파일 내 시작 위치
         * @param length encoded bytes / 부호화 바이트 수 */
        Stream(int offset, int length) {
            this.offset = offset;
            this.length = length;
        }
    }

    /** Stores the validated fields of the first directory. / 첫 디렉터리에서 검증한 필드를 보관한다.
     * @param width display width / 표시 너비
     * @param height display height / 표시 높이
     * @param orientation spatial transformation / 공간 변환
     * @param pixelFormat pixel format bytes / 픽셀 형식 바이트
     * @param image primary stream / 기본 스트림
     * @param alpha separate alpha stream or null / 별도 알파 스트림 또는 null
     * @param icc embedded ICC profile or null / 내장 ICC 프로파일 또는 null
     * @param colorInfo packed PTM color metadata / 포장한 PTM 색 메타데이터 */
    private JpegXrContainer(int width, int height, int orientation, byte[] pixelFormat, Stream image, Stream alpha, Stream icc, int colorInfo) {
        this.width = width;
        this.height = height;
        this.orientation = orientation;
        this.pixelFormat = pixelFormat;
        this.image = image;
        this.alpha = alpha;
        this.icc = icc;
        this.colorInfo = colorInfo;
    }

    /** Validates the directory and finds the coded image ranges. / 디렉터리를 검증하고 부호화 영상 범위를 찾는다.
     * @param data complete JPEG XR file / 전체 JPEG XR 파일
     * @param limits encoded size and image dimensions limits / 부호화 크기 및 이미지 치수 한도
     * @return parsed primary image directory / 해석한 첫 이미지 디렉터리
     * @throws MediaException for an unrecognized format, damage or excess size / 미지원 형식, 손상 또는 크기 초과 시 발생 */
    static JpegXrContainer parse(byte[] data, DecodeLimits limits) throws MediaException {
        if (data == null || data.length < 3 || data[0] != 'I' || data[1] != 'I' || (data[2] & 255) != 0xBC) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "JPEG XR: missing tag-based file signature");
        }
        if (data.length > limits.getMaxBytes()) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "JPEG XR: encoded data exceeds the byte limit");
        }
        if (data.length < 8) {
            throw corrupt("truncated file header");
        }
        if (data[3] != 1) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "JPEG XR: unsupported file version");
        }
        int directory = evenOffset(u32(data, 4), 2, data.length);
        int count = u16(data, directory);
        int start = directory + 2;
        int directorySize = count * ENTRY_SIZE + 4;
        if (count == 0 || directorySize > data.length - start) {
            throw corrupt("truncated or empty image directory");
        }
        long width = -1;
        long height = -1;
        long orientation = 0;
        long imageOffset = -1;
        long imageCount = -1;
        long alphaOffset = -1;
        long alphaCount = -1;
        byte[] pixelFormat = null;
        Stream icc = null;
        int colorInfo = 0;
        int lastTag = -1;
        // 각 항목은 번호 순서로 읽고 디코딩에 필요한 태그의 타입과 개수를 검증한다.
        for (int i = 0; i < count; i++) {
            int entry = start + i * ENTRY_SIZE;
            int tag = u16(data, entry);
            if (tag <= lastTag) {
                throw corrupt("directory tags are duplicated or out of order");
            }
            lastTag = tag;
            switch (tag) {
            case ICC_PROFILE:
                long length = u32(data, entry + 4);
                long position = u32(data, entry + 8);
                // 선택 태그가 잘못되어도 본문은 기본 색 프로파일로 해석한다.
                if (u16(data, entry + 2) == 7 && length >= 132 && position >= 8 && (position & 1) == 0
                        && position + length <= data.length) {
                    icc = new Stream((int) position, (int) length);
                }
                break;
            case PIXEL_FORMAT:
                if (u16(data, entry + 2) != 1 || u32(data, entry + 4) != 16) {
                    throw corrupt("invalid pixel format field");
                }
                int offset = evenOffset(u32(data, entry + 8), 16, data.length);
                pixelFormat = Arrays.copyOfRange(data, offset, offset + 16);
                break;
            case WIDTH:
                width = integerTag(data, entry);
                break;
            case HEIGHT:
                height = integerTag(data, entry);
                break;
            case ORIENTATION:
                orientation = integerTag(data, entry);
                break;
            case COLOR_INFO:
                // PTM 색 정보는 4바이트여서 IFD 항목에 직접 저장된다.
                if (u16(data, entry + 2) == 1 && u32(data, entry + 4) == 4) {
                    colorInfo = (int) u32(data, entry + 8);
                }
                break;
            case IMAGE_OFFSET:
                imageOffset = integerTag(data, entry);
                break;
            case IMAGE_COUNT:
                imageCount = integerTag(data, entry);
                break;
            case ALPHA_OFFSET:
                alphaOffset = integerTag(data, entry);
                break;
            case ALPHA_COUNT:
                alphaCount = integerTag(data, entry);
                break;
            default:
                break;
            }
        }
        if (pixelFormat == null || width < 0 || height < 0 || imageOffset < 0 || imageCount < 0) {
            throw corrupt("required directory fields are missing");
        }
        if ((alphaOffset < 0) != (alphaCount < 0)) {
            throw corrupt("incomplete separate alpha stream fields");
        }
        limits.checkImageSize(width, height);
        // 기본 스트림 길이가 0이면 파일 끝까지 읽는다. 별도 알파는 정해진 길이가 필요하다.
        Stream image = stream(data, imageOffset, imageCount == 0 ? data.length - imageOffset : imageCount);
        Stream alpha = alphaOffset < 0 ? null : stream(data, alphaOffset, alphaCount);
        if (alpha != null && image.offset < alpha.offset + alpha.length && alpha.offset < image.offset + image.length) {
            throw corrupt("image and alpha stream ranges overlap");
        }
        return new JpegXrContainer((int) width, (int) height, orientation <= 7 ? (int) orientation : 0, pixelFormat, image, alpha, icc, colorInfo);
    }

    /** Reads one inline unsigned integer from a directory entry. / 디렉터리 항목에 담긴 부호 없는 정수 하나를 읽는다.
     * @param data complete file / 전체 파일
     * @param entry validated directory entry offset / 검증한 항목의 시작 위치
     * @return the unsigned value / 부호 없는 값
     * @throws MediaException for a wrong type or multiplicity / 타입 또는 개수가 맞지 않으면 발생 */
    private static long integerTag(byte[] data, int entry) throws MediaException {
        if (u32(data, entry + 4) != 1) {
            throw corrupt("invalid scalar directory field count");
        }
        int type = u16(data, entry + 2);
        int value = entry + 8;
        switch (type) {
        case 1:
            return data[value] & 255;
        case 3:
            return u16(data, value);
        case 4:
            return u32(data, value);
        default:
            throw corrupt("invalid unsigned directory field type");
        }
    }

    /** Validates and converts an aligned offset for directory data. / 디렉터리 데이터의 정렬된 오프셋을 검증하고 변환한다.
     * @param offset directory or value offset / 디렉터리 또는 값의 오프셋
     * @param size bytes that must be available / 읽을 수 있어야 하는 바이트 수
     * @param total file length / 파일 길이
     * @return aligned offset / 정렬된 오프셋
     * @throws MediaException if the offset is invalid / 오프셋이 잘못되면 발생 */
    private static int evenOffset(long offset, int size, int total) throws MediaException {
        if ((offset & 1) != 0 || offset < 8 || offset > total - size) {
            throw corrupt("directory or field offset is outside the file or unaligned");
        }
        return (int) offset;
    }

    /** Validates a coded image range and its signature without copying the payload. / 본문을 복사하지 않고 부호화 영상 범위와 서명을 검증한다.
     * @param data complete file / 전체 파일
     * @param offset stream offset / 스트림 오프셋
     * @param length stream bytes / 스트림 바이트 수
     * @return a validated range / 검증한 범위
     * @throws MediaException for a bad range or signature / 범위 또는 서명이 잘못되면 발생 */
    private static Stream stream(byte[] data, long offset, long length) throws MediaException {
        if (offset < 8 || length < CODED_IMAGE.length || offset > data.length - length) {
            throw corrupt("invalid coded image range");
        }
        int start = (int) offset;
        // 코드 스트림의 시작 표지를 확인한다.
        for (int i = 0; i < CODED_IMAGE.length; i++) {
            if (data[start + i] != CODED_IMAGE[i]) {
                throw corrupt("missing coded image signature");
            }
        }
        return new Stream(start, (int) length);
    }

    /** Reads a checked little-endian unsigned short. / 범위를 확인한 리틀 엔디언 부호 없는 16비트 값을 읽는다.
     * @param data file bytes / 파일 바이트
     * @param position start of the value / 읽기 시작 위치
     * @return the unsigned value / 부호 없는 값 */
    private static int u16(byte[] data, int position) {
        return (data[position] & 255) | ((data[position + 1] & 255) << 8);
    }

    /** Reads a checked little-endian unsigned int. / 범위를 확인한 리틀 엔디언 부호 없는 32비트 값을 읽는다.
     * @param data file bytes / 파일 바이트
     * @param position start of the value / 읽기 시작 위치
     * @return the unsigned value / 부호 없는 값 */
    private static long u32(byte[] data, int position) {
        return u16(data, position) | ((long) u16(data, position + 2) << 16);
    }

    /** Creates a classified damage error. / 분류한 손상 오류를 만든다.
     * @param detail location or reason / 위치 또는 원인
     * @return the corrupt-file exception / 손상 파일 예외 */
    private static MediaException corrupt(String detail) {
        return new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: " + detail);
    }
}
