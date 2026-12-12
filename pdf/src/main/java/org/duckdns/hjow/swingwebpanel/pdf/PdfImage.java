package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.Shape;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBuffer;
import java.awt.image.DataBufferByte;
import java.awt.image.DataBufferInt;
import java.awt.image.IndexColorModel;
import java.awt.image.MultiPixelPackedSampleModel;
import java.awt.image.Raster;
import java.awt.image.WritableRaster;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Decodes packed PDF image samples into a bounded sRGB raster. / 비트 압축 PDF 이미지의 샘플을 크기를 제한한 sRGB 이미지로 해석한다. */
final class PdfImage {
    /** Maximum dimension of a single source image. / 원본 이미지 하나의 최대 변 길이. */
    private static final int MAX_SIDE = 32768;
    /** Absolute source image pixel limit. / 원본 이미지 절대 화소 수 한도. */
    private static final long MAX_PIXELS = 8L * 1024 * 1024;
    /** Maximum number of opaque runs in a patterned stencil clip. / 패턴 스텐실 자르기에서 불투명 연속 구간의 최대 수. */
    private static final int MAX_STENCIL_RUNS = 13107;

    /** Source image width in samples. / 원본 이미지의 샘플 단위 너비. */
    final int width;
    /** Source image height in rows. / 원본 이미지의 행 단위 높이. */
    final int height;
    /** Whether the raster should be interpolated when drawn. / 그릴 때 이미지를 보간할지 여부. */
    final boolean interpolate;
    /** Whether the image is a one-bit stencil for the current colour. / 현재 색으로 칠하는 1비트 스텐실인지 여부. */
    final boolean stencil;
    /** Size of the byte-aligned raster samples. / 바이트에 정렬한 이미지 샘플 크기. */
    final int dataLength;
    /** Row stride including trailing pad bits. / 끝 채움 비트를 포함한 행 간격. */
    private final int rowBytes;
    /** Number of bits per source colour component. / 원본 색 성분당 비트 수. */
    private final int bits;
    /** Largest unsigned sample for the selected bit depth. / 선택한 비트 수에서 가장 큰 부호 없는 샘플. */
    private final int maximum;
    /** Source colour space used after applying Decode. / Decode 적용 뒤 사용하는 원본 색 공간. */
    private final PdfColorSpace colors;
    /** Linear mapping interval for each source component. / 원본 성분마다 적용하는 선형 변환 구간. */
    private final double[] decode;

