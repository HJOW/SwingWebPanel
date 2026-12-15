package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Reads and predicts the full-resolution low-pass coefficients of one tile (T.832 §§8.7.16 and 9.6.2).
 * T.832 8.7.16·9.6.2절에 따라 타일 하나의 전체 해상도 저역 계수를 읽고 예측한다. */
final class JpegXrLowpassReader {
    /** Compact component-presence mask for YUV444 (Table 55). / YUV444 성분 존재 마스크의 가변 길이 표(표 55). */
    private static final JpegXrVlc YUV_PRESENCE = new JpegXrVlc("0", "100", "1010", "1011", "1100", "1101", "1110", "1111");

    /** Adaptive scan order within this tile. / 현재 타일의 적응 탐색 순서. */
    private final JpegXrAdaptiveScan scan = new JpegXrAdaptiveScan(false);
    /** Prefix and magnitude contexts of this low-pass band. / 현재 저역 밴드의 접두 코드와 크기 문맥. */
    private final JpegXrRunLevel runLevel = new JpegXrRunLevel();
    /** Refinement model for the first component. / 첫 번째 성분의 보정 모델. */
    private final JpegXrCoefficientModel lumaModel = new JpegXrCoefficientModel(4, 12);
    /** Shared refinement model for the two YUV444 chroma components. / YUV444 색차 성분 두 개가 공유하는 보정 모델. */
    private final JpegXrCoefficientModel chromaModel = new JpegXrCoefficientModel(4, 6);
    /** Unmapped coefficients in coded scan order. / 위치를 다시 배열하기 전의 탐색 순서 계수. */
    private final int[] coded = new int[16];
    /** Previous row's horizontal coefficients, indexed by component and macroblock. / 성분과 매크로블록으로 조회하는 이전 행의 가로 계수. */
    private final int[][] above;
    /** Left macroblock's vertical coefficients per component. / 왼쪽 매크로블록의 성분별 세로 계수. */
    private final int[][] left;
    /** Previous row's selected quantizer set indices. / 이전 행에서 고른 양자화 지수 집합 번호. */
    private final int[] aboveQuantizers;
    /** Quantizer set index of the preceding macroblock. / 직전 매크로블록의 양자화 지수 집합 번호. */
    private int leftQuantizer;
    /** Adaptation statistic for empty YUV patterns. / 비어 있는 YUV 패턴의 적응 통계. */
    private int emptyCount = 1;
    /** Adaptation statistic for all-present YUV patterns. / 모든 성분이 있는 YUV 패턴의 적응 통계. */
    private int fullCount = 1;

    /** Starts entropy and prediction state for one tile. / 타일 하나의 엔트로피와 예측 상태를 시작한다.
     * @param width tile width in macroblocks / 매크로블록 단위 타일 너비
     * @param components number of full-resolution components / 전체 해상도의 성분 수 */
    JpegXrLowpassReader(int width, int components) {
        above = new int[components][width * 3];
        left = new int[components][3];
        aboveQuantizers = new int[width];
    }

