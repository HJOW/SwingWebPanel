package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.BasicStroke;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.io.IOException;

import org.duckdns.hjow.swingwebpanel.layout.SafeStroke;

/** Evaluates Type 1 charstrings into unhinted glyph paths and advances. / Type 1 charstring을 평가해 힌트 없는 글리프 경로와 전진값을 얻는다. */
final class PdfType1Outline {
    /** Recursion bound for subroutines and composite glyphs. / 서브루틴과 복합 글리프의 재귀 한도. */
    private static final int MAX_DEPTH = 10;
    /** Bytecode work limit across one glyph and its calls. / 글리프 하나와 하위 호출 전체의 바이트코드 작업 한도. */
    private static final int MAX_WORK = 16384;
    /** Maximum design coordinate before matrix transformation. / 행렬 변환 이전 설계 좌표의 최대 크기. */
    private static final double MAX_COORDINATE = 1.0E7;

    /** Prevents creation of the outline decoder utility. / 외곽선 디코더 도우미의 인스턴스화를 막는다. */
    private PdfType1Outline() {
    }

    /** Decodes a glyph, applying the embedded FontMatrix. / 내장 FontMatrix를 적용해 글리프를 디코딩한다.
     * @param font parsed Type 1 data / 해석한 Type 1 자료
     * @param name encoded glyph name, or null for .notdef / 부호화한 글리프 이름, .notdef면 null
     * @param content optional shared page budget / 선택 공유 쪽 한도
     * @param offset source position for diagnostics / 진단 원본 위치
     * @return normalized glyph or null when unavailable / 정규화한 글리프, 사용할 수 없으면 null
     * @throws IOException on invalid charstring data, cancellation or exhausted work / charstring 자료 오류·중단 또는 작업 한도 초과 시
     */
    static PdfFont.Glyph glyph(PdfType1Program font, String name, PdfContent content, long offset) throws IOException {
        byte[] program = font.glyphs.get(name);
        if (program == null) {
            program = font.glyphs.get(".notdef");
        }
        if (program == null) {
            return null;
        }
        Interpreter interpreter = new Interpreter(font, new Work(content, offset));
        interpreter.run(program, 0, false);
        Shape outline = interpreter.path;
        if (font.strokeWidth > 0) {
            outline = SafeStroke.outline(new BasicStroke(font.strokeWidth), outline);
        }
        Point2D advance = font.matrix.deltaTransform(new Point2D.Double(interpreter.advanceX, interpreter.advanceY), null);
        return new PdfFont.Glyph(font.matrix.createTransformedShape(outline), advance.getX());
    }

    /** Shares an instruction budget and source position across components. / 구성 요소 사이에서 명령 한도와 원본 위치를 공유한다. */
    private static final class Work {
        /** Remaining charstring operations and operand codes. / 남은 charstring 연산과 피연산자 부호 수. */
        private int left = MAX_WORK;
        /** Shared page owner for expanded outline work. / 확장 외곽선 작업의 공유 쪽 소유자. */
        private final PdfContent content;
        /** Source position of the embedded program. / 내장 프로그램의 원본 위치. */
        final long offset;

        /** Starts one glyph evaluation budget. / 글리프 평가 하나의 한도를 시작한다.
         * @param offset source position for diagnostics / 진단 원본 위치
         * @param content optional shared page budget / 선택 공유 쪽 예산
         */
        Work(PdfContent content, long offset) {
            this.content = content;
            this.offset = offset;
        }

        /** Charges a bytecode operation before executing it. / 바이트코드 연산을 실행하기 전에 차감한다.
         * @throws IOException on exhausted work or cancellation / 작업 한도 초과 또는 중단 시
         */
        void step() throws IOException {
            if (--left < 0) {
                throw PdfLexer.limit("PDF Type 1 charstring exceeds its work budget", offset);
            }
            if (content != null) {
                content.chargeFontInstruction(offset);
            }
            if ((left & 255) == 0) {
                PdfInput.checkInterrupted();
            }
        }
    }

