package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.IOException;
import java.util.Map;

/** Decodes packed PDF image samples into a bounded sRGB raster. / 비트 압축 PDF 이미지의 샘플을 크기를 제한한 sRGB 이미지로 해석한다. */
final class PdfImage {
    /** Maximum dimension of a single source image. / 원본 이미지 하나의 최대 변 길이. */
    private static final int MAX_SIDE = 32768;
    /** Absolute source image pixel limit. / 원본 이미지 절대 화소 수 한도. */
    private static final long MAX_PIXELS = 8L * 1024 * 1024;

    /** Source image width in samples. / 원본 이미지의 샘플 단위 너비. */
    final int width;
    /** Source image height in rows. / 원본 이미지의 행 단위 높이. */
    final int height;
    /** Whether the raster should be interpolated when drawn. / 그릴 때 이미지를 보간할지 여부. */
    final boolean interpolate;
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
        bits = integer(file, entries, "BitsPerComponent", offset);
        if (bits != 1 && bits != 2 && bits != 4 && bits != 8 && bits != 16) {
            throw PdfLexer.error("Invalid PDF image BitsPerComponent", offset);
        }
        maximum = (1 << bits) - 1;
        colors = resolver.read(entries.get("ColorSpace"));
        if (colors instanceof PdfPattern.Space) {
            throw PdfLexer.error("Invalid PDF image colour space", offset);
        }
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
     * @param offset caller source location / 호출자 원본 위치
     * @return standalone sRGB raster / 독립 sRGB 이미지
     * @throws IOException on truncated rows, invalid colour conversion or cancellation / 행 잘림·색 변환 오류 또는 중단 시
     */
    BufferedImage raster(byte[] data, long offset) throws IOException {
        if (data.length != dataLength) {
            throw PdfLexer.error("Incorrect PDF image sample length", offset);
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
                // 각 성분을 별도의 Decode 구간에 선형 대응시킨다.
                for (int i = 0; i < components.length; i++) {
                    double fraction = PdfBits.unsigned(data, position, bits) / (double) maximum;
                    components[i] = (1 - fraction) * decode[2 * i] + fraction * decode[2 * i + 1];
                    position += bits;
                }
                Color color = colors.rgb(components);
                pixels[out + x] = color == null ? 0 : color.getRGB();
            }
        }
        return image;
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
