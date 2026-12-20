package org.duckdns.hjow.swingwebpanel.js.parser;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.js.ast.FunctionInfo;
import org.duckdns.hjow.swingwebpanel.js.ast.Node;
import org.duckdns.hjow.swingwebpanel.js.ast.NodeType;
import org.duckdns.hjow.swingwebpanel.js.ast.Op;
import org.duckdns.hjow.swingwebpanel.js.ast.ScopeInfo;
import org.duckdns.hjow.swingwebpanel.js.ast.ScopeLayout;
import org.duckdns.hjow.swingwebpanel.js.ast.ScopeRef;

/**
 * Resolves identifiers statically after a program or function has been parsed (plan item P66-03-a). It mirrors the
 * environments the interpreter creates: every scope that gets an environment at run time gets a level here, with the slot
 * layout of the names declared in it, and every identifier node learns how many levels outwards its declaration is expected
 * and in which slot. The result is only an expectation: the interpreter verifies it and falls back to a lookup by name.
 * <p>
 * The walk uses an explicit stack so that very deep syntax trees (long operator chains in minified code) cannot overflow the
 * Java stack during parsing.
 * <p>
 * 프로그램이나 함수를 파싱한 뒤 식별자를 정적으로 해석한다(계획 항목 P66-03-a). 인터프리터가 만드는 환경을 그대로 따른다. 실행할 때 환경을
 * 갖는 스코프마다 여기에 그 안에서 선언하는 이름의 칸 배치를 가진 단계 하나가 있고, 식별자 노드는 선언이 몇 단계 바깥의 몇 번째 칸에 있을
 * 것으로 예상하는지 알게 된다. 결과는 예상일 뿐이며 인터프리터가 확인하고 맞지 않으면 이름으로 다시 찾는다.
 * <p>
 * 매우 깊은 구문 트리(압축 코드의 긴 연산자 나열)가 파싱 중 Java 스택을 넘치게 하지 않도록 명시적 스택으로 순회한다.
 */
final class ScopeResolver {

    /**
     * Where unresolved names end up.
     * <p>
     * 해석하지 못한 이름이 도달하는 곳.
     */
    enum Root {
        /**
         * The names are global (scripts, modules and functions made by the Function constructor).
         * <p>
         * 전역 이름이다(스크립트, 모듈, Function 생성자가 만든 함수).
         */
        GLOBAL,

        /**
         * The caller's scopes are unknown (eval code).
         * <p>
         * 호출자의 스코프를 알 수 없다(eval 코드).
         */
        UNKNOWN
    }

    /**
     * One run time environment as seen statically.
     * <p>
     * 정적으로 본 실행 시 환경 하나.
     */
    static final class Level {

        /**
         * The enclosing level or null for the root.
         * <p>
         * 바깥 단계. 뿌리이면 null.
         */
        final Level outer;

        /**
         * The layout of the names declared in this environment, or null.
         * <p>
         * 이 환경이 선언하는 이름의 배치. 없으면 null.
         */
        final ScopeLayout layout;

        /**
         * The scope of a <code>for</code> loop level whose capture status is still being determined, or null.
         * <p>
         * 잡힘 여부를 정하는 중인 <code>for</code> 반복문 단계의 스코프. 아니면 null.
         */
        ScopeInfo loop;

        /**
         * The kind of the root level, or null for other levels.
         * <p>
         * 뿌리 단계의 종류. 그 밖의 단계는 null.
         */
        final Root root;

        /**
         * Creates a level.
         * <p>
         * 단계를 만든다.
         *
         * @param outer  the enclosing level / 바깥 단계
         * @param layout the layout or null / 배치 또는 null
         * @param root   the root kind or null / 뿌리 종류 또는 null
         */
        Level(Level outer, ScopeLayout layout, Root root) {
            this.outer = outer;
            this.layout = layout;
            this.root = root;
        }
    }

    /**
     * Global references by depth, shared by the identifiers of one resolution.
     * <p>
     * 깊이별 전역 참조. 한 번의 해석에 속한 식별자들이 함께 쓴다.
     */
    private final List<ScopeRef> globals = new ArrayList<ScopeRef>();

