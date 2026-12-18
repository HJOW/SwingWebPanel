package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

// Noise coefficients checked against libjxl v0.11.1. Copyright (c) the JPEG XL Project Authors.
// See META-INF/LICENSE-libjxl.txt for the BSD license.

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Adds deterministic JPEG XL film grain in the source color space.
 * <p>
 * 원본 색 공간에 결정적으로 생성한 JPEG XL 필름 입자를 더한다.
 */
final class JpegXlNoise {
    /** Strength samples on the coded luminance grid. / 부호화 휘도 격자에서의 강도 표본. */
    private final float[] strength = new float[8];

    /** Reads the eight unsigned fixed-point parameters. / 부호 없는 고정 소수점 매개변수 여덟 개를 읽는다. */
    JpegXlNoise(JpegXlBits bits) throws MediaException {
        // 휘도 구간별 잡음 세기 표를 읽는다.
        for (int i = 0; i < strength.length; i++) {
            strength[i] = bits.read(10) / 1024f;
        }
    }

    /** Generates and adds grain with independent deterministic state for each rendering tile. / 렌더링 타일마다 별도의 결정적 상태로 입자를 만들어 더한다. */
    void apply(float[][] planes, int width, int height, int side, int visible, int hidden,
            float fromYToX, float fromYToB) throws MediaException {
        float[][] random = new float[3][width * height];
        // 그룹 크기의 타일마다 좌표로 시드를 정해 세 난수 평면을 채운다.
        for (int y = 0; y < height; y += side) {
            for (int x = 0; x < width; x += side) {
                int rows = Math.min(side, height - y), columns = Math.min(side, width - x);
                Random generator = new Random(visible, hidden, x, y);
                // 같은 생성기 상태를 이어 쓰며 평면을 차례로 채운다.
                for (float[] plane : random) {
                    generator.fill(plane, width, x, y, columns, rows);
                }
            }
        }
        // 난수에서 고주파 성분을 뽑아 화소의 밝기에 따른 세기로 더한다.
        for (int y = 0; y < height; y++) {
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "JPEG XL noise generation cancelled");
            }
            // 각 화소의 적녹 난수를 XYB 평면과 색 상관 값에 반영한다.
            for (int x = 0; x < width; x++) {
                int index = y * width + x;
                float detail = signal(random[2], width, height, x, y);
                float red = (127 * detail + signal(random[0], width, height, x, y)) / 128;
                float green = (127 * detail + signal(random[1], width, height, x, y)) / 128;
                float cx = planes[0][index], cy = planes[1][index];
                red *= 0.22f * strength((cy + cx) * 0.5f);
                green *= 0.22f * strength((cy - cx) * 0.5f);
                float sum = red + green;
                planes[0][index] += red - green + fromYToX * sum;
                planes[1][index] += sum;
                planes[2][index] += fromYToB * sum;
            }
        }
    }

    /** Interpolates the grain strength of one opsin component. / 옵신 성분 하나의 입자 강도를 보간한다. */
    private float strength(float value) {
        float position = Math.max(0, Math.min(7, 6 * value));
        int start = Math.min(6, (int) position);
        return strength[start] + (position - start) * (strength[start + 1] - strength[start]);
    }

    /** Applies the zero-sum 5×5 high-pass noise kernel. / 계수 합이 0인 5×5 고역 통과 입자 커널을 적용한다. */
    private static float signal(float[] values, int width, int height, int x, int y) {
        float sum = 0;
        // 거울 경계를 사용해 주변 5×5 난수의 합을 구한다.
        for (int dy = -2; dy <= 2; dy++) {
            int row = JpegXlPostfilter.mirror(y + dy, height) * width;
            // 같은 행 범위에서 좌우 다섯 표본을 더한다.
            for (int dx = -2; dx <= 2; dx++) {
                sum += values[row + JpegXlPostfilter.mirror(x + dx, width)];
            }
        }
        return 0.16f * sum - 4 * values[y * width + x];
    }

    /** Provides eight seeded xorshift sequences to reproduce the coded tile order. / 부호화 타일 순서에 맞춘 시드 기반 xorshift 수열 여덟 개를 제공한다. */
    private static final class Random {
        /** First state word in each independent generator. / 각 독립 생성기의 첫 번째 상태 워드. */
        private final long[] first = new long[8];
        /** Second state word in each independent generator. / 각 독립 생성기의 두 번째 상태 워드. */
        private final long[] second = new long[8];

        /** Seeds a tile with the visible and hidden frame counters and its coordinates. / 표시·비표시 프레임 계수와 좌표로 타일 시드를 구한다. */
        Random(int visible, int hidden, int x, int y) {
            first[0] = mix(((long) visible << 32) + hidden + 0x9e3779b97f4a7c15L);
            second[0] = mix(((long) x << 32) + y + 0x9e3779b97f4a7c15L);
            // 첫 시드에서 나머지 병렬 생성기의 상태를 연쇄적으로 유도한다.
            for (int i = 1; i < first.length; i++) {
                first[i] = mix(first[i - 1]);
                second[i] = mix(second[i - 1]);
            }
        }

        /** Fills one component and advances past the padded samples in each random batch. / 성분 하나를 채우고 각 난수 묶음의 패딩 표본만큼도 상태를 진행한다. */
        void fill(float[] plane, int width, int x, int y, int columns, int rows) {
            // 타일의 각 행을 16개 표본 묶음으로 채운다.
            for (int dy = 0; dy < rows; dy++) {
                for (int dx = 0; dx < columns; dx += 16) {
                    // 병렬 xorshift128+ 생성기를 한 단계씩 진행해 난수를 만든다.
                    for (int i = 0; i < first.length; i++) {
                        long before = first[i], after = second[i];
                        long bits = before + after;
                        long shifted = before ^ (before << 23);
                        first[i] = after;
                        second[i] = shifted ^ after ^ (shifted >>> 18) ^ (after >>> 5);
                        int column = dx + 2 * i;
                        if (column < columns) {
                            int at = (y + dy) * width + x + column;
                            plane[at] = sample((int) bits);
                            if (column + 1 < columns) {
                                plane[at + 1] = sample((int) (bits >>> 32));
                            }
                        }
                    }
                }
            }
        }

        /** Maps 23 random bits to the uniform float mantissa. / 난수 23비트를 균등한 부동 소수점 가수로 옮긴다. */
        private static float sample(int bits) {
            return Float.intBitsToFloat(0x3f800000 | (bits >>> 9));
        }

        /** Mixes seed bits into an independent 64-bit state. / 시드 비트를 독립적인 64비트 상태로 섞는다. */
        private static long mix(long value) {
            value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
            value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
            return value ^ (value >>> 31);
        }
    }
}
