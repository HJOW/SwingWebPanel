package org.duckdns.hjow.swingwebpanel.video.vp9;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Traverses VP9 superblock partitions while maintaining the above and left partition masks.
 * A block reader consumes each block before the next partition is decoded from the same tile.
 * <p>
 * 위·왼쪽 분할 마스크를 유지하면서 VP9 슈퍼블록 분할을 순회한다.
 * 다음 분할을 읽기 전에 블록 판독기가 같은 타일에서 현재 블록을 소비한다.
 */
final class Vp9TilePartitions {

    /** Reads a leaf block from the current tile. / 현재 타일에서 잎 블록을 읽는다. */
    interface BlockReader {
        /** Consumes the mode information and residual for one block.
         * 블록 하나의 모드 정보와 잔차를 소비한다.
         * @param row block row in 8×8 units / 8×8 단위 블록 행
         * @param column block column in 8×8 units / 8×8 단위 블록 열
         * @param width block width in pixels / 블록의 화소 너비
         * @param height block height in pixels / 블록의 화소 높이
         * @throws MediaException if the block cannot be read / 블록을 읽을 수 없으면
         */
        void readBlock(int row, int column, int width, int height) throws MediaException;
    }

    /** Frame height in mode-info rows. / 모드 정보 행 단위의 프레임 높이. */
    private final int rows;
    /** Frame width in mode-info columns. / 모드 정보 열 단위의 프레임 너비. */
    private final int columns;
    /** Partition context of the upper row, padded to the next superblock. / 다음 슈퍼블록 경계까지 채운 윗줄의 분할 문맥. */
    private final int[] above;
    /** Partition context of the previous column in one superblock row. / 슈퍼블록 한 행에서 이전 열의 분할 문맥. */
    private final int[] left = new int[8];

    /** Prepares empty partition contexts for all tiles of a single frame.
     * 한 프레임의 모든 타일에 빈 분할 문맥을 준비한다.
     * @param width frame width in pixels / 프레임의 화소 너비
     * @param height frame height in pixels / 프레임의 화소 높이
     */
    Vp9TilePartitions(int width, int height) {
        rows = (height + 7) >> 3;
        columns = (width + 7) >> 3;
        above = new int[(columns + 7) & ~7];
    }

    /** Walks one tile with the given mode-info range, in superblock order.
     * 주어진 모드 정보 범위의 타일 하나를 슈퍼블록 순서로 순회한다.
     * @param rowStart first mode-info row / 첫 모드 정보 행
     * @param rowEnd exclusive row end / 행 끝(미포함)
     * @param columnStart first mode-info column / 첫 모드 정보 열
     * @param columnEnd exclusive column end / 열 끝(미포함)
     * @param syntax arithmetic syntax of the tile / 타일의 산술 구문
     * @param blocks recipient that reads each leaf / 각 잎을 읽을 객체
     * @throws MediaException if the tile cannot be decoded / 타일을 복호할 수 없으면
     */
    void walk(int rowStart, int rowEnd, int columnStart, int columnEnd, Vp9TileSyntax syntax, BlockReader blocks) throws MediaException {
        for (int row = rowStart; row < rowEnd; row += 8) { // 각 슈퍼블록 행에서 왼쪽 문맥을 비운다.
            Arrays.fill(left, 0);
            for (int column = columnStart; column < columnEnd; column += 8) { // 열 순으로 64×64 블록을 푼다.
                if (Thread.currentThread().isInterrupted()) {
                    throw new MediaException(MediaException.Kind.CANCELLED, "VP9 tile decoding was interrupted");
                }
                walkBlock(row, column, 3, syntax, blocks);
            }
        }
    }

    /** Decodes one square partition node and its children. / 정사각형 분할 노드 하나와 그 자식을 복호한다.
     * @param row block row / 블록 행
     * @param column block column / 블록 열
     * @param logUnits log2 of the width in 8×8 units / 8×8 단위 너비의 로그2
     * @param syntax tile entropy syntax / 타일 엔트로피 구문
     * @param blocks leaf block reader / 잎 블록 판독기
     * @throws MediaException if a child cannot be decoded / 자식 블록을 복호할 수 없으면
     */
    private void walkBlock(int row, int column, int logUnits, Vp9TileSyntax syntax, BlockReader blocks) throws MediaException {
        if (row >= rows || column >= columns) {
            return;
        }
        int units = 1 << logUnits;
        int half = units >> 1;
        boolean hasRows = row + half < rows;
        boolean hasColumns = column + half < columns;
        int mask = 1 << (3 - logUnits);
        int aboveBits = 0;
        int leftBits = 0;
        int leftOffset = row & 7;
        for (int i = 0; i < units; i++) { // 노드가 덮는 8×8 이웃에서 분할 마스크를 모은다.
            aboveBits |= above[column + i];
            leftBits |= left[leftOffset + i];
        }
        int context = logUnits * 4 + ((leftBits & mask) != 0 ? 2 : 0) + ((aboveBits & mask) != 0 ? 1 : 0);
        Vp9TileSyntax.Partition partition = syntax.partition(context, hasRows, hasColumns);
        int widthLog = logUnits + 1;
        int heightLog = widthLog;
        // 로그는 4×4 단위다. 8×8 이하의 서브블록은 한 번의 mode_info 호출에 들어간다.
        switch (partition) {
        case NONE:
            blocks.readBlock(row, column, 4 << widthLog, 4 << heightLog);
            break;
        case HORIZONTAL:
            heightLog--;
            blocks.readBlock(row, column, 4 << widthLog, 4 << heightLog);
            if (half != 0 && hasRows) {
                blocks.readBlock(row + half, column, 4 << widthLog, 4 << heightLog);
            }
            break;
        case VERTICAL:
            widthLog--;
            blocks.readBlock(row, column, 4 << widthLog, 4 << heightLog);
            if (half != 0 && hasColumns) {
                blocks.readBlock(row, column + half, 4 << widthLog, 4 << heightLog);
            }
            break;
        default:
            if (half != 0) {
                walkBlock(row, column, logUnits - 1, syntax, blocks);
                walkBlock(row, column + half, logUnits - 1, syntax, blocks);
                walkBlock(row + half, column, logUnits - 1, syntax, blocks);
                walkBlock(row + half, column + half, logUnits - 1, syntax, blocks);
                return;
            }
            blocks.readBlock(row, column, 4, 4);
            widthLog = 0;
            heightLog = 0;
            break;
        }
        Arrays.fill(above, column, column + units, 15 >> widthLog);
        Arrays.fill(left, leftOffset, leftOffset + units, 15 >> heightLog);
    }
}
