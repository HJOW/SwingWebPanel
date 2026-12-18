package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

// Loop filter defaults from libjxl v0.11.1. Copyright (c) the JPEG XL Project Authors.
// See META-INF/LICENSE-libjxl.txt for the BSD license.

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Upsamples subsampled chroma and applies the JPEG XL loop filters before color conversion.
 * <p>
 * 색 변환 전에 부표본화된 색차를 확대하고 JPEG XL 루프 필터를 적용한다.
 */
final class JpegXlPostfilter {
    /** Fixed Gaborish weights of axial and diagonal neighbors. / Gaborish의 축과 대각선 이웃 고정 가중치. */
    private static final float GAB_SIDE = 1.1f * 0.104699568f, GAB_CORNER = 1.1f * 0.055680538f;
    /** Default EPF component weights. / 기본 EPF 성분 가중치. */
    private static final float[] CHANNEL_WEIGHT = {40, 5, 3.5f};
    /** Format constant and threshold for the signed inverse range. / 부호가 있는 역 범위의 형식 상수와 기준값. */
    private static final float INVERSE_NUMERATOR = -1.1715728752538099f, MIN_INVERSE_SIGMA = INVERSE_NUMERATOR / 0.3f;
    /** Four adjacent axial offsets, followed by the remaining radius-two diamond. / 축 방향 바로 옆 네 위치와 거리 2의 나머지 마름모 위치. */
    private static final int[] DX = {0, -1, 1, 0, 0, -1, 1, -2, 2, -1, 1, 0};
    /** Vertical coordinates of the same offsets. / 같은 위치의 수직 좌표. */
    private static final int[] DY = {-1, 0, 0, 1, -2, -1, -1, 0, 0, 1, 1, 2};

    /** Keeps the filter functions independent of presentation state. / 필터 함수를 표현 상태와 독립적으로 사용한다. */
    private JpegXlPostfilter() {
    }

    /** Restores a chroma plane to the padded luma resolution. / 색차 평면을 패딩된 휘도 해상도로 복원한다. */
    static float[] chroma(float[] input, int width, int height, int horizontal, int vertical) {
        if ((horizontal | vertical) == 0) {
            return input;
        }
        int stride = JpegXlUpsampling.divideUp(width, 1 << horizontal);
        int rows = JpegXlUpsampling.divideUp(height, 1 << vertical);
        float[] result = new float[width * height];
        // 행마다 가장 가까운 색차 행과 이웃 행을 골라 전체 해상도로 보간한다.
        for (int y = 0; y < height; y++) {
            int center = y >>> vertical;
            int adjacent = vertical == 0 ? center : mirror(center + ((y & 1) == 0 ? -1 : 1), rows);
            int nearRow = center * stride, farRow = adjacent * stride;
            for (int x = 0; x < width; x++) {
                // 각 축에서 중심과 방향에 맞는 이웃을 3 대 1로 섞는다.
                int at = x >>> horizontal;
                int other = horizontal == 0 ? at : mirror(at + ((x & 1) == 0 ? -1 : 1), stride);
                float near = 0.75f * input[nearRow + at] + 0.25f * input[nearRow + other];
                float far = 0.75f * input[farRow + at] + 0.25f * input[farRow + other];
                result[y * width + x] = 0.75f * near + 0.25f * far;
            }
        }
        return result;
    }

