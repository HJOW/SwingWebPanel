package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

/** Samples a subsampled JPEG XR chroma plane using T.832 §9.10.3's two-tap reconstruction filter.
 * T.832 9.10.3절의 두 탭 복원 필터로 서브샘플링한 JPEG XR 색차 평면에서 표본을 구한다. */
final class JpegXrChroma {
    /** Prevents construction of the stateless sampling utility. / 상태 없는 표본 처리 객체의 생성을 막는다. */
    private JpegXrChroma() {
    }

    /** Interpolates one chroma value at a luma position, applying the vertical filter first when present.
     * 휘도 위치의 색차 값 하나를 보간하며 세로 필터가 있으면 먼저 적용한다.
     * @param plane coded chroma samples including padding / 부호화 여백을 포함한 색차 표본
     * @param width coded chroma width / 부호화 색차의 가로 표본 수
     * @param x luma x coordinate / 휘도 가로 좌표
     * @param y luma y coordinate / 휘도 세로 좌표
     * @param vertical whether the plane has half the luma height / 평면 높이가 휘도의 절반인지 여부
     * @param sitingX horizontal chroma centering / 가로 색차 중심
     * @param sitingY vertical chroma centering / 세로 색차 중심
     * @return interpolated signed chroma sample / 보간한 부호 있는 색차 표본 */
    static long sample(int[] plane, int width, int x, int y, boolean vertical, int sitingX, int sitingY) {
        int current = x >>> 1;
        int centerWeight = sitingX > 4 ? 2 : sitingX;
        boolean odd = (x & 1) != 0;
        int adjacent = Math.min(width - 1, Math.max(0, current + (odd ? 1 : -1)));
        int weight = odd ? 4 - centerWeight : centerWeight;
        long center = columnSample(plane, width, current, y, vertical, sitingY);
        long neighbour = columnSample(plane, width, adjacent, y, vertical, sitingY);
        return ((8 - weight) * center + weight * neighbour + 4) >> 3;
    }

    /** Returns the chroma sample after optional vertical interpolation, with image edges clamped.
     * 필요하면 세로로 보간하고 영상 경계를 넘지 않도록 하여 색차 표본을 반환한다.
     * @param plane coded chroma samples including padding / 여백을 포함한 부호화 색차 표본
     * @param width coded chroma width / 부호화 색차의 가로 표본 수
     * @param x chroma column index / 색차 열 번호
     * @param y luma row index / 휘도 행 번호
     * @param vertical whether the plane has half the luma height / 평면 높이가 휘도의 절반인지 여부
     * @param siting vertical chroma centering / 세로 색차 중심
     * @return signed chroma sample / 부호 있는 색차 표본 */
    private static long columnSample(int[] plane, int width, int x, int y, boolean vertical, int siting) {
        // 4:2:2의 세로 위치는 휘도와 같아 별도 보간 없이 읽는다.
        if (!vertical) {
            return plane[y * width + x];
        }
        int height = plane.length / width;
        int current = y >>> 1;
        int center = siting > 4 ? 2 : siting;
        boolean odd = (y & 1) != 0;
        int adjacent = Math.min(height - 1, Math.max(0, current + (odd ? 1 : -1)));
        int weight = odd ? 4 - center : center;
        return ((8 - weight) * (long) plane[current * width + x] + weight * (long) plane[adjacent * width + x] + 4) >> 3;
    }
}
