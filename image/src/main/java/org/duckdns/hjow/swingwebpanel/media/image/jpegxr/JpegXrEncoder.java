package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Encodes tagged JPEG XR with 8-bit RGB and optional separate opacity.
 * 8비트 RGB와 선택한 별도 알파를 태그 기반 JPEG XR로 인코딩한다. */
public final class JpegXrEncoder {
    /** Width and height of a luma macroblock. / 휘도 매크로블록의 너비와 높이. */
    private static final int MACROBLOCK = 16;
    /** Number of bytes in one tagged-file directory entry. / 태그 기반 파일의 디렉터리 항목 크기. */
    private static final int ENTRY_SIZE = 12;

    /** Prevents construction of the encoder helper. / 인코더 도우미의 객체 생성을 막는다. */
    private JpegXrEncoder() {
    }

    /** Encodes straight ARGB pixels losslessly. / 사전 곱셈 없는 ARGB 화소를 무손실로 인코딩한다.
     * @param width image width in pixels / 화소 단위 영상 너비
     * @param height image height in pixels / 화소 단위 영상 높이
     * @param pixels straight ARGB pixels in row order / 사전 곱셈 없는 행 우선 ARGB 화소
     * @return lossless JPEG XR file / 무손실 JPEG XR 파일
     * @throws IOException if encoding is interrupted / 인코딩이 중단되면 발생 */
    public static byte[] encode(int width, int height, int[] pixels) throws IOException {
        return encode(width, height, pixels, Double.NaN);
    }

    /** Encodes straight ARGB at the supplied color quality and retains lossless alpha.
     * 지정한 색 품질로 사전 곱셈 없는 ARGB를 저장하며 알파는 무손실로 보존한다.
     * @param width image width in pixels / 화소 단위 영상 너비
     * @param height image height in pixels / 화소 단위 영상 높이
     * @param pixels straight ARGB pixels in row order / 사전 곱셈 없는 행 우선 ARGB 화소
     * @param quality color quality from zero through one, or NaN for lossless / 0부터 1까지의 색 품질. 무손실 기본값은 NaN.
     * @return tagged JPEG XR file / 태그 기반 JPEG XR 파일
     * @throws IOException if encoding is interrupted / 인코딩이 중단되면 발생 */
    public static byte[] encode(int width, int height, int[] pixels, double quality) throws IOException {
        if (width <= 0 || height <= 0 || width > 65536 || height > 65536 || pixels == null || (long) width * height != pixels.length) {
            throw new IllegalArgumentException("invalid JPEG XR dimensions or pixel data");
        }
        int columns = (width + MACROBLOCK - 1) / MACROBLOCK;
        int rows = (height + MACROBLOCK - 1) / MACROBLOCK;
        int[] blocks = new int[columns * rows];
        boolean uniform = findUniformBlocks(width, height, columns, pixels, blocks);
        boolean alpha = false;
        // 알파가 불투명으로 일정하면 색 스트림만 기록한다.
        for (int value : uniform ? blocks : pixels) {
            if ((value >>> 24) != 255) {
                alpha = true;
                break;
            }
        }
        int qp = quality >= 0 && quality < 1 ? (int) Math.round((1 - quality) * 127) : 0;
        byte[] color = codestream(width, height, columns, rows, uniform ? blocks : pixels, false, uniform, qp);
        byte[] opacity = alpha ? codestream(width, height, columns, rows, uniform ? blocks : pixels, true, uniform, 0) : null;
        return taggedImage(width, height, color, opacity);
    }

