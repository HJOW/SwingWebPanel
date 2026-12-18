package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

// Wire context table from libjxl v0.11.1. Copyright (c) the JPEG XL Project Authors.
// See META-INF/LICENSE-libjxl.txt for the BSD license.

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Quantization, block context and color correlation of a JPEG XL VarDCT frame.
 * <p>
 * JPEG XL VarDCT 프레임의 양자화, 블록 문맥 및 색 상관을 읽는다.
 */
final class JpegXlVarDctHeader {

    /** Number of distinct AC coefficient order groups. / 서로 다른 AC 계수 순서 그룹의 개수. */
    private static final int ORDERS = 13;
    /** Fixed-point scale denominator. / 고정 소수점 배율의 분모. */
    private static final int SCALE_DENOMINATOR = 1 << 16;
    /** Built-in maximum cluster index plus one. / 내장 군집 최대 인덱스보다 하나 큰 값. */
    private static final int DEFAULT_CONTEXTS = 15;
    /** Default block context map in component and transform-order sequence. / 성분 및 변환 순서로 저장한 기본 블록 문맥 지도. */
    private static final int[] DEFAULT_MAP = {
        0, 1, 2, 2, 3, 3, 4, 5, 6, 6, 6, 6, 6,
        7, 8, 9, 9, 10, 11, 12, 13, 14, 14, 14, 14, 14,
        7, 8, 9, 9, 10, 11, 12, 13, 14, 14, 14, 14, 14
    };
    /** Starting values and widths of the scale distribution. / 전역 배율 분포의 시작값과 비트 폭. */
    private static final int[] SCALE_VALUES = {1, 2049, 4097, 8193};
    /** Bit widths of the scale distribution. / 전역 배율 분포의 비트 폭. */
    private static final int[] SCALE_BITS = {11, 11, 12, 16};
    /** Starting values for the global DC quantizer. / 전역 DC 양자화값의 시작값. */
    private static final int[] DC_VALUES = {16, 1, 1, 1};
    /** Bit widths for the global DC quantizer. / 전역 DC 양자화값의 비트 폭. */
    private static final int[] DC_BITS = {0, 5, 8, 16};
    /** Starting values of the signed DC threshold code. / 부호 있는 DC 임계값 부호의 시작값. */
    private static final int[] DC_THRESHOLD_VALUES = {0, 16, 272, 65808};
    /** Bit widths of the signed DC threshold code. / 부호 있는 DC 임계값 부호의 비트 폭. */
    private static final int[] DC_THRESHOLD_BITS = {4, 8, 16, 32};
    /** Starting values of the AC quantizer threshold code. / AC 양자화 임계값 부호의 시작값. */
    private static final int[] QF_THRESHOLD_VALUES = {0, 4, 12, 44};
    /** Bit widths of the AC quantizer threshold code. / AC 양자화 임계값 부호의 비트 폭. */
    private static final int[] QF_THRESHOLD_BITS = {2, 3, 5, 8};
    /** Starting values for the color-correlation scale denominator. / 색 상관 배율 분모의 시작값. */
    private static final int[] CORRELATION_VALUES = {84, 256, 2, 258};
    /** Bit widths for the color-correlation scale denominator. / 색 상관 배율 분모의 비트 폭. */
    private static final int[] CORRELATION_BITS = {0, 0, 8, 16};

    /** Frame-wide quantization scale numerator. / 프레임 전체 양자화 배율의 분자. */
    final int scale;
    /** Frame-wide DC quantizer. / 프레임 전체 DC 양자화값. */
    final int quantDc;
    /** Number of different DC bins addressed by the context map. / 문맥 지도가 지정하는 DC 구간 개수. */
    final int dcContexts;
    /** Number of block contexts used to derive AC entropy contexts. / AC 엔트로피 문맥을 구하는 블록 문맥 수. */
    final int blockContexts;
    /** DC thresholds per component. / 성분별 DC 임계값. */
    final int[][] thresholds;
    /** AC quantization thresholds. / AC 양자화 임계값. */
    final int[] quantThresholds;
    /** Mapping from block features to entropy cluster numbers. / 블록 특성을 엔트로피 군집 번호로 바꾸는 지도. */
    private final int[] contexts;
    /** DC component reconstruction steps in X, Y, B order. / X, Y, B 순서의 DC 성분 복원 간격. */
    final float[] dcStep;
    /** Denominator of signed correlation residuals. / 부호 있는 상관 잔차의 분모. */
    final int colorFactor;
    /** Base luma correlation for X. / X의 기본 휘도 상관 값. */
    final float baseX;
    /** Base luma correlation for B. / B의 기본 휘도 상관 값. */
    final float baseB;
    /** Global DC correlation for X. / X의 전역 DC 상관 값. */
    final float dcX;
    /** Global DC correlation for B. / B의 전역 DC 상관 값. */
    final float dcB;

