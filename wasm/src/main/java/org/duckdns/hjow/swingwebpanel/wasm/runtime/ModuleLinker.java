package org.duckdns.hjow.swingwebpanel.wasm.runtime;

import java.util.HashMap;
import java.util.Map;

/**
 * Host-provided imports for instantiation (Core §4.5.2), keyed by module and
 * field name. Each kind is stored separately so a name can only resolve to the
 * kind the module asks for.
 * <p>
 * 인스턴스화를 위한 호스트 제공 가져오기(Core §4.5.2)이다. 모듈 이름과 필드 이름으로
 * 구분한다. 종류별로 따로 저장하므로 한 이름이 모듈이 요청한 종류로만 해석된다.
 */
public final class ModuleLinker {
    /** Imported functions. / 가져온 함수. */
    private final Map<String, FunctionInstance> functions = new HashMap<String, FunctionInstance>();

    /** Imported tables. / 가져온 테이블. */
    private final Map<String, TableInstance> tables = new HashMap<String, TableInstance>();

    /** Imported memories. / 가져온 메모리. */
    private final Map<String, LinearMemory> memories = new HashMap<String, LinearMemory>();

    /** Imported globals. / 가져온 전역. */
    private final Map<String, GlobalInstance> globals = new HashMap<String, GlobalInstance>();

    /** Externals by import position, used when the embedder reads each import separately. / import 위치별 외부 값. 임베더가 import 를 하나씩 읽을 때 쓴다. */
    private final Map<Integer, Object> positions = new HashMap<Integer, Object>();

    /**
     * Registers the external value of one import position. Positional values take precedence over names, so two
     * imports with the same module and field names keep their own values.
     * import 위치 하나의 외부 값을 등록한다. 위치 값이 이름보다 우선하므로 모듈·필드 이름이 같은 두 import 도
     * 각자의 값을 유지한다.
     *
     * @param index import position / import 위치
     * @param external function, table, memory or global instance / 함수·테이블·메모리·전역 인스턴스
     * @return this linker / 이 연결기
     */
    public ModuleLinker addAt(int index, Object external) {
        positions.put(Integer.valueOf(index), external);
        return this;
    }

    /** Returns the positional external of an import. / import 의 위치 외부 값을 반환한다.
     * @param index import position / import 위치
     * @return value or null / 값 또는 null */
    public Object at(int index) {
        return positions.get(Integer.valueOf(index));
    }

    /**
     * Registers a function import.
     * 함수 가져오기를 등록한다.
     *
     * @param module module name / 모듈 이름
     * @param name field name / 필드 이름
     * @param function function instance / 함수 인스턴스
     * @return this linker / 이 연결기
     */
    public ModuleLinker addFunction(String module, String name, FunctionInstance function) {
        functions.put(key(module, name), function);
        return this;
    }

    /**
     * Registers a table import.
     * 테이블 가져오기를 등록한다.
     *
     * @param module module name / 모듈 이름
     * @param name field name / 필드 이름
     * @param table table instance / 테이블 인스턴스
     * @return this linker / 이 연결기
     */
    public ModuleLinker addTable(String module, String name, TableInstance table) {
        tables.put(key(module, name), table);
        return this;
    }

    /**
     * Registers a memory import.
     * 메모리 가져오기를 등록한다.
     *
     * @param module module name / 모듈 이름
     * @param name field name / 필드 이름
     * @param memory memory instance / 메모리 인스턴스
     * @return this linker / 이 연결기
     */
    public ModuleLinker addMemory(String module, String name, LinearMemory memory) {
        memories.put(key(module, name), memory);
        return this;
    }

    /**
     * Registers a global import.
     * 전역 가져오기를 등록한다.
     *
     * @param module module name / 모듈 이름
     * @param name field name / 필드 이름
     * @param global global instance / 전역 인스턴스
     * @return this linker / 이 연결기
     */
    public ModuleLinker addGlobal(String module, String name, GlobalInstance global) {
        globals.put(key(module, name), global);
        return this;
    }

    /**
     * Finds an imported function.
     * 가져온 함수를 찾는다.
     *
     * @param module module name / 모듈 이름
     * @param name field name / 필드 이름
     * @return function or null / 함수 또는 null
     */
    public FunctionInstance function(String module, String name) {
        return functions.get(key(module, name));
    }

    /**
     * Finds an imported table.
     * 가져온 테이블을 찾는다.
     *
     * @param module module name / 모듈 이름
     * @param name field name / 필드 이름
     * @return table or null / 테이블 또는 null
     */
    public TableInstance table(String module, String name) {
        return tables.get(key(module, name));
    }

    /**
     * Finds an imported memory.
     * 가져온 메모리를 찾는다.
     *
     * @param module module name / 모듈 이름
     * @param name field name / 필드 이름
     * @return memory or null / 메모리 또는 null
     */
    public LinearMemory memory(String module, String name) {
        return memories.get(key(module, name));
    }

    /**
     * Finds an imported global.
     * 가져온 전역을 찾는다.
     *
     * @param module module name / 모듈 이름
     * @param name field name / 필드 이름
     * @return global or null / 전역 또는 null
     */
    public GlobalInstance global(String module, String name) {
        return globals.get(key(module, name));
    }

    /**
     * Builds the lookup key of a module and field name.
     * 모듈 이름과 필드 이름의 조회 키를 만든다.
     *
     * @param module module name / 모듈 이름
     * @param name field name / 필드 이름
     * @return key / 키
     */
    private static String key(String module, String name) {
        return module + '\u0000' + name;
    }
}
