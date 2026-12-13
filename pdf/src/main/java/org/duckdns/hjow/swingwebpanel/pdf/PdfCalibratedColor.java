package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.io.IOException;
import java.util.Arrays;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.media.image.color.ColorProfile;

/** Represents CalGray, CalRGB and Lab in terms of white-relative CIE XYZ. / 백색점 기준 CIE XYZ로 CalGray·CalRGB·Lab을 표현한다. */
final class PdfCalibratedColor extends PdfColorSpace {

    /** PDF default black point. / PDF 기본 검정점. */
    private static final double[] BLACK = { 0, 0, 0 };
    /** PDF default CalRGB exponents. / PDF 기본 CalRGB 지수. */
    private static final double[] UNIT_GAMMA = { 1, 1, 1 };
    /** PDF default CalRGB matrix in column order. / 열 순서로 저장한 PDF 기본 CalRGB 행렬. */
    private static final double[] IDENTITY = { 1, 0, 0, 0, 1, 0, 0, 0, 1 };
    /** Default a* and b* limits for PDF Lab. / PDF Lab의 a*·b* 기본 범위. */
    private static final double[] LAB_LIMITS = { -100, 100, -100, 100 };

    /** PDF CIE white point. / PDF CIE 백색점. */
    private final double[] white;
    /** PDF CIE black point. / PDF CIE 검정점. */
    private final double[] black;
    /** Component exponents, or null for Lab. / 성분별 지수 또는 Lab이면 null. */
    private final double[] gamma;
    /** CalRGB matrix stored by columns, or null for CalGray and Lab. / 열별 CalRGB 행렬 또는 CalGray·Lab이면 null. */
    private final double[] matrix;
    /** Inverse CalRGB matrix in row order, or null when unavailable. / 행 순서의 CalRGB 역행렬, 사용할 수 없으면 null. */
    private final double[][] inverse;
    /** Shared browser transform from this white point's XYZ to sRGB. / 이 백색점의 XYZ에서 sRGB로 변환하는 브라우저 공용 변환. */
    private final ColorProfile.XyzTransform transform;

    /** Binds the calibration parameters and shared RGB transform. / 보정 매개변수와 공유 RGB 변환을 연결한다.
     * @param range source component intervals / 원본 성분 구간
     * @param white calibrated reference white / 보정 기준 백색
     * @param black calibrated reference black / 보정 기준 검정
     * @param gamma gamma coefficients or null for Lab / 감마 계수 또는 Lab이면 null
     * @param matrix CalRGB matrix or null / CalRGB 행렬 또는 null
     * @throws PdfException if the white point cannot be adapted / 백색점을 적응할 수 없을 때
     */
    private PdfCalibratedColor(double[] range, double[] white, double[] black, double[] gamma, double[] matrix) throws PdfException {
        super(range);
        this.white = white;
        this.black = black;
        this.gamma = gamma;
        this.matrix = matrix;
        inverse = matrix == null ? null : ColorProfile.invertColumns(matrix);
        transform = ColorProfile.fromXyz(white);
        if (transform == null) {
            throw PdfLexer.error("Invalid PDF colour space WhitePoint", 0);
        }
    }

