package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Decodes high-pass coefficients and flexbits for a grayscale tile (T.832 §§8.7.18 and 8.7.19).
 * T.832 8.7.18·8.7.19절에 따라 회색 타일의 고역 계수와 플렉스비트를 복호한다. */
final class JpegXrHighpassReader {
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
    /** Refinement width for the current macroblock. / 현재 매크로블록의 보정 비트 너비. */
    private final JpegXrCoefficientModel model = new JpegXrCoefficientModel(0, 1);
    /** Prefix-coded values before adaptive scanning. / 적응 탐색을 적용하기 전의 접두 부호 값. */
    private final int[] coded = new int[16];

    /** Starts entropy contexts for one grayscale tile. / 회색 타일 하나의 엔트로피 문맥을 시작한다.
     * @param width tile width in macroblocks / 매크로블록 단위 타일 폭 */
    JpegXrHighpassReader(int width) {
        this.width = width;
        patterns = new JpegXrHighpassPattern(width);
    }

    /** Reads sixteen high-pass blocks and returns them in raster order within their macroblock.
     * 고역 블록 열여섯 개를 읽고 매크로블록 안의 행 우선 순서로 저장한다.
     * @param bits high-pass packet or shared spatial packet / 고역 패킷 또는 공용 공간 패킷
     * @param flex refinement input, possibly shared with bits or omitted / 보정 입력. 고역 패킷을 그대로 쓰거나 생략할 수 있음.
     * @param trim number of low bits discarded by the encoder / 인코더가 버린 하위 비트 수
     * @param column macroblock column within the tile / 타일 내 매크로블록 열
     * @param row macroblock row within the tile / 타일 내 매크로블록 행
     * @param direction prediction direction derived from LP / 저역 계수에서 구한 예측 방향
     * @param values output array of sixteen contiguous 16-entry blocks / 16원소 블록 열여섯 개가 이어진 출력 배열
     * @throws MediaException if coefficients are corrupt or truncated / 계수가 손상되거나 잘리면 발생 */
    void read(JpegXrBits bits, JpegXrBits flex, int trim, int column, int row, int direction, int[] values) throws MediaException {
        if (column % 16 == 0) {
            horizontal.resetTotals();
            vertical.resetTotals();
        }
        Arrays.fill(values, 0);
        int mask = patterns.read(bits, column, row);
        int count = 0;
        JpegXrAdaptiveScan scan = direction == TOP ? vertical : horizontal;
        // 두 패킷이 같으면 블록마다 고역과 보정 구문을 번갈아 읽는다.
        for (int block = 0; block < BLOCK_ORDER.length; block++) {
            int offset = BLOCK_ORDER[block] * 16;
            if ((mask & (1 << block)) != 0) {
                count += runLevel.readBlock(bits, 0, 1, coded);
                scan.apply(coded, values, offset);
            }
            JpegXrCoefficientModel.refine(flex, values, offset, model.bits, trim);
        }
        model.update(count);
        if (column % 16 == 0 || column == width - 1) {
            runLevel.adapt();
        }
    }

    /** Derives the high-pass prediction mode from the reconstructed low-pass coefficients.
     * 복원한 저역 계수에서 고역 예측 모드를 구한다.
     * @param lowpass reconstructed raster low-pass coefficients / 행 우선 순서로 복원한 저역 계수
     * @return LEFT, TOP or NONE / LEFT, TOP 또는 NONE */
    static int direction(int[] lowpass) {
        long strengthHorizontal = Math.abs((long) lowpass[1]) + Math.abs((long) lowpass[2]) + Math.abs((long) lowpass[3]);
        long strengthVertical = Math.abs((long) lowpass[4]) + Math.abs((long) lowpass[8]) + Math.abs((long) lowpass[12]);
        // 다른 축의 네 배보다 강할 때에만 해당 축에 대응하는 블록 예측을 적용한다.
        if (strengthHorizontal * 4 < strengthVertical) {
            return LEFT;
        }
        return strengthVertical * 4 < strengthHorizontal ? TOP : NONE;
    }

    /** Restores directional high-pass prediction between subblocks of a macroblock (T.832 §9.6.3).
     * T.832 9.6.3절에 따라 매크로블록 내부 하위 블록 사이의 방향성 고역 예측을 복원한다.
     * @param values raster subblock coefficients updated in place / 같은 배열에서 복원하는 행 우선 하위 블록 계수
     * @param direction direction derived from low-pass coefficients / 저역 계수에서 구한 예측 방향
     * @throws MediaException if a predicted coefficient overflows / 예측 계수의 범위를 넘으면 발생 */
    static void predict(int[] values, int direction) throws MediaException {
        if (direction == NONE) {
            return;
        }
        int neighbour = direction == LEFT ? 1 : 4;
        int step = direction == LEFT ? 4 : 1;
        // 상단 또는 좌측 경계는 예측값이 없으므로 내부 블록만 순서대로 복원한다.
        for (int block = neighbour; block < 16; block++) {
            if (direction == LEFT && (block & 3) == 0) {
                continue;
            }
            int base = block * 16;
            // 방향마다 해당 축의 세 계수에만 이전 블록의 값을 더한다.
            for (int k = 1; k <= 3; k++) {
                int index = base + k * step;
                values[index] = JpegXrCoefficientModel.checked((long) values[index] + values[index - neighbour * 16]);
            }
        }
    }
}
