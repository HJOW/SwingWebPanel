package org.duckdns.hjow.swingwebpanel.wasm.validate;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.duckdns.hjow.swingwebpanel.wasm.model.DataSegment;
import org.duckdns.hjow.swingwebpanel.wasm.model.ElementSegment;
import org.duckdns.hjow.swingwebpanel.wasm.model.Export;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.GlobalType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Limits;
import org.duckdns.hjow.swingwebpanel.wasm.model.MemoryType;
import org.duckdns.hjow.swingwebpanel.wasm.model.TableType;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValidatedModule;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;
import org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule;

/**
 * Validates a decoded module against the rules of Core §3. It builds the
 * module context, checks type and limit constraints and hands every function
 * body to the function validator. Only a fully valid module becomes a
 * {@link ValidatedModule}.
 * <p>
 * 해석한 모듈을 Core §3 의 규칙으로 검증한다. 모듈 문맥을 만들고 타입·한도 제약을
 * 확인하며 모든 함수 몸체를 함수 검증기에 넘긴다. 완전히 유효한 모듈만
 * {@link ValidatedModule} 이 된다.
 */
public final class ModuleValidator {
    /** Maximum pages of a 32-bit memory (Core §3.2.5). / 32비트 메모리의 최대 페이지 수(Core §3.2.5). */
    public static final int MAX_MEMORY_PAGES = 65536;

    /** Prevents construction of the stateless utility. / 상태 없는 유틸리티의 인스턴스 생성을 막는다. */
    private ModuleValidator() {
    }

    /**
     * Validates a decoded module.
     * 해석한 모듈을 검증한다.
     *
     * @param module decoded module / 해석한 모듈
     * @return module with its checked index spaces / 확인한 인덱스 공간과 함께 검증한 모듈
     */
    public static ValidatedModule validate(WasmModule module) {
        ValidationContext context = ValidationContext.forModule(module);
        checkLimits(context.getTables(), context.getMemories());
        checkGlobals(module, context);
        checkElements(module, context);
        checkData(module, context);
        checkStartAndExports(module, context);
        checkFunctions(module, context);
        return new ValidatedModule(module, context);
    }

    /**
     * Validates every global initializer against its declared type.
     * 선언된 타입으로 모든 전역 초기값을 검증한다.
     *
     * @param module decoded module / 해석한 모듈
     * @param context validation context / 검증 문맥
     */
    private static void checkGlobals(WasmModule module, ValidationContext context) {
        for (int index = 0; index < module.getGlobals().size(); index++) {
            GlobalType type = module.getGlobals().get(index).getType();
            // 전역 초기화는 가져온 전역과 앞서 정의한 전역을 읽을 수 있다.
            ConstantExpressionValidator.validate(context, module.getGlobals().get(index).getInit(),
                    type.getValueType(), context.getImportedGlobalCount() + index);
        }
    }

    /**
     * Validates element segments: table and element types, offsets, function
     * indices and initialization expressions.
     * 요소 세그먼트를 검증한다: 테이블·원소 타입, 오프셋, 함수 인덱스, 초기화 식.
     *
     * @param module decoded module / 해석한 모듈
     * @param context validation context / 검증 문맥
     */
    private static void checkElements(WasmModule module, ValidationContext context) {
        // 요소 세그먼트를 차례로 검사한다.
        for (int index = 0; index < module.getElements().size(); index++) {
            ElementSegment segment = module.getElements().get(index);
            if (segment.getMode() == ElementSegment.ACTIVE) {
                if (segment.getTableIndex() < 0 || segment.getTableIndex() >= context.getTables().size()) {
                    throw new WasmValidationException("Unknown table index in element segment");
                }
                if (context.getTables().get(segment.getTableIndex()).getElementType() != segment.getElementType()) {
                    throw new WasmValidationException("Element segment type does not match table");
                }
                ConstantExpressionValidator.validate(context, segment.getOffset(), ValueType.I32,
                        context.getImportedGlobalCount());
            }
            if (segment.getFunctionIndices() != null) {
                int[] functionIndices = segment.getFunctionIndices();
                // 함수 인덱스가 범위 안인지 확인한다.
                for (int item = 0; item < functionIndices.length; item++) {
                    if (functionIndices[item] < 0 || functionIndices[item] >= context.getFunctions().size()) {
                        throw new WasmValidationException("Unknown function index in element segment");
                    }
                }
            }
            if (segment.getExpressions() != null) {
                // 요소의 상수식을 검증한다.
                for (int item = 0; item < segment.getExpressions().size(); item++) {
                    ConstantExpressionValidator.validate(context, Arrays.asList(segment.getExpressions().get(item)),
                            segment.getElementType(), context.getImportedGlobalCount());
                }
            }
        }
    }

