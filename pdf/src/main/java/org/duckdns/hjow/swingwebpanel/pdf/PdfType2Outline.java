package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Shape;
import java.awt.geom.Path2D;
import java.io.IOException;

/** Executes Type 2 CFF1 charstrings into unhinted PDF glyph outlines. / Type 2 CFF1 charstring을 힌트 없는 PDF 글리프 외곽선으로 실행한다. */
final class PdfType2Outline {
    /** Maximum operands in the Type 2 CFF1 stack. / Type 2 CFF1 스택의 최대 피연산자 수. */
    private static final int MAX_STACK = 48;
    /** Maximum number of declared hint stems. / 선언한 힌트 줄기의 최대 수. */
    private static final int MAX_STEMS = 96;
    /** Maximum nested subroutine calls for one outline. / 외곽선 하나의 중첩 서브루틴 호출 한도. */
    private static final int MAX_CALLS = 10;
    /** Maximum processed bytes interpreted as operands or commands per glyph. / 글리프마다 피연산자 또는 명령으로 해석하는 바이트의 최대 수. */
    private static final int MAX_STEPS = 32768;
    /** Coordinate limit after accumulating repeated relative movements. / 반복 상대 이동을 누적한 후 좌표 한도. */
    private static final double MAX_COORDINATE = 1E7;

    /** Prohibits construction of the public outline helper. / 외곽선 도우미의 인스턴스화를 막는다. */
    private PdfType2Outline() {
    }

    /** Decodes one normalized glyph and its design advance from a CFF font. / CFF 글꼴에서 정규화한 글리프 하나와 설계 전진값을 디코딩한다.
     * @param font selected font program / 선택한 글꼴 프로그램
     * @param glyph glyph ID inside the CharStrings INDEX / CharStrings INDEX의 글리프 ID
     * @param content shared page budget when present / 있으면 공유 쪽 한도
     * @return outline and advance in normalized PDF text space / 정규 PDF 텍스트 공간의 외곽선과 전진값
     * @throws IOException when a charstring or subroutine is invalid / charstring이나 서브루틴이 잘못되었을 때
     */
    static PdfFont.Glyph glyph(PdfCffProgram font, int glyph, PdfContent content) throws IOException {
        PdfSfnt.Table charstring = font.glyphs.item(glyph);
        Interpreter state = new Interpreter(font, font.data(glyph), content);
        state.execute(charstring, 0);
        Shape outline = state.local.matrix.createTransformedShape(state.path);
        return new PdfFont.Glyph(outline, state.width * state.local.matrix.getScaleX());
    }

    /** Holds a single glyph's path, current point, hint count and shared operand stack. / 글리프 하나의 경로·현재 점·힌트 수·공유 피연산자 스택을 보관한다. */
    private static final class Interpreter {
        /** CFF font supplying global resources. / 전역 리소스를 제공하는 CFF 글꼴. */
        private final PdfCffProgram font;
        /** Current glyph's private dictionary and local subroutines. / 현재 글리프의 비공개 사전과 지역 서브루틴. */
        final PdfCffProgram.Private local;
        /** Optional shared page processing allowance. / 선택 공유 쪽 처리 한도. */
        private final PdfContent content;
        /** Operand stack shared with called subroutines. / 호출한 서브루틴과 공유하는 피연산자 스택. */
        private final double[] args = new double[MAX_STACK];
        /** Number of active stack entries. / 활성 스택 항목 수. */
        private int size;
        /** Glyph design-space path, with all subpaths closed by Type 2. / Type 2에 의해 모든 하위 경로가 닫힌 글리프 설계 공간 경로. */
        final Path2D.Double path = new Path2D.Double(Path2D.WIND_NON_ZERO);
        /** Current design-space horizontal point. / 현재 설계 공간 가로 점. */
        private double x;
        /** Current design-space vertical point. / 현재 설계 공간 세로 점. */
        private double y;
        /** Whether a subpath has already been opened. / 하위 경로가 이미 열려 있는지 여부. */
        private boolean opened;
        /** Design advance from the first stack-clearing operator. / 스택을 비우는 첫 연산자의 설계 전진값. */
        double width;
        /** Whether width has been fixed by the first applicable operator. / 처음 적용하는 연산자가 폭을 확정했는지 여부. */
        private boolean hasWidth;
        /** Total horizontal and vertical stem definitions. / 가로·세로 줄기 정의 전체 수. */
        private int hints;
        /** Processing steps left for this glyph and its local calls. / 이 글리프와 지역 호출에 남은 처리 단계. */
        private int steps = MAX_STEPS;
        /** Position of the current operand or command for diagnostics. / 진단에 사용하는 현재 피연산자 또는 명령 위치. */
        private long offset;

