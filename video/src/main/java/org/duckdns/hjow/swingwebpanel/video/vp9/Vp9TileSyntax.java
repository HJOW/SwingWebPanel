package org.duckdns.hjow.swingwebpanel.video.vp9;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Entropy syntax for the VP9 tile partition and intra prediction mode trees.
 * The tile walker supplies neighbor contexts and frame boundaries.
 * <p>
 * VP9 타일의 분할 및 인트라 예측 모드 트리에 대한 엔트로피 구문.
 * 타일 순회 코드가 이웃 문맥과 프레임 경계를 넘겨준다.
 */
final class Vp9TileSyntax {

    /** Partition choices in VP9 syntax order. / VP9 구문 순서의 분할 선택. */
    enum Partition {
        /** Keep the block square. / 정사각형 블록을 유지한다. */
        NONE,
        /** Split into two horizontal parts. / 가로로 두 부분을 나눈다. */
        HORIZONTAL,
        /** Split into two vertical parts. / 세로로 두 부분을 나눈다. */
        VERTICAL,
        /** Split into four square parts. / 정사각형 네 부분으로 나눈다. */
        SPLIT
    }

    /** Intra mode tree of section 9.3.1, with internal offsets and negated mode numbers.
     * 9.3.1절의 인트라 모드 트리. 내부 노드는 오프셋으로 표시하고 끝 노드는 모드 번호에 음수 부호를 붙인다.
     */
    private static final int[] INTRA_TREE = {
        0, 2, -9, 4, -1, 6, 8, 12, -2, 10, -4, -5, -3, 14, -8, 16, -6, -7
    };

    /** Arithmetic-coded tile data. / 산술 부호화 타일 데이터. */
    private final Vp9BoolDecoder bits;
    /** Whether to select the fixed intra-frame probabilities. / 인트라 고정 확률을 선택하는지 여부. */
    private final boolean intra;
    /** Current probability context updated by the compressed header. / 압축 헤더가 갱신한 현재 확률 문맥. */
    private final byte[] probabilities;

    /** Starts one tile with the frame's probability context. / 프레임 확률 문맥으로 타일 하나를 시작한다.
     * @param bits the tile entropy reader / 타일 엔트로피 판독기
     * @param intra whether the frame is intra-only / 인트라 전용 프레임인지 여부
     * @param probabilities the compressed-header context / 압축 헤더 문맥
     */
    Vp9TileSyntax(Vp9BoolDecoder bits, boolean intra, byte[] probabilities) {
        this.bits = bits;
        this.intra = intra;
        this.probabilities = probabilities;
    }

    /** Decodes the partition choice with the available halves of the block.
     * 블록에서 사용할 수 있는 절반을 기준으로 분할 선택을 읽는다.
     * @param context partition context, including block size and neighbors / 블록 크기와 이웃이 반영된 분할 문맥
     * @param hasRows whether the lower half begins inside the frame / 아래쪽 절반이 프레임 안에서 시작하는지 여부
     * @param hasCols whether the right half begins inside the frame / 오른쪽 절반이 프레임 안에서 시작하는지 여부
     * @return decoded partition / 복호된 분할
     * @throws MediaException on a truncated tile / 타일이 잘렸으면
     */
    Partition partition(int context, boolean hasRows, boolean hasCols) throws MediaException {
        // 화면 경계에서는 두 자식 방향 중 허용되는 선택만 부호화한다.
        Partition result;
        if (!hasRows) {
            result = hasCols && partitionBit(context, 1) == 0 ? Partition.HORIZONTAL : Partition.SPLIT;
        } else if (!hasCols) {
            result = partitionBit(context, 2) == 0 ? Partition.VERTICAL : Partition.SPLIT;
        } else if (partitionBit(context, 0) == 0) {
            result = Partition.NONE;
        } else if (partitionBit(context, 1) == 0) {
            result = Partition.HORIZONTAL;
        } else {
            result = partitionBit(context, 2) == 0 ? Partition.VERTICAL : Partition.SPLIT;
        }
        if (!intra) { // 실제 읽은 비트 수와 관계없이 분할 결과에 대응하는 전체 트리 경로를 기록한다.
            int at = Vp9CompressedHeader.PARTITION + context * 3;
            bits.observe(at, result == Partition.NONE ? 0 : 1);
            if (result != Partition.NONE) {
                bits.observe(at + 1, result == Partition.HORIZONTAL ? 0 : 1);
                if (result != Partition.HORIZONTAL) {
                    bits.observe(at + 2, result == Partition.VERTICAL ? 0 : 1);
                }
            }
        }
        return result;
    }

