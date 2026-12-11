package org.duckdns.hjow.swingwebpanel.video.vp9;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Decodes mode, motion and quantized residual syntax for the tiles of a Profile 0 frame.
 * A transform receiver handles reconstruction after the syntax is read.
 * <p>
 * Profile 0 프레임 타일의 모드, 움직임 벡터와 양자화 잔차 구문을 복호한다.
 * 구문을 읽은 뒤에는 변환 수신기가 화면을 복원한다.
 */
final class Vp9VideoTile implements Vp9TilePartitions.BlockReader {

    /** Receives one transform block in prediction order. / 예측 순서로 변환 블록 하나를 받는다. */
    interface TransformReceiver {
        /** Predicts an inter block before applying its residuals. / 잔차를 적용하기 전에 인터 블록을 예측한다.
         * @param row mode-info row / 모드 정보 행
         * @param column mode-info column / 모드 정보 열
         * @param width coded block width / 부호화 블록 너비
         * @param height coded block height / 부호화 블록 높이
         * @param mode decoded block mode and vectors / 복호한 블록 모드와 벡터
         * @throws MediaException if prediction fails / 예측에 실패하면
         */
        void predictInter(int row, int column, int width, int height, Vp9BlockMode mode) throws MediaException;

        /** Receives the transform data and prediction mode. / 변환 데이터와 예측 모드를 받는다.
         * @param plane luma, U or V (0, 1, 2) / 휘도·U·V(0, 1, 2)
         * @param x horizontal sample coordinate / 가로 표본 좌표
         * @param y vertical sample coordinate / 세로 표본 좌표
         * @param size transform size in samples / 표본 단위 변환 크기
         * @param prediction luma or chroma intra mode, or -1 for an existing inter prediction / 휘도·색차 인트라 모드 또는 인터 예측이 있으면 -1
         * @param leftAvailable whether the transform has a left prediction neighbor / 변환에 왼쪽 이웃이 있는지 여부
         * @param notOnRight whether the transform is not on the block's right edge / 변환이 블록 오른쪽 끝에 있지 않은지 여부
         * @param type transform type / 변환 종류
         * @param segment quantizer segment / 양자화 세그먼트
         * @param residual quantized coefficients, or null if skipped / 양자화 계수 또는 스킵이면 null
         * @throws MediaException if reconstruction fails / 화면 복원 실패 시
         */
        void transform(int plane, int x, int y, int size, int prediction, boolean leftAvailable, boolean notOnRight,
                Vp9TransformCoefficients.Type type, int segment, Vp9TransformCoefficients residual) throws MediaException;
    }

    /** Luma transform axes associated with the ten intra prediction modes. / 열 가지 인트라 휘도 예측 모드의 변환 축. */
    private static final Vp9TransformCoefficients.Type[] TYPES = {
        Vp9TransformCoefficients.Type.DCT_DCT, Vp9TransformCoefficients.Type.ADST_DCT, Vp9TransformCoefficients.Type.DCT_ADST,
        Vp9TransformCoefficients.Type.DCT_DCT, Vp9TransformCoefficients.Type.ADST_ADST, Vp9TransformCoefficients.Type.ADST_DCT,
        Vp9TransformCoefficients.Type.DCT_ADST, Vp9TransformCoefficients.Type.DCT_ADST, Vp9TransformCoefficients.Type.ADST_DCT,
        Vp9TransformCoefficients.Type.ADST_ADST
    };

