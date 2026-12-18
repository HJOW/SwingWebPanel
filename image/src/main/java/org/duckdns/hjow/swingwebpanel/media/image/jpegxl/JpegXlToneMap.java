package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

// Reference equations checked against libjxl v0.11.1. Copyright (c) the JPEG XL Project Authors.
// See META-INF/LICENSE-libjxl.txt for the BSD license.

/**
 * Adapts PQ and HLG source luminance to the component's SDR display peak.
 * <p>
 * PQ와 HLG 원본의 휘도를 컴포넌트의 SDR 최대 밝기에 맞춘다.
 */
final class JpegXlToneMap {
    /** Nominal component SDR display peak in cd/m². / 컴포넌트의 공칭 SDR 최대 밝기(cd/m²). */
    static final double DISPLAY_NITS = 255;
    /** Luminance of linear sRGB primaries. / 선형 sRGB 원색의 휘도. */
    static final double[] SRGB_LUMA = {0.2126729, 0.7151522, 0.0721750};
    /** SMPTE ST 2084 power constants. / SMPTE ST 2084 거듭제곱 상수. */
    private static final double M1 = 2610.0 / 16384, M2 = 2523.0 / 32;
    /** SMPTE ST 2084 ratio constants. / SMPTE ST 2084 비율 상수. */
    private static final double C1 = 3424.0 / 4096, C2 = 2413.0 / 128, C3 = 2392.0 / 128;
    /** Original intensity target. / 원래 표시 최고 휘도. */
    private final double sourceNits;
    /** Normalized PQ code where shoulder compression starts. / 어깨 압축이 시작되는 정규화 PQ 부호. */
    private final double knee;
    /** Output peak in units of the normalized source PQ range. / 원본 PQ 범위에서 정규화한 출력 최고 휘도. */
    private final double target;
    /** PQ offsets and width of the mastering range. / 마스터링 범위의 PQ 오프셋과 폭. */
    private final double black, range;
    /** Luminance weights of the working RGB primaries. / 작업 RGB 원색의 휘도 가중치. */
    private final double[] luma;
    /** HLG exponent to adapt the source display to the target display. / 원본 화면을 대상 화면에 맞추는 HLG 지수. */
    private final double exponent;
    /** Whether the PQ shoulder is active. / PQ 어깨 압축 사용 여부. */
    private final boolean pq;
    /** Whether the image supplies HLG scene light directly. / 이미지가 HLG의 장면 광을 직접 주는지 여부. */
    private final boolean sceneHlg;

    /** Selects the adaptation for the transfer function and source color state. / 전달 함수와 원본 색 상태에 맞춰 밝기 보정을 정한다. */
    JpegXlToneMap(JpegXlImageMetadata.Tone tone, int transfer, boolean sceneHlg, double[] luma) {
        sourceNits = tone.maxNits;
        this.luma = luma;
        this.sceneHlg = sceneHlg;
        pq = transfer == 16 && sourceNits > DISPLAY_NITS;
        black = pqCode(0);
        range = pqCode(sourceNits) - black;
        target = (pqCode(DISPLAY_NITS) - black) / range;
        knee = 1.5 * target - 0.5;
        double display = sceneHlg ? 1000 : sourceNits;
        double gamma = Math.pow(1.111, Math.log(DISPLAY_NITS / display) / Math.log(2));
        exponent = transfer == 18 ? gamma * (sceneHlg ? 1.2 : 1) - 1 : 0;
    }

    /** Indicates whether the HDR adaptation changes already linear colors. / HDR 보정이 선형 색을 바꾸는지 알려준다. */
    boolean needed() {
        return pq || Math.abs(exponent) >= 0.01;
    }

