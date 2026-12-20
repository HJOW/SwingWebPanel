package org.duckdns.hjow.swingwebpanel.js.ast;

/**
 * Everything the interpreter needs to know about a function, class constructor, method or arrow function, computed by
 * the parser: parameters, body, kind flags, strictness and the scope of the body.
 * <p>
 * 인터프리터가 함수, 클래스 생성자, 메서드, 화살표 함수에 대해 알아야 하는 모든 정보. 파서가 계산한다: 매개변수, 본문, 종류 플래그,
 * 엄격 여부, 본문 스코프.
 */
public final class FunctionInfo {

    /**
     * The function name or the empty string for anonymous functions.
     * <p>
     * 함수 이름. 익명 함수이면 빈 문자열.
     */
    public String name = "";

    /**
     * The parameters: IDENT, DEFAULT, REST or pattern nodes.
     * <p>
     * 매개변수: IDENT, DEFAULT, REST, 패턴 노드.
     */
    public Node[] params = new Node[0];

    /**
     * The body: a BLOCK node, or an expression node when {@link #exprBody} is set.
     * <p>
     * 본문: BLOCK 노드. {@link #exprBody} 이면 표현식 노드.
     */
    public Node body;

    /**
     * True for the concise body of an arrow function (<code>x =&gt; x + 1</code>).
     * <p>
     * 화살표 함수의 간결한 본문(<code>x =&gt; x + 1</code>)이면 true.
     */
    public boolean exprBody;

    /**
     * True for arrow functions (lexical this, arguments, super, new.target).
     * <p>
     * 화살표 함수이면 true(this, arguments, super, new.target 이 렉시컬).
     */
    public boolean arrow;

    /**
     * True for generator functions and methods.
     * <p>
     * 제너레이터 함수와 메서드이면 true.
     */
    public boolean generator;

    /**
     * True for async functions, async generators, async methods and async arrows.
     * <p>
     * async 함수, async 제너레이터, async 메서드와 async 화살표이면 true.
     */
    public boolean async;

    /**
     * True for concise methods, getters, setters and class methods (they have a home object and no prototype).
     * <p>
     * 간결한 메서드, getter, setter, 클래스 메서드이면 true(홈 객체가 있고 prototype 이 없다).
     */
    public boolean method;

    /**
     * True for the constructor of a class.
     * <p>
     * 클래스의 생성자이면 true.
     */
    public boolean classConstructor;

    /**
     * True for the constructor of a class with an extends clause.
     * <p>
     * extends 절이 있는 클래스의 생성자이면 true.
     */
    public boolean derived;

    /**
     * True if the code is strict mode code.
     * <p>
     * 엄격 모드 코드이면 true.
     */
    public boolean strict;

    /**
     * True if every parameter is a plain identifier (no defaults, rest or patterns).
     * <p>
     * 모든 매개변수가 단순 식별자(기본값, 나머지, 패턴 없음)이면 true.
     */
    public boolean simpleParams = true;

    /**
     * True if parameter defaults or patterns contain expressions (the body then gets its own var environment).
     * <p>
     * 매개변수 기본값이나 패턴에 표현식이 있으면 true(그러면 본문이 별도의 var 환경을 가진다).
     */
    public boolean hasParamExpressions;

    /**
     * The number of parameters before the first default or rest (the function's length property).
     * <p>
     * 첫 기본값이나 나머지 앞의 매개변수 수(함수의 length 프로퍼티).
     */
    public int length;

    /**
     * The bound names of all parameters in order.
     * <p>
     * 모든 매개변수의 바인딩 이름(순서대로).
     */
    public String[] paramNames = ScopeInfo.NO_NAMES;

    /**
     * True if the body (or an arrow function inside it) refers to <code>arguments</code>.
     * <p>
     * 본문(또는 그 안의 화살표 함수)이 <code>arguments</code> 를 참조하면 true.
     */
    public boolean usesArguments;

    /**
     * True if the code contains a direct call to eval.
     * <p>
     * 코드에 eval 직접 호출이 있으면 true.
     */
    public boolean hasDirectEval;

    /**
     * The scope of the function body (var names, hoisted functions, lexical declarations).
     * <p>
     * 함수 본문의 스코프(var 이름, 끌어올릴 함수, 렉시컬 선언).
     */
    public ScopeInfo scope = new ScopeInfo();

    /**
     * Slot layout of the function environment (parameters, arguments and, without parameter expressions, the body
     * declarations), or null (plan item P66-03).
     * <p>
     * 함수 환경의 칸 배치(매개변수, arguments, 매개변수 식이 없으면 본문 선언까지). 없으면 null(계획 항목 P66-03).
     */
    public ScopeLayout layout;