    /** Width in 8×8 mode-info units. / 8×8 모드 정보 단위의 너비. */
    private final int columns;
    /** Height in 8×8 mode-info units. / 8×8 모드 정보 단위의 높이. */
    private final int rows;
    /** Previously decoded block modes at each mode-info position. / 각 모드 정보 위치에서 먼저 복호한 블록 모드. */
    private final Vp9BlockMode[] modes;
    /** Nonzero context of the row above each plane. / 각 색면의 상단 0이 아닌 문맥. */
    private final boolean[][] above = new boolean[3][];
    /** Nonzero context to the left within one superblock row. / 슈퍼블록 한 행의 왼쪽 0이 아닌 문맥. */
    private final boolean[][] left = { new boolean[16], new boolean[8], new boolean[8] };
    /** Current superblock row index. / 현재 슈퍼블록 행 번호. */
    private int superblockRow = -1;
    /** Whether the frame uses lossless transforms. / 무손실 변환인지 여부. */
    private final boolean lossless;
    /** Arithmetic reader shared by the tile's partition, mode and residual syntax. / 타일의 분할·모드·잔차 구문이 공유하는 산술 판독기. */
    private Vp9BoolDecoder input;
    /** Tile mode and partition syntax. / 타일 모드·분할 구문. */
    private Vp9TileSyntax syntax;
    /** First mode-info column of the current tile. / 현재 타일의 첫 모드 정보 열. */
    private int tileLeft;
    /** Probabilities and transform mode for this frame. / 이 프레임의 확률과 변환 모드. */
    private final Vp9CompressedHeader compressed;
    /** Recipient of transforms. / 변환을 받는 쪽. */
    private final TransformReceiver receiver;
    /** Current frame header. / 현재 프레임 헤더. */
    private final Vp9FrameHeader frame;
    /** Inter reference selector for this tile. / 이 타일의 인터 참조 선택기. */
    private final Vp9InterReferences references;
    /** Motion vector predictor operating on the tile's mode grid. / 타일 모드 격자의 움직임 벡터 예측기. */
    private final Vp9MotionCandidates candidates;
    /** Prior segment map, represented by its mode cells. / 모드 셀로 나타낸 이전 세그먼트 맵. */
    private final Vp9BlockMode[] priorSegments;

    /** Allocates grid state shared by all tiles in the frame.
     * 프레임의 모든 타일이 공유할 격자 상태를 할당한다.
     * @param frame validated frame header / 검증된 프레임 헤더
     * @param compressed compressed frame header / 압축 프레임 헤더
     * @param receiver recipient of transforms / 변환을 받는 객체
     * @param previous previous block mode grid, when applicable / 적용할 경우 이전 블록 모드 격자
     * @param priorSegments previous segmentation map cells, when applicable / 적용할 경우 이전 세그먼트 맵 셀
     */
    private Vp9VideoTile(Vp9FrameHeader frame, Vp9CompressedHeader compressed, TransformReceiver receiver,
            Vp9BlockMode[] previous, Vp9BlockMode[] priorSegments) {
        this.frame = frame;
        this.compressed = compressed;
        this.receiver = receiver;
        this.priorSegments = priorSegments;
        lossless = frame.lossless;
        columns = (frame.size.width + 7) >> 3;
        rows = (frame.size.height + 7) >> 3;
        modes = new Vp9BlockMode[rows * columns];
        int padded = (columns + 7) & ~7;
        above[0] = new boolean[padded * 2];
        above[1] = new boolean[padded];
        above[2] = new boolean[padded];
        references = frame.intra ? null : new Vp9InterReferences(frame, compressed.referenceMode);
        candidates = frame.intra ? null : new Vp9MotionCandidates(frame, modes, previous);
    }

    /** Reads all tiles through their padding bits in coded order. / 부호화 순서로 모든 타일을 패딩 비트까지 읽는다.
     * @param packet encoded packet holding the frame / 프레임을 담은 부호화 패킷
     * @param frame the uncompressed header / 비압축 헤더
     * @param compressed the compressed frame header / 압축 프레임 헤더
     * @param receiver recipient of transforms / 변환을 받는 객체
     * @param previous previous block mode grid, when applicable / 적용할 경우 이전 블록 모드 격자
     * @param priorSegments previous segmentation map cells, when applicable / 적용할 경우 이전 세그먼트 맵 셀
     * @param counts probability observations or null / 확률 관측치 또는 null
     * @return modes in raster order on the frame's 8×8 grid / 프레임 8×8 격자의 래스터 순서 모드
     * @throws MediaException if the tile cannot be decoded / 타일을 복호할 수 없으면
     */
    static Vp9BlockMode[] decode(byte[] packet, Vp9FrameHeader frame, Vp9CompressedHeader compressed, TransformReceiver receiver,
            Vp9BlockMode[] previous, Vp9BlockMode[] priorSegments, Vp9ProbabilityCounts counts)
            throws MediaException {
        Vp9VideoTile tile = new Vp9VideoTile(frame, compressed, receiver, previous, priorSegments);
        Vp9TilePartitions partitions = new Vp9TilePartitions(frame.size.width, frame.size.height);
        int horizontal = 1 << frame.tileColumns;
        for (int i = 0; i < frame.tileStarts.length; i++) { // 타일 행·열은 차례대로 진행하며 위쪽 문맥을 유지한다.
            int row = i / horizontal;
            int column = i % horizontal;
            int left = tileOffset(column, tile.columns, frame.tileColumns);
            int right = tileOffset(column + 1, tile.columns, frame.tileColumns);
            tile.tileLeft = left;
            tile.superblockRow = -1;
            if (tile.candidates != null) {
                tile.candidates.tileColumns(left, right);
            }
            tile.input = new Vp9BoolDecoder(packet, frame.tileStarts[i], frame.tileEnds[i], counts);
            tile.syntax = new Vp9TileSyntax(tile.input, frame.intra, compressed.probabilities);
            partitions.walk(tileOffset(row, tile.rows, frame.tileRows), tileOffset(row + 1, tile.rows, frame.tileRows),
                    left, right, tile.syntax, tile);
            tile.input.finish();
        }
        return tile.modes;
    }

