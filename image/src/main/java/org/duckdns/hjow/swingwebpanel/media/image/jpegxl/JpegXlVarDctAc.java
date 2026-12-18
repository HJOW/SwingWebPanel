package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

// Order and context tables from libjxl v0.11.1. Copyright (c) the JPEG XL Project Authors.
// See META-INF/LICENSE-libjxl.txt for the BSD license.

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.image.jpegxl.JpegXlFrameGroups.Layout;

/**
 * Reads the passes of quantized VarDCT coefficients one transform at a time.
 * <p>
 * VarDCT 패스의 양자화 계수를 변환 단위로 읽는다.
 */
final class JpegXlVarDctAc {
    /** Number of scan orders. / 계수 주사 순서의 수. */
    private static final int ORDERS = 13;
    /** Scan class of every raw transform type. / 원시 변환 유형별 주사 분류. */
    private static final int[] STRATEGY_ORDER = {0, 1, 1, 1, 2, 3, 4, 4, 5, 5, 6, 6, 1, 1, 1, 1, 1, 1, 7, 8, 8, 9, 10, 10, 11, 12, 12};
    /** Compact encodings for frequent scan masks. / 자주 등장하는 주사 마스크의 축약 코드. */
    private static final int[] ORDERS_BASE = {0x5f, 0x13, 0, 0}, ORDERS_BITS = {0, 0, 0, ORDERS};
    /** Nonzero-count context stride. / 0이 아닌 계수 개수 문맥의 폭. */
    private static final int COUNT_CONTEXTS = 37;
    /** Coefficient context stride. / 계수 문맥의 폭. */
    private static final int COEFFICIENT_CONTEXTS = 458;
    /** Maximum combined context map entries kept for the passes of one frame. / 한 프레임의 전체 패스에 유지하는 문맥 지도 항목 한도. */
    private static final int MAX_CONTEXT_ENTRIES = 1 << 23;
    /** Density bucket offsets by nonzero coefficient count. / 0이 아닌 계수 개수별 밀도 구간 오프셋. */
    private static final int[] DENSITY_OFFSETS = {0, 31, 62, 93, 123, 152, 180, 206};
    /** Last remaining-count value in each density bucket. / 밀도 구간별 마지막 잔여 계수 수. */
    private static final int[] DENSITY_END = {1, 2, 4, 8, 12, 20, 32, 63};
    /** Last scan position in each frequency bucket, starting at position one. / 위치 1부터 시작하는 주파수 구간별 마지막 주사 위치. */
    private static final int[] FREQUENCY_END = {
        1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 17, 19, 21, 23, 25, 27, 29, 31,
        35, 39, 43, 47, 51, 55, 59, 63
    };
    /** Frequency context by normalized coefficient index. / 정규화한 계수 인덱스별 주파수 문맥. */
    private static final int[] FREQUENCY = buckets(FREQUENCY_END, null);
    /** Density context by normalized remaining count. / 정규화한 잔여 계수 수별 밀도 문맥. */
    private static final int[] DENSITY = buckets(DENSITY_END, DENSITY_OFFSETS);

    /** Source block and context metadata. / 원본 블록 및 문맥 메타데이터. */
    private final JpegXlVarDctGroups data;
    /** Quantization encodings by table index. / 표 인덱스별 양자화 부호. */
    final JpegXlVarDctQuantization quantization;
    /** Width in bits of a group's histogram selector. / 그룹의 히스토그램 선택 비트 폭. */
    private final int histogramBits;
    /** Number of available histogram sets in every pass. / 패스마다 사용 가능한 히스토그램 집합 수. */
    private final int histograms;
    /** Width of one histogram set in contexts. / 문맥 수로 표시한 한 히스토그램 집합의 폭. */
    private final int contexts;
    /** Entropy tables for every pass. / 패스별 엔트로피 표. */
    private final JpegXlEntropy.Tables[] tables;
    /** Permutation or default scan for every pass, order and component. / 패스·순서·성분별 치환 또는 기본 주사. */
    private final int[][][][] scans;

    /** Receives coefficients of one transform in X, Y, B order for immediate reconstruction. / 변환 하나의 계수를 즉시 복원할 수 있도록 X·Y·B 순서로 받는다. */
    interface BlockSink {
        /** Accepts a transform. Subsampled components omitted at this coordinate are null. / 변환을 받는다. 이 좌표에서 생략한 색차 성분은 null이다. */
        void block(int x, int y, int strategy, int[][] coefficients) throws MediaException;
    }

