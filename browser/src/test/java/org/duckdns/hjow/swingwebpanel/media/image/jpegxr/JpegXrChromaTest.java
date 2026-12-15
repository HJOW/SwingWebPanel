package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies the example chroma weights and edge replication of T.832 Table 181.
 * T.832 표 181의 예시 색차 가중치와 가장자리 복제를 검증한다. */
public final class JpegXrChromaTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public JpegXrChromaTest() {
    }

    /** Checks the sampled x and y phases before and after centering. / 중심 위치를 바꿨을 때 가로·세로 표본의 위상을 확인한다. */
    public void testTwoTapPhasesAndEdges() {
        int[] plane = { 0, 8, 16, 32, 40, 48 };
        Check.equal(0L, JpegXrChroma.sample(plane, 3, 0, 0, false, 2, 0), "first chroma sample extends to the left");
        Check.equal(2L, JpegXrChroma.sample(plane, 3, 1, 0, false, 2, 0), "centered horizontal odd phase");
        Check.equal(6L, JpegXrChroma.sample(plane, 3, 2, 0, false, 2, 0), "centered horizontal even phase");
        Check.equal(8L, JpegXrChroma.sample(plane, 3, 2, 0, false, 0, 0), "co-sited horizontal even phase");
        Check.equal(8L, JpegXrChroma.sample(plane, 3, 3, 0, false, 4, 0), "right-sited horizontal odd phase");
        Check.equal(14L, JpegXrChroma.sample(plane, 3, 2, 1, true, 2, 2), "vertical interpolation then horizontal interpolation");
        Check.equal(48L, JpegXrChroma.sample(plane, 3, 5, 3, true, 2, 2), "replicated right and bottom edges");
    }
}
