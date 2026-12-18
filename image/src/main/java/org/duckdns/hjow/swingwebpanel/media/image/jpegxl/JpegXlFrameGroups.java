package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Reads group sizes and places each frame payload range in its logical decode order.
 * <p>
 * 그룹 크기를 읽고 프레임 자료의 각 범위를 논리 복호 순서에 놓는다.
 */
final class JpegXlFrameGroups {

    /** Safety limit for addressed groups in a single frame. / 프레임 하나에서 주소를 지정할 그룹 개수의 안전 한도. */
    private static final int MAX_ENTRIES = 65536;
    /** Context count of a group permutation code. / 그룹 치환 부호의 문맥 수. */
    static final int PERMUTATION_CONTEXTS = 8;
    /** U32 group byte-size bases. / U32 그룹 바이트 크기 시작값. */
    private static final int[] BASES = {0, 1024, 17408, 4211712};
    /** U32 group byte-size widths. / U32 그룹 바이트 크기 비트 폭. */
    private static final int[] WIDTHS = {10, 14, 22, 30};

    /** Absolute byte positions in the codestream for logical groups. / 논리 그룹별 코드스트림의 절대 바이트 위치. */
    final long[] offsets;
    /** Number of bytes for each logical group. / 논리 그룹별 바이트 수. */
    final int[] sizes;
    /** Byte position of the following frame or end of codestream. / 다음 프레임 또는 코드스트림 끝의 바이트 위치. */
    final long end;

    /** Associates the logical group ranges with the next frame boundary. / 논리 그룹 범위와 다음 프레임 경계를 연결한다. */
    private JpegXlFrameGroups(long[] offsets, int[] sizes, long end) {
        this.offsets = offsets;
        this.sizes = sizes;
        this.end = end;
    }

