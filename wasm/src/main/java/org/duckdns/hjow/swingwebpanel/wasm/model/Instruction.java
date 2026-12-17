package org.duckdns.hjow.swingwebpanel.wasm.model;

/**
 * One decoded WebAssembly instruction (Core §5.4). A single class holds the
 * immediate fields used by the different instruction families; unused fields
 * stay at their defaults. Control instructions are linked to their matching
 * {@code else} and {@code end} positions so execution and validation can jump
 * without rescanning.
 * <p>
 * 해석한 WebAssembly 명령 하나(Core §5.4)이다. 하나의 클래스가 명령 계열마다 쓰는
 * 즉시값 필드를 보관하며 쓰지 않는 필드는 기본값으로 남는다. 제어 명령은 짝이 맞는
 * {@code else}·{@code end} 위치와 연결되어 실행과 검증이 다시 훑지 않고 이동할 수 있다.
 */
public final class Instruction {
    /** Opcode of {@code unreachable}. / {@code unreachable} 의 opcode. */
    public static final int UNREACHABLE = 0x00;

    /** Opcode of {@code nop}. / {@code nop} 의 opcode. */
    public static final int NOP = 0x01;

    /** Opcode of {@code block}. / {@code block} 의 opcode. */
    public static final int BLOCK = 0x02;

    /** Opcode of {@code loop}. / {@code loop} 의 opcode. */
    public static final int LOOP = 0x03;

    /** Opcode of {@code if}. / {@code if} 의 opcode. */
    public static final int IF = 0x04;

    /** Opcode of {@code else}. / {@code else} 의 opcode. */
    public static final int ELSE = 0x05;

    /** Opcode of {@code end}. / {@code end} 의 opcode. */
    public static final int END = 0x0b;

    /** Opcode of {@code br}. / {@code br} 의 opcode. */
    public static final int BR = 0x0c;

    /** Opcode of {@code br_if}. / {@code br_if} 의 opcode. */
    public static final int BR_IF = 0x0d;

    /** Opcode of {@code br_table}. / {@code br_table} 의 opcode. */
    public static final int BR_TABLE = 0x0e;

    /** Opcode of {@code return}. / {@code return} 의 opcode. */
    public static final int RETURN = 0x0f;

    /** Opcode of {@code call}. / {@code call} 의 opcode. */
    public static final int CALL = 0x10;

    /** Opcode of {@code call_indirect}. / {@code call_indirect} 의 opcode. */
    public static final int CALL_INDIRECT = 0x11;

    /** Opcode of {@code drop}. / {@code drop} 의 opcode. */
    public static final int DROP = 0x1a;

    /** Opcode of {@code select}. / {@code select} 의 opcode. */
    public static final int SELECT = 0x1b;

    /** Opcode of typed {@code select}. / 타입 지정 {@code select} 의 opcode. */
    public static final int SELECT_TYPED = 0x1c;

    /** Opcode of {@code end} in a constant expression is the same {@link #END}. / 상수 식의 {@code end} 는 같은 {@link #END} 다. */

    /** Decoded opcode; prefixed opcodes combine prefix and sub-opcode. / 해석한 opcode. 접두 opcode는 접두와 하위 번호를 합친다. */
    private final int opcode;

    /** Block type immediate for block, loop and if. / block·loop·if 의 블록 타입 즉시값. */
    private long blockType;

    /** First scalar immediate: constant bits, index, depth or alignment. / 첫 스칼라 즉시값: 상수 비트, 인덱스, 깊이, 정렬. */
    private long a;

    /** Second scalar immediate: offset or second index. / 둘째 스칼라 즉시값: 오프셋 또는 둘째 인덱스. */
    private long b;

    /** Branch table labels without the default label. / 기본 레이블을 뺀 분기 테이블 레이블. */
    private int[] labels;

    /** Raw bytes for vector constants and shuffle masks. / 벡터 상수와 셔플 마스크의 원시 바이트. */
    private byte[] bytes;

    /** Matching else or end instruction index, or -1. / 짝이 맞는 else 또는 end 명령 위치, 없으면 -1. */
    private int match = -1;

    /**
     * Creates an instruction with an opcode.
     * opcode 로 명령을 만든다.
     *
     * @param opcode decoded opcode / 해석한 opcode
     */
    public Instruction(int opcode) {
        this.opcode = opcode;
    }

    /**
     * Returns the decoded opcode.
     * 해석한 opcode 를 반환한다.
     *
     * @return opcode / opcode
     */
    public int getOpcode() {
        return opcode;
    }

    /**
     * Returns the block type immediate.
     * 블록 타입 즉시값을 반환한다.
     *
     * @return s33 block type / s33 블록 타입
     */
    public long getBlockType() {
        return blockType;
    }

    /**
     * Sets the block type immediate.
     * 블록 타입 즉시값을 지정한다.
     *
     * @param blockType s33 block type / s33 블록 타입
     */
    public void setBlockType(long blockType) {
        this.blockType = blockType;
    }

    /**
     * Returns the first scalar immediate.
     * 첫 스칼라 즉시값을 반환한다.
     *
     * @return immediate / 즉시값
     */
    public long getA() {
        return a;
    }

    /**
     * Sets the first scalar immediate.
     * 첫 스칼라 즉시값을 지정한다.
     *
     * @param a immediate / 즉시값
     */
    public void setA(long a) {
        this.a = a;
    }

    /**
     * Returns the second scalar immediate.
     * 둘째 스칼라 즉시값을 반환한다.
     *
     * @return immediate / 즉시값
     */
    public long getB() {
        return b;
    }

    /**
     * Sets the second scalar immediate.
     * 둘째 스칼라 즉시값을 지정한다.
     *
     * @param b immediate / 즉시값
     */
    public void setB(long b) {
        this.b = b;
    }

    /**
     * Returns the branch table labels.
     * 분기 테이블 레이블을 반환한다.
     *
     * @return labels without the default, or null / 기본 레이블을 뺀 목록, 없으면 null
     */
    public int[] getLabels() {
        return labels;
    }

    /**
     * Sets the branch table labels.
     * 분기 테이블 레이블을 지정한다.
     *
     * @param labels labels without the default / 기본 레이블을 뺀 목록
     */
    public void setLabels(int[] labels) {
        this.labels = labels;
    }

    /**
     * Returns the raw immediate bytes.
     * 원시 즉시값 바이트를 반환한다.
     *
     * @return bytes or null / 바이트 또는 null
     */
    public byte[] getBytes() {
        return bytes;
    }

    /**
     * Sets the raw immediate bytes.
     * 원시 즉시값 바이트를 지정한다.
     *
     * @param bytes raw bytes / 원시 바이트
     */
    public void setBytes(byte[] bytes) {
        this.bytes = bytes;
    }

    /**
     * Returns the matching else or end index.
     * 짝이 맞는 else 또는 end 위치를 반환한다.
     *
     * @return instruction index or -1 / 명령 위치 또는 -1
     */
    public int getMatch() {
        return match;
    }

    /**
     * Sets the matching else or end index.
     * 짝이 맞는 else 또는 end 위치를 지정한다.
     *
     * @param match instruction index / 명령 위치
     */
    public void setMatch(int match) {
        this.match = match;
    }

    /**
     * Formats the opcode and first immediate.
     * opcode 와 첫 즉시값을 문자열로 나타낸다.
     *
     * @return text / 문자열
     */
    public String toString() {
        return "0x" + Integer.toHexString(opcode) + (a != 0 ? " " + a : "");
    }
}