    /** Maintains a charstring operand stack and a single glyph's design geometry. / charstring 피연산자 스택과 단일 글리프의 설계 영역을 유지한다. */
    private static final class Interpreter {
        /** Parsed font with named glyphs and subroutines. / 이름 있는 글리프와 서브루틴을 포함한 해석 글꼴. */
        private final PdfType1Program font;
        /** Work shared by the glyph and its components. / 글리프와 구성 요소가 공유하는 작업 한도. */
        private final Work work;
        /** Adobe Type 1 operand stack. / Adobe Type 1 피연산자 스택. */
        private final double[] stack = new double[24];
        /** Number of operands present on the stack. / 스택에 든 피연산자 수. */
        private int size;
        /** Numerical results returned by known OtherSubrs for pop. / 알려진 OtherSubrs가 pop용으로 반환한 수치 결과. */
        private final double[] other = new double[2];
        /** Number of pending OtherSubrs results. / 대기 중인 OtherSubrs 결과 수. */
        private int others;
        /** Accumulated path in the font's design coordinates. / 글꼴 설계 좌표에 쌓은 경로. */
        final Path2D.Double path = new Path2D.Double();
        /** Current design-space horizontal coordinate. / 현재 설계 공간의 가로 좌표. */
        private double x;
        /** Current design-space vertical coordinate. / 현재 설계 공간의 세로 좌표. */
        private double y;
        /** Horizontal bearing used when placing an accent. / 악센트를 배치할 때 사용하는 가로 베어링. */
        private double bearing;
        /** Horizontal component of the advance vector. / 전진 벡터의 가로 성분. */
        private double advanceX;
        /** Vertical component of the advance vector. / 전진 벡터의 세로 성분. */
        private double advanceY;
        /** Whether an initial width command has been processed. / 초기 폭 명령을 처리했는지 여부. */
        private boolean hasWidth;
        /** Whether the current point is part of an open contour. / 현재 점이 열린 윤곽의 일부인지 여부. */
        private boolean open;
        /** Whether the glyph has terminated. / 글리프가 끝났는지 여부. */
        private boolean ended;
        /** Seven pairs of Flex points, including the initial reference point. / 초기 참조점을 포함한 Flex 점 일곱 쌍. */
        private final double[] flex = new double[14];
        /** Number of stored Flex coordinates, or -1 outside a Flex sequence. / 저장한 Flex 좌표 수, Flex 구간 밖이면 -1. */
        private int flexSize = -1;

        /** Begins an interpreter for one glyph outline. / 글리프 외곽선 하나의 해석기를 시작한다.
         * @param font parsed font program / 해석한 글꼴 프로그램
         * @param work shared glyph work budget / 공유 글리프 작업 한도
         */
        Interpreter(PdfType1Program font, Work work) {
            this.font = font;
            this.work = work;
        }

        /** Evaluates a top-level charstring or one nested subroutine. / 최상위 charstring 또는 중첩 서브루틴 하나를 평가한다.
         * @param program decoded bytes / 디코딩한 바이트
         * @param depth current glyph or subroutine recursion depth / 현재 글리프 또는 서브루틴 재귀 깊이
         * @param subroutine whether a return instruction is legal here / 이 위치에 return 명령이 유효한지 여부
         * @throws IOException on invalid data, work exhaustion or cancellation / 자료 오류·작업 한도 초과 또는 중단 시
         */
        void run(byte[] program, int depth, boolean subroutine) throws IOException {
            if (depth > MAX_DEPTH) {
                throw PdfLexer.limit("PDF Type 1 charstring recursion exceeds its limit", work.offset);
            }
            Cursor cursor = new Cursor(program, work.offset);
            // 수치 부호를 스택에 쌓고 나머지 부호는 경로 또는 서브루틴 명령으로 해석한다.
            while (cursor.position < program.length && !ended) {
                work.step();
                int command = cursor.read();
                if (command >= 32) {
                    push(cursor.number(command));
                } else if (command == 10) {
                    int index = integer(pop(), font.subroutines.length, "subroutine");
                    if (font.subroutines[index] == null) {
                        throw error("Missing PDF Type 1 subroutine");
                    }
                    run(font.subroutines[index], depth + 1, true);
                } else if (command == 11) {
                    if (!subroutine) {
                        throw error("Unexpected PDF Type 1 return");
                    }
                    return;
                } else if (command == 12) {
                    escape(cursor.read(), depth);
                } else {
                    operator(command);
                }
            }
            if (!ended) {
                throw error("Unterminated PDF Type 1 charstring");
            }
        }

