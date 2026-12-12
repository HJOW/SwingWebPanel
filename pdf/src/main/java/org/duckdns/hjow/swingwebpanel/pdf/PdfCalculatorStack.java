package org.duckdns.hjow.swingwebpanel.pdf;

import org.duckdns.hjow.swingwebpanel.pdf.PdfCalculatorFunction.Instruction;
import org.duckdns.hjow.swingwebpanel.pdf.PdfCalculatorFunction.Op;

/** Evaluates PDF calculator instructions on a bounded, typed numeric stack. / 한도가 있는 타입 지정 숫자 스택에서 PDF 계산 명령을 평가한다. */
final class PdfCalculatorStack {

    /** Type tag of a signed 32-bit integer. / 부호 있는 32비트 정수의 타입. */
    private static final byte INTEGER = 1;
    /** Type tag of a finite real number. / 유한한 실수의 타입. */
    private static final byte REAL = 2;
    /** Type tag of true or false. / 참 또는 거짓의 타입. */
    private static final byte BOOLEAN = 3;
    /** Number of supported value slots, exceeding the required 100. / 규격의 최소 100보다 큰 값 공간의 개수. */
    private static final int MAX_STACK = 128;
    /** Maximum executed instructions and bulk stack work per evaluation. / 평가 한 번의 실행 명령과 일괄 스택 작업 한도. */
    private static final int MAX_WORK = 65536;

    /** Operand values in bottom-to-top order. / 아래에서 위 순서로 저장한 피연산자 값. */
    private final double[] values = new double[MAX_STACK];
    /** Type tag corresponding to each operand. / 각 피연산자에 해당하는 타입. */
    private final byte[] types = new byte[MAX_STACK];
    /** Next empty operand slot. / 다음 빈 피연산자 위치. */
    private int size;
    /** Charging budget for the current calculation. / 현재 계산에서 남은 작업량. */
    private int remaining;
    /** Current instruction's decoded stream offset. / 현재 명령의 디코딩한 스트림 위치. */
    private long offset;

    /** Creates an empty stack whose storage can be reused. / 저장 공간을 재사용할 빈 스택을 만든다. */
    PdfCalculatorStack() {
        reset();
    }

    /** Starts a fresh calculation without exposing previously stored operands. / 이전 피연산자를 노출하지 않고 새 계산을 시작한다. */
    void reset() {
        size = 0;
        remaining = MAX_WORK;
        offset = 0;
    }

    /** Adds one bounded input as a real operand. / 범위를 적용한 입력 하나를 실수 피연산자로 넣는다.
     * @param value input coordinate / 입력 좌표
     * @throws PdfException if the value is invalid or the stack is full / 값이 잘못되었거나 스택이 가득 찼을 때
     */
    void pushInput(double value) throws PdfException {
        push(value, REAL);
    }

    /** Runs the instructions in one branch or the outer program. / 전체 프로그램 또는 분기 하나의 명령을 실행한다.
     * @param instructions validated code block / 검증한 코드 블록
     * @throws PdfException on calculator errors or resource limits / 계산 오류 또는 자원 한도 초과 시
     */
    void execute(Instruction[] instructions) throws PdfException {
        // 해석을 마친 연산자만 순서대로 실행하며, 조건에서 선택한 하위 구역에만 들어간다.
        for (Instruction instruction : instructions) {
            offset = instruction.offset;
            charge(1);
            Op operation = instruction.operation;
            switch (operation) {
                case INTEGER:
                    push(instruction.value, INTEGER);
                    break;
                case REAL:
                    push(instruction.value, REAL);
                    break;
                case TRUE:
                case FALSE:
                    pushBoolean(operation == Op.TRUE);
                    break;
                case IF:
                case IFELSE:
                    require(1);
                    if (types[--size] != BOOLEAN) {
                        throw error("Conditional requires a boolean");
                    }
                    Instruction[] branch = values[size] != 0 ? instruction.yes : instruction.no;
                    if (branch != null) {
                        execute(branch);
                    }
                    break;
                case DUP:
                case EXCH:
                case POP:
                case COPY:
                case INDEX:
                case ROLL:
                    reorder(operation);
                    break;
                case ABS: case NEG: case NOT: case CEILING: case FLOOR: case ROUND: case TRUNCATE:
                case CVI: case CVR: case SQRT: case SIN: case COS: case LN: case LOG:
                    unary(operation);
                    break;
                case EQ: case NE: case LT: case LE: case GT: case GE:
                    compare(operation);
                    break;
                case AND: case OR: case XOR: case BITSHIFT:
                    bitwise(operation);
                    break;
                default:
                    arithmetic(operation);
                    break;
            }
        }
    }

