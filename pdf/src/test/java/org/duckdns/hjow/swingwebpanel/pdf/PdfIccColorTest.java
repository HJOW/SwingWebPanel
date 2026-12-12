package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.color.ColorSpace;
import java.awt.color.ICC_Profile;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks ICC profile fallback and the device default colour remapping of PDF resources. / PDF 리소스의 ICC 프로파일 대체와 장치 기본 색 대응을 확인한다. */
public final class PdfIccColorTest {

    /** Creates the ICC colour tests. / ICC 색 시험을 만든다. */
    public PdfIccColorTest() {
    }

    /** Checks an embedded linear gray profile, a calibrated alternate and implicit CMYK fallback. / 내장 선형 회색 프로파일, 보정 대체 및 암시적 CMYK 대체를 확인한다.
     * @throws Exception on unexpected I/O errors / 예상 밖 읽기 오류 시
     */
    public void testEmbeddedProfileAndAlternates() throws Exception {
        byte[] knownGray = ICC_Profile.getInstance(ColorSpace.CS_GRAY).getData();
        PdfFixture fixture = new PdfFixture();
        int[] prefix = page(fixture, "/Profile [/ICCBased 5 0 R] /Broken [/ICCBased 6 0 R] /Four [/ICCBased 7 0 R]",
                "", "/Profile cs .5 sc 0 0 10 10 re f /Broken cs 0 sc 10 0 10 10 re f "
                + "1 sc 20 0 10 10 re f /Four cs 30 0 10 10 re f 0 1 1 0 sc 40 0 10 10 re f");
        int gray = fixture.streamObject(5, "/N 1 /Alternate /Unavailable /Filter /FlateDecode", PdfFiltersTest.deflate(knownGray));
        int damaged = fixture.streamObject(6, "/N 1 /Range [.25 .75] /Alternate [/CalGray << /WhitePoint [.9642 1 .8249] /Gamma 2 >>]"
                + " /Filter /Unsupported", new byte[] { 0, 1, 2 });
        int four = fixture.streamObject(7, "/N 4", new byte[] { 3, 4, 5 });
        BufferedImage image = render(fixture, prefix, gray, damaged, four);
        near(image, 5, new Color(188, 188, 188), "embedded gray profile used instead of unavailable Alternate");
        near(image, 15, new Color(71, 71, 71), "lower ICC Range passed to calibrated Alternate");
        near(image, 25, new Color(198, 198, 198), "upper ICC Range passed to calibrated Alternate");
        near(image, 35, Color.WHITE, "ICCBased defaults to zero in all four components");
        near(image, 45, Color.RED, "implicit DeviceCMYK alternate");
    }

    /** Verifies implicit and explicit device selection, CMYK initialization and form resources. / 암시적·명시적 장치 선택, CMYK 초기값 및 폼 리소스를 확인한다.
     * @throws Exception on unexpected I/O errors / 예상 밖 읽기 오류 시
     */
    public void testDefaultSpacesAndResourceScope() throws Exception {
        PdfFixture fixture = new PdfFixture();
        int[] prefix = page(fixture, "/DefaultGray [/CalGray << /WhitePoint [.9642 1 .8249] /Gamma 2 >>]"
                + " /DefaultRGB [/CalRGB << /WhitePoint [.95045593 1 1.08905775] /Matrix"
                + " [.412391 .212639 .019331 .357584 .715169 .119195 .180481 .072192 .950532] >>]"
                + " /DefaultCMYK [/ICCBased 5 0 R]", "/XObject << /Own 6 0 R /Legacy 7 0 R >>",
                ".5 g 0 0 10 10 re f .5 0 0 rg 10 0 10 10 re f /DeviceRGB cs .5 0 0 sc 20 0 10 10 re f "
                + "/DeviceCMYK cs 30 0 10 10 re f 0 1 1 0 k 40 0 10 10 re f "
                + "/DeviceGray CS .5 SC 2 w 51 5 m 59 5 l S /Own Do /Legacy Do");
        int cmyk = fixture.streamObject(5, "/N 4 /Alternate /DeviceCMYK", new byte[0]);
        int own = fixture.streamObject(6, "/Subtype /Form /BBox [60 0 70 10] /Resources << >>",
                PdfPageContentTest.ascii(".5 g 60 0 10 10 re f"));
        int legacy = fixture.streamObject(7, "/Subtype /Form /BBox [70 0 80 10]",
                PdfPageContentTest.ascii(".5 g 70 0 10 10 re f"));
        BufferedImage image = render(fixture, prefix, cmyk, own, legacy);
        near(image, 5, new Color(137, 137, 137), "DefaultGray for g");
        near(image, 15, new Color(188, 0, 0), "DefaultRGB for rg");
        near(image, 25, new Color(188, 0, 0), "DefaultRGB for cs");
        near(image, 35, Color.BLACK, "remapped DeviceCMYK starts at K equal to one");
        near(image, 45, Color.RED, "ICCBased's device alternate does not remap itself");
        near(image, 55, new Color(137, 137, 137), "DefaultGray for stroking");
        near(image, 65, new Color(128, 128, 128), "form's own resource dictionary excludes page defaults");
        near(image, 75, new Color(137, 137, 137), "legacy form uses page defaults");
    }

