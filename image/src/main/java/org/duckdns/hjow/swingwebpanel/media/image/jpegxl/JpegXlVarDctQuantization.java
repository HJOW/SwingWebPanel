package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

// Table dimensions from libjxl v0.11.1. Copyright (c) the JPEG XL Project Authors.
// See META-INF/LICENSE-libjxl.txt for the BSD license.

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.jpegxl.JpegXlModularGroup.Model;
import org.duckdns.hjow.swingwebpanel.media.image.jpegxl.JpegXlModularTransform.Plane;
import org.duckdns.hjow.swingwebpanel.media.image.jpegxl.JpegXlModularTransform.Planes;

/**
 * Holds the AC quantization encodings for each transform family.
 * <p>
 * 변환 분류별 AC 양자화 부호를 보관한다.
 */
final class JpegXlVarDctQuantization {
    /** Table width in blocks after coefficient transposition. / 계수 전치 후 블록 단위 표 너비. */
    static final int[] WIDTH = {1, 1, 1, 1, 2, 4, 2, 4, 4, 1, 1, 8, 8, 16, 16, 32, 32};
    /** Table height in blocks after coefficient transposition. / 계수 전치 후 블록 단위 표 높이. */
    static final int[] HEIGHT = {1, 1, 1, 1, 2, 4, 1, 1, 2, 1, 1, 8, 4, 16, 8, 32, 16};
    /** Smallest usable table seed. / 사용할 수 있는 가장 작은 표 시작 값. */
    private static final float MINIMUM = 1e-8f;
    /** One encoding per table. / 표마다 하나씩 저장하는 부호. */
    final Encoding[] tables = new Encoding[WIDTH.length];

    /** Reads all 17 encodings when the frame overrides the default selector. / 프레임이 기본 선택값을 재정의하면 17개 부호를 모두 읽는다. */
    JpegXlVarDctQuantization(JpegXlBits bits, Model shared, int firstStream, DecodeLimits limits) throws MediaException {
        boolean defaults = bits.read(1) != 0;
        for (int table = 0; table < tables.length; table++) {
            // 기본 표 선택은 추가 비트를 쓰지 않는다.
            int mode = defaults ? 0 : (int) bits.read(3);
            tables[table] = read(bits, mode, table, shared, firstStream + table, limits);
        }
    }

    /** A quantizer with optional multipliers, band encodings, or a full raw matrix. / 승수, 대역 부호 또는 원시 행렬을 포함할 수 있는 양자화기. */
    static final class Encoding {
        /** Encoding selector. / 부호 선택값. */
        final int mode;
        /** Mode-specific parameters by component. / 성분별 모드 전용 매개변수. */
        final float[][] parameters;
        /** Bands for the primary transform or sub-transform. / 주 변환 또는 하위 변환의 대역. */
        final float[][] bands;
        /** Bands for the second sub-transform of AFV. / AFV의 두 번째 하위 변환 대역. */
        final float[][] cornerBands;
        /** Dequantization steps from the raw encoding. / 원시 부호의 역양자화 간격. */
        final float[][] raw;

        /** Stores the planes relevant to this encoding. / 이 부호에 해당하는 평면을 보관한다. */
        Encoding(int mode, float[][] parameters, float[][] bands, float[][] cornerBands, float[][] raw) {
            this.mode = mode;
            this.parameters = parameters;
            this.bands = bands;
            this.cornerBands = cornerBands;
            this.raw = raw;
        }
    }

