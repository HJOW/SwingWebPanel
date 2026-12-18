package org.duckdns.hjow.swingwebpanel.wasm;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.wasm.binary.BinaryReader;
import org.duckdns.hjow.swingwebpanel.wasm.binary.InstructionReader;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionBody;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Import;
import org.duckdns.hjow.swingwebpanel.wasm.model.Limits;
import org.duckdns.hjow.swingwebpanel.wasm.model.MemoryType;
import org.duckdns.hjow.swingwebpanel.wasm.model.TableType;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValidatedModule;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;
import org.duckdns.hjow.swingwebpanel.wasm.validate.ModuleValidator;
import org.duckdns.hjow.swingwebpanel.wasm.validate.WasmValidationException;

/**
 * Validation checks for index spaces, limits and function bodies.
 * 인덱스 공간, 한도, 함수 몸체의 검증을 확인한다.
 */
public final class WasmValidationTest {
    /** Empty value type list. / 빈 값 타입 목록. */
    private static final ValueType[] NONE = new ValueType[0];

    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmValidationTest() {
    }

    /**
     * Runs every validation check.
     * 모든 검증 검사를 실행한다.
     */
    public static void run() {
        checkFunctionTypes();
        checkLimits();
        checkBodies();
        checkNumericAndParametric();
        checkVariablesAndReferences();
        checkBlockAndBranchTypes();
        checkCallTypes();
        checkMemoryAndTableInstructions();
        checkConstantExpressionsAndExports();
        checkSimdValidation();
        checkIndexSpaces();
    }

