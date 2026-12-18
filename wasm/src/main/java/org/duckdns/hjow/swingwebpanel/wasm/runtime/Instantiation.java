package org.duckdns.hjow.swingwebpanel.wasm.runtime;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.wasm.model.DataSegment;
import org.duckdns.hjow.swingwebpanel.wasm.model.ElementSegment;
import org.duckdns.hjow.swingwebpanel.wasm.model.Export;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionBody;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Global;
import org.duckdns.hjow.swingwebpanel.wasm.model.Import;
import org.duckdns.hjow.swingwebpanel.wasm.model.Instruction;
import org.duckdns.hjow.swingwebpanel.wasm.model.Limits;
import org.duckdns.hjow.swingwebpanel.wasm.model.MemoryType;
import org.duckdns.hjow.swingwebpanel.wasm.model.TableType;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValidatedModule;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;
import org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule;

/**
 * Instantiates a validated module (Core §4.5.3–5): resolves imports, allocates
 * the definitions in the store, evaluates global initializers, applies active
 * element and data segments, runs the start function and builds exports.
 * Instantiation failures are reported as {@link WasmInstantiationException}
 * and traps during segment application or start as {@link WasmTrapException}.
 * <p>
 * 검증한 모듈을 인스턴스화한다(Core §4.5.3–5): 가져오기를 해석하고, 정의를 저장소에
 * 할당하며, 전역 초기값을 계산하고, active 요소·데이터 세그먼트를 적용하고, 시작
 * 함수를 실행하고, 내보내기를 만든다. 인스턴스화 실패는
 * {@link WasmInstantiationException}, 세그먼트 적용·시작 중 트랩은
 * {@link WasmTrapException} 으로 보고한다.
 */
public final class Instantiation {
    /** Prevents construction of the stateless utility. / 상태 없는 유틸리티의 인스턴스 생성을 막는다. */
    private Instantiation() {
    }