    /** Reads the sample layout and validates its sizes before allocating image data. / 이미지 데이터를 할당하기 전에 샘플 배치와 크기를 검증한다.
     * @param file open PDF / 열린 PDF
     * @param resolver effective colour-space resolver / 적용할 색 공간 해석기
     * @param entries image dictionary / 이미지 사전
     * @param offset caller source location / 호출자 원본 위치
     * @throws IOException on malformed dimensions, colour, decoding or limits / 치수·색·해석 오류 또는 한도 초과 시
     */
    PdfImage(PdfFile file, PdfColorSpace.Resolver resolver, Map<String, PdfObject> entries, long offset) throws IOException {
        width = integer(file, entries, "Width", offset);
        height = integer(file, entries, "Height", offset);
        long pixels = (long) width * height;
        if (width > MAX_SIDE || height > MAX_SIDE || pixels > Math.min(MAX_PIXELS, Runtime.getRuntime().maxMemory() / 16)) {
            throw PdfLexer.limit("PDF image exceeds its source pixel limit", offset);
        }
        stencil = readFlag(file, entries.get("ImageMask"), "ImageMask", offset);
        if (stencil) {
            PdfObject precision = file.resolve(entries.get("BitsPerComponent"));
            if (!PdfCatalog.missing(precision) && (precision.type != PdfObject.Type.INTEGER || precision.integerValue() != 1)) {
                throw PdfLexer.error("PDF stencil BitsPerComponent must be one", offset);
            }
            if (!PdfCatalog.missing(file.resolve(entries.get("ColorSpace")))) {
                throw PdfLexer.error("PDF stencil image has a ColorSpace", offset);
            }
            bits = 1;
            colors = PdfDeviceColor.GRAY;
        } else {
            bits = integer(file, entries, "BitsPerComponent", offset);
            if (bits != 1 && bits != 2 && bits != 4 && bits != 8 && bits != 16) {
                throw PdfLexer.error("Invalid PDF image BitsPerComponent", offset);
            }
            colors = resolver.read(entries.get("ColorSpace"));
            if (colors instanceof PdfPattern.Space) {
                throw PdfLexer.error("Invalid PDF image colour space", offset);
            }
        }
        maximum = (1 << bits) - 1;
        // 각 행은 독립적으로 다음 바이트 경계까지 채운다. Indexed 기본 Decode는 색인을 그대로 유지한다.
        long stride = ((long) width * colors.components * bits + 7) / 8;
        long length = stride * height;
        if (length > PdfFilters.outputLimit()) {
            throw PdfLexer.limit("PDF image sample data exceeds its byte limit", offset);
        }
        rowBytes = (int) stride;
        dataLength = (int) length;
        double[] defaults = colors instanceof PdfIndexedColor ? new double[] { 0, maximum } : colors.ranges;
        decode = PdfColorSpace.numbers(file, entries.get("Decode"), "image Decode", colors.components * 2, defaults);
        if (stencil && !((decode[0] == 0 && decode[1] == 1) || (decode[0] == 1 && decode[1] == 0))) {
            throw PdfLexer.error("Invalid PDF stencil image Decode", offset);
        }
        interpolate = readFlag(file, entries.get("Interpolate"), "Interpolate", offset);
    }

    /** Checks and charges image work before reading or decoding its data. / 데이터를 읽거나 해석하기 전에 이미지 작업량을 확인하고 차감한다.
     * @param content common page work budget / 공용 쪽 작업 예산
     * @param encodedSize length before applying filters / 필터를 적용하기 전 길이
     * @param offset caller source location / 호출자 원본 위치
     * @throws IOException on cancellation or excessive input / 중단 또는 과도한 입력 시
     */
    void charge(PdfContent content, int encodedSize, long offset) throws IOException {
        if (encodedSize > PdfFilters.outputLimit()) {
            throw PdfLexer.limit("Encoded PDF image data exceeds its byte limit", offset);
        }
        content.chargeImage((long) encodedSize + dataLength + (long) width * height * colors.work(), offset);
    }

    /** Converts a complete top-to-bottom packed raster using the declared Decode ranges. / 전체 상하 순서 압축 샘플을 선언된 Decode 범위로 변환한다.
     * @param data decoded stream bytes / 디코딩한 스트림 바이트
     * @param stencilColor current nonstroking colour for a stencil / 스텐실에 사용할 현재 채우기 색
     * @param colorKey optional raw sample ranges to make transparent / 투명하게 처리할 선택 원본 샘플 범위
     * @param offset caller source location / 호출자 원본 위치
     * @return standalone sRGB raster / 독립 sRGB 이미지
     * @throws IOException on truncated rows, invalid colour conversion or cancellation / 행 잘림·색 변환 오류 또는 중단 시
     */
    BufferedImage raster(byte[] data, Color stencilColor, int[] colorKey, long offset) throws IOException {
        checkLength(data, offset);
        if (stencil) {
            return stencilRaster(data, stencilColor);
        }
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        double[] components = new double[colors.components];
        // 매 행의 처음 비트 위치를 독립적으로 계산해 행 끝의 패딩을 건너뛴다.
        for (int y = 0; y < height; y++) {
            PdfInput.checkInterrupted();
            long position = (long) y * rowBytes * 8;
            int out = y * width;
            // 이미지 색 공간에 맞는 성분을 원본 순서대로 읽어 한 화소씩 변환한다.
            for (int x = 0; x < width; x++) {
                boolean masked = colorKey != null;
                // 각 성분을 별도의 Decode 구간에 선형 대응시킨다.
                for (int i = 0; i < components.length; i++) {
                    int sample = (int) PdfBits.unsigned(data, position, bits);
                    if (masked && (sample < colorKey[2 * i] || sample > colorKey[2 * i + 1])) {
                        masked = false;
                    }
                    double fraction = sample / (double) maximum;
                    components[i] = (1 - fraction) * decode[2 * i] + fraction * decode[2 * i + 1];
                    position += bits;
                }
                if (!masked) {
                    Color color = colors.rgb(components);
                    pixels[out + x] = color == null ? 0 : color.getRGB();
                }
            }
        }
        return image;
    }

