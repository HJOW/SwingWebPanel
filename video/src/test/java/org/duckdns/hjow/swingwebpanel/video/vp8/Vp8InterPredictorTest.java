package org.duckdns.hjow.swingwebpanel.video.vp8;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks VP8 reference sampling, edge extension and sub-pixel interpolation. / VP8 참조 표본·테두리 확장과 부분 화소 보간을 검증한다. */
public final class Vp8InterPredictorTest {
    /** Creates the test suite. / 시험 모음을 만든다. */
    public Vp8InterPredictorTest() {
    }

    /** Checks offsets, destination stride and clamping at all plane edges. / 위치, 대상 행 간격과 평면 테두리의 변위 제한을 확인한다. */
    public void testIntegerMotionAndPlaneEdges() {
        byte[] source = { 99, 1, 2, 3, 99, 4, 5, 6, 99 };
        Vp8InterPredictor.Plane plane = new Vp8InterPredictor.Plane(source, 1, 3, 2, 4);
        byte[] output = new byte[8];
        Vp8InterPredictor predictor = new Vp8InterPredictor();
        predictor.predict(plane, 0, 0, -8, 8, 2, 2, 0, output, 1, 4);
        Check.equal(4, output[1] & 255, "left edge replicated");
        Check.equal(4, output[2] & 255, "unshifted first column");
        Check.equal(4, output[5] & 255, "bottom edge replicated");
        Check.equal(0, output[4] & 255, "destination padding stays unchanged");
        predictor.predict(plane, 2, 1, 8, -16, 1, 1, 0, output, 0, 1);
        Check.equal(3, output[0] & 255, "right and top edges replicated");
    }

    /** Distinguishes six-tap and bilinear interpolation on an impulse and a signed diagonal vector. / 임펄스와 부호 있는 대각선 벡터에서 6탭·선형 보간을 구분한다. */
    public void testFractionalMotionFilters() {
        Vp8InterPredictor predictor = new Vp8InterPredictor();
        Vp8InterPredictor.Plane impulse = new Vp8InterPredictor.Plane(new byte[] { 0, 0, (byte) 200, 0, 0, 0, 0, 0 },
                0, 8, 1, 8);
        byte[] output = new byte[4];
        predictor.predict(impulse, 1, 0, 2, 0, 4, 1, 0, output, 0, 4);
        Check.equal(56, output[0] & 255, "six-tap one-quarter neighbor contribution");
        Check.equal(169, output[1] & 255, "six-tap one-quarter center contribution");
        Check.equal(0, output[2] & 255, "negative six-tap response is clipped");
        predictor.predict(impulse, 1, 0, 2, 0, 4, 1, 1, output, 0, 4);
        Check.equal(50, output[0] & 255, "bilinear one-quarter neighbor contribution");
        Check.equal(150, output[1] & 255, "bilinear one-quarter center contribution");
        byte[] points = new byte[64];
        points[2 * 8 + 2] = (byte) 200;
        predictor.predict(new Vp8InterPredictor.Plane(points, 0, 8, 8, 8), 2, 2, 2, 2, 1, 1, 0, output, 0, 1);
        Check.equal(143, output[0] & 255, "bicubic rounding after both passes");
        byte[] grid = new byte[36];
        for (int y = 0; y < 6; y++) { // 가로와 세로 기울기가 다른 참조 평면을 만든다.
            for (int x = 0; x < 6; x++) { // 기울기에서 기대 표본을 계산할 수 있다.
                grid[y * 6 + x] = (byte) (20 * x + 16 * y);
            }
        }
        Vp8InterPredictor.Plane gradient = new Vp8InterPredictor.Plane(grid, 0, 6, 6, 6);
        predictor.predict(gradient, 2, 3, -4, 2, 1, 1, 2, output, 0, 1);
        Check.equal(82, output[0] & 255, "negative horizontal half-pel and positive vertical quarter-pel");
        predictor.predict(gradient, 0, 0, -2, -4, 1, 1, 2, output, 0, 1);
        Check.equal(0, output[0] & 255, "fractional samples across the top and left are replicated");
    }

    /** Checks the rounding of split chroma motion and version-three truncation. / 분할 색차 움직임의 반올림과 버전 3의 정수 화소 절삭을 확인한다. */
    public void testChromaVectorRounding() {
        Check.equal(1, Vp8InterPredictor.chromaComponent(0, 0, 2, 2, 0), "positive tie rounds away from zero");
        Check.equal(-1, Vp8InterPredictor.chromaComponent(0, 0, -2, -2, 2), "negative tie rounds away from zero");
        Check.equal(0, Vp8InterPredictor.chromaComponent(0, 0, 2, 2, 3), "positive fraction drops for full-pixel chroma");
        Check.equal(-8, Vp8InterPredictor.chromaComponent(0, 0, -2, -2, 3), "negative motion keeps the integer floor");
    }
}
