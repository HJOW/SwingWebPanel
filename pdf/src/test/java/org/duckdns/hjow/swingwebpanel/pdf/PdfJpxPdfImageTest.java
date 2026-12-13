package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises JPEG 2000 through normal PDF page image and stencil rendering. / 일반 PDF 쪽 이미지와 스텐실 그리기에서 JPEG 2000을 검사한다. */
public final class PdfJpxPdfImageTest {
    /** Packed or native layout of a reversible one-component test image. / 가역 한 성분 시험 이미지의 압축 또는 원래 배치. */
    private static final String GRAY = "ff52000c00000001000004040001ff5c00044040";
    /** Common dictionary text for the captured three-by-two image. / 보관한 3×2 이미지의 공통 사전 텍스트. */
    private static final String RGB = "/Width 3 /Height 2 /Filter /JPXDecode";

    /** Creates end-to-end PDF JPEG 2000 image tests. / PDF JPEG 2000 이미지의 종단 간 시험을 만든다. */
    public PdfJpxPdfImageTest() {
    }

    /** Renders container color or overrides it with the PDF image dictionary. / 컨테이너 색을 그리거나 PDF 이미지 사전으로 재정의한다.
     * @throws IOException if the fixture cannot be written or rendered / 시험 자료를 기록하거나 그리지 못할 때
     */
    public void testColourOverrideAndIgnoredSampleEntries() throws IOException {
        byte[] data = boxed(3, 2, 3, 7, 18, PdfJpxImageTest.rgbStream());
        String first = "/Width 3 /Height 2 /Filter [/FlateDecode /JPXDecode] /Decode [1 0] /BitsPerComponent 3";
        byte[] pdf = PdfImageTest.document(first, PdfFiltersTest.deflate(data), RGB + " /ColorSpace /DeviceRGB", data,
                "q 18 0 0 16 2 2 cm /A Do Q q 18 0 0 16 22 2 cm /B Do Q");
        BufferedImage image = PdfMeshTest.render(pdf, 1);
        PdfMeshTest.pixel(image, 5, 14, new Color(178, 0, 0), "embedded sYCC and ignored Decode/BitsPerComponent");
        PdfMeshTest.pixel(image, 25, 14, new Color(0, 128, 255), "PDF DeviceRGB overrides embedded sYCC");
        PdfMeshTest.pixel(image, 31, 14, new Color(101, 70, 170), "second top-row sample is placed correctly");
        PdfMeshTest.pixel(image, 37, 6, new Color(253, 1, 23), "last bottom-row sample is placed correctly");
    }

    /** Applies either a container palette or the PDF Indexed space to native values. / 원래 값에 컨테이너 팔레트 또는 PDF Indexed 색 공간을 적용한다.
     * @throws IOException if the fixture cannot be written or rendered / 시험 자료를 기록하거나 그리지 못할 때
     */
    public void testEmbeddedPaletteAndPdfIndexed() throws IOException {
        byte[] raw = PdfJpxImageTest.codestream(1, 1, new int[][] { { 7, 1, 1 } }, GRAY, "cfb40409");
        byte[] colors = PdfJpxMetadataTest.box("pclr", "0002030707070000001170ff");
        byte[] mapping = PdfJpxMetadataTest.box("cmap", "000001000000010100000102");
        byte[] embedded = boxed(1, 1, 1, 7, 16, raw, colors, mapping);
        String layout = "/Width 1 /Height 1 /Filter /JPXDecode";
        String indexed = " /ColorSpace [/Indexed /DeviceRGB 1 <00000032dc5a>]";
        byte[] pdf = PdfImageTest.document(layout, embedded, layout + indexed, raw,
                "q 12 0 0 12 2 2 cm /A Do Q q 12 0 0 12 22 2 cm /B Do Q");
        BufferedImage image = PdfMeshTest.render(pdf, 1);
        PdfMeshTest.pixel(image, 5, 5, new Color(17, 112, 255), "JP2 palette maps the native index to three colors");
        PdfMeshTest.pixel(image, 25, 5, new Color(50, 220, 90), "PDF Indexed receives the raw JPEG 2000 index");
    }

