package org.duckdns.hjow.swingwebpanel.js;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

/**
 * A realm (ECMA-262 6th edition 8.2): a global object together with a complete, independent set of built-in objects.
 * One realm is created per web page by the host. This class is the host-facing facade of the engine and the registry of the
 * intrinsic objects that built-ins and the interpreter need.
 * <p>
 * Built-in authors: create functions with {@link #newFunction(String, int, NativeFunction.Call)}, attach them with
 * {@link #method(JsObject, String, int, NativeFunction.Call)}, throw errors with {@link JsException}, look up prototypes
 * with the getters of this class or {@link #getIntrinsic(String)}, and install whole groups through a
 * {@link BuiltinInstaller}.
 * <p>
 * realm (ECMA-262 6판 8.2): 전역 객체와 독립적이고 완전한 내장 객체 집합. 호스트가 웹 페이지마다 realm 하나를 만든다.
 * 이 클래스는 엔진의 호스트용 창구이며, 내장 객체와 인터프리터가 필요로 하는 내장(intrinsic) 객체의 등록부이다.
 * <p>
 * 내장 객체 작성자: {@link #newFunction(String, int, NativeFunction.Call)} 로 함수를 만들고
 * {@link #method(JsObject, String, int, NativeFunction.Call)} 로 붙이며, 오류는 {@link JsException} 으로 던지고,
 * 프로토타입은 이 클래스의 getter 나 {@link #getIntrinsic(String)} 으로 찾고, 묶음 설치는 {@link BuiltinInstaller} 로 한다.
 */
public class JsRealm {

    /**
     * System property naming the optional global provider class. Embedders and tests can point it at another provider or an absent class.
     * <p>
     * 선택 전역 공급자 클래스 이름을 지정하는 시스템 속성. 포함하는 쪽과 시험은 다른 공급자나 없는 클래스로 바꿀 수 있다.
     */
    public static final String OPTIONAL_PROVIDER_PROPERTY = "swingwebpanel.wasm.provider";

    /**
     * Default optional provider: the WebAssembly JavaScript binding of the optional module.
     * <p>
     * 기본 선택 공급자: 선택 모듈의 WebAssembly JavaScript 바인딩.
     */
    public static final String DEFAULT_OPTIONAL_PROVIDER = "org.duckdns.hjow.swingwebpanel.wasm.js.WasmJsProvider";

    /**
     * The global object.
     * <p>
     * 전역 객체.
     */
    private final JsObject globalObject;

    /**
     * Host WebAssembly compilation policy, or null for no restriction.
     * 호스트 WebAssembly 컴파일 정책. 제한이 없으면 null.
     */
    private WasmCompilationPolicy wasmCompilationPolicy;

    /** Host adapter for WebAssembly streaming, or null. / WebAssembly 스트리밍용 호스트 어댑터 또는 null. */
    private WasmResponseAdapter wasmResponseAdapter;

    /**
     * Set when the host discards the realm, so asynchronous completions can stop.
     * 호스트가 realm 을 폐기할 때 설정되어 비동기 완료 작업이 멈출 수 있다.
     */
    private volatile boolean discarded;

    /**
     * Host identity of the agent cluster, shared by realms that may exchange agent-shared values.
     * 에이전트 공유 값을 주고받을 수 있는 realm 들이 공유하는 에이전트 클러스터의 호스트 식별자.
     */
    private Object agentCluster;

    /**
     * The global this binding, which can be supplied by a host.
     * <p>
     * 호스트가 지정할 수 있는 전역 this 바인딩.
     */
    private final JsObject globalThisValue;

    /**
     * The intrinsic %ObjectPrototype% object of this realm.
     * <p>
     * 이 realm 의 내장 객체 %ObjectPrototype%.
     */
    private final JsObject objectPrototype;

    /**
     * The intrinsic %FunctionPrototype% object of this realm.
     * <p>
     * 이 realm 의 내장 객체 %FunctionPrototype%.
     */
    private final JsObject functionPrototype;

    /**
     * The intrinsic %ArrayPrototype% object of this realm.
     * <p>
     * 이 realm 의 내장 객체 %ArrayPrototype%.
     */
    private final JsObject arrayPrototype;

    /**
     * The intrinsic %StringPrototype% object of this realm.
     * <p>
     * 이 realm 의 내장 객체 %StringPrototype%.
     */
    private final JsObject stringPrototype;

    /**
     * The intrinsic %NumberPrototype% object of this realm.
     * <p>
     * 이 realm 의 내장 객체 %NumberPrototype%.
     */
    private final JsObject numberPrototype;

    /**
     * The intrinsic %BigInt.prototype% object of this realm.
     * <p>
     * 이 realm 의 내장 객체 %BigInt.prototype%.
     */
    private final JsObject bigIntPrototype;

    /**
     * The intrinsic %BooleanPrototype% object of this realm.
     * <p>
     * 이 realm 의 내장 객체 %BooleanPrototype%.
     */
    private final JsObject booleanPrototype;

    /**
     * The intrinsic %SymbolPrototype% object of this realm.
     * <p>
     * 이 realm 의 내장 객체 %SymbolPrototype%.
     */
    private final JsObject symbolPrototype;

    /**
     * The intrinsic %IteratorPrototype% object of this realm.
     * <p>
     * 이 realm 의 내장 객체 %IteratorPrototype%.
     */
    private final JsObject iteratorPrototype;

    /**
     * Prototypes of the native error types (the ERROR entry is %ErrorPrototype%).
     * <p>
     * 기본 오류 형식의 프로토타입(ERROR 항목이 %ErrorPrototype%).
     */
    private final Map<ErrorKind, JsObject> errorPrototypes = new EnumMap<ErrorKind, JsObject>(ErrorKind.class);

    /**
     * Named intrinsic objects registered by built-in groups (for example "%IteratorPrototype%").
     * <p>
     * 내장 묶음이 등록한 이름 있는 내장 객체(예: "%IteratorPrototype%").
     */
    private final Map<String, JsObject> intrinsics = new HashMap<String, JsObject>();

