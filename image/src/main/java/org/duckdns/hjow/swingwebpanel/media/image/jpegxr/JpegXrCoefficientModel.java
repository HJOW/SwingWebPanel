package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Tracks the refinement width of one component group within a JPEG XR band (T.832 §8.12).
 * T.832 8.12절에 따라 JPEG XR 밴드 하나에서 성분 그룹의 보정 비트 너비를 추적한다. */
final class JpegXrCoefficientModel {
    /** Initial DC, low-pass and high-pass refinement widths. / DC·저역·고역의 초기 보정 비트 너비. */
    private static final int[] INITIAL_WIDTHS = { 8, 4, 0 };
    /** Refinement weights for additional full-resolution components by band (T.832 table 116).
     * T.832 표 116의 대역 및 전체 해상도 추가 성분 수별 보정 가중치. */
    private static final int[][] FULL_WEIGHTS = {
            { 0, 240, 120, 80, 60, 48, 40, 34, 30, 27, 24, 22, 20, 18, 17, 16 },
            { 0, 12, 6, 4, 3, 2, 2, 2, 2, 1, 1, 1, 1, 1, 1, 1 },
            { 0, 16, 8, 5, 4, 3, 3, 2, 2, 2, 2, 1, 1, 1, 1, 1 }
    };
    /** Refinement weights for subsampled color (4:2:0 and 4:2:2) by band. / 서브샘플 색(4:2:0, 4:2:2)의 대역별 보정 가중치. */
    private static final int[][] SUBSAMPLED_WEIGHTS = { { 120, 37, 2 }, { 120, 18, 1 } };
    /** Current number of refinement bits. / 현재 보정 비트 수. */
    int bits;
    /** Cumulative model state. / 누적 모델 상태. */
    private int state;
    /** Weight applied to the count of coded magnitudes. / 부호화한 크기의 개수에 적용하는 가중치. */
    private final int weight;
    /** Right shift applied after weighting the count. / 개수의 가중치를 적용한 뒤의 오른쪽 비트 이동량. */
    private final int shift;

    /** Starts a refinement model for one band and component group. / 한 밴드와 성분 그룹의 보정 모델을 시작한다.
     * @param bits initial refinement width / 초기 보정 비트 너비
     * @param weight weight for the coded magnitude count / 부호화한 크기 개수의 가중치 */
    JpegXrCoefficientModel(int bits, int weight) {
        this(bits, weight, 0);
    }

    /** Starts a refinement model supporting a fractional weight. / 분수 가중치를 적용하는 보정 모델을 시작한다.
     * @param bits initial refinement width / 초기 보정 비트 너비
     * @param weight numerator of the weight / 가중치의 분자
     * @param shift right shift after applying the numerator / 분자를 곱한 뒤의 오른쪽 비트 이동량 */
    JpegXrCoefficientModel(int bits, int weight, int shift) {
        this.bits = bits;
        this.weight = weight;
        this.shift = shift;
    }

    /** Starts the refinement model shared by every component after the first.
     * 첫 성분을 제외한 각 성분이 공유하는 보정 모델을 시작한다.
     * @param band zero for DC, one for LP, two for HP / DC는 0, 저역은 1, 고역은 2
     * @param color coded plane color identifier / 부호화 평면 색 번호
     * @param components number of components in the plane / 평면의 성분 수
     * @return refinement model for the additional components / 추가 성분의 보정 모델 */
    static JpegXrCoefficientModel secondary(int band, int color, int components) {
        // 서브샘플 색차에는 부호화 성분 개수와 무관한 가중치 표를 적용한다.
        if (color == 1 || color == 2) {
            return new JpegXrCoefficientModel(INITIAL_WIDTHS[band], SUBSAMPLED_WEIGHTS[color - 1][band]);
        }
        return new JpegXrCoefficientModel(INITIAL_WIDTHS[band], FULL_WEIGHTS[band][components - 1], band == 2 ? 4 : 0);
    }

