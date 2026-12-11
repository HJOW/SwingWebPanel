package org.duckdns.hjow.swingwebpanel.video.vp9;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Decodes the single or compound reference names of an inter block. / 인터 블록의 단일 또는 복합 참조 이름을 복호한다. */
final class Vp9InterReferences {

    /** Frame reference mode: single (0), compound (1), or selected (2). / 프레임 참조 모드: 단일(0), 복합(1), 블록에서 선택(2). */
    private final int mode;
    /** Reference with the distinct sign bias. / 부호 편향이 다른 고정 참조. */
    private final int fixed;
    /** Reference index of the fixed name within a compound pair. / 복합 참조 쌍에서 고정 참조의 위치. */
    private final int fixedIndex;
    /** Lower variable reference name. / 번호가 낮은 가변 참조 이름. */
    private final int var0;
    /** Higher variable reference name. / 번호가 높은 가변 참조 이름. */
    private final int var1;

    /** Initializes the compound pair convention from the frame biases. / 프레임 부호 편향에 따라 복합 참조 쌍의 배치를 정한다.
     * @param header reference signs in the uncompressed header / 비압축 헤더의 참조 부호
     * @param mode reference mode of the compressed header / 압축 헤더의 참조 모드
     */
    Vp9InterReferences(Vp9FrameHeader header, int mode) {
        this.mode = mode;
        boolean[] bias = header.signBias;
        fixed = bias[0] == bias[1] ? Vp9BlockMode.ALTREF : bias[0] == bias[2] ? Vp9BlockMode.GOLDEN : Vp9BlockMode.LAST;
        fixedIndex = bias[fixed - 1] ? 1 : 0;
        var0 = fixed == Vp9BlockMode.LAST ? Vp9BlockMode.GOLDEN : Vp9BlockMode.LAST;
        var1 = fixed == Vp9BlockMode.ALTREF ? Vp9BlockMode.GOLDEN : Vp9BlockMode.ALTREF;
    }

    /** Reads reference names into the current block. / 현재 블록에 참조 이름을 읽어 넣는다.
     * @param syntax tile reader / 타일 판독기
     * @param block current inter block / 현재 인터 블록
     * @param above upper block or null / 위 블록 또는 null
     * @param left left block or null / 왼쪽 블록 또는 null
     * @throws MediaException if reference syntax is truncated / 참조 구문이 잘렸으면
     */
    void read(Vp9TileSyntax syntax, Vp9BlockMode block, Vp9BlockMode above, Vp9BlockMode left) throws MediaException {
        boolean compound = mode == 1 || (mode == 2 && syntax.flag(Vp9CompressedHeader.COMPOUND_MODE + compoundModeContext(above, left)));
        if (compound) { // 고정 참조의 부호에 따라 쌍의 위치를 정한다.
            int variable = syntax.flag(Vp9CompressedHeader.COMPOUND_REFERENCE + compoundReferenceContext(above, left)) ? var1 : var0;
            block.first = fixedIndex == 0 ? fixed : variable;
            block.second = fixedIndex == 1 ? fixed : variable;
        } else {
            int offset = Vp9CompressedHeader.SINGLE_REFERENCE;
            if (!syntax.flag(offset + 2 * lastContext(above, left))) {
                block.first = Vp9BlockMode.LAST;
            } else {
                block.first = syntax.flag(offset + 2 * goldenContext(above, left) + 1) ? Vp9BlockMode.ALTREF : Vp9BlockMode.GOLDEN;
            }
        }
    }

    /** Derives the single-reference LAST selector context. / 단일 참조 LAST 선택 문맥을 구한다.
     * @param a first adjacent block or null / 첫 이웃 블록 또는 null
     * @param b second adjacent block or null / 둘째 이웃 블록 또는 null
     * @return context 0–4 / 문맥 0~4
     */
    static int lastContext(Vp9BlockMode a, Vp9BlockMode b) {
        if (a == null || !a.inter) {
            return lastNeighbor(b);
        }
        if (b == null || !b.inter) {
            return lastNeighbor(a);
        }
        boolean firstLast = has(a, Vp9BlockMode.LAST);
        boolean secondLast = has(b, Vp9BlockMode.LAST);
        if (a.second == 0 && b.second == 0) {
            return 2 * (bit(firstLast) + bit(secondLast));
        }
        if (a.second != 0 && b.second != 0) {
            return 1 + bit(firstLast || secondLast);
        }
        boolean singleLast = a.second == 0 ? firstLast : secondLast;
        boolean compoundLast = a.second != 0 ? firstLast : secondLast;
        return 3 * bit(singleLast) + bit(compoundLast);
    }

    /** Returns the LAST context with only one useful neighbor. / 유효 이웃 하나로 LAST 문맥 값을 정한다.
     * @param mode adjacent block or null / 이웃 블록 또는 null
     * @return context 0–4 / 문맥 0~4
     */
    private static int lastNeighbor(Vp9BlockMode mode) {
        if (mode == null || !mode.inter) {
            return 2;
        }
        return mode.second == 0 ? 4 * bit(mode.first == Vp9BlockMode.LAST) : 1 + bit(has(mode, Vp9BlockMode.LAST));
    }

