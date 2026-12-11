package org.duckdns.hjow.swingwebpanel.video.vp9;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Decodes one signed VP9 transform coefficient or an end-of-block marker.
 * The transform walker supplies the coefficient band and neighbor context.
 * <p>
 * 부호 있는 VP9 변환 계수 하나 또는 블록 종료 마커를 읽는다.
 * 변환 순회 코드가 계수 대역과 이웃 문맥을 넘겨준다.
 */
final class Vp9CoefficientToken {

    /** End-of-block marker outside the coefficient value domain. / 계수 값 범위 밖 블록 종료 마커. */
    static final int END = Integer.MIN_VALUE;

    /** Tree indexed by probability nodes, with negated token indexes at leaves. / 확률 노드로 색인하며 잎은 토큰 번호의 음수로 표시한다. */
    private static final int[] TREE = {
        0, 2, -1, 4, 6, 10, -2, 8, -3, -4, 12, 14, -5, -6, 16, 18, -7, -8, -9, -10
    };

    /** Base magnitudes of tokens zero through ten. / 토큰 0~10의 기본 계수 크기. */
    private static final int[] BASE = { 0, 1, 2, 3, 4, 5, 7, 11, 19, 35, 67 };

    /** Extra-bit probabilities for magnitude categories one through six, section 6.4.26.
     * 6.4.26절의 크기 분류 1~6에 대한 추가 비트 확률.
     */
    private static final int[][] CATEGORY = {
        { 159 }, { 165, 145 }, { 173, 148, 140 }, { 176, 155, 140, 135 },
        { 180, 157, 141, 134, 130 }, { 254, 254, 254, 252, 249, 243, 230, 196, 177, 153, 140, 133, 130, 129 }
    };

    /** Utility class. / 계수 토큰 유틸리티 클래스. */
    private Vp9CoefficientToken() {
    }

    /**
     * Reads one coefficient token with its sign and category extra bits.
     * <p>
     * 계수 토큰과 그 부호 및 분류의 추가 비트를 읽는다.
     * @param input tile entropy decoder / 타일 엔트로피 복호기
     * @param probabilities coefficient probability context / 계수 확률 문맥
     * @param offset start of this band's three probabilities / 이 대역의 확률 세 개 시작 위치
     * @param checkEnd whether an end-of-block symbol precedes the token / 토큰 앞에 블록 종료 여부가 있는지 여부
     * @param depth sample bit depth / 표본 비트 깊이
     * @return signed coefficient or END / 부호 있는 계수 또는 END
     * @throws MediaException on a truncated tile / 타일이 잘렸으면
     */
    static int read(Vp9BoolDecoder input, byte[] probabilities, int offset, boolean checkEnd, int depth) throws MediaException {
        // 0 뒤에는 다음 토큰이 확정되어 블록 종료 플래그를 읽지 않는다.
        if (checkEnd && input.tracked(probabilities, offset) == 0) {
            return END;
        }
        int branch = 0;
        do { // 고정 확률 두 개와 파레토 확률로 토큰 잎을 찾는다.
            int node = branch >> 1;
            int bit = node < 2 ? input.tracked(probabilities, offset + 1 + node)
                    : input.bit(Vp9DefaultProbabilities.pareto(probabilities[offset + 2] & 255, node - 2));
            branch = TREE[branch + bit];
        } while (branch > 0);
        int token = -branch;
        if (token == 0) {
            return 0;
        }
        int magnitude = BASE[token];
        if (token >= 5) {
            int extra = 0;
            if (token == 10) {
                // 분류 6은 깊이가 8을 넘는 만큼 추가 상위 비트를 확률 255로 읽는다.
                for (int e = 8; e < depth; e++) {
                    extra = (extra << 1) | input.bit(255);
                }
            }
            for (int probability : CATEGORY[token - 5]) { // 분류에 해당하는 추가 비트를 상위부터 읽는다.
                extra = (extra << 1) | input.bit(probability);
            }
            magnitude += extra;
        }
        return input.bit(128) == 0 ? magnitude : -magnitude;
    }

    /** Returns the coefficient's context energy class. / 계수의 문맥 에너지 분류를 반환한다.
     * @param coefficient a signed coefficient, excluding END / END를 제외한 부호 있는 계수
     * @return energy class zero through five / 에너지 분류 0~5
     */
    static int energy(int coefficient) {
        int magnitude = Math.abs(coefficient);
        if (magnitude < 3) {
            return magnitude;
        }
        if (magnitude < 5) {
            return 3;
        }
        return magnitude < 11 ? 4 : 5;
    }
}
