package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks Modular neighbor, context-property, and weighted-error recurrences.
 * <p>
 * Modular 이웃, 문맥 속성과 가중 오차 반복 계산을 검증한다.
 */
public final class JpegXlModularPredictionTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXlModularPredictionTest() {
    }

    /** Checks first-row and first-column extensions, clamped gradients, and reference properties. / 첫 행과 열의 확장, 경사 제한과 참조 속성을 검증한다. */
    public void testEdgesAndProperties() {
        JpegXlModularPrediction common = new JpegXlModularPrediction();
        int[] plane = {4, 8, 16, 1, 2, 3};
        common.neighbors(plane, 3, 0, 0);
        Check.equal(Long.valueOf(0), Long.valueOf(common.predict(5, 0)), "initial gradient");
        common.neighbors(plane, 3, 0, 1);
        Check.equal(Long.valueOf(4), Long.valueOf(common.predict(1, 0)), "left at the row edge uses top");
        common.neighbors(plane, 3, 1, 1);
        Check.equal(Long.valueOf(5), Long.valueOf(common.predict(5, 0)), "interior gradient");
        int[] context = new int[20];
        context[9] = 4;
        common.properties(context, 1);
        Check.equal(-3, context[8], "gradient difference from the previous sample");
        Check.equal(-8, context[12], "top minus north-east");
        JpegXlModularPrediction.reference(context, 16, plane, 3, 1, 1);
        Check.equal(2, context[16], "prior channel sample");
        Check.equal(3, context[18], "reference residual magnitude");
        Check.equal(-3, context[19], "reference residual");
        Check.equal(Long.valueOf(Integer.MAX_VALUE), Long.valueOf(JpegXlModularPrediction.gradient(
                Integer.MAX_VALUE, Integer.MAX_VALUE - 1L, -1)), "extreme gradient clamped to upper endpoint");
    }

    /** Checks the adaptive error property and initial row choices. / 적응 오차 속성과 첫 행의 선택을 검증한다. */
    public void testWeightedErrors() throws MediaException {
        int[] context = new int[JpegXlModularPrediction.BASE_PROPERTIES];
        JpegXlWeightedPrediction state = new JpegXlWeightedPrediction(2,
                JpegXlWeightedPrediction.readParameters(new JpegXlBits(new byte[] {1})));
        Check.equal(Long.valueOf(0), Long.valueOf(state.predict(context, 0, 0, 0, 0, 0, 0, 0)), "first weighted guess");
        state.update(0, 0, 17);
        Check.equal(Long.valueOf(17), Long.valueOf(state.predict(context, 1, 0, 17, 17, 17, 17, 17)), "first-row clamp");
        Check.equal(-136, context[JpegXlModularPrediction.WEIGHTED_PROPERTY], "fixed-point preceding error");
        state.update(1, 0, 17);
        Check.equal(Long.valueOf(17), Long.valueOf(state.predict(context, 0, 1, 17, 17, 17, 17, 17)), "second-row clamp");
    }
}