    /** Detects whether every displayed macroblock can be losslessly written with DC alone.
     * 모든 표시 매크로블록을 DC만으로 무손실 부호화할 수 있는지 확인한다.
     * @param width image width / 영상 너비
     * @param height image height / 영상 높이
     * @param columns macroblock column count / 매크로블록 열 개수
     * @param pixels source ARGB values / 원본 ARGB 화소
     * @param blocks common ARGB values by macroblock / 매크로블록별 공통 ARGB 값
     * @return true if every macroblock is uniform / 모든 매크로블록이 균일하면 true
     * @throws IOException if encoding is interrupted / 인코딩이 중단되면 발생 */
    private static boolean findUniformBlocks(int width, int height, int columns, int[] pixels, int[] blocks) throws IOException {
        // DC만 쓰면 매크로블록 내부가 평평해야 한다. 화면 가장자리의 나머지 영역은 같은 색으로 채운다.
        for (int y = 0; y < height; y += MACROBLOCK) {
            checkInterrupted();
            int lastRow = Math.min(y + MACROBLOCK, height);
            // 한 매크로블록에서 색·알파 값이 달라지면 일반 대역 인코더가 필요하다.
            for (int x = 0; x < width; x += MACROBLOCK) {
                int value = pixels[y * width + x];
                int lastColumn = Math.min(x + MACROBLOCK, width);
                // 표시되는 영역만 검사한다. 잘리는 여백에는 복제된 화소가 들어간다.
                for (int row = y; row < lastRow; row++) {
                    int start = row * width;
                    // 영역의 각 화소가 대표 ARGB 값과 같아야 한다.
                    for (int column = x; column < lastColumn; column++) {
                        if (pixels[start + column] != value) {
                            return false;
                        }
                    }
                }
                blocks[(y / MACROBLOCK) * columns + x / MACROBLOCK] = value;
            }
        }
        return true;
    }

    /** Writes a one-tile spatial codestream. / 타일 하나의 공간 순서 스트림을 쓴다.
     * @param width displayed width / 표시 너비
     * @param height displayed height / 표시 높이
     * @param columns number of macroblock columns / 매크로블록 열 개수
     * @param rows number of macroblock rows / 매크로블록 행 개수
     * @param data full pixels or one representative value per uniform macroblock / 전체 화소 또는 균일한 매크로블록의 대표 값
     * @param alpha whether the stream encodes only opacity / 별도 알파의 스트림인지 여부
     * @param dcOnly whether the data contains only macroblock values / 자료가 매크로블록별 대표값만 포함하는지 여부
     * @param qp uniform quantizer index / 공용 양자화 지수
     * @return padded coded image / 여백이 있는 부호화 영상
     * @throws IOException if encoding is interrupted / 인코딩이 중단되면 발생 */
    private static byte[] codestream(int width, int height, int columns, int rows, int[] data, boolean alpha, boolean dcOnly, int qp)
            throws IOException {
        int components = alpha ? 1 : 3;
        int color = alpha ? 0 : 3;
        JpegXrBitWriter bits = new JpegXrBitWriter();
        bits.write(0x574D5048, 32);
        bits.write(0x4F544F00, 32);
        // 버전 1, 공간 순서, 인덱스·겹침 없음, 짧은 크기 필드, BD8 RGB 또는 YONLY를 지정한다.
        bits.write(0x1100C001 | (alpha ? 0 : 0x70), 32);
        bits.write(width - 1, 16);
        bits.write(height - 1, 16);
        // 영상 공용 QP를 적용한다. 균일 블록만 있으면 DC, 나머지는 모든 대역을 쓴다.
        bits.write(color << 5 | (dcOnly ? 3 : 0), 8);
        if (!alpha) {
            bits.write(0, 8);
        }
        writeUniformQuantizer(bits, alpha, qp);
        if (!dcOnly) {
            bits.write(0, 1);
            writeUniformQuantizer(bits, alpha, qp);
            bits.write(0, 1);
            writeUniformQuantizer(bits, alpha, qp);
        }
        bits.align();
        bits.write(0, 16);
        bits.write(0x00000100, 32);
        int step = JpegXrTransform.quantizer(qp, false, 0);
        try {
            if (dcOnly) {
                writeDc(bits, data, columns, rows, components, color, step);
            } else {
                writeAll(bits, width, height, data, columns, rows, components, color, step);
            }
        } catch (MediaException invalid) {
            throw new IOException(invalid);
        }
        return bits.toByteArray();
    }

