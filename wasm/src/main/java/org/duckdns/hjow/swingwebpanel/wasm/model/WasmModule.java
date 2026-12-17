package org.duckdns.hjow.swingwebpanel.wasm.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Fully decoded WebAssembly module (Core §2.5): types, imports, defined
 * functions, tables, memories, globals, exports, start function, element and
 * data segments, data count and custom sections. This is the binary view before
 * validation; it carries no checked indices or type relationships.
 * <p>
 * 완전히 해석한 WebAssembly 모듈(Core §2.5)이다. 타입, 가져오기, 정의 함수,
 * 테이블, 메모리, 전역, 내보내기, 시작 함수, 요소·데이터 세그먼트, 데이터 개수,
 * 사용자 정의 섹션을 담는다. 검증 전의 바이너리 관점이며 확인된 인덱스나 타입 관계는
 * 담지 않는다.
 */
public final class WasmModule {
    /** Function types. / 함수 타입. */
    private final List<FunctionType> types;

    /** Imports in declaration order. / 선언 순서의 가져오기. */
    private final List<Import> imports;

    /** Type indices of defined functions. / 정의된 함수의 타입 인덱스. */
    private final int[] functions;

    /** Defined tables. / 정의된 테이블. */
    private final List<TableType> tables;

    /** Defined memories. / 정의된 메모리. */
    private final List<MemoryType> memories;

    /** Defined globals. / 정의된 전역. */
    private final List<Global> globals;

    /** Exports in declaration order. / 선언 순서의 내보내기. */
    private final List<Export> exports;

    /** Start function index, or -1. / 시작 함수 인덱스, 없으면 -1. */
    private final int start;

    /** Element segments. / 요소 세그먼트. */
    private final List<ElementSegment> elements;

    /** Function bodies matching {@link #functions}. / {@link #functions} 와 대응하는 함수 몸체. */
    private final List<FunctionBody> codes;

    /** Data segments. / 데이터 세그먼트. */
    private final List<DataSegment> data;

    /** Declared data count, or -1 when the section is absent. / 선언된 데이터 개수, 섹션이 없으면 -1. */
    private final int dataCount;

    /** Custom sections in file order. / 파일 순서의 사용자 정의 섹션. */
    private final List<CustomSection> customSections;

    /**
     * Creates a decoded module.
     * 해석한 모듈을 만든다.
     *
     * @param types function types / 함수 타입
     * @param imports imports / 가져오기
     * @param functions defined function type indices / 정의 함수 타입 인덱스
     * @param tables defined tables / 정의 테이블
     * @param memories defined memories / 정의 메모리
     * @param globals defined globals / 정의 전역
     * @param exports exports / 내보내기
     * @param start start function index or -1 / 시작 함수 인덱스 또는 -1
     * @param elements element segments / 요소 세그먼트
     * @param codes function bodies / 함수 몸체
     * @param data data segments / 데이터 세그먼트
     * @param dataCount data count or -1 / 데이터 개수 또는 -1
     * @param customSections custom sections / 사용자 정의 섹션
     */
    public WasmModule(List<FunctionType> types, List<Import> imports, int[] functions,
            List<TableType> tables, List<MemoryType> memories, List<Global> globals,
            List<Export> exports, int start, List<ElementSegment> elements,
            List<FunctionBody> codes, List<DataSegment> data, int dataCount,
            List<CustomSection> customSections) {
        this.types = copy(types);
        this.imports = copy(imports);
        this.functions = functions.clone();
        this.tables = copy(tables);
        this.memories = copy(memories);
        this.globals = copy(globals);
        this.exports = copy(exports);
        this.start = start;
        this.elements = copy(elements);
        this.codes = copy(codes);
        this.data = copy(data);
        this.dataCount = dataCount;
        this.customSections = copy(customSections);
    }

    /**
     * Copies a list into an unmodifiable list.
     * 목록을 복사해 읽기 전용 목록으로 만든다.
     *
     * @param source source list / 원본 목록
     * @return unmodifiable copy / 읽기 전용 복사본
     */
    private static <T> List<T> copy(List<T> source) {
        return Collections.unmodifiableList(new ArrayList<T>(source));
    }

    /**
     * Returns the function types.
     * 함수 타입을 반환한다.
     *
     * @return read-only types / 읽기 전용 타입
     */
    public List<FunctionType> getTypes() {
        return types;
    }

    /**
     * Returns the imports.
     * 가져오기를 반환한다.
     *
     * @return read-only imports / 읽기 전용 가져오기
     */
    public List<Import> getImports() {
        return imports;
    }

    /**
     * Returns the defined function type indices.
     * 정의 함수의 타입 인덱스를 반환한다.
     *
     * @return copied type indices / 복사한 타입 인덱스
     */
    public int[] getFunctions() {
        return functions.clone();
    }

    /**
     * Returns the defined tables.
     * 정의 테이블을 반환한다.
     *
     * @return read-only tables / 읽기 전용 테이블
     */
    public List<TableType> getTables() {
        return tables;
    }

    /**
     * Returns the defined memories.
     * 정의 메모리를 반환한다.
     *
     * @return read-only memories / 읽기 전용 메모리
     */
    public List<MemoryType> getMemories() {
        return memories;
    }

    /**
     * Returns the defined globals.
     * 정의 전역을 반환한다.
     *
     * @return read-only globals / 읽기 전용 전역
     */
    public List<Global> getGlobals() {
        return globals;
    }

    /**
     * Returns the exports.
     * 내보내기를 반환한다.
     *
     * @return read-only exports / 읽기 전용 내보내기
     */
    public List<Export> getExports() {
        return exports;
    }

    /**
     * Returns the start function index.
     * 시작 함수 인덱스를 반환한다.
     *
     * @return index or -1 / 인덱스 또는 -1
     */
    public int getStart() {
        return start;
    }

    /**
     * Returns the element segments.
     * 요소 세그먼트를 반환한다.
     *
     * @return read-only segments / 읽기 전용 세그먼트
     */
    public List<ElementSegment> getElements() {
        return elements;
    }

    /**
     * Returns the function bodies.
     * 함수 몸체를 반환한다.
     *
     * @return read-only bodies / 읽기 전용 몸체
     */
    public List<FunctionBody> getCodes() {
        return codes;
    }

    /**
     * Returns the data segments.
     * 데이터 세그먼트를 반환한다.
     *
     * @return read-only segments / 읽기 전용 세그먼트
     */
    public List<DataSegment> getData() {
        return data;
    }

    /**
     * Returns the declared data count.
     * 선언된 데이터 개수를 반환한다.
     *
     * @return count or -1 / 개수 또는 -1
     */
    public int getDataCount() {
        return dataCount;
    }

    /**
     * Returns the custom sections.
     * 사용자 정의 섹션을 반환한다.
     *
     * @return read-only sections / 읽기 전용 섹션
     */
    public List<CustomSection> getCustomSections() {
        return customSections;
    }
}
