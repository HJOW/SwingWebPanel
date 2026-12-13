package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;

/** Implements PDF colour blending and source-over opacity in normalized process components. / 정규화한 프로세스 색 성분에서 PDF 색 혼합과 소스 우선 불투명도를 구현한다. */
enum PdfBlendMode {
    /** Source colour. / 원본 색. */
    NORMAL("Normal"),
    /** Product of the source and backdrop. / 원본과 배경의 곱. */
    MULTIPLY("Multiply"),
    /** Complement of the product of the complements. / 두 보수의 곱에 대한 보수. */
    SCREEN("Screen"),
    /** Hard light with the backdrop as the controlling colour. / 배경 색을 기준으로 한 강한 빛. */
    OVERLAY("Overlay"),
    /** Smaller additive component. / 작은 가산 성분. */
    DARKEN("Darken"),
    /** Larger additive component. / 큰 가산 성분. */
    LIGHTEN("Lighten"),
    /** Source-controlled division that brightens the backdrop. / 원본으로 나누어 배경을 밝게 하는 혼합. */
    COLOR_DODGE("ColorDodge"),
    /** Complementary division that darkens the backdrop. / 보수 나눗셈으로 배경을 어둡게 하는 혼합. */
    COLOR_BURN("ColorBurn"),
    /** Multiply or screen selected by the source component. / 원본 성분에 따라 곱 또는 스크린을 선택하는 혼합. */
    HARD_LIGHT("HardLight"),
    /** Soft shading controlled by the source component. / 원본 성분에 따라 부드럽게 명암을 적용하는 혼합. */
    SOFT_LIGHT("SoftLight"),
    /** Absolute difference of the source and backdrop. / 원본과 배경의 절대 차. */
    DIFFERENCE("Difference"),
    /** Lower-contrast difference. / 대비를 낮춘 차이. */
    EXCLUSION("Exclusion"),
    /** Source hue with backdrop saturation and luminosity. / 원본 색조와 배경 채도·명도. */
    HUE("Hue"),
    /** Source saturation with backdrop hue and luminosity. / 원본 채도와 배경 색조·명도. */
    SATURATION("Saturation"),
    /** Source hue and saturation with backdrop luminosity. / 원본 색조·채도와 배경 명도. */
    COLOR("Color"),
    /** Source luminosity with backdrop hue and saturation. / 원본 명도와 배경 색조·채도. */
    LUMINOSITY("Luminosity");

    /** Values cached for resolving strings without per-operand array copies. / 피연산자마다 배열을 복사하지 않고 문자열을 해석하는 값. */
    private static final PdfBlendMode[] ALL = values();
    /** Name in a PDF graphics state dictionary. / PDF 그래픽 상태 사전의 이름. */
    final String pdfName;

    /** Records the case-sensitive ISO 32000 mode name. / 대소문자를 구분하는 ISO 32000 모드 이름을 기록한다.
     * @param pdfName registered PDF name / 등록된 PDF 이름
     */
    PdfBlendMode(String pdfName) {
        this.pdfName = pdfName;
    }

    /** Recognizes the standard names and the Compatible alias. / 표준 이름과 Compatible 별칭을 인식한다.
     * @param pdfName PDF name operand / PDF 이름 피연산자
     * @return standard blend mode or null when unknown / 표준 혼합 모드, 모르는 이름이면 null
     */
    static PdfBlendMode named(String pdfName) {
        if ("Compatible".equals(pdfName)) {
            return NORMAL;
        }
        // 대소문자가 일치하는 표준 이름만 선택한다.
        for (PdfBlendMode mode : ALL) {
            if (mode.pdfName.equals(pdfName)) {
                return mode;
            }
        }
        return null;
    }

    /** Resolves a blend-mode name or selects the first recognized name in a fallback array. / 혼합 모드 이름이나 대체 배열의 첫 알려진 이름을 해석한다.
     * @param file document used to resolve indirect names / 간접 이름을 해석할 문서
     * @param value resolved BM value / 해석한 BM 값
     * @param offset source operator position / 원본 연산자 위치
     * @return selected blend mode or Normal when all names are unknown / 선택한 혼합 모드, 모든 이름이 미확인이면 Normal
     * @throws IOException on invalid values or reference errors / 값 오류 또는 참조 오류 시
     */
    static PdfBlendMode read(PdfFile file, PdfObject value, long offset) throws IOException {
        if (value.type == PdfObject.Type.NAME) {
            PdfBlendMode mode = named(value.name());
            return mode == null ? NORMAL : mode;
        }
        if (value.type != PdfObject.Type.ARRAY) {
            throw PdfLexer.error("PDF BM must be a name or array of names", offset);
        }
        if (value.items().size() > 1024) {
            throw PdfLexer.limit("PDF BM has too many fallback names", offset);
        }
        PdfBlendMode selected = null;
        // 배열을 따라 첫 인식 모드를 유지하고 남은 항목의 이름 형식도 검증한다.
        for (PdfObject candidate : value.items()) {
            PdfObject name = file.resolve(candidate);
            if (name == null || name.type != PdfObject.Type.NAME) {
                throw PdfLexer.error("PDF BM fallback entries must be names", offset);
            }
            if (selected == null) {
                selected = named(name.name());
            }
        }
        return selected == null ? NORMAL : selected;
    }

