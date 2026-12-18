package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

// Spline constants checked against libjxl v0.11.1. Copyright (c) the JPEG XL Project Authors.
// See META-INF/LICENSE-libjxl.txt for the BSD license.

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Renders JPEG XL's color and width modulated splines into source-color planes.
 * <p>
 * 색과 폭이 변하는 JPEG XL 스플라인을 원본 색 평면에 그린다.
 */
final class JpegXlSplines {
    /** Six entropy contexts in bitstream order. / 코드스트림 순서의 엔트로피 문맥 여섯 개. */
    private static final int QUANT = 0, START = 1, COUNT = 2, POINTS = 3, DELTA = 4, DCT = 5;
    /** Limits the decoded control points of a frame. / 프레임별로 복호하는 제어점의 수를 제한한다. */
    private static final int MAX_POINTS = 1 << 20, MAX_POSITION = 1 << 23;
    /** Catmull-Rom subdivisions between adjacent authored points. / 서로 이웃한 제어점 사이의 Catmull-Rom 분할 수. */
    private static final int INTERVALS = 16;
    /** Inverse quantization weights for X, Y, B and sigma. / X·Y·B 및 시그마의 역양자화 가중치. */
    private static final double[] WEIGHT = {0.0042, 0.075, 0.07, 0.3333};
    /** Ordered splines of the current frame. / 현재 프레임의 순서 있는 스플라인 목록. */
    private final Spline[] splines;
    /** Inverse quantization scale. / 역양자화 배율. */
    private final double quant;

    /** Decodes starting points, second differences and four sets of 32 coefficients. / 시작점과 2차 차분, 그리고 32계수 묶음 네 개를 복호한다. */
    JpegXlSplines(JpegXlBits bits, int width, int height) throws MediaException {
        JpegXlEntropy entropy = JpegXlEntropy.read(bits, 6, 0);
        int limit = (int) Math.min(MAX_POINTS, (long) width * height / 2);
        long count = entropy.value(COUNT) + 1;
        if (count > limit) {
            throw JpegXlFrameHeader.invalid("too many JPEG XL splines");
        }
        splines = new Spline[(int) count];
        int x = 0, y = 0;
        // 스플라인의 시작점을 직전 시작점과의 차이로 복원한다.
        for (int i = 0; i < splines.length; i++) {
            long sx = entropy.value(START), sy = entropy.value(START);
            x = position(i == 0 ? sx : x + signed(sx));
            y = position(i == 0 ? sy : y + signed(sy));
            splines[i] = new Spline(x, y);
        }
        long adjustment = signed(entropy.value(QUANT));
        quant = adjustment >= 0 ? 1 / (1 + 0.125 * adjustment) : 1 - 0.125 * adjustment;
        int used = splines.length;
        // 스플라인마다 제어점과 DCT 계수를 읽으며 제어점 총수를 제한한다.
        for (Spline spline : splines) {
            long more = entropy.value(POINTS);
            if (more > limit - used) {
                throw JpegXlFrameHeader.invalid("too many JPEG XL spline control points");
            }
            used += (int) more;
            spline.read(entropy, (int) more);
        }
        entropy.finish();
    }

    /** Draws each spline in file order using the frame's luma correlations. / 프레임 휘도 상관을 적용해 각 스플라인을 파일 순서대로 그린다. */
    void apply(float[][] result, int width, int height, float fromYToX, float fromYToB) throws MediaException {
        long budget = Math.min(1L << 30, 128L * width * height + (1 << 24));
        // 스플라인을 차례로 그리며 남은 작업 예산을 넘겨준다.
        for (Spline spline : splines) {
            budget = spline.draw(result, width, height, fromYToX, fromYToB, quant, budget);
        }
    }

    /** Holds reconstructed control points and quantized frequency components. / 복원한 제어점과 양자화 주파수 성분을 보관한다. */
    private static final class Spline {
        /** Starting coordinate in the encoded frame. / 부호화 프레임에서의 시작 좌표. */
        private final int startX, startY;
        /** Positions of the authored control points, after accumulating differences. / 차분을 누적한 작성 제어점의 위치. */
        private Point[] points;
        /** Signed color and thickness frequency coefficients. / 부호 있는 색과 두께의 주파수 계수. */
        private final int[][] coefficients = new int[4][32];

        /** Stores the first control point before its differences are read. / 차분을 읽기 전에 첫 제어점을 보관한다. */
        Spline(int x, int y) {
            startX = x;
            startY = y;
        }