    /** Updates the model after one macroblock. / 매크로블록 하나를 처리한 뒤 모델을 갱신한다.
     * @param highCount number of prefix-coded nonzero magnitudes / 접두 부호로 읽은 0이 아닌 크기의 개수 */
    void update(int highCount) {
        int delta = (((highCount * weight) >> shift) - 70) >> 2;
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

    /** Adds refinement bits and their signs to the coefficients of one block.
     * 블록 하나의 계수에 보정 비트와 부호를 더한다.
     * @param input refinement packet or null if omitted / 보정 패킷. 생략한 경우 null.
     * @param values block data with prefix-coded high values / 접두 부호로 읽은 상위 값이 있는 블록 자료
     * @param offset first index of the block / 블록의 첫 인덱스
     * @param width model width before trimming / 절삭하기 전 모델 비트 너비
     * @param trim number of discarded low bits / 없앤 하위 비트 개수
     * @throws MediaException if input is truncated or a coefficient would overflow / 입력이 잘리거나 계수 범위를 넘으면 발생 */
    static void refine(JpegXrBits input, int[] values, int offset, int width, int trim) throws MediaException {
        if (width == 0) {
            return;
        }
        // 보정 비트는 DC를 건너뛰고 열 우선 순서로 적용한다.
        for (int k = 1; k < 16; k++) {
            int index = offset + (((k & 3) << 2) | (k >>> 2));
            values[index] = refineValue(input, values[index], width, trim);
        }
    }

    /** Adds the coded refinement to one coefficient. / 계수 하나에 부호화한 보정 값을 더한다.
     * @param input refinement packet or null if omitted / 보정 패킷. 생략한 경우 null.
     * @param prefix prefix-coded high value / 접두 부호로 읽은 상위 값
     * @param width model width before trimming / 절삭하기 전 모델 비트 너비
     * @param trim number of discarded low bits / 없앤 하위 비트 개수
     * @return reconstructed signed coefficient / 복원한 부호 있는 계수
     * @throws MediaException if the refinement is truncated or overflows / 보정 값이 잘리거나 범위를 넘으면 발생 */
    static int refineValue(JpegXrBits input, int prefix, int width, int trim) throws MediaException {
        int active = input == null ? 0 : Math.max(0, width - trim);
        int extra = active == 0 ? 0 : input.read(active) << trim;
        long high = (long) prefix << width;
        boolean negative = high < 0 || high == 0 && extra != 0 && input.flag();
        return checked(high + (negative ? -extra : extra));
    }

    /** Writes the refinement bits of one raster block in column order.
     * 행 우선 블록 하나의 보정 비트를 열 우선 순서로 쓴다.
     * @param bits output refinement packet / 출력 보정 패킷
     * @param values full signed coefficients / 전체 부호 있는 계수
     * @param offset start of the block / 블록의 시작 위치
     * @param width number of low bits / 하위 비트 너비 */
    static void writeRefinement(JpegXrBitWriter bits, int[] values, int offset, int width) {
        if (width == 0) {
            return;
        }
        // 상위 부분이 0인 계수의 부호는 0이 아닌 보정 값 뒤에서만 쓴다.
        for (int k = 1; k < 16; k++) {
            int value = values[offset + (((k & 3) << 2) | (k >>> 2))];
            int magnitude = Math.abs(value);
            bits.write(magnitude, width);
            if (magnitude != 0 && magnitude >>> width == 0) {
                bits.write(value < 0 ? 1 : 0, 1);
            }
        }
    }

    /** Determines whether a block contains any prefix-coded coefficient. / 블록에 접두 부호로 쓰는 계수가 있는지 확인한다.
     * @param values full signed coefficients / 전체 부호 있는 계수
     * @param offset block start index / 블록 첫 인덱스
     * @param width lower-bit refinement width / 하위 보정 비트 너비
     * @return true if any non-DC coefficient has nonzero high bits / DC 이외 계수의 상위 비트가 0이 아니면 true */
    static boolean hasHigh(int[] values, int offset, int width) {
        // 첫 위치의 DC는 별도 대역에서 처리한다.
        for (int i = 1; i < 16; i++) {
            if (Math.abs(values[offset + i]) >>> width != 0) {
                return true;
            }
        }
        return false;
    }

    /** Checks the signed range of a decoded or predicted coefficient. / 복호하거나 예측한 계수의 부호 있는 정수 범위를 확인한다.
     * @param value reconstructed coefficient / 복원한 계수
     * @return signed coefficient / 부호 있는 계수
     * @throws MediaException on coefficient overflow / 계수 범위를 넘으면 발생 */
    static int checked(long value) throws MediaException {
        if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
            throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: coefficient overflow");
        }
        return (int) value;
    }
}
