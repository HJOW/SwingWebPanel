package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import org.duckdns.hjow.swingwebpanel.media.image.color.ColorProfile;

/** Maps PIMA ROMM RGB to display sRGB through its reference D50 white. / 기준 D50 백색점을 통해 PIMA ROMM RGB를 표시 sRGB에 대응한다. */
final class PdfJpxRommColor extends PdfColorSpace {
    /** Shared ROMM RGB converter for unit-normalized samples. / 단위 구간 샘플용 공용 ROMM RGB 변환기. */
    static final PdfJpxRommColor INSTANCE = new PdfJpxRommColor();
    /** Bradford adaptation from PIMA's relative colorimetric XYZ white. / PIMA의 상대 색도 XYZ 백색점에 대한 Bradford 적응. */
    private static final ColorProfile.XyzTransform XYZ = ColorProfile.fromXyz(new double[] { 0.9642, 1, 0.8249 });

    /** Creates the three-component normalized space. / 세 성분 정규화 색 공간을 만든다. */
    private PdfJpxRommColor() {
        super(3);
    }

    /** Linearizes ROMM primaries and converts their tristimulus values. / ROMM 원색을 선형화한 뒤 삼자극값을 변환한다.
     * @param values normalized nonlinear red, green and blue / 정규화된 비선형 빨강·초록·파랑
     * @return opaque display sRGB color / 불투명 표시 sRGB 색
     */
    Color rgb(double[] values) {
        double red = linear(component(values, 0));
        double green = linear(component(values, 1));
        double blue = linear(component(values, 2));
        return new Color(XYZ.convert(0.7977 * red + 0.1352 * green + 0.0313 * blue,
                0.2880 * red + 0.7119 * green + 0.0001 * blue, 0.8249 * blue));
    }

    /** Inverts the ROMM RGB 1.8 power law and its linear segment. / ROMM RGB 거듭제곱 1.8과 선형 구간을 역적용한다.
     * @param nonlinear normalized encoded sample / 정규화한 부호화 샘플
     * @return linear primary level / 선형 원색 레벨
     */
    private static double linear(double nonlinear) {
        return nonlinear < 1.0 / 32 ? nonlinear / 16 : Math.pow(nonlinear, 1.8);
    }
}