    /** Computes straight colour components and returns result alpha for source-over composition. / 소스 우선 합성의 비사전 곱 색 성분을 계산하고 결과 알파를 반환한다.
     * @param backdrop normalized backdrop components / 정규화한 배경 성분
     * @param source normalized source components / 정규화한 원본 성분
     * @param backdropAlpha backdrop opacity times shape / 배경 불투명도와 모양의 곱
     * @param sourceAlpha source opacity times shape / 원본 불투명도와 모양의 곱
     * @param subtractive whether process components use ink values / 프로세스 성분이 잉크 값인지 여부
     * @param result independent writable array of the same component count / 성분 수가 같으며 별도로 기록 가능한 배열
     * @return output alpha from zero through one / 0부터 1까지의 출력 알파
     */
    double composite(double[] backdrop, double[] source, double backdropAlpha, double sourceAlpha, boolean subtractive,
            double[] result) {
        if (sourceAlpha == 0) {
            System.arraycopy(backdrop, 0, result, 0, source.length);
            return backdropAlpha;
        }
        if (backdropAlpha == 0) {
            System.arraycopy(source, 0, result, 0, source.length);
            return sourceAlpha;
        }
        blend(backdrop, source, subtractive, result);
        double alpha = sourceAlpha + backdropAlpha * (1 - sourceAlpha);
        double wb = backdropAlpha * (1 - sourceAlpha);
        double ws = sourceAlpha * (1 - backdropAlpha);
        double wm = backdropAlpha * sourceAlpha;
        // 배경·원본·혼합의 사전 곱 성분을 더한 뒤 결과 알파로 정규화한다.
        for (int i = 0; i < result.length; i++) {
            result[i] = (wb * backdrop[i] + ws * source[i] + wm * result[i]) / alpha;
        }
        return alpha;
    }

    /** Computes the blend function before alpha weighting. / 알파 가중치를 적용하기 전 혼합 함수를 계산한다.
     * @param backdrop normalized backdrop components / 정규화한 배경 성분
     * @param source normalized source components / 정규화한 원본 성분
     * @param subtractive whether process components use ink values / 프로세스 성분이 잉크 값인지 여부
     * @param result writable result components / 기록할 결과 성분
     */
    void blend(double[] backdrop, double[] source, boolean subtractive, double[] result) {
        if (ordinal() >= HUE.ordinal()) {
            nonseparable(backdrop, source, subtractive, result);
            return;
        }
        // 분리 모드는 성분마다 계산하며 감산 공간은 가산 값으로 바꿨다가 되돌린다.
        for (int i = 0; i < result.length; i++) {
            result[i] = subtractive ? 1 - component(1 - backdrop[i], 1 - source[i]) : component(backdrop[i], source[i]);
        }
    }

    /** Applies one separable blend function to additive components. / 가산 성분에 분리 혼합 함수 하나를 적용한다.
     * @param b backdrop value / 배경 값
     * @param s source value / 원본 값
     * @return blended additive value / 혼합한 가산 값
     */
    private double component(double b, double s) {
        switch (this) {
            case MULTIPLY: return b * s;
            case SCREEN: return b + s - b * s;
            case OVERLAY: return hardLight(s, b);
            case DARKEN: return Math.min(b, s);
            case LIGHTEN: return Math.max(b, s);
            case COLOR_DODGE: return s == 1 ? 1 : Math.min(1, b / (1 - s));
            case COLOR_BURN: return s == 0 ? 0 : 1 - Math.min(1, (1 - b) / s);
            case HARD_LIGHT: return hardLight(b, s);
            case SOFT_LIGHT:
                if (s <= .5) {
                    return b - (1 - 2 * s) * b * (1 - b);
                }
                double mapped = b <= .25 ? ((16 * b - 12) * b + 4) * b : Math.sqrt(b);
                return b + (2 * s - 1) * (mapped - b);
            case DIFFERENCE: return Math.abs(b - s);
            case EXCLUSION: return b + s - 2 * b * s;
            default: return s;
        }
    }

