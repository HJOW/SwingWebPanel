package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import org.duckdns.hjow.swingwebpanel.media.image.color.ColorProfile;
import org.duckdns.hjow.swingwebpanel.media.image.color.IccLookupProfile;

/** Converts native YCC output using the JPEG XR color metadata (T.832 Annex A.7.21).
 * JPEG XR 색 메타데이터(T.832 부속서 A.7.21)에 따라 원래 YCC 출력을 변환한다. */
final class JpegXrYcc {
    /** Whether the file names the YCgCo transform. / 파일이 YCgCo 변환을 지정하는지 여부. */
    private final boolean ycgco;
    /** Matrix code from the PTM color information. / PTM 색 정보의 행렬 코드. */
    private final int matrix;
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
    /** Optional embedded RGB lookup mapper. / 선택 내장 RGB 조회 변환기. */
    private final IccLookupProfile.Mapper mapper;
    /** Transfer function used by matrices that operate in linear light. / 선형 광을 사용하는 행렬의 전달 함수. */
    private final JpegXrYccTransfer hdr;
    /** Blue color difference scale for values below zero. / 0보다 작은 청색 차이 배율. */
    private final double nb;
    /** Blue color difference scale for values above zero. / 0보다 큰 청색 차이 배율. */
    private final double pb;
    /** Red color difference scale for values below zero. / 0보다 작은 적색 차이 배율. */
    private final double nr;
    /** Red color difference scale for values above zero. / 0보다 큰 적색 차이 배율. */
    private final double pr;

    /** Reads the matrix, range and display transform for a native YCC output.
     * 원래 YCC 출력의 행렬과 신호 범위 및 표시 변환을 읽는다.
     * @param depth JPEG XR output depth identifier / JPEG XR 출력 깊이 번호
     * @param info optional packed PTM color metadata / 선택 PTM 색 메타데이터
     * @param embedded embedded RGB conversion or null / 내장 RGB 변환 또는 null
     * @param mapper embedded RGB lookup transform or null / 내장 RGB 조회 변환 또는 null */
    JpegXrYcc(int depth, int info, ColorProfile embedded, IccLookupProfile.Mapper mapper) {
        this.mapper = mapper;
        signed = depth == 3;
        matrix = info == 0 && signed ? 8 : (info >>> 16) & 255;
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
            case 10:
            case 14:
                kr = 0.2627;
                kb = 0.0593;
                break;
            default:
                kr = 0.299;
                kb = 0.114;
                break;
        }
        kg = 1 - kr - kb;
        int transfer = fixedDefault ? 8 : (info >>> 8) & 255;
        int primaries = info & 255;
        // 상수 휘도와 ICtCp는 역행렬 계산 중 선형 광에 접근해야 한다.
        if (matrix == 10 || matrix == 14) {
            if (matrix == 14 && transfer != 16 && transfer != 18) {
                transfer = 16;
            }
            hdr = new JpegXrYccTransfer(transfer);
            if (primaries == 0 || primaries == 2) {
                primaries = 9;
            }
            nb = hdr.encode(1 - kb);
            pb = 1 - hdr.encode(kb);
            nr = hdr.encode(1 - kr);
            pr = 1 - hdr.encode(kr);
        } else {
            hdr = null;
            nb = pb = nr = pr = 0;
        }
        ColorProfile color = ColorProfile.fromCicp(primaries, hdr == null || transfer == 18 ? transfer : 8);
        profile = embedded != null ? embedded : color == null ? ColorProfile.SRGB : color;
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
            if (hdr != null) {
                return linearColor(luma, u / chromaRange, v / chromaRange, alpha);
            }
            red = luma + 2 * (1 - kr) * v / chromaRange;
            blue = luma + 2 * (1 - kb) * u / chromaRange;
            green = (luma - kr * red - kb * blue) / kg;
        }
        return mapper == null ? profile.convertEncoded(red, green, blue, alpha) : mapper.convertRgb(red, green, blue, alpha);
    }

    /** Converts a YCC signal that requires linear-light matrix operations.
     * 선형 광 행렬 연산이 필요한 YCC 신호를 화면에 맞게 변환한다.
     * @param y normalized luma or intensity / 정규화한 휘도 또는 강도
     * @param u signed blue difference or tritan axis / 부호 있는 청색 차이 또는 삼색형 색각 축
     * @param v signed red difference or protan axis / 부호 있는 적색 차이 또는 적색 대비 축
     * @param alpha opacity byte / 알파 바이트
     * @return straight sRGB ARGB pixel / 사전 곱셈 없는 sRGB ARGB 화소 */
    private int linearColor(double y, double u, double v, int alpha) {
        double red;
        double green;
        double blue;
        if (matrix == 10) {
            // 상수 휘도 Cb·Cr은 부호별 배율을 되돌리고 밝기와 적·청색을 선형 광으로 바꾼다.
            red = hdr.decode(y + 2 * v * (v < 0 ? nr : pr));
            blue = hdr.decode(y + 2 * u * (u < 0 ? nb : pb));
            green = (hdr.decode(y) - kr * red - kb * blue) / kg;
        } else {
            // A.7.21.5의 두 행렬을 역순으로 적용한다. 전달 함수는 그 사이에서 LMS에 적용한다.
            double l = hdr.decode(y + 0.008609037038 * u + 0.111029625003 * v);
            double m = hdr.decode(y - 0.008609037038 * u - 0.111029625003 * v);
            double s = hdr.decode(y + 0.560031335711 * u - 0.320627174987 * v);
            red = 3.436606694333 * l - 2.506452118656 * m + 0.069845424323 * s;
            green = -0.791329555599 * l + 1.983600451792 * m - 0.192270896193 * s;
            blue = -0.025949899691 * l - 0.098913714712 * m + 1.124863614402 * s;
        }
        if (mapper != null) {
            return mapper.convertRgb(hdr.encodeDisplay(red), hdr.encodeDisplay(green), hdr.encodeDisplay(blue), alpha);
        }
        return profile.convertLinear(red, green, blue, alpha);
    }

}