        /** Expands signed second differences and reads all frequency values. / 부호 있는 2차 차분을 펼치고 전체 주파수 값을 읽는다. */
        void read(JpegXlEntropy entropy, int more) throws MediaException {
            points = new Point[more + 1];
            points[0] = new Point(startX, startY);
            int x = startX, y = startY, dx = 0, dy = 0;
            // 이중 차분으로 부호화된 제어점 좌표를 누적해 복원한다.
            for (int i = 1; i < points.length; i++) {
                dx = position(dx + signed(entropy.value(DELTA)));
                dy = position(dy + signed(entropy.value(DELTA)));
                if (dx == 0 && dy == 0) {
                    throw JpegXlFrameHeader.invalid("identical consecutive JPEG XL spline points");
                }
                x = position(x + (long) dx);
                y = position(y + (long) dy);
                points[i] = new Point(x, y);
            }
            // 세 색 성분과 굵기의 DCT 계수를 차례로 읽는다.
            for (int[] channel : coefficients) {
                for (int i = 0; i < channel.length; i++) {
                    long encoded = signed(entropy.value(DCT));
                    if (encoded == Integer.MIN_VALUE) {
                        throw JpegXlFrameHeader.invalid("invalid JPEG XL spline coefficient");
                    }
                    channel[i] = (int) encoded;
                }
            }
        }

        /** Rasterizes equal arc-length samples of this curve and accounts for their work. / 곡선을 호 길이 기준 등간격으로 그리며 작업량을 계산한다. */
        long draw(float[][] output, int width, int height, float fromYToX, float fromYToB, double quant, long budget)
                throws MediaException {
            Point[] curve = interpolate(points, budget);
            double length = 0;
            // 보간 곡선의 선분 길이를 더해 전체 호 길이를 구한다.
            for (int i = 1; i < curve.length; i++) {
                length += curve[i - 1].distance(curve[i]);
            }
            if (length == 0) {
                return budget;
            }
            if (length > Math.min(1L << 22, budget)) {
                throw new MediaException(MediaException.Kind.TOO_LARGE, "JPEG XL spline arc length exceeds limit");
            }
            double[][] frequency = dequantize(quant, fromYToX, fromYToB);
            int step = 0;
            double before = 0;
            // 곡선의 선분을 따라가며 등간격 위치에 점을 찍는다.
            for (int i = 1; i < curve.length; i++) {
                Point left = curve[i - 1], right = curve[i];
                double segment = left.distance(right);
                if (segment == 0) {
                    continue;
                }
                // 현재 선분 안에 놓이는 표본 위치를 모두 그린다.
                while (step <= before + segment) {
                    if (Thread.currentThread().isInterrupted()) {
                        throw new MediaException(MediaException.Kind.CANCELLED, "JPEG XL spline rendering cancelled");
                    }
                    Point center = left.toward(right, (step - before) / segment);
                    budget = drawSegment(output, width, height, center, (31 * step) / length, 1, frequency, budget - 1);
                    step++;
                }
                before += segment;
            }
            double tail = length - (step - 1);
            return tail <= 0 ? budget : drawSegment(output, width, height, curve[curve.length - 1], 31, tail, frequency, budget - 1);
        }

        /** Scales the four inverse DCTs and restores correlated X and B. / 네 역 DCT의 배율과 상관된 X 및 B를 복원한다. */
        private double[][] dequantize(double quant, double fromYToX, double fromYToB) {
            double[][] result = new double[4][32];
            // 색 성분과 굵기 계수에 채널 가중치와 양자화 배율을 적용한다.
            for (int c = 0; c < result.length; c++) {
                for (int i = 0; i < result[c].length; i++) {
                    result[c][i] = coefficients[c][i] * WEIGHT[c] * quant * (i == 0 ? 1 : Math.sqrt(2));
                }
            }
            // Y 계수의 상관 비율만큼을 X와 B 계수에 더한다.
            for (int i = 0; i < result[0].length; i++) {
                result[0][i] += fromYToX * result[1][i];
                result[2][i] += fromYToB * result[1][i];
            }
            return result;
        }
    }

    /** Represents a position within the spline or its interpolated curve. / 스플라인이나 보간 곡선의 좌표를 나타낸다. */
    private static final class Point {
        /** Horizontal and vertical position. / 수평 및 수직 위치. */
        final double x, y;

        /** Creates a point at the provided coordinates. / 지정한 좌표의 점을 만든다. */
        Point(double x, double y) {
            this.x = x;
            this.y = y;
        }

        /** Returns the Euclidean distance to another point. / 다른 점까지의 유클리드 거리를 반환한다. */
        double distance(Point other) {
            return Math.hypot(other.x - x, other.y - y);
        }

        /** Interpolates toward another point with an unrestricted ratio. / 비율을 제한하지 않고 다른 점으로 보간한다. */
        Point toward(Point other, double ratio) {
            return new Point(x + ratio * (other.x - x), y + ratio * (other.y - y));
        }
    }

