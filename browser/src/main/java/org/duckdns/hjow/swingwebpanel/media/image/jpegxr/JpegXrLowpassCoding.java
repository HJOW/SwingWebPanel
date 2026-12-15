package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Codes and predicts the low-pass coefficients of one tile (T.832 §§8.7.16 and 9.6.2).
 * T.832 8.7.16·9.6.2절에 따라 타일 하나의 저역 계수를 부호화·복호하고 예측한다. */
final class JpegXrLowpassCoding {
    /** Compact component-presence mask for YUV444 (Table 55). / YUV444 성분 존재 마스크의 가변 길이 표(표 55). */
    private static final JpegXrVlc YUV_PRESENCE = new JpegXrVlc("0", "100", "1010", "1011", "1100", "1101", "1110", "1111");
    /** Compact presence mask for the two planes coded in subsampled color modes (Table 56). / 서브샘플 색 모드에서 두 평면을 나타내는 존재 마스크(표 56). */
    private static final JpegXrVlc SUBSAMPLED_PRESENCE = new JpegXrVlc("0", "10", "110", "111");
    /** Remap of the packed chroma scan positions (Table 53). / 색차를 묶은 탐색 위치를 다시 배열하는 순서(표 53). */
    private static final int[] CHROMA_REMAP = { 4, 1, 2, 3, 5, 6, 7 };
    /** YUV420 chroma coefficient transpose. / YUV420 색차 계수 전치 순서. */
    private static final int[] TRANSPOSE_420 = { 0, 2, 1, 3 };
    /** YUV422 chroma coefficient transpose. / YUV422 색차 계수 전치 순서. */
    private static final int[] TRANSPOSE_422 = { 0, 2, 1, 3, 4, 6, 5, 7 };

