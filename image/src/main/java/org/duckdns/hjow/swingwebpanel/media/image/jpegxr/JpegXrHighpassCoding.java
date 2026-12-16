package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Codes high-pass coefficients and flexbits for one tile (T.832 §§8.7.18 and 8.7.19).
 * T.832 8.7.18·8.7.19절에 따라 타일 하나의 고역 계수와 플렉스비트를 읽거나 쓴다. */
final class JpegXrHighpassCoding {
    /** Indicates that block prediction uses the left subblock. / 왼쪽 하위 블록에서 예측한다는 표시. */
    static final int LEFT = 0;
    /** Indicates that block prediction uses the top subblock. / 위쪽 하위 블록에서 예측한다는 표시. */
    static final int TOP = 1;
    /** Indicates that no subblock prediction is used. / 하위 블록 예측을 사용하지 않는다는 표시. */
    static final int NONE = 2;

    /** Converts hierarchical subblock index to raster subblock index (Table 69). / 계층형 하위 블록 번호를 행 우선 하위 블록 번호로 바꾼다(표 69). */
    private static final int[] BLOCK_ORDER = { 0, 1, 4, 5, 2, 3, 6, 7, 8, 9, 12, 13, 10, 11, 14, 15 };

    /** Tile width in macroblocks. / 매크로블록 단위 타일 너비. */
    private final int width;
    /** Coded subblock flags and their adaptive prediction state. / 부호화한 하위 블록 플래그와 적응 예측 상태. */
    private final JpegXrHighpassPattern patterns;
    /** Adaptive code tables for runs and magnitudes. / 런 길이와 계수 크기의 적응 부호 표. */
    private final JpegXrRunLevel runLevel = new JpegXrRunLevel();
    /** Horizontal coefficient scan context. / 가로 계수 탐색 문맥. */
    private final JpegXrAdaptiveScan horizontal = new JpegXrAdaptiveScan(false);
    /** Vertical coefficient scan context. / 세로 계수 탐색 문맥. */
    private final JpegXrAdaptiveScan vertical = new JpegXrAdaptiveScan(true);
    /** Refinement model for the first component. / 첫 번째 성분의 보정 모델. */
    private final JpegXrCoefficientModel lumaModel = new JpegXrCoefficientModel(0, 1);
    /** Shared refinement width for the two chroma components. / 색차 성분 두 개가 공유하는 보정 모델. */
    private final JpegXrCoefficientModel chromaModel;
    /** The current macroblock's hierarchical coded-block masks by component. / 현재 매크로블록의 성분별 계층형 부호화 블록 마스크. */
    private final int[] masks;
    /** Prefix-coded values before adaptive scanning. / 적응 탐색을 적용하기 전의 접두 부호 값. */
    private final int[] coded = new int[16];

    /** Starts entropy contexts for one tile. / 타일 하나의 엔트로피 문맥을 시작한다.
     * @param width tile width in macroblocks / 매크로블록 단위 타일 폭
     * @param components number of components / 성분 개수 */
    JpegXrHighpassCoding(int width, int components) {
        this(width, components, 0);
    }

    /** Starts entropy contexts with the selected chroma layout. / 선택한 색차 배치에 맞춰 엔트로피 문맥을 시작한다.
     * @param width tile width in macroblocks / 매크로블록 단위 타일 폭
     * @param components number of components / 성분 개수
     * @param color internal color format / 내부 색 형식 */
    JpegXrHighpassCoding(int width, int components, int color) {
        this.width = width;
        patterns = new JpegXrHighpassPattern(width, components, color);
        masks = new int[components];
        chromaModel = JpegXrCoefficientModel.secondary(2, color, components);
    }

