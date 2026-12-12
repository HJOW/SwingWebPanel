package org.duckdns.hjow.swingwebpanel.video.vp8;

import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8BoolDecoder;

/** An encoded motion vector in eighth-pixel units (RFC 6386 §17). / 1/8화소 단위로 표현한 VP8 움직임 벡터(RFC 6386 §17). */
final class Vp8MotionVector {
    /** Magnitude tree for values zero through seven. / 0부터 7까지의 크기를 나타내는 트리. */
    private static final int[] SHORT_MAGNITUDE = { 2, 8, 4, 6, 0, -1, -2, -3, 10, 12, -4, -5, -6, -7 };
    /** Zero displacement. / 변위가 없는 벡터. */
    static final Vp8MotionVector ZERO = new Vp8MotionVector(0, 0);
    /** Vertical displacement. / 세로 변위. */
    final int row;
    /** Horizontal displacement. / 가로 변위. */
    final int column;

    /** Stores the two reference displacements. / 두 참조 변위를 저장한다.
     * @param row vertical displacement / 세로 변위
     * @param column horizontal displacement / 가로 변위 */
    Vp8MotionVector(int row, int column) {
        this.row = row;
        this.column = column;
    }

    /** Compares both displacements. / 두 변위가 각각 같은지 확인한다.
     * @param other vector to compare / 비교할 벡터
     * @return true if both components match / 두 성분이 같으면 true */
    boolean matches(Vp8MotionVector other) {
        return row == other.row && column == other.column;
    }

    /** Reads the row followed by the column with their separate contexts. / 각 문맥으로 세로 성분과 가로 성분을 차례로 읽는다.
     * @param reader first partition reader / 첫 파티션 리더
     * @param probabilities row and column probability tables / 세로·가로 확률 표
     * @return decoded vector / 복호한 벡터 */
    static Vp8MotionVector read(Vp8BoolDecoder reader, int[][] probabilities) {
        return new Vp8MotionVector(component(reader, probabilities[0]), component(reader, probabilities[1]));
    }

    /** Decodes the magnitude and optional sign of one component. / 한 성분의 크기와 선택적 부호를 복호한다.
     * @param reader first partition reader / 첫 파티션 리더
     * @param probabilities component probability table / 성분의 확률 표
     * @return signed displacement in eighth-pixels / 1/8화소 단위의 부호 있는 변위 */
    private static int component(Vp8BoolDecoder reader, int[] probabilities) {
        int magnitude;
        if (reader.getBit(probabilities[0]) == 0) {
            magnitude = reader.getTree(SHORT_MAGNITUDE, probabilities, 2);
        } else {
            magnitude = 0;
            for (int bit = 0; bit < 3; bit++) { // 긴 값의 하위 세 비트를 낮은 것부터 읽는다.
                magnitude |= reader.getBit(probabilities[9 + bit]) << bit;
            }
            for (int bit = 9; bit > 3; bit--) { // 높은 비트는 9부터 4까지 내리며 읽는다.
                magnitude |= reader.getBit(probabilities[9 + bit]) << bit;
            }
            // 높은 비트가 모두 0이면 긴 값의 최소 크기인 8이 암시된다.
            if ((magnitude & 0x3f0) == 0 || reader.getBit(probabilities[12]) != 0) {
                magnitude += 8;
            }
        }
        // 영 벡터 성분에는 부호 비트가 없다.
        return magnitude != 0 && reader.getBit(probabilities[1]) != 0 ? -2 * magnitude : 2 * magnitude;
    }
}
