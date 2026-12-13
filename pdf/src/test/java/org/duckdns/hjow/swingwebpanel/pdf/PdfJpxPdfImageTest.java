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
    /** One-pixel native image dictionary fields. / 원래 화소 하나의 이미지 사전 필드. */
    private static final String ONE = "/Width 1 /Height 1 /Filter /JPXDecode";
    /** Places two images over a solid blue backdrop. / 파란 배경 위에 이미지 두 개를 놓는다. */
    private static final String BLUE_PAIR = "0 0 1 rg 0 0 40 20 re f q 12 0 0 12 2 2 cm /A Do Q q 12 0 0 12 22 2 cm /B Do Q";
    /** Places an image over a solid blue backdrop. / 파란 배경 위에 이미지 하나를 놓는다. */
    private static final String BLUE_SINGLE = "0 0 1 rg 0 0 40 20 re f q 12 0 0 12 2 2 cm /A Do Q";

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
        reject(RGB + " /SMaskInData 5", raw, "Invalid PDF JPEG 2000 SMaskInData");
        reject(RGB + " /SMaskInData 1", raw, "Missing PDF JPEG 2000 opacity channel");
    }

    /** Reads straight or premultiplied opacity and applies the PDF precedence rules. / 직선 또는 사전 곱셈 불투명도를 읽고 PDF 우선순위 규칙을 적용한다.
     * @throws IOException if the fixture cannot be written or rendered / 시험 자료를 기록하거나 그리지 못할 때
     */
    public void testEmbeddedSoftMaskModes() throws IOException {
        byte[] raw = PdfJpxImageTest.codestream(1, 1, new int[][] { { 7, 1, 1 }, { 7, 1, 1 } }, GRAY, "0000");
        byte[] straight = boxed(1, 1, 2, 7, 17, raw, PdfJpxMetadataTest.box("cdef", "0002000000000001000100010000"));
        BufferedImage pair = PdfMeshTest.render(PdfImageTest.document(ONE + " /SMaskInData 0", straight,
                ONE + " /SMaskInData 1 /Mask [0 255] /SMask 400 0 R", straight, BLUE_PAIR), 1);
        PdfMeshTest.pixel(pair, 5, 5, new Color(128, 128, 128), "mode zero ignores the opacity channel");
        PdfMeshTest.pixel(pair, 25, 5, new Color(64, 64, 191), "mode one draws straight opacity and overrides the dictionary masks");
        byte[] premultiplied = boxed(1, 1, 2, 7, 17, raw, PdfJpxMetadataTest.box("cdef", "0002000000000001000100020000"));
        pair = PdfMeshTest.render(PdfImageTest.document(ONE + " /SMaskInData 2", premultiplied,
                ONE + " /SMaskInData 2", straight, BLUE_PAIR), 1);
        PdfMeshTest.pixel(pair, 5, 5, new Color(128, 128, 255), "mode two restores the straight sample before blending");
        PdfMeshTest.pixel(pair, 25, 5, new Color(128, 128, 255), "mode two specifies preblending even with a straight opacity channel field");
    }

    /** Restores signed premultiplied samples around native zero and skips invisible colors. / 부호 있는 사전 곱셈 샘플을 원래 0 기준으로 복원하고 보이지 않는 색을 건너뛴다.
     * @throws IOException if the fixture cannot be written or rendered / 시험 자료를 기록하거나 그리지 못할 때
     */
    public void testSignedAndZeroEmbeddedOpacity() throws IOException {
        byte[] index = PdfJpxImageTest.codestream(1, 1, new int[][] { { 7, 1, 1 } }, GRAY, "00");
        byte[] map = PdfJpxMetadataTest.box("cmap", "0000010000000101");
        byte[] definitions = PdfJpxMetadataTest.box("cdef", "0002000000000001000100020000");
        byte[] signed = boxed(1, 1, 1, 7, 17, index, PdfJpxMetadataTest.box("pclr", "0001028707bf80"), map, definitions);
        byte[] empty = boxed(1, 1, 1, 7, 17, index, PdfJpxMetadataTest.box("pclr", "0001028707c000"), map, definitions);
        BufferedImage image = PdfMeshTest.render(PdfImageTest.document(ONE + " /SMaskInData 1", signed,
                ONE + " /SMaskInData 2", empty, BLUE_PAIR), 1);
        PdfMeshTest.pixel(image, 5, 5, new Color(0, 0, 127), "a signed stored color is divided before sign bias");
        PdfMeshTest.pixel(image, 25, 5, Color.BLUE, "zero alpha makes a premultiplied sample fully transparent");
    }

    /** Restores associated color values after mapped palette lookups. / 매핑한 팔레트 조회 뒤 사전 곱셈 색 값을 복원한다.
     * @throws IOException if the fixture cannot be written or rendered / 시험 자료를 기록하거나 그리지 못할 때
     */
    public void testEmbeddedOpacityWithIndexedColors() throws IOException {
        byte[] index = PdfJpxImageTest.codestream(1, 1, new int[][] { { 7, 1, 1 } }, GRAY, "00");
        byte[] straight = PdfJpxMetadataTest.box("cdef", "0004000000000001000100000002000200000003000300010000");
        byte[] mapped = boxed(1, 1, 1, 7, 16, index,
                PdfJpxMetadataTest.box("pclr", "0001040707070710400080"),
                PdfJpxMetadataTest.box("cmap", "00000100000001010000010200000103"), straight);
        byte[] direct = PdfJpxImageTest.codestream(1, 1, new int[][] { { 7, 1, 1 }, { 7, 1, 1 } }, GRAY, "0000");
        byte[] pdfIndexed = boxed(1, 1, 2, 7, 17, direct,
                PdfJpxMetadataTest.box("cdef", "0002000000000001000100020000"));
        String indexed = " /ColorSpace [/Indexed /DeviceRGB 1 <000000104000>]";
        BufferedImage pair = PdfMeshTest.render(PdfImageTest.document(ONE + " /SMaskInData 2", mapped,
                ONE + indexed + " /SMaskInData 2", pdfIndexed, BLUE_PAIR), 1);
        PdfMeshTest.pixel(pair, 5, 5, new Color(16, 64, 127), "JP2 mapped palette color samples are unassociated");
        PdfMeshTest.pixel(pair, 25, 5, new Color(16, 64, 127), "PDF palette colors are unassociated after indexing");
    }

    /** Applies native JPX and PDF dictionary key tuples against encoded integers. / 원래 JPX 및 PDF 사전 색 키 조합을 인코딩 정수에 적용한다.
     * @throws IOException if the fixture cannot be written or rendered / 시험 자료를 기록하거나 그리지 못할 때
     */
    public void testColorKeysKeepNativePrecision() throws IOException {
        byte[] rgb = PdfJpxImageTest.rgbStream();
        byte[] layer = PdfJpxContainerTest.box("jplh", PdfJpxMetadataTest.box("opct", "02030080ff"), 0);
        byte[] jp2Header = PdfJpxContainerTest.header(3, 2, 3, 7, null);
        byte[] jpx = PdfJpxContainerTest.container("jpx ", "jpxb", jp2Header, PdfJpxContainerTest.box("jp2c", rgb, 0), layer);
        String keyed = RGB + " /Mask [0 0 128 130 253 255] /Decode [1 0 1 0 1 0]";
        String commands = "0 0 1 rg 0 0 40 20 re f q 18 0 0 16 2 2 cm /A Do Q q 18 0 0 16 22 2 cm /B Do Q";
        BufferedImage pair = PdfMeshTest.render(PdfImageTest.document(RGB, jpx, keyed, rgb, commands), 1);
        PdfMeshTest.pixel(pair, 5, 14, Color.BLUE, "intrinsic JPX chroma key with no SMaskInData");
        PdfMeshTest.pixel(pair, 11, 14, new Color(101, 70, 170), "nonmatching JPX color remains visible");
        PdfMeshTest.pixel(pair, 25, 14, Color.BLUE, "inclusive PDF key checks every original component");
        PdfMeshTest.pixel(pair, 31, 14, new Color(101, 70, 170), "PDF key leaves other native values unchanged");

        byte[] precision = PdfJpxImageTest.codestream(1, 1, new int[][] { { 37, 1, 1 } }, GRAY, "00");
        pair = PdfMeshTest.render(PdfImageTest.document(ONE + " /Mask [137438953472 137438953472]", precision,
                ONE + " /Mask [137438953471 137438953471]", precision, BLUE_PAIR), 1);
        PdfMeshTest.pixel(pair, 5, 5, Color.BLUE, "38-bit midpoint matches an integer key above signed-int range");
        PdfMeshTest.pixel(pair, 25, 5, new Color(128, 128, 128), "a one-sample 38-bit key difference stays visible");
        byte[] signed = PdfJpxImageTest.codestream(1, 1, new int[][] { { 0x87, 1, 1 } }, GRAY, "df800807");
        pair = PdfMeshTest.render(PdfImageTest.document(ONE + " /Mask [-128 -128]", signed,
                ONE + " /Mask [-127 -127]", signed, BLUE_PAIR), 1);
        PdfMeshTest.pixel(pair, 5, 5, Color.BLUE, "negative sample matches a signed JPEG 2000 key");
        PdfMeshTest.pixel(pair, 25, 5, Color.BLACK, "unmatched signed minimum maps to black");
    }

    /** Mixes ordinary PDF samples, native JPX masks and native JPX base colors. / 일반 PDF 샘플, 원래 JPX 마스크와 원래 JPX 원본 색을 조합한다.
     * @throws IOException if the fixture cannot be written or rendered / 시험 자료를 기록하거나 그리지 못할 때
     */
    public void testExternalMasksAcrossSampleLayouts() throws IOException {
        byte[] half = PdfJpxImageTest.codestream(1, 1, new int[][] { { 7, 1, 1 } }, GRAY, "00");
        String gray = "/Width 1 /Height 1 /BitsPerComponent 8 /ColorSpace /DeviceGray";
        byte[] packed = { (byte) 128 };
        BufferedImage image = PdfMeshTest.render(PdfImageMaskTest.document(ONE + " /SMask 6 0 R /Mask [0 255]", half,
                gray + " /Matte [0]", packed, BLUE_SINGLE), 1);
        PdfMeshTest.pixel(image, 5, 5, new Color(128, 128, 255), "ordinary alpha and Matte restore a JPX base color");
        image = PdfMeshTest.render(PdfImageMaskTest.document(gray + " /SMask 6 0 R", packed,
                ONE + " /Matte [0] /Decode [1 1]", half, BLUE_SINGLE), 1);
        PdfMeshTest.pixel(image, 5, 5, new Color(128, 128, 255), "native alpha restores an ordinary base color at original precision");
        byte[] one = PdfJpxImageTest.codestream(1, 1, new int[][] { { 0, 1, 1 } }, GRAY, "00");
        image = PdfMeshTest.render(PdfImageMaskTest.document(gray + " /Mask 6 0 R", packed,
                ONE + " /ImageMask true /Decode [1 0]", one, BLUE_SINGLE), 1);
        PdfMeshTest.pixel(image, 5, 5, new Color(128, 128, 128), "ordinary base uses a native stencil mask");
        image = PdfMeshTest.render(PdfImageMaskTest.document(ONE + " /Mask 6 0 R", half,
                "/Width 2 /Height 1 /ImageMask true", new byte[] { 0x40 }, BLUE_SINGLE), 1);
        PdfMeshTest.pixel(image, 5, 5, new Color(128, 128, 128), "JPX base color follows an ordinary mask's left sample");
        PdfMeshTest.pixel(image, 11, 5, Color.BLUE, "JPX base color follows a separate-resolution mask's right sample");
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