    /** Reads sixteen high-pass blocks and returns them in raster order within their macroblock.
     * 고역 블록 열여섯 개를 읽고 매크로블록 안의 행 우선 순서로 저장한다.
     * @param bits high-pass packet or shared spatial packet / 고역 패킷 또는 공용 공간 패킷
     * @param flex refinement input, possibly shared with bits or omitted / 보정 입력. 고역 패킷을 그대로 쓰거나 생략할 수 있음.
     * @param trim number of low bits discarded by the encoder / 인코더가 버린 하위 비트 수
     * @param column macroblock column within the tile / 타일 내 매크로블록 열
     * @param row macroblock row within the tile / 타일 내 매크로블록 행
     * @param direction prediction direction derived from LP / 저역 계수에서 구한 예측 방향
     * @param values contiguous 16-entry blocks per component / 성분마다 16원소 블록이 이어진 출력 배열
     * @throws MediaException if coefficients are corrupt or truncated / 계수가 손상되거나 잘리면 발생 */
    void read(JpegXrBits bits, JpegXrBits flex, int trim, int column, int row, int direction, int[][] values) throws MediaException {
        if (column % 16 == 0) {
            horizontal.resetTotals();
            vertical.resetTotals();
        }
        patterns.read(bits, column, row, masks);
        int lumaCount = 0;
        int chromaCount = 0;
        JpegXrAdaptiveScan scan = direction == TOP ? vertical : horizontal;
        // 모든 성분의 해석이 끝난 뒤 휘도 모델과 공유 색차 모델을 갱신한다.
        for (int component = 0; component < values.length; component++) {
            int group = component == 0 ? 0 : 1;
            int modelBits = group == 0 ? lumaModel.bits : chromaModel.bits;
            int[] plane = values[component];
            Arrays.fill(plane, 0);
            int count = 0;
            // 두 패킷이 같으면 블록마다 고역과 보정 구문을 번갈아 읽는다.
            int blocks = plane.length / 16;
            for (int block = 0; block < blocks; block++) {
                int offset = (blocks == 16 ? BLOCK_ORDER[block] : block) * 16;
                if ((masks[component] & (1 << block)) != 0) {
                    count += runLevel.readBlock(bits, group, 1, coded);
                    scan.apply(coded, plane, offset);
                }
                JpegXrCoefficientModel.refine(flex, plane, offset, modelBits, trim);
            }
            if (group == 0) {
                lumaCount = count;
            } else {
                chromaCount += count;
            }
        }
        adapt(column, lumaCount, chromaCount);
    }

    /** Writes a spatially ordered full-resolution high-pass macroblock including its refinement bits.
     * 전체 해상도 고역 매크로블록을 보정 비트와 함께 공간 순서로 쓴다.
     * @param bits high-pass packet output / 고역 패킷 출력
     * @param column macroblock column within the tile / 타일 내 매크로블록 열
     * @param row macroblock row within the tile / 타일 내 매크로블록 행
     * @param direction high-pass prediction direction / 고역 예측 방향
     * @param values raster blocks replaced by residuals / 잔차로 바뀌는 행 우선 하위 블록 계수
     * @param residual scratch for coded-block patterns / 부호화 블록 패턴의 임시 배열
     * @throws MediaException on coefficient overflow / 계수 범위를 넘으면 발생 */
    void write(JpegXrBitWriter bits, int column, int row, int direction, int[][] values, int[] residual) throws MediaException {
        if (column % 16 == 0) {
            horizontal.resetTotals();
            vertical.resetTotals();
        }
        // 패턴 비트는 예측 잔차의 상위 계수가 있는 블록을 표시한다.
        for (int component = 0; component < values.length; component++) {
            int[] plane = values[component];
            directionalPrediction(plane, 4, direction, true);
            int modelBits = component == 0 ? lumaModel.bits : chromaModel.bits;
            int mask = 0;
            // 블록 패턴은 2×2 그룹으로 정해진 계층 순서를 사용한다.
            for (int block = 0; block < BLOCK_ORDER.length; block++) {
                if (JpegXrCoefficientModel.hasHigh(plane, BLOCK_ORDER[block] * 16, modelBits)) {
                    mask |= 1 << block;
                }
            }
            masks[component] = mask;
        }
        patterns.write(bits, column, row, masks, residual);
        int lumaCount = 0;
        int chromaCount = 0;
        JpegXrAdaptiveScan scan = direction == TOP ? vertical : horizontal;
        // 블록마다 상위 접두 부호 바로 뒤에 필요한 하위 보정값을 넣는다.
        for (int component = 0; component < values.length; component++) {
            int group = component == 0 ? 0 : 1;
            int modelBits = group == 0 ? lumaModel.bits : chromaModel.bits;
            int[] plane = values[component];
            // 존재 마스크가 표시한 블록에서만 런·수준 기호를 쓴다.
            for (int block = 0; block < BLOCK_ORDER.length; block++) {
                int offset = BLOCK_ORDER[block] * 16;
                if ((masks[component] & (1 << block)) != 0) {
                    int nonzero = scan.collect(plane, offset, modelBits, coded);
                    runLevel.writeBlock(bits, group, 1, coded);
                    if (group == 0) {
                        lumaCount += nonzero;
                    } else {
                        chromaCount += nonzero;
                    }
                }
                JpegXrCoefficientModel.writeRefinement(bits, plane, offset, modelBits);
            }
        }
        adapt(column, lumaCount, chromaCount);
    }