    /** Reads and predicts one macroblock's low-pass coefficients. / 매크로블록 하나의 저역 계수를 읽고 예측한다.
     * @param bits low-pass packet or shared spatial packet / 저역 패킷 또는 공용 공간 패킷
     * @param values raster coefficients by component / 성분별 행 우선 계수
     * @param column macroblock column within the tile / 타일 내 매크로블록 열
     * @param direction DC prediction direction / DC 예측 방향
     * @param quantizer selected quantizer set index / 선택한 양자화 지수 집합 번호
     * @throws MediaException for invalid or truncated coefficients / 계수가 잘못되거나 잘리면 발생 */
    void readMacroblock(JpegXrBits bits, int[][] values, int column, int direction, int quantizer) throws MediaException {
        // 타일의 각 열 대역이 시작될 때 순서를 유지한 채 적중 횟수를 초기화한다.
        if (column % 16 == 0) {
            scan.resetTotals();
        }
        int mask = readPresence(bits);
        int lumaCount = 0;
        int chromaCount = 0;
        // 성분마다 존재 마스크로 런과 수준 해석 여부를 가리고, 보정은 모두 적용한다.
        for (int i = 0; i < values.length; i++) {
            int[] component = values[i];
            Arrays.fill(component, 0);
            int count = 0;
            if ((mask & (1 << i)) != 0) {
                count = runLevel.readBlock(bits, i == 0 ? 0 : 1, 1, coded);
                scan.apply(coded, component, 0);
            }
            if (i == 0) {
                lumaCount = count;
                JpegXrCoefficientModel.refine(bits, component, 0, lumaModel.bits, 0);
            } else {
                chromaCount += count;
                JpegXrCoefficientModel.refine(bits, component, 0, chromaModel.bits, 0);
            }
        }
        lumaModel.update(lumaCount);
        chromaModel.update(chromaCount);
        if (column % 16 == 0 || column == aboveQuantizers.length - 1) {
            runLevel.adapt();
        }
        predict(values, column, direction, quantizer);
    }

    /** Reads the coded-block presence mask and updates the YUV presence model. / 부호화 블록의 성분 존재 마스크를 읽고 YUV 통계를 갱신한다.
     * @param bits low-pass packet / 저역 패킷
     * @return flags indexed by component / 성분별 플래그
     * @throws MediaException if the mask is truncated / 마스크가 잘리면 발생 */
    private int readPresence(JpegXrBits bits) throws MediaException {
        if (above.length == 1) {
            return bits.read(1);
        }
        int mask;
        // 비어 있거나 꽉 찬 마스크가 자주 나오면 가변 길이 표와 필요 시 반전 모드를 사용한다.
        if (emptyCount <= 0 || fullCount < 0) {
            mask = YUV_PRESENCE.read(bits);
            if (fullCount < emptyCount) {
                mask = 7 - mask;
            }
        } else {
            mask = bits.read(3);
        }
        emptyCount = Math.min(7, Math.max(-8, emptyCount + (mask == 0 ? -3 : 1)));
        fullCount = Math.min(7, Math.max(-8, fullCount + (mask == 7 ? -3 : 1)));
        return mask;
    }

    /** Restores LP predictions from matching neighbours and updates the row state.
     * 양자화 집합이 같은 인접 블록에서 저역 예측값을 복원하고 행 상태를 갱신한다.
     * @param values raster coefficients by component / 성분별 행 우선 계수
     * @param column macroblock column within the tile / 타일 내 매크로블록 열
     * @param direction DC prediction direction / DC 예측 방향
     * @param quantizer selected quantizer set index / 선택한 양자화 지수 집합 번호
     * @throws MediaException on coefficient overflow / 계수 범위를 넘으면 발생 */
    private void predict(int[][] values, int column, int direction, int quantizer) throws MediaException {
        int offset = column * 3;
        boolean fromLeft = direction == JpegXrDcPrediction.LEFT && quantizer == leftQuantizer;
        boolean fromTop = direction == JpegXrDcPrediction.TOP && quantizer == aboveQuantizers[column];
        // 예측 방향을 공유하지만 계수는 성분마다 독립적으로 복원한다.
        for (int component = 0; component < values.length; component++) {
            int[] dclp = values[component];
            // 선택한 이웃의 집합 번호가 같을 때만 해당 축의 계수를 더한다.
            for (int i = 0; i < 3; i++) {
                int horizontal = i + 1;
                int vertical = horizontal * 4;
                if (fromLeft) {
                    dclp[vertical] = JpegXrCoefficientModel.checked((long) dclp[vertical] + left[component][i]);
                } else if (fromTop) {
                    dclp[horizontal] = JpegXrCoefficientModel.checked((long) dclp[horizontal] + above[component][offset + i]);
                }
                above[component][offset + i] = dclp[horizontal];
                left[component][i] = dclp[vertical];
            }
        }
        aboveQuantizers[column] = quantizer;
        leftQuantizer = quantizer;
    }
}
