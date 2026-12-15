package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Decodes grayscale or YUV444 high-pass coded-block patterns (T.832 §§8.7.17 and 8.10).
 * T.832 8.7.17·8.10절에 따라 회색 또는 YUV444 고역 부호화 블록 패턴을 복호한다. */
final class JpegXrHighpassPattern {
    /** Prefix tables for the group count and for grayscale subblock flags (Tables 59 and 60). / 그룹 개수와 회색 하위 블록 플래그의 접두 표(표 59·60). */
    private static final JpegXrVlc[] COUNTS = {
            new JpegXrVlc("1", "01", "001", "0000", "0001"),
            new JpegXrVlc("1", "000", "001", "010", "011")
    };
    /** Adaptation deltas shared by the two sets of counts (Tables 89 and 90). / 두 종류 개수에 공통인 적응 변화량(표 89·90). */
    private static final int[][] DELTAS = { { 0, -1, 0, 1, 1 } };
    /** Prefix tables for joint luma and chroma subblock symbols (Table 61). / 휘도·색차 공동 하위 블록 기호의 접두 표(표 61). */
    private static final JpegXrVlc[] YUV_SUBBLOCKS = {
            new JpegXrVlc("010", "00000", "0010", "00001", "00010", "1", "011", "00011", "0011"),
            new JpegXrVlc("1", "001", "010", "0001", "000001", "011", "00001", "0000000", "0000001")
    };
    /** Adaptation deltas for the joint subblock symbols (Table 91). / 공동 하위 블록 기호의 적응 변화량(표 91). */
    private static final int[][] YUV_DELTAS = { { 2, 2, 1, 1, -1, -2, -2, -2, -3 } };
    /** Chroma flags and joint-symbol extension prefix (Table 62). / 색차 플래그와 공동 기호의 확장 접두 코드(표 62). */
    private static final JpegXrVlc CHROMA_FLAGS = new JpegXrVlc("1", "01", "00");
    /** Number of blocks in a chroma group minus one (Table 63). / 색차 그룹의 부호화 블록 개수에서 1을 뺀 값(표 63). */
    private static final JpegXrVlc CHROMA_COUNT = new JpegXrVlc("1", "01", "000", "001");
    /** Group masks when exactly two groups differ from prediction (Table 64). / 정확히 두 그룹이 예측과 다를 때의 마스크(표 64). */
    private static final JpegXrVlc TWO_GROUPS = new JpegXrVlc("00", "01", "100", "101", "110", "111");
    /** The masks indexed by the two-group symbol. / 두 그룹 기호로 조회하는 마스크. */
    private static final int[] TWO_MASKS = { 3, 5, 6, 9, 10, 12 };
    /** Number of fixed bits refining a subblock pattern symbol. / 하위 블록 패턴 기호를 보정하는 고정 비트 수. */
    private static final int[] SUBBLOCK_WIDTH = { 0, 2, 1, 2, 2, 0 };
    /** Base index of a subblock pattern symbol. / 하위 블록 패턴 기호의 기본 인덱스. */
    private static final int[] SUBBLOCK_BASE = { 0, 4, 2, 8, 12, 1 };
    /** Residual subblock masks indexed by the final code. / 최종 코드로 조회하는 하위 블록 잔차 마스크. */
    private static final int[] SUBBLOCK_MASK = { 0, 15, 3, 12, 1, 2, 4, 8, 5, 6, 9, 10, 7, 11, 13, 14 };

    /** Adaptive VLC for the number of residual groups. / 잔차가 있는 그룹 개수의 적응 VLC. */
    private final JpegXrVlc.Adaptive groups = new JpegXrVlc.Adaptive(COUNTS, DELTAS);
    /** Adaptive VLC for the four subblocks of each signalled group. / 표시한 각 그룹의 하위 블록 네 개에 대한 적응 VLC. */
    private final JpegXrVlc.Adaptive subblocks;
    /** Patterns of the previous macroblock row by component. / 이전 매크로블록 행의 성분별 패턴. */
    private final int[][] above;
    /** Patterns of the previous macroblock in the current row, by component. / 현재 행 이전 매크로블록의 성분별 패턴. */
    private final int[] left;
    /** Accumulated count of signalled subblocks. / 표시된 하위 블록의 누적 개수. */
    private final int[] ones = { -4, -4 };
    /** Accumulated count of unsignalled subblocks. / 표시되지 않은 하위 블록의 누적 개수. */
    private final int[] zeroes = { 4, 4 };
    /** Prediction mode to use for the next pattern. / 다음 패턴의 예측 모드. */
    private final int[] state = new int[2];

    /** Starts the coded pattern context of one full-resolution tile. / 전체 해상도 타일 하나의 부호화 패턴 문맥을 시작한다.
     * @param width tile width in macroblocks / 매크로블록 단위 타일 폭
     * @param components number of components / 성분 개수 */
    JpegXrHighpassPattern(int width, int components) {
        above = new int[components][width];
        left = new int[components];
        subblocks = components == 1 ? new JpegXrVlc.Adaptive(COUNTS, DELTAS) : new JpegXrVlc.Adaptive(YUV_SUBBLOCKS, YUV_DELTAS);
    }