        /** Dispatches one ordinary Type 1 path or hint operator. / 일반 Type 1 경로 또는 힌트 연산자 하나를 실행한다.
         * @param command ordinary opcode / 일반 연산 부호
         * @throws PdfException on invalid command data / 명령 자료 오류 시
         */
        private void operator(int command) throws PdfException {
            if (command != 13 && !hasWidth) {
                throw error("Missing initial PDF Type 1 charstring width");
            }
            // 폭, 상대 경로와 힌트 연산은 각각 지정된 피연산자 수를 확인한다.
            switch (command) {
                case 1: case 3:
                    if (size == 0 || size % 2 != 0) {
                        throw error("Invalid PDF Type 1 stem operands");
                    }
                    break;
                case 4:
                    require(1);
                    move(0, stack[0]);
                    break;
                case 5:
                    require(2);
                    line(stack[0], stack[1]);
                    break;
                case 6:
                    require(1);
                    line(stack[0], 0);
                    break;
                case 7:
                    require(1);
                    line(0, stack[0]);
                    break;
                case 8:
                    require(6);
                    curve(stack[0], stack[1], stack[2], stack[3], stack[4], stack[5]);
                    break;
                case 9:
                    require(0);
                    if (open) {
                        path.closePath();
                        open = false;
                    }
                    break;
                case 13:
                    require(2);
                    width(stack[0], 0, stack[1], 0);
                    break;
                case 14:
                    require(0);
                    if (flexSize >= 0) {
                        throw error("Unfinished PDF Type 1 Flex");
                    }
                    ended = true;
                    break;
                case 21:
                    require(2);
                    move(stack[0], stack[1]);
                    break;
                case 22:
                    require(1);
                    move(stack[0], 0);
                    break;
                case 30:
                    require(4);
                    curve(0, stack[0], stack[1], stack[2], stack[3], 0);
                    break;
                case 31:
                    require(4);
                    curve(stack[0], 0, stack[1], stack[2], 0, stack[3]);
                    break;
                default:
                    throw error("Unknown PDF Type 1 charstring operator " + command);
            }
            size = 0;
        }

        /** Dispatches an escaped Type 1 charstring operator. / 이스케이프 Type 1 charstring 연산자를 실행한다.
         * @param command escaped opcode / 이스케이프 연산 부호
         * @param depth current recursion depth / 현재 재귀 깊이
         * @throws IOException on malformed operators or composite access failure / 연산자 형식 오류 또는 합성 구성 오류 시
         */
        private void escape(int command, int depth) throws IOException {
            if (command == 12) {
                double divisor = pop();
                if (divisor == 0) {
                    throw error("Zero divisor in PDF Type 1 charstring");
                }
                push(pop() / divisor);
                return;
            }
            if (command == 16) {
                otherSubroutine();
                return;
            }
            if (command == 17) {
                if (others == 0) {
                    throw error("Missing PDF Type 1 OtherSubrs result");
                }
                push(other[--others]);
                return;
            }
            if (command != 7 && !hasWidth) {
                throw error("Missing initial PDF Type 1 charstring width");
            }
            // 이스케이프 힌트·폭·위치·합성 명령을 숫자 스택에 적용한다.
            switch (command) {
                case 0:
                    require(0);
                    break;
                case 1: case 2:
                    require(6);
                    break;
                case 6:
                    require(5);
                    accented(depth);
                    ended = true;
                    break;
                case 7:
                    require(4);
                    width(stack[0], stack[1], stack[2], stack[3]);
                    break;
                case 33:
                    require(2);
                    point(stack[0], stack[1]);
                    break;
                default:
                    throw error("Unknown escaped PDF Type 1 operator " + command);
            }
            size = 0;
        }

