package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.security.MessageDigest;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks the PDF XObject pipeline for JBIG2 images and shared global streams. / JBIG2 이미지와 공유 전역 스트림의 PDF XObject 경로를 확인한다. */
public final class PdfJbig2FilterTest {
    /** Split image stream from ISO 32000-1 §7.4.7, example 1. / ISO 32000-1 §7.4.7 예제 1의 분리 이미지 스트림. */
    static final String EXAMPLE_IMAGE = "000000013000010000001300000034000000420000000000000000400000"
            + "00000002062000010000001e000000340000004200000000000000000200100000000231db51ce51ffac";
    /** Separate global stream from the same example. / 같은 예제에서 분리한 전역 스트림. */
    static final String EXAMPLE_GLOBAL = "0000000000010000000032000003fffdff02fefefe000000"
            + "01000000012ae225aea9a5a538b4d9999c5c8e56ef0f8727f2b53d4e37ef795cc5506dffac";
    /** Example width in samples. / 예제의 샘플 너비. */
    static final int WIDTH = 52;
    /** Example height in rows. / 예제의 행 높이. */
    static final int HEIGHT = 66;

    /** Creates the PDF filter integration tests. / PDF 필터 통합 시험을 만든다. */
    public PdfJbig2FilterTest() {
    }

    /** Checks two image XObjects with shared globals, different byte filters and opposite stencil polarity. / 전역을 공유하고 바이트 필터와 스텐실 극성이 다른 이미지 XObject 두 개를 확인한다.
     * @throws Exception on decode, fixture or digest errors / 디코딩·시험 자료 또는 해시 오류 시
     */
    public void testIsoExampleSharedByAnImageAndInvertedStencil() throws Exception {
        PdfFile file = PdfFile.open(document());
        try {
            PdfPageRenderer renderer = new PdfPageRenderer(file);
            BufferedImage gray = renderer.render(0, 6);
            BufferedImage stencil = renderer.render(1, 6);
            byte[] packed = new byte[7 * HEIGHT];
            int black = 0;
            // 샘플 중앙에서 일반 이미지와 다음 쪽의 스텐실 색을 서로 비교한다.
            for (int y = 0; y < HEIGHT; y++) {
                // 6배 확대했으므로 원래 셀 내부의 화소를 읽는다.
                for (int x = 0; x < WIDTH; x++) {
                    int pixel = gray.getRGB(x * 6 + 2, y * 6 + 2);
                    Check.isTrue(pixel == 0xff000000 || pixel == 0xffffffff, "gray sample is bilevel");
                    int expectedColor = pixel == 0xff000000 ? 0xffffff00 : 0xff0000ff;
                    Check.equal(expectedColor, stencil.getRGB(x * 6 + 2, y * 6 + 2), "inverted stencil at " + x + "," + y);
                    if (pixel == 0xffffffff) {
                        packed[y * 7 + x / 8] |= 1 << (7 - x % 8);
                    } else {
                        black++;
                    }
                }
                packed[y * 7 + 6] |= 15;
            }
            Check.isTrue(black > 0 && black < WIDTH * HEIGHT, "the external dictionary provides visible symbols");
            verifyExample(packed);
        } finally {
            file.close();
        }
    }

    /** Rejects invalid XObject placement, dimensions and global stream references. / 잘못된 XObject 배치·치수와 전역 스트림 참조를 거부한다.
     * @throws IOException on unexpected fixture errors / 예상 밖 시험 자료 오류 시
     */
    public void testJbig2ImageFilterErrorsAndWorkBudgets() throws IOException {
        byte[] example = PdfJpxTileSamplesTest.hex(EXAMPLE_IMAGE);
        reject("/Filter [/JBIG2Decode /ASCIIHexDecode]", example, "last image filter");
        reject("/Filter /JBIG2Decode /DecodeParms << /JBIG2Globals 5 0 R >>", example, "JBIG2Globals stream reference");
        reject("/Filter /JBIG2Decode /DecodeParms << /JBIG2Globals 3 0 R >>", example, "must refer to a stream");
        reject("/Filter /JBIG2Decode", example, "segment reference");
        reject("/Filter /JBIG2Decode", PdfJbig2SegmentTest.segment(1, 48, 1, PdfJbig2PageTest.pageInformation(1, 1, 0, 0), 1),
                "page dimensions");
        byte[] information = PdfJbig2SegmentTest.segment(1, 48, 1, PdfJbig2PageTest.pageInformation(WIDTH, HEIGHT, 0, 0), 1);
        byte[] oversized = PdfJbig2SegmentTest.segment(2, 39, 1, PdfJpxPacketRoutingTest.join(
                PdfJbig2PageTest.regionInformation(16384, 4096, 0, 0, 0), new byte[] {1}), 1);
        reject("/Filter /JBIG2Decode", PdfJpxPacketRoutingTest.join(information, oversized), "image sample budget");
        PdfContent budget = new PdfContent(null);
        PdfJbig2Work image = new PdfJbig2Work(budget, 0);
        // 다른 디코딩이 소비한 양을 포함하여 쪽 공용 작업 제한을 적용한다.
        budget.chargeImage(96L * 1024 * 1024 - 10, 0);
        try {
            PdfJbig2.decode(information, null, WIDTH, HEIGHT, image);
            Check.fail("Accepted a JBIG2 image after consuming almost all page work");
        } catch (PdfException error) {
            Check.equal(PdfException.Kind.LIMIT_EXCEEDED, error.getKind(), "shared page image budget");
            Check.contains(error.getMessage(), "page work budget", "JBIG2 shared page diagnostic");
        }
    }

