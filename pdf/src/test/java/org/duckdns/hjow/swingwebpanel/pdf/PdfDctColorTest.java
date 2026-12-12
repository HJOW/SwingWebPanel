package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.awt.image.DataBuffer;
import java.awt.image.Raster;
import java.awt.image.WritableRaster;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks PDF DCT colour components, APP14 overrides and Decode polarity. / PDF DCT 색 성분, APP14 우선과 Decode 극성을 확인한다. */
public final class PdfDctColorTest {
    /** Common filter and sample declaration for test JPEGs. / 시험 JPEG의 공용 필터와 샘플 선언. */
    private static final String DCT = "/Filter /DCTDecode /Width 8 /Height 8 /BitsPerComponent 8";
    /** Optional inversion used for Adobe-inverted four-channel samples. / Adobe 반전 4채널 샘플에 사용하는 선택 역변환. */
    private static final String INVERSION = " /Decode [1 0 1 0 1 0 1 0]";

    /** Creates the DCT colour tests. / DCT 색 시험을 만든다. */
    public PdfDctColorTest() {
    }

    /** Checks RGB the default way, with an explicit override and with a higher-priority Adobe marker. / 기본 방식, 명시 설정과 우선 Adobe 표식의 RGB 해석을 확인한다.
     * @throws IOException on JPEG or PDF rendering failure / JPEG 또는 PDF 그리기 실패 시
     */
    public void testRgbColorTransformAndAdobePriority() throws IOException {
        byte[] jpeg = rawJpeg(new int[] { 63, 125, 180 });
        String rgb = DCT + " /ColorSpace /DeviceRGB";
        Color raw = new Color(63, 125, 180);
        Color converted = new Color(136, 27, 58);
        near(rgb, jpeg, converted, "three components default to YCC conversion");
        near(rgb + " /DecodeParms << /ColorTransform 0 >>", jpeg, raw, "explicit zero leaves encoded channels unchanged");
        near(rgb + " /DecodeParms << /ColorTransform 1 >>", adobe(jpeg, 0), raw, "Adobe zero overrides conflicting filter value");
        near(rgb + " /DecodeParms << /ColorTransform 0 >>", adobe(jpeg, 1), converted, "Adobe one overrides conflicting filter value");
        try {
            PdfDctTest.render(rgb + " /DecodeParms << /ColorTransform -1 >>", jpeg);
            Check.fail("Accepted invalid ColorTransform");
        } catch (PdfException error) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, error.getKind(), "invalid DCT color transform category");
            Check.contains(error.getMessage(), "ColorTransform", "invalid DCT transform diagnostic");
        }
    }

    /** Checks ordinary CMYK, explicitly inverted CMYK and YCCK with and without APP14. / 일반 CMYK, 명시 반전 CMYK와 APP14 사용 여부에 따른 YCCK를 확인한다.
     * @throws IOException on JPEG or PDF rendering failure / JPEG 또는 PDF 그리기 실패 시
     */
    public void testCmykAndYcckFollowPdfDecodePolarity() throws IOException {
        String cmyk = DCT + " /ColorSpace /DeviceCMYK";
        near(cmyk, rawJpeg(new int[] { 100, 90, 160, 50 }), new Color(105, 115, 45), "default four-channel transform leaves CMYK intact");
        byte[] inverted = adobe(rawJpeg(new int[] { 200, 160, 140, 235 }), 0);
        near(cmyk + INVERSION, inverted, new Color(180, 140, 120), "Decode converts Adobe-inverted components into inks");
        byte[] rawYcck = rawJpeg(new int[] { 100, 128, 128, 220 });
        byte[] tagged = adobe(rawYcck, 2);
        Color expected = new Color(120, 120, 120);
        near(cmyk + INVERSION + " /DecodeParms << /ColorTransform 1 >>", rawYcck, expected, "explicit transform expands untagged YCCK");
        near(cmyk + INVERSION + " /DecodeParms << /ColorTransform 0 >>", tagged, expected, "APP14 YCCK overrides zero and preserves K");
    }

    /** Checks the two original DCT channels in a DeviceN image. / DeviceN 이미지에서 DCT 원본 채널 두 개를 확인한다.
     * @throws IOException on JPEG or PDF rendering failure / JPEG 또는 PDF 그리기 실패 시
     */
    public void testTwoComponentDctToDeviceN() throws IOException {
        byte[] jpeg = rawJpeg(new int[] { 96, 181 });
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 20 14] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources << /XObject << /A 5 0 R >> >> >>");
        int contents = fixture.streamObject(4, "", PdfPageContentTest.ascii("q 16 0 0 12 2 1 cm /A Do Q"));
        int dct = fixture.streamObject(5, "/Subtype /Image " + DCT + " /ColorSpace [/DeviceN [/One /Two] /DeviceRGB 6 0 R]"
                + " /DecodeParms << /ColorTransform 1 >>", jpeg);
        int function = fixture.streamObject(6, "/FunctionType 4 /Domain [0 1 0 1] /Range [0 1 0 1 0 1]",
                PdfPageContentTest.ascii("{ 0 }"));
        BufferedImage image = PdfMeshTest.render(PdfPageContentTest.complete(fixture, root, pages, page, contents, dct, function), 1);
        PdfDctTest.near(image, 6, 5, new Color(96, 181, 0), "two DCT samples are emitted unchanged to the tint transform");
    }

    /** Creates a stable JPEG sample array without an Adobe transform declaration. / Adobe 변환 선언 없는 안정적인 JPEG 샘플 배열을 만든다.
     * @param values original channel sample values / 원본 채널 샘플 값
     * @return JPEG bytes without APP14 / APP14가 없는 JPEG 바이트
     * @throws IOException when encoding fails / 인코딩에 실패했을 때
     */
    private static byte[] rawJpeg(int[] values) throws IOException {
        WritableRaster samples = Raster.createInterleavedRaster(DataBuffer.TYPE_BYTE, 8, 8, values.length, null);
        // JPEG 양자화 오차를 줄이도록 프레임의 각 행과 열에 같은 성분을 쓴다.
        for (int y = 0; y < 8; y++) {
            // 한 행 안의 픽셀도 같은 성분을 사용한다.
            for (int x = 0; x < 8; x++) {
                samples.setPixel(x, y, values);
            }
        }
        byte[] encoded = PdfDctTest.jpeg(null, samples, false);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        output.write(encoded, 0, 2);
        int position = 2;
        // JPEG 기록기가 자동으로 추가한 APP14 표식이 있으면 프레임 데이터 전에 빼낸다.
        while ((encoded[position + 1] & 255) != 0xDA) {
            int end = position + 2 + (encoded[position + 2] & 255) * 256 + (encoded[position + 3] & 255);
            if ((encoded[position + 1] & 255) != 0xEE) {
                output.write(encoded, position, end - position);
            }
            position = end;
        }
        output.write(encoded, position, encoded.length - position);
        return output.toByteArray();
    }

    /** Inserts an APP14 marker with a selected transform code. / 선택 변환 코드가 든 APP14 표식을 삽입한다.
     * @param jpeg original JPEG bytes / 원본 JPEG 바이트
     * @param transform APP14 transformation number / APP14 변환 번호
     * @return JPEG bytes with APP14 / APP14가 있는 JPEG 바이트
     * @throws IOException if fixture creation fails / 시험 자료를 만들지 못했을 때
     */
    private static byte[] adobe(byte[] jpeg, int transform) throws IOException {
        byte[] marker = { 'A', 'd', 'o', 'b', 'e', 0, 100, 0, 0, 0, 0, (byte) transform };
        return PdfDctTest.insert(jpeg, 0xEE, marker);
    }

    /** Creates reference fixtures exercising the APP14 YCCK or default RGB conversion. / APP14 YCCK 또는 기본 RGB 변환을 사용하는 비교 시험 문서를 만든다.
     * @param rgb whether to build the RGB fixture / RGB 시험 문서 생성 여부
     * @return complete PDF bytes / 완성한 PDF 바이트
     * @throws IOException if fixture creation fails / 시험 문서를 만들지 못했을 때
     */
    static byte[] fixture(boolean rgb) throws IOException {
        if (rgb) {
            return PdfDctTest.document(DCT + " /ColorSpace /DeviceRGB", rawJpeg(new int[] { 63, 125, 180 }));
        }
        return PdfDctTest.document(DCT + " /ColorSpace /DeviceCMYK" + INVERSION, adobe(rawJpeg(new int[] { 100, 128, 128, 220 }), 2));
    }

    /** Compares a flat PDF DCT image to its expected display colour. / 단색 PDF DCT 이미지의 표시 색을 기대 색과 대조한다.
     * @param dictionary image and filter dictionaries / 이미지와 필터 사전
     * @param data encoded JPEG bytes / 인코딩 JPEG 바이트
     * @param expected expected display colour / 기대 표시 색
     * @param detail diagnostic context / 진단 문맥
     * @throws IOException when rendering fails / 그리기에 실패했을 때
     */
    private static void near(String dictionary, byte[] data, Color expected, String detail) throws IOException {
        PdfDctTest.near(PdfDctTest.render(dictionary, data), 8, 7, expected, detail);
    }
}
