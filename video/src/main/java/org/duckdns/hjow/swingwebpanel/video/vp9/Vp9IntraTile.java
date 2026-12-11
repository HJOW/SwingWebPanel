package org.duckdns.hjow.swingwebpanel.video.vp9;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Decodes mode and quantized residual syntax for a single unsegmented intra tile in Profile 0.
 * A transform receiver handles reconstruction after the syntax is read.
 * <p>
 * Profile 0에서 세그먼트가 없는 인트라 단일 타일의 모드와 양자화 잔차 구문을 복호한다.
 * 구문을 읽은 뒤에는 변환 수신기가 화면을 복원한다.
 */
final class Vp9IntraTile implements Vp9TilePartitions.BlockReader {

    /** Receives one transform block in prediction order. / 예측 순서로 변환 블록 하나를 받는다. */
    interface TransformReceiver {
        /** Receives the transform data and prediction mode. / 변환 데이터와 예측 모드를 받는다.
         * @param plane luma, U or V (0, 1, 2) / 휘도·U·V(0, 1, 2)
         * @param x horizontal sample coordinate / 가로 표본 좌표
         * @param y vertical sample coordinate / 세로 표본 좌표
         * @param size transform size in samples / 표본 단위 변환 크기
         * @param prediction luma or chroma prediction mode / 휘도 또는 색차 예측 모드
         * @param notOnRight whether the transform is not on the block's right edge / 변환이 블록 오른쪽 끝에 있지 않은지 여부
         * @param type transform type / 변환 종류
         * @param residual quantized coefficients, or null if skipped / 양자화 계수 또는 스킵이면 null
         * @throws MediaException if reconstruction fails / 화면 복원 실패 시
         */
        void transform(int plane, int x, int y, int size, int prediction, boolean notOnRight, Vp9TransformCoefficients.Type type,
                Vp9TransformCoefficients residual) throws MediaException;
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
    private final Vp9BoolDecoder input;
    /** Tile mode and partition syntax. / 타일 모드·분할 구문. */
    private final Vp9TileSyntax syntax;
    /** Probabilities and transform mode for this frame. / 이 프레임의 확률과 변환 모드. */
    private final Vp9CompressedHeader compressed;
    /** Recipient of transforms. / 변환을 받는 쪽. */
    private final TransformReceiver receiver;

    /** Allocates one tile's contexts after the caller checks its header.
     * 호출자가 헤더를 확인한 뒤 타일 한 개의 문맥을 할당한다.
     * @param frame validated frame header / 검증된 프레임 헤더
     * @param input tile entropy reader / 타일 엔트로피 판독기
     * @param compressed compressed frame header / 압축 프레임 헤더
     * @param receiver recipient of transforms / 변환을 받는 객체
     */
    private Vp9IntraTile(Vp9FrameHeader frame, Vp9BoolDecoder input, Vp9CompressedHeader compressed, TransformReceiver receiver) {
        this.input = input;
        this.compressed = compressed;
        this.receiver = receiver;
        lossless = frame.lossless;
        columns = (frame.size.width + 7) >> 3;
        rows = (frame.size.height + 7) >> 3;
        modes = new Vp9BlockMode[rows * columns];
        int padded = (columns + 7) & ~7;
        above[0] = new boolean[padded * 2];
        above[1] = new boolean[padded];
        above[2] = new boolean[padded];
        syntax = new Vp9TileSyntax(input, true, compressed.probabilities);
    }