    /** Samples a centripetal Catmull-Rom curve with reflected endpoint tangents. / 양끝 접선을 반사해 구심 Catmull-Rom 곡선을 표본화한다. */
    private static Point[] interpolate(Point[] points, long budget) throws MediaException {
        int count = (points.length - 1) * INTERVALS + 1;
        if (count > Math.min(1 << 22, budget)) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "JPEG XL spline subdivision limit exceeded");
        }
        Point[] curve = new Point[count];
        int at = 0;
        // 인접한 제어점 쌍마다 양옆 점을 사용해 곡선 구간을 만든다.
        for (int i = 0; i + 1 < points.length; i++) {
            Point a = points[i], b = points[i + 1];
            Point previous = i == 0 ? a.toward(b, -1) : points[i - 1];
            Point following = i + 2 == points.length ? b.toward(a, -1) : points[i + 2];
            double d0 = Math.sqrt(previous.distance(a)), d1 = Math.sqrt(a.distance(b)), d2 = Math.sqrt(b.distance(following));
            curve[at++] = a;
            // 구간 안쪽의 매개변수 위치를 계층적 선형 보간으로 표본화한다.
            for (int j = 1; j < INTERVALS; j++) {
                double t = j * d1 / INTERVALS;
                Point p = previous.toward(a, (d0 + t) / d0), q = a.toward(b, t / d1), r = b.toward(following, (t - d1) / d2);
                Point left = p.toward(q, (d0 + t) / (d0 + d1)), right = q.toward(r, t / (d1 + d2));
                curve[at++] = left.toward(right, t / d1);
            }
        }
        curve[at] = points[points.length - 1];
        return curve;
    }

    /** Accumulates the finite Gaussian contribution of one equally spaced sample. / 등간격 표본 하나의 유한 가우스 기여분을 누적한다. */
    private static long drawSegment(float[][] output, int width, int height, Point center, double progress, double intensity,
            double[][] frequency, long budget) throws MediaException {
        double[] color = {continuous(frequency[0], progress), continuous(frequency[1], progress), continuous(frequency[2], progress)};
        double sigma = continuous(frequency[3], progress);
        if (sigma == 0 || intensity == 0) {
            return budget;
        }
        double maximum = Math.max(0.01, Math.max(Math.abs(color[0]), Math.max(Math.abs(color[1]), Math.abs(color[2]))) * intensity);
        double radius = Math.abs(sigma) * Math.sqrt(2 * Math.log(maximum * 1000));
        int x0 = (int) Math.max(0, Math.round(center.x - radius)), x1 = 1 + (int) Math.min(width - 1, Math.round(center.x + radius));
        int y0 = (int) Math.max(0, Math.round(center.y - radius)), y1 = 1 + (int) Math.min(height - 1, Math.round(center.y + radius));
        budget -= (long) Math.max(0, x1 - x0) * Math.max(0, y1 - y0);
        if (budget < 0) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "JPEG XL spline rendering budget exceeded");
        }
        double diagonal = Math.sqrt(0.125);
        // 표본점의 영향 범위에 있는 화소에 가우스 분포의 가중치를 구한다.
        for (int y = y0; y < y1; y++) {
            double dy = y - center.y;
            // 행 안의 화소마다 중심까지 거리에 따라 기여분을 더한다.
            for (int x = x0; x < x1; x++) {
                double dx = x - center.x;
                double half = 0.5 * Math.sqrt(dx * dx + dy * dy);
                double shape = erf((half + diagonal) / sigma) - erf((half - diagonal) / sigma);
                double weight = 0.25 * intensity * sigma * shape * shape;
                int index = y * width + x;
                // 가중치를 곱한 스플라인 색을 세 평면에 더한다.
                for (int c = 0; c < 3; c++) {
                    output[c][index] += (float) (weight * color[c]);
                }
            }
        }
        return budget;
    }

    /** Evaluates scaled inverse DCT-III at a continuous position. / 연속 위치에서 배율을 적용한 역 DCT-III를 계산한다. */
    private static double continuous(double[] coefficients, double at) {
        double result = coefficients[0], angle = Math.PI * (at + 0.5) / 32;
        // 고정된 DCT 계수의 코사인 항을 더해 임의 위치의 값을 구한다.
        for (int i = 1; i < coefficients.length; i++) {
            result += coefficients[i] * Math.cos(i * angle);
        }
        return result;
    }

    /** Evaluates the error function with an absolute accuracy of about 1.5 × 10⁻⁷. / 약 1.5 × 10⁻⁷의 절대 정확도로 오차 함수를 계산한다. */
    private static double erf(double value) {
        double x = Math.abs(value);
        double t = 1 / (1 + 0.3275911 * x);
        double tail = (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t;
        return Math.copySign(1 - tail * Math.exp(-x * x), value);
    }

    /** Bounds the signed coordinates and their first differences. / 부호 있는 좌표와 1차 차분의 범위를 검사한다. */
    private static int position(long value) throws MediaException {
        if (value <= -MAX_POSITION || value >= MAX_POSITION) {
            throw JpegXlFrameHeader.invalid("JPEG XL spline coordinate exceeds limit");
        }
        return (int) value;
    }

    /** Decodes a low-bit sign code. / 최하위 비트에 들어 있는 부호를 해석한다. */
    private static long signed(long value) {
        return (value >>> 1) ^ -(value & 1);
    }
}
