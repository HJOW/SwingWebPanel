package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.wasm.binary.ModuleReader;
import org.duckdns.hjow.swingwebpanel.wasm.binary.WasmMalformedException;
import org.duckdns.hjow.swingwebpanel.wasm.model.ElementSegment;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Import;
import org.duckdns.hjow.swingwebpanel.wasm.model.TableType;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValidatedModule;
import org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule;
import org.duckdns.hjow.swingwebpanel.wasm.validate.ModuleValidator;
import org.duckdns.hjow.swingwebpanel.wasm.validate.WasmValidationException;

/**
 * Compiles module bytes with the implementation limits of the JavaScript API
 * (WebAssembly JS Interface §7). A module over a limit is rejected the same way
 * as an invalid module.
 * <p>
 * JavaScript API 의 구현 한도(WebAssembly JS Interface §7)를 적용해 모듈 바이트를
 * 컴파일한다. 한도를 넘는 모듈은 잘못된 모듈처럼 거부한다.
 */
public final class WasmLimits {

    /** Largest module size in bytes. / 최대 모듈 크기(바이트). */
    public static final int MAX_MODULE_SIZE = 1073741824;
    /** Largest number of types. / 최대 타입 수. */
    public static final int MAX_TYPES = 1000000;
    /** Largest number of defined functions. / 최대 정의 함수 수. */
    public static final int MAX_FUNCTIONS = 1000000;
    /** Largest number of imports. / 최대 import 수. */
    public static final int MAX_IMPORTS = 100000;
    /** Largest number of exports. / 최대 export 수. */
    public static final int MAX_EXPORTS = 100000;
    /** Largest number of defined globals. / 최대 정의 전역 수. */
    public static final int MAX_GLOBALS = 1000000;
    /** Largest number of data segments. / 최대 데이터 세그먼트 수. */
    public static final int MAX_DATA_SEGMENTS = 100000;
    /** Largest number of tables. / 최대 테이블 수. */
    public static final int MAX_TABLES = 100000;
    /** Largest table size. / 최대 테이블 크기. */
    public static final int MAX_TABLE_SIZE = 10000000;
    /** Largest number of parameters of a function or block. / 함수·블록의 최대 매개변수 수. */
    public static final int MAX_PARAMETERS = 1000;
    /** Largest number of results of a function or block. / 함수·블록의 최대 결과 수. */
    public static final int MAX_RESULTS = 1000;
    /** Largest function body size. / 최대 함수 몸체 크기. */
    public static final int MAX_FUNCTION_SIZE = 7654321;
    /** Largest number of locals, parameters included. / 매개변수를 포함한 최대 지역 변수 수. */
    public static final int MAX_LOCALS = 50000;

    /** Prevents construction of the stateless utility. / 상태 없는 유틸리티의 인스턴스 생성을 막는다. */
    private WasmLimits() {
    }

    /**
     * Decodes, validates and limits a module.
     * 모듈을 해석·검증하고 한도를 적용한다.
     *
     * @param bytes module bytes / 모듈 바이트
     * @return validated module / 검증한 모듈
     * @throws WasmMalformedException when decoding fails / 해석에 실패하면
     * @throws WasmValidationException when validation or a limit fails / 검증이나 한도에 실패하면
     */
    public static ValidatedModule compile(byte[] bytes) {
        if (bytes.length > MAX_MODULE_SIZE) {
            throw new WasmValidationException("Module is larger than " + MAX_MODULE_SIZE + " bytes");
        }
        WasmModule module = new ModuleReader(bytes).readModule();
        // 한도를 먼저 검사해 큰 모듈의 검증 비용을 쓰지 않는다.
        check(module);
        return ModuleValidator.validate(module);
    }

    /** Applies the structural limits. / 구조 한도를 적용한다.
     * @param module decoded module / 해석한 모듈 */
    private static void check(WasmModule module) {
        limit(module.getTypes().size(), MAX_TYPES, "types");
        limit(module.getFunctions().length, MAX_FUNCTIONS, "functions");
        limit(module.getImports().size(), MAX_IMPORTS, "imports");
        limit(module.getExports().size(), MAX_EXPORTS, "exports");
        limit(module.getGlobals().size(), MAX_GLOBALS, "globals");
        limit(module.getData().size(), MAX_DATA_SEGMENTS, "data segments");
        int tables = module.getTables().size();
        // 가져온 테이블도 개수와 크기 한도에 든다.
        for (int index = 0; index < module.getImports().size(); index++) {
            Import entry = module.getImports().get(index);
            if (entry.getKind() == Import.TABLE) {
                tables++;
                tableSize(entry.getTableType());
            }
        }
        limit(tables, MAX_TABLES, "tables");
        // 정의 테이블의 최소 크기를 검사한다.
        for (int index = 0; index < module.getTables().size(); index++) {
            tableSize(module.getTables().get(index));
        }
        // 요소 세그먼트의 항목 수를 검사한다.
        for (int index = 0; index < module.getElements().size(); index++) {
            ElementSegment segment = module.getElements().get(index);
            int size = segment.getFunctionIndices() != null ? segment.getFunctionIndices().length
                    : segment.getExpressions().size();
            limit(size, MAX_TABLE_SIZE, "table entries in a segment");
        }
        // 타입의 매개변수와 결과 수를 검사한다.
        for (int index = 0; index < module.getTypes().size(); index++) {
            FunctionType type = module.getTypes().get(index);
            limit(type.getParamCount(), MAX_PARAMETERS, "parameters");
            limit(type.getResultCount(), MAX_RESULTS, "results");
        }
        int[] defined = module.getFunctions();
        // 함수 몸체 크기와 지역 변수 수를 검사한다. 검증 전이므로 타입 인덱스를 확인한다.
        for (int index = 0; index < module.getCodes().size(); index++) {
            limit(module.getCodes().get(index).getByteSize(), MAX_FUNCTION_SIZE, "bytes in a function body");
            int type = index < defined.length ? defined[index] : -1;
            int parameters = type < 0 || type >= module.getTypes().size() ? 0
                    : module.getTypes().get(type).getParamCount();
            long locals = (long) module.getCodes().get(index).getLocalCount() + parameters;
            if (locals > MAX_LOCALS) {
                throw new WasmValidationException("Function has more than " + MAX_LOCALS + " locals");
            }
        }
    }

    /** Checks a table's declared minimum. / 테이블의 선언 최소 크기를 검사한다.
     * @param table table type / 테이블 타입 */
    private static void tableSize(TableType table) {
        if ((table.getLimits().getMin() & 0xffffffffL) > MAX_TABLE_SIZE) {
            throw new WasmValidationException("Table is larger than " + MAX_TABLE_SIZE + " entries");
        }
    }

    /** Rejects a count over its limit. / 한도를 넘는 개수를 거부한다.
     * @param count actual count / 실제 개수
     * @param maximum limit / 한도
     * @param what description / 설명 */
    private static void limit(int count, int maximum, String what) {
        if (count > maximum) {
            throw new WasmValidationException("Module has more than " + maximum + " " + what);
        }
    }
}