    /**
     * Resolves a name starting at a level.
     * <p>
     * 단계부터 이름을 해석한다.
     *
     * @param level the level / 단계
     * @param name  the name / 이름
     * @return the reference, or null if the name must be looked up at run time / 참조. 실행할 때 이름으로 찾아야 하면 null
     */
    private ScopeRef resolve(Level level, String name) {
        int depth = 0;
        // 안쪽에서 바깥쪽으로 이름을 가진 단계를 찾는다.
        for (Level l = level; l != null; l = l.outer, depth++) {
            if (l.layout != null) {
                int slot = l.layout.indexOf(name);
                if (slot >= 0) {
                    return l.layout.ref(depth, slot);
                }
            }
            if (l.root != null) {
                return l.root == Root.GLOBAL ? global(depth) : null;
            }
        }
        return null;
    }

    /**
     * Returns the shared global reference of a depth.
     * <p>
     * 깊이의 공유 전역 참조를 반환한다.
     *
     * @param depth the depth / 깊이
     * @return the reference / 참조
     */
    private ScopeRef global(int depth) {
        // 필요한 깊이까지 채운다.
        while (globals.size() <= depth) {
            globals.add(new ScopeRef(globals.size(), null, -1));
        }
        return globals.get(depth);
    }

    /**
     * Nodes still to visit. A plain array stack keeps the walk cheap while the code is still interpreted at startup.
     * <p>
     * 아직 방문하지 않은 노드. 시작 때 코드가 아직 해석 실행되는 동안에도 순회가 싸도록 배열 스택을 쓴다.
     */
    private Node[] nodes = new Node[256];

    /**
     * The level of each pending node.
     * <p>
     * 대기 중인 노드마다의 단계.
     */
    private Level[] levels = new Level[256];

    /**
     * Number of pending nodes.
     * <p>
     * 대기 중인 노드 수.
     */
    private int pending;

    /**
     * Use the static methods.
     * <p>
     * 정적 메서드를 쓴다.
     */
    private ScopeResolver() {
    }

    /**
     * Resolves a parsed program.
     * <p>
     * 파싱한 프로그램을 해석한다.
     *
     * @param program the PROGRAM node / PROGRAM 노드
     * @param module  true for a module / 모듈이면 true
     * @param eval    true for eval code / eval 코드이면 true
     */
    static void resolveProgram(Node program, boolean module, boolean eval) {
        ScopeResolver r = new ScopeResolver();
        Level root = new Level(null, null, eval ? Root.UNKNOWN : Root.GLOBAL);
        Level top = root;
        if (module) {
            ScopeInfo scope = program.scope;
            List<String> names = new ArrayList<String>();
            addAll(names, scope.varNames);
            addAll(names, scope.lexNames);
            addFunctionNames(names, scope);
            scope.layout = layoutOf(names);
            top = new Level(root, scope.layout, null);
        } else if (eval) {
            // eval 코드의 최상위 선언 환경은 따로 있고 배치를 주지 않는다. 호출자의 환경은 알 수 없다.
            top = new Level(root, null, null);
        }
        r.pushList(program.list, top);
        r.run();
    }

    /**
     * Resolves a function made by the Function constructor, which closes over the global environment and has no binding for
     * its own name.
     * <p>
     * Function 생성자가 만든 함수를 해석한다. 전역 환경을 닫아 두며 자신의 이름 바인딩이 없다.
     *
     * @param function the FUNCTION node / FUNCTION 노드
     */
    static void resolveDynamicFunction(Node function) {
        ScopeResolver r = new ScopeResolver();
        r.function(function, new Level(null, null, Root.GLOBAL), true);
        r.run();
    }

    /**
     * Resolves a function whose trees were restored, inside the levels that surrounded it at the first resolution.
     * <p>
     * 트리를 복원한 함수를 첫 해석 때 둘러싼 단계 안에서 해석한다.
     *
     * @param function the FUNCTION node / FUNCTION 노드
     * @param outer    the level around the function, after the level of its own name / 함수 이름의 단계까지 지난 바깥 단계
     */
    static void resolveRestored(Node function, Level outer) {
        ScopeResolver r = new ScopeResolver();
        // 이름 단계는 outer 에 이미 있으므로 새로 만들지 않는다.
        r.function(function, outer, true);
        r.run();
    }