    /** Reads one branch of the partition tree. / 분할 트리 분기 하나를 읽는다.
     * @param context partition context / 분할 문맥
     * @param node probability node / 확률 노드
     * @return decoded bit / 복호 비트
     * @throws MediaException if the tile ends early / 타일이 잘렸으면
     */
    private int partitionBit(int context, int node) throws MediaException {
        int probability = intra ? Vp9DefaultProbabilities.keyPartition(context, node)
                : probabilities[Vp9CompressedHeader.PARTITION + context * 3 + node] & 255;
        return bits.bit(probability);
    }

    /** Reads the skip flag using the number of skipped available neighbors.
     * 스킵된 유효 이웃 수에 따라 스킵 플래그를 읽는다.
     * @param neighborCount number of skipped neighbors / 스킵된 이웃 수
     * @return true when this block has no coded residual / 부호화 잔차가 없으면 true
     * @throws MediaException if the flag is truncated / 플래그가 잘렸으면
     */
    boolean skip(int neighborCount) throws MediaException {
        return flag(Vp9CompressedHeader.SKIP + neighborCount);
    }

    /** Reads whether a block uses inter prediction, unless the frame is intra-only. / 인트라 전용 프레임이 아니면 인터 예측 여부를 읽는다.
     * @param above upper block or null / 위 블록 또는 null
     * @param left left block or null / 왼쪽 블록 또는 null
     * @return true for inter prediction / 인터 예측이면 true
     * @throws MediaException if the flag is truncated / 플래그가 잘렸으면
     */
    boolean isInter(Vp9BlockMode above, Vp9BlockMode left) throws MediaException {
        if (intra) {
            return false;
        }
        int context = 0;
        if (above != null && left != null) { // 두 인트라 이웃은 문맥 3, 한 인트라 이웃은 1이다.
            context = !above.inter && !left.inter ? 3 : !above.inter || !left.inter ? 1 : 0;
        } else {
            Vp9BlockMode neighbor = above != null ? above : left;
            context = neighbor != null && !neighbor.inter ? 2 : 0;
        }
        return flag(Vp9CompressedHeader.IS_INTER + context);
    }

    /** Reads a tile flag from the indicated probability entry. / 해당 확률 항목을 사용하여 타일 플래그를 읽는다.
     * @param entry offset in the current probability context / 현재 확률 문맥의 오프셋
     * @return arithmetic sample / 산술 심볼
     * @throws MediaException if the tile ends before the next symbol / 다음 심볼 전에 타일이 끝나면
     */
    boolean flag(int entry) throws MediaException {
        return bits.tracked(probabilities, entry) != 0;
    }

    /** Reads the inter prediction mode tree. / 인터 예측 모드 트리를 읽는다.
     * @param context mode context from nearby blocks / 주변 블록에서 구한 모드 문맥
     * @return VP9 mode number / VP9 모드 번호
     * @throws MediaException if the encoded mode is truncated / 부호화 모드가 잘렸으면
     */
    int interMode(int context) throws MediaException {
        int offset = Vp9CompressedHeader.INTER_MODE + context * 3;
        if (!flag(offset)) {
            return Vp9BlockMode.ZERO_MV;
        }
        if (!flag(offset + 1)) {
            return Vp9BlockMode.NEAREST;
        }
        return flag(offset + 2) ? Vp9BlockMode.NEW_MV : Vp9BlockMode.NEAR;
    }