    /**
     * Instantiates a validated module.
     * 검증한 모듈을 인스턴스화한다.
     *
     * @param validated validated module / 검증한 모듈
     * @param store target store / 대상 저장소
     * @param linker host imports / 호스트 가져오기
     * @param limits execution limits for the start function / 시작 함수의 실행 한도
     * @return module instance / 모듈 인스턴스
     */
    public static ModuleInstance instantiate(ValidatedModule validated, Store store,
            ModuleLinker linker, ExecutionLimits limits) {
        WasmModule module = validated.getModule();
        ModuleInstance instance = new ModuleInstance(store, module.getTypes());
        // 1. 가져오기를 선언 순서대로 해석하고 타입을 대조한다.
        for (int index = 0; index < module.getImports().size(); index++) {
            linkImport(instance, module.getImports().get(index), linker, index);
        }
        // 2. 정의 함수를 먼저 할당해야 상수 식의 ref.func 가 이를 가리킬 수 있다.
        int[] defined = module.getFunctions();
        for (int index = 0; index < defined.length; index++) {
            FunctionType type = instance.getTypes().get(defined[index]);
            FunctionBody body = module.getCodes().get(index);
            DefinedFunction function = new DefinedFunction(type, instance, body.getInstructions(),
                    expandLocals(body));
            // JavaScript 함수 이름은 import 를 포함한 모듈의 함수 인덱스다.
            function.setOrdinal(instance.getFunctionCount());
            instance.addFunction(store.allocate(function));
        }
        // 3. 테이블과 메모리를 할당한다.
        for (int index = 0; index < module.getTables().size(); index++) {
            instance.addTable(store.allocate(new TableInstance(module.getTables().get(index))));
        }
        // 모듈이 정의한 메모리를 할당한다.
        for (int index = 0; index < module.getMemories().size(); index++) {
            instance.addMemory(store.allocate(new LinearMemory(module.getMemories().get(index))));
        }
        // 4. 전역을 순서대로 초기화한다(가져온 전역만 상수 식에서 보인다).
        for (int index = 0; index < module.getGlobals().size(); index++) {
            Global global = module.getGlobals().get(index);
            WasmValue value = evaluateConstant(global.getInit(), instance);
            instance.addGlobal(store.allocate(new GlobalInstance(global.getType(), value)));
        }
        // 5. 모든 요소·데이터 세그먼트를 인스턴스로 만들어 주소를 등록한다.
        List<ElementSegment> elementSegments = module.getElements();
        for (int index = 0; index < elementSegments.size(); index++) {
            ElementSegment segment = elementSegments.get(index);
            ElementInstance element;
            if (segment.getFunctionIndices() != null) {
                int[] indices = segment.getFunctionIndices();
                WasmValue[] values = new WasmValue[indices.length];
                // 함수 인덱스를 funcref 값으로 바꾼다.
                for (int item = 0; item < indices.length; item++) {
                    values[item] = WasmValue.funcref(instance.function(indices[item]));
                }
                element = new ElementInstance(segment.getElementType(), values);
            } else {
                List<Instruction[]> expressions = segment.getExpressions();
                WasmValue[] values = new WasmValue[expressions.size()];
                // 요소의 상수식을 평가한다.
                for (int item = 0; item < expressions.size(); item++) {
                    values[item] = evaluateConstant(expressions.get(item), instance);
                }
                element = new ElementInstance(segment.getElementType(), values);
            }
            instance.addElement(store.allocate(element));
        }
        List<DataSegment> dataSegments = module.getData();
        // 데이터 세그먼트 인스턴스를 만든다.
        for (int index = 0; index < dataSegments.size(); index++) {
            instance.addData(store.allocate(new DataInstance(dataSegments.get(index).getData())));
        }
        // 6. active 요소 세그먼트를 적용하고 적용·선언 세그먼트를 버린다.
        for (int index = 0; index < elementSegments.size(); index++) {
            ElementSegment segment = elementSegments.get(index);
            if (segment.getMode() == ElementSegment.ACTIVE) {
                int offset = evaluateConstant(segment.getOffset(), instance).asI32();
                ElementInstance element = instance.element(index);
                instance.table(segment.getTableIndex()).init(element, offset, 0, element.size());
                element.drop();
            } else if (segment.getMode() == ElementSegment.DECLARATIVE) {
                instance.element(index).drop();
            }
        }
        // 7. active 데이터 세그먼트를 적용하고 버린다.
        for (int index = 0; index < dataSegments.size(); index++) {
            DataSegment segment = dataSegments.get(index);
            if (segment.getMode() == DataSegment.ACTIVE) {
                int offset = evaluateConstant(segment.getOffset(), instance).asI32();
                DataInstance data = instance.data(index);
                LinearMemory memory = instance.memory(segment.getMemoryIndex());
                long destination = offset & 0xffffffffL;
                if (destination + data.size() > memory.byteSize()) {
                    throw new WasmTrapException("Data segment does not fit");
                }
                byte[] bytes = data.get();
                // 세그먼트 바이트를 메모리에 복사한다.
                for (int item = 0; item < bytes.length; item++) {
                    memory.store8(destination + item, bytes[item]);
                }
                data.drop();
            }
        }
        // 8. 시작 함수를 실행한다.
        if (module.getStart() != -1) {
            Interpreter interpreter = new Interpreter(store, limits);
            interpreter.invoke(instance.function(module.getStart()), new WasmValue[0]);
        }
        // 9. 내보내기를 등록한다.
        for (int index = 0; index < module.getExports().size(); index++) {
            Export export = module.getExports().get(index);
            int address;
            if (export.getKind() == Export.FUNCTION) {
                address = instance.getFunctionAddress(export.getIndex());
            } else if (export.getKind() == Export.TABLE) {
                address = instance.getTableAddress(export.getIndex());
            } else if (export.getKind() == Export.MEMORY) {
                address = instance.getMemoryAddress(export.getIndex());
            } else {
                address = instance.getGlobalAddress(export.getIndex());
            }
            instance.addExport(export.getName(), new ModuleInstance.ExportInstance(export.getKind(), address));
        }
        return instance;
    }

