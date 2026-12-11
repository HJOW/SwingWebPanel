package org.duckdns.hjow.swingwebpanel.video.vp9;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** In-loop filtering at the bit depth of the reconstructed frame. / 복원한 화면의 비트 깊이로 적용하는 루프 필터. */
final class Vp9LoopFilter {

    /** Mode-info grid width. / 모드 정보 격자의 너비. */
    private final int columns;
    /** Mode-info grid height. / 모드 정보 격자의 높이. */
    private final int rows;
    /** Scale for edge thresholds relative to 8-bit values. / 8비트 기준 경계 임계값에 곱할 배율. */
    private final int depthScale;
    /** Upper bound of reconstructed samples. / 복원 표본의 상한. */
    private final int sampleMaximum;
    /** Per-cell transform sizes and prediction block bounds. / 셀별 변환 크기와 예측 블록 범위. */
    private final Vp9BlockMode[] modes;
    /** Filter level by segment, reference name and motion mode class. / 세그먼트, 참조 이름과 움직임 모드 분류별 필터 강도. */
    private final int[][][] levels = new int[Vp9Segments.COUNT][4][2];
    /** Adjacent difference threshold by filter level. / 필터 강도별 이웃 표본 차이 임계값. */
    private final int[] limits = new int[64];
    /** Scratch for the wide filter's simultaneous writes. / 넓은 필터 결과를 동시에 쓰기 위한 임시 공간. */
    private final short[] filtered = new short[14];

    /** Initializes the filter thresholds and retains the block geometry. / 필터 임계값을 초기화하고 블록 배치를 보관한다.
     * @param header frame and filter parameters / 프레임 및 필터 매개변수
     * @param modes prediction block modes in raster order / 래스터 순서의 예측 블록 모드
     */
    Vp9LoopFilter(Vp9FrameHeader header, Vp9BlockMode[] modes) {
        this.modes = modes;
        columns = (header.size.width + 7) >> 3;
        rows = (header.size.height + 7) >> 3;
        depthScale = 1 << (header.size.color.depth - 8);
        sampleMaximum = (1 << header.size.color.depth) - 1;
        int sharpness = header.filterSharpness;
        int shift = sharpness > 4 ? 2 : sharpness > 0 ? 1 : 0;
        for (int level = 0; level < limits.length; level++) { // 각 강도의 선명도 임계값을 미리 계산한다.
            limits[level] = clip(level >> shift, 1, sharpness > 0 ? 9 - sharpness : 63);
        }
        int offsetShift = header.filterLevel >> 5;
        for (int segment = 0; segment < levels.length; segment++) { // 세그먼트의 기준 필터 강도를 구한다.
            int base = header.segments.adjust(segment, Vp9Segments.FILTER, header.filterLevel, 63);
            for (int ref = 0; ref < levels[segment].length; ref++) { // 참조와 움직임 유형에 따라 강도를 조정한다.
                for (int mode = 0; mode < 2; mode++) { // 두 종류의 움직임 모드에 대한 강도를 계산한다.
                    int level = base;
                    if (header.filterDeltasEnabled) {
                        int modeOffset = ref == 0 ? 0 : header.filterModeDeltas[mode];
                        level += (header.filterReferenceDeltas[ref] + modeOffset) << offsetShift;
                    }
                    levels[segment][ref][mode] = clip(level, 0, 63);
                }
            }
        }
    }

