package org.duckdns.hjow.swingwebpanel.wasm.validate;

import java.util.List;

import org.duckdns.hjow.swingwebpanel.wasm.model.GlobalType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Instruction;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;

/**
 * Validates constant expressions (Core §3.3.9): global initializers, element
 * and data offsets and element initialization expressions. Only constants,
 * {@code ref.null}, {@code ref.func} and {@code global.get} of an imported
 * immutable global are allowed, and the expression must produce exactly one
 * value of the expected type.
 * <p>
 * 상수 식(Core §3.3.9)을 검증한다: 전역 초기값, 요소·데이터 오프셋, 요소 초기화 식이다.
 * 상수, {@code ref.null}, {@code ref.func}, 가져온 불변 전역의 {@code global.get}
 * 만 허용하며, 식은 기대 타입의 값 하나를 정확히 만들어야 한다.
 */
public final class ConstantExpressionValidator {
    /** Prevents construction of the stateless utility. / 상태 없는 유틸리티의 인스턴스 생성을 막는다. */
    private ConstantExpressionValidator() {
    }

    /**
     * Validates one constant expression.
     * 상수 식 하나를 검증한다.
     *
     * @param context module context / 모듈 문맥
     * @param expression decoded expression ending with end / end 로 끝나는 해석한 식
     * @param expected expected result type / 기대 결과 타입
     * @param allowedGlobals number of globals the expression may read / 식이 읽을 수 있는 전역 수
     */
    public static void validate(ValidationContext context, List<Instruction> expression, ValueType expected,
            int allowedGlobals) {
        ValueType result = null;
        boolean produced = false;
        // 상수식의 명령을 차례로 검사한다.
        for (int index = 0; index < expression.size(); index++) {
            Instruction instruction = expression.get(index);
            int opcode = instruction.getOpcode();
            if (index == expression.size() - 1) {
                if (opcode != Instruction.END) {
                    throw new WasmValidationException("Constant expression does not end with end");
                }
                break;
            }
            if (produced) {
                throw new WasmValidationException("Constant expression produces more than one value");
            }
            switch (opcode) {
            case Instruction.I32_CONST:
                result = ValueType.I32;
                produced = true;
                break;
            case Instruction.I64_CONST:
                result = ValueType.I64;
                produced = true;
                break;
            case Instruction.F32_CONST:
                result = ValueType.F32;
                produced = true;
                break;
            case Instruction.F64_CONST:
                result = ValueType.F64;
                produced = true;
                break;
            case Instruction.PREFIX_FD:
                if (instruction.getSubOpcode() != 12) {
                    throw new WasmValidationException("Only v128.const is allowed in a constant expression");
                }
                result = ValueType.V128;
                produced = true;
                break;
            case Instruction.REF_NULL: {
                ValueType type = ValueType.forCode((int) instruction.getA());
                if (type == null || !type.isReference()) {
                    throw new WasmValidationException("Invalid ref.null in constant expression");
                }
                result = type;
                produced = true;
                break;
            }
            case Instruction.REF_FUNC: {
                int function = (int) instruction.getA();
                if (function < 0 || function >= context.getFunctions().size()) {
                    throw new WasmValidationException("Unknown function in constant expression");
                }
                if (!context.isDeclared(function)) {
                    throw new WasmValidationException("Undeclared function in constant expression");
                }
                result = ValueType.FUNCREF;
                produced = true;
                break;
            }
            case Instruction.GLOBAL_GET: {
                int global = (int) instruction.getA();
                if (global < 0 || global >= allowedGlobals) {
                    throw new WasmValidationException("Constant expression may only read imported globals");
                }
                GlobalType type = context.getGlobals().get(global);
                if (type.isMutable()) {
                    throw new WasmValidationException("Constant expression may not read a mutable global");
                }
                result = type.getValueType();
                produced = true;
                break;
            }
            default:
                throw new WasmValidationException("Instruction is not allowed in a constant expression");
            }
        }
        if (!produced || result != expected) {
            throw new WasmValidationException("Constant expression type mismatch: expected " + expected + " but got " + result);
        }
    }
}
