package org.duckdns.hjow.swingwebpanel.media.image.color;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Converts ICC lookup profiles with up to eight device channels to sRGB. / 최대 8장치 채널 ICC 조회 표를 sRGB로 변환한다. */
public final class IccLookupProfile {
    /** Conversion from the ICC connection space's adopted white to sRGB. / ICC 연결 공간의 기준 백색점에서 sRGB로의 변환. */
    private static final ColorProfile.XyzTransform TO_RGB = ColorProfile.fromXyz(ColorMath.D50_ICC_XYZ);

    /** Color grid in profile order. / 프로파일 순서로 놓은 색 격자. */
    private final char[] tables;
    /** Number of grid entries along each input axis, or null without a grid. / 입력 축별 격자 항목 수. 격자가 없으면 null. */
    private final int[] grid;
    /** Offsets to the next grid sample along each axis. / 각 축을 따라 다음 격자 표본까지의 간격. */
    private final int[] strides;
    /** Curves mapping device channels to grid coordinates. / 장치 채널을 격자 좌표로 바꾸는 곡선. */
    private final Transfer[] input;
    /** Optional three curves mapping the grid results to matrix inputs. / 격자 결과를 행렬 입력으로 바꾸는 선택 곡선 셋. */
    private final Transfer[] middle;
    /** Optional three-by-three matrix followed by three offsets. / 3×3 행렬과 이어지는 세 오프셋. 없으면 null. */
    private final double[] matrix;
    /** Three curves mapping to the profile connection space. / 프로파일 연결 공간으로 바꾸는 곡선 셋. */
    private final Transfer[] output;
    /** Whether the connection space uses Lab. / 연결 공간이 Lab을 사용하는지 여부. */
    private final boolean lab;
    /** Whether Lab uses the lut16Type legacy encoding. / Lab이 lut16Type의 이전 부호화를 사용하는지 여부. */
    private final boolean legacy;

    /** Stores the validated device transform. / 검증한 장치 변환을 저장한다.
     * @param tables color grid entries / 색 격자 항목
     * @param grid grid points per dimension / 차원별 격자점 수
     * @param input input channel curves / 입력 채널 곡선
     * @param middle middle channel curves or null / 중간 채널 곡선 또는 null
     * @param matrix optional matrix and offsets / 선택 행렬과 오프셋
     * @param output output channel curves / 출력 채널 곡선
     * @param lab true for Lab encoding, false for XYZ / Lab 부호화면 true, XYZ면 false
     * @param legacy true for legacy Lab encoding / 이전 Lab 부호화면 true */
    IccLookupProfile(char[] tables, int[] grid, Transfer[] input, Transfer[] middle, double[] matrix, Transfer[] output, boolean lab,
            boolean legacy) {
        this.tables = tables;
        this.grid = grid;
        this.strides = grid == null ? null : new int[grid.length];
        // ICC 격자의 마지막 입력 축부터 한 칸 이동하는 데 필요한 간격을 구한다.
        if (grid != null) {
            int step = 3;
            // 격자는 XYZ 또는 Lab 채널 세 개를 한 점에 연달아 둔다.
            for (int i = grid.length - 1; i >= 0; i--) {
                strides[i] = step;
                step *= grid[i];
            }
        }
        this.input = input;
        this.middle = middle;
        this.matrix = matrix;
        this.output = output;
        this.lab = lab;
        this.legacy = legacy;
    }

    /** Reads a lookup profile that matches the original device channel count.
     * 원래 장치의 채널 수와 맞는 조회 프로파일을 읽는다.
     * @param embedded file's ICC profile bytes, or null / 파일의 ICC 프로파일 바이트. 없으면 null.
     * @param channels device channels / 장치 채널 수
     * @return conversion or null for another kind of profile / 변환. 다른 종류의 프로파일이면 null. */
    public static IccLookupProfile fromIcc(byte[] embedded, int channels) {
        return IccProfile.parseLookup(embedded, channels);
    }

    /** Returns the SWOP TR 003 default recommended in T.832 Annex C.
     * T.832 부속서 C가 권장하는 SWOP TR 003 기본값을 반환한다.
     * @return default conversion, or null if the resource is missing / 기본 변환. 리소스가 없으면 null. */
    public static IccLookupProfile defaultCmyk() {
        return DefaultProfile.PROFILE;
    }

    /** Creates per-image scratch storage for this immutable profile. / 불변 프로파일에서 영상마다 쓸 작업 공간을 만든다.
     * @return mapper for one image's conversion thread / 한 영상의 변환 스레드가 사용하는 변환기 */
    public Mapper mapper() {
        return new Mapper();
    }

