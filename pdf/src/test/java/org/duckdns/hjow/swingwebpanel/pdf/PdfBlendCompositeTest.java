package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.CompositeContext;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks PDF blend state and Java2D raster compositing on rendered page marks. / 렌더링된 쪽 표시의 PDF 혼합 상태와 Java2D 래스터 합성을 확인한다. */
public final class PdfBlendCompositeTest {
    /** Creates raster blend tests. / 래스터 혼합 시험을 만든다. */
    public PdfBlendCompositeTest() {
    }

    /** Checks one PDF blend state on fill, image, shading, stroke and restored state. / 채우기·이미지·음영·획 및 복원 상태에 PDF 혼합 상태를 확인한다.
     * @throws IOException on unexpected PDF render errors / 예상 밖 PDF 렌더링 오류 시
     */
    public void testBlendStateAcrossPagePaintOperations() throws IOException {
        BufferedImage image = PdfMeshTest.render(document(), 1);
        Color mixed = new Color(46, 115, 128);
        near(image.getRGB(5, 10), mixed, 1, "half-opacity fill");
        near(image.getRGB(15, 10), mixed, 1, "clipped RGB image");
        near(image.getRGB(25, 10), mixed, 1, "clipped shading");
        near(image.getRGB(35, 10), new Color(41, 77, 51), 1, "separate opaque stroke");
        PdfMeshTest.pixel(image, 35, 16, new Color(51, 153, 204), "outside the stroked shape");
        PdfMeshTest.pixel(image, 45, 9, new Color(204, 128, 64), "Q restores Normal and opaque fill");
        PdfMeshTest.pixel(image, 55, 9, new Color(204, 128, 64), "unrecognized modes fall back to Normal");
    }

    /** Checks premultiplied byte and integer models and independently translated raster origins. / 사전 곱 바이트·정수 모델과 각각 이동한 래스터 원점을 확인한다. */
    public void testRasterModelAndCoordinateConversion() {
        BufferedImage foreground = new BufferedImage(2, 1, BufferedImage.TYPE_4BYTE_ABGR_PRE);
        BufferedImage background = new BufferedImage(2, 1, BufferedImage.TYPE_INT_ARGB_PRE);
        BufferedImage result = new BufferedImage(2, 1, BufferedImage.TYPE_INT_ARGB_PRE);
        foreground.setRGB(0, 0, 0x80cc8040);
        background.setRGB(0, 0, 0x803399cc);
        background.setRGB(1, 0, 0x6b279abb);
        CompositeContext context = PdfBlendComposite.create(PdfBlendMode.MULTIPLY, .5f, new PdfContent(null), 0)
                .createContext(foreground.getColorModel(), background.getColorModel(), null);
        try {
            context.compose(foreground.getRaster().createTranslatedChild(7, 11), background.getRaster().createTranslatedChild(-5, 4),
                    result.getRaster().createWritableTranslatedChild(4, -9));
        } finally {
            context.dispose();
        }
        Check.equal(160, result.getRGB(0, 0) >>> 24, "two translucent layers and constant opacity");
        near(result.getRGB(0, 0), new Color(80, 134, 145), 2, "straight RGB recovered from two stored formats");
        Check.equal(background.getRGB(1, 0), result.getRGB(1, 0), "transparent source preserves stored backdrop");
    }