    /** Computes the common hard light function used directly and by Overlay. / 직접 사용할 때와 Overlay에 공통인 강한 빛 함수를 계산한다.
     * @param b backdrop value / 배경 값
     * @param s source value / 원본 값
     * @return additive blend result / 가산 혼합 결과
     */
    private static double hardLight(double b, double s) {
        return s <= .5 ? 2 * b * s : 1 - 2 * (1 - b) * (1 - s);
    }

    /** Applies a nonseparable mode to Gray, RGB or CMYK process components. / Gray, RGB 또는 CMYK 프로세스 성분에 비분리 모드를 적용한다.
     * @param backdrop original process components / 원래 배경 프로세스 성분
     * @param source original source components / 원래 원본 성분
     * @param subtractive whether the first three components are complementary ink values / 첫 세 성분이 보수 잉크 값인지 여부
     * @param result writable process components / 기록할 프로세스 성분
     */
    private void nonseparable(double[] backdrop, double[] source, boolean subtractive, double[] result) {
        if (result.length == 1) {
            result[0] = this == LUMINOSITY ? source[0] : backdrop[0];
            return;
        }
        double[] hue = this == HUE || this == COLOR ? source : backdrop;
        double[] light = this == LUMINOSITY ? source : backdrop;
        // CMY는 RGB의 보수이며 K는 색조·채도·명도 연산에 넣지 않는다.
        for (int i = 0; i < 3; i++) {
            result[i] = subtractive ? 1 - hue[i] : hue[i];
        }
        if (this == HUE || this == SATURATION) {
            double[] saturation = this == HUE ? backdrop : source;
            double low = minimum(result);
            double range = maximum(result) - low;
            double scale = range == 0 ? 0 : (maximum(saturation) - minimum(saturation)) / range;
            // 최솟값을 0으로 옮기고 채도 범위만 바꾸어 성분 순서를 유지한다.
            for (int i = 0; i < 3; i++) {
                result[i] = (result[i] - low) * scale;
            }
        }
        setLuminosity(result, subtractive ? 1 - luminosity(light) : luminosity(light));
        if (subtractive) {
            // 명도 모드에서만 원본 K를 쓰고 나머지 비분리 모드에서는 배경 K를 따른다.
            for (int i = 0; i < 3; i++) {
                result[i] = 1 - result[i];
            }
            result[3] = light[3];
        }
    }

    /** Returns the common PDF luminosity of RGB components. / RGB 성분의 공통 PDF 명도를 반환한다.
     * @param rgb first three additive process components / 가산 프로세스의 첫 세 성분
     * @return weighted luminosity / 가중 명도
     */
    static double luminosity(double[] rgb) {
        return .30 * rgb[0] + .59 * rgb[1] + .11 * rgb[2];
    }

    /** Changes RGB luminosity and scales the range without moving the desired luminosity. / RGB 명도를 바꾸고 목표 명도를 보존하며 범위를 축소한다.
     * @param rgb modifiable RGB components / 수정 가능한 RGB 성분
     * @param light desired result luminosity / 목표 결과 명도
     */
    private static void setLuminosity(double[] rgb, double light) {
        double offset = light - luminosity(rgb);
        double low = minimum(rgb) + offset;
        double high = maximum(rgb) + offset;
        double scale = 1;
        if (low < 0) {
            scale = light / (light - low);
        }
        if (high > 1) {
            scale = Math.min(scale, (1 - light) / (high - light));
        }
        // 명도를 기준으로 모든 성분을 같은 비율로 조여 가장 가까운 경계에 맞춘다.
        for (int i = 0; i < 3; i++) {
            rgb[i] = Math.max(0, Math.min(1, light + scale * (rgb[i] + offset - light)));
        }
    }

    /** Gets the smallest of the three process components used for hue. / 색조에 쓰는 세 프로세스 성분 중 가장 작은 값을 반환한다.
     * @param v three or four components / 3개 또는 4개 성분
     * @return smallest of the first three / 첫 세 성분의 최솟값
     */
    private static double minimum(double[] v) {
        return Math.min(v[0], Math.min(v[1], v[2]));
    }

    /** Gets the largest of the three process components used for hue. / 색조에 쓰는 세 프로세스 성분 중 가장 큰 값을 반환한다.
     * @param v three or four components / 3개 또는 4개 성분
     * @return largest of the first three / 첫 세 성분의 최댓값
     */
    private static double maximum(double[] v) {
        return Math.max(v[0], Math.max(v[1], v[2]));
    }
}
