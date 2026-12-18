package org.duckdns.hjow.swingwebpanel.wasm.validate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionBody;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.GlobalType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Instruction;
import org.duckdns.hjow.swingwebpanel.wasm.model.MemoryType;
import org.duckdns.hjow.swingwebpanel.wasm.model.TableType;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;

/**
 * Validates one function body with the operand stack and control frame
 * algorithm of Core §3.3. Each instruction pops its input types and pushes its
 * output types; a branch marks the rest of its block unreachable, where the
 * stack becomes polymorphic down to the frame height.
 * <p>
 * Core §3.3 의 피연산자 스택과 제어 프레임 알고리즘으로 함수 몸체 하나를 검증한다.
 * 각 명령은 입력 타입을 꺼내고 출력 타입을 넣는다. 분기는 블록의 나머지를 도달 불가능
 * 상태로 만들며, 그 상태에서는 프레임 높이까지 스택이 다형적이 된다.
 */
public final class FunctionValidator {
    /** Empty type list reused by the validator. / 검증기가 재사용하는 빈 타입 목록. */
    private static final ValueType[] NONE = new ValueType[0];

    /** Module context. / 모듈 문맥. */
    private final ValidationContext context;

    /** Function signature. / 함수 시그니처. */
    private final FunctionType type;

    /** Parameter types followed by local types. / 매개변수 타입 뒤에 지역 변수 타입. */
    private final ValueType[] locals;

    /** Operand stack; null entries stand for the polymorphic unknown type. / 피연산자 스택. null 은 다형적 미지 타입이다. */
    private final List<ValueType> stack = new ArrayList<ValueType>();

    /** Control frames from outermost to innermost. / 바깥에서 안쪽 순서의 제어 프레임. */
    private final List<ControlFrame> frames = new ArrayList<ControlFrame>();

    /**
     * Creates a validator for one body.
     * 몸체 하나의 검증기를 만든다.
     *
     * @param context module context / 모듈 문맥
     * @param type function signature / 함수 시그니처
     * @param body function body / 함수 몸체
     */
    private FunctionValidator(ValidationContext context, FunctionType type, FunctionBody body) {
        this.context = context;
        this.type = type;
        int paramCount = type.getParamCount();
        int localCount = paramCount + body.getLocalCount();
        this.locals = new ValueType[localCount];
        // 매개변수를 앞쪽 지역 변수로 둔다.
        for (int index = 0; index < paramCount; index++) {
            locals[index] = type.getParam(index);
        }
        int position = paramCount;
        // 지역 변수 묶음을 차례로 펼친다.
        for (int group = 0; group < body.getGroupCount(); group++) {
            ValueType groupType = body.getGroupType(group);
            int count = body.getGroupCount(group);
            // 묶음의 개수만큼 같은 타입을 채운다.
            for (int item = 0; item < count; item++) {
                locals[position++] = groupType;
            }
        }
    }

    /**
     * Validates a function body against its signature.
     * 함수 몸체를 시그니처에 맞춰 검증한다.
     *
     * @param context module context / 모듈 문맥
     * @param type declared signature / 선언된 시그니처
     * @param body decoded body / 해석한 몸체
     */
    public static void validate(ValidationContext context, FunctionType type, FunctionBody body) {
        new FunctionValidator(context, type, body).run(body);
    }

    /**
     * Runs the instruction validation.
     * 명령 검증을 실행한다.
     *
     * @param body function body / 함수 몸체
     */
    private void run(FunctionBody body) {
        pushFrame(-1, NONE, type.getResults());
        List<Instruction> instructions = body.getInstructions();
        // 본문의 명령을 차례로 검증한다.
        for (int index = 0; index < instructions.size(); index++) {
            if (frames.isEmpty()) {
                throw new WasmValidationException("Instructions after the final end");
            }
            validateInstruction(instructions.get(index));
        }
        if (!frames.isEmpty()) {
            throw new WasmValidationException("Missing final end");
        }
    }

