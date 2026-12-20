package org.duckdns.hjow.swingwebpanel.js.interp;

import java.util.HashMap;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.WellKnownSymbols;
import org.duckdns.hjow.swingwebpanel.js.ast.ScopeLayout;
import org.duckdns.hjow.swingwebpanel.js.ast.ScopeRef;

/**
 * A lexical environment (ECMA-262 6th edition 8.1) with its environment record. One class covers the record kinds:
 * declarative records (a map of {@link Binding}s), object records (the global object and <code>with</code> objects) and
 * the global record (declarative part first, then the global object). Function, global and module environments also carry
 * the <code>this</code> binding, the function object and new.target.
 * <p>
 * 렉시컬 환경(ECMA-262 6판 8.1)과 그 환경 레코드. 하나의 클래스가 선언적 레코드({@link Binding} 맵), 객체 레코드(전역 객체와
 * <code>with</code> 객체), 전역 레코드(선언적 부분 우선, 그다음 전역 객체)를 모두 나타낸다. 함수, 전역, 모듈 환경은
 * <code>this</code> 바인딩, 함수 객체, new.target 도 가진다.
 */
final class Environment {

    /**
     * The enclosing environment.
     * <p>
     * 바깥 환경.
     */
    final Environment outer;

    /**
     * The statically known names of this environment (plan item P66-03-b), or null for environments that have no layout.
     * <p>
     * 이 환경의 정적으로 알려진 이름(계획 항목 P66-03-b). 배치가 없는 환경은 null.
     */
    final ScopeLayout layout;

    /**
     * The bindings of the layout names by slot (null until the first declaration). A null entry is a name not declared yet. An
     * entry is either a {@link Binding} or, for an initialized mutable binding created by a call (parameters, var names and
     * function declarations), the value itself; it is wrapped in a binding when something needs the binding object
     * (plan item P66-03-c).
     * <p>
     * 배치의 이름을 칸 번호로 담는 바인딩(첫 선언 전에는 null). null 칸은 아직 선언되지 않은 이름이다. 항목은 {@link Binding} 이거나,
     * 호출이 만든 초기화된 가변 바인딩(매개변수, var 이름, 함수 선언)이면 값 자체이다. 바인딩 객체가 필요해지면 그때 감싼다
     * (계획 항목 P66-03-c).
     */
    Object[] slots;

    /**
     * Bindings that are not in the layout, such as those a direct eval adds (null until the first one). An environment with
     * such bindings cannot be skipped by a static reference.
     * <p>
     * 배치에 없는 바인딩(직접 eval 이 추가한 것 등, 첫 선언 전에는 null). 이런 바인딩이 있는 환경은 정적 참조가 건너뛸 수 없다.
     */
    HashMap<String, Binding> extra;

    /**
     * The object of an object record (global object or with object), or null.
     * <p>
     * 객체 레코드의 객체(전역 객체 또는 with 객체). 없으면 null.
     */
    JsObject objectRecord;

    /**
     * True for the object record of a with statement (honours Symbol.unscopables).
     * <p>
     * with 문의 객체 레코드이면 true(Symbol.unscopables 를 따른다).
     */
    boolean withEnv;

    /**
     * True if this environment has a this binding (function, global and module environments except arrow functions).
     * <p>
     * 이 환경이 this 바인딩을 가지면 true(화살표 함수를 제외한 함수, 전역, 모듈 환경).
     */
    boolean hasThis;

    /**
     * The this value once bound.
     * <p>
     * 바인딩된 this 값.
     */
    JsValue thisValue;

    /**
     * False while the this binding is uninitialized (derived constructors before super()).
     * <p>
     * this 바인딩이 초기화되지 않은 동안 false(super() 이전의 파생 생성자).
     */
    boolean thisBound;

    /**
     * The function whose call created this environment (for super and new.target), or null.
     * <p>
     * 이 환경을 만든 호출의 함수(super 와 new.target 용). 없으면 null.
     */
    ScriptFunction function;

    /** The nearest enclosing class's private environment. / 가장 가까운 바깥 클래스의 private 환경. */
    ClassRuntime.Brand privateBrand;

    /**
     * The new.target of the call, or null when called without new.
     * <p>
     * 호출의 new.target. new 없이 호출했으면 null.
     */
    JsObject newTarget;

