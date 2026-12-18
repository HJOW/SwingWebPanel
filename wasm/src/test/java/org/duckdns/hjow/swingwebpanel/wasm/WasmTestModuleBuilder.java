package org.duckdns.hjow.swingwebpanel.wasm;

import java.util.ArrayList;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.wasm.model.CustomSection;
import org.duckdns.hjow.swingwebpanel.wasm.model.DataSegment;
import org.duckdns.hjow.swingwebpanel.wasm.model.ElementSegment;
import org.duckdns.hjow.swingwebpanel.wasm.model.Export;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionBody;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Global;
import org.duckdns.hjow.swingwebpanel.wasm.model.Import;
import org.duckdns.hjow.swingwebpanel.wasm.model.MemoryType;
import org.duckdns.hjow.swingwebpanel.wasm.model.TableType;
import org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule;

/**
 * Test-only mutable builder for {@link WasmModule} instances so validation
 * tests can vary one part without encoding complete binaries.
 * 검증 시험이 완전한 바이너리를 인코딩하지 않고 한 부분만 바꿀 수 있도록 하는
 * 시험 전용 {@link WasmModule} 가변 작성기이다.
 */
public final class WasmTestModuleBuilder {
    /** Function types. / 함수 타입. */
    private List<FunctionType> types = new ArrayList<FunctionType>();

    /** Import entries. / 가져오기 항목. */
    private List<Import> imports = new ArrayList<Import>();

    /** Defined function type indices. / 정의 함수 타입 인덱스. */
    private int[] functions = new int[0];

    /** Defined tables. / 정의 테이블. */
    private List<TableType> tables = new ArrayList<TableType>();

    /** Defined memories. / 정의 메모리. */
    private List<MemoryType> memories = new ArrayList<MemoryType>();

    /** Defined globals. / 정의 전역. */
    private List<Global> globals = new ArrayList<Global>();

    /** Export entries. / 내보내기 항목. */
    private List<Export> exports = new ArrayList<Export>();

    /** Start index. / 시작 인덱스. */
    private int start = -1;

    /** Element segments. / 요소 세그먼트. */
    private List<ElementSegment> elements = new ArrayList<ElementSegment>();

    /** Function bodies. / 함수 몸체. */
    private List<FunctionBody> codes = new ArrayList<FunctionBody>();

    /** Data segments. / 데이터 세그먼트. */
    private List<DataSegment> data = new ArrayList<DataSegment>();

    /** Data count. / 데이터 개수. */
    private int dataCount = -1;

    /** Custom sections. / 사용자 정의 섹션. */
    private List<CustomSection> customSections = new ArrayList<CustomSection>();

    /**
     * Sets the function types.
     * 함수 타입을 지정한다.
     *
     * @param types function types / 함수 타입
     * @return this builder / 이 작성기
     */
    public WasmTestModuleBuilder types(List<FunctionType> types) {
        this.types = types;
        return this;
    }

    /**
     * Sets the imports.
     * 가져오기를 지정한다.
     *
     * @param imports imports / 가져오기
     * @return this builder / 이 작성기
     */
    public WasmTestModuleBuilder imports(List<Import> imports) {
        this.imports = imports;
        return this;
    }

    /**
     * Sets the defined function type indices.
     * 정의 함수 타입 인덱스를 지정한다.
     *
     * @param functions type indices / 타입 인덱스
     * @return this builder / 이 작성기
     */
    public WasmTestModuleBuilder functions(int[] functions) {
        this.functions = functions;
        return this;
    }

    /**
     * Sets the defined tables.
     * 정의 테이블을 지정한다.
     *
     * @param tables tables / 테이블
     * @return this builder / 이 작성기
     */
    public WasmTestModuleBuilder tables(List<TableType> tables) {
        this.tables = tables;
        return this;
    }

    /**
     * Sets the defined memories.
     * 정의 메모리를 지정한다.
     *
     * @param memories memories / 메모리
     * @return this builder / 이 작성기
     */
    public WasmTestModuleBuilder memories(List<MemoryType> memories) {
        this.memories = memories;
        return this;
    }

    /**
     * Sets the defined globals.
     * 정의 전역을 지정한다.
     *
     * @param globals globals / 전역
     * @return this builder / 이 작성기
     */
    public WasmTestModuleBuilder globals(List<Global> globals) {
        this.globals = globals;
        return this;
    }

    /**
     * Sets the exports.
     * 내보내기를 지정한다.
     *
     * @param exports exports / 내보내기
     * @return this builder / 이 작성기
     */
    public WasmTestModuleBuilder exports(List<Export> exports) {
        this.exports = exports;
        return this;
    }

    /**
     * Sets the start function index.
     * 시작 함수 인덱스를 지정한다.
     *
     * @param start start index or -1 / 시작 인덱스 또는 -1
     * @return this builder / 이 작성기
     */
    public WasmTestModuleBuilder start(int start) {
        this.start = start;
        return this;
    }

    /**
     * Sets the element segments.
     * 요소 세그먼트를 지정한다.
     *
     * @param elements segments / 세그먼트
     * @return this builder / 이 작성기
     */
    public WasmTestModuleBuilder elements(List<ElementSegment> elements) {
        this.elements = elements;
        return this;
    }

    /**
     * Sets the function bodies.
     * 함수 몸체를 지정한다.
     *
     * @param codes bodies / 몸체
     * @return this builder / 이 작성기
     */
    public WasmTestModuleBuilder codes(List<FunctionBody> codes) {
        this.codes = codes;
        return this;
    }

    /**
     * Sets the data segments.
     * 데이터 세그먼트를 지정한다.
     *
     * @param data segments / 세그먼트
     * @return this builder / 이 작성기
     */
    public WasmTestModuleBuilder data(List<DataSegment> data) {
        this.data = data;
        return this;
    }

    /**
     * Sets the declared data count.
     * 선언된 데이터 개수를 지정한다.
     *
     * @param dataCount count or -1 / 개수 또는 -1
     * @return this builder / 이 작성기
     */
    public WasmTestModuleBuilder dataCount(int dataCount) {
        this.dataCount = dataCount;
        return this;
    }

    /**
     * Sets the custom sections.
     * 사용자 정의 섹션을 지정한다.
     *
     * @param customSections sections / 섹션
     * @return this builder / 이 작성기
     */
    public WasmTestModuleBuilder customSections(List<CustomSection> customSections) {
        this.customSections = customSections;
        return this;
    }

    /**
     * Builds the module with the current parts.
     * 현재 구성으로 모듈을 만든다.
     *
     * @return module / 모듈
     */
    public WasmModule build() {
        return new WasmModule(types, imports, functions, tables, memories, globals,
                exports, start, elements, codes, data, dataCount, customSections);
    }
}