    /**
     * Validates one instruction.
     * 명령 하나를 검증한다.
     *
     * @param instruction instruction to validate / 검증할 명령
     */
    private void validateInstruction(Instruction instruction) {
        int opcode = instruction.getOpcode();
        if (opcode >= Instruction.FIRST_NUMERIC && opcode <= Instruction.LAST_NUMERIC) {
            validateNumeric(opcode);
            return;
        }
        switch (opcode) {
        case Instruction.UNREACHABLE:
            markUnreachable();
            return;
        case Instruction.NOP:
            return;
        case Instruction.BLOCK:
        case Instruction.LOOP: {
            FunctionType block = resolveBlockType(instruction.getBlockType());
            popTypes(block.getParams());
            pushFrame(opcode, block.getParams(), block.getResults());
            pushTypes(block.getParams());
            return;
        }
        case Instruction.IF: {
            popExpect(ValueType.I32);
            FunctionType block = resolveBlockType(instruction.getBlockType());
            popTypes(block.getParams());
            pushFrame(opcode, block.getParams(), block.getResults());
            pushTypes(block.getParams());
            return;
        }
        case Instruction.ELSE: {
            ControlFrame frame = currentFrame();
            if (frame.opcode != Instruction.IF || frame.elseSeen) {
                throw new WasmValidationException("Misplaced else");
            }
            popTypes(frame.endTypes);
            if (stack.size() != frame.height) {
                throw new WasmValidationException("Type mismatch at else");
            }
            frame.elseSeen = true;
            frame.unreachable = false;
            pushTypes(frame.startTypes);
            return;
        }
        case Instruction.END: {
            ControlFrame frame = currentFrame();
            popTypes(frame.endTypes);
            if (stack.size() != frame.height) {
                throw new WasmValidationException("Type mismatch at end");
            }
            frames.remove(frames.size() - 1);
            // else 가 없는 if 는 빈 else 가지도 성립해야 한다.
            if (frame.opcode == Instruction.IF && !frame.elseSeen
                    && !Arrays.equals(frame.startTypes, frame.endTypes)) {
                throw new WasmValidationException("If without else must have matching parameters and results");
            }
            pushTypes(frame.endTypes);
            return;
        }
        case Instruction.BR:
            popTypes(labelTypes((int) instruction.getA()));
            markUnreachable();
            return;
        case Instruction.BR_IF: {
            popExpect(ValueType.I32);
            ValueType[] types = labelTypes((int) instruction.getA());
            popTypes(types);
            pushTypes(types);
            return;
        }
        case Instruction.BR_TABLE:
            validateBranchTable(instruction);
            return;
        case Instruction.RETURN:
            popTypes(frames.get(0).endTypes);
            markUnreachable();
            return;
        case Instruction.CALL:
            validateCall((int) instruction.getA());
            return;
        case Instruction.CALL_INDIRECT:
            validateCallIndirect((int) instruction.getA(), (int) instruction.getB());
            return;
        case Instruction.DROP:
            pop();
            return;
        case Instruction.SELECT:
            validateSelect();
            return;
        case Instruction.SELECT_TYPED:
            validateTypedSelect(instruction);
            return;
        case Instruction.LOCAL_GET:
            push(local((int) instruction.getA()));
            return;
        case Instruction.LOCAL_SET:
            popExpect(local((int) instruction.getA()));
            return;
        case Instruction.LOCAL_TEE: {
            ValueType local = local((int) instruction.getA());
            popExpect(local);
            push(local);
            return;
        }
        case Instruction.GLOBAL_GET:
            push(global((int) instruction.getA()).getValueType());
            return;
        case Instruction.GLOBAL_SET: {
            GlobalType global = global((int) instruction.getA());
            if (!global.isMutable()) {
                throw new WasmValidationException("Global is immutable");
            }
            popExpect(global.getValueType());
            return;
        }
        case Instruction.TABLE_GET: {
            TableType table = table((int) instruction.getA());
            popExpect(ValueType.I32);
            push(table.getElementType());
            return;
        }
        case Instruction.TABLE_SET: {
            TableType table = table((int) instruction.getA());
            popExpect(table.getElementType());
            popExpect(ValueType.I32);
            return;
        }
        case Instruction.MEMORY_SIZE:
            memory((int) instruction.getA());
            push(ValueType.I32);
            return;
        case Instruction.MEMORY_GROW:
            memory((int) instruction.getA());
            popExpect(ValueType.I32);
            push(ValueType.I32);
            return;
        case Instruction.I32_CONST:
            push(ValueType.I32);
            return;
        case Instruction.I64_CONST:
            push(ValueType.I64);
            return;
        case Instruction.F32_CONST:
            push(ValueType.F32);
            return;
        case Instruction.F64_CONST:
            push(ValueType.F64);
            return;
        case Instruction.REF_NULL: {
            ValueType type = ValueType.forCode((int) instruction.getA());
            if (type == null || !type.isReference()) {
                throw new WasmValidationException("Invalid ref.null type");
            }
            push(type);
            return;
        }
        case Instruction.REF_IS_NULL: {
            ValueType actual = pop();
            if (actual != null && !actual.isReference()) {
                throw new WasmValidationException("ref.is_null requires a reference");
            }
            push(ValueType.I32);
            return;
        }
        case Instruction.REF_FUNC: {
            int function = (int) instruction.getA();
            if (function < 0 || function >= context.getFunctions().size()) {
                throw new WasmValidationException("Unknown function index " + (function & 0xffffffffL));
            }
            if (!context.isDeclared(function)) {
                throw new WasmValidationException("Function is not declared for ref.func");
            }
            push(ValueType.FUNCREF);
            return;
        }
        case Instruction.PREFIX_FC:
            validateMisc(instruction);
            return;
        case Instruction.PREFIX_FD:
            validateSimd(instruction);
            return;
        default:
            if (opcode >= Instruction.I32_LOAD && opcode <= Instruction.I64_STORE32) {
                validateMemoryInstruction(opcode, instruction);
                return;
            }
            throw new WasmValidationException("Unsupported opcode 0x" + Integer.toHexString(opcode));
        }
    }

    /**
     * Validates a numeric instruction from its input and output types.
     * 입력·출력 타입으로 숫자 명령을 검증한다.
     *
     * @param opcode numeric opcode / 숫자 opcode
     */
    private void validateNumeric(int opcode) {
        ValueType[] signature = numericSignature(opcode);
        if (signature == null) {
            throw new WasmValidationException("Unknown numeric opcode 0x" + Integer.toHexString(opcode));
        }
        // 마지막 원소가 결과이고 그 앞이 입력이다.
        popTypes(Arrays.copyOf(signature, signature.length - 1));
        push(signature[signature.length - 1]);
    }

