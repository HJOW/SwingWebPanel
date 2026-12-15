package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

/** Converts unsigned JPEG XR samples to the browser's eight-bit channels (T.832 §9.10).
 * T.832 9.10절에 따라 JPEG XR 부호 없는 표본을 브라우저의 8비트 채널로 바꾼다. */
final class JpegXrSampleFormat {
    /** Output bit depth from the image header. / 영상 헤더의 출력 비트 깊이 번호. */
    private final int depth;
    /** Number of bits restored after inverse sample scaling. / 표본 역배율 적용 후 복원하는 비트 수. */
    private final int shift;
    /** True if the coefficient plane uses scaled arithmetic. / 계수 평면의 크기 조정 연산 사용 여부. */
    private final boolean scaled;

    /** Creates a formatter for the unsigned output of one color or alpha plane.
     * 한 색 또는 알파 평면의 부호 없는 출력을 위한 변환기를 만든다.
     * @param depth output depth number / 출력 비트 깊이 번호
     * @param plane coefficient plane settings / 계수 평면 설정 */
    JpegXrSampleFormat(int depth, JpegXrPlaneHeader plane) {
        this.depth = depth;
        shift = Math.min(16, plane.outputShift);
        scaled = plane.scaled;
    }

    /** Removes scaled arithmetic, adds unsigned bias, then normalizes to an ARGB channel.
     * 크기 조정 연산을 되돌리고 부호 없는 바이어스를 더한 뒤 ARGB 채널 값으로 바꾼다.
     * @param sample signed reconstructed sample / 복원한 부호 있는 표본
     * @param green whether this is the six-bit channel in packed BGR565 / 포장 BGR565의 6비트 녹색 채널인지 여부
     * @return display channel from zero through 255 / 0부터 255까지의 표시 채널 */
    int display(long sample, boolean green) {
        if (depth == 2) {
            return unsigned16(sample) >>> 8;
        }
        // 흑백에는 정수 역배율의 반올림에 4를 쓰고 나머지 여기서 처리하는 깊이는 3을 쓴다.
        long value = scaled ? (sample + (depth == 0 || depth == 15 ? 4 : 3)) >> 3 : sample;
        switch (depth) {
            case 0:
            case 15:
                return value > 0 ? 255 : 0;
            case 8:
                return normalize(value + 16, 31);
            case 9:
                return normalize(value + 512, 1023);
            case 10:
                return green ? normalize(value + 32, 63) : normalize((value + 32) >> 1, 31);
            default:
                return clip(value + 128, 255);
        }
    }

    /** Preserves the original unsigned sixteen-bit precision for opacity calculations.
     * 알파 연산 동안 부호 없는 원래 16비트 정밀도를 유지한다.
     * @param sample signed reconstructed BD16 sample / 복원한 부호 있는 BD16 표본
     * @return clipped native sixteen-bit value / 범위를 제한한 원래 16비트 값 */
    int unsigned16(long sample) {
        long value = scaled ? (sample + 4) >> 3 : sample;
        return clip((value + (32768 >>> shift)) << shift, 65535);
    }

    /** Maps an unsigned packed-channel range to the display range. / 포장 채널의 부호 없는 범위를 표시 범위에 대응시킨다.
     * @param value channel sample including bias / 바이어스를 더한 채널 표본
     * @param max maximum representable value / 채널로 나타낼 수 있는 최대 값
     * @return normalized eight-bit channel / 표시 범위에 맞춘 8비트 채널 */
    private static int normalize(long value, int max) {
        return (clip(value, max) * 255 + max / 2) / max;
    }

    /** Clips a reconstructed value to an unsigned output range. / 복원 값을 부호 없는 출력 범위로 제한한다.
     * @param value sample to clip / 범위를 제한할 표본
     * @param max upper bound / 최댓값
     * @return clipped sample / 범위를 제한한 표본 */
    private static int clip(long value, int max) {
        return (int) Math.min(max, Math.max(0, value));
    }
}