    /** Reads one full intra tile through its padding bits. / 인트라 타일 하나를 패딩 비트까지 읽는다.
     * @param packet encoded packet holding the frame / 프레임을 담은 부호화 패킷
     * @param frame the uncompressed header / 비압축 헤더
     * @param compressed the compressed frame header / 압축 프레임 헤더
     * @param receiver recipient of transforms / 변환을 받는 객체
     * @return modes in raster order on the frame's 8×8 grid / 프레임 8×8 격자의 래스터 순서 모드
     * @throws MediaException if the frame cannot be read by this intra path / 인트라 경로에서 프레임을 읽을 수 없으면
     */
    static Vp9BlockMode[] decode(byte[] packet, Vp9FrameHeader frame, Vp9CompressedHeader compressed, TransformReceiver receiver)
            throws MediaException {
        if (!frame.intra || frame.segmented || frame.tileStarts.length != 1) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "the VP9 intra path requires one unsegmented tile");
        }
        Vp9BoolDecoder input = new Vp9BoolDecoder(packet, frame.tileStarts[0], frame.tileEnds[0]);
        Vp9IntraTile tile = new Vp9IntraTile(frame, input, compressed, receiver);
        Vp9TilePartitions partitions = new Vp9TilePartitions(frame.size.width, frame.size.height);
        partitions.walk(0, tile.rows, 0, tile.columns, tile.syntax, tile);
        input.finish();
        return tile.modes;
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
        Vp9BlockMode side = column == 0 ? null : modes[index - 1];
        Vp9BlockMode mode = Vp9BlockMode.readFlags(syntax, width, height, compressed.transformMode, upper, side);
        mode.readIntra(syntax, width, height, upper, side);
        int w = mode.width;
        int h = mode.height;
        int endColumn = Math.min(columns, column + w / 8);
        int endRow = Math.min(rows, row + h / 8);
        for (int y = row; y < endRow; y++) { // 모드를 블록의 유효 8×8 범위에 반영한다.
            Arrays.fill(modes, y * columns + column, y * columns + endColumn, mode);
        }
        readPlane(0, row * 2, column * 2, w / 4, h / 4, mode);
        readPlane(1, row, column, w / 8, h / 8, mode);
        readPlane(2, row, column, w / 8, h / 8, mode);
    }

    /** Reads transforms in raster order within one plane of the leaf. / 잎의 한 색면에서 래스터 순서로 변환을 읽는다.
     * @param plane plane index / 색면 번호
     * @param row start row in units of four samples / 네 표본 단위 시작 행
     * @param column start column in units of four samples / 네 표본 단위 시작 열
     * @param width width in units of four samples / 네 표본 단위 너비
     * @param height height in units of four samples / 네 표본 단위 높이
     * @param mode block mode / 블록 모드
     * @throws MediaException for invalid coefficients / 계수가 잘못되었으면
     */
    private void readPlane(int plane, int row, int column, int width, int height, Vp9BlockMode mode) throws MediaException {
        boolean chroma = plane != 0;
        int planeColumns = chroma ? columns : columns * 2;
        int planeRows = chroma ? rows : rows * 2;
        int tx = Math.min(mode.transform, Integer.numberOfTrailingZeros(Math.min(width, height)));
        int units = 1 << tx;
        int y = 0;
        for (; y < height; y += units) { // 이 색면에서 변환 블록을 왼쪽 위부터 읽는다.
            for (int x = 0; x < width; x += units) {
                int atX = column + x;
                int atY = row + y;
                int leftOffset = atY & (left[plane].length - 1);
                boolean nonzero = false;
                if (atX < planeColumns && atY < planeRows) {
                    int prediction = chroma ? mode.chroma : mode.luma[(y & 1) * 2 + (x & 1)];
                    Vp9TransformCoefficients.Type type = chroma || lossless || tx == 3 ? TYPES[0] : TYPES[prediction];
                    Vp9TransformCoefficients residual = null;
                    if (!mode.skip) {
                        int context = (any(above[plane], atX, Math.min(units, planeColumns - atX)) ? 1 : 0)
                                + (any(left[plane], leftOffset, Math.min(units, planeRows - atY)) ? 1 : 0);
                        residual = Vp9TransformCoefficients.read(input, compressed.probabilities, tx, type, chroma, false, context);
                        nonzero = residual.end > 0;
                    }
                    receiver.transform(plane, atX * 4, atY * 4, units * 4, prediction, x + units < width, type, residual);
                }
                Arrays.fill(above[plane], atX, atX + units, nonzero);
                Arrays.fill(left[plane], leftOffset, leftOffset + units, nonzero);
            }
        }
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
