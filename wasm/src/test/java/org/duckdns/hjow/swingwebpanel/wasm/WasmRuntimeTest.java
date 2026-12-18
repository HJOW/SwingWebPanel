package org.duckdns.hjow.swingwebpanel.wasm;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.wasm.binary.BinaryReader;
import org.duckdns.hjow.swingwebpanel.wasm.binary.InstructionReader;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Instruction;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.DefinedFunction;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.DataInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.ElementInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.ExecutionLimits;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.GlobalInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.HostFunction;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Interpreter;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.LinearMemory;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.ModuleInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Store;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.TableInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmTrapException;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmValue;
import org.duckdns.hjow.swingwebpanel.wasm.model.GlobalType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Limits;
import org.duckdns.hjow.swingwebpanel.wasm.model.MemoryType;
import org.duckdns.hjow.swingwebpanel.wasm.model.TableType;

/**
 * Runtime checks for values, store addresses, frames, control flow, calls and
 * limits.
 * 값, 저장소 주소, 프레임, 제어 흐름, 호출, 한도에 대한 실행 시험이다.
 */
public final class WasmRuntimeTest {
    /** Empty value type list. / 빈 값 타입 목록. */
    private static final ValueType[] NONE = new ValueType[0];

    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmRuntimeTest() {
    }

    /**
     * Runs every runtime check.
     * 모든 실행 시험을 실행한다.
     */
    public static void run() {
        checkValuesAndStore();
        checkLocalsAndGlobals();
        checkControlFlow();
        checkCallsAndHosts();
        checkMemory();
        checkMemoryInstructions();
        checkTableOperations();
        checkIndirectCalls();
        checkLimits();
    }

    /** Checks value bit preservation, references and store address isolation. / 값 비트 보존, 참조, 저장소 주소 격리를 확인한다. */
    private static void checkValuesAndStore() {
        WasmValue nan = WasmValue.f32(0x7fc00001);
        if (nan.asF32Bits() != 0x7fc00001) {
            throw new AssertionError("f32 NaN payload");
        }
        WasmValue negativeZero = WasmValue.f64(Double.doubleToRawLongBits(-0.0d));
        if (negativeZero.asF64Bits() != 0x8000000000000000L) {
            throw new AssertionError("f64 -0");
        }
        WasmValue vector = WasmValue.v128(1L, 2L);
        if (vector.getLow() != 1L || vector.getHigh() != 2L || vector.getType() != ValueType.V128) {
            throw new AssertionError("v128 payload");
        }
        Object object = new Object();
        if (WasmValue.externref(null).equals(WasmValue.externref(object))
                || !WasmValue.externref(object).equals(WasmValue.externref(object))) {
            throw new AssertionError("Reference identity");
        }
        if (!WasmValue.funcref(null).isNullReference()) {
            throw new AssertionError("Null reference");
        }
        Store first = new Store();
        Store second = new Store();
        int firstAddress = first.allocate("A");
        int secondAddress = second.allocate("B");
        if (firstAddress != secondAddress || first.resolve(firstAddress).equals(second.resolve(secondAddress))) {
            throw new AssertionError("Store address isolation");
        }
    }