    /**
     * Creates a layout from a list of names.
     * <p>
     * 이름 목록으로 배치를 만든다.
     *
     * @param names the names / 이름들
     * @return the layout / 배치
     */
    private static ScopeLayout layoutOf(List<String> names) {
        return new ScopeLayout(names.toArray(new String[names.size()]), names.size());
    }

    /**
     * Adds the names of an array to a list.
     * <p>
     * 배열의 이름들을 목록에 더한다.
     *
     * @param names the list / 목록
     * @param more  the names / 이름들
     */
    private static void addAll(List<String> names, String[] more) {
        // 배열의 이름을 순서대로 넣는다.
        for (int i = 0; i < more.length; i++) {
            names.add(more[i]);
        }
    }

    /**
     * Adds the names of the function declarations of a scope.
     * <p>
     * 스코프의 함수 선언 이름을 더한다.
     *
     * @param names the list / 목록
     * @param scope the scope / 스코프
     */
    private static void addFunctionNames(List<String> names, ScopeInfo scope) {
        // 함수 선언의 이름을 순서대로 넣는다.
        for (int i = 0; i < scope.functions.length; i++) {
            names.add(scope.functions[i].a.name);
        }
    }

    /**
     * Creates the level of a block-like scope, attaching its layout to the scope description.
     * <p>
     * 블록 같은 스코프의 단계를 만들고 스코프 설명에 배치를 붙인다.
     *
     * @param scope the scope / 스코프
     * @param outer the enclosing level / 바깥 단계
     * @return the level / 단계
     */
    private static Level blockLevel(ScopeInfo scope, Level outer) {
        List<String> names = new ArrayList<String>();
        addAll(names, scope.lexNames);
        addFunctionNames(names, scope);
        scope.layout = layoutOf(names);
        return new Level(outer, scope.layout, null);
    }

    /**
     * Schedules a node.
     * <p>
     * 노드를 방문 대상에 넣는다.
     *
     * @param n     the node or null / 노드 또는 null
     * @param level its level / 단계
     */
    private void push(Node n, Level level) {
        if (n != null) {
            if (pending == nodes.length) {
                grow();
            }
            nodes[pending] = n;
            levels[pending] = level;
            pending++;
        }
    }

    /**
     * Schedules a list of nodes.
     * <p>
     * 노드 목록을 방문 대상에 넣는다.
     *
     * @param list  the nodes or null; elements may be null / 노드들 또는 null. 원소는 null 일 수 있다
     * @param level their level / 단계
     */
    private void pushList(Node[] list, Level level) {
        if (list != null) {
            // 원소를 하나씩 넣는다.
            for (int i = 0; i < list.length; i++) {
                push(list[i], level);
            }
        }
    }

    /**
     * Visits every pending node.
     * <p>
     * 대기 중인 모든 노드를 방문한다.
     */
    private void run() {
        // 스택이 빌 때까지 노드를 하나씩 꺼내 처리한다.
        while (pending > 0) {
            pending--;
            Node n = nodes[pending];
            Level level = levels[pending];
            nodes[pending] = null;
            visit(n, level);
        }
    }

    /**
     * Doubles the stack.
     * <p>
     * 스택을 두 배로 늘린다.
     */
    private void grow() {
        Node[] moreNodes = new Node[nodes.length * 2];
        System.arraycopy(nodes, 0, moreNodes, 0, nodes.length);
        nodes = moreNodes;
        Level[] moreLevels = new Level[levels.length * 2];
        System.arraycopy(levels, 0, moreLevels, 0, levels.length);
        levels = moreLevels;
    }