    /** Derives the single-reference GOLDEN versus ALTREF selector context. / 단일 참조 GOLDEN과 ALTREF 사이 선택 문맥을 구한다.
     * @param a first adjacent block or null / 첫 이웃 블록 또는 null
     * @param b second adjacent block or null / 둘째 이웃 블록 또는 null
     * @return context 0–4 / 문맥 0~4
     */
    static int goldenContext(Vp9BlockMode a, Vp9BlockMode b) {
        if (a == null || !a.inter) {
            return goldenNeighbor(b, a != null);
        }
        if (b == null || !b.inter) {
            return goldenNeighbor(a, b != null);
        }
        boolean aGolden = has(a, Vp9BlockMode.GOLDEN);
        boolean bGolden = has(b, Vp9BlockMode.GOLDEN);
        if (a.second == 0 && b.second == 0) { // LAST 이웃은 다른 단일 참조의 값을 강화한다.
            if (a.first == Vp9BlockMode.LAST) {
                return b.first == Vp9BlockMode.LAST ? 3 : 4 * bit(bGolden);
            }
            return b.first == Vp9BlockMode.LAST ? 4 * bit(aGolden) : 2 * (bit(aGolden) + bit(bGolden));
        }
        if (a.second != 0 && b.second != 0) {
            return a.first == b.first && a.second == b.second ? 3 * bit(aGolden) : 2;
        }
        int single = a.second == 0 ? a.first : b.first;
        int compoundGolden = bit(a.second != 0 ? aGolden : bGolden);
        if (single == Vp9BlockMode.LAST) {
            return 1 + 2 * compoundGolden;
        }
        return 3 * bit(single == Vp9BlockMode.GOLDEN) + compoundGolden;
    }

    /** Returns the GOLDEN context with only one inter neighbor. / 인터 이웃 하나로 GOLDEN 문맥 값을 정한다.
     * @param mode adjacent block or null / 이웃 블록 또는 null
     * @param otherIntra whether the other neighbor is present and intra coded / 다른 이웃이 있으며 인트라 부호화인지 여부
     * @return context 0–4 / 문맥 0~4
     */
    private static int goldenNeighbor(Vp9BlockMode mode, boolean otherIntra) {
        if (mode == null || !mode.inter) {
            return 2;
        }
        if (mode.second == 0) {
            return mode.first == Vp9BlockMode.LAST ? otherIntra ? 3 : 2 : 4 * bit(mode.first == Vp9BlockMode.GOLDEN);
        }
        int golden = bit(has(mode, Vp9BlockMode.GOLDEN));
        return otherIntra ? 1 + 2 * golden : 3 * golden;
    }

    /** Derives the selector context for switching between a single and compound reference. / 단일·복합 참조 전환 문맥을 구한다.
     * @param a upper block or null / 위 블록 또는 null
     * @param b left block or null / 왼쪽 블록 또는 null
     * @return context 0–4 / 문맥 0~4
     */
    int compoundModeContext(Vp9BlockMode a, Vp9BlockMode b) {
        if (a == null || b == null) {
            Vp9BlockMode only = a == null ? b : a;
            return only == null ? 1 : only.second == 0 ? bit(only.first == fixed) : 3;
        }
        if (a.second == 0 && b.second == 0) {
            return bit((a.first == fixed) != (b.first == fixed));
        }
        if (a.second != 0 && b.second != 0) {
            return 4;
        }
        Vp9BlockMode single = a.second == 0 ? a : b;
        return 2 + bit(single.first == fixed || !single.inter);
    }

    /** Derives the selector context for the variable compound reference. / 복합 참조에서 가변 참조의 선택 문맥을 구한다.
     * @param a upper block or null / 위 블록 또는 null
     * @param b left block or null / 왼쪽 블록 또는 null
     * @return context 0–4 / 문맥 0~4
     */
    int compoundReferenceContext(Vp9BlockMode a, Vp9BlockMode b) {
        if (a == null || b == null) {
            Vp9BlockMode only = a == null ? b : a;
            return only == null || !only.inter ? 2 : (only.second == 0 ? 3 : 4) * bit(variable(only) != var1);
        }
        if (!a.inter || !b.inter) {
            Vp9BlockMode other = a.inter ? a : b;
            return other.inter ? 1 + 2 * bit(variable(other) != var1) : 2;
        }
        int av = variable(a);
        int bv = variable(b);
        if (av == var1 && bv == var1) {
            return 0;
        }
        if (a.second == 0 && b.second == 0) {
            if ((av == fixed && bv == var0) || (bv == fixed && av == var0)) {
                return 4;
            }
            return av == bv ? 3 : 1;
        }
        if (a.second != 0 && b.second != 0) {
            return av == bv ? 4 : 2;
        }
        int comp = a.second != 0 ? av : bv;
        int single = a.second == 0 ? av : bv;
        return comp == var1 ? 1 : single == var1 ? 2 : 4;
    }

    /** Returns the active variable or single reference of a neighbor. / 이웃 블록의 가변 또는 단일 참조를 반환한다.
     * @param mode neighboring inter block / 이웃 인터 블록
     * @return relevant reference identifier / 해당 참조 번호
     */
    private int variable(Vp9BlockMode mode) {
        return mode.second == 0 || fixedIndex == 1 ? mode.first : mode.second;
    }

    /** Checks either slot of a neighboring inter block. / 이웃 인터 블록의 두 참조를 모두 확인한다.
     * @param mode neighboring inter block / 이웃 인터 블록
     * @param ref logical reference identifier / 논리 참조 번호
     * @return true if the reference is used / 참조를 사용하면 true
     */
    private static boolean has(Vp9BlockMode mode, int ref) {
        return mode.first == ref || mode.second == ref;
    }

    /** Maps a flag to the numeric selector contribution. / 플래그를 선택 문맥의 숫자 기여분으로 바꾼다.
     * @param value a predicate result / 조건 결과
     * @return zero or one / 0 또는 1
     */
    private static int bit(boolean value) {
        return value ? 1 : 0;
    }
}
