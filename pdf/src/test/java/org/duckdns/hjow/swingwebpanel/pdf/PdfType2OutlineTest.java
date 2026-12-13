package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.geom.PathIterator;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies Type 2 path, hint and subroutine execution in CFF1. / CFF1 Type 2 경로·힌트·서브루틴 실행을 검증한다. */
public final class PdfType2OutlineTest {
    /** Creates Type 2 outline tests. / Type 2 외곽선 시험을 만든다. */
    public PdfType2OutlineTest() {
    }

    /** Matches width, line points and a cubic after both kinds of subroutine calls. / 두 종류 서브루틴 호출 이후 폭·직선 점·3차 곡선을 비교한다.
     * @throws IOException if the synthetic font cannot be read / 합성 글꼴을 읽을 수 없을 때
     */
    public void testWidthHintsCurvesAndSubroutines() throws IOException {
        ByteArrayOutputStream charstring = new ByteArrayOutputStream();
        op(charstring, 1, 120, 0, 20);
        op(charstring, 3, 40, 30);
        op(charstring, 19);
        charstring.write(0xC0);
        op(charstring, 20);
        charstring.write(0x40);
        op(charstring, 21, 100, 200);
        op(charstring, 6, 50, 25);
        op(charstring, 10, -107);
        op(charstring, 29, -107);
        op(charstring, 14);
        ByteArrayOutputStream local = new ByteArrayOutputStream();
        op(local, 5, 50, -25);
        op(local, 11);
        ByteArrayOutputStream global = new ByteArrayOutputStream();
        op(global, 31, 50, 10, 30, 40, 25);
        op(global, 11);
        PdfCffProgram font = font(new byte[][] { { 14 }, charstring.toByteArray() },
                new byte[][] { global.toByteArray() }, new byte[][] { local.toByteArray() }, null);
        PdfFont.Glyph glyph = PdfType2Outline.glyph(font, 1, null);
        closeTo(.620, glyph.advance, "width operand adds nominal width before the first stem");
        PathIterator path = glyph.outline.getPathIterator(null);
        point(path, PathIterator.SEG_MOVETO, 0, .100, .200, "initial relative move");
        point(path, PathIterator.SEG_LINETO, 0, .150, .200, "horizontal displacement");
        point(path, PathIterator.SEG_LINETO, 0, .150, .225, "vertical displacement follows a horizontal displacement");
        point(path, PathIterator.SEG_LINETO, 0, .200, .200, "local subroutine appends a line");
        point(path, PathIterator.SEG_CUBICTO, 4, .285, .270, "global subroutine sets the curve endpoint");
        Check.equal(PathIterator.SEG_CLOSE, path.currentSegment(new double[6]), "endchar closes the contour");
    }

    /** Verifies curve variants and the design width of an empty glyph. / 곡선 변형과 빈 글리프의 설계 폭을 검증한다.
     * @throws IOException if the synthetic font cannot be read / 합성 글꼴을 읽을 수 없을 때
     */
    public void testCurveGroupsAndAnEndcharSubroutine() throws IOException {
        ByteArrayOutputStream chars = new ByteArrayOutputStream();
        op(chars, 21, 0, 0);
        op(chars, 26, 10, 20, 30, 40, 50);
        op(chars, 27, 1, 2, 3, 4);
        op(chars, 30, 5, 6, 7, 8, 9);
        op(chars, 24, 1, 2, 3, 4, 5, 6, 7, 8);
        op(chars, 25, 10, 20, 1, 2, 3, 4, 5, 6);
        op(chars, 29, -107);
        PdfCffProgram font = font(new byte[][] { { 14 }, chars.toByteArray() },
                new byte[][] { { 14 } }, new byte[][] { { 11 } }, null);
        PdfFont.Glyph blank = PdfType2Outline.glyph(font, 0, null);
        closeTo(.600, blank.advance, "default width applies to an empty glyph");
        Check.isTrue(blank.outline.getBounds2D().isEmpty(), "empty endchar outline");
        PathIterator path = PdfType2Outline.glyph(font, 1, null).outline.getPathIterator(null);
        point(path, PathIterator.SEG_MOVETO, 0, 0, 0, "path origin");
        point(path, PathIterator.SEG_CUBICTO, 4, .040, .110, "vvcurveto uses optional first x");
        point(path, PathIterator.SEG_CUBICTO, 4, .047, .113, "hhcurveto holds final y");
        point(path, PathIterator.SEG_CUBICTO, 4, .061, .134, "vhcurveto uses optional last y");
        point(path, PathIterator.SEG_CUBICTO, 4, .070, .146, "rcurveline first emits a curve");
        point(path, PathIterator.SEG_LINETO, 0, .077, .154, "rcurveline then emits a line");
        point(path, PathIterator.SEG_LINETO, 0, .087, .174, "rlinecurve first emits a line");
        point(path, PathIterator.SEG_CUBICTO, 4, .096, .186, "rlinecurve then emits a curve");
        Check.equal(PathIterator.SEG_CLOSE, path.currentSegment(new double[6]), "subroutine endchar terminates glyph");
    }

