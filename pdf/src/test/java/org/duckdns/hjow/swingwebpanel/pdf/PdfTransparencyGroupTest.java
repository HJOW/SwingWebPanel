package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.color.ColorSpace;
import java.awt.color.ICC_Profile;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks PDF page backdrops and transparency group rendering at form boundaries. / PDF 쪽 배경과 폼 경계의 투명도 그룹 렌더링을 확인한다. */
public final class PdfTransparencyGroupTest {
    /** Creates transparency grouping tests. / 투명도 그룹 시험 사례를 만든다. */
    public PdfTransparencyGroupTest() {
    }

    /** Checks nested isolated layers, outer opacity, form bounds and the implicit isolated page. / 중첩 고립 계층·외부 불투명도·폼 경계와 암시 고립 쪽을 확인한다.
     * @throws IOException on unexpected PDF render errors / 예상 밖 PDF 렌더링 오류 시
     */
    public void testIsolatedPageAndNestedFormGroups() throws IOException {
        BufferedImage image = PdfMeshTest.render(isolatedDocument(), 1);
        near(image, 5, 5, new Color(128, 128, 255), "page Screen has a transparent initial backdrop");
        near(image, 20, 12, new Color(204, 102, 102), "outer blend once on red");
        near(image, 32, 12, new Color(102, 102, 204), "later blue is opaque inside the isolated group");
        near(image, 42, 12, new Color(102, 204, 102), "nested Screen is isolated from the form backdrop");
        near(image, 38, 12, new Color(102, 102, 204), "child clips outside its bounding box");
        near(image, 20, 24, new Color(204, 204, 204), "parent clips above its bounding box");
        near(image, 75, 10, Color.WHITE, "page medium is filled after compositing");
    }

    /** Checks backdrop removal after blending in nested non-isolated groups. / 중첩 비고립 그룹에서 혼합한 뒤 배경 기여를 제거하는지 확인한다.
     * @throws IOException on unexpected PDF render errors / 예상 밖 PDF 렌더링 오류 시
     */
    public void testNonisolatedGroupUsesCurrentBackdropOnlyOnce() throws IOException {
        BufferedImage image = PdfMeshTest.render(nonisolatedDocument(), 1);
        near(image, 3, 3, new Color(102, 115, 153), "outer opacity on opaque backdrop under red");
        near(image, 9, 3, new Color(64, 96, 153), "internal Multiply uses the red and its opaque backdrop");
        near(image, 18, 3, new Color(38, 115, 204), "internal Multiply uses the opaque backdrop alone");
        near(image, 11, 7, new Color(64, 150, 153), "nested Screen sees the accumulated parent color");
        near(image, 27, 3, new Color(194, 161, 176), "outer opacity on translucent backdrop under red");
        near(image, 33, 3, new Color(140, 134, 176), "internal Multiply retains translucent backdrop alpha");
        near(image, 42, 3, new Color(130, 161, 235), "Multiply on translucent backdrop without red");
        near(image, 35, 7, new Color(131, 184, 166), "nested Screen retains translucent parent alpha");
        near(image, 33, 15, new Color(173, 214, 235), "nothing painted in the empty part of the group");
    }

    /** Checks full and fractional knockout shapes, alpha zero, AIS and a nested non-isolated child. / 전체 및 소수 녹아웃 모양, 알파 0, AIS와 중첩 비고립 자식을 확인한다.
     * @throws IOException on unexpected PDF render errors / 예상 밖 PDF 렌더링 오류 시
     */
    public void testKnockoutSeparatesShapeFromOpacity() throws IOException {
        BufferedImage image = PdfMeshTest.render(knockoutDocument(), 1);
        near(image, 3, 3, new Color(255, 127, 127), "red only");
        near(image, 6, 12, new Color(223, 159, 191), "half-pixel knockout shape blends the two alternatives");
        near(image, 7, 12, new Color(191, 191, 255), "blue knocks out red with its entire shape");
        near(image, 9, 6, Color.WHITE, "zero opacity still removes the earlier marks");
        near(image, 12, 6, new Color(191, 191, 255), "zero shape cannot remove an earlier mark");
        near(image, 17, 6, new Color(191, 191, 255), "blue outside the earlier red path");
        near(image, 23, 7, Color.RED, "non-isolated knockout parent outside the child");
        near(image, 29, 7, new Color(204, 230, 204), "non-isolated child inherits the original backdrop of its knockout parent");
    }

