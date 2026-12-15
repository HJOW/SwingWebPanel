package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Reads DC residuals while adapting the coefficient model within one JPEG XR tile plane.
 * JPEG XR 타일 평면 하나에서 계수 모델을 적응시키며 DC 잔차를 읽는다. */
final class JpegXrDcReader {
    /** Prefix codes of the jointly signalled YUV presence flags, indexed by flag value. / YUV 성분 존재 값으로 조회하는 접두 코드. */
    private static final int[] YUV_CODES = { 2, 1, 1, 1, 3, 2, 0, 3 };
    /** Width in bits of each YUV presence code. / YUV 성분 존재 코드의 비트 수. */
    private static final int[] YUV_WIDTHS = { 2, 3, 5, 4, 2, 3, 5, 3 };
    /** Prefix codes for the two absolute-level VLC tables. / 절대 계수 수준 VLC 표 두 개의 접두 코드. */
    private static final int[][] LEVEL_CODES = { { 1, 2, 3, 1, 1, 0, 1 }, { 1, 1, 1, 1, 1, 0, 1 } };
    /** Length of each absolute-level prefix, in table and symbol order. / 표와 기호 순서의 절대 계수 수준 접두 길이. */
    private static final int[][] LEVEL_WIDTHS = { { 2, 2, 2, 3, 4, 5, 5 }, { 1, 2, 3, 4, 5, 6, 6 } };
    /** Absolute-level base values before escape mode. / 이스케이프 모드 이전의 절대 수준 기본 값. */
    private static final int[] LEVEL_BASE = { 2, 3, 4, 6, 10, 14 };
    /** Refinement bits for each ordinary absolute-level symbol. / 일반 절대 수준 기호마다 읽는 추가 비트 수. */
    private static final int[] LEVEL_BITS = { 0, 0, 1, 2, 2, 2 };
    /** Contribution of each absolute-level symbol to adaptive table selection. / 각 절대 수준 기호가 적응 표 선택에 주는 변화량. */
    private static final int[] LEVEL_DELTA = { 1, 0, -1, -1, -1, -1, -1 };
    /** Secondary DC model weights by coded component count. / 부호화 성분 수에 따른 두 번째 DC 모델의 가중치. */
    private static final int[] SECONDARY_WEIGHTS = { 0, 240, 120, 80, 60, 48, 40, 34, 30, 27, 24, 22, 20, 18, 17, 16 };

    /** Whether YUV components use a shared prefix for their presence flags. / YUV 성분이 존재 접두 코드를 공유하는지 여부. */
    private final boolean yuv;
    /** Number of DC residuals read per macroblock. / 매크로블록마다 읽는 DC 잔차 개수. */
    private final int components;
    /** Two models for refinement of the first and subsequent components. / 첫 성분과 나머지 성분의 추가 비트를 위한 두 모델. */
    private final Model[] models = { new Model(), new Model() };
    /** Two independent VLC tables for luma and chroma absolute levels. / 휘도·색차의 절대 수준을 위한 두 개의 독립 VLC 표. */
    private final Levels[] levels = { new Levels(), new Levels() };