        /** Executes the four fixed Adobe OtherSubrs for Flex and hint replacement. / Flex와 힌트 교체를 위한 네 가지 Adobe 고정 OtherSubrs를 처리한다.
         * @throws PdfException on invalid arguments or unsupported procedures / 인수 오류 또는 미지원 프로시저 시
         */
        private void otherSubroutine() throws PdfException {
            double operation = pop();
            int count = integer(pop(), size + 1, "OtherSubrs operand count");
            int first = size - count;
            if (operation == 0 && count == 3 && flexSize == flex.length) {
                // 첫 좌표 쌍은 참조 위치다. 뒤의 여섯 쌍으로 베지어 곡선 두 개를 그린다.
                path.curveTo(flex[2], flex[3], flex[4], flex[5], flex[6], flex[7]);
                path.curveTo(flex[8], flex[9], flex[10], flex[11], flex[12], flex[13]);
                point(flex[12], flex[13]);
                other[0] = stack[first + 2];
                other[1] = stack[first + 1];
                others = 2;
                flexSize = -1;
            } else if (operation == 1 && count == 0 && flexSize < 0) {
                ensureContour();
                flexSize = 0;
            } else if (operation == 2 && count == 0 && flexSize >= 0 && flexSize < flex.length) {
                flex[flexSize++] = x;
                flex[flexSize++] = y;
            } else if (operation == 3 && count == 1) {
                other[0] = stack[first];
                others = 1;
            } else {
                throw error("Unsupported or malformed PDF Type 1 OtherSubrs call");
            }
            size = first;
        }

        /** Appends standard-encoded base and accent outlines in character space. / 문자 공간에 표준 부호 밑글자와 악센트 외곽선을 덧붙인다.
         * @param depth current recursion depth / 현재 재귀 깊이
         * @throws IOException on missing glyph components or bounded recursion failure / 글리프 구성 누락 또는 재귀 한도 초과 시
         */
        private void accented(int depth) throws IOException {
            String[] standard = PdfStandardFonts.face("Helvetica").encoding();
            String base = standard[integer(stack[3], standard.length, "base character")];
            String accent = standard[integer(stack[4], standard.length, "accent character")];
            Path2D.Double basePath = component(base, depth);
            Path2D.Double accentPath = component(accent, depth);
            path.append(basePath, false);
            AffineTransform placement = AffineTransform.getTranslateInstance(bearing + stack[1] - stack[0], stack[2]);
            path.append(placement.createTransformedShape(accentPath), false);
        }

        /** Evaluates an accent component without applying the font matrix twice. / 글꼴 행렬을 두 번 적용하지 않고 악센트 구성 요소를 평가한다.
         * @param name standard glyph name / 표준 글리프 이름
         * @param depth current recursion depth / 현재 재귀 깊이
         * @return component in raw font design units / 원시 글꼴 설계 단위 구성 요소
         * @throws IOException on missing component or malformed charstring / 구성 요소 누락 또는 charstring 오류 시
         */
        private Path2D.Double component(String name, int depth) throws IOException {
            byte[] program = font.glyphs.get(name);
            if (program == null) {
                throw error("Missing PDF Type 1 accented glyph component");
            }
            Interpreter child = new Interpreter(font, work);
            child.run(program, depth + 1, false);
            return child.path;
        }