    /** Applies Gaborish and the enabled edge-preserving passes, reusing its input planes as needed. / 필요하면 입력 평면을 재사용하며 Gaborish와 활성 경계 보존 패스를 적용한다. */
    static float[][] apply(float[][] pixels, int width, int height, JpegXlLoopFilter filter, JpegXlVarDctGroups blocks)
            throws MediaException {
        if (filter.gaborish) {
            pixels = gaborish(pixels, width, height, filter.kernels);
        }
        if (filter.iterations == 0) {
            return pixels;
        }
        float[] inverse = blocks == null ? null : inverseSigma(filter, blocks);
        float[][] reusable = new float[3][width * height];
        // 반복 횟수에 해당하는 에지 보존 필터 패스를 두 버퍼를 번갈아 쓰며 적용한다.
        for (int pass = filter.iterations == 3 ? 0 : 1; pass <= Math.min(filter.iterations, 2); pass++) {
            edgePass(pixels, reusable, width, height, pass, filter, inverse, blocks == null ? 0 : blocks.layout.blocksX);
            float[][] previous = pixels;
            pixels = reusable;
            reusable = previous;
        }
        return pixels;
    }

    /** Runs one normalized 3×3 convolution on the three source color planes. / 원본 색 평면 세 개에 정규화한 3×3 합성곱을 실행한다. */
    private static float[][] gaborish(float[][] input, int width, int height, float[] kernel) throws MediaException {
        float[][] output = new float[3][width * height];
        // X, Y, B 성분마다 3×3 Gaborish 흐림 보정 필터를 적용한다.
        for (int c = 0; c < 3; c++) {
            float side = kernel == null ? GAB_SIDE : kernel[2 * c];
            float corner = kernel == null ? GAB_CORNER : kernel[2 * c + 1];
            float scale = 1f / (1 + 4 * (side + corner));
            float[] a = input[c], result = output[c];
            // 경계는 거울 반사로 처리하며 상하좌우와 대각 이웃을 가중 합산한다.
            for (int y = 0; y < height; y++) {
                checkInterrupted();
                int row = y * width, top = mirror(y - 1, height) * width, bottom = mirror(y + 1, height) * width;
                // 행의 각 화소를 직접 이웃과 대각 이웃의 가중 평균으로 바꾼다.
                for (int x = 0; x < width; x++) {
                    int left = mirror(x - 1, width), right = mirror(x + 1, width);
                    float neighbors = a[row + left] + a[row + right] + a[top + x] + a[bottom + x];
                    float corners = a[top + left] + a[top + right] + a[bottom + left] + a[bottom + right];
                    result[row + x] = (a[row + x] + side * neighbors + corner * corners) * scale;
                }
            }
        }
        return output;
    }

    /** Derives the first block's quantizer and the per-block sharpness contribution. / 변환 첫 블록의 양자화 값과 각 블록의 선명도 기여분을 계산한다. */
    private static float[] inverseSigma(JpegXlLoopFilter filter, JpegXlVarDctGroups blocks) {
        int width = blocks.layout.blocksX;
        float[] result = new float[blocks.strategy.length];
        float quantMultiplier = filter.sigma == null ? 0.46f : filter.sigma[0];
        float scale = blocks.global.scale / 65536f;
        // 변환의 첫 블록을 찾아 그 양자화 값으로 필터 세기의 역수를 계산한다.
        for (int at = 0; at < result.length; at++) {
            int marker = blocks.strategy[at] & 255;
            if ((marker & 1) == 0) {
                continue; // 큰 변환의 양자화 값은 변환 첫 블록에만 저장된다.
            }
            int variant = marker >>> 1;
            float quant = quantMultiplier / (scale * blocks.acQuant[at] * INVERSE_NUMERATOR);
            // 큰 변환이 덮는 모든 블록에 각자의 선명도를 반영한 값을 채운다.
            for (int dy = 0; dy < JpegXlVarDctGroups.STRATEGY_HEIGHT[variant]; dy++) {
                for (int dx = 0; dx < JpegXlVarDctGroups.STRATEGY_WIDTH[variant]; dx++) {
                    int index = at + dy * width + dx;
                    int level = blocks.sharpness[index] & 255;
                    float sharpness = filter.sharpness == null ? level / 7f : filter.sharpness[level];
                    result[index] = 1f / Math.min(-1e-4f, quant * sharpness);
                }
            }
        }
        return result;
    }