    /**
     * True for static class field, method or block evaluation where <code>super</code> starts from the constructor's prototype.
     * <p>
     * static 클래스 필드·메서드·블록 평가에서 <code>super</code> 가 생성자의 프로토타입에서 시작하면 true.
     */
    boolean classStaticContext;

    /**
     * The module this environment belongs to (module top-level environments), or null.
     * <p>
     * 이 환경이 속한 모듈(모듈 최상위 환경). 없으면 null.
     */
    ModuleRecord module;

    /**
     * Creates an environment.
     * <p>
     * 환경을 만든다.
     *
     * @param outer the enclosing environment or null / 바깥 환경 또는 null
     */
    Environment(Environment outer) {
        this(outer, null);
    }

    /**
     * Creates an environment whose names are known statically.
     * <p>
     * 이름을 정적으로 아는 환경을 만든다.
     *
     * @param outer  the enclosing environment or null / 바깥 환경 또는 null
     * @param layout the layout or null / 배치 또는 null
     */
    Environment(Environment outer, ScopeLayout layout) {
        this.layout = layout;
        this.outer = outer;
        privateBrand = outer == null ? null : outer.privateBrand;
    }

    /**
     * Creates a declarative binding.
     * <p>
     * 선언적 바인딩을 만든다.
     *
     * @param name        the name / 이름
     * @param mutable     true if assignable / 대입 가능하면 true
     * @param initialized false to start in the temporal dead zone / 일시적 사각지대에서 시작하려면 false
     * @param value       the initial value (ignored if not initialized) / 초기 값(초기화하지 않으면 무시)
     * @return the binding / 바인딩
     */
    Binding declare(String name, boolean mutable, boolean initialized, JsValue value) {
        Binding b = new Binding();
        b.mutable = mutable;
        b.initialized = initialized;
        b.value = initialized ? value : null;
        int slot = layout == null ? -1 : layout.indexOf(name);
        if (slot >= 0) {
            if (slots == null) {
                slots = new Object[layout.size()];
            }
            slots[slot] = b;
        } else {
            if (extra == null) {
                extra = new HashMap<String, Binding>();
            }
            extra.put(name, b);
        }
        return b;
    }

    /**
     * Removes a declarative binding (only bindings created by eval code may be deleted).
     * <p>
     * 선언적 바인딩을 제거한다(eval 코드가 만든 바인딩만 삭제할 수 있다).
     *
     * @param name the name / 이름
     */
    void remove(String name) {
        int slot = layout == null ? -1 : layout.indexOf(name);
        if (slot >= 0) {
            if (slots != null) {
                slots[slot] = null;
            }
        } else if (extra != null) {
            extra.remove(name);
        }
    }

    /**
     * Returns the environment that a static reference expects to hold the name, with the slot declared, or null if the
     * expectation does not hold here: an environment on the way has bindings or an object the parser could not see, the
     * environment reached has another layout, or the slot is not declared yet.
     * <p>
     * 정적 참조가 이름을 가질 것으로 예상하며 그 칸이 선언된 환경을 반환한다. 여기서 예상이 맞지 않으면 null: 지나가는 환경에 파서가 볼 수
     * 없던 바인딩이나 객체가 있거나, 도착한 환경의 배치가 다르거나, 칸이 아직 선언되지 않았다.
     *
     * @param ref the reference / 참조
     * @return the environment or null / 환경 또는 null
     */
    Environment resolve(ScopeRef ref) {
        Environment e = this;
        // 선언이 있을 환경까지 바깥쪽으로 올라간다. 동적인 환경을 만나면 이름으로 다시 찾게 한다.
        for (int i = ref.depth; i > 0; i--) {
            if (e.extra != null || e.objectRecord != null) {
                return null;
            }
            e = e.outer;
            if (e == null) {
                return null;
            }
        }
        return e.layout == ref.layout && e.slots != null && ref.slot >= 0 && e.slots[ref.slot] != null ? e : null;
    }