    /** Checks device process components and implicit inheritance through a non-isolated form. / 장치 프로세스 성분과 비고립 폼을 거치는 암시 상속을 확인한다.
     * @throws IOException on unexpected PDF render errors / 예상 밖 PDF 렌더링 오류 시
     */
    public void testDeviceGroupColorsRemainInTheirBlendingSpace() throws IOException {
        BufferedImage image = PdfMeshTest.render(deviceGroupsDocument(), 1);
        near(image, 3, 6, new Color(0, 191, 191), "uncovered CMYK with black");
        near(image, 10, 5, new Color(96, 239, 239), "CMYK Screen multiplies both the cyan and the black");
        near(image, 18, 6, new Color(96, 239, 239), "stroking uses the same process components");
        near(image, 26, 5, new Color(38, 38, 38), "Gray multiplies converted red by the gray backdrop");
        near(image, 33, 5, new Color(134, 134, 134), "CMYK-to-Gray keeps cyan and black until the conversion");
        near(image, 37, 13, Color.WHITE, "unpainted parts remain transparent until page output");
    }

    /** Checks both directions of calibrated and embedded process colour conversion. / 보정 및 내장 프로세스 색 변환의 양방향을 확인한다.
     * @throws IOException on unexpected PDF render errors / 예상 밖 PDF 렌더링 오류 시
     */
    public void testCalibratedAndIccGroupSpaces() throws IOException {
        BufferedImage image = PdfMeshTest.render(calibratedDocument("/DeviceGray",
                ICC_Profile.getInstance(ColorSpace.CS_LINEAR_RGB).getData()), 1);
        near(image, 3, 6, new Color(137, 137, 137), "default Gray is linear while multiplying 0.5 by 0.5");
        near(image, 9, 6, new Color(92, 92, 92), "sRGB is converted back to linear CalGray for multiplication");
        near(image, 16, 6, new Color(137, 71, 209), "CalRGB channels use independent linear blending");
        near(image, 26, 6, new Color(131, 78, 210), "embedded linear RGB ICC retains process components");
        near(image, 33, 6, new Color(90, 68, 116), "embedded ICC backward transfer before Multiply");
    }

    /** Checks that Lab, singular CalRGB and unidirectional ICC cannot define a group. / Lab·특이 CalRGB·일방향 ICC로 그룹을 정의할 수 없음을 확인한다.
     * @throws IOException on unexpected fixture or rendering errors / 예상 밖 시험 자료 또는 렌더링 오류 시
     */
    public void testInvalidBlendingSpacesAreRejected() throws IOException {
        String lab = "[/Lab << /WhitePoint [.95047 1 1.08883] >>]";
        String singular = "[/CalRGB << /WhitePoint [.95047 1 1.08883] /Matrix [1 0 0 1 0 0 0 0 0] >>]";
        byte[] profile = ICC_Profile.getInstance(ColorSpace.CS_LINEAR_RGB).getData();
        assertInvalidGroupSpace(calibratedDocument(lab, profile));
        assertInvalidGroupSpace(calibratedDocument(singular, profile));
        // 파랑 원색 태그를 역변환 태그 하나로 대체하면 행렬도 양방향 LUT도 완전하지 않다.
        byte[] oneWay = profile.clone();
        int tagCount = (int) PdfBits.unsigned(oneWay, 128 * 8, 32);
        boolean changed = false;
        // 태그 표 안에서만 대상 원색 서명을 찾는다.
        for (int i = 132; i < 132 + 12 * tagCount; i += 12) {
            if (oneWay[i] == 'b' && oneWay[i + 1] == 'X' && oneWay[i + 2] == 'Y' && oneWay[i + 3] == 'Z') {
                oneWay[i] = 'A';
                oneWay[i + 1] = '2';
                oneWay[i + 2] = 'B';
                oneWay[i + 3] = '0';
                changed = true;
                break;
            }
        }
        Check.isTrue(changed, "linear RGB profile contains a blue colorant tag");
        assertInvalidGroupSpace(calibratedDocument("/DeviceGray", oneWay));
    }

