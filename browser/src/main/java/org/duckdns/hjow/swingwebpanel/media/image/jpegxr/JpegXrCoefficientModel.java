package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

/** Tracks the refinement width of one component group within a JPEG XR band (T.832 §8.12).
 * T.832 8.12절에 따라 JPEG XR 밴드 하나에서 성분 그룹의 보정 비트 너비를 추적한다. */
final class JpegXrCoefficientModel {
    /** Current number of refinement bits. / 현재 보정 비트 수. */
    int bits;
    /** Cumulative model state. / 누적 모델 상태. */
    private int state;
    /** Weight applied to the count of coded magnitudes. / 부호화한 크기의 개수에 적용하는 가중치. */
    private final int weight;

    /** Starts a refinement model for one band and component group. / 한 밴드와 성분 그룹의 보정 모델을 시작한다.
     * @param bits initial refinement width / 초기 보정 비트 너비
     * @param weight weight for the coded magnitude count / 부호화한 크기 개수의 가중치 */
    JpegXrCoefficientModel(int bits, int weight) {
        this.bits = bits;
        this.weight = weight;
    }

    /** Updates the model after one macroblock. / 매크로블록 하나를 처리한 뒤 모델을 갱신한다.
     * @param highCount number of prefix-coded nonzero magnitudes / 접두 부호로 읽은 0이 아닌 크기의 개수 */
    void update(int highCount) {
        int delta = (highCount * weight - 70) >> 2;
        // 충분히 작거나 큰 변화량만 누적한다. 경계를 넘으면 다음 블록의 읽기 너비가 바뀐다.
        if (delta <= -8) {
            state += Math.max(-16, delta + 4);
            if (state < -8) {
                state = bits == 0 ? -8 : 0;
                bits = Math.max(0, bits - 1);
            }
        } else if (delta >= 8) {
            state += Math.min(15, delta - 4);
            if (state > 8) {
                state = bits == 15 ? 8 : 0;
                bits = Math.min(15, bits + 1);
            }
        }
    }
}
