package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks PDF image stencils with solid and patterned nonstroking colours. / 단색·패턴 채우기 색을 쓰는 PDF 이미지 스텐실을 확인한다. */
public final class PdfImageStencilTest {
    /** A two-by-two stencil with marked diagonal samples at its default polarity. / 기본 극성에서 대각선 샘플에 표시가 있는 2×2 스텐실. */
    private static final byte[] MASK = { 0x40, (byte) 0x80 };
    /** Base XObject stencil dictionary fields. / 기본 XObject 스텐실 사전 항목. */
    private static final String STENCIL = "/Width 2 /Height 2 /ImageMask true";

    /** Creates image stencil tests. / 이미지 스텐실 시험을 만든다. */
    public PdfImageStencilTest() {
    }

    /** Checks the default and reversed Decode polarities over a previous drawing. / 앞서 그린 배경 위에서 기본 Decode 극성과 역극성을 확인한다.
     * @throws IOException on fixture construction or rendering failure / 시험 문서 생성 또는 그리기 실패 시
     */
    public void testDefaultAndReverseStencilPolarity() throws IOException {
        BufferedImage image = PdfMeshTest.render(fixture(), 1);
        PdfMeshTest.pixel(image, 5, 15, new Color(255, 127, 0), "default zero sample uses current red and half opacity");
        PdfMeshTest.pixel(image, 15, 15, Color.YELLOW, "default one sample leaves yellow backdrop");
        PdfMeshTest.pixel(image, 5, 5, Color.YELLOW, "unmarked bottom-left backdrop");
        PdfMeshTest.pixel(image, 15, 5, new Color(255, 127, 0), "marked bottom-right with half opacity");
        PdfMeshTest.pixel(image, 26, 15, Color.YELLOW, "reversed inline zero sample leaves backdrop");
        PdfMeshTest.pixel(image, 36, 15, Color.BLUE, "reversed inline one sample uses current blue");
        PdfMeshTest.pixel(image, 26, 5, Color.BLUE, "reversed inline one in second row");
        PdfMeshTest.pixel(image, 36, 5, Color.YELLOW, "reversed inline zero in second row");
    }

    /** Checks a tiling pattern as stencil paint and a stencil inside an uncoloured tiling cell. / 스텐실 색으로 쓰는 타일 패턴과 무색 타일 셀의 이미지 스텐실을 확인한다.
     * @throws IOException on fixture construction or rendering failure / 시험 문서 생성 또는 그리기 실패 시
     */
    public void testStencilWithTilingPatternAndInheritedColor() throws IOException {
        String operators = "/Pattern cs /Color scn q 16 0 0 16 2 2 cm /A Do Q"
                + " /PC cs 0 1 1 /Cell scn 22 2 12 16 re f";
        BufferedImage image = PdfMeshTest.render(document(STENCIL, MASK, PdfPageContentTest.ascii(operators)), 1);
        PdfMeshTest.pixel(image, 5, 15, Color.GREEN, "nonstroking pattern retains its initial document anchor");
        PdfMeshTest.pixel(image, 6, 15, Color.BLUE, "masked image contains independently repeating colours");
        PdfMeshTest.pixel(image, 15, 15, Color.WHITE, "pattern is clipped outside the stencil marks");
        PdfMeshTest.pixel(image, 24, 15, Color.CYAN, "uncoloured tile uses inherited stencil colour");
        PdfMeshTest.pixel(image, 26, 15, Color.WHITE, "uncoloured tile preserves gaps in its stencil");
    }

    /** Checks stencil dictionary contracts and the generated path limit. / 스텐실 사전 계약과 생성 경로 한도를 확인한다.
     * @throws IOException on unexpected input or output errors / 예상 밖 입출력 오류 시
     */
    public void testInvalidStencilAndComplexityLimit() throws IOException {
        reject(STENCIL + " /ColorSpace /DeviceGray", MASK, PdfException.Kind.INVALID_FORMAT, "has a ColorSpace");
        reject(STENCIL + " /BitsPerComponent 2", MASK, PdfException.Kind.INVALID_FORMAT, "must be one");
        reject(STENCIL + " /Decode [0 .5]", MASK, PdfException.Kind.INVALID_FORMAT, "stencil image Decode");
        reject(STENCIL + " /Mask 5 0 R", MASK, PdfException.Kind.INVALID_FORMAT, "stencil cannot have an image mask");
        byte[] complex = new byte[64 * 64];
        Arrays.fill(complex, (byte) 0x55);
        reject("/Width 512 /Height 64 /ImageMask true", complex, PdfException.Kind.LIMIT_EXCEEDED, "patterned stencil exceeds");
    }