    /** Checks local isolation, local type checks and shared globals. / 지역 변수 격리, 타입 검사, 전역 공유를 확인한다. */
    private static void checkLocalsAndGlobals() {
        Store store = new Store();
        FunctionType identity = ft(new ValueType[] { ValueType.I32 }, new ValueType[] { ValueType.I32 });
        ModuleInstance module = new ModuleInstance(store, Arrays.asList(new FunctionType[] { identity }));
        DefinedFunction function = define(module, identity,
                new byte[] { 0x20, 0, 0x22, 0, 0x0b }, new ValueType[] { ValueType.F64 });
        Interpreter interpreter = new Interpreter(store, ExecutionLimits.DEFAULT);
        WasmValue[] result = interpreter.invoke(function, new WasmValue[] { WasmValue.i32(7) });
        if (result.length != 1 || result[0].asI32() != 7) {
            throw new AssertionError("Local tee result");
        }
        // 지역 변수 타입이 다른 값은 저장할 수 없다.
        DefinedFunction wrong = define(module, functionType(new ValueType[] { ValueType.I32 }, NONE),
                new byte[] { 0x20, 0, 0x21, 1, 0x0b }, new ValueType[] { ValueType.F64 });
        expectTrap(interpreter, wrong, new WasmValue[] { WasmValue.i32(1) });

        // 전역은 프레임 사이에 공유된다.
        GlobalInstance shared = new GlobalInstance(new GlobalType(ValueType.I32, true), WasmValue.i32(0));
        int globalAddress = store.allocate(shared);
        module.addGlobal(globalAddress);
        DefinedFunction setter = define(module, functionType(new ValueType[] { ValueType.I32 }, NONE),
                new byte[] { 0x20, 0, 0x24, 0, 0x0b }, NONE);
        DefinedFunction getter = define(module, functionType(NONE, new ValueType[] { ValueType.I32 }),
                new byte[] { 0x23, 0, 0x0b }, NONE);
        interpreter.invoke(setter, new WasmValue[] { WasmValue.i32(9) });
        if (interpreter.invoke(getter, new WasmValue[0])[0].asI32() != 9) {
            throw new AssertionError("Shared global");
        }
    }

    /** Checks loop, block, if and br_table execution. / loop, block, if, br_table 실행을 확인한다. */
    private static void checkControlFlow() {
        Store store = new Store();
        FunctionType unary = functionType(new ValueType[] { ValueType.I32 }, new ValueType[] { ValueType.I32 });
        ModuleInstance module = new ModuleInstance(store, Arrays.asList(new FunctionType[] { unary }));
        Interpreter interpreter = new Interpreter(store, ExecutionLimits.DEFAULT);
        // 1부터 n까지의 합
        DefinedFunction sum = define(module, unary, new byte[] {
            0x41, 0, 0x21, 1,
            0x02, 0x40,
            0x03, 0x40,
            0x20, 1, 0x20, 0, 0x6a, 0x21, 1,
            0x20, 0, 0x41, 1, 0x6b, 0x22, 0, 0x0d, 0,
            0x0b, 0x0b,
            0x20, 1, 0x0b }, new ValueType[] { ValueType.I32 });
        int sumResult = interpreter.invoke(sum, new WasmValue[] { WasmValue.i32(4) })[0].asI32();
        if (sumResult != 10) {
            throw new AssertionError("Loop sum: " + sumResult);
        }
        // 다중 결과 블록
        FunctionType pair = functionType(NONE, new ValueType[] { ValueType.I32, ValueType.I64 });
        ModuleInstance pairModule = new ModuleInstance(store, Arrays.asList(new FunctionType[] { pair, pair }));
        DefinedFunction multi = define(pairModule, pair, new byte[] {
            0x02, 0, 0x41, 1, 0x42, 2, 0x0b, 0x0b }, NONE);
        WasmValue[] results = interpreter.invoke(multi, new WasmValue[0]);
        if (results.length != 2 || results[0].asI32() != 1 || results[1].asI64() != 2) {
            throw new AssertionError("Multi-value block");
        }
        // br_table 선택
        DefinedFunction tableBranch = define(module, unary, new byte[] {
            0x02, 0x7f,
            0x02, 0x7f,
            0x41, 10, 0x20, 0, 0x0e, 1, 0, 1,
            0x41, 99,
            0x0b,
            0x41, 1, 0x6a,
            0x0b, 0x0b }, NONE);
        if (interpreter.invoke(tableBranch, new WasmValue[] { WasmValue.i32(0) })[0].asI32() != 11
                || interpreter.invoke(tableBranch, new WasmValue[] { WasmValue.i32(1) })[0].asI32() != 10
                || interpreter.invoke(tableBranch, new WasmValue[] { WasmValue.i32(-1) })[0].asI32() != 10) {
            throw new AssertionError("br_table target");
        }
        // unreachable 은 트랩한다.
        DefinedFunction unreachable = define(module, functionType(NONE, NONE),
                new byte[] { 0x00, 0x0b }, NONE);
        expectTrap(interpreter, unreachable, new WasmValue[0]);
    }

