package org.duckdns.hjow.swingwebpanel.video.vp9;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** A VP9 motion vector in one-eighth luma sample units. / 휘도 표본 1/8 단위의 VP9 움직임 벡터. */
final class Vp9MotionVector {

    /** No motion in either dimension. / 두 방향 모두 움직임이 없음. */
    static final Vp9MotionVector ZERO = new Vp9MotionVector(0, 0);
    /** Joint tree: zero, column only, row only, or both. / 움직임 여부 트리: 없음, 열만, 행만 또는 둘 다. */
    private static final int[] JOINTS = { 0, 2, -1, 4, -2, -3 };
    /** Magnitude class tree. / 크기 등급 트리. */
    private static final int[] CLASSES = { 0, 2, -1, 4, 6, 8, -2, -3, 10, 12, -4, -5, -6, 14, 16, 18, -7, -8, -9, -10 };
    /** Two-bit fraction tree. / 2비트 소수부 트리. */
    private static final int[] FRACTIONS = { 0, 2, -1, 4, -2, -3 };
    /** First row or column sign probability in the motion-vector group. / 움직임 벡터 그룹의 첫 행 또는 열 부호 확률. */
    private static final int SIGN = Vp9CompressedHeader.MOTION_VECTOR + 3;
    /** First row or column fractional probability. / 첫 행 또는 열 소수부 확률. */
    private static final int FRACTION = SIGN + 44;
    /** First row or column precision probability. / 첫 행 또는 열 정밀도 확률. */
    private static final int PRECISION = FRACTION + 18;
    /** Vertical displacement in one-eighth luma samples. / 휘도 표본 1/8 단위의 세로 이동량. */
    final int row;
    /** Horizontal displacement in one-eighth luma samples. / 휘도 표본 1/8 단위의 가로 이동량. */
    final int column;

    /** Creates a vector in VP9 coordinate order. / VP9 좌표 순서로 벡터를 만든다.
     * @param row vertical displacement / 세로 이동량
     * @param column horizontal displacement / 가로 이동량
     */
    Vp9MotionVector(int row, int column) {
        this.row = row;
        this.column = column;
    }

    /** Reads a NEWMV vector relative to the selected predictor. / 선택된 예측 벡터에 대한 NEWMV를 읽는다.
     * @param input the arithmetic-decoded VP9 tile / 산술 복호 중인 VP9 타일
     * @param probabilities the complete compressed-header probability context / 전체 압축 헤더 확률 문맥
     * @param best the predictor for the current reference / 현재 참조의 예측 벡터
     * @param allowEighth whether the frame signals high-precision motion vectors / 화면이 고정밀 벡터를 허용하는지 여부
     * @return motion vector after adding the coded difference / 부호화한 차이를 더한 움직임 벡터
     * @throws MediaException if the syntax is truncated or the vector leaves the coded range / 구문이 잘렸거나 벡터가 부호화 범위를 넘으면
     */
    static Vp9MotionVector read(Vp9BoolDecoder input, byte[] probabilities, Vp9MotionVector best, boolean allowEighth)
            throws MediaException {
        int joint = tree(input, probabilities, Vp9CompressedHeader.MOTION_VECTOR, JOINTS);
        boolean high = allowEighth && Math.abs(best.row) < 64 && Math.abs(best.column) < 64;
        int row = best.row + ((joint & 2) == 0 ? 0 : component(input, probabilities, 0, high));
        int column = best.column + ((joint & 1) == 0 ? 0 : component(input, probabilities, 1, high));
        if (row <= -16384 || row >= 16383 || column <= -16384 || column >= 16383) {
            throw new MediaException(MediaException.Kind.CORRUPT, "VP9 motion vector exceeds its coded range");
        }
        return joint == 0 ? best : new Vp9MotionVector(row, column);
    }

    /** Reads one signed nonzero component using sign, class, integer and fractional probability groups.
     * 부호·등급·정수부·소수부 확률 그룹으로 0이 아닌 부호 있는 성분을 읽는다.
     * @param input tile entropy reader / 타일 엔트로피 판독기
     * @param probs compressed-header probability context / 압축 헤더 확률 문맥
     * @param axis 0 for a row vector, 1 for a column vector / 행 벡터는 0, 열 벡터는 1
     * @param high whether to read the additional precision bit / 정밀도 비트를 더 읽는지 여부
     * @return the signed difference / 부호 있는 벡터 차이
     * @throws MediaException if the syntax is truncated / 구문이 잘렸으면
     */
    private static int component(Vp9BoolDecoder input, byte[] probs, int axis, boolean high) throws MediaException {
        int offset = SIGN + 22 * axis;
        boolean negative = input.tracked(probs, offset) != 0;
        int size = tree(input, probs, offset + 1, CLASSES);
        int fraction = FRACTION + 9 * axis;
        int precision = PRECISION + 2 * axis;
        int result;
        if (size == 0) { // 등급 0은 단일 정수 비트와 그 값의 소수부 문맥을 사용한다.
            int whole = input.tracked(probs, offset + 11);
            int f = tree(input, probs, fraction + 3 * whole, FRACTIONS);
            int hp = highBit(input, probs, precision, high);
            result = (whole << 3) + (f << 1) + hp + 1;
        } else {
            int whole = 0;
            for (int i = 0; i < size; i++) { // 등급만큼 정수부를 하위 비트부터 읽는다.
                whole |= input.tracked(probs, offset + 12 + i) << i;
            }
            int f = tree(input, probs, fraction + 6, FRACTIONS);
            int hp = highBit(input, probs, precision + 1, high);
            result = (8 << size) + (whole << 3) + (f << 1) + hp + 1;
        }
        return negative ? -result : result;
    }

    /** Decodes the precision bit or records its inferred value. / 정밀도 비트를 복호하거나 암묵적 값을 기록한다.
     * @param input tile entropy reader / 타일 엔트로피 판독기
     * @param probs probability context / 확률 문맥
     * @param offset precision probability index / 정밀도 확률 번호
     * @param coded whether an explicit bit is present / 비트가 명시되었는지 여부
     * @return decoded or inferred precision bit / 복호했거나 추론한 정밀도 비트
     * @throws MediaException when the partition ends early / 파티션이 잘렸으면
     */
    private static int highBit(Vp9BoolDecoder input, byte[] probs, int offset, boolean coded) throws MediaException {
        if (coded) {
            return input.tracked(probs, offset);
        }
        input.observe(offset, 1);
        return 1;
    }

    /** Reads a tree with negative leaf values and probability nodes in tree order. / 음수 잎과 트리 순서의 확률 노드를 사용하는 트리를 읽는다.
     * @param input tile entropy reader / 타일 엔트로피 판독기
     * @param probs probability context / 확률 문맥
     * @param start first probability for this tree / 이 트리의 첫 확률 위치
     * @param nodes paired child offsets or negated values / 자식 오프셋 또는 음수가 붙은 값의 쌍
     * @return decoded symbol / 복호한 심볼
     * @throws MediaException if the tile ends early / 타일이 잘렸으면
     */
    private static int tree(Vp9BoolDecoder input, byte[] probs, int start, int[] nodes) throws MediaException {
        int branch = 0;
        do { // 값에 도달할 때까지 분기마다 하나의 산술 심볼을 읽는다.
            branch = nodes[branch + input.tracked(probs, start + (branch >> 1))];
        } while (branch > 0);
        return -branch;
    }
}