    /**
     * Global symbol registry used by Symbol.for and Symbol.keyFor.
     * <p>
     * Symbol.for, Symbol.keyFor 가 쓰는 전역 심볼 레지스트리.
     */
    private final Map<String, JsSymbol> symbolRegistry = new HashMap<String, JsSymbol>();

    /**
     * Execution limits and cancellation.
     * <p>
     * 실행 제한과 취소.
     */
    private final ExecutionLimits limits = new ExecutionLimits();

    /**
     * The optimization groups of this realm.
     * <p>
     * 이 realm 의 최적화 묶음.
     */
    private final JsOptimizations optimizations = new JsOptimizations();

    /**
     * The queue of microtasks.
     * <p>
     * 마이크로태스크 큐.
     */
    private volatile JobQueue jobQueue = new SimpleJobQueue();

    /** Whether a script on this agent may block in Atomics.wait. / 이 에이전트에서 Atomics.wait로 차단할 수 있는지 여부. */
    private boolean atomicsWaitAllowed = true;

    /** Host task scheduler for jobs from other agents and timers. / 외부 에이전트와 타이머의 작업을 받는 호스트 스케줄러. */
    private volatile Executor externalJobExecutor;

    /**
     * WeakRef targets kept alive through construction and dereferencing in the current task.
     * <p>
     * 현재 작업에서 WeakRef를 만들거나 역참조할 때 살아 있게 유지하는 대상.
     */
    private final List<JsValue> weakKeepAlive = new ArrayList<JsValue>();

    /**
     * The module loader hook (null if not set).
     * <p>
     * 모듈 로더 연결(지정하지 않았으면 null).
     */
    private ModuleLoader moduleLoader;

    /** Whether this host can load modules through import(). / 호스트가 import()를 통해 모듈을 불러올 수 있는지 여부. */
    private boolean dynamicImportEnabled = true;

    /** Whether Promise job callbacks preserve HTML host state. / Promise 작업 콜백의 HTML 호스트 상태 보존 여부. */
    private boolean htmlJobCallbacks;

    /**
     * The console hook (defaults to standard output).
     * <p>
     * 콘솔 연결(기본값은 표준 출력).
     */
    private ConsoleHook console = new ConsoleHook() {
        public void message(String level, String text) {
            if ("error".equals(level) || "warn".equals(level)) {
                System.err.println(text);
            } else {
                System.out.println(text);
            }
        }
    };

    /**
     * The name of the script that made the latest call of a native function (see {@link #setCallSite(String, int, int)}).
     * <p>
     * 기본 함수를 마지막으로 호출한 스크립트의 이름({@link #setCallSite(String, int, int)} 참조).
     */
    private String callSourceName = "";

    /**
     * The line of the latest call of a native function, or 0.
     * <p>
     * 기본 함수의 마지막 호출의 줄. 없으면 0.
     */
    private int callLine;

    /**
     * The column of the latest call of a native function, or 0.
     * <p>
     * 기본 함수의 마지막 호출의 열. 없으면 0.
     */
    private int callColumn;

    /**
     * The interpreter (created on first use).
     * <p>
     * 인터프리터(처음 쓸 때 만든다).
     */
    private org.duckdns.hjow.swingwebpanel.js.interp.Interpreter interpreter;

    /** Decides whether this realm can compile strings supplied by scripts. / 이 realm에서 스크립트가 제공한 문자열의 컴파일을 허용할지 결정한다. */
    private StringCompilationPolicy stringCompilationPolicy;

    /** The host decision for a dynamic JavaScript compilation. / 동적 JavaScript 컴파일에 대한 호스트 판정이다. */
    public interface StringCompilationPolicy {
        /** Checks source before it is parsed. / 파싱 전 원문을 검사한다.
         * @param source source supplied by the script / 스크립트가 제공한 원문
         * @return true when permitted / 허용하면 true */
        boolean permits(String source);
    }

    /**
     * Creates a realm with the fundamental prototype objects but without any built-in library.
     * Built-ins are added by {@link BuiltinInstaller}s (see the subclass or factory that creates fully initialised realms).
     * <p>
     * 기본 프로토타입 객체는 있으나 내장 라이브러리는 없는 realm 을 만든다. 내장 객체는 {@link BuiltinInstaller} 가 추가한다
     * (완전히 초기화된 realm 을 만드는 하위 클래스나 팩터리를 참조).
     */
    public JsRealm() {
        this(null);
    }