    /** Applies one cross or diamond EPF pass using mirrored edge coordinates. / 반사 경계 좌표로 십자 또는 마름모 EPF 패스를 한 번 적용한다. */
    private static void edgePass(float[][] input, float[][] output, int width, int height, int pass, JpegXlLoopFilter filter,
            float[] inverse, int sigmaWidth) throws MediaException {
        int sigmaOffset = inverse == null ? 0 : 1;
        float[] params = filter.sigma;
        float multiplier = pass == 1 ? 1 : pass == 0 ? params == null ? 0.9f : params[sigmaOffset]
                : params == null ? 6.5f : params[sigmaOffset + 1];
        float border = params == null ? 2f / 3 : params[sigmaOffset + 2];
        float[] channelWeight = filter.weights == null ? CHANNEL_WEIGHT : filter.weights;
        float modular = INVERSE_NUMERATOR / filter.modularSigma;
        // 화소마다 비슷한 이웃에 큰 가중치를 주어 평균한다.
        for (int y = 0; y < height; y++) {
            checkInterrupted();
            boolean rowBorder = ((y + 1) & 7) < 2;
            // 행의 화소별로 필터 세기를 정하고 이웃 가중 평균을 구한다.
            for (int x = 0; x < width; x++) {
                int index = y * width + x;
                float range = inverse == null ? modular : inverse[(y >>> 3) * sigmaWidth + (x >>> 3)];
                float a = input[0][index], b = input[1][index], c = input[2][index];
                float sum = 1;
                if (range >= MIN_INVERSE_SIGMA) {
                    float scaled = range * (1.65f * multiplier) * (rowBorder || ((x + 1) & 7) < 2 ? border : 1);
                    int neighbors = pass == 0 ? DX.length : 4;
                    // 패스에 정해진 이웃 위치를 차례로 검사한다.
                    for (int k = 0; k < neighbors; k++) {
                        int dx = DX[k], dy = DY[k];
                        int sample = mirror(y + dy, height) * width + mirror(x + dx, width);
                        float distance = 0;
                        // 세 성분의 차이를 모아 이웃과의 거리를 구한다.
                        for (int channel = 0; channel < 3; channel++) {
                            float[] plane = input[channel];
                            float difference = Math.abs(plane[index] - plane[sample]);
                            if (pass != 2) {
                                // 앞선 두 패스는 두 3×3 십자 이웃의 성분별 차이를 함께 반영한다.
                                for (int j = 0; j < 4; j++) {
                                    int xx = x + DX[j], yy = y + DY[j];
                                    int start = mirror(yy, height) * width + mirror(xx, width);
                                    int end = mirror(yy + dy, height) * width + mirror(xx + dx, width);
                                    difference += Math.abs(plane[start] - plane[end]);
                                }
                            }
                            distance += channelWeight[channel] * difference;
                        }
                        float weight = Math.max(0, 1 + distance * scaled);
                        a += weight * input[0][sample];
                        b += weight * input[1][sample];
                        c += weight * input[2][sample];
                        sum += weight;
                    }
                }
                output[0][index] = a / sum;
                output[1][index] = b / sum;
                output[2][index] = c / sum;
            }
        }
    }

    /** Reflects an out-of-bounds coordinate about the nearest outer pixel edge. / 범위를 벗어난 좌표를 가장 가까운 외곽 화소 경계에 대해 반사한다. */
    static int mirror(int index, int size) {
        // 범위를 벗어난 좌표를 안으로 들어올 때까지 거울 반사한다.
        while (index < 0 || index >= size) {
            index = index < 0 ? -1 - index : 2 * size - 1 - index;
        }
        return index;
    }

    /** Releases a cancelled frame between rows. / 행 사이에서 취소된 프레임의 처리를 중단한다. */
    private static void checkInterrupted() throws MediaException {
        if (Thread.currentThread().isInterrupted()) {
            throw new MediaException(MediaException.Kind.CANCELLED, "JPEG XL postfilter cancelled");
        }
    }
}