    /** Loads and shares the built-in profile only once it is required. / 내장 프로파일이 처음 필요할 때 읽고 공유한다. */
    private static final class DefaultProfile {
        /** Decoded original SWOP2006 coated grade 3 profile. / 원본 SWOP2006 코팅 등급 3 프로파일의 변환. */
        static final IccLookupProfile PROFILE = load();

        /** Prevents construction of the resource holder. / 리소스 보관 객체의 생성을 막는다. */
        private DefaultProfile() {
        }

        /** Loads the bundled ICC registry profile in its original form. / 배포본의 ICC 등록소 프로파일을 원본 그대로 읽는다.
         * @return parsed transform or null if unavailable / 해석한 변환. 사용할 수 없으면 null. */
        private static IccLookupProfile load() {
            InputStream stream = IccLookupProfile.class.getResourceAsStream("SWOP2006_Coated3v2.icc");
            if (stream == null) {
                return null;
            }
            try {
                ByteArrayOutputStream profile = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int n;
                // 알려진 클래스패스 프로파일을 일정한 크기의 조각으로 읽는다.
                while ((n = stream.read(buffer)) != -1) {
                    profile.write(buffer, 0, n);
                }
                return IccProfile.parseLookup(profile.toByteArray(), 4);
            } catch (IOException failure) {
                return null;
            } finally {
                try {
                    stream.close();
                } catch (IOException failure) {
                    // 이미 해석한 변환에는 읽기 스트림 닫기 실패가 영향을 주지 않는다.
                }
            }
        }
    }

    /** Reuses intermediate coordinates while converting pixels with one profile. / 프로파일 하나로 화소를 변환하며 중간 좌표를 재사용한다. */
    public final class Mapper {
        /** Normalized inputs or fractional grid coordinates, by axis. / 입력 축별 정규화 값 또는 격자 좌표의 소수부. */
        private final double[] values = new double[grid == null ? 3 : grid.length];
        /** Interpolated connection-space channels. / 보간한 연결 공간 채널. */
        private final double[] sum = new double[3];

        /** Shares the enclosing immutable profile. / 바깥의 불변 프로파일을 공유한다. */
        private Mapper() {
        }

        /** Converts packed CMYK inks to a display pixel. / 포장한 CMYK 잉크를 표시 화소로 바꾼다.
         * @param ink unsigned 16-bit inks in high-to-low CMYK order / 상위부터 CMYK 순서의 부호 없는 16비트 잉크 값
         * @param alpha unsigned eight-bit opacity / 부호 없는 8비트 알파
         * @return straight ARGB pixel / 사전 곱셈 없는 ARGB 화소 */
        public int convertInk(long ink, int alpha) {
            // 시안부터 검정까지 각 잉크의 16비트 단어를 추출한다.
            for (int i = 0; i < 4; i++) {
                values[i] = ((ink >>> (48 - i * 16)) & 65535) / 65535.0;
            }
            return convert(alpha);
        }

        /** Converts three RGB channels or the first channel of a gray image. / RGB 세 채널 또는 회색 영상의 첫 채널을 변환한다.
         * @param r encoded red or gray / 부호화한 적색 또는 회색
         * @param g encoded green / 부호화한 녹색
         * @param b encoded blue / 부호화한 청색
         * @param alpha unsigned eight-bit opacity / 부호 없는 8비트 알파
         * @return straight ARGB pixel / 사전 곱셈 없는 ARGB 화소 */
        public int convertRgb(double r, double g, double b, int alpha) {
            values[0] = r;
            if (values.length >= 3) {
                values[1] = g;
                values[2] = b;
            }
            return convert(alpha);
        }

        /** Converts matching device channels in their original order. / 원래 순서에서 대응하는 장치 채널을 변환한다.
         * @param channels original normalized device values / 정규화한 원래 장치 값
         * @param alpha unsigned eight-bit opacity / 부호 없는 8비트 알파
         * @return straight ARGB pixel / 사전 곱셈 없는 ARGB 화소 */
        public int convertDevice(double[] channels, int alpha) {
            System.arraycopy(channels, 0, values, 0, values.length);
            return convert(alpha);
        }

