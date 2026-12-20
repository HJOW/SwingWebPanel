package org.duckdns.hjow.swingwebpanel.js.ast;

/**
 * Where an identifier is expected to be declared, computed while parsing (plan item P66-03): the number of enclosing
 * environments to walk outwards and the slot in the layout of the environment reached. A reference without a layout means the
 * identifier is not declared in any enclosing static scope of a script, so it names a global. The interpreter checks the
 * expectation at run time and looks the name up by its text when it does not hold (for example inside <code>with</code> or
 * after a sloppy direct eval added a variable).
 * <p>
 * 파싱할 때 계산한, 식별자가 선언되었을 것으로 예상하는 위치(계획 항목 P66-03): 바깥으로 올라갈 환경의 수와 도착한 환경의 배치에서의 칸
 * 번호. 배치가 없는 참조는 식별자가 스크립트의 어떤 바깥 정적 스코프에도 선언되지 않아 전역을 가리킨다는 뜻이다. 인터프리터는 실행할 때 이
 * 예상을 확인하고, 맞지 않으면(예: <code>with</code> 안이거나 느슨한 직접 eval 이 변수를 추가한 뒤) 이름 문자열로 다시 찾는다.
 */
public final class ScopeRef {

    /**
     * Number of environments to walk outwards.
     * <p>
     * 바깥으로 올라갈 환경의 수.
     */
    public final int depth;

    /**
     * Layout expected at that depth, or null for a global name.
     * <p>
     * 그 깊이에서 예상하는 배치. 전역 이름이면 null.
     */
    public final ScopeLayout layout;

    /**
     * Slot in the layout, or -1 for a global name.
     * <p>
     * 배치의 칸 번호. 전역 이름이면 -1.
     */
    public final int slot;

    /**
     * Creates a reference.
     * <p>
     * 참조를 만든다.
     *
     * @param depth  the depth / 깊이
     * @param layout the layout or null for a global / 배치. 전역이면 null
     * @param slot   the slot or -1 / 칸 번호 또는 -1
     */
    public ScopeRef(int depth, ScopeLayout layout, int slot) {
        this.depth = depth;
        this.layout = layout;
        this.slot = slot;
    }

    /**
     * Returns a short text for diagnostics and tests.
     * <p>
     * 진단과 시험용의 짧은 문자열을 반환한다.
     *
     * @return such as <code>1:0</code> or <code>global@2</code> / <code>1:0</code> 이나 <code>global@2</code>
     */
    @Override
    public String toString() {
        return layout == null ? "global@" + depth : depth + ":" + slot;
    }
}
