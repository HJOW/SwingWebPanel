package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Compiles the bounded arithmetic language of PDF type 4 functions. / PDF 유형 4 함수의 제한된 산술 언어를 해석한다. */
final class PdfCalculatorFunction extends PdfFunction {

    /** Operations and literal types recognized by the calculator. / 계산기에서 인식하는 연산과 리터럴 종류. */
    enum Op {
        /** Integer constant. / 정수 상수. */
        INTEGER,
        /** Real constant. / 실수 상수. */
        REAL,
        /** Push true. / 참 값 넣기. */
        TRUE,
        /** Push false. / 거짓 값 넣기. */
        FALSE,
        /** Absolute value. / 절댓값. */
        ABS,
        /** Adds two numbers. / 숫자 두 개를 더한다. */
        ADD,
        /** Boolean or bitwise conjunction. / 불리언 또는 비트 논리곱. */
        AND,
        /** Arctangent in degrees. / 도 단위의 아크탄젠트. */
        ATAN,
        /** Logical bit shift. / 논리 비트 이동. */
        BITSHIFT,
        /** Round towards positive infinity. / 양의 무한대 방향으로 올림. */
        CEILING,
        /** Copy the top stack entries. / 스택 위쪽 항목 복사. */
        COPY,
        /** Cosine using degrees. / 도 단위 코사인. */
        COS,
        /** Convert to integer. / 정수로 변환. */
        CVI,
        /** Convert to real. / 실수로 변환. */
        CVR,
        /** Real division. / 실수 나눗셈. */
        DIV,
        /** Duplicate the top stack entry. / 스택 맨 위 항목 복사. */
        DUP,
        /** Test equality. / 동등성 검사. */
        EQ,
        /** Exchange two stack entries. / 스택 항목 두 개 교환. */
        EXCH,
        /** Raises a base to a power. / 밑의 거듭제곱을 계산한다. */
        EXP,
        /** Round towards negative infinity. / 음의 무한대 방향으로 내림. */
        FLOOR,
        /** Test greater than or equal. / 크거나 같은지 검사. */
        GE,
        /** Test strictly greater. / 더 큰지 검사. */
        GT,
        /** Integer division. / 정수 나눗셈. */
        IDIV,
        /** Execute a block when a condition is true. / 조건이 참일 때 블록 실행. */
        IF,
        /** Execute the block selected by a condition. / 조건이 선택한 블록 실행. */
        IFELSE,
        /** Duplicate an indexed entry. / 위치로 지정한 항목 복사. */
        INDEX,
        /** Test less than or equal. / 작거나 같은지 검사. */
        LE,
        /** Natural logarithm. / 자연 로그. */
        LN,
        /** Base ten logarithm. / 상용 로그. */
        LOG,
        /** Test strictly less. / 더 작은지 검사. */
        LT,
        /** Integer remainder. / 정수 나머지. */
        MOD,
        /** Multiplies two numbers. / 숫자 두 개를 곱한다. */
        MUL,
        /** Test inequality. / 서로 다른지 검사. */
        NE,
        /** Arithmetic negation. / 산술 부호 반전. */
        NEG,
        /** Boolean negation or bitwise complement. / 불리언 부정 또는 비트 보수. */
        NOT,
        /** Boolean or bitwise disjunction. / 불리언 또는 비트 논리합. */
        OR,
        /** Discard top stack entry. / 스택 맨 위 항목 제거. */
        POP,
        /** Rotate a section of the stack. / 스택 일부 순환. */
        ROLL,
        /** Round to nearest with positive tie direction. / 가까운 정수로 반올림하고 중간값은 큰 쪽으로 처리. */
        ROUND,
        /** Sine using degrees. / 도 단위 사인. */
        SIN,
        /** Square root. / 제곱근. */
        SQRT,
        /** Subtracts one number from another. / 한 숫자에서 다른 숫자를 뺀다. */
        SUB,
        /** Discard the fractional part. / 소수 부분 버리기. */
        TRUNCATE,
        /** Boolean or bitwise exclusive disjunction. / 불리언 또는 비트 배타적 논리합. */
        XOR
    }

    /** One validated action with its source position and any immediate arguments. / 원본 위치와 즉시 인수를 담은 검증한 작업 하나. */
    static final class Instruction {
        /** Action to take. / 실행할 작업. */
        final Op operation;
        /** Byte offset in the decoded calculator stream. / 해제한 계산기 스트림의 바이트 위치. */
        final long offset;
        /** Value for a numeric literal. / 숫자 리터럴의 값. */
        final double value;
        /** Instructions to run for a true condition. / 조건이 참일 때 실행할 명령. */
        final Instruction[] yes;
        /** Instructions to run for a false condition, or null. / 조건이 거짓일 때 실행할 명령 또는 null. */
        final Instruction[] no;

