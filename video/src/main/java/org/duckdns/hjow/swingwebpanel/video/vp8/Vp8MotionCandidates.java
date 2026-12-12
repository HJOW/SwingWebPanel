package org.duckdns.hjow.swingwebpanel.video.vp8;

/** Counts motion candidates from above, left, and above-left (RFC 6386 §16.3). / 위·왼쪽·왼쪽 위 움직임 후보를 계수한다(RFC 6386 §16.3). */
final class Vp8MotionCandidates {
    /** Nonzero candidate groups in neighbor order. / 이웃 순서의 영이 아닌 후보 묶음. */
    private final Vp8MotionVector[] vectors = new Vp8MotionVector[3];
    /** Weight of each nonzero candidate group. / 영이 아닌 후보 묶음의 가중치. */
    private final int[] weights = new int[3];
    /** Number of nonzero groups. / 영이 아닌 후보 묶음 수. */
    private int groups;
    /** Weighted count of zero displacements. / 영 변위의 가중합. */
    private int zeros;
    /** Weighted count of neighbors coded with split motion. / 분할 움직임을 사용한 이웃의 가중합. */
    private int splits;

    /** Creates reusable scratch state for a frame. / 한 프레임에서 재사용할 작업 상태를 만든다. */
    Vp8MotionCandidates() {
    }

    /** Starts a new macroblock's candidate search. / 새 매크로블록의 후보 탐색을 시작한다. */
    void reset() {
        groups = 0;
        zeros = 0;
        splits = 0;
    }

    /** Counts one neighbor, converting its motion to the current reference sign. / 이웃 하나의 움직임을 현재 참조 부호로 변환하고 계수한다.
     * @param motion neighbor's vector, or null for an intra or absent neighbor / 이웃의 벡터. 인트라 또는 이웃이 없으면 null
     * @param reversed whether the reference signs differ / 참조 부호가 서로 다른지 여부
     * @param split whether the neighbor uses split motion / 이웃의 분할 움직임 사용 여부
     * @param weight two for above and left, one for above-left / 위·왼쪽은 2, 왼쪽 위는 1 */
    void add(Vp8MotionVector motion, boolean reversed, boolean split, int weight) {
        if (motion == null) {
            return;
        }
        if (split) {
            splits += weight;
        }
        if (motion.matches(Vp8MotionVector.ZERO)) {
            zeros += weight;
            return;
        }
        Vp8MotionVector adjusted = reversed ? new Vp8MotionVector(-motion.row, -motion.column) : motion;
        // 연속으로 같은 벡터를 쓰는 이웃의 가중치는 하나의 후보에 합친다.
        if (groups != 0 && vectors[groups - 1].matches(adjusted)) {
            weights[groups - 1] += weight;
        } else {
            vectors[groups] = adjusted;
            weights[groups++] = weight;
        }
    }

    /** Merges a repeated diagonal candidate and ranks the nearest two. / 반복된 대각선 후보를 합치고 가까운 두 후보의 순서를 정한다. */
    void rank() {
        // 대각선 이웃이 첫 후보를 반복하면 첫 후보의 가중치를 더한다.
        if (groups == 3 && vectors[0].matches(vectors[2])) {
            weights[0] += weights[2];
        }
        if (groups >= 2 && weights[1] > weights[0]) {
            Vp8MotionVector first = vectors[0];
            vectors[0] = vectors[1];
            vectors[1] = first;
            int weight = weights[0];
            weights[0] = weights[1];
            weights[1] = weight;
        }
    }

    /** Returns the nearest nonzero candidate, with zero as the fallback. / 가장 가까운 영이 아닌 후보를 반환하고 없으면 영 벡터를 쓴다.
     * @return nearest vector / 가장 가까운 벡터 */
    Vp8MotionVector nearest() {
        return groups == 0 ? Vp8MotionVector.ZERO : vectors[0];
    }

    /** Returns the second nearest candidate. / 두 번째로 가까운 후보를 반환한다.
     * @return second vector or zero / 두 번째 벡터 또는 영 벡터 */
    Vp8MotionVector near() {
        return groups < 2 ? Vp8MotionVector.ZERO : vectors[1];
    }

    /** Returns the base vector for a newly coded displacement. / 새로 부호화한 변위의 기준 벡터를 반환한다.
     * @return most likely vector, preferring nearest on a tie / 가능성이 높은 벡터. 동률이면 가장 가까운 벡터 */
    Vp8MotionVector best() {
        return nearestWeight() >= zeros ? nearest() : Vp8MotionVector.ZERO;
    }

    /** Returns the zero-motion context. / 영 변위의 문맥 값을 반환한다.
     * @return weighted count / 가중합 */
    int zeroWeight() {
        return zeros;
    }

    /** Returns the nearest-motion context. / 가장 가까운 움직임의 문맥 값을 반환한다.
     * @return weighted count / 가중합 */
    int nearestWeight() {
        return groups == 0 ? 0 : weights[0];
    }

    /** Returns the near-motion context. / 두 번째로 가까운 움직임의 문맥 값을 반환한다.
     * @return weighted count / 가중합 */
    int nearWeight() {
        return groups < 2 ? 0 : weights[1];
    }

    /** Returns the split-motion context. / 분할 움직임 문맥 값을 반환한다.
     * @return weighted count / 가중합 */
    int splitWeight() {
        return splits;
    }
}
