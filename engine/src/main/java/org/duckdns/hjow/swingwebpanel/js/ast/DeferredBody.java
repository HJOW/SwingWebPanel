package org.duckdns.hjow.swingwebpanel.js.ast;

/**
 * Restores the parameter and body trees of a function whose trees the parser dropped after checking the whole program (plan
 * item P66-06). The early errors of the function have been reported by then, so restoring cannot fail.
 * <p>
 * 파서가 프로그램 전체를 검사한 뒤 버린 함수의 매개변수·본문 트리를 복원한다(계획 항목 P66-06). 함수의 조기 오류는 그때 이미 보고했으므로
 * 복원은 실패하지 않는다.
 */
public interface DeferredBody {

    /**
     * Parses the function again and stores its trees, scope description and slot layouts in the description. The caller holds
     * the description's monitor.
     * <p>
     * 함수를 다시 파싱해 트리, 스코프 설명, 칸 배치를 함수 설명에 넣는다. 호출자는 함수 설명의 모니터를 잡고 있다.
     *
     * @param info the function description / 함수 설명
     */
    void restore(FunctionInfo info);
}
