package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks image SMask opacity and colour recovery through Matte. / 이미지 SMask의 불투명도와 Matte를 통한 색 복원을 확인한다. */
public final class PdfSoftImageMaskTest {
    /** Required fields shared by the validation base cases. / 기본 검증 입력의 공용 필수 항목. */
    private static final String SAMPLE = "/Width 1 /Height 1 /BitsPerComponent 8 /ColorSpace /DeviceRGB";
    /** A one-sample opacity image definition. / 샘플 하나가 있는 불투명도 이미지 정의. */
    private static final String OPACITY = "/Width 1 /Height 1 /BitsPerComponent 8 /ColorSpace /DeviceGray";

    /** Creates the soft image mask tests. / 소프트 이미지 마스크 시험을 만든다. */
    public PdfSoftImageMaskTest() {
    }

    /** Checks independent mask resolution, reversed Decode, and SMask priority. / 독립 마스크 해상도, Decode 역극성과 SMask 우선을 확인한다.
     * @throws IOException on image parsing or rendering errors / 이미지 해석 또는 그리기 오류 시
     */
    public void testSoftOpacityUsesItsOwnResolutionAndOverridesMask() throws IOException {
        String base = SAMPLE + " /Mask 5 0 R /SMask 6 0 R";
        String alpha = "/Width 3 /Height 1 /ColorSpace /DeviceGray /BitsPerComponent 8 /Decode [1 0]";
        byte[] fixture = PdfImageMaskTest.document(base, new byte[] { -1, 0, 0 }, alpha, new byte[] { -1, 127, 0 },
                "q 18 0 0 8 2 2 cm /A Do Q");
        BufferedImage image = PdfMeshTest.render(fixture, 1);
        PdfMeshTest.pixel(image, 5, 5, Color.WHITE, "decoded alpha zero keeps the white backdrop");
        PdfMeshTest.pixel(image, 11, 5, new Color(255, 127, 127), "middle gray gives half opacity without colour conversion");
        PdfMeshTest.pixel(image, 17, 5, Color.RED, "decoded alpha one paints the full colour despite the old Mask entry");
    }

    /** Checks that Matte unblends the original components after Decode and before painting. / Matte가 Decode 적용 뒤 그리기 전에 원래 성분을 복원하는지 확인한다.
     * @throws IOException on image parsing or rendering errors / 이미지 해석 또는 그리기 오류 시
     */
    public void testMatteRecoversOriginalComponentColors() throws IOException {
        BufferedImage image = PdfMeshTest.render(fixture(), 1);
        PdfMeshTest.pixel(image, 5, 5, Color.WHITE, "zero opacity needs no recovery and paints nothing");
        PdfMeshTest.pixel(image, 11, 5, new Color(255, 127, 127), "remove the blue matte to recover red before applying opacity");
        PdfMeshTest.pixel(image, 17, 5, Color.GREEN, "unit opacity keeps the decoded source colour");
        PdfMeshTest.pixel(image, 11, 15, Color.WHITE, "soft-mask image respects the base unit square");
    }

    /** Checks 16-bit source opacity and the caller's nonstroking alpha. / 16비트 원본 불투명도와 호출자의 채우기 알파를 확인한다.
     * @throws IOException on image parsing or rendering errors / 이미지 해석 또는 그리기 오류 시
     */
    public void testSixteenBitOpacityAndCurrentAlpha() throws IOException {
        String alpha = OPACITY.replace("Component 8", "Component 16");
        byte[] pdf = PdfImageMaskTest.document(SAMPLE + " /SMask 6 0 R", new byte[] { 0, 0, -1 }, alpha,
                new byte[] { (byte) 128, 0 }, "/Half gs 16 0 0 8 2 2 cm /A Do");
        BufferedImage image = PdfMeshTest.render(pdf, 1);
        PdfMeshTest.pixel(image, 5, 5, new Color(191, 191, 255), "soft alpha is multiplied by the current constant alpha");
    }

    /** Rejects invalid opacity images, matte ranges and geometry. / 잘못된 불투명도 이미지, 배경색 범위와 영역을 거부한다.
     * @throws IOException on unexpected I/O errors / 예상 밖 입출력 오류 시
     */
    public void testRejectInvalidSoftMaskDefinitions() throws IOException {
        reject(OPACITY.replace("DeviceGray", "DeviceRGB"), new byte[] { 0, 0, 0 }, "requires DeviceGray");
        reject("/Width 1 /Height 1 /ImageMask true", new byte[] { 0 }, "cannot be a stencil");
        reject(OPACITY + " /Mask 5 0 R", new byte[] { 1 }, "Nested PDF image masks");
        reject(OPACITY + " /Matte [0 0 2]", new byte[] { 1 }, "Matte component out of range");
        reject(OPACITY.replace("Width 1", "Width 2") + " /Matte [0 0 0]", new byte[] { 0, 1 }, "must match base dimensions");
    }

    /** Builds a source image encoded against a blue matte at zero, half and full opacity. / 알파 0·절반·전부에서 파란 배경색과 사전 합성한 원본 이미지를 만든다.
     * @return PDF bytes for unit and independent reference rendering / 단위 시험과 독립 대조 렌더링에 쓸 PDF 바이트
     * @throws IOException if fixture encoding fails / 시험 문서를 인코딩하지 못했을 때
     */
    static byte[] fixture() throws IOException {
        String base = "/Width 3 /Height 1 /BitsPerComponent 8 /ColorSpace /DeviceRGB /Decode [1 0 0 1 0 1] /SMask 6 0 R";
        String alpha = "/Width 3 /Height 1 /BitsPerComponent 8 /ColorSpace /DeviceGray /Matte [0 0 1]";
        byte[] blended = { -1, 0, -1, 127, 0, 127, -1, -1, 0 };
        return PdfImageMaskTest.document(base, blended, alpha, new byte[] { 0, (byte) 128, -1 }, "q 18 0 0 8 2 2 cm /A Do Q");
    }

    /** Checks a specific parser failure in a soft-mask dictionary or raster. / 소프트 마스크 사전 또는 이미지의 지정한 해석 오류를 확인한다.
     * @param alpha subsidiary image dictionary / 부속 이미지 사전
     * @param samples raw subsidiary image bytes / 부속 이미지 원본 바이트
     * @param diagnostic expected message fragment / 기대 메시지 일부
     * @throws IOException on unexpected I/O errors / 예상 밖 입출력 오류 시
     */
    private static void reject(String alpha, byte[] samples, String diagnostic) throws IOException {
        try {
            byte[] pdf = PdfImageMaskTest.document(SAMPLE + " /SMask 6 0 R", new byte[] { 0, 0, 0 }, alpha, samples, "/A Do");
            PdfMeshTest.render(pdf, 1);
            Check.fail("Accepted invalid PDF soft-mask image");
        } catch (PdfException error) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, error.getKind(), "soft mask error category");
            Check.contains(error.getMessage(), diagnostic, "soft mask diagnostic");
        }
    }
}
