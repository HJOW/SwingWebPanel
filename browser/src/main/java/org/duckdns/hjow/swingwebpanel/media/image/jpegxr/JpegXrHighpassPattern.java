package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Codes joint or independent high-pass coded-block patterns (T.832 §§8.7.17 and 8.10).
 * T.832 8.7.17·8.10절에 따라 공동 또는 개별 고역 부호화 블록 패턴을 읽거나 쓴다. */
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
    /** Group shifts for pairs of vertically adjacent 4:2:2 chroma blocks (Table 57). / 세로로 인접한 4:2:2 색차 블록 쌍의 그룹별 이동량(표 57). */
    private static final int[] SHIFT_422 = { 0, 1, 4, 5 };
    /** Masks of the upper, lower and both 4:2:2 chroma blocks. / 4:2:2 색차의 위·아래·양쪽 블록 마스크. */
    private static final int[] MASK_422 = { 1, 4, 5 };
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
    /** Internal color format used by the chroma block flags. / 색차 블록 플래그가 따르는 내부 색 형식. */
    private final int color;
    /** Whether a shared pattern encodes luma and both chroma components. / 공통 패턴이 휘도와 두 색차 성분을 함께 부호화하는지 여부. */
    private final boolean joint;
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

    /** Starts the coded pattern context of one tile. / 타일 하나의 부호화 패턴 문맥을 시작한다.
     * @param width tile width in macroblocks / 매크로블록 단위 타일 폭
     * @param components number of components / 성분 개수 */
    JpegXrHighpassPattern(int width, int components) {
        this(width, components, 0);
    }

    /** Starts the coded pattern context for the selected tile layout. / 선택한 타일 배치의 부호화 패턴 문맥을 시작한다.
     * @param width tile width in macroblocks / 매크로블록 단위 타일 폭
     * @param components number of components / 성분 개수
     * @param color internal color format / 내부 색 형식 */
    JpegXrHighpassPattern(int width, int components, int color) {
        this.color = color;
        joint = color >= 1 && color <= 3;
        above = new int[components][width];
        left = new int[components];
        subblocks = joint ? new JpegXrVlc.Adaptive(YUV_SUBBLOCKS, YUV_DELTAS) : new JpegXrVlc.Adaptive(COUNTS, DELTAS);
    }

    /** Reads the residual mask, restores its prediction and updates the macroblock contexts.
     * 잔차 마스크를 읽고 예측을 복원한 뒤 매크로블록 문맥을 갱신한다.
     * @param bits high-pass packet or shared spatial packet / 고역 패킷 또는 공용 공간 패킷
     * @param x macroblock column within the tile / 타일 내 매크로블록 열
     * @param y macroblock row within the tile / 타일 내 매크로블록 행
     * @param masks hierarchical block mask to fill for each component / 성분별 계층형 하위 블록 마스크를 채울 배열
     * @throws MediaException for invalid or truncated pattern data / 패턴 자료가 잘못되거나 잘리면 발생 */
    void read(JpegXrBits bits, int x, int y, int[] masks) throws MediaException {
        Arrays.fill(masks, 0);
        int patterns = joint ? 1 : masks.length;
        // 공동 색차 형식은 그룹을 한 번 읽고, 개별 형식은 성분마다 읽는다.
        for (int i = 0; i < patterns; i++) {
            readGroups(bits, masks, i);
        }
        // 성분마다 이웃은 독립적으로 참조하지만 두 색차 성분은 적응 모델을 공유한다.
        for (int i = 0; i < masks.length; i++) {
            int model = i == 0 ? 0 : 1;
            int scale = i == 0 ? 1 : color == 1 ? 4 : color == 2 ? 2 : 1;
            int predicted = predict(masks[i], x, y, i, state[model], scale);
            masks[i] = predicted;
            remember(i, x, model, predicted, scale);
        }
        adapt(x);
    }

    /** Writes the block pattern of a full-resolution macroblock.
     * 전체 해상도 매크로블록의 블록 패턴을 쓴다.
     * @param bits high-pass packet output / 고역 패킷 출력
     * @param x macroblock column / 매크로블록 열
     * @param y macroblock row / 매크로블록 행
     * @param masks true patterns of the coded blocks / 계수가 있는 블록의 실제 패턴
     * @param residual scratch array for the pattern residuals / 패턴 잔차의 임시 배열 */
    void write(JpegXrBitWriter bits, int x, int y, int[] masks, int[] residual) {
        // 각 성분의 예측을 빼고 복호기와 같은 순서로 공유 모델을 갱신한다.
        for (int i = 0; i < masks.length; i++) {
            int model = i == 0 ? 0 : 1;
            residual[i] = subtractPrediction(masks[i], x, y, i, state[model]);
            remember(i, x, model, masks[i], 1);
        }
        if (joint) {
            writeGroups(bits, residual[0], residual[1], residual[2]);
        } else {
            // 회색·다성분 형식은 매 성분의 잔차 블록을 따로 쓴다.
            for (int mask : residual) {
                writeGroups(bits, mask, 0, 0);
            }
        }
        adapt(x);
    }

    /** Saves the true mask for neighboring predictions and model adaptation.
     * 이웃 예측과 모델 적응에 쓰는 실제 마스크를 저장한다.
     * @param i component index / 성분 번호
     * @param x current macroblock column / 현재 매크로블록 열
     * @param model component group / 성분 그룹
     * @param mask true coded-block mask / 실제 부호화 블록 마스크
     * @param scale luma reference blocks per component block / 성분 블록당 휘도 기준 블록 수 */
    private void remember(int i, int x, int model, int mask, int scale) {
        above[i][x] = mask;
        left[i] = mask;
        updateModel(model, Integer.bitCount(mask) * scale);
    }

    /** Updates the pattern tables at an adaptation boundary. / 적응 경계에서 패턴 표를 갱신한다.
     * @param x current macroblock column / 현재 매크로블록 열 */
    private void adapt(int x) {
        if (x % 16 == 0 || x == above[0].length - 1) {
            groups.adapt();
            subblocks.adapt();
        }
    }

    /** Removes the full-resolution pattern prediction in reverse dependency order.
     * 의존 순서를 거꾸로 따라 전체 해상도 패턴의 예측을 뺀다.
     * @param pattern true coded pattern / 실제 부호화 패턴
     * @param x macroblock column / 매크로블록 열
     * @param y macroblock row / 매크로블록 행
     * @param component component index / 성분 번호
     * @param mode pattern prediction mode / 패턴 예측 모드
     * @return residual mask / 잔차 마스크 */
    private int subtractPrediction(int pattern, int x, int y, int component, int mode) {
        if (mode != 0) {
            return mode == 1 ? pattern : pattern ^ 0xFFFF;
        }
        pattern ^= (pattern & 0x3300) << 2;
        pattern ^= (pattern & 0x00CC) << 6;
        pattern ^= (pattern & 0x0033) << 2;
        pattern ^= 0x20 & (pattern << 1);
        pattern ^= 0x10 & (pattern << 3);
        pattern ^= 0x02 & (pattern << 1);
        return pattern ^ initialBit(x, y, component, 1);
    }

    /** Writes four full-resolution groups, optionally including joint chroma patterns.
     * 필요한 경우 색차가 함께 들어 있는 전체 해상도 그룹 넷을 쓴다.
     * @param bits output packet / 출력 패킷
     * @param first residual of the first component / 첫 성분 잔차
     * @param u residual for the joint U plane, or zero / 공동 U 평면 잔차 또는 0
     * @param v residual for the joint V plane, or zero / 공동 V 평면 잔차 또는 0 */
    private void writeGroups(JpegXrBitWriter bits, int first, int u, int v) {
        int combined = first | u | v;
        int present = 0;
        // 적어도 한 하위 블록에서 잔차가 있는 그룹을 표시한다.
        for (int group = 0; group < 4; group++) {
            if (((combined >>> (group * 4)) & 15) != 0) {
                present |= 1 << group;
            }
        }
        int count = Integer.bitCount(present);
        groups.write(bits, count);
        writeGroupMask(bits, present, count);
        // 표시된 그룹에서만 하위 블록 기호와 색차 플래그를 쓴다.
        for (int group = 0; group < 4; group++) {
            if ((present & (1 << group)) != 0) {
                int shift = group * 4;
                writeSubblocks(bits, (first >>> shift) & 15, (u >>> shift) & 15, (v >>> shift) & 15);
            }
        }
    }

    /** Writes one joint or independent group symbol. / 공동 또는 개별 그룹 기호 하나를 쓴다.
     * @param bits output packet / 출력 패킷
     * @param luma first component subblock flags / 첫 성분 하위 블록 플래그
     * @param u U subblock flags / U 하위 블록 플래그
     * @param v V subblock flags / V 하위 블록 플래그 */
    private void writeSubblocks(JpegXrBitWriter bits, int luma, int u, int v) {
        int index = 0;
        // 잔차 마스크 16개는 모두 표의 서로 다른 위치에 있다.
        while (SUBBLOCK_MASK[index] != luma) {
            index++;
        }
        int symbol = luma == 0 ? 0 : 1;
        // 하위 블록 기호의 기본 위치와 보정 비트 너비에서 해당 위치를 찾는다.
        while (index < SUBBLOCK_BASE[symbol] || index >= SUBBLOCK_BASE[symbol] + (1 << SUBBLOCK_WIDTH[symbol])) {
            symbol++;
        }
        int chroma = (u == 0 ? 0 : 1) | (v == 0 ? 0 : 2);
        if (chroma == 0) {
            subblocks.write(bits, symbol - 1);
        } else {
            subblocks.write(bits, 5 + Math.min(symbol, 3));
            CHROMA_FLAGS.write(bits, chroma - 1);
            if (symbol >= 3) {
                CHROMA_FLAGS.write(bits, symbol - 3);
            }
        }
        bits.write(index - SUBBLOCK_BASE[symbol], SUBBLOCK_WIDTH[symbol]);
        if (u != 0) {
            writeChromaMask(bits, u);
        }
        if (v != 0) {
            writeChromaMask(bits, v);
        }
    }

    /** Writes the number and positions of one chroma group's four blocks.
     * 색차 그룹 하나에 속한 네 블록의 개수와 위치를 쓴다.
     * @param bits output packet / 출력 패킷
     * @param mask chroma subblock flags / 색차 하위 블록 플래그 */
    private static void writeChromaMask(JpegXrBitWriter bits, int mask) {
        int count = Integer.bitCount(mask);
        CHROMA_COUNT.write(bits, count - 1);
        writeGroupMask(bits, mask, count);
    }

    /** Writes a group mask after its number of set bits is known.
     * 켜진 비트 개수가 이미 알려진 그룹 마스크를 쓴다.
     * @param bits output packet / 출력 패킷
     * @param mask group flags / 그룹 플래그
     * @param count number of set flags / 켜진 플래그 수 */
    private static void writeGroupMask(JpegXrBitWriter bits, int mask, int count) {
        if (count == 1 || count == 3) {
            bits.write(Integer.numberOfTrailingZeros(count == 1 ? mask : mask ^ 15), 2);
        } else if (count == 2) {
            // 두 비트가 켜진 여섯 경우에 공통으로 쓰는 접두 부호를 선택한다.
            for (int i = 0; i < TWO_MASKS.length; i++) {
                if (TWO_MASKS[i] == mask) {
                    TWO_GROUPS.write(bits, i);
                    return;
                }
            }
        }
    }

    /** Reads the residual groups for one component or one joint YUV pattern.
     * 한 성분 또는 공동 YUV 패턴의 잔차 그룹을 읽는다.
     * @param bits high-pass packet / 고역 패킷
     * @param masks residual mask by component / 성분별 잔차 마스크
     * @param component starting component index / 첫 성분 번호
     * @throws MediaException for invalid or truncated pattern data / 패턴이 잘못되거나 잘리면 발생 */
    private void readGroups(JpegXrBits bits, int[] masks, int component) throws MediaException {
        int present = readGroups(bits, groups.read(bits));
        // 잔차가 있다고 표시된 그룹에 대해서만 하위 블록 마스크를 읽는다.
        for (int group = 0; group < 4; group++) {
            if ((present & (1 << group)) == 0) {
                continue;
            }
            int symbol = subblocks.read(bits) + 1;
            int chroma = 0;
            // 공동 YUV 기호가 색차를 포함하면 색차 플래그와 휘도 기호의 확장을 읽는다.
            if (symbol >= 6) {
                chroma = CHROMA_FLAGS.read(bits) + 1;
                if (symbol >= 9) {
                    symbol += CHROMA_FLAGS.read(bits);
                }
                symbol -= 6;
            }
            int width = SUBBLOCK_WIDTH[symbol];
            int index = SUBBLOCK_BASE[symbol] + (width == 0 ? 0 : bits.read(width));
            masks[component] |= SUBBLOCK_MASK[index] << (group * 4);
            if ((chroma & 1) != 0) {
                masks[1] |= readChromaGroup(bits, group);
            }
            if ((chroma & 2) != 0) {
                masks[2] |= readChromaGroup(bits, group);
            }
        }
    }

    /** Reads a chroma group's residual flags at the selected sampling ratio. / 선택한 샘플링 비율에서 색차 그룹의 잔차 플래그를 읽는다.
     * @param bits packet containing the optional group refinement / 그룹의 선택 보정 값이 있는 패킷
     * @param group group index in luma hierarchical order / 휘도 계층 순서의 그룹 번호
     * @return mask in this chroma component's block order / 현재 색차 성분의 블록 순서로 놓인 마스크
     * @throws MediaException on corrupt or truncated input / 구문이 손상되거나 잘리면 발생 */
    private int readChromaGroup(JpegXrBits bits, int group) throws MediaException {
        switch (color) {
            case 1:
                return 1 << group;
            case 2:
                return MASK_422[CHROMA_FLAGS.read(bits)] << SHIFT_422[group];
            default:
                return readGroups(bits, CHROMA_COUNT.read(bits) + 1) << (group * 4);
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
     * @param scale luma blocks per component block / 성분 블록 하나에 대응하는 휘도 블록 개수
     * @return restored coded-subblock mask / 복원한 부호화 하위 블록의 마스크 */
    private int predict(int pattern, int x, int y, int component, int prediction, int scale) {
        if (prediction == 2) {
            return pattern ^ ((1 << (16 / scale)) - 1);
        }
        if (prediction == 1) {
            return pattern;
        }
        // 첫 비트의 예측값을 타일 경계 또는 인접 매크로블록에서 계산한다.
        pattern ^= initialBit(x, y, component, scale);
        // 색차가 서브샘플링되면 두 열의 블록만 있어서 행 단위로 마스크를 전파한다.
        if (scale != 1) {
            pattern ^= (pattern & 1) << 1;
            pattern ^= (pattern & 3) << 2;
            if (scale == 2) {
                pattern ^= (pattern & 0x0C) << 2;
                pattern ^= (pattern & 0x30) << 2;
            }
            return pattern;
        }
        // 계층형 하위 블록의 예측 비트를 복호 순서로 전파한다.
        pattern ^= 0x02 & (pattern << 1);
        pattern ^= 0x10 & (pattern << 3);
        pattern ^= 0x20 & (pattern << 1);
        pattern ^= (pattern & 0x0033) << 2;
        pattern ^= (pattern & 0x00CC) << 6;
        return pattern ^ ((pattern & 0x3300) << 2);
    }

    /** Returns the predicted first pattern bit from neighboring macroblocks.
     * 인접 매크로블록으로부터 예측 패턴의 첫 비트를 구한다.
     * @param x macroblock column / 매크로블록 열
     * @param y macroblock row / 매크로블록 행
     * @param component component index / 성분 번호
     * @param scale luma blocks per component block / 해당 성분 블록 하나에 대응하는 휘도 블록 개수
     * @return predicted bit / 예측 비트 */
    private int initialBit(int x, int y, int component, int scale) {
        int leftBit = scale == 1 ? 5 : 1;
        int topBit = scale == 1 ? 10 : scale == 2 ? 6 : 2;
        if (x != 0) {
            return (left[component] >>> leftBit) & 1;
        }
        return y == 0 ? 1 : (above[component][x] >>> topBit) & 1;
    }
}
