package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

/** Maps LP or HP coefficients from adaptive scan order to raster order (T.832 §8.11).
 * T.832 8.11절에 따라 저역 또는 고역 계수를 적응 탐색 순서에서 행 우선 순서로 옮긴다. */
final class JpegXrAdaptiveScan {
    /** Initial order for low-pass and nonvertical high-pass scans (Table 107). / 저역과 비수직 고역의 초기 탐색 순서(표 107). */
    private static final int[] HORIZONTAL = { 4, 1, 5, 8, 2, 9, 6, 12, 3, 10, 13, 7, 14, 11, 15 };
    /** Initial order for vertical high-pass scans (Table 107). / 수직 고역의 초기 탐색 순서(표 107). */
    private static final int[] VERTICAL = { 1, 2, 5, 4, 3, 6, 9, 8, 7, 12, 15, 13, 10, 11, 14 };

    /** Current inverse scan order. / 현재 역탐색 순서. */
    private final int[] order;
    /** Accumulated hits for each position of the current order. / 현재 순서의 각 위치별 누적 적중 횟수. */
    private final int[] totals = new int[15];

    /** Starts one scan context in the selected initial direction. / 선택한 초기 방향으로 탐색 문맥을 시작한다.
     * @param vertical whether to use the vertical HP order / 수직 고역 순서 사용 여부 */
    JpegXrAdaptiveScan(boolean vertical) {
        order = (vertical ? VERTICAL : HORIZONTAL).clone();
        resetTotals();
    }

    /** Resets the hit totals without changing the learned order. / 학습한 순서를 유지하고 적중 횟수만 초기화한다. */
    void resetTotals() {
        // 입력 통계가 없는 상태의 표 108 값으로 돌아간다.
        for (int i = 0; i < totals.length; i++) {
            totals[i] = 32 - i * 2;
        }
    }

    /** Maps nonzero coefficients into one block and updates the scan order. / 0이 아닌 계수를 블록 하나에 놓고 탐색 순서를 갱신한다.
     * @param coded coefficients in the original scan positions / 원래 탐색 위치의 계수
     * @param values zeroed destination block data / 0으로 비운 대상 블록 자료
     * @param offset start index of the current block / 현재 블록의 시작 위치 */
    void apply(int[] coded, int[] values, int offset) {
        // 읽은 순서대로 계수를 옮기고 사용한 위치의 우선순위를 갱신한다.
        for (int i = 0; i < order.length; i++) {
            if (coded[i + 1] == 0) {
                continue;
            }
            values[offset + order[i]] = coded[i + 1];
            totals[i]++;
            if (i > 0 && totals[i] > totals[i - 1]) {
                int previous = totals[i - 1];
                totals[i - 1] = totals[i];
                totals[i] = previous;
                previous = order[i - 1];
                order[i - 1] = order[i];
                order[i] = previous;
            }
        }
    }
}