    /** Checks that a well-typed body validates and mismatches do not. / 올바른 몸체가 통과하고 불일치가 실패하는지 확인한다. */
    private static void checkFunctionTypes() {
        FunctionType returnsI32 = function(NONE, new ValueType[] { ValueType.I32 });
        ValidatedModule ok = ModuleValidator.validate(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { returnsI32 }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x41, 1, 0x0b })))
                .build());
        if (ok.getContext().getFunctions().size() != 1) {
            throw new AssertionError("Validated function count");
        }
        // 결과가 필요한데 비어 있는 몸체
        expectInvalid(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { returnsI32 }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x0b })))
                .build());
        // 결과 타입 불일치
        expectInvalid(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { returnsI32 }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x42, 1, 0x0b })))
                .build());
    }

    /** Checks memory and table limit rules. / 메모리·테이블 한도 규칙을 확인한다. */
    private static void checkLimits() {
        expectInvalid(new WasmTestModuleBuilder()
                .memories(Arrays.asList(new MemoryType[] { new MemoryType(new Limits(2, 1)) }))
                .build());
        expectInvalid(new WasmTestModuleBuilder()
                .memories(Arrays.asList(new MemoryType[] { new MemoryType(new Limits(65537, -1)) }))
                .build());
        expectInvalid(new WasmTestModuleBuilder()
                .memories(Arrays.asList(new MemoryType[] {
                    new MemoryType(new Limits(0, 1)), new MemoryType(new Limits(0, 1)) }))
                .build());
        expectInvalid(new WasmTestModuleBuilder()
                .tables(Arrays.asList(new TableType[] {
                    new TableType(ValueType.FUNCREF, new Limits(2, 1)) }))
                .build());
        // 테이블 두 개는 이 판본에서 허용된다.
        ModuleValidator.validate(new WasmTestModuleBuilder()
                .tables(Arrays.asList(new TableType[] {
                    new TableType(ValueType.FUNCREF, new Limits(1, -1)),
                    new TableType(ValueType.EXTERNREF, new Limits(1, 2)) }))
                .build());
        ModuleValidator.validate(new WasmTestModuleBuilder()
                .memories(Arrays.asList(new MemoryType[] { new MemoryType(new Limits(0, 65536)) }))
                .build());
    }

    /** Checks stack, control, local and memory body rules. / 스택·제어·지역 변수·메모리 몸체 규칙을 확인한다. */
    private static void checkBodies() {
        FunctionType returnsI32 = function(NONE, new ValueType[] { ValueType.I32 });
        // 도달 불가능 뒤의 다형적 스택은 결과를 만족한다.
        ModuleValidator.validate(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { returnsI32 }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x00, 0x0b })))
                .build());
        ModuleValidator.validate(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { returnsI32 }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x41, 0, 0x0c, 0, 0x0b })))
                .build());
        // 블록 타입 인덱스가 타입 목록 밖이면 실패한다.
        expectInvalid(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, NONE) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x02, 5, 0x0b, 0x0b })))
                .build());
        // 지역 변수 인덱스 범위 오류
        expectInvalid(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, NONE) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x20, 0, 0x0b })))
                .build());
        // 메모리 없이 메모리 명령 사용
        expectInvalid(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, NONE) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x41, 0, 0x28, 2, 0, 0x1a, 0x0b })))
                .build());
        // 자연 정렬보다 큰 정렬
        expectInvalid(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, NONE) }))
                .memories(Arrays.asList(new MemoryType[] { new MemoryType(new Limits(1, -1)) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x41, 0, 0x28, 3, 0, 0x1a, 0x0b })))
                .build());
        // externref 테이블에 대한 간접 호출
        expectInvalid(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, NONE) }))
                .tables(Arrays.asList(new TableType[] { new TableType(ValueType.EXTERNREF, new Limits(1, -1)) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x41, 0, 0x11, 0, 0, 0x0b })))
                .build());
        // 가변 전역만 쓸 수 있다.
        expectInvalid(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, NONE) }))
                .globals(Arrays.asList(new org.duckdns.hjow.swingwebpanel.wasm.model.Global[] {
                    new org.duckdns.hjow.swingwebpanel.wasm.model.Global(
                        new org.duckdns.hjow.swingwebpanel.wasm.model.GlobalType(ValueType.I32, false),
                        readExpression(new byte[] { 0x41, 0, 0x0b })) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x41, 0, 0x24, 0, 0x0b })))
                .build());
    }

    /** Checks numeric operand types, drop and both select forms. / 숫자 피연산자 타입, drop, 두 select 형식을 확인한다. */
    private static void checkNumericAndParametric() {
        // i64.add 는 i64 두 개를 받는다.
        expectValidBody(new byte[] { 0x42, 1, 0x42, 2, 0x7c, 0x1a, 0x0b });
        expectInvalidBody(new byte[] { 0x41, 1, 0x41, 1, 0x7c, 0x1a, 0x0b });
        // f64.add 에 f32 피연산자를 넣으면 실패한다.
        expectInvalidBody(new byte[] { 0x43, 0, 0, (byte) 0x80, 0x3f, 0x43, 0, 0, (byte) 0x80, 0x3f,
            (byte) 0xa0, 0x1a, 0x0b });
        // 빈 스택의 drop 은 실패한다.
        expectInvalidBody(new byte[] { 0x1a, 0x0b });
        // 블록 안의 명령은 바깥 프레임의 값을 소비할 수 없다.
        expectInvalidBody(new byte[] { 0x41, 1, 0x02, 0x40, 0x1a, 0x0b, 0x1a, 0x0b });
        expectValidBody(new byte[] { 0x41, 1, 0x02, 0x40, 0x0b, 0x1a, 0x0b });
        // unreachable 뒤의 다형적 스택도 블록을 벗어나면 끝난다.
        expectInvalidBody(new byte[] { 0x02, 0x40, 0x00, 0x0b, 0x1a, 0x0b });
        // 타입 없는 select: 같은 숫자 타입은 통과, 섞이면 실패.
        expectValidBody(new byte[] { 0x41, 1, 0x41, 2, 0x41, 0, 0x1b, 0x1a, 0x0b });
        expectInvalidBody(new byte[] { 0x41, 1, 0x42, 2, 0x41, 0, 0x1b, 0x1a, 0x0b });
        // 참조 타입은 타입 없는 select 에 쓸 수 없다.
        expectInvalidBody(new byte[] { 0x41, 0, (byte) 0xd0, 0x70, (byte) 0xd0, 0x70, 0x1b, 0x1a, 0x0b });
        // 타입 지정 select: 정확히 한 타입이고 피연산자와 맞아야 한다.
        expectValidBody(new byte[] { 0x41, 1, 0x41, 2, 0x41, 0, 0x1c, 1, 0x7f, 0x1a, 0x0b });
        expectInvalidBody(new byte[] { 0x41, 1, 0x42, 2, 0x41, 0, 0x1c, 1, 0x7f, 0x1a, 0x0b });
        expectInvalidBody(new byte[] { 0x41, 1, 0x41, 2, 0x41, 0, 0x1c, 2, 0x7f, 0x7f, 0x1a, 0x0b });
        expectInvalidBody(new byte[] { 0x41, 1, 0x41, 2, 0x41, 0, 0x1c, 0, 0x1a, 0x0b });
    }

    /** Validates a plain () -> () body. / () -> () 몸체 하나를 검증한다. */
    private static void expectValidBody(byte[] expression) {
        ModuleValidator.validate(plainModule(expression));
    }

    /** Asserts that a plain () -> () body is rejected. / () -> () 몸체가 거부되는지 확인한다. */
    private static void expectInvalidBody(byte[] expression) {
        expectInvalid(plainModule(expression));
    }

    /** Builds a module with one () -> () function and the given body. / 주어진 몸체를 가진 () -> () 함수 하나의 모듈을 만든다. */
    private static org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule plainModule(byte[] expression) {
        return new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, NONE) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(expression)))
                .build();
    }

    /** Checks locals, globals and reference instructions. / 지역 변수, 전역, 참조 명령을 확인한다. */
    private static void checkVariablesAndReferences() {
        FunctionType paramI32 = function(new ValueType[] { ValueType.I32 }, new ValueType[] { ValueType.I32 });
        ModuleValidator.validate(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { paramI32 }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x20, 0, 0x0b })))
                .build());
        expectInvalid(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { paramI32 }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x20, 1, 0x0b })))
                .build());
        // local.tee 는 값을 유지한다.
        ModuleValidator.validate(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, NONE) }))
                .functions(new int[] { 0 })
                .codes(bodies(new FunctionBody(new int[] { 1 }, new ValueType[] { ValueType.I32 }, 1,
                        readExpression(new byte[] { 0x41, 1, 0x22, 0, 0x1a, 0x0b }))))
                .build());
        // 가변 전역 쓰기는 타입이 맞을 때만 통과한다.
        ModuleValidator.validate(globalModule(true, new byte[] { 0x41, 0, 0x24, 0, 0x0b }));
        expectInvalid(globalModule(true, new byte[] { 0x42, 0, 0x24, 0, 0x0b }));
        // ref.func 는 선언된 함수만 가리킬 수 있다: 내보내기로 선언된다.
        expectInvalid(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, NONE) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { (byte) 0xd2, 0, 0x1a, 0x0b })))
                .build());
        ModuleValidator.validate(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, NONE) }))
                .functions(new int[] { 0 })
                .exports(Arrays.asList(new org.duckdns.hjow.swingwebpanel.wasm.model.Export[] {
                    new org.duckdns.hjow.swingwebpanel.wasm.model.Export("f",
                        org.duckdns.hjow.swingwebpanel.wasm.model.Export.FUNCTION, 0) }))
                .codes(bodies(body(new byte[] { (byte) 0xd2, 0, 0x1a, 0x0b })))
                .build());
        // 참조 타입의 null 검사와, 숫자 타입에 대한 잘못된 null 검사
        ModuleValidator.validate(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, NONE) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { (byte) 0xd0, 0x6f, (byte) 0xd1, 0x1a, 0x0b })))
                .build());
        expectInvalid(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, NONE) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x41, 0, (byte) 0xd1, 0x1a, 0x0b })))
                .build());
    }

    /** Builds a module with one mutable global and one function body. / 가변 전역 하나와 함수 몸체 하나의 모듈을 만든다. */
    private static org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule globalModule(boolean mutable, byte[] expression) {
        return new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, NONE) }))
                .globals(Arrays.asList(new org.duckdns.hjow.swingwebpanel.wasm.model.Global[] {
                    new org.duckdns.hjow.swingwebpanel.wasm.model.Global(
                        new org.duckdns.hjow.swingwebpanel.wasm.model.GlobalType(ValueType.I32, mutable),
                        readExpression(new byte[] { 0x41, 0, 0x0b })) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(expression)))
                .build();
    }

    /** Checks block parameters and results, loop labels, br_table and if branches. / 블록 매개변수·결과, 루프 레이블, br_table, if 가지를 확인한다. */
    private static void checkBlockAndBranchTypes() {
        // 다중 결과 블록
        ModuleValidator.validate(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, new ValueType[] { ValueType.I32, ValueType.I64 }) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x02, 0, 0x41, 1, 0x42, 2, 0x0b, 0x0b })))
                .build());
        // 루프 레이블은 매개변수 타입을 가진다.
        ModuleValidator.validate(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(new ValueType[] { ValueType.I32 }, new ValueType[] { ValueType.I32 }) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x41, 0, 0x03, 0, 0x0c, 0, 0x0b, 0x0b })))
                .build());
        // 블록 매개변수가 스택에 없으면 실패한다.
        expectInvalid(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(new ValueType[] { ValueType.I32 }, NONE) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x02, 0, 0x0b, 0x0b })))
                .build());
        // 없는 레이블 깊이
        expectInvalid(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, NONE) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x02, 0x40, 0x0c, 2, 0x0b, 0x0b })))
                .build());
        // br_table 의 레이블 타입은 기본 레이블과 같아야 한다.
        FunctionType i32Result = function(NONE, new ValueType[] { ValueType.I32 });
        FunctionType i64Result = function(NONE, new ValueType[] { ValueType.I64 });
        expectInvalid(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { i32Result, i64Result, function(NONE, NONE) }))
                .functions(new int[] { 2 })
                .codes(bodies(body(new byte[] { 0x02, 0, 0x02, 1, 0x0e, 1, 0, 1, 0x0b, 0x0b, 0x0b })))
                .build());
        // if 의 두 가지 결과가 같아야 한다.
        ModuleValidator.validate(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { i32Result }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x41, 0, 0x04, 0x7f, 0x41, 1, 0x05, 0x41, 2, 0x0b, 0x0b })))
                .build());
        expectInvalid(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { i32Result }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x41, 0, 0x04, 0x7f, 0x41, 1, 0x05, 0x42, 2, 0x0b, 0x0b })))
                .build());
        // else 없는 if 는 매개변수와 결과가 같아야 한다.
        FunctionType paramToI64 = function(new ValueType[] { ValueType.I32 }, new ValueType[] { ValueType.I64 });
        expectInvalid(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { paramToI64 }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x41, 0, 0x41, 1, 0x04, 0, 0x1a, 0x42, 0, 0x0b, 0x1a, 0x0b })))
                .build());
    }

    /** Checks direct and indirect call signatures. / 직접·간접 호출 시그니처를 확인한다. */
    private static void checkCallTypes() {
        FunctionType callTarget = function(new ValueType[] { ValueType.I32 }, new ValueType[] { ValueType.I64 });
        FunctionType caller = function(NONE, NONE);
        // 정상 직접 호출
        ModuleValidator.validate(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { callTarget, caller }))
                .functions(new int[] { 0, 1 })
                .codes(bodies(
                    body(new byte[] { 0x20, 0, (byte) 0xad, 0x0b }),
                    body(new byte[] { 0x41, 1, 0x10, 0, 0x1a, 0x0b })))
                .build());
        // 인수 타입 불일치
        expectInvalid(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { callTarget, caller }))
                .functions(new int[] { 0, 1 })
                .codes(bodies(
                    body(new byte[] { 0x20, 0, (byte) 0xad, 0x0b }),
                    body(new byte[] { 0x42, 1, 0x10, 0, 0x1a, 0x0b })))
                .build());
        // 간접 호출: 첫 테이블과 두 번째 funcref 테이블 모두 가능하다.
        ModuleValidator.validate(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { callTarget, caller }))
                .tables(Arrays.asList(new TableType[] {
                    new TableType(ValueType.EXTERNREF, new Limits(1, -1)),
                    new TableType(ValueType.FUNCREF, new Limits(1, -1)) }))
                .functions(new int[] { 1 })
                .codes(bodies(body(new byte[] { 0x41, 1, 0x41, 0, 0x11, 0, 1, 0x1a, 0x0b })))
                .build());
        // 타입 인덱스 범위 오류
        expectInvalid(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { caller }))
                .tables(Arrays.asList(new TableType[] { new TableType(ValueType.FUNCREF, new Limits(1, -1)) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x41, 0, 0x11, 5, 0, 0x0b })))
                .build());
        // 여러 결과를 가진 호출
        FunctionType multi = function(NONE, new ValueType[] { ValueType.I32, ValueType.I64 });
        ModuleValidator.validate(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { multi, caller }))
                .functions(new int[] { 0, 1 })
                .codes(bodies(
                    body(new byte[] { 0x41, 1, 0x42, 2, 0x0b }),
                    body(new byte[] { 0x10, 0, 0x1a, 0x1a, 0x0b })))
                .build());
    }

    /** Checks memory and table instruction stack types and indices. / 메모리·테이블 명령의 스택 타입과 인덱스를 확인한다. */
    private static void checkMemoryAndTableInstructions() {
        // 메모리 load/store 와 크기·증가·복사·채우기·초기화
        expectValidBodyWithMemory(new byte[] { 0x41, 0, 0x41, 1, 0x36, 2, 0, 0x0b }, false);
        expectValidBodyWithMemory(new byte[] { 0x41, 0, 0x28, 2, 0, 0x1a, 0x0b }, false);
        expectInvalid(bodyModule(new byte[] { 0x41, 0, 0x42, 1, 0x36, 2, 0, 0x0b }, true, false));
        expectValidBodyWithMemory(new byte[] { 0x3f, 0, 0x1a, 0x0b }, false);
        expectValidBodyWithMemory(new byte[] { 0x41, 1, 0x40, 0, 0x1a, 0x0b }, false);
        expectValidBodyWithMemory(new byte[] { 0x41, 0, 0x41, 0, 0x41, 0,
            (byte) 0xfc, 10, 0, 0, 0x0b }, false);
        expectValidBodyWithMemory(new byte[] { 0x41, 0, 0x41, 0, 0x41, 0,
            (byte) 0xfc, 11, 0, 0x0b }, false);
        // 데이터 세그먼트가 있을 때만 memory.init 이 유효하다.
        expectValidBodyWithMemory(new byte[] { 0x41, 0, 0x41, 0, 0x41, 0,
            (byte) 0xfc, 8, 0, 0, 0x0b }, true);
        expectInvalid(bodyModule(new byte[] { 0x41, 0, 0x41, 0, 0x41, 0,
            (byte) 0xfc, 8, 0, 0, 0x0b }, true, false));
        // 테이블 get/set/size/grow
        expectValidTableBody(new byte[] { 0x41, 0, 0x25, 0, 0x1a, 0x0b }, true);
        expectValidTableBody(new byte[] { 0x41, 0, (byte) 0xd0, 0x6f, 0x26, 0, 0x0b }, true);
        expectInvalid(tableModule(new byte[] { 0x41, 0, 0x41, 0, 0x26, 0, 0x0b }, true));
        expectValidTableBody(new byte[] { (byte) 0xfc, 16, 0, 0x1a, 0x0b }, true);
        expectValidTableBody(new byte[] { (byte) 0xd0, 0x6f, 0x41, 1, (byte) 0xfc, 15, 0, 0x1a, 0x0b }, true);
        // 다른 원소 타입 사이의 table.copy 는 실패한다.
        expectInvalid(twoTableCopyModule());
        // 요소 타입이 다른 table.init 은 실패한다.
        expectInvalid(tableInitModule());
    }

    /** Builds a plain module with an optional memory, data segment and body. / 선택 메모리·데이터 세그먼트와 몸체로 모듈을 만든다. */
    private static org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule bodyModule(
            byte[] expression, boolean withMemory, boolean withData) {
        WasmTestModuleBuilder builder = new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, NONE) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(expression)));
        if (withMemory) {
            builder.memories(Arrays.asList(new MemoryType[] { new MemoryType(new Limits(1, -1)) }));
        }
        if (withData) {
            builder.data(Arrays.asList(new org.duckdns.hjow.swingwebpanel.wasm.model.DataSegment[] {
                new org.duckdns.hjow.swingwebpanel.wasm.model.DataSegment(
                    org.duckdns.hjow.swingwebpanel.wasm.model.DataSegment.PASSIVE, -1, null, new byte[] { 1 }) }));
            builder.dataCount(1);
        }
        return builder.build();
    }

    /** Validates a memory body. / 메모리 몸체를 검증한다. */
    private static void expectValidBodyWithMemory(byte[] expression, boolean withData) {
        ModuleValidator.validate(bodyModule(expression, true, withData));
    }

    /** Builds a module with one externref table and a body. / externref 테이블 하나와 몸체의 모듈을 만든다. */
    private static org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule tableModule(byte[] expression, boolean externref) {
        return new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, NONE) }))
                .tables(Arrays.asList(new TableType[] {
                    new TableType(externref ? ValueType.EXTERNREF : ValueType.FUNCREF, new Limits(1, -1)) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(expression)))
                .build();
    }

    /** Validates a table body. / 테이블 몸체를 검증한다. */
    private static void expectValidTableBody(byte[] expression, boolean externref) {
        ModuleValidator.validate(tableModule(expression, externref));
    }

    /** Builds a table.copy between funcref and externref tables. / funcref·externref 테이블 사이의 table.copy 모듈을 만든다. */
    private static org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule twoTableCopyModule() {
        return new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, NONE) }))
                .tables(Arrays.asList(new TableType[] {
                    new TableType(ValueType.FUNCREF, new Limits(1, -1)),
                    new TableType(ValueType.EXTERNREF, new Limits(1, -1)) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x41, 0, 0x41, 0, 0x41, 0,
                    (byte) 0xfc, 14, 0, 1, 0x0b })))
                .build();
    }

    /** Builds a table.init whose element type differs from the table. / 원소 타입이 테이블과 다른 table.init 모듈을 만든다. */
    private static org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule tableInitModule() {
        return new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, NONE) }))
                .tables(Arrays.asList(new TableType[] {
                    new TableType(ValueType.EXTERNREF, new Limits(1, -1)) }))
                .elements(Arrays.asList(new org.duckdns.hjow.swingwebpanel.wasm.model.ElementSegment[] {
                    new org.duckdns.hjow.swingwebpanel.wasm.model.ElementSegment(1,
                        org.duckdns.hjow.swingwebpanel.wasm.model.ElementSegment.PASSIVE, -1, null,
                        ValueType.FUNCREF, new int[] { 0 }, null) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x41, 0, 0x41, 0, 0x41, 0,
                    (byte) 0xfc, 12, 0, 0, 0x0b })))
                .build();
    }

    /** Checks constant expressions, start function and export table rules. / 상수 식, 시작 함수, 내보내기 표 규칙을 확인한다. */
    private static void checkConstantExpressionsAndExports() {
        // 전역 초기값 타입 불일치
        expectInvalid(new WasmTestModuleBuilder()
                .globals(Arrays.asList(new org.duckdns.hjow.swingwebpanel.wasm.model.Global[] {
                    new org.duckdns.hjow.swingwebpanel.wasm.model.Global(
                        new org.duckdns.hjow.swingwebpanel.wasm.model.GlobalType(ValueType.I32, false),
                        readExpression(new byte[] { 0x42, 0, 0x0b })) }))
                .build());
        // 가져온 불변 전역은 상수 식에서 읽을 수 있다.
        ModuleValidator.validate(new WasmTestModuleBuilder()
                .imports(Arrays.asList(new Import[] {
                    Import.global("m", "g", new org.duckdns.hjow.swingwebpanel.wasm.model.GlobalType(ValueType.I32, false)) }))
                .globals(Arrays.asList(new org.duckdns.hjow.swingwebpanel.wasm.model.Global[] {
                    new org.duckdns.hjow.swingwebpanel.wasm.model.Global(
                        new org.duckdns.hjow.swingwebpanel.wasm.model.GlobalType(ValueType.I32, false),
                        readExpression(new byte[] { 0x23, 0, 0x0b })) }))
                .build());
        // 정의된 전역과 가변 전역은 상수 식에서 읽을 수 없다.
        expectInvalid(new WasmTestModuleBuilder()
                .globals(Arrays.asList(new org.duckdns.hjow.swingwebpanel.wasm.model.Global[] {
                    new org.duckdns.hjow.swingwebpanel.wasm.model.Global(
                        new org.duckdns.hjow.swingwebpanel.wasm.model.GlobalType(ValueType.I32, false),
                        readExpression(new byte[] { 0x41, 0, 0x0b })),
                    new org.duckdns.hjow.swingwebpanel.wasm.model.Global(
                        new org.duckdns.hjow.swingwebpanel.wasm.model.GlobalType(ValueType.I32, false),
                        readExpression(new byte[] { 0x23, 1, 0x0b })) }))
                .build());
        expectInvalid(new WasmTestModuleBuilder()
                .imports(Arrays.asList(new Import[] {
                    Import.global("m", "g", new org.duckdns.hjow.swingwebpanel.wasm.model.GlobalType(ValueType.I32, true)) }))
                .globals(Arrays.asList(new org.duckdns.hjow.swingwebpanel.wasm.model.Global[] {
                    new org.duckdns.hjow.swingwebpanel.wasm.model.Global(
                        new org.duckdns.hjow.swingwebpanel.wasm.model.GlobalType(ValueType.I32, false),
                        readExpression(new byte[] { 0x23, 0, 0x0b })) }))
                .build());
        // 요소 오프셋은 i32 상수 식이어야 한다.
        expectInvalid(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, NONE) }))
                .tables(Arrays.asList(new TableType[] { new TableType(ValueType.FUNCREF, new Limits(1, -1)) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x0b })))
                .elements(Arrays.asList(new org.duckdns.hjow.swingwebpanel.wasm.model.ElementSegment[] {
                    new org.duckdns.hjow.swingwebpanel.wasm.model.ElementSegment(0,
                        org.duckdns.hjow.swingwebpanel.wasm.model.ElementSegment.ACTIVE, 0,
                        readExpression(new byte[] { 0x42, 0, 0x0b }), ValueType.FUNCREF, new int[] { 0 }, null) }))
                .build());
        // 데이터 오프셋과 메모리 존재 규칙
        expectInvalid(new WasmTestModuleBuilder()
                .data(Arrays.asList(new org.duckdns.hjow.swingwebpanel.wasm.model.DataSegment[] {
                    new org.duckdns.hjow.swingwebpanel.wasm.model.DataSegment(
                        org.duckdns.hjow.swingwebpanel.wasm.model.DataSegment.ACTIVE, 0,
                        readExpression(new byte[] { 0x41, 0, 0x0b }), new byte[0]) }))
                .build());
        expectInvalid(new WasmTestModuleBuilder()
                .memories(Arrays.asList(new MemoryType[] { new MemoryType(new Limits(1, -1)) }))
                .data(Arrays.asList(new org.duckdns.hjow.swingwebpanel.wasm.model.DataSegment[] {
                    new org.duckdns.hjow.swingwebpanel.wasm.model.DataSegment(
                        org.duckdns.hjow.swingwebpanel.wasm.model.DataSegment.ACTIVE, 0,
                        readExpression(new byte[] { 0x42, 0, 0x0b }), new byte[0]) }))
                .build());
        // 시작 함수는 [] -> [] 이어야 한다.
        expectInvalid(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, new ValueType[] { ValueType.I32 }) }))
                .functions(new int[] { 0 })
                .start(0)
                .codes(bodies(body(new byte[] { 0x41, 0, 0x0b })))
                .build());
        expectInvalid(new WasmTestModuleBuilder().start(5).build());
        // 내보내기 이름 중복과 범위 오류
        expectInvalid(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, NONE) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x0b })))
                .exports(Arrays.asList(new org.duckdns.hjow.swingwebpanel.wasm.model.Export[] {
                    new org.duckdns.hjow.swingwebpanel.wasm.model.Export("same", org.duckdns.hjow.swingwebpanel.wasm.model.Export.FUNCTION, 0),
                    new org.duckdns.hjow.swingwebpanel.wasm.model.Export("same", org.duckdns.hjow.swingwebpanel.wasm.model.Export.FUNCTION, 0) }))
                .build());
        expectInvalid(new WasmTestModuleBuilder()
                .exports(Arrays.asList(new org.duckdns.hjow.swingwebpanel.wasm.model.Export[] {
                    new org.duckdns.hjow.swingwebpanel.wasm.model.Export("f", org.duckdns.hjow.swingwebpanel.wasm.model.Export.FUNCTION, 0) }))
                .build());
        // 같은 대상을 다른 이름으로 내보내는 것은 허용된다.
        ModuleValidator.validate(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, NONE) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x0b })))
                .exports(Arrays.asList(new org.duckdns.hjow.swingwebpanel.wasm.model.Export[] {
                    new org.duckdns.hjow.swingwebpanel.wasm.model.Export("a", org.duckdns.hjow.swingwebpanel.wasm.model.Export.FUNCTION, 0),
                    new org.duckdns.hjow.swingwebpanel.wasm.model.Export("b", org.duckdns.hjow.swingwebpanel.wasm.model.Export.FUNCTION, 0) }))
                .build());
    }

    /** Checks SIMD operand, lane, mask, memory and alignment rules. / SIMD 피연산자, lane, 마스크, 메모리, 정렬 규칙을 확인한다. */
    private static void checkSimdValidation() {
        byte[] constVector = { (byte) 0xfd, 12, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15 };
        expectValidSimd(concat(constVector, new byte[] { 0x1a, 0x0b }), false);
        // splat 은 스칼라를 받는다.
        expectValidSimd(new byte[] { 0x41, 1, (byte) 0xfd, 15, 0x1a, 0x0b }, false);
        expectInvalidSimd(new byte[] { 0x41, 1, (byte) 0xfd, 110, 0x1a, 0x0b }, false);
        // lane 범위
        expectValidSimd(concat(constVector, new byte[] { (byte) 0xfd, 27, 3, 0x1a, 0x0b }), false);
        expectInvalidSimd(concat(constVector, new byte[] { (byte) 0xfd, 27, 4, 0x1a, 0x0b }), false);
        expectInvalidSimd(concat(constVector, new byte[] { (byte) 0xfd, 30, 2, 0x1a, 0x0b }), false);
        // 셔플 마스크 상한 31
        byte[] mask = new byte[18];
        mask[0] = (byte) 0xfd;
        mask[1] = 13;
        mask[17] = 31;
        expectValidSimd(concat(constVector, constVector, mask, new byte[] { 0x1a, 0x0b }), false);
        mask[17] = 32;
        expectInvalidSimd(concat(constVector, constVector, mask, new byte[] { 0x1a, 0x0b }), false);
        // 메모리와 정렬
        expectInvalidSimd(new byte[] { 0x41, 0, (byte) 0xfd, 0, 4, 0, 0x1a, 0x0b }, false);
        expectValidSimd(new byte[] { 0x41, 0, (byte) 0xfd, 0, 4, 0, 0x1a, 0x0b }, true);
        expectInvalidSimd(new byte[] { 0x41, 0, (byte) 0xfd, 0, 5, 0, 0x1a, 0x0b }, true);
    }

    /** Validates a SIMD body with an optional memory. / 선택 메모리와 SIMD 몸체를 검증한다. */
    private static void expectValidSimd(byte[] expression, boolean memory) {
        ModuleValidator.validate(simdModule(expression, memory));
    }

    /** Asserts that a SIMD body is rejected. / SIMD 몸체가 거부되는지 확인한다. */
    private static void expectInvalidSimd(byte[] expression, boolean memory) {
        expectInvalid(simdModule(expression, memory));
    }

    /** Builds a module with one () -> () function and a SIMD body. / () -> () 함수 하나와 SIMD 몸체의 모듈을 만든다. */
    private static org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule simdModule(byte[] expression, boolean memory) {
        WasmTestModuleBuilder builder = new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { function(NONE, NONE) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(expression)));
        if (memory) {
            builder.memories(Arrays.asList(new MemoryType[] { new MemoryType(new Limits(1, -1)) }));
        }
        return builder.build();
    }

    /** Checks import type resolution and function index ordering. / 가져오기 타입 해석과 함수 인덱스 순서를 확인한다. */
    private static void checkIndexSpaces() {
        expectInvalid(new WasmTestModuleBuilder()
                .imports(Arrays.asList(new Import[] { Import.function("m", "f", 3) }))
                .build());
        FunctionType first = function(NONE, new ValueType[] { ValueType.I32 });
        FunctionType second = function(NONE, new ValueType[] { ValueType.I64 });
        ValidatedModule module = ModuleValidator.validate(new WasmTestModuleBuilder()
                .types(Arrays.asList(new FunctionType[] { first, second }))
                .imports(Arrays.asList(new Import[] { Import.function("m", "f", 1) }))
                .functions(new int[] { 0 })
                .codes(bodies(body(new byte[] { 0x41, 0, 0x0b })))
                .build());
        // 가져온 함수가 인덱스 0, 정의 함수가 인덱스 1 이다.
        if (module.getContext().getFunctions().get(0).getResult(0) != ValueType.I64
                || module.getContext().getFunctions().get(1).getResult(0) != ValueType.I32) {
            throw new AssertionError("Function index order");
        }
    }

    /** Concatenates byte arrays for test inputs. / 시험 입력을 위해 바이트 배열을 이어 붙인다. */
    private static byte[] concat(byte[]... parts) {
        int length = 0;
        // 조각들의 전체 길이를 구한다.
        for (int index = 0; index < parts.length; index++) {
            length += parts[index].length;
        }
        byte[] result = new byte[length];
        int position = 0;
        // 조각을 순서대로 이어 붙인다.
        for (int index = 0; index < parts.length; index++) {
            System.arraycopy(parts[index], 0, result, position, parts[index].length);
            position += parts[index].length;
        }
        return result;
    }

    /** Builds a function type. / 함수 타입을 만든다. */
    private static FunctionType function(ValueType[] params, ValueType[] results) {
        return new FunctionType(params, results);
    }

    /** Builds a body without locals from expression bytes. / 식 바이트로 지역 변수 없는 몸체를 만든다. */
    private static FunctionBody body(byte[] expression) {
        return new FunctionBody(new int[0], NONE, 0, readExpression(expression));
    }

    /** Reads one expression from test bytes. / 시험 바이트에서 식 하나를 읽는다. */
    private static List<org.duckdns.hjow.swingwebpanel.wasm.model.Instruction> readExpression(byte[] bytes) {
        return InstructionReader.readExpression(new BinaryReader(bytes));
    }

    /** Wraps bodies into a list. / 몸체들을 목록으로 묶는다. */
    private static List<FunctionBody> bodies(FunctionBody... items) {
        List<FunctionBody> list = new ArrayList<FunctionBody>();
        Collections.addAll(list, items);
        return list;
    }

    /** Asserts that validation rejects a module. / 검증이 모듈을 거부하는지 확인한다. */
    private static void expectInvalid(org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule module) {
        try {
            ModuleValidator.validate(module);
            throw new AssertionError("Invalid module accepted");
        } catch (WasmValidationException expected) {
            return;
        }
    }
}
