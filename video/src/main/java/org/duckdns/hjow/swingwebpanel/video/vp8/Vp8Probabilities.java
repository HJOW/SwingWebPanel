package org.duckdns.hjow.swingwebpanel.video.vp8;

import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8BoolDecoder;
import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8CoeffTables;

/** VP8 entropy probabilities that may be carried from one frame to the next. / VP8에서 다음 프레임으로 이어질 수 있는 엔트로피 확률. */
final class Vp8Probabilities {
    /** Default row and column motion probabilities (RFC 6386 §17.2). / 세로·가로 움직임 기본 확률(RFC 6386 §17.2). */
    private static final int[][] DEFAULT_MOTION = {
        { 162, 128, 225, 146, 172, 147, 214, 39, 156, 128, 129, 132, 75, 145, 178, 206, 239, 254, 254 },
        { 164, 128, 204, 170, 119, 235, 140, 230, 228, 128, 130, 130, 74, 148, 180, 203, 236, 254, 254 }
    };
    /** Motion probability update flags by component and tree position (RFC 6386 §17.2). / 성분과 트리 위치별 움직임 확률의 갱신 플래그(RFC 6386 §17.2). */
    private static final int[][] MOTION_UPDATE = {
        { 237, 246, 253, 253, 254, 254, 254, 254, 254, 254, 254, 254, 254, 254, 250, 250, 252, 254, 254 },
        { 231, 243, 245, 253, 254, 254, 254, 254, 254, 254, 254, 254, 254, 254, 251, 251, 254, 254, 254 }
    };

    /** DCT token probabilities. / DCT 토큰 확률. */
    final int[] coefficients;
    /** Intra luma prediction mode probabilities used in interframes (RFC 6386 §12.3). / 인터 프레임의 휘도 인트라 예측 모드 확률(RFC 6386 §12.3). */
    final int[] luma;
    /** Intra chroma prediction mode probabilities used in interframes (RFC 6386 §12.2). / 인터 프레임의 색차 인트라 예측 모드 확률(RFC 6386 §12.2). */
    final int[] chroma;
    /** Motion tree probabilities for the vertical component, then horizontal. / 세로·가로 성분 순서의 움직임 트리 확률. */
    final int[][] motion;

    /** Initializes the key-frame entropy context. / 키 프레임의 엔트로피 문맥을 초기화한다. */
    Vp8Probabilities() {
        coefficients = Vp8CoeffTables.newProbabilities();
        luma = new int[] { 112, 86, 140, 37 };
        chroma = new int[] { 162, 101, 204 };
        motion = new int[][] { DEFAULT_MOTION[0].clone(), DEFAULT_MOTION[1].clone() };
    }

    /** Gives the current frame its own working probability tables. / 현재 프레임에 독립적인 작업 확률 표를 제공한다.
     * @param previous context inherited from the previous frame / 직전 프레임에서 이어받은 문맥 */
    Vp8Probabilities(Vp8Probabilities previous) {
        coefficients = previous.coefficients.clone();
        luma = previous.luma.clone();
        chroma = previous.chroma.clone();
        motion = new int[][] { previous.motion[0].clone(), previous.motion[1].clone() };
    }

    /** Applies optional mode and motion probability updates from an interframe header. / 인터 프레임 헤더의 선택적 모드·움직임 확률 갱신을 적용한다.
     * @param reader reader for the first partition / 첫 파티션의 리더 */
    void readInterUpdates(Vp8BoolDecoder reader) {
        updateModes(reader, luma);
        updateModes(reader, chroma);
        // 세로와 가로 벡터 성분의 확률을 각각 갱신한다.
        for (int component = 0; component < motion.length; component++) {
            for (int i = 0; i < motion[component].length; i++) { // RFC 6386의 순서로 갱신 플래그를 읽는다.
                if (reader.getBit(MOTION_UPDATE[component][i]) != 0) {
                    int value = reader.getLiteral(7);
                    motion[component][i] = value == 0 ? 1 : value << 1;
                }
            }
        }
    }

    /** Replaces one mode table if its header flag is set. / 헤더 플래그가 설정된 경우 모드 확률 표 하나를 교체한다.
     * @param reader reader for the first partition / 첫 파티션의 리더
     * @param values probability table to update / 갱신할 확률 표 */
    private static void updateModes(Vp8BoolDecoder reader, int[] values) {
        if (reader.getFlag() != 0) {
            for (int i = 0; i < values.length; i++) { // 갱신 플래그가 있으면 표의 모든 항목을 읽는다.
                values[i] = reader.getLiteral(8);
            }
        }
    }
}
