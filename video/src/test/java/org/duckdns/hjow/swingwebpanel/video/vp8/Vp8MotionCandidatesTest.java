package org.duckdns.hjow.swingwebpanel.video.vp8;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks the weighted VP8 neighboring motion contexts. / 가중치를 적용한 VP8 움직임 이웃 문맥을 확인한다. */
public final class Vp8MotionCandidatesTest {
    /** Creates the test suite. / 시험 모음을 만든다. */
    public Vp8MotionCandidatesTest() {
    }

    /** Counts a repeated diagonal vector after converting its reference sign. / 참조 부호를 바꾼 대각선 벡터가 반복되면 가중치를 더한다. */
    public void testDiagonalRepeatAndSignBias() {
        Vp8MotionCandidates candidates = new Vp8MotionCandidates();
        Vp8MotionVector first = new Vp8MotionVector(4, 8);
        Vp8MotionVector second = new Vp8MotionVector(2, -4);
        candidates.add(first, false, false, 2);
        candidates.add(second, false, true, 2);
        candidates.add(new Vp8MotionVector(-4, -8), true, true, 1);
        candidates.rank();
        Check.isTrue(candidates.nearest().matches(first) && candidates.near().matches(second), "diagonal repeat preserves the first group");
        Check.equal(3, candidates.nearestWeight(), "nearest weight includes the sign-adjusted diagonal");
        Check.equal(2, candidates.nearWeight(), "second group keeps its own weight");
        Check.equal(3, candidates.splitWeight(), "split weights are independent of the groups");
    }

    /** Promotes the heavier left vector and resets the scratch search for the next block. / 더 무거운 왼쪽 벡터를 올리고 다음 블록용 탐색 상태를 초기화한다. */
    public void testWeightOrderAndZeroFallback() {
        Vp8MotionCandidates candidates = new Vp8MotionCandidates();
        Vp8MotionVector above = new Vp8MotionVector(4, 0);
        Vp8MotionVector left = new Vp8MotionVector(6, 8);
        candidates.add(above, false, false, 2);
        candidates.add(left, false, false, 2);
        candidates.add(left, false, false, 1);
        candidates.rank();
        Check.isTrue(candidates.nearest().matches(left) && candidates.near().matches(above), "left and diagonal outweigh above");
        candidates.reset();
        candidates.add(Vp8MotionVector.ZERO, false, true, 2);
        candidates.add(null, false, false, 2);
        candidates.add(left, false, false, 1);
        candidates.rank();
        Check.equal(2, candidates.zeroWeight(), "intra neighbor adds no zero-motion weight");
        Check.isTrue(candidates.best().matches(Vp8MotionVector.ZERO), "zero wins the new-vector base over diagonal");
        Check.isTrue(candidates.near().matches(Vp8MotionVector.ZERO), "previous search results are unavailable");
        Check.equal(2, candidates.splitWeight(), "zero vector still counts as a split neighbor");
    }
}
