package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies calibrated CIE page colours and their resource definitions. / 보정 CIE 쪽 색과 리소스 정의를 확인한다. */
public final class PdfColorSpaceTest {

    /** Creates the colour space tests. / 색 공간 시험을 만든다. */
    public PdfColorSpaceTest() {
    }

    /** Compares calibrated gray, primary colours and Lab against known sRGB samples. / 보정 회색, 원색과 Lab을 알려진 sRGB 샘플과 비교한다.
     * @throws Exception on unexpected rendering errors / 예상 밖 그리기 실패 시
     */
    public void testCalibratedGrayRgbAndLab() throws Exception {
        BufferedImage image = render("/Gray 5 0 R /Alias /Gray /RGBcal 6 0 R /Lab 7 0 R",
                "/Alias cs .5 sc 0 0 10 10 re f 1 sc 10 0 10 10 re f "
                + "/RGBcal cs 1 0 0 sc 20 0 10 10 re f 0 1 0 sc 30 0 10 10 re f "
                + "/RGBcal CS 0 0 1 SC 3 w 42 5 m 48 5 l S "
                + "/Lab cs 50 0 0 sc 50 0 10 10 re f 4 0 0 sc 60 0 10 10 re f "
                + "50 100 -100 sc 70 0 10 10 re f 50 10 -15 sc 80 0 10 10 re f",
                "[/CalGray << /WhitePoint [.9642 1 .8249] /Gamma 2 >>]",
                "[/CalRGB << /WhitePoint [.95045593 1 1.08905775] /Matrix"
                    + " [.412391 .212639 .019331 .357584 .715169 .119195 .180481 .072192 .950532] >>]",
                "[/Lab << /WhitePoint [.9642 1 .8249] /Range [-10 10 -15 15] >>]");
        near(image, 5, 5, new Color(137, 137, 137), "CalGray gamma");
        near(image, 15, 5, Color.WHITE, "D50 white adapts to D65");
        near(image, 25, 5, Color.RED, "first CalRGB column");
        near(image, 35, 5, Color.GREEN, "second CalRGB column");
        near(image, 45, 5, Color.BLUE, "third CalRGB column for stroking");
        near(image, 55, 5, new Color(119, 119, 119), "Lab midpoint with neutral axes");
        near(image, 65, 5, new Color(14, 14, 14), "Lab linear branch");
        Check.equal(image.getRGB(85, image.getHeight() - 6), image.getRGB(75, image.getHeight() - 6), "Lab clips chromatic components");
    }

    /** Verifies black point compensation and colour space initial components. / 검정점 보상과 색 공간의 초기 성분을 확인한다.
     * @throws Exception on unexpected rendering errors / 예상 밖 그리기 실패 시
     */
    public void testCalibratedBlackPointAndDefaults() throws Exception {
        BufferedImage image = render("/Plain 5 0 R /Black 6 0 R", "1 0 0 rg /Black cs 0 0 10 10 re f "
                + ".01 sc 10 0 10 10 re f 1 sc 20 0 10 10 re f /Plain cs .01 sc 30 0 10 10 re f "
                + "/CalCMYK cs 40 0 10 10 re f 0 1 1 0 sc 50 0 10 10 re f",
                "[/CalGray << /WhitePoint [.9642 1 .8249] >>]",
                "[/CalGray << /WhitePoint [.9642 1 .8249] /BlackPoint [.009642 .01 .008249] >>]");
        near(image, 5, 5, Color.BLACK, "selecting a new calibrated space resets the colour");
        near(image, 15, 5, Color.BLACK, "diffuse black maps to output black");
        near(image, 25, 5, Color.WHITE, "black point compensation preserves white");
        near(image, 35, 5, new Color(25, 25, 25), "calibration without compensation keeps the dark gray");
        near(image, 45, 5, Color.BLACK, "legacy CMYK starts at process black");
        near(image, 55, 5, Color.RED, "legacy CMYK maps to DeviceCMYK");
    }

