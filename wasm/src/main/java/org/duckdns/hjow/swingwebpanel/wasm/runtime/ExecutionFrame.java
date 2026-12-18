package org.duckdns.hjow.swingwebpanel.wasm.runtime;

import java.util.ArrayList;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;

/**
 * One activation of a defined function (Core §4.2.2): its locals, program
 * counter, base of its operand stack region and control frames.
 * Parameter values fill the first locals; the remaining locals are zero or
 * null initialized from their declared types.
 * <p>
 * 정의 함수의 활성화 하나(Core §4.2.2)이다. 지역 변수, 프로그램 카운터, 피연산자
 * 스택 영역의 시작 위치, 제어 프레임을 가진다. 매개변수 값이 앞쪽 지역 변수를
 * 채우고, 나머지는 선언된 타입에 따라 0 또는 null 로 초기화된다.
 */
public final class ExecutionFrame {
    /** Running function. / 실행 중 함수. */
    private final DefinedFunction function;

    /** Locals: parameters first, then declared locals. / 지역 변수: 매개변수 뒤에 선언된 변수. */
    private final WasmValue[] locals;

    /** Declared type of each local. / 지역 변수마다의 선언 타입. */
    private final ValueType[] localTypes;

    /** Operand stack height when the frame was entered. / 프레임 진입 시 피연산자 스택 높이. */
    private final int operandBase;

    /** Index of the next instruction. / 다음 명령 위치. */
    private int pc;

    /** Control frames from outermost block to innermost. / 바깥 블록에서 안쪽 순서의 제어 프레임. */
    private final List<ControlFrame> controls = new ArrayList<ControlFrame>();

    /**
     * Creates a frame and initializes its locals.
     * 프레임을 만들고 지역 변수를 초기화한다.
     *
     * @param function running function / 실행 중 함수
     * @param arguments argument values / 인수 값
     * @param operandBase operand stack height / 피연산자 스택 높이
     */
    public ExecutionFrame(DefinedFunction function, WasmValue[] arguments, int operandBase) {
        this.function = function;
        this.operandBase = operandBase;
        ValueType[] parameters = function.getType().getParams();
        ValueType[] declared = function.getLocalTypes();
        if (arguments.length != parameters.length) {
            throw new WasmTrapException("Argument count mismatch");
        }
        this.locals = new WasmValue[parameters.length + declared.length];
        this.localTypes = new ValueType[parameters.length + declared.length];
        // 인수의 타입이 매개변수와 같은지 확인한다.
        for (int index = 0; index < parameters.length; index++) {
            if (arguments[index].getType() != parameters[index]) {
                throw new WasmTrapException("Argument type mismatch");
            }
            locals[index] = arguments[index];
            localTypes[index] = parameters[index];
        }
        // 선언된 지역 변수는 타입별 기본값으로 채운다.
        for (int index = 0; index < declared.length; index++) {
            locals[parameters.length + index] = defaultValue(declared[index]);
            localTypes[parameters.length + index] = declared[index];
        }
        // 함수 자체를 가장 바깥 제어 프레임으로 둔다. br 로 함수 끝에 분기할 수 있다.
        controls.add(new ControlFrame(-1, function.getType().getResults(), function.getType().getResults(),
                operandBase, -1, function.getCode().size() - 1));
    }

    /**
     * Returns the zero or null default of a value type.
     * 값 타입의 0 또는 null 기본값을 반환한다.
     *
     * @param type value type / 값 타입
     * @return default value / 기본값
     */
    public static WasmValue defaultValue(ValueType type) {
        if (type == ValueType.I32) {
            return WasmValue.i32(0);
        }
        if (type == ValueType.I64) {
            return WasmValue.i64(0);
        }
        if (type == ValueType.F32) {
            return WasmValue.f32(0);
        }
        if (type == ValueType.F64) {
            return WasmValue.f64(0);
        }
        if (type == ValueType.V128) {
            return WasmValue.v128(0, 0);
        }
        return WasmValue.nullReference(type);
    }

    /**
     * Returns the running function.
     * 실행 중 함수를 반환한다.
     *
     * @return function / 함수
     */
    public DefinedFunction getFunction() {
        return function;
    }

    /**
     * Returns the operand stack base.
     * 피연산자 스택 시작 위치를 반환한다.
     *
     * @return operand base
     */
    public int getOperandBase() {
        return operandBase;
    }

    /**
     * Returns the program counter.
     * 프로그램 카운터를 반환한다.
     *
     * @return next instruction index / 다음 명령 위치
     */
    public int getPc() {
        return pc;
    }