    /** Writes an image-wide quantizer shared by every component. / 모든 성분이 공유하는 영상 양자화 지수를 쓴다.
     * @param bits plane header output / 평면 헤더 출력
     * @param alpha true for a plane with just one component / 성분이 하나인 알파 평면이면 true
     * @param qp uniform quantizer index / 공용 양자화 지수 */
    private static void writeUniformQuantizer(JpegXrBitWriter bits, boolean alpha, int qp) {
        bits.write(1, 1);
        if (!alpha) {
            bits.write(0, 2);
        }
        bits.write(qp, 8);
    }

    /** Writes predicted DC residuals in raster macroblock order. / 행 우선 매크로블록 순서로 DC 예측 잔차를 쓴다.
     * @param bits codestream output / 부호화 스트림 출력
     * @param blocks representative color of each macroblock / 매크로블록별 대표 색
     * @param columns number of macroblock columns / 매크로블록 열 개수
     * @param rows number of macroblock rows / 매크로블록 행 개수
     * @param components number of coded components / 부호화 성분 수
     * @param color internal color format / 내부 색 형식
     * @param step quantization step / 양자화 간격
     * @throws MediaException when the component count is unsupported / 성분 개수를 지원하지 않으면 발생
     * @throws IOException if encoding is interrupted / 인코딩이 중단되면 발생 */
    private static void writeDc(JpegXrBitWriter bits, int[] blocks, int columns, int rows, int components, int color, int step)
            throws MediaException, IOException {
        DcState dc = new DcState(columns, components, color);
        int[] current = new int[components];
        // 앞 행의 예측 상태를 재사용하며 매크로블록을 쓴다.
        for (int y = 0; y < rows; y++) {
            checkInterrupted();
            // 같은 행의 왼쪽 블록과 앞 행의 현재 열에서 DC를 예측한다.
            for (int x = 0; x < columns; x++) {
                dcCoefficients(blocks[y * columns + x], current);
                quantize(current, step);
                dc.write(bits, current, x, y);
            }
        }
    }

    /** Holds the DC entropy and prediction state for a single tile plane. / 타일 평면 하나의 DC 엔트로피와 예측 상태를 보관한다. */
    private static final class DcState {
        /** Internal color type used by the prediction mode. / 예측 모드가 사용하는 내부 색 종류. */
        private final int color;
        /** DC coefficients of the preceding macroblock row. / 이전 매크로블록 행의 DC 계수. */
        private final int[][] previous;
        /** DC coefficients of the upper-left neighbor. / 위쪽 왼편 이웃의 DC 계수. */
        private final int[] diagonal;
        /** Residuals passed to the entropy coder. / 엔트로피 부호화기에 전달하는 잔차. */
        private final int[] residual;
        /** DC entropy state. / DC 엔트로피 상태. */
        private final JpegXrDcCoding coding;

        /** Starts prediction at the tile origin. / 타일 원점에서 예측을 시작한다.
         * @param columns macroblock columns / 매크로블록 열 개수
         * @param components coded components / 부호화 성분 수
         * @param color internal color type / 내부 색 종류
         * @throws MediaException on unsupported component count / 미지원 성분 개수이면 발생 */
        DcState(int columns, int components, int color) throws MediaException {
            this.color = color;
            previous = new int[columns][components];
            diagonal = new int[components];
            residual = new int[components];
            coding = new JpegXrDcCoding(components, color);
        }