    /**
     * Slot layout of the separate variable environment of a function with parameter expressions, or null.
     * <p>
     * 매개변수 식이 있는 함수의 별도 변수 환경의 칸 배치. 없으면 null.
     */
    public ScopeLayout varLayout;

    /**
     * Slot layout of the environment that holds the name of a named function expression, or null.
     * <p>
     * 이름 있는 함수 표현식의 이름을 가진 환경의 칸 배치. 없으면 null.
     */
    public ScopeLayout nameLayout;

    /**
     * Slot of each entry of {@link #paramNames} in {@link #layout} (plan item P66-03-c). Set when {@link #layout} is set.
     * <p>
     * {@link #paramNames} 항목마다의 {@link #layout} 칸(계획 항목 P66-03-c). {@link #layout} 과 함께 정한다.
     */
    public int[] paramSlots;

    /**
     * Slot of each var name of the body in the variable environment's layout.
     * <p>
     * 본문 var 이름마다의 변수 환경 배치의 칸.
     */
    public int[] varSlots;

    /**
     * Slot of each lexical name of the body in the variable environment's layout.
     * <p>
     * 본문 렉시컬 이름마다의 변수 환경 배치의 칸.
     */
    public int[] lexSlots;

    /**
     * Slot of each function declaration of the body in the variable environment's layout.
     * <p>
     * 본문 함수 선언마다의 변수 환경 배치의 칸.
     */
    public int[] functionSlots;

    /**
     * Slot of the <code>arguments</code> binding, or -1 if the function creates none.
     * <p>
     * <code>arguments</code> 바인딩의 칸. 만들지 않으면 -1.
     */
    public int argumentsSlot = -1;

    /**
     * The source text of the whole script or module this function belongs to.
     * <p>
     * 이 함수가 속한 스크립트 또는 모듈의 전체 소스 텍스트.
     */
    public String source;

    /**
     * The name of the source (file name or URL).
     * <p>
     * 소스 이름(파일 이름이나 URL).
     */
    public String sourceName;

    /**
     * Offset of the first character of the function in {@link #source}.
     * <p>
     * {@link #source} 에서 함수 첫 글자의 오프셋.
     */
    public int start;

    /**
     * Offset after the last character of the function in {@link #source}.
     * <p>
     * {@link #source} 에서 함수 마지막 글자 다음의 오프셋.
     */
    public int end;

    /**
     * Set by the parser for a function whose trees may be dropped, while it resolves the program; null otherwise.
     * <p>
     * 트리를 버릴 수 있는 함수에 파서가 프로그램을 해석하는 동안 설정한다. 그 밖에는 null.
     */
    public DeferredBody candidate;

    /**
     * The restorer of dropped trees, or null when the trees are present.
     * <p>
     * 버린 트리의 복원기. 트리가 있으면 null.
     */
    private volatile DeferredBody deferred;

    /**
     * Drops the parameter and body trees; {@link #requireBody()} restores them.
     * <p>
     * 매개변수와 본문 트리를 버린다. {@link #requireBody()} 가 복원한다.
     *
     * @param restorer the restorer / 복원기
     */
    public void deferBody(DeferredBody restorer) {
        body = null;
        params = null;
        candidate = null;
        deferred = restorer;
    }

    /**
     * Restores dropped trees. The interpreter calls this before it uses the parameters or the body of a function; programs
     * that several realms or threads run share the trees, so restoring is synchronized.
     * <p>
     * 버린 트리를 복원한다. 인터프리터는 함수의 매개변수나 본문을 쓰기 전에 호출한다. 여러 realm 이나 스레드가 실행하는 프로그램은 트리를
     * 함께 쓰므로 복원은 동기화한다.
     */
    public void requireBody() {
        if (deferred != null) {
            synchronized (this) {
                DeferredBody restorer = deferred;
                if (restorer != null) {
                    restorer.restore(this);
                    deferred = null;
                }
            }
        }
    }

    /**
     * Tests whether the trees are dropped.
     * <p>
     * 트리를 버린 상태인지 검사한다.
     *
     * @return true if {@link #requireBody()} has to restore them / {@link #requireBody()} 가 복원해야 하면 true
     */
    public boolean isDeferred() {
        return deferred != null;
    }

    /**
     * Returns the source text of the function as shown by Function.prototype.toString.
     * <p>
     * Function.prototype.toString 이 보여 주는 함수의 소스 텍스트를 반환한다.
     *
     * @return the source text / 소스 텍스트
     */
    public String sourceText() {
        if (source == null || end <= start || end > source.length()) {
            return "function " + name + "() { [native code] }";
        }
        return source.substring(start, end);
    }
}
