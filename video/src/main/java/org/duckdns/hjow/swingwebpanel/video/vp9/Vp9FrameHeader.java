package org.duckdns.hjow.swingwebpanel.video.vp9;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Reads Profile 0 and Profile 2 frame headers and validates the partition and tile extents.
 * The caller refreshes reference slots separately, after accepting the frame.
 * <p>
 * Profile 0과 Profile 2 프레임 헤더를 읽고 파티션과 타일 범위를 검증한다.
 * 참조 슬롯 갱신은 호출자가 프레임을 수락한 뒤 별도로 한다.
 */
final class Vp9FrameHeader {

    /** Color configuration retained across references in a 4:2:0 stream. / 4:2:0 스트림의 참조 화면에 보관하는 색 설정. */
    static final class Color {
        /** Bit depth of each plane. / 각 평면의 비트 깊이. */
        final int depth;
        /** Signaled YUV color-space identifier. / 스트림에 기록한 YUV 색 공간 번호. */
        final int space;
        /** Whether samples use the full range. / 표본이 전체 범위를 사용하는지 여부. */
        final boolean fullRange;

        /** Creates a color configuration for retained frames. / 보관할 프레임의 색 설정을 만든다.
         * @param depth sample bit depth / 표본의 비트 깊이
         * @param space color-space identifier / 색 공간 번호
         * @param fullRange whether samples use the full range / 전체 범위를 쓰는지 여부 */
        Color(int depth, int space, boolean fullRange) {
            this.depth = depth;
            this.space = space;
            this.fullRange = fullRange;
        }
    }

    /** Default color configuration of a Profile 0 intra-only frame. / Profile 0 인트라 전용 프레임의 기본 색 설정. */
    private static final Color INTRA_PROFILE_ZERO = new Color(8, 1, false);

    /** Dimensions and color information retained in reference slots. / 참조 슬롯에 보존하는 화면 크기와 색 정보. */
    static final class Size {
        /** Coded horizontal dimension. / 부호화 가로 크기. */
        final int width;
        /** Coded vertical dimension. / 부호화 세로 크기. */
        final int height;
        /** Display width. / 표시 너비. */
        final int renderWidth;
        /** Display height. / 표시 높이. */
        final int renderHeight;
        /** Color settings of this coded picture. / 이 부호화 화면의 색 설정. */
        final Color color;

        /** Creates a coded and display size. / 부호화 크기와 표시 크기를 만든다.
         * @param width coded width / 부호화 너비
         * @param height coded height / 부호화 높이
         * @param renderWidth display width / 표시 너비
         * @param renderHeight display height / 표시 높이
         * @param color decoded color configuration / 해석된 색 설정
         */
        Size(int width, int height, int renderWidth, int renderHeight, Color color) {
            this.width = width;
            this.height = height;
            this.renderWidth = renderWidth;
            this.renderHeight = renderHeight;
            this.color = color;
        }
    }

