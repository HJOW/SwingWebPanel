package org.duckdns.hjow.swingwebpanel.wasm.runtime;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;

/**
 * Runtime module instance (Core §4.5.5): the store addresses of its functions,
 * tables, memories and globals plus its export map. Addresses are resolved
 * through the owning store, so instances never share resources by accident.
 * Instances are filled during instantiation, which creates the cyclic link
 * between a module and the functions that belong to it.
 * <p>
 * 실행 중 모듈 인스턴스(Core §4.5.5)이다. 함수·테이블·메모리·전역의 저장소 주소와
 * 내보내기 표를 가진다. 주소는 소유 저장소를 통해 해석되므로 인스턴스가 실수로
 * 자원을 공유하지 않는다. 인스턴스화 중에 채워지며, 모듈과 소속 함수의 순환 연결을
 * 그 과정에서 만든다.
 */
public final class ModuleInstance {
    /** Owning store. / 소유 저장소. */
    private final Store store;

    /** Function types of the module, used to resolve block types. / 블록 타입 해석에 쓰는 모듈의 함수 타입. */
    private final List<FunctionType> types;

    /** Function addresses. / 함수 주소. */
    private final List<Integer> functionAddresses = new ArrayList<Integer>();

    /** Table addresses. / 테이블 주소. */
    private final List<Integer> tableAddresses = new ArrayList<Integer>();

    /** Memory addresses. / 메모리 주소. */
    private final List<Integer> memoryAddresses = new ArrayList<Integer>();

    /** Global addresses. / 전역 주소. */
    private final List<Integer> globalAddresses = new ArrayList<Integer>();

    /** Data segment addresses. / 데이터 세그먼트 주소. */
    private final List<Integer> dataAddresses = new ArrayList<Integer>();

    /** Element segment addresses. / 요소 세그먼트 주소. */
    private final List<Integer> elementAddresses = new ArrayList<Integer>();

    /** Export name to external instance. / 내보내기 이름에서 외부 인스턴스. */
    private final Map<String, ExportInstance> exports = new HashMap<String, ExportInstance>();

    /**
     * Creates an empty module instance for the given types.
     * 주어진 타입으로 빈 모듈 인스턴스를 만든다.
     *
     * @param store owning store / 소유 저장소
     * @param types function types / 함수 타입
     */
    public ModuleInstance(Store store, List<FunctionType> types) {
        if (store == null || types == null) {
            throw new IllegalArgumentException("Store or types are null");
        }
        this.store = store;
        this.types = new ArrayList<FunctionType>(types);
    }