    /** Returns a tile boundary aligned to superblock units. / 슈퍼블록 단위에 맞춘 타일 경계를 반환한다.
     * @param tile tile row or column boundary index / 타일 행 또는 열 경계 번호
     * @param cells frame dimension in mode-info cells / 모드 정보 셀 단위의 프레임 크기
     * @param logTiles base-2 logarithm of the number of tiles on this axis / 이 축의 타일 수 로그2
     * @return boundary position in mode-info cells / 모드 정보 셀 단위의 경계 위치
     */
    private static int tileOffset(int tile, int cells, int logTiles) {
        return Math.min(cells, (tile * ((cells + 7) >> 3) >> logTiles) << 3);
    }

    /** Decodes one leaf mode and the three planes' residuals. / 잎 하나의 모드와 세 색면 잔차를 복호한다. */
    public void readBlock(int row, int column, int width, int height) throws MediaException {
        if (superblockRow != (row >> 3)) {
            superblockRow = row >> 3;
            for (boolean[] plane : left) { // 새 슈퍼블록 행에서 왼쪽 계수 문맥을 비운다.
                Arrays.fill(plane, false);
            }
        }
        int index = row * columns + column;
        Vp9BlockMode upper = row == 0 ? null : modes[index - columns];
        Vp9BlockMode side = column == tileLeft ? null : modes[index - 1];
        int blockRows = Math.max(1, height / 8);
        int blockColumns = Math.max(1, width / 8);
        int endRow = Math.min(rows, row + blockRows);
        int endColumn = Math.min(columns, column + blockColumns);
        Vp9Segments segments = frame.segments;
        boolean temporal = segments.temporal && !frame.intra;
        int context = (upper != null && upper.segmentPredicted ? 1 : 0) + (side != null && side.segmentPredicted ? 1 : 0);
        boolean predicted = temporal && input.bit(segments.prediction[context]) != 0;
        int segment = 0;
        if (segments.enabled) { // 헤더에 따라 트리에서 읽거나 이전 맵에서 복원한다.
            if (segments.update && !predicted) {
                segment = readSegment(segments.tree);
            } else if (!frame.intra && priorSegments != null) {
                segment = previousSegment(row, column, endRow, endColumn);
            }
        }
        boolean forcedSkip = segments.feature(segment, Vp9Segments.SKIP) != Vp9Segments.UNSET;
        int forcedReference = frame.intra ? Vp9Segments.UNSET : segments.feature(segment, Vp9Segments.REFERENCE);
        Vp9BlockMode mode = Vp9BlockMode.readFlags(syntax, width, height, compressed.transformMode, upper, side, forcedSkip, forcedReference);
        mode.segment = segment;
        mode.segmentPredicted = predicted;
        if (mode.inter) {
            if (forcedReference == Vp9Segments.UNSET) {
                references.read(syntax, mode, upper, side);
            } else {
                mode.first = forcedReference;
            }
            readInter(row, column, width, height, mode, upper, side, forcedSkip);
            receiver.predictInter(row, column, width, height, mode);
        } else {
            mode.readIntra(syntax, width, height, upper, side);
        }
        int w = mode.width;
        int h = mode.height;
        for (int y = row; y < endRow; y++) { // 모드를 블록의 유효 8×8 범위에 반영한다.
            Arrays.fill(modes, y * columns + column, y * columns + endColumn, mode);
        }
        boolean lumaResidual = readPlane(0, row * 2, column * 2, w / 4, h / 4, mode);
        boolean uResidual = readPlane(1, row, column, w / 8, h / 8, mode);
        boolean vResidual = readPlane(2, row, column, w / 8, h / 8, mode);
        if (mode.inter && width >= 8 && height >= 8 && !lumaResidual && !uResidual && !vResidual) {
            // 세 색면 모두 잔차가 없으면 이후 문맥과 경계 필터에서 스킵으로 취급한다.
            mode.skip = true;
        }
    }

