package org.duckdns.hjow.swingwebpanel.media.image.jpegxr;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Encodes lossless tagged JPEG XR with independent opacity for uniform macroblocks.
 * 매크로블록마다 색이 일정한 영상을 별도 알파가 있는 무손실 태그 기반 JPEG XR로 인코딩한다. */
public final class JpegXrEncoder {
    /** Width and height of a luma macroblock. / 휘도 매크로블록의 너비와 높이. */
    private static final int MACROBLOCK = 16;
    /** Number of bytes in one tagged-file directory entry. / 태그 기반 파일의 디렉터리 항목 크기. */
    private static final int ENTRY_SIZE = 12;

    /** Prevents construction of the encoder helper. / 인코더 도우미의 객체 생성을 막는다. */
    private JpegXrEncoder() {
    }

    /** Encodes pixels without reducing their quality when each macroblock is uniform.
     * 매크로블록마다 색이 일정하면 화질을 낮추지 않고 인코딩한다.
     * @param width image width in pixels / 화소 단위 영상 너비
     * @param height image height in pixels / 화소 단위 영상 높이
     * @param pixels straight ARGB pixels in row order / 사전 곱셈 없는 행 우선 ARGB 화소
     * @return lossless JPEG XR file, or null if this coding mode cannot represent the image / 무손실 JPEG XR 파일. 이 부호화 모드에서 표현할 수 없으면 null.
     * @throws IOException if encoding is interrupted / 인코딩이 중단되면 발생 */
    public static byte[] encode(int width, int height, int[] pixels) throws IOException {
        if (width <= 0 || height <= 0 || width > 65536 || height > 65536 || pixels == null || (long) width * height != pixels.length) {
            throw new IllegalArgumentException("invalid JPEG XR dimensions or pixel data");
        }
        int columns = (width + MACROBLOCK - 1) / MACROBLOCK;
        int rows = (height + MACROBLOCK - 1) / MACROBLOCK;
        int[] blocks = new int[columns * rows];
        boolean alpha = false;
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
                            return null;
                        }
                    }
                }
                blocks[(y / MACROBLOCK) * columns + x / MACROBLOCK] = value;
                alpha |= (value >>> 24) != 255;
            }
        }
        byte[] color = codestream(width, height, columns, rows, blocks, false);
        byte[] opacity = alpha ? codestream(width, height, columns, rows, blocks, true) : null;
        return taggedImage(width, height, color, opacity);
    }

    /** Writes a one-tile spatial codestream using the DC band. / DC 밴드로 타일 하나의 공간 순서 스트림을 쓴다.
     * @param width displayed width / 표시 너비
     * @param height displayed height / 표시 높이
     * @param columns number of macroblock columns / 매크로블록 열 개수
     * @param rows number of macroblock rows / 매크로블록 행 개수
     * @param blocks representative color of each macroblock / 매크로블록별 대표 색
     * @param alpha whether the stream encodes only opacity / 별도 알파의 스트림인지 여부
     * @return padded coded image / 여백이 있는 부호화 영상
     * @throws IOException if encoding is interrupted / 인코딩이 중단되면 발생 */
    private static byte[] codestream(int width, int height, int columns, int rows, int[] blocks, boolean alpha) throws IOException {
        int components = alpha ? 1 : 3;
        int color = alpha ? 0 : 3;
        JpegXrBitWriter bits = new JpegXrBitWriter();
        bits.write(0x574D5048, 32);
        bits.write(0x4F544F00, 32);
        // 버전 1, 공간 순서, 인덱스·겹침 없음, 짧은 크기 필드, BD8 RGB 또는 YONLY를 지정한다.
        bits.write(0x1100C001 | (alpha ? 0 : 0x70), 32);
        bits.write(width - 1, 16);
        bits.write(height - 1, 16);
        // 모든 매크로블록은 영상 공용 QP 0과 DC 전용 밴드를 쓴다.
        bits.write(color << 5 | 3, 8);
        if (!alpha) {
            bits.write(0, 8);
        }
        bits.write(1, 1);
        if (!alpha) {
            bits.write(0, 2);
        }
        bits.write(0, 8);
        bits.align();
        bits.write(0, 16);
        bits.write(0x00000100, 32);
        try {
            writeDc(bits, blocks, columns, rows, components, color);
        } catch (MediaException invalid) {
            throw new IOException(invalid);
        }
        return bits.toByteArray();
    }

    /** Writes predicted DC residuals in raster macroblock order. / 행 우선 매크로블록 순서로 DC 예측 잔차를 쓴다.
     * @param bits codestream output / 부호화 스트림 출력
     * @param blocks representative color of each macroblock / 매크로블록별 대표 색
     * @param columns number of macroblock columns / 매크로블록 열 개수
     * @param rows number of macroblock rows / 매크로블록 행 개수
     * @param components number of coded components / 부호화 성분 수
     * @param color internal color format / 내부 색 형식
     * @throws MediaException when the component count is unsupported / 성분 개수를 지원하지 않으면 발생
     * @throws IOException if encoding is interrupted / 인코딩이 중단되면 발생 */
    private static void writeDc(JpegXrBitWriter bits, int[] blocks, int columns, int rows, int components, int color)
            throws MediaException, IOException {
        JpegXrDcCoding coding = new JpegXrDcCoding(components, color);
        int[][] previous = new int[columns][components];
        int[] diagonal = new int[components];
        int[] current = new int[components];
        int[] residual = new int[components];
        // 앞 행의 예측 상태를 재사용하며 매크로블록을 쓴다.
        for (int y = 0; y < rows; y++) {
            checkInterrupted();
            // 같은 행의 왼쪽 블록과 앞 행의 현재 열에서 DC를 예측한다.
            for (int x = 0; x < columns; x++) {
                dcCoefficients(blocks[y * columns + x], current);
                int[] above = previous[x];
                int[] top = y == 0 ? null : above;
                int[] left = x == 0 ? null : previous[x - 1];
                int direction = JpegXrDcPrediction.choose(left, top, diagonal, color);
                // 다음 블록에 필요한 원래 DC는 잔차와 별도로 보관한다.
                for (int c = 0; c < components; c++) {
                    residual[c] = current[c] - (int) JpegXrDcPrediction.prediction(direction, left, top, c, color);
                    diagonal[c] = above[c];
                    above[c] = current[c];
                }
                coding.writeMacroblock(bits, residual, x, columns);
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