    /**
     * Creates the realm and chooses the global this value before installing built-ins.
     * <p>
     * realm을 만들고 내장 객체를 설치하기 전에 전역 this 값을 정한다.
     *
     * @param hostThis host-provided this value, or null to use the global object / 호스트의 this 값. null이면 전역 객체
     */
    private JsRealm(JsObject hostThis) {
        objectPrototype = new JsObject(null);
        functionPrototype = new NativeFunction(this, objectPrototype, "", 0, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                return Js.UNDEFINED;
            }
        }, null);
        setIntrinsic("%Object.prototype%", objectPrototype);
        setIntrinsic("%Function.prototype%", functionPrototype);
        arrayPrototype = new JsArray(objectPrototype);
        stringPrototype = new JsStringObject(objectPrototype, "");
        numberPrototype = new JsPrimitiveObject(objectPrototype, JsNumber.ZERO, "Number");
        bigIntPrototype = new JsObject(objectPrototype);
        booleanPrototype = new JsPrimitiveObject(objectPrototype, JsBoolean.FALSE, "Boolean");
        symbolPrototype = new JsObject(objectPrototype);
        JsObject errorProto = new JsObject(objectPrototype);
        errorPrototypes.put(ErrorKind.ERROR, errorProto);
        ErrorKind[] kinds = ErrorKind.values();
        // 기본 오류 형식마다 Error.prototype 을 상속하는 프로토타입을 만든다.
        for (int i = 0; i < kinds.length; i++) {
            if (kinds[i] != ErrorKind.ERROR) {
                errorPrototypes.put(kinds[i], new JsObject(errorProto));
            }
        }
        globalObject = new GlobalObject(objectPrototype);
        globalThisValue = hostThis == null ? globalObject : hostThis;
        // %IteratorPrototype% 은 [Symbol.iterator]() 가 자기 자신을 돌려주는 모든 이터레이터의 공통 조상이다.
        iteratorPrototype = new JsObject(objectPrototype);
        method(iteratorPrototype, WellKnownSymbols.ITERATOR, 0, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                return thisValue;
            }
        });
        setIntrinsic("%IteratorPrototype%", iteratorPrototype);
    }

    /**
     * The names that a host gives to the global object besides its properties (the named properties of the <code>Window</code> object of a
     * page: the ids of its elements and the names of some of them). A name is looked up only if the global object and its prototype chain
     * do not have it, so a property that exists (a variable, a function, a built-in) is never hidden, and a script that declares a variable
     * with such a name gets its own property.
     * <p>
     * 호스트가 전역 객체에 프로퍼티 외에 주는 이름(페이지의 <code>Window</code> 객체의 이름 있는 프로퍼티: 요소의 id 와 일부 요소의 name). 전역 객체와 그 프로토타입 체인에 이름이
     * 없을 때만 찾으므로 있는 프로퍼티(변수, 함수, 내장 객체)는 가려지지 않고, 그런 이름으로 변수를 선언하는 스크립트는 자신의 프로퍼티를 얻는다.
     */
    public interface NamedGlobals {
        /**
         * Looks a name up.
         * <p>
         * 이름을 찾는다.
         *
         * @param name the name / 이름
         * @return the value, or null if the host has nothing under the name / 값. 호스트에 그 이름이 없으면 null
         */
        JsValue lookup(String name);
    }

    /**
     * The global object: an ordinary object that falls back to the {@link NamedGlobals} of the host for a name that nothing else has.
     * <p>
     * 전역 객체: 다른 곳에 없는 이름은 호스트의 {@link NamedGlobals} 로 돌아가는 보통 객체.
     */
    private final class GlobalObject extends JsObject {
        /**
         * Creates the global object.
         * <p>
         * 전역 객체를 만든다.
         *
         * @param proto the prototype / 프로토타입
         */
        GlobalObject(JsObject proto) {
            super(proto);
        }

        /**
         * Tells whether the global object has a property or the host has a name.
         * <p>
         * 전역 객체에 프로퍼티가 있거나 호스트에 이름이 있는지 알려 준다.
         *
         * @param key the key / 키
         * @return true if it is found / 찾으면 true
         */
        public boolean hasProperty(Object key) {
            if (super.hasProperty(key)) {
                return true;
            }
            NamedGlobals named = namedGlobals;
            return named != null && key instanceof String && named.lookup((String) key) != null;
        }

        /**
         * Returns the value of a property, or what the host has under the name if nothing else has it.
         * <p>
         * 프로퍼티의 값을 반환하며 다른 곳에 없으면 호스트가 그 이름으로 가진 것을 반환한다.
         *
         * @param key      the key / 키
         * @param receiver the receiver / receiver
         * @return the value / 값
         */
        public JsValue get(Object key, JsValue receiver) {
            JsValue value = super.get(key, receiver);
            NamedGlobals named = namedGlobals;
            // 값이 undefined 이고 호스트의 이름 조회가 있으면 프로퍼티가 정말 없는지 확인한 뒤 호스트에 묻는다.
            if (!value.isUndefined() || named == null || !(key instanceof String) || super.hasProperty(key)) {
                return value;
            }
            JsValue found = named.lookup((String) key);
            return found == null ? value : found;
        }
    }

    /**
     * Sets the names that the host gives to the global object (see {@link NamedGlobals}); null removes them.
     * <p>
     * 호스트가 전역 객체에 주는 이름을 정한다({@link NamedGlobals} 참조). null 이면 없앤다.
     *
     * @param named the lookup or null / 이름 조회. 없으면 null
     */
    public void setNamedGlobals(NamedGlobals named) {
        this.namedGlobals = named;
    }

    /**
     * The names that the host gives to the global object, or null.
     * <p>
     * 호스트가 전역 객체에 주는 이름. 없으면 null.
     */
    private volatile NamedGlobals namedGlobals;

    /**
     * Returns the common ancestor of all iterator prototypes and the standard Iterator.prototype.
     * Also registered as the intrinsic "%IteratorPrototype%".
     * <p>
     * 모든 이터레이터 프로토타입의 공통 조상이자 표준 Iterator.prototype을 반환한다.
     * 내장 객체 "%IteratorPrototype%" 으로도 등록되어 있다.
     *
     * @return the iterator prototype / 이터레이터 프로토타입
     */
    public JsObject getIteratorPrototype() {
        return iteratorPrototype;
    }

    /**
     * Returns the global object.
     * <p>
     * 전역 객체를 반환한다.
     *
     * @return the global object / 전역 객체
     */
    public JsObject getGlobalObject() {
        return globalObject;
    }

    /**
     * Returns the value used for the global this binding and the initial globalThis property.
     * <p>
     * 전역 this 바인딩과 globalThis 속성의 초기값에 쓰는 객체를 반환한다.
     *
     * @return the realm's global this value / realm의 전역 this 값
     */
    public JsObject getGlobalThisValue() {
        return globalThisValue;
    }

    /**
     * Returns %ObjectPrototype%.
     * <p>
     * %ObjectPrototype% 을 반환한다.
     *
     * @return Object.prototype / Object.prototype
     */
    public JsObject getObjectPrototype() {
        return objectPrototype;
    }

    /**
     * Returns %FunctionPrototype%.
     * <p>
     * %FunctionPrototype% 을 반환한다.
     *
     * @return Function.prototype / Function.prototype
     */
    public JsObject getFunctionPrototype() {
        return functionPrototype;
    }

    /**
     * Returns %ArrayPrototype%.
     * <p>
     * %ArrayPrototype% 을 반환한다.
     *
     * @return Array.prototype / Array.prototype
     */
    public JsObject getArrayPrototype() {
        return arrayPrototype;
    }

    /**
     * Returns %StringPrototype%.
     * <p>
     * %StringPrototype% 을 반환한다.
     *
     * @return String.prototype / String.prototype
     */
    public JsObject getStringPrototype() {
        return stringPrototype;
    }

    /**
     * Returns %NumberPrototype%.
     * <p>
     * %NumberPrototype% 을 반환한다.
     *
     * @return Number.prototype / Number.prototype
     */
    public JsObject getNumberPrototype() {
        return numberPrototype;
    }

    /**
     * Returns %BigInt.prototype%.
     * <p>
     * %BigInt.prototype% 을 반환한다.
     *
     * @return BigInt.prototype / BigInt.prototype
     */
    public JsObject getBigIntPrototype() {
        return bigIntPrototype;
    }

    /**
     * Returns %BooleanPrototype%.
     * <p>
     * %BooleanPrototype% 을 반환한다.
     *
     * @return Boolean.prototype / Boolean.prototype
     */
    public JsObject getBooleanPrototype() {
        return booleanPrototype;
    }

    /**
     * Returns %SymbolPrototype%.
     * <p>
     * %SymbolPrototype% 을 반환한다.
     *
     * @return Symbol.prototype / Symbol.prototype
     */
    public JsObject getSymbolPrototype() {
        return symbolPrototype;
    }

    /**
     * Returns the prototype of a native error type (the prototype of Error itself for {@link ErrorKind#ERROR}).
     * <p>
     * 기본 오류 형식의 프로토타입을 반환한다({@link ErrorKind#ERROR} 는 Error 자신의 프로토타입).
     *
     * @param kind the error kind / 오류 종류
     * @return the prototype / 프로토타입
     */
    public JsObject getErrorPrototype(ErrorKind kind) {
        return errorPrototypes.get(kind);
    }

    /**
     * Registers (or replaces) a named intrinsic object, for example "%IteratorPrototype%".
     * <p>
     * 이름 있는 내장 객체를 등록한다(이미 있으면 교체). 예: "%IteratorPrototype%".
     *
     * @param name the name including the percent signs / 퍼센트 기호를 포함한 이름
     * @param obj  the object / 객체
     */
    public void setIntrinsic(String name, JsObject obj) {
        intrinsics.put(name, obj);
    }

    /**
     * Returns a named intrinsic object or null if none is registered.
     * <p>
     * 이름 있는 내장 객체를 반환한다. 등록된 것이 없으면 null.
     *
     * @param name the name including the percent signs / 퍼센트 기호를 포함한 이름
     * @return the object or null / 객체 또는 null
     */
    public JsObject getIntrinsic(String name) {
        return intrinsics.get(name);
    }

    /**
     * Returns the global symbol registry entry for a key, creating it if needed (Symbol.for).
     * <p>
     * 키에 해당하는 전역 심볼 레지스트리 항목을 반환한다. 없으면 만든다(Symbol.for).
     *
     * @param key the registry key / 레지스트리 키
     * @return the registered symbol / 등록된 심볼
     */
    public JsSymbol symbolFor(String key) {
        JsSymbol s = symbolRegistry.get(key);
        if (s == null) {
            s = new JsSymbol(key, key);
            symbolRegistry.put(key, s);
        }
        return s;
    }

    // ------------------------------------------------------------------ factories and helpers for built-ins

    /**
     * Creates an ordinary object with Object.prototype.
     * <p>
     * Object.prototype 을 프로토타입으로 갖는 일반 객체를 만든다.
     *
     * @return a new object / 새 객체
     */
    public JsObject newObject() {
        return new JsObject(objectPrototype);
    }

    /**
     * Creates an empty array with Array.prototype.
     * <p>
     * Array.prototype 을 프로토타입으로 갖는 빈 배열을 만든다.
     *
     * @return a new array / 새 배열
     */
    public JsArray newArray() {
        return new JsArray(arrayPrototype);
    }

    /**
     * Creates an array holding the given elements.
     * <p>
     * 주어진 요소를 담은 배열을 만든다.
     *
     * @param elements the elements / 요소들
     * @return a new array / 새 배열
     */
    public JsArray newArray(JsValue[] elements) {
        JsValue[] copy = new JsValue[elements.length];
        System.arraycopy(elements, 0, copy, 0, elements.length);
        return new JsArray(arrayPrototype, copy);
    }

    /**
     * Creates an array holding the elements of a list.
     * <p>
     * 목록의 요소를 담은 배열을 만든다.
     *
     * @param elements the elements / 요소들
     * @return a new array / 새 배열
     */
    public JsArray newArray(List<? extends JsValue> elements) {
        return newArray(elements.toArray(new JsValue[elements.size()]));
    }

    /**
     * Creates a native function with this realm's Function.prototype.
     * <p>
     * 이 realm 의 Function.prototype 을 쓰는 네이티브 함수를 만든다.
     *
     * @param name   function name / 함수 이름
     * @param length expected number of arguments / 기대 인수 개수
     * @param call   the behaviour / 동작
     * @return the function / 함수
     */
    public NativeFunction newFunction(String name, int length, NativeFunction.Call call) {
        return new NativeFunction(this, name, length, call);
    }

    /**
     * Creates a native function and defines it on an object as a built-in method (writable, non-enumerable, configurable).
     * For symbol-keyed methods pass the symbol as key; the function name is then "[description]".
     * <p>
     * 네이티브 함수를 만들어 내장 메서드(writable, 열거 불가, configurable)로 객체에 정의한다.
     * 심볼 키 메서드는 키에 심볼을 넘기며 함수 이름은 "[설명]" 이 된다.
     *
     * @param target the object receiving the method / 메서드를 받을 객체
     * @param key    the key: a String or a {@link JsSymbol} / 키: String 또는 {@link JsSymbol}
     * @param length expected number of arguments / 기대 인수 개수
     * @param call   the behaviour / 동작
     * @return the function / 함수
     */
    public NativeFunction method(JsObject target, Object key, int length, NativeFunction.Call call) {
        String name = key instanceof JsSymbol ? "[" + ((JsSymbol) key).getDescription() + "]" : (String) key;
        NativeFunction f = new NativeFunction(this, name, length, call);
        target.defineBuiltin(key, f);
        return f;
    }

    /**
     * Defines a read-only accessor property (getter only; non-enumerable, configurable) such as <code>Map.prototype.size</code>.
     * <p>
     * 읽기 전용 접근자 프로퍼티(getter 만, 열거 불가, configurable)를 정의한다. 예: <code>Map.prototype.size</code>.
     *
     * @param target the object / 객체
     * @param key    the key / 키
     * @param call   the getter behaviour / getter 동작
     * @return the getter function / getter 함수
     */
    public NativeFunction getter(JsObject target, Object key, NativeFunction.Call call) {
        String name = "get " + (key instanceof JsSymbol ? "[" + ((JsSymbol) key).getDescription() + "]" : (String) key);
        NativeFunction f = new NativeFunction(this, name, 0, call);
        target.defineOwnProperty(key, PropertyDescriptor.accessor(f, null, false, true));
        return f;
    }

    // ------------------------------------------------------------------ host API

    /**
     * Creates a realm with the complete standard built-in library installed (the normal way to get a ready-to-use realm).
     * <p>
     * 완전한 표준 내장 라이브러리가 설치된 realm 을 만든다(바로 쓸 수 있는 realm 을 얻는 일반적인 방법).
     *
     * @return the new realm / 새 realm
     */
    public static JsRealm create() {
        return create(null);
    }

    /**
     * Creates a complete realm with a host-provided global this value, such as a browsing context's window proxy.
     * Global identifier and declaration operations use the realm's global object.
     * <p>
     * 브라우징 문맥의 창 프록시 같은 호스트의 전역 this 값으로 완전한 realm을 만든다.
     * 전역 식별자 조회와 선언에는 realm의 전역 객체를 쓴다.
     *
     * @param hostThis host-provided this value, or null to use the global object / 호스트의 this 값. null이면 전역 객체
     * @return the new realm / 새 realm
     */
    public static JsRealm create(JsObject hostThis) {
        JsRealm r = new JsRealm(hostThis);
        org.duckdns.hjow.swingwebpanel.js.builtins.StandardBuiltins.installAll(r);
        installOptionalGlobals(r);
        // 내장 객체는 자기 프로퍼티 표를 쓰게 두고, 이후에 만드는 객체부터 shape 를 허용한다.
        r.optimizations.attach(r.objectPrototype);
        return r;
    }

    /**
     * Installs the optional provider named by {@link #OPTIONAL_PROVIDER_PROPERTY}
     * when its class is available. A missing class, a failing constructor, a
     * failing static initializer or a missing dependency all leave the standard
     * realm untouched.
     * <p>
     * {@link #OPTIONAL_PROVIDER_PROPERTY} 가 지정한 선택 공급자를 클래스가 있을 때만
     * 설치한다. 클래스 없음, 생성자·정적 초기화 실패, 의존 클래스 없음은 모두 표준
     * realm 을 그대로 둔다.
     *
     * @param realm realm being created / 만드는 중인 realm
     */
    private static void installOptionalGlobals(JsRealm realm) {
        String className = System.getProperty(OPTIONAL_PROVIDER_PROPERTY, DEFAULT_OPTIONAL_PROVIDER);
        try {
            Class<?> providerClass = Class.forName(className, true, JsRealm.class.getClassLoader());
            OptionalGlobalProvider provider = (OptionalGlobalProvider) providerClass.newInstance();
            provider.install(realm);
        } catch (ClassNotFoundException absent) {
            // 선택 JAR 이 없다: 표준 전역만 쓴다.
        } catch (Exception failure) {
            // 공급자를 초기화할 수 없으면 표준 realm 으로 계속한다.
        } catch (LinkageError failure) {
            // 공급자의 의존 클래스가 없어도 표준 realm 으로 계속한다.
        }
    }

    /**
     * Returns the execution limits and the cancellation switch of this realm.
     * <p>
     * 이 realm 의 실행 제한과 취소 스위치를 반환한다.
     *
     * @return the limits / 제한
     */
    public ExecutionLimits getLimits() {
        return limits;
    }

    /**
     * Returns the optimization groups of this realm. They never change what a script observes; turning them off is a
     * diagnostic used to compare both settings.
     * <p>
     * 이 realm 의 최적화 묶음을 반환한다. 묶음은 스크립트가 관찰하는 결과를 바꾸지 않으며, 끄는 것은 두 설정을 비교하기 위한 진단 수단이다.
     *
     * @return the optimization setting / 최적화 설정
     */
    public JsOptimizations getOptimizations() {
        return optimizations;
    }

    /**
     * Returns the interpreter of this realm, creating it on first use.
     * <p>
     * 이 realm 의 인터프리터를 반환한다. 처음 쓸 때 만든다.
     *
     * @return the interpreter / 인터프리터
     */
    public org.duckdns.hjow.swingwebpanel.js.interp.Interpreter getInterpreter() {
        if (interpreter == null) {
            interpreter = new org.duckdns.hjow.swingwebpanel.js.interp.Interpreter(this);
        }
        return interpreter;
    }

    /** Installs a host policy for eval, dynamic functions and other script-supplied source.
     * eval, 동적 함수 및 스크립트가 제공한 다른 소스용 호스트 정책을 설치한다.
     * @param policy host policy, or null to permit all dynamic compilation / 호스트 정책. 모든 동적 컴파일을 허용하려면 null */
    public void setStringCompilationPolicy(StringCompilationPolicy policy) {
        stringCompilationPolicy = policy;
    }

    /**
     * Host policy for WebAssembly compilation (Content Security Policy).
     * WebAssembly 컴파일을 위한 호스트 정책(Content Security Policy)이다.
     */
    public interface WasmCompilationPolicy {
        /**
         * Tells whether compilation is permitted; a blocked call may also have
         * reported its violation before returning false.
         * 컴파일이 허용되는지 알려 준다. 차단 시에는 false 를 반환하기 전에 위반을
         * 보고할 수 있다.
         *
         * @return true when compilation is allowed / 허용되면 true
         */
        boolean permitsCompilation();
    }

    /**
     * Installs the WebAssembly compilation policy.
     * WebAssembly 컴파일 정책을 설치한다.
     *
     * @param policy host policy, or null to permit all compilation / 호스트 정책. 모두 허용하려면 null
     */
    public void setWasmCompilationPolicy(WasmCompilationPolicy policy) {
        wasmCompilationPolicy = policy;
    }

    /**
     * Host view of a Fetch {@code Response} used by WebAssembly streaming compilation (WebAssembly Web API).
     * WebAssembly 스트리밍 컴파일이 쓰는 Fetch {@code Response} 의 호스트 보기다(WebAssembly Web API).
     */
    public interface WasmResponse {
        /** Returns the value of the Content-Type header. / Content-Type 헤더 값을 반환한다.
         * @return header value, or null when absent / 헤더 값. 없으면 null */
        String contentType();

        /** Tells whether the response is CORS-same-origin. / 응답이 CORS-same-origin 인지 알려 준다.
         * @return true when readable by the document / 문서가 읽을 수 있으면 true */
        boolean isCorsSameOrigin();

        /** Returns the HTTP status. / HTTP 상태를 반환한다.
         * @return status / 상태 */
        int status();

        /**
         * Consumes the body as an ArrayBuffer following the Fetch "consume body" rules.
         * Fetch 의 "consume body" 규칙대로 본문을 ArrayBuffer 로 소비한다.
         *
         * @return promise of an ArrayBuffer / ArrayBuffer 의 프라미스
         */
        JsValue arrayBuffer();
    }

    /**
     * Recognizes host {@code Response} platform objects.
     * 호스트의 {@code Response} 플랫폼 객체를 알아본다.
     */
    public interface WasmResponseAdapter {
        /** Returns the host view of a Response. / Response 의 호스트 보기를 반환한다.
         * @param value script value / 스크립트 값
         * @return view, or null when the value is not a Response / 보기. Response 가 아니면 null */
        WasmResponse adapt(JsValue value);
    }

    /** Installs the adapter for streaming compilation. / 스트리밍 컴파일용 어댑터를 설치한다.
     * @param adapter host adapter or null / 호스트 어댑터 또는 null */
    public void setWasmResponseAdapter(WasmResponseAdapter adapter) {
        wasmResponseAdapter = adapter;
    }

    /** Returns the streaming adapter. / 스트리밍 어댑터를 반환한다.
     * @return adapter or null / 어댑터 또는 null */
    public WasmResponseAdapter getWasmResponseAdapter() {
        return wasmResponseAdapter;
    }

    /**
     * Marks the realm as discarded; pending callbacks should not run afterwards.
     * realm 을 폐기로 표시한다. 이후 대기 중 콜백은 실행하지 않아야 한다.
     */
    public void discard() {
        discarded = true;
    }

    /**
     * Tells whether the host discarded the realm.
     * 호스트가 realm 을 폐기했는지 알려 준다.
     *
     * @return true after {@link #discard()} / {@link #discard()} 뒤에는 true
     */
    public boolean isDiscarded() {
        return discarded;
    }

    /**
     * Sets the agent cluster identity.
     * 에이전트 클러스터 식별자를 지정한다.
     *
     * @param cluster shared identity object or null / 공유 식별자 객체 또는 null
     */
    public void setAgentCluster(Object cluster) {
        this.agentCluster = cluster;
    }

    /**
     * Returns the agent cluster identity.
     * 에이전트 클러스터 식별자를 반환한다.
     *
     * @return identity object or null / 식별자 객체 또는 null
     */
    public Object getAgentCluster() {
        return agentCluster;
    }

    /**
     * Returns the WebAssembly compilation policy.
     * WebAssembly 컴파일 정책을 반환한다.
     *
     * @return policy or null / 정책 또는 null
     */
    public WasmCompilationPolicy getWasmCompilationPolicy() {
        return wasmCompilationPolicy;
    }

    /** Applies the host policy before script-supplied source is parsed.
     * 스크립트가 제공한 소스를 파싱하기 전에 호스트 정책을 적용한다.
     * @param source the source to be compiled / 컴파일할 원문
     * @throws JsException if the host denies compilation / 호스트가 컴파일을 거부한 경우 */
    public void checkStringCompilation(String source) {
        // 호스트가 문자열 컴파일을 제한하는 realm에서만 EvalError를 던진다.
        if (stringCompilationPolicy != null && !stringCompilationPolicy.permits(source)) {
            throw new JsException(ErrorKind.EVAL_ERROR, "Refused to compile a string under the host policy");
        }
    }

    /**
     * Parses and runs a script in the global scope. Syntax errors and uncaught script exceptions are thrown as
     * {@link JsException}; an aborted run (limits, cancellation) throws {@link ScriptAbortedException}.
     * Must be called on the thread that owns the realm.
     * <p>
     * 전역 스코프에서 스크립트를 파싱하고 실행한다. 구문 오류와 잡히지 않은 스크립트 예외는 {@link JsException} 으로, 제한이나 취소로 중단되면
     * {@link ScriptAbortedException} 으로 던진다. realm 을 소유한 스레드에서 호출해야 한다.
     *
     * @param source the source text / 소스 텍스트
     * @param name   the source name (file name or URL) used in errors / 오류에 쓰는 소스 이름(파일 이름이나 URL)
     * @return the completion value of the last statement, or undefined / 마지막 문장의 완료 값. 없으면 undefined
     */
    public JsValue evaluateScript(String source, String name) {
        return getInterpreter().evaluateScript(source, name);
    }

    /**
     * Parses a script without running it. A syntax error is thrown as {@link JsException} (with the position of the error). Run the
     * result any number of times with {@link #evaluateScript(ParsedScript)}.
     * <p>
     * 스크립트를 실행하지 않고 파싱한다. 구문 오류는 오류 위치와 함께 {@link JsException} 으로 던진다. 결과는
     * {@link #evaluateScript(ParsedScript)} 로 몇 번이든 실행할 수 있다.
     *
     * @param source the source text / 소스 텍스트
     * @param name   the source name (file name or URL) used in errors / 오류에 쓰는 소스 이름(파일 이름이나 URL)
     * @return the parsed script / 파싱된 스크립트
     */
    public ParsedScript parseScript(String source, String name) {
        return getInterpreter().parseScript(source, name);
    }

    /**
     * Runs a script that was parsed with {@link #parseScript(String, String)} in the global scope, with the same error and thread rules as
     * {@link #evaluateScript(String, String)}.
     * <p>
     * {@link #parseScript(String, String)} 로 파싱한 스크립트를 전역 스코프에서 실행한다. 오류와 스레드 규칙은
     * {@link #evaluateScript(String, String)} 과 같다.
     *
     * @param script the parsed script / 파싱된 스크립트
     * @return the completion value of the last statement, or undefined / 마지막 문장의 완료 값. 없으면 undefined
     */
    public JsValue evaluateScript(ParsedScript script) {
        return getInterpreter().evaluateScript(script);
    }

    /**
     * Loads, links and evaluates a module (and everything it imports through the {@link ModuleLoader}) and returns its
     * namespace object.
     * <p>
     * 모듈(과 {@link ModuleLoader} 로 import 하는 모든 모듈)을 불러와 링크하고 평가한 뒤 네임스페이스 객체를 반환한다.
     *
     * @param key    the unique module key (for example the absolute URL) / 고유한 모듈 키(예: 절대 URL)
     * @param source the module source text, or null to fetch it through the loader / 모듈 소스 텍스트. null 이면 로더로 가져온다
     * @return the namespace object / 네임스페이스 객체
     */
    public JsObject evaluateModule(String key, String source) {
        return getInterpreter().importModule(key, source);
    }

    /**
     * Fetches and parses a module and everything it imports through the {@link ModuleLoader}, without running any of it. A failure of
     * the loader or a syntax error is thrown here; call {@link ModuleGraph#evaluate()} on the result to link and run the modules.
     * <p>
     * 모듈과 {@link ModuleLoader} 로 import 하는 모든 모듈을 실행하지 않고 가져와 파싱한다. 로더의 실패나 구문 오류는 여기서 던져지며,
     * 결과의 {@link ModuleGraph#evaluate()} 를 불러 모듈을 링크하고 실행한다.
     *
     * @param key    the unique module key (for example the absolute URL) / 고유한 모듈 키(예: 절대 URL)
     * @param source the module source text, or null to fetch it through the loader / 모듈 소스 텍스트. null 이면 로더로 가져온다
     * @return the loaded graph / 불러온 그래프
     */
    public ModuleGraph loadModule(String key, String source) {
        return getInterpreter().loadModule(key, source);
    }

    /**
     * Returns the job queue that receives microtasks of this realm.
     * <p>
     * 이 realm 의 마이크로태스크를 받는 작업 큐를 반환한다.
     *
     * @return the queue / 큐
     */
    public JobQueue getJobQueue() {
        return jobQueue;
    }

    /**
     * Replaces the job queue (a browser host connects its event loop here).
     * <p>
     * 작업 큐를 바꾼다(브라우저 호스트가 이곳에 이벤트 루프를 연결한다).
     *
     * @param queue the queue / 큐
     */
    public void setJobQueue(JobQueue queue) {
        this.jobQueue = queue;
    }

    /**
     * Enqueues a job (used by Promise and other built-ins; the host decides when it runs).
     * <p>
     * 작업을 큐에 넣는다(Promise 등 내장 객체가 사용. 실행 시점은 호스트가 정한다).
     *
     * @param job the job / 작업
     */
    public void enqueueJob(Runnable job) {
        jobQueue.enqueue(job);
    }

    /**
     * Schedules a job submitted by another agent or a host timer. The job runs on the receiving agent.
     * <p>
     * 다른 에이전트나 호스트 타이머가 등록한 작업을 예약한다. 작업은 받는 에이전트에서 실행된다.
     *
     * @param job work to execute on this agent / 이 에이전트에서 실행할 작업
     */
    public void enqueueExternalJob(Runnable job) {
        if (limits.isCancelled()) {
            return;
        }
        Executor executor = externalJobExecutor;
        if (executor == null) {
            jobQueue.enqueue(job);
        } else {
            executor.execute(job);
        }
    }

    /**
     * Connects jobs from other agents or timers to the host's task queue.
     * The executor must accept submissions from any thread and run them as tasks of this realm.
     * <p>
     * 다른 에이전트나 타이머의 작업을 호스트 작업 큐에 연결한다.
     * 실행기는 어느 스레드에서나 요청을 받아 이 realm의 작업으로 실행해야 한다.
     *
     * @param executor realm task scheduler, or null to use the job queue / realm 작업 스케줄러. 작업 큐를 쓰려면 null
     */
    public void setExternalJobExecutor(Executor executor) {
        externalJobExecutor = executor;
    }

    /**
     * Reports whether the host permits blocking the current script agent.
     * <p>
     * 호스트가 현재 스크립트 에이전트의 차단을 허용하는지 반환한다.
     *
     * @return true if Atomics.wait may suspend this agent / Atomics.wait가 이 에이전트를 멈출 수 있으면 true
     */
    public boolean isAtomicsWaitAllowed() {
        return atomicsWaitAllowed;
    }

    /**
     * Configures whether Atomics.wait may block scripts in the realm. Configure on the owning thread.
     * <p>
     * Atomics.wait가 이 realm의 스크립트를 차단할 수 있는지 설정한다. realm 소유 스레드에서 설정한다.
     *
     * @param allowed whether synchronous waiting is allowed / 동기 대기 허용 여부
     */
    public void setAtomicsWaitAllowed(boolean allowed) {
        atomicsWaitAllowed = allowed;
    }

    /**
     * Keeps a WeakRef target alive until the end of the current task.
     * <p>
     * WeakRef 대상을 현재 작업이 끝날 때까지 살아 있게 둔다.
     *
     * @param target the target / 대상
     */
    public void keepWeaklyHeld(JsValue target) {
        weakKeepAlive.add(target);
    }

    /**
     * Keeps an object target alive until the end of the current task.
     * <p>
     * 현재 작업이 끝날 때까지 객체 대상을 살아 있게 유지한다.
     *
     * @param target the target object / 대상 객체
     */
    public void keepWeaklyHeld(JsObject target) {
        keepWeaklyHeld((JsValue) target);
    }

    /**
     * Runs all pending jobs when the default {@link SimpleJobQueue} is in use (each job is a separate task for the limits).
     * With a host-provided queue the host drains it itself and this method does nothing.
     * <p>
     * 기본 {@link SimpleJobQueue} 를 쓰는 경우 대기 중인 모든 작업을 실행한다(작업마다 제한 측정은 별개의 작업이다).
     * 호스트가 준 큐를 쓰면 호스트가 직접 비우므로 이 메서드는 아무 일도 하지 않는다.
     */
    public void runJobs() {
        org.duckdns.hjow.swingwebpanel.js.builtins.meta.WeakReferenceBuiltins.poll(this);
        if (jobQueue instanceof SimpleJobQueue) {
            SimpleJobQueue q = (SimpleJobQueue) jobQueue;
            // 작업 하나마다 단계 수와 시간 측정을 새로 시작한다.
            while (!q.isEmpty()) {
                limits.beginTask();
                try {
                    q.runOne();
                } finally {
                    org.duckdns.hjow.swingwebpanel.js.builtins.meta.WeakReferenceBuiltins.poll(this);
                    weakKeepAlive.clear();
                    limits.endTask();
                }
            }
        }
        weakKeepAlive.clear();
    }

    /**
     * Returns the module loader hook, or null if none was set.
     * <p>
     * 모듈 로더 연결을 반환한다. 지정하지 않았으면 null.
     *
     * @return the loader or null / 로더 또는 null
     */
    public ModuleLoader getModuleLoader() {
        return moduleLoader;
    }

    /**
     * Sets the hook that resolves and loads modules for <code>import</code>.
     * <p>
     * <code>import</code> 를 위해 모듈을 해석하고 불러오는 연결을 지정한다.
     *
     * @param loader the loader / 로더
     */
    public void setModuleLoader(ModuleLoader loader) {
        this.moduleLoader = loader;
    }

    /**
     * Tests whether the host allows dynamic imports in this realm.
     * <p>
     * 호스트가 이 realm에서 동적 가져오기를 허용하는지 확인한다.
     *
     * @return true if import() is allowed / import()를 허용하면 true
     */
    public boolean isDynamicImportEnabled() {
        return dynamicImportEnabled;
    }

    /**
     * Sets the host policy for import calls. Static loading uses the configured module loader.
     * <p>
     * import 호출에 적용할 호스트 정책을 지정한다. 정적 가져오기는 지정한 모듈 로더를 사용한다.
     *
     * @param enabled whether the host allows import() / 호스트가 import()를 허용하는지 여부
     */
    public void setDynamicImportEnabled(boolean enabled) {
        dynamicImportEnabled = enabled;
    }

    /**
     * Reports whether the host uses HTML's Promise callback rules.
     * <p>
     * 호스트가 HTML의 Promise 콜백 규칙을 쓰는지 반환한다.
     *
     * @return whether HTML behavior is enabled / HTML 동작의 활성 여부
     */
    public boolean usesHtmlJobCallbacks() {
        return htmlJobCallbacks;
    }

    /**
     * Enables HTML's Promise callback rules when creating a window, worker, or worklet realm.
     * <p>
     * 창, 워커, 워클릿 realm을 만들 때 HTML의 Promise 콜백 규칙을 활성화한다.
     */
    public void enableHtmlJobCallbacks() {
        htmlJobCallbacks = true;
    }

    /**
     * Returns the console hook.
     * <p>
     * 콘솔 연결을 반환한다.
     *
     * @return the hook / 연결
     */
    public ConsoleHook getConsole() {
        return console;
    }

    /**
     * Sets the hook that receives <code>console</code> and <code>print</code> output (the default writes to standard
     * output).
     * <p>
     * <code>console</code> 과 <code>print</code> 출력을 받는 연결을 지정한다(기본값은 표준 출력).
     *
     * @param hook the hook / 연결
     */
    public void setConsole(ConsoleHook hook) {
        this.console = hook;
    }

    /**
     * Remembers where the script code is that calls a native function. The interpreter calls it just before each call of a native
     * function, so a native function (for example <code>console.log</code>) can tell where it was called from. The values are only valid
     * while the native function runs, on the thread that runs the script.
     * <p>
     * 기본 함수를 호출하는 스크립트 코드의 위치를 기억한다. 인터프리터가 기본 함수를 호출하기 직전마다 부르므로, 기본 함수(예:
     * <code>console.log</code>)가 자신이 어디서 호출되었는지 알 수 있다. 값은 기본 함수가 실행되는 동안, 스크립트를 실행하는 스레드에서만
     * 유효하다.
     *
     * @param sourceName the script name or null / 스크립트 이름 또는 null
     * @param line       the 1-based line / 1부터 시작하는 줄
     * @param column     the 1-based column / 1부터 시작하는 열
     */
    public void setCallSite(String sourceName, int line, int column) {
        this.callSourceName = sourceName == null ? "" : sourceName;
        this.callLine = line;
        this.callColumn = column;
    }

    /**
     * Returns the name of the script that made the latest call of a native function, or the empty string.
     * <p>
     * 기본 함수를 마지막으로 호출한 스크립트의 이름을 반환한다. 없으면 빈 문자열.
     *
     * @return the script name / 스크립트 이름
     */
    public String getCallSourceName() {
        return callSourceName;
    }

    /**
     * Returns the line of the latest call of a native function, or 0.
     * <p>
     * 기본 함수의 마지막 호출의 줄을 반환한다. 없으면 0.
     *
     * @return the line / 줄
     */
    public int getCallLine() {
        return callLine;
    }

    /**
     * Returns the column of the latest call of a native function, or 0.
     * <p>
     * 기본 함수의 마지막 호출의 열을 반환한다. 없으면 0.
     *
     * @return the column / 열
     */
    public int getCallColumn() {
        return callColumn;
    }

    /**
     * Creates an error object of a native kind (used when a {@link JsException} is caught by script code).
     * <p>
     * 기본 종류의 오류 객체를 만든다({@link JsException} 을 스크립트 코드가 잡을 때 사용).
     *
     * @param kind    error kind / 오류 종류
     * @param message message or null / 메시지 또는 null
     * @return the error object / 오류 객체
     */
    public JsObject createError(ErrorKind kind, String message) {
        JsErrorObject e = new JsErrorObject(errorPrototypes.get(kind));
        if (message != null) {
            e.defineOwnProperty("message", PropertyDescriptor.data(JsString.of(message), true, false, true));
        }
        return e;
    }
}
