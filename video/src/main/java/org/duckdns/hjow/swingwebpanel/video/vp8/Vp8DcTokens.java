package org.duckdns.hjow.swingwebpanel.video.vp8;

import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8CoeffTables;

/** Writes VP8 coefficient blocks that contain only a DC term. / DC 성분만 포함하는 VP8 계수 블록을 쓴다. */
final class Vp8DcTokens {
    /** The frame keeps all default coefficient probabilities. / 이 프레임은 모든 기본 계수 확률을 유지한다. */
    private static final int[] PROBABILITIES = Vp8CoeffTables.newProbabilities();
    /** Extra decisions for each magnitude category (RFC 6386 §13.2). / 크기 범주별 추가 결정의 확률(RFC 6386 §13.2). */
    private static final int[][] EXTRA = {
        { 159 }, { 165, 145 }, { 173, 148, 140 }, { 176, 155, 140, 135 },
        { 180, 157, 141, 134, 130 }, { 254, 254, 243, 230, 196, 177, 153, 140, 133, 130, 129 }
    };
    /** Smallest coefficient magnitude in each category. / 범주별 최소 계수 크기. */
    private static final int[] BASE = { 5, 7, 11, 19, 35, 67 };

    /** Prevents construction of this syntax helper. / 이 문법 보조 클래스의 생성을 막는다. */
    private Vp8DcTokens() {
    }

    /** Writes a DC coefficient, its sign and the block end. / DC 계수와 부호 및 블록 끝을 쓴다.
     * @param tokens arithmetic token partition / 산술 토큰 파티션
     * @param type VP8 coefficient type of the plane / 평면의 VP8 계수 종류
     * @param neighbors count of nonzero neighbor blocks / 비영 인접 블록 수
     * @param coefficient signed quantized DC value / 부호 있는 양자화 DC 값 */
    static void write(Vp8BoolEncoder tokens, int type, int neighbors, int coefficient) {
        int node = (type * 24 + neighbors) * 11;
        int magnitude = Math.abs(coefficient);
        tokens.write(magnitude == 0 ? 0 : 1, PROBABILITIES[node]);
        if (magnitude == 0) {
            return;
        }
        tokens.write(1, PROBABILITIES[node + 1]); // 영 토큰 뒤의 분기에서 영이 아닌 DC를 쓴다.
        tokens.write(magnitude == 1 ? 0 : 1, PROBABILITIES[node + 2]);
        if (magnitude > 1) {
            writeMagnitude(tokens, node, magnitude);
        }
        tokens.write(coefficient < 0 ? 1 : 0, 128);
        int acEnd = (type * 24 + 3 + (magnitude == 1 ? 1 : 2)) * 11;
        tokens.write(0, PROBABILITIES[acEnd]);
    }

    /** Writes the decision path for a token with magnitude two or larger. / 크기 2 이상의 토큰 경로를 쓴다.
     * @param tokens arithmetic token partition / 산술 토큰 파티션
     * @param node first probability in the working context / 작업 문맥의 첫 확률 위치
     * @param magnitude absolute DC coefficient / DC 계수 절대값 */
    private static void writeMagnitude(Vp8BoolEncoder tokens, int node, int magnitude) {
        tokens.write(magnitude < 5 ? 0 : 1, PROBABILITIES[node + 3]);
        if (magnitude < 5) {
            tokens.write(magnitude == 2 ? 0 : 1, PROBABILITIES[node + 4]);
            if (magnitude > 2) {
                tokens.write(magnitude - 3, PROBABILITIES[node + 5]);
            }
            return;
        }
        int category = 0;
        while (category + 1 < BASE.length && magnitude >= BASE[category + 1]) { // 범주가 시작하는 최솟값으로 토큰을 고른다.
            category++;
        }
        tokens.write(category < 2 ? 0 : 1, PROBABILITIES[node + 6]);
        if (category < 2) {
            tokens.write(category, PROBABILITIES[node + 7]);
        } else {
            int group = (category - 2) / 2;
            tokens.write(group, PROBABILITIES[node + 8]);
            tokens.write(category & 1, PROBABILITIES[node + 9 + group]);
        }
        int[] extra = EXTRA[category];
        int value = magnitude - BASE[category];
        for (int i = 0; i < extra.length; i++) { // 범주 안 오프셋을 상위 비트부터 쓴다.
            tokens.write((value >>> (extra.length - i - 1)) & 1, extra[i]);
        }
    }
}
