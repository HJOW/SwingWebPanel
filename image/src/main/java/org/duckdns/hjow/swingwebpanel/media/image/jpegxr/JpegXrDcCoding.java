package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Codes DC residuals while adapting the coefficient model within one JPEG XR tile plane.
 * JPEG XR 타일 평면 하나에서 계수 모델을 적응시키며 DC 잔차를 읽거나 쓴다. */
final class JpegXrDcCoding {
    /** Prefix codes of the jointly signalled YUV presence flags, indexed by flag value. / YUV 성분 존재 값으로 조회하는 접두 코드. */
    private static final JpegXrVlc YUV_PRESENCE = new JpegXrVlc("10", "001", "00001", "0001", "11", "010", "00000", "011");

    /** Whether YUV components use a shared prefix for their presence flags. / YUV 성분이 존재 접두 코드를 공유하는지 여부. */
    private final boolean yuv;
    /** Number of DC residuals read per macroblock. / 매크로블록마다 읽는 DC 잔차 개수. */
    private final int components;
    /** Two models for refinement of the first and subsequent components. / 첫 성분과 나머지 성분의 추가 비트를 위한 두 모델. */
    private final JpegXrCoefficientModel[] models;
    /** Two independent VLC tables for luma and chroma absolute levels. / 휘도·색차의 절대 수준을 위한 두 개의 독립 VLC 표. */
    private final JpegXrVlc.Levels[] levels = { new JpegXrVlc.Levels(), new JpegXrVlc.Levels() };

    /** Starts the DC state for one image plane at a tile boundary. / 타일 경계에서 영상 평면 하나의 DC 상태를 시작한다.
     * @param components number of plane components / 평면 성분 개수
     * @param color internal color format / 내부 색 형식
     * @throws MediaException if the component count exceeds the DC model table / 성분 수가 DC 모델 표의 범위를 넘으면 발생 */
    JpegXrDcCoding(int components, int color) throws MediaException {
        if (components < 1 || components > 16) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "JPEG XR: unsupported DC component count");
        }
        this.components = components;
        yuv = color >= 1 && color <= 3;
        models = new JpegXrCoefficientModel[] { new JpegXrCoefficientModel(8, 240), JpegXrCoefficientModel.secondary(0, color, components) };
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
        update(primaryCount, secondaryCount, block, blockCount);
    }

    /** Writes one macroblock's DC residuals in component order. / 매크로블록의 DC 잔차를 성분 순서로 쓴다.
     * @param bits output tile packet / 출력 타일 패킷
     * @param values residuals by component / 성분별 잔차
     * @param block macroblock column within the tile / 타일 내 매크로블록 열
     * @param blockCount number of macroblock columns in the tile / 타일 매크로블록의 열 개수 */
    void writeMacroblock(JpegXrBitWriter bits, int[] values, int block, int blockCount) {
        if (yuv) {
            int combined = 0;
            // YUV는 성분별 상위 잔차의 존재 여부를 접두 코드 하나로 쓴다.
            for (int i = 0; i < components; i++) {
                if ((Math.abs(values[i]) >>> models[i == 0 ? 0 : 1].bits) != 0) {
                    combined |= 4 >>> i;
                }
            }
            YUV_PRESENCE.write(bits, combined);
        }
        int primaryCount = 0;
        int secondaryCount = 0;
        // 평면 종류에 맞게 존재 비트, 계수 크기 및 부호를 기록한다.
        for (int component = 0; component < components; component++) {
            int model = component == 0 ? 0 : 1;
            int lowBits = models[model].bits;
            int magnitude = Math.abs(values[component]);
            int high = magnitude >>> lowBits;
            if (!yuv) {
                bits.write(high == 0 ? 0 : 1, 1);
            }
            if (high != 0) {
                levels[yuv ? model : 0].write(bits, high + 1);
                if (model == 0) {
                    primaryCount++;
                } else {
                    secondaryCount++;
                }
            }
            bits.write(magnitude, lowBits);
            if (magnitude != 0) {
                bits.write(values[component] < 0 ? 1 : 0, 1);
            }
        }
        update(primaryCount, secondaryCount, block, blockCount);
    }

    /** Adapts magnitude coding after a macroblock. / 매크로블록 뒤에 크기 부호를 적응시킨다.
     * @param primaryCount first component's coded count / 첫 성분의 부호화 개수
     * @param secondaryCount remaining components' coded count / 나머지 성분의 부호화 개수
     * @param block macroblock column within the tile / 타일 내 매크로블록 열
     * @param blockCount number of macroblock columns in the tile / 타일 매크로블록의 열 개수 */
    private void update(int primaryCount, int secondaryCount, int block, int blockCount) {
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

}
