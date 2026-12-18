package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Reconstructs color planes from inverse-quantized VarDCT blocks.
 * <p>
 * 역양자화한 VarDCT 블록으로 색 평면을 복원한다.
 */
final class JpegXlVarDctSpatial implements JpegXlVarDctAc.BlockSink {
    /** Bias for the first nonzero coefficient level and larger levels. / 처음 0이 아닌 계수 단계와 그보다 큰 단계의 바이어스. */
    private static final float[] DEFAULT_BIAS = {1f - 0.054650073f, 1f - 0.070054499f, 1f - 0.049935103f, 0.145f};
    /** Separable cosine basis, indexed by the base-two logarithm of the side. / 한 변 길이의 밑이 2인 로그로 찾는 분리 코사인 기저. */
    private static final float[][] BASIS = basis();
    /** Frame DC samples and AC context metadata. / 프레임 DC 표본 및 AC 문맥 메타데이터. */
    private final JpegXlVarDctGroups data;
    /** AC dequantization step matrices. / AC 역양자화 간격 행렬. */
    private final JpegXlVarDctMatrices matrices;
    /** Signed XYB adjustment biases. / 부호 있는 XYB 보정 바이어스. */
    private final float[] bias;
    /** Global step multiplier for the X and B components. / X와 B 성분의 전역 간격 배율. */
    private final float scaleX, scaleB;
    /** Sample row stride at each component's native resolution. / 각 성분의 원래 해상도에 맞는 표본 행 간격. */
    final int[] strides = new int[3];
    /** Output samples in X, Y, B order with sample padding. / 표본 패딩을 포함한 X·Y·B 순서 출력 표본. */
    final float[][] planes = new float[3][];

    /** Creates an AC coefficient sink and its padded color planes. / AC 계수를 받아 패딩이 있는 색 평면을 복원할 객체를 만든다. */
    JpegXlVarDctSpatial(JpegXlVarDctGroups data, JpegXlVarDctAc ac, JpegXlFrameHeader frame, JpegXlTransformData transform,
            DecodeLimits limits) throws MediaException {
        this.data = data;
        matrices = new JpegXlVarDctMatrices(ac.quantization);
        bias = new float[4];
        System.arraycopy(transform.opsin == null ? DEFAULT_BIAS : transform.opsin, transform.opsin == null ? 0 : 12, bias, 0, bias.length);
        scaleX = (float) Math.pow(0.8, frame.xQuant - 2);
        scaleB = (float) Math.pow(0.8, frame.bQuant - 2);
        long total = 0;
        // 부표본화를 반영한 성분별 평면 크기를 계산하고 총 표본 수를 제한한다.
        for (int channel = 0; channel < 3; channel++) {
            int width = data.layout.blocksX * 8 >> data.horizontal[channel];
            int height = data.layout.blocksY * 8 >> data.vertical[channel];
            long samples = (long) width * height;
            total += samples;
            if (samples > Integer.MAX_VALUE || total > limits.getMaxTotalPixels()) {
                throw new MediaException(MediaException.Kind.TOO_LARGE, "JPEG XL VarDCT plane exceeds the array limit");
            }
            strides[channel] = width;
        }
        for (int channel = 0; channel < 3; channel++) { // 패딩을 포함한 총 표본 수를 확인한 뒤에만 할당한다.
            int height = data.layout.blocksY * 8 >> data.vertical[channel];
            int width = strides[channel];
            planes[channel] = new float[width * height];
        }
    }

    /** Applies the per-block luma correlation and reconstructs each present component. / 블록별 휘도 상관을 적용하고 존재하는 성분을 복원한다. */
    public void block(int x, int y, int strategy, int[][] coefficients) throws MediaException {
        int columns = JpegXlVarDctGroups.STRATEGY_WIDTH[strategy], rows = JpegXlVarDctGroups.STRATEGY_HEIGHT[strategy];
        int position = y * data.layout.blocksX + x;
        int tile = (y / 8) * data.chromaWidth + x / 8;
        float scale = 65536f / data.global.scale / data.acQuant[position];
        float ratioX = data.global.baseX + data.xCorrelation[tile] / (float) data.global.colorFactor;
        float ratioB = data.global.baseB + data.bCorrelation[tile] / (float) data.global.colorFactor;
        float[][] steps = matrices.steps(strategy);
        float[] luma = dequantize(coefficients[1], steps[1], scale, 1);
        for (int channel = 0; channel < 3; channel++) {
            if (coefficients[channel] == null) {
                continue; // 부표본화한 색차 성분은 대응하는 블록 위치에서만 복원한다.
            }
            float[] values = channel == 1 ? luma
                    : dequantize(coefficients[channel], steps[channel], scale * (channel == 0 ? scaleX : scaleB), channel);
            if (channel != 1 && luma != null) {
                float ratio = channel == 0 ? ratioX : ratioB;
                // Y 계수에 상관 비율을 곱해 색차 계수에 더한다.
                for (int k = 0; k < values.length; k++) {
                    values[k] += ratio * luma[k];
                }
            }
            lowFrequencies(data.dc[channel], position, data.layout.blocksX, columns, rows, values);
            int start = ((y * 8) >> data.vertical[channel]) * strides[channel] + ((x * 8) >> data.horizontal[channel]);
            inverse(strategy, columns, rows, values, planes[channel], start, strides[channel]);
        }
    }

