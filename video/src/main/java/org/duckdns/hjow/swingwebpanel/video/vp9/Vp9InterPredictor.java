package org.duckdns.hjow.swingwebpanel.video.vp9;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Scales inter motion vectors and samples reconstructed VP9 reference planes. / 인터 움직임 벡터를 조정하고 복원된 VP9 참조 평면을 보간한다. */
final class Vp9InterPredictor {

    /** Fixed-point precision of VP9 frame scaling ratios. / VP9 프레임 배율의 고정소수점 정밀도. */
    private static final int SCALE_BITS = 14;
    /** Tap weights biased by 64 in a packed byte table. / 64를 더해 바이트로 담은 탭 가중치. */
    private static final byte[] FILTERS = load();
    /** Maximum block width used by a predictor. / 예측기가 사용하는 최대 블록 너비. */
    private static final int BLOCK_LIMIT = 64;
    /** Horizontally filtered working rows at up to twice the block height. / 최대 블록 높이의 두 배에서 가로로 필터링한 임시 행. */
    private final int[] intermediate = new int[BLOCK_LIMIT * (2 * BLOCK_LIMIT + 8)];
    /** Highest sample value at the frame's bit depth. / 프레임 비트 깊이에서 허용하는 최대 표본 값. */
    private final int maximum;

    /** Allocates one worker's interpolation workspace. / 작업 스레드 하나의 보간 임시 공간을 만든다.
     * @param depth bit depth of the current and reference planes / 현재와 참조 평면의 비트 깊이 */
    Vp9InterPredictor(int depth) {
        maximum = (1 << depth) - 1;
    }

    /** Computes the scale between a current and reference luma dimension. / 현재 화면과 참조의 휘도 크기 사이 배율을 계산한다.
     * @param current current luma sample count / 현재 화면의 휘도 표본 수
     * @param reference reference luma sample count / 참조의 휘도 표본 수
     * @return reference scaling factor in 14-bit precision / 14비트 정밀도의 참조 배율
     * @throws MediaException when the ratio exceeds VP9 limits / 배율이 VP9 한도를 넘으면
     */
    static int scale(int current, int reference) throws MediaException {
        if (reference > 2 * current || current > 16 * reference) {
            throw new MediaException(MediaException.Kind.CORRUPT, "VP9 reference scaling is outside the coded range");
        }
        return (reference << SCALE_BITS) / current;
    }

    /** Converts a 14-bit scale to a step in sixteenth-sample units. / 14비트 배율을 표본 1/16 단위 간격으로 바꾼다.
     * @param scale the luma scale for one dimension / 한 방향의 휘도 배율
     * @return step along the dimension / 그 방향의 표본 간격
     */
    static int step(int scale) {
        return (16 * scale) >> SCALE_BITS;
    }

    /** Clamps and scales a motion displacement for one axis of the predicted plane.
     * 예측할 평면에서 한 방향 움직임 벡터의 범위를 제한하고 배율을 적용한다.
     * @param sample starting output sample along the axis / 그 방향의 출력 시작 표본
     * @param origin luma block origin in 8×8 cells / 8×8 셀 단위의 휘도 블록 시작
     * @param extent luma block size in 8×8 cells / 8×8 셀 단위의 휘도 블록 크기
     * @param cells current frame size in 8×8 cells / 8×8 셀 단위의 현재 프레임 크기
     * @param displacement motion vector component in units of one-eighth luma sample / 휘도 표본 1/8 단위의 움직임 벡터 성분
     * @param sub one for chroma, zero for luma / 색차 평면은 1, 휘도 평면은 0
     * @param scale reference dimension scaling / 참조 크기의 배율
     * @return reference sample position in one-sixteenth units / 표본 1/16 단위의 참조 표본 위치
     */
    static int start(int sample, int origin, int extent, int cells, int displacement, int sub, int scale) {
        int near = (-origin * 128) >> sub;
        int far = ((cells - extent - origin) * 128) >> sub;
        int margin = (4 + (extent * 8 >> sub)) * 16;
        int vector = clip((2 * displacement) >> sub, near - margin, far + margin - 16);
        int base = (int) (((long) sample * scale) >> SCALE_BITS);
        int fraction = (int) ((16L * (sample << sub) * scale) >> SCALE_BITS) & 15;
        return base * 16 + ((vector * scale) >> SCALE_BITS) + fraction;
    }

