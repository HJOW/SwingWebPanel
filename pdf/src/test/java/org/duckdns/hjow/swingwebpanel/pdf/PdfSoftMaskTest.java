package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.color.ColorSpace;
import java.awt.color.ICC_Profile;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies soft-mask forms, edge samples and compositing state. / 소프트 마스크 폼·경계 샘플·합성 상태를 검증한다. */
public final class PdfSoftMaskTest {
    /** Creates PDF graphics-state soft-mask tests. / PDF 그래픽 상태 소프트 마스크 시험을 만든다. */
    public PdfSoftMaskTest() {
    }

    /** Verifies the captured CTM, form matrix, transfer values, restoration and grouping. / 보관한 CTM·폼 행렬·전달 값·복원·그룹을 검증한다.
     * @throws IOException on unexpected rendering errors / 예상 밖 렌더링 오류 시
     */
    public void testAlphaMaskCoordinatesTransferAndRestore() throws IOException {
        BufferedImage image = PdfMeshTest.render(alphaDocument(), 1);
        near(image, 4, 6, new Color(255, 191, 191), "outside the translated mask the transfer of zero still paints");
        near(image, 9, 6, new Color(255, 64, 64), "gs CTM and mask form matrix select the half-alpha mark");
        near(image, 13, 6, new Color(255, 191, 191), "empty pixels within the mask BBox");
        near(image, 16, 6, Color.RED, "transfer clamps a result above one");
        near(image, 26, 6, Color.GREEN, "None clears the mask within saved state");
        near(image, 6, 15, new Color(191, 191, 255), "restored mask is applied once to an isolated form");
        near(image, 16, 15, new Color(191, 255, 191), "restored mask is applied once to a tiling pattern");
        near(image, 34, 6, Color.BLACK, "original q and Q restore the mask-free state");
    }