    /** Uses the one-bit JPX samples both for a solid stencil and a pattern clip. / 한 비트 JPX 샘플을 단색 스텐실과 패턴 자르기에 사용한다.
     * @throws IOException if the fixture cannot be written or rendered / 시험 자료를 기록하거나 그리지 못할 때
     */
    public void testJpxStencilWithSolidAndPatternPaint() throws IOException {
        byte[] raw = PdfJpxImageTest.codestream(2, 1, new int[][] { { 0, 1, 1 } }, GRAY, "00");
        byte[] stencil = boxed(2, 1, 1, 0, 17, raw);
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 32 20] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources"
                + " << /XObject << /A 5 0 R /B 7 0 R >> /Pattern << /P 6 0 R >> >> >>");
        String commands = "q 1 0 1 rg 10 0 0 10 2 2 cm /A Do Q q /Pattern cs /P scn 10 0 0 10 18 2 cm /A Do Q"
                + " q 0 0 1 rg 10 0 0 4 2 14 cm /B Do Q";
        int content = fixture.streamObject(4, "", PdfPageContentTest.ascii(commands));
        String dictionary = "/Type /XObject /Subtype /Image /Width 2 /Height 1 /ImageMask true /Filter /JPXDecode";
        int first = fixture.streamObject(5, dictionary + " /Decode [1 0] /BitsPerComponent 8", stencil);
        int pattern = fixture.streamObject(6, "/Type /Pattern /PatternType 1 /PaintType 1 /TilingType 2"
                + " /BBox [0 0 2 2] /XStep 2 /YStep 2 /Resources << >>", PdfPageContentTest.ascii("0 1 0 rg 0 0 2 2 re f"));
        int second = fixture.streamObject(7, dictionary, stencil);
        BufferedImage image = PdfMeshTest.render(PdfPageContentTest.complete(fixture, root, pages, page, content, first, pattern, second), 1);
        PdfMeshTest.pixel(image, 5, 5, Color.MAGENTA, "one-bit JPX with inverted Decode paints the current fill");
        PdfMeshTest.pixel(image, 21, 5, Color.GREEN, "JPEG 2000 stencil follows normal pattern clipping");
        PdfMeshTest.pixel(image, 5, 15, Color.WHITE, "default Decode leaves sample one transparent");
        PdfMeshTest.pixel(image, 17, 5, Color.WHITE, "pattern stencil respects the image bounds");
    }

    /** Rejects incompatible dimensions, number of channels and multibit stencils. / 맞지 않는 치수와 채널 수 및 여러 비트 스텐실을 거부한다.
     * @throws IOException if an invalid test fixture cannot be written / 잘못된 시험 자료를 기록하지 못할 때
     */
    public void testJpxImageDictionaryConflicts() throws IOException {
        byte[] raw = PdfJpxImageTest.rgbStream();
        reject("/Width 4 /Height 2 /Filter /JPXDecode", raw, "dimensions disagree");
        reject(RGB + " /ColorSpace /DeviceGray", raw, "channel count");
        reject(RGB + " /ImageMask true", raw, "single-bit channel");
    }

    /** Builds a JP2 box container with optional palette and channel declarations. / 선택 팔레트 및 채널 선언이 있는 JP2 상자 컨테이너를 만든다.
     * @param width image width / 이미지 너비
     * @param height image height / 이미지 높이
     * @param count coded component count / 부호화 성분 수
     * @param depth common SIZ depth field / 공통 SIZ 정밀도 필드
     * @param color enumerated JP2 color code / 열거 JP2 색 부호
     * @param raw complete raw codestream / 완전한 원시 코드스트림
     * @param extras supplemental header boxes / 추가 머리부 상자
     * @return JPEG 2000 container / JPEG 2000 컨테이너
     * @throws IOException if encoding the fixture fails / 시험 자료 인코딩에 실패할 때
     */
    static byte[] boxed(int width, int height, int count, int depth, int color, byte[] raw, byte[]... extras) throws IOException {
        byte[] header = PdfJpxContainerTest.header(width, height, count, depth, null);
        header[header.length - 1] = (byte) color;
        byte[] original = Arrays.copyOfRange(header, 8, header.length);
        byte[] body = PdfJpxPacketRoutingTest.join(original, PdfJpxPacketRoutingTest.join(extras));
        return PdfJpxContainerTest.container("jp2 ", "jp2 ", PdfJpxContainerTest.box("jp2h", body, 0),
                PdfJpxContainerTest.box("jp2c", raw, 0), new byte[0]);
    }

    /** Checks the diagnostic from an unsupported PDF image dictionary. / 지원할 수 없는 PDF 이미지 사전의 진단을 검사한다.
     * @param dictionary fields for the tested image / 시험 이미지의 사전 필드
     * @param data native JPEG 2000 input / 원래 JPEG 2000 입력
     * @param diagnostic expected error fragment / 기대 오류 일부
     * @throws IOException when the test fixture cannot be built / 시험 자료를 만들 수 없을 때
     */
    private static void reject(String dictionary, byte[] data, String diagnostic) throws IOException {
        try {
            PdfMeshTest.render(PdfImageTest.document(dictionary, data, RGB, data, "/A Do"), 1);
            Check.fail("Accepted invalid PDF JPEG 2000 image dictionary");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), diagnostic, "PDF JPEG 2000 diagnostic");
        }
    }
}