    /**
     * Visits one node: resolves identifiers, creates the levels of nodes that open a scope and schedules the children.
     * <p>
     * 노드 하나를 방문한다. 식별자를 해석하고, 스코프를 여는 노드의 단계를 만들고, 자식을 방문 대상에 넣는다.
     *
     * @param n     the node / 노드
     * @param level the level / 단계
     */
    private void visit(Node n, Level level) {
        switch (n.type) {
        case NodeType.IDENT:
            n.ref = resolve(level, n.name);
            return;
        case NodeType.FUNCTION:
            captured(level);
            function(n, level, false);
            return;
        case NodeType.FUNCTION_DECL:
            captured(level);
            push(n.a, level);
            // 선언은 이름을 위한 별도 환경이 없다.
            function(n.b, level, true);
            return;
        case NodeType.CLASS:
            captured(level);
            classNode(n, level);
            return;
        case NodeType.CALL:
            if (n.a.type == NodeType.IDENT && "eval".equals(n.a.name)) {
                // 직접 eval 의 코드는 클로저를 만들 수 있다.
                captured(level);
            }
            push(n.a, level);
            pushList(n.list, level);
            return;
        case NodeType.BLOCK: {
            Level inner = n.scope == null ? level : blockLevel(n.scope, level);
            pushList(n.list, inner);
            return;
        }
        case NodeType.FOR:
        case NodeType.FOR_IN:
        case NodeType.FOR_OF: {
            Level inner = n.scope == null ? level : blockLevel(n.scope, level);
            if (n.type == NodeType.FOR && n.scope != null) {
                // 안에서 클로저나 직접 eval 을 만나면 지운다.
                n.scope.noCapture = true;
                inner.loop = n.scope;
            }
            push(n.a, inner);
            push(n.b, inner);
            push(n.c, inner);
            push(n.d, inner);
            return;
        }
        case NodeType.SWITCH: {
            push(n.a, level);
            pushList(n.list, n.scope == null ? level : blockLevel(n.scope, level));
            return;
        }
        case NodeType.TRY:
            push(n.a, level);
            if (n.c != null) {
                Level inner = blockLevel(n.scope, level);
                push(n.b, inner);
                push(n.c, inner);
            }
            push(n.d, level);
            return;
        case NodeType.WITH:
            push(n.a, level);
            // with 의 객체 환경은 실행할 때 동적으로 표시되어 정적 결과를 쓰지 않는다.
            push(n.b, new Level(level, null, null));
            return;
        default:
            push(n.a, level);
            push(n.b, level);
            push(n.c, level);
            push(n.d, level);
            pushList(n.list, level);
        }
    }

    /**
     * Records that a closure or direct eval occurs inside the loops around a level.
     * <p>
     * 단계를 둘러싼 반복문들 안에 클로저나 직접 eval 이 있음을 기록한다.
     *
     * @param level the level of the closure / 클로저의 단계
     */
    private static void captured(Level level) {
        // 바깥 반복문 단계를 모두 표시한다.
        for (Level l = level; l != null; l = l.outer) {
            if (l.loop != null) {
                l.loop.noCapture = false;
            }
        }
    }

    /**
     * Visits a class: its own environment holds the class name; field initializers and static blocks get one more
     * environment.
     * <p>
     * 클래스를 방문한다. 클래스의 환경이 클래스 이름을 가지며 필드 초기화식과 static 블록은 환경이 하나 더 있다.
     *
     * @param n     the CLASS node / CLASS 노드
     * @param level the level / 단계
     */
    private void classNode(Node n, Level level) {
        List<String> names = new ArrayList<String>();
        if (n.name != null) {
            names.add(n.name);
        }
        Level classLevel = new Level(level, layoutOf(names), null);
        if (n.scope == null) {
            n.scope = new ScopeInfo();
        }
        n.scope.layout = classLevel.layout;
        push(n.a, classLevel);
        // 클래스 요소를 차례로 처리한다.
        for (int i = 0; i < n.list.length; i++) {
            Node m = n.list[i];
            if (m.type == NodeType.CLASS_STATIC_BLOCK) {
                List<String> blockNames = new ArrayList<String>();
                addAll(blockNames, m.scope.lexNames);
                addFunctionNames(blockNames, m.scope);
                addAll(blockNames, m.scope.varNames);
                m.scope.layout = layoutOf(blockNames);
                pushList(m.list, new Level(classLevel, m.scope.layout, null));
                continue;
            }
            push(m.a, classLevel);
            if (m.op == Op.PROP_FIELD) {
                // 필드 초기화식은 this 를 가진 별도 환경에서 평가한다.
                push(m.b, new Level(classLevel, null, null));
            } else {
                push(m.b, classLevel);
            }
        }
    }