    /** Rejects JBIG2 when used in a page's inline image or as a generic byte filter. / 쪽의 인라인 이미지 또는 일반 바이트 필터에서 쓰는 JBIG2를 거부한다.
     * @throws IOException on unexpected fixture errors / 예상 밖 시험 자료 오류 시
     */
    public void testJbig2RequiresAnXObject() throws IOException {
        try {
            PdfFilters.decode(PdfJpxTileSamplesTest.hex(EXAMPLE_IMAGE), PdfFiltersTest.object("/JBIG2Decode"), null, 512);
            Check.fail("Accepted JBIG2 as an untyped byte filter");
        } catch (PdfException error) {
            Check.equal(PdfException.Kind.UNSUPPORTED_FEATURE, error.getKind(), "generic JBIG2 filter diagnostic");
        }
        byte[] commands = PdfPageContentTest.ascii("BI /W 1 /H 1 /BPC 1 /CS /G /F /JBIG2Decode ID X EI");
        try {
            PdfMeshTest.render(PdfInlineImageTest.document(commands), 1);
            Check.fail("Accepted a JBIG2 inline image");
        } catch (PdfException error) {
            Check.equal(PdfException.Kind.UNSUPPORTED_FEATURE, error.getKind(), "inline JBIG2 filter diagnostic");
            Check.contains(error.getMessage(), "JBIG2Decode", "inline image names its invalid filter");
        }
    }

    /** Checks the nonvisual global and page profile lists and their extension handling. / 화면과 무관한 전역 및 쪽 프로필 목록과 확장 처리를 확인한다.
     * @throws IOException on unexpected decode errors / 예상 밖 디코딩 오류 시
     */
    public void testJbig2ProfileAndExtensionMetadata() throws IOException {
        byte[] global = PdfJbig2TextTest.segment(0, 52, 0, "000000020000000100000002");
        byte[] page = PdfJbig2SegmentTest.segment(1, 48, 1, PdfJbig2PageTest.pageInformation(1, 1, 0, 0), 1);
        byte[] profiles = PdfJbig2TextTest.segment(2, 52, 1, "00000003ffffffff0000000200000001");
        byte[] optional = PdfJbig2TextTest.segment(3, 62, 1, "200000004100420000", 1);
        byte[] result = PdfJbig2.decode(PdfJpxPacketRoutingTest.join(page, profiles, optional), global, 1, 1);
        Check.equal(255, result[0] & 255, "profile and comment do not change the page color");
        rejectMetadata(page, profiles, null, PdfException.Kind.INVALID_FORMAT, "profile segment placement");
        rejectMetadata(page, PdfJbig2TextTest.segment(2, 52, 1, "0000000100000002"), global,
                PdfException.Kind.INVALID_FORMAT, "omits a global profile");
        rejectMetadata(page, PdfJbig2TextTest.segment(2, 52, 1, "00000002"), global,
                PdfException.Kind.INVALID_FORMAT, "profile count");
        rejectMetadata(page, PdfJbig2TextTest.segment(2, 62, 1, "a0000004"), global,
                PdfException.Kind.UNSUPPORTED_FEATURE, "required PDF JBIG2 extension");
    }