        /** Initializes a glyph sidebearing and advance exactly once. / 글리프 사이드베어링과 전진 폭을 정확히 한 번 초기화한다.
         * @param sx horizontal sidebearing / 가로 사이드베어링
         * @param sy vertical sidebearing / 세로 사이드베어링
         * @param wx horizontal advance / 가로 전진 폭
         * @param wy vertical advance / 세로 전진 폭
         * @throws PdfException on repeated or excessive values / 값 반복 또는 한도 초과 시
         */
        private void width(double sx, double sy, double wx, double wy) throws PdfException {
            if (hasWidth || Math.abs(wx) > MAX_COORDINATE || Math.abs(wy) > MAX_COORDINATE) {
                throw error("Invalid PDF Type 1 charstring width");
            }
            point(sx, sy);
            bearing = sx;
            advanceX = wx;
            advanceY = wy;
            hasWidth = true;
        }

        /** Moves the current point, or records only Flex position inside a Flex sequence. / 현재점을 이동하거나 Flex 구간에서는 위치만 갱신한다.
         * @param dx relative horizontal step / 상대 가로 거리
         * @param dy relative vertical step / 상대 세로 거리
         * @throws PdfException if the destination exceeds its coordinate limit / 도착점의 좌표 한도 초과 시
         */
        private void move(double dx, double dy) throws PdfException {
            point(x + dx, y + dy);
            if (flexSize < 0) {
                path.moveTo(x, y);
                open = true;
            }
        }

        /** Adds a relative line from the current outline position. / 현재 외곽선 위치에서 상대 직선을 추가한다.
         * @param dx horizontal step / 가로 거리
         * @param dy vertical step / 세로 거리
         * @throws PdfException when the endpoint exceeds its coordinate limit / 끝점 좌표 한도 초과 시
         */
        private void line(double dx, double dy) throws PdfException {
            ensureContour();
            point(x + dx, y + dy);
            path.lineTo(x, y);
        }

        /** Adds a cubic curve whose deltas are relative to successive points. / 연속 점에 대한 상대 거리로 3차 곡선을 추가한다.
         * @param ax first control point horizontal delta / 첫 제어점 가로 거리
         * @param ay first control point vertical delta / 첫 제어점 세로 거리
         * @param bx second control point horizontal delta / 둘째 제어점 가로 거리
         * @param by second control point vertical delta / 둘째 제어점 세로 거리
         * @param cx endpoint horizontal delta / 끝점 가로 거리
         * @param cy endpoint vertical delta / 끝점 세로 거리
         * @throws PdfException if a curve coordinate exceeds its limit / 곡선 좌표 한도 초과 시
         */
        private void curve(double ax, double ay, double bx, double by, double cx, double cy) throws PdfException {
            ensureContour();
            point(x + ax, y + ay);
            double controlX = x;
            double controlY = y;
            point(x + bx, y + by);
            double secondX = x;
            double secondY = y;
            point(x + cx, y + cy);
            path.curveTo(controlX, controlY, secondX, secondY, x, y);
        }

        /** Ensures that new segments start at the preserved Type 1 current point. / 새 선분이 보존한 Type 1 현재점에서 시작하도록 한다. */
        private void ensureContour() {
            if (!open) {
                path.moveTo(x, y);
                open = true;
            }
        }

        /** Stores bounded design coordinates. / 제한 범위 안의 설계 좌표를 저장한다.
         * @param nx new horizontal coordinate / 새 가로 좌표
         * @param ny new vertical coordinate / 새 세로 좌표
         * @throws PdfException on invalid or excessive values / 값 오류 또는 한도 초과 시
         */
        private void point(double nx, double ny) throws PdfException {
            if (!(Math.abs(nx) <= MAX_COORDINATE && Math.abs(ny) <= MAX_COORDINATE)) {
                throw error("Invalid PDF Type 1 charstring coordinates");
            }
            x = nx;
            y = ny;
        }

        /** Pushes a finite numeric operand. / 유한 수치 피연산자를 쌓는다.
         * @param number supplied operand / 제공한 피연산자
         * @throws PdfException on operand overflow or a nonfinite value / 피연산자 초과 또는 유한하지 않은 값 시
         */
        private void push(double number) throws PdfException {
            if (size == stack.length || Double.isNaN(number) || Double.isInfinite(number)) {
                throw error("Invalid PDF Type 1 charstring operand stack");
            }
            stack[size++] = number;
        }