    /**
     * Visits a function: the environment of its name (named function expressions), the function environment and, with
     * parameter expressions, a separate variable environment for the body.
     * <p>
     * 함수를 방문한다. 이름의 환경(이름 있는 함수 표현식), 함수 환경, 매개변수 식이 있으면 본문의 별도 변수 환경이 있다.
     *
     * @param n           the FUNCTION node / FUNCTION 노드
     * @param level       the enclosing level / 바깥 단계
     * @param declaration true if no environment holds the name / 이름을 가진 환경이 없으면 true
     */
    private void function(Node n, Level level, boolean declaration) {
        FunctionInfo info = n.fn;
        Level outer = level;
        if (!declaration && !info.arrow && !info.method && !info.classConstructor && info.name.length() > 0) {
            List<String> own = new ArrayList<String>();
            own.add(info.name);
            info.nameLayout = layoutOf(own);
            outer = new Level(level, info.nameLayout, null);
        }
        if (info.candidate instanceof DeferredFunction) {
            // 본문을 버리는 함수는 다시 해석할 때 쓸 바깥 단계를 남긴다.
            ((DeferredFunction) info.candidate).level = outer;
        }
        ScopeInfo scope = info.scope;
        List<String> names = new ArrayList<String>();
        addAll(names, info.paramNames);
        if (needsArguments(info)) {
            names.add("arguments");
        }
        List<String> bodyNames = info.hasParamExpressions ? new ArrayList<String>() : names;
        addAll(bodyNames, scope.varNames);
        addAll(bodyNames, scope.lexNames);
        addFunctionNames(bodyNames, scope);
        info.layout = layoutOf(names);
        Level functionLevel = new Level(outer, info.layout, null);
        Level body = functionLevel;
        if (info.hasParamExpressions) {
            info.varLayout = layoutOf(bodyNames);
            body = new Level(functionLevel, info.varLayout, null);
        }
        // 호출이 이름 조회 없이 칸에 값을 넣을 수 있게 칸 번호를 기록한다.
        info.paramSlots = slotsOf(info.layout, info.paramNames);
        ScopeLayout bodyLayout = info.hasParamExpressions ? info.varLayout : info.layout;
        info.varSlots = slotsOf(bodyLayout, scope.varNames);
        info.lexSlots = slotsOf(bodyLayout, scope.lexNames);
        info.functionSlots = new int[scope.functions.length];
        for (int i = 0; i < scope.functions.length; i++) { // 함수 선언의 칸을 찾는다.
            info.functionSlots[i] = bodyLayout.indexOf(scope.functions[i].a.name);
        }
        info.argumentsSlot = needsArguments(info) ? info.layout.indexOf("arguments") : -1;
        pushList(info.params, functionLevel);
        push(info.body, body);
    }

    /**
     * Returns the slot of each name.
     * <p>
     * 이름마다의 칸을 반환한다.
     *
     * @param layout the layout that has all the names / 모든 이름을 가진 배치
     * @param names  the names / 이름들
     * @return the slots / 칸 번호들
     */
    private static int[] slotsOf(ScopeLayout layout, String[] names) {
        int[] slots = new int[names.length];
        // 이름을 하나씩 찾는다.
        for (int i = 0; i < names.length; i++) {
            slots[i] = layout.indexOf(names[i]);
        }
        return slots;
    }

    /**
     * Mirrors the interpreter's decision to create an <code>arguments</code> object.
     * <p>
     * 인터프리터가 <code>arguments</code> 객체를 만드는 판단을 그대로 따른다.
     *
     * @param info the function / 함수
     * @return true if the function environment declares arguments / 함수 환경이 arguments 를 선언하면 true
     */
    private static boolean needsArguments(FunctionInfo info) {
        if (info.arrow || !(info.usesArguments || info.hasDirectEval)) {
            return false;
        }
        ScopeInfo scope = info.scope;
        // 매개변수, 렉시컬 선언, 함수 선언이 arguments 를 가리면 만들지 않는다.
        for (int i = 0; i < info.paramNames.length; i++) {
            if ("arguments".equals(info.paramNames[i])) {
                return false;
            }
        }
        for (int i = 0; i < scope.lexNames.length; i++) { // 렉시컬 선언이 가리는지 확인한다.
            if ("arguments".equals(scope.lexNames[i])) {
                return false;
            }
        }
        for (int i = 0; i < scope.functions.length; i++) { // 함수 선언이 가리는지 확인한다.
            if ("arguments".equals(scope.functions[i].a.name)) {
                return false;
            }
        }
        return true;
    }
}