        /** Writes a DC residual and records the original block values. / DC 잔차를 쓰고 원래 블록 값을 기억한다.
         * @param out packet output / 패킷 출력
         * @param current current DC coefficients / 현재 DC 계수
         * @param x macroblock column / 매크로블록 열
         * @param y macroblock row / 매크로블록 행
         * @return selected prediction direction / 선택한 예측 방향 */
        int write(JpegXrBitWriter out, int[] current, int x, int y) {
            int[] above = previous[x];
            int[] top = y == 0 ? null : above;
            int[] left = x == 0 ? null : previous[x - 1];
            int direction = JpegXrDcPrediction.choose(left, top, diagonal, color);
            // 다음 블록에 필요한 원래 DC를 잔차와 별도로 보관한다.
            for (int c = 0; c < current.length; c++) {
                residual[c] = current[c] - (int) JpegXrDcPrediction.prediction(direction, left, top, c, color);
                diagonal[c] = above[c];
                above[c] = current[c];
            }
            coding.writeMacroblock(out, residual, x, previous.length);
            return direction;
        }
    }

    /** Writes every frequency band in spatial order. / 모든 주파수 대역을 공간 순서로 쓴다.
     * @param bits packet output / 패킷 출력
     * @param width image width / 영상 너비
     * @param height image height / 영상 높이
     * @param pixels input pixels / 입력 화소
     * @param columns macroblock column count / 매크로블록 열 개수
     * @param rows macroblock row count / 매크로블록 행 개수
     * @param components coded components / 부호화 성분 수
     * @param color internal color type / 내부 색 종류
     * @param step quantization step / 양자화 간격
     * @throws MediaException on coefficient overflow / 계수 범위를 넘으면 발생
     * @throws IOException if encoding is interrupted / 인코딩이 중단되면 발생 */
    private static void writeAll(JpegXrBitWriter bits, int width, int height, int[] pixels, int columns, int rows, int components, int color, int step)
            throws MediaException, IOException {
        DcState dc = new DcState(columns, components, color);
        JpegXrLowpassCoding lowpass = new JpegXrLowpassCoding(columns, components, color);
        JpegXrHighpassCoding highpass = new JpegXrHighpassCoding(columns, components, color);
        int[] dcValues = new int[components];
        int[][] lp = new int[components][16];
        int[][] hp = new int[components][256];
        int[] patternResidual = new int[components];
        long[][] work = new long[components][16];
        long[] scratch = new long[16];
        // 공간 순서 매크로블록마다 DC·저역·고역·보정 비트를 차례로 쓴다.
        for (int y = 0; y < rows; y++) {
            checkInterrupted();
            // 같은 상태와 작업 배열을 재사용하여 다음 매크로블록을 처리한다.
            for (int x = 0; x < columns; x++) {
                transformMacroblock(pixels, width, height, x * MACROBLOCK, y * MACROBLOCK, lp, hp, work, scratch);
                // 둘째 변환의 첫 계수는 DC 밴드에서 처리한다.
                for (int c = 0; c < components; c++) {
                    quantize(lp[c], step);
                    quantize(hp[c], step);
                    dcValues[c] = lp[c][0];
                }
                int dcDirection = dc.write(bits, dcValues, x, y);
                int hpDirection = JpegXrHighpassCoding.direction(lp, color);
                lowpass.writeMacroblock(bits, lp, x, dcDirection);
                highpass.write(bits, x, y, hpDirection, hp, patternResidual);
            }
        }
    }

    /** Applies symmetric rounding when quantizing signed transform coefficients.
     * 부호 있는 변환 계수를 양자화할 때 크기에 대칭인 반올림을 적용한다.
     * @param coefficients coefficients to quantize / 양자화할 계수
     * @param step quantization step, one for lossless output / 양자화 간격. 무손실 출력은 1. */
    private static void quantize(int[] coefficients, int step) {
        if (step == 1) {
            return;
        }
        // 절댓값을 반올림한 뒤 원래 부호를 돌려준다.
        for (int i = 0; i < coefficients.length; i++) {
            int value = coefficients[i];
            int magnitude = (Math.abs(value) + step / 2) / step;
            coefficients[i] = value < 0 ? -magnitude : magnitude;
        }
    }