    /**
     * Resolves one import and checks its external type.
     * 가져오기 하나를 해석하고 외부 타입을 대조한다.
     *
     * @param instance module instance being built / 만드는 중인 모듈 인스턴스
     * @param entry import declaration / 가져오기 선언
     * @param linker host imports / 호스트 가져오기
     * @param index import position / import 위치
     */
    private static void linkImport(ModuleInstance instance, Import entry, ModuleLinker linker, int index) {
        Object positional = linker.at(index);
        if (entry.getKind() == Import.FUNCTION) {
            FunctionInstance function = positional instanceof FunctionInstance ? (FunctionInstance) positional
                    : linker.function(entry.getModule(), entry.getName());
            if (function == null || !function.getType().equals(instance.getTypes().get(entry.getTypeIndex()))) {
                throw new WasmInstantiationException("Function import mismatch: "
                        + entry.getModule() + "." + entry.getName());
            }
            instance.addFunction(instance.getStore().allocate(function));
        } else if (entry.getKind() == Import.TABLE) {
            TableInstance table = positional instanceof TableInstance ? (TableInstance) positional
                    : linker.table(entry.getModule(), entry.getName());
            if (table == null || table.getElementType() != entry.getTableType().getElementType()
                    || !limitsMatch(table.maximum(), table.size(), entry.getTableType().getLimits())) {
                throw new WasmInstantiationException("Table import mismatch: "
                        + entry.getModule() + "." + entry.getName());
            }
            instance.addTable(instance.getStore().allocate(table));
        } else if (entry.getKind() == Import.MEMORY) {
            LinearMemory memory = positional instanceof LinearMemory ? (LinearMemory) positional
                    : linker.memory(entry.getModule(), entry.getName());
            if (memory == null || !limitsMatch(memory.maximum(), memory.size(), entry.getMemoryType().getLimits())) {
                throw new WasmInstantiationException("Memory import mismatch: "
                        + entry.getModule() + "." + entry.getName());
            }
            instance.addMemory(instance.getStore().allocate(memory));
        } else {
            GlobalInstance global = positional instanceof GlobalInstance ? (GlobalInstance) positional
                    : linker.global(entry.getModule(), entry.getName());
            if (global == null || global.getType().getValueType() != entry.getGlobalType().getValueType()
                    || global.getType().isMutable() != entry.getGlobalType().isMutable()) {
                throw new WasmInstantiationException("Global import mismatch: "
                        + entry.getModule() + "." + entry.getName());
            }
            instance.addGlobal(instance.getStore().allocate(global));
        }
    }

    /**
     * Checks that a provided resource matches declared limits (Core §3.2.5):
     * the provided minimum is large enough and a provided maximum, when
     * declared, does not exceed the expected one.
     * 제공 자원이 선언 한도와 맞는지 확인한다(Core §3.2.5): 제공 최솟값이 충분히 크고,
     * 제공 최댓값이 있으면 기대 최댓값을 넘지 않아야 한다.
     *
     * @param providedMax provided maximum or -1 / 제공 최댓값 또는 -1
     * @param providedMin provided current size / 제공 최솟값
     * @param expected declared limits / 선언 한도
     * @return true when the resource matches / 맞으면 true
     */
    private static boolean limitsMatch(int providedMax, int providedMin, Limits expected) {
        long expectedMin = expected.getMin() & 0xffffffffL;
        if ((providedMin & 0xffffffffL) < expectedMin) {
            return false;
        }
        if (!expected.hasMax()) {
            return true;
        }
        long expectedMax = expected.getMax() & 0xffffffffL;
        return providedMax != -1 && (providedMax & 0xffffffffL) <= expectedMax;
    }