    /**
     * Validates data segments: memory index and offset expressions.
     * 데이터 세그먼트를 검증한다: 메모리 인덱스와 오프셋 식.
     *
     * @param module decoded module / 해석한 모듈
     * @param context validation context / 검증 문맥
     */
    private static void checkData(WasmModule module, ValidationContext context) {
        // 데이터 세그먼트를 차례로 검사한다.
        for (int index = 0; index < module.getData().size(); index++) {
            DataSegment segment = module.getData().get(index);
            if (segment.getMode() == DataSegment.ACTIVE) {
                if (segment.getMemoryIndex() != 0 || context.getMemories().isEmpty()) {
                    throw new WasmValidationException("Unknown memory index in data segment");
                }
                ConstantExpressionValidator.validate(context, segment.getOffset(), ValueType.I32,
                        context.getImportedGlobalCount());
            }
        }
    }

    /**
     * Validates the start function type and the export table.
     * 시작 함수 타입과 내보내기 표를 검증한다.
     *
     * @param module decoded module / 해석한 모듈
     * @param context validation context / 검증 문맥
     */
    private static void checkStartAndExports(WasmModule module, ValidationContext context) {
        if (module.getStart() != -1) {
            if (module.getStart() < 0 || module.getStart() >= context.getFunctions().size()) {
                throw new WasmValidationException("Unknown start function");
            }
            FunctionType type = context.getFunctions().get(module.getStart());
            if (type.getParamCount() != 0 || type.getResultCount() != 0) {
                throw new WasmValidationException("Start function must have type [] -> []");
            }
        }
        Set<String> names = new HashSet<String>();
        // 내보내기 이름의 중복과 대상 범위를 확인한다.
        for (int index = 0; index < module.getExports().size(); index++) {
            Export export = module.getExports().get(index);
            if (!names.add(export.getName())) {
                throw new WasmValidationException("Duplicate export name " + export.getName());
            }
            int count;
            if (export.getKind() == Export.FUNCTION) {
                count = context.getFunctions().size();
            } else if (export.getKind() == Export.TABLE) {
                count = context.getTables().size();
            } else if (export.getKind() == Export.MEMORY) {
                count = context.getMemories().size();
            } else {
                count = context.getGlobals().size();
            }
            if (export.getIndex() < 0 || export.getIndex() >= count) {
                throw new WasmValidationException("Unknown export index " + (export.getIndex() & 0xffffffffL));
            }
        }
    }

    /**
     * Checks table and memory limits (Core §3.2.5, §3.2.6): at most one
     * memory, minimum not above maximum, and memory sizes within 65536 pages.
     * 테이블·메모리 한도(Core §3.2.5, §3.2.6)를 확인한다: 메모리는 최대 하나,
     * 최솟값은 최댓값 이하, 메모리 크기는 65536페이지 이하다.
     *
     * @param tables all table types / 모든 테이블 타입
     * @param memories all memory types / 모든 메모리 타입
     */
    private static void checkLimits(List<TableType> tables, List<MemoryType> memories) {
        if (memories.size() > 1) {
            throw new WasmValidationException("Multiple memories are not allowed");
        }
        // 테이블의 한계값을 검사한다.
        for (int index = 0; index < tables.size(); index++) {
            checkLimits(tables.get(index).getLimits(), -1);
        }
        // 메모리의 한계값을 검사한다.
        for (int index = 0; index < memories.size(); index++) {
            checkLimits(memories.get(index).getLimits(), MAX_MEMORY_PAGES);
        }
    }

    /**
     * Checks one limits pair. A negative cap means no absolute cap.
     * 한도 하나를 확인한다. 음수 상한은 절대 상한이 없음을 뜻한다.
     *
     * @param limits limits to check / 확인할 한도
     * @param cap maximum allowed size or -1 / 허용 최대 크기 또는 -1
     */
    private static void checkLimits(Limits limits, int cap) {
        long min = limits.getMin() & 0xffffffffL;
        long max = limits.hasMax() ? limits.getMax() & 0xffffffffL : -1;
        if (max != -1 && min > max) {
            throw new WasmValidationException("Size minimum must not be greater than maximum");
        }
        if (cap >= 0 && (min > cap || max > cap)) {
            throw new WasmValidationException("Size exceeds the allowed maximum of " + cap);
        }
    }

    /**
     * Validates every defined function body against its declared signature.
     * 선언된 시그니처로 모든 정의 함수 몸체를 검증한다.
     *
     * @param module decoded module / 해석한 모듈
     * @param context validation context / 검증 문맥
     */
    private static void checkFunctions(WasmModule module, ValidationContext context) {
        // getFunctions() 는 사본을 만들므로 한 번만 부른다.
        int defined = module.getFunctions().length;
        int imported = context.getFunctions().size() - defined;
        // 정의한 함수의 본문을 하나씩 검증한다.
        for (int index = 0; index < defined; index++) {
            FunctionType type = context.getFunctions().get(imported + index);
            FunctionValidator.validate(context, type, module.getCodes().get(index));
        }
    }
}