    /** Checks recursive and direct calls and host functions. / 재귀·직접 호출과 호스트 함수를 확인한다. */
    private static void checkCallsAndHosts() {
        final Store store = new Store();
        FunctionType unary = functionType(new ValueType[] { ValueType.I32 }, new ValueType[] { ValueType.I32 });
        ModuleInstance module = new ModuleInstance(store, Arrays.asList(new FunctionType[] { unary }));
        final Interpreter interpreter = new Interpreter(store, ExecutionLimits.DEFAULT);
        // 재귀 팩토리얼
        DefinedFunction factorial = define(module, unary, new byte[] {
            0x20, 0, 0x41, 2, 0x48,
            0x04, 0x7f,
            0x41, 1,
            0x05,
            0x20, 0, 0x20, 0, 0x41, 1, 0x6b, 0x10, 0, 0x6c,
            0x0b, 0x0b }, NONE);
        if (interpreter.invoke(factorial, new WasmValue[] { WasmValue.i32(5) })[0].asI32() != 120) {
            throw new AssertionError("Recursive call");
        }
        // 호스트 함수: 두 인수, 두 결과
        FunctionType swapType = functionType(new ValueType[] { ValueType.I32, ValueType.I32 },
                new ValueType[] { ValueType.I32, ValueType.I32 });
        HostFunction swap = new HostFunction(swapType) {
            protected WasmValue[] call(Interpreter caller, WasmValue[] arguments) {
                return new WasmValue[] { arguments[1], arguments[0] };
            }
        };
        module.addFunction(store.allocate(swap));
        WasmValue[] swapped = interpreter.invoke(swap, new WasmValue[] { WasmValue.i32(1), WasmValue.i32(2) });
        if (swapped[0].asI32() != 2 || swapped[1].asI32() != 1) {
            throw new AssertionError("Host results");
        }
        // 호스트 함수가 같은 저장소로 재진입해도 호출자의 지역 변수는 유지된다.
        final DefinedFunction identity = factorial;
        HostFunction reenter = new HostFunction(functionType(NONE, new ValueType[] { ValueType.I32 })) {
            protected WasmValue[] call(Interpreter caller, WasmValue[] arguments) {
                return caller.invoke(identity, new WasmValue[] { WasmValue.i32(5) });
            }
        };
        module.addFunction(store.allocate(reenter));
        DefinedFunction caller = define(module, unary, new byte[] {
            0x20, 0, 0x10, 2, 0x6a, 0x0b }, NONE);
        if (interpreter.invoke(caller, new WasmValue[] { WasmValue.i32(7) })[0].asI32() != 127) {
            throw new AssertionError("Host re-entry");
        }
    }