    /** Reads the global VarDCT header up to the Modular global tree flag. / 전역 Modular 트리 플래그 직전까지 전역 VarDCT 머리를 읽는다. */
    private JpegXlVarDctHeader(JpegXlBits bits, boolean xyb) throws MediaException {
        float[] baseDc = JpegXlModularGroup.readDcQuantization(bits);
        scale = (int) bits.readU32(SCALE_VALUES, SCALE_BITS);
        quantDc = (int) bits.readU32(DC_VALUES, DC_BITS);
        dcStep = new float[3];
        // 전역 배율과 DC 양자화 값으로 성분별 DC 양자화 간격을 계산한다.
        for (int channel = 0; channel < dcStep.length; channel++) {
            dcStep[channel] = baseDc[channel] * (SCALE_DENOMINATOR / (float) scale) / quantDc;
        }
        thresholds = new int[3][];
        if (bits.read(1) != 0) {
            // 기본 블록 문맥에서는 성분별 DC 임계값을 두지 않는다.
            for (int channel = 0; channel < 3; channel++) {
                thresholds[channel] = new int[0];
            }
            quantThresholds = new int[0];
            contexts = DEFAULT_MAP;
            blockContexts = DEFAULT_CONTEXTS;
            dcContexts = 1;
        } else {
            int count = 1;
            // 성분별 DC 임계값을 읽으며 구간 조합 수를 계산한다.
            for (int channel = 0; channel < 3; channel++) {
                int[] values = new int[(int) bits.read(4)];
                thresholds[channel] = values;
                count *= values.length + 1;
                for (int index = 0; index < values.length; index++) { // DC 임계값은 하위 비트를 부호로 쓴다.
                    values[index] = JpegXlModularTree.signed(bits.readU32(DC_THRESHOLD_VALUES, DC_THRESHOLD_BITS));
                }
            }
            dcContexts = count;
            quantThresholds = new int[(int) bits.read(4)];
            int combinations = dcContexts * (quantThresholds.length + 1);
            if (combinations > 64) {
                throw JpegXlFrameHeader.invalid("VarDCT block context map exceeds its limit");
            }
            // AC 양자화 배율을 구분하는 임계값을 읽는다.
            for (int index = 0; index < quantThresholds.length; index++) {
                quantThresholds[index] = (int) bits.readU32(QF_THRESHOLD_VALUES, QF_THRESHOLD_BITS) + 1;
            }
            contexts = new int[3 * ORDERS * combinations];
            blockContexts = JpegXlEntropy.readMap(bits, contexts);
            if (blockContexts > 16) {
                throw JpegXlFrameHeader.invalid("too many VarDCT block contexts");
            }
        }
        if (bits.read(1) != 0) {
            colorFactor = 84;
            baseX = dcX = 0;
            baseB = dcB = xyb ? 1 : 0;
        } else {
            colorFactor = (int) bits.readU32(CORRELATION_VALUES, CORRELATION_BITS);
            baseX = JpegXlSampleFormat.readFiniteHalf(bits);
            baseB = JpegXlSampleFormat.readFiniteHalf(bits);
            if (Math.abs(baseX) > 4 || Math.abs(baseB) > 4) {
                throw JpegXlFrameHeader.invalid("invalid VarDCT color correlation");
            }
            dcX = baseX + ((int) bits.read(8) - 128) / (float) colorFactor;
            dcB = baseB + ((int) bits.read(8) - 128) / (float) colorFactor;
        }
    }

    /** Reads this frame's DC global fields after any patches, splines and noise parameters. / 패치·스플라인·노이즈 매개변수 이후의 전역 DC 필드를 읽는다. */
    static JpegXlVarDctHeader read(JpegXlBits bits, boolean xyb) throws MediaException {
        return new JpegXlVarDctHeader(bits, xyb);
    }

    /** Maps coefficient order, component, DC bin and AC quantization to a block context. / 계수 순서, 성분, DC 구간과 AC 양자화에서 블록 문맥을 구한다. */
    int blockContext(int order, int channel, int dc, int quant) {
        int bin = 0;
        for (int threshold : quantThresholds) { // 임계값과 같은 값은 아래쪽 양자화 구간에 남긴다.
            if (quant > threshold) {
                bin++;
            }
        }
        int component = channel < 2 ? channel ^ 1 : 2;
        return contexts[((component * ORDERS + order) * (quantThresholds.length + 1) + bin) * dcContexts + dc];
    }
}