    /** Reads the residual mask, restores its prediction and updates the macroblock contexts.
     * 잔차 마스크를 읽고 예측을 복원한 뒤 매크로블록 문맥을 갱신한다.
     * @param bits high-pass packet or shared spatial packet / 고역 패킷 또는 공용 공간 패킷
     * @param x macroblock column within the tile / 타일 내 매크로블록 열
     * @param y macroblock row within the tile / 타일 내 매크로블록 행
     * @param masks hierarchical block mask to fill for each component / 성분별 계층형 하위 블록 마스크를 채울 배열
     * @throws MediaException for invalid or truncated pattern data / 패턴 자료가 잘못되거나 잘리면 발생 */
    void read(JpegXrBits bits, int x, int y, int[] masks) throws MediaException {
        int present = readGroups(bits, groups.read(bits));
        Arrays.fill(masks, 0);
        // 잔차가 있다고 표시된 그룹에 대해서만 하위 블록 마스크를 읽는다.
        for (int group = 0; group < 4; group++) {
            if ((present & (1 << group)) == 0) {
                continue;
            }
            int symbol = subblocks.read(bits) + 1;
            int chroma = 0;
            // YUV 기호가 색차를 포함하면 색차 존재 플래그와 휘도 기호의 확장을 읽는다.
            if (symbol >= 6) {
                chroma = CHROMA_FLAGS.read(bits) + 1;
                if (symbol >= 9) {
                    symbol += CHROMA_FLAGS.read(bits);
                }
                symbol -= 6;
            }
            int width = SUBBLOCK_WIDTH[symbol];
            int index = SUBBLOCK_BASE[symbol] + (width == 0 ? 0 : bits.read(width));
            int shift = group * 4;
            masks[0] |= SUBBLOCK_MASK[index] << shift;
            // 현재 그룹에 있는 색차 성분의 블록 위치를 각각 읽는다.
            for (int component = 1; component < masks.length; component++) {
                if ((chroma & (1 << (component - 1))) != 0) {
                    masks[component] |= readGroups(bits, CHROMA_COUNT.read(bits) + 1) << shift;
                }
            }
        }
        // 성분마다 이웃은 독립적으로 참조하지만 두 색차 성분은 적응 모델을 공유한다.
        for (int i = 0; i < masks.length; i++) {
            int model = i == 0 ? 0 : 1;
            int predicted = predict(masks[i], x, y, i, state[model]);
            masks[i] = predicted;
            above[i][x] = predicted;
            left[i] = predicted;
            updateModel(model, Integer.bitCount(predicted));
        }
        if (x % 16 == 0 || x == above[0].length - 1) {
            groups.adapt();
            subblocks.adapt();
        }
    }

    /** Updates the coded-block prediction model after one component. / 성분 하나를 복원한 뒤 부호화 블록 예측 모델을 갱신한다.
     * @param model luma or chroma group number / 휘도 또는 색차 그룹 번호
     * @param count number of coded blocks in the predicted mask / 예측 마스크의 부호화 블록 수 */
    private void updateModel(int model, int count) {
        ones[model] = Math.max(-16, Math.min(15, ones[model] + count - 3));
        zeroes[model] = Math.max(-16, Math.min(15, zeroes[model] + 13 - count));
        // 드물게 표시되면 잔차만, 거의 모두 표시되면 반전 모드로 전환한다.
        if (ones[model] < 0) {
            state[model] = ones[model] < zeroes[model] ? 1 : 2;
        } else {
            state[model] = zeroes[model] < 0 ? 2 : 0;
        }
    }
    /** Expands the group count to its four group flags. / 그룹 개수에서 그룹 플래그 네 개를 얻는다.
     * @param bits packet containing the group positions / 그룹 위치를 담은 패킷
     * @param count number of signalled groups / 표시된 그룹 수
     * @return mask of groups with a coded residual / 잔차가 부호화된 그룹의 마스크
     * @throws MediaException for malformed packet data / 패킷 자료가 손상되면 발생 */
    private static int readGroups(JpegXrBits bits, int count) throws MediaException {
        switch (count) {
            case 1:
                return 1 << bits.read(2);
            case 2:
                return TWO_MASKS[TWO_GROUPS.read(bits)];
            case 3:
                return 15 ^ (1 << bits.read(2));
            case 4:
                return 15;
            default:
                return 0;
        }
    }

    /** Applies the selected neighbourhood, direct or inverted prediction. / 선택한 인접·직접·반전 예측을 적용한다.
     * @param pattern residual bit pattern / 잔차 비트 패턴
     * @param x macroblock column / 매크로블록 열
     * @param y macroblock row / 매크로블록 행
     * @param component component index / 성분 번호
     * @param prediction neighbourhood, direct or inverted mode / 인접·직접·반전 예측 모드
     * @return restored coded-subblock mask / 복원한 부호화 하위 블록의 마스크 */
    private int predict(int pattern, int x, int y, int component, int prediction) {
        if (prediction == 2) {
            return pattern ^ 0xFFFF;
        }
        if (prediction == 1) {
            return pattern;
        }
        // 첫 비트의 예측값을 타일 경계 또는 인접 매크로블록에서 계산한다.
        if (x != 0) {
            pattern ^= (left[component] >>> 5) & 1;
        } else {
            pattern ^= y == 0 ? 1 : (above[component][x] >>> 10) & 1;
        }
        // 계층형 하위 블록의 예측 비트를 복호 순서로 전파한다.
        pattern ^= 0x02 & (pattern << 1);
        pattern ^= 0x10 & (pattern << 3);
        pattern ^= 0x20 & (pattern << 1);
        pattern ^= (pattern & 0x0033) << 2;
        pattern ^= (pattern & 0x00CC) << 6;
        return pattern ^ ((pattern & 0x3300) << 2);
    }
}