    /** Refuses dangling hint data, missing calls and unbounded processing. / 잘린 힌트 자료·누락 호출·한도 초과 처리의 거부를 확인한다.
     * @throws IOException if the synthetic font cannot be built / 합성 글꼴을 만들 수 없을 때
     */
    public void testTruncatedMasksAndCallBudgets() throws IOException {
        rejects(new byte[] { (byte) 139, (byte) 159, 1, 19 }, new byte[] { 11 }, "Truncated");
        rejects(new byte[] { 33, 10, 14 }, new byte[] { 11 }, "subroutine index");
        rejects(new byte[] { 32, 10, 14 }, new byte[] { 32, 10, 11 }, "recursion");
        byte[] tooLong = new byte[32770];
        Arrays.fill(tooLong, (byte) 19);
        tooLong[tooLong.length - 1] = 14;
        rejects(tooLong, new byte[] { 11 }, "instruction budget");
    }

    /** Assembles simple charstrings and subroutines into a CFF font. / 단순 charstring과 서브루틴을 CFF 글꼴로 조립한다.
     * @param glyphs glyph charstring bytes / 글리프 charstring 바이트
     * @param global global subroutine bytes / 전역 서브루틴 바이트
     * @param local local subroutine bytes / 지역 서브루틴 바이트
     * @param charset optional custom charset / 선택 사용자 charset
     * @return parsed program for outline tests / 외곽선 시험용 해석한 프로그램
     * @throws IOException on fixture or parsing errors / 시험 자료 또는 해석 오류 시
     */
    static PdfCffProgram font(byte[][] glyphs, byte[][] global, byte[][] local, byte[] charset) throws IOException {
        byte[] names = PdfCffProgramTest.index(PdfPageContentTest.ascii("TypeTwo"));
        byte[] strings = PdfCffProgramTest.index();
        byte[] globals = PdfCffProgramTest.index(global);
        byte[] chars = PdfCffProgramTest.index(glyphs);
        byte[] meta = PdfCffProgramTest.privateDict();
        byte[] locals = PdfCffProgramTest.index(local);
        int charAt = 4 + names.length + PdfCffProgramTest.index(top(0, 0, meta.length, 0)).length + strings.length + globals.length;
        int privateAt = charAt + chars.length;
        int charsetAt = charset == null ? 0 : privateAt + meta.length + locals.length;
        ByteArrayOutputStream target = new ByteArrayOutputStream();
        target.write(new byte[] { 1, 0, 4, 1 });
        target.write(names);
        target.write(PdfCffProgramTest.index(top(charAt, privateAt, meta.length, charsetAt)));
        target.write(strings);
        target.write(globals);
        target.write(chars);
        target.write(meta);
        target.write(locals);
        if (charset != null) {
            target.write(charset);
        }
        return new PdfCffProgram(PdfSfnt.Table.wrap(target.toByteArray(), 0), null);
    }