        /** Applies the input-stage curves and completes the color conversion. / 입력 곡선을 적용하고 색 변환을 마무리한다.
         * @param alpha unsigned eight-bit opacity / 부호 없는 8비트 알파
         * @return straight ARGB pixel / 사전 곱셈 없는 ARGB 화소 */
        private int convert(int alpha) {
            int color;
            if (grid == null) {
                color = output(values[0], values[1], values[2]);
            } else {
                int start = 0;
                // 각 축의 아래 격자점과 위쪽 격자점까지 섞을 비율을 계산한다.
                for (int i = 0; i < grid.length; i++) {
                    double position = evaluate(input[i], values[i]) * (grid[i] - 1);
                    int index = Math.min(grid[i] - 2, (int) position);
                    start += index * strides[i];
                    values[i] = position - index;
                }
                sum[0] = sum[1] = sum[2] = 0;
                interpolate(start, 0, 1);
                color = output(sum[0] / 65535, sum[1] / 65535, sum[2] / 65535);
            }
            return alpha << 24 | (color & 0xFFFFFF);
        }

        /** Accumulates each neighboring corner's share of the connection-space triplet.
         * 인접 격자점의 연결 공간 세 성분을 가중합한다.
         * @param offset current grid offset / 현재 격자 오프셋
         * @param axis input axis to interpolate / 보간할 입력 축
         * @param weight accumulated interpolation weight / 누적 보간 가중치 */
        private void interpolate(int offset, int axis, double weight) {
            // 경계에서 기여하지 않는 이웃은 조회하지 않는다.
            if (weight == 0) {
                return;
            }
            if (axis == grid.length) {
                sum[0] += tables[offset] * weight;
                sum[1] += tables[offset + 1] * weight;
                sum[2] += tables[offset + 2] * weight;
            } else {
                double fraction = values[axis];
                interpolate(offset, axis + 1, weight * (1 - fraction));
                interpolate(offset + strides[axis], axis + 1, weight * fraction);
            }
        }
    }

    /** Converts three normalized output channels to sRGB. / 정규화한 출력 채널 세 개를 sRGB로 바꾼다.
     * @param first first output component / 첫 출력 성분
     * @param second second output component / 둘째 출력 성분
     * @param third third output component / 셋째 출력 성분
     * @return opaque sRGB ARGB pixel / 불투명 sRGB ARGB 화소 */
    private int output(double first, double second, double third) {
        // 중간 곡선과 아핀 행렬이 있는 mAB 표에는 B 출력 곡선보다 먼저 적용한다.
        if (matrix != null) {
            double a = evaluate(middle[0], first);
            double b = evaluate(middle[1], second);
            double c = evaluate(middle[2], third);
            first = matrix[0] * a + matrix[1] * b + matrix[2] * c + matrix[9];
            second = matrix[3] * a + matrix[4] * b + matrix[5] * c + matrix[10];
            third = matrix[6] * a + matrix[7] * b + matrix[8] * c + matrix[11];
        }
        first = evaluate(output[0], first);
        second = evaluate(output[1], second);
        third = evaluate(output[2], third);
        if (!lab) {
            return TO_RGB.convert(first * 65535 / 32768, second * 65535 / 32768, third * 65535 / 32768);
        }
        // lut16Type Lab의 L* 백색은 FF00이고 a*·b*의 중립은 8000이다.
        double lScale = legacy ? 65535.0 / 65280 : 1;
        double abScale = legacy ? 65535.0 / 256 : 255;
        double f = (first * lScale * 100 + 16) / 116;
        double x = labInverse(f + (second * abScale - 128) / 500) * ColorMath.D50_ICC_XYZ[0];
        double y = labInverse(f);
        double z = labInverse(f - (third * abScale - 128) / 200) * ColorMath.D50_ICC_XYZ[2];
        return TO_RGB.convert(x, y, z);
    }

    /** Evaluates an ICC curve within the lookup domain. / 조회 영역에서 ICC 곡선을 계산한다.
     * @param curve ICC input, middle or output curve / ICC 입력·중간·출력 곡선
     * @param value curve argument / 곡선 입력값
     * @return normalized curve output / 0~1 사이의 곡선 출력 */
    private static double evaluate(Transfer curve, double value) {
        double output = curve.toLinear(value > 0 ? Math.min(1, value) : 0);
        return output > 0 ? Math.min(1, output) : 0;
    }

    /** Evaluates the inverse CIE Lab lightness function. / CIE Lab 밝기 함수를 역으로 계산한다.
     * @param f normalized Lab term / 정규화한 Lab 항
     * @return relative tristimulus value / 상대 삼자극값 */
    private static double labInverse(double f) {
        return f > 6.0 / 29 ? f * f * f : (f - 4.0 / 29) * (108.0 / 841);
    }
}
