package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks integrated PDF transparency documents and shared drawing limits. / PDF 투명도 통합 문서와 공유 그리기 한도를 확인한다. */
public final class PdfTransparencyIntegrationTest {
    /** Creates transparency integration checks. / 투명도 통합 시험을 만든다. */
    public PdfTransparencyIntegrationTest() {
    }

    /** Checks representative pixels against independent blend and opacity expectations. / 대표 화소를 독립 혼합 및 불투명도 기대값과 비교한다.
     * @throws IOException on fixture or render errors / 시험 자료 또는 렌더링 오류 시
     */
    public void testFilteredImagePatternAndVectorInMaskedGroup() throws IOException {
        BufferedImage image = PdfMeshTest.render(document(false), 1);
        near(image, 2, 5, new Color(204, 204, 204), "original backdrop");
        near(image, 8, 5, new Color(204, 122, 122), "filtered vector behind the outer group mask");
        near(image, 15, 5, new Color(163, 122, 163), "image soft mask over the red path");
        near(image, 21, 5, new Color(122, 163, 163), "image soft mask over a filtered pattern cell");
        near(image, 23, 5, new Color(163, 163, 204), "image through a gap in the pattern");
        near(image, 32, 5, new Color(122, 204, 122), "filtered pattern cell remains green");
        near(image, 48, 5, new Color(163, 163, 204), "group mask and image mask multiply");
        near(image, 53, 5, new Color(204, 204, 204), "zero group mask outside its painted area");
    }

    /** Rejects a cyclic mask form and verifies accounting after a rejected allocation. / 순환 마스크 폼을 거부하고 거부한 할당 뒤의 한도 계산을 확인한다.
     * @throws IOException on fixture or accounting errors / 시험 자료 또는 한도 계산 오류 시
     */
    public void testMaskCycleAndSharedMemoryAndWorkLimits() throws IOException {
        try {
            PdfMeshTest.render(document(true), 1);
            Check.fail("accepted a cyclic soft-mask form");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), "Cyclic PDF Form XObject", "cyclic soft-mask diagnostic");
        }
        PdfFile file = PdfFile.open(document(false));
        try {
            PdfContent content = new PdfContent(file);
            long limit = Math.min(32L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 4);
            content.beginLayer(limit / 2, 0);
            try {
                content.beginLayer(limit / 2 + 1, 0);
                Check.fail("accepted a layer beyond the shared memory budget");
            } catch (PdfException e) {
                Check.contains(e.getMessage(), "transparency layers", "layer memory diagnostic");
            }
            content.endLayer(limit / 2);
            content.beginLayer(limit, 0);
            content.endLayer(limit);
            content.chargeImage(64L * 1024 * 1024, 0);
            try {
                content.chargeImage(40L * 1024 * 1024, 0);
                Check.fail("accepted image operations beyond the shared work budget");
            } catch (PdfException e) {
                Check.contains(e.getMessage(), "page work budget", "shared image work diagnostic");
            }
        } finally {
            file.close();
        }
    }

    /** Builds a filtered vector, pattern and masked-image group over a gray page. / 회색 쪽 위에 필터 벡터·패턴·마스크 이미지 그룹을 만든다.
     * @param cyclic whether the outer luminosity mask applies to itself / 외부 명도 마스크를 자체에 적용할지 여부
     * @return complete PDF fixture / 완성한 PDF 시험 자료
     * @throws IOException on fixture write errors / 시험 자료 기록 오류 시
     */
    static byte[] document(boolean cyclic) throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 64 28] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources << /XObject << /Art 5 0 R >>"
                + " /ExtGState << /Outer << /BM /Multiply /ca .8 /SMask 10 0 R >> >> >> >>");
        int main = pdf.streamObject(4, "/Filter /FlateDecode", PdfFiltersTest.deflate(PdfPageContentTest.ascii(
                ".8 g 0 0 64 28 re f q /Outer gs /Art Do Q")));
        int art = pdf.streamObject(5, "/Type /XObject /Subtype /Form /BBox [3 2 61 24] /Group << /S /Transparency /I true >>"
                + " /Resources << /Pattern << /P 6 0 R >> /XObject << /I 7 0 R >> >> /Filter /FlateDecode",
                PdfFiltersTest.deflate(PdfPageContentTest.ascii("1 0 0 rg 4 4 14 8 re f /Pattern cs /P scn 20 4 15 8 re f"
                        + " q 15 0 0 8 13 4 cm /I Do Q q 16 0 0 8 40 4 cm /I Do Q")));
        int tile = pdf.streamObject(6, "/Type /Pattern /PatternType 1 /PaintType 1 /TilingType 2 /BBox [0 0 3 3]"
                + " /XStep 4 /YStep 4 /Resources << >> /Filter /FlateDecode",
                PdfFiltersTest.deflate(PdfPageContentTest.ascii("0 1 0 rg 0 0 3 3 re f")));
        int image = pdf.streamObject(7, "/Type /XObject /Subtype /Image /Width 1 /Height 1 /ColorSpace /DeviceRGB"
                + " /BitsPerComponent 8 /SMask 8 0 R /Filter /FlateDecode", PdfFiltersTest.deflate(new byte[] { 0, 0, (byte) 255 }));
        int alpha = pdf.streamObject(8, "/Type /XObject /Subtype /Image /Width 1 /Height 1 /ColorSpace /DeviceGray"
                + " /BitsPerComponent 8 /Filter /ASCIIHexDecode", PdfPageContentTest.ascii("80>"));
        String maskPaint = cyclic ? "/Cycle gs .5 g 0 0 51 28 re f" : ".5 g 0 0 51 28 re f";
        int form = pdf.streamObject(9, "/Type /XObject /Subtype /Form /BBox [0 0 60 28] /Group << /S /Transparency /CS /DeviceGray >>"
                + " /Resources << /ExtGState << /Cycle << /SMask 10 0 R >> >> >>", PdfPageContentTest.ascii(maskPaint));
        int mask = pdf.object(10, 0, "<< /S /Luminosity /G 9 0 R >>");
        return PdfPageContentTest.complete(pdf, root, pages, page, main, art, tile, image, alpha, form, mask);
    }

    /** Checks one flat sample with one byte of tolerance. / 평탄 샘플 하나를 한 바이트 허용 범위로 확인한다.
     * @param image rendered page / 렌더한 쪽
     * @param x horizontal PDF position / PDF 가로 위치
     * @param y vertical PDF position / PDF 세로 위치
     * @param expected expected display colour / 예상 표시 색
     * @param description location description / 위치 설명
     */
    private static void near(BufferedImage image, int x, int y, Color expected, String description) {
        Color actual = new Color(image.getRGB(x, image.getHeight() - y - 1));
        Check.isTrue(Math.abs(expected.getRed() - actual.getRed()) <= 1 && Math.abs(expected.getGreen() - actual.getGreen()) <= 1
                && Math.abs(expected.getBlue() - actual.getBlue()) <= 1, description + " expected " + expected + " but got " + actual);
    }
}