        /** Prepares the Type 2 state for one glyph. / 글리프 하나의 Type 2 상태를 준비한다.
         * @param font parent CFF font / 원본 CFF 글꼴
         * @param local selected Private DICT data / 선택 Private DICT 자료
         * @param content page processing allowance if present / 있으면 쪽 처리 한도
         */
        Interpreter(PdfCffProgram font, PdfCffProgram.Private local, PdfContent content) {
            this.font = font;
            this.local = local;
            this.content = content;
        }

        /** Runs a charstring or subroutine with the same path and operand stack. / 같은 경로와 피연산자 스택으로 charstring 또는 서브루틴을 실행한다.
         * @param region bounded charstring bytes / 경계를 제한한 charstring 바이트
         * @param depth current subroutine depth / 현재 서브루틴 깊이
         * @return true when the glyph has ended, false when a subroutine returns / 글리프를 끝냈으면 true, 서브루틴이 돌아오면 false
         * @throws IOException on invalid operands, calls, or a missing terminator / 피연산자·호출 오류 또는 종료 누락 시
         */
        boolean execute(PdfSfnt.Table region, int depth) throws IOException {
            if (depth > MAX_CALLS) {
                throw PdfLexer.limit("PDF Type 2 subroutine recursion limit exceeded", region.offset);
            }
            Cursor cursor = new Cursor(region);
            // 피연산자는 스택에 쌓고 연산자는 같은 스택과 현재 윤곽을 사용한다.
            while (cursor.position < region.length) {
                PdfInput.checkInterrupted();
                offset = region.offset + cursor.position;
                if (--steps < 0) {
                    throw PdfLexer.limit("PDF Type 2 charstring exceeds its instruction budget", offset);
                }
                if (content != null) {
                    content.chargeFontInstruction(offset);
                }
                int op = cursor.u8();
                if (op >= 32 || op == 28) {
                    push(cursor.number(op));
                } else if (op == 10 || op == 29) {
                    PdfCffIndex routines = op == 10 ? local.local : font.global;
                    int index = integer(pop());
                    if (routines == null) {
                        throw fail("Missing PDF Type 2 subroutines");
                    }
                    int count = routines.count();
                    int bias = count < 1240 ? 107 : count < 33900 ? 1131 : 32768;
                    if (index < -bias || index >= count - bias) {
                        throw fail("Invalid PDF Type 2 subroutine index");
                    }
                    if (execute(routines.item(index + bias), depth + 1)) {
                        return true;
                    }
                } else if (op == 11) {
                    if (depth == 0) {
                        throw fail("PDF Type 2 return outside a subroutine");
                    }
                    return false;
                } else if (op == 14) {
                    finish();
                    return true;
                } else {
                    apply(op, cursor);
                }
            }
            throw PdfLexer.error("Missing PDF Type 2 charstring terminator", region.offset + cursor.position);
        }

