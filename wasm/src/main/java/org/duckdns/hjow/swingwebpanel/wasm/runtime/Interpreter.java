package org.duckdns.hjow.swingwebpanel.wasm.runtime;

import java.util.ArrayList;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Instruction;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;

/**
 * Stack machine executing validated WebAssembly instructions (Core §4.4)
 * with an explicit call stack and control frames instead of Java recursion.
 * Each invocation shares one operand stack; a frame records the stack base of
 * its function so returns keep only their results. Host functions may re-enter
 * the interpreter on the same store.
 * <p>
 * 검증된 WebAssembly 명령을 실행하는 스택 기계(Core §4.4)이다. Java 재귀 대신
 * 명시적 호출 스택과 제어 프레임을 쓴다. 호출 하나가 피연산자 스택 하나를 공유하며,
 * 각 프레임은 자기 함수의 스택 시작 위치를 기록해 반환 시 결과만 남긴다.
 * 호스트 함수는 같은 저장소에서 해석기에 다시 들어갈 수 있다.
 */
public final class Interpreter {
    /** Resource store shared by the instances being executed. / 실행하는 인스턴스가 공유하는 자원 저장소. */
    private final Store store;

    /** Execution bounds. / 실행 한도. */
    private final ExecutionLimits limits;

    /** Shared operand stack. / 공유 피연산자 스택. */
    private final List<WasmValue> stack = new ArrayList<WasmValue>();

    /** Active call frames, outermost first. / 바깥부터의 활성 호출 프레임. */
    private final List<ExecutionFrame> frames = new ArrayList<ExecutionFrame>();

    /** Executed instruction count for this interpreter. / 이 해석기가 실행한 명령 수. */
    private long steps;

    /** Set by another thread to stop execution at the next instruction. / 다음 명령에서 실행을 멈추도록 다른 스레드가 설정한다. */
    private volatile boolean cancelled;

    /**
     * Creates an interpreter.
     * 해석기를 만든다.
     *
     * @param store resource store / 자원 저장소
     * @param limits execution bounds / 실행 한도
     */
    public Interpreter(Store store, ExecutionLimits limits) {
        if (store == null || limits == null) {
            throw new IllegalArgumentException("Store or limits are null");
        }
        this.store = store;
        this.limits = limits;
    }

    /**
     * Returns the resource store.
     * 자원 저장소를 반환한다.
     *
     * @return store / 저장소
     */
    public Store getStore() {
        return store;
    }

    /**
     * Requests cancellation. Running loops check it before every instruction.
     * 취소를 요청한다. 실행 중 루프가 매 명령 전에 확인한다.
     */
    public void cancel() {
        cancelled = true;
    }

    /**
     * Invokes any function instance, host or defined.
     * 호스트·정의 함수 인스턴스를 호출한다.
     *
     * @param function function to invoke / 호출할 함수
     * @param arguments argument values / 인수 값
     * @return result values / 결과 값
     */
    public WasmValue[] invoke(FunctionInstance function, WasmValue[] arguments) {
        if (function instanceof HostFunction) {
            checkArguments(function, arguments);
            WasmValue[] results = function.invoke(this, arguments);
            checkResults(function, results);
            return results;
        }
        return invokeDefined((DefinedFunction) function, arguments);
    }

    /**
     * Invokes a defined function by pushing its frame and running until it
     * returns. A host callback may call this while caller frames are active;
     * only the frames of this invocation are run.
     * 함수 프레임을 넣고 반환할 때까지 실행해 정의 함수를 호출한다. 호스트 콜백이
     * 호출자 프레임이 남은 상태에서 이 메서드를 불러도 이 호출의 프레임만 실행한다.
     *
     * @param function defined function / 정의 함수
     * @param arguments argument values / 인수 값
     * @return result values / 결과 값
     */
    public WasmValue[] invokeDefined(DefinedFunction function, WasmValue[] arguments) {
        checkArguments(function, arguments);
        int targetDepth = frames.size();
        pushFrame(function, arguments);
        return run(targetDepth);
    }

    /**
     * Checks argument count and types against a function type.
     * 함수 타입과 인수 개수·타입을 대조한다.
     *
     * @param function function / 함수
     * @param arguments argument values / 인수 값
     */
    private void checkArguments(FunctionInstance function, WasmValue[] arguments) {
        FunctionType type = function.getType();
        if (arguments == null || arguments.length != type.getParamCount()) {
            throw new WasmTrapException("Argument count mismatch");
        }
        for (int index = 0; index < arguments.length; index++) {
            if (arguments[index] == null || arguments[index].getType() != type.getParam(index)) {
                throw new WasmTrapException("Argument type mismatch");
            }
        }
    }