    /** Reads one of eight segment leaves. / 세그먼트 잎 여덟 개 중 하나를 읽는다.
     * @param tree seven node probabilities / 노드의 확률 일곱 개
     * @return segment identification / 세그먼트 식별자
     * @throws MediaException if the tile is truncated / 타일이 잘렸으면
     */
    private int readSegment(int[] tree) throws MediaException {
        int node = 0;
        while (node < tree.length) { // 세 층의 이진 트리를 따라 세그먼트 번호를 복호한다.
            node = 2 * node + 1 + input.bit(tree[node]);
        }
        return node - tree.length;
    }

    /** Finds the minimum segment covered by the block on the previous frame. / 이전 프레임에서 블록이 덮었던 세그먼트의 최솟값을 찾는다.
     * @param row first covered mode-info row / 첫 피복 모드 정보 행
     * @param column first covered mode-info column / 첫 피복 모드 정보 열
     * @param endRow exclusive mode-info row end / 모드 정보 행의 끝(미포함)
     * @param endColumn exclusive mode-info column end / 모드 정보 열의 끝(미포함)
     * @return segment ID of the previous area / 이전 영역의 세그먼트 식별자
     */
    private int previousSegment(int row, int column, int endRow, int endColumn) {
        int segment = Vp9Segments.COUNT - 1;
        for (int y = row; y < endRow && segment > 0; y++) { // 부분 블록의 화면 안쪽 범위만 검색한다.
            for (int x = column; x < endColumn && segment > 0; x++) { // 0에 도달하면 더 작은 세그먼트는 없다.
                segment = Math.min(segment, priorSegments[y * columns + x].segment);
            }
        }
        return segment;
    }

    /** Reads inter prediction modes, interpolation and the referenced vectors. / 인터 예측 모드, 보간 필터와 해당 참조 벡터를 읽는다.
     * @param row mode-info row / 모드 정보 행
     * @param column mode-info column / 모드 정보 열
     * @param width coded block width / 부호화 블록 너비
     * @param height coded block height / 부호화 블록 높이
     * @param mode current inter block / 현재 인터 블록
     * @param above upper block or null / 위쪽 블록 또는 null
     * @param left left block or null / 왼쪽 블록 또는 null
     * @param zeroMotion whether a segment suppresses inter motion / 세그먼트에 따라 인터 움직임을 생략하는지 여부
     * @throws MediaException when an inter symbol cannot be read / 인터 심볼을 읽을 수 없으면
     */
    private void readInter(int row, int column, int width, int height, Vp9BlockMode mode, Vp9BlockMode above, Vp9BlockMode left,
            boolean zeroMotion)
            throws MediaException {
        int refs = mode.second == 0 ? 1 : 2;
        Vp9MotionCandidates.Selection[] normal = new Vp9MotionCandidates.Selection[refs];
        normal[0] = candidates.find(row, column, width, height, mode.first, -1);
        if (refs == 2) {
            normal[1] = candidates.find(row, column, width, height, mode.second, -1);
        }
        boolean small = width < 8 || height < 8;
        int context = normal[0].context;
        int fullMode = zeroMotion ? Vp9BlockMode.ZERO_MV : small ? -1 : syntax.interMode(context);
        mode.filter = frame.switchableFilter ? syntax.interpolation(above, left) : frame.interpolationFilter;
        int w = Math.min(2, width / 4);
        int h = Math.min(2, height / 4);
        mode.motion = new Vp9MotionVector[refs][4];
        for (int y = 0; y < 2; y += h) { // 서브블록마다 모드와 움직임 벡터를 한 번 읽는다.
            for (int x = 0; x < 2; x += w) {
                int sub = 2 * y + x;
                int code = small && !zeroMotion ? syntax.interMode(context) : fullMode;
                for (int ref = 0; ref < refs; ref++) { // 참조마다 최근접·차선 또는 명시 벡터를 선택한다.
                    Vp9MotionCandidates.Selection pair = normal[ref];
                    if (small && (code == Vp9BlockMode.NEAREST || code == Vp9BlockMode.NEAR)) {
                        Vp9MotionCandidates.Selection outside = candidates.find(row, column, width, height, ref == 0 ? mode.first : mode.second, sub);
                        pair = Vp9MotionCandidates.forSubblock(outside, mode.motion[ref], sub);
                    }
                    Vp9MotionVector value;
                    if (code == Vp9BlockMode.NEW_MV) {
                        value = Vp9MotionVector.read(input, compressed.probabilities, pair.vectors[0], frame.highPrecision);
                    } else if (code == Vp9BlockMode.ZERO_MV) {
                        value = Vp9MotionVector.ZERO;
                    } else {
                        value = pair.vectors[code - Vp9BlockMode.NEAREST];
                    }
                    for (int r = y; r < y + h; r++) { // 선택 벡터를 이 서브블록이 덮는 범위에 기록한다.
                        Arrays.fill(mode.motion[ref], r * 2 + x, r * 2 + x + w, value);
                    }
                }
                for (int r = y; r < y + h; r++) { // 가장 오른쪽 아래 모드도 이웃 문맥 계산에 보관한다.
                    Arrays.fill(mode.luma, r * 2 + x, r * 2 + x + w, code);
                }
            }
        }
    }

