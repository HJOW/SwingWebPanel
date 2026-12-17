package wasmtest;

import java.util.ArrayList;
import java.util.List;

/**
 * One instruction of a text-format expression: its opcode name, immediate
 * atoms and, for structured or folded instructions, nested bodies.
 * 텍스트 형식 식의 명령 하나이다: opcode 이름, 즉시값 원자, 그리고 구조화·접힌
 * 명령의 중첩 본문을 담는다.
 */
public final class Instr {
    /** Opcode name such as {@code i32.const}. / {@code i32.const} 같은 opcode 이름. */
    private final String op;

    /** Immediate atoms in source order. / 원본 순서의 즉시값 원자. */
    private final List<String> immediates = new ArrayList<String>();

    /** Nested instructions of a folded form or of a block. / 접힌 형식 또는 블록의 중첩 명령. */
    private final List<Instr> body = new ArrayList<Instr>();

    /** Folded operand instructions encoded before the opcode. / opcode 앞에 인코딩하는 접힌 피연산자 명령. */
    private final List<Instr> operands = new ArrayList<Instr>();

    /** Else branch of a folded if, or null. / 접힌 if 의 else 가지 또는 null. */
    private List<Instr> elseBody;

    /**
     * Creates an instruction with an opcode name.
     * opcode 이름으로 명령을 만든다.
     *
     * @param op opcode name / opcode 이름
     */
    public Instr(String op) {
        this.op = op;
    }

    /**
     * Returns the opcode name.
     * opcode 이름을 반환한다.
     *
     * @return name / 이름
     */
    public String getOp() {
        return op;
    }

    /**
     * Returns the mutable immediate list.
     * 가변 즉시값 목록을 반환한다.
     *
     * @return immediates / 즉시값
     */
    public List<String> getImmediates() {
        return immediates;
    }

    /**
     * Returns the nested body.
     * 중첩 본문을 반환한다.
     *
     * @return body instructions / 본문 명령
     */
    public List<Instr> getBody() {
        return body;
    }

    /**
     * Returns the folded operand instructions.
     * 접힌 피연산자 명령을 반환한다.
     *
     * @return operand instructions / 피연산자 명령
     */
    public List<Instr> getOperands() {
        return operands;
    }

    /**
     * Returns the else branch.
     * else 가지를 반환한다.
     *
     * @return else instructions or null / else 명령 또는 null
     */
    public List<Instr> getElseBody() {
        return elseBody;
    }

    /**
     * Sets the else branch.
     * else 가지를 지정한다.
     *
     * @param elseBody else instructions / else 명령
     */
    public void setElseBody(List<Instr> elseBody) {
        this.elseBody = elseBody;
    }
}
