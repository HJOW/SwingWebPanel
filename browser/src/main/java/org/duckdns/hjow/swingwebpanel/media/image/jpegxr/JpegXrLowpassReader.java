package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Reads and predicts the grayscale low-pass coefficients of one tile (T.832 §§8.7.16 and 9.6.2).
 * T.832 8.7.16·9.6.2절에 따라 타일 하나의 회색 저역 계수를 읽고 예측한다. */
final class JpegXrLowpassReader {
    /** Adaptive scan order within this tile. / 현재 타일의 적응 탐색 순서. */
    private final JpegXrAdaptiveScan scan = new JpegXrAdaptiveScan(false);
    /** Prefix and magnitude contexts of this low-pass band. / 현재 저역 밴드의 접두 코드와 크기 문맥. */
    private final JpegXrRunLevel runLevel = new JpegXrRunLevel();
    /** Refinement model for the grayscale component. / 회색 성분의 보정 모델. */
    private final JpegXrCoefficientModel model = new JpegXrCoefficientModel(4, 12);
    /** Unmapped coefficients in coded scan order. / 위치를 다시 배열하기 전의 탐색 순서 계수. */
    private final int[] coded = new int[16];
    /** Previous row's horizontal coefficients, three entries per macroblock. / 이전 행의 가로 계수. 매크로블록마다 세 항목. */
    private final int[] above;
    /** Left macroblock's vertical coefficients. / 왼쪽 매크로블록의 세로 계수. */
    private final int[] left = new int[3];
    /** Previous row's selected quantizer set indices. / 이전 행에서 고른 양자화 지수 집합 번호. */
    private final int[] aboveQuantizers;
    /** Quantizer set index of the preceding macroblock. / 직전 매크로블록의 양자화 지수 집합 번호. */
    private int leftQuantizer;

    /** Starts entropy and prediction state for one tile. / 타일 하나의 엔트로피와 예측 상태를 시작한다.
     * @param width tile width in macroblocks / 매크로블록 단위 타일 너비 */
    JpegXrLowpassReader(int width) {
        above = new int[width * 3];
        aboveQuantizers = new int[width];
    }

    /** Reads and predicts one macroblock's low-pass coefficients. / 매크로블록 하나의 저역 계수를 읽고 예측한다.
     * @param bits low-pass packet or shared spatial packet / 저역 패킷 또는 공용 공간 패킷
     * @param values output coefficients in raster order / 행 우선 순서의 출력 계수
     * @param column macroblock column within the tile / 타일 내 매크로블록 열
     * @param direction DC prediction direction / DC 예측 방향
     * @param quantizer selected quantizer set index / 선택한 양자화 지수 집합 번호
     * @throws MediaException for invalid or truncated coefficients / 계수가 잘못되거나 잘리면 발생 */
    void readMacroblock(JpegXrBits bits, int[] values, int column, int direction, int quantizer) throws MediaException {
        // 타일의 각 열 대역이 시작될 때 순서를 유지한 채 적중 횟수를 초기화한다.
        if (column % 16 == 0) {
            scan.resetTotals();
        }
        Arrays.fill(values, 0);
        int nonzero = 0;
        // 회색 평면은 단일 존재 비트 뒤에 부호화된 런과 수준을 갖는다.
        if (bits.flag()) {
            nonzero = runLevel.readBlock(bits, 0, 1, coded);
            scan.apply(coded, values, 0);
        }
        JpegXrCoefficientModel.refine(bits, values, 0, model.bits, 0);
        model.update(nonzero);
        if (column % 16 == 0 || column == aboveQuantizers.length - 1) {
            runLevel.adapt();
        }
        predict(values, column, direction, quantizer);
    }

    /** Restores LP predictions from matching neighbours and updates the row state.
     * 양자화 집합이 같은 인접 블록에서 저역 예측값을 복원하고 행 상태를 갱신한다.
     * @param values raster coefficients to restore / 복원할 행 우선 계수
     * @param column macroblock column within the tile / 타일 내 매크로블록 열
     * @param direction DC prediction direction / DC 예측 방향
     * @param quantizer selected quantizer set index / 선택한 양자화 지수 집합 번호
     * @throws MediaException on coefficient overflow / 계수 범위를 넘으면 발생 */
    private void predict(int[] values, int column, int direction, int quantizer) throws MediaException {
        int offset = column * 3;
        // 선택한 이웃의 집합 번호가 같을 때만 해당 축의 계수를 더한다.
        if (direction == JpegXrDcPrediction.LEFT && quantizer == leftQuantizer) {
            for (int i = 0; i < 3; i++) {
                int index = (i + 1) * 4;
                values[index] = JpegXrCoefficientModel.checked((long) values[index] + left[i]);
            }
        } else if (direction == JpegXrDcPrediction.TOP && quantizer == aboveQuantizers[column]) {
            for (int i = 0; i < 3; i++) {
                values[i + 1] = JpegXrCoefficientModel.checked((long) values[i + 1] + above[offset + i]);
            }
        }
        // 다음 블록이 참조할 가로·세로 성분과 집합 번호를 보관한다.
        for (int i = 0; i < 3; i++) {
            above[offset + i] = values[i + 1];
            left[i] = values[(i + 1) * 4];
        }
        aboveQuantizers[column] = quantizer;
        leftQuantizer = quantizer;
    }

}