    /** Writes or adds a prediction from one reference. The destination must already hold the first prediction when averaging.
     * 참조 하나의 예측을 평면에 쓰거나 더한다. 평균을 낼 때는 목적 평면에 첫 예측이 들어 있어야 한다.
     * @param source reconstructed reference samples / 복원한 참조 표본
     * @param stride reference row stride / 참조 행 간격
     * @param refWidth coded reference plane width / 부호화 참조 평면 너비
     * @param refHeight coded reference plane height / 부호화 참조 평면 높이
     * @param x start reference column in sixteenth-sample units / 표본 1/16 단위의 참조 시작 열
     * @param y start reference row in sixteenth-sample units / 표본 1/16 단위의 참조 시작 행
     * @param dx column step in sixteenth-sample units / 표본 1/16 단위의 열 간격
     * @param dy row step in sixteenth-sample units / 표본 1/16 단위의 행 간격
     * @param width prediction block width / 예측 블록 너비
     * @param height prediction block height / 예측 블록 높이
     * @param filter filter number (regular 0, smooth 1, sharp 2, bilinear 3) / 필터 번호(일반 0, 부드러움 1, 선명함 2, 쌍선형 3)
     * @param output destination plane / 목적 평면
     * @param offset top-left destination sample position / 목적 평면 왼쪽 위 표본 위치
     * @param pitch destination row stride / 목적 평면 행 간격
     * @param average whether to combine with the first reference / 첫 참조와 평균을 내는지 여부
     */
    void write(short[] source, int stride, int refWidth, int refHeight, int x, int y, int dx, int dy,
            int width, int height, int filter, short[] output, int offset, int pitch, boolean average) {
        int filterStart = filter * 16 * 8;
        int rows = (((height - 1) * dy + 15) >> 4) + 8;
        int top = (y >> 4) - 3;
        for (int r = 0; r < rows; r++) { // 보간에 필요한 참조 행을 모두 가로 방향으로 필터링한다.
            int start = clip(top + r, 0, refHeight - 1) * stride;
            for (int c = 0, pos = x; c < width; c++, pos += dx) { // 각 출력 열의 위상에 맞는 탭을 적용한다.
                int column = pos >> 4;
                int phase = pos & 15;
                int value = source[start + clip(column, 0, refWidth - 1)];
                if (phase != 0) { // 위상이 0이면 필터 대신 참조 화소를 복사한다.
                    int taps = filterStart + phase * 8;
                    int sum = 0;
                    for (int i = 0; i < 8; i++) { // 화면 밖 탭은 가장 가까운 참조 표본을 반복한다.
                        sum += ((FILTERS[taps + i] & 255) - 64) * source[start + clip(column + i - 3, 0, refWidth - 1)];
                    }
                    value = clip((sum + 64) >> 7, 0, maximum);
                }
                intermediate[r * width + c] = value;
            }
        }
        for (int r = 0, pos = y & 15; r < height; r++, pos += dy) { // 가로 결과에 세로 방향 필터를 적용한다.
            int start = (pos >> 4) * width;
            int phase = pos & 15;
            int line = offset + r * pitch;
            for (int c = 0; c < width; c++) { // 선택적으로 기존 참조 예측과 평균을 낸다.
                int value = intermediate[start + 3 * width + c];
                if (phase != 0) { // 정수 표본 위치에서는 작업 행 값을 바로 사용한다.
                    int taps = filterStart + phase * 8;
                    int sum = 0;
                    for (int i = 0; i < 8; i++) { // 세로 탭의 가중합을 구한다.
                        sum += ((FILTERS[taps + i] & 255) - 64) * intermediate[start + i * width + c];
                    }
                    value = clip((sum + 64) >> 7, 0, maximum);
                }
                output[line + c] = (short) (average ? (output[line + c] + value + 1) >> 1 : value);
            }
        }
    }

    /** Clips a coordinate or sample to its inclusive bounds. / 좌표 또는 표본을 양쪽 끝을 포함한 범위로 제한한다.
     * @param value input coordinate or sample / 입력 좌표 또는 표본
     * @param min lowest permitted value / 허용 최솟값
     * @param max highest permitted value / 허용 최댓값
     * @return clipped value / 범위로 제한한 값
     */
    private static int clip(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    /** Reads the four packaged filter banks. / 패키지에 담은 네 가지 필터 묶음을 읽는다.
     * @return packed tap weights / 묶음으로 배치한 탭 가중치
     */
    private static byte[] load() {
        InputStream stream = Vp9InterPredictor.class.getResourceAsStream("filters.dat");
        if (stream == null) {
            throw new ExceptionInInitializerError("missing VP9 interpolation filter banks");
        }
        try {
            DataInputStream input = new DataInputStream(stream);
            byte[] weights = new byte[4 * 16 * 8];
            input.readFully(weights);
            if (input.read() != -1) {
                throw new IOException("extra VP9 interpolation filter weights");
            }
            return weights;
        } catch (IOException error) {
            throw new ExceptionInInitializerError(error);
        } finally {
            try {
                stream.close();
            } catch (IOException ignored) {
                // 패키지 자원 스트림 닫기 실패는 이미 읽은 표를 바꾸지 않는다.
            }
        }
    }
}
