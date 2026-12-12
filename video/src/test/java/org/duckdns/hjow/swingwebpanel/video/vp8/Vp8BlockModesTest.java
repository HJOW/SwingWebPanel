package org.duckdns.hjow.swingwebpanel.video.vp8;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8BoolDecoder;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies the VP8 inter prediction tree and the range of newly coded motion. / VP8 인터 예측 트리와 새 움직임의 범위를 검증한다. */
public final class Vp8BlockModesTest {
    /** Creates the test suite. / 시험 모음을 만든다. */
    public Vp8BlockModesTest() {
    }

    /** Exercises the five inter choices through their weighted probability contexts. / 가중 확률 문맥을 적용한 인터 모드 다섯 가지를 확인한다. */
    public void testPredictionTreeAndWeightedContext() {
        Vp8MotionCandidates candidates = new Vp8MotionCandidates();
        // 비어 있는 이웃의 문맥에서 RFC §16.3 분기열별 산술 구간의 중앙 바이트를 사용한다.
        check(candidates, Vp8BlockModes.Prediction.ZERO, new byte[] { 3, (byte) 128, 0, 0 });
        check(candidates, Vp8BlockModes.Prediction.NEAREST, new byte[] { 7, (byte) 128, 0, 0 });
        check(candidates, Vp8BlockModes.Prediction.NEAR, new byte[] { 8, (byte) 128, 0, 0 });
        check(candidates, Vp8BlockModes.Prediction.NEW, new byte[] { 77, (byte) 128, 0, 0 });
        check(candidates, Vp8BlockModes.Prediction.SPLIT, new byte[] { (byte) 200, (byte) 128, 0, 0 });
        // 영 움직임을 가진 위 이웃의 가중치 2가 첫 분기의 확률을 7에서 135로 바꾼다.
        candidates.add(Vp8MotionVector.ZERO, false, false, 2);
        candidates.rank();
        check(candidates, Vp8BlockModes.Prediction.ZERO, new byte[] { 67, 0, 0, 0 });
    }

    /** Confirms inclusive signed motion boundaries after summing a differential vector. / 차분을 더한 부호 있는 움직임 변위의 양끝을 확인한다.
     * @throws MediaException if a valid vector is rejected / 유효한 벡터를 거부하면 발생 */
    public void testDifferentialMotionLimits() throws MediaException {
        Vp8MotionVector base = new Vp8MotionVector(-32760, 32752);
        Vp8MotionVector inside = Vp8BlockModes.addDisplacement(base, new Vp8MotionVector(-8, 8));
        Check.equal(-32768, inside.row, "minimum signed displacement");
        Check.equal(32760, inside.column, "maximum signed displacement");
        try {
            Vp8BlockModes.addDisplacement(base, new Vp8MotionVector(-10, 8));
            throw new AssertionError("coded motion outside the legal range was accepted");
        } catch (MediaException error) {
            Check.equal(MediaException.Kind.CORRUPT, error.getKind(), "motion out of range");
        }
    }

    /** Verifies one encoded prediction path. / 부호화한 예측 경로 하나를 확인한다.
     * @param candidates motion context / 움직임 문맥
     * @param expected expected prediction / 기대 예측
     * @param bytes encoded branch choices / 부호화한 분기 선택 */
    private static void check(Vp8MotionCandidates candidates, Vp8BlockModes.Prediction expected, byte[] bytes) {
        Vp8BoolDecoder reader = new Vp8BoolDecoder(bytes, 0, bytes.length);
        Check.equal(expected, Vp8BlockModes.prediction(reader, candidates), "mode tree result");
    }
}
