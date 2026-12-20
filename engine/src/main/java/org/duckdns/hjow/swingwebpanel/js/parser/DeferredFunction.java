package org.duckdns.hjow.swingwebpanel.js.parser;

import org.duckdns.hjow.swingwebpanel.js.ast.DeferredBody;
import org.duckdns.hjow.swingwebpanel.js.ast.FunctionInfo;

/**
 * What is needed to parse a function without inner functions or classes again: where its parameters start and the context of
 * the parser and of the resolver there (plan item P66-06).
 * <p>
 * 안에 함수나 클래스가 없는 함수를 다시 파싱하는 데 필요한 것: 매개변수가 시작하는 위치와 그곳의 파서·해석기 문맥(계획 항목 P66-06).
 */
final class DeferredFunction implements DeferredBody {

    /**
     * Offset of the first parameter token ("(" or the single identifier of an arrow).
     * <p>
     * 첫 매개변수 토큰("(" 또는 화살표의 단일 식별자)의 오프셋.
     */
    final int position;

    /**
     * Line of the token.
     * <p>
     * 토큰의 줄.
     */
    final int line;

    /**
     * Column of the token.
     * <p>
     * 토큰의 열.
     */
    final int column;

    /**
     * True for the Module goal.
     * <p>
     * Module 목표이면 true.
     */
    final boolean module;

    /**
     * The parser context flags of the function, as packed by {@link Parser}.
     * <p>
     * {@link Parser} 가 묶은 함수의 파서 문맥 플래그.
     */
    final int flags;

    /**
     * The resolver level around the function, set while the program is resolved.
     * <p>
     * 함수를 둘러싼 해석기 단계. 프로그램을 해석하는 동안 설정한다.
     */
    ScopeResolver.Level level;

    /**
     * Creates the record.
     * <p>
     * 기록을 만든다.
     *
     * @param position offset of the first parameter token / 첫 매개변수 토큰의 오프셋
     * @param line     its line / 줄
     * @param column   its column / 열
     * @param module   true for a module / 모듈이면 true
     * @param flags    the context flags / 문맥 플래그
     */
    DeferredFunction(int position, int line, int column, boolean module, int flags) {
        this.position = position;
        this.line = line;
        this.column = column;
        this.module = module;
        this.flags = flags;
    }

    /**
     * Parses the function again into the description.
     * <p>
     * 함수를 다시 파싱해 함수 설명에 넣는다.
     *
     * @param info the function description / 함수 설명
     */
    public void restore(FunctionInfo info) {
        Parser.restore(this, info);
    }
}