    /** Rejects mismatched, disallowed and cyclic substitutes. / 성분 수가 다르거나 허용하지 않거나 순환하는 대체를 거부한다.
     * @throws Exception on unexpected I/O errors / 예상 밖 읽기 오류 시
     */
    public void testInvalidReplacements() throws Exception {
        reject("/DefaultRGB /Alias /Alias /DefaultRGB", "0 0 0 rg", "Cyclic PDF colour space");
        reject("/DefaultGray /DeviceRGB", "0 g", "Incompatible PDF colour space /DefaultGray");
        reject("/DefaultRGB [/Lab << /WhitePoint [.9642 1 .8249] >>]", "0 0 0 rg", "Incompatible PDF colour space /DefaultRGB");
        reject("/I [/ICCBased 5 0 R]", "/I cs", "alternate component count");
    }

    /** Writes the catalog, page and main content objects used by the fixtures. / 시험 문서에서 사용할 카탈로그와 쪽 및 주 콘텐츠 객체를 쓴다.
     * @param fixture destination PDF builder / 대상 PDF 작성기
     * @param colors colour-space resource entries / 색 공간 리소스 항목
     * @param resources other resource groups / 다른 리소스 그룹
     * @param content main page commands / 주 쪽 명령
     * @return object offsets for the first four objects / 처음 네 객체의 오프셋
     * @throws IOException if fixture encoding fails / 시험 문서 인코딩에 실패했을 때
     */
    private static int[] page(PdfFixture fixture, String colors, String resources, String content) throws IOException {
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 90 20] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R"
                + " /Resources << /ColorSpace << " + colors + " >> " + resources + " >> >>");
        int commands = fixture.streamObject(4, "", PdfPageContentTest.ascii(content));
        return new int[] { root, pages, page, commands };
    }

    /** Closes the source after rendering the first page. / 첫 쪽을 그린 뒤 입력 문서를 닫는다.
     * @param fixture PDF builder / PDF 작성기
     * @param prefix offsets of first four objects / 처음 네 객체의 오프셋
     * @param additional remaining object offsets / 나머지 객체 오프셋
     * @return rendered page / 그린 쪽
     * @throws IOException if rendering fails / 그리기에 실패했을 때
     */
    private static BufferedImage render(PdfFixture fixture, int[] prefix, int... additional) throws IOException {
        int[] offsets = new int[prefix.length + additional.length];
        System.arraycopy(prefix, 0, offsets, 0, prefix.length);
        System.arraycopy(additional, 0, offsets, prefix.length, additional.length);
        PdfFile file = PdfPageContentTest.document(fixture, offsets);
        try {
            return new PdfPageRenderer(file).render(0, 1);
        } finally {
            file.close();
        }
    }

    /** Compares mid-row pixels within one unit per channel. / 가운데 행의 화소를 채널당 한 단위 안에서 비교한다.
     * @param image rendered PDF page / 그린 PDF 쪽
     * @param x horizontal pixel coordinate / 가로 화소 좌표
     * @param expected expected sRGB colour / 기대하는 sRGB 색
     * @param detail assertion description / 확인 항목 설명
     */
    private static void near(BufferedImage image, int x, Color expected, String detail) {
        Color color = new Color(image.getRGB(x, image.getHeight() - 6));
        Check.isTrue(Math.abs(color.getRed() - expected.getRed()) <= 1 && Math.abs(color.getGreen() - expected.getGreen()) <= 1
                && Math.abs(color.getBlue() - expected.getBlue()) <= 1, detail + " expected " + expected + " but got " + color);
    }

    /** Checks a typed colour replacement failure. / 색 대체 실패의 오류 유형을 확인한다.
     * @param colors colour resource entries / 색 리소스 항목
     * @param content page operator stream / 쪽 연산 스트림
     * @param diagnostic expected diagnostic fragment / 기대한 진단 일부
     * @throws IOException on unexpected I/O errors / 예상 밖 읽기 오류 시
     */
    private static void reject(String colors, String content, String diagnostic) throws IOException {
        PdfFixture fixture = new PdfFixture();
        int[] prefix = page(fixture, colors, "", content);
        int profile = fixture.streamObject(5, "/N 3 /Alternate /DeviceGray", new byte[0]);
        try {
            render(fixture, prefix, profile);
            Check.fail("Invalid PDF colour replacement accepted");
        } catch (PdfException e) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, e.getKind(), "colour replacement failure category");
            Check.contains(e.getMessage(), diagnostic, "colour replacement failure diagnostic");
        }
    }
}