    /** Rejects malformed calibration parameters and recursive aliases. / 잘못된 보정 매개변수와 재귀 별칭을 거부한다.
     * @throws Exception on unexpected I/O errors / 예상 밖 읽기 오류 시
     */
    public void testInvalidCalibrationAndResourceCycle() throws Exception {
        reject("/Bad /Loop /Loop /Bad", "Cyclic PDF colour space resource");
        reject("/Bad [/CalGray << /WhitePoint [.9642 .99 .8249] >>]", "WhitePoint");
        reject("/Bad [/CalGray << /WhitePoint [.9642 1 .8249] /Gamma 0 >>]", "Gamma");
        reject("/Bad [/CalRGB << /WhitePoint [.9642 1 .8249] /BlackPoint [0 -.01 0] >>]", "BlackPoint");
        reject("/Bad [/Lab << /WhitePoint [.9642 1 .8249] /Range [20 -20 -10 10] >>]", "Reversed PDF Lab");
    }

    /** Renders one page with a named resource dictionary and arbitrary colour definitions. / 이름 있는 리소스 사전과 지정한 색 정의를 가진 한 쪽을 그린다.
     * @param colorResources content of the ColorSpace dictionary / ColorSpace 사전의 내용
     * @param commands page operator stream / 쪽 연산자 스트림
     * @param definitions indirect objects beginning at number five / 5번부터 시작하는 간접 객체
     * @return rendered page / 그린 쪽
     * @throws IOException on unexpected PDF errors / 예상 밖 PDF 오류 시
     */
    private static BufferedImage render(String colorResources, String commands, String... definitions) throws IOException {
        PdfFixture fixture = new PdfFixture();
        int[] offsets = new int[4 + definitions.length];
        offsets[0] = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        offsets[1] = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 90 20] >>");
        offsets[2] = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R "
                + "/Resources << /ColorSpace <<" + colorResources + ">> >> >>");
        offsets[3] = fixture.streamObject(4, "", PdfPageContentTest.ascii(commands));
        // 리소스에서 참조하는 보정 색 공간을 간접 객체로 배치한다.
        for (int i = 0; i < definitions.length; i++) {
            offsets[i + 4] = fixture.object(5 + i, 0, definitions[i]);
        }
        PdfFile file = PdfPageContentTest.document(fixture, offsets);
        try {
            return new PdfPageRenderer(file).render(0, 1);
        } finally {
            file.close();
        }
    }

    /** Compares each colour channel within one sRGB encoding unit. / 각 색 채널을 sRGB 인코딩 한 단위 이내로 비교한다.
     * @param image rendered page / 그린 쪽
     * @param x horizontal pixel / 가로 화소
     * @param y pixel counted from the lower edge / 아래쪽부터 센 화소
     * @param expected expected display colour / 기대한 표시 색
     * @param detail assertion label / 확인 항목 설명
     */
    private static void near(BufferedImage image, int x, int y, Color expected, String detail) {
        Color color = new Color(image.getRGB(x, image.getHeight() - 1 - y));
        Check.isTrue(Math.abs(expected.getRed() - color.getRed()) <= 1 && Math.abs(expected.getGreen() - color.getGreen()) <= 1
                && Math.abs(expected.getBlue() - color.getBlue()) <= 1, detail + " expected " + expected + " but got " + color);
    }

    /** Verifies an invalid colour definition reports a useful diagnostic. / 잘못된 색 정의에서 진단을 반환하는지 확인한다.
     * @param resource contents of the colour resource dictionary / 색 리소스 사전의 내용
     * @param diagnostic expected diagnostic text / 기대한 진단 텍스트
     * @throws IOException on unexpected I/O errors / 예상 밖 읽기 오류 시
     */
    private static void reject(String resource, String diagnostic) throws IOException {
        try {
            render(resource, "/Bad cs 0 0 10 10 re f");
            Check.fail("Malformed PDF calibrated colour accepted");
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, e.getKind(), "colour space failure category");
            Check.contains(e.getMessage(), diagnostic, "colour space failure diagnostic");
        }
    }
}
