package org.duckdns.hjow.swingwebpanel.wasm;

import java.util.Arrays;

import org.duckdns.hjow.swingwebpanel.wasm.binary.BinaryReader;
import org.duckdns.hjow.swingwebpanel.wasm.binary.InstructionReader;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.DefinedFunction;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.ExecutionLimits;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Interpreter;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.ModuleInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Store;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmTrapException;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmValue;

/**
 * Boundary checks for the numeric operators: wrapping, trapping division,
 * shifts, rotations, bit counts, float rounding, NaN handling, truncation and
 * reinterpretation.
 * 숫자 연산자의 경계를 확인한다: 순환, 트랩 나눗셈, 시프트, 회전, 비트 수, 부동소수
 * 반올림, NaN 처리, 절단 변환, 재해석.
 */
public final class WasmScalarOpsTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmScalarOpsTest() {
    }

    /**
     * Runs every scalar check.
     * 모든 스칼라 검사를 실행한다.
     */
    public static void run() {
        checkIntegerArithmetic();
        checkIntegerBits();
        checkFloatArithmetic();
        checkConversions();
    }

    /** f01–f04: wrapping, division traps, comparisons and extensions. / f01–f04: 순환, 나눗셈 트랩, 비교, 확장. */
    private static void checkIntegerArithmetic() {
        if (i32b(0x6a, Integer.MAX_VALUE, 1) != Integer.MIN_VALUE) {
            throw new AssertionError("i32 add wraps");
        }
        if (i64b(0x7c, Long.MAX_VALUE, 1L) != Long.MIN_VALUE) {
            throw new AssertionError("i64 add wraps");
        }
        expectTrap(i32bOp(0x6d), WasmValue.i32(1), WasmValue.i32(0));
        expectTrap(i32bOp(0x6d), WasmValue.i32(Integer.MIN_VALUE), WasmValue.i32(-1));
        if (i32b(0x6f, Integer.MIN_VALUE, -1) != 0) {
            throw new AssertionError("i32 rem overflow");
        }
        if (i32b(0x6e, -1, 2) != 0x7fffffff) {
            throw new AssertionError("i32 unsigned division");
        }
        if (i64b(0x80, -1L, 2L) != 0x7fffffffffffffffL) {
            throw new AssertionError("i64 unsigned division");
        }
        // 같은 비트열의 signed/unsigned 비교
        if (i32b(0x48, -1, 1) != 1 || i32b(0x49, -1, 1) != 0) {
            throw new AssertionError("i32 signed/unsigned compare");
        }
        // eqz 는 값 자체를 검사한다.
        if (i32u(0x45, 0) != 1 || i32u(0x45, 0x80000000) != 0
                || apply(0x50, new ValueType[] { ValueType.I64 }, ValueType.I32,
                    new WasmValue[] { WasmValue.i64(0) }).asI32() != 1) {
            throw new AssertionError("eqz");
        }
    }

    /** f03: shifts, rotations, counts. / f03: 시프트, 회전, 비트 수. */
    private static void checkIntegerBits() {
        if (i32b(0x74, 1, 32) != 1) {
            throw new AssertionError("i32 shift amount");
        }
        if (i32b(0x75, 0x80000000, 31) != -1 || i32b(0x76, 0x80000000, 31) != 1) {
            throw new AssertionError("i32 arithmetic/logical shift");
        }
        if (i32b(0x77, 1, 1) != 2 || i32b(0x78, 1, 1) != Integer.MIN_VALUE) {
            throw new AssertionError("i32 rotate");
        }
        if (i32u(0x67, 0) != 32 || i32u(0x68, 0) != 32 || i32u(0x69, -1) != 32) {
            throw new AssertionError("i32 bit counts");
        }
        if (i32u(0xc0, 0x1ff) != -1 || i32u(0xc1, 0x1ffff) != -1) {
            throw new AssertionError("i32 sign extension");
        }
        if (i64u(0xc4, 0x1ffffffffL) != -1L) {
            throw new AssertionError("i64 sign extension");
        }
    }

    /** f05–f06: float arithmetic, rounding, min/max and NaN comparisons. / f05–f06: 부동소수 산술, 반올림, min/max, NaN 비교. */
    private static void checkFloatArithmetic() {
        if (f32b(0x92, 1.5f, 2.5f) != 4.0f) {
            throw new AssertionError("f32 add");
        }
        if (Float.floatToRawIntBits(f32u(0x8c, -0.0f)) != 0
                || Float.floatToRawIntBits(f32u(0x8c, 1.0f)) != 0xbf800000) {
            throw new AssertionError("f32 neg preserves sign bit");
        }
        if (f32b(0x98, 1.0f, -0.0f) != -1.0f) {
            throw new AssertionError("f32 copysign");
        }
        if (f32u(0x90, 2.5f) != 2.0f || f32u(0x90, 3.5f) != 4.0f) {
            throw new AssertionError("f32 nearest ties to even");
        }
        if (Float.floatToRawIntBits(f32u(0x90, -0.5f)) != 0x80000000) {
            throw new AssertionError("f32 nearest keeps -0");
        }
        if (Float.floatToRawIntBits(f32b(0x96, 0.0f, -0.0f)) != 0x80000000
                || Float.floatToRawIntBits(f32b(0x97, 0.0f, -0.0f)) != 0) {
            throw new AssertionError("f32 min/max of zeros");
        }
        if (f32cmp(0x5b, Float.NaN, Float.NaN) != 0 || f32cmp(0x5c, Float.NaN, Float.NaN) != 1) {
            throw new AssertionError("NaN comparison");
        }
        if (f64u(0x9e, 2.5d) != 2.0d || f64u(0x9e, -0.5d) != -0.0d) {
            throw new AssertionError("f64 nearest");
        }
    }

    /** f07–f08: truncation, saturation, conversions and reinterpretation. / f07–f08: 절단, 포화, 변환, 재해석. */
    private static void checkConversions() {
        if (cvt(0xa9, ValueType.F32, ValueType.I32, WasmValue.f32(Float.floatToRawIntBits(-0.5f))).asI32() != 0) {
            throw new AssertionError("unsigned trunc of -0.5");
        }
        expectTrap(cvtOp(0xa9, ValueType.F32, ValueType.I32), WasmValue.f32(Float.floatToRawIntBits(-1.0f)));
        expectTrap(cvtOp(0xa8, ValueType.F32, ValueType.I32), WasmValue.f32(Float.floatToRawIntBits(Float.NaN)));
        if (cvt(0xfc00, ValueType.F32, ValueType.I32, WasmValue.f32(Float.floatToRawIntBits(Float.NaN))).asI32() != 0) {
            throw new AssertionError("saturating NaN");
        }
        if (cvt(0xfc00, ValueType.F32, ValueType.I32,
                WasmValue.f32(Float.floatToRawIntBits(1.0e30f))).asI32() != Integer.MAX_VALUE) {
            throw new AssertionError("saturating upper bound");
        }
        if (cvt(0xb2, ValueType.I32, ValueType.F32, WasmValue.i32(-1)).asF32() != -1.0f
                || cvt(0xb3, ValueType.I32, ValueType.F32, WasmValue.i32(-1)).asF32() != 4294967296.0f) {
            throw new AssertionError("signed/unsigned int to float");
        }
        if (cvt(0xb9, ValueType.I64, ValueType.F64, WasmValue.i64(-1L)).asF64() != -1.0d
                || cvt(0xba, ValueType.I64, ValueType.F64, WasmValue.i64(-1L)).asF64() != 18446744073709551616.0d) {
            throw new AssertionError("i64 to double");
        }
        WasmValue reinterpreted = cvt(0xbe, ValueType.I32, ValueType.F32, WasmValue.i32(0x7fc00001));
        if (reinterpreted.asF32Bits() != 0x7fc00001) {
            throw new AssertionError("reinterpret preserves NaN payload");
        }
    }

    /** Applies a binary i32 opcode. / 이항 i32 opcode 를 적용한다. */
    private static int i32b(int opcode, int a, int b) {
        return apply(opcode, new ValueType[] { ValueType.I32, ValueType.I32 }, ValueType.I32,
                new WasmValue[] { WasmValue.i32(a), WasmValue.i32(b) }).asI32();
    }

    /** Applies a unary i32 opcode. / 단항 i32 opcode 를 적용한다. */
    private static int i32u(int opcode, int a) {
        return apply(opcode, new ValueType[] { ValueType.I32 }, ValueType.I32,
                new WasmValue[] { WasmValue.i32(a) }).asI32();
    }

    /** Applies a binary i64 opcode. / 이항 i64 opcode 를 적용한다. */
    private static long i64b(int opcode, long a, long b) {
        return apply(opcode, new ValueType[] { ValueType.I64, ValueType.I64 }, ValueType.I64,
                new WasmValue[] { WasmValue.i64(a), WasmValue.i64(b) }).asI64();
    }

    /** Applies a unary i64 opcode. / 단항 i64 opcode 를 적용한다. */
    private static long i64u(int opcode, long a) {
        return apply(opcode, new ValueType[] { ValueType.I64 }, ValueType.I64,
                new WasmValue[] { WasmValue.i64(a) }).asI64();
    }

    /** Applies a binary f32 opcode. / 이항 f32 opcode 를 적용한다. */
    private static float f32b(int opcode, float a, float b) {
        return apply(opcode, new ValueType[] { ValueType.F32, ValueType.F32 }, ValueType.F32,
                new WasmValue[] { WasmValue.f32(Float.floatToRawIntBits(a)), WasmValue.f32(Float.floatToRawIntBits(b)) }).asF32();
    }

    /** Applies a unary f32 opcode. / 단항 f32 opcode 를 적용한다. */
    private static float f32u(int opcode, float a) {
        return apply(opcode, new ValueType[] { ValueType.F32 }, ValueType.F32,
                new WasmValue[] { WasmValue.f32(Float.floatToRawIntBits(a)) }).asF32();
    }

    /** Applies a binary f32 comparison returning i32. / i32 를 반환하는 이항 f32 비교를 적용한다. */
    private static int f32cmp(int opcode, float a, float b) {
        return apply(opcode, new ValueType[] { ValueType.F32, ValueType.F32 }, ValueType.I32,
                new WasmValue[] { WasmValue.f32(Float.floatToRawIntBits(a)), WasmValue.f32(Float.floatToRawIntBits(b)) }).asI32();
    }

    /** Applies a binary f64 opcode. / 이항 f64 opcode 를 적용한다. */
    private static double f64b(int opcode, double a, double b) {
        return apply(opcode, new ValueType[] { ValueType.F64, ValueType.F64 }, ValueType.F64,
                new WasmValue[] { WasmValue.f64(Double.doubleToRawLongBits(a)), WasmValue.f64(Double.doubleToRawLongBits(b)) }).asF64();
    }

    /** Applies a unary f64 opcode. / 단항 f64 opcode 를 적용한다. */
    private static double f64u(int opcode, double a) {
        return apply(opcode, new ValueType[] { ValueType.F64 }, ValueType.F64,
                new WasmValue[] { WasmValue.f64(Double.doubleToRawLongBits(a)) }).asF64();
    }

    /** Applies a conversion opcode and returns its value. / 변환 opcode 를 적용해 값을 반환한다. */
    private static WasmValue cvt(int opcode, ValueType input, ValueType output, WasmValue argument) {
        if (opcode == 0xfc00) {
            return applyPrefixed(opcode, input, output, argument);
        }
        return apply(opcode, new ValueType[] { input }, output, new WasmValue[] { argument });
    }

    /** Applies a conversion opcode expecting a trap. / 트랩을 기대하며 변환 opcode 를 적용한다. */
    private static DefinedFunction cvtOp(int opcode, ValueType input, ValueType output) {
        return function(opcode, new ValueType[] { input }, output);
    }

    /** Builds a function applying a binary i32 opcode expecting a trap. / 트랩을 기대하는 이항 i32 함수를 만든다. */
    private static DefinedFunction i32bOp(int opcode) {
        return function(opcode, new ValueType[] { ValueType.I32, ValueType.I32 }, ValueType.I32);
    }

    /** Asserts that invoking a function with arguments traps. / 인수로 함수를 호출하면 트랩하는지 확인한다. */
    private static void expectTrap(DefinedFunction function, WasmValue... arguments) {
        try {
            Interpreter interpreter = new Interpreter(new Store(), ExecutionLimits.DEFAULT);
            interpreter.invoke(function, arguments);
            throw new AssertionError("Trap expected");
        } catch (WasmTrapException expected) {
            return;
        }
    }

    /** Builds a function with simple operand loads and one opcode. / 피연산자 로드와 opcode 하나로 함수를 만든다. */
    private static DefinedFunction function(int opcode, ValueType[] params, ValueType result) {
        Store store = new Store();
        FunctionType type = new FunctionType(params, new ValueType[] { result });
        ModuleInstance module = new ModuleInstance(store, Arrays.asList(new FunctionType[] { type }));
        byte[] code = new byte[params.length * 2 + 2];
        int position = 0;
        // 매개변수를 차례로 읽는 명령을 만든다.
        for (int index = 0; index < params.length; index++) {
            code[position++] = 0x20;
            code[position++] = (byte) index;
        }
        code[position++] = (byte) opcode;
        code[position] = 0x0b;
        DefinedFunction function = new DefinedFunction(type, module,
                InstructionReader.readExpression(new BinaryReader(code)), new ValueType[0]);
        module.addFunction(store.allocate(function));
        return function;
    }

    /** Applies an opcode to arguments in a fresh module. / 새 모듈에서 인수에 opcode 를 적용한다. */
    private static WasmValue apply(int opcode, ValueType[] params, ValueType result, WasmValue[] arguments) {
        DefinedFunction function = function(opcode, params, result);
        return new Interpreter(new Store(), ExecutionLimits.DEFAULT).invoke(function, arguments)[0];
    }

    /** Applies a 0xFC saturating conversion using the shared module function. / 공용 모듈 함수로 0xFC 포화 변환을 적용한다. */
    private static WasmValue applyPrefixed(int opcode, ValueType input, ValueType output, WasmValue argument) {
        Store store = new Store();
        FunctionType type = new FunctionType(new ValueType[] { input }, new ValueType[] { output });
        ModuleInstance module = new ModuleInstance(store, Arrays.asList(new FunctionType[] { type }));
        byte[] code = { 0x20, 0, (byte) 0xfc, 0, 0x0b };
        DefinedFunction function = new DefinedFunction(type, module,
                InstructionReader.readExpression(new BinaryReader(code)), new ValueType[0]);
        module.addFunction(store.allocate(function));
        return new Interpreter(store, ExecutionLimits.DEFAULT).invoke(function, new WasmValue[] { argument })[0];
    }
}
