package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Reconstructs the full-resolution overlap regions defined by T.832 §§9.9.6 and 9.9.8.
 * T.832 9.9.6·9.9.8절에서 정의한 전체 해상도 겹침 영역을 복원한다. */
final class JpegXrOverlap {
    /** Prevents construction of the stateless filter. / 상태 없는 필터의 객체 생성을 막는다. */
    private JpegXrOverlap() {
    }

    /** Filters the plane across soft tile boundaries or separately for each hard tile. / 소프트 타일 경계를 넘거나 하드 타일별로 평면에 필터를 적용한다.
     * @param plane signed plane including padding / 여백을 포함한 부호 있는 표본 평면
     * @param header coded tile geometry / 부호화 타일 배치
     * @param blockWidth sample width of a macroblock at this transform level / 현재 역변환 단계의 매크로블록 가로 표본 수
     * @param blockHeight sample height of a macroblock at this transform level / 현재 역변환 단계의 매크로블록 세로 표본 수
     * @throws MediaException if interrupted or if filtered samples overflow / 취소되었거나 필터 표본 범위를 넘으면 발생 */
    static void apply(int[] plane, JpegXrImageHeader header, int blockWidth, int blockHeight) throws MediaException {
        apply(plane, header, blockWidth, blockHeight, false);
    }

    /** Applies the first-level overlap filter to a subsampled chroma plane (T.832 §§9.9.3.3 and 9.9.3.4).
     * T.832 9.9.3.3·9.9.3.4절에 따라 서브샘플링 색차 평면에 첫 단계 겹침 필터를 적용한다.
     * @param plane signed chroma block samples / 부호 있는 색차 블록 표본
     * @param header coded tile geometry / 부호화 타일 배치
     * @param blockHeight number of chroma block rows per macroblock / 매크로블록마다 색차 블록의 행 개수
     * @throws MediaException if interrupted or if filtered samples overflow / 취소되었거나 필터 표본 범위를 넘으면 발생 */
    static void applyChromaFirst(int[] plane, JpegXrImageHeader header, int blockHeight) throws MediaException {
        apply(plane, header, 2, blockHeight, true);
    }

    /** Chooses the filtering region for soft or hard tiles. / 소프트 또는 하드 타일에 맞는 필터 영역을 고른다.
     * @param plane signed samples including padding / 여백을 포함한 부호 있는 표본
     * @param header coded tile geometry / 부호화 타일 배치
     * @param blockWidth macroblock width in samples / 표본 단위 매크로블록 폭
     * @param blockHeight macroblock height in samples / 표본 단위 매크로블록 높이
     * @param chromaFirst whether the smaller first-level chroma filters are required / 첫 단계 색차의 작은 필터가 필요한지 여부
     * @throws MediaException if interrupted or if filtered samples overflow / 취소되었거나 필터 표본 범위를 넘으면 발생 */
    private static void apply(int[] plane, JpegXrImageHeader header, int blockWidth, int blockHeight, boolean chromaFirst)
            throws MediaException {
        int columns = header.tileColumns.length - 1;
        int rows = header.tileRows.length - 1;
        int stride = header.tileColumns[columns] * blockWidth;
        // 소프트 타일 사이의 경계는 영상 내부의 다른 블록 경계와 동일하다.
        if (!header.hardTiles) {
            filterRegion(plane, stride, 0, stride, header.tileRows[rows] * blockHeight, chromaFirst);
            return;
        }
        // 하드 타일마다 독립적인 위아래 경계를 사용한다.
        for (int y = 0; y < rows; y++) {
            int row = header.tileRows[y] * blockHeight;
            int height = header.tileRows[y + 1] * blockHeight - row;
            // 같은 행에 속하는 타일도 각각 좌우 경계를 갖는다.
            for (int x = 0; x < columns; x++) {
                int column = header.tileColumns[x] * blockWidth;
                int width = header.tileColumns[x + 1] * blockWidth - column;
                filterRegion(plane, stride, row * stride + column, width, height, chromaFirst);
            }
        }
    }