    /** Checks process components through image interpolation, a soft mask and continuous shading. / 이미지 보간·소프트 마스크·연속 음영에서 프로세스 성분을 확인한다.
     * @throws IOException on unexpected rendering errors / 예상 밖 렌더링 오류 시
     */
    public void testRasterAndShadingPreserveBlackForBlending() throws IOException {
        BufferedImage image = PdfMeshTest.render(processRasterDocument(), 1);
        near(image, 2, 5, new Color(96, 239, 239), "packed CMYK image uses original black");
        near(image, 5, 5, new Color(167, 239, 239), "image interpolates process channels before blending");
        near(image, 8, 5, new Color(239, 239, 239), "screen uses zero cyan from the right-hand pixel");
        near(image, 17, 5, new Color(48, 215, 215), "independent opacity affects both planes equally");
        near(image, 26, 5, new Color(126, 239, 239), "axial shading retains black near its left end");
        near(image, 32, 5, new Color(197, 239, 239), "axial shading interpolates process components");
        near(image, 39, 5, new Color(0, 191, 191), "untouched CMYK backdrop");
    }

    /** Checks non-isolated tiles with internal Multiply and one outer Screen for overlapping cells. / 비고립 타일의 내부 Multiply와 겹친 셀에 한 번 적용하는 외부 Screen을 확인한다.
     * @throws IOException on unexpected rendering errors / 예상 밖 렌더링 오류 시
     */
    public void testTilingPatternBlendsItsCellsBeforeOuterPaint() throws IOException {
        BufferedImage image = PdfMeshTest.render(tilingTransparencyDocument(), 1);
        near(image, 3, 2, new Color(143, 153, 204), "the cell uses the underlying half-red background");
        near(image, 6, 2, new Color(151, 153, 204), "outer opacity is applied once to the overlapping cells");
        near(image, 3, 9, new Color(76, 153, 204), "the next tile uses its own quarter-red background");
        near(image, 6, 9, new Color(82, 153, 204), "its overlap receives the matching aggregate alpha");
        near(image, 3, 6, new Color(128, 153, 204), "the pattern's vertical gap is transparent");
    }