    /**
     * Returns the inputs followed by the output of a numeric opcode.
     * 숫자 opcode 의 입력들과 마지막 결과를 반환한다.
     *
     * @param opcode numeric opcode / 숫자 opcode
     * @return signature or null / 시그니처 또는 null
     */
    private static ValueType[] numericSignature(int opcode) {
        if (opcode == 0x45) {
            return new ValueType[] { ValueType.I32, ValueType.I32 };
        }
        if (opcode >= 0x46 && opcode <= 0x4f) {
            return new ValueType[] { ValueType.I32, ValueType.I32, ValueType.I32 };
        }
        if (opcode == 0x50) {
            return new ValueType[] { ValueType.I64, ValueType.I32 };
        }
        if (opcode >= 0x51 && opcode <= 0x5a) {
            return new ValueType[] { ValueType.I64, ValueType.I64, ValueType.I32 };
        }
        if (opcode >= 0x5b && opcode <= 0x60) {
            return new ValueType[] { ValueType.F32, ValueType.F32, ValueType.I32 };
        }
        if (opcode >= 0x61 && opcode <= 0x66) {
            return new ValueType[] { ValueType.F64, ValueType.F64, ValueType.I32 };
        }
        if (opcode >= 0x67 && opcode <= 0x69) {
            return new ValueType[] { ValueType.I32, ValueType.I32 };
        }
        if (opcode >= 0x6a && opcode <= 0x78) {
            return new ValueType[] { ValueType.I32, ValueType.I32, ValueType.I32 };
        }
        if (opcode >= 0x79 && opcode <= 0x7b) {
            return new ValueType[] { ValueType.I64, ValueType.I64 };
        }
        if (opcode >= 0x7c && opcode <= 0x8a) {
            return new ValueType[] { ValueType.I64, ValueType.I64, ValueType.I64 };
        }
        if (opcode >= 0x8b && opcode <= 0x91) {
            return new ValueType[] { ValueType.F32, ValueType.F32 };
        }
        if (opcode >= 0x92 && opcode <= 0x98) {
            return new ValueType[] { ValueType.F32, ValueType.F32, ValueType.F32 };
        }
        if (opcode >= 0x99 && opcode <= 0x9f) {
            return new ValueType[] { ValueType.F64, ValueType.F64 };
        }
        if (opcode >= 0xa0 && opcode <= 0xa6) {
            return new ValueType[] { ValueType.F64, ValueType.F64, ValueType.F64 };
        }
        return conversionSignature(opcode);
    }

    /**
     * Returns the signature of a conversion opcode 0xA7..0xC4.
     * 0xA7..0xC4 변환 opcode 의 시그니처를 반환한다.
     *
     * @param opcode conversion opcode / 변환 opcode
     * @return signature or null / 시그니처 또는 null
     */
    private static ValueType[] conversionSignature(int opcode) {
        switch (opcode) {
        case 0xa7:
            return new ValueType[] { ValueType.I64, ValueType.I32 };
        case 0xa8: case 0xa9: case 0xaa: case 0xab:
            return new ValueType[] { opcode <= 0xa9 ? ValueType.F32 : ValueType.F64, ValueType.I32 };
        case 0xac: case 0xad:
            return new ValueType[] { ValueType.I32, ValueType.I64 };
        case 0xae: case 0xaf: case 0xb0: case 0xb1:
            return new ValueType[] { opcode <= 0xaf ? ValueType.F32 : ValueType.F64, ValueType.I64 };
        case 0xb2: case 0xb3: case 0xb4: case 0xb5: case 0xb6:
            return new ValueType[] { opcode == 0xb6 ? ValueType.F64 : (opcode <= 0xb3 ? ValueType.I32 : ValueType.I64), ValueType.F32 };
        case 0xb7: case 0xb8: case 0xb9: case 0xba: case 0xbb:
            return new ValueType[] { opcode == 0xbb ? ValueType.F32 : (opcode <= 0xb8 ? ValueType.I32 : ValueType.I64), ValueType.F64 };
        case 0xbc:
            return new ValueType[] { ValueType.F32, ValueType.I32 };
        case 0xbd:
            return new ValueType[] { ValueType.F64, ValueType.I64 };
        case 0xbe:
            return new ValueType[] { ValueType.I32, ValueType.F32 };
        case 0xbf:
            return new ValueType[] { ValueType.I64, ValueType.F64 };
        case 0xc0: case 0xc1:
            return new ValueType[] { ValueType.I32, ValueType.I32 };
        case 0xc2: case 0xc3: case 0xc4:
            return new ValueType[] { ValueType.I64, ValueType.I64 };
        default:
            return null;
        }
    }