    /**
     * Sets the program counter.
     * 프로그램 카운터를 지정한다.
     *
     * @param pc next instruction index / 다음 명령 위치
     */
    public void setPc(int pc) {
        this.pc = pc;
    }

    /**
     * Returns one local.
     * 지역 변수 하나를 반환한다.
     *
     * @param index local index / 지역 변수 인덱스
     * @return value / 값
     */
    public WasmValue getLocal(int index) {
        if (index < 0 || index >= locals.length) {
            throw new WasmTrapException("Unknown local " + index);
        }
        return locals[index];
    }

    /**
     * Writes one local.
     * 지역 변수 하나를 쓴다.
     *
     * @param index local index / 지역 변수 인덱스
     * @param value new value / 새 값
     */
    public void setLocal(int index, WasmValue value) {
        if (index < 0 || index >= locals.length) {
            throw new WasmTrapException("Unknown local " + index);
        }
        if (value == null || value.getType() != localTypes[index]) {
            throw new WasmTrapException("Local type mismatch at " + index);
        }
        locals[index] = value;
    }

    /**
     * Returns the control frame list.
     * 제어 프레임 목록을 반환한다.
     *
     * @return mutable control frames / 가변 제어 프레임
     */
    public List<ControlFrame> getControls() {
        return controls;
    }

    /**
     * One control frame of a running block (Core §4.4.8): branch target and
     * the operand height to restore on a branch.
     * 실행 중 블록의 제어 프레임 하나(Core §4.4.8)이다. 분기 대상과 분기 시
     * 복원할 피연산자 높이를 가진다.
     */
    public static final class ControlFrame {
        /** Block opcode or -1 for the function frame. / 블록 opcode 또는 함수 프레임이면 -1. */
        private final int opcode;

        /** Types carried by a branch. / 분기가 운반하는 타입. */
        private final ValueType[] labelTypes;

        /** Types produced by the block end. / 블록 끝이 만드는 타입. */
        private final ValueType[] resultTypes;

        /** Operand stack height on entry. / 진입 시 피연산자 스택 높이. */
        private final int stackHeight;

        /** Instruction index to continue at for a loop branch. / 루프 분기가 이어질 명령 위치. */
        private final int loopTarget;

        /** Instruction index of the matching end. / 짝이 맞는 end 명령 위치. */
        private final int endTarget;

        /**
         * Creates a control frame.
         * 제어 프레임을 만든다.
         *
         * @param opcode block opcode or -1 / 블록 opcode 또는 -1
         * @param labelTypes branch types / 분기 타입
         * @param resultTypes end types / 끝 타입
         * @param stackHeight operand height / 피연산자 높이
         * @param loopTarget loop continuation / 루프 계속 위치
         * @param endTarget matching end / 짝 end 위치
         */
        public ControlFrame(int opcode, ValueType[] labelTypes, ValueType[] resultTypes,
                int stackHeight, int loopTarget, int endTarget) {
            this.opcode = opcode;
            this.labelTypes = labelTypes;
            this.resultTypes = resultTypes;
            this.stackHeight = stackHeight;
            this.loopTarget = loopTarget;
            this.endTarget = endTarget;
        }

        /**
         * Returns the block opcode.
         * 블록 opcode 를 반환한다.
         *
         * @return opcode or -1 / opcode 또는 -1
         */
        public int getOpcode() {
            return opcode;
        }

        /**
         * Returns the branch label types.
         * 분기 레이블 타입을 반환한다.
         *
         * @return label types / 레이블 타입
         */
        public ValueType[] getLabelTypes() {
            return labelTypes;
        }

        /**
         * Returns the end result types.
         * 끝 결과 타입을 반환한다.
         *
         * @return result types / 결과 타입
         */
        public ValueType[] getResultTypes() {
            return resultTypes;
        }

        /**
         * Returns the entry operand height.
         * 진입 피연산자 높이를 반환한다.
         *
         * @return stack height / 스택 높이
         */
        public int getStackHeight() {
            return stackHeight;
        }

        /**
         * Returns the loop continuation index.
         * 루프 계속 위치를 반환한다.
         *
         * @return loop target / 루프 대상
         */
        public int getLoopTarget() {
            return loopTarget;
        }

        /**
         * Returns the matching end index.
         * 짝이 맞는 end 위치를 반환한다.
         *
         * @return end target / end 대상
         */
        public int getEndTarget() {
            return endTarget;
        }
    }
}