    /** Builds overlapping red pattern cells over a different actual colour on each row. / 행마다 다른 실제 색 위에 겹치는 빨간 패턴 셀을 만든다.
     * @return complete PDF fixture / 완성한 PDF 시험 자료
     * @throws IOException on fixture errors / 시험 자료 오류 시
     */
    private static byte[] tilingTransparencyDocument() throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 25 16] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R"
                + " /Resources << /Pattern << /P 5 0 R >> /ExtGState << /Outer 7 0 R >> >> >>");
        int main = fixture.streamObject(4, "", PdfPageContentTest.ascii(".5 .6 .8 rg 0 0 25 7 re f .25 .6 .8 rg 0 7 25 9 re f"
                + " /Outer gs /Pattern cs /P scn 1 1 18 12 re f"));
        int pattern = fixture.streamObject(5, "/Type /Pattern /PatternType 1 /PaintType 1 /TilingType 2"
                + " /BBox [0 0 8 5] /XStep 6 /YStep 7 /Resources << /ExtGState << /Inner 6 0 R >> >>",
                PdfPageContentTest.ascii("/Inner gs 1 0 0 rg 0 0 8 5 re f"));
        int inner = fixture.object(6, 0, "<< /Type /ExtGState /BM /Multiply /ca .5 >>");
        int outer = fixture.object(7, 0, "<< /Type /ExtGState /BM /Screen /ca .5 >>");
        return PdfPageContentTest.complete(fixture, root, pages, page, main, pattern, inner, outer);
    }

    /** Builds a process page with two filtered images and a continuous CMYK shading. / 필터 이미지 둘과 연속 CMYK 음영이 있는 프로세스 쪽을 만든다.
     * @return complete PDF fixture / 완성한 PDF 시험 자료
     * @throws IOException on fixture errors / 시험 자료 오류 시
     */
    private static byte[] processRasterDocument() throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 40 14] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R"
                + " /Group << /S /Transparency /CS /DeviceCMYK >> /Resources << /XObject << /Ramp 5 0 R /Masked 6 0 R >>"
                + " /ExtGState << /Screen 8 0 R >> /Shading << /Shade 9 0 R >> >> >>");
        int main = fixture.streamObject(4, "", PdfPageContentTest.ascii(".75 0 0 .25 k 0 0 40 14 re f /Screen gs"
                + " q 11 0 0 10 0 2 cm /Ramp Do Q q 8 0 0 10 14 2 cm /Masked Do Q /Shade sh"));
        String baseImage = "/Type /XObject /Subtype /Image /ColorSpace /DeviceCMYK /Height 1 /BitsPerComponent 8 /Filter /ASCIIHexDecode";
        int ramp = fixture.streamObject(5, baseImage + " /Width 2 /Interpolate true", PdfPageContentTest.ascii("BF00004000BF0040>"));
        int masked = fixture.streamObject(6, baseImage + " /Width 1 /SMask 7 0 R", PdfPageContentTest.ascii("BF000040>"));
        int mask = fixture.streamObject(7, "/Type /XObject /Subtype /Image /Width 1 /Height 1 /ColorSpace /DeviceGray /BitsPerComponent 8",
                new byte[] { (byte) 128 });
        int screen = fixture.object(8, 0, "<< /Type /ExtGState /BM /Screen >>");
        int shade = fixture.object(9, 0, "<< /ShadingType 2 /ColorSpace /DeviceCMYK /BBox [24 2 36 12] /Coords [24 0 36 0]"
                + " /Function << /FunctionType 2 /Domain [0 1] /C0 [.75 0 0 .25] /C1 [0 .75 0 .25] /N 1 >> >>");
        return PdfPageContentTest.complete(fixture, root, pages, page, main, ramp, masked, mask, screen, shade);
    }

    /** Checks that the fixture specifically fails blending colour validation. / 시험 자료가 혼합 색 검증으로 실패하는지 확인한다.
     * @param document fixture bytes / 시험 자료 바이트
     * @throws IOException on an unexpected rendering failure / 예상과 다른 렌더링 오류 시
     */
    private static void assertInvalidGroupSpace(byte[] document) throws IOException {
        try {
            PdfMeshTest.render(document, 1);
            Check.isTrue(false, "invalid blending space was accepted");
        } catch (PdfException expected) {
            Check.isTrue(expected.getMessage().contains("group blending colour space"), "blending colour diagnostic");
        }
    }

    /** Builds groups that composite in calibrated Gray, calibrated RGB, and an embedded ICC space. / 보정 Gray·보정 RGB·내장 ICC로 합성하는 그룹을 만든다.
     * @param gray declared Gray form space or deliberately invalid specification / 선언한 Gray 폼 공간 또는 의도한 잘못된 지정
     * @param profile source ICC stream for the right-hand form / 오른쪽 폼의 원본 ICC 스트림
     * @return complete PDF fixture / 완성한 PDF 시험 자료
     * @throws IOException on fixture errors / 시험 자료 오류 시
     */
    private static byte[] calibratedDocument(String gray, byte[] profile) throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 40 14] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R"
                + " /Resources << /XObject << /Cal 5 0 R /Icc 6 0 R /GrayForm 9 0 R >> >> >>");
        int main = fixture.streamObject(4, "", PdfPageContentTest.ascii("/GrayForm Do /Cal Do /Icc Do"));
        String form = "/Type /XObject /Subtype /Form";
        String calRgb = "[/CalRGB << /WhitePoint [.95047 1 1.08883]"
                + " /Matrix [.4124564 .2126729 .0193339 .3575761 .7151522 .119192 .1804375 .072175 .9503041] >>]";
        int cal = fixture.streamObject(5, form + " /BBox [13 0 21 12] /Group << /S /Transparency /I true /CS /CalRGBSpace >>"
                + " /Resources << /ColorSpace << /CalRGBSpace " + calRgb + " >> /ExtGState << /Multiply 7 0 R >> >>",
                PdfPageContentTest.ascii("/CalRGBSpace cs .5 .25 .8 sc 13 0 8 12 re f /Multiply gs 13 0 8 12 re f"));
        int icc = fixture.streamObject(6, form + " /BBox [22 0 37 12] /Group << /S /Transparency /I true /CS /ICCSpace >>"
                + " /Resources << /ColorSpace << /ICCSpace [/ICCBased 8 0 R] >> /ExtGState << /Multiply 7 0 R >> >>",
                PdfPageContentTest.ascii("/ICCSpace cs .5 .25 .8 sc 22 0 15 12 re f"
                        + " /Multiply gs 22 0 8 12 re f .5 .5 .5 rg 30 0 7 12 re f"));
        int multiply = fixture.object(7, 0, "<< /Type /ExtGState /BM /Multiply >>");
        int iccStream = fixture.streamObject(8, "/N 3", profile);
        int grayForm = fixture.streamObject(9, form + " /BBox [0 0 12 12] /Group << /S /Transparency /I true /CS /GraySpace >>"
                + " /Resources << /ColorSpace << /GraySpace " + gray + " /DefaultGray [/CalGray << /WhitePoint [.95047 1 1.08883] >>] >>"
                + " /ExtGState << /Multiply 7 0 R >> >>",
                PdfPageContentTest.ascii(".5 g 0 0 12 12 re f q /Multiply gs .5 g 0 0 6 12 re f .5 .5 .5 rg 6 0 6 12 re f Q"));
        return PdfPageContentTest.complete(fixture, root, pages, page, main, cal, icc, multiply, iccStream, grayForm);
    }

    /** Builds a CMYK page with a non-isolated child and an explicit Gray group. / 비고립 자식과 명시 Gray 그룹이 있는 CMYK 쪽을 만든다.
     * @return complete PDF fixture / 완성한 PDF 시험 자료
     * @throws IOException on fixture errors / 시험 자료 오류 시
     */
    static byte[] deviceGroupsDocument() throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 40 16] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R"
                + " /Group << /S /Transparency /I false /CS /DeviceCMYK >>"
                + " /Resources << /XObject << /Nested 5 0 R /GrayForm 6 0 R >> >> >>");
        int main = fixture.streamObject(4, "", PdfPageContentTest.ascii(
                ".75 0 0 .25 k 0 0 22 12 re f /Nested Do /GrayForm Do"));
        String form = "/Type /XObject /Subtype /Form";
        int nested = fixture.streamObject(5, form + " /BBox [7 1 22 11] /Group << /S /Transparency >>"
                + " /Resources << /ExtGState << /Screen 7 0 R >> >>",
                PdfPageContentTest.ascii("/Screen gs .75 0 0 .25 k 8 2 6 8 re f .75 0 0 .25 K 3 w 18 2 m 18 10 l S"));
        int gray = fixture.streamObject(6, form + " /BBox [24 0 37 12] /Group << /S /Transparency /I true /CS /GS >>"
                + " /Resources << /ColorSpace << /GS /DeviceGray >> /ExtGState << /Multiply 8 0 R >> >>",
                PdfPageContentTest.ascii(".5 g 24 0 6 12 re f q /Multiply gs 1 0 0 rg 24 0 6 12 re f Q"
                        + " .75 0 0 .25 k 31 0 6 12 re f"));
        int screen = fixture.object(7, 0, "<< /Type /ExtGState /BM /Screen >>");
        int multiply = fixture.object(8, 0, "<< /Type /ExtGState /BM /Multiply >>");
        return PdfPageContentTest.complete(fixture, root, pages, page, main, nested, gray, screen, multiply);
    }

    /** Builds a translated form containing an isolated child and three overlapping colours. / 고립 자식과 겹치는 색 셋을 포함한 이동 폼을 만든다.
     * @return complete PDF fixture / 완성한 PDF 시험 자료
     * @throws IOException on fixture errors / 시험 자료 오류 시
     */
    static byte[] isolatedDocument() throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 80 30] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R"
                + " /Resources << /XObject << /Iso 5 0 R >> /ExtGState << /Outer 7 0 R /Screen 8 0 R >> >> >>");
        int main = fixture.streamObject(4, "", PdfPageContentTest.ascii(
                "q /Screen gs 0 0 1 rg 0 0 10 10 re f Q .8 g 10 0 60 30 re f q /Outer gs 1 0 0 1 16 6 cm /Iso Do Q"));
        String form = "/Type /XObject /Subtype /Form /Group << /S /Transparency /I true >>";
        int parent = fixture.streamObject(5, form + " /BBox [0 0 30 15] /Matrix [1 0 0 1 2 1] /Resources << /XObject << /Nested 6 0 R >> >>",
                PdfPageContentTest.ascii("1 0 0 rg 0 0 24 20 re f 0 0 1 rg 10 0 15 20 re f q 1 0 0 1 22 2 cm /Nested Do Q"));
        int child = fixture.streamObject(6, form + " /BBox [0 0 6 6] /Resources << /ExtGState << /ChildScreen 9 0 R >> >>",
                PdfPageContentTest.ascii("0 1 0 rg /ChildScreen gs -5 -5 20 20 re f"));
        int outer = fixture.object(7, 0, "<< /Type /ExtGState /BM /Multiply /ca .5 >>");
        int first = fixture.object(8, 0, "<< /Type /ExtGState /BM /Screen /ca .5 >>");
        int last = fixture.object(9, 0, "<< /Type /ExtGState /BM /Screen >>");
        return PdfPageContentTest.complete(fixture, root, pages, page, main, parent, child, outer, first, last);
    }

    /** Builds repeated non-isolated forms spanning opaque and translucent backgrounds. / 불투명 및 반투명 배경에 비고립 폼을 반복해 배치한다.
     * @return complete PDF fixture / 완성한 PDF 시험 자료
     * @throws IOException on fixture errors / 시험 자료 오류 시
     */
    static byte[] nonisolatedDocument() throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 48 18] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R"
                + " /Resources << /XObject << /G 5 0 R >> /ExtGState << /Half 7 0 R /Translucent 10 0 R >> >> >>");
        int main = fixture.streamObject(4, "", PdfPageContentTest.ascii(
                ".2 .6 .8 rg 0 0 24 18 re f q /Translucent gs 24 0 24 18 re f Q q /Half gs /G Do 1 0 0 1 24 0 cm /G Do Q"));
        String form = "/Type /XObject /Subtype /Form /Group << /S /Transparency /I false >>";
        int parent = fixture.streamObject(5, form + " /BBox [0 0 24 18] /Resources"
                + " << /XObject << /N 6 0 R >> /ExtGState << /Half 7 0 R /Times 8 0 R >> >>",
                PdfPageContentTest.ascii("q /Half gs 1 0 0 rg 0 0 14 12 re f Q q /Times gs 0 0 1 rg 8 0 14 12 re f Q /N Do"));
        int child = fixture.streamObject(6, form + " /BBox [10 4 14 9] /Resources << /ExtGState << /Screen 9 0 R >> >>",
                PdfPageContentTest.ascii("/Screen gs 0 1 0 rg 0 0 24 18 re f"));
        int half = fixture.object(7, 0, "<< /Type /ExtGState /ca .5 >>");
        int multiply = fixture.object(8, 0, "<< /Type /ExtGState /BM /Multiply /ca .5 >>");
        int screen = fixture.object(9, 0, "<< /Type /ExtGState /BM /Screen /ca .5 >>");
        int translucent = fixture.object(10, 0, "<< /Type /ExtGState /ca .4 >>");
        return PdfPageContentTest.complete(fixture, root, pages, page, main, parent, child, half, multiply, screen, translucent);
    }

    /** Builds isolated and non-isolated knockout groups with an antialiased edge and deliberate zero alpha. / 안티앨리어싱 경계와 명시 알파 0을 가진 고립 및 비고립 녹아웃 그룹을 만든다.
     * @return complete PDF fixture / 완성한 PDF 시험 자료
     * @throws IOException on fixture errors / 시험 자료 오류 시
     */
    static byte[] knockoutDocument() throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 44 20] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R"
                + " /Resources << /XObject << /I 5 0 R /N 6 0 R >> >> >>");
        int main = fixture.streamObject(4, "", PdfPageContentTest.ascii(
                ".8 g 20 0 24 20 re f /I Do q 1 0 0 1 20 0 cm /N Do Q"));
        String form = "/Type /XObject /Subtype /Form";
        int isolated = fixture.streamObject(5, form + " /BBox [0 0 20 17] /Group << /S /Transparency /I true /K true >>"
                + " /Resources << /ExtGState << /Half 8 0 R /Quarter 9 0 R /ZeroOpacity 10 0 R /ZeroShape 11 0 R >> >>",
                PdfPageContentTest.ascii("/Half gs 1 0 0 rg 0 0 15 16 re f /Quarter gs 0 0 1 rg 6.5 0 12 16 re f"
                        + " /ZeroOpacity gs 0 1 0 rg 8 3 3 7 re f /ZeroShape gs 11 3 3 7 re f"));
        int nonisolated = fixture.streamObject(6, form + " /BBox [0 0 23 17] /Group << /S /Transparency /K true >>"
                + " /Resources << /XObject << /Child 7 0 R >> >>",
                PdfPageContentTest.ascii("1 0 0 rg 0 0 20 16 re f /Child Do"));
        int child = fixture.streamObject(7, form + " /BBox [6 4 14 12] /Group << /S /Transparency >>"
                + " /Resources << /ExtGState << /Screen 12 0 R >> >>",
                PdfPageContentTest.ascii("/Screen gs 0 1 0 rg 0 0 23 17 re f"));
        int half = fixture.object(8, 0, "<< /Type /ExtGState /ca .5 >>");
        int quarter = fixture.object(9, 0, "<< /Type /ExtGState /ca .25 >>");
        int zeroOpacity = fixture.object(10, 0, "<< /Type /ExtGState /ca 0 /AIS false >>");
        int zeroShape = fixture.object(11, 0, "<< /Type /ExtGState /ca 0 /AIS true >>");
        int screen = fixture.object(12, 0, "<< /Type /ExtGState /ca .5 /BM /Screen >>");
        return PdfPageContentTest.complete(fixture, root, pages, page, main, isolated, nonisolated, child, half, quarter, zeroOpacity,
                zeroShape, screen);
    }

    /** Compares opaque page samples allowing one byte for alpha rounding. / 알파 반올림에 한 바이트를 허용하며 불투명 쪽 샘플을 비교한다.
     * @param image page raster / 쪽 래스터
     * @param x PDF sample column / PDF 샘플 열
     * @param y PDF sample row measured upward / 위로 세는 PDF 샘플 행
     * @param expected independently calculated color / 독립 계산 색
     * @param label sampling description / 샘플 설명
     */
    private static void near(BufferedImage image, int x, int y, Color expected, String label) {
        int actual = image.getRGB(x, image.getHeight() - 1 - y);
        Check.equal(255, actual >>> 24, label + " opaque media");
        // 출력 매체까지 합성한 세 프로세스 성분을 각각 확인한다.
        for (int shift = 0; shift <= 16; shift += 8) {
            int delta = (actual >>> shift & 255) - (expected.getRGB() >>> shift & 255);
            Check.isTrue(Math.abs(delta) <= 1, label + " colour shift " + shift + " difference " + delta);
        }
    }
}