    /**
     * Checks host function results against its declared result types.
     * 호스트 함수 결과를 선언된 결과 타입과 대조한다.
     *
     * @param function function / 함수
     * @param results result values / 결과 값
     */
    private void checkResults(FunctionInstance function, WasmValue[] results) {
        FunctionType type = function.getType();
        if (results == null || results.length != type.getResultCount()) {
            throw new WasmTrapException("Host function result count mismatch");
        }
        for (int index = 0; index < results.length; index++) {
            if (results[index] == null || results[index].getType() != type.getResult(index)) {
                throw new WasmTrapException("Host function result type mismatch");
            }
        }
    }

    /**
     * Pushes a call frame for a defined function.
     * 정의 함수의 호출 프레임을 넣는다.
     *
     * @param function defined function / 정의 함수
     * @param arguments argument values / 인수 값
     */
    private void pushFrame(DefinedFunction function, WasmValue[] arguments) {
        if (frames.size() >= limits.getMaxCallDepth()) {
            throw new WasmTrapException("Call stack exhausted");
        }
        frames.add(new ExecutionFrame(function, arguments, stack.size()));
    }

    /**
     * Runs instructions until the frames above the target depth have returned.
     * 대상 깊이 위의 프레임이 반환될 때까지 명령을 실행한다.
     *
     * @param targetDepth frame count of the caller
     * @return results of the invocation
     */
    private WasmValue[] run(int targetDepth) {
        while (frames.size() > targetDepth) {
            if (cancelled) {
                throw new WasmTrapException("Execution cancelled");
            }
            if (++steps > limits.getMaxSteps()) {
                throw new WasmTrapException("Execution limit exceeded");
            }
            ExecutionFrame frame = frames.get(frames.size() - 1);
            List<Instruction> code = frame.getFunction().getCode();
            if (frame.getPc() >= code.size()) {
                throw new WasmTrapException("Instruction pointer left the function body: pc=" + frame.getPc()
                        + " size=" + code.size() + " controls=" + frame.getControls().size());
            }
            Instruction instruction = code.get(frame.getPc());
            frame.setPc(frame.getPc() + 1);
            WasmValue[] returned = execute(frame, instruction);
            if (returned != null) {
                if (frames.size() == targetDepth) {
                    return returned;
                }
                pushAll(returned);
            }
        }
        return new WasmValue[0];
    }