    /** Validates integer colour-key ranges in the encoded sample domain. / 인코딩 샘플 정의역에서 정수 색 키 범위를 검증한다.
     * @param file open PDF / 열린 PDF
     * @param mask resolved mask array / 해석한 마스크 배열
     * @param offset caller source location / 호출자 원본 위치
     * @return ordered inclusive ranges for all colour components / 모든 색 성분의 순서대로 된 포함 범위
     * @throws IOException if range entries or their references are invalid / 범위 항목 또는 참조가 잘못되었을 때
     */
    int[] colorKey(PdfFile file, PdfObject mask, long offset) throws IOException {
        List<PdfObject> values = mask.items();
        if (values.size() != colors.components * 2) {
            throw PdfLexer.error("Incorrect PDF image colour key component count", offset);
        }
        int[] result = new int[values.size()];
        // Decode가 적용되기 전 정의역의 정수이고 각 성분의 하한과 상한이 정렬되었는지 확인한다.
        for (int i = 0; i < result.length; i++) {
            PdfObject value = file.resolve(values.get(i));
            if (value == null || value.type != PdfObject.Type.INTEGER || value.integerValue() < 0 || value.integerValue() > maximum) {
                throw PdfLexer.error("Invalid PDF image colour key sample", offset);
            }
            result[i] = (int) value.integerValue();
            if ((i & 1) == 1 && result[i] < result[i - 1]) {
                throw PdfLexer.error("Reversed PDF image colour key range", offset);
            }
        }
        return result;
    }

    /** Wraps packed stencil bytes directly as a two-entry transparent palette. / 압축 스텐실 바이트를 투명도가 있는 두 항목 팔레트로 직접 감싼다.
     * @param data validated decoded stencil bytes / 검증한 디코딩 스텐실 바이트
     * @param color current painting colour or null for no mark / 현재 그리기 색 또는 표시 없음이면 null
     * @return image sharing the caller's unchanged sample bytes / 호출자의 변경하지 않는 샘플 바이트를 공유하는 이미지
     */
    private BufferedImage stencilRaster(byte[] data, Color color) {
        int painted = (int) decode[0];
        int[] palette = new int[2];
        palette[painted] = color == null ? 0 : color.getRGB();
        IndexColorModel model = new IndexColorModel(1, 2, palette, 0, true, 1 - painted, DataBuffer.TYPE_BYTE);
        MultiPixelPackedSampleModel layout = new MultiPixelPackedSampleModel(DataBuffer.TYPE_BYTE, width, height, 1, rowBytes, 0);
        WritableRaster raster = Raster.createWritableRaster(layout, new DataBufferByte(data, dataLength), null);
        return new BufferedImage(model, raster, false, null);
    }

