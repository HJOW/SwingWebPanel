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

    /** Opcode of {@code local.get}. / {@code local.get} 의 opcode. */
    public static final int LOCAL_GET = 0x20;

    /** Opcode of {@code local.set}. / {@code local.set} 의 opcode. */
    public static final int LOCAL_SET = 0x21;

    /** Opcode of {@code local.tee}. / {@code local.tee} 의 opcode. */
    public static final int LOCAL_TEE = 0x22;

    /** Opcode of {@code global.get}. / {@code global.get} 의 opcode. */
    public static final int GLOBAL_GET = 0x23;

    /** Opcode of {@code global.set}. / {@code global.set} 의 opcode. */
    public static final int GLOBAL_SET = 0x24;

    /** Opcode of {@code table.get}. / {@code table.get} 의 opcode. */
    public static final int TABLE_GET = 0x25;

    /** Opcode of {@code table.set}. / {@code table.set} 의 opcode. */
    public static final int TABLE_SET = 0x26;

    /** First memory load opcode, {@code i32.load}. / 첫 메모리 load opcode, {@code i32.load}. */
    public static final int I32_LOAD = 0x28;

    /** Opcode of {@code i64.load}. / {@code i64.load} 의 opcode. */
    public static final int I64_LOAD = 0x29;

    /** Opcode of {@code f32.load}. / {@code f32.load} 의 opcode. */
    public static final int F32_LOAD = 0x2a;

    /** Opcode of {@code f64.load}. / {@code f64.load} 의 opcode. */
    public static final int F64_LOAD = 0x2b;

    /** Opcode of {@code i32.load8_s}. / {@code i32.load8_s} 의 opcode. */
    public static final int I32_LOAD8_S = 0x2c;

    /** Opcode of {@code i32.load8_u}. / {@code i32.load8_u} 의 opcode. */
    public static final int I32_LOAD8_U = 0x2d;

    /** Opcode of {@code i32.load16_s}. / {@code i32.load16_s} 의 opcode. */
    public static final int I32_LOAD16_S = 0x2e;

    /** Opcode of {@code i32.load16_u}. / {@code i32.load16_u} 의 opcode. */
    public static final int I32_LOAD16_U = 0x2f;

    /** Opcode of {@code i64.load8_s}. / {@code i64.load8_s} 의 opcode. */
    public static final int I64_LOAD8_S = 0x30;

    /** Opcode of {@code i64.load8_u}. / {@code i64.load8_u} 의 opcode. */
    public static final int I64_LOAD8_U = 0x31;

    /** Opcode of {@code i64.load16_s}. / {@code i64.load16_s} 의 opcode. */
    public static final int I64_LOAD16_S = 0x32;

    /** Opcode of {@code i64.load16_u}. / {@code i64.load16_u} 의 opcode. */
    public static final int I64_LOAD16_U = 0x33;

    /** Opcode of {@code i64.load32_s}. / {@code i64.load32_s} 의 opcode. */
    public static final int I64_LOAD32_S = 0x34;

    /** Opcode of {@code i64.load32_u}. / {@code i64.load32_u} 의 opcode. */
    public static final int I64_LOAD32_U = 0x35;

    /** Opcode of {@code i32.store}. / {@code i32.store} 의 opcode. */
    public static final int I32_STORE = 0x36;

    /** Opcode of {@code i64.store}. / {@code i64.store} 의 opcode. */
    public static final int I64_STORE = 0x37;

    /** Opcode of {@code f32.store}. / {@code f32.store} 의 opcode. */
    public static final int F32_STORE = 0x38;

    /** Opcode of {@code f64.store}. / {@code f64.store} 의 opcode. */
    public static final int F64_STORE = 0x39;

    /** Opcode of {@code i32.store8}. / {@code i32.store8} 의 opcode. */
    public static final int I32_STORE8 = 0x3a;

    /** Opcode of {@code i32.store16}. / {@code i32.store16} 의 opcode. */
    public static final int I32_STORE16 = 0x3b;

    /** Opcode of {@code i64.store8}. / {@code i64.store8} 의 opcode. */
    public static final int I64_STORE8 = 0x3c;

    /** Opcode of {@code i64.store16}. / {@code i64.store16} 의 opcode. */
    public static final int I64_STORE16 = 0x3d;

    /** Last memory store opcode, {@code i64.store32}. / 마지막 메모리 store opcode, {@code i64.store32}. */
    public static final int I64_STORE32 = 0x3e;

    /** Opcode of {@code memory.size}. / {@code memory.size} 의 opcode. */
    public static final int MEMORY_SIZE = 0x3f;

    /** Opcode of {@code memory.grow}. / {@code memory.grow} 의 opcode. */
    public static final int MEMORY_GROW = 0x40;

    /** Opcode of {@code i32.const}. / {@code i32.const} 의 opcode. */
    public static final int I32_CONST = 0x41;

    /** Opcode of {@code i64.const}. / {@code i64.const} 의 opcode. */
    public static final int I64_CONST = 0x42;

    /** Opcode of {@code f32.const}. / {@code f32.const} 의 opcode. */
    public static final int F32_CONST = 0x43;

    /** Opcode of {@code f64.const}. / {@code f64.const} 의 opcode. */
    public static final int F64_CONST = 0x44;

    /** First plain numeric opcode, {@code i32.eqz}. / 첫 일반 숫자 opcode, {@code i32.eqz}. */
    public static final int FIRST_NUMERIC = 0x45;

    /** Last plain numeric opcode, {@code i64.extend32_s}. / 마지막 일반 숫자 opcode, {@code i64.extend32_s}. */
    public static final int LAST_NUMERIC = 0xc4;

    /** Opcode of {@code ref.null}. / {@code ref.null} 의 opcode. */
    public static final int REF_NULL = 0xd0;

    /** Opcode of {@code ref.is_null}. / {@code ref.is_null} 의 opcode. */
    public static final int REF_IS_NULL = 0xd1;

    /** Opcode of {@code ref.func}. / {@code ref.func} 의 opcode. */
    public static final int REF_FUNC = 0xd2;

    /** Prefix of the miscellaneous opcodes, {@code 0xFC}. / 기타 opcode 접두, {@code 0xFC}. */
    public static final int PREFIX_FC = 0xfc;

    /** Prefix of the SIMD opcodes, {@code 0xFD}. / SIMD opcode 접두, {@code 0xFD}. */
    public static final int PREFIX_FD = 0xfd;

    /** Opcode of {@code end} in a constant expression is the same {@link #END}. / 상수 식의 {@code end} 는 같은 {@link #END} 다. */

    /** Decoded opcode; prefixed opcodes keep the prefix here and the sub-opcode in {@link #subOpcode}. / 해석한 opcode. 접두 opcode는 접두를 여기에, 하위 번호를 {@link #subOpcode} 에 둔다. */
    private final int opcode;

    /** Sub-opcode after a 0xFC or 0xFD prefix, or -1. / 0xFC·0xFD 접두 뒤의 하위 번호, 없으면 -1. */
    private int subOpcode = -1;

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

    /** Value types of a typed select. / 타입 지정 select 의 값 타입. */
    private ValueType[] valueTypes;

    /** Lane index of a SIMD lane instruction, or -1. / SIMD lane 명령의 lane 위치, 없으면 -1. */
    private int lane = -1;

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
     * Returns the sub-opcode after a prefix.
     * 접두 뒤의 하위 번호를 반환한다.
     *
     * @return sub-opcode or -1 / 하위 번호 또는 -1
     */
    public int getSubOpcode() {
        return subOpcode;
    }

    /**
     * Sets the sub-opcode after a prefix.
     * 접두 뒤의 하위 번호를 지정한다.
     *
     * @param subOpcode sub-opcode / 하위 번호
     */
    public void setSubOpcode(int subOpcode) {
        this.subOpcode = subOpcode;
    }

    /**
     * Returns the lane index of a SIMD lane instruction.
     * SIMD lane 명령의 lane 위치를 반환한다.
     *
     * @return lane index or -1 / lane 위치 또는 -1
     */
    public int getLane() {
        return lane;
    }

    /**
     * Sets the lane index of a SIMD lane instruction.
     * SIMD lane 명령의 lane 위치를 지정한다.
     *
     * @param lane lane index / lane 위치
     */
    public void setLane(int lane) {
        this.lane = lane;
    }

    /**
     * Returns the value types of a typed select.
     * 타입 지정 select 의 값 타입을 반환한다.
     *
     * @return types or null / 타입 목록 또는 null
     */
    public ValueType[] getValueTypes() {
        return valueTypes;
    }

    /**
     * Sets the value types of a typed select.
     * 타입 지정 select 의 값 타입을 지정한다.
     *
     * @param valueTypes types / 타입 목록
     */
    public void setValueTypes(ValueType[] valueTypes) {
        this.valueTypes = valueTypes;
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
