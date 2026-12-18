package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

// Fixed band parameters from libjxl v0.11.1. Copyright (c) the JPEG XL Project Authors.
// See META-INF/LICENSE-libjxl.txt for the BSD license.

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.jpegxl.JpegXlVarDctQuantization.Encoding;

/**
 * Expands compact VarDCT quantization encodings into dequantization steps.
 * <p>
 * 압축된 VarDCT 양자화 부호를 역양자화 간격으로 펼친다.
 */
final class JpegXlVarDctMatrices {
    /** Quant table index of each transform. / 변환별 양자화 표 인덱스. */
    private static final int[] TABLE = {0, 1, 2, 3, 4, 5, 6, 6, 7, 7, 8, 8, 9, 9, 10, 10, 10, 10, 11, 12, 12, 13, 14, 14, 15, 16, 16};
    /** Library weights of the 8×8 DCT. / 8×8 DCT의 기본 가중치. */
    private static final float[][] DCT8 = {
        {3150, 0, -0.4f, -0.4f, -0.4f, -2}, {560, 0, -0.3f, -0.3f, -0.3f, -0.3f}, {512, -2, -1, 0, -1, -2}
    };
    /** Library weights of the 4×4 sub-transform. / 4×4 하위 변환의 기본 가중치. */
    private static final float[][] DCT4 = {{2200, 0, 0, 0}, {392, 0, 0, 0}, {112, -0.25f, -0.25f, -0.5f}};
    /** Library weights of the 4×8 sub-transform. / 4×8 하위 변환의 기본 가중치. */
    private static final float[][] DCT4X8 = {
        {2198.05056f, -0.962696230f, -0.761942530f, -0.655114067f},
        {764.365525f, -0.926302009f, -0.967522960f, -0.278452909f},
        {527.107574f, -1.45943858f, -1.45008209f, -1.58437225f}
    };
    /** Weights for the remaining DCT16 and DCT32 tables. / 나머지 DCT16 및 DCT32 표의 기본 가중치. */
    private static final float[][][] BANDS = {
        {{8996.87257f, -1.30007774f, -0.494245298f, -0.439093774f, -0.635010183f, -0.901772641f, -1.61620992f},
         {3191.48366f, -0.674245821f, -0.807458135f, -0.449258375f, -0.358654410f, -0.313223891f, -0.376150253f},
         {1157.50408f, -2.05314232f, -1.4f, -0.506871300f, -0.427087306f, -1.48568345f, -4.92091429f}},
        {{15718.4083f, -1.025f, -0.98f, -0.9012f, -0.4f, -0.488193955f, -0.421064f, -0.27f},
         {7305.76368f, -0.804195821f, -0.763303646f, -0.556603800f, -0.497853047f, -0.436995926f, -0.401808665f, -0.273216831f},
         {3803.53174f, -3.06073358f, -2.04132701f, -2.02356502f, -0.549538951f, -0.4f, -0.4f, -0.3f}},
        {{7240.77344f, -0.7f, -0.7f, -0.2f, -0.2f, -0.2f, -0.5f},
         {1448.15469f, -0.5f, -0.5f, -0.5f, -0.2f, -0.2f, -0.2f},
         {506.854141f, -1.4f, -0.2f, -0.5f, -0.5f, -1.5f, -3.6f}},
        {{16283.2495f, -1.78128453f, -1.63090590f, -1.03821790f, -0.85f, -0.7f, -0.9f, -1.23606386f},
         {5089.15751f, -0.320049391f, -0.353628499f, -0.3034f, -0.61f, -0.5f, -0.5f, -0.6f},
         {3397.77603f, -0.321327363f, -0.345076192f, -0.7034f, -0.9f, -1, -1, -1.17546056f}},
        {{13844.9708f, -0.971138f, -0.658f, -0.42026f, -0.22712f, -0.2206f, -0.226f, -0.6f},
         {4798.96408f, -0.611253090f, -0.837707866f, -0.790148621f, -0.269272746f, -0.382727695f, -0.229242227f, -0.207190988f},
         {1807.23695f, -1.2f, -1.2f, -0.7f, -0.7f, -0.7f, -0.4f, -0.5f}}
    };
    /** Radial changes shared by DCT64, DCT128 and DCT256. / DCT64·DCT128·DCT256이 공유하는 반지름 대역 변화량. */
    private static final float[][] LARGE_CHANGES = {
        {-1.025f, -0.78f, -0.65012f, -0.190415741f, -0.208193955f, -0.421064f, -0.327338455f},
        {-0.304195821f, -0.363303646f, -0.356603800f, -0.344307446f, -0.336995926f, -0.301808665f, -0.273216831f},
        {-1.2f, -1.2f, -0.8f, -0.7f, -0.7f, -0.4f, -0.5f}
    };
    /** Base seeds of the square and rectangular large transforms. / 큰 정방형 및 직사각형 변환의 기본 시작 값. */
    private static final double[][] LARGE_SEEDS = {{26629.073922, 9311.323871, 4992.248645}, {23629.073922, 8611.323871, 4492.248645}};
    /** Seed multipliers of the six large tables in wire order. / 코드스트림 순서의 큰 표 여섯 개의 시작 값 배율. */
    private static final double[] LARGE_SCALES = {0.9, 0.65, 1.8, 1.3, 3.6, 2.6};
    /** AFV frequency for each coefficient from the corner transform. / 모서리 변환에서 계수별 AFV 주파수. */
    private static final double[] AFV_FREQ = {0, 0, 0.851777889, 5.377784365, 0, 0, 4.734747904, 5.449245381,
        1.659827027, 4, 7.275749097, 10.423227632, 2.662932286, 7.630657784, 8.962388608, 12.971662026};
    /** Parsed frame encodings. / 읽은 프레임 부호. */
    private final JpegXlVarDctQuantization quantization;
    /** Lazily generated step matrices, indexed by table. / 표 인덱스별로 필요할 때 만드는 간격 행렬. */
    private final float[][][] steps = new float[JpegXlVarDctQuantization.WIDTH.length][][];

