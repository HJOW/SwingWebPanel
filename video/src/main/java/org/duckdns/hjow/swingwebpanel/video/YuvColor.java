package org.duckdns.hjow.swingwebpanel.video;

/** Converts SDR Y′CbCr samples into display RGB. / SDR Y′CbCr 표본을 표시 RGB로 변환한다. */
public final class YuvColor {
    /** Red coefficient of the selected color matrix. / 선택 색 행렬의 적색 계수. */
    private final double kr;
    /** Green coefficient of the selected color matrix. / 선택 색 행렬의 녹색 계수. */
    private final double kg;
    /** Blue coefficient of the selected color matrix. / 선택 색 행렬의 청색 계수. */
    private final double kb;
    /** Scale from a coded luma sample to an RGB channel range. / 코딩 휘도 표본을 RGB 채널 범위로 바꾸는 배율. */
    private final double lumaScale;
    /** Scale from a coded chroma sample to an RGB channel range. / 코딩 색차 표본을 RGB 채널 범위로 바꾸는 배율. */
    private final double chromaScale;
    /** Luma offset of the coded range. / 코딩 범위의 휘도 오프셋. */
    private final int lumaOffset;
    /** Chroma midpoint of the coded depth. / 코딩 비트 깊이의 색차 중앙값. */
    private final int chromaOffset;

    /** Creates a conversion for one declared sample format. / 선언된 표본 형식 하나의 변환을 만든다.
     * @param depth coded sample depth / 코딩 표본의 비트 깊이
     * @param rec709 true for BT.709, false for BT.601 / BT.709이면 true, BT.601이면 false
     * @param fullRange whether samples use the full coded range / 표본이 전체 코딩 범위를 쓰는지 여부 */
    public YuvColor(int depth, boolean rec709, boolean fullRange) {
        kr = rec709 ? 0.2126 : 0.299;
        kb = rec709 ? 0.0722 : 0.114;
        kg = 1 - kr - kb;
        int shift = depth - 8;
        int fullScale = (1 << depth) - 1;
        chromaScale = 255.0 / (fullRange ? fullScale : 224 << shift);
        lumaScale = 255.0 / (fullRange ? fullScale : 219 << shift);
        lumaOffset = fullRange ? 0 : 16 << shift;
        chromaOffset = 128 << shift;
    }

    /** Converts one Y′CbCr triplet to packed display RGB. / Y′CbCr 표본 세 개를 표시 RGB 하나로 바꾼다.
     * @param y coded luma / 코딩 휘도
     * @param u coded blue difference / 코딩 청색 색차
     * @param v coded red difference / 코딩 적색 색차
     * @return packed 0xRRGGBB value / 0xRRGGBB 형식 값 */
    public int rgb(int y, int u, int v) {
        double yy = (y - lumaOffset) * lumaScale;
        double cb = (u - chromaOffset) * chromaScale;
        double cr = (v - chromaOffset) * chromaScale;
        double red = yy + 2 * (1 - kr) * cr;
        double blue = yy + 2 * (1 - kb) * cb;
        double green = (yy - kr * red - kb * blue) / kg;
        return (channel(red) << 16) | (channel(green) << 8) | channel(blue);
    }

    /** Rounds and clips a converted display channel. / 변환한 표시 채널을 반올림한 뒤 범위를 제한한다.
     * @param sample converted channel sample / 변환한 채널 표본
     * @return unsigned 8-bit sample / 부호 없는 8비트 표본 */
    private static int channel(double sample) {
        return Math.max(0, Math.min(255, (int) Math.round(sample)));
    }
}