    /** Checks page allocation, growth, little-endian access and bounds. / 페이지 할당, 증가, 리틀 엔디언 접근, 범위를 확인한다. */
    private static void checkMemory() {
        LinearMemory memory = new LinearMemory(new MemoryType(new Limits(1, 2)));
        if (memory.size() != 1 || memory.byteSize() != 65536L) {
            throw new AssertionError("Initial memory size");
        }
        if (memory.load8(0) != 0 || memory.loadLong(65536L - 8) != 0) {
            throw new AssertionError("Zero initialization");
        }
        if (memory.grow(1) != 1 || memory.size() != 2) {
            throw new AssertionError("Memory grow");
        }
        if (memory.grow(1) != -1 || memory.size() != 2) {
            throw new AssertionError("Memory grow past maximum");
        }
        if (memory.grow(0) != 2) {
            throw new AssertionError("Zero growth");
        }
        // 0xffffffff, 0x80000000 페이지는 부호 없는 큰 양수이므로 실패한다.
        if (memory.grow(-1) != -1 || memory.grow(Integer.MIN_VALUE) != -1) {
            throw new AssertionError("Huge growth");
        }
        memory.storeInt(10, 4, 0x04030201);
        if (memory.load8(10) != 1 || memory.load8(13) != 4 || memory.loadInt(10, 4) != 0x04030201) {
            throw new AssertionError("Little-endian int access");
        }
        memory.storeLong(100, -1L);
        if (memory.loadLong(100) != -1L) {
            throw new AssertionError("Little-endian long access");
        }
        // 페이지 경계를 넘는 쓰기
        memory.storeInt(65534, 2, 0xabcd);
        if (memory.load8(65534) != 0xcd || memory.load8(65535) != 0xab || memory.load8(65536) != 0) {
            throw new AssertionError("Cross-page access");
        }
        // 마지막 바이트는 유효하고 그 다음 주소는 트랩한다.
        memory.load8(memory.byteSize() - 1);
        expectMemoryTrap(memory);
        // 최대값이 없는 메모리는 더 늘어날 수 있고 메모리마다 독립이다.
        LinearMemory unbounded = new LinearMemory(new MemoryType(new Limits(0, -1)));
        if (unbounded.grow(1) != 0 || memory.size() != 2) {
            throw new AssertionError("Independent memories");
        }
        // store 명령의 피연산자 순서: 주소가 먼저, 값이 나중이다.
        Store store = new Store();
        ModuleInstance module = new ModuleInstance(store, new ArrayList<FunctionType>());
        LinearMemory target = new LinearMemory(new MemoryType(new Limits(1, -1)));
        module.addMemory(store.allocate(target));
        DefinedFunction storeFunction = define(module, functionType(NONE, NONE),
                new byte[] { 0x41, 20, 0x41, 42, 0x36, 2, 0, 0x0b }, NONE);
        new Interpreter(store, ExecutionLimits.DEFAULT).invoke(storeFunction, new WasmValue[0]);
        if (target.load8(20) != 42 || target.load8(42) != 0) {
            throw new AssertionError("Store operand order");
        }
    }

    /** Asserts that reading exactly past the end traps. / 정확히 끝 다음 위치의 읽기가 트랩하는지 확인한다. */
    private static void expectMemoryTrap(LinearMemory memory) {
        try {
            memory.load8(memory.byteSize());
            throw new AssertionError("Out of bounds access accepted");
        } catch (WasmTrapException expected) {
            return;
        }
    }

    /** Checks memory.init, memory.copy, memory.fill and data.drop. / memory.init, copy, fill, data.drop 을 확인한다. */
    private static void checkMemoryInstructions() {
        Store store = new Store();
        ModuleInstance module = new ModuleInstance(store, Arrays.asList(new FunctionType[] { functionType(NONE, NONE) }));
        LinearMemory memory = new LinearMemory(new MemoryType(new Limits(1, -1)));
        module.addMemory(store.allocate(memory));
        DataInstance data = new DataInstance(new byte[] { 9, 8, 7 });
        module.addData(store.allocate(data));
        Interpreter interpreter = new Interpreter(store, ExecutionLimits.DEFAULT);
        DefinedFunction init = define(module, functionType(NONE, NONE), new byte[] {
            0x41, 0, 0x41, 0, 0x41, 3, (byte) 0xfc, 8, 0, 0,
            0x41, 8, 0x41, 0, 0x41, 3, (byte) 0xfc, 10, 0, 0,
            0x41, 16, 0x41, 42, 0x41, 2, (byte) 0xfc, 11, 0,
            0x0b }, NONE);
        interpreter.invoke(init, new WasmValue[0]);
        // 두 영역의 복사 결과를 확인한다.
        for (int index = 0; index < 3; index++) {
            if (memory.load8(index) != 9 - index || memory.load8(8 + index) != 9 - index) {
                throw new AssertionError("Memory init or copy");
            }
        }
        if (memory.load8(16) != 42 || memory.load8(17) != 42 || memory.load8(18) != 0) {
            throw new AssertionError("Memory fill");
        }
        // 범위를 넘는 init 은 아무 바이트도 쓰지 않는다.
        DefinedFunction failing = define(module, functionType(NONE, NONE), new byte[] {
            0x41, 0x7f, 0x41, 0x7f, 0x41, 2, (byte) 0xfc, 8, 0, 0, 0x0b }, NONE);
        expectTrap(interpreter, failing, new WasmValue[0]);
        if (memory.load8(65535) != 0) {
            throw new AssertionError("Partial memory.init write");
        }
        // drop 뒤에는 길이 0 이라 양수 길이 init 이 트랩한다.
        DefinedFunction drop = define(module, functionType(NONE, NONE), new byte[] { (byte) 0xfc, 9, 0, 0x0b }, NONE);
        interpreter.invoke(drop, new WasmValue[0]);
        if (data.size() != 0) {
            throw new AssertionError("Data drop size");
        }
        expectTrap(interpreter, init, new WasmValue[0]);
    }

