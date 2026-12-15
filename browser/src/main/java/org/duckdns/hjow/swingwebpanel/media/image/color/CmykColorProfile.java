package org.duckdns.hjow.swingwebpanel.media.image.color;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Converts four-channel ICC lut16Type profiles to sRGB. / 4채널 ICC lut16Type 프로파일을 sRGB로 변환한다. */
public final class CmykColorProfile {
    /** Conversion from the ICC connection space's adopted white to sRGB. / ICC 연결 공간의 기준 백색점에서 sRGB로의 변환. */
    private static final ColorProfile.XyzTransform TO_RGB = ColorProfile.fromXyz(ColorMath.D50_ICC_XYZ);

    /** Input curves, color grid and output curves in profile order. / 프로파일 순서로 놓은 입력 곡선, 색 격자 및 출력 곡선. */
    private final char[] tables;
    /** Number of grid entries along one ink axis. / 잉크 축 하나의 격자 항목 수. */
    private final int grid;
    /** Number of samples in each one-dimensional input curve. / 각 1차원 입력 곡선의 표본 수. */
    private final int inputEntries;
    /** Number of samples in each one-dimensional output curve. / 각 1차원 출력 곡선의 표본 수. */
    private final int outputEntries;
    /** Whether the output is encoded as legacy ICC Lab. / 출력이 이전 ICC Lab 형식인지 여부. */
    private final boolean lab;

    /** Stores the validated ink transform. / 검증한 잉크 변환을 저장한다.
     * @param tables input, grid and output entries / 입력·격자·출력 항목
     * @param grid grid points per dimension / 차원마다의 격자점 수
     * @param inputEntries input table entries per ink / 잉크마다의 입력 표 항목 수
     * @param outputEntries output table entries per PCS channel / 연결 공간 채널마다의 출력 표 항목 수
     * @param lab true for legacy Lab encoding, false for XYZ / 이전 Lab 부호화면 true, XYZ면 false */
    CmykColorProfile(char[] tables, int grid, int inputEntries, int outputEntries, boolean lab) {
        this.tables = tables;
        this.grid = grid;
        this.inputEntries = inputEntries;
        this.outputEntries = outputEntries;
        this.lab = lab;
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
        int ci = Math.min(grid - 2, (int) cyan);
        int mi = Math.min(grid - 2, (int) magenta);
        int yi = Math.min(grid - 2, (int) yellow);
        int ki = Math.min(grid - 2, (int) black);
        int start = 4 * inputEntries + (((ci * grid + mi) * grid + yi) * grid + ki) * 3;
        double first = channel(start, 0, cyan - ci, magenta - mi, yellow - yi, black - ki);
        double second = channel(start, 1, cyan - ci, magenta - mi, yellow - yi, black - ki);
        double third = channel(start, 2, cyan - ci, magenta - mi, yellow - yi, black - ki);
        if (!lab) {
            return TO_RGB.convert(first / 32768, second / 32768, third / 32768);
        }
        // lut16Type Lab의 L* 백색은 FF00이고 a*·b*의 중립은 8000이다.
        double f = (first * 100 / 65280 + 16) / 116;
        double x = labInverse(f + (second / 256 - 128) / 500) * ColorMath.D50_ICC_XYZ[0];
        double y = labInverse(f);
        double z = labInverse(f - (third / 256 - 128) / 200) * ColorMath.D50_ICC_XYZ[2];
        return TO_RGB.convert(x, y, z);
    }

    /** Looks up an input curve and scales it to the color grid. / 입력 곡선을 조회하고 색 격자의 범위에 맞춘다.
     * @param packed packed ink coverages / 포장된 잉크 면적 값
     * @param channel input channel index from zero through three / 0부터 3까지의 입력 채널 번호
     * @return interpolated grid coordinate / 보간한 격자 좌표 */
    private double gridPosition(long packed, int channel) {
        int ink = (int) (packed >>> (48 - channel * 16)) & 65535;
        return curve(channel * inputEntries, inputEntries, ink) * (grid - 1.0) / 65535;
    }

    /** Evaluates a grid channel and its output curve. / 격자의 한 출력 채널과 해당 출력 곡선을 계산한다.
     * @param start first grid corner / 첫 격자 모서리
     * @param component PCS channel number / 연결 공간 채널 번호
     * @param c cyan coordinate fraction / 시안 좌표 소수부
     * @param m magenta coordinate fraction / 마젠타 좌표 소수부
     * @param y yellow coordinate fraction / 노랑 좌표 소수부
     * @param k black coordinate fraction / 검정 좌표 소수부
     * @return encoded connection-space value / 부호화된 연결 공간 값 */
    private double channel(int start, int component, double c, double m, double y, double k) {
        double value = 0;
        int row = grid * 3;
        int layer = grid * row;
        // 네 축의 인접점 16개를 가중합한다. 검정 축은 프로파일에서 가장 빠르게 움직인다.
        for (int corner = 0; corner < 16; corner++) {
            int index = start + component;
            double weight = (corner & 1) == 0 ? 1 - k : k;
            weight *= (corner & 2) == 0 ? 1 - y : y;
            weight *= (corner & 4) == 0 ? 1 - m : m;
            weight *= (corner & 8) == 0 ? 1 - c : c;
            index += (corner & 1) * 3 + ((corner >>> 1) & 1) * row + ((corner >>> 2) & 1) * layer + (corner >>> 3) * layer * grid;
            value += tables[index] * weight;
        }
        int firstOutput = 4 * inputEntries + 3 * grid * grid * grid * grid;
        return curve(firstOutput + component * outputEntries, outputEntries, value);
    }

    /** Interpolates an unsigned 16-bit one-dimensional curve. / 부호 없는 16비트 1차원 곡선을 보간한다.
     * @param start first curve sample offset / 첫 곡선 표본의 위치
     * @param samples number of curve samples / 곡선 경계 표본 수
     * @param input value between zero and 65535 / 0과 65535 사이의 값
     * @return interpolated curve sample / 보간한 곡선 표본 */
    private double curve(int start, int samples, double input) {
        double position = input * (samples - 1) / 65535;
        int index = Math.min(samples - 2, (int) position);
        double left = tables[start + index];
        return left + (tables[start + index + 1] - left) * (position - index);
    }

    /** Evaluates the inverse CIE Lab lightness function. / CIE Lab 밝기 함수를 역으로 계산한다.
     * @param f normalized Lab term / 정규화한 Lab 항
     * @return relative tristimulus value / 상대 삼자극값 */
    private static double labInverse(double f) {
        return f > 6.0 / 29 ? f * f * f : (f - 4.0 / 29) * (108.0 / 841);
    }
}
