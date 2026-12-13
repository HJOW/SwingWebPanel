package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.geom.PathIterator;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies local Type 1 outlines, Flex, seac and embedded font rendering. / 지역 Type 1 외곽선·Flex·seac 및 내장 글꼴 렌더링을 검증한다. */
public final class PdfType1OutlineTest {
    /** Creates Type 1 outline tests. / Type 1 외곽선 시험을 만든다. */
    public PdfType1OutlineTest() {
    }

    /** Checks an encrypted font's actual outline and PDF width override in a page render. / 쪽 그리기에서 암호화한 글꼴의 실제 외곽선과 PDF 폭 대체를 확인한다.
     * @throws IOException if the fixture cannot be parsed or rendered / 시험 자료를 해석하거나 그릴 수 없을 때
     */
    public void testEmbeddedType1OutlineAndPdfWidths() throws IOException {
        BufferedImage image = PdfMeshTest.render(inlineType1Document(850), 1);
        pixel(image, 8, 9, Color.BLACK, "synthetic embedded glyph origin");
        pixel(image, 15, 9, Color.BLACK, "right side of the embedded square");
        pixel(image, 18, 9, Color.WHITE, "gap before the next declared advance");
        pixel(image, 23, 9, Color.BLACK, "second square starts at the PDF width");
        pixel(image, 32, 9, Color.BLACK, "second square keeps the embedded outline");
        pixel(image, 34, 9, Color.WHITE, "outside both glyphs");
    }

    /** Checks the two unhinted curves from the Adobe Flex example. / Adobe Flex 예제의 힌트 미적용 곡선 두 개를 확인한다.
     * @throws IOException on invalid fixture or charstring errors / 시험 자료 또는 charstring 오류 시
     */
    public void testFlexCurvesAndReturnPoint() throws IOException {
        ByteArrayOutputStream program = start(700);
        op(program, 21, 100, 100);
        escape(program, 16, 0, 1);
        int[][] deltas = { { 50, 0 }, { -35, 0 }, { 10, 10 }, { 25, 0 }, { 25, 0 }, { 10, -10 }, { 15, 0 } };
        // 첫 참조점과 두 베지어 곡선의 연속 제어점을 Flex 서브루틴에 보낸다.
        for (int[] delta : deltas) {
            op(program, 21, delta);
            escape(program, 16, 0, 2);
        }
        escape(program, 16, 50, 200, 100, 3, 0);
        escape(program, 17);
        escape(program, 17);
        escape(program, 33);
        op(program, 5, 0, 30);
        op(program, 14);
        PdfType1Program font = parsed(program.toByteArray(), null);
        PdfFont.Glyph glyph = PdfType1Outline.glyph(font, "A", null, 0);
        PathIterator path = glyph.outline.getPathIterator(null);
        double[] positions = new double[6];
        Check.equal(PathIterator.SEG_MOVETO, path.currentSegment(positions), "Flex starting point");
        path.next();
        Check.equal(PathIterator.SEG_CUBICTO, path.currentSegment(positions), "first Flex curve");
        Check.isTrue(Math.abs(positions[4] - .15) < 1e-12 && Math.abs(positions[5] - .11) < 1e-12, "first curve endpoint");
        path.next();
        Check.equal(PathIterator.SEG_CUBICTO, path.currentSegment(positions), "second Flex curve");
        Check.isTrue(Math.abs(positions[4] - .20) < 1e-12 && Math.abs(positions[5] - .10) < 1e-12, "second curve endpoint");
        path.next();
        Check.equal(PathIterator.SEG_LINETO, path.currentSegment(positions), "line after setcurrentpoint");
        Check.isTrue(Math.abs(positions[0] - .20) < 1e-12 && Math.abs(positions[1] - .13) < 1e-12, "relative point after Flex");
    }

