package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.zip.DeflaterOutputStream;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises byte-filtered PDF image samples through the rendered page. / 바이트 필터를 적용한 PDF 이미지 샘플을 렌더링한 쪽에서 검사한다. */
public final class PdfImageTest {
    /** Two-by-two image with opaque RGB corner samples. / 각 모서리를 불투명 RGB로 지정한 2×2 이미지. */
    private static final String RGB = "/Width 2 /Height 2 /BitsPerComponent 8 /ColorSpace /DeviceRGB";
    /** Top row red and green, bottom row blue and yellow. / 위쪽 행은 빨강과 초록, 아래쪽 행은 파랑과 노랑. */
    private static final byte[] FOUR = { -1, 0, 0, 0, -1, 0, 0, 0, -1, -1, -1, 0 };

    /** Creates the PDF image tests. / PDF 이미지 시험을 만든다. */
    public PdfImageTest() {
    }

    /** Checks image origin, reflection, clipping, and current opacity. / 이미지 원점·반전·자르기·현재 불투명도를 확인한다.
     * @throws IOException on failed rendering / 그리기 실패 시
     */
    public void testImagePlacementClipAndOpacity() throws IOException {
        BufferedImage image = PdfMeshTest.render(fixture(), 1);
        PdfMeshTest.pixel(image, 5, 15, Color.RED, "top-left source sample in PDF coordinates");
        PdfMeshTest.pixel(image, 15, 15, Color.GREEN, "top-right source sample");
        PdfMeshTest.pixel(image, 5, 5, Color.BLUE, "bottom-left source sample");
        PdfMeshTest.pixel(image, 15, 5, Color.YELLOW, "bottom-right source sample");
        PdfMeshTest.pixel(image, 29, 15, new Color(127, 255, 127), "reflected green with half opacity");
        PdfMeshTest.pixel(image, 37, 5, new Color(127, 127, 255), "reflected blue with half opacity");
        PdfMeshTest.pixel(image, 25, 6, Color.WHITE, "current clip cuts the image");
        PdfMeshTest.pixel(image, 41, 15, Color.WHITE, "image unit square remains bounded");
    }

    /** Checks row padding, a reversed Decode mapping and the default Indexed interval. / 행 패딩, 반전 Decode 변환과 Indexed의 기본 구간을 확인한다.
     * @throws IOException on failed rendering / 그리기 실패 시
     */
    public void testPackedRowsDecodeAndIndexedSamples() throws IOException {
        String gray = "/Width 3 /Height 2 /BitsPerComponent 2 /ColorSpace /DeviceGray /Decode [1 0]";
        String indexed = "/Width 3 /Height 1 /BitsPerComponent 2 /ColorSpace [/Indexed /DeviceRGB 2 <ff000000ff000000ff>]";
        BufferedImage image = PdfMeshTest.render(document(gray, new byte[] { 0x1B, (byte) 0xE7 }, indexed, new byte[] { 0x6F },
                "q 18 0 0 16 2 2 cm /A Do Q q 18 0 0 8 22 2 cm /B Do Q"), 1);
        PdfMeshTest.pixel(image, 5, 14, Color.WHITE, "white from reversed zero sample");
        PdfMeshTest.pixel(image, 11, 14, new Color(170, 170, 170), "mapped two-bit sample on first row");
        PdfMeshTest.pixel(image, 17, 14, new Color(85, 85, 85), "last non-padding sample");
        PdfMeshTest.pixel(image, 5, 5, Color.BLACK, "row pad bits did not shift the second row");
        PdfMeshTest.pixel(image, 11, 5, new Color(85, 85, 85), "mapped two-bit sample on second row");
        PdfMeshTest.pixel(image, 25, 6, Color.GREEN, "default Decode passes palette index one through");
        PdfMeshTest.pixel(image, 31, 6, Color.BLUE, "default Decode passes palette index two through");
        PdfMeshTest.pixel(image, 37, 6, Color.BLUE, "palette conversion clamps samples above hival");
    }

    /** Checks Flate-filtered sixteen-bit samples and conversion of raw CMYK. / Flate 필터를 적용한 16비트 샘플과 원시 CMYK 변환을 확인한다.
     * @throws IOException on failed compression or rendering / 압축 또는 그리기 실패 시
     */
    public void testSixteenBitFilteredAndCmykImages() throws IOException {
        String gray = "/Width 3 /Height 1 /BitsPerComponent 16 /ColorSpace /DeviceGray /Filter /FlateDecode";
        byte[] data = deflate(new byte[] { 1, 1, (byte) 0x80, (byte) 0x80, -1, -1 });
        String cmyk = "/Width 1 /Height 1 /BitsPerComponent 8 /ColorSpace /DeviceCMYK";
        BufferedImage image = PdfMeshTest.render(document(gray, data, cmyk, new byte[] { 0, -1, -1, 0 },
                "q 18 0 0 8 2 2 cm /A Do Q q 8 0 0 8 22 2 cm /B Do Q"), 1);
        PdfMeshTest.pixel(image, 5, 5, new Color(1, 1, 1), "small big-endian sixteen-bit sample");
        PdfMeshTest.pixel(image, 11, 5, new Color(128, 128, 128), "middle big-endian sixteen-bit sample");
        PdfMeshTest.pixel(image, 17, 5, Color.WHITE, "unsigned maximum sixteen-bit sample");
        PdfMeshTest.pixel(image, 25, 5, Color.RED, "CMYK components mapped in the declared space");
    }

