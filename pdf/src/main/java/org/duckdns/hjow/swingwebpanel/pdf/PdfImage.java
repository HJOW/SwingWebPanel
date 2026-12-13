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
    /** Native JPEG 2000 sample source, or null for packed PDF samples. / 원래 JPEG 2000 샘플 원본, PDF 압축 샘플이면 null. */
    private final PdfJpxRaster jpx;

    /** Reads the sample layout and validates its sizes before allocating image data. / 이미지 데이터를 할당하기 전에 샘플 배치와 크기를 검증한다.
     * @param file open PDF / 열린 PDF
     * @param resolver effective colour-space resolver / 적용할 색 공간 해석기
     * @param entries image dictionary / 이미지 사전
     * @param offset caller source location / 호출자 원본 위치
     * @throws IOException on malformed dimensions, colour, decoding or limits / 치수·색·해석 오류 또는 한도 초과 시
     */
    PdfImage(PdfFile file, PdfColorSpace.Resolver resolver, Map<String, PdfObject> entries, long offset) throws IOException {
        this(file, resolver, entries, false, offset, null, null);
    }

    /** Opens an XObject image using its applicable packed or native sample representation. / 적용한 압축 또는 원래 샘플 표현으로 XObject 이미지를 연다.
     * @param file open PDF / 열린 PDF
     * @param resolver effective colour-space resolver / 적용할 색 공간 해석기
     * @param content page work budget / 쪽 작업 한도
     * @param stream image XObject stream / 이미지 XObject 스트림
     * @param opacity whether this image supplies soft-mask samples / 이 이미지가 소프트 마스크 샘플을 제공하는지 여부
     * @param offset caller source location / 호출자 원본 위치
     * @return image layout with optional JPEG 2000 native samples / 선택 JPEG 2000 원래 샘플을 포함한 이미지 배치
     * @throws IOException on invalid image data or metadata / 이미지 데이터 또는 메타데이터 오류 시
     */
    static PdfImage readXObject(PdfFile file, PdfColorSpace.Resolver resolver, PdfContent content,
            PdfFile.Indirect stream, boolean opacity, long offset) throws IOException {
        return new PdfImage(file, resolver, stream.value.entries(), opacity, offset, file.jpxImage(stream, content), content);
    }

    /** Reads the image dictionary and derives ranges from JPX when present. / 이미지 사전을 읽고 JPX가 있으면 JPX에서 범위를 정한다.
     * @param file open PDF / 열린 PDF
     * @param resolver effective colour-space resolver / 적용할 색 공간 해석기
     * @param entries image dictionary / 이미지 사전
     * @param opacity whether this image supplies soft-mask samples / 이 이미지가 소프트 마스크 샘플을 제공하는지 여부
     * @param offset caller source location / 호출자 원본 위치
     * @param nativeImage optional JPEG 2000 container / 선택 JPEG 2000 컨테이너
     * @param content page work budget if reconstructing JPEG 2000 / JPEG 2000을 복원할 때의 쪽 작업 한도
     * @throws IOException on invalid image data or metadata / 이미지 데이터 또는 메타데이터 오류 시
     */
    private PdfImage(PdfFile file, PdfColorSpace.Resolver resolver, Map<String, PdfObject> entries, boolean opacity, long offset,
            PdfJpxContainer nativeImage, PdfContent content) throws IOException {
        width = integer(file, entries, "Width", offset);
        height = integer(file, entries, "Height", offset);
        long pixels = (long) width * height;
        if (width > MAX_SIDE || height > MAX_SIDE || pixels > Math.min(MAX_PIXELS, Runtime.getRuntime().maxMemory() / 16)) {
            throw PdfLexer.limit("PDF image exceeds its source pixel limit", offset);
        }
        stencil = readFlag(file, entries.get("ImageMask"), "ImageMask", offset);
        if (opacity && stencil) {
            throw PdfLexer.error("PDF soft-mask image cannot be a stencil", offset);
        }
        int maskMode = nativeImage == null ? 0 : embeddedMaskMode(file, entries.get("SMaskInData"), stencil || opacity, offset);
        jpx = nativeImage == null ? null : new PdfJpxRaster(
                PdfJpxImage.decode(nativeImage, width, height, content, offset), nativeImage.metadata, maskMode, offset);
        if (stencil) {
            if (jpx == null) {
                PdfObject precision = file.resolve(entries.get("BitsPerComponent"));
                if (!PdfCatalog.missing(precision) && (precision.type != PdfObject.Type.INTEGER || precision.integerValue() != 1)) {
                    throw PdfLexer.error("PDF stencil BitsPerComponent must be one", offset);
                }
            } else if (jpx.channels.colors.length != 1 || jpx.channels.colors[0].precision != 1) {
                throw PdfLexer.error("PDF JPEG 2000 stencil requires one single-bit channel", offset);
            }
            if (!PdfCatalog.missing(file.resolve(entries.get("ColorSpace")))) {
                throw PdfLexer.error("PDF stencil image has a ColorSpace", offset);
            }
            bits = 1;
            colors = PdfDeviceColor.GRAY;
        } else if (jpx != null) {
            bits = jpx.channels.colors[0].precision;
            PdfObject definition = file.resolve(entries.get("ColorSpace"));
            if (PdfCatalog.missing(definition)) {
                colors = opacity ? PdfDeviceColor.GRAY : PdfJpxColor.choose(nativeImage.metadata, jpx.channels.colors);
            } else {
                colors = readColors(file, resolver, definition, opacity, offset);
            }
            if (colors.components != jpx.channels.colors.length) {
                throw PdfLexer.error("PDF JPEG 2000 channel count disagrees with the image colour space", offset);
            }
        } else {
            bits = integer(file, entries, "BitsPerComponent", offset);
            if (bits != 1 && bits != 2 && bits != 4 && bits != 8 && bits != 16) {
                throw PdfLexer.error("Invalid PDF image BitsPerComponent", offset);
            }
            colors = readColors(file, resolver, entries.get("ColorSpace"), opacity, offset);
        }
        boolean packed = jpx == null || stencil;
        maximum = packed ? (1 << bits) - 1 : 0;
        // 각 행은 독립적으로 다음 바이트 경계까지 채운다. Indexed 기본 Decode는 색인을 그대로 유지한다.
        long stride = packed ? ((long) width * colors.components * bits + 7) / 8 : 0;
        long length = stride * height;
        if (length > PdfFilters.outputLimit()) {
            throw PdfLexer.limit("PDF image sample data exceeds its byte limit", offset);
        }
        rowBytes = (int) stride;
        dataLength = (int) length;
        double[] defaults = colors instanceof PdfIndexedColor ? new double[] { 0, maximum } : colors.ranges;
        decode = packed ? PdfColorSpace.numbers(file, entries.get("Decode"), "image Decode", colors.components * 2, defaults) : defaults;
        if (stencil && !((decode[0] == 0 && decode[1] == 1) || (decode[0] == 1 && decode[1] == 0))) {
            throw PdfLexer.error("Invalid PDF stencil image Decode", offset);
        }
        interpolate = readFlag(file, entries.get("Interpolate"), "Interpolate", offset);
    }

    /** Reads the PDF selector for the JPEG 2000 opacity channel. / JPEG 2000 불투명도 채널의 PDF 선택값을 읽는다.
     * @param file open PDF / 열린 PDF
     * @param entry unresolved selector / 해석하지 않은 선택값
     * @param mask whether this image supplies mask samples itself / 이미지 자체가 마스크 샘플을 공급하는지 여부
     * @param offset PDF operator position / PDF 연산자 위치
     * @return zero without an embedded soft mask, or its interpretation mode / 내장 소프트 마스크가 없으면 0, 있으면 해석 모드
     * @throws IOException on malformed or nested masks / 마스크 형식 또는 중첩 오류 시
     */
    private static int embeddedMaskMode(PdfFile file, PdfObject entry, boolean mask, long offset) throws IOException {
        PdfObject value = file.resolve(entry);
        if (PdfCatalog.missing(value)) {
            return 0;
        }
        if (value.type != PdfObject.Type.INTEGER || value.integerValue() < 0 || value.integerValue() > 2) {
            throw PdfLexer.error("Invalid PDF JPEG 2000 SMaskInData", offset);
        }
        int mode = (int) value.integerValue();
        if (mode != 0 && mask) {
            throw PdfLexer.error("PDF image mask cannot have a JPEG 2000 soft mask", offset);
        }
        return mode;
    }

    /** Indicates that the image's own opacity plane overrides PDF dictionary masks. / 이미지 자체 불투명도 평면이 PDF 사전 마스크보다 우선하는지 반환한다.
     * @return whether the JPEG 2000 soft mask is enabled / JPEG 2000 소프트 마스크 적용 여부
     */
    boolean hasEmbeddedSoftMask() {
        return jpx != null && jpx.alpha != null;
    }

    /** Reads packed image samples when needed by the selected image layout. / 선택 이미지 배치에 필요할 때 압축 이미지 샘플을 읽는다.
     * @param file open PDF / 열린 PDF
     * @param stream parsed indirect image stream / 해석한 간접 이미지 스트림
     * @param content shared page work allowance / 공유 쪽 작업 한도
     * @return complete packed samples or null for a native colour image / 전체 압축 샘플 또는 원래 색 이미지면 null
     * @throws IOException if sample decoding or stencil packing fails / 샘플 해석이나 스텐실 압축에 실패했을 때
     */
    byte[] readSamples(PdfFile file, PdfFile.Indirect stream, PdfContent content) throws IOException {
        if (jpx != null) {
            return stencil ? jpx.stencil(rowBytes) : null;
        }
        return file.decodedImage(stream, this, content);
    }

    /** Resolves image colours or selects the non-colour managed soft-mask sample domain. / 이미지 색을 해석하거나 색 관리가 적용되지 않는 소프트 마스크 샘플 정의역을 선택한다.
     * @param file open PDF / 열린 PDF
     * @param resolver effective colour-space resolver / 적용할 색 공간 해석기
     * @param definition ColorSpace entry or reference / ColorSpace 항목 또는 참조
     * @param opacity whether the samples represent opacity / 샘플이 불투명도를 나타내는지 여부
     * @param offset caller source location / 호출자 원본 위치
     * @return space in which raw samples are decoded / 원본 샘플을 해석할 공간
     * @throws IOException if the chosen space is malformed or disallowed / 고른 공간이 잘못되었거나 허용되지 않을 때
     */
    private static PdfColorSpace readColors(PdfFile file, PdfColorSpace.Resolver resolver, PdfObject definition, boolean opacity, long offset)
            throws IOException {
        if (opacity) {
            PdfObject value = file.resolve(definition);
            if (value == null || value.type != PdfObject.Type.NAME || !"DeviceGray".equals(value.name())) {
                throw PdfLexer.error("PDF soft-mask image requires DeviceGray", offset);
            }
            return PdfDeviceColor.GRAY;
        }
        PdfColorSpace colors = resolver.read(definition);
        if (colors instanceof PdfPattern.Space) {
            throw PdfLexer.error("Invalid PDF image colour space", offset);
        }
        return colors;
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
        content.chargeImage((jpx == null ? encodedSize : 0L) + dataLength + (long) width * height * colors.work(), offset);
    }

    /** Reports the number of stored colour or stencil components. / 저장된 색 또는 스텐실 성분 수를 반환한다.
     * @return decoded component count / 디코딩 성분 수
     */
    int components() {
        return colors.components;
    }

    /** Reports the number of bits stored in one component. / 성분 하나에 저장한 비트 수를 반환한다.
     * @return decoded component bit depth / 디코딩 성분 비트 수
     */
    int precision() {
        return bits;
    }

    /** Converts a complete top-to-bottom packed raster using the declared Decode ranges. / 전체 상하 순서 압축 샘플을 선언된 Decode 범위로 변환한다.
     * @param data decoded stream bytes / 디코딩한 스트림 바이트
     * @param stencilColor current nonstroking colour for a stencil / 스텐실에 사용할 현재 채우기 색
     * @param colorKey optional raw sample ranges to make transparent / 투명하게 처리할 선택 원본 샘플 범위
     * @param offset caller source location / 호출자 원본 위치
     * @return standalone sRGB raster / 독립 sRGB 이미지
     * @throws IOException on truncated rows, invalid colour conversion or cancellation / 행 잘림·색 변환 오류 또는 중단 시
     */
    BufferedImage raster(byte[] data, Color stencilColor, long[] colorKey, long offset) throws IOException {
        return raster(data, stencilColor, colorKey, null, offset);
    }

    /** Converts decoded samples, optionally recovering colours preblended against a matte. / 디코딩한 샘플을 변환하고 필요하면 배경색과 사전 합성한 색을 복원한다.
     * @param data decoded stream bytes / 디코딩한 스트림 바이트
     * @param stencilColor current nonstroking colour for a stencil / 스텐실에 사용할 현재 채우기 색
     * @param colorKey optional raw sample ranges to make transparent / 투명하게 처리할 선택 원본 샘플 범위
     * @param matte optional prior blend colour and its matching alpha samples / 선택 사전 합성 배경색과 이에 대응하는 알파 샘플
     * @param offset caller source location / 호출자 원본 위치
     * @return standalone sRGB raster / 독립 sRGB 이미지
     * @throws IOException on truncated rows, invalid colours or cancellation / 행 잘림·색 오류 또는 중단 시
     */
    BufferedImage raster(byte[] data, Color stencilColor, long[] colorKey, Matte matte, long offset) throws IOException {
        return raster(data, stencilColor, colorKey, matte, PdfProcessPaint.DISPLAY, offset);
    }

    /** Exposes the native process space when colour samples are available. / 색 샘플을 쓸 수 있을 때 원래 프로세스 공간을 반환한다.
     * @return native process space or null for a stencil or an unsupported space / 원래 프로세스 공간, 스텐실 또는 미지원 공간이면 null
     */
    PdfColorSpace processSpace() {
        return stencil ? null : PdfProcessPaint.processSpace(colors);
    }

    /** Converts decoded samples into a display or native process plane. / 디코딩한 샘플을 표시 또는 원래 프로세스 평면으로 변환한다.
     * @param data decoded stream bytes / 디코딩한 스트림 바이트
     * @param stencilColor current nonstroking colour for a stencil / 스텐실에 사용할 채우기 색
     * @param colorKey optional transparent sample ranges / 선택 투명 샘플 범위
     * @param matte optional prior blend colour and corresponding alpha samples / 선택 사전 합성 색과 이에 대응하는 알파 샘플
     * @param plane display, primary or black plane / 표시·기본·검정 평면
     * @param offset caller source location / 호출자 원본 위치
     * @return standalone sampled raster / 독립 샘플 이미지
     * @throws IOException on malformed samples or cancellation / 샘플 오류 또는 중단 시
     */
    BufferedImage raster(byte[] data, Color stencilColor, long[] colorKey, Matte matte, int plane, long offset) throws IOException {
        checkLength(data, offset);
        if (stencil) {
            return stencilRaster(data, stencilColor);
        }
        if (jpx != null) {
            return jpx.render(colors, colorKey, matte, plane);
        }
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        double[] components = new double[colors.components];
        double[] palette = PdfProcessPaint.palette(colors, plane);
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
                    // 사전 합성한 색은 Decode 뒤와 화면 색 공간으로 변환하기 전에 복원한다.
                    if (matte != null) {
                        matte.restore(components, x, y);
                    }
                    Color color = PdfProcessPaint.sample(colors, components, palette, plane);
                    pixels[out + x] = color == null ? 0 : color.getRGB();
                }
            }
        }
        return image;
    }

    /** Validates a matte against the base colour space and corresponding soft-mask dimensions. / 원본 색 공간과 소프트 마스크 치수에 맞는 Matte인지 검증한다.
     * @param file open PDF / 열린 PDF
     * @param value optional Matte dictionary value / 선택 Matte 사전 값
     * @param mask soft-mask layout / 소프트 마스크 배치
     * @param samples decoded soft-mask samples / 디코딩한 소프트 마스크 샘플
     * @param offset caller source location / 호출자 원본 위치
     * @return unblending information or null when Matte is missing / 색 복원 정보 또는 Matte가 생략되었으면 null
     * @throws IOException on invalid colour ranges or geometry / 색 범위 또는 영역 오류 시
     */
    Matte matte(PdfFile file, PdfObject value, PdfImage mask, byte[] samples, long offset) throws IOException {
        PdfObject resolved = file.resolve(value);
        if (PdfCatalog.missing(resolved)) {
            return null;
        }
        double[] values = PdfColorSpace.numbers(file, resolved, "soft-mask Matte", colors.components, null);
        if (width != mask.width || height != mask.height) {
            throw PdfLexer.error("PDF soft-mask image with Matte must match base dimensions", offset);
        }
        // 각 성분은 원본 색 공간에서 허용하는 값이어야 한다.
        for (int i = 0; i < values.length; i++) {
            if (values[i] != colors.component(values, i)) {
                throw PdfLexer.error("PDF soft-mask Matte component out of range", offset);
            }
        }
        mask.checkLength(samples, offset);
        return new Matte(mask, samples, values);
    }

    /** Builds a compact alpha raster whose entries contain the unconverted gray opacity. / 색 변환을 거치지 않은 회색 불투명도를 담은 압축 알파 이미지를 만든다.
     * @param data decoded opacity samples / 디코딩한 불투명도 샘플
     * @param offset caller source location / 호출자 원본 위치
     * @return alpha image for unit-square compositing / 단위 사각형 합성에 쓸 알파 이미지
     * @throws IOException on malformed samples or cancellation / 샘플 오류 또는 중단 시
     */
    BufferedImage softAlpha(byte[] data, long offset) throws IOException {
        checkLength(data, offset);
        byte[] alpha = new byte[width * height];
        // 원본 정밀도의 불투명도를 Java2D 합성이 쓰는 8비트 알파로 바꾼다.
        for (int y = 0; y < height; y++) {
            PdfInput.checkInterrupted();
            // 한 행에서 각 샘플 값을 읽고 불투명도 색인으로 저장한다.
            for (int x = 0; x < width; x++) {
                alpha[y * width + x] = (byte) Math.round(opacity(data, x, y) * 255);
            }
        }
        int[] palette = new int[256];
        // 각 색인은 해당 불투명도를 가지며 RGB는 합성에서 사용하지 않는다.
        for (int i = 0; i < palette.length; i++) {
            palette[i] = i << 24;
        }
        IndexColorModel model = new IndexColorModel(8, palette.length, palette, 0, true, 0, DataBuffer.TYPE_BYTE);
        WritableRaster raster = Raster.createInterleavedRaster(new DataBufferByte(alpha, alpha.length), width, height, width, 1,
                new int[] { 0 }, null);
        return new BufferedImage(model, raster, false, null);
    }

    /** Reads a soft-mask opacity in its original sample precision. / 원본 샘플 정밀도로 소프트 마스크 불투명도를 읽는다.
     * @param data decoded opacity samples / 디코딩한 불투명도 샘플
     * @param x horizontal sample coordinate / 가로 샘플 좌표
     * @param y vertical sample coordinate / 세로 샘플 좌표
     * @return decoded opacity between zero and one / 0~1의 해석한 불투명도
     * @throws PdfException if the sample data is incomplete / 샘플 데이터가 잘렸을 때
     */
    private double opacity(byte[] data, int x, int y) throws PdfException {
        if (jpx != null) {
            return jpx.opacity(x, y);
        }
        long position = (long) y * rowBytes * 8 + (long) x * bits;
        double fraction = PdfBits.unsigned(data, position, bits) / (double) maximum;
        return PdfFunction.clamp((1 - fraction) * decode[0] + fraction * decode[1], 0, 1);
    }

    /** Original samples needed to reverse preblending before colour-space conversion. / 색 공간 변환 전에 사전 합성을 되돌리는 데 필요한 원본 샘플. */
    static final class Matte {
        /** Soft-mask layout and decode rules. / 소프트 마스크 배치와 해석 규칙. */
        private final PdfImage mask;
        /** Original packed alpha samples with their full precision. / 전체 원본 정밀도의 압축 불투명도 샘플. */
        private final byte[] samples;
        /** Components of the original background colour. / 원래 배경색의 성분. */
        private final double[] values;

        /** Captures a background colour and its matching source opacity. / 배경색과 그에 대응하는 원본 불투명도를 보관한다.
         * @param mask decoded mask layout / 해석한 마스크 배치
         * @param samples source opacity bytes / 원본 불투명도 바이트
         * @param values ordered matte colour components / 순서가 있는 배경색 성분
         */
        Matte(PdfImage mask, byte[] samples, double[] values) {
            this.mask = mask;
            this.samples = samples;
            this.values = values;
        }

        /** Recovers source components from decoded preblended components. / 해석한 사전 합성 성분에서 원본 성분을 복원한다.
         * @param components preblended components replaced by the original values / 원래 값이 덮어쓸 사전 합성 성분
         * @param x horizontal sample coordinate / 가로 샘플 좌표
         * @param y vertical sample coordinate / 세로 샘플 좌표
         * @throws PdfException if reading the corresponding opacity fails / 대응 불투명도를 읽지 못했을 때
         */
        void restore(double[] components, int x, int y) throws PdfException {
            double opacity = mask.opacity(samples, x, y);
            if (opacity == 0) {
                return;
            }
            // 각 성분의 c′ = m + α(c − m)를 소프트 마스크의 원본 α로 되돌린다.
            for (int i = 0; i < components.length; i++) {
                components[i] = values[i] + (components[i] - values[i]) / opacity;
            }
        }
    }

    /** Validates integer colour-key ranges in the encoded sample domain. / 인코딩 샘플 정의역에서 정수 색 키 범위를 검증한다.
     * @param file open PDF / 열린 PDF
     * @param mask resolved mask array / 해석한 마스크 배열
     * @param offset caller source location / 호출자 원본 위치
     * @return ordered inclusive ranges for all colour components / 모든 색 성분의 순서대로 된 포함 범위
     * @throws IOException if range entries or their references are invalid / 범위 항목 또는 참조가 잘못되었을 때
     */
    long[] colorKey(PdfFile file, PdfObject mask, long offset) throws IOException {
        List<PdfObject> values = mask.items();
        if (values.size() != colors.components * 2) {
            throw PdfLexer.error("Incorrect PDF image colour key component count", offset);
        }
        long[] result = new long[values.size()];
        // Decode가 적용되기 전 정의역의 정수이고 각 성분의 하한과 상한이 정렬되었는지 확인한다.
        for (int i = 0; i < result.length; i++) {
            PdfObject value = file.resolve(values.get(i));
            PdfJpxChannels.Channel channel = jpx == null ? null : jpx.channels.colors[i / 2];
            long low = channel == null ? 0 : channel.minimum;
            long high = channel == null ? maximum : channel.maximum;
            if (value == null || value.type != PdfObject.Type.INTEGER || value.integerValue() < low || value.integerValue() > high) {
                throw PdfLexer.error("Invalid PDF image colour key sample", offset);
            }
            result[i] = value.integerValue();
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
        if (jpx != null && !stencil) {
            return;
        }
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