    /** Reads a switchable interpolation filter. / 전환 가능한 보간 필터를 읽는다.
     * @param above upper block or null / 위 블록 또는 null
     * @param left left block or null / 왼쪽 블록 또는 null
     * @return filter number / 필터 번호
     * @throws MediaException if the filter syntax is truncated / 필터 구문이 잘렸으면
     */
    int interpolation(Vp9BlockMode above, Vp9BlockMode left) throws MediaException {
        int up = above == null || !above.inter ? 3 : above.filter;
        int side = left == null || !left.inter ? 3 : left.filter;
        int context = up == side ? up : up == 3 ? side : side == 3 ? up : 3;
        int offset = Vp9CompressedHeader.INTERPOLATION + context * 2;
        return !flag(offset) ? 0 : flag(offset + 1) ? 2 : 1;
    }

    /** Reads a selected transform size, encoded as the number of consecutive one branches.
     * 연속된 1 분기 수로 부호화한 변환 크기 선택을 읽는다.
     * @param maximum the log2 transform size in 4×4 units / 4×4 단위 변환 크기의 로그2 최댓값
     * @param context zero or one from the above and left transform sizes / 위와 왼쪽 변환 크기에서 구한 0 또는 1
     * @return log2 transform size in 4×4 units / 4×4 단위 변환 크기의 로그2
     * @throws MediaException on truncated data / 데이터가 잘렸으면
     */
    int transformSize(int maximum, int context) throws MediaException {
        int start = Vp9CompressedHeader.TRANSFORM + maximum * (maximum - 1) + context * maximum;
        int chosen = 0;
        while (chosen < maximum && flag(start + chosen)) { // 더 큰 크기를 고르면 다음 분기로 간다.
            chosen++;
        }
        return chosen;
    }

    /** Decodes an intra luma mode in a key frame or inter frame. / 키 또는 인터 프레임의 인트라 휘도 모드를 읽는다.
     * @param above upper block's intra mode for a key frame / 키 프레임의 위 블록 인트라 모드
     * @param left left block's intra mode for a key frame / 키 프레임의 왼쪽 블록 인트라 모드
     * @param sizeGroup block size group for an inter frame / 인터 프레임의 블록 크기 그룹
     * @return mode in VP9 enumeration order / VP9 열거 순서의 모드
     * @throws MediaException if the tile is truncated / 타일이 잘렸으면
     */
    int lumaMode(int above, int left, int sizeGroup) throws MediaException {
        int branch = 0;
        do { // 잎 노드에 도달할 때까지 부호화한 예측 분기를 읽는다.
            int node = branch >> 1;
            int bit = intra ? bits.bit(Vp9DefaultProbabilities.keyLuma(above, left, node))
                    : bits.tracked(probabilities, Vp9CompressedHeader.LUMA_MODE + sizeGroup * 9 + node);
            branch = INTRA_TREE[branch + bit];
        } while (branch > 0);
        return -branch;
    }

    /** Decodes the chroma mode given the block's luma prediction. / 블록의 휘도 예측에 따라 색차 모드를 읽는다.
     * @param luma the block's luma prediction mode / 블록의 휘도 예측 모드
     * @return mode in VP9 enumeration order / VP9 열거 순서의 모드
     * @throws MediaException if the tile is truncated / 타일이 잘렸으면
     */
    int chromaMode(int luma) throws MediaException {
        int branch = 0;
        do { // 색차는 대응하는 휘도 모드의 확률 표를 쓴다.
            int node = branch >> 1;
            int bit = intra ? bits.bit(Vp9DefaultProbabilities.chroma(true, luma, node))
                    : bits.tracked(probabilities, Vp9CompressedHeader.CHROMA_MODE + luma * 9 + node);
            branch = INTRA_TREE[branch + bit];
        } while (branch > 0);
        return -branch;
    }
}