    /** Checks table get/set/grow/fill/copy/init and dropped element segments. / 테이블 get/set/grow/fill/copy/init 과 버린 요소 세그먼트를 확인한다. */
    private static void checkTableOperations() {
        TableInstance table = new TableInstance(new TableType(ValueType.FUNCREF, new Limits(2, 4)));
        WasmValue first = WasmValue.funcref(new Object());
        WasmValue second = WasmValue.funcref(new Object());
        table.set(0, first);
        table.set(1, second);
        if (!table.get(0).equals(first) || !table.get(1).equals(second)) {
            throw new AssertionError("Table get/set");
        }
        if (table.grow(1, first) != 2 || table.size() != 3 || !table.get(2).equals(first)) {
            throw new AssertionError("Table grow");
        }
        if (table.grow(2, first) != -1 || table.size() != 3) {
            throw new AssertionError("Table grow past maximum");
        }
        table.fill(0, second, 2);
        if (!table.get(0).equals(second) || !table.get(1).equals(second)) {
            throw new AssertionError("Table fill");
        }
        table.copy(table, 0, 2, 1);
        if (!table.get(0).equals(first)) {
            throw new AssertionError("Table copy");
        }
        ElementInstance element = new ElementInstance(ValueType.FUNCREF, new WasmValue[] { second, first });
        table.init(element, 0, 0, 2);
        if (!table.get(0).equals(second) || !table.get(1).equals(first)) {
            throw new AssertionError("Table init");
        }
        // 범위를 넘는 copy 는 대상을 일부도 바꾸지 않는다.
        try {
            table.copy(table, 2, 0, 5);
            throw new AssertionError("Table copy bounds accepted");
        } catch (WasmTrapException expected) {
            if (!table.get(2).equals(first)) {
                throw new AssertionError("Partial table copy");
            }
        }
        element.drop();
        if (element.size() != 0) {
            throw new AssertionError("Element drop size");
        }
        try {
            table.init(element, 0, 0, 1);
            throw new AssertionError("Init from dropped segment accepted");
        } catch (WasmTrapException expected) {
            // 버린 세그먼트의 양수 길이 초기화는 트랩한다.
        }
    }

    /** Checks call_indirect success and its three traps. / call_indirect 성공과 세 가지 트랩을 확인한다. */
    private static void checkIndirectCalls() {
        Store store = new Store();
        FunctionType returnsI32 = functionType(NONE, new ValueType[] { ValueType.I32 });
        FunctionType returnsI64 = functionType(NONE, new ValueType[] { ValueType.I64 });
        ModuleInstance module = new ModuleInstance(store, Arrays.asList(new FunctionType[] { returnsI32, returnsI64 }));
        TableInstance table = new TableInstance(new TableType(ValueType.FUNCREF, new Limits(2, -1)));
        module.addTable(store.allocate(table));
        Interpreter interpreter = new Interpreter(store, ExecutionLimits.DEFAULT);
        DefinedFunction target = define(module, returnsI32, new byte[] { 0x41, 7, 0x0b }, NONE);
        table.set(0, WasmValue.funcref(target));
        DefinedFunction caller = define(module, returnsI32,
                new byte[] { 0x41, 0, 0x11, 0, 0, 0x0b }, NONE);
        if (interpreter.invoke(caller, new WasmValue[0])[0].asI32() != 7) {
            throw new AssertionError("call_indirect result");
        }
        // 범위 밖 인덱스
        DefinedFunction outOfRange = define(module, returnsI32,
                new byte[] { 0x41, 9, 0x11, 0, 0, 0x0b }, NONE);
        expectTrap(interpreter, outOfRange, new WasmValue[0]);
        // null 원소
        DefinedFunction nullElement = define(module, returnsI32,
                new byte[] { 0x41, 1, 0x11, 0, 0, 0x0b }, NONE);
        expectTrap(interpreter, nullElement, new WasmValue[0]);
        // 시그니처 불일치
        DefinedFunction mismatch = define(module, returnsI32,
                new byte[] { 0x41, 0, 0x11, 1, 0, 0x0b }, NONE);
        expectTrap(interpreter, mismatch, new WasmValue[0]);
    }