    /** Reads quantization encodings and the entropy tables of every pass. / 양자화 부호와 각 패스의 엔트로피 표를 읽는다. */
    JpegXlVarDctAc(JpegXlVarDctGroups data, int passes, DecodeLimits limits) throws MediaException {
        this.data = data;
        JpegXlBits bits = data.acGlobal;
        quantization = new JpegXlVarDctQuantization(bits, data.modularModel, (int) (1 + 3 * data.layout.dcGroups), limits);
        histograms = 1 + (int) bits.read(bitWidth((int) data.layout.acGroups - 1));
        histogramBits = bitWidth(histograms - 1);
        contexts = data.global.blockContexts * (COUNT_CONTEXTS + COEFFICIENT_CONTEXTS);
        if ((long) contexts * histograms * passes > MAX_CONTEXT_ENTRIES) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "JPEG XL VarDCT context map limit exceeded");
        }
        scans = new int[passes][ORDERS][3][];
        tables = new JpegXlEntropy.Tables[passes];
        int[][] natural = new int[ORDERS][];
        // 변환 종류가 공유하는 주사 순서를 순서 번호별로 한 번씩 만든다.
        for (int strategy = 0; strategy < STRATEGY_ORDER.length; strategy++) {
            int order = STRATEGY_ORDER[strategy];
            if (natural[order] == null) {
                natural[order] = naturalScan(JpegXlVarDctGroups.STRATEGY_WIDTH[strategy], JpegXlVarDctGroups.STRATEGY_HEIGHT[strategy]);
            }
        }
        for (int pass = 0; pass < passes; pass++) {
            // 이 패스에서 재정의한 주사만 하나의 엔트로피 상태를 공유한다.
            int mask = (int) bits.readU32(ORDERS_BASE, ORDERS_BITS);
            JpegXlEntropy orderCodes = mask == 0 ? null : JpegXlEntropy.read(bits, JpegXlFrameGroups.PERMUTATION_CONTEXTS, 0);
            // 순서 종류와 색 성분마다 기본 주사 또는 전송된 치환을 적용한다.
            for (int order = 0; order < ORDERS; order++) {
                for (int channel = 0; channel < 3; channel++) {
                    int[] scan = natural[order];
                    if ((mask & 1 << order) != 0) {
                        scan = JpegXlFrameGroups.permutation(orderCodes, scan.length, scan.length >>> 6);
                        for (int k = 0; k < scan.length; k++) { // 상대 인덱스를 변환 계수 위치로 바꾼다.
                            scan[k] = natural[order][scan[k]];
                        }
                    }
                    scans[pass][order][channel] = scan;
                }
            }
            if (orderCodes != null) {
                orderCodes.finish();
            }
            tables[pass] = JpegXlEntropy.readTables(bits, contexts * histograms);
        }
    }

    /** Reads every bounded AC group and sends its reconstructed coefficient passes to the sink. / 범위가 정해진 각 AC 그룹을 읽고 복원한 패스 계수를 전달한다. */
    void read(JpegXlBits bits, JpegXlFrameGroups groups, JpegXlFrameHeader frame, BlockSink sink) throws MediaException {
        Layout layout = data.layout;
        boolean combined = groups.sizes.length == 1;
        if (!combined) {
            JpegXlModularGroup.checkEnd(data.acGlobal);
        }
        int side = layout.side >>> 3;
        // AC 그룹 단위로 모든 패스의 계수를 읽어 블록을 전달한다.
        for (int group = 0; group < layout.acGroups; group++) {
            if (Thread.currentThread().isInterrupted()) {
                throw new MediaException(MediaException.Kind.CANCELLED, "JPEG XL VarDCT decode cancelled");
            }
            int x0 = group % layout.width * side, y0 = group / layout.width * side;
            int width = Math.min(side, layout.blocksX - x0), height = Math.min(side, layout.blocksY - y0);
            Pass[] passes = new Pass[tables.length];
            // 패스별 데이터 구간과 히스토그램 선택으로 복호 상태를 연다.
            for (int pass = 0; pass < passes.length; pass++) {
                int slot = (int) (2 + layout.dcGroups + pass * layout.acGroups + group);
                JpegXlBits part = combined ? data.acGlobal : JpegXlModularGroup.region(bits, groups, slot);
                int selector = (int) part.read(histogramBits);
                if (selector >= histograms) {
                    throw JpegXlFrameHeader.invalid("invalid VarDCT histogram selector");
                }
                passes[pass] = new Pass(part, tables[pass].open(part, 0), selector * contexts, width, height, pass);
            }
            // 그룹 안의 블록 위치를 래스터 순서로 살핀다.
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int at = (y0 + y) * layout.blocksX + x0 + x;
                    int marker = data.strategy[at] & 255;
                    if ((marker & 1) != 0) { // 큰 변환을 시작하는 위치에서만 계수가 들어 있다.
                        readBlock(x0, y0, x, y, at, marker >>> 1, passes, frame.passShifts, sink);
                    }
                }
            }
            // 패스마다 엔트로피 종료 상태를 확인하고 보조 채널과 구간 끝을 처리한다.
            for (Pass pass : passes) {
                pass.entropy.finish();
                if (data.auxiliary != null) {
                    data.auxiliary.ac(pass.bits, group, pass.index);
                }
                JpegXlModularGroup.checkEnd(pass.bits);
            }
        }
    }

    /** Reads one block in codestream component order with the requested per-pass shifts. / 코드스트림의 성분 순서대로 블록 하나와 패스별 시프트를 적용한다. */
    private void readBlock(int x0, int y0, int x, int y, int at, int strategy, Pass[] passes, int[] shifts, BlockSink sink)
            throws MediaException {
        int columns = JpegXlVarDctGroups.STRATEGY_WIDTH[strategy], rows = JpegXlVarDctGroups.STRATEGY_HEIGHT[strategy];
        int covered = columns * rows, order = STRATEGY_ORDER[strategy];
        int[][] block = new int[3][];
        // Y, X, B 순서로 색 성분의 계수를 읽는다.
        for (int position = 0; position < 3; position++) {
            int channel = position < 2 ? position ^ 1 : 2;
            int sx = x >> data.horizontal[channel], sy = y >> data.vertical[channel];
            if (sx << data.horizontal[channel] != x || sy << data.vertical[channel] != y) {
                continue; // 이 위치에서 부표본화 성분의 계수는 생략된다.
            }
            int context = data.global.blockContext(order, channel, data.dcBin[at] & 255, data.acQuant[at]);
            int[] coefficients = new int[covered << 6];
            // 점진 패스의 계수를 같은 배열에 누적한다.
            for (int pass = 0; pass < passes.length; pass++) {
                passes[pass].read(sx, sy, columns, rows, context, channel, order, shifts[pass], coefficients);
            }
            block[channel] = coefficients;
        }
        sink.block(x0 + x, y0 + y, strategy, block);
    }

    /**
     * Tracks one group's entropy state and neighbors within a single pass.
     * <p>
     * 한 패스에서 그룹 하나의 엔트로피 상태와 이웃 값을 관리한다.
     */
    private final class Pass {
        /** Bounded reader for this pass. / 패스의 범위 제한 판독기. */
        final JpegXlBits bits;
        /** Entropy state specific to this group and pass. / 이 그룹과 패스 전용 엔트로피 상태. */
        final JpegXlEntropy entropy;
        /** First context of this group's selected histogram set. / 그룹에서 선택한 히스토그램 집합의 첫 문맥. */
        final int offset;
        /** Group width used as a stride for density prediction. / 밀도 예측 행 간격으로 쓰는 그룹 너비. */
        final int stride;
        /** Pass index into the scan tables. / 주사 표에서의 패스 인덱스. */
        final int index;
        /** Map of previously decoded nonzero counts for each component. / 성분별로 먼저 읽은 0이 아닌 계수 수. */
        final int[][] counts;

        /** Creates a pass with independent group prediction. / 그룹 예측이 독립된 패스를 만든다. */
        Pass(JpegXlBits bits, JpegXlEntropy entropy, int offset, int width, int height, int index) {
            this.bits = bits;
            this.entropy = entropy;
            this.offset = offset;
            stride = width;
            this.index = index;
            counts = new int[3][width * height];
        }

        /** Accumulates this pass's AC coefficients and updates its neighbor counts. / 이 패스의 AC 계수를 더하고 이웃에 쓰일 개수를 갱신한다. */
        void read(int x, int y, int columns, int rows, int context, int channel, int order, int shift, int[] output)
                throws MediaException {
            int[] count = counts[channel];
            int at = y * stride + x;
            int prediction;
            if (y == 0) {
                prediction = x == 0 ? 32 : count[at - 1];
            } else {
                prediction = x == 0 ? count[at - stride] : (count[at - stride] + count[at - 1] + 1) >>> 1;
            }
            int bucket = prediction < 8 ? prediction : 4 + (Math.min(prediction, 64) >>> 1);
            long decoded = entropy.value(offset + bucket * data.global.blockContexts + context);
            int covered = columns * rows;
            if (decoded > output.length - covered) {
                throw JpegXlFrameHeader.invalid("invalid VarDCT nonzero count");
            }
            int left = (int) decoded, normalized = (left + covered - 1) / covered;
            // 이웃 블록의 문맥 예측에 쓰도록 덮는 영역 전체에 평균 비영 계수 수를 기록한다.
            for (int row = 0; row < rows; row++) {
                for (int column = 0; column < columns; column++) {
                    count[at + row * stride + column] = normalized;
                }
            }
            int previous = left > output.length / 16 ? 0 : 1;
            int[] scan = scans[index][order][channel];
            int start = offset + COUNT_CONTEXTS * data.global.blockContexts + context * COEFFICIENT_CONTEXTS;
            for (int k = covered; left > 0; k++) {
                if (left > output.length - k) { // 남은 자리보다 큰 개수는 밀도 문맥 범위를 벗어난다.
                    throw JpegXlFrameHeader.invalid("incomplete VarDCT AC block");
                }
                int density = (left + covered - 1) / covered;
                int hist = (DENSITY[density] + FREQUENCY[k / covered]) * 2 + previous;
                long value = entropy.value(start + hist);
                long signed = ((value >>> 1) ^ -(value & 1)) << shift;
                long result = output[scan[k]] + signed;
                if (result < Integer.MIN_VALUE || result > Integer.MAX_VALUE) {
                    throw JpegXlFrameHeader.invalid("VarDCT AC coefficient overflow");
                }
                output[scan[k]] = (int) result;
                previous = value == 0 ? 0 : 1;
                left -= previous;
            }
        }
    }

    /** Computes the rectangular diagonal scan while reserving the low-frequency prefix. / 저주파 접두부를 먼저 두고 직사각형 대각선 주사를 계산한다. */
    static int[] naturalScan(int columns, int rows) {
        int wide = Math.max(columns, rows), narrow = Math.min(columns, rows);
        int width = wide * 8, scale = wide / narrow;
        int[] order = new int[columns * rows * 64];
        int next = columns * rows;
        // 반대각선을 지그재그로 따라가며 저주파 뒤의 주사 순서를 만든다.
        for (int diagonal = 0; diagonal < 2 * width - 1; diagonal++) {
            int first = Math.max(0, diagonal - width + 1), last = Math.min(width - 1, diagonal);
            for (int k = first; k <= last; k++) {
                // 홀수와 짝수 대각선의 방향을 번갈아 바꾸고 필요한 행만 남긴다.
                int x = diagonal % 2 == 0 ? k : diagonal - k;
                int y = diagonal - x;
                if (y % scale == 0) {
                    y /= scale;
                    int slot = x < wide && y < narrow ? y * wide + x : next++;
                    order[slot] = y * width + x;
                }
            }
        }
        return order;
    }

    /** Expands a bucket table with optional explicit offsets. / 오프셋을 선택적으로 지정해 구간 표를 펼친다. */
    private static int[] buckets(int[] ends, int[] offsets) {
        int[] result = new int[64];
        int index = 1;
        // 경계값까지의 구간을 해당 문맥 번호나 오프셋으로 채운다.
        for (int context = 0; context < ends.length; context++) {
            while (index <= ends[context]) {
                result[index++] = offsets == null ? context : offsets[context];
            }
        }
        return result;
    }

    /** Returns the number of significant bits of a nonnegative integer. / 음이 아닌 정수의 유효 비트 수를 반환한다. */
    private static int bitWidth(int value) {
        return 32 - Integer.numberOfLeadingZeros(value);
    }
}
