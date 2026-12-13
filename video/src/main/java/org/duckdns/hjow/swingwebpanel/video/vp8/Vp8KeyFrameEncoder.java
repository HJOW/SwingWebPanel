package org.duckdns.hjow.swingwebpanel.video.vp8;

import java.awt.image.BufferedImage;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.codec.vp8.Vp8CoeffTables;

/** Encodes independently decodable VP8 pictures with 4×4 DC residuals and Y′CbCr 4:2:0 (RFC 6386). / 4×4 DC 잔차와 Y′CbCr 4:2:0을 사용해 독립 복호 VP8 화면을 부호화한다(RFC 6386). */
public final class Vp8KeyFrameEncoder {
    /** Maximum sample count accepted from a live source. / 실시간 입력에서 받는 최대 표본 수. */
    private static final int MAX_PIXELS = 4096 * 2160;
    /** The fixed quantizer index used across all planes. / 모든 평면에 사용하는 고정 양자화 색인. */
    private static final int QUANTIZER = 16;
    /** Step for reconstructing the quantized DC terms. / 양자화 DC 성분을 복원하는 간격. */
    private static final int DC_STEP = Vp8CoeffTables.dcStep(QUANTIZER);
    /** Probabilities of changing the default coefficient context. / 기본 계수 문맥을 바꿀 확률. */
    private static final int[] UPDATE_PROBABILITIES = Vp8CoeffTables.copyUpdateProbabilities();

    /** Prevents construction of this stateless encoder. / 상태를 저장하지 않는 인코더의 생성을 막는다. */
    private Vp8KeyFrameEncoder() {
    }