    /** Creates a per-frame cache of dequantization steps. / 프레임별 역양자화 간격 캐시를 만든다. */
    JpegXlVarDctMatrices(JpegXlVarDctQuantization quantization) {
        this.quantization = quantization;
    }

    /** Returns dequantization steps in the coefficient order of the given transform. / 주어진 변환 계수 순서에 맞는 역양자화 간격을 반환한다. */
    float[][] steps(int strategy) throws MediaException {
        int table = TABLE[strategy];
        if (steps[table] == null) {
            Encoding custom = quantization.tables[table];
            Encoding value = custom.mode == 0 ? defaults(table) : custom;
            int width = 8 * JpegXlVarDctQuantization.WIDTH[table];
            int height = 8 * JpegXlVarDctQuantization.HEIGHT[table];
            float[][] matrix = new float[3][width * height];
            // 색 성분마다 전송된 원시 행렬을 복사하거나 매개변수로 가중치를 생성한다.
            for (int channel = 0; channel < 3; channel++) {
                if (value.mode == 7) {
                    System.arraycopy(value.raw[channel], 0, matrix[channel], 0, width * height);
                } else {
                    fill(value, channel, width, height, matrix[channel]);
                }
                for (int i = 0; i < matrix[channel].length; i++) {
                    // NaN과 양자화 행렬의 표현 범위 밖에 있는 값도 거부한다.
                    float step = value.mode == 7 ? matrix[channel][i] : 1f / matrix[channel][i];
                    if (!(step > 1e-8f && step <= 1e8f)) {
                        throw JpegXlFrameHeader.invalid("invalid VarDCT dequantization step");
                    }
                    matrix[channel][i] = step;
                }
            }
            steps[table] = matrix;
        }
        return steps[table];
    }

    /** Returns the fixed library parameters for one table. / 표 하나의 고정 기본 매개변수를 반환한다. */
    private static Encoding defaults(int table) {
        switch (table) {
        case 0:
            return new Encoding(6, null, DCT8, null, null);
        case 1:
            return new Encoding(1, new float[][] {{280, 3160, 3160}, {60, 864, 864}, {18, 200, 200}}, null, null, null);
        case 2:
            return new Encoding(2, new float[][] {{3840, 2560, 1280, 640, 480, 300}, {960, 640, 320, 180, 140, 120},
                {640, 320, 128, 64, 32, 16}}, null, null, null);
        case 3:
            return new Encoding(3, new float[][] {{1, 1}, {1, 1}, {1, 1}}, DCT4, null, null);
        case 9:
            return new Encoding(4, new float[][] {{1}, {1}, {1}}, DCT4X8, null, null);
        case 10:
            return new Encoding(5, new float[][] {{3072, 3072, 256, 256, 256, 414, 0, 0, 0},
                {1024, 1024, 50, 50, 50, 58, 0, 0, 0}, {384, 384, 12, 12, 12, 22, -0.25f, -0.25f, -0.25f}},
                DCT4X8, DCT4, null);
        default:
            return new Encoding(6, null, table < 9 ? BANDS[table - 4] : large(table - 11), null, null);
        }
    }

    /** Builds the default parameter set of a large block. / 큰 블록의 기본 매개변수를 만든다. */
    private static float[][] large(int table) {
        float[][] result = new float[3][8];
        // 큰 변환의 성분별 시작 가중치와 대역 변화값을 조립한다.
        for (int channel = 0; channel < 3; channel++) {
            result[channel][0] = (float) (LARGE_SEEDS[table & 1][channel] * LARGE_SCALES[table]);
            System.arraycopy(LARGE_CHANGES[channel], 0, result[channel], 1, 7);
        }
        return result;
    }