        /** Dispatches path construction and hint commands. / 경로 구성 및 힌트 명령을 분배한다.
         * @param op one-byte Type 2 operator / 한 바이트 Type 2 연산자
         * @param cursor position after the command / 명령 이후 위치
         * @throws PdfException on illegal path or hint data / 잘못된 경로 또는 힌트 자료 시
         */
        private void apply(int op, Cursor cursor) throws PdfException {
            // 글리프 폭과 힌트는 첫 경로 전에 해석하고 각 그리기 명령은 입력 스택을 비운다.
            switch (op) {
                case 1: case 3: case 18: case 23:
                    stems(false);
                    break;
                case 19: case 20:
                    stems(true);
                    cursor.skip((hints + 7) / 8);
                    break;
                case 4: case 21: case 22:
                    move(op);
                    break;
                case 5: case 6: case 7:
                    lines(op);
                    break;
                case 8:
                    multiple(6, 6);
                    curves(0, size);
                    break;
                case 24:
                    multiple(6, 8, 2);
                    curves(0, size - 2);
                    line(args[size - 2], args[size - 1]);
                    break;
                case 25:
                    multiple(2, 8, 6);
                    // 마지막 여섯 성분 전까지는 상대 직선 쌍이다.
                    for (int i = 0; i < size - 6; i += 2) {
                        line(args[i], args[i + 1]);
                    }
                    curves(size - 6, size);
                    break;
                case 26: case 27:
                    axisCurves(op == 27);
                    break;
                case 30: case 31:
                    mixedCurves(op == 31);
                    break;
                default:
                    throw fail("Unsupported PDF Type 2 charstring operator " + op);
            }
            size = 0;
        }

        /** Fixes the optional width operand when the first applicable operator runs. / 처음 폭을 받는 연산이 실행될 때 선택 폭 피연산자를 확정한다.
         * @param explicit whether the operand count includes a width / 피연산자 수가 폭을 포함하는지 여부
         * @throws PdfException when the described width is outside safe coordinates / 지정한 폭이 안전 좌표 범위 밖일 때
         */
        private void width(boolean explicit) throws PdfException {
            if (!hasWidth) {
                width = explicit ? local.nominalWidth + args[0] : local.defaultWidth;
                if (explicit) {
                    System.arraycopy(args, 1, args, 0, --size);
                }
                coordinate(width);
                hasWidth = true;
            }
        }

        /** Counts stem pairs and validates an optional width at the first hint. / 줄기 쌍을 세고 첫 힌트의 선택 폭을 검증한다.
         * @param mask whether a hintmask or cntrmask can supply zero stems / hintmask 또는 cntrmask가 줄기 0개를 제공할 수 있는지 여부
         * @throws PdfException on invalid stem counts / 줄기 수가 잘못되었을 때
         */
        private void stems(boolean mask) throws PdfException {
            width((size & 1) != 0);
            if ((size & 1) != 0 || !mask && size == 0 || hints + size / 2 > MAX_STEMS) {
                throw fail("Invalid PDF Type 2 hint stem count");
            }
            hints += size / 2;
        }

        /** Opens a new contour after applying an optional first width and relative move. / 선택 첫 폭과 상대 이동을 적용한 뒤 새 윤곽을 연다.
         * @param op move operator selecting vertical, horizontal or both coordinates / 세로·가로 또는 두 좌표를 선택하는 이동 연산자
         * @throws PdfException when the displacement has an invalid operand count / 이동 피연산자 수가 잘못되었을 때
         */
        private void move(int op) throws PdfException {
            int count = op == 21 ? 2 : 1;
            width(size == count + 1);
            exact(count);
            if (opened) {
                path.closePath();
            }
            x = coordinate(x + (op == 4 ? 0 : args[0]));
            y = coordinate(y + (op == 22 ? 0 : args[count - 1]));
            path.moveTo(x, y);
            opened = true;
        }

        /** Paints consecutive two-dimensional or alternating axis line displacements. / 연속 2차원 또는 축을 번갈아 이동하는 직선을 그린다.
         * @param op relative or alternating line operator / 상대 직선 또는 교대 직선 연산자
         * @throws PdfException on invalid line displacements / 직선 이동이 잘못되었을 때
         */
        private void lines(int op) throws PdfException {
            if (op == 5) {
                multiple(2, 2);
                // 연속 x와 y를 쌍으로 읽어 상대 직선을 그린다.
                for (int i = 0; i < size; i += 2) {
                    line(args[i], args[i + 1]);
                }
            } else {
                multiple(1, 1);
                boolean horizontal = op == 6;
                // 가로·세로 직선은 피연산자 하나마다 축을 교대로 선택한다.
                for (int i = 0; i < size; i++) {
                    line(horizontal ? args[i] : 0, horizontal ? 0 : args[i]);
                    horizontal = !horizontal;
                }
            }
        }