        /** Removes the top operand. / 스택의 맨 위 피연산자를 제거한다.
         * @return removed value / 제거한 값
         * @throws PdfException when no operand is present / 피연산자가 없을 때
         */
        private double pop() throws PdfException {
            if (size == 0) {
                throw error("Missing PDF Type 1 charstring operand");
            }
            return stack[--size];
        }

        /** Confirms the exact operand count needed by an operator. / 연산자에 필요한 정확한 피연산자 수를 확인한다.
         * @param count expected stack size / 예상 스택 크기
         * @throws PdfException when the count is different / 개수가 다를 때
         */
        private void require(int count) throws PdfException {
            if (size != count) {
                throw error("Wrong PDF Type 1 charstring operand count");
            }
        }

        /** Checks a nonnegative integer used as an array index or count. / 배열 색인 또는 개수로 쓸 음이 아닌 정수를 확인한다.
         * @param value supplied numeric value / 제공한 수치 값
         * @param limit exclusive upper bound / 포함하지 않는 상한
         * @param key value description for diagnostics / 진단에 사용할 값 설명
         * @return valid bounded integer / 범위가 맞는 정수
         * @throws PdfException when the value is invalid / 값이 잘못되었을 때
         */
        private int integer(double value, int limit, String key) throws PdfException {
            if (!(value >= 0 && value < limit) || value != (int) value) {
                throw error("Invalid PDF Type 1 " + key);
            }
            return (int) value;
        }

        /** Associates a charstring format error with the source font. / charstring 형식 오류를 원본 글꼴과 연결한다.
         * @param message diagnostic message / 진단 메시지
         * @return PDF format exception / PDF 형식 예외
         */
        private PdfException error(String message) {
            return PdfLexer.error(message, work.offset);
        }
    }

    /** Supplies unsigned bytes and signed Type 1 numbers from one program. / 프로그램 하나에서 부호 없는 바이트와 부호 있는 Type 1 수치를 제공한다. */
    private static final class Cursor {
        /** Plain charstring bytes. / 평문 charstring 바이트. */
        private final byte[] program;
        /** Font source position for errors. / 오류의 글꼴 원본 위치. */
        private final long offset;
        /** Next unread byte position. / 다음으로 읽을 바이트 위치. */
        private int position;

        /** Starts decoding one charstring stream. / charstring 스트림 하나의 디코딩을 시작한다.
         * @param program decoded charstring / 디코딩한 charstring
         * @param offset font source position / 글꼴 원본 위치
         */
        Cursor(byte[] program, long offset) {
            this.program = program;
            this.offset = offset;
        }

        /** Reads one required unsigned program byte. / 필수 부호 없는 프로그램 바이트 하나를 읽는다.
         * @return unsigned program byte / 부호 없는 프로그램 바이트
         * @throws PdfException if the stream has ended / 스트림 끝에 도달했을 때
         */
        int read() throws PdfException {
            if (position == program.length) {
                throw PdfLexer.error("Truncated PDF Type 1 charstring operand", offset);
            }
            return program[position++] & 255;
        }

        /** Decodes a signed Type 1 number from its first byte and continuation bytes. / 첫 바이트와 이어지는 바이트로 부호 있는 Type 1 수를 디코딩한다.
         * @param first first numeric opcode byte / 처음 수치 연산 부호 바이트
         * @return signed integer value / 부호 있는 정수 값
         * @throws PdfException if the continuation is truncated / 이어지는 바이트가 잘렸을 때
         */
        int number(int first) throws PdfException {
            if (first <= 246) {
                return first - 139;
            }
            if (first <= 250) {
                return (first - 247) * 256 + read() + 108;
            }
            if (first <= 254) {
                return -(first - 251) * 256 - read() - 108;
            }
            return read() << 24 | read() << 16 | read() << 8 | read();
        }
    }
}
