package org.duckdns.hjow.swingwebpanel.js.parser;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.js.ast.Node;
import org.duckdns.hjow.swingwebpanel.js.ast.NodeType;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Tests of the static identifier resolution (plan item P66-03-a): the expected depth and slot of each identifier, and that
 * very deep syntax trees are resolved without recursion.
 * <p>
 * 식별자 정적 해석 시험(계획 항목 P66-03-a): 식별자마다의 예상 깊이와 칸, 매우 깊은 구문 트리를 재귀 없이 해석하는지 확인한다.
 */
public class ScopeResolutionTest {

    /**
     * Creates the suite.
     * <p>
     * 스위트를 만든다.
     */
    public ScopeResolutionTest() {
    }

    /**
     * Collects "name=reference" for every identifier in source order of the tree walk, skipping the names in the skip list.
     * <p>
     * 트리를 순회한 소스 순서대로 모든 식별자의 "이름=참조"를 모은다. 건너뛸 이름은 제외한다.
     *
     * @param n    the node / 노드
     * @param out  receives the entries / 항목을 받는다
     * @param only the names of interest / 관심 있는 이름
     */
    private static void collect(Node n, List<String> out, List<String> only) {
        if (n == null) {
            return;
        }
        if (n.type == NodeType.IDENT && only.contains(n.name)) {
            out.add(n.name + "=" + n.ref);
        }
        collect(n.a, out, only);
        collect(n.b, out, only);
        collect(n.c, out, only);
        collect(n.d, out, only);
        if (n.list != null) {
            // 자식 목록을 순서대로 순회한다.
            for (int i = 0; i < n.list.length; i++) {
                collect(n.list[i], out, only);
            }
        }
        if (n.fn != null) {
            // 매개변수와 본문을 순회한다.
            for (int i = 0; i < n.fn.params.length; i++) {
                collect(n.fn.params[i], out, only);
            }
            collect(n.fn.body, out, only);
        }
    }

    /**
     * Resolves a tree and returns the entries for the given names joined with spaces.
     * <p>
     * 해석한 트리에서 지정한 이름의 항목을 공백으로 이어 반환한다.
     *
     * @param program the parsed tree / 파싱한 트리
     * @param names   space separated names of interest / 공백으로 나눈 관심 이름
     * @return the entries / 항목들
     */
    private static String entries(Node program, String names) {
        List<String> only = java.util.Arrays.asList(names.split(" "));
        List<String> out = new ArrayList<String>();
        collect(program, out, only);
        StringBuilder sb = new StringBuilder();
        // 항목을 공백으로 잇는다.
        for (int i = 0; i < out.size(); i++) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(out.get(i));
        }
        return sb.toString();
    }

    /**
     * Parses a script and checks the entries.
     * <p>
     * 스크립트를 파싱해 항목을 확인한다.
     *
     * @param expected the expected entries / 기대 항목
     * @param names    the names of interest / 관심 이름
     * @param source   the source / 소스
     */
    private static void script(String expected, String names, String source) {
        Check.equal(expected, entries(Parser.parseScript(source, "s.js"), names), source);
    }

    /**
     * Function locals, parameters, globals and blocks.
     * <p>
     * 함수의 지역, 매개변수, 전역, 블록.
     */
    public void testFunctionsAndBlocks() {
        script("g=global@0 a=0:0 b=0:1 a=0:0 a=0:0 b=0:1 g=global@1", "a b g",
                "var g; function f(a) { var b = a; return a + b + g; }");
        script("x=0:0 y=0:0 x=1:0 y=0:0", "x y", "function f() { let x; { let y; x + y; } }");
        script("arguments=0:0", "arguments", "function f() { return arguments; }");
        script("a=0:0 a=1:0", "a", "function f(a) { return () => a; }");
        script("g=1:0", "g", "(function g() { return g; })");
        script("g=global@0 g=global@1", "g", "function g() { return g; }");
    }

    /**
     * Parameter expressions give the body its own variable environment.
     * <p>
     * 매개변수 식이 있으면 본문에 별도 변수 환경이 생긴다.
     */
    public void testParameterExpressions() {
        script("a=0:0 b=0:1 a=0:0 c=0:0 b=1:1 c=0:0", "a b c", "function f(a, b = a) { var c; return b + c; }");
    }

    /**
     * Classes, catch clauses and loops.
     * <p>
     * 클래스, catch 절, 반복문.
     */
    public void testClassesCatchAndLoops() {
        script("C=global@0 C=1:0 C=1:0 q=0:0 q=0:0 C=1:0", "C q", "class C { m() { return C; } x = C; static { let q; q + C; } }");
        script("e=0:0 e=0:0", "e", "try {} catch (e) { e; }");
        script("i=0:0 i=0:0 i=0:0 i=0:0", "i", "for (let i = 0; i < 1; i++) { i; }");
        script("o=global@0 p=global@1", "o p", "with (o) { p; }");
        script("k=0:0 v=global@1 k=0:0", "k v", "for (const k in v) k;");
    }

    /**
     * Modules and eval code.
     * <p>
     * 모듈과 eval 코드.
     */
    public void testModulesAndEval() {
        Check.equal("a=0:0 a=1:0", entries(Parser.parseModule("export const a = 1; function f() { return a; }", "m.js"), "a"),
                "module bindings");
        Check.equal("x=null y=0:0 y=0:0 x=null", entries(Parser.parseEval("x; function f(y) { return y + x; }", "eval",
                new Parser.EvalOptions()), "x y"), "names outside eval code are not resolved");
    }

    /**
     * A function made by the Function constructor has no binding for its own name.
     * <p>
     * Function 생성자가 만든 함수는 자신의 이름 바인딩이 없다.
     */
    public void testFunctionConstructor() {
        Node fn = Parser.parseFunctionConstructor("a", "return a + anonymous;", false, "anonymous");
        Check.equal("a=0:0 a=0:0 anonymous=global@1", entries(fn, "a anonymous"), "constructed function");
    }

    /**
     * A very long operator chain is resolved without recursion.
     * <p>
     * 매우 긴 연산자 나열을 재귀 없이 해석한다.
     */
    public void testDeepTrees() {
        StringBuilder sb = new StringBuilder("function f(a) { return a");
        // 왼쪽으로 깊어지는 이항 연산 트리를 만든다.
        for (int i = 0; i < 200000; i++) {
            sb.append("+a");
        }
        sb.append("; }");
        Node program = Parser.parseScript(sb.toString(), "deep.js");
        Node add = program.list[0].b.fn.body.list[0].a;
        Check.equal("0:0", String.valueOf(add.b.ref), "right operand");
    }
}
