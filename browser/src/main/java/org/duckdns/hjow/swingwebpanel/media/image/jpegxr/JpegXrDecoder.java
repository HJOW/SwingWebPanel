package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.DecodedImage;
import org.duckdns.hjow.swingwebpanel.media.image.ExifOrientation;
import org.duckdns.hjow.swingwebpanel.media.image.ImageDecoder;
import org.duckdns.hjow.swingwebpanel.media.image.color.ColorProfile;
import org.duckdns.hjow.swingwebpanel.media.image.color.IccLookupProfile;

/** Decodes grayscale, YUV, YUVK and multicomponent tagged JPEG XR images.
 * 회색, YUV, YUVK 및 다성분 태그 기반 JPEG XR 영상을 복호한다. */
public final class JpegXrDecoder implements ImageDecoder {
    /** Prefix of the TIFF-ordered UUIDs for common JPEG XR pixel formats. / 일반 JPEG XR 픽셀 형식 UUID의 TIFF 순서 접두부. */
    private static final byte[] PIXEL_FORMAT_PREFIX = { 0x24, (byte) 0xC3, (byte) 0xDD, 0x6F, 0x03, 0x4E, (byte) 0xFE, 0x4B,
            (byte) 0xB1, (byte) 0x85, 0x3D, 0x77, 0x76, (byte) 0x8D, (byte) 0xC9 };
    /** 8bppGray pixel format selector. / 8bppGray 픽셀 형식 번호. */
    private static final int GRAY8 = 0x08;
    /** 16bppGray pixel format selector. / 16bppGray 픽셀 형식 번호. */
    private static final int GRAY16 = 0x0B;
    /** BlackWhite pixel format selector. / BlackWhite 픽셀 형식 번호. */
    private static final int MONO = 0x05;
    /** 32bppBGRA pixel format selector. / 32bppBGRA 픽셀 형식 번호. */
    private static final int BGRA = 0x0F;
    /** 32bppPBGRA pixel format selector. / 32bppPBGRA 픽셀 형식 번호. */
    private static final int PBGRA = 0x10;
    /** 64bppRGBA pixel format selector. / 64bppRGBA 픽셀 형식 번호. */
    private static final int RGBA16 = 0x16;
    /** 64bppPRGBA pixel format selector. / 64bppPRGBA 픽셀 형식 번호. */
    private static final int PRGBA16 = 0x17;
    /** 16bppGrayFixedPoint pixel format selector. / 16bppGrayFixedPoint 픽셀 형식 번호. */
    private static final int GRAY_FIXED16 = 0x13;
    /** 32bppGrayFixedPoint pixel format selector. / 32bppGrayFixedPoint 픽셀 형식 번호. */
    private static final int GRAY_FIXED32 = 0x3F;
    /** 16bppGrayHalf pixel format selector. / 16bppGrayHalf 픽셀 형식 번호. */
    private static final int GRAY_HALF = 0x3E;
    /** 32bppGrayFloat pixel format selector. / 32bppGrayFloat 픽셀 형식 번호. */
    private static final int GRAY_FLOAT = 0x11;
    /** 64bppRGBAFixedPoint pixel format selector. / 64bppRGBAFixedPoint 픽셀 형식 번호. */
    private static final int RGBA_FIXED16 = 0x1D;
    /** 128bppRGBAFixedPoint pixel format selector. / 128bppRGBAFixedPoint 픽셀 형식 번호. */
    private static final int RGBA_FIXED32 = 0x1E;
    /** 64bppRGBAHalf pixel format selector. / 64bppRGBAHalf 픽셀 형식 번호. */
    private static final int RGBA_HALF = 0x3A;
    /** 128bppRGBAFloat pixel format selector. / 128bppRGBAFloat 픽셀 형식 번호. */
    private static final int RGBA_FLOAT = 0x19;
    /** 128bppPRGBAFloat pixel format selector. / 128bppPRGBAFloat 픽셀 형식 번호. */
    private static final int PRGBA_FLOAT = 0x1A;
    /** 32bppRGBE pixel format selector. / 32bppRGBE 픽셀 형식 번호. */
    private static final int RGBE = 0x3D;
    /** 32bppCMYK pixel format selector. / 32bppCMYK 픽셀 형식 번호. */
    private static final int CMYK8 = 0x1C;
    /** 64bppCMYK pixel format selector. / 64bppCMYK 픽셀 형식 번호. */
    private static final int CMYK16 = 0x1F;
    /** 40bppCMYKAlpha pixel format selector. / 40bppCMYKAlpha 픽셀 형식 번호. */
    private static final int CMYK8_ALPHA = 0x2C;
    /** 80bppCMYKAlpha pixel format selector. / 80bppCMYKAlpha 픽셀 형식 번호. */
    private static final int CMYK16_ALPHA = 0x2D;
    /** 32bppCMYKDIRECT pixel format selector. / 32bppCMYKDIRECT 픽셀 형식 번호. */
    private static final int CMYK_DIRECT8 = 0x54;
    /** 64bppCMYKDIRECT pixel format selector. / 64bppCMYKDIRECT 픽셀 형식 번호. */
    private static final int CMYK_DIRECT16 = 0x55;
    /** 40bppCMYKDIRECTAlpha pixel format selector. / 40bppCMYKDIRECTAlpha 픽셀 형식 번호. */
    private static final int CMYK_DIRECT8_ALPHA = 0x56;
    /** 80bppCMYKDIRECTAlpha pixel format selector. / 80bppCMYKDIRECTAlpha 픽셀 형식 번호. */
    private static final int CMYK_DIRECT16_ALPHA = 0x43;
    /** Depths of the consecutive raw YCC formats 0x44 through 0x53. / 연속된 원시 YCC 형식 0x44~0x53의 깊이. */
    private static final int[] YCC_DEPTH = { 1, 1, 9, 2, 1, 9, 2, 3, 1, 1, 9, 2, 1, 9, 2, 3 };
    /** Color formats of the YCC groups, in UUID order. / UUID 순서의 YCC 모음별 색 형식. */
    private static final int[] YCC_COLOR = { 1, 2, 2, 2, 3, 3, 3, 3 };
    /** Corresponding TIFF orientations for the eight T.832 transforms. / T.832 변환 여덟 개에 대응하는 TIFF 방향. */
    private static final int[] TIFF_ORIENTATION = { 1, 4, 2, 3, 6, 7, 5, 8 };