    /** Copies the final numeric stack after checking the declared result arity. / 선언한 출력 수를 확인하고 최종 숫자 스택을 복사한다.
     * @param output output coordinate storage / 출력 좌표 저장 공간
     * @throws PdfException if values are missing, extra or non-numeric / 값이 부족하거나 많거나 숫자가 아닐 때
     */
    void results(double[] output) throws PdfException {
        if (size != output.length) {
            throw error("Stack size does not match Range");
        }
        // 출력은 스택 아래부터의 순서를 따르며 불리언은 결과 성분이 될 수 없다.
        for (int i = 0; i < size; i++) {
            output[i] = numeric(i);
        }
    }

    /** Applies one arithmetic operation to two numeric operands. / 숫자 피연산자 둘에 산술 연산을 적용한다.
     * @param operation numeric operator / 숫자 연산자
     * @throws PdfException if the input or result is invalid / 입력 또는 결과가 잘못되었을 때
     */
    private void arithmetic(Op operation) throws PdfException {
        require(2);
        int right = --size;
        int left = --size;
        double a = numeric(left);
        double b = numeric(right);
        switch (operation) {
            case ADD:
                pushArithmetic(a + b, types[left], types[right]);
                break;
            case SUB:
                pushArithmetic(a - b, types[left], types[right]);
                break;
            case MUL:
                pushArithmetic(a * b, types[left], types[right]);
                break;
            case DIV:
                push(a / b, REAL);
                break;
            case IDIV:
            case MOD:
                int numerator = integer(left);
                int divisor = integer(right);
                // Java의 정수 예외나 끝값 넘침을 PDF 계산 오류로 변환한다.
                if (divisor == 0 || (operation == Op.IDIV && numerator == Integer.MIN_VALUE && divisor == -1)) {
                    throw error("Undefined integer quotient or remainder");
                }
                push(operation == Op.IDIV ? numerator / divisor : numerator % divisor, INTEGER);
                break;
            case ATAN:
                if (a == 0 && b == 0) {
                    throw error("Undefined arctangent");
                }
                double angle = Math.toDegrees(Math.atan2(a, b));
                push(angle < 0 ? angle + 360 : angle, REAL);
                break;
            case EXP:
                push(Math.pow(a, b), REAL);
                break;
            default:
                throw new AssertionError(operation);
        }
    }

    /** Applies the specified one-operand arithmetic or logical operation. / 지정한 단항 산술 또는 논리 연산을 적용한다.
     * @param operation unary operator / 단항 연산자
     * @throws PdfException on invalid operand type, value or result / 피연산자 종류·값 또는 결과 오류 시
     */
    private void unary(Op operation) throws PdfException {
        require(1);
        int index = --size;
        byte type = types[index];
        if (operation == Op.NOT) {
            if (type == BOOLEAN) {
                pushBoolean(values[index] == 0);
            } else {
                push(~integer(index), INTEGER);
            }
            return;
        }
        double number = numeric(index);
        switch (operation) {
            case ABS:
                pushArithmetic(Math.abs(number), type, type);
                break;
            case NEG:
                pushArithmetic(-number, type, type);
                break;
            case CEILING:
                push(Math.ceil(number), type);
                break;
            case FLOOR:
                push(Math.floor(number), type);
                break;
            case ROUND:
                double lower = Math.floor(number);
                push(number - lower >= .5 ? lower + 1 : lower, type);
                break;
            case TRUNCATE:
                push(truncate(number), type);
                break;
            case CVI:
                double integral = truncate(number);
                if (integral < Integer.MIN_VALUE || integral > Integer.MAX_VALUE) {
                    throw error("Integer conversion out of range");
                }
                push(integral, INTEGER);
                break;
            case CVR:
                push(number, REAL);
                break;
            case SQRT:
                push(Math.sqrt(number), REAL);
                break;
            case LN:
                push(Math.log(number), REAL);
                break;
            case LOG:
                push(Math.log10(number), REAL);
                break;
            case SIN:
                push(Math.sin(Math.toRadians(number % 360)), REAL);
                break;
            case COS:
                push(Math.cos(Math.toRadians(number % 360)), REAL);
                break;
            default:
                throw new AssertionError(operation);
        }
    }

    /** Compares numbers or checks equality of simple values. / 숫자를 비교하거나 단순 값의 동등성을 확인한다.
     * @param operation comparison operator / 비교 연산자
     * @throws PdfException if a required numeric operand is absent / 필요한 숫자 피연산자가 없을 때
     */
    private void compare(Op operation) throws PdfException {
        require(2);
        int right = --size;
        int left = --size;
        if (operation == Op.EQ || operation == Op.NE) {
            boolean equal = ((types[left] == BOOLEAN) == (types[right] == BOOLEAN)) && values[left] == values[right];
            pushBoolean(operation == Op.EQ ? equal : !equal);
            return;
        }
        double a = numeric(left);
        double b = numeric(right);
        switch (operation) {
            case LT:
                pushBoolean(a < b);
                break;
            case LE:
                pushBoolean(a <= b);
                break;
            case GT:
                pushBoolean(a > b);
                break;
            case GE:
                pushBoolean(a >= b);
                break;
            default:
                throw new AssertionError(operation);
        }
    }

