package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Reads DC residuals while adapting the coefficient model within one JPEG XR tile plane.
 * JPEG XR 타일 평면 하나에서 계수 모델을 적응시키며 DC 잔차를 읽는다. */
final class JpegXrDcReader {
    /** Prefix codes of the jointly signalled YUV presence flags, indexed by flag value. / YUV 성분 존재 값으로 조회하는 접두 코드. */
    private static final JpegXrVlc YUV_PRESENCE = new JpegXrVlc("10", "001", "00001", "0001", "11", "010", "00000", "011");
    /** Secondary DC model weights by coded component count. / 부호화 성분 수에 따른 두 번째 DC 모델의 가중치. */
    private static final int[] SECONDARY_WEIGHTS = { 0, 240, 120, 80, 60, 48, 40, 34, 30, 27, 24, 22, 20, 18, 17, 16 };

    /** Whether YUV components use a shared prefix for their presence flags. / YUV 성분이 존재 접두 코드를 공유하는지 여부. */
    private final boolean yuv;
    /** Number of DC residuals read per macroblock. / 매크로블록마다 읽는 DC 잔차 개수. */
    private final int components;
    /** Two models for refinement of the first and subsequent components. / 첫 성분과 나머지 성분의 추가 비트를 위한 두 모델. */
    private final Model[] models = { new Model(), new Model() };
    /** Two independent VLC tables for luma and chroma absolute levels. / 휘도·색차의 절대 수준을 위한 두 개의 독립 VLC 표. */
    private final JpegXrVlc.Levels[] levels = { new JpegXrVlc.Levels(), new JpegXrVlc.Levels() };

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
        int joint = yuv ? YUV_PRESENCE.read(bits) : 0;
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
            JpegXrVlc.Levels level = levels[yuv ? model : 0];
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

}