    /** Performs both transform stages of one macroblock including any edge padding.
     * 가장자리 여백을 포함한 한 매크로블록에서 두 변환 단계를 수행한다.
     * @param pixels input pixels / 입력 화소
     * @param width image width / 영상 너비
     * @param height image height / 영상 높이
     * @param startX leftmost source coordinate / 시작 가로 좌표
     * @param startY topmost source coordinate / 시작 세로 좌표
     * @param lp output DC and low-pass coefficients / DC와 저역의 출력 계수
     * @param hp output high-pass coefficients / 고역의 출력 계수
     * @param work transform blocks by component / 성분별 변환 블록
     * @param scratch transform workspace / 변환 작업 공간 */
    private static void transformMacroblock(int[] pixels, int width, int height, int startX, int startY, int[][] lp, int[][] hp,
            long[][] work, long[] scratch) {
        // 첫 변환은 매크로블록의 4×4 하위 블록 16개에 적용한다.
        for (int block = 0; block < 16; block++) {
            int x = startX + (block & 3) * 4;
            int y = startY + (block >>> 2) * 4;
            loadBlock(pixels, width, height, x, y, work);
            // 색 공간의 각 성분은 서로 독립적인 정수 변환을 거친다.
            for (int c = 0; c < work.length; c++) {
                long[] coeff = work[c];
                JpegXrTransform.forward4x4(coeff, scratch);
                lp[c][block] = (int) coeff[0];
                // 하위 블록마다 첫번째 이외의 계수를 고역 대역에 모은다.
                for (int i = 1; i < 16; i++) {
                    hp[c][block * 16 + i] = (int) coeff[i];
                }
            }
        }
        // 둘째 변환은 각 성분의 하위 블록 DC 16개를 묶는다.
        for (int c = 0; c < work.length; c++) {
            long[] coeff = work[c];
            // 4×4 DC 배열을 순방향 변환의 입력으로 채운다.
            for (int i = 0; i < 16; i++) {
                coeff[i] = lp[c][i];
            }
            JpegXrTransform.forward4x4(coeff, scratch);
            // 첫 계수와 저역 계수의 행 우선 순서를 보존한다.
            for (int i = 0; i < 16; i++) {
                lp[c][i] = (int) coeff[i];
            }
        }
    }

    /** Converts a four-by-four ARGB block to the centered transform input.
     * 4×4 ARGB 블록을 중심값을 뺀 변환 입력으로 바꾼다.
     * @param pixels image in ARGB order / ARGB 영상
     * @param width image width / 영상 너비
     * @param height image height / 영상 높이
     * @param startX leftmost block coordinate / 블록 가로 시작 좌표
     * @param startY topmost block coordinate / 블록 세로 시작 좌표
     * @param work output raster samples by component / 성분별 행 우선 출력 표본 */
    private static void loadBlock(int[] pixels, int width, int height, int startX, int startY, long[][] work) {
        // 표시 영역 밖에는 가장 가까운 가장자리 화소를 복제한다.
        for (int dy = 0; dy < 4; dy++) {
            int row = Math.min(height - 1, startY + dy) * width;
            // 색 블록에는 정수 색변환을 적용하고 알파는 한 평면에서 중심값만 뺀다.
            for (int dx = 0; dx < 4; dx++) {
                int pixel = pixels[row + Math.min(width - 1, startX + dx)];
                int i = dy * 4 + dx;
                if (work.length == 1) {
                    work[0][i] = (pixel >>> 24) - 128;
                } else {
                    int red = pixel >>> 16 & 255;
                    int green = pixel >>> 8 & 255;
                    int blue = pixel & 255;
                    int v = blue - red;
                    int t = red - green + ((v + 1) >> 1);
                    work[0][i] = green + (t >> 1) - 128;
                    work[1][i] = -t;
                    work[2][i] = v;
                }
            }
        }
    }