    /**
     * Walks to the global environment for a reference to a name that no enclosing static scope declares, or returns null if an
     * environment on the way has bindings or an object the parser could not see (plan item P66-03-e).
     * <p>
     * 바깥의 어떤 정적 스코프도 선언하지 않는 이름의 참조를 위해 전역 환경까지 올라간다. 지나가는 환경에 파서가 볼 수 없던 바인딩이나 객체가
     * 있으면 null 이다(계획 항목 P66-03-e).
     *
     * @param ref a reference without a layout / 배치가 없는 참조
     * @return the global environment or null / 전역 환경 또는 null
     */
    Environment resolveGlobal(ScopeRef ref) {
        Environment e = this;
        // 전역 환경까지 올라가며 동적인 환경이 있으면 이름으로 찾게 한다.
        for (int i = ref.depth; i > 0; i--) {
            if (e.extra != null || e.objectRecord != null) {
                return null;
            }
            e = e.outer;
            if (e == null) {
                return null;
            }
        }
        return e.outer == null && e.objectRecord != null ? e : null;
    }

    /**
     * Reads a declared slot.
     * <p>
     * 선언된 칸을 읽는다.
     *
     * @param slot the slot / 칸 번호
     * @param name the name for error messages / 오류 메시지용 이름
     * @return the value / 값
     */
    JsValue readSlot(int slot, String name) {
        Object o = slots[slot];
        return o instanceof Binding ? ((Binding) o).read(name) : (JsValue) o;
    }

    /**
     * Assigns a declared slot (SetMutableBinding).
     * <p>
     * 선언된 칸에 대입한다(SetMutableBinding).
     *
     * @param slot   the slot / 칸 번호
     * @param name   the name for error messages / 오류 메시지용 이름
     * @param v      the value / 값
     * @param strict true in strict mode code / 엄격 모드 코드이면 true
     */
    void writeSlot(int slot, String name, JsValue v, boolean strict) {
        Object o = slots[slot];
        if (o instanceof Binding) {
            ((Binding) o).assign(name, v, strict);
        } else {
            slots[slot] = v;
        }
    }

    /**
     * Initializes a declared slot (InitializeBinding).
     * <p>
     * 선언된 칸을 초기화한다(InitializeBinding).
     *
     * @param slot the slot / 칸 번호
     * @param v    the value / 값
     */
    void initializeSlot(int slot, JsValue v) {
        Object o = slots[slot];
        if (o instanceof Binding) {
            ((Binding) o).value = v;
            ((Binding) o).initialized = true;
        } else {
            slots[slot] = v;
        }
    }

    /**
     * Returns the binding object of a slot, wrapping a plain value first.
     * <p>
     * 칸의 바인딩 객체를 반환한다. 값만 있으면 먼저 감싼다.
     *
     * @param slot the slot / 칸 번호
     * @return the binding or null if the slot is not declared / 바인딩. 선언되지 않았으면 null
     */
    private Binding boxed(int slot) {
        Object o = slots[slot];
        if (o == null || o instanceof Binding) {
            return (Binding) o;
        }
        Binding b = new Binding();
        b.initialized = true;
        b.value = (JsValue) o;
        slots[slot] = b;
        return b;
    }

    /**
     * Tests whether this environment declares a name in its bindings (not its object).
     * <p>
     * 이 환경의 바인딩(객체 제외)에 이름이 선언되어 있는지 검사한다.
     *
     * @param name the name / 이름
     * @return true if declared / 선언되어 있으면 true
     */
    private boolean declaresBinding(String name) {
        int slot = layout == null ? -1 : layout.indexOf(name);
        if (slot >= 0) {
            return slots != null && slots[slot] != null;
        }
        return extra != null && extra.containsKey(name);
    }

    /**
     * Returns the declarative binding of a name in this environment only.
     * <p>
     * 이 환경에서만 이름의 선언적 바인딩을 반환한다.
     *
     * @param name the name / 이름
     * @return the binding or null / 바인딩 또는 null
     */
    Binding own(String name) {
        int slot = layout == null ? -1 : layout.indexOf(name);
        if (slot >= 0) {
            return slots == null ? null : boxed(slot);
        }
        return extra == null ? null : extra.get(name);
    }

