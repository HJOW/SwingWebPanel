package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks that dense integer-aligned patterns match direct vector tiling. / 촘촘한 정수 화소 패턴이 직접 벡터 타일과 일치하는지 확인한다. */
public final class PdfPatternTextureTest {

    /** Creates the dense tile tests. / 밀집 타일 시험을 만든다. */
    public PdfPatternTextureTest() {
    }

    /** Compares the same painted area through sparse, dense and rotated targets. / 희소·밀집 및 회전한 대상에서 같은 그리기 영역을 대조한다.
     * @throws Exception if any target cannot be rendered / 어느 대상이라도 그릴 수 없을 때
     */
    public void testDenseAndDirectTilingMatch() throws Exception {
        PdfFile file = PdfFile.open(fixture(false, false));
        try {
            PdfPageRenderer renderer = new PdfPageRenderer(file);
            BufferedImage small = renderer.render(0, 1);
            BufferedImage large = renderer.render(1, 1);
            BufferedImage rotated = renderer.render(2, 1);
            Check.equal(400, large.getWidth(), "dense raster size");
            Check.equal(Color.WHITE.getRGB(), sample(large, 1, 2), "clip before first painted column");
            Check.equal(Color.RED.getRGB(), sample(large, 2, 2), "cell at the clipped edge");
            Check.equal(Color.WHITE.getRGB(), sample(large, 3, 2), "column gap");
            Check.equal(Color.BLUE.getRGB(), sample(large, 5, 6), "asymmetric cell phase");
            Check.equal(Color.RED.getRGB(), sample(large, 5, 7), "second row preserves phase");
            Check.equal(Color.BLUE.getRGB(), sample(large, 393, 391), "dense repetition beyond the vector cap");
            // 밀집 대상에 이미지 타일을 반복한 결과와 희소 대상의 직접 그리기를 전체 공통 영역에서 비교한다.
            for (int y = 0; y < small.getHeight(); y++) {
                // 회전한 쪽에서도 같은 PDF 위치의 색을 비교한다.
                for (int x = 0; x < small.getWidth(); x++) {
                    int expected = sample(small, x, y);
                    Check.equal(expected, sample(large, x, y), "dense texture pixel " + x + "," + y);
                    Check.equal(expected, rotated.getRGB(y, x), "rotated texture pixel " + x + "," + y);
                }
            }
        } finally {
            file.close();
        }
    }

    /** Verifies that a reused uncoloured tile preserves transparent gaps and paint opacity. / 재사용한 무색 타일이 투명한 틈과 그리기 불투명도를 유지하는지 확인한다.
     * @throws Exception if drawing fails / 그리기에 실패했을 때
     */
    public void testDenseStencilOpacity() throws Exception {
        PdfFile file = PdfFile.open(fixture(true, true));
        try {
            PdfPageRenderer renderer = new PdfPageRenderer(file);
            BufferedImage small = renderer.render(0, 1);
            BufferedImage large = renderer.render(1, 1);
            Check.equal(new Color(127, 255, 127).getRGB(), sample(large, 5, 6), "half opacity green stencil");
            Check.equal(Color.WHITE.getRGB(), sample(large, 7, 6), "transparent stencil gap");
            // 스텐실 색과 투명도에 대해 두 방식의 공통 영역을 대조한다.
            for (int y = 0; y < small.getHeight(); y++) {
                // 배경과 스텐실 경계의 열을 모두 비교한다.
                for (int x = 0; x < small.getWidth(); x++) {
                    Check.equal(sample(small, x, y), sample(large, x, y), "dense stencil pixel " + x + "," + y);
                }
            }
        } finally {
            file.close();
        }
    }

    /** Builds sparse, dense and rotated pages using the same tiling definition. / 같은 타일 정의를 사용하는 희소·밀집·회전 쪽을 만든다.
     * @param stencil whether to use an uncoloured cell / 무색 셀을 사용할지 여부
     * @param integerSteps whether the declared steps are already in whole pixels / 선언한 반복 간격이 처음부터 정수 화소인지 여부
     * @return finished PDF fixture bytes / 완성한 시험 PDF 바이트
     * @throws IOException if encoding fails / 인코딩에 실패했을 때
     */
    static byte[] fixture(boolean stencil, boolean integerSteps) throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 3 /Kids [3 0 R 4 0 R 5 0 R] /Resources <<"
                + " /Pattern << /Grid 6 0 R >> /ColorSpace << /U [/Pattern /DeviceRGB] >> /ExtGState << /Half << /ca .5 >> >> >> >>");
        int small = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 32 24] /Contents 7 0 R >>");
        int large = fixture.object(4, 0, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 400 400] /Contents 7 0 R >>");
        int rotated = fixture.object(5, 0, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 400 300] /Rotate 90 /Contents 7 0 R >>");
        String paint = stencil ? "2" : "1";
        String steps = integerSteps ? "/XStep 4 /YStep 5" : "/XStep 3.6 /YStep 4.7";
        String cell = stencil ? "0 0 2 2 re f" : "1 0 0 rg -2 -2 4 4 re f 0 0 1 rg 0 0 1 1 re f";
        int pattern = fixture.streamObject(6, "/Type /Pattern /PatternType 1 /PaintType " + paint + " /TilingType 3"
                + " /BBox [0 0 2 2] " + steps + " /Matrix [1 0 0 1 1 1] /Resources << >>", PdfPageContentTest.ascii(cell));
        String selection = stencil ? "/Half gs /U cs 0 1 0 /Grid scn" : "/Pattern cs /Grid scn";
        int content = fixture.streamObject(7, "", PdfPageContentTest.ascii(selection + " 2 2 396 396 re f"));
        return PdfPageContentTest.complete(fixture, root, pages, small, large, rotated, pattern, content);
    }

    /** Finds the raster pixel corresponding to a bottom-left page coordinate. / 왼쪽 아래 쪽 좌표의 이미지 화소를 찾는다.
     * @param image rendered page / 그린 쪽
     * @param x horizontal pixel coordinate / 가로 화소 좌표
     * @param y upward pixel coordinate / 위로 증가하는 화소 좌표
     * @return opaque ARGB pixel / 불투명 ARGB 화소
     */
    private static int sample(BufferedImage image, int x, int y) {
        return image.getRGB(x, image.getHeight() - 1 - y);
    }
}
