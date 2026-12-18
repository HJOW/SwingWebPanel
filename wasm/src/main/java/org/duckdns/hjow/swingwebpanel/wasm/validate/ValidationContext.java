package org.duckdns.hjow.swingwebpanel.wasm.validate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.duckdns.hjow.swingwebpanel.wasm.model.DataSegment;
import org.duckdns.hjow.swingwebpanel.wasm.model.ElementSegment;
import org.duckdns.hjow.swingwebpanel.wasm.model.Export;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Global;
import org.duckdns.hjow.swingwebpanel.wasm.model.GlobalType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Import;
import org.duckdns.hjow.swingwebpanel.wasm.model.Instruction;
import org.duckdns.hjow.swingwebpanel.wasm.model.MemoryType;
import org.duckdns.hjow.swingwebpanel.wasm.model.TableType;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;
import org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule;

/**
 * Index spaces and declaration sets used to validate one module
 * (Core §3.1.1, §3.4). Imports occupy the first entries of each space, then
 * the definitions follow, exactly as in the runtime store.
 * <p>
 * 모듈 하나를 검증할 때 쓰는 인덱스 공간과 선언 집합(Core §3.1.1, §3.4)이다.
 * 가져오기가 각 공간의 앞부분을 차지하고 정의가 뒤따르며, 이는 실행 저장소와 같다.
 */
public final class ValidationContext {
    /** Function types of the module. / 모듈의 함수 타입. */
    private final List<FunctionType> types;

    /** All function types: imports then definitions. / 모든 함수 타입: 가져오기 뒤 정의. */
    private final List<FunctionType> functions;

    /** All table types: imports then definitions. / 모든 테이블 타입: 가져오기 뒤 정의. */
    private final List<TableType> tables;

    /** All memory types: imports then definitions. / 모든 메모리 타입: 가져오기 뒤 정의. */
    private final List<MemoryType> memories;

    /** All global types: imports then definitions. / 모든 전역 타입: 가져오기 뒤 정의. */
    private final List<GlobalType> globals;

    /** Element types of the element segments. / 요소 세그먼트의 원소 타입. */
    private final List<ValueType> elementTypes;

    /** Number of data segments. / 데이터 세그먼트 수. */
    private final int dataCount;

    /** Function indices declared for ref.func outside function bodies. / 함수 몸체 밖에서 ref.func 를 위해 선언된 함수 인덱스. */
    private final Set<Integer> declaredFunctions;

    /** Number of imported globals, which precede defined globals. / 정의 전역보다 앞서는 가져온 전역 수. */
    private final int importedGlobalCount;

    /**
     * Creates a context from the resolved index spaces.
     * 해석된 인덱스 공간으로 문맥을 만든다.
     *
     * @param types function types / 함수 타입
     * @param functions all function types / 모든 함수 타입
     * @param tables all table types / 모든 테이블 타입
     * @param memories all memory types / 모든 메모리 타입
     * @param globals all global types / 모든 전역 타입
     * @param elementTypes element segment types / 요소 세그먼트 타입
     * @param dataCount data segment count / 데이터 세그먼트 수
     * @param declaredFunctions declared function indices / 선언된 함수 인덱스
     * @param importedGlobalCount number of imported globals / 가져온 전역 수
     */
    public ValidationContext(List<FunctionType> types, List<FunctionType> functions,
            List<TableType> tables, List<MemoryType> memories, List<GlobalType> globals,
            List<ValueType> elementTypes, int dataCount, Set<Integer> declaredFunctions,
            int importedGlobalCount) {
        this.types = types;
        this.functions = functions;
        this.tables = tables;
        this.memories = memories;
        this.globals = globals;
        this.elementTypes = elementTypes;
        this.dataCount = dataCount;
        this.declaredFunctions = declaredFunctions;
        this.importedGlobalCount = importedGlobalCount;
    }