    /** Derives the group count from a frame and reads its table. / 프레임에서 그룹 수를 계산하고 목록을 읽는다. */
    static JpegXlFrameGroups read(JpegXlBits bits, JpegXlFrameHeader frame) throws MediaException {
        Layout layout = new Layout(frame);
        long entries = layout.entries;
        if (entries > MAX_ENTRIES) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "JPEG XL group count exceeds limit");
        }
        return read(bits, (int) entries);
    }

    /** Computes AC and DC group dimensions from the frame's encoded sample grid. / 프레임의 부호화 표본 격자에서 AC 및 DC 그룹 치수를 계산한다. */
    static final class Layout {
        /** Side length of an AC group in sample coordinates. / 표본 좌표에서 AC 그룹 한 변의 길이. */
        final int side;
        /** Number of AC groups per row. / 행당 AC 그룹 수. */
        final int width;
        /** Number of DC groups per row. / 행당 DC 그룹 수. */
        final int dcWidth;
        /** Width in 8-by-8 blocks including chroma alignment. / 색차 정렬을 포함한 8×8 블록 기준 너비. */
        final int blocksX;
        /** Height in 8-by-8 blocks including chroma alignment. / 색차 정렬을 포함한 8×8 블록 기준 높이. */
        final int blocksY;
        /** Total AC group count. / 전체 AC 그룹 수. */
        final long acGroups;
        /** Total DC group count. / 전체 DC 그룹 수. */
        final long dcGroups;
        /** Number of group entries over all passes. / 모든 패스를 통틀어 그룹 목록 항목 수. */
        final long entries;

        /** Derives group sizes and grid bounds from the encoded frame. / 부호화 프레임에서 그룹 크기 및 격자 경계를 구한다. */
        Layout(JpegXlFrameHeader frame) {
            long scale = (1L << (3 * frame.dcLevel)) * frame.upsampling;
            long samplesX = divideUp(frame.width, scale);
            long samplesY = divideUp(frame.height, scale);
            side = 128 << frame.groupShift;
            width = (int) divideUp(samplesX, side);
            acGroups = width * divideUp(samplesY, side);
            int maxH = 0;
            int maxV = 0;
            for (int subsampling : frame.chroma) { // 블록의 정렬에 필요한 최대 서브샘플링을 계산한다.
                maxH |= subsampling == 1 || subsampling == 2 ? 1 : 0;
                maxV |= subsampling == 1 || subsampling == 3 ? 1 : 0;
            }
            blocksX = (int) (divideUp(samplesX, 8 << maxH) << maxH);
            blocksY = (int) (divideUp(samplesY, 8 << maxV) << maxV);
            dcWidth = (int) divideUp(blocksX, side);
            dcGroups = dcWidth * divideUp(blocksY, side);
            int passes = frame.passShifts.length;
            entries = acGroups == 1 && passes == 1 ? 1 : 2 + dcGroups + acGroups * passes;
        }
    }

    /** Reads a group table with a known number of entries. / 항목 수가 주어진 그룹 목록을 읽는다. */
    static JpegXlFrameGroups read(JpegXlBits bits, int entries) throws MediaException {
        if (entries < 1 || entries > MAX_ENTRIES) {
            throw JpegXlFrameHeader.invalid("invalid group count");
        }
        boolean permuted = bits.read(1) != 0;
        // 그룹당 최소 12비트의 크기 필드는 치환 존재 여부와 관계없이 필요하다.
        if (bits.remaining() < 12L * entries) {
            throw JpegXlFrameHeader.invalid("truncated group table");
        }
        int[] order = permuted ? permutation(bits, entries) : null;
        bits.alignZero();
        int[] physicalSizes = new int[entries];
        // 파일에 저장된 순서대로 그룹별 본문 길이를 읽는다.
        for (int index = 0; index < entries; index++) {
            physicalSizes[index] = (int) bits.readU32(BASES, WIDTHS);
        }
        bits.alignZero();
        long start = bits.position() / 8;
        int[] sizes = new int[entries];
        long[] offsets = new long[entries];
        long[] physicalOffsets = new long[entries + 1];
        physicalOffsets[0] = start;
        for (int index = 0; index < entries; index++) { // 물리 그룹은 압축 자료 안에서 빈 곳 없이 이어진다.
            physicalOffsets[index + 1] = physicalOffsets[index] + physicalSizes[index];
        }
        long end = physicalOffsets[entries];
        if (end - start > bits.remaining() / 8) {
            throw JpegXlFrameHeader.invalid("truncated group payload");
        }
        // 치환 표를 적용해 논리 그룹 번호에서 실제 오프셋과 길이를 찾게 한다.
        for (int logical = 0; logical < entries; logical++) {
            int physical = order == null ? logical : order[logical];
            offsets[logical] = physicalOffsets[physical];
            sizes[logical] = physicalSizes[physical];
        }
        return new JpegXlFrameGroups(offsets, sizes, end);
    }

    /** Advances over all payloads, for example across an unneeded preview frame. / 필요 없는 미리보기 등을 건너뛸 때 모든 자료 다음으로 이동한다. */
    void skipPayload(JpegXlBits bits) throws MediaException {
        bits.skip(end * 8 - bits.position());
    }

    /** Decodes entropy-coded Lehmer ranks into physical group order. / 엔트로피로 부호화한 Lehmer 순위를 물리 그룹 순서로 복호한다. */
    private static int[] permutation(JpegXlBits bits, int size) throws MediaException {
        JpegXlEntropy entropy = JpegXlEntropy.read(bits, PERMUTATION_CONTEXTS, 0);
        int[] result = permutation(entropy, size, 0);
        entropy.finish();
        return result;
    }

    /** Reads a permutation sharing an entropy stream, with a fixed prefix. / 고정 접두부를 두고 엔트로피 스트림을 공유하는 치환을 읽는다. */
    static int[] permutation(JpegXlEntropy entropy, int size, int skip) throws MediaException {
        long length = skip + entropy.value(context(size));
        if (length > size) {
            throw JpegXlFrameHeader.invalid("invalid permutation length");
        }
        int[] result = new int[size];
        int[] unused = new int[size + 1];
        for (int index = 1; index <= size; index++) { // 모든 항목을 사용 가능 상태로 Fenwick 트리에 넣는다.
            unused[index] = index & -index;
        }
        int rank = 0;
        // 읽은 순위를 아직 쓰지 않은 위치 중 하나로 바꿔 치환을 복원한다.
        for (int index = 0; index < size; index++) {
            long value = index >= skip && index < length ? entropy.value(context(rank)) : 0;
            if (value >= size - index) {
                throw JpegXlFrameHeader.invalid("invalid permutation rank");
            }
            rank = (int) value;
            int slot = find(unused, size, rank);
            result[index] = slot;
            for (int node = slot + 1; node <= size; node += node & -node) { // 선택한 항목을 이후 순위 계산에서 제거한다.
                unused[node]--;
            }
        }
        return result;
    }

    /** Selects the zero-based rank among unused physical indices. / 아직 쓰지 않은 물리 인덱스에서 0부터 세는 순위를 찾는다. */
    private static int find(int[] unused, int size, int rank) {
        int index = 0;
        for (int step = Integer.highestOneBit(size); step != 0; step >>= 1) {
            int next = index + step;
            // 남은 순위보다 작거나 같은 하위 트리를 건너뛴다.
            if (next <= size && unused[next] <= rank) {
                index = next;
                rank -= unused[next];
            }
        }
        return index;
    }

    /** Forms the context index from the bit width of the previous rank. / 이전 순위의 비트 폭으로 문맥을 선택한다. */
    private static int context(int rank) {
        return Math.min(32 - Integer.numberOfLeadingZeros(rank), PERMUTATION_CONTEXTS - 1);
    }

    /** Rounds a positive quotient up to the next integer. / 양수의 몫을 다음 정수로 올림한다. */
    private static long divideUp(long value, long divisor) {
        return (value + divisor - 1) / divisor;
    }
}