    /** Updates the high-pass models and prefix tables at their boundaries.
     * 정해진 경계에서 고역 모델과 접두 부호 표를 갱신한다.
     * @param column macroblock column within the tile / 타일 내 매크로블록 열
     * @param lumaCount first component's nonzero prefix count / 첫 성분 접두 부호에서 0이 아닌 값 개수
     * @param chromaCount remaining components' nonzero prefix count / 나머지 성분 접두 부호에서 0이 아닌 값 개수 */
    private void adapt(int column, int lumaCount, int chromaCount) {
        lumaModel.update(lumaCount);
        chromaModel.update(chromaCount);
        if (column % 16 == 0 || column == width - 1) {
            runLevel.adapt();
        }
    }

    /** Derives the high-pass prediction mode from the reconstructed low-pass coefficients.
     * 복원한 저역 계수에서 고역 예측 모드를 구한다.
     * @param lowpass reconstructed raster low-pass coefficients by component / 성분별 행 우선 순서로 복원한 저역 계수
     * @param color internal color format / 내부 색 형식
     * @return LEFT, TOP or NONE / LEFT, TOP 또는 NONE */
    static int direction(int[][] lowpass, int color) {
        int[] luma = lowpass[0];
        long strengthHorizontal = Math.abs((long) luma[1]) + Math.abs((long) luma[2]) + Math.abs((long) luma[3]);
        long strengthVertical = Math.abs((long) luma[4]) + Math.abs((long) luma[8]) + Math.abs((long) luma[12]);
        int colorComponents = color >= 1 && color <= 4 ? 3 : 1;
        // YUV·YUVK에서는 두 색차 성분의 축 계수를 휘도 합에 더한다.
        for (int i = 1; i < colorComponents; i++) {
            strengthHorizontal += Math.abs((long) lowpass[i][1]);
            strengthVertical += Math.abs((long) lowpass[i][color == 1 || color == 2 ? 2 : 4]);
            if (color == 2) {
                strengthHorizontal += Math.abs((long) lowpass[i][5]);
                strengthVertical += Math.abs((long) lowpass[i][6]);
            }
        }
        // 다른 축의 네 배보다 강할 때에만 해당 축에 대응하는 블록 예측을 적용한다.
        if (strengthHorizontal * 4 < strengthVertical) {
            return LEFT;
        }
        return strengthVertical * 4 < strengthHorizontal ? TOP : NONE;
    }

    /** Restores directional high-pass prediction between subblocks of a macroblock (T.832 §9.6.3).
     * T.832 9.6.3절에 따라 매크로블록 내부 하위 블록 사이의 방향성 고역 예측을 복원한다.
     * @param values raster subblock coefficients updated in place / 같은 배열에서 복원하는 행 우선 하위 블록 계수
     * @param width number of subblocks per row / 하위 블록의 행 너비
     * @param direction direction derived from low-pass coefficients / 저역 계수에서 구한 예측 방향
     * @throws MediaException if a predicted coefficient overflows / 예측 계수의 범위를 넘으면 발생 */
    static void predict(int[] values, int width, int direction) throws MediaException {
        directionalPrediction(values, width, direction, false);
    }

    /** Adds or subtracts directional predictions between subblocks. / 하위 블록 사이의 방향성 예측을 더하거나 뺀다.
     * @param values raster subblock coefficients / 행 우선 하위 블록 계수
     * @param width number of subblocks per row / 하위 블록의 행 너비
     * @param direction selected prediction direction / 선택한 예측 방향
     * @param encode true to derive residuals from coefficients / 계수에서 잔차를 구하면 true
     * @throws MediaException if a coefficient overflows / 계수 범위를 넘으면 발생 */
    private static void directionalPrediction(int[] values, int width, int direction, boolean encode) throws MediaException {
        if (direction == NONE) {
            return;
        }
        int neighbour = direction == LEFT ? 1 : width;
        int step = direction == LEFT ? 4 : 1;
        int blocks = values.length / 16;
        int sign = encode ? -1 : 1;
        // 복호는 이웃부터 더하고, 부호화는 원래 이웃이 보존되도록 뒤에서부터 뺀다.
        for (int i = 0; i < blocks - neighbour; i++) {
            int block = encode ? blocks - 1 - i : neighbour + i;
            if (direction == LEFT && block % width == 0) {
                continue;
            }
            int base = block * 16;
            // 방향마다 해당 축의 세 계수에만 이전 블록의 값을 더한다.
            for (int k = 1; k <= 3; k++) {
                int index = base + k * step;
                values[index] = JpegXrCoefficientModel.checked((long) values[index] + (long) sign * values[index - neighbour * 16]);
            }
        }
    }
}