        /** Records a literal, regular operator or conditional operator. / 리터럴, 일반 연산자 또는 조건 연산자를 보관한다.
         * @param operation action to take / 실행할 작업
         * @param offset source byte offset / 원본 바이트 위치
         * @param value numeric constant / 숫자 상수
         * @param yes conditional true branch / 조건의 참 분기
         * @param no conditional false branch / 조건의 거짓 분기
         */
        Instruction(Op operation, long offset, double value, Instruction[] yes, Instruction[] no) {
            this.operation = operation;
            this.offset = offset;
            this.value = value;
            this.yes = yes;
            this.no = no;
        }
    }

    /** Largest supported decoded calculator stream. / 지원하는 가장 큰 해제 계산기 스트림. */
    private static final int MAX_SOURCE = 128 * 1024;
    /** Largest number of compiled instructions per function. / 함수마다 컴파일할 최대 명령 수. */
    private static final int MAX_INSTRUCTIONS = 8192;
    /** Deepest supported conditional nesting. / 지원하는 최대 조건문 중첩. */
    private static final int MAX_DEPTH = 32;
    /** Conservative budget charge for a compiled operation and block arrays. / 컴파일한 작업과 블록 배열에 보수적으로 적용하는 예산. */
    private static final int BYTES_PER_INSTRUCTION = 80;

    /** Recognition table excluding internal literal placeholders. / 내부 리터럴 자리표시자를 제외한 인식 표. */
    private static final Map<String, Op> OPERATORS = new HashMap<String, Op>();

    static {
        // 규격의 소문자 연산자를 허용하고 숫자 상수 종류는 어휘 분석으로만 만든다.
        for (Op op : Op.values()) {
            if (op != Op.INTEGER && op != Op.REAL) {
                OPERATORS.put(op.name().toLowerCase(Locale.ENGLISH), op);
            }
        }
    }

    /** Reusable numeric stack per worker thread. / 작업 스레드마다 재사용하는 숫자 스택. */
    private static final ThreadLocal<PdfCalculatorStack> STACKS = new ThreadLocal<PdfCalculatorStack>() {
        /** Creates an empty stack for a worker thread. / 작업 스레드를 위한 빈 스택을 만든다.
         * @return bounded calculator stack / 한도가 있는 계산기 스택
         */
        protected PdfCalculatorStack initialValue() {
            return new PdfCalculatorStack();
        }
    };

    /** Validated program with no loadable procedures or general PostScript objects. / 로드할 절차나 일반 PostScript 객체가 없는 검증한 프로그램. */
    private final Instruction[] instructions;
    /** Estimated memory retained by the program. / 프로그램이 보관할 것으로 추정한 메모리. */
    private final int retainedBytes;
    /** Estimated code and bulk stack work per sample. / 샘플당 명령·일괄 스택 작업 추정량. */
    private final int work;

    /** Binds a parsed program to its validated input and output ranges. / 해석한 프로그램을 검증한 입력과 출력 구간에 연결한다.
     * @param domain input intervals / 입력 구간
     * @param range output intervals / 출력 구간
     * @param instructions compiled program / 컴파일한 프로그램
     * @param retainedBytes memory charge / 메모리 사용량
     * @param work estimated sample work / 샘플 작업량 추정
     * @throws PdfException if the output interval does not match / 출력 구간이 맞지 않을 때
     */
    private PdfCalculatorFunction(double[] domain, double[] range, Instruction[] instructions, int retainedBytes, int work) throws PdfException {
        super(domain, range, range.length / 2);
        this.instructions = instructions;
        this.retainedBytes = retainedBytes;
        this.work = work;
    }

