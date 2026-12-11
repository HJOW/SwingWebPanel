package org.duckdns.hjow.swingwebpanel.video.vp9;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Mode information for an unsegmented VP9 block.
 * Four submodes are retained even when the whole block has a single luma mode so adjacent subblocks can read their correct contexts.
 * <p>
 * 세그먼트를 쓰지 않는 VP9 블록의 모드 정보.
 * 단일 휘도 모드인 블록도 하위 모드 네 개를 유지하여 이웃 서브블록에서 해당 문맥을 읽게 한다.
 */
final class Vp9BlockMode {

    /** Logical intra reference for blocks predicted from this frame. / 현재 화면에서 예측하는 블록의 논리 인트라 참조. */
    static final int INTRA = 0;
    /** First inter reference named by the uncompressed header. / 비압축 헤더가 지정한 첫 인터 참조. */
    static final int LAST = 1;
    /** Second inter reference named by the uncompressed header. / 비압축 헤더가 지정한 둘째 인터 참조. */
    static final int GOLDEN = 2;
    /** Third inter reference named by the uncompressed header. / 비압축 헤더가 지정한 셋째 인터 참조. */
    static final int ALTREF = 3;
    /** First motion prediction mode. / 첫 움직임 예측 모드. */
    static final int NEAREST = 10;
    /** Second motion prediction mode. / 둘째 움직임 예측 모드. */
    static final int NEAR = 11;
    /** Zero motion prediction mode. / 이동 없는 예측 모드. */
    static final int ZERO_MV = 12;
    /** Coded motion difference prediction mode. / 움직임 차이를 부호화한 예측 모드. */
    static final int NEW_MV = 13;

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
    /** Whether the block predicts from previous frames. / 블록이 이전 프레임에서 예측하는지 여부. */
    final boolean inter;
    /** Primary logical reference. / 첫째 논리 참조. */
    int first = INTRA;
    /** Secondary logical reference or zero. / 둘째 논리 참조 또는 0. */
    int second = INTRA;
    /** Interpolation filter for an inter block. / 인터 블록의 보간 필터. */
    int filter;
    /** Subblock motion vectors by reference list and position. / 참조 목록과 서브블록 위치별 움직임 벡터. */
    Vp9MotionVector[][] motion;
    /** Coded or predicted segment identifier. / 부호화 또는 예측 세그먼트 식별자. */
    int segment;
    /** Whether the segment prediction flag was set for this block. / 블록에 세그먼트 예측 플래그가 설정되었는지 여부. */
    boolean segmentPredicted;

    /** Creates the block mode with its flags and transform. / 플래그와 변환 크기를 써서 블록 모드를 만든다.
     * @param skip whether to omit the residual / 잔차 생략 여부
     * @param transform transform size index / 변환 크기 번호
     * @param width prediction block width / 예측 블록 너비
     * @param height prediction block height / 예측 블록 높이
     * @param inter whether the block uses inter prediction / 인터 예측을 쓰는 블록인지 여부
     */
    Vp9BlockMode(boolean skip, int transform, int width, int height, boolean inter) {
        this.skip = skip;
        this.transform = transform;
        this.width = Math.max(8, width);
        this.height = Math.max(8, height);
        this.inter = inter;
    }

    /**
     * Reads skip, inter and transform selection with any segment overrides.
     * <p>
     * 세그먼트 특성으로 지정한 값을 적용하며 스킵 여부·인터 여부·변환 선택을 읽는다.
     * @param syntax tile data and probability context / 타일 데이터와 확률 문맥
     * @param width block width in pixels / 블록의 화소 너비
     * @param height block height in pixels / 블록의 화소 높이
     * @param txMode transform mode from the compressed header / 압축 헤더의 변환 모드
     * @param above upper neighboring block, if available / 상단 이웃 블록 또는 없으면 null
     * @param left left neighboring block, if available / 왼쪽 이웃 블록 또는 없으면 null
     * @param forcedSkip whether segmentation forces a residual skip / 세그먼트에 따라 잔차를 생략해야 하는지 여부
     * @param forcedReference segment reference, or UNSET to read the flag / 세그먼트 참조 또는 플래그를 읽는 경우 UNSET
     * @return block mode / 블록 모드
     * @throws MediaException if the block data is truncated / 블록 데이터가 잘렸으면
     */
    static Vp9BlockMode readFlags(Vp9TileSyntax syntax, int width, int height, int txMode, Vp9BlockMode above, Vp9BlockMode left,
            boolean forcedSkip, int forcedReference)
            throws MediaException {
        int skippedNeighbors = (above != null && above.skip ? 1 : 0) + (left != null && left.skip ? 1 : 0);
        boolean skip = forcedSkip || syntax.skip(skippedNeighbors);
        boolean inter = forcedReference != Vp9Segments.UNSET ? forcedReference != INTRA : syntax.isInter(above, left);
        int maximum = Math.min(3, Integer.numberOfTrailingZeros(Math.min(width, height)) - 2);
        int transform = Math.min(txMode, maximum);
        // TX_MODE_SELECT인 경우에만 이웃 변환 크기로 확률 문맥을 고른다.
        if (txMode == 4 && maximum > 0 && (!skip || !inter)) {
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
        return new Vp9BlockMode(skip, transform, width, height, inter);
    }

    /** Reads intra prediction for a whole block or four subblocks. / 블록 전체 또는 네 서브블록의 인트라 예측을 읽는다.
     * @param syntax tile syntax reader / 타일 구문 판독기
     * @param width coded partition width / 부호화 분할 너비
     * @param height coded partition height / 부호화 분할 높이
     * @param above upper neighboring block, if available / 상단 이웃 블록 또는 없으면 null
     * @param left left neighboring block, if available / 왼쪽 이웃 블록 또는 없으면 null
     * @throws MediaException if the mode cannot be read / 모드를 읽을 수 없으면
     */
    void readIntra(Vp9TileSyntax syntax, int width, int height, Vp9BlockMode above, Vp9BlockMode left) throws MediaException {
        if (width >= 8 && height >= 8) {
            int group = Math.min(3, Integer.numberOfTrailingZeros(Math.min(width, height)) - 3 + 1);
            int yMode = syntax.lumaMode(above == null ? 0 : above.luma[2], left == null ? 0 : left.luma[1], group);
            Arrays.fill(luma, yMode);
        } else {
            readSubblocks(syntax, width / 4, height / 4, above, left);
        }
        chroma = syntax.chromaMode(luma[3]);
    }

    /** Reads prediction modes for the subblocks of an 8×8 cell. / 8×8 셀의 서브블록 예측 모드를 읽는다.
     * @param syntax tile syntax / 타일 구문
     * @param width subblock width in units of four pixels / 4화소 단위 서브블록 너비
     * @param height subblock height in units of four pixels / 4화소 단위 서브블록 높이
     * @param above upper block or null / 위 블록 또는 null
     * @param left left block or null / 왼쪽 블록 또는 null
     * @throws MediaException if the tile is truncated / 타일이 잘렸으면
     */
    private void readSubblocks(Vp9TileSyntax syntax, int width, int height, Vp9BlockMode above, Vp9BlockMode left)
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
