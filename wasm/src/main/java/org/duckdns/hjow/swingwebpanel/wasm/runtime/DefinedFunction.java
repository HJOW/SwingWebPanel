package org.duckdns.hjow.swingwebpanel.wasm.runtime;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Instruction;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;

/**
 * A function defined by a WebAssembly module (Core §4.2.1): its module
 * instance, decoded body and declared local types. Invocation delegates to the
 * interpreter, which owns the call stack.
 * <p>
 * WebAssembly 모듈이 정의한 함수(Core §4.2.1)이다. 모듈 인스턴스, 해석한 몸체,
 * 선언된 지역 변수 타입을 가진다. 호출은 호출 스택을 소유한 해석기에 맡긴다.
 */
public final class DefinedFunction extends FunctionInstance {
    /** Module instance that owns this function. / 이 함수를 소유한 모듈 인스턴스. */
    private final ModuleInstance module;

    /** Decoded instructions including the final end. / 마지막 end 를 포함한 해석한 명령. */
    private final List<Instruction> code;

    /** Declared local types after the parameters. / 매개변수 뒤에 선언된 지역 변수 타입. */
    private final ValueType[] localTypes;

    /**
     * Creates a defined function.
     * 정의 함수를 만든다.
     *
     * @param type declared function type / 선언된 함수 타입
     * @param module owning module instance / 소유 모듈 인스턴스
     * @param code decoded body / 해석한 몸체
     * @param localTypes declared locals beyond the parameters / 매개변수 뒤에 선언된 지역 변수
     */
    public DefinedFunction(FunctionType type, ModuleInstance module, List<Instruction> code,
            ValueType[] localTypes) {
        super(type);
        this.module = module;
        this.code = Collections.unmodifiableList(new ArrayList<Instruction>(code));
        this.localTypes = localTypes.clone();
    }

    /**
     * Returns the owning module instance.
     * 소유 모듈 인스턴스를 반환한다.
     *
     * @return module instance / 모듈 인스턴스
     */
    public ModuleInstance getModule() {
        return module;
    }

    /**
     * Returns the decoded body.
     * 해석한 몸체를 반환한다.
     *
     * @return read-only instructions / 읽기 전용 명령
     */
    public List<Instruction> getCode() {
        return code;
    }

    /**
     * Returns the declared local types.
     * 선언된 지역 변수 타입을 반환한다.
     *
     * @return copied local types / 복사한 지역 변수 타입
     */
    public ValueType[] getLocalTypes() {
        return localTypes.clone();
    }

    /**
     * Invokes the function through the interpreter.
     * 해석기를 통해 함수를 호출한다.
     *
     * @param interpreter calling interpreter / 호출한 해석기
     * @param arguments argument values / 인수 값
     * @return result values / 결과 값
     */
    public WasmValue[] invoke(Interpreter interpreter, WasmValue[] arguments) {
        return interpreter.invokeDefined(this, arguments);
    }
}