    /** Computes the only nonzero transform coefficients of a uniform macroblock.
     * 균일한 매크로블록에서 0이 아닐 수 있는 유일한 변환 계수를 구한다.
     * @param pixel common straight ARGB value / 대표 사전 곱셈 없는 ARGB 값
     * @param values destination DC coefficients / DC 계수 출력 배열 */
    private static void dcCoefficients(int pixel, int[] values) {
        // 각 4×4 변환은 일정한 표본을 DC의 네 배로 나타내므로 두 단계에서는 전체 배율이 16이다.
        if (values.length == 1) {
            values[0] = ((pixel >>> 24) - 128) * 16;
            return;
        }
        int red = pixel >>> 16 & 255;
        int green = pixel >>> 8 & 255;
        int blue = pixel & 255;
        int v = blue - red;
        int t = red - green + ((v + 1) >> 1);
        values[0] = (green + (t >> 1) - 128) * 16;
        values[1] = -t * 16;
        values[2] = v * 16;
    }

    /** Wraps the coded color and alpha images with a little-endian directory.
     * 색·알파 스트림에 리틀 엔디언 디렉터리를 붙인다.
     * @param width displayed width / 표시 너비
     * @param height displayed height / 표시 높이
     * @param color coded color image / 부호화 색 영상
     * @param alpha coded alpha image or null / 부호화 알파 영상 또는 null
     * @return complete tagged file / 완성한 태그 기반 파일 */
    private static byte[] taggedImage(int width, int height, byte[] color, byte[] alpha) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int count = alpha == null ? 5 : 7;
        int uuid = 8 + 2 + count * ENTRY_SIZE + 4;
        int image = uuid + 16;
        int alignment = color.length & 1;
        little(out, 0x01BC4949, 4);
        little(out, 8, 4);
        little(out, count, 2);
        tag(out, 0xBC01, 1, 16, uuid);
        tag(out, 0xBC80, 4, 1, width);
        tag(out, 0xBC81, 4, 1, height);
        tag(out, 0xBCC0, 4, 1, image);
        tag(out, 0xBCC1, 4, 1, color.length);
        // 별도 알파 스트림의 시작도 짝수 바이트 경계에 둔다.
        if (alpha != null) {
            tag(out, 0xBCC2, 4, 1, image + color.length + alignment);
            tag(out, 0xBCC3, 4, 1, alpha.length);
        }
        little(out, 0, 4);
        byte[] pixelFormat = JpegXrDecoder.pixelFormatUuid(alpha == null ? 0x0C : 0x0F);
        out.write(pixelFormat, 0, pixelFormat.length);
        out.write(color, 0, color.length);
        if (alpha != null) {
            if (alignment != 0) {
                out.write(0);
            }
            out.write(alpha, 0, alpha.length);
        }
        return out.toByteArray();
    }

    /** Emits one directory entry. / 디렉터리 항목 하나를 쓴다.
     * @param out tagged-file output / 태그 기반 파일 출력
     * @param tag field identifier / 필드 식별자
     * @param type field element type / 필드 원소 타입
     * @param count number of elements / 원소 개수
     * @param value inline value or data offset / 인라인 값 또는 자료 오프셋 */
    private static void tag(ByteArrayOutputStream out, int tag, int type, int count, int value) {
        little(out, tag, 2);
        little(out, type, 2);
        little(out, count, 4);
        little(out, value, 4);
    }

    /** Writes the low bytes of a field least significant byte first. / 필드의 하위 바이트부터 쓴다.
     * @param out byte output / 바이트 출력
     * @param value field value / 필드 값
     * @param bytes number of bytes of the field / 필드의 바이트 수 */
    private static void little(ByteArrayOutputStream out, int value, int bytes) {
        // 비트를 가장 낮은 바이트부터 꺼낸다.
        for (int i = 0; i < bytes; i++) {
            out.write(value >>> (8 * i));
        }
    }

    /** Stops encoding if the canvas task was interrupted. / 캔버스 작업이 중단되었으면 인코딩을 끝낸다.
     * @throws IOException if encoding was interrupted / 인코딩이 중단되었으면 발생 */
    private static void checkInterrupted() throws IOException {
        if (Thread.currentThread().isInterrupted()) {
            throw new IOException("JPEG XR: encoding interrupted");
        }
    }
}