    /** Decodes and validates an entire calculator stream. / 계산기 스트림 전체를 해제하고 검증한다.
     * @param file original PDF / 원본 PDF
     * @param stream calculator stream object / 계산기 스트림 객체
     * @param domain input intervals / 입력 구간
     * @param range output intervals / 출력 구간
     * @param maximumBytes remaining memory budget / 남은 메모리 예산
     * @return reusable calculator function / 재사용할 계산 함수
     * @throws IOException if decoding or syntax validation fails / 해제 또는 문법 검증에 실패했을 때
     */
    static PdfCalculatorFunction read(PdfFile file, PdfFile.Indirect stream, double[] domain, double[] range,
            int maximumBytes) throws IOException {
        byte[] code = file.decodedStream(stream, Math.min(MAX_SOURCE, maximumBytes));
        PdfInput input = new PdfInput(code);
        try {
            PdfLexer lexer = new PdfLexer(input, 0, code.length);
            PdfLexer.Token start = lexer.next();
            if (!word(start, "{")) {
                throw PdfLexer.error("PDF calculator must start with an opening brace", start.offset);
            }
            int maximumInstructions = Math.min(MAX_INSTRUCTIONS, maximumBytes / BYTES_PER_INSTRUCTION);
            Parser parser = new Parser(lexer, maximumInstructions);
            Instruction[] instructions = parser.block(0);
            PdfLexer.Token end = lexer.next();
            if (end.type != PdfLexer.Type.END) {
                throw PdfLexer.error("Trailing tokens after PDF calculator block", end.offset);
            }
            return new PdfCalculatorFunction(domain, range, instructions, BYTES_PER_INSTRUCTION * parser.instructionsRead,
                    parser.instructionsRead + parser.bulkOperations * PdfCalculatorStack.MAX_STACK);
        } finally {
            input.close();
        }
    }

    /** Returns this function's estimated persistent storage. / 이 함수가 보관할 것으로 추정한 메모리를 돌려준다.
     * @return approximate compiled bytes / 컴파일 결과의 추정 바이트 수
     */
    int retainedBytes() {
        return retainedBytes;
    }

    /** Estimates the parsed instruction and bulk stack cost per sampled point. / 점 하나의 해석한 명령과 일괄 스택 작업량을 추정한다.
     * @return estimated work units / 추정한 작업 단위
     */
    int work() {
        return work;
    }

    /** Evaluates the program after pushing inputs in order. / 입력을 순서대로 넣은 뒤 프로그램을 평가한다.
     * @param input input coordinates / 입력 좌표
     * @param output result coordinates / 결과 좌표
     * @throws PdfException on calculator failure / 계산기 실행 실패 시
     */
    void compute(double[] input, double[] output) throws PdfException {
        PdfCalculatorStack stack = STACKS.get();
        stack.reset();
        // 입력 좌표는 정의역에 맞춘 실수로 스택 아래에서 위로 쌓는다.
        for (int i = 0; i < input.length; i++) {
            stack.pushInput(boundedInput(input, i));
        }
        stack.execute(instructions);
        stack.results(output);
    }

    /** Evaluates the program for a single scalar without allocating its input array. / 입력 배열을 만들지 않고 단일 값으로 프로그램을 평가한다.
     * @param input bounded input coordinate / 정의역에 맞춘 입력 좌표
     * @param output result coordinates / 결과 좌표
     * @throws PdfException on calculator failure / 계산기 실행 실패 시
     */
    void computeScalar(double input, double[] output) throws PdfException {
        PdfCalculatorStack stack = STACKS.get();
        stack.reset();
        stack.pushInput(input);
        stack.execute(instructions);
        stack.results(output);
    }

    /** Tests a literal keyword or brace independent of similarly spelled names. / 이름과 구분하여 키워드 또는 중괄호를 비교한다.
     * @param token lexer token / 어휘 토큰
     * @param word exact word spelling / 정확한 단어 표기
     * @return true if the token is the requested keyword / 지정한 키워드면 true
     */
    private static boolean word(PdfLexer.Token token, String word) {
        return token.type == PdfLexer.Type.WORD && word.equals(token.text);
    }

    /** Parses calculator blocks without putting synthetic procedures on the value stack. / 값 스택에 가상 절차를 올리지 않고 계산기 블록을 읽는다. */
    private static final class Parser {
        /** Lexer using the PDF calculator syntax. / PDF 계산기 문법 어휘 분석기. */
        private final PdfLexer lexer;
        /** Maximum compiled instructions for this stream. / 이 스트림의 컴파일 명령 수 한도. */
        private final int maximumInstructions;
        /** Running count of all nodes and blocks. / 읽은 전체 노드와 블록의 개수. */
        private int instructionsRead;
        /** Count of instructions that can move a complete stack section. / 스택 구역 전체를 움직일 수 있는 명령 수. */
        private int bulkOperations;

