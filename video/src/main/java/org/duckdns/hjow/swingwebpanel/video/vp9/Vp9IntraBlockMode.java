package org.duckdns.hjow.swingwebpanel.video.vp9;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Mode information for an unsegmented VP9 intra-frame block.
 * Four submodes are retained even when the whole block has a single luma mode so adjacent subblocks can read their correct contexts.
 * <p>
 * 세그먼트를 쓰지 않는 VP9 인트라 프레임 블록의 모드 정보.
 * 단일 휘도 모드인 블록도 하위 모드 네 개를 유지하여 이웃 서브블록에서 해당 문맥을 읽게 한다.
 */
final class Vp9IntraBlockMode {

    /** Whether the block has no residual. / 블록에 잔차가 없는지 여부. */
    final boolean skip;
    /** Transform log2 size in multiples of 4×4. / 4×4 단위 변환 크기의 로그2. */
    final int transform;
    /** Luma modes in subblock raster order. / 래스터 순서의 서브블록 휘도 모드. */
    final int[] luma = new int[4];
    /** Chroma prediction mode. / 색차 예측 모드. */
    int chroma;
    /** Covered width in luma samples, at least one mode-info cell. / 모드 정보 셀 하나 이상인 휘도 너비. */
    final int width;
    /** Covered height in luma samples, at least one mode-info cell. / 모드 정보 셀 하나 이상인 휘도 높이. */
    final int height;

    /** Creates the block mode with its flags and transform. / 플래그와 변환 크기를 써서 블록 모드를 만든다.
     * @param skip whether to omit the residual / 잔차 생략 여부
     * @param transform transform size index / 변환 크기 번호
     * @param width prediction block width / 예측 블록 너비
     * @param height prediction block height / 예측 블록 높이
     */
    private Vp9IntraBlockMode(boolean skip, int transform, int width, int height) {
        this.skip = skip;
        this.transform = transform;
        this.width = Math.max(8, width);
        this.height = Math.max(8, height);
    }

    /**
     * Reads intra mode syntax after the caller has determined that segmentation is disabled.
     * <p>
     * 호출자가 세그먼트 기능이 꺼졌음을 확인한 뒤 인트라 모드 구문을 읽는다.
     * @param syntax tile data and probability context / 타일 데이터와 확률 문맥
     * @param width block width in pixels / 블록의 화소 너비
     * @param height block height in pixels / 블록의 화소 높이
     * @param txMode transform mode from the compressed header / 압축 헤더의 변환 모드
     * @param above upper neighboring block, if available / 상단 이웃 블록 또는 없으면 null
     * @param left left neighboring block, if available / 왼쪽 이웃 블록 또는 없으면 null
     * @return block mode / 블록 모드
     * @throws MediaException if the block data is truncated / 블록 데이터가 잘렸으면
     */
    static Vp9IntraBlockMode read(Vp9TileSyntax syntax, int width, int height, int txMode, Vp9IntraBlockMode above, Vp9IntraBlockMode left)
            throws MediaException {
        int skippedNeighbors = (above != null && above.skip ? 1 : 0) + (left != null && left.skip ? 1 : 0);
        boolean skip = syntax.skip(skippedNeighbors);
        int maximum = Math.min(3, Integer.numberOfTrailingZeros(Math.min(width, height)) - 2);
        int transform = Math.min(txMode, maximum);
        // TX_MODE_SELECT인 경우에만 이웃 변환 크기로 확률 문맥을 고른다.
        if (txMode == 4 && maximum > 0) {
            int aboveTx = above == null || above.skip ? maximum : above.transform;
            int leftTx = left == null || left.skip ? maximum : left.transform;
            if (left == null) {
                leftTx = aboveTx;
            }
            if (above == null) {
                aboveTx = leftTx;
            }
            transform = syntax.transformSize(maximum, aboveTx + leftTx > maximum ? 1 : 0);
        }
        Vp9IntraBlockMode mode = new Vp9IntraBlockMode(skip, transform, width, height);
        if (width >= 8 && height >= 8) {
            int yMode = syntax.lumaMode(above == null ? 0 : above.luma[2], left == null ? 0 : left.luma[1], 0);
            Arrays.fill(mode.luma, yMode);
        } else {
            mode.readSubblocks(syntax, width / 4, height / 4, above, left);
        }
        mode.chroma = syntax.chromaMode(mode.luma[3]);
        return mode;
    }

    /** Reads prediction modes for the subblocks of an 8×8 cell. / 8×8 셀의 서브블록 예측 모드를 읽는다.
     * @param syntax tile syntax / 타일 구문
     * @param width subblock width in units of four pixels / 4화소 단위 서브블록 너비
     * @param height subblock height in units of four pixels / 4화소 단위 서브블록 높이
     * @param above upper block or null / 위 블록 또는 null
     * @param left left block or null / 왼쪽 블록 또는 null
     * @throws MediaException if the tile is truncated / 타일이 잘렸으면
     */
    private void readSubblocks(Vp9TileSyntax syntax, int width, int height, Vp9IntraBlockMode above, Vp9IntraBlockMode left)
            throws MediaException {
        for (int y = 0; y < 2; y += height) { // 각 행의 서브블록을 순서대로 방문한다.
            for (int x = 0; x < 2; x += width) { // 경계는 이전 서브블록 또는 이웃 8×8 셀의 모드다.
                int up = y > 0 ? luma[x] : above == null ? 0 : above.luma[2 + x];
                int side = x > 0 ? luma[y * 2] : left == null ? 0 : left.luma[y * 2 + 1];
                int value = syntax.lumaMode(up, side, 0);
                for (int row = y; row < y + height; row++) { // 같은 모드를 쓰는 서브블록 범위를 채운다.
                    Arrays.fill(luma, row * 2 + x, row * 2 + x + width, value);
                }
            }
        }
    }
}
