package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.color.ColorProfile;
import org.duckdns.hjow.swingwebpanel.media.image.color.IccLookupProfile;

/**
 * Converts JPEG XL's encoded device colors and spot inks into sRGB.
 * <p>
 * JPEG XL의 부호화 장치 색과 별색 잉크를 sRGB로 변환한다.
 */
final class JpegXlDisplayColor {

    /** D65 chromaticity used by default. / 기본으로 사용하는 D65 색도. */
    private static final double[] D65 = {0.3127, 0.3290};
    /** Equal-energy white chromaticity. / 등 에너지 백색 색도. */
    private static final double[] E = {1.0 / 3, 1.0 / 3};
    /** DCI white chromaticity. / DCI 백색 색도. */
    private static final double[] DCI = {0.314, 0.351};
    /** sRGB primaries in JPEG XL's coded precision. / JPEG XL 부호화 정밀도의 sRGB 원색. */
    private static final double[][] SRGB = {{0.639998686, 0.330010138}, {0.300003784, 0.600003357}, {0.150002046, 0.059997204}};
    /** Rec. 2100 primaries. / Rec. 2100 원색. */
    private static final double[][] BT2100 = {{0.708, 0.292}, {0.170, 0.797}, {0.131, 0.046}};
    /** Display P3 primary coordinates. / Display P3 원색 좌표. */
    private static final double[][] P3 = {{0.680, 0.320}, {0.265, 0.690}, {0.150, 0.060}};

    /** JPEG XL color and extra-channel information. / JPEG XL 색과 보조 채널 정보. */
    private final JpegXlImageMetadata image;
    /** Number of main color channels. / 주 색 채널 개수. */
    private final int color;
    /** Black channel index for CMYK ICC profiles, or -1 for other profiles. / CMYK ICC의 검정 채널 인덱스. 그 외 프로파일은 -1. */
    private final int black;
    /** Matrix/TRC profile, or null for a lookup transform. / 행렬·TRC 프로파일. 조회 변환이면 null. */
    private final ColorProfile matrix;
    /** Per-image scratch mapper for a lookup-based ICC profile. / 조회 기반 ICC 프로파일의 이미지별 작업 변환기. */
    private final IccLookupProfile.Mapper lookup;
    /** Reusable device components for the lookup. / 조회가 사용하는 재사용 장치 성분 배열. */
    private final double[] device;

    /** Connects metadata and an optional embedded ICC profile to the display conversion. / 메타데이터와 선택 내장 ICC 프로파일을 표시 변환에 연결한다. */
    JpegXlDisplayColor(JpegXlImageMetadata image, int color, byte[] embedded) throws MediaException {
        this.image = image;
        this.color = color;
        boolean cmyk = !image.xyb && embedded != null && embedded.length >= 20
                && embedded[16] == 'C' && embedded[17] == 'M' && embedded[18] == 'Y' && embedded[19] == 'K';
        black = cmyk ? findBlack(image, color) : -1;
        int size = cmyk ? 4 : color;
        ColorProfile conversion = image.xyb ? ColorProfile.SRGB
                : cmyk ? null : embedded != null ? ColorProfile.fromIcc(embedded) : fromEncoding(image.color);
        IccLookupProfile table = conversion == null ? IccLookupProfile.fromIcc(embedded, size) : null;
        if (conversion == null && table == null) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "JPEG XL display profile cannot be converted");
        }
        matrix = conversion;
        lookup = table == null ? null : table.mapper();
        device = table == null ? null : new double[size];
    }

    /** Converts one composited device color and its spot ink contributions. / 합성한 장치 색 하나와 별색 잉크의 기여분을 변환한다. */
    int pixel(float[][] planes, int index, float divisor, int alpha) {
        float red = planes[0][index] / divisor;
        float green = color == 1 ? red : planes[1][index] / divisor;
        float blue = color == 1 ? red : planes[2][index] / divisor;
        for (int extra = 0; extra < image.samples.channels.size(); extra++) {
            float[] spot = image.samples.channels.get(extra).spotColor;
            if (spot != null) {
                // 별색 평면의 농도와 메타데이터의 강도를 곱해 기존 색과 혼합한다.
                float mix = planes[color + extra][index] * spot[3];
                red = mix * spot[0] + (1 - mix) * red;
                green = mix * spot[1] + (1 - mix) * green;
                blue = mix * spot[2] + (1 - mix) * blue;
            }
        }
        if (matrix != null) {
            return matrix.convertEncoded(red, green, blue, alpha);
        }
        if (black >= 0) {
            // JPEG XL 장치 표본은 흰색에서 최대값이다. ICC 잉크의 최대값은 반대다.
            device[0] = 1 - red;
            device[1] = 1 - green;
            device[2] = 1 - blue;
            device[3] = 1 - planes[black][index];
        } else {
            device[0] = red;
            if (color == 3) {
                device[1] = green;
                device[2] = blue;
            }
        }
        return lookup.convertDevice(device, alpha);
    }

    /** Finds the black extra channel required by a CMYK profile. / CMYK 프로파일에 필요한 검정 보조 채널을 찾는다. */
    private static int findBlack(JpegXlImageMetadata image, int color) throws MediaException {
        for (int index = 0; index < image.samples.channels.size(); index++) {
            if (image.samples.channels.get(index).type == JpegXlSampleFormat.BLACK) {
                return color + index;
            }
        }
        throw JpegXlFrameHeader.invalid("CMYK profile without a black channel");
    }

    /** Uses independent white-point and primary identifiers rather than a single CICP color code. / 단일 CICP 색 코드 대신 백색점과 원색의 독립 식별자를 사용한다. */
    private static ColorProfile fromEncoding(JpegXlImageMetadata.Color encoding) {
        double[] white = encoding.white == 2 ? toXy(encoding.whiteXY) : encoding.white == 10 ? E : encoding.white == 11 ? DCI : D65;
        double[][] primaries;
        if (encoding.primaries == 2) {
            primaries = new double[][] {toXy(encoding.primaryXY[0]), toXy(encoding.primaryXY[1]), toXy(encoding.primaryXY[2])};
        } else {
            primaries = encoding.primaries == 9 ? BT2100 : encoding.primaries == 11 ? P3 : SRGB;
        }
        return ColorProfile.fromChromaticities(primaries, white, encoding.transfer, encoding.gamma);
    }

    /** Converts codestream millionths to CIE xy values. / 코드스트림 백만분율을 CIE xy 값으로 바꾼다. */
    private static double[] toXy(int[] coordinate) {
        return new double[] {coordinate[0] / 1000000.0, coordinate[1] / 1000000.0};
    }
}