    /** Checks a specific error while using an image as a patterned stencil. / 패턴 스텐실로 이미지를 사용할 때 지정한 오류를 확인한다.
     * @param dictionary image dictionary fields / 이미지 사전 항목
     * @param data decoded stencil data / 디코딩한 스텐실 데이터
     * @param kind expected error category / 기대 오류 분류
     * @param diagnostic expected error message fragment / 기대 오류 메시지 일부
     * @throws IOException on unexpected I/O failures / 예상 밖 읽기 또는 쓰기 실패 시
     */
    private static void reject(String dictionary, byte[] data, PdfException.Kind kind, String diagnostic) throws IOException {
        try {
            PdfMeshTest.render(document(dictionary, data, PdfPageContentTest.ascii("/Pattern cs /Color scn 16 0 0 16 2 2 cm /A Do")), 1);
            Check.fail("Accepted invalid PDF stencil");
        } catch (PdfException error) {
            Check.equal(kind, error.getKind(), "stencil error category");
            Check.contains(error.getMessage(), diagnostic, "stencil error diagnostic");
        }
    }

    /** Builds a stencil PDF for independent rendering comparison. / 독립 렌더링 대조용 스텐실 PDF를 만든다.
     * @return complete fixture PDF / 완성한 시험 PDF
     * @throws IOException when writing the fixture fails / 시험 문서를 기록하지 못했을 때
     */
    static byte[] fixture() throws IOException {
        ByteArrayOutputStream commands = new ByteArrayOutputStream();
        commands.write(PdfPageContentTest.ascii("1 1 0 rg 0 0 42 20 re f q /Half gs 1 0 0 rg 16 0 0 16 2 2 cm /A Do Q"
                + " q 0 0 1 rg 16 0 0 16 22 2 cm BI /W 2 /H 2 /IM true /D [1 0] ID "));
        commands.write(MASK);
        commands.write(PdfPageContentTest.ascii(" EI Q"));
        return document(STENCIL, MASK, commands.toByteArray());
    }

    /** Creates a source stencil and both coloured and uncoloured pattern resources. / 원본 스텐실과 유색·무색 패턴 리소스를 만든다.
     * @param dictionary main stencil dictionary fields / 주 스텐실 사전 항목
     * @param data packed stencil samples / 압축 스텐실 샘플
     * @param commands page contents / 쪽 콘텐츠
     * @return complete fixture PDF / 완성한 시험 PDF
     * @throws IOException on writing or encoding failure / 기록 또는 인코딩 실패 시
     */
    private static byte[] document(String dictionary, byte[] data, byte[] commands) throws IOException {
        PdfFixture fixture = new PdfFixture();
        int root = fixture.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = fixture.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 44 22] >>");
        int page = fixture.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources << /XObject << /A 5 0 R >>"
                + " /ExtGState << /Half << /ca .5 >> >> /Pattern << /Color 6 0 R /Cell 7 0 R >>"
                + " /ColorSpace << /PC [/Pattern /DeviceRGB] >> >> >>");
        int content = fixture.streamObject(4, "", commands);
        int stencil = fixture.streamObject(5, "/Type /XObject /Subtype /Image " + dictionary, data);
        String tile = "/Type /Pattern /PatternType 1 /TilingType 2 /BBox [0 0 4 4] /XStep 4 /YStep 4";
        int color = fixture.streamObject(6, tile + " /PaintType 1 /Resources << >>",
                PdfPageContentTest.ascii("0 1 0 rg 0 0 2 4 re f 0 0 1 rg 2 0 2 4 re f"));
        int cell = fixture.streamObject(7, tile + " /PaintType 2 /Resources << /XObject << /A 5 0 R >> >>",
                PdfPageContentTest.ascii("q 4 0 0 4 0 0 cm /A Do Q"));
        return PdfPageContentTest.complete(fixture, root, pages, page, content, stencil, color, cell);
    }
}
