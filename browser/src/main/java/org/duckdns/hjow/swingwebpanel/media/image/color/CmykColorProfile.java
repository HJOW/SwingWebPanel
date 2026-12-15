package org.duckdns.hjow.swingwebpanel.media.image.color;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Converts four-channel ICC lookup profiles to sRGB. / 4채널 ICC 조회 표 프로파일을 sRGB로 변환한다. */
public final class CmykColorProfile {
    /** Conversion from the ICC connection space's adopted white to sRGB. / ICC 연결 공간의 기준 백색점에서 sRGB로의 변환. */
    private static final ColorProfile.XyzTransform TO_RGB = ColorProfile.fromXyz(ColorMath.D50_ICC_XYZ);

    /** Color grid in profile order. / 프로파일 순서로 놓은 색 격자. */
    private final char[] tables;
    /** Number of grid entries along each ink axis. / 잉크 축별 격자 항목 수. */
    private final int[] grid;
    /** Offsets to the next grid sample along each axis. / 각 축을 따라 다음 격자 표본까지의 간격. */
    private final int[] strides;
    /** Four curves mapping device ink to grid coordinates. / 장치 잉크 값을 격자 좌표로 바꾸는 곡선 넷. */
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

    /** Stores the validated ink transform. / 검증한 잉크 변환을 저장한다.
     * @param tables color grid entries / 색 격자 항목
     * @param grid grid points per dimension / 차원별 격자점 수
     * @param input input channel curves / 입력 채널 곡선
     * @param middle middle channel curves or null / 중간 채널 곡선 또는 null
     * @param matrix optional matrix and offsets / 선택 행렬과 오프셋
     * @param output output channel curves / 출력 채널 곡선
     * @param lab true for Lab encoding, false for XYZ / Lab 부호화면 true, XYZ면 false
     * @param legacy true for legacy Lab encoding / 이전 Lab 부호화면 true */
    CmykColorProfile(char[] tables, int[] grid, Transfer[] input, Transfer[] middle, double[] matrix, Transfer[] output, boolean lab,
            boolean legacy) {
        this.tables = tables;
        this.grid = grid;
        this.strides = new int[] { 3 * grid[3] * grid[2] * grid[1], 3 * grid[3] * grid[2], 3 * grid[3], 3 };
        this.input = input;
        this.middle = middle;
        this.matrix = matrix;
        this.output = output;
        this.lab = lab;
        this.legacy = legacy;
    }

    /** Reads a device profile or selects the SWOP TR 003 default recommended in T.832 Annex C.
     * 장치 프로파일을 읽거나 T.832 부속서 C가 권장하는 SWOP TR 003 기본값을 고른다.
     * @param embedded file's ICC profile bytes, or null / 파일의 ICC 프로파일 바이트. 없으면 null.
     * @return CMYK converter, or null if no usable transform can be loaded / CMYK 변환기. 쓸 수 있는 변환이 없으면 null. */
    public static CmykColorProfile forImage(byte[] embedded) {
        CmykColorProfile profile = IccProfile.parseCmyk(embedded);
        return profile == null ? DefaultProfile.PROFILE : profile;
    }

    /** Loads and shares the built-in profile only once it is required. / 내장 프로파일이 처음 필요할 때 읽고 공유한다. */
    private static final class DefaultProfile {
        /** Decoded original SWOP2006 coated grade 3 profile. / 원본 SWOP2006 코팅 등급 3 프로파일의 변환. */
        static final CmykColorProfile PROFILE = load();

        /** Prevents construction of the resource holder. / 리소스 보관 객체의 생성을 막는다. */
        private DefaultProfile() {
        }

        /** Loads the bundled ICC registry profile in its original form. / 배포본의 ICC 등록소 프로파일을 원본 그대로 읽는다.
         * @return parsed transform or null if unavailable / 해석한 변환. 사용할 수 없으면 null. */
        private static CmykColorProfile load() {
            InputStream stream = CmykColorProfile.class.getResourceAsStream("SWOP2006_Coated3v2.icc");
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
                return IccProfile.parseCmyk(profile.toByteArray());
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

    /** Converts four unsigned 16-bit ink coverages to opaque sRGB.
     * 부호 없는 16비트 잉크 면적 값 네 개를 불투명한 sRGB로 변환한다.
     * @param ink cyan, magenta, yellow and black packed from the most significant end / 상위 비트부터 시안·마젠타·노랑·검정 순서로 담은 잉크 값
     * @return opaque ARGB pixel / 불투명 ARGB 화소 */
    public int convert(long ink) {
        double cyan = gridPosition(ink, 0);
        double magenta = gridPosition(ink, 1);
        double yellow = gridPosition(ink, 2);
        double black = gridPosition(ink, 3);
        int ci = Math.min(grid[0] - 2, (int) cyan);
        int mi = Math.min(grid[1] - 2, (int) magenta);
        int yi = Math.min(grid[2] - 2, (int) yellow);
        int ki = Math.min(grid[3] - 2, (int) black);
        int start = ci * strides[0] + mi * strides[1] + yi * strides[2] + ki * strides[3];
        double first = channel(start, 0, cyan - ci, magenta - mi, yellow - yi, black - ki);
        double second = channel(start, 1, cyan - ci, magenta - mi, yellow - yi, black - ki);
        double third = channel(start, 2, cyan - ci, magenta - mi, yellow - yi, black - ki);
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

    /** Looks up an input curve and scales it to the color grid. / 입력 곡선을 조회하고 색 격자의 범위에 맞춘다.
     * @param packed packed ink coverages / 포장된 잉크 면적 값
     * @param channel input channel index from zero through three / 0부터 3까지의 입력 채널 번호
     * @return interpolated grid coordinate / 보간한 격자 좌표 */
    private double gridPosition(long packed, int channel) {
        int ink = (int) (packed >>> (48 - channel * 16)) & 65535;
        return evaluate(input[channel], ink / 65535.0) * (grid[channel] - 1);
    }

    /** Interpolates one grid channel. / 격자의 한 출력 채널을 보간한다.
     * @param start first grid corner / 첫 격자 모서리
     * @param component PCS channel number / 연결 공간 채널 번호
     * @param c cyan coordinate fraction / 시안 좌표 소수부
     * @param m magenta coordinate fraction / 마젠타 좌표 소수부
     * @param y yellow coordinate fraction / 노랑 좌표 소수부
     * @param k black coordinate fraction / 검정 좌표 소수부
     * @return normalized grid output / 0~1 사이의 격자 출력 */
    private double channel(int start, int component, double c, double m, double y, double k) {
        double value = 0;
        // 네 축의 인접점 16개를 가중합한다. 검정 축은 프로파일에서 가장 빠르게 움직인다.
        for (int corner = 0; corner < 16; corner++) {
            int index = start + component;
            double weight = (corner & 1) == 0 ? 1 - k : k;
            weight *= (corner & 2) == 0 ? 1 - y : y;
            weight *= (corner & 4) == 0 ? 1 - m : m;
            weight *= (corner & 8) == 0 ? 1 - c : c;
            index += (corner & 1) * strides[3] + ((corner >>> 1) & 1) * strides[2]
                    + ((corner >>> 2) & 1) * strides[1] + (corner >>> 3) * strides[0];
            value += tables[index] * weight;
        }
        return value / 65535;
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
