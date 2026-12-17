package org.duckdns.hjow.swingwebpanel.wasm.validate;

import java.util.List;

import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Limits;
import org.duckdns.hjow.swingwebpanel.wasm.model.MemoryType;
import org.duckdns.hjow.swingwebpanel.wasm.model.TableType;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValidatedModule;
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
        checkFunctions(module, context);
        return new ValidatedModule(module, context);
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
        for (int index = 0; index < tables.size(); index++) {
            checkLimits(tables.get(index).getLimits(), -1);
        }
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
        int imported = context.getFunctions().size() - module.getFunctions().length;
        for (int index = 0; index < module.getFunctions().length; index++) {
            FunctionType type = context.getFunctions().get(imported + index);
            FunctionValidator.validate(context, type, module.getCodes().get(index));
        }
    }
}