    /** Converts signed integers to continuous coefficients with the decoded bias. / 복호한 바이어스로 부호 있는 정수를 연속값 계수로 바꾼다. */
    private float[] dequantize(int[] input, float[] steps, float scale, int channel) {
        if (input == null) {
            return null;
        }
        float[] output = new float[input.length];
        // 작은 계수의 치우침을 보정한 뒤 양자화 간격을 곱한다.
        for (int i = 0; i < input.length; i++) {
            int q = input[i];
            float corrected = q >= -1 && q <= 1 ? q * bias[channel] : q - bias[3] / q;
            output[i] = corrected * (scale * steps[i]);
        }
        return output;
    }

    /** Inserts the low-frequency DCT of the DC block averages. / DC 블록 평균값의 저주파 DCT를 삽입한다. */
    private static void lowFrequencies(float[] dc, int position, int stride, int columns, int rows, float[] target) {
        if (columns == 1 && rows == 1) {
            target[0] = dc[position];
            return;
        }
        float[] cx = BASIS[Integer.numberOfTrailingZeros(columns)], cy = BASIS[Integer.numberOfTrailingZeros(rows)];
        int width = 8 * Math.max(columns, rows);
        for (int v = 0; v < rows; v++) {
            for (int u = 0; u < columns; u++) {
                // 저주파 계수가 복원한 8×8 표본의 평균이 DC 평면과 일치하게 조정한다.
                double sum = 0;
                for (int y = 0; y < rows; y++) {
                    // 덮는 블록의 DC 값에 저주파 기저를 곱해 합산한다.
                    for (int x = 0; x < columns; x++) {
                        sum += dc[position + y * stride + x] * cx[u * columns + x] * cy[v * rows + y];
                    }
                }
                int at = rows < columns ? v * width + u : u * width + v;
                target[at] = (float) (sum * lift(u, columns) * lift(v, rows) / (columns * rows));
            }
        }
    }

    /** Compensates for averaging eight neighboring samples of one cosine mode. / 코사인 모드에서 이웃한 표본 여덟 개의 평균 배율을 보상한다. */
    private static double lift(int k, int blocks) {
        double angle = Math.PI * k / (16 * blocks);
        return k == 0 ? 1 : 8 * Math.sin(angle) / Math.sin(angle * 8);
    }

    /** Selects the inverse transform for the block layout. / 블록 배치에 맞는 역변환을 선택한다. */
    private static void inverse(int strategy, int columns, int rows, float[] coefficients, float[] output, int offset, int stride) {
        if (strategy == 1 || strategy == 2 || strategy == 3 || strategy >= 12 && strategy <= 17) {
            JpegXlVarDctSpecial.inverse(strategy, coefficients, output, offset, stride);
        } else {
            idct(coefficients, columns * 8, rows * 8, output, offset, stride);
        }
    }

    /** Inverts the separable cosine transform, observing the coded ordering of its axes. / 부호화 축 순서에 맞춰 분리 코사인 변환을 역으로 계산한다. */
    static void idct(float[] coefficients, int width, int height, float[] output, int offset, int stride) {
        float[] bx = BASIS[Integer.numberOfTrailingZeros(width)], by = BASIS[Integer.numberOfTrailingZeros(height)];
        float[] horizontal = new float[width * height];
        // 분리형 역 DCT의 첫 단계로 가로 방향을 변환한다.
        for (int v = 0; v < height; v++) {
            for (int u = 0; u < width; u++) {
                float value = coefficients[height < width ? v * width + u : u * height + v];
                if (value == 0) {
                    continue; // 0인 주파수 성분의 기여분은 생략한다.
                }
                for (int x = 0; x < width; x++) {
                    horizontal[v * width + x] += value * bx[u * width + x];
                }
            }
        }
        // 중간 결과를 세로 방향으로 변환해 출력에 누적한다.
        for (int v = 0; v < height; v++) {
            for (int y = 0; y < height; y++) {
                float weight = by[v * height + y];
                int to = offset + y * stride;
                // 세로 기저 가중치를 곱한 값을 출력 행의 각 열에 더한다.
                for (int x = 0; x < width; x++) {
                    output[to + x] += horizontal[v * width + x] * weight;
                }
            }
        }
    }

    /** Builds the orthonormal cosine modes scaled so a constant has its mean as DC. / 상수의 평균이 DC가 되도록 정규화한 직교 코사인 모드를 만든다. */
    private static float[][] basis() {
        float[][] result = new float[9][];
        // 1부터 256까지 2의 거듭제곱 크기의 DCT 기저 표를 만든다.
        for (int order = 0; order < result.length; order++) {
            int size = 1 << order;
            float[] values = new float[size * size];
            // 주파수와 위치 조합마다 코사인 기저값을 계산한다.
            for (int u = 0; u < size; u++) {
                for (int x = 0; x < size; x++) {
                    values[u * size + x] = u == 0 ? 1 : (float) (Math.sqrt(2) * Math.cos(Math.PI * u * (x + 0.5) / size));
                }
            }
            result[order] = values;
        }
        return result;
    }
}