    /** Reads transforms in raster order within one plane of the leaf. / 잎의 한 색면에서 래스터 순서로 변환을 읽는다.
     * @param plane plane index / 색면 번호
     * @param row start row in units of four samples / 네 표본 단위 시작 행
     * @param column start column in units of four samples / 네 표본 단위 시작 열
     * @param width width in units of four samples / 네 표본 단위 너비
     * @param height height in units of four samples / 네 표본 단위 높이
     * @param mode block mode / 블록 모드
     * @return whether any transform has coefficients / 계수를 복호한 변환이 있는지 여부
     * @throws MediaException for invalid coefficients / 계수가 잘못되었으면
     */
    private boolean readPlane(int plane, int row, int column, int width, int height, Vp9BlockMode mode) throws MediaException {
        boolean chroma = plane != 0;
        int planeColumns = chroma ? columns : columns * 2;
        int planeRows = chroma ? rows : rows * 2;
        int tx = Math.min(mode.transform, Integer.numberOfTrailingZeros(Math.min(width, height)));
        int units = 1 << tx;
        boolean anyResidual = false;
        int y = 0;
        for (; y < height; y += units) { // 이 색면에서 변환 블록을 왼쪽 위부터 읽는다.
            for (int x = 0; x < width; x += units) {
                int atX = column + x;
                int atY = row + y;
                int leftOffset = atY & (left[plane].length - 1);
                boolean nonzero = false;
                if (atX < planeColumns && atY < planeRows) {
                    int prediction = mode.inter ? -1 : chroma ? mode.chroma : mode.luma[(y & 1) * 2 + (x & 1)];
                    Vp9TransformCoefficients.Type type = mode.inter || chroma || lossless || tx == 3 ? TYPES[0] : TYPES[prediction];
                    Vp9TransformCoefficients residual = null;
                    if (!mode.skip) {
                        int context = (any(above[plane], atX, Math.min(units, planeColumns - atX)) ? 1 : 0)
                                + (any(left[plane], leftOffset, Math.min(units, planeRows - atY)) ? 1 : 0);
                        residual = Vp9TransformCoefficients.read(input, compressed.probabilities, tx, type, chroma, mode.inter, context,
                                frame.size.color.depth);
                        nonzero = residual.end > 0;
                        anyResidual |= nonzero;
                    }
                    boolean leftAvailable = atX > tileLeft * (chroma ? 1 : 2);
                    receiver.transform(plane, atX * 4, atY * 4, units * 4, prediction, leftAvailable, x + units < width, type, mode.segment, residual);
                }
                Arrays.fill(above[plane], atX, atX + units, nonzero);
                Arrays.fill(left[plane], leftOffset, leftOffset + units, nonzero);
            }
        }
        return anyResidual;
    }

    /** Checks for a nonzero coefficient context within a contiguous interval. / 연속 범위에 0이 아닌 계수 문맥이 있는지 확인한다.
     * @param contexts adjacent contexts / 이웃 문맥
     * @param start first context / 첫 문맥 위치
     * @param count context count / 문맥 수
     * @return true if any context is nonzero / 0이 아닌 문맥이 있으면 true
     */
    private static boolean any(boolean[] contexts, int start, int count) {
        for (int i = start; i < start + count; i++) { // 하나라도 0이 아닌 문맥이 있는지 확인한다.
            if (contexts[i]) {
                return true;
            }
        }
        return false;
    }
}