    /**
     * Executes one instruction.
     * 명령 하나를 실행한다.
     *
     * @param frame current frame / 현재 프레임
     * @param instruction instruction / 명령
     * @return function results when the function returned, else null
     */
    private WasmValue[] execute(ExecutionFrame frame, Instruction instruction) {
        int opcode = instruction.getOpcode();
        if (opcode >= Instruction.FIRST_NUMERIC && opcode <= Instruction.LAST_NUMERIC) {
            ScalarOps.execute(this, opcode);
            return null;
        }
        if (opcode == Instruction.I32_CONST) {
            push(WasmValue.i32((int) instruction.getA()));
            return null;
        }
        if (opcode == Instruction.I64_CONST) {
            push(WasmValue.i64(instruction.getA()));
            return null;
        }
        if (opcode == Instruction.F32_CONST) {
            push(WasmValue.f32((int) instruction.getA()));
            return null;
        }
        if (opcode == Instruction.F64_CONST) {
            push(WasmValue.f64(instruction.getA()));
            return null;
        }
        switch (opcode) {
        case Instruction.NOP:
            return null;
        case Instruction.UNREACHABLE:
            throw new WasmTrapException("unreachable");
        case Instruction.LOCAL_GET:
            push(frame.getLocal((int) instruction.getA()));
            return null;
        case Instruction.LOCAL_SET:
            frame.setLocal((int) instruction.getA(), pop());
            return null;
        case Instruction.LOCAL_TEE: {
            WasmValue value = pop();
            frame.setLocal((int) instruction.getA(), value);
            push(value);
            return null;
        }
        case Instruction.GLOBAL_GET:
            push(frame.getFunction().getModule().global((int) instruction.getA()).get());
            return null;
        case Instruction.GLOBAL_SET:
            frame.getFunction().getModule().global((int) instruction.getA()).set(pop());
            return null;
        case Instruction.DROP:
            pop();
            return null;
        case Instruction.SELECT: {
            int condition = pop().asI32();
            WasmValue second = pop();
            WasmValue first = pop();
            push(condition != 0 ? first : second);
            return null;
        }
        case Instruction.BLOCK:
        case Instruction.LOOP:
        case Instruction.IF:
            enterBlock(frame, instruction);
            return null;
        case Instruction.ELSE:
            // then 가지를 마쳤으므로 짝이 맞는 end 로 이동한다.
            frame.setPc(instruction.getMatch());
            return null;
        case Instruction.END:
            return endBlock(frame);
        case Instruction.BR:
            branch(frame, (int) instruction.getA());
            return null;
        case Instruction.BR_IF: {
            int condition = pop().asI32();
            if (condition != 0) {
                branch(frame, (int) instruction.getA());
            }
            return null;
        }
        case Instruction.BR_TABLE: {
            int selector = pop().asI32();
            int[] labels = instruction.getLabels();
            int depth = selector >= 0 && selector < labels.length
                    ? labels[selector] : (int) instruction.getA();
            branch(frame, depth);
            return null;
        }
        case Instruction.RETURN: {
            ValueType[] results = frame.getFunction().getType().getResults();
            WasmValue[] values = popValues(results.length);
            checkResultTypes(results, values);
            int base = frame.getOperandBase();
            while (stack.size() > base) {
                stack.remove(stack.size() - 1);
            }
            frames.remove(frames.size() - 1);
            return values;
        }
        case Instruction.CALL:
            call(frame, (int) instruction.getA());
            return null;
        case Instruction.PREFIX_FC:
            if (instruction.getSubOpcode() >= 0 && instruction.getSubOpcode() <= 7) {
                ScalarOps.truncSat(this, instruction.getSubOpcode());
                return null;
            }
            throw new WasmTrapException("Instruction not implemented: 0xFC " + instruction.getSubOpcode());
        default:
            throw new WasmTrapException("Instruction not implemented: 0x" + Integer.toHexString(opcode));
        }
    }

    /**
     * Enters a block, loop or if instruction.
     * block·loop·if 명령에 들어간다.
     *
     * @param frame current frame / 현재 프레임
     * @param instruction block instruction / 블록 명령
     */
    private void enterBlock(ExecutionFrame frame, Instruction instruction) {
        FunctionType block = blockType(frame, instruction.getBlockType());
        if (instruction.getOpcode() == Instruction.IF) {
            int condition = pop().asI32();
            frame.getControls().add(new ExecutionFrame.ControlFrame(Instruction.IF,
                    block.getResults(), block.getResults(),
                    stack.size() - block.getParamCount(), frame.getPc(), instruction.getMatch()));
            if (condition == 0) {
                // 조건이 거짓이면 else 뒤 또는 end 로 이동한다.
                List<Instruction> code = frame.getFunction().getCode();
                int match = instruction.getMatch();
                frame.setPc(code.get(match).getOpcode() == Instruction.ELSE ? match + 1 : match);
            }
            return;
        }
        ValueType[] labelTypes = instruction.getOpcode() == Instruction.LOOP
                ? block.getParams() : block.getResults();
        frame.getControls().add(new ExecutionFrame.ControlFrame(instruction.getOpcode(),
                labelTypes, block.getResults(),
                stack.size() - block.getParamCount(), frame.getPc(), instruction.getMatch()));
    }

    /**
     * Handles an end instruction: closes a block or returns from the function.
     * end 명령을 처리한다: 블록을 닫거나 함수에서 반환한다.
     *
     * @param frame current frame / 현재 프레임
     * @return function results on return, else null
     */
    private WasmValue[] endBlock(ExecutionFrame frame) {
        if (!frame.getControls().isEmpty()) {
            ExecutionFrame.ControlFrame closed = frame.getControls().remove(frame.getControls().size() - 1);
            if (closed.getOpcode() != -1) {
                return null;
            }
        }
        ValueType[] results = frame.getFunction().getType().getResults();
        WasmValue[] values = popValues(results.length);
        checkResultTypes(results, values);
        int base = frame.getOperandBase();
        while (stack.size() > base) {
            stack.remove(stack.size() - 1);
        }
        frames.remove(frames.size() - 1);
        return values;
    }