    /** Adaptive scan order within this tile. / 현재 타일의 적응 탐색 순서. */
    private final JpegXrAdaptiveScan scan = new JpegXrAdaptiveScan(false);
    /** Prefix and magnitude contexts of this low-pass band. / 현재 저역 밴드의 접두 코드와 크기 문맥. */
    private final JpegXrRunLevel runLevel = new JpegXrRunLevel();
    /** Refinement model for the first component. / 첫 번째 성분의 보정 모델. */
    private final JpegXrCoefficientModel lumaModel = new JpegXrCoefficientModel(4, 12);
    /** Shared refinement model for the remaining components. / 나머지 성분이 공유하는 보정 모델. */
    private final JpegXrCoefficientModel chromaModel;
    /** Whether the component presence flags are coded jointly. / 성분 존재 플래그를 함께 부호화하는지 여부. */
    private final boolean jointPresence;
    /** Chroma transpose table for subsampled planes, or null at full resolution. / 서브샘플 평면의 색차 전치 표. 전체 해상도면 null. */
    private final int[] chromaTranspose;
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
     * @param components number of plane components / 평면 성분 개수
     * @param color internal color format / 내부 색 형식 */
    JpegXrLowpassCoding(int width, int components, int color) {
        above = new int[components][width * 3];
        left = new int[components][3];
        aboveQuantizers = new int[width];
        chromaTranspose = color == 1 ? TRANSPOSE_420 : color == 2 ? TRANSPOSE_422 : null;
        chromaModel = JpegXrCoefficientModel.secondary(1, color, components);
        jointPresence = color >= 1 && color <= 3;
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
        int fullPlanes = chromaTranspose == null ? values.length : 1;
        // 전체 해상도 성분은 각자의 런·수준과 보정 비트를 읽는다.
        for (int i = 0; i < fullPlanes; i++) {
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
        // 서브샘플링한 색차 두 성분은 같은 런·수준 스트림에 번갈아 들어 있다.
        if (chromaTranspose != null) {
            chromaCount = readPackedChroma(bits, mask, values);
        }
        adapt(column, lumaCount, chromaCount);
        predict(values, column, direction, quantizer, false);
    }

    /** Writes one macroblock's full-resolution low-pass coefficients with prediction.
     * 전체 해상도 매크로블록 하나의 저역 계수를 예측과 함께 쓴다.
     * @param bits low-pass or spatial packet output / 저역 또는 공간 패킷 출력
     * @param values quantized raster coefficients replaced by residuals / 잔차로 바뀌는 양자화 행 우선 계수
     * @param column macroblock column within the tile / 타일 내 매크로블록 열
     * @param direction DC prediction direction / DC 예측 방향
     * @throws MediaException on coefficient overflow / 계수 범위를 넘으면 발생 */
    void writeMacroblock(JpegXrBitWriter bits, int[][] values, int column, int direction) throws MediaException {
        if (column % 16 == 0) {
            scan.resetTotals();
        }
        predict(values, column, direction, 0, true);
        int mask = 0;
        // 저역 보정 비트를 제외한 상위 부분이 있는 성분만 존재 마스크에 표시한다.
        for (int i = 0; i < values.length; i++) {
            int lowBits = i == 0 ? lumaModel.bits : chromaModel.bits;
            if (JpegXrCoefficientModel.hasHigh(values[i], 0, lowBits)) {
                mask |= 1 << i;
            }
        }
        writePresence(bits, mask);
        int lumaCount = 0;
        int chromaCount = 0;
        // 각 성분의 접두 부호와 하위 보정 비트는 같은 성분에서 이어 쓴다.
        for (int i = 0; i < values.length; i++) {
            int group = i == 0 ? 0 : 1;
            int lowBits = group == 0 ? lumaModel.bits : chromaModel.bits;
            if ((mask & (1 << i)) != 0) {
                int count = scan.collect(values[i], 0, lowBits, coded);
                runLevel.writeBlock(bits, group, 1, coded);
                if (group == 0) {
                    lumaCount = count;
                } else {
                    chromaCount += count;
                }
            }
            JpegXrCoefficientModel.writeRefinement(bits, values[i], 0, lowBits);
        }
        adapt(column, lumaCount, chromaCount);
    }

    /** Updates refinement widths and adapts tables at designated columns. / 보정 너비를 갱신하고 정해진 열에서 부호 표를 적응시킨다.
     * @param column macroblock column within the tile / 타일 내 매크로블록 열
     * @param lumaCount luma prefix count / 휘도 접두 기호 수
     * @param chromaCount remaining components' prefix count / 나머지 성분의 접두 기호 수 */
    private void adapt(int column, int lumaCount, int chromaCount) {
        lumaModel.update(lumaCount);
        chromaModel.update(chromaCount);
        if (column % 16 == 0 || column == aboveQuantizers.length - 1) {
            runLevel.adapt();
        }
    }

    /** Reads the shared subsampled chroma coefficient stream and separate refinement values.
     * 서브샘플링 색차의 공용 계수 스트림과 각 성분의 보정 값을 읽는다.
     * @param bits low-pass packet / 저역 패킷
     * @param mask component presence flags / 성분 존재 플래그
     * @param values raster coefficients by component / 성분별 행 우선 계수
     * @return nonzero prefix-coded chroma coefficients / 접두 부호로 읽은 0이 아닌 색차 계수 개수
     * @throws MediaException on invalid or truncated coefficient data / 계수 자료가 잘못되거나 잘리면 발생 */
    private int readPackedChroma(JpegXrBits bits, int mask, int[][] values) throws MediaException {
        int count = 0;
        Arrays.fill(values[1], 0);
        Arrays.fill(values[2], 0);
        if ((mask & 2) != 0) {
            boolean halfHeight = chromaTranspose.length == 4;
            int first = halfHeight ? 10 : 2;
            int remapOffset = halfHeight ? 1 : 0;
            count = runLevel.readBlock(bits, 1, first, coded);
            // 한 색차 위치의 U·V 계수를 번갈아 꺼내 성분별 전치 순서에 놓는다.
            for (int i = first; i < coded.length; i++) {
                int relative = i - first;
                int scanIndex = CHROMA_REMAP[(relative >>> 1) + remapOffset];
                values[(relative & 1) + 1][chromaTranspose[scanIndex]] = coded[i];
            }
        }
        if (chromaModel.bits != 0) {
            // 같은 주파수 위치의 U 보정 값 다음에 V 보정 값이 온다.
            for (int i = 1; i < chromaTranspose.length; i++) {
                int index = chromaTranspose[i];
                values[1][index] = JpegXrCoefficientModel.refineValue(bits, values[1][index], chromaModel.bits, 0);
                values[2][index] = JpegXrCoefficientModel.refineValue(bits, values[2][index], chromaModel.bits, 0);
            }
        }
        return count;
    }

    /** Reads the coded-block presence mask and updates the YUV presence model. / 부호화 블록의 성분 존재 마스크를 읽고 YUV 통계를 갱신한다.
     * @param bits low-pass packet / 저역 패킷
     * @return flags indexed by component / 성분별 플래그
     * @throws MediaException if the mask is truncated / 마스크가 잘리면 발생 */
    private int readPresence(JpegXrBits bits) throws MediaException {
        if (!jointPresence) {
            int mask = 0;
            // 회색·YUVK·다성분에서는 먼저 낮은 성분 번호부터 개별 존재 비트를 읽는다.
            for (int i = 0; i < above.length; i++) {
                mask |= bits.read(1) << i;
            }
            return mask;
        }
        int max = chromaTranspose == null ? 7 : 3;
        int mask;
        // 비어 있거나 꽉 찬 마스크가 자주 나오면 가변 길이 표와 필요 시 반전 모드를 사용한다.
        if (emptyCount <= 0 || fullCount < 0) {
            mask = (chromaTranspose == null ? YUV_PRESENCE : SUBSAMPLED_PRESENCE).read(bits);
            if (fullCount < emptyCount) {
                mask = max - mask;
            }
        } else {
            mask = bits.read(chromaTranspose == null ? 3 : 2);
        }
        updatePresence(mask, max);
        return mask;
    }

    /** Writes full-resolution presence flags. / 전체 해상도 성분의 존재 플래그를 쓴다.
     * @param bits low-pass packet output / 저역 패킷 출력
     * @param mask coded presence mask / 부호화 존재 마스크 */
    private void writePresence(JpegXrBitWriter bits, int mask) {
        if (!jointPresence) {
            // 개별 플래그는 낮은 성분 번호부터 쓴다.
            for (int i = 0; i < above.length; i++) {
                bits.write(mask >>> i, 1);
            }
            return;
        }
        if (emptyCount <= 0 || fullCount < 0) {
            YUV_PRESENCE.write(bits, fullCount < emptyCount ? 7 - mask : mask);
        } else {
            bits.write(mask, 3);
        }
        updatePresence(mask, 7);
    }

    /** Updates the statistics of joint YUV presence flags. / 공동 YUV 존재 플래그 통계를 갱신한다.
     * @param mask actual presence flags / 실제 존재 플래그
     * @param max all-present mask / 모든 성분이 있는 마스크 */
    private void updatePresence(int mask, int max) {
        emptyCount = Math.min(7, Math.max(-8, emptyCount + (mask == 0 ? -3 : 1)));
        fullCount = Math.min(7, Math.max(-8, fullCount + (mask == max ? -3 : 1)));
    }

    /** Restores LP predictions from matching neighbours and updates the row state.
     * 양자화 집합이 같은 인접 블록에서 저역 예측값을 복원하고 행 상태를 갱신한다.
     * @param values raster coefficients by component / 성분별 행 우선 계수
     * @param column macroblock column within the tile / 타일 내 매크로블록 열
     * @param direction DC prediction direction / DC 예측 방향
     * @param quantizer selected quantizer set index / 선택한 양자화 지수 집합 번호
     * @param encode true when deriving residuals from original coefficients / 원래 계수에서 잔차를 구하면 true
     * @throws MediaException on coefficient overflow / 계수 범위를 넘으면 발생 */
    private void predict(int[][] values, int column, int direction, int quantizer, boolean encode) throws MediaException {
        int offset = column * 3;
        boolean fromLeft = direction == JpegXrDcPrediction.LEFT && quantizer == leftQuantizer;
        boolean fromTop = direction == JpegXrDcPrediction.TOP && quantizer == aboveQuantizers[column];
        // 예측 방향을 공유하지만 계수는 성분마다 독립적으로 복원한다.
        for (int component = 0; component < values.length; component++) {
            int[] dclp = values[component];
            if (component != 0 && chromaTranspose != null) {
                predictChroma(component, dclp, offset, direction, fromLeft, fromTop);
                continue;
            }
            // 선택한 이웃의 집합 번호가 같을 때만 해당 축의 계수를 더한다.
            for (int i = 0; i < 3; i++) {
                int horizontal = i + 1;
                int vertical = horizontal * 4;
                int h = dclp[horizontal];
                int v = dclp[vertical];
                int sign = encode ? -1 : 1;
                if (fromLeft) {
                    dclp[vertical] = JpegXrCoefficientModel.checked(v + (long) sign * left[component][i]);
                } else if (fromTop) {
                    dclp[horizontal] = JpegXrCoefficientModel.checked(h + (long) sign * above[component][offset + i]);
                }
                above[component][offset + i] = encode ? h : dclp[horizontal];
                left[component][i] = encode ? v : dclp[vertical];
            }
        }
        aboveQuantizers[column] = quantizer;
        leftQuantizer = quantizer;
    }

    /** Predicts the low-pass coefficients of a subsampled chroma block (Table 133).
     * 서브샘플링 색차 블록의 저역 계수를 표 133에 따라 예측한다.
     * @param component chroma component index / 색차 성분 번호
     * @param dclp coefficients for the component / 성분의 계수
     * @param offset position of the previous row's block state / 이전 행 블록의 상태 위치
     * @param direction unfiltered DC prediction direction / 양자화 지수 비교 전의 DC 예측 방향
     * @param fromLeft whether to use the left block / 왼쪽 블록을 예측에 쓰는지 여부
     * @param fromTop whether to use the top block / 위쪽 블록을 예측에 쓰는지 여부
     * @throws MediaException on coefficient overflow / 계수 범위를 넘으면 발생 */
    private void predictChroma(int component, int[] dclp, int offset, int direction, boolean fromLeft, boolean fromTop)
            throws MediaException {
        int[] row = above[component];
        int[] west = left[component];
        if (chromaTranspose.length == 4) {
            if (fromTop) {
                dclp[1] = JpegXrCoefficientModel.checked((long) dclp[1] + row[offset]);
            } else if (fromLeft) {
                dclp[2] = JpegXrCoefficientModel.checked((long) dclp[2] + west[0]);
            }
            row[offset] = dclp[1];
            west[0] = dclp[2];
            return;
        }
        // YUV422는 위·아래 색차 변환 그룹의 계수를 각각 예측한다.
        if (fromTop) {
            dclp[4] = JpegXrCoefficientModel.checked((long) dclp[4] + row[offset]);
            dclp[1] = JpegXrCoefficientModel.checked((long) dclp[1] + row[offset + 1]);
        } else if (fromLeft) {
            dclp[4] = JpegXrCoefficientModel.checked((long) dclp[4] + west[0]);
            dclp[2] = JpegXrCoefficientModel.checked((long) dclp[2] + west[1]);
            dclp[6] = JpegXrCoefficientModel.checked((long) dclp[6] + west[2]);
        }
        // 위쪽 DC 예측이 선택되면 현재 상단 색차 계수에서 다른 그룹의 계수를 복원한다.
        if (direction == JpegXrDcPrediction.TOP) {
            dclp[5] = JpegXrCoefficientModel.checked((long) dclp[5] + dclp[1]);
        }
        row[offset] = dclp[4];
        row[offset + 1] = dclp[5];
        west[0] = dclp[4];
        west[1] = dclp[2];
        west[2] = dclp[6];
    }
}
