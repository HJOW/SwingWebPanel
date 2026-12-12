package org.duckdns.hjow.swingwebpanel.video.vp8;

/** VP8 interframe sample prediction, in eighth-pixel units (RFC 6386 §18). / 1/8 화소 단위의 VP8 인터 예측(RFC 6386 §18). */
final class Vp8InterPredictor {
    /** Six-tap reconstruction filters by fractional displacement (RFC 6386 §18.3). / 분수 변위별 6탭 복원 필터(RFC 6386 §18.3). */
    private static final int[][] BICUBIC = {
        { 0, 0, 128, 0, 0, 0 },
        { 0, -6, 123, 12, -1, 0 },
        { 2, -11, 108, 36, -8, 1 },
        { 0, -9, 93, 50, -6, 0 },
        { 3, -16, 77, 77, -16, 3 },
        { 0, -6, 50, 93, -9, 0 },
        { 1, -8, 36, 108, -11, 2 },
        { 0, -1, 12, 123, -6, 0 }
    };
    /** Intermediate stride for up to a sixteen-pixel-wide prediction block. / 최대 16화소 너비 예측 블록의 중간 행 간격. */
    private static final int BLOCK_WIDTH = 16;
    /** Horizontally filtered rows, including two above and three below the output. / 출력 위 두 행과 아래 세 행을 포함한 가로 필터 결과. */
    private final int[] intermediate = new int[21 * BLOCK_WIDTH];

    /** View of an already reconstructed reference plane. / 이미 복원한 참조 평면의 뷰. */
    static final class Plane {
        /** Pixel storage. / 화소 저장 배열. */
        private final byte[] samples;
        /** Offset of the top-left sample. / 왼쪽 위 표본의 위치. */
        private final int offset;
        /** Number of coded columns. / 코딩된 열 수. */
        private final int width;
        /** Number of coded rows. / 코딩된 행 수. */
        private final int height;
        /** Distance between two adjacent rows. / 인접한 행 사이의 간격. */
        private final int stride;

        /** Creates a strided view of a plane owned by the reference frame. / 참조 프레임이 소유한 평면을 행 간격을 지켜 본다.
         * @param samples containing array / 표본을 담은 배열
         * @param offset first sample position / 첫 표본의 위치
         * @param width coded columns / 코딩된 열 수
         * @param height coded rows / 코딩된 행 수
         * @param stride row distance / 행 사이 간격 */
        Plane(byte[] samples, int offset, int width, int height, int stride) {
            this.samples = samples;
            this.offset = offset;
            this.width = width;
            this.height = height;
            this.stride = stride;
        }

        /** Reads a sample, replicating the closest edge outside the plane. / 평면 밖에서는 가장 가까운 테두리를 복제하며 표본을 읽는다.
         * @param x column / 열
         * @param y row / 행
         * @return unsigned sample / 부호 없는 표본 */
        int get(int x, int y) {
            int row = Math.max(0, Math.min(y, height - 1));
            int column = Math.max(0, Math.min(x, width - 1));
            return samples[offset + row * stride + column] & 255;
        }
    }

    /** Creates per-decoder scratch space for repeated predictions. / 반복 예측에 사용할 복호기별 작업 공간을 만든다. */
    Vp8InterPredictor() {
    }

    /** Converts four luma displacements into one chroma displacement. / 휘도 변위 네 개를 색차 변위 하나로 바꾼다.
     * @param a first displacement / 첫 변위
     * @param b second displacement / 두 번째 변위
     * @param c third displacement / 세 번째 변위
     * @param d fourth displacement / 네 번째 변위
     * @param version VP8 bitstream version / VP8 비트스트림 버전
     * @return rounded chroma displacement in eighth-pixel units / 반올림한 1/8화소 단위 색차 변위 */
    static int chromaComponent(int a, int b, int c, int d, int version) {
        int sum = a + b + c + d;
        int value = sum >= 0 ? (sum + 4) >> 3 : -((-sum + 4) >> 3);
        return version == 3 ? value & ~7 : value;
    }

