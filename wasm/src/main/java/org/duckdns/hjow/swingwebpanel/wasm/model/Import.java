package org.duckdns.hjow.swingwebpanel.wasm.model;

/**
 * One import entry (Core §2.5.3): a module name, a field name and a descriptor
 * for a function, table, memory or global. The function descriptor keeps the
 * type index; the other descriptors keep their decoded type.
 * <p>
 * 가져오기 항목 하나(Core §2.5.3)이다. 모듈 이름, 필드 이름, 그리고 함수·테이블·
 * 메모리·전역 중 하나의 설명자를 담는다. 함수 설명자는 타입 인덱스를 보관하고
 * 나머지는 해석한 타입을 보관한다.
 */
public final class Import {
    /** Function import kind byte. / 함수 가져오기 종류 바이트. */
    public static final int FUNCTION = 0;

    /** Table import kind byte. / 테이블 가져오기 종류 바이트. */
    public static final int TABLE = 1;

    /** Memory import kind byte. / 메모리 가져오기 종류 바이트. */
    public static final int MEMORY = 2;

    /** Global import kind byte. / 전역 가져오기 종류 바이트. */
    public static final int GLOBAL = 3;

    /** Importing module name. / 가져오는 모듈 이름. */
    private final String module;

    /** Imported field name. / 가져오는 필드 이름. */
    private final String name;

    /** One of the four kind constants. / 네 종류 상수 중 하나. */
    private final int kind;

    /** Function type index for function imports, else -1. / 함수 가져오기의 타입 인덱스, 아니면 -1. */
    private final int typeIndex;

    /** Table type for table imports, else null. / 테이블 가져오기의 타입, 아니면 null. */
    private final TableType tableType;

    /** Memory type for memory imports, else null. / 메모리 가져오기의 타입, 아니면 null. */
    private final MemoryType memoryType;

    /** Global type for global imports, else null. / 전역 가져오기의 타입, 아니면 null. */
    private final GlobalType globalType;

    /**
     * Creates a function import.
     * 함수 가져오기를 만든다.
     *
     * @param module module name / 모듈 이름
     * @param name field name / 필드 이름
     * @param typeIndex function type index / 함수 타입 인덱스
     * @return import entry / 가져오기 항목
     */
    public static Import function(String module, String name, int typeIndex) {
        return new Import(module, name, FUNCTION, typeIndex, null, null, null);
    }

    /**
     * Creates a table import.
     * 테이블 가져오기를 만든다.
     *
     * @param module module name / 모듈 이름
     * @param name field name / 필드 이름
     * @param type table type / 테이블 타입
     * @return import entry / 가져오기 항목
     */
    public static Import table(String module, String name, TableType type) {
        return new Import(module, name, TABLE, -1, type, null, null);
    }

    /**
     * Creates a memory import.
     * 메모리 가져오기를 만든다.
     *
     * @param module module name / 모듈 이름
     * @param name field name / 필드 이름
     * @param type memory type / 메모리 타입
     * @return import entry / 가져오기 항목
     */
    public static Import memory(String module, String name, MemoryType type) {
        return new Import(module, name, MEMORY, -1, null, type, null);
    }

    /**
     * Creates a global import.
     * 전역 가져오기를 만든다.
     *
     * @param module module name / 모듈 이름
     * @param name field name / 필드 이름
     * @param type global type / 전역 타입
     * @return import entry / 가져오기 항목
     */
    public static Import global(String module, String name, GlobalType type) {
        return new Import(module, name, GLOBAL, -1, null, null, type);
    }

    /**
     * Creates an import entry.
     * 가져오기 항목을 만든다.
     *
     * @param module module name / 모듈 이름
     * @param name field name / 필드 이름
     * @param kind import kind / 가져오기 종류
     * @param typeIndex function type index or -1 / 함수 타입 인덱스 또는 -1
     * @param tableType table type or null / 테이블 타입 또는 null
     * @param memoryType memory type or null / 메모리 타입 또는 null
     * @param globalType global type or null / 전역 타입 또는 null
     */
    private Import(String module, String name, int kind, int typeIndex,
            TableType tableType, MemoryType memoryType, GlobalType globalType) {
        this.module = module;
        this.name = name;
        this.kind = kind;
        this.typeIndex = typeIndex;
        this.tableType = tableType;
        this.memoryType = memoryType;
        this.globalType = globalType;
    }

    /**
     * Returns the module name.
     * 모듈 이름을 반환한다.
     *
     * @return module name / 모듈 이름
     */
    public String getModule() {
        return module;
    }

    /**
     * Returns the field name.
     * 필드 이름을 반환한다.
     *
     * @return field name / 필드 이름
     */
    public String getName() {
        return name;
    }

    /**
     * Returns the import kind.
     * 가져오기 종류를 반환한다.
     *
     * @return one of the kind constants / 종류 상수 중 하나
     */
    public int getKind() {
        return kind;
    }

    /**
     * Returns the function type index for function imports.
     * 함수 가져오기의 타입 인덱스를 반환한다.
     *
     * @return type index or -1 / 타입 인덱스 또는 -1
     */
    public int getTypeIndex() {
        return typeIndex;
    }

    /**
     * Returns the table type for table imports.
     * 테이블 가져오기의 타입을 반환한다.
     *
     * @return table type or null / 테이블 타입 또는 null
     */
    public TableType getTableType() {
        return tableType;
    }

    /**
     * Returns the memory type for memory imports.
     * 메모리 가져오기의 타입을 반환한다.
     *
     * @return memory type or null / 메모리 타입 또는 null
     */
    public MemoryType getMemoryType() {
        return memoryType;
    }

    /**
     * Returns the global type for global imports.
     * 전역 가져오기의 타입을 반환한다.
     *
     * @return global type or null / 전역 타입 또는 null
     */
    public GlobalType getGlobalType() {
        return globalType;
    }
}