        /** Appends full six-operand consecutive relative curves. / 전체 피연산자 여섯 개씩 연속 상대 곡선을 덧붙인다.
         * @param start first stack operand / 첫 스택 피연산자
         * @param end exclusive operand limit / 마지막 다음 피연산자 한도
         * @throws PdfException when computed coordinates exceed bounds / 계산 좌표가 한도를 넘을 때
         */
        private void curves(int start, int end) throws PdfException {
            // 제어점 두 개와 끝점의 증분 세 쌍을 읽는다.
            for (int i = start; i < end; i += 6) {
                curve(args[i], args[i + 1], args[i + 2], args[i + 3], args[i + 4], args[i + 5]);
            }
        }

        /** Appends curves whose first and last tangent share an axis. / 처음과 마지막 접선의 축을 공유하는 곡선을 덧붙인다.
         * @param horizontal whether the dominant tangent is horizontal / 주 접선이 가로인지 여부
         * @throws PdfException on invalid curve operands / 곡선 피연산자가 잘못되었을 때
         */
        private void axisCurves(boolean horizontal) throws PdfException {
            int extra = size & 3;
            if (extra > 1 || size < 4) {
                throw fail("Invalid PDF Type 2 axis curve operands");
            }
            double cross = extra == 0 ? 0 : args[0];
            // 첫 곡선만 직교 축의 이동을 명시할 수 있다.
            for (int i = extra; i < size; i += 4) {
                if (horizontal) {
                    curve(args[i], cross, args[i + 1], args[i + 2], args[i + 3], 0);
                } else {
                    curve(cross, args[i], args[i + 1], args[i + 2], 0, args[i + 3]);
                }
                cross = 0;
            }
        }

        /** Appends relative curves with alternate tangent directions and an optional final delta. / 교대 접선 방향과 선택 최종 증분으로 상대 곡선을 덧붙인다.
         * @param horizontal whether the first curve starts with a horizontal tangent / 첫 곡선이 가로 접선으로 시작하는지 여부
         * @throws PdfException on invalid curve operands / 곡선 피연산자가 잘못되었을 때
         */
        private void mixedCurves(boolean horizontal) throws PdfException {
            int extra = size & 3;
            if (extra > 1 || size < 4) {
                throw fail("Invalid PDF Type 2 alternating curve operands");
            }
            int end = size - extra;
            // 곡선마다 첫 접선의 축을 바꾸고 다섯째 마지막 증분은 반대 좌표에 적용한다.
            for (int i = 0; i < end; i += 4) {
                double cross = extra != 0 && i + 4 == end ? args[end] : 0;
                if (horizontal) {
                    curve(args[i], 0, args[i + 1], args[i + 2], cross, args[i + 3]);
                } else {
                    curve(0, args[i], args[i + 1], args[i + 2], args[i + 3], cross);
                }
                horizontal = !horizontal;
            }
        }

        /** Adds a line to the open contour with bounded accumulated coordinates. / 누적 좌표의 경계를 적용해 열린 윤곽에 직선을 추가한다.
         * @param dx relative horizontal move / 상대 가로 이동량
         * @param dy relative vertical move / 상대 세로 이동량
         * @throws PdfException when no contour is open or movement exceeds bounds / 열린 윤곽이 없거나 이동이 한도를 넘을 때
         */
        private void line(double dx, double dy) throws PdfException {
            requireContour();
            x = coordinate(x + dx);
            y = coordinate(y + dy);
            path.lineTo(x, y);
        }