    /** Predicts a block of up to sixteen by sixteen samples from a reference plane. / 참조 평면에서 최대 16×16 표본을 예측한다.
     * @param reference reconstructed reference plane / 복원한 참조 평면
     * @param x starting column of the current block / 현재 블록의 시작 열
     * @param y starting row of the current block / 현재 블록의 시작 행
     * @param dx horizontal displacement in eighth-pixels / 1/8화소 단위 가로 변위
     * @param dy vertical displacement in eighth-pixels / 1/8화소 단위 세로 변위
     * @param width block width / 블록 너비
     * @param height block height / 블록 높이
     * @param version VP8 bitstream version / VP8 비트스트림 버전
     * @param target array receiving the prediction / 예측을 받을 배열
     * @param offset first destination pixel / 대상의 첫 화소 위치
     * @param stride destination row distance / 대상 행 사이의 간격 */
    void predict(Plane reference, int x, int y, int dx, int dy, int width, int height, int version,
            byte[] target, int offset, int stride) {
        if (width < 1 || width > BLOCK_WIDTH || height < 1 || height > BLOCK_WIDTH) {
            throw new IllegalArgumentException("VP8 prediction block dimensions must be between 1 and 16");
        }
        int left = x + (dx >> 3);
        int top = y + (dy >> 3);
        int phaseX = dx & 7;
        int phaseY = dy & 7;
        // 정수 화소 변위는 필터를 거치지 않고 바로 읽는다.
        if (phaseX == 0 && phaseY == 0) {
            for (int row = 0; row < height; row++) {
                for (int column = 0; column < width; column++) { // 현재 행의 참조 표본을 복사한다.
                    target[offset + row * stride + column] = (byte) reference.get(left + column, top + row);
                }
            }
            return;
        }
        boolean bicubic = version == 0;
        int extraRows = phaseY == 0 ? 0 : bicubic ? 5 : 1;
        int rowsAbove = phaseY != 0 && bicubic ? 2 : 0;
        for (int row = 0; row < height + extraRows; row++) { // 세로 필터에 필요한 앞뒤 행까지 가로 복원을 한다.
            int referenceRow = top + row - rowsAbove;
            for (int column = 0; column < width; column++) { // 가로 복원 결과를 8비트로 자른 뒤 중간 공간에 둔다.
                intermediate[row * BLOCK_WIDTH + column] = horizontal(reference, left + column, referenceRow, phaseX, bicubic);
            }
        }
        for (int row = 0; row < height; row++) { // 가로 복원 결과에서 세로 필터를 적용한다.
            for (int column = 0; column < width; column++) { // 복원하고 범위를 제한한 표본을 출력한다.
                int current = row * BLOCK_WIDTH + column;
                target[offset + row * stride + column] = (byte) vertical(current, phaseY, bicubic);
            }
        }
    }

    /** Filters samples along one reference row. / 참조 행의 표본을 가로로 필터링한다.
     * @param source reference plane / 참조 평면
     * @param x base column / 기준 열
     * @param y reference row / 참조 행
     * @param phase fractional displacement / 분수 변위
     * @param bicubic true for the six-tap filter / 6탭 필터 사용 시 true
     * @return clipped sample / 범위를 제한한 표본 */
    private static int horizontal(Plane source, int x, int y, int phase, boolean bicubic) {
        if (phase == 0) {
            return source.get(x, y);
        }
        if (!bicubic) {
            return bilinear(source.get(x, y), source.get(x + 1, y), phase);
        }
        int sum = 0;
        int[] taps = BICUBIC[phase];
        for (int i = 0; i < taps.length; i++) { // 기준 화소 앞 두 칸부터 필터 계수를 적용한다.
            sum += source.get(x + i - 2, y) * taps[i];
        }
        return clip(sum);
    }

    /** Filters the horizontally reconstructed samples down one column. / 가로 복원한 표본을 한 열에서 세로로 필터링한다.
     * @param position first relevant position in the intermediate data / 중간 데이터에서 처음 사용할 위치
     * @param phase fractional displacement / 분수 변위
     * @param bicubic true for the six-tap filter / 6탭 필터 사용 시 true
     * @return clipped sample / 범위를 제한한 표본 */
    private int vertical(int position, int phase, boolean bicubic) {
        if (phase == 0) {
            return intermediate[position];
        }
        if (!bicubic) {
            return bilinear(intermediate[position], intermediate[position + BLOCK_WIDTH], phase);
        }
        int sum = 0;
        int[] taps = BICUBIC[phase];
        for (int i = 0; i < taps.length; i++) { // 가로 복원한 행에 세로 계수를 곱해 합산한다.
            sum += intermediate[position + i * BLOCK_WIDTH] * taps[i];
        }
        return clip(sum);
    }

    /** Applies the two linear weights and rounds to the nearest sample. / 선형 가중치 두 개를 적용하고 표본 단위로 반올림한다.
     * @param first earlier sample / 앞쪽 표본
     * @param second later sample / 뒤쪽 표본
     * @param phase displacement in eighths / 1/8화소 단위 변위
     * @return interpolated sample / 보간 표본 */
    private static int bilinear(int first, int second, int phase) {
        return (first * (8 - phase) + second * phase + 4) >> 3;
    }

    /** Rounds and clips a sum of seven-bit fixed-point filter products. / 7비트 고정소수점 필터 곱의 합을 반올림하고 제한한다.
     * @param sum filter product sum / 필터 곱의 합
     * @return rounded sample from 0 to 255 / 0~255로 반올림한 표본 */
    private static int clip(int sum) {
        return Math.max(0, Math.min(255, (sum + 64) >> 7));
    }
}