    /**
     * Validates br_table: every label must have the default label's types.
     * br_table 을 검증한다: 모든 레이블의 타입이 기본 레이블과 같아야 한다.
     *
     * @param instruction br_table instruction / br_table 명령
     */
    private void validateBranchTable(Instruction instruction) {
        popExpect(ValueType.I32);
        ValueType[] defaultTypes = labelTypes((int) instruction.getA());
        int arity = defaultTypes.length;
        int[] labels = instruction.getLabels();
        // 분기 대상마다 피연산자 타입을 확인한다.
        for (int index = 0; index < labels.length; index++) {
            ValueType[] types = labelTypes(labels[index]);
            if (types.length != arity) {
                throw new WasmValidationException("br_table label arity mismatch");
            }
            // 규격 알고리즘처럼 실제로 있던 값을 꺼냈다 다시 넣는다. 도달 불가능
            // 상태의 미지 값은 미지로 남으므로 다형적 스택이 유지된다.
            ValueType[] saved = new ValueType[types.length];
            for (int item = types.length - 1; item >= 0; item--) {
                ValueType actual = pop();
                if (actual != null && actual != types[item]) {
                    throw new WasmValidationException("br_table label type mismatch");
                }
                saved[item] = actual;
            }
            // 확인하려고 꺼낸 값을 원래대로 쌓는다.
            for (int item = 0; item < saved.length; item++) {
                push(saved[item]);
            }
        }
        popTypes(defaultTypes);
        markUnreachable();
    }

    /**
     * Validates a direct call.
     * 직접 호출을 검증한다.
     *
     * @param functionIndex function index / 함수 인덱스
     */
    private void validateCall(int functionIndex) {
        if (functionIndex < 0 || functionIndex >= context.getFunctions().size()) {
            throw new WasmValidationException("Unknown function index " + (functionIndex & 0xffffffffL));
        }
        FunctionType function = context.getFunctions().get(functionIndex);
        popTypes(function.getParams());
        pushTypes(function.getResults());
    }

    /**
     * Validates an indirect call through a funcref table.
     * funcref 테이블을 통한 간접 호출을 검증한다.
     *
     * @param typeIndex type index / 타입 인덱스
     * @param tableIndex table index / 테이블 인덱스
     */
    private void validateCallIndirect(int typeIndex, int tableIndex) {
        if (typeIndex < 0 || typeIndex >= context.getTypes().size()) {
            throw new WasmValidationException("Unknown type index " + (typeIndex & 0xffffffffL));
        }
        TableType table = table(tableIndex);
        if (table.getElementType() != ValueType.FUNCREF) {
            throw new WasmValidationException("call_indirect requires a funcref table");
        }
        popExpect(ValueType.I32);
        FunctionType function = context.getTypes().get(typeIndex);
        popTypes(function.getParams());
        pushTypes(function.getResults());
    }

    /**
     * Validates untyped select: both operands share one numeric or vector type.
     * 타입 없는 select 를 검증한다: 두 피연산자가 같은 숫자·벡터 타입이어야 한다.
     */
    private void validateSelect() {
        popExpect(ValueType.I32);
        ValueType first = pop();
        ValueType second = pop();
        if (first != null && second != null && first != second) {
            throw new WasmValidationException("select operands have different types");
        }
        ValueType chosen = first != null ? first : second;
        if (chosen != null && chosen.isReference()) {
            throw new WasmValidationException("select requires a numeric or vector type");
        }
        // 미지 타입도 스택 높이를 차지해야 끝 검사가 맞는다.
        push(chosen);
    }

    /**
     * Validates typed select: exactly one result type is named.
     * 타입 지정 select 를 검증한다: 결과 타입은 정확히 하나다.
     *
     * @param instruction typed select / 타입 지정 select
     */
    private void validateTypedSelect(Instruction instruction) {
        ValueType[] types = instruction.getValueTypes();
        if (types == null || types.length != 1) {
            throw new WasmValidationException("select must have exactly one type");
        }
        popExpect(ValueType.I32);
        popExpect(types[0]);
        popExpect(types[0]);
        push(types[0]);
    }

    /**
     * Validates a memory load or store.
     * 메모리 load·store 를 검증한다.
     *
     * @param opcode memory opcode / 메모리 opcode
     * @param instruction instruction / 명령
     */
    private void validateMemoryInstruction(int opcode, Instruction instruction) {
        memory(0);
        int natural = naturalAlignment(opcode);
        if ((instruction.getA() & 0xffffffffL) > natural) {
            throw new WasmValidationException("Alignment must not be larger than natural");
        }
        if (opcode <= Instruction.F64_LOAD) {
            popExpect(ValueType.I32);
            push(loadResult(opcode));
        } else if (opcode >= Instruction.I32_LOAD8_S && opcode <= Instruction.I64_LOAD32_U) {
            popExpect(ValueType.I32);
            push(opcode <= Instruction.I32_LOAD16_U ? ValueType.I32 : ValueType.I64);
        } else {
            popExpect(storeValue(opcode));
            popExpect(ValueType.I32);
        }
    }

    /**
     * Returns the natural alignment exponent of a memory opcode.
     * 메모리 opcode 의 자연 정렬 지수를 반환한다.
     *
     * @param opcode memory opcode / 메모리 opcode
     * @return log2 of the access width / 접근 폭의 log2
     */
    private static int naturalAlignment(int opcode) {
        switch (opcode) {
        case Instruction.I32_LOAD8_S: case Instruction.I32_LOAD8_U:
        case Instruction.I64_LOAD8_S: case Instruction.I64_LOAD8_U:
        case Instruction.I32_STORE8: case Instruction.I64_STORE8:
            return 0;
        case Instruction.I32_LOAD16_S: case Instruction.I32_LOAD16_U:
        case Instruction.I64_LOAD16_S: case Instruction.I64_LOAD16_U:
        case Instruction.I32_STORE16: case Instruction.I64_STORE16:
            return 1;
        case Instruction.I32_LOAD: case Instruction.F32_LOAD:
        case Instruction.I64_LOAD32_S: case Instruction.I64_LOAD32_U:
        case Instruction.I32_STORE: case Instruction.F32_STORE: case Instruction.I64_STORE32:
            return 2;
        case Instruction.I64_LOAD: case Instruction.F64_LOAD:
        case Instruction.I64_STORE: case Instruction.F64_STORE:
            return 3;
        default:
            return 0;
        }
    }