        /** Adds a cubic with relative control-point and endpoint displacements. / 상대 제어점과 끝점 이동량으로 3차 베지어 곡선을 추가한다.
         * @param dx1 first control x relative to current point / 현재 점에 상대적인 첫 제어점 x
         * @param dy1 first control y relative to current point / 현재 점에 상대적인 첫 제어점 y
         * @param dx2 second control x relative to first control / 첫 제어점에 상대적인 둘째 제어점 x
         * @param dy2 second control y relative to first control / 첫 제어점에 상대적인 둘째 제어점 y
         * @param dx3 endpoint x relative to second control / 둘째 제어점에 상대적인 끝점 x
         * @param dy3 endpoint y relative to second control / 둘째 제어점에 상대적인 끝점 y
         * @throws PdfException when no contour is open or movement exceeds bounds / 열린 윤곽이 없거나 이동이 한도를 넘을 때
         */
        private void curve(double dx1, double dy1, double dx2, double dy2, double dx3, double dy3) throws PdfException {
            requireContour();
            double x1 = coordinate(x + dx1);
            double y1 = coordinate(y + dy1);
            double x2 = coordinate(x1 + dx2);
            double y2 = coordinate(y1 + dy2);
            x = coordinate(x2 + dx3);
            y = coordinate(y2 + dy3);
            path.curveTo(x1, y1, x2, y2, x, y);
        }

        /** Confirms that a move has opened the current contour. / 이동 명령이 현재 윤곽을 열었는지 확인한다.
         * @throws PdfException when there is no current contour / 현재 윤곽이 없을 때
         */
        private void requireContour() throws PdfException {
            if (!opened) {
                throw fail("PDF Type 2 path segment precedes its move");
            }
        }

        /** Completes the glyph and closes its final contour. / 글리프를 끝내고 마지막 윤곽을 닫는다.
         * @throws PdfException if endchar contains invalid operands / endchar 피연산자가 잘못되었을 때
         */
        private void finish() throws PdfException {
            width(size == 1);
            exact(0);
            if (opened) {
                path.closePath();
            }
        }

        /** Pushes a numeric operand within the stack bound. / 스택 경계 안에 숫자 피연산자를 쌓는다.
         * @param value operand to store / 보관할 피연산자
         * @throws PdfException when the operand stack is full / 피연산자 스택이 가득 찼을 때
         */
        private void push(double value) throws PdfException {
            if (size == args.length) {
                throw fail("PDF Type 2 operand stack overflow");
            }
            args[size++] = value;
        }

        /** Removes the most recent numeric operand. / 가장 최근 숫자 피연산자를 꺼낸다.
         * @return top stack value / 스택 맨 위 값
         * @throws PdfException if no operand is present / 피연산자가 없을 때
         */
        private double pop() throws PdfException {
            if (size == 0) {
                throw fail("PDF Type 2 operand stack underflow");
            }
            return args[--size];
        }

        /** Converts a value required to be an exact integer. / 정확한 정수여야 하는 값을 변환한다.
         * @param value numeric operand / 숫자 피연산자
         * @return exact signed integer / 정확한 부호 있는 정수
         * @throws PdfException when the operand is not integral / 피연산자가 정수가 아닐 때
         */
        private int integer(double value) throws PdfException {
            int number = (int) value;
            if (value != number) {
                throw fail("Expected integer PDF Type 2 operand");
            }
            return number;
        }

        /** Checks the exact number of operands for a fixed operation. / 고정 연산의 정확한 피연산자 개수를 확인한다.
         * @param count required stack size / 필요한 스택 크기
         * @throws PdfException on a bad operand count / 피연산자 수가 잘못되었을 때
         */
        private void exact(int count) throws PdfException {
            if (size != count) {
                throw fail("Invalid PDF Type 2 operand count");
            }
        }

        /** Checks groups of repeated operands. / 반복 피연산자 그룹을 확인한다.
         * @param group grouping width / 그룹 너비
         * @param min minimum stack size / 최소 스택 크기
         * @throws PdfException when the operands cannot be grouped / 피연산자를 그룹으로 나눌 수 없을 때
         */
        private void multiple(int group, int min) throws PdfException {
            multiple(group, min, 0);
        }