    /**
     * Expands local groups into one type per local.
     * 지역 변수 그룹을 변수별 타입으로 펼친다.
     *
     * @param body function body / 함수 몸체
     * @return local types / 지역 변수 타입
     */
    private static ValueType[] expandLocals(FunctionBody body) {
        ValueType[] locals = new ValueType[body.getLocalCount()];
        int position = 0;
        // 지역 변수 묶음을 타입 배열로 펼친다.
        for (int group = 0; group < body.getGroupCount(); group++) {
            ValueType type = body.getGroupType(group);
            // 묶음의 개수만큼 같은 타입을 채운다.
            for (int item = 0; item < body.getGroupCount(group); item++) {
                locals[position++] = type;
            }
        }
        return locals;
    }

    /**
     * Evaluates a constant expression array to one value.
     * 상수 식 배열을 값 하나로 계산한다.
     *
     * @param expression validated constant expression / 검증한 상수 식
     * @param instance module instance / 모듈 인스턴스
     * @return evaluated value / 계산한 값
     */
    private static WasmValue evaluateConstant(Instruction[] expression, ModuleInstance instance) {
        return evaluateConstant(Arrays.asList(expression), instance);
    }

    /**
     * Evaluates a constant expression to one value (Core §4.5.4).
     * 상수 식을 값 하나로 계산한다(Core §4.5.4).
     *
     * @param expression validated constant expression / 검증한 상수 식
     * @param instance module instance with imports and functions allocated / 가져오기와 함수가 할당된 모듈 인스턴스
     * @return evaluated value / 계산한 값
     */
    public static WasmValue evaluateConstant(List<Instruction> expression, ModuleInstance instance) {
        List<WasmValue> stack = new ArrayList<WasmValue>();
        // 상수식의 명령을 차례로 평가한다.
        for (int index = 0; index < expression.size(); index++) {
            Instruction instruction = expression.get(index);
            int opcode = instruction.getOpcode();
            if (opcode == Instruction.END) {
                break;
            }
            if (opcode == Instruction.I32_CONST) {
                stack.add(WasmValue.i32((int) instruction.getA()));
            } else if (opcode == Instruction.I64_CONST) {
                stack.add(WasmValue.i64(instruction.getA()));
            } else if (opcode == Instruction.F32_CONST) {
                stack.add(WasmValue.f32((int) instruction.getA()));
            } else if (opcode == Instruction.F64_CONST) {
                stack.add(WasmValue.f64(instruction.getA()));
            } else if (opcode == Instruction.REF_NULL) {
                stack.add(WasmValue.nullReference(ValueType.forCode((int) instruction.getA())));
            } else if (opcode == Instruction.REF_FUNC) {
                stack.add(WasmValue.funcref(instance.function((int) instruction.getA())));
            } else if (opcode == Instruction.GLOBAL_GET) {
                stack.add(instance.global((int) instruction.getA()).get());
            } else if (opcode == Instruction.PREFIX_FD && instruction.getSubOpcode() == 12) {
                stack.add(Vector128.fromBytes(instruction.getImmediateBytes()));
            } else {
                throw new WasmInstantiationException("Unsupported constant instruction");
            }
        }
        if (stack.size() != 1) {
            throw new WasmInstantiationException("Constant expression did not produce one value");
        }
        return stack.get(0);
    }

    /**
     * Reads the exported function of a module instance by name.
     * 이름으로 모듈 인스턴스의 내보낸 함수를 찾는다.
     *
     * @param instance module instance / 모듈 인스턴스
     * @param name export name / 내보내기 이름
     * @return function instance / 함수 인스턴스
     */
    public static FunctionInstance exportedFunction(ModuleInstance instance, String name) {
        ModuleInstance.ExportInstance export = instance.getExport(name);
        if (export == null || export.getKind() != ModuleInstance.ExportInstance.FUNCTION) {
            throw new IllegalArgumentException("No exported function " + name);
        }
        return (FunctionInstance) instance.getStore().resolve(export.getAddress());
    }
}
