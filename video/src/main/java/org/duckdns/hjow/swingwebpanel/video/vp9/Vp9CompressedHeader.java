package org.duckdns.hjow.swingwebpanel.video.vp9;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Applies VP9 compressed header updates to a caller-supplied probability context.
 * Probability groups use the bitstream order of section 6.3, including omitted coefficient contexts.
 * <p>
 * 호출자가 제공한 확률 문맥에 VP9 압축 헤더의 갱신을 적용한다.
 * 확률 그룹은 생략된 계수 문맥을 포함해 6.3절 비트스트림 순서를 사용한다.
 */
final class Vp9CompressedHeader {

    /** Probability offsets of the transform size groups. / 변환 크기 그룹의 확률 오프셋. */
    static final int TRANSFORM = 0;
    /** Coefficient probabilities per transform size. / 변환 크기당 계수 확률 수. */
    static final int COEFFICIENTS_PER_TRANSFORM = 396;
    /** First coefficient probability. / 첫 계수 확률. */
    static final int COEFFICIENT = TRANSFORM + 12;
    /** First skip probability. / 첫 스킵 확률. */
    static final int SKIP = COEFFICIENT + 4 * COEFFICIENTS_PER_TRANSFORM;
    /** First inter mode probability. / 첫 인터 모드 확률. */
    static final int INTER_MODE = SKIP + 3;
    /** First interpolation filter probability. / 첫 보간 필터 확률. */
    static final int INTERPOLATION = INTER_MODE + 21;
    /** First intra/inter selector probability. / 첫 인트라·인터 선택 확률. */
    static final int IS_INTER = INTERPOLATION + 8;
    /** First compound reference selector probability. / 첫 복합 참조 선택 확률. */
    static final int COMPOUND_MODE = IS_INTER + 4;
    /** First single reference probability. / 첫 단일 참조 확률. */
    static final int SINGLE_REFERENCE = COMPOUND_MODE + 5;
    /** First compound reference probability. / 첫 복합 참조 확률. */
    static final int COMPOUND_REFERENCE = SINGLE_REFERENCE + 10;
    /** First intra luma mode probability for inter frames. / 인터 프레임의 첫 인트라 휘도 모드 확률. */
    static final int LUMA_MODE = COMPOUND_REFERENCE + 5;
    /** First inter frame partition probability. / 첫 인터 프레임 분할 확률. */
    static final int PARTITION = LUMA_MODE + 36;
    /** First motion vector probability. / 첫 움직임 벡터 확률. */
    static final int MOTION_VECTOR = PARTITION + 48;
    /** First chroma mode probability. Adapted by tiles rather than coded in the header. / 첫 색차 모드 확률. 헤더에서 읽지 않고 타일의 관측치로 갱신한다. */
    static final int CHROMA_MODE = MOTION_VECTOR + 69;
    /** Number of probabilities in the stored context. / 저장하는 문맥의 확률 수. */
    static final int PROBABILITIES = CHROMA_MODE + 90;

    /** Frame transform mode or lossless 4×4. / 프레임 변환 모드 또는 무손실 4×4. */
    final int transformMode;
    /** Reference selector mode (0 single, 1 compound, 2 block-selected). / 참조 선택 모드(0 단일, 1 복합, 2 블록별). */
    final int referenceMode;
    /** Updated copy of the input context. / 입력 문맥의 갱신된 복사본. */
    final byte[] probabilities;

    /** Captures a successfully parsed context. / 분석이 완료된 문맥을 담는다.
     * @param transformMode transform mode / 변환 모드
     * @param referenceMode reference selector mode / 참조 선택 모드
     * @param probabilities the updated context / 갱신된 문맥
     */
    private Vp9CompressedHeader(int transformMode, int referenceMode, byte[] probabilities) {
        this.transformMode = transformMode;
        this.referenceMode = referenceMode;
        this.probabilities = probabilities;
    }

    /** Parses one compressed partition. On failure the caller's context stays intact.
     * 압축 파티션 하나를 읽는다. 실패하면 호출자의 기존 문맥을 유지한다.
     * @param packet bytes containing the partition / 파티션을 담은 바이트
     * @param frame the uncompressed header / 비압축 헤더
     * @param probabilities initial context in syntax order / 구문 순서의 초기 문맥 확률
     * @return transform and reference modes and the updated probability context / 변환·참조 모드와 갱신 확률 문맥
     * @throws MediaException for damaged arithmetic syntax / 산술 구문이 손상되었으면
     */
    static Vp9CompressedHeader parse(byte[] packet, Vp9FrameHeader frame, byte[] probabilities) throws MediaException {
        if (probabilities.length != PROBABILITIES) {
            throw new IllegalArgumentException("VP9 probability context size");
        }
        Vp9BoolDecoder bits = new Vp9BoolDecoder(packet, frame.compressedStart, frame.compressedEnd);
        byte[] next = Arrays.copyOf(probabilities, PROBABILITIES);
        int txMode = frame.lossless ? 0 : bits.literal(2);
        if (txMode == 3) {
            txMode += bits.bit(128);
        }
        if (txMode == 4) {
            update(bits, next, TRANSFORM, 12);
        }
        // 실제 사용하는 변환 크기와 갱신 플래그가 있는 계수 그룹만 바꾼다.
        for (int tx = 0; tx <= Math.min(txMode, 3); tx++) {
            if (bits.bit(128) != 0) {
                update(bits, next, COEFFICIENT + tx * COEFFICIENTS_PER_TRANSFORM, COEFFICIENTS_PER_TRANSFORM);
            }
        }
        update(bits, next, SKIP, 3);
        int refMode = frame.intra ? 0 : updateInter(bits, frame, next);
        bits.finish();
        return new Vp9CompressedHeader(txMode, refMode, next);
    }