    /**
     * Tests whether this environment (not its outer ones) has a binding for the name.
     * <p>
     * 이 환경(바깥 환경 제외)에 이름의 바인딩이 있는지 검사한다.
     *
     * @param name the name / 이름
     * @return true if bound / 바인딩이 있으면 true
     */
    boolean has(String name) {
        if (declaresBinding(name)) {
            return true;
        }
        if (objectRecord != null && objectRecord.hasProperty(name)) {
            if (withEnv) {
                JsValue unscopables = objectRecord.get(WellKnownSymbols.UNSCOPABLES);
                if (unscopables instanceof JsObject && Ops.toBoolean(((JsObject) unscopables).get(name))) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    /**
     * Finds the nearest environment that has a binding for the name (ResolveBinding).
     * <p>
     * 이름의 바인딩을 가진 가장 가까운 환경을 찾는다(ResolveBinding).
     *
     * @param name the name / 이름
     * @return the environment or null if the reference is unresolvable / 환경. 찾을 수 없으면 null
     */
    Environment lookup(String name) {
        Environment e = this;
        // 바깥 환경으로 올라가며 이름의 바인딩을 찾는다.
        while (e != null) {
            if (e.has(name)) {
                return e;
            }
            e = e.outer;
        }
        return null;
    }

    /**
     * Reads a binding of this environment (GetBindingValue).
     * <p>
     * 이 환경의 바인딩을 읽는다(GetBindingValue).
     *
     * @param name   the name / 이름
     * @param strict true in strict mode code / 엄격 모드 코드이면 true
     * @return the value / 값
     */
    JsValue get(String name, boolean strict) {
        if (declaresBinding(name)) {
            int slot = layout == null ? -1 : layout.indexOf(name);
            return slot >= 0 ? readSlot(slot, name) : extra.get(name).read(name);
        }
        if (withEnv && !objectRecord.hasProperty(name)) {
            if (strict) {
                throw JsException.referenceError(name + " is not defined");
            }
            return Js.UNDEFINED;
        }
        return objectRecord.get(name);
    }

    /**
     * Assigns a binding of this environment (SetMutableBinding).
     * <p>
     * 이 환경의 바인딩에 대입한다(SetMutableBinding).
     *
     * @param name   the name / 이름
     * @param v      the value / 값
     * @param strict true in strict mode code / 엄격 모드 코드이면 true
     */
    void set(String name, JsValue v, boolean strict) {
        if (declaresBinding(name)) {
            int slot = layout == null ? -1 : layout.indexOf(name);
            if (slot >= 0) {
                writeSlot(slot, name, v, strict);
            } else {
                extra.get(name).assign(name, v, strict);
            }
            return;
        }
        if (!objectRecord.set(name, v) && strict) {
            throw JsException.typeError("Cannot assign to read only property '" + name + "' of object");
        }
    }

    /**
     * Initializes a binding that is in the temporal dead zone (InitializeBinding).
     * <p>
     * 일시적 사각지대에 있는 바인딩을 초기화한다(InitializeBinding).
     *
     * @param name the name / 이름
     * @param v    the value / 값
     */
    void initialize(String name, JsValue v) {
        Binding b = own(name);
        b.value = v;
        b.initialized = true;
    }

    /**
     * Returns the nearest environment that has a this binding (GetThisEnvironment).
     * <p>
     * this 바인딩을 가진 가장 가까운 환경을 반환한다(GetThisEnvironment).
     *
     * @return the environment / 환경
     */
    Environment thisEnvironment() {
        Environment e = this;
        // 화살표 함수 환경은 this 바인딩이 없으므로 바깥으로 올라간다.
        while (e != null && !e.hasThis) {
            e = e.outer;
        }
        return e;
    }

    /**
     * Returns the this value of this environment, throwing a ReferenceError if it is not yet bound.
     * <p>
     * 이 환경의 this 값을 반환한다. 아직 바인딩되지 않았으면 ReferenceError 를 던진다.
     *
     * @return the this value / this 값
     */
    JsValue getThis() {
        if (!thisBound) {
            throw JsException.referenceError("Must call super constructor in derived class before accessing 'this' or returning from derived constructor");
        }
        return thisValue;
    }

    /**
     * Binds the this value once (BindThisValue).
     * <p>
     * this 값을 한 번 바인딩한다(BindThisValue).
     *
     * @param v the value / 값
     */
    void bindThis(JsValue v) {
        if (thisBound) {
            throw JsException.referenceError("Super constructor may only be called once");
        }
        thisValue = v;
        thisBound = true;
    }
}