    /** Starts the DC state for one image plane at a tile boundary. / 타일 경계에서 영상 평면 하나의 DC 상태를 시작한다.
     * @param plane plane settings / 평면 설정
     * @throws MediaException if the component count exceeds the DC model table / 성분 수가 DC 모델 표의 범위를 넘으면 발생 */
    JpegXrDcReader(JpegXrPlaneHeader plane) throws MediaException {
        components = plane.components;
        if (components < 1 || components > SECONDARY_WEIGHTS.length) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "JPEG XR: unsupported DC component count");
        }
        yuv = plane.color >= 1 && plane.color <= 3;
        models[0].weight = 240;
        models[1].weight = plane.color == 1 || plane.color == 2 ? 120 : SECONDARY_WEIGHTS[components - 1];
    }

    /** Reads a macroblock of DC residuals into a caller's component array. / 매크로블록 하나의 DC 잔차를 호출자의 성분 배열에 읽는다.
     * @param bits tile packet bits / 타일 패킷 비트
     * @param values destination array / 값을 채울 배열
     * @param block column of the macroblock within the tile / 타일 내 매크로블록 열
     * @param blockCount number of macroblock columns in the tile / 타일의 매크로블록 열 개수
     * @throws MediaException for a damaged residual or truncated tile / 손상된 잔차나 잘린 타일이면 발생 */
    void readMacroblock(JpegXrBits bits, int[] values, int block, int blockCount) throws MediaException {
        int joint = yuv ? symbol(bits, YUV_CODES, YUV_WIDTHS) : 0;
        int primaryCount = 0;
        int secondaryCount = 0;
        // 첫 성분과 나머지 성분의 존재 정보를 각각 모델에 모은다.
        for (int component = 0; component < components; component++) {
            boolean present = yuv ? (joint & (4 >>> component)) != 0 : bits.flag();
            int model = component == 0 ? 0 : 1;
            if (present && model == 0) {
                primaryCount++;
            } else if (present) {
                secondaryCount++;
            }
            Levels level = levels[yuv ? model : 0];
            values[component] = residual(bits, present ? level.read(bits) - 1L : 0L, models[model].bits);
        }
        models[0].update(primaryCount);
        if (components > 1) {
            models[1].update(secondaryCount);
        }
        if (block == blockCount - 1 || block % 16 == 0) {
            levels[0].adapt();
            levels[1].adapt();
        }
    }

    /** Reconstructs a signed residual from its high and low magnitude parts. / 크기의 상위·하위 부분으로 부호 있는 잔차를 만든다.
     * @param input tile packet / 타일 패킷
     * @param high prefix-coded part of the magnitude / 접두 코드로 부호화한 크기의 상위 부분
     * @param lowBits number of low bits / 하위 비트 수
     * @return signed residual / 부호 있는 잔차
     * @throws MediaException on overflow or a truncated field / 범위 초과 또는 필드 잘림이면 발생 */
    private static int residual(JpegXrBits input, long high, int lowBits) throws MediaException {
        long magnitude = (high << lowBits) | (lowBits == 0 ? 0 : input.read(lowBits));
        if (magnitude == 0) {
            return 0;
        }
        long value = input.flag() ? -magnitude : magnitude;
        if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
            throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: DC residual exceeds the coefficient range");
        }
        return (int) value;
    }

    /** Reads a prefix-coded symbol, trying the table widths in increasing order. / 표의 길이를 짧은 것부터 검사하여 접두 부호를 읽는다.
     * @param bits current tile input / 현재 타일 입력
     * @param codes prefix codes indexed by symbol / 기호로 조회하는 접두 코드
     * @param widths bit width of each code / 코드별 비트 너비
     * @return decoded symbol / 해석한 기호
     * @throws MediaException if no prefix matches or the stream ends / 일치하는 접두 코드가 없거나 스트림이 끝나면 발생 */
    private static int symbol(JpegXrBits bits, int[] codes, int[] widths) throws MediaException {
        int code = 0;
        // 표의 최대 길이인 6비트까지 한 비트씩 추가한다.
        for (int width = 1; width <= 6; width++) {
            code = (code << 1) | bits.read(1);
            // 같은 길이의 코드 가운데 일치하는 기호를 찾는다.
            for (int i = 0; i < codes.length; i++) {
                if (widths[i] == width && codes[i] == code) {
                    return i;
                }
            }
        }
        throw new MediaException(MediaException.Kind.CORRUPT, "JPEG XR: unknown DC prefix code");
    }

    /** Tracks the coded refinement width for one DC component group. / 한 DC 성분 그룹의 추가 부호화 비트 수를 추적한다. */
    private static final class Model {
        /** Current refinement bit count. / 현재 추가 비트 수. */
        int bits = 8;
        /** Cumulative model state. / 누적 모델 상태. */
        int state;
        /** Weight applied to the number of coded high values. / 부호화한 상위 값 개수에 적용하는 가중치. */
        int weight;

        /** Updates the DC width after a macroblock (T.832 §8.12.2). / 매크로블록 처리 후 T.832 8.12.2절에 따라 DC 너비를 갱신한다.
         * @param highCount number of present high values / 존재하는 상위 값의 개수 */
        void update(int highCount) {
            int delta = (highCount * weight - 70) >> 2;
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

    /** Adaptive two-table absolute-level coding context. / 두 표를 쓰는 절대 수준 적응 부호화 문맥. */
    private static final class Levels {
        /** Active prefix table index. / 활성 접두 표 번호. */
        private int table;
        /** Accumulated preference for the alternative table. / 대체 표에 대한 누적 선호 값. */
        private int discriminant;

        /** Reads an absolute level and accumulates the adaptation statistic. / 절대 수준을 읽고 적응 통계를 누적한다.
         * @param bits current tile input / 현재 타일 입력
         * @return absolute level including its syntax bias / 구문 편향을 포함한 절대 수준
         * @throws MediaException for malformed or truncated input / 잘못되거나 잘린 입력이면 발생 */
        int read(JpegXrBits bits) throws MediaException {
            int index = symbol(bits, LEVEL_CODES[table], LEVEL_WIDTHS[table]);
            discriminant += LEVEL_DELTA[index];
            if (index < LEVEL_BASE.length) {
                int extra = LEVEL_BITS[index];
                return LEVEL_BASE[index] + (extra == 0 ? 0 : bits.read(extra));
            }
            int width = bits.read(4) + 4;
            // 이스케이프 길이의 두 확장은 바로 앞 길이가 최대일 때만 읽는다.
            if (width == 19) {
                width += bits.read(2);
                if (width == 22) {
                    width += bits.read(3);
                }
            }
            return 2 + (1 << width) + bits.read(width);
        }

        /** Chooses a prefix table at the macroblock adaptation boundary. / 매크로블록 적응 경계에서 사용할 접두 표를 고른다. */
        void adapt() {
            if (table == 0 && discriminant > 8) {
                table = 1;
                discriminant = 0;
            } else if (table == 1 && discriminant < -8) {
                table = 0;
                discriminant = 0;
            } else {
                discriminant = Math.max(-64, Math.min(64, discriminant));
            }
        }
    }
}