    /** Profile signaled by the current packet member. / 현재 패킷 프레임에 기록한 프로파일. */
    int profile;
    /** Key-frame flag. / 키 프레임 플래그. */
    boolean key;
    /** Whether the frame is shown. / 프레임이 표시되는지 여부. */
    boolean show;
    /** Whether decoding can proceed without past entropy state. / 이전 엔트로피 상태 없이 복호할 수 있는지 여부. */
    boolean errorResilient;
    /** Probability contexts reset by an intra-only frame. / 인트라 전용 프레임이 초기화할 확률 문맥. */
    int resetContext;
    /** Probability context signaled in the header. / 헤더에 명시한 확률 문맥. */
    int contextIndex;
    /** Whether to store the frame's resulting probability context. / 프레임의 결과 확률 문맥을 저장하는지 여부. */
    boolean refreshContext;
    /** Whether probability adaptation from tile symbols is disabled. / 타일 심볼에 따른 확률 적응이 꺼져 있는지 여부. */
    boolean parallelContext;
    /** Reference to display directly, or -1. / 직접 표시할 참조 슬롯 또는 -1. */
    int showExisting = -1;
    /** Coded and rendered size. / 부호화 크기와 표시 크기. */
    Size size;
    /** Mask of the reference slots refreshed on acceptance. / 프레임 수락 시 갱신할 참조 슬롯 마스크. */
    int refreshMask;
    /** Whether tile syntax uses intra-only modes. / 타일 구문이 인트라 전용 모드를 쓰는지 여부. */
    boolean intra;
    /** Whether the frame uses lossless transforms. / 프레임이 무손실 변환을 사용하는지 여부. */
    boolean lossless;
    /** Segmentation features and map updates. / 세그먼트 특성과 맵 갱신 정보. */
    Vp9Segments segments;
    /** Deblocking level in the uncompressed header. / 비압축 헤더의 블록 경계 필터 강도. */
    int filterLevel;
    /** Sharpness adjustment of deblocking thresholds. / 블록 경계 필터 임계값의 선명도 조정. */
    int filterSharpness;
    /** Whether reference and mode deltas modify the filter level. / 참조와 모드 변화량이 필터 강도를 바꾸는지 여부. */
    boolean filterDeltasEnabled;
    /** References' filter offsets, or the default offsets after a key frame. / 참조별 필터 오프셋 또는 키 프레임 이후의 기본값. */
    final int[] filterReferenceDeltas = { 1, 0, -1, -1 };
    /** Mode filter offsets. / 모드별 필터 오프셋. */
    final int[] filterModeDeltas = new int[2];
    /** Base quantizer index. / 기본 양자화 번호. */
    int baseQuantizer;
    /** Luma DC quantizer delta. / 휘도 DC 양자화 변화량. */
    int lumaDc;
    /** Chroma DC quantizer delta. / 색차 DC 양자화 변화량. */
    int chromaDc;
    /** Chroma AC quantizer delta. / 색차 AC 양자화 변화량. */
    int chromaAc;
    /** Whether the interpolation filter is selected for each block. / 블록마다 보간 필터를 선택하는지 여부. */
    boolean switchableFilter;
    /** Fixed interpolation filter: regular, smooth, sharp or bilinear. / 고정 보간 필터: 일반, 부드러움, 선명함 또는 쌍선형. */
    int interpolationFilter;
    /** Slot indexes for LAST, GOLDEN and ALTREF, in that order. / LAST, GOLDEN, ALTREF 순서의 참조 슬롯 번호. */
    final int[] referenceSlots = new int[3];
    /** Sign biases for LAST, GOLDEN and ALTREF. / LAST, GOLDEN, ALTREF의 부호 편향. */
    final boolean[] signBias = new boolean[3];
    /** Whether motion vectors may use high-precision fractions. / 움직임 벡터에 고정밀 소수부를 허용하는지 여부. */
    boolean highPrecision;
    /** Whether the reference sign biases permit compound inter prediction. / 참조 부호 편향이 복합 인터 예측을 허용하는지 여부. */
    boolean compoundAllowed;
    /** Offset of the encoded probability updates. / 압축 확률 갱신의 오프셋. */
    int compressedStart;
    /** Exclusive end of the encoded probability updates. / 압축 확률 갱신의 끝 위치(미포함). */
    int compressedEnd;
    /** Exclusive tile spans by decode order. / 복호 순서의 타일 범위. */
    int[] tileEnds = new int[0];
    /** Offsets of tiles, after their size fields. / 크기 필드 뒤 타일 오프셋. */
    int[] tileStarts = new int[0];
    /** Log2 of the number of tile columns. / 타일 열 수의 로그2. */
    int tileColumns;
    /** Log2 of the number of tile rows. / 타일 행 수의 로그2. */
    int tileRows;

    /** Creates an empty header record for the parser. / 파서를 위한 빈 헤더 레코드를 만든다. */
    private Vp9FrameHeader() {
    }

    /**
     * Parses the syntax at a previously validated coded frame boundary.
     * <p>
     * 검증한 부호화 프레임 경계 안에서 구문을 읽는다.
     * @param data packet containing the frame / 프레임을 가진 패킷
     * @param start frame start / 프레임 시작
     * @param end exclusive frame end / 프레임 끝(미포함)
     * @param references sizes of eight previously accepted reference slots / 전에 수락한 8개 참조 슬롯의 크기
     * @param limits picture limits / 화면 크기 제한
     * @return parsed header / 분석한 헤더
     * @throws MediaException for invalid or unsupported data / 잘못되었거나 미지원 데이터이면
     */
    static Vp9FrameHeader parse(byte[] data, int start, int end, Size[] references, DecodeLimits limits) throws MediaException {
        return parse(data, start, end, references, limits, null);
    }