    /** Reads the calibration dictionary for one supported CIE-based family. / 지원하는 CIE 기반 계열 하나의 보정 사전을 읽는다.
     * @param file open PDF / 열린 PDF
     * @param family CalGray, CalRGB or Lab / CalGray·CalRGB·Lab 중 하나
     * @param value resolved parameter dictionary / 해석한 매개변수 사전
     * @return colour space conversion / 색 공간 변환
     * @throws IOException on invalid calibration data / 잘못된 보정 데이터 시
     */
    static PdfCalibratedColor read(PdfFile file, String family, PdfObject value) throws IOException {
        Map<String, PdfObject> entries = PdfCatalog.dictionary(value, family);
        double[] white = numbers(file, entries.get("WhitePoint"), "WhitePoint", 3, null);
        double[] black = numbers(file, entries.get("BlackPoint"), "BlackPoint", 3, BLACK);
        // 검정점의 각 삼자극값은 음이 아니어야 한다.
        for (double coordinate : black) {
            if (coordinate < 0) {
                throw PdfLexer.error("Invalid PDF colour space BlackPoint", 0);
            }
        }
        if ("Lab".equals(family)) {
            double[] ab = numbers(file, entries.get("Range"), "Lab Range", 4, LAB_LIMITS);
            if (ab[0] > ab[1] || ab[2] > ab[3]) {
                throw PdfLexer.error("Reversed PDF Lab colour range", 0);
            }
            return new PdfCalibratedColor(new double[] { 0, 100, ab[0], ab[1], ab[2], ab[3] }, white, black, null, null);
        }
        if ("CalGray".equals(family)) {
            PdfObject exponent = file.resolve(entries.get("Gamma"));
            double gamma = PdfCatalog.missing(exponent) ? 1 : numeric(exponent, "Gamma");
            requirePositive(gamma);
            return new PdfCalibratedColor(unitRanges(1), white, black, new double[] { gamma }, null);
        }
        double[] gamma = numbers(file, entries.get("Gamma"), "Gamma", 3, UNIT_GAMMA);
        // CalRGB의 각 원색마다 양의 감마인지 확인한다.
        for (double exponent : gamma) {
            requirePositive(exponent);
        }
        double[] matrix = numbers(file, entries.get("Matrix"), "Matrix", 9, IDENTITY);
        return new PdfCalibratedColor(unitRanges(3), white, black, gamma, matrix);
    }

    /** Validates a calibrated gamma curve. / 보정 감마 곡선의 지수를 검증한다.
     * @param value supplied gamma value / 제공한 감마 값
     * @throws PdfException if gamma is not positive / 감마가 양수가 아닐 때
     */
    private static void requirePositive(double value) throws PdfException {
        if (!(value > 0)) {
            throw PdfLexer.error("Nonpositive PDF colour space Gamma", 0);
        }
    }

    /** Checks whether a calibrated space can receive unscaled device values. / 보정 색 공간이 조정하지 않은 장치 값을 받을 수 있는지 확인한다.
     * @return true for CalGray and CalRGB / CalGray 또는 CalRGB이면 true
     */
    boolean canReplaceDevice() {
        return gamma != null;
    }

    /** Allows CalGray and invertible CalRGB process values in transparency groups. / 투명도 그룹에서 CalGray와 역변환 가능한 CalRGB 프로세스 값을 허용한다.
     * @return bidirectional calibrated space or null / 양방향 보정 공간 또는 null
     */
    PdfColorSpace blendingSpace() {
        return gamma != null && (components == 1 || inverse != null) ? this : null;
    }

    /** Compares calibration values for zero-loss copies between two instances. / 두 인스턴스 사이에 무손실로 복사할 수 있는지 보정 값을 비교한다.
     * @param other second colour space / 두 번째 색 공간
     * @return whether both have identical calibration / 보정 값이 같은지 여부
     */
    boolean sameSpace(PdfColorSpace other) {
        if (!(other instanceof PdfCalibratedColor)) {
            return false;
        }
        PdfCalibratedColor calibrated = (PdfCalibratedColor) other;
        return Arrays.equals(white, calibrated.white) && Arrays.equals(black, calibrated.black)
                && Arrays.equals(gamma, calibrated.gamma) && Arrays.equals(matrix, calibrated.matrix);
    }

    /** Converts encoded sRGB through adapted XYZ and the inverse PDF calibration. / 적응한 XYZ와 PDF 역보정을 차례대로 적용해 부호화한 sRGB를 변환한다.
     * @param source encoded RGB triplet / 부호화한 RGB 세 성분
     * @param target calibrated normalized components / 정규화한 보정 성분
     * @throws PdfException if the calibration is not invertible / 보정을 역변환할 수 없을 때
     */
    void fromRgb(double[] source, double[] target) throws PdfException {
        double[] xyz = new double[3];
        if (blendingSpace() == null || !transform.reverse(source, xyz)) {
            throw PdfLexer.error("Non-invertible PDF blending calibration", 0);
        }
        // 검정점 보상을 되돌린 후 감마와 원색 변환을 구한다.
        for (int axis = 0; axis < xyz.length; axis++) {
            double shadow = black[axis];
            if (shadow > 0 && shadow < white[axis]) {
                xyz[axis] = xyz[axis] * ((white[axis] - shadow) / white[axis]) + shadow;
            }
        }
        if (components == 1) {
            target[0] = Math.pow(PdfDeviceColor.unit(xyz[1]), 1 / gamma[0]);
            return;
        }
        // 각 원색의 선형 기여도를 복원하고 반대 감마를 적용한다.
        for (int i = 0; i < components; i++) {
            double value = inverse[i][0] * xyz[0] + inverse[i][1] * xyz[1] + inverse[i][2] * xyz[2];
            target[i] = Math.pow(PdfDeviceColor.unit(value), 1 / gamma[i]);
        }
    }