    /**
     * Returns the result type of a full-width load.
     * 전체 폭 load 의 결과 타입을 반환한다.
     *
     * @param opcode load opcode / load opcode
     * @return result type / 결과 타입
     */
    private static ValueType loadResult(int opcode) {
        if (opcode == Instruction.I32_LOAD) {
            return ValueType.I32;
        }
        if (opcode == Instruction.I64_LOAD) {
            return ValueType.I64;
        }
        if (opcode == Instruction.F32_LOAD) {
            return ValueType.F32;
        }
        return ValueType.F64;
    }

    /**
     * Returns the stored value type of a store opcode.
     * store opcode 가 저장하는 값 타입을 반환한다.
     *
     * @param opcode store opcode / store opcode
     * @return value type / 값 타입
     */
    private static ValueType storeValue(int opcode) {
        if (opcode == Instruction.I64_STORE || opcode == Instruction.I64_STORE8
                || opcode == Instruction.I64_STORE16 || opcode == Instruction.I64_STORE32) {
            return ValueType.I64;
        }
        if (opcode == Instruction.F32_STORE) {
            return ValueType.F32;
        }
        if (opcode == Instruction.F64_STORE) {
            return ValueType.F64;
        }
        return ValueType.I32;
    }

    /**
     * Validates a 0xFC instruction.
     * 0xFC 명령을 검증한다.
     *
     * @param instruction instruction / 명령
     */
    private void validateMisc(Instruction instruction) {
        int sub = instruction.getSubOpcode();
        if (sub >= 0 && sub <= 7) {
            ValueType input = sub <= 1 || sub == 4 || sub == 5 ? ValueType.F32 : ValueType.F64;
            ValueType output = sub <= 3 ? ValueType.I32 : ValueType.I64;
            popExpect(input);
            push(output);
            return;
        }
        switch (sub) {
        case 8: // memory.init
            memory(0);
            dataIndex((int) instruction.getA());
            popExpect(ValueType.I32);
            popExpect(ValueType.I32);
            popExpect(ValueType.I32);
            return;
        case 9: // data.drop
            dataIndex((int) instruction.getA());
            return;
        case 10: // memory.copy
            memory(0);
            popExpect(ValueType.I32);
            popExpect(ValueType.I32);
            popExpect(ValueType.I32);
            return;
        case 11: // memory.fill
            memory(0);
            popExpect(ValueType.I32);
            popExpect(ValueType.I32);
            popExpect(ValueType.I32);
            return;
        case 12: { // table.init
            TableType table = table((int) instruction.getB());
            int element = (int) instruction.getA();
            elementIndex(element);
            if (table.getElementType() != context.getElementType(element)) {
                throw new WasmValidationException("table.init element type mismatch");
            }
            popExpect(ValueType.I32);
            popExpect(ValueType.I32);
            popExpect(ValueType.I32);
            return;
        }
        case 13: // elem.drop
            elementIndex((int) instruction.getA());
            return;
        case 14: { // table.copy
            TableType destination = table((int) instruction.getA());
            TableType source = table((int) instruction.getB());
            if (destination.getElementType() != source.getElementType()) {
                throw new WasmValidationException("table.copy element types differ");
            }
            popExpect(ValueType.I32);
            popExpect(ValueType.I32);
            popExpect(ValueType.I32);
            return;
        }
        case 15: { // table.grow
            TableType table = table((int) instruction.getA());
            popExpect(ValueType.I32);
            popExpect(table.getElementType());
            push(ValueType.I32);
            return;
        }
        case 16: // table.size
            table((int) instruction.getA());
            push(ValueType.I32);
            return;
        case 17: { // table.fill
            TableType table = table((int) instruction.getA());
            popExpect(ValueType.I32);
            popExpect(table.getElementType());
            popExpect(ValueType.I32);
            return;
        }
        default:
            throw new WasmValidationException("Unknown 0xFC opcode " + sub);
        }
    }

