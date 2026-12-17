package org.duckdns.hjow.swingwebpanel.wasm.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One global definition (Core §2.5.6): its type and a constant initialization
 * expression. The expression is stored as decoded instructions ending with
 * {@code end}.
 * <p>
 * 전역 정의 하나(Core §2.5.6)이다. 타입과 상수 초기화 식을 담는다. 식은
 * {@code end} 로 끝나는 해석한 명령 목록으로 보관한다.
 */
public final class Global {
    /** Declared type. / 선언된 타입. */
    private final GlobalType type;

    /** Initialization expression. / 초기화 식. */
    private final List<Instruction> init;

    /**
     * Creates a global definition.
     * 전역 정의를 만든다.
     *
     * @param type global type / 전역 타입
     * @param init initialization expression / 초기화 식
     */
    public Global(GlobalType type, List<Instruction> init) {
        if (type == null || init == null || init.isEmpty()) {
            throw new IllegalArgumentException("Invalid global");
        }
        this.type = type;
        this.init = Collections.unmodifiableList(new ArrayList<Instruction>(init));
    }

    /**
     * Returns the declared type.
     * 선언된 타입을 반환한다.
     *
     * @return global type / 전역 타입
     */
    public GlobalType getType() {
        return type;
    }

    /**
     * Returns the read-only initialization expression.
     * 읽기 전용 초기화 식을 반환한다.
     *
     * @return instruction list / 명령 목록
     */
    public List<Instruction> getInit() {
        return init;
    }
}