    /** Filters the sample planes in place in raster superblock order. / 슈퍼블록의 래스터 순서로 평면을 제자리에서 필터링한다.
     * @param planes planar padded output / 패딩을 포함한 출력 평면
     * @param strides sample stride of each plane / 평면별 표본 행 간격
     * @throws MediaException if the decoding job was cancelled / 복호 작업이 취소되었으면
     */
    void apply(short[][] planes, int[] strides) throws MediaException {
        for (int row = 0; row < rows; row += 8) { // 각 슈퍼블록 행에서 취소를 확인한다.
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "VP9 deblocking was cancelled");
            }
            for (int col = 0; col < columns; col += 8) { // 슈퍼블록마다 세 평면을 순서대로 처리한다.
                for (int plane = 0; plane < planes.length; plane++) { // 세로 경계를 먼저 적용한다.
                    int sub = plane == 0 ? 0 : 1;
                    pass(planes[plane], strides[plane], row * 8, col * 8, sub, false);
                    pass(planes[plane], strides[plane], row * 8, col * 8, sub, true);
                }
            }
        }
    }

    /** Selects one direction's prediction and transform edges in a superblock. / 슈퍼블록에서 한 방향의 예측·변환 경계를 고른다.
     * @param plane padded sample plane / 패딩을 포함한 표본 평면
     * @param stride sample row stride / 표본 행 간격
     * @param top top edge in luma samples / 휘도 표본 단위의 상단
     * @param left left edge in luma samples / 휘도 표본 단위의 왼쪽
     * @param sub whether 4:2:0 subsampling applies / 4:2:0 서브샘플링 적용 여부
     * @param horizontal true for horizontal edges / 가로 경계이면 true
     */
    private void pass(short[] plane, int stride, int top, int left, int sub, boolean horizontal) {
        int subMask = (-1) << sub;
        int along = 64 >> sub;
        int step = horizontal ? stride : 1;
        for (int edge = 0; edge < along / 4; edge++) { // 경계 순서를 유지해 이전 필터 결과를 사용한다.
            int line = (horizontal ? top : left) + (edge << (2 + sub));
            int acrossCells = horizontal ? rows : columns;
            if (line == 0 || line >= acrossCells * 8) { // 화면 밖 또는 첫 화면 경계는 걸러내지 않는다.
                continue;
            }
            for (int offset = 0; offset < along; offset += 4) { // 네 표본씩 같은 블록 배치를 공유한다.
                int x = left + ((horizontal ? offset : edge * 4) << sub);
                int y = top + ((horizontal ? edge * 4 : offset) << sub);
                if (x >= columns * 8 || y >= rows * 8) {
                    break;
                }
                Vp9BlockMode mode = modes[(y >> 3 & subMask) * columns + (x >> 3 & subMask)];
                int tx = mode.transform;
                if (sub != 0) {
                    tx = Math.min(tx, Integer.numberOfTrailingZeros(Math.min(mode.width, mode.height)) - 3);
                }
                int blockSize = horizontal ? mode.height : mode.width;
                boolean blockEdge = line % Math.max(8 << sub, blockSize) == 0;
                boolean txEdge = edge % (1 << tx) == 0;
                if (horizontal && sub != 0 && (columns & edge & 1) != 0 && x + 8 >= columns * 8) {
                    txEdge = false;
                }
                int level = levels[mode.segment][mode.first][mode.inter && mode.luma[3] != Vp9BlockMode.ZERO_MV ? 1 : 0];
                if (level != 0 && (blockEdge || (txEdge && (!mode.inter || !mode.skip)))) {
                    int size = tx == 0 && edge % 8 == 0 ? 1 : Math.min(2, tx);
                    if (sub != 0 && size == 2 && (line >> 3) == acrossCells - 1) {
                        size = 1;
                    }
                    int start = (y >> sub) * stride + (x >> sub);
                    int pitch = horizontal ? 1 : stride;
                    for (int i = 0; i < 4; i++) { // 같은 경계 구간의 각 표본을 독립적으로 필터링한다.
                        filter(plane, start + i * pitch, step, size, level);
                    }
                }
            }
        }
    }

    /** Tests a boundary's adjacent variance and applies the selected filter. / 경계의 주변 변동을 검사하고 선택한 필터를 적용한다.
     * @param plane padded sample plane / 패딩을 포함한 표본 평면
     * @param at position of the first sample beyond the boundary / 경계를 지난 첫 표본의 위치
     * @param step distance between perpendicular samples / 경계에 수직인 표본 사이의 거리
     * @param size maximum filter size index / 최대 필터 크기 번호
     * @param level effective strength for this edge / 이 경계에 적용할 강도
     */
    private void filter(short[] plane, int at, int step, int size, int level) {
        int limit = limits[level] * depthScale;
        int boundaryLimit = (2 * (level + 2) + limits[level]) * depthScale;
        int highVariance = (level >> 4) * depthScale;
        int p0 = plane[at - step];
        int q0 = plane[at];
        int p1 = plane[at - step * 2];
        int q1 = plane[at + step];
        int pVariance = Math.abs(p1 - p0);
        int qVariance = Math.abs(q1 - q0);
        if (pVariance > limit || qVariance > limit || 2 * Math.abs(p0 - q0) + Math.abs(p1 - q1) / 2 > boundaryLimit) {
            return;
        }
        int previousP = p1;
        int previousQ = q1;
        boolean flat = pVariance <= depthScale && qVariance <= depthScale;
        for (int i = 2; i < 4; i++) { // 양쪽에서 네 표본의 차이와 평탄 여부를 확인한다.
            int p = plane[at - (i + 1) * step];
            int q = plane[at + i * step];
            if (Math.abs(p - previousP) > limit || Math.abs(q - previousQ) > limit) {
                return;
            }
            flat &= Math.abs(p - p0) <= depthScale && Math.abs(q - q0) <= depthScale;
            previousP = p;
            previousQ = q;
        }
        if (size == 0 || !flat) { // 평탄하지 않은 경계는 최대 두 표본씩만 조정한다.
            boolean high = pVariance > highVariance || qVariance > highVariance;
            int half = 128 * depthScale;
            int gradient = high ? clip(p1 - q1, -half, half - 1) : 0;
            int value = clip(gradient + 3 * (q0 - p0), -half, half - 1);
            int advance = clip(value + 4, -half, half - 1) >> 3;
            int retreat = clip(value + 3, -half, half - 1) >> 3;
            plane[at] = (short) clip(q0 - advance, 0, sampleMaximum);
            plane[at - step] = (short) clip(p0 + retreat, 0, sampleMaximum);
            if (!high) {
                int outer = (advance + 1) >> 1;
                plane[at + step] = (short) clip(q1 - outer, 0, sampleMaximum);
                plane[at - 2 * step] = (short) clip(p1 + outer, 0, sampleMaximum);
            }
            return;
        }
        if (size == 2) {
            for (int i = 4; i < 8; i++) { // 16표본 필터에는 더 먼 표본도 평탄해야 한다.
                int p = plane[at - (i + 1) * step];
                int q = plane[at + i * step];
                if (Math.abs(p - p0) > depthScale || Math.abs(q - q0) > depthScale) {
                    size = 1;
                    break;
                }
            }
        }
        average(plane, at, step, size + 2);
    }

    /** Applies the 7- or 15-tap averaging filter. / 7탭 또는 15탭 평균 필터를 적용한다.
     * @param plane padded sample plane / 패딩을 포함한 표본 평면
     * @param at first sample on the far side / 경계 너머 첫 표본
     * @param step distance across the edge / 경계에 수직인 표본 간격
     * @param bits base-2 logarithm of the total weight / 전체 가중치의 로그2
     */
    private void average(short[] plane, int at, int step, int bits) {
        int outer = 1 << (bits - 1);
        int radius = outer - 1;
        int sum = 0;
        for (int i = -2 * radius; i <= 0; i++) { // 처음 7개 또는 15개의 표본 합을 한 번 구한다.
            sum += plane[at + Math.max(i, -outer) * step];
        }
        for (int i = -radius; i < radius; i++) { // 이동하는 창에 중앙 표본 가중치를 한 번 더 더한다.
            int center = plane[at + i * step];
            filtered[i + radius] = (short) ((sum + center + outer) >> bits);
            sum -= plane[at + clip(i - radius, -outer, radius) * step];
            sum += plane[at + clip(i + radius + 1, -outer, radius) * step];
        }
        for (int i = -radius; i < radius; i++) { // 모든 출력을 계산한 뒤 원본 평면에 쓴다.
            plane[at + i * step] = filtered[i + radius];
        }
    }

    /** Clips an integer to an inclusive range. / 정수를 양쪽 끝을 포함한 범위로 제한한다.
     * @param value input value / 입력값
     * @param min minimum / 최솟값
     * @param max maximum / 최댓값
     * @return clipped value / 범위로 제한한 값
     */
    private static int clip(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