    /**
     * Validates a SIMD instruction. Lane and vector types are added with the
     * SIMD validation step; until then a SIMD instruction is reported as
     * unsupported instead of silently accepted.
     * SIMD 명령을 검증한다. lane·벡터 타입은 SIMD 검증 단계에서 추가하며, 그 전까지는
     * 조용히 통과시키지 않고 미지원으로 보고한다.
     *
     * @param instruction SIMD instruction / SIMD 명령
     */
    private void validateSimd(Instruction instruction) {
        int sub = instruction.getSubOpcode();
        // 메모리 즉시값이 있는 명령은 정렬 상한을 먼저 확인한다.
        if (sub <= 11 || (sub >= 84 && sub <= 93)) {
            memory(0);
            if ((instruction.getA() & 0xffffffffL) > simdNaturalAlignment(sub)) {
                throw new WasmValidationException("SIMD alignment must not be larger than natural");
            }
        }
        if (sub <= 10) { // v128.load 계열
            popExpect(ValueType.I32);
            push(ValueType.V128);
            return;
        }
        if (sub == 11) { // v128.store
            popExpect(ValueType.V128);
            popExpect(ValueType.I32);
            return;
        }
        if (sub == 12) { // v128.const
            push(ValueType.V128);
            return;
        }
        if (sub == 13 || sub == 14) { // shuffle, swizzle
            if (sub == 13) {
                byte[] mask = instruction.getImmediateBytes();
                // 셔플 마스크의 각 값은 두 입력 벡터의 lane 범위(0~31) 안이어야 한다.
                for (int index = 0; index < mask.length; index++) {
                    if ((mask[index] & 0xff) >= 32) {
                        throw new WasmValidationException("Invalid shuffle lane " + (mask[index] & 0xff));
                    }
                }
            }
            binaryVector();
            return;
        }
        if (sub >= 15 && sub <= 20) { // splat
            popExpect(sub == 18 ? ValueType.I64 : (sub == 19 ? ValueType.F32
                    : (sub == 20 ? ValueType.F64 : ValueType.I32)));
            push(ValueType.V128);
            return;
        }
        if (sub >= 21 && sub <= 34) { // extract/replace lane
            checkLane(instruction.getLane(), laneCount(sub));
            ValueType scalar = sub == 29 || sub == 30 ? ValueType.I64
                    : (sub == 31 || sub == 32 ? ValueType.F32
                    : (sub == 33 || sub == 34 ? ValueType.F64 : ValueType.I32));
            boolean replace = sub == 23 || sub == 26 || sub == 28 || sub == 30 || sub == 32 || sub == 34;
            if (replace) {
                popExpect(scalar);
                popExpect(ValueType.V128);
                push(ValueType.V128);
            } else {
                popExpect(ValueType.V128);
                push(scalar);
            }
            return;
        }
        if (sub >= 35 && sub <= 76) { // 비교
            binaryVector();
            return;
        }
        if (sub == 77) { // v128.not
            unaryVector();
            return;
        }
        if (sub >= 78 && sub <= 81) { // and, andnot, or, xor
            binaryVector();
            return;
        }
        if (sub == 82) { // bitselect
            popExpect(ValueType.V128);
            popExpect(ValueType.V128);
            popExpect(ValueType.V128);
            push(ValueType.V128);
            return;
        }
        if (sub == 83) { // any_true
            vectorTest();
            return;
        }
        if (sub >= 84 && sub <= 87) { // load lane
            checkLane(instruction.getLane(), laneCount(sub));
            popExpect(ValueType.V128);
            popExpect(ValueType.I32);
            push(ValueType.V128);
            return;
        }
        if (sub >= 88 && sub <= 91) { // store lane
            checkLane(instruction.getLane(), laneCount(sub));
            popExpect(ValueType.V128);
            popExpect(ValueType.I32);
            return;
        }
        if (sub == 92 || sub == 93) { // load zero
            popExpect(ValueType.I32);
            push(ValueType.V128);
            return;
        }
        if ((sub >= 94 && sub <= 98) || (sub >= 103 && sub <= 106) || sub == 116 || sub == 117
                || sub == 122 || (sub >= 124 && sub <= 129) || (sub >= 135 && sub <= 138)
                || sub == 148 || sub == 160 || sub == 161 || (sub >= 167 && sub <= 170)
                || sub == 192 || sub == 193 || (sub >= 199 && sub <= 202)
                || sub == 223 || sub == 224 || sub == 226 || sub == 235 || sub == 236
                || sub == 238 || (sub >= 247 && sub <= 254)) {
            unaryVector();
            return;
        }
        if (sub == 99 || sub == 100 || sub == 131 || sub == 132 || sub == 163 || sub == 164
                || sub == 195 || sub == 196) { // all_true, bitmask
            vectorTest();
            return;
        }
        if (sub == 107 || sub == 108 || sub == 109 || sub == 139 || sub == 140 || sub == 141
                || sub == 171 || sub == 172 || sub == 173 || sub == 203 || sub == 204 || sub == 205) {
            popExpect(ValueType.I32);
            popExpect(ValueType.V128);
            push(ValueType.V128);
            return;
        }
        if ((sub >= 101 && sub <= 102) || (sub >= 110 && sub <= 115) || (sub >= 118 && sub <= 121)
                || sub == 123 || sub == 130 || (sub >= 133 && sub <= 134) || (sub >= 142 && sub <= 147)
                || (sub >= 149 && sub <= 159) || sub == 174 || sub == 177 || sub == 181
                || (sub >= 182 && sub <= 186) || (sub >= 188 && sub <= 191)
                || sub == 206 || sub == 209 || sub == 212 || (sub >= 213 && sub <= 222)
                || (sub >= 227 && sub <= 234) || (sub >= 239 && sub <= 246)) {
            binaryVector();
            return;
        }
        throw new WasmValidationException("Unknown SIMD opcode " + sub);
    }

    /**
     * Returns the natural alignment exponent of a SIMD memory opcode.
     * SIMD 메모리 opcode 의 자연 정렬 지수를 반환한다.
     *
     * @param sub SIMD sub-opcode / SIMD 하위 번호
     * @return log2 of the access width / 접근 폭의 log2
     */
    private static int simdNaturalAlignment(int sub) {
        if (sub == 0 || sub == 11) {
            return 4;
        }
        if (sub >= 1 && sub <= 6) {
            return 3;
        }
        if (sub == 7 || sub == 84 || sub == 88) {
            return 0;
        }
        if (sub == 8 || sub == 85 || sub == 89) {
            return 1;
        }
        if (sub == 9 || sub == 86 || sub == 90 || sub == 92) {
            return 2;
        }
        return 3;
    }