    /** Writes a fixed-size Top DICT for the test CFF font. / 시험 CFF 글꼴의 고정 크기 Top DICT를 쓴다.
     * @param charAt charstring index position / charstring 색인 위치
     * @param privateAt Private DICT position / Private DICT 위치
     * @param size Private DICT length / Private DICT 길이
     * @param charsetAt optional charset position / 선택 charset 위치
     * @return encoded Top DICT / 부호화한 Top DICT
     * @throws IOException on output errors / 출력 오류 시
     */
    private static byte[] top(int charAt, int privateAt, int size, int charsetAt) throws IOException {
        ByteArrayOutputStream target = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(target);
        PdfCffProgramTest.integer(output, charAt);
        output.writeByte(17);
        PdfCffProgramTest.integer(output, size);
        PdfCffProgramTest.integer(output, privateAt);
        output.writeByte(18);
        PdfCffProgramTest.integer(output, charsetAt);
        output.writeByte(15);
        return target.toByteArray();
    }

    /** Appends integer operands and a one-byte Type 2 operator. / 정수 피연산자 및 한 바이트 Type 2 연산자를 덧붙인다.
     * @param output charstring byte buffer / charstring 바이트 버퍼
     * @param opcode Type 2 operator / Type 2 연산자
     * @param values preceding short integer operands / 먼저 나오는 짧은 정수 피연산자
     */
    static void op(ByteArrayOutputStream output, int opcode, int... values) {
        // 간단한 시험 표기를 위해 각 정수를 부호 있는 16비트 형식으로 기록한다.
        for (int value : values) {
            output.write(28);
            output.write(value >>> 8);
            output.write(value);
        }
        output.write(opcode);
    }

    /** Checks a path command and advances the iterator after verifying its position. / 경로 명령과 위치를 확인한 다음 반복기를 전진한다.
     * @param path iterator at the expected command / 기대 명령 위치의 반복기
     * @param kind required segment kind / 필요한 선분 종류
     * @param index coordinate offset within the segment / 선분 내 좌표 오프셋
     * @param x expected x coordinate / 기대 x 좌표
     * @param y expected y coordinate / 기대 y 좌표
     * @param message check label / 검사 설명
     */
    static void point(PathIterator path, int kind, int index, double x, double y, String message) {
        double[] coordinates = new double[6];
        Check.equal(kind, path.currentSegment(coordinates), message);
        closeTo(x, coordinates[index], message + " x");
        closeTo(y, coordinates[index + 1], message + " y");
        path.next();
    }

    /** Verifies the error from a damaged Type 2 charstring. / 손상한 Type 2 charstring 오류를 확인한다.
     * @param glyph bad glyph charstring / 잘못된 글리프 charstring
     * @param local local routine for the test / 시험 지역 루틴
     * @param expected expected diagnostic substring / 기대 진단 일부
     * @throws IOException on unexpected test input failure / 예상하지 않은 시험 입력 실패 시
     */
    private static void rejects(byte[] glyph, byte[] local, String expected) throws IOException {
        PdfCffProgram font = font(new byte[][] { glyph }, new byte[0][], new byte[][] { local }, null);
        try {
            PdfType2Outline.glyph(font, 0, null);
            Check.fail("accepted invalid Type 2 charstring");
        } catch (PdfException e) {
            Check.contains(e.getMessage(), expected, "Type 2 diagnostic");
        }
    }

    /** Compares a normalized metric or coordinate. / 정규화한 메트릭 또는 좌표를 비교한다.
     * @param expected expected value / 기대 값
     * @param received measured value / 측정 값
     * @param message check label / 검사 설명
     */
    static void closeTo(double expected, double received, String message) {
        Check.isTrue(Math.abs(expected - received) < 1E-10, message + " expected " + expected + " got " + received);
    }
}