    /** Maps linear RGB in place. PQ input is relative to the original intensity target. / 선형 RGB를 제자리에서 변환한다. PQ 입력은 원본 최대 밝기를 기준으로 한다. */
    void map(double[] rgb) {
        double light = luminance(rgb);
        if (pq) {
            double nits = light * sourceNits;
            if (nits <= 1e-6) {
                rgb[0] = rgb[1] = rgb[2] = 0;
                return;
            }
            double e = Math.min(1, (pqCode(nits) - black) / range);
            if (e >= knee) {
                // 기준 휘도 위에서 에르미트 곡선으로 대상 최대값까지 부드럽게 압축한다.
                double t = (e - knee) / (1 - knee), square = t * t, cube = square * t;
                e = (2 * cube - 3 * square + 1) * knee + (cube - 2 * square + t) * (1 - knee)
                        + (3 * square - 2 * cube) * target;
            }
            double output = Math.min(DISPLAY_NITS, pqNits(e * range + black));
            scale(rgb, output / (light * DISPLAY_NITS));
            fitGamut(rgb);
        } else if (Math.abs(exponent) >= 0.01 && light > 0) {
            scale(rgb, Math.min(1e9, Math.pow(light, exponent)));
            if (exponent < 0) {
                fitGamut(rgb);
            }
        }
    }

    /** Converts encoded HDR into the working linear range before adaptation. / 보정 전에 부호화 HDR을 작업 선형 범위로 바꾼다. */
    void linearize(float red, float green, float blue, double[] rgb) {
        if (sceneHlg) {
            rgb[0] = hlgScene(red);
            rgb[1] = hlgScene(green);
            rgb[2] = hlgScene(blue);
        } else {
            double scale = pq ? 1 / sourceNits : 1 / DISPLAY_NITS;
            rgb[0] = pqNits(red) * scale;
            rgb[1] = pqNits(green) * scale;
            rgb[2] = pqNits(blue) * scale;
        }
    }

    /** Fits out-of-gamut colors by mixing gray of equal luminance, then limiting the peak. / 같은 휘도의 회색을 섞고 최고값을 제한해 색역 밖의 색을 맞춘다. */
    private void fitGamut(double[] rgb) {
        double gray = luminance(rgb), saturation = 0, preserveLight = 0;
        // 색 영역을 벗어난 성분을 되돌리는 데 필요한 회색 혼합 비율을 구한다.
        for (double value : rgb) {
            if (value < gray) {
                saturation = Math.max(saturation, value / (value - gray));
                preserveLight = Math.max(preserveLight, saturation);
            } else if (value > gray) {
                preserveLight = Math.max(preserveLight, (value - 1) / (value - gray));
            }
        }
        double grayMix = Math.max(0, Math.min(1, 0.1 * saturation + 0.9 * preserveLight));
        double max = 1;
        // 회색을 섞으면서 다시 정규화할 최댓값을 찾는다.
        for (int c = 0; c < rgb.length; c++) {
            rgb[c] += grayMix * (gray - rgb[c]);
            max = Math.max(max, rgb[c]);
        }
        scale(rgb, 1 / max);
    }

    /** Computes relative luminance in the current working primaries. / 현재 작업 원색의 상대 휘도를 구한다. */
    private double luminance(double[] rgb) {
        return luma[0] * rgb[0] + luma[1] * rgb[1] + luma[2] * rgb[2];
    }

    /** Multiplies all components by the same factor. / 모든 성분에 같은 배율을 곱한다. */
    private static void scale(double[] rgb, double multiplier) {
        // 색상 비율이 유지되도록 모든 성분에 같은 배율을 곱한다.
        for (int c = 0; c < rgb.length; c++) {
            rgb[c] *= multiplier;
        }
    }

    /** Encodes absolute luminance using the inverse PQ EOTF. / PQ 전기광학 전달 함수의 역으로 절대 휘도를 부호화한다. */
    private static double pqCode(double nits) {
        double p = Math.pow(Math.min(1, nits / 10000), M1);
        return Math.pow((C1 + C2 * p) / (1 + C3 * p), M2);
    }

    /** Decodes a bounded PQ signal to absolute luminance. / 범위를 제한한 PQ 신호를 절대 휘도로 바꾼다. */
    private static double pqNits(double encoded) {
        double p = Math.pow(Math.max(0, Math.min(1, encoded)), 1 / M2);
        return 10000 * Math.pow(Math.max(0, p - C1) / (C2 - C3 * p), 1 / M1);
    }

    /** Decodes HLG to relative scene light before the display-system transform. / 표시 시스템 변환 전에 HLG를 상대 장면 광으로 바꾼다. */
    private static double hlgScene(double encoded) {
        double value = Math.max(0, Math.min(1, encoded));
        return value <= 0.5 ? value * value / 3 : (Math.exp((value - 0.55991073) / 0.17883277) + 0.28466892) / 12;
    }
}