        /** Creates a parser bounded by the caller's remaining program storage. / 호출자가 남긴 프로그램 저장 예산으로 해석기를 만든다.
         * @param lexer calculator stream tokens / 계산기 스트림 토큰
         * @param maximumInstructions program size budget / 프로그램 크기 예산
         */
        Parser(PdfLexer lexer, int maximumInstructions) {
            this.lexer = lexer;
            this.maximumInstructions = maximumInstructions;
        }

        /** Reads the body of one already opened brace-delimited block. / 시작 중괄호를 읽은 블록 하나의 본문을 읽는다.
         * @param depth current nested block depth / 현재 블록 중첩 깊이
         * @return validated instructions / 검증한 명령
         * @throws IOException on invalid tokens, unclosed blocks or resource limits / 토큰 오류, 닫히지 않은 블록 또는 예산 초과 시
         */
        Instruction[] block(int depth) throws IOException {
            if (depth == MAX_DEPTH) {
                throw PdfLexer.limit("PDF calculator block nesting exceeds its budget", lexer.position());
            }
            charge(lexer.position());
            List<Instruction> instructions = new ArrayList<Instruction>();
            // 닫는 중괄호까지 상수, 규격 연산자 또는 바로 이어지는 조건 분기를 읽는다.
            while (true) {
                PdfLexer.Token token = lexer.next();
                if (word(token, "}")) {
                    return instructions.toArray(new Instruction[instructions.size()]);
                }
                charge(token.offset);
                if (word(token, "{")) {
                    instructions.add(condition(token.offset, depth));
                } else if (token.type == PdfLexer.Type.INTEGER || token.type == PdfLexer.Type.REAL) {
                    instructions.add(number(token));
                } else {
                    Op op = token.type == PdfLexer.Type.WORD ? OPERATORS.get(token.text) : null;
                    if (op == null || op == Op.IF || op == Op.IFELSE) {
                        throw PdfLexer.error("Unsupported or misplaced PDF calculator token", token.offset);
                    }
                    if (op == Op.COPY || op == Op.ROLL) {
                        bulkOperations++;
                    }
                    instructions.add(new Instruction(op, token.offset, 0, null, null));
                }
            }
        }

        /** Parses the required operator immediately after one or two branch blocks. / 분기 블록 하나 또는 두 개 바로 뒤에 오는 필수 연산자를 읽는다.
         * @param offset position of the branch opening / 분기 시작 위치
         * @param depth enclosing block depth / 상위 블록 깊이
         * @return compiled conditional instruction / 컴파일한 조건 명령
         * @throws IOException if the conditional syntax is invalid / 조건문 문법이 잘못되었을 때
         */
        private Instruction condition(long offset, int depth) throws IOException {
            Instruction[] yes = block(depth + 1);
            PdfLexer.Token next = lexer.next();
            if (word(next, "if")) {
                return new Instruction(Op.IF, offset, 0, yes, null);
            }
            if (word(next, "{")) {
                Instruction[] no = block(depth + 1);
                if (word(lexer.next(), "ifelse")) {
                    return new Instruction(Op.IFELSE, offset, 0, yes, no);
                }
            }
            throw PdfLexer.error("Invalid PDF calculator branch syntax", offset);
        }

        /** Converts a standard PDF numeric token into an integer or a finite real. / 표준 PDF 숫자 토큰을 정수 또는 유한 실수로 바꾼다.
         * @param token numeric token / 숫자 토큰
         * @return constant instruction / 상수 명령
         * @throws PdfException if the value cannot be represented / 값을 표현할 수 없을 때
         */
        private static Instruction number(PdfLexer.Token token) throws PdfException {
            double value;
            try {
                value = Double.parseDouble(token.text);
            } catch (NumberFormatException e) {
                throw PdfLexer.error("Invalid PDF calculator number", token.offset);
            }
            if (Double.isNaN(value) || Double.isInfinite(value)) {
                throw PdfLexer.error("Nonfinite PDF calculator literal", token.offset);
            }
            Op type = token.type == PdfLexer.Type.INTEGER && value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE
                    ? Op.INTEGER : Op.REAL;
            return new Instruction(type, token.offset, value, null, null);
        }

        /** Accounts for one instruction or block allocation. / 명령 또는 블록 할당 하나를 예산에서 계산한다.
         * @param offset source location / 원본 위치
         * @throws PdfException if compiled code exceeds the budget / 컴파일 코드가 예산을 넘을 때
         */
        private void charge(long offset) throws PdfException {
            if (++instructionsRead > maximumInstructions) {
                throw PdfLexer.limit("PDF calculator instruction count exceeds its budget", offset);
            }
        }
    }
}