    /**
     * Builds the context of a decoded module and checks that import type
     * indices exist.
     * 해석한 모듈의 문맥을 만들고 가져오기의 타입 인덱스가 존재하는지 확인한다.
     *
     * @param module decoded module / 해석한 모듈
     * @return validation context / 검증 문맥
     */
    public static ValidationContext forModule(WasmModule module) {
        List<FunctionType> types = module.getTypes();
        List<FunctionType> functions = new ArrayList<FunctionType>();
        List<TableType> tables = new ArrayList<TableType>();
        List<MemoryType> memories = new ArrayList<MemoryType>();
        List<GlobalType> globals = new ArrayList<GlobalType>();
        // 가져오기를 종류별 색인 공간에 더한다.
        for (int index = 0; index < module.getImports().size(); index++) {
            Import entry = module.getImports().get(index);
            if (entry.getKind() == Import.FUNCTION) {
                functions.add(resolveType(types, entry.getTypeIndex()));
            } else if (entry.getKind() == Import.TABLE) {
                tables.add(entry.getTableType());
            } else if (entry.getKind() == Import.MEMORY) {
                memories.add(entry.getMemoryType());
            } else {
                globals.add(entry.getGlobalType());
            }
        }
        int[] definedFunctions = module.getFunctions();
        // 정의한 함수의 타입을 색인 공간에 더한다.
        for (int index = 0; index < definedFunctions.length; index++) {
            functions.add(resolveType(types, definedFunctions[index]));
        }
        tables.addAll(module.getTables());
        memories.addAll(module.getMemories());
        // 정의한 전역의 타입을 더한다.
        for (int index = 0; index < module.getGlobals().size(); index++) {
            globals.add(module.getGlobals().get(index).getType());
        }
        Set<Integer> declared = new HashSet<Integer>();
        collectDeclared(module, declared);
        int importedGlobalCount = 0;
        // 가져온 전역의 수를 센다.
        for (int index = 0; index < module.getImports().size(); index++) {
            if (module.getImports().get(index).getKind() == Import.GLOBAL) {
                importedGlobalCount++;
            }
        }
        List<ValueType> elementTypes = new ArrayList<ValueType>();
        // 요소 세그먼트의 타입을 모은다.
        for (int index = 0; index < module.getElements().size(); index++) {
            elementTypes.add(module.getElements().get(index).getElementType());
        }
        return new ValidationContext(types, functions, tables, memories, globals,
                elementTypes, module.getData().size(), declared, importedGlobalCount);
    }

    /**
     * Resolves one type index or fails validation.
     * 타입 인덱스 하나를 찾거나 검증 실패로 끝낸다.
     *
     * @param types type list / 타입 목록
     * @param index type index / 타입 인덱스
     * @return function type / 함수 타입
     */
    private static FunctionType resolveType(List<FunctionType> types, int index) {
        if (index < 0 || index >= types.size()) {
            throw new WasmValidationException("Unknown type index " + (index & 0xffffffffL)
                    + " (have " + types.size() + " types)");
        }
        return types.get(index);
    }

    /**
     * Collects the function indices that may be used by ref.func: element
     * segments, global initializers, data offsets and function exports.
     * ref.func 에 쓸 수 있는 함수 인덱스를 모은다: 요소 세그먼트, 전역 초기화 식,
     * 데이터 오프셋, 함수 내보내기.
     *
     * @param module decoded module / 해석한 모듈
     * @param declared destination set / 대상 집합
     */
    private static void collectDeclared(WasmModule module, Set<Integer> declared) {
        // 전역 초기식의 ref.func 을 모은다.
        for (int index = 0; index < module.getGlobals().size(); index++) {
            Global global = module.getGlobals().get(index);
            collectRefFunc(global.getInit(), declared);
        }
        // 요소 세그먼트가 선언한 함수를 모은다.
        for (int index = 0; index < module.getElements().size(); index++) {
            ElementSegment segment = module.getElements().get(index);
            if (segment.getOffset() != null) {
                collectRefFunc(segment.getOffset(), declared);
            }
            if (segment.getFunctionIndices() != null) {
                int[] functionIndices = segment.getFunctionIndices();
                // 함수 인덱스 목록을 선언에 더한다.
                for (int item = 0; item < functionIndices.length; item++) {
                    declared.add(Integer.valueOf(functionIndices[item]));
                }
            }
            if (segment.getExpressions() != null) {
                // 요소 상수식의 ref.func 을 모은다.
                for (int item = 0; item < segment.getExpressions().size(); item++) {
                    collectRefFunc(Arrays.asList(segment.getExpressions().get(item)), declared);
                }
            }
        }
        // 데이터 세그먼트의 오프셋 식을 확인한다.
        for (int index = 0; index < module.getData().size(); index++) {
            DataSegment segment = module.getData().get(index);
            if (segment.getOffset() != null) {
                collectRefFunc(segment.getOffset(), declared);
            }
        }
        // 내보낸 함수를 선언에 더한다.
        for (int index = 0; index < module.getExports().size(); index++) {
            Export export = module.getExports().get(index);
            if (export.getKind() == Export.FUNCTION) {
                declared.add(Integer.valueOf(export.getIndex()));
            }
        }
    }