    /** Produces a bounded stencil clip in image pixel coordinates for painting a pattern. / 패턴을 그릴 수 있도록 이미지 화소 좌표에 제한된 스텐실 자르기를 만든다.
     * @param data decoded stream bytes / 디코딩한 스트림 바이트
     * @param offset caller source location / 호출자 원본 위치
     * @return shape covering the marked image samples / 표시할 이미지 샘플을 덮는 도형
     * @throws IOException on incomplete data, cancellation or excessive clip complexity / 데이터 잘림·중단·자르기 복잡도 한도 초과 시
     */
    Shape stencilClip(byte[] data, long offset) throws IOException {
        checkLength(data, offset);
        Path2D path = new Path2D.Double();
        Rectangle2D run = new Rectangle2D.Double();
        int runs = 0;
        // 각 행에서 이어지는 마크를 하나의 사각형으로 합쳐 도형의 복잡도를 제한한다.
        for (int y = 0; y < height; y++) {
            PdfInput.checkInterrupted();
            int row = y * rowBytes;
            int first = -1;
            // 행 끝에서도 마지막 사각형을 추가한다.
            for (int x = 0; x <= width; x++) {
                if (x < width && marks(data, row, x)) {
                    if (first < 0) {
                        first = x;
                    }
                } else if (first >= 0) {
                    if (++runs > MAX_STENCIL_RUNS) {
                        throw PdfLexer.limit("PDF patterned stencil exceeds its clip limit", offset);
                    }
                    run.setRect(first, y, x - first, 1);
                    path.append(run, false);
                    first = -1;
                }
            }
        }
        return path;
    }

    /** Tests one stencil sample against its declared polarity. / 스텐실 샘플 하나를 선언된 극성과 비교한다.
     * @param data decoded stream bytes / 디코딩한 스트림 바이트
     * @param row starting byte of this row / 현재 행의 시작 바이트
     * @param x horizontal sample coordinate / 가로 샘플 좌표
     * @return true if the sample paints / 해당 샘플을 칠하면 true
     */
    private boolean marks(byte[] data, int row, int x) {
        int sample = (data[row + (x >>> 3)] >>> (7 - (x & 7))) & 1;
        return sample == (int) decode[0];
    }

    /** Checks the decoded byte length against the sample layout. / 디코딩 바이트 길이를 샘플 배치와 대조한다.
     * @param data decoded sample bytes / 디코딩한 샘플 바이트
     * @param offset caller source location / 호출자 원본 위치
     * @throws PdfException if the raster has missing or extra bytes / 이미지 바이트가 빠지거나 남을 때
     */
    private void checkLength(byte[] data, long offset) throws PdfException {
        if (data.length != dataLength) {
            throw PdfLexer.error("Incorrect PDF image sample length", offset);
        }
    }

    /** Reads a required positive image dictionary integer. / 이미지 사전의 필수 양의 정수를 읽는다.
     * @param file open PDF / 열린 PDF
     * @param entries image dictionary / 이미지 사전
     * @param key required field name / 대상 필수 필드 이름
     * @param offset caller source location / 호출자 원본 위치
     * @return positive field value within integer range / 정수 범위의 양의 필드 값
     * @throws IOException if absent, malformed or too large / 필드 생략·형식 오류·과대 값 시
     */
    private static int integer(PdfFile file, Map<String, PdfObject> entries, String key, long offset) throws IOException {
        PdfObject value = file.resolve(entries.get(key));
        if (value == null || value.type != PdfObject.Type.INTEGER || value.integerValue() <= 0 || value.integerValue() > Integer.MAX_VALUE) {
            throw PdfLexer.error("Expected positive integer for PDF image " + key, offset);
        }
        return (int) value.integerValue();
    }

    /** Reads an optional image boolean whose default is false. / 기본값이 false인 선택 이미지 불리언을 읽는다.
     * @param file open PDF / 열린 PDF
     * @param value supplied flag or reference / 제공한 플래그 또는 참조
     * @param key flag name used in diagnostic errors / 오류 진단에 쓸 플래그 이름
     * @param offset caller source location / 호출자 원본 위치
     * @return resolved flag or its default / 해석한 플래그 또는 기본값
     * @throws IOException if the flag is malformed / 플래그 형식 오류 시
     */
    static boolean readFlag(PdfFile file, PdfObject value, String key, long offset) throws IOException {
        PdfObject resolved = file.resolve(value);
        if (PdfCatalog.missing(resolved)) {
            return false;
        }
        if (resolved.type != PdfObject.Type.BOOLEAN) {
            throw PdfLexer.error("Expected boolean for PDF image " + key, offset);
        }
        return resolved.booleanValue();
    }
}