    /** Writes a standalone VP8 key frame from the visible RGB raster. / 표시 RGB 래스터를 독립 VP8 키 프레임으로 쓴다.
     * @param image RGB picture with no alpha output / 알파를 출력하지 않는 RGB 화면
     * @return VP8 frame tag and two partitions / VP8 프레임 태그와 파티션 둘
     * @throws MediaException when the picture exceeds the encoder limits / 화면이 인코더 한도를 초과하면 발생 */
    public static byte[] encode(BufferedImage image) throws MediaException {
        if (image == null) {
            throw new IllegalArgumentException("VP8 source picture is required");
        }
        int width = image.getWidth();
        int height = image.getHeight();
        if (width > 0x3fff || height > 0x3fff || (long) width * height > MAX_PIXELS) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "VP8 live picture exceeds the encoder limit");
        }
        int columns = (width + 15) / 16;
        int rows = (height + 15) / 16;
        Vp8BoolEncoder modes = new Vp8BoolEncoder();
        Vp8BoolEncoder tokens = new Vp8BoolEncoder();
        writeHeader(modes);
        Plane luma = new Plane(columns * 4, rows * 4);
        Plane blue = new Plane(columns * 2, rows * 2);
        Plane red = new Plane(columns * 2, rows * 2);
        int[] samples = new int[256];
        for (int row = 0; row < rows; row++) { // 매크로블록을 비트스트림의 래스터 순서로 쓴다.
            for (int column = 0; column < columns; column++) { // 아래와 오른쪽 경계의 RGB를 가장 가까운 표본으로 확장한다.
                samples(image, column * 16, row * 16, samples);
                modes.write(0, 145); // 키 프레임의 휘도 모드 B_PRED.
                for (int i = 0; i < 16; i++) { // 모든 이웃 모드가 B_DC이므로 첫 분기의 확률은 231이다.
                    modes.write(0, 231);
                }
                modes.write(0, 142); // 키 프레임의 색차 모드 DC_PRED.
                writeLuma(tokens, luma, column * 4, row * 4, samples);
                writeChroma(tokens, blue, column * 2, row * 2, samples, 8);
                writeChroma(tokens, red, column * 2, row * 2, samples, 0);
            }
        }
        return frame(width, height, modes.finish(), tokens.finish());
    }

    /** Writes the compressed header of this intra-only profile. / 이 인트라 전용 프로필의 압축 헤더를 쓴다.
     * @param modes first partition, before any modes / 모드를 쓰기 전 첫 파티션 */
    private static void writeHeader(Vp8BoolEncoder modes) {
        modes.literal(0, 16); // 색 공간·클램프, 세그먼트, 루프 필터, 필터 변화량 및 단일 토큰 파티션.
        modes.literal(QUANTIZER, 7);
        modes.literal(0, 6); // 다섯 양자화 변화량과 참조 구간 엔트로피 갱신을 지정하지 않는다.
        for (int probability : UPDATE_PROBABILITIES) { // 기본 계수 확률 문맥을 전체 화면에서 유지한다.
            modes.write(0, probability);
        }
        modes.write(0, 128); // 블록 잔차 생략 플래그를 별도로 전송하지 않는다.
    }

    /** Loads and converts a macroblock, extending the visible edges. / 매크로블록을 읽어 변환하고 표시 경계를 확장한다.
     * @param image source picture / 원본 화면
     * @param x first source column / 원본의 첫 열
     * @param y first source row / 원본의 첫 행
     * @param samples reusable packed Y′CbCr macroblock / 재사용하는 Y′CbCr 매크로블록 */
    private static void samples(BufferedImage image, int x, int y, int[] samples) {
        int width = Math.min(16, image.getWidth() - x);
        int height = Math.min(16, image.getHeight() - y);
        image.getRGB(x, y, width, height, samples, 0, 16);
        for (int row = 0; row < height; row++) { // 유효한 행을 변환한 뒤 오른쪽을 마지막 열로 채운다.
            int offset = row * 16;
            for (int col = 0; col < width; col++) { // BT.601의 제한 범위 정수 행렬을 각 픽셀에 적용한다.
                int rgb = samples[offset + col];
                int r = (rgb >>> 16) & 255;
                int g = (rgb >>> 8) & 255;
                int b = rgb & 255;
                int yy = 16 + ((66 * r + 129 * g + 25 * b + 128) >> 8);
                int cb = 128 + ((-38 * r - 74 * g + 112 * b + 128) >> 8);
                int cr = 128 + ((112 * r - 94 * g - 18 * b + 128) >> 8);
                samples[offset + col] = (yy << 16) | (cb << 8) | cr;
            }
            for (int col = width; col < 16; col++) { // 오른쪽 패딩은 같은 행에서 가장 가까운 픽셀이다.
                samples[offset + col] = samples[offset + width - 1];
            }
        }
        for (int row = height; row < 16; row++) { // 아래 패딩은 마지막 표시 행의 사본이다.
            System.arraycopy(samples, 16 * (height - 1), samples, row * 16, 16);
        }
    }

    /** Encodes the sixteen predicted luma blocks. / 예측한 휘도 블록 열여섯 개를 부호화한다.
     * @param tokens arithmetic token partition / 산술 토큰 파티션
     * @param plane reconstructed luma blocks / 복원한 휘도 블록
     * @param x first block column / 첫 블록 열
     * @param y first block row / 첫 블록 행
     * @param samples source macroblock / 원본 매크로블록 */
    private static void writeLuma(Vp8BoolEncoder tokens, Plane plane, int x, int y, int[] samples) {
        for (int row = 0; row < 4; row++) { // 복원한 위쪽 블록을 다음 행 예측에 사용한다.
            for (int col = 0; col < 4; col++) { // 각 4×4 블록에 하나의 평균과 예측값을 구한다.
                int bx = x + col;
                int by = y + row;
                int above = by == 0 ? 127 : plane.sample(bx, by - 1);
                int left = bx == 0 ? 129 : plane.sample(bx - 1, by);
                int prediction = (above + left + 1) / 2;
                int target = mean(samples, col * 4, row * 4, 4, 16);
                plane.write(tokens, 3, bx, by, prediction, target);
            }
        }
    }

    /** Encodes one subsampled chroma plane with macroblock DC prediction. / 매크로블록 DC 예측으로 부표본 색차 평면 하나를 부호화한다.
     * @param tokens arithmetic token partition / 산술 토큰 파티션
     * @param plane reconstructed chroma blocks / 복원한 색차 블록
     * @param x first block column / 첫 블록 열
     * @param y first block row / 첫 블록 행
     * @param samples source macroblock / 원본 매크로블록
     * @param shift bit offset of the packed color component / 묶인 색 성분의 비트 위치 */
    private static void writeChroma(Vp8BoolEncoder tokens, Plane plane, int x, int y, int[] samples, int shift) {
        int sum = 0;
        int count = 0;
        if (x > 0) { // 왼쪽 매크로블록의 세로 경계는 같은 크기의 블록 값 둘이다.
            sum += plane.sample(x - 1, y) + plane.sample(x - 1, y + 1);
            count += 2;
        }
        if (y > 0) { // 위쪽 매크로블록의 가로 경계도 같은 크기의 블록 값 둘이다.
            sum += plane.sample(x, y - 1) + plane.sample(x + 1, y - 1);
            count += 2;
        }
        int prediction = count == 0 ? 128 : (sum + count / 2) / count;
        for (int row = 0; row < 2; row++) { // 한 매크로블록에서는 네 색차 블록 모두 예측값을 공유한다.
            for (int col = 0; col < 2; col++) { // 4×4 색차 블록마다 원본의 8×8 영역을 평균한다.
                int target = mean(samples, col * 8, row * 8, 8, shift);
                plane.write(tokens, 2, x + col, y + row, prediction, target);
            }
        }
    }

    /** Measures the average of one packed component over a square. / 정사각형 안에서 묶인 성분 하나의 평균을 구한다.
     * @param samples packed macroblock / 묶인 매크로블록
     * @param x first macroblock column / 매크로블록 안의 첫 열
     * @param y first macroblock row / 매크로블록 안의 첫 행
     * @param size side in source pixels / 원본 픽셀 단위 한 변의 길이
     * @param shift bit offset of the component / 성분의 비트 위치
     * @return rounded mean sample value / 반올림한 평균 표본값 */
    private static int mean(int[] samples, int x, int y, int size, int shift) {
        int sum = 0;
        for (int row = y; row < y + size; row++) { // 지정된 소스 영역의 행만 읽는다.
            for (int col = x; col < x + size; col++) { // 선택한 성분 하나씩 합산한다.
                sum += (samples[row * 16 + col] >>> shift) & 255;
            }
        }
        int count = size * size;
        return (sum + count / 2) / count;
    }

    /** Joins the frame tag and both partitions. / 프레임 태그와 두 파티션을 이어 붙인다.
     * @param width visible pixel width / 표시 픽셀 너비
     * @param height visible pixel height / 표시 픽셀 높이
     * @param modes complete first partition / 완성한 첫 파티션
     * @param tokens complete coefficient partition / 완성한 계수 파티션
     * @return complete VP8 packet / 완성한 VP8 패킷
     * @throws MediaException when the first partition exceeds its 19-bit limit / 첫 파티션이 19비트 한도를 넘으면 발생 */
    private static byte[] frame(int width, int height, byte[] modes, byte[] tokens) throws MediaException {
        if (modes.length > 0x7ffff) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "VP8 first partition is too large");
        }
        int tag = (modes.length << 5) | 16;
        byte[] frame = new byte[10 + modes.length + tokens.length];
        frame[0] = (byte) tag;
        frame[1] = (byte) (tag >>> 8);
        frame[2] = (byte) (tag >>> 16);
        frame[3] = (byte) 0x9d;
        frame[4] = 1;
        frame[5] = 0x2a;
        frame[6] = (byte) width;
        frame[7] = (byte) (width >>> 8);
        frame[8] = (byte) height;
        frame[9] = (byte) (height >>> 8);
        System.arraycopy(modes, 0, frame, 10, modes.length);
        System.arraycopy(tokens, 0, frame, 10 + modes.length, tokens.length);
        return frame;
    }

    /** Stores one constant reconstructed sample per predicted block and the token context. / 예측 블록마다 복원한 상수 표본 하나와 토큰 문맥을 저장한다. */
    private static final class Plane {
        /** Number of blocks per row. / 행마다 있는 블록 수. */
        private final int columns;
        /** Previously encoded block samples. / 이전에 부호화한 블록 표본. */
        private final int[] reconstructed;
        /** Whether each previously encoded block had a DC token. / 이전에 부호화한 블록마다 DC 토큰이 있는지 여부. */
        private final boolean[] nonzero;

        /** Reserves reconstructed values and context for one plane. / 평면 하나의 복원값과 문맥을 예약한다.
         * @param columns blocks per row / 행당 블록 수
         * @param rows rows of blocks / 블록 행 수 */
        Plane(int columns, int rows) {
            this.columns = columns;
            reconstructed = new int[columns * rows];
            nonzero = new boolean[reconstructed.length];
        }

        /** Reads the already reconstructed sample of a neighbor. / 인접 블록에서 이미 복원한 표본을 읽는다.
         * @param x neighbor column / 인접 블록 열
         * @param y neighbor row / 인접 블록 행
         * @return reconstructed sample / 복원 표본 */
        int sample(int x, int y) {
            return reconstructed[y * columns + x];
        }

        /** Writes the block and retains exactly the rounded reconstruction. / 블록을 쓰고 정확히 반올림한 복원값을 보관한다.
         * @param tokens arithmetic token partition / 산술 토큰 파티션
         * @param type VP8 coefficient plane type / VP8 계수 평면 종류
         * @param x block column / 블록 열
         * @param y block row / 블록 행
         * @param prediction DC predictor from already reconstructed samples / 복원 표본에서 얻은 DC 예측값
         * @param target average source sample / 원본 평균값 */
        void write(Vp8BoolEncoder tokens, int type, int x, int y, int prediction, int target) {
            int index = y * columns + x;
            int context = x > 0 && nonzero[index - 1] ? 1 : 0;
            if (y > 0 && nonzero[index - columns]) {
                context++;
            }
            int delta = (target - prediction) * 8;
            int magnitude = (Math.abs(delta) + DC_STEP / 2) / DC_STEP;
            int coefficient = delta < 0 ? -magnitude : magnitude;
            Vp8DcTokens.write(tokens, type, context, coefficient);
            nonzero[index] = coefficient != 0;
            int sample = prediction + ((coefficient * DC_STEP + 4) >> 3);
            reconstructed[index] = Math.max(0, Math.min(255, sample));
        }
    }
}