    /** Parses the header using previous filter offsets when this frame keeps persistent state.
     * 프레임이 상태를 유지하면 이전 필터 오프셋을 사용해 헤더를 읽는다.
     * @param data packet containing the frame / 프레임을 가진 패킷
     * @param start frame start / 프레임 시작
     * @param end exclusive frame end / 프레임 끝(미포함)
     * @param references sizes of eight previously accepted reference slots / 전에 수락한 8개 참조 슬롯의 크기
     * @param limits picture limits / 화면 크기 제한
     * @param previous last successfully decoded frame header or null / 마지막 복호 성공 프레임 헤더 또는 null
     * @return parsed header / 분석한 헤더
     * @throws MediaException for invalid or unsupported data / 잘못되었거나 미지원 데이터이면
     */
    static Vp9FrameHeader parse(byte[] data, int start, int end, Size[] references, DecodeLimits limits, Vp9FrameHeader previous)
            throws MediaException {
        Vp9FrameHeader header = new Vp9FrameHeader();
        Vp9Bits bits = new Vp9Bits(data, start, end);
        if (bits.read(2) != 2) {
            throw new MediaException(MediaException.Kind.CORRUPT, "invalid VP9 frame marker");
        }
        header.profile = bits.read(1) | (bits.read(1) << 1);
        if (header.profile != 0 && header.profile != 2) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "VP9 header requires Profile 0 or Profile 2");
        }
        // 기존 화면을 표시하는 프레임에는 압축 헤더와 타일이 없다.
        if (bits.flag()) {
            header.show = true;
            header.showExisting = bits.read(3);
            header.size = reference(references, header.showExisting);
            for (int offset = bits.align(); offset < end; offset++) { // 남은 패딩은 바이트 단위로도 0이어야 한다.
                if (data[offset] != 0) {
                    throw new MediaException(MediaException.Kind.CORRUPT, "invalid VP9 show-existing padding");
                }
            }
            return header;
        }
        header.key = !bits.flag();
        header.show = bits.flag();
        header.errorResilient = bits.flag();
        header.frameSize(bits, references, previous);
        limits.checkImageSize(header.size.width, header.size.height);
        // 확률 문맥 선택 뒤의 필터, 양자화, 세그먼트, 타일 헤더를 읽어 파티션 경계에 도달한다.
        header.refreshContext = !header.errorResilient && bits.flag();
        header.parallelContext = header.errorResilient || bits.flag();
        header.contextIndex = bits.read(2);
        if (previous != null && !header.intra && !header.errorResilient) { // 독립적이지 않은 프레임은 필터 변화량을 상속한다.
            System.arraycopy(previous.filterReferenceDeltas, 0, header.filterReferenceDeltas, 0, header.filterReferenceDeltas.length);
            System.arraycopy(previous.filterModeDeltas, 0, header.filterModeDeltas, 0, header.filterModeDeltas.length);
        }
        header.loopFilter(bits);
        header.quantization(bits);
        header.segments = Vp9Segments.read(bits, previous != null && !header.intra && !header.errorResilient ? previous.segments : null);
        header.readTileLayout(bits);
        int headerLength = bits.read(16);
        header.compressedStart = bits.align();
        if (headerLength == 0 || headerLength >= end - header.compressedStart) {
            throw new MediaException(MediaException.Kind.CORRUPT, "VP9 compressed header exceeds frame");
        }
        header.compressedEnd = header.compressedStart + headerLength;
        header.readTiles(data, end, 1 << (header.tileColumns + header.tileRows));
        return header;
    }

    /** Applies the reference-slot updates for an accepted frame. / 수락한 프레임의 참조 슬롯 갱신을 적용한다.
     * @param references sizes in the reference slot table / 참조 슬롯 표의 크기
     */
    void refreshReferences(Size[] references) {
        for (int slot = 0; slot < references.length; slot++) { // 마스크가 지정한 슬롯만 교체한다.
            if ((refreshMask & (1 << slot)) != 0) {
                references[slot] = size;
            }
        }
    }

    /** Reads key, intra-only or inter-frame size and reference information. / 키, 인트라 전용 또는 인터 프레임의 크기와 참조 정보를 읽는다.
     * @param bits frame input / 프레임 입력
     * @param references current reference table / 현재 참조 표
     * @param previous prior coded frame, if available / 직전 부호화 화면. 없을 수 있음
     * @throws MediaException for invalid input / 입력이 잘못되었으면
     */
    private void frameSize(Vp9Bits bits, Size[] references, Vp9FrameHeader previous) throws MediaException {
        if (key) {
            intra = true;
            sync(bits);
            size = readSize(bits, null, colorConfig(bits));
            refreshMask = 255;
            return;
        }
        intra = !show && bits.flag();
        resetContext = errorResilient ? 0 : bits.read(2);
        if (intra) {
            sync(bits);
            Color color = profile == 0 ? INTRA_PROFILE_ZERO : colorConfig(bits);
            refreshMask = bits.read(8);
            size = readSize(bits, null, color);
            return;
        }
        refreshMask = bits.read(8);
        Size[] selected = new Size[3];
        for (int i = 0; i < selected.length; i++) { // LAST, GOLDEN, ALTREF 세 슬롯과 움직임 방향 플래그를 읽는다.
            referenceSlots[i] = bits.read(3);
            selected[i] = reference(references, referenceSlots[i]);
            signBias[i] = bits.flag();
        }
        Color color = previous == null ? selected[0].color : previous.size.color;
        // 새 색 설정이 없는 인터 프레임의 프로파일과 세 참조의 색 구성은 현재 시퀀스와 일치해야 한다.
        if ((profile == 0) != (color.depth == 8)) {
            throw new MediaException(MediaException.Kind.CORRUPT, "VP9 inter profile differs from the current color configuration");
        }
        // 선택한 참조마다 비트 깊이와 색 공간을 대조한다.
        for (Size candidate : selected) {
            if (candidate.color.depth != color.depth || candidate.color.space != color.space) {
                throw new MediaException(MediaException.Kind.CORRUPT, "VP9 inter reference has a different color configuration");
            }
        }
        compoundAllowed = signBias[0] != signBias[1] || signBias[0] != signBias[2];
        Size inherited = null;
        for (Size candidate : selected) { // 처음 선택된 참조에서 크기를 얻거나 명시 크기를 읽는다.
            if (bits.flag()) {
                inherited = candidate;
                break;
            }
        }
        size = readSize(bits, inherited, color);
        highPrecision = bits.flag();
        switchableFilter = bits.flag();
        if (!switchableFilter) {
            int value = bits.read(2);
            interpolationFilter = value < 2 ? 1 - value : value;
        }
    }

    /** Reads the Profile 0 or Profile 2 color configuration before frame dimensions.
     * 프레임 크기 앞의 Profile 0 또는 Profile 2 색 설정을 읽는다.
     * @param bits frame input / 프레임 입력
     * @return decoded color configuration / 해석한 색 설정
     * @throws MediaException if the fields are truncated or inconsistent / 필드가 잘렸거나 일치하지 않으면 */
    private Color colorConfig(Vp9Bits bits) throws MediaException {
        int depth = 8;
        if (profile == 2) {
            depth = bits.flag() ? 12 : 10;
        }
        int space = bits.read(3);
        // 두 프로파일 모두 4:2:0이므로 예약 값이나 RGB는 허용하지 않는다.
        if (space >= 6) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "invalid VP9 4:2:0 color space");
        }
        return new Color(depth, space, bits.flag());
    }

    /** Checks the fixed 24-bit sync code. / 고정된 24비트 동기화 코드를 확인한다.
     * @param bits input / 입력
     * @throws MediaException for an invalid sync code / 동기화 코드가 잘못되었으면
     */
    private static void sync(Vp9Bits bits) throws MediaException {
        if (bits.read(24) != 0x498342) {
            throw new MediaException(MediaException.Kind.CORRUPT, "invalid VP9 frame sync code");
        }
    }

    /** Gets the dimensions of an occupied reference slot. / 데이터가 있는 참조 슬롯의 크기를 가져온다.
     * @param references reference slots / 참조 슬롯
     * @param slot slot index / 슬롯 번호
     * @return stored size / 저장한 크기
     * @throws MediaException if the reference is unavailable / 해당 참조가 없으면
     */
    private static Size reference(Size[] references, int slot) throws MediaException {
        Size found = references[slot];
        if (found == null) {
            throw new MediaException(MediaException.Kind.CORRUPT, "missing VP9 reference frame " + slot);
        }
        return found;
    }

    /** Reads the coded and render dimensions. / 부호화 크기와 표시 크기를 읽는다.
     * @param bits frame input / 프레임 입력
     * @param reference inherited coded size or null / 상속한 부호화 크기 또는 null
     * @param color current color configuration / 현재 색 설정
     * @return the dimensions / 크기
     * @throws MediaException on truncated input / 입력이 잘렸으면
     */
    private static Size readSize(Vp9Bits bits, Size reference, Color color) throws MediaException {
        int width = reference == null ? bits.read(16) + 1 : reference.width;
        int height = reference == null ? bits.read(16) + 1 : reference.height;
        if (bits.flag()) {
            return new Size(width, height, bits.read(16) + 1, bits.read(16) + 1, color);
        }
        return new Size(width, height, width, height, color);
    }

    /** Reads the filter level, sharpness and optional loop-filter deltas. / 필터 강도, 선명도와 선택적 필터 변화량을 읽는다.
     * @param bits header reader / 헤더 판독기
     * @throws MediaException if fields are truncated / 필드가 잘렸으면
     */
    private void loopFilter(Vp9Bits bits) throws MediaException {
        filterLevel = bits.read(6);
        filterSharpness = bits.read(3);
        filterDeltasEnabled = bits.flag();
        if (filterDeltasEnabled && bits.flag()) { // 갱신이 표시된 오프셋에 새 값을 적용한다.
            readFilterDeltas(bits, filterReferenceDeltas);
            readFilterDeltas(bits, filterModeDeltas);
        }
    }

    /** Applies each signaled delta to its previous value. / 갱신이 표시된 변화량에만 부호 있는 새 값을 적용한다.
     * @param bits header reader / 헤더 판독기
     * @param deltas previous deltas updated in place / 제자리에서 갱신할 이전 변화량
     * @throws MediaException if fields are truncated / 필드가 잘렸으면
     */
    private static void readFilterDeltas(Vp9Bits bits, int[] deltas) throws MediaException {
        for (int i = 0; i < deltas.length; i++) { // 참조 또는 모드 순서로 선택적 변화량을 읽는다.
            if (bits.flag()) {
                deltas[i] = bits.signed(6);
            }
        }
    }

    /** Reads the base quantizer and optional quantizer deltas. / 기본 양자화와 선택적 양자화 변화량을 읽는다.
     * @param bits header reader / 헤더 판독기
     * @throws MediaException if fields are truncated / 필드가 잘렸으면
     */
    private void quantization(Vp9Bits bits) throws MediaException {
        baseQuantizer = bits.read(8);
        lumaDc = bits.flag() ? bits.signed(4) : 0;
        chromaDc = bits.flag() ? bits.signed(4) : 0;
        chromaAc = bits.flag() ? bits.signed(4) : 0;
        lossless = baseQuantizer == 0 && lumaDc == 0 && chromaDc == 0 && chromaAc == 0;
    }

    /** Reads the tile grid shape from the superblock-aligned width and row flags. / 슈퍼블록 단위 가로 크기와 행 플래그에서 타일 격자 모양을 읽는다.
     * @param bits header reader / 헤더 판독기
     * @throws MediaException on invalid or truncated data / 입력이 잘못되었거나 잘렸으면
     */
    private void readTileLayout(Vp9Bits bits) throws MediaException {
        int sbCols = (size.width + 63) / 64;
        int columns = 0;
        while ((64 << columns) < sbCols) { // 최대 타일 너비에 맞는 최소 열 수를 찾는다.
            columns++;
        }
        int max = 0;
        while ((sbCols >> (max + 1)) >= 4) { // 최소 타일 너비에서 허용하는 최대 열 수를 찾는다.
            max++;
        }
        while (columns < max && bits.flag()) { // 허용하는 동안 열을 두 배로 늘린다.
            columns++;
        }
        if (columns > 6) {
            throw new MediaException(MediaException.Kind.CORRUPT, "too many VP9 tile columns");
        }
        tileColumns = columns;
        tileRows = bits.flag() ? (bits.flag() ? 2 : 1) : 0;
    }

    /** Validates tile extents without copying payloads. / 페이로드를 복사하지 않고 타일 경계를 확인한다.
     * @param data full packet / 전체 패킷
     * @param end exclusive frame end / 프레임 끝(미포함)
     * @param count number of tiles / 타일 수
     * @throws MediaException for out-of-bounds tile sizes / 타일 크기가 범위를 벗어나면
     */
    private void readTiles(byte[] data, int end, int count) throws MediaException {
        tileStarts = new int[count];
        tileEnds = new int[count];
        int pos = compressedEnd;
        for (int i = 0; i < count; i++) { // 마지막 타일 외에는 빅 엔디언 크기가 앞에 있다.
            long size = end - pos;
            if (i < count - 1) {
                if (size < 4) {
                    throw new MediaException(MediaException.Kind.CORRUPT, "truncated VP9 tile length");
                }
                size = 0;
                for (int b = 0; b < 4; b++) { // 네 바이트의 부호 없는 크기를 읽는다.
                    size = (size << 8) | (data[pos++] & 255L);
                }
            }
            if (size == 0 || size > end - pos) {
                throw new MediaException(MediaException.Kind.CORRUPT, "VP9 tile crosses frame boundary");
            }
            tileStarts[i] = pos;
            pos += (int) size;
            tileEnds[i] = pos;
        }
    }
}
