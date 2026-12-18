package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

// Transform dimension tables from libjxl v0.11.1. Copyright (c) the JPEG XL Project Authors.
// See META-INF/LICENSE-libjxl.txt for the BSD license.

import java.util.Arrays;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.image.jpegxl.JpegXlFrameGroups.Layout;
import org.duckdns.hjow.swingwebpanel.media.image.jpegxl.JpegXlModularGroup.Model;
import org.duckdns.hjow.swingwebpanel.media.image.jpegxl.JpegXlModularTransform.Plane;
import org.duckdns.hjow.swingwebpanel.media.image.jpegxl.JpegXlModularTransform.Planes;

/**
 * Reads the DC coefficients, transform choices and AC metadata of a VarDCT frame.
 * <p>
 * VarDCT 프레임의 DC 계수, 변환 선택 및 AC 메타데이터를 읽는다.
 */
final class JpegXlVarDctGroups {

    /** Width in blocks for every raw transform strategy. / 원시 변환 유형별 블록 단위 너비. */
    static final int[] STRATEGY_WIDTH = {1, 1, 1, 1, 2, 4, 1, 2, 1, 4, 2, 4, 1, 1, 1, 1, 1, 1, 8, 4, 8, 16, 8, 16, 32, 16, 32};
    /** Height in blocks for every raw transform strategy. / 원시 변환 유형별 블록 단위 높이. */
    static final int[] STRATEGY_HEIGHT = {1, 1, 1, 1, 2, 4, 2, 1, 4, 1, 4, 2, 1, 1, 1, 1, 1, 1, 8, 8, 4, 16, 16, 8, 32, 32, 16};
    /** Weights for axial and diagonal DC neighbors. / DC의 축 및 대각선 이웃 가중치. */
    private static final float DC_SIDE = 0.20345139757231578f, DC_CORNER = 0.0334829185968739f;

    /** Frame-wide VarDCT quantizer and context model. / 전체 프레임의 VarDCT 양자화기와 문맥 모델. */
    final JpegXlVarDctHeader global;
    /** Shared Modular model for DC and custom quantizers. / DC 및 사용자 양자화표에서 공유하는 Modular 모델. */
    final Model modularModel;
    /** Optional independently coded auxiliary planes. / 독립적으로 부호화한 선택 보조 평면. */
    final JpegXlModularGroup.Tiles auxiliary;
    /** Optional synthetic grain parameters. / 선택 합성 입자 매개변수. */
    final JpegXlNoise noise;
    /** Full block dimensions and tile geometry. / 전체 블록 치수와 타일 배치. */
    final Layout layout;
    /** Chroma downsampling shifts for each component. / 각 성분의 색차 축소 시프트. */
    final int[] horizontal = new int[3], vertical = new int[3];
    /** Dequantized X, Y and B DC values, indexed in full block coordinates. / 전체 블록 좌표로 접근하는 역양자화 X, Y, B DC 값. */
    final float[][] dc;
    /** DC bin for each full-resolution block. / 전체 해상도 블록별 DC 구간. */
    final byte[] dcBin;
    /** Strategy number in the high seven bits and its first-block marker in the low bit. / 상위 7비트의 변환 번호와 하위 비트의 첫 블록 표시. */
    final byte[] strategy;
    /** AC quantizer values at each transform's first block. / 각 변환의 첫 블록에 놓이는 AC 양자화 값. */
    final short[] acQuant;
    /** Edge-preserving filter sharpness in block order. / 블록 순서의 경계 보존 필터 선명도. */
    final byte[] sharpness;
    /** Number of horizontal tiles sharing local chroma correlation values. / 지역 색차 상관 값을 공유하는 가로 타일 수. */
    final int chromaWidth;
    /** Signed X-from-Y local correlation. / Y에서 X로의 부호 있는 지역 상관 값. */
    final byte[] xCorrelation;
    /** Signed B-from-Y local correlation. / Y에서 B로의 부호 있는 지역 상관 값. */
    final byte[] bCorrelation;
    /** Reader for the next AC-global fields. / 다음 전역 AC 필드의 판독기. */
    final JpegXlBits acGlobal;