    /** Checks the failure of a PDF image invoked by a Do operator. / Do 연산자로 호출한 PDF 이미지의 실패를 확인한다.
     * @param properties additional image dictionary entries / 추가 이미지 사전 항목
     * @param stream encoded image bytes / 부호화 이미지 바이트
     * @param diagnostic expected diagnostic fragment / 기대 진단 메시지 조각
     * @throws IOException on unexpected fixture errors / 예상 밖 시험 자료 오류 시
     */
    private static void reject(String properties, byte[] stream, String diagnostic) throws IOException {
        byte[] pdf = PdfImageTest.document("/Width 52 /Height 66 /ColorSpace /DeviceGray /BitsPerComponent 1 " + properties, stream,
                "/Width 1 /Height 1 /ColorSpace /DeviceGray /BitsPerComponent 1", new byte[] {0}, "q 10 0 0 10 0 0 cm /A Do Q");
        try {
            PdfMeshTest.render(pdf, 1);
            Check.fail("Accepted malformed JBIG2 XObject");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), diagnostic, "JBIG2 XObject diagnostic");
        }
    }

    /** Checks a malformed or unsupported metadata segment between valid page boundaries. / 유효한 쪽 경계 사이에서 형식 오류 또는 미지원 메타데이터 세그먼트를 확인한다.
     * @param page encoded page header / 부호화 쪽 머리부
     * @param metadata encoded profile or extension segment / 부호화한 프로필 또는 확장 세그먼트
     * @param globals optional profile declaration / 선택 전역 프로필 선언
     * @param kind expected exception kind / 기대 예외 종류
     * @param diagnostic expected message fragment / 기대 메시지 조각
     * @throws IOException on unexpected fixture errors / 예상 밖 시험 자료 오류 시
     */
    private static void rejectMetadata(byte[] page, byte[] metadata, byte[] globals, PdfException.Kind kind, String diagnostic)
            throws IOException {
        try {
            PdfJbig2.decode(PdfJpxPacketRoutingTest.join(page, metadata), globals, 1, 1);
            Check.fail("Accepted malformed JBIG2 profile or extension");
        } catch (PdfException error) {
            Check.equal(kind, error.getKind(), "JBIG2 metadata diagnostic kind");
            Check.contains(error.getMessage(), diagnostic, "JBIG2 metadata diagnostic");
        }
    }

    /** Builds two pages that share the published JBIG2 global stream. / 발행한 JBIG2 전역 스트림을 공유하는 두 쪽을 만든다.
     * @return PDF fixture bytes / PDF 시험 자료 바이트
     * @throws IOException on fixture encoding errors / 시험 자료 인코딩 오류 시
     */
    static byte[] document() throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 2 /Kids [3 0 R 7 0 R] /MediaBox [0 0 52 66] >>");
        int first = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources << /XObject << /Im 5 0 R >> >> >>");
        int firstContents = fixture.streamObject(4, "", PdfPageContentTest.ascii("q 52 0 0 66 0 0 cm /Im Do Q"));
        String layout = "/Type /XObject /Subtype /Image /Width 52 /Height 66 /BitsPerComponent 1 ";
        int image = fixture.streamObject(5, layout + "/ColorSpace /DeviceGray /Filter [/ASCIIHexDecode /JBIG2Decode] /DecodeParms [null 10 0 R]",
                PdfPageContentTest.ascii(EXAMPLE_IMAGE + ">"));
        int globals = fixture.streamObject(6, "/Filter /ASCIIHexDecode", PdfPageContentTest.ascii(EXAMPLE_GLOBAL + ">"));
        int second = fixture.object(7, 0, "<< /Type /Page /Parent 2 0 R /Contents 8 0 R /Resources << /XObject << /Im 9 0 R >> >> >>");
        int secondContents = fixture.streamObject(8, "", PdfPageContentTest.ascii("1 1 0 rg 0 0 52 66 re f 0 0 1 rg q 52 0 0 66 0 0 cm /Im Do Q"));
        int stencil = fixture.streamObject(9, layout + "/ImageMask true /Decode [1 0] /Filter [/Crypt /FlateDecode /JBIG2Decode]"
                + " /DecodeParms [<< /Name /Identity >> null << /JBIG2Globals 6 0 R >>]", PdfFiltersTest.deflate(PdfJpxTileSamplesTest.hex(EXAMPLE_IMAGE)));
        int parameters = fixture.object(10, 0, "<< /JBIG2Globals 6 0 R >>");
        return PdfPageContentTest.complete(fixture, root, pages, first, firstContents, image, globals, second, secondContents, stencil, parameters);
    }

    /** Checks the published example against the independent Poppler renderer's sampled bitmap. / 발행 예제를 독립 Poppler 렌더러에서 샘플링한 비트맵과 비교한다.
     * @param packed high-bit-first PDF samples with white padding / 상위 비트 우선 PDF 샘플과 흰색 채움
     * @throws Exception on digest errors / 해시 오류 시
     */
    static void verifyExample(byte[] packed) throws Exception {
        byte[] expected = PdfJpxTileSamplesTest.hex("9d8dc6f2e3cd167335079f50a3dff18298ab35a6bcad2770d82e79b1a2209796");
        byte[] observed = MessageDigest.getInstance("SHA-256").digest(packed);
        // 해시를 대조하여 모든 행의 샘플과 행 끝의 무효 채움 비트를 확인한다.
        for (int i = 0; i < expected.length; i++) {
            Check.equal(expected[i], observed[i], "ISO JBIG2 bitmap hash byte " + i);
        }
    }
}