    /** Checks whether zero mask samples remove colour or only limit shape in a knockout group. / 녹아웃 그룹에서 마스크 0이 색을 지우는지, 모양만 제한하는지 확인한다.
     * @throws IOException on unexpected rendering errors / 예상 밖 렌더링 오류 시
     */
    public void testAlphaMaskShapeAndOpacityInKnockoutPage() throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 24 10] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Group << /S /Transparency /K true >> /Contents 4 0 R"
                + " /Resources << /ExtGState << /Opacity << /SMask 6 0 R /AIS false >> /Shape << /SMask 6 0 R /AIS true >> >> >> >>");
        int main = pdf.streamObject(4, "", PdfPageContentTest.ascii("1 0 0 rg 0 0 24 10 re f q /Opacity gs 0 0 1 rg 1 1 8 8 re f Q"
                + " q /Shape gs 0 0 1 rg 11 1 8 8 re f Q"));
        int form = pdf.streamObject(5, "/Type /XObject /Subtype /Form /BBox [0 0 24 10] /Group << /S /Transparency >>",
                PdfPageContentTest.ascii(""));
        int mask = pdf.object(6, 0, "<< /Type /Mask /S /Alpha /G 5 0 R /TR /Identity >>");
        BufferedImage image = PdfMeshTest.render(PdfPageContentTest.complete(pdf, root, pages, page, main, form, mask), 1);
        near(image, 3, 4, Color.WHITE, "a zero opacity mask preserves knockout shape");
        near(image, 14, 4, Color.RED, "a zero shape mask removes the knockout shape");
        near(image, 21, 4, Color.RED, "outside both marks");
    }

    /** Checks luminosity conversion after isolated and non-isolated compositing with BC. / 고립·비고립 그룹을 BC와 합성한 뒤 명도 변환을 확인한다.
     * @throws IOException on unexpected rendering errors / 예상 밖 렌더링 오류 시
     */
    public void testLuminosityUsesGroupBackdropAndProcessSpace() throws IOException {
        String backdrop = "/BC [.2 .4 .6] /TR << /FunctionType 2 /Domain [0 1] /Range [0 1] /N 2 >>";
        String multiply = "/Times gs 1 0 0 rg 2 1 8 8 re f";
        BufferedImage isolated = PdfMeshTest.render(luminosityDocument("/CS /DeviceRGB /I true", backdrop, multiply), 1);
        BufferedImage inherited = PdfMeshTest.render(luminosityDocument("/CS /DeviceRGB /I false", backdrop, multiply), 1);
        near(isolated, 5, 5, new Color(227, 227, 227), "isolated red is composited with BC after the group");
        near(inherited, 5, 5, new Color(244, 244, 244), "non-isolated Multiply sees the actual BC");
        near(inherited, 12, 5, new Color(222, 222, 222), "unpainted pixel uses BC within the group");
        near(inherited, 19, 5, new Color(222, 222, 222), "outside pixel uses BC and the same transfer");
        String gray = "/CS [/CalGray << /WhitePoint [.95047 1 1.08883] /Gamma 2 >>]";
        BufferedImage calibrated = PdfMeshTest.render(luminosityDocument(gray, "/BC [.5]", "/Cal cs .75 sc 2 1 8 8 re f"), 1);
        near(calibrated, 5, 5, new Color(112, 112, 112), "CalGray computes CIE Y with gamma");
        near(calibrated, 19, 5, new Color(191, 191, 191), "CIE luminosity derives the outside value");
        BufferedImage cmyk = PdfMeshTest.render(luminosityDocument("/CS /DeviceCMYK", "", ".5 0 0 .25 k 2 1 8 8 re f"), 1);
        near(cmyk, 5, 5, new Color(92, 92, 92), "process CMYK luminosity uses both cyan and black");
        near(cmyk, 19, 5, Color.WHITE, "implicit initial CMYK backdrop is black");
        BufferedImage icc = PdfMeshTest.render(luminosityDocument("/CS /ICC", "", "/ICC cs .25 .5 .75 sc 2 1 8 8 re f"), 1);
        near(icc, 5, 5, new Color(136, 136, 136), "ICC luminosity uses Y from its profile connection space");
    }

    /** Rejects luminosity masks with absent or invalid group space and backdrop components. / 그룹 공간이 없거나 배경 성분이 잘못된 명도 마스크를 거부한다.
     * @throws IOException on unexpected fixture or rendering errors / 예상 밖 시험 자료 또는 렌더링 오류 시
     */
    public void testInvalidLuminosityMaskDefinitions() throws IOException {
        invalidLuminosity("", "", "requires an explicit group colour space");
        invalidLuminosity("/CS /DeviceRGB", "/BC [.5 1.5 0]", "backdrop component");
        invalidLuminosity("/CS [/Lab << /WhitePoint [.95047 1 1.08883] >>]", "", "group blending colour space");
    }

    /** Checks a specific invalid luminosity definition. / 잘못된 특정 명도 정의를 확인한다.
     * @param group group colour space options / 그룹 색 공간 옵션
     * @param settings mask dictionary options / 마스크 사전 옵션
     * @param message expected diagnostic fragment / 예상 진단 일부
     * @throws IOException on an unexpected rendering failure / 예상 밖 렌더링 오류 시
     */
    private static void invalidLuminosity(String group, String settings, String message) throws IOException {
        try {
            PdfMeshTest.render(luminosityDocument(group, settings, ""), 1);
            Check.isTrue(false, "invalid luminosity mask was accepted");
        } catch (PdfException e) {
            Check.isTrue(e.getMessage().contains(message), e.getMessage());
        }
    }

    /** Builds a mask group over an opaque backdrop and applies it to a single black fill. / 불투명 배경용 마스크 그룹을 만들고 검정 채우기 하나에 적용한다.
     * @param group optional group dictionary entries / 선택 그룹 사전 항목
     * @param settings optional mask dictionary entries / 선택 마스크 사전 항목
     * @param painting operations to execute in the mask group / 마스크 그룹에서 실행할 연산
     * @return complete PDF fixture / 완성한 PDF 시험 자료
     * @throws IOException on fixture errors / 시험 자료 오류 시
     */
    private static byte[] luminosityDocument(String group, String settings, String painting) throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 24 10] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R"
                + " /Resources << /ExtGState << /Use << /SMask 6 0 R >> >> >> >>");
        int main = pdf.streamObject(4, "", PdfPageContentTest.ascii("/Use gs 0 g 0 0 24 10 re f"));
        int form = pdf.streamObject(5, "/Type /XObject /Subtype /Form /BBox [0 0 14 10] /Group << /S /Transparency " + group + " >>"
                + " /Resources << /ExtGState << /Times << /BM /Multiply /ca .5 >> >>"
                + " /ColorSpace << /Cal [/CalGray << /WhitePoint [.95047 1 1.08883] /Gamma 2 >>] /ICC [/ICCBased 7 0 R] >> >>",
                PdfPageContentTest.ascii(painting));
        int mask = pdf.object(6, 0, "<< /Type /Mask /S /Luminosity /G 5 0 R " + settings + " >>");
        int profile = pdf.streamObject(7, "/N 3", ICC_Profile.getInstance(ColorSpace.CS_LINEAR_RGB).getData());
        return PdfPageContentTest.complete(pdf, root, pages, page, main, form, mask, profile);
    }

    /** Builds a translated and scaled mask with a transfer function and independent drawing scopes. / 이동·확대한 마스크, 전달 함수, 독립 그리기 범위를 가진 문서를 만든다.
     * @return complete PDF fixture / 완성한 PDF 시험 자료
     * @throws IOException on fixture errors / 시험 자료 오류 시
     */
    static byte[] alphaDocument() throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 44 22] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R"
                + " /Resources << /ExtGState << /Use << /SMask 6 0 R >> /None << /SMask /None >> >>"
                + " /XObject << /Blue 7 0 R >> /Pattern << /Green 8 0 R >> >> >>");
        int main = pdf.streamObject(4, "", PdfPageContentTest.ascii("q 1 0 0 1 5 3 cm /Use gs 1 0 0 1 -5 -3 cm"
                + " 1 0 0 rg 0 0 30 12 re f q /None gs 0 1 0 rg 24 2 5 8 re f Q /Blue Do"
                + " /Pattern cs /Green scn 12 12 12 7 re f Q 0 g 32 2 5 8 re f"));
        int form = pdf.streamObject(5, "/Type /XObject /Subtype /Form /BBox [0 0 8 8] /Matrix [2 0 0 1 1 0]"
                + " /Group << /S /Transparency /I true >> /Resources << /ExtGState << /Half << /ca .5 >> >> >>",
                PdfPageContentTest.ascii("q /Half gs 0 g 0 0 3 8 re f Q 1 0 1 rg 4 0 2 8 re f"));
        int mask = pdf.object(6, 0, "<< /S /Alpha /G 5 0 R"
                + " /TR << /FunctionType 2 /Domain [0 1] /Range [0 1] /C0 [.25] /C1 [1.25] /N 1 >> >>");
        int blue = pdf.streamObject(7, "/Type /XObject /Subtype /Form /Group << /S /Transparency /I true >> /BBox [2 12 11 20]",
                PdfPageContentTest.ascii("1 0 0 rg 2 12 9 8 re f 0 0 1 rg 2 12 9 8 re f"));
        int green = pdf.streamObject(8, "/Type /Pattern /PatternType 1 /PaintType 1 /TilingType 2"
                + " /BBox [0 0 4 4] /XStep 4 /YStep 4 /Resources << >>",
                PdfPageContentTest.ascii("0 1 0 rg 0 0 4 4 re f"));
        return PdfPageContentTest.complete(pdf, root, pages, page, main, form, mask, blue, green);
    }

    /** Compares an opaque output pixel, with tolerance for ARGB rounding. / 불투명 출력 화소를 ARGB 반올림 허용 범위와 비교한다.
     * @param image rendered page / 렌더한 쪽
     * @param x horizontal PDF coordinate / PDF 가로 좌표
     * @param y vertical PDF coordinate / PDF 세로 좌표
     * @param expected expected display colour / 예상 표시 색
     * @param detail check description / 검증 설명
     */
    private static void near(BufferedImage image, int x, int y, Color expected, String detail) {
        Color actual = new Color(image.getRGB(x, image.getHeight() - 1 - y));
        Check.isTrue(Math.abs(expected.getRed() - actual.getRed()) <= 1 && Math.abs(expected.getGreen() - actual.getGreen()) <= 1
                && Math.abs(expected.getBlue() - actual.getBlue()) <= 1, detail + " expected " + expected + " but got " + actual);
    }
}
