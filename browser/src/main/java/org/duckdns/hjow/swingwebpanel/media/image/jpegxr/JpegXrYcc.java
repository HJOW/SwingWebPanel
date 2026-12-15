package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.color.ColorProfile;

/** Converts native YCC output using the JPEG XR color metadata (T.832 Annex A.7.21).
 * JPEG XR 색 메타데이터(T.832 부속서 A.7.21)에 따라 원래 YCC 출력을 변환한다. */
final class JpegXrYcc {
    /** Whether the file names the YCgCo transform. / 파일이 YCgCo 변환을 지정하는지 여부. */
    private final boolean ycgco;
    /** Whether the output uses signed 16-bit fixed-point samples. / 출력이 부호 있는 16비트 고정 소수점 표본인지 여부. */
    private final boolean signed;
    /** Native chroma code corresponding to neutral. / 중립 색차에 해당하는 원래 코드. */
    private final int chromaOffset;
    /** Native luma code corresponding to black. / 검정 휘도에 해당하는 원래 코드. */
    private final int lumaOffset;
    /** Difference between the nominal black and white luma code values. / 검정과 흰색의 명목 휘도 코드 차이. */
    private final double lumaRange;
    /** Luma-relative chroma code scale. / 휘도를 기준으로 한 색차 코드 배율. */
    private final double chromaRange;
    /** Contribution of red to encoded luma. / 부호화 휘도의 적색 가중치. */
    private final double kr;
    /** Contribution of blue to encoded luma. / 부호화 휘도의 청색 가중치. */
    private final double kb;
    /** Contribution of green to encoded luma. / 부호화 휘도의 녹색 가중치. */
    private final double kg;
    /** Transform from the signaled primaries and transfer curve to sRGB. / 명시한 원색·전달 곡선에서 sRGB로의 변환. */
    private final ColorProfile profile;

    /** Reads the matrix, range and display transform for a native YCC output.
     * 원래 YCC 출력의 행렬과 신호 범위 및 표시 변환을 읽는다.
     * @param depth JPEG XR output depth identifier / JPEG XR 출력 깊이 번호
     * @param info optional packed PTM color metadata / 선택 PTM 색 메타데이터
     * @throws MediaException for a defined but unimplemented matrix / 규격에 정의되었으나 구현하지 않은 행렬이면 발생 */
    JpegXrYcc(int depth, int info) throws MediaException {
        signed = depth == 3;
        int matrix = info == 0 && signed ? 8 : (info >>> 16) & 255;
        int white = depth == 1 ? 256 : depth == 9 ? 1024 : 65536;
        int scale = white >> 8;
        boolean fullRange = info == 0 || ((info >>> 24) & 1) != 0;
        boolean fixedDefault = info == 0 && signed;
        chromaOffset = signed ? 0 : white / 2;
        lumaOffset = fixedDefault ? 0 : chromaOffset - white / 2 + (fullRange ? 0 : 16 * scale);
        lumaRange = fixedDefault ? 8192 : fullRange ? white - 1 : 219 * scale;
        chromaRange = fullRange ? white - 1 : 224 * scale;
        ycgco = matrix == 8;
        // 행렬 정보가 없거나 예약 값이면 기본 BT.601 색차 계수를 적용한다.
        switch (matrix) {
            case 1:
                kr = 0.2126;
                kb = 0.0722;
                break;
            case 4:
                kr = 0.30;
                kb = 0.11;
                break;
            case 7:
                kr = 0.212;
                kb = 0.087;
                break;
            case 9:
                kr = 0.2627;
                kb = 0.0593;
                break;
            case 10:
            case 14:
                throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "JPEG XR: unsupported YCC matrix " + matrix);
            default:
                kr = 0.299;
                kb = 0.114;
                break;
        }
        kg = 1 - kr - kb;
        int transfer = fixedDefault ? 8 : (info >>> 8) & 255;
        ColorProfile color = ColorProfile.fromCicp(info & 255, transfer);
        profile = color == null ? ColorProfile.SRGB : color;
    }

    /** Converts one native YCC triplet and keeps the supplied opacity.
     * 원래 YCC 값 세 개를 표시용으로 변환하고 받은 알파를 유지한다.
     * @param y native luma / 원래 휘도
     * @param cb native Cb or Cg / 원래 Cb 또는 Cg
     * @param cr native Cr or Co / 원래 Cr 또는 Co
     * @param alpha eight-bit opacity / 8비트 불투명도
     * @return straight ARGB pixel / 사전 곱셈 없는 ARGB 화소 */
    int convert(int y, int cb, int cr, int alpha) {
        int u = cb - chromaOffset;
        int v = cr - chromaOffset;
        double red;
        double green;
        double blue;
        // YCgCo는 RGB 범위에 먼저 되돌린다. 부호 있는 고정 소수점은 정수 시프트를 사용한다.
        if (ycgco) {
            int t = y - (signed ? u >> 1 : u) - lumaOffset;
            int b = t - (signed ? v >> 1 : v);
            red = (b + (signed ? v : v * 2)) / lumaRange;
            green = (t + (signed ? u : u * 2)) / lumaRange;
            blue = b / lumaRange;
        } else {
            double luma = (y - lumaOffset) / lumaRange;
            red = luma + 2 * (1 - kr) * v / chromaRange;
            blue = luma + 2 * (1 - kb) * u / chromaRange;
            green = (luma - kr * red - kb * blue) / kg;
        }
        return profile.convertPixel(alpha << 24 | display(red) << 16 | display(green) << 8 | display(blue));
    }

    /** Clips and rounds a normalized channel to the display range. / 정규화한 채널을 8비트 표시 범위로 제한하고 반올림한다.
     * @param value normalized channel / 정규화한 채널
     * @return byte value / 바이트 값 */
    private static int display(double value) {
        return !(value > 0) ? 0 : value >= 1 ? 255 : (int) (value * 255 + 0.5);
    }
}