    /** Applies boolean or integer bit operations. / 불리언 또는 정수의 비트 연산을 적용한다.
     * @param operation logical operator / 논리 연산자
     * @throws PdfException if operand types are incompatible / 피연산자 종류가 맞지 않을 때
     */
    private void bitwise(Op operation) throws PdfException {
        require(2);
        int right = --size;
        int left = --size;
        if (operation == Op.BITSHIFT) {
            int a = integer(left);
            int shifts = integer(right);
            // Java의 이동량 나머지 동작을 피하고 우측 이동은 부호를 채우지 않는다.
            int value = shifts <= -32 || shifts >= 32 ? 0 : shifts < 0 ? a >>> -shifts : a << shifts;
            push(value, INTEGER);
            return;
        }
        boolean logical = types[left] == BOOLEAN && types[right] == BOOLEAN;
        int a = logical ? (int) values[left] : integer(left);
        int b = logical ? (int) values[right] : integer(right);
        int result;
        switch (operation) {
            case AND:
                result = a & b;
                break;
            case OR:
                result = a | b;
                break;
            case XOR:
                result = a ^ b;
                break;
            default:
                throw new AssertionError(operation);
        }
        push(result, logical ? BOOLEAN : INTEGER);
    }

    /** Handles operand rearrangement without interpreting the stored values as code. / 저장 값을 코드로 해석하지 않고 피연산자 배치를 바꾼다.
     * @param operation stack operator / 스택 연산자
     * @throws PdfException for invalid indices or stack limits / 잘못된 인덱스 또는 스택 한도 초과 시
     */
    private void reorder(Op operation) throws PdfException {
        switch (operation) {
            case DUP:
                require(1);
                push(values[size - 1], types[size - 1]);
                break;
            case EXCH:
                require(2);
                swap(size - 1, size - 2);
                break;
            case POP:
                require(1);
                size--;
                break;
            case COPY:
                require(1);
                int count = integer(--size);
                checkCount(count);
                room(count);
                charge(count);
                System.arraycopy(values, size - count, values, size, count);
                System.arraycopy(types, size - count, types, size, count);
                size += count;
                break;
            case INDEX:
                require(1);
                int fromTop = integer(--size);
                if (fromTop < 0 || fromTop >= size) {
                    throw error("Stack index out of range");
                }
                int index = size - 1 - fromTop;
                push(values[index], types[index]);
                break;
            case ROLL:
                require(2);
                int amount = integer(--size);
                int elements = integer(--size);
                checkCount(elements);
                if (elements != 0) {
                    rotate(elements, amount);
                }
                break;
            default:
                throw new AssertionError(operation);
        }
    }

    /** Rotates the top section right by the requested signed amount. / 스택 위쪽 구역을 요청한 부호 있는 값만큼 오른쪽으로 회전한다.
     * @param count number of stack values in the section / 구역에 들어 있는 스택 값의 수
     * @param amount rotation count / 회전 횟수
     * @throws PdfException if stack work exceeds the budget / 스택 작업량이 예산을 넘을 때
     */
    private void rotate(int count, int amount) throws PdfException {
        int shift = (amount % count + count) % count;
        if (shift != 0) {
            charge(count);
            int start = size - count;
            reverse(start, size);
            reverse(start, start + shift);
            reverse(start + shift, size);
        }
    }

    /** Reverses one half-open stack section in place. / 오른쪽 끝을 제외한 스택 구역의 순서를 바꾼다.
     * @param start first index / 첫 위치
     * @param end index after the last value / 마지막 값 다음 위치
     */
    private void reverse(int start, int end) {
        // 양끝에서 안쪽으로 진행하며 타입과 값을 함께 맞바꾼다.
        for (int left = start, right = end - 1; left < right; left++, right--) {
            swap(left, right);
        }
    }

    /** Exchanges two occupied stack slots and their type tags. / 사용 중인 스택 위치 두 곳의 값과 타입을 바꾼다.
     * @param first first stack index / 첫 스택 위치
     * @param second second stack index / 둘째 스택 위치
     */
    private void swap(int first, int second) {
        double value = values[first];
        byte type = types[first];
        values[first] = values[second];
        types[first] = types[second];
        values[second] = value;
        types[second] = type;
    }