    /** Recovers the checked page work error from Java2D's composite callback. / Java2D 합성 콜백에서 검사형 쪽 작업 오류를 복구한다.
     * @throws IOException on unexpected file errors / 예상 밖 파일 오류 시
     */
    public void testPageBlendWorkExhaustion() throws IOException {
        PdfFile file = PdfFile.open(document());
        try {
            new PdfPageRenderer(file).render(0, 1, new PdfPageRenderer.Painter() {
                /** Draws a mark after using most of the page image budget. / 쪽 이미지 한도의 대부분을 소비한 다음 표시를 그린다.
                 * @param canvas page output canvas / 쪽 출력 그리기 대상
                 * @param surface backing raster / 실제 그리기 래스터
                 * @param content shared page work budget / 공유 쪽 작업 한도
                 * @param page page geometry / 쪽 영역
                 * @throws IOException on an unexpected setup failure / 예상 밖 설정 실패 시
                 */
                public void paint(Graphics2D canvas, BufferedImage surface, PdfContent content, PdfCatalog.Page page) throws IOException {
                    content.chargeImage(96L * 1024 * 1024 - 16, 0);
                    canvas.setComposite(PdfBlendComposite.create(PdfBlendMode.MULTIPLY, .5f, content, 17));
                    canvas.fillRect(0, 0, 10, 10);
                }
            });
            Check.fail("Accepted an over-budget blend");
        } catch (PdfException error) {
            Check.equal(PdfException.Kind.LIMIT_EXCEEDED, error.getKind(), "checked blend work error kind");
            Check.contains(error.getMessage(), "page work budget", "checked blend work diagnostic");
        } finally {
            file.close();
        }
    }

    /** Builds the reference page with PDF XObjects and an indirect blend fallback name. / PDF XObject와 간접 혼합 대체 이름의 참조 쪽을 구성한다.
     * @return complete PDF bytes / 완성한 PDF 바이트
     * @throws IOException on fixture encoding errors / 시험 자료 인코딩 오류 시
     */
    static byte[] document() throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 60 20] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources <<"
                + " /XObject << /Im 5 0 R >> /ExtGState << /Mixed 6 0 R /Fallback 9 0 R >> /Shading << /S 7 0 R >> >> >>");
        String commands = ".2 .6 .8 rg 0 0 60 20 re f q /Mixed gs .8 .5 .25 rg 0 0 10 20 re f "
                + "q 10 0 10 20 re W n 10 0 0 20 10 0 cm /Im Do Q "
                + "q 20 0 10 20 re W n /S sh Q "
                + "q 30 0 10 20 re W n .8 .5 .25 RG 4 w 30 10 m 40 10 l S Q Q "
                + ".8 .5 .25 rg 40 0 10 20 re f q /Mixed gs /Fallback gs 50 0 10 20 re f Q";
        int contents = fixture.streamObject(4, "", PdfPageContentTest.ascii(commands));
        int image = fixture.streamObject(5, "/Type /XObject /Subtype /Image /Width 1 /Height 1 /ColorSpace /DeviceRGB /BitsPerComponent 8",
                new byte[] {(byte) 204, (byte) 128, 64});
        int blend = fixture.object(6, 0, "<< /Type /ExtGState /BM [/Unrecognized 8 0 R /Screen] /ca .5 /CA 1 >>");
        int shading = fixture.object(7, 0, "<< /ShadingType 2 /ColorSpace /DeviceRGB /Coords [20 0 30 0] /Extend [true true]"
                + " /Function << /FunctionType 2 /Domain [0 1] /C0 [.8 .5 .25] /C1 [.8 .5 .25] /N 1 >> >>");
        int name = fixture.object(8, 0, "/Multiply");
        int fallback = fixture.object(9, 0, "<< /Type /ExtGState /BM [/Future /Unknown] /ca 1 >>");
        return PdfPageContentTest.complete(fixture, root, pages, page, contents, image, blend, shading, name, fallback);
    }

    /** Compares an RGB result allowing byte normalization and premultiplication rounding. / 바이트 정규화와 사전 곱 반올림을 허용하며 RGB 결과를 대조한다.
     * @param value observed pixel including alpha / 알파를 포함한 관찰 화소
     * @param expected expected RGB components / 기대 RGB 성분
     * @param tolerance maximum error per component / 성분별 최대 오차
     * @param context sample description / 샘플 설명
     */
    private static void near(int value, Color expected, int tolerance, String context) {
        // 바이트 단위의 색 성분 오차를 각각 확인한다.
        for (int shift = 0; shift <= 16; shift += 8) {
            int delta = (value >>> shift & 255) - (expected.getRGB() >>> shift & 255);
            Check.isTrue(Math.abs(delta) <= tolerance, context + " colour shift " + shift + " differs by " + delta);
        }
    }
}
