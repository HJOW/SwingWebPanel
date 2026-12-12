package org.duckdns.hjow.swingwebpanel.video.vp8;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8BoolDecoder;

/** Decodes the subblock vectors of one split macroblock (RFC 6386 §16.4). / 분할 매크로블록 하나의 서브블록 벡터를 복호한다(RFC 6386 §16.4). */
final class Vp8SplitMotion {
    /** Maps luma subblocks to their partition in the four coded layouts. / 코딩 레이아웃 네 가지에서 휘도 서브블록을 파티션에 대응한다. */
    private static final int[][] GROUP = {
        { 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1 },
        { 0, 0, 1, 1, 0, 0, 1, 1, 0, 0, 1, 1, 0, 0, 1, 1 },
        { 0, 0, 1, 1, 0, 0, 1, 1, 2, 2, 3, 3, 2, 2, 3, 3 },
        { 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15 }
    };
    /** First subblock of each partition in decode order. / 복호 순서로 나타낸 파티션의 첫 서브블록. */
    private static final int[][] START = {
        { 0, 8 }, { 0, 2 }, { 0, 2, 8, 10 }, { 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15 }
    };
    /** Subblock motion tree probabilities for different neighbor relationships. / 이웃 관계별 서브블록 움직임 트리 확률. */
    private static final int[][] PROBABILITIES = {
        { 147, 136, 18 }, { 106, 145, 1 }, { 179, 121, 1 }, { 223, 1, 34 }, { 208, 1, 1 }
    };

    /** Prevents instantiation. / 인스턴스 생성을 막는다. */
    private Vp8SplitMotion() {
    }

    /** Reads the split layout and gives each of its sixteen luma blocks a motion vector. / 분할 레이아웃을 읽어 휘도 블록 16개의 움직임 벡터를 정한다.
     * @param reader first partition's mode reader / 첫 파티션의 모드 리더
     * @param probabilities probability tables for row and column displacement / 세로·가로 변위의 확률 표
     * @param best base motion for newly coded vectors / 새 벡터를 위한 기준 움직임
     * @param above preceding upper macroblock or null / 앞서 읽은 위 매크로블록 또는 null
     * @param left preceding left macroblock or null / 앞서 읽은 왼쪽 매크로블록 또는 null
     * @return the sixteen vectors in raster order / 래스터 순서의 벡터 16개
     * @throws MediaException if a coded vector exceeds the motion limits / 부호화한 벡터가 움직임 한도를 넘으면 발생 */
    static Vp8MotionVector[] read(Vp8BoolDecoder reader, int[][] probabilities, Vp8MotionVector best,
            Vp8BlockModes.Block above, Vp8BlockModes.Block left) throws MediaException {
        int layout = 3;
        if (reader.getBit(110) != 0) {
            layout = reader.getBit(111) == 0 ? 2 : reader.getBit(150);
        }
        Vp8MotionVector[] vectors = new Vp8MotionVector[16];
        int[] first = START[layout];
        int[] groups = GROUP[layout];
        // 파티션을 차례로 채워 뒤의 파티션이 앞서 복호한 이웃을 볼 수 있게 한다.
        for (int part = 0; part < first.length; part++) {
            int index = first[part];
            Vp8MotionVector leftVector = (index & 3) == 0 ? neighbor(left, index + 3) : vectors[index - 1];
            Vp8MotionVector aboveVector = index < 4 ? neighbor(above, index + 12) : vectors[index - 4];
            Vp8MotionVector vector = readVector(reader, probabilities, best, leftVector, aboveVector);
            for (int block = index; block < vectors.length; block++) { // 같은 파티션의 모든 블록에 벡터를 기록한다.
                if (groups[block] == part) {
                    vectors[block] = vector;
                }
            }
        }
        return vectors;
    }

    /** Retrieves a subblock motion from an already decoded neighbor. / 복호한 이웃의 서브블록 움직임을 읽는다.
     * @param block neighbor or null outside the picture / 이웃. 화면 밖이면 null
     * @param index neighbor subblock index / 이웃 서브블록 색인
     * @return selected vector or zero outside the picture / 선택 벡터. 화면 밖이면 영 벡터 */
    private static Vp8MotionVector neighbor(Vp8BlockModes.Block block, int index) {
        return block == null ? Vp8MotionVector.ZERO : block.motionAt(index);
    }

    /** Selects a neighbor, zero displacement or a newly coded difference. / 이웃, 영 변위 또는 새로 코딩한 차분을 선택한다.
     * @param reader mode reader / 모드 리더
     * @param probabilities probability tables for the two motion components / 두 움직임 성분의 확률 표
     * @param best base motion for a new displacement / 새 변위의 기준 움직임
     * @param left left subblock motion / 왼쪽 서브블록 움직임
     * @param above upper subblock motion / 위 서브블록 움직임
     * @return selected motion / 선택한 움직임
     * @throws MediaException on out-of-range motion / 움직임이 범위를 넘으면 발생 */
    private static Vp8MotionVector readVector(Vp8BoolDecoder reader, int[][] probabilities, Vp8MotionVector best,
            Vp8MotionVector left, Vp8MotionVector above) throws MediaException {
        boolean leftZero = left.matches(Vp8MotionVector.ZERO);
        boolean aboveZero = above.matches(Vp8MotionVector.ZERO);
        int context = left.matches(above) ? leftZero ? 4 : 3 : aboveZero ? 2 : leftZero ? 1 : 0;
        int[] choices = PROBABILITIES[context];
        if (reader.getBit(choices[0]) == 0) {
            return left;
        }
        if (reader.getBit(choices[1]) == 0) {
            return above;
        }
        if (reader.getBit(choices[2]) == 0) {
            return Vp8MotionVector.ZERO;
        }
        return Vp8BlockModes.addDisplacement(best, Vp8MotionVector.read(reader, probabilities));
    }
}
