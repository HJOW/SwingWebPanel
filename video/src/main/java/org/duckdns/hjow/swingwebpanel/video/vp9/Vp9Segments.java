package org.duckdns.hjow.swingwebpanel.video.vp9;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Per-frame VP9 segmentation features and probabilities. / 프레임별 VP9 세그먼트 특성과 확률. */
final class Vp9Segments {

    /** The number of simultaneous segments. / 동시에 쓸 수 있는 세그먼트 수. */
    static final int COUNT = 8;
    /** Per-segment base quantizer adjustment. / 세그먼트별 기본 양자화 조정. */
    static final int QUANTIZER = 0;
    /** Per-segment loop filter adjustment. / 세그먼트별 루프 필터 조정. */
    static final int FILTER = 1;
    /** Explicit logical reference name including intra. / 인트라를 포함한 명시적 논리 참조 이름. */
    static final int REFERENCE = 2;
    /** Feature that suppresses coded residuals and inter motion differences. / 잔차와 인터 움직임 차이의 부호화를 생략하는 특성. */
    static final int SKIP = 3;
    /** A feature with this value is inactive. / 이 값인 특성은 비활성이다. */
    static final int UNSET = Integer.MIN_VALUE;
    /** Bit widths for the four feature values. / 특성 값 네 개의 비트 너비. */
    private static final int[] WIDTHS = { 8, 6, 2, 0 };

    /** Whether segments affect this frame. / 세그먼트가 이 프레임에 영향을 주는지 여부. */
    final boolean enabled;
    /** Whether a new segment map is coded. / 새 세그먼트 맵이 부호화되었는지 여부. */
    final boolean update;
    /** Whether the map can reuse predictions from the previous frame. / 맵이 이전 프레임의 예측을 쓸 수 있는지 여부. */
    final boolean temporal;
    /** Whether signed values replace the base value. / 부호 있는 값이 기본값을 대체하는지 여부. */
    final boolean absolute;
    /** Seven branch probabilities of the segment identifier tree. / 세그먼트 식별자 트리의 분기 확률 일곱 개. */
    final int[] tree;
    /** Three probabilities for the predicted-segment flag. / 세그먼트 예측 플래그의 확률 세 개. */
    final int[] prediction;
    /** Feature values, with UNSET representing a disabled feature. / 특성 값. UNSET은 비활성 특성이다. */
    private final int[][] features;

    /** Captures the segment table with its map update flags. / 맵 갱신 플래그와 세그먼트 표를 보관한다.
     * @param enabled whether the frame uses segmentation / 프레임의 세그먼트 사용 여부
     * @param update whether the map is updated / 맵을 갱신하는지 여부
     * @param temporal whether the map predicts from prior segments / 이전 세그먼트에서 맵을 예측하는지 여부
     * @param absolute whether feature offsets replace their base / 특성 오프셋이 기본값을 대체하는지 여부
     * @param tree segment tree probabilities / 세그먼트 트리 확률
     * @param prediction temporal prediction probabilities / 시간 예측 확률
     * @param features feature values or UNSET / 특성 값 또는 UNSET
     */
    private Vp9Segments(boolean enabled, boolean update, boolean temporal, boolean absolute, int[] tree, int[] prediction, int[][] features) {
        this.enabled = enabled;
        this.update = update;
        this.temporal = temporal;
        this.absolute = absolute;
        this.tree = tree;
        this.prediction = prediction;
        this.features = features;
    }

    /** Reads segmentation state, preserving features when the header signals no data update. / 데이터 갱신이 없으면 이전 특성을 유지해 세그먼트 상태를 읽는다.
     * @param bits uncompressed header input / 비압축 헤더 입력
     * @param previous previous segmentation data when past state is available / 이전 상태를 사용할 수 있으면 이전 세그먼트 데이터
     * @return current segmentation parameters / 현재 세그먼트 매개변수
     * @throws MediaException on truncated data / 데이터가 잘렸으면
     */
    static Vp9Segments read(Vp9Bits bits, Vp9Segments previous) throws MediaException {
        boolean enabled = bits.flag();
        boolean update = enabled && bits.flag();
        int[] tree = update ? probabilities(bits, 7) : null;
        boolean temporal = update && bits.flag();
        int[] prediction = temporal ? probabilities(bits, 3) : null;
        boolean replace = enabled && bits.flag();
        boolean absolute = replace ? bits.flag() : previous != null && previous.absolute;
        int[][] features;
        if (replace || previous == null) { // 새 표 또는 독립 프레임의 기본 표를 초기화한다.
            features = new int[COUNT][WIDTHS.length];
            for (int segment = 0; segment < COUNT; segment++) {
                Arrays.fill(features[segment], UNSET);
                for (int f = 0; replace && f < WIDTHS.length; f++) { // 활성 특성의 값과 부호를 읽는다.
                    if (bits.flag()) {
                        features[segment][f] = f < 2 ? bits.signed(WIDTHS[f]) : f == SKIP ? 0 : bits.read(WIDTHS[f]);
                    }
                }
            }
        } else {
            features = previous.features;
        }
        return new Vp9Segments(enabled, update, temporal, absolute, tree, prediction, features);
    }

    /** Gets an active feature. / 활성 특성의 값을 구한다.
     * @param segment the block's segment ID / 블록의 세그먼트 번호
     * @param feature feature index / 특성 번호
     * @return signed or unsigned feature value, or UNSET / 부호 있거나 없는 특성 값 또는 UNSET
     */
    int feature(int segment, int feature) {
        return enabled ? features[segment][feature] : UNSET;
    }

    /** Applies an absolute or relative feature to its base value. / 절대 또는 상대 특성을 기본값에 적용한다.
     * @param segment segment identifier / 세그먼트 번호
     * @param feature quantizer or loop-filter feature / 양자화 또는 루프 필터 특성
     * @param base value outside segmentation / 세그먼트 적용 전 값
     * @param max maximum permitted value / 허용 최댓값
     * @return adjusted and clipped value / 조정하고 범위를 제한한 값
     */
    int adjust(int segment, int feature, int base, int max) {
        int value = feature(segment, feature);
        return value == UNSET ? base : Math.max(0, Math.min(max, absolute ? value : base + value));
    }

    /** Reads optional probabilities, using 255 for an absent entry. / 선택 확률을 읽으며 생략한 항목은 255로 정한다.
     * @param bits uncompressed header input / 비압축 헤더 입력
     * @param count entry count / 항목 수
     * @return probability values / 확률 값
     * @throws MediaException on truncated data / 데이터가 잘렸으면
     */
    private static int[] probabilities(Vp9Bits bits, int count) throws MediaException {
        int[] probabilities = new int[count];
        for (int i = 0; i < count; i++) { // 갱신 플래그로 확률 값을 읽거나 초기값을 사용한다.
            probabilities[i] = bits.flag() ? bits.read(8) : 255;
        }
        return probabilities;
    }
}
