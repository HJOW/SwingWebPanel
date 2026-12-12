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

    /** Decodes upper and lower split portions using distinct reference choices. / 다른 참조 선택으로 위·아래 분할 부분을 복호한다.
     * @throws MediaException if the split data is rejected / 분할 데이터를 거부하면 발생 */
    public void testSplitUsesAboveAndZeroVectors() throws MediaException {
        Vp8MotionVector aboveMotion = new Vp8MotionVector(-2, 2);
        Vp8BlockModes.Block above = new Vp8BlockModes.Block(Vp8BlockModes.Prediction.NEAR, Vp8BlockModes.Reference.LAST,
                aboveMotion, null, 0, false, 0, 0, null);
        Vp8BlockModes.Block left = new Vp8BlockModes.Block(Vp8BlockModes.Prediction.NEW, Vp8BlockModes.Reference.LAST,
                new Vp8MotionVector(8, 12), null, 0, false, 0, 0, null);
        // 위·아래 레이아웃(110), 위 이웃(10), 영 벡터(110) 분기를 문맥별 확률로 부호화했다.
        byte[] bytes = { (byte) 209, 76, 0, 0 };
        Vp8BoolDecoder reader = new Vp8BoolDecoder(bytes, 0, bytes.length);
        Vp8MotionVector[] split = Vp8SplitMotion.read(reader, new Vp8Probabilities().motion, Vp8MotionVector.ZERO, above, left);
        for (int index = 0; index < split.length; index++) { // 위 두 행과 아래 두 행에 선택한 벡터를 전부 전파한다.
            Check.isTrue(split[index].matches(index < 8 ? aboveMotion : Vp8MotionVector.ZERO), "vector for split subblock " + index);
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