    /** Verifies nearest sampling by default and interpolation only when requested. / 기본 최근접 샘플링과 요청한 경우의 보간을 확인한다.
     * @throws IOException when rendering fails / 그리기에 실패했을 때
     */
    public void testInterpolationPerImage() throws IOException {
        String gray = "/Width 2 /Height 1 /BitsPerComponent 1 /ColorSpace /DeviceGray";
        byte[] data = { 0x40 };
        BufferedImage image = PdfMeshTest.render(document(gray, data, gray + " /Interpolate true", data,
                "q 16 0 0 8 2 2 cm /A Do Q q 16 0 0 8 22 2 cm /B Do Q"), 1);
        PdfMeshTest.pixel(image, 9, 5, Color.BLACK, "by default the first source sample ends at the midpoint");
        PdfMeshTest.pixel(image, 10, 5, Color.WHITE, "second source sample begins at midpoint");
        int left = image.getRGB(29, image.getHeight() - 6) & 255;
        int right = image.getRGB(30, image.getHeight() - 6) & 255;
        Check.isTrue(left > 100 && left < right && right < 155, "interpolated samples span the midpoint with intermediate grays");
    }

    /** Checks image declarations and sample bounds before allocation. / 메모리를 할당하기 전에 이미지 선언과 샘플 한도를 확인한다.
     * @throws IOException on unexpected I/O errors / 예상 밖 입출력 오류 시
     */
    public void testRejectInvalidImageData() throws IOException {
        reject(RGB, new byte[11], PdfException.Kind.INVALID_FORMAT, "sample length");
        reject(RGB.replace("/Width 2", "/Width 100000000"), FOUR, PdfException.Kind.LIMIT_EXCEEDED, "source pixel limit");
        reject(RGB.replace("Component 8", "Component 3"), FOUR, PdfException.Kind.INVALID_FORMAT, "BitsPerComponent");
        reject(RGB + " /Decode [0 1 0 1]", FOUR, PdfException.Kind.INVALID_FORMAT, "image Decode");
        reject(RGB + " /Interpolate 1", FOUR, PdfException.Kind.INVALID_FORMAT, "Interpolate");
    }

    /** Expects a specific failure when rendering an invalid image. / 잘못된 이미지를 그리려 할 때 지정한 오류를 기대한다.
     * @param dictionary XObject dictionary fields / XObject 사전 항목
     * @param data stream bytes / 스트림 바이트
     * @param kind expected category / 기대 분류
     * @param diagnostic expected message fragment / 기대 메시지 일부
     * @throws IOException on unexpected I/O errors / 예상 밖 입출력 오류 시
     */
    private static void reject(String dictionary, byte[] data, PdfException.Kind kind, String diagnostic) throws IOException {
        try {
            PdfMeshTest.render(document(dictionary, data, RGB, FOUR, "/A Do"), 1);
            Check.fail("Accepted invalid PDF image");
        } catch (PdfException error) {
            Check.equal(kind, error.getKind(), "image error category");
            Check.contains(error.getMessage(), diagnostic, "image diagnostic");
        }
    }

    /** Creates a two-image page for comparison with an independent PDF renderer. / 독립 PDF 렌더러와 비교할 두 이미지 쪽을 만든다.
     * @return complete PDF bytes / 완성한 PDF 바이트
     * @throws IOException if fixture construction fails / 시험 문서를 만들지 못했을 때
     */
    static byte[] fixture() throws IOException {
        return document(RGB, FOUR, RGB, FOUR,
                "q 16 0 0 16 2 2 cm /A Do Q q /Half gs 27 0 14 21 re W n -16 0 0 16 40 2 cm /B Do Q");
    }

    /** Builds a page with two optional image drawing resources. / 선택해 그릴 이미지 리소스 두 개가 있는 쪽을 만든다.
     * @param first dictionary fields for resource A / 리소스 A의 사전 항목
     * @param firstData encoded bytes for A / A의 인코딩 바이트
     * @param second dictionary fields for resource B / 리소스 B의 사전 항목
     * @param secondData encoded bytes for B / B의 인코딩 바이트
     * @param commands page drawing commands / 쪽 그리기 명령
     * @return complete fixture bytes / 완성한 시험 문서 바이트
     * @throws IOException if writing fails / 기록에 실패했을 때
     */
    private static byte[] document(String first, byte[] firstData, String second, byte[] secondData, String commands) throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 44 24] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources << /XObject << /A 5 0 R /B 6 0 R >>"
                + " /ExtGState << /Half << /ca .5 >> >> >> >>");
        int content = fixture.streamObject(4, "", PdfPageContentTest.ascii(commands));
        int a = fixture.streamObject(5, "/Type /XObject /Subtype /Image " + first, firstData);
        int b = fixture.streamObject(6, "/Type /XObject /Subtype /Image " + second, secondData);
        return PdfPageContentTest.complete(fixture, root, pages, page, content, a, b);
    }

    /** Makes an independent Flate stream using the Java standard API. / Java 표준 API로 독립 Flate 스트림을 만든다.
     * @param data uncompressed row data / 압축하지 않은 행 데이터
     * @return compressed bytes / 압축한 바이트
     * @throws IOException if compression fails / 압축에 실패했을 때
     */
    private static byte[] deflate(byte[] data) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DeflaterOutputStream out = new DeflaterOutputStream(buffer);
        try {
            out.write(data);
        } finally {
            out.close();
        }
        return buffer.toByteArray();
    }
}