    /**
     * Checks returned values against the declared result types as a defensive
     * measure; validation should already have proven them.
     * 선언된 결과 타입과 반환 값을 대조한다. 검증이 이미 보장하지만 방어적으로 확인한다.
     *
     * @param results declared result types / 선언된 결과 타입
     * @param values returned values / 반환 값
     */
    private void checkResultTypes(ValueType[] results, WasmValue[] values) {
        for (int index = 0; index < results.length; index++) {
            if (values[index].getType() != results[index]) {
                throw new WasmTrapException("Result type mismatch");
            }
        }
    }

    /**
     * Branches to a label depth, restoring the target frame's operand height.
     * 레이블 깊이로 분기하며 대상 프레임의 피연산자 높이를 복원한다.
     *
     * @param frame current frame / 현재 프레임
     * @param depth zero-based label depth / 0부터의 레이블 깊이
     */
    private void branch(ExecutionFrame frame, int depth) {
        int targetIndex = frame.getControls().size() - 1 - depth;
        ExecutionFrame.ControlFrame target = frame.getControls().get(targetIndex);
        WasmValue[] values = popValues(target.getLabelTypes().length);
        while (stack.size() > target.getStackHeight()) {
            stack.remove(stack.size() - 1);
        }
        pushAll(values);
        // 대상보다 안쪽의 제어 프레임은 분기로 빠져나가므로 버린다.
        while (frame.getControls().size() > targetIndex + 1) {
            frame.getControls().remove(frame.getControls().size() - 1);
        }
        if (target.getOpcode() == Instruction.LOOP) {
            frame.setPc(target.getLoopTarget());
        } else {
            frame.setPc(target.getEndTarget());
        }
    }

    /**
     * Executes a direct call: host functions run immediately, defined
     * functions get a new frame.
     * 직접 호출을 실행한다: 호스트 함수는 즉시 실행하고 정의 함수는 새 프레임을 만든다.
     *
     * @param frame current frame / 현재 프레임
     * @param functionIndex function index / 함수 인덱스
     */
    private void call(ExecutionFrame frame, int functionIndex) {
        FunctionInstance function = frame.getFunction().getModule().function(functionIndex);
        FunctionType type = function.getType();
        WasmValue[] arguments = popValues(type.getParamCount());
        if (function instanceof HostFunction) {
            WasmValue[] results = function.invoke(this, arguments);
            checkResults(function, results);
            pushAll(results);
        } else {
            pushFrame((DefinedFunction) function, arguments);
        }
    }

    /**
     * Resolves a block type against the module types.
     * 블록 타입을 모듈 타입 목록에서 해석한다.
     *
     * @param frame current frame / 현재 프레임
     * @param blockType s33 block type / s33 블록 타입
     * @return resolved function type / 해석한 함수 타입
     */
    private FunctionType blockType(ExecutionFrame frame, long blockType) {
        if (blockType == -0x40) {
            return new FunctionType(new ValueType[0], new ValueType[0]);
        }
        if (blockType < 0) {
            ValueType value = ValueType.forCode((int) (0x80 + blockType));
            if (value == null) {
                throw new WasmTrapException("Invalid block type");
            }
            return new FunctionType(new ValueType[0], new ValueType[] { value });
        }
        List<FunctionType> types = frame.getFunction().getModule().getTypes();
        if (blockType >= types.size()) {
            throw new WasmTrapException("Unknown block type");
        }
        return types.get((int) blockType);
    }

    /**
     * Pushes one value.
     * 값 하나를 넣는다.
     *
     * @param value value / 값
     */
    void push(WasmValue value) {
        stack.add(value);
    }

    /**
     * Pushes several values in operand order.
     * 여러 값을 피연산자 순서로 넣는다.
     *
     * @param values values / 값
     */
    private void pushAll(WasmValue[] values) {
        for (int index = 0; index < values.length; index++) {
            stack.add(values[index]);
        }
    }

    /**
     * Pops one value.
     * 값 하나를 꺼낸다.
     *
     * @return value / 값
     */
    WasmValue pop() {
        if (stack.isEmpty()) {
            throw new WasmTrapException("Operand stack underflow");
        }
        return stack.remove(stack.size() - 1);
    }

    /**
     * Pops several values and returns them in operand order.
     * 여러 값을 꺼내 피연산자 순서로 반환한다.
     *
     * @param count number of values / 값 수
     * @return values / 값
     */
    private WasmValue[] popValues(int count) {
        WasmValue[] values = new WasmValue[count];
        for (int index = count - 1; index >= 0; index--) {
            values[index] = pop();
        }
        return values;
    }
}