    /**
     * Returns the owning store.
     * 소유 저장소를 반환한다.
     *
     * @return store / 저장소
     */
    public Store getStore() {
        return store;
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
     * Adds a function address and returns its index.
     * 함수 주소를 추가하고 인덱스를 반환한다.
     *
     * @param address store address / 저장소 주소
     * @return function index / 함수 인덱스
     */
    public int addFunction(int address) {
        functionAddresses.add(Integer.valueOf(address));
        return functionAddresses.size() - 1;
    }

    /** Returns the number of functions allocated so far. / 지금까지 할당한 함수 수를 반환한다.
     * @return function count / 함수 수 */
    public int getFunctionCount() {
        return functionAddresses.size();
    }

    /**
     * Adds a table address and returns its index.
     * 테이블 주소를 추가하고 인덱스를 반환한다.
     *
     * @param address store address / 저장소 주소
     * @return table index / 테이블 인덱스
     */
    public int addTable(int address) {
        tableAddresses.add(Integer.valueOf(address));
        return tableAddresses.size() - 1;
    }

    /**
     * Adds a memory address and returns its index.
     * 메모리 주소를 추가하고 인덱스를 반환한다.
     *
     * @param address store address / 저장소 주소
     * @return memory index / 메모리 인덱스
     */
    public int addMemory(int address) {
        memoryAddresses.add(Integer.valueOf(address));
        return memoryAddresses.size() - 1;
    }

    /**
     * Adds a global address and returns its index.
     * 전역 주소를 추가하고 인덱스를 반환한다.
     *
     * @param address store address / 저장소 주소
     * @return global index / 전역 인덱스
     */
    public int addGlobal(int address) {
        globalAddresses.add(Integer.valueOf(address));
        return globalAddresses.size() - 1;
    }

    /**
     * Adds a data segment address and returns its index.
     * 데이터 세그먼트 주소를 추가하고 인덱스를 반환한다.
     *
     * @param address store address / 저장소 주소
     * @return data index / 데이터 인덱스
     */
    public int addData(int address) {
        dataAddresses.add(Integer.valueOf(address));
        return dataAddresses.size() - 1;
    }

    /**
     * Adds an element segment address and returns its index.
     * 요소 세그먼트 주소를 추가하고 인덱스를 반환한다.
     *
     * @param address store address / 저장소 주소
     * @return element index / 요소 인덱스
     */
    public int addElement(int address) {
        elementAddresses.add(Integer.valueOf(address));
        return elementAddresses.size() - 1;
    }

    /**
     * Registers an export.
     * 내보내기를 등록한다.
     *
     * @param name export name / 내보내기 이름
     * @param export export instance / 내보내기 인스턴스
     */
    public void addExport(String name, ExportInstance export) {
        exports.put(name, export);
    }

    /**
     * Returns the store address of a function.
     * 함수 하나의 저장소 주소를 반환한다.
     *
     * @param index function index / 함수 인덱스
     * @return store address / 저장소 주소
     */
    public int getFunctionAddress(int index) {
        return functionAddresses.get(index).intValue();
    }

    /**
     * Returns the store address of a table.
     * 테이블 하나의 저장소 주소를 반환한다.
     *
     * @param index table index / 테이블 인덱스
     * @return store address / 저장소 주소
     */
    public int getTableAddress(int index) {
        return tableAddresses.get(index).intValue();
    }

    /**
     * Returns the store address of a memory.
     * 메모리 하나의 저장소 주소를 반환한다.
     *
     * @param index memory index / 메모리 인덱스
     * @return store address / 저장소 주소
     */
    public int getMemoryAddress(int index) {
        return memoryAddresses.get(index).intValue();
    }

    /**
     * Returns the store address of a global.
     * 전역 하나의 저장소 주소를 반환한다.
     *
     * @param index global index / 전역 인덱스
     * @return store address / 저장소 주소
     */
    public int getGlobalAddress(int index) {
        return globalAddresses.get(index).intValue();
    }

    /**
     * Returns a function by index.
     * 인덱스로 함수를 반환한다.
     *
     * @param index function index / 함수 인덱스
     * @return function instance / 함수 인스턴스
     */
    public FunctionInstance function(int index) {
        if (index < 0 || index >= functionAddresses.size()) {
            throw new WasmTrapException("Unknown function " + index);
        }
        return (FunctionInstance) store.resolve(functionAddresses.get(index).intValue());
    }

    /**
     * Returns a global by index.
     * 인덱스로 전역을 반환한다.
     *
     * @param index global index / 전역 인덱스
     * @return global instance / 전역 인스턴스
     */
    public GlobalInstance global(int index) {
        if (index < 0 || index >= globalAddresses.size()) {
            throw new WasmTrapException("Unknown global " + index);
        }
        return (GlobalInstance) store.resolve(globalAddresses.get(index).intValue());
    }

    /**
     * Returns a memory by index.
     * 인덱스로 메모리를 반환한다.
     *
     * @param index memory index / 메모리 인덱스
     * @return memory instance / 메모리 인스턴스
     */
    public LinearMemory memory(int index) {
        if (index < 0 || index >= memoryAddresses.size()) {
            throw new WasmTrapException("Unknown memory " + index);
        }
        return (LinearMemory) store.resolve(memoryAddresses.get(index).intValue());
    }

    /**
     * Returns a data segment by index.
     * 인덱스로 데이터 세그먼트를 반환한다.
     *
     * @param index data index / 데이터 인덱스
     * @return data instance / 데이터 인스턴스
     */
    public DataInstance data(int index) {
        if (index < 0 || index >= dataAddresses.size()) {
            throw new WasmTrapException("Unknown data segment " + index);
        }
        return (DataInstance) store.resolve(dataAddresses.get(index).intValue());
    }

    /**
     * Returns an element segment by index.
     * 인덱스로 요소 세그먼트를 반환한다.
     *
     * @param index element index / 요소 인덱스
     * @return element instance / 요소 인스턴스
     */
    public ElementInstance element(int index) {
        if (index < 0 || index >= elementAddresses.size()) {
            throw new WasmTrapException("Unknown element segment " + index);
        }
        return (ElementInstance) store.resolve(elementAddresses.get(index).intValue());
    }

    /**
     * Returns a table by index.
     * 인덱스로 테이블을 반환한다.
     *
     * @param index table index / 테이블 인덱스
     * @return table instance / 테이블 인스턴스
     */
    public TableInstance table(int index) {
        if (index < 0 || index >= tableAddresses.size()) {
            throw new WasmTrapException("Unknown table " + index);
        }
        return (TableInstance) store.resolve(tableAddresses.get(index).intValue());
    }

    /**
     * Returns one export by name.
     * 이름으로 내보내기 하나를 반환한다.
     *
     * @param name export name / 내보내기 이름
     * @return export instance or null / 내보내기 인스턴스 또는 null
     */
    public ExportInstance getExport(String name) {
        return exports.get(name);
    }

    /**
     * One exported external value: its kind and store address.
     * 내보낸 외부 값 하나: 종류와 저장소 주소.
     */
    public static final class ExportInstance {
        /** Export kind for a function. / 함수 내보내기 종류. */
        public static final int FUNCTION = 0;

        /** Export kind for a table. / 테이블 내보내기 종류. */
        public static final int TABLE = 1;

        /** Export kind for a memory. / 메모리 내보내기 종류. */
        public static final int MEMORY = 2;

        /** Export kind for a global. / 전역 내보내기 종류. */
        public static final int GLOBAL = 3;

        /** External kind. / 외부 종류. */
        private final int kind;

        /** Store address. / 저장소 주소. */
        private final int address;

        /**
         * Creates an exported value.
         * 내보낸 값을 만든다.
         *
         * @param kind external kind / 외부 종류
         * @param address store address / 저장소 주소
         */
        public ExportInstance(int kind, int address) {
            this.kind = kind;
            this.address = address;
        }

        /**
         * Returns the external kind.
         * 외부 종류를 반환한다.
         *
         * @return kind constant / 종류 상수
         */
        public int getKind() {
            return kind;
        }

        /**
         * Returns the store address.
         * 저장소 주소를 반환한다.
         *
         * @return address / 주소
         */
        public int getAddress() {
            return address;
        }
    }
}