    /** Creates the JPEG XR decoder for the common image registry. / 공통 이미지 등록부에 넣을 JPEG XR 복호기를 만든다. */
    public JpegXrDecoder() {
    }

    /** Returns the decoder's format name. / 복호기의 형식 이름을 반환한다.
     * @return JPEG XR format name / JPEG XR 형식 이름 */
    public String getFormatName() {
        return "jpegxr";
    }

    /** Returns the MIME types used for tag-based JPEG XR. / 태그 기반 JPEG XR에서 쓰는 MIME 타입을 반환한다.
     * @return JPEG XR MIME types / JPEG XR MIME 타입 */
    public String[] getMimeTypes() {
        return new String[] { "image/vnd.ms-photo", "image/jxr" };
    }

    /** Checks the JPEG XR tagged-file signature. / JPEG XR 태그 기반 파일 서명을 확인한다.
     * @param head initial encoded bytes / 처음 부호화 바이트
     * @return true when the signature is present / 서명이 있으면 true */
    public boolean accepts(byte[] head) {
        return head != null && head.length >= 3 && head[0] == 'I' && head[1] == 'I' && (head[2] & 255) == 0xBC;
    }

    /** Decodes the image and optional opacity, then applies the display orientation. / 영상과 선택 알파를 복호한 뒤 표시 방향을 적용한다.
     * @param data complete JPEG XR file / 전체 JPEG XR 파일
     * @param limits encoded size and decoded image limits / 부호화 크기와 복호 영상 한도
     * @return decoded ARGB image / 복호한 ARGB 영상
     * @throws MediaException for invalid, unsupported, oversized or interrupted input / 손상, 미지원, 크기 초과 또는 취소 시 발생 */
    public DecodedImage decode(byte[] data, DecodeLimits limits) throws MediaException {
        JpegXrContainer container = JpegXrContainer.parse(data, limits);
        JpegXrCodestream stream = new JpegXrCodestream(data, container.image, limits);
        JpegXrImageHeader header = stream.image;
        int format = pixelFormat(container.pixelFormat);
        int componentBase = componentFormatBase(format);
        int components = componentBase == 0 ? 0 : format - componentBase + 3;
        int yccIndex = format - 0x44;
        boolean rawYcc = yccIndex >= 0 && yccIndex < YCC_DEPTH.length;
        int depth = componentBase == 0 ? expectedDepth(format) : (componentBase == 0x20 || componentBase == 0x2E ? 1 : 2);
        if (rawYcc) {
            depth = YCC_DEPTH[yccIndex];
        }
        boolean gray = format == MONO || format == GRAY8 || format == GRAY16 || format == GRAY_FIXED16
                || format == GRAY_FIXED32 || format == GRAY_HALF || format == GRAY_FLOAT;
        boolean premultiplied = format == PBGRA || format == PRGBA16 || format == PRGBA_FLOAT;
        boolean cmykAlpha = format == CMYK8_ALPHA || format == CMYK16_ALPHA;
        boolean cmykDirectAlpha = format == CMYK_DIRECT8_ALPHA || format == CMYK_DIRECT16_ALPHA;
        boolean alphaFormat = premultiplied || format == BGRA || format == RGBA16 || format == RGBA_FIXED16
                || format == RGBA_FIXED32 || format == RGBA_HALF || format == RGBA_FLOAT || cmykAlpha || cmykDirectAlpha
                || componentBase >= 0x2E || rawYcc && yccIndex >= 8;
        boolean cmykDirect = format == CMYK_DIRECT8 || format == CMYK_DIRECT16 || cmykDirectAlpha;
        boolean cmyk = format == CMYK8 || format == CMYK16 || cmykAlpha || cmykDirect;
        int internal = stream.primary.color;
        boolean subsampled = (internal == 1 || internal == 2) && supportsChromaOverlap(header);
        int yccColor = rawYcc ? YCC_COLOR[yccIndex & 7] : 0;
        boolean validColor = gray ? header.outputColor == 0 && internal == 0
                : format == RGBE ? header.outputColor == 8 && internal == 3
                : cmyk ? header.outputColor == (cmykDirect ? 5 : 4) && internal == 4
                : components != 0 ? header.outputColor == 6 && internal == 6 && stream.primary.components == components
                : rawYcc ? header.outputColor == yccColor && (yccColor == 3 ? internal == 0 || internal == 3 || subsampled
                        : yccColor == internal && subsampled)
                : header.outputColor == 7 && (internal == 0 || internal == 3 || subsampled);
        if (!validColor || header.outputDepth != depth && !(format == MONO && header.outputDepth == 15)) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "JPEG XR: unsupported image plane or pixel format");
        }
        boolean interleaved = stream.alpha != null;
        if (alphaFormat != (container.alpha != null || interleaved) || container.alpha != null && interleaved) {
            throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: pixel format and alpha streams disagree");
        }
        boolean rotates = container.orientation >= 4;
        if (container.width != (rotates ? header.height : header.width) || container.height != (rotates ? header.width : header.height)) {
            throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: file and coded image dimensions disagree");
        }
        JpegXrCodestream alpha = container.alpha == null ? null : new JpegXrCodestream(data, container.alpha, limits);
        // 별도 알파도 독립적인 부호화 평면으로 처리하되 표시 치수는 색 평면과 같아야 한다.
        if (alpha != null) {
            if (alpha.alpha != null || alpha.primary.color != 0 || alpha.image.outputColor != 0 || alpha.image.outputDepth != header.outputDepth) {
                throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "JPEG XR: unsupported separate alpha plane");
            }
            if (alpha.image.width != header.width || alpha.image.height != header.height) {
                throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: alpha and color dimensions disagree");
            }
        }
        int[][] planes = reconstruct(stream);
        int[] alphaSamples = interleaved ? planes[stream.primary.components] : (alpha == null ? null : reconstruct(alpha)[0]);
        JpegXrContainer.Stream profile = container.icc;
        byte[] embedded = profile == null ? null : Arrays.copyOfRange(data, profile.offset, profile.offset + profile.length);
        int profileChannels = components != 0 ? components : cmyk ? 4 : gray ? 1 : 3;
        IccLookupProfile lookup = format == RGBE ? null : IccLookupProfile.fromIcc(embedded, profileChannels);
        int spotChannels = components > 3 && lookup != null ? components : 0;
        boolean ink = cmyk || components > 3;
        ColorProfile rgbProfile = null;
        // 내장 CMYK 색 변환이 읽히지 않으면 T.832 부속서 C의 기본 색 변환을 사용한다.
        if (ink && lookup == null) {
            lookup = IccLookupProfile.defaultCmyk();
            if (lookup == null) {
                throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "JPEG XR: CMYK display profile is unavailable");
            }
        } else if (lookup == null && embedded != null && format != RGBE) {
            rgbProfile = ColorProfile.fromIcc(embedded);
            if (rgbProfile != null && rgbProfile.isGray() && !gray) {
                rgbProfile = null;
            }
        }
        IccLookupProfile.Mapper mapper = lookup == null ? null : lookup.mapper();
        JpegXrYcc ycc = rawYcc ? new JpegXrYcc(depth, container.colorInfo, rgbProfile, mapper) : null;
        int[] pixels = formatPixels(planes, stream, alphaSamples, alpha, premultiplied, ink, spotChannels, mapper, rgbProfile, ycc);
        DecodedImage decoded = new DecodedImage(header.width, header.height, pixels);
        return ExifOrientation.apply(decoded, TIFF_ORIENTATION[container.orientation]);
    }

    /** Checks whether the first-level chroma overlap geometry is supported. / 첫 단계 색차 겹침 배치를 지원하는지 확인한다.
     * @param header coded tile geometry / 부호화 타일 배치
     * @return true for supported chroma filter geometry / 지원하는 색차 필터 배치이면 true */
    private static boolean supportsChromaOverlap(JpegXrImageHeader header) {
        if (header.overlapMode != 2 || !header.hardTiles) {
            return true;
        }
        // 한 매크로블록 폭의 하드 타일은 두 모서리가 겹치고 참조 출력과의 차이가 남아 있다.
        for (int i = 1; i < header.tileColumns.length; i++) {
            if (header.tileColumns[i] - header.tileColumns[i - 1] == 1) {
                return false;
            }
        }
        return true;
    }

    /** Returns the selector of a pixel format from the supported UUID family. / 지원 UUID 계열에서 픽셀 형식 번호를 얻는다.
     * @param uuid file-format pixel format UUID bytes / 파일에 저장된 픽셀 형식 UUID 바이트
     * @return last byte if the prefix matches, or -1 / 접두부가 같으면 마지막 바이트, 다르면 -1 */
    private static int pixelFormat(byte[] uuid) {
        // 공통 UUID 접두부가 같은 경우에만 마지막 바이트가 형식을 나타낸다.
        for (int i = 0; i < PIXEL_FORMAT_PREFIX.length; i++) {
            if (uuid[i] != PIXEL_FORMAT_PREFIX[i]) {
                return -1;
            }
        }
        return uuid[PIXEL_FORMAT_PREFIX.length] & 255;
    }

    /** Constructs one of the standard tagged-file pixel format UUIDs. / 태그 기반 파일의 표준 픽셀 형식 UUID를 만든다.
     * @param format last byte selecting the pixel format / 픽셀 형식을 고르는 마지막 바이트
     * @return TIFF-ordered UUID bytes / TIFF 순서의 UUID 바이트 */
    static byte[] pixelFormatUuid(int format) {
        byte[] uuid = Arrays.copyOf(PIXEL_FORMAT_PREFIX, 16);
        uuid[15] = (byte) format;
        return uuid;
    }

    /** Returns the first UUID selector in one eight- or sixteen-bit NCOMPONENT group.
     * 8비트 또는 16비트 다성분 형식 모음의 첫 UUID 번호를 반환한다.
     * @param format pixel format selector / 픽셀 형식 번호
     * @return selector for the matching three-channel format or zero / 같은 형식의 첫 3채널 번호. 해당하지 않으면 0. */
    private static int componentFormatBase(int format) {
        if (format >= 0x20 && format <= 0x2B) {
            return format <= 0x25 ? 0x20 : 0x26;
        }
        if (format >= 0x2E && format <= 0x39) {
            return format <= 0x33 ? 0x2E : 0x34;
        }
        return 0;
    }

    /** Returns the bit depth associated with a supported pixel format. / 지원하는 파일 픽셀 형식의 비트 깊이를 반환한다.
     * @param format pixel format selector / 픽셀 형식 번호
     * @return expected depth number, or -1 if unsupported / 기대 비트 깊이 번호. 미지원이면 -1. */
    private static int expectedDepth(int format) {
        switch (format) {
            case MONO:
                return 0;
            case GRAY8:
            case 0x0C: // 24bppBGR
            case 0x0D: // 24bppRGB
            case 0x0E: // 32bppBGR
            case BGRA:
            case PBGRA:
            case RGBE:
            case CMYK8:
            case CMYK8_ALPHA:
            case CMYK_DIRECT8:
            case CMYK_DIRECT8_ALPHA:
                return 1;
            case GRAY16:
            case 0x15: // 48bppRGB
            case RGBA16:
            case PRGBA16:
            case CMYK16:
            case CMYK16_ALPHA:
            case CMYK_DIRECT16:
            case CMYK_DIRECT16_ALPHA:
                return 2;
            case GRAY_FIXED16:
            case 0x12: // 48bppRGBFixedPoint
            case 0x40: // 64bppRGBFixedPoint
            case RGBA_FIXED16:
                return 3;
            case GRAY_HALF:
            case 0x3B: // 48bppRGBHalf
            case 0x42: // 64bppRGBHalf
            case RGBA_HALF:
                return 4;
            case GRAY_FIXED32:
            case 0x18: // 96bppRGBFixedPoint
            case 0x41: // 128bppRGBFixedPoint
            case RGBA_FIXED32:
                return 6;
            case GRAY_FLOAT:
            case 0x1B: // 128bppRGBFloat
            case RGBA_FLOAT:
            case PRGBA_FLOAT:
                return 7;
            case 0x09: // 16bppBGR555
                return 8;
            case 0x14: // 32bppBGR101010
                return 9;
            case 0x0A: // 16bppBGR565
                return 10;
            default:
                return -1;
        }
    }

    /** Reconstructs signed planes at their coded resolution, including padding. / 부호 있는 평면을 여백을 포함한 부호화 해상도로 복원한다.
     * @param stream primary image or separate alpha codestream / 기본 영상 또는 별도 알파의 부호화 스트림
     * @return padded sample planes in component order / 성분 순서의 여백 포함 표본 평면들
     * @throws MediaException if decoding fails or is interrupted / 복호가 실패하거나 취소되면 발생 */
    static int[][] reconstruct(JpegXrCodestream stream) throws MediaException {
        JpegXrImageHeader header = stream.image;
        int codedWidth = header.width + header.leftMargin + header.rightMargin;
        int codedHeight = header.height + header.topMargin + header.bottomMargin;
        long count = (long) codedWidth * codedHeight;
        if (count > Integer.MAX_VALUE) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "JPEG XR: pixel buffer would exceed the array limit");
        }
        int components = stream.primary.components + (stream.alpha == null ? 0 : 1);
        int[][] blockDc = new int[components][];
        int[][] samples = new int[components][];
        // 각 성분의 부호화 표본 간격에 맞춰 평면을 확보한다.
        for (int i = 0; i < components; i++) {
            int planeCount = (int) count / sampleIntervalX(stream, i) / sampleIntervalY(stream, i);
            blockDc[i] = new int[planeCount / 16];
            samples[i] = new int[planeCount];
        }
        int columns = header.tileColumns.length - 1;
        int rows = header.tileRows.length - 1;
        // 타일마다 각 밴드의 부호화 문맥을 따로 시작한다.
        for (int y = 0; y < rows; y++) {
            // 같은 행의 타일은 왼쪽부터 처리한다.
            for (int x = 0; x < columns; x++) {
                decodeTile(stream, x, y, blockDc, samples, codedWidth);
            }
        }
        // 각 성분을 독립적으로 두 단계 역변환과 겹침 필터에 전달한다.
        for (int i = 0; i < samples.length; i++) {
            int dx = sampleIntervalX(stream, i);
            int dy = sampleIntervalY(stream, i);
            int planeWidth = codedWidth / dx;
            // 모드 2에서는 첫 단계의 DC 블록 격자에도 타일 경계 필터를 적용한다.
            if (header.overlapMode == 2) {
                if (dx == 2) {
                    JpegXrOverlap.applyChromaFirst(blockDc[i], header, 4 / dy);
                } else {
                    JpegXrOverlap.apply(blockDc[i], header, 4, 4);
                }
            }
            reconstructPixels(blockDc[i], planeWidth / 4, samples[i], planeWidth);
            // 두 번째 역변환의 겹침 필터는 모드 1과 모드 2에 공통으로 적용한다.
            if (header.overlapMode != 0) {
                JpegXrOverlap.apply(samples[i], header, 16 / dx, 16 / dy);
            }
        }
        return samples;
    }

    /** Returns the horizontal interval of a color or alpha plane. / 색 또는 알파 평면의 가로 표본 간격을 반환한다.
     * @param stream coded image / 부호화 영상
     * @param component output component index / 출력 성분 번호
     * @return luma samples per horizontal component sample / 가로 성분 표본 하나에 대응하는 휘도 표본 수 */
    private static int sampleIntervalX(JpegXrCodestream stream, int component) {
        return component >= stream.primary.components ? 1 : stream.primary.sampleIntervalX(component);
    }

    /** Returns the vertical interval of a color or alpha plane. / 색 또는 알파 평면의 세로 표본 간격을 반환한다.
     * @param stream coded image / 부호화 영상
     * @param component output component index / 출력 성분 번호
     * @return luma samples per vertical component sample / 세로 성분 표본 하나에 대응하는 휘도 표본 수 */
    private static int sampleIntervalY(JpegXrCodestream stream, int component) {
        return component >= stream.primary.components ? 1 : stream.primary.sampleIntervalY(component);
    }

    /** Decodes the primary and interleaved alpha planes in coded macroblock order.
     * 기본 평면과 교차 저장 알파 평면을 부호화 매크로블록 순서로 복호한다.
     * @param stream parsed codestream / 해석한 부호화 스트림
     * @param column tile column / 타일 열
     * @param row tile row / 타일 행
     * @param blockDc intermediate DC planes / 중간 DC 평면
     * @param samples padded planes holding high-pass coefficients / 고역 계수를 보관하는 여백 포함 평면들
     * @param stride width of the padded planes / 여백 포함 평면 폭
     * @throws MediaException for invalid packets or cancellation / 패킷 오류 또는 취소 시 발생 */
    private static void decodeTile(JpegXrCodestream stream, int column, int row, int[][] blockDc, int[][] samples, int stride)
            throws MediaException {
        JpegXrImageHeader header = stream.image;
        int tileIndex = row * (header.tileColumns.length - 1) + column;
        JpegXrTilePackets packets = new JpegXrTilePackets(stream, tileIndex);
        JpegXrTileDecoder primary = new JpegXrTileDecoder(stream, packets, column, row, stride, false);
        JpegXrTileDecoder alpha = stream.alpha == null ? null : new JpegXrTileDecoder(stream, packets, column, row, stride, true);
        int width = header.tileColumns[column + 1] - header.tileColumns[column];
        int height = header.tileRows[row + 1] - header.tileRows[row];
        // 매크로블록을 타일의 왼쪽 위부터 행 우선 순서로 복호한다.
        for (int y = 0; y < height; y++) {
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "JPEG XR: decoding interrupted");
            }
            // 공유 패킷에서는 기본 평면 매크로블록 바로 뒤에 교차 알파 매크로블록이 온다.
            for (int x = 0; x < width; x++) {
                primary.read(x, y, blockDc, samples);
                if (alpha != null) {
                    alpha.read(x, y, blockDc, samples);
                }
            }
        }
    }

    /** Combines both coefficient planes in the second inverse transform. / 두 계수 평면을 두 번째 역변환으로 결합한다.
     * @param blockDc one DC coefficient per block / 블록마다 DC 계수 하나
     * @param blockStride width in blocks / 블록 단위 너비
     * @param samples high-pass plane overwritten with reconstructed samples / 복원 표본으로 바꿔 쓸 고역 평면
     * @param stride width in pixels / 화소 단위 너비
     * @throws MediaException if interrupted or if reconstructed samples overflow / 취소되었거나 복원 표본 범위를 넘으면 발생 */
    private static void reconstructPixels(int[] blockDc, int blockStride, int[] samples, int stride) throws MediaException {
        long[] coefficients = new long[16];
        long[] scratch = new long[16];
        int rows = blockDc.length / blockStride;
        // 먼저 복원한 DC 블록을 한 행씩 펼친다.
        for (int y = 0; y < rows; y++) {
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "JPEG XR: decoding interrupted");
            }
            // 각 블록의 역변환 뒤 여백을 포함해 결과의 네 행을 복사한다.
            for (int x = 0; x < blockStride; x++) {
                int offset = (y * stride + x) * 4;
                coefficients[0] = blockDc[y * blockStride + x];
                // 계수 위치에서 고역을 모은 뒤 역변환한 표본으로 같은 자리를 바꾼다.
                for (int i = 1; i < coefficients.length; i++) {
                    coefficients[i] = samples[offset + (i >>> 2) * stride + (i & 3)];
                }
                JpegXrTransform.inverse4x4(coefficients, scratch);
                // 겹침 처리에 쓸 부호 있는 값을 보관한다.
                for (int i = 0; i < coefficients.length; i++) {
                    samples[offset + (i >>> 2) * stride + (i & 3)] = JpegXrOverlap.sample(coefficients[i]);
                }
            }
        }
    }

    /** Converts the reconstructed planes to straight ARGB and crops coded padding. / 복원 평면을 알파를 미리 곱하지 않은 ARGB로 바꾸고 부호화 여백을 잘라낸다.
     * @param samples reconstructed signed planes / 부호 있는 복원 평면들
     * @param stream coded color image / 부호화 색 영상
     * @param opacity reconstructed alpha samples, or null / 복원한 알파 표본. 없으면 null.
     * @param alpha separate alpha stream, or null / 별도 알파 스트림. 없으면 null.
     * @param premultiplied whether the color channels already contain the alpha multiplication / 색 채널에 알파가 미리 곱해졌는지 여부
     * @param ink whether the image needs an ink lookup / 잉크 조회가 필요한 영상인지 여부
     * @param spots number of raw ink channels used in an embedded lookup, or zero / 내장 표에 사용하는 원래 채널 수. 해당하지 않으면 0.
     * @param mapper ICC lookup mapper, or null / ICC 조회 변환기 또는 null
     * @param color embedded RGB or gray profile, or null / 내장 RGB 또는 회색조 프로파일. 없으면 null.
     * @param ycc native YCC display transform, or null for other colors / 원래 YCC 색의 표시 변환. 다른 색이면 null.
     * @return visible ARGB pixels / 표시 영역의 ARGB 화소
     * @throws MediaException if interrupted / 취소되면 발생 */
    private static int[] formatPixels(int[][] samples, JpegXrCodestream stream, int[] opacity, JpegXrCodestream alpha, boolean premultiplied,
            boolean ink, int spots, IccLookupProfile.Mapper mapper, ColorProfile color, JpegXrYcc ycc) throws MediaException {
        JpegXrImageHeader header = stream.image;
        int stride = header.width + header.leftMargin + header.rightMargin;
        JpegXrSampleFormat colorFormat = new JpegXrSampleFormat(header.outputDepth, stream.primary);
        boolean swapPackedColors = header.outputDepth >= 8 && header.outputDepth <= 10 && !header.redBlueNotSwapped;
        boolean expandChromaX = sampleIntervalX(stream, 1) == 2;
        boolean expandChromaY = sampleIntervalY(stream, 1) == 2;
        JpegXrImageHeader alphaHeader = alpha == null ? header : alpha.image;
        int alphaStride = alphaHeader.width + alphaHeader.leftMargin + alphaHeader.rightMargin;
        JpegXrSampleFormat alphaFormat = opacity == null ? null : new JpegXrSampleFormat(alphaHeader.outputDepth,
                alpha == null ? stream.alpha : alpha.primary);
        int count = header.width * header.height;
        int[] pixels = count == samples[0].length ? samples[0] : new int[count];
        double[] device = spots == 0 ? null : new double[spots];
        // 표시 영역의 시작은 상단·좌측 여백을 건너뛴 위치다.
        for (int y = 0; y < header.height; y++) {
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "JPEG XR: output formatting interrupted");
            }
            int offset = (header.topMargin + y) * stride + header.leftMargin;
            int alphaOffset = (alphaHeader.topMargin + y) * alphaStride + alphaHeader.leftMargin;
            // 색 변환 후 8비트 바이어스와 배율을 적용한다.
            for (int x = 0; x < header.width; x++) {
                int location = offset + x;
                // ICC 변환은 네 장치 색 채널에만 적용하고 알파는 원래대로 유지한다.
                if (ink) {
                    int a = opacity == null ? 255 : alphaFormat.display(opacity[alphaOffset + x], false);
                    // 내장 별색 조회 표가 모든 잉크 축을 정의하면 각 축의 원래 표본을 전달한다.
                    if (device != null) {
                        for (int c = 0; c < device.length; c++) {
                            device[c] = colorFormat.normalized(samples[c][location], false);
                        }
                        pixels[y * header.width + x] = mapper.convertDevice(device, a);
                        continue;
                    }
                    long y0 = samples[0][location];
                    long u = samples[1][location];
                    long v = samples[2][location];
                    long k = samples[3][location];
                    // 부속서 C의 다성분 기본 해석은 첫 네 성분을 이미 CMYK 순서로 간주한다.
                    long packed = header.outputColor == 6 ? colorFormat.inkChannels(y0, u, v, k)
                            : colorFormat.cmyk(y0, u, v, k, header.outputColor == 5);
                    pixels[y * header.width + x] = mapper.convertInk(packed, a);
                    continue;
                }
                long green = samples[0][location];
                long red = green;
                long blue = green;
                // 색차를 휘도와 같은 위치에 맞춘 뒤 정수 역색변환을 적용한다.
                if (header.outputColor == 6) {
                    red = samples[0][location];
                    green = samples[1][location];
                    blue = samples[2][location];
                } else if (stream.primary.components == 3 || ycc != null) {
                    long u = 0;
                    long v = 0;
                    if (expandChromaX) {
                        int sx = header.leftMargin + x;
                        int sy = header.topMargin + y;
                        int sitingX = stream.primary.chromaX;
                        int sitingY = stream.primary.chromaY;
                        u = JpegXrChroma.sample(samples[1], stride / 2, sx, sy, expandChromaY, sitingX, sitingY);
                        v = JpegXrChroma.sample(samples[2], stride / 2, sx, sy, expandChromaY, sitingX, sitingY);
                    } else if (stream.primary.components == 3) {
                        u = samples[1][location];
                        v = samples[2][location];
                    }
                    // 원시 YCC 파일에는 JPEG XR의 내부 역색변환 대신 메타데이터 행렬을 적용한다.
                    if (ycc != null) {
                        int a = opacity == null ? 255 : alphaFormat.linearOutput()
                                ? JpegXrSampleFormat.linearOpacity(alphaFormat.linear(opacity[alphaOffset + x]))
                                : alphaFormat.display(opacity[alphaOffset + x], false);
                        pixels[y * header.width + x] = ycc.convert(colorFormat.ycc(green), colorFormat.ycc(u), colorFormat.ycc(v), a);
                        continue;
                    }
                    long t = -u;
                    green -= t >> 1;
                    red = t + green - ((v + 1) >> 1);
                    blue = v + red;
                }
                // 포장 RGB의 호환 배치는 플래그가 꺼져 있을 때 적색과 청색의 위치를 맞바꾼다.
                if (swapPackedColors) {
                    long first = red;
                    red = blue;
                    blue = first;
                }
                // RGBE는 세 색의 공유 지수를 구한 뒤 한 화소의 sRGB 채널을 함께 계산한다.
                if (header.outputColor == 8) {
                    pixels[y * header.width + x] = colorFormat.rgbe(red, green, blue);
                    continue;
                }
                // 내장 장치 프로파일에는 표시값으로 줄이기 전의 원래 정밀도와 사전 곱셈을 제거한 색을 전달한다.
                if (color != null || mapper != null) {
                    int rawAlpha = opacity == null ? 0 : opacity[alphaOffset + x];
                    double divisor = premultiplied ? alphaFormat.normalized(rawAlpha, false) : 1;
                    int a = opacity == null ? 255 : alphaFormat.linearOutput()
                            ? JpegXrSampleFormat.linearOpacity(alphaFormat.linear(rawAlpha)) : alphaFormat.display(rawAlpha, false);
                    int argb = a << 24;
                    if (divisor > 0) {
                        double r = colorFormat.normalized(red, false) / divisor;
                        double g = colorFormat.normalized(green, true) / divisor;
                        double b = colorFormat.normalized(blue, false) / divisor;
                        argb = mapper == null ? color.convertEncoded(r, g, b, a) : mapper.convertRgb(r, g, b, a);
                    }
                    pixels[y * header.width + x] = argb;
                    continue;
                }
                int a;
                int r;
                int g;
                int b;
                // 선형 표본은 사전 곱셈을 먼저 제거하고 색에만 sRGB 전달 함수를 적용한다.
                if (colorFormat.linearOutput()) {
                    double alphaValue = opacity == null ? 1 : alphaFormat.linear(opacity[alphaOffset + x]);
                    a = JpegXrSampleFormat.linearOpacity(alphaValue);
                    double divisor = premultiplied ? alphaValue : 1;
                    r = colorFormat.displayLinear(red, divisor);
                    g = colorFormat.displayLinear(green, divisor);
                    b = colorFormat.displayLinear(blue, divisor);
                } else if (premultiplied && header.outputDepth == 2) {
                    // 16비트 사전 곱셈은 알파를 제거한 뒤 채널을 8비트로 줄인다.
                    int opacity16 = alphaFormat.unsigned16(opacity[alphaOffset + x]);
                    a = opacity16 >>> 8;
                    r = straight(colorFormat.unsigned16(red), opacity16, 65535) >>> 8;
                    g = straight(colorFormat.unsigned16(green), opacity16, 65535) >>> 8;
                    b = straight(colorFormat.unsigned16(blue), opacity16, 65535) >>> 8;
                } else {
                    a = opacity == null ? 255 : alphaFormat.display(opacity[alphaOffset + x], false);
                    r = colorFormat.display(red, false);
                    g = colorFormat.display(green, true);
                    b = colorFormat.display(blue, false);
                    // 8비트 사전 곱셈도 공통 형식에 맞게 직전 알파를 사용해 제거한다.
                    if (premultiplied) {
                        r = straight(r, a, 255);
                        g = straight(g, a, 255);
                        b = straight(b, a, 255);
                    }
                }
                pixels[y * header.width + x] = a << 24 | r << 16 | g << 8 | b;
            }
        }
        return pixels;
    }

    /** Converts a premultiplied component to straight opacity. / 알파를 미리 곱한 성분을 원래 색 값으로 바꾼다.
     * @param component premultiplied channel value / 알파를 미리 곱한 채널 값
     * @param alpha opacity / 불투명도
     * @param max maximum value of the original component / 원래 성분의 최댓값
     * @return equivalent straight component / 알파가 곱해지지 않은 성분 */
    private static int straight(int component, int alpha, int max) {
        return alpha == 0 ? 0 : (int) Math.min(max, ((long) component * max + alpha / 2) / alpha);
    }
}