    /** Obtains an integer operand with type checking. / 타입을 확인하고 정수 피연산자를 얻는다.
     * @param index existing stack slot / 기존 스택 위치
     * @return integer operand / 정수 피연산자
     * @throws PdfException if the operand has an incompatible type / 피연산자 타입이 맞지 않을 때
     */
    private int integer(int index) throws PdfException {
        if (types[index] != INTEGER) {
            throw error("Integer operand required");
        }
        return (int) values[index];
    }

    /** Obtains a real or integer operand. / 실수 또는 정수 피연산자를 얻는다.
     * @param index existing stack slot / 기존 스택 위치
     * @return numeric operand / 숫자 피연산자
     * @throws PdfException if the operand is boolean / 피연산자가 불리언일 때
     */
    private double numeric(int index) throws PdfException {
        if (types[index] == BOOLEAN) {
            throw error("Numeric operand required");
        }
        return values[index];
    }

    /** Pushes a numeric result preserving integer type where the result fits. / 결과가 정수 범위에 들어가면 정수 타입을 보존하는 수치 결과를 넣는다.
     * @param result arithmetic result / 산술 결과
     * @param left source operand type / 원본 피연산자 타입
     * @param right other operand type / 다른 피연산자 타입
     * @throws PdfException if the result is nonfinite or storage is exhausted / 결과가 유한하지 않거나 저장 공간이 부족할 때
     */
    private void pushArithmetic(double result, byte left, byte right) throws PdfException {
        boolean integer = left == INTEGER && right == INTEGER && result >= Integer.MIN_VALUE && result <= Integer.MAX_VALUE;
        push(result, integer ? INTEGER : REAL);
    }

    /** Adds a boolean value using its distinct operand type. / 고유 피연산자 타입으로 불리언 값을 넣는다.
     * @param value boolean value / 불리언 값
     * @throws PdfException if the stack is full / 스택이 가득 찼을 때
     */
    private void pushBoolean(boolean value) throws PdfException {
        push(value ? 1 : 0, BOOLEAN);
    }

    /** Pushes a validated operand. / 검증한 피연산자를 넣는다.
     * @param value operand value / 피연산자 값
     * @param type type tag / 타입
     * @throws PdfException if the value is invalid or the stack is full / 값이 잘못되었거나 스택이 가득 찼을 때
     */
    private void push(double value, byte type) throws PdfException {
        room(1);
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            throw error("Undefined numeric result");
        }
        types[size] = type;
        values[size++] = value;
    }

    /** Ensures that at least the requested operands exist. / 요청한 수 이상의 피연산자가 있는지 확인한다.
     * @param count requested operand count / 요청한 피연산자 수
     * @throws PdfException when waiting operands are insufficient / 대기 중인 피연산자가 부족할 때
     */
    private void require(int count) throws PdfException {
        if (size < count) {
            throw error("Operand stack underflow");
        }
    }

    /** Checks a stack section size. / 스택 구역의 크기를 확인한다.
     * @param count requested section size / 요청한 구역 크기
     * @throws PdfException when the section is outside the stack / 스택 바깥의 구역을 지정했을 때
     */
    private void checkCount(int count) throws PdfException {
        if (count < 0 || count > size) {
            throw error("Stack section out of range");
        }
    }

    /** Checks for available value slots before modifying the stack. / 스택을 바꾸기 전에 남은 값 공간을 확인한다.
     * @param count number of new entries / 추가할 항목 수
     * @throws PdfException on stack overflow / 스택의 크기를 초과했을 때
     */
    private void room(int count) throws PdfException {
        if (count > MAX_STACK - size) {
            throw PdfLexer.limit("PDF calculator operand stack limit exceeded", offset);
        }
    }

    /** Charges execution and bulk stack operations to the evaluation budget. / 실행 및 일괄 스택 작업을 평가 예산에서 차감한다.
     * @param work units to consume / 사용할 작업 단위
     * @throws PdfException if there is no remaining work budget / 남은 작업 예산이 부족할 때
     */
    private void charge(int work) throws PdfException {
        remaining -= work;
        if (remaining < 0) {
            throw PdfLexer.limit("PDF calculator execution exceeds its work budget", offset);
        }
    }

    /** Builds a calculator diagnostic at the failing instruction. / 실패한 명령 위치의 계산기 진단을 만든다.
     * @param message error description / 오류 설명
     * @return typed diagnostic / 유형이 있는 진단
     */
    private PdfException error(String message) {
        return PdfLexer.error("PDF calculator " + message, offset);
    }

    /** Drops the fractional part through rounding toward zero. / 0 방향으로 반올림하여 소수 부분을 버린다.
     * @param value numeric operand / 수치 피연산자
     * @return integer-valued number / 정수 값 수치
     */
    private static double truncate(double value) {
        return value < 0 ? Math.ceil(value) : Math.floor(value);
    }
}
