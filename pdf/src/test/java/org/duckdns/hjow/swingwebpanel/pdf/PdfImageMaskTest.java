package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks PDF images carrying explicit binary masks or colour keys. / 명시 이진 마스크 또는 색 키가 있는 PDF 이미지를 확인한다. */
public final class PdfImageMaskTest {
    /** One red RGB image sample. / 빨간 RGB 이미지 샘플 하나. */
    private static final byte[] RED = { -1, 0, 0 };
    /** Base image layout with one RGB sample. / RGB 샘플 하나를 가진 원본 이미지 배치. */
    private static final String RGB = "/Width 1 /Height 1 /BitsPerComponent 8 /ColorSpace /DeviceRGB";
    /** Two-by-two explicit mask with a diagonal mark. / 대각선을 표시하는 2×2 명시 마스크. */
    private static final byte[] DIAGONAL = { 0x40, (byte) 0x80 };
    /** Stencil layout that overlays the base unit square. / 원본 단위 사각형과 겹치는 스텐실 배치. */
    private static final String STENCIL = "/Width 2 /Height 2 /ImageMask true";

    /** Creates the image mask tests. / 이미지 마스크 시험을 만든다. */
    public PdfImageMaskTest() {
    }

    /** Checks different resolutions, a clip, and stitching between device tiles. / 다른 해상도, 자르기 및 장치 타일 사이의 연결을 확인한다.
     * @throws IOException on read or rendering failure / 읽기 또는 그리기 실패 시
     */
    public void testExplicitMaskKeepsIndependentResolution() throws IOException {
        BufferedImage image = PdfMeshTest.render(fixture(), 1);
        PdfMeshTest.pixel(image, 15, 105, new Color(255, 127, 0), "one red base pixel is visible in the upper-left mask quarter");
        PdfMeshTest.pixel(image, 15, 20, Color.YELLOW, "bottom-left mask quarter is transparent");
        PdfMeshTest.pixel(image, 155, 105, Color.YELLOW, "upper-right mask quarter is transparent");
        PdfMeshTest.pixel(image, 155, 20, new Color(255, 127, 0), "bottom-right mask quarter reveals the same red sample");
        PdfMeshTest.pixel(image, 100, 105, new Color(255, 127, 0), "last device column in the first mask tile");
        PdfMeshTest.pixel(image, 101, 105, new Color(255, 127, 0), "first device column in the next mask tile");
        PdfMeshTest.pixel(image, 193, 20, Color.YELLOW, "existing clip constrains the masked image");
    }

    /** Checks that the requested interpolation operates on the mask independently of its base. / 요청한 보간이 원본과 독립적으로 마스크에 적용되는지 확인한다.
     * @throws IOException on read or rendering failure / 읽기 또는 그리기 실패 시
     */
    public void testInterpolateExplicitMaskSamples() throws IOException {
        String mask = "/Width 2 /Height 1 /ImageMask true /Interpolate true";
        BufferedImage image = PdfMeshTest.render(document(RGB + " /Mask 6 0 R", RED, mask, new byte[] { 0x40 },
                "q 16 0 0 8 2 2 cm /A Do Q"), 1);
        PdfMeshTest.pixel(image, 3, 5, Color.RED, "mark on the left remains red");
        PdfMeshTest.pixel(image, 16, 5, Color.WHITE, "right remains transparent");
        int center = image.getRGB(10, image.getHeight() - 6) >> 8 & 255;
        Check.isTrue(center > 90 && center < 165, "mask transitions smoothly with its own interpolation");
    }

    /** Checks that inclusive colour keys match all components before applying Decode. / 포함 색 키가 Decode 적용 전 모든 성분과 일치해야 함을 확인한다.
     * @throws IOException if opening or rendering fails / 열기 또는 그리기 실패 시
     */
    public void testColorKeyUsesOriginalSampleValues() throws IOException {
        String main = "/Width 4 /Height 1 /BitsPerComponent 8 /ColorSpace /DeviceGray /Decode [1 0] /Mask [0 64]";
        BufferedImage gray = PdfMeshTest.render(document(main, new byte[] { 0, 64, (byte) 128, -1 }, STENCIL, DIAGONAL,
                "0 1 0 rg 0 0 25 16 re f q 16 0 0 8 2 2 cm /A Do Q"), 1);
        PdfMeshTest.pixel(gray, 3, 5, Color.GREEN, "original zero matches the lower endpoint before Decode");
        PdfMeshTest.pixel(gray, 7, 5, Color.GREEN, "original 64 matches the inclusive upper endpoint");
        PdfMeshTest.pixel(gray, 11, 5, new Color(127, 127, 127), "128 remains after Decode and colour key");
        PdfMeshTest.pixel(gray, 15, 5, Color.BLACK, "decoded zero came from an unmasked original sample");
        String rgb = RGB.replace("Width 1", "Width 2") + " /Mask [0 0 0 0 0 0]";
        BufferedImage all = PdfMeshTest.render(document(rgb, new byte[] { 0, 0, 0, 0, -1, 0 }, STENCIL, DIAGONAL,
                "1 0 1 rg 0 0 25 16 re f q 16 0 0 8 2 2 cm /A Do Q"), 1);
        PdfMeshTest.pixel(all, 3, 5, Color.MAGENTA, "all three components match the colour key");
        PdfMeshTest.pixel(all, 15, 5, Color.GREEN, "a single unmatched component keeps the sample opaque");
    }