    /** Initializes frame-wide buffers, determines shifts and records the AC-global stream. / 프레임 버퍼를 초기화하고 시프트를 구하며 전역 AC 스트림을 준비한다. */
    private JpegXlVarDctGroups(JpegXlVarDctHeader global, Model modularModel, Layout layout, JpegXlFrameHeader frame,
            JpegXlBits acGlobal, JpegXlModularGroup.Tiles auxiliary, JpegXlNoise noise, DecodeLimits limits) throws MediaException {
        this.global = global;
        this.modularModel = modularModel;
        this.auxiliary = auxiliary;
        this.noise = noise;
        this.layout = layout;
        this.acGlobal = acGlobal;
        limits.checkImageSize(layout.blocksX, layout.blocksY);
        long size = (long) layout.blocksX * layout.blocksY;
        if (size > Integer.MAX_VALUE || size * 6 > limits.getMaxTotalPixels()) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "JPEG XL VarDCT block limit exceeded");
        }
        dc = new float[3][(int) size];
        strategy = new byte[(int) size];
        Arrays.fill(strategy, (byte) -1);
        dcBin = new byte[(int) size];
        acQuant = new short[(int) size];
        sharpness = new byte[(int) size];
        chromaWidth = (layout.blocksX + 7) / 8;
        int chromaCount = chromaWidth * ((layout.blocksY + 7) / 8);
        xCorrelation = new byte[chromaCount];
        bCorrelation = new byte[chromaCount];
        // 색 성분별 가로와 세로 부표본화 이동량을 기록한다.
        for (int channel = 0; channel < 3; channel++) {
            horizontal[channel] = frame.chromaShift(channel, true);
            vertical[channel] = frame.chromaShift(channel, false);
        }
    }

    /** Reads a frame's DC and block data and stops at the global AC fields. / 프레임의 DC와 블록 자료를 읽고 전역 AC 필드에서 멈춘다. */
    static JpegXlVarDctGroups read(JpegXlBits bits, JpegXlImageMetadata image, JpegXlFrameHeader frame, JpegXlFrameGroups groups,
            DecodeLimits limits) throws MediaException {
        return read(bits, image, frame, groups, limits, null);
    }

    /** Restores DC from a previous level when requested, then reads the rest of the group metadata. / 필요하면 앞선 레벨에서 DC를 복원하고 나머지 그룹 메타데이터를 읽는다. */
    static JpegXlVarDctGroups read(JpegXlBits bits, JpegXlImageMetadata image, JpegXlFrameHeader frame, JpegXlFrameGroups groups,
            DecodeLimits limits, float[][] reference) throws MediaException {
        if (frame.modular) {
            throw JpegXlFrameHeader.invalid("Modular frame supplied to VarDCT groups");
        }
        Layout layout = new Layout(frame);
        boolean combined = groups.sizes.length == 1;
        JpegXlBits dcGlobal = JpegXlModularGroup.region(bits, groups, 0);
        frame.readEffects(dcGlobal, layout);
        JpegXlNoise noise = (frame.flags & JpegXlFrameHeader.NOISE) == 0 ? null : new JpegXlNoise(dcGlobal);
        JpegXlVarDctHeader header = JpegXlVarDctHeader.read(dcGlobal, image.xyb);
        long sourceSamples = (long) JpegXlUpsampling.divideUp(frame.outputWidth(), frame.upsampling)
                * JpegXlUpsampling.divideUp(frame.outputHeight(), frame.upsampling);
        Model globalTree = dcGlobal.read(1) == 0 ? null : Model.read(dcGlobal,
                (int) Math.min(1 << 22, 1024 + sourceSamples * (3L + frame.extraUpsampling.length) / 16));
        int depth = image.samples.main.bits;
        JpegXlModularGroup.Tiles auxiliary = JpegXlModularGroup.auxiliary(dcGlobal, frame, layout, depth, limits, globalTree);
        if (!combined) {
            if (auxiliary == null) {
                JpegXlModularGroup.checkEnd(dcGlobal);
            } else {
                auxiliary.globalEnd(dcGlobal);
            }
        }
        int dcCount = (int) layout.dcGroups;
        JpegXlBits ac = combined ? dcGlobal : JpegXlModularGroup.region(bits, groups, 1 + dcCount);
        JpegXlVarDctGroups result = new JpegXlVarDctGroups(header, globalTree, layout, frame, ac, auxiliary, noise, limits);
        boolean useReference = (frame.flags & JpegXlFrameHeader.USE_DC) != 0;
        if (useReference) {
            result.setReference(reference);
        }
        // DC 그룹마다 저해상도 계수와 블록 메타데이터를 읽는다.
        for (int index = 0; index < dcCount; index++) {
            JpegXlBits group = combined ? dcGlobal : JpegXlModularGroup.region(bits, groups, 1 + index);
            int x = index % layout.dcWidth * layout.side;
            int y = index / layout.dcWidth * layout.side;
            int width = Math.min(layout.side, layout.blocksX - x);
            int height = Math.min(layout.side, layout.blocksY - y);
            if (!useReference) {
                result.readDc(group, depth, x, y, width, height, 1 + index, limits, globalTree);
            }
            if (auxiliary != null) {
                auxiliary.dc(group, index);
            }
            result.readMetadata(group, depth, x, y, width, height, 1 + 2 * dcCount + index, limits, globalTree);
            if (!combined) {
                JpegXlModularGroup.checkEnd(group);
            }
        }
        if (!useReference && (frame.flags & JpegXlFrameHeader.SKIP_DC_SMOOTHING) == 0) {
            if (!result.fullChroma()) {
                throw JpegXlFrameHeader.invalid("adaptive VarDCT smoothing requires full chroma sampling");
            }
            result.smoothDc();
        }
        return result;
    }

    /** Associates the saved sample planes and leaves the DC contexts at zero. / 저장한 표본 평면을 연결하고 DC 문맥은 0으로 둔다. */
    private void setReference(float[][] reference) throws MediaException {
        if (reference == null || reference.length != dc.length || !fullChroma()) {
            throw JpegXlFrameHeader.invalid("missing or incompatible VarDCT DC reference");
        }
        // 크기를 확인한 뒤 참조 DC 프레임의 평면을 그대로 사용한다.
        for (int channel = 0; channel < dc.length; channel++) {
            if (reference[channel].length != dc[channel].length) {
                throw JpegXlFrameHeader.invalid("incompatible VarDCT DC reference dimensions");
            }
            dc[channel] = reference[channel];
        }
    }

    /** Smooths only DC values within the shared quantization gap, preserving the outermost blocks. / 공통 양자화 오차 안의 DC만 평활화하고 가장 바깥 블록은 보존한다. */
    private void smoothDc() {
        int width = layout.blocksX, height = layout.blocksY;
        if (width <= 2 || height <= 2) {
            return;
        }
        float[][] smooth = {dc[0].clone(), dc[1].clone(), dc[2].clone()};
        float center = 1 - 4 * (DC_SIDE + DC_CORNER);
        // 테두리를 제외한 DC 표본을 이웃 값으로 적응 평활화한다.
        for (int y = 1; y < height - 1; y++) {
            for (int x = 1; x < width - 1; x++) {
                int at = y * width + x, top = at - width, bottom = at + width;
                float gap = 0.5f;
                // 세 성분의 평활 결과를 구하며 원래 값과의 최대 차이를 모은다.
                for (int c = 0; c < 3; c++) {
                    float[] values = dc[c];
                    float sides = values[top] + values[bottom] + values[at - 1] + values[at + 1];
                    float corners = values[top - 1] + values[top + 1] + values[bottom - 1] + values[bottom + 1];
                    float filtered = center * values[at] + DC_SIDE * sides + DC_CORNER * corners;
                    smooth[c][at] = filtered;
                    gap = Math.max(gap, Math.abs((values[at] - filtered) / global.dcStep[c]));
                }
                // 가장 차이가 큰 성분을 기준으로 한 배율을 세 성분 모두에 적용한다.
                float amount = Math.max(0, 3 - 4 * gap);
                for (int c = 0; c < 3; c++) {
                    smooth[c][at] = dc[c][at] + amount * (smooth[c][at] - dc[c][at]);
                }
            }
        }
        System.arraycopy(smooth, 0, dc, 0, dc.length);
    }

    /** Dequantizes one DC group and computes the DC context of each block. / DC 그룹 하나를 역양자화하고 각 블록의 DC 문맥을 계산한다. */
    private void readDc(JpegXlBits bits, int depth, int x0, int y0, int width, int height, int id, DecodeLimits limits, Model model)
            throws MediaException {
        int precision = (int) bits.read(2);
        Planes source = new Planes();
        for (int position = 0; position < 3; position++) {
            // DC의 코드스트림 순서는 Y·X·B이다. 이 스트림은 평면별 크기만 축소한다.
            int channel = position < 2 ? position ^ 1 : 2;
            source.items.add(new Plane(width >> horizontal[channel], height >> vertical[channel], 0, 0));
        }
        JpegXlModularGroup.section(bits, source, depth, id, Integer.MAX_VALUE, limits, model).reverse(source);
        float scale = 1f / (1 << precision);
        boolean correlation = fullChroma();
        int[][] samples = {source.items.get(1).samples, source.items.get(0).samples, source.items.get(2).samples};
        // DC 표본을 역양자화하고 색차에 휘도 상관을 더한다.
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int at = (y0 + y) * layout.blocksX + x0 + x;
                int sx = sample(samples[0], width, x, y, 0);
                int sy = sample(samples[1], width, x, y, 1);
                int sb = sample(samples[2], width, x, y, 2);
                float luma = sy * (scale * global.dcStep[1]);
                dc[0][at] = sx * (scale * global.dcStep[0]) + (correlation ? luma * global.dcX : 0);
                dc[1][at] = luma;
                dc[2][at] = sb * (scale * global.dcStep[2]) + (correlation ? luma * global.dcB : 0);
                int first = thresholdBin(sx, global.thresholds[0]);
                int third = thresholdBin(sb, global.thresholds[2]);
                int second = thresholdBin(sy, global.thresholds[1]);
                int xz = first * (global.thresholds[2].length + 1) + third;
                dcBin[at] = (byte) (xz * (global.thresholds[1].length + 1) + second);
            }
        }
    }

    /** Reads local color correlation, strategy, AC quantization and sharpness for one DC group. / DC 그룹 하나의 지역 색 상관, 변환 방식, AC 양자화 및 선명도를 읽는다. */
    private void readMetadata(JpegXlBits bits, int depth, int x0, int y0, int width, int height, int id, DecodeLimits limits, Model model)
            throws MediaException {
        int count = 1 + (int) bits.read(32 - Integer.numberOfLeadingZeros(width * height - 1));
        if (count > width * height) {
            throw JpegXlFrameHeader.invalid("too many VarDCT strategies");
        }
        int tileWidth = (width + 7) / 8;
        int tileHeight = (height + 7) / 8;
        Planes planes = new Planes();
        planes.items.add(new Plane(tileWidth, tileHeight, 3, 3));
        planes.items.add(new Plane(tileWidth, tileHeight, 3, 3));
        planes.items.add(new Plane(count, 2, 0, 0));
        planes.items.add(new Plane(width, height, 0, 0));
        JpegXlModularGroup.section(bits, planes, depth, id, Integer.MAX_VALUE, limits, model).reverse(planes);
        int[] cx = planes.items.get(0).samples;
        int[] cb = planes.items.get(1).samples;
        // 8×8 블록 묶음별 X와 B의 색 상관 계수를 전체 배열에 옮긴다.
        for (int row = 0; row < tileHeight; row++) {
            for (int column = 0; column < tileWidth; column++) {
                int source = row * tileWidth + column;
                int target = (y0 / 8 + row) * chromaWidth + x0 / 8 + column;
                xCorrelation[target] = asCorrelation(cx[source]);
                bCorrelation[target] = asCorrelation(cb[source]);
            }
        }
        int[] modes = planes.items.get(2).samples;
        int[] detail = planes.items.get(3).samples;
        int used = 0;
        // 블록을 래스터 순서로 돌며 선명도, 변환 종류와 양자화 값을 배치한다.
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int position = (y0 + y) * layout.blocksX + x0 + x;
                int sharp = detail[y * width + x];
                if (sharp < 0 || sharp > 7) {
                    throw JpegXlFrameHeader.invalid("invalid VarDCT sharpness");
                }
                sharpness[position] = (byte) sharp;
                if (strategy[position] != -1) {
                    continue; // 큰 변환으로 이미 덮인 블록에는 추가 유형이 없다.
                }
                if (used >= count || modes[used] < 0 || modes[used] >= STRATEGY_WIDTH.length) {
                    throw JpegXlFrameHeader.invalid("invalid VarDCT strategy index");
                }
                int mode = modes[used];
                int columns = STRATEGY_WIDTH[mode];
                int rows = STRATEGY_HEIGHT[mode];
                if (x + columns > width || y + rows > height || (x0 + x) % 32 + columns > 32
                        || (y0 + y) % 32 + rows > 32 || !fullChroma() && (columns > 1 || rows > 1)) {
                    throw JpegXlFrameHeader.invalid("VarDCT strategy crosses a group boundary");
                }
                placeStrategy(position, mode, columns, rows);
                acQuant[position] = (short) (1 + Math.max(0, Math.min(255, modes[count + used])));
                used++;
            }
        }
        if (used != count) {
            throw JpegXlFrameHeader.invalid("unused VarDCT block strategy");
        }
    }

    /** Records a block strategy in every covered location, rejecting overlaps. / 모든 적용 위치에 블록 방식을 기록하고 겹침을 거부한다. */
    private void placeStrategy(int start, int mode, int columns, int rows) throws MediaException {
        // 변환이 덮는 블록이 겹치지 않는지 확인하고 종류와 시작 위치를 표시한다.
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                int index = start + row * layout.blocksX + column;
                if (strategy[index] != -1) {
                    throw JpegXlFrameHeader.invalid("overlapping VarDCT strategies");
                }
                strategy[index] = (byte) ((mode << 1) | (row == 0 && column == 0 ? 1 : 0));
            }
        }
    }

    /** Reports whether all three components have the full block resolution. / 세 성분 모두 전체 블록 해상도인지 알려준다. */
    private boolean fullChroma() {
        return (horizontal[0] | horizontal[1] | horizontal[2] | vertical[0] | vertical[1] | vertical[2]) == 0;
    }

    /** Looks up a source DC sample at the component's sampling rate. / 성분의 표본율에 맞춰 원래 DC 표본을 찾는다. */
    private int sample(int[] samples, int width, int x, int y, int channel) {
        return samples[(y >> vertical[channel]) * (width >> horizontal[channel]) + (x >> horizontal[channel])];
    }

    /** Counts thresholds strictly below the coefficient. / 계수보다 작은 임계값의 개수를 센다. */
    private static int thresholdBin(int value, int[] thresholds) {
        int result = 0;
        // 값보다 작은 임계값의 개수를 세어 구간 번호를 정한다.
        for (int threshold : thresholds) {
            if (value > threshold) {
                result++;
            }
        }
        return result;
    }

    /** Clamps local color correlation to the signed byte range. / 지역 색 상관을 부호 있는 바이트 범위로 제한한다. */
    private static byte asCorrelation(int value) {
        return (byte) Math.max(-128, Math.min(127, value));
    }
}