    /**
     * Returns the lane count of a lane instruction.
     * lane 명령의 lane 수를 반환한다.
     *
     * @param sub SIMD sub-opcode / SIMD 하위 번호
     * @return number of lanes / lane 수
     */
    private static int laneCount(int sub) {
        if ((sub >= 21 && sub <= 23) || sub == 84 || sub == 88) {
            return 16;
        }
        if ((sub >= 24 && sub <= 26) || sub == 85 || sub == 89) {
            return 8;
        }
        if ((sub >= 27 && sub <= 28) || (sub >= 31 && sub <= 32) || sub == 86 || sub == 90) {
            return 4;
        }
        return 2;
    }

    /**
     * Checks a lane immediate against the lane count.
     * lane 즉시값을 lane 수와 대조한다.
     *
     * @param lane lane immediate / lane 즉시값
     * @param count number of lanes / lane 수
     */
    private static void checkLane(int lane, int count) {
        if (lane < 0 || lane >= count) {
            throw new WasmValidationException("Invalid lane index " + lane);
        }
    }

    /**
     * Pops and pushes one vector for a unary SIMD operation.
     * 단항 SIMD 연산의 벡터 하나를 꺼내고 다시 넣는다.
     */
    private void unaryVector() {
        popExpect(ValueType.V128);
        push(ValueType.V128);
    }

    /**
     * Pops two vectors and pushes one for a binary SIMD operation.
     * 이항 SIMD 연산의 벡터 두 개를 꺼내 하나를 넣는다.
     */
    private void binaryVector() {
        popExpect(ValueType.V128);
        popExpect(ValueType.V128);
        push(ValueType.V128);
    }

    /**
     * Pops one vector and pushes an i32 for a SIMD test operation.
     * SIMD 검사 연산의 벡터 하나를 꺼내 i32 를 넣는다.
     */
    private void vectorTest() {
        popExpect(ValueType.V128);
        push(ValueType.I32);
    }

    /**
     * Resolves a block type immediate (Core §5.3.3).
     * 블록 타입 즉시값을 해석한다(Core §5.3.3).
     *
     * @param blockType s33 block type / s33 블록 타입
     * @return empty, single-result or indexed function type / 빈 타입, 단일 결과, 인덱스 함수 타입
     */
    private FunctionType resolveBlockType(long blockType) {
        if (blockType == -0x40) {
            return new FunctionType(NONE, NONE);
        }
        if (blockType < 0) {
            int code = (int) (0x80 + blockType);
            ValueType value = ValueType.forCode(code);
            if (value == null) {
                throw new WasmValidationException("Invalid block type");
            }
            return new FunctionType(NONE, new ValueType[] { value });
        }
        if (blockType >= context.getTypes().size()) {
            throw new WasmValidationException("Unknown block type index " + blockType);
        }
        return context.getTypes().get((int) blockType);
    }

    /**
     * Returns the label types at a branch depth.
     * 분기 깊이의 레이블 타입을 반환한다.
     *
     * @param depth zero-based label depth / 0부터의 레이블 깊이
     * @return loop parameters or block results / 루프 매개변수 또는 블록 결과
     */
    private ValueType[] labelTypes(int depth) {
        if (depth < 0 || depth >= frames.size()) {
            throw new WasmValidationException("Unknown label depth " + depth);
        }
        ControlFrame frame = frames.get(frames.size() - 1 - depth);
        return frame.opcode == Instruction.LOOP ? frame.startTypes : frame.endTypes;
    }

    /**
     * Returns a local type by index.
     * 인덱스로 지역 변수 타입을 반환한다.
     *
     * @param index local index / 지역 변수 인덱스
     * @return value type / 값 타입
     */
    private ValueType local(int index) {
        if (index < 0 || index >= locals.length) {
            throw new WasmValidationException("Unknown local index " + (index & 0xffffffffL));
        }
        return locals[index];
    }

    /**
     * Returns a global type by index.
     * 인덱스로 전역 타입을 반환한다.
     *
     * @param index global index / 전역 인덱스
     * @return global type / 전역 타입
     */
    private GlobalType global(int index) {
        if (index < 0 || index >= context.getGlobals().size()) {
            throw new WasmValidationException("Unknown global index " + (index & 0xffffffffL));
        }
        return context.getGlobals().get(index);
    }

    /**
     * Returns a table type by index.
     * 인덱스로 테이블 타입을 반환한다.
     *
     * @param index table index / 테이블 인덱스
     * @return table type / 테이블 타입
     */
    private TableType table(int index) {
        if (index < 0 || index >= context.getTables().size()) {
            throw new WasmValidationException("Unknown table index " + (index & 0xffffffffL));
        }
        return context.getTables().get(index);
    }

    /**
     * Checks that a memory exists and that the reserved index is zero.
     * 메모리가 존재하고 예약 인덱스가 0인지 확인한다.
     *
     * @param index memory index / 메모리 인덱스
     */
    private void memory(int index) {
        if (index != 0 || context.getMemories().isEmpty()) {
            throw new WasmValidationException("Unknown memory " + (index & 0xffffffffL));
        }
    }