    /** Updates the inter modes, references, partitions and motion vector probabilities.
     * 인터 모드, 참조, 분할과 움직임 벡터 확률을 갱신한다.
     * @param bits arithmetic decoder / 산술 복호기
     * @param frame uncompressed header / 비압축 헤더
     * @param next output probability context / 출력 확률 문맥
     * @return reference selector mode / 참조 선택 모드
     * @throws MediaException if the partition is truncated / 파티션이 잘렸으면
     */
    private static int updateInter(Vp9BoolDecoder bits, Vp9FrameHeader frame, byte[] next) throws MediaException {
        update(bits, next, INTER_MODE, 21);
        if (frame.switchableFilter) {
            update(bits, next, INTERPOLATION, 8);
        }
        update(bits, next, IS_INTER, 4);
        int mode = 0;
        if (frame.compoundAllowed && bits.bit(128) != 0) {
            mode = 1 + bits.bit(128);
        }
        if (mode == 2) {
            update(bits, next, COMPOUND_MODE, 5);
        }
        if (mode != 1) {
            update(bits, next, SINGLE_REFERENCE, 10);
        }
        if (mode != 0) {
            update(bits, next, COMPOUND_REFERENCE, 5);
        }
        update(bits, next, LUMA_MODE, 36);
        update(bits, next, PARTITION, 48);
        int count = frame.highPrecision ? 69 : 65;
        for (int i = 0; i < count; i++) { // 움직임 벡터 확률은 차이가 아닌 7비트 홀수 값으로 갱신한다.
            if (bits.bit(252) != 0) {
                next[MOTION_VECTOR + i] = (byte) ((bits.literal(7) << 1) | 1);
            }
        }
        return mode;
    }

    /** Applies optional differential updates to a group. / 그룹에 선택적 차분 갱신을 적용한다.
     * @param bits arithmetic decoder / 산술 복호기
     * @param next output context / 출력 문맥
     * @param offset group offset / 그룹 오프셋
     * @param count group size / 그룹 크기
     * @throws MediaException if the partition is truncated / 파티션이 잘렸으면
     */
    private static void update(Vp9BoolDecoder bits, byte[] next, int offset, int count) throws MediaException {
        for (int i = offset; i < offset + count; i++) { // 선택된 각 확률의 차분을 반영한다.
            if (bits.bit(252) != 0) {
                next[i] = (byte) remap(delta(bits), next[i] & 255);
            }
        }
    }

    /** Reads the VP9 terminated subexponential difference. / VP9 종료형 준지수 차분을 읽는다.
     * @param bits arithmetic decoder / 산술 복호기
     * @return the coded difference index / 부호화된 차분 번호
     * @throws MediaException if the input is truncated / 입력이 잘렸으면
     */
    private static int delta(Vp9BoolDecoder bits) throws MediaException {
        if (bits.bit(128) == 0) {
            return bits.literal(4);
        }
        if (bits.bit(128) == 0) {
            return 16 + bits.literal(4);
        }
        if (bits.bit(128) == 0) {
            return 32 + bits.literal(5);
        }
        int prefix = bits.literal(7);
        return prefix < 65 ? 64 + prefix : (prefix << 1) - 1 + bits.bit(128);
    }

    /** Applies the inverse probability map and recenters around the previous value. / 역확률 매핑을 하고 이전 값을 중심으로 옮긴다.
     * @param delta coded difference index / 부호화한 차분 번호
     * @param previous previous probability / 이전 확률
     * @return the new probability / 새 확률
     */
    static int remap(int delta, int previous) {
        // 7, 20, …, 254가 먼저 나오고 나머지 수가 순서대로 이어진다. 마지막 253은 두 번 나온다.
        int tail = delta - 20;
        int value = tail < 0 ? 7 + 13 * delta : Math.min(253, tail + 1 + (tail + 6) / 12);
        int midpoint = previous - 1;
        if (midpoint * 2 <= 255) {
            return 1 + recenter(value, midpoint);
        }
        return 255 - recenter(value, 254 - midpoint);
    }

    /** Inverts the nonnegative recentering transform. / 음이 아닌 중심 이동 변환을 역산한다.
     * @param value mapped difference / 매핑한 차분
     * @param midpoint the recentering origin / 중심 이동 기준
     * @return inverse recentered value / 역변환 값
     */
    private static int recenter(int value, int midpoint) {
        if (value > 2 * midpoint) {
            return value;
        }
        return (value & 1) == 0 ? midpoint + (value >> 1) : midpoint - ((value + 1) >> 1);
    }
}