    /** Rejects wrongly shaped keys and invalid or recursive subsidiary images. / 형태가 잘못된 색 키와 오류 또는 순환을 가진 부속 이미지를 거부한다.
     * @throws IOException on unexpected I/O errors / 예상 밖 입출력 오류 시
     */
    public void testRejectInvalidImageMasks() throws IOException {
        reject(RGB + " /Mask [0 0]", STENCIL, "colour key component count");
        reject(RGB + " /Mask [1 0 0 0 0 0]", STENCIL, "Reversed PDF image colour key range");
        reject(RGB + " /Mask [0 256 0 0 0 0]", STENCIL, "Invalid PDF image colour key sample");
        reject(RGB + " /Mask 5 0 R", STENCIL, "Cyclic PDF image mask reference");
        reject(RGB + " /Mask 6 0 R", STENCIL + " /Mask 5 0 R", "Nested PDF image masks are invalid");
        reject(RGB + " /Mask 6 0 R", RGB, "Explicit PDF image mask must be a stencil");
    }

    /** Expects the image renderer to diagnose a malformed mask. / 이미지 렌더러가 잘못된 마스크 오류를 검출하는지 확인한다.
     * @param main primary image dictionary / 주 이미지 사전
     * @param mask subsidiary image dictionary / 부속 이미지 사전
     * @param diagnostic expected diagnostic fragment / 기대 진단 일부
     * @throws IOException on unexpected I/O errors / 예상 밖 입출력 오류 시
     */
    private static void reject(String main, String mask, String diagnostic) throws IOException {
        try {
            PdfMeshTest.render(document(main, RED, mask, DIAGONAL, "/A Do"), 1);
            Check.fail("Accepted invalid PDF explicit mask");
        } catch (PdfException error) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, error.getKind(), "mask error category");
            Check.contains(error.getMessage(), diagnostic, "mask diagnostic");
        }
    }

    /** Builds an explicit mask fixture for an independent PDF renderer. / 독립 PDF 렌더러와 대조할 명시 마스크 시험 문서를 만든다.
     * @return complete fixture PDF bytes / 완성한 시험 PDF 바이트
     * @throws IOException on writing failure / 기록 실패 시
     */
    static byte[] fixture() throws IOException {
        return document(RGB + " /Mask 6 0 R", RED, STENCIL, DIAGONAL,
                "1 1 0 rg 0 0 220 140 re f q /Half gs 5 0 185 140 re W n 200 0 0 120 5 5 cm /A Do Q");
    }

    /** Builds a page with a primary image and a subsidiary image stream. / 주 이미지와 부속 이미지 스트림이 있는 쪽을 만든다.
     * @param main primary dictionary fields / 주 이미지 사전 항목
     * @param mainData primary samples / 주 이미지 샘플
     * @param mask subsidiary dictionary fields / 부속 이미지 사전 항목
     * @param maskData subsidiary samples / 부속 이미지 샘플
     * @param commands page commands / 쪽 명령
     * @return complete fixture PDF bytes / 완성한 시험 PDF 바이트
     * @throws IOException if fixture writing fails / 시험 문서 기록 실패 시
     */
    static byte[] document(String main, byte[] mainData, String mask, byte[] maskData, String commands) throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 220 140] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources << /XObject << /A 5 0 R >>"
                + " /ExtGState << /Half << /ca .5 >> >> >> >>");
        int content = fixture.streamObject(4, "", PdfPageContentTest.ascii(commands));
        int base = fixture.streamObject(5, "/Type /XObject /Subtype /Image " + main, mainData);
        int subsidiary = fixture.streamObject(6, "/Type /XObject /Subtype /Image " + mask, maskData);
        return PdfPageContentTest.complete(fixture, root, pages, page, content, base, subsidiary);
    }
}