    /**
     * Checks a data segment index.
     * 데이터 세그먼트 인덱스를 확인한다.
     *
     * @param index data index / 데이터 인덱스
     */
    private void dataIndex(int index) {
        if (index < 0 || index >= context.getDataCount()) {
            throw new WasmValidationException("Unknown data segment " + (index & 0xffffffffL));
        }
    }

    /**
     * Checks an element segment index.
     * 요소 세그먼트 인덱스를 확인한다.
     *
     * @param index element index / 요소 인덱스
     */
    private void elementIndex(int index) {
        if (index < 0 || index >= context.getElementCount()) {
            throw new WasmValidationException("Unknown element segment " + (index & 0xffffffffL));
        }
    }

    /**
     * Pushes a new control frame.
     * 새 제어 프레임을 넣는다.
     *
     * @param opcode block opcode or -1 for the function
     * @param startTypes parameters
     * @param endTypes results
     */
    private void pushFrame(int opcode, ValueType[] startTypes, ValueType[] endTypes) {
        frames.add(new ControlFrame(opcode, startTypes, endTypes, stack.size()));
    }

    /**
     * Returns the innermost frame.
     * 가장 안쪽 프레임을 반환한다.
     *
     * @return current frame / 현재 프레임
     */
    private ControlFrame currentFrame() {
        if (frames.isEmpty()) {
            throw new WasmValidationException("No control frame");
        }
        return frames.get(frames.size() - 1);
    }

    /**
     * Marks the current block unreachable and truncates the stack.
     * 현재 블록을 도달 불가능으로 표시하고 스택을 자른다.
     */
    private void markUnreachable() {
        ControlFrame frame = currentFrame();
        // 도달할 수 없는 구간의 피연산자를 버린다.
        while (stack.size() > frame.height) {
            stack.remove(stack.size() - 1);
        }
        frame.unreachable = true;
    }

    /**
     * Pops one operand, allowing the polymorphic unknown type in an
     * unreachable block.
     * 피연산자 하나를 꺼낸다. 도달 불가능 블록에서는 다형적 미지 타입을 허용한다.
     *
     * @return value type or null for unknown / 값 타입 또는 미지이면 null
     */
    private ValueType pop() {
        ControlFrame frame = currentFrame();
        if (stack.size() == frame.height) {
            if (frame.unreachable) {
                return null;
            }
            throw new WasmValidationException("Operand stack underflow");
        }
        return stack.remove(stack.size() - 1);
    }

    /**
     * Pops one operand and checks its type.
     * 피연산자 하나를 꺼내 타입을 확인한다.
     *
     * @param expected expected type / 기대 타입
     */
    private void popExpect(ValueType expected) {
        ValueType actual = pop();
        if (actual != null && actual != expected) {
            throw new WasmValidationException("Type mismatch: expected " + expected + " but got " + actual);
        }
    }

    /**
     * Pops types in reverse operand order.
     * 피연산자 역순으로 타입을 꺼낸다.
     *
     * @param types types to pop / 꺼낼 타입
     */
    private void popTypes(ValueType[] types) {
        // 기대 타입을 뒤에서부터 꺼낸다.
        for (int index = types.length - 1; index >= 0; index--) {
            popExpect(types[index]);
        }
    }

    /**
     * Pushes a type; unknown types push nothing.
     * 타입을 넣는다. 미지 타입은 아무것도 넣지 않는다.
     *
     * @param type type or null / 타입 또는 null
     */
    private void push(ValueType type) {
        // 미지 타입(null)도 항목으로 넣어 스택 높이를 유지한다.
        stack.add(type);
    }

    /**
     * Pushes types in operand order.
     * 피연산자 순서로 타입을 넣는다.
     *
     * @param types types to push / 넣을 타입
     */
    private void pushTypes(ValueType[] types) {
        // 타입을 순서대로 쌓는다.
        for (int index = 0; index < types.length; index++) {
            push(types[index]);
        }
    }

    /**
     * One control frame of the validation algorithm.
     * 검증 알고리즘의 제어 프레임 하나.
     */
    private static final class ControlFrame {
        /** Block opcode or -1 for the function frame. / 블록 opcode 또는 함수 프레임이면 -1. */
        private final int opcode;

        /** Types entering the block. / 블록에 들어오는 타입. */
        private final ValueType[] startTypes;

        /** Types leaving the block. / 블록에서 나가는 타입. */
        private final ValueType[] endTypes;

        /** Operand stack height on entry. / 진입 시 피연산자 스택 높이. */
        private final int height;

        /** Whether the rest of the block is unreachable. / 블록의 나머지가 도달 불가능한지. */
        private boolean unreachable;

        /** Whether an else was already seen. / else 를 이미 보았는지. */
        private boolean elseSeen;

        /**
         * Creates a frame.
         * 프레임을 만든다.
         *
         * @param opcode block opcode or -1 / 블록 opcode 또는 -1
         * @param startTypes entering types / 들어오는 타입
         * @param endTypes leaving types / 나가는 타입
         * @param height stack height / 스택 높이
         */
        ControlFrame(int opcode, ValueType[] startTypes, ValueType[] endTypes, int height) {
            this.opcode = opcode;
            this.startTypes = startTypes;
            this.endTypes = endTypes;
            this.height = height;
        }
    }
}