    /** Uses the calibrated CIE Y coordinate for transparency masks. / 투명도 마스크에 보정된 CIE Y 좌표를 사용한다.
     * @param values normalized calibrated colours / 정규화한 보정 색
     * @return normalized CIE Y / 정규화한 CIE Y
     */
    double luminosity(double[] values) {
        double a = Math.pow(component(values, 0), gamma[0]);
        if (components == 1) {
            return a;
        }
        double b = Math.pow(component(values, 1), gamma[1]);
        double c = Math.pow(component(values, 2), gamma[2]);
        return PdfDeviceColor.unit(matrix[1] * a + matrix[4] * b + matrix[7] * c);
    }

    /** Computes the calibrated XYZ triplet and maps it to the display profile. / 보정한 XYZ 값 세 개를 구해 표시 프로파일에 대응시킨다.
     * @param values source components / 원본 성분
     * @return opaque sRGB colour for drawing / 그리기에 사용할 불투명 sRGB 색
     * @throws PdfException if the XYZ values overflow / XYZ 값이 넘칠 때
     */
    Color rgb(double[] values) throws PdfException {
        if (gamma == null) {
            double lightness = (component(values, 0) + 16) / 116;
            return xyz(white[0] * labFactor(lightness + component(values, 1) / 500),
                    white[1] * labFactor(lightness), white[2] * labFactor(lightness - component(values, 2) / 200));
        }
        double a = Math.pow(component(values, 0), gamma[0]);
        if (components == 1) {
            return xyz(white[0] * a, white[1] * a, white[2] * a);
        }
        double b = Math.pow(component(values, 1), gamma[1]);
        double c = Math.pow(component(values, 2), gamma[2]);
        return xyz(matrix[0] * a + matrix[3] * b + matrix[6] * c,
                matrix[1] * a + matrix[4] * b + matrix[7] * c, matrix[2] * a + matrix[5] * b + matrix[8] * c);
    }

    /** Compensates the calibrated black point and converts the resulting XYZ. / 보정 검정점을 보상한 XYZ를 변환한다.
     * @param x X coordinate / X 좌표
     * @param y Y coordinate / Y 좌표
     * @param z Z coordinate / Z 좌표
     * @return opaque sRGB colour / 불투명 sRGB 색
     * @throws PdfException if a coordinate is not finite / 좌표가 유한하지 않을 때
     */
    private Color xyz(double x, double y, double z) throws PdfException {
        x = compensate(x, 0);
        y = compensate(y, 1);
        z = compensate(z, 2);
        if (!finite(x) || !finite(y) || !finite(z)) {
            throw PdfLexer.error("Nonfinite PDF calibrated colour", 0);
        }
        return new Color(transform.convert(x, y, z));
    }

    /** Maps the diffuse black to zero and preserves the white point. / 확산 검정점을 0으로 대응시키고 백색점을 보존한다.
     * @param value input tristimulus value / 입력 삼자극값
     * @param axis coordinate index / 좌표 번호
     * @return compensated value / 보상한 값
     */
    private double compensate(double value, int axis) {
        double shadow = black[axis];
        if (shadow == 0 || shadow >= white[axis]) {
            return value;
        }
        return (value - shadow) / (white[axis] - shadow) * white[axis];
    }

    /** Applies the CIE Lab inverse transfer function. / CIE Lab 역전달 함수를 적용한다.
     * @param value transformed Lab coordinate / 변환한 Lab 좌표
     * @return white-relative tristimulus factor / 백색점 기준 삼자극 계수
     */
    static double labFactor(double value) {
        return value >= 6.0 / 29 ? value * value * value : (108.0 / 841) * (value - 4.0 / 29);
    }

    /** Tests whether a tristimulus value is finite. / 삼자극값이 유한한지 검사한다.
     * @param value tested coordinate / 검사할 좌표
     * @return true for a finite value / 유한한 값이면 true
     */
    private static boolean finite(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value);
    }
}