    /** Checks instruction budget, call depth and cancellation. / 명령 예산, 호출 깊이, 취소를 확인한다. */
    private static void checkLimits() {
        Store store = new Store();
        ModuleInstance module = new ModuleInstance(store, new ArrayList<FunctionType>());
        Interpreter limited = new Interpreter(store, new ExecutionLimits(10, 1000));
        final DefinedFunction infinite = define(module, functionType(NONE, NONE),
                new byte[] { 0x03, 0x40, 0x0c, 0, 0x0b, 0x0b }, NONE);
        expectTrap(limited, infinite, new WasmValue[0]);
        // 트랩 뒤에도 같은 해석기를 다시 쓸 수 있다.
        if (limited.invoke(define(module, functionType(NONE, new ValueType[] { ValueType.I32 }),
                new byte[] { 0x41, 5, 0x0b }, NONE), new WasmValue[0])[0].asI32() != 5) {
            throw new AssertionError("Interpreter reuse after trap");
        }
        DefinedFunction recursive = define(module, functionType(NONE, NONE),
                new byte[] { 0x10, 0, 0x0b }, NONE);
        expectTrap(limited, recursive, new WasmValue[0]);
        // 다른 스레드의 취소가 실행 중 루프를 멈춘다.
        final Interpreter cancellable = new Interpreter(store, new ExecutionLimits(100, Long.MAX_VALUE));
        final WasmTrapException[] trapped = new WasmTrapException[1];
        Thread thread = new Thread(new Runnable() {
            public void run() {
                try {
                    cancellable.invoke(infinite, new WasmValue[0]);
                } catch (WasmTrapException trap) {
                    trapped[0] = trap;
                }
            }
        });
        thread.start();
        try {
            Thread.sleep(20);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        cancellable.cancel();
        try {
            thread.join(5000);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        if (trapped[0] == null || trapped[0].getMessage().indexOf("cancelled") < 0) {
            throw new AssertionError("Cancellation");
        }
    }

    /** Builds a function type. / 함수 타입을 만든다. */
    private static FunctionType ft(ValueType[] params, ValueType[] results) {
        return new FunctionType(params, results);
    }

    /** Shorthand for a function type. / 함수 타입의 짧은 표기다. */
    private static FunctionType functionType(ValueType[] params, ValueType[] results) {
        return ft(params, results);
    }

    /** Defines a function in a module and allocates it in the store. / 모듈에 함수를 정의하고 저장소에 할당한다. */
    private static DefinedFunction define(ModuleInstance module, FunctionType type, byte[] code, ValueType[] locals) {
        List<Instruction> instructions = InstructionReader.readExpression(new BinaryReader(code));
        DefinedFunction function = new DefinedFunction(type, module, instructions, locals);
        module.addFunction(module.getStore().allocate(function));
        return function;
    }

    /** Asserts that invocation traps. / 호출이 트랩하는지 확인한다. */
    private static void expectTrap(Interpreter interpreter, DefinedFunction function, WasmValue[] arguments) {
        try {
            interpreter.invoke(function, arguments);
            throw new AssertionError("Trap expected");
        } catch (WasmTrapException expected) {
            return;
        }
    }
}