    /** Reads a quantization mode with shape and parameter validation. / 행렬 크기와 매개변수를 확인하며 양자화 모드를 읽는다. */
    private static Encoding read(JpegXlBits bits, int mode, int table, Model shared, int stream, DecodeLimits limits)
            throws MediaException {
        int width = WIDTH[table] * 8, height = HEIGHT[table] * 8;
        if (mode >= 1 && mode <= 5 && (width != 8 || height != 8)) {
            throw JpegXlFrameHeader.invalid("invalid JPEG XL AC quantization matrix shape");
        }
        switch (mode) {
        case 0:
            return new Encoding(mode, null, null, null, null);
        case 1:
            return new Encoding(mode, parameters(bits, 3, 3, true), null, null, null);
        case 2:
            return new Encoding(mode, parameters(bits, 6, 6, true), null, null, null);
        case 3:
        case 4:
            float[][] multipliers = parameters(bits, mode == 3 ? 2 : 1, 0, true);
            return new Encoding(mode, multipliers, bands(bits), null, null);
        case 5:
            float[][] afv = parameters(bits, 9, 6, false);
            return new Encoding(mode, afv, bands(bits), bands(bits), null);
        case 6:
            return new Encoding(mode, null, bands(bits), null, null);
        default:
            // 원시 Modular 스트림의 축 순서는 계수 표 배치와 반대다.
            return new Encoding(mode, null, null, null, raw(bits, height, width, shared, stream, limits));
        }
    }

    /** Reads signed finite parameters and scales their initial values. / 부호가 있는 유한 매개변수를 읽고 앞부분에 배율을 적용한다. */
    private static float[][] parameters(JpegXlBits bits, int length, int scaled, boolean nonzero) throws MediaException {
        float[][] result = new float[3][length];
        // 성분별 매개변수를 읽고 앞쪽 값에는 64배를 적용한다.
        for (float[] plane : result) {
            for (int i = 0; i < length; i++) {
                float value = JpegXlSampleFormat.readFiniteHalf(bits);
                if (nonzero && Math.abs(value) < MINIMUM) {
                    throw JpegXlFrameHeader.invalid("invalid JPEG XL AC quantization multiplier");
                }
                plane[i] = value * (i < scaled ? 64 : 1);
            }
        }
        return result;
    }

    /** Reads signed band changes after a strictly positive seed. / 양수인 첫 값과 그 뒤 부호 있는 대역 변화량을 읽는다. */
    private static float[][] bands(JpegXlBits bits) throws MediaException {
        float[][] result = parameters(bits, 1 + (int) bits.read(4), 1, false);
        // 각 성분의 첫 대역 값이 충분히 큰 양수인지 확인한다.
        for (float[] plane : result) {
            if (plane[0] < 64 * MINIMUM) {
                throw JpegXlFrameHeader.invalid("invalid JPEG XL AC quantization seed");
            }
        }
        return result;
    }

    /** Reads the three positive raw sample matrices through Modular, then applies their step scale. / Modular로 양수인 원시 행렬 세 개를 읽고 간격 배율을 적용한다. */
    private static float[][] raw(JpegXlBits bits, int width, int height, Model model, int stream, DecodeLimits limits)
            throws MediaException {
        float step = JpegXlSampleFormat.readFiniteHalf(bits);
        if (step < MINIMUM) {
            throw JpegXlFrameHeader.invalid("invalid JPEG XL raw quantization scale");
        }
        Planes planes = new Planes();
        // 원시 양자화 표를 담을 세 평면을 만든다.
        for (int c = 0; c < 3; c++) {
            planes.items.add(new Plane(width, height, 0, 0));
        }
        JpegXlModularGroup.section(bits, planes, 8, stream, Integer.MAX_VALUE, limits, model).reverse(planes);
        float[][] result = new float[3][width * height];
        // 복호한 정수 표가 모두 양수인지 확인하고 간격 배율을 곱한다.
        for (int c = 0; c < 3; c++) {
            int[] input = planes.items.get(c).samples;
            // 성분의 정수 계수를 하나씩 검사해 실제 양자화 간격으로 바꾼다.
            for (int i = 0; i < input.length; i++) {
                if (input[i] <= 0) {
                    throw JpegXlFrameHeader.invalid("invalid JPEG XL raw quantization coefficient");
                }
                result[c][i] = step * input[i];
            }
        }
        return result;
    }
}