    /** Expands one component's encoded weight pattern. / 한 성분의 가중치 부호를 펼친다. */
    private static void fill(Encoding value, int channel, int width, int height, float[] output) throws MediaException {
        float[] parameters = value.parameters == null ? null : value.parameters[channel];
        switch (value.mode) {
        case 1:
        case 2:
            // 8×8 위치를 소수의 매개변수 중 하나에 대응시킨다.
            for (int y = 0; y < 8; y++) {
                for (int x = 0; x < 8; x++) {
                    int index;
                    if (value.mode == 1) {
                        index = x < 2 && y < 2 && x + y != 0 ? x + y : 0;
                    } else {
                        // 단계별로 절반씩 나눈 격자에서 축과 대각선의 가중치가 다르다.
                        int largest = Math.max(x, y);
                        int smallest = Math.min(x, y);
                        index = largest < 2 ? (smallest == 0 ? 0 : 1) : largest < 4 ? (smallest < 2 ? 2 : 3)
                                : (smallest < 4 ? 4 : 5);
                    }
                    output[y * 8 + x] = parameters[index];
                }
            }
            return;
        case 3:
        case 4:
            int subWidth = value.mode == 3 ? 4 : 8;
            float[] sub = radial(value.bands[channel], subWidth, 4);
            // 4×4 또는 4×8 반지름 행렬을 8×8 배치로 펼친다.
            for (int y = 0; y < 8; y++) {
                for (int x = 0; x < 8; x++) {
                    output[y * 8 + x] = sub[(y / 2) * subWidth + x * subWidth / 8];
                }
            }
            output[8] /= parameters[0];
            if (value.mode == 3) {
                output[1] /= parameters[0];
                output[9] /= parameters[1];
            }
            return;
        case 5:
            afv(parameters, value.bands[channel], value.cornerBands[channel], output);
            return;
        default:
            float[] radial = radial(value.bands[channel], width, height);
            System.arraycopy(radial, 0, output, 0, radial.length);
        }
    }

    /** Arranges corner, 4×4 and 4×8 weights in an AFV matrix. / 모서리·4×4·4×8 가중치를 AFV 행렬에 배치한다. */
    private static void afv(float[] parameters, float[] longBands, float[] shortBands, float[] output) throws MediaException {
        double[] bands = cumulative(parameters, 5);
        float[] tall = radial(longBands, 8, 4), square = radial(shortBands, 4, 4);
        // 긴 변환과 4×4 변환의 가중치를 AFV의 행과 열에 교차 배치한다.
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 8; x++) {
                output[(2 * y + 1) * 8 + x] = tall[y * 8 + x];
            }
            // 짝수 행에는 4×4 가중치를 홀수 열부터 놓고 짝수 열은 보간 값으로 채운다.
            for (int x = 0; x < 4; x++) {
                output[(2 * y) * 8 + 2 * x + 1] = square[y * 4 + x];
                if (y >= 2 || x >= 2) {
                    double frequency = (AFV_FREQ[y * 4 + x] - AFV_FREQ[2]) / (AFV_FREQ[15] - AFV_FREQ[2] + 1e-6);
                    output[(2 * y) * 8 + 2 * x] = interpolate(bands, frequency * 3);
                }
            }
        }
        output[0] = 1;
        output[8] = parameters[0];
        output[1] = parameters[1];
        output[16] = parameters[2];
        output[2] = parameters[3];
        output[18] = parameters[4];
    }

    /** Builds a radial weight matrix with geometric interpolation between bands. / 대역 사이를 기하 보간해 반지름 가중치 행렬을 만든다. */
    private static float[] radial(float[] encoded, int width, int height) throws MediaException {
        double[] bands = cumulative(encoded, 0);
        double scale = (bands.length - 1) / (Math.sqrt(2) + 1e-6);
        float[] result = new float[width * height];
        // 각 주파수의 원점 거리를 구해 대역 값을 보간한다.
        for (int y = 0; y < height; y++) {
            double v = y * scale / (height - 1);
            // 행의 열마다 수평·수직 정규 거리를 합친 반지름으로 값을 구한다.
            for (int x = 0; x < width; x++) {
                double u = x * scale / (width - 1);
                result[y * width + x] = interpolate(bands, Math.sqrt(u * u + v * v));
            }
        }
        return result;
    }

    /** Applies each signed band's change to the previous accumulated weight. / 각 부호 있는 대역 변화를 앞서 누적한 가중치에 적용한다. */
    private static double[] cumulative(float[] parameters, int begin) throws MediaException {
        double[] bands = new double[parameters.length - begin];
        bands[0] = parameters[begin];
        // 상대 변화값을 누적 곱해 실제 대역 가중치로 바꾼다.
        for (int i = 1; i < bands.length; i++) {
            float delta = parameters[i + begin];
            bands[i] = bands[i - 1] * (delta >= 0 ? 1 + (double) delta : 1 / (1 - (double) delta));
        }
        // 모든 대역 가중치가 유효 범위의 유한한 값인지 확인한다.
        for (double weight : bands) {
            if (!(weight >= 1e-8 && weight < 1e8)) {
                throw JpegXlFrameHeader.invalid("invalid VarDCT quantization band");
            }
        }
        return bands;
    }

    /** Geometrically interpolates adjacent positive weights. / 이웃한 양수 가중치를 기하 보간한다. */
    private static float interpolate(double[] weights, double position) {
        int first = (int) position;
        double low = weights[first];
        return (float) (weights.length == 1 ? low : low * Math.pow(weights[first + 1] / low, position - first));
    }
}