        /** Checks groups of repeated operands followed by a fixed suffix. / 반복 피연산자 그룹과 뒤따르는 고정 접미부를 확인한다.
         * @param group grouping width / 그룹 너비
         * @param min minimum total stack size / 전체 최소 스택 크기
         * @param suffix fixed operands at the end / 끝에 있는 고정 피연산자 수
         * @throws PdfException when the operands cannot be grouped / 피연산자를 그룹으로 나눌 수 없을 때
         */
        private void multiple(int group, int min, int suffix) throws PdfException {
            if (size < min || (size - suffix) % group != 0) {
                throw fail("Invalid PDF Type 2 operand groups");
            }
        }

        /** Checks a design-space coordinate before appending it to the path. / 경로에 넣기 전에 설계 공간 좌표를 확인한다.
         * @param value accumulated coordinate / 누적 좌표
         * @return validated coordinate / 검증한 좌표
         * @throws PdfException when the value exceeds the finite safe range / 값이 유한한 안전 범위를 넘을 때
         */
        private double coordinate(double value) throws PdfException {
            if (!(Math.abs(value) <= MAX_COORDINATE)) {
                throw PdfLexer.limit("PDF Type 2 coordinate exceeds its budget", offset);
            }
            return value;
        }

        /** Creates a diagnostic at the current byte of the charstring. / charstring 현재 바이트의 진단을 만든다.
         * @param message diagnostic text / 진단 텍스트
         * @return positioned PDF exception / 위치를 포함한 PDF 예외
         */
        private PdfException fail(String message) {
            return PdfLexer.error(message, offset);
        }
    }

    /** Reads bounded Type 2 operand encodings and skips declared mask bytes. / 경계를 제한한 Type 2 피연산자 부호를 읽고 선언 마스크 바이트를 건너뛴다. */
    private static final class Cursor {
        /** Current routine bytes. / 현재 루틴 바이트. */
        private final PdfSfnt.Table table;
        /** Relative position of the next byte. / 다음 바이트의 상대 위치. */
        int position;

        /** Creates an independent cursor for one charstring call. / charstring 호출 하나의 독립 커서를 만든다.
         * @param table glyph or subroutine region / 글리프 또는 서브루틴 영역
         */
        Cursor(PdfSfnt.Table table) {
            this.table = table;
        }

        /** Consumes one unsigned byte. / 부호 없는 바이트 하나를 소비한다.
         * @return next byte / 다음 바이트
         * @throws PdfException on a truncated operand / 피연산자가 잘렸을 때
         */
        int u8() throws PdfException {
            return table.u8(position++);
        }

        /** Advances past a validated hint mask. / 검증한 힌트 마스크를 건너뛴다.
         * @param count mask byte count / 마스크 바이트 개수
         * @throws PdfException when the mask is truncated / 마스크가 잘렸을 때
         */
        void skip(int count) throws PdfException {
            table.check(position, count);
            position += count;
        }

        /** Decodes a number from its first encoded byte. / 부호화한 첫 바이트에서 숫자를 디코딩한다.
         * @param first leading byte / 선행 바이트
         * @return signed integer or fixed-point operand / 부호 있는 정수 또는 고정 소수점 피연산자
         * @throws PdfException if operands are cut short / 피연산자가 잘렸을 때
         */
        double number(int first) throws PdfException {
            if (first <= 246 && first >= 32) {
                return first - 139;
            }
            if (first <= 250 && first >= 247) {
                return (first - 247) * 256 + u8() + 108;
            }
            if (first <= 254 && first >= 251) {
                return -(first - 251) * 256 - u8() - 108;
            }
            if (first == 28) {
                return (short) ((u8() << 8) | u8());
            }
            int fixed = (int) table.u32(position);
            position += 4;
            return fixed / 65536.0;
        }
    }
}