    /** Filters an in-place rectangular region of a reconstructed plane. / 복원 평면의 사각 영역에 제자리 필터를 적용한다.
     * @param plane signed samples in row-major order / 행 우선 배열의 부호 있는 표본
     * @param stride distance between adjacent rows / 인접 행 사이의 간격
     * @param start top-left sample index / 왼쪽 위 표본의 인덱스
     * @param width region width aligned to the active overlap size / 적용하는 겹침 크기에 맞춘 영역 폭
     * @param height region height aligned to the active overlap size / 적용하는 겹침 크기에 맞춘 영역 높이
     * @param chromaFirst whether the region uses the first-level subsampled chroma filter / 이 영역의 첫 단계 색차 필터 사용 여부
     * @throws MediaException if interrupted or if filtered samples overflow / 취소되었거나 필터 표본 범위를 넘으면 발생 */
    private static void filterRegion(int[] plane, int stride, int start, int width, int height, boolean chromaFirst)
            throws MediaException {
        if (chromaFirst) {
            filterChromaRegion(plane, stride, start, width, height);
            return;
        }
        long[] samples = new long[16];
        // 내부 4×4 영역은 변환 블록의 경계를 두 표본씩 가로지른다.
        for (int y = 2; y < height - 2; y += 4) {
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "JPEG XR: overlap filtering interrupted");
            }
            int row = start + y * stride;
            // 왼쪽과 오른쪽의 두 열은 세로 네 표본씩 처리한다.
            filterFour(plane, row, stride, 2 * stride, 3 * stride, samples);
            filterFour(plane, row + 1, stride, 2 * stride, 3 * stride, samples);
            filterFour(plane, row + width - 2, stride, 2 * stride, 3 * stride, samples);
            filterFour(plane, row + width - 1, stride, 2 * stride, 3 * stride, samples);
            // 각 행 대역에서 내부의 겹침 블록을 모두 처리한다.
            for (int x = 2; x < width - 2; x += 4) {
                filterBlock(plane, row + x, stride, samples);
            }
        }
        int bottom = start + (height - 2) * stride;
        // 위아래 두 행은 가로 네 표본씩 처리한다.
        for (int x = 2; x < width - 2; x += 4) {
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "JPEG XR: overlap filtering interrupted");
            }
            filterFour(plane, start + x, 1, 2, 3, samples);
            filterFour(plane, start + stride + x, 1, 2, 3, samples);
            filterFour(plane, bottom + x, 1, 2, 3, samples);
            filterFour(plane, bottom + stride + x, 1, 2, 3, samples);
        }
        // 각 모서리의 2×2 표본 네 개는 행 우선 순서로 필터에 넘긴다.
        filterFour(plane, start, 1, stride, stride + 1, samples);
        filterFour(plane, start + width - 2, 1, stride, stride + 1, samples);
        filterFour(plane, bottom, 1, stride, stride + 1, samples);
        filterFour(plane, bottom + width - 2, 1, stride, stride + 1, samples);
    }

    /** Filters one subsampled chroma region using 2×2 interiors and two-point edges.
     * 서브샘플링 색차 영역의 내부에 2×2 필터, 가장자리에 두 점 필터를 적용한다.
     * @param plane signed chroma samples / 부호 있는 색차 표본
     * @param stride distance between adjacent rows / 인접 행 간격
     * @param start top-left index of the filtered region / 필터 영역의 좌상단 인덱스
     * @param width region width in chroma blocks / 색차 블록 단위 영역 폭
     * @param height region height in chroma blocks / 색차 블록 단위 영역 높이
     * @throws MediaException if interrupted or if filtered samples overflow / 취소되었거나 필터 표본 범위를 넘으면 발생 */
    private static void filterChromaRegion(int[] plane, int stride, int start, int width, int height) throws MediaException {
        long[] scratch = new long[2];
        int last = width - 1;
        int bottom = start + (height - 1) * stride;
        // 좌우 모서리는 같은 행의 인접 표본이 필터로 바뀐 만큼만 갱신한다.
        int topLeft = plane[start + 1];
        int topRight = plane[start + last - 1];
        int bottomLeft = plane[bottom + 1];
        int bottomRight = plane[bottom + last - 1];
        // 휘도 필터보다 작은 창으로 각 블록 경계를 한 표본씩 가로지른다.
        for (int y = 1; y < height - 1; y += 2) {
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "JPEG XR: overlap filtering interrupted");
            }
            int row = start + y * stride;
            filterPair(plane, row, stride, scratch);
            filterPair(plane, row + last, stride, scratch);
            // 세로·가로 경계가 만나는 내부는 네 표본을 함께 처리한다.
            for (int x = 1; x < last; x += 2) {
                filterSquare(plane, row + x, stride, scratch);
            }
        }
        // 위아래 가장자리는 가로로 인접한 두 표본을 필터에 넘긴다.
        for (int x = 1; x < last; x += 2) {
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "JPEG XR: overlap filtering interrupted");
            }
            filterPair(plane, start + x, 1, scratch);
            filterPair(plane, bottom + x, 1, scratch);
        }
        // 너비가 두 표본뿐이라 위아래에 내부 경계가 없으면 네 모서리를 유지한다.
        if (width > 2) {
            plane[start] = sample((long) plane[start] + plane[start + 1] - topLeft);
            plane[start + last] = sample((long) plane[start + last] + plane[start + last - 1] - topRight);
            plane[bottom] = sample((long) plane[bottom] + plane[bottom + 1] - bottomLeft);
            plane[bottom + last] = sample((long) plane[bottom + last] + plane[bottom + last - 1] - bottomRight);
        }
    }

    /** Filters two samples along a subsampled chroma edge (T.832 Table 171). / 표 171에 따라 색차 가장자리의 표본 둘을 필터링한다.
     * @param plane signed samples / 부호 있는 표본
     * @param start first sample index / 첫 표본 인덱스
     * @param step distance to the second sample / 두 번째 표본까지의 간격
     * @param pair scratch pair / 두 표본의 임시 배열
     * @throws MediaException if filtered samples overflow / 필터 표본 범위를 넘으면 발생 */
    private static void filterPair(int[] plane, int start, int step, long[] pair) throws MediaException {
        pair[0] = plane[start];
        pair[1] = plane[start + step];
        mixPair(pair);
        plane[start] = sample(pair[0]);
        plane[start + step] = sample(pair[1]);
    }

    /** Filters a two-by-two interior chroma window (T.832 Table 170). / 표 170에 따라 내부 색차의 2×2 창을 필터링한다.
     * @param plane signed samples / 부호 있는 표본
     * @param start first sample index / 첫 표본 인덱스
     * @param stride distance between adjacent rows / 인접 행 간격
     * @param pair scratch pair / 두 표본의 임시 배열
     * @throws MediaException if filtered samples overflow / 필터 표본 범위를 넘으면 발생 */
    private static void filterSquare(int[] plane, int start, int stride, long[] pair) throws MediaException {
        long c = plane[start + stride];
        long d = plane[start + stride + 1];
        pair[0] = plane[start] + d;
        pair[1] = plane[start + 1] + c;
        d -= (pair[0] + 1) >> 1;
        c -= (pair[1] + 1) >> 1;
        mixPair(pair);
        d += (pair[0] + 1) >> 1;
        c += (pair[1] + 1) >> 1;
        plane[start] = sample(pair[0] - d);
        plane[start + 1] = sample(pair[1] - c);
        plane[start + stride] = sample(c);
        plane[start + stride + 1] = sample(d);
    }

    /** Mixes the two values shared by the two- and four-point chroma filters. / 색차의 두 점·네 점 필터가 공통으로 쓰는 두 값을 섞는다.
     * @param pair values to update in place / 같은 배열에서 갱신할 두 값 */
    private static void mixPair(long[] pair) {
        pair[1] += (pair[0] + 2) >> 2;
        pair[0] += ((pair[1] + 1) >> 1) + (pair[1] >> 5) + (pair[1] >> 9) + (pair[1] >> 13);
        pair[1] += (pair[0] + 2) >> 2;
    }

    /** Applies the 16-point overlap filter to an interior window. / 내부 창에 16점 겹침 필터를 적용한다.
     * @param plane reconstructed plane / 복원 평면
     * @param start first sample index / 첫 표본 인덱스
     * @param stride distance between adjacent rows / 인접 행 간격
     * @param values reusable scratch block / 재사용할 임시 블록
     * @throws MediaException if filtered samples overflow / 필터 표본 범위를 넘으면 발생 */
    private static void filterBlock(int[] plane, int start, int stride, long[] values) throws MediaException {
        // 입력은 행 우선 순서로 가져온다.
        for (int y = 0; y < 4; y++) {
            // 실제 화소 사이의 행 간격과 임시 블록의 간격을 구분한다.
            for (int x = 0; x < 4; x++) {
                values[y * 4 + x] = plane[start + y * stride + x];
            }
        }
        JpegXrTransform.hadamard(values, 0, 3, 12, 15, 0);
        JpegXrTransform.hadamard(values, 1, 2, 13, 14, 0);
        JpegXrTransform.hadamard(values, 4, 7, 8, 11, 0);
        JpegXrTransform.hadamard(values, 5, 6, 9, 10, 0);
        rotate(values, 13, 12);
        rotate(values, 9, 8);
        rotate(values, 7, 3);
        rotate(values, 6, 2);
        oddOdd(values);
        scale(values, 0, 15);
        scale(values, 1, 14);
        scale(values, 4, 11);
        scale(values, 5, 10);
        postHadamard(values, 0, 3, 12, 15);
        postHadamard(values, 1, 2, 13, 14);
        postHadamard(values, 4, 7, 8, 11);
        postHadamard(values, 5, 6, 9, 10);
        // 겹치지 않는 같은 창 위치에 결과를 되쓴다.
        for (int y = 0; y < 4; y++) {
            // 각 표본을 저장할 때 정수 범위를 확인한다.
            for (int x = 0; x < 4; x++) {
                plane[start + y * stride + x] = sample(values[y * 4 + x]);
            }
        }
    }

    /** Applies the four-point overlap filter to an edge or corner. / 가장자리나 모서리에 4점 겹침 필터를 적용한다.
     * @param plane reconstructed plane / 복원 평면
     * @param start first sample index / 첫 표본 인덱스
     * @param b second sample offset / 두 번째 표본의 상대 위치
     * @param c third sample offset / 세 번째 표본의 상대 위치
     * @param d fourth sample offset / 네 번째 표본의 상대 위치
     * @param values reusable scratch block / 재사용할 임시 블록
     * @throws MediaException if filtered samples overflow / 필터 표본 범위를 넘으면 발생 */
    private static void filterFour(int[] plane, int start, int b, int c, int d, long[] values) throws MediaException {
        values[0] = (long) plane[start] + plane[start + d];
        values[1] = (long) plane[start + b] + plane[start + c];
        values[2] = plane[start + c] - ((values[1] + 1) >> 1);
        values[3] = plane[start + d] - ((values[0] + 1) >> 1);
        scale(values, 0, 3);
        scale(values, 1, 2);
        values[0] += (3 * values[3] + 4) >> 3;
        values[1] += (3 * values[2] + 4) >> 3;
        values[3] -= values[0] >> 1;
        values[2] -= values[1] >> 1;
        values[0] += values[3];
        values[1] += values[2];
        values[3] = -values[3];
        values[2] = -values[2];
        rotate(values, 2, 3);
        values[3] += (values[0] + 1) >> 1;
        values[2] += (values[1] + 1) >> 1;
        plane[start] = sample(values[0] - values[3]);
        plane[start + b] = sample(values[1] - values[2]);
        plane[start + c] = sample(values[2]);
        plane[start + d] = sample(values[3]);
    }

    /** Performs the inverse rotation on two entries. / 두 항목에 역회전을 적용한다.
     * @param values coefficients to update / 갱신할 계수
     * @param a first index / 첫 인덱스
     * @param b second index / 두 번째 인덱스 */
    private static void rotate(long[] values, int a, int b) {
        values[a] -= (values[b] + 1) >> 1;
        values[b] += (values[a] + 1) >> 1;
    }

    /** Performs the inverse scale on two entries. / 두 항목에 역배율을 적용한다.
     * @param values coefficients to update / 갱신할 계수
     * @param a first index / 첫 인덱스
     * @param b second index / 두 번째 인덱스 */
    private static void scale(long[] values, int a, int b) {
        values[a] += values[b];
        values[b] = (values[a] >> 1) - values[b];
        values[a] += (values[b] * 3) >> 3;
        values[b] += (values[a] * 3) >> 4;
        values[b] += values[a] >> 7;
        values[b] -= values[a] >> 10;
    }

    /** Performs the final 2×2 step of the 16-point filter. / 16점 필터의 마지막 2×2 단계를 적용한다.
     * @param values coefficients to update / 갱신할 계수
     * @param a first index / 첫 인덱스
     * @param b second index / 두 번째 인덱스
     * @param c third index / 세 번째 인덱스
     * @param d fourth index / 네 번째 인덱스 */
    private static void postHadamard(long[] values, int a, int b, int c, int d) {
        long difference = values[b] - values[c];
        long first = values[a] + ((values[d] * 3 + 4) >> 3);
        long third = values[d] - (difference >> 1);
        long fourth = ((first - difference) >> 1) - values[c];
        values[a] = first - fourth;
        values[b] = difference + third;
        values[c] = third;
        values[d] = fourth;
    }

    /** Performs the inverse odd-odd overlap step in the bottom-right quadrant. / 오른쪽 아래 사분면에 두 축의 홀수 역단계를 적용한다.
     * @param values 16 overlap coefficients / 겹침 계수 16개 */
    private static void oddOdd(long[] values) {
        long d = values[15] + values[10];
        long c = values[14] - values[11];
        long halfD = d >> 1;
        long halfC = c >> 1;
        long a = values[10] - halfD;
        long b = values[11] + halfC;
        a -= (b * 3 + 6) >> 3;
        b += (a * 3 + 2) >> 2;
        a -= (b * 3 + 4) >> 3;
        b -= halfC;
        a += halfD;
        values[10] = a;
        values[11] = b;
        values[14] = c + b;
        values[15] = d - a;
    }

    /** Checks that a reconstructed sample fits the signed sample representation. / 복원 표본이 부호 있는 표본 표현에 들어가는지 확인한다.
     * @param value reconstructed value / 복원 값
     * @return the same value as an int / int형으로 변환한 값
     * @throws MediaException if the value overflows / 값 범위를 넘으면 발생 */
    static int sample(long value) throws MediaException {
        // 손상으로 인한 오버플로를 출력 범위로 잘라 감추지 않는다.
        if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
            throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: reconstructed sample overflow");
        }
        return (int) value;
    }
}