    /**
     * Adds every ref.func operand of an instruction list.
     * 명령 목록의 모든 ref.func 피연산자를 추가한다.
     *
     * @param instructions instruction list / 명령 목록
     * @param declared destination set / 대상 집합
     */
    private static void collectRefFunc(List<Instruction> instructions, Set<Integer> declared) {
        // 명령 목록에서 ref.func 을 찾는다.
        for (int index = 0; index < instructions.size(); index++) {
            Instruction instruction = instructions.get(index);
            if (instruction.getOpcode() == Instruction.REF_FUNC) {
                declared.add(Integer.valueOf((int) instruction.getA()));
            }
        }
    }

    /**
     * Returns the module function types.
     * 모듈 함수 타입을 반환한다.
     *
     * @return read-only types / 읽기 전용 타입
     */
    public List<FunctionType> getTypes() {
        return types;
    }

    /**
     * Returns all function types in index order.
     * 인덱스 순서의 모든 함수 타입을 반환한다.
     *
     * @return read-only functions / 읽기 전용 함수
     */
    public List<FunctionType> getFunctions() {
        return functions;
    }

    /**
     * Returns all table types in index order.
     * 인덱스 순서의 모든 테이블 타입을 반환한다.
     *
     * @return read-only tables / 읽기 전용 테이블
     */
    public List<TableType> getTables() {
        return tables;
    }

    /**
     * Returns all memory types in index order.
     * 인덱스 순서의 모든 메모리 타입을 반환한다.
     *
     * @return read-only memories / 읽기 전용 메모리
     */
    public List<MemoryType> getMemories() {
        return memories;
    }

    /**
     * Returns all global types in index order.
     * 인덱스 순서의 모든 전역 타입을 반환한다.
     *
     * @return read-only globals / 읽기 전용 전역
     */
    public List<GlobalType> getGlobals() {
        return globals;
    }

    /**
     * Returns the number of element segments.
     * 요소 세그먼트 수를 반환한다.
     *
     * @return element count / 요소 수
     */
    public int getElementCount() {
        return elementTypes.size();
    }

    /**
     * Returns the element type of one segment.
     * 한 세그먼트의 원소 타입을 반환한다.
     *
     * @param index segment index / 세그먼트 인덱스
     * @return element reference type / 원소 참조 타입
     */
    public ValueType getElementType(int index) {
        return elementTypes.get(index);
    }

    /**
     * Returns the number of data segments.
     * 데이터 세그먼트 수를 반환한다.
     *
     * @return data count / 데이터 수
     */
    public int getDataCount() {
        return dataCount;
    }

    /**
     * Returns the number of imported globals.
     * 가져온 전역 수를 반환한다.
     *
     * @return imported global count / 가져온 전역 수
     */
    public int getImportedGlobalCount() {
        return importedGlobalCount;
    }

    /**
     * Tells whether a function index is declared for ref.func.
     * 함수 인덱스가 ref.func 를 위해 선언되었는지 알려 준다.
     *
     * @param functionIndex function index / 함수 인덱스
     * @return true when declared / 선언되었으면 true
     */
    public boolean isDeclared(int functionIndex) {
        return declaredFunctions.contains(Integer.valueOf(functionIndex));
    }
}
