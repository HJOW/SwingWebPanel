package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

// Implicit palette values from libjxl v0.11.1. Copyright (c) the JPEG XL Project Authors.
// See META-INF/LICENSE-libjxl.txt for the BSD license.

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Reconstructs JPEG XL Modular planes from explicit color tables and implicit palette values.
 * <p>
 * 명시 색상표와 암시 팔레트 값으로 JPEG XL Modular 평면을 복원한다.
 */
final class JpegXlPaletteTransform extends JpegXlModularTransform {

    /** Implicit signed RGB delta entries. / 암시적으로 지정하는 부호 있는 RGB 차분 값. */
    private static final short[] DELTAS = {
        0, 0, 0, 4, 4, 4, 11, 0, 0, 0, 0, -13, 0, -12, 0, -10, -10, -10,
        -18, -18, -18, -27, -27, -27, -18, -18, 0, 0, 0, -32, -32, 0, 0, -37, -37, -37,
        0, -32, -32, 24, 24, 45, 50, 50, 50, -45, -24, -24, -24, -45, -45, 0, -24, -24,
        -34, -34, 0, -24, 0, -24, -45, -45, -24, 64, 64, 64, -32, 0, -32, 0, -32, 0,
        -32, 0, 32, -24, -45, -24, 45, 24, 45, 24, -24, -45, -45, -24, 24, 80, 80, 80,
        64, 0, 0, 0, 0, -64, 0, -64, -64, -24, -24, 45, 96, 96, 96, 64, 64, 0,
        45, -24, -24, 34, -34, 0, 112, 112, 112, 24, -45, -45, 45, 45, -24, 0, -32, 32,
        24, -24, 45, 0, 96, 96, 45, -24, 24, 24, -45, -24, -24, -45, 24, 0, -64, 0,
        96, 0, 0, 128, 128, 128, 64, 0, 64, 144, 144, 144, 96, 96, 0, -36, -36, 36,
        45, -24, -45, 45, -45, -24, 0, 0, -96, 0, 128, 128, 0, 96, 0, 45, 24, -45,
        -128, 0, 0, 24, -45, 24, -45, 24, -45, 64, 0, -64, 64, -64, -64, 96, 0, 96,
        45, -45, 24, 24, 45, -45, 64, 64, -64, 128, 128, 0, 0, 0, -128, -24, 45, -45
    };

    /** First original plane to reconstruct. / 복원할 첫 번째 원래 평면. */
    private final int begin;
    /** Number of original planes encoded as one palette index plane. / 팔레트 인덱스 평면 하나로 기록한 원래 평면 수. */
    private final int channels;
    /** Total width of the explicit palette, including its delta entries. / 차분 항목을 포함한 명시 팔레트 전체 너비. */
    private final int colors;
    /** Number of explicit entries interpreted as prediction deltas. / 예측 차분으로 해석하는 명시 항목 수. */
    private final int deltas;
    /** Predictor for delta entries. / 차분 항목의 예측 방식. */
    private final int predictor;
    /** Depth used for implicit colors. / 암시 색상에 사용하는 표본 깊이. */
    private final int depth;

    /** Records the palette dimensions and reconstruction mode. / 팔레트 크기와 복원 방식을 기록한다. */
    JpegXlPaletteTransform(int begin, int channels, int colors, int deltas, int predictor, int depth) {
        this.begin = begin;
        this.channels = channels;
        this.colors = colors;
        this.deltas = deltas;
        this.predictor = predictor;
        this.depth = Math.min(24, depth);
    }

    /** Replaces selected channels with their index plane and prepends a palette plane. / 선택 채널들을 인덱스 평면으로 바꾸고 팔레트 평면을 앞에 넣는다. */
    void prepare(Planes planes) throws MediaException {
        planes.checkRange(begin, channels);
        planes.metadata += begin >= planes.metadata ? 1 : 2 - channels;
        planes.items.subList(begin + 1, begin + channels).clear();
        planes.items.add(0, new Plane(colors, channels, -1, -1));
    }

    /** Restores each indexed channel in the original order. / 각 인덱스화한 채널을 원래 순서로 복원한다. */
    void reverse(Planes planes, int[] parameters) {
        Plane palette = planes.items.remove(0);
        Plane indices = planes.items.remove(begin);
        planes.metadata += begin + 1 >= planes.metadata ? -1 : channels - 2;
        // 색 채널마다 색인 평면을 팔레트 값으로 바꾼 평면을 만들어 끼워 넣는다.
        for (int channel = 0; channel < channels; channel++) {
            Plane restored = new Plane(indices.width, indices.height, indices.horizontal, indices.vertical);
            restored.allocate();
            fill(restored, indices.samples, palette.samples, channel, parameters);
            planes.items.add(begin + channel, restored);
        }
    }

    /** Reconstructs one channel, optionally predicting residual palette entries. / 채널을 복원하며 필요한 경우 잔차 팔레트 값을 예측한다. */
    private void fill(Plane plane, int[] indices, int[] palette, int channel, int[] parameters) {
        JpegXlModularPrediction local = new JpegXlModularPrediction();
        JpegXlWeightedPrediction weighted = predictor == JpegXlModularPrediction.WEIGHTED
                ? new JpegXlWeightedPrediction(plane.width, parameters) : null;
        int[] context = weighted == null ? null : new int[JpegXlModularPrediction.BASE_PROPERTIES];
        boolean singleAbsolute = channels == 1 && deltas == 0 && predictor == 0 && colors > 0;
        int position = 0;
        // 색인을 래스터 순서로 읽어 팔레트 값과 필요한 예측 차분을 적용한다.
        for (int y = 0; y < plane.height; y++) {
            for (int x = 0; x < plane.width; x++) {
                int index = indices[position];
                if (singleAbsolute) {
                    index = Math.max(0, Math.min(colors - 1, index));
                }
                int sample = entry(palette, index, channel);
                if (index < deltas && predictor != 0) {
                    // 차분 항목만 이미 복원한 표본을 바탕으로 잔차를 더한다.
                    local.neighbors(plane.samples, plane.width, x, y);
                    long guess = weighted == null ? 0 : weighted.predict(context, x, y, local.top, local.left,
                            local.topRight, local.topLeft, local.topTop);
                    sample += (int) local.predict(predictor, guess);
                }
                plane.samples[position++] = sample;
                if (weighted != null) {
                    weighted.update(x, y, sample);
                }
            }
        }
    }

    /** Looks up an explicit entry or computes the appropriate implicit component. / 명시 항목을 조회하거나 알맞은 암시 성분을 계산한다. */
    private int entry(int[] palette, int index, int channel) {
        if (index >= 0 && index < colors) {
            return palette[channel * colors + index];
        }
        if (channel >= 3) {
            return 0;
        }
        if (index < 0) {
            int pair = (-(index + 1)) % (1 + 2 * (DELTAS.length / 3 - 1));
            int value = DELTAS[((pair + 1) >> 1) * 3 + channel];
            return ((pair & 1) == 0 ? -value : value) << Math.max(0, depth - 8);
        }
        int implicit = index - colors;
        int scale = (1 << depth) - 1;
        if (implicit < 64) {
            int component = (implicit >> (2 * channel)) & 3;
            return (component * scale >> 2) + (1 << Math.max(0, depth - 3));
        }
        int cube = implicit - 64;
        int divisor = channel == 0 ? 1 : channel == 1 ? 5 : 25;
        return ((cube / divisor) % 5) * scale >> 2;
    }
}