    /** Checks standard glyph components and a bounded recursive local subroutine. / 표준 글리프 구성 요소와 한도 있는 지역 서브루틴 재귀를 확인한다.
     * @throws IOException when a fixture or expected outline cannot be read / 시험 자료 또는 기대 외곽선을 읽을 수 없을 때
     */
    public void testAccentedCompositionAndRecursiveSubroutine() throws IOException {
        ByteArrayOutputStream base = start(700);
        square(base, 500);
        op(base, 14);
        PdfType1Program font = parsed(base.toByteArray(), null);
        ByteArrayOutputStream mark = start(400);
        square(mark, 100);
        op(mark, 14);
        font.glyphs.put("acute", mark.toByteArray());
        ByteArrayOutputStream accented = start(700);
        escape(accented, 6, 0, 300, 600, 65, 194);
        font.glyphs.put("Aacute", accented.toByteArray());
        PdfFont.Glyph glyph = PdfType1Outline.glyph(font, "Aacute", null, 0);
        Check.isTrue(glyph.outline.contains(.2, .2), "seac preserves the base outline");
        Check.isTrue(glyph.outline.contains(.35, .65), "seac translates the accent");
        Check.isTrue(Math.abs(glyph.advance - .7) < 1e-12, "seac preserves the advance");
        ByteArrayOutputStream looping = new ByteArrayOutputStream();
        op(looping, 10, 0);
        op(looping, 11);
        ByteArrayOutputStream caller = start(700);
        op(caller, 10, 0);
        op(caller, 14);
        try {
            PdfType1Outline.glyph(parsed(caller.toByteArray(), looping.toByteArray()), "A", null, 0);
            Check.fail("accepted recursive Type 1 subroutine");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), "recursion", "Type 1 recursion diagnostic");
        }
    }

    /** Builds a PDF with a synthetic Type 1 square glyph and a distinct declared advance. / 합성 Type 1 정사각형 글리프와 다른 선언 폭을 가진 PDF를 만든다.
     * @param width PDF text width in thousand-unit space / 1,000 단위 공간의 PDF 텍스트 폭
     * @return complete PDF fixture / 완성한 PDF 시험 자료
     * @throws IOException on fixture errors / 시험 자료 오류 시
     */
    static byte[] inlineType1Document(int width) throws IOException {
        ByteArrayOutputStream glyph = start(700);
        op(glyph, 10, 0);
        op(glyph, 14);
        ByteArrayOutputStream subroutine = new ByteArrayOutputStream();
        square(subroutine, 500);
        op(subroutine, 11);
        PdfType1ProgramTest.Parts parts = PdfType1ProgramTest.font(glyph.toByteArray(), subroutine.toByteArray(), 4, false);
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /Count 1 /Kids [3 0 R] /MediaBox [0 0 40 22] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Contents 4 0 R /Resources << /Font << /T 5 0 R >> >> >>");
        int content = pdf.streamObject(4, "", PdfPageContentTest.ascii("BT /T 20 Tf 6 6 Td (AA) Tj ET"));
        int font = pdf.object(5, 0, "<< /Type /Font /Subtype /Type1 /BaseFont /TestTypeOne /FirstChar 65 /LastChar 65 /Widths ["
                + width + "] /FontDescriptor 6 0 R >>");
        int descriptor = pdf.object(6, 0, "<< /Type /FontDescriptor /FontName /TestTypeOne /Flags 32 /FontBBox [0 0 850 850]"
                + " /ItalicAngle 0 /Ascent 850 /Descent 0 /CapHeight 500 /StemV 500 /FontFile 7 0 R >>");
        int data = pdf.streamObject(7, parts.entries() + " /Filter /FlateDecode", PdfFiltersTest.deflate(parts.bytes));
        return PdfPageContentTest.complete(pdf, root, pages, page, content, font, descriptor, data);
    }

    /** Assembles and reads a font containing one decoded glyph and optional subroutine. / 디코딩한 글리프 하나와 선택 서브루틴이 있는 글꼴을 구성해 읽는다.
     * @param glyph raw character outline bytes / 원시 문자 외곽선 바이트
     * @param subroutine optional routine bytes / 선택 서브루틴 바이트
     * @return parsed program / 해석한 프로그램
     * @throws IOException on fixture errors / 시험 자료 오류 시
     */
    private static PdfType1Program parsed(byte[] glyph, byte[] subroutine) throws IOException {
        PdfType1ProgramTest.Parts parts = PdfType1ProgramTest.font(glyph, subroutine, 4, false);
        return PdfType1Program.parse(parts.bytes, parts.clear, parts.encrypted, 0);
    }

    /** Starts a charstring with zero sidebearing and the given design width. / 사이드베어링 0과 지정 설계 폭으로 charstring을 시작한다.
     * @param width design-space advance / 설계 공간 전진 폭
     * @return program buffer / 프로그램 버퍼
     */
    private static ByteArrayOutputStream start(int width) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        op(buffer, 13, 0, width);
        return buffer;
    }

    /** Draws a square by relative moves and lines. / 상대 이동·직선으로 정사각형을 그린다.
     * @param buffer program to append to / 덧붙일 프로그램
     * @param side width and height in design coordinates / 설계 좌표의 너비와 높이
     */
    private static void square(ByteArrayOutputStream buffer, int side) {
        op(buffer, 21, 0, 0);
        op(buffer, 6, side);
        op(buffer, 7, side);
        op(buffer, 6, -side);
        op(buffer, 9);
    }

    /** Appends operands and an ordinary operator. / 피연산자와 일반 연산자를 덧붙인다.
     * @param buffer destination program buffer / 대상 프로그램 버퍼
     * @param opcode ordinary instruction code / 일반 명령 코드
     * @param values signed operands to precede the instruction / 명령 앞에 둘 부호 있는 피연산자
     */
    private static void op(ByteArrayOutputStream buffer, int opcode, int... values) {
        operands(buffer, values);
        buffer.write(opcode);
    }

    /** Appends operands and an escaped operator. / 피연산자와 이스케이프 연산자를 덧붙인다.
     * @param buffer destination program buffer / 대상 프로그램 버퍼
     * @param opcode escaped instruction code / 이스케이프 명령 코드
     * @param values signed operands to precede the instruction / 명령 앞에 둘 부호 있는 피연산자
     */
    private static void escape(ByteArrayOutputStream buffer, int opcode, int... values) {
        operands(buffer, values);
        buffer.write(12);
        buffer.write(opcode);
    }

    /** Emits the short Type 1 integer forms for fixed fixture values. / 고정 시험 값에 짧은 Type 1 정수 형식을 기록한다.
     * @param buffer destination program buffer / 대상 프로그램 버퍼
     * @param values signed operand values / 부호 있는 피연산자 값
     */
    private static void operands(ByteArrayOutputStream buffer, int[] values) {
        // -107~107에는 1바이트 형식을 쓰고 이 시험의 나머지 값은 2바이트로 기록한다.
        for (int value : values) {
            if (value >= -107 && value <= 107) {
                buffer.write(value + 139);
            } else {
                int magnitude = Math.abs(value) - 108;
                buffer.write((value < 0 ? 251 : 247) + magnitude / 256);
                buffer.write(magnitude & 255);
            }
        }
    }

    /** Compares an opaque interior PDF pixel. / 불투명 PDF 내부 화소를 비교한다.
     * @param image rendered page / 렌더한 쪽
     * @param x horizontal PDF coordinate / PDF 가로 좌표
     * @param y vertical PDF coordinate / PDF 세로 좌표
     * @param expected expected colour / 예상 색
     * @param detail location description / 위치 설명
     */
    private static void pixel(BufferedImage image, int x, int y, Color expected, String detail) {
        Check.equal(expected.getRGB(), image.getRGB(x, image.getHeight() - 1 - y), detail);
    }
}
