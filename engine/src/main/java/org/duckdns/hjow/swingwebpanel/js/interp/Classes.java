package org.duckdns.hjow.swingwebpanel.js.interp;

import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsString;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;
import org.duckdns.hjow.swingwebpanel.js.ast.FunctionInfo;
import org.duckdns.hjow.swingwebpanel.js.ast.Node;
import org.duckdns.hjow.swingwebpanel.js.ast.NodeType;
import org.duckdns.hjow.swingwebpanel.js.ast.Op;
import org.duckdns.hjow.swingwebpanel.js.ast.ScopeLayout;

/**
 * Evaluates class definitions (ClassDefinitionEvaluation, ECMA-262 6th edition 14.5.14): the heritage clause, the prototype
 * object, the constructor (explicit or implicit), methods, accessors and static members, the immutable inner name binding and the
 * rule that class bodies are strict. Class constructors cannot be called without <code>new</code>; derived constructors get
 * their <code>this</code> from <code>super()</code>.
 * <p>
 * 클래스 정의를 평가한다(ClassDefinitionEvaluation, ECMA-262 6판 14.5.14): extends 절, 프로토타입 객체, 생성자(명시 또는 암시),
 * 메서드, 접근자, static 멤버, 불변 내부 이름 바인딩, 클래스 본문이 엄격하다는 규칙. 클래스 생성자는 <code>new</code> 없이 호출할 수 없고
 * 파생 생성자는 <code>super()</code> 로 <code>this</code> 를 얻는다.
 */
final class Classes {

    /**
     * The interpreter.
     * <p>
     * 인터프리터.
     */
    private final Interpreter in;

    /**
     * The realm that owns this component.
     * <p>
     * 이 구성 요소를 소유한 realm.
     */
    private final JsRealm realm;

    /**
     * Creates the evaluator.
     * <p>
     * 평가기를 만든다.
     *
     * @param in the interpreter / 인터프리터
     */
    Classes(Interpreter in) {
        this.in = in;
        this.realm = in.realm;
    }

    /**
     * Evaluates a class definition and returns its constructor function.
     * <p>
     * 클래스 정의를 평가하고 생성자 함수를 반환한다.
     *
     * @param cls      the CLASS node / CLASS 노드
     * @param env      the environment / 환경
     * @param ctx      the context / 문맥
     * @param nameHint the inferred name for anonymous classes or null / 익명 클래스의 추론 이름 또는 null
     * @return the class constructor / 클래스 생성자
     */
    JsValue evaluate(Node cls, Environment env, Ctx ctx, String nameHint) {
        String className = cls.name != null ? cls.name : (nameHint != null ? nameHint : "");
        Environment classEnv = new Environment(env, in.slotLayout(cls.scope));
        if (cls.name != null) {
            classEnv.declare(cls.name, false, false, null);
        }
        ClassRuntime.Brand brand = new ClassRuntime.Brand(env.privateBrand);
        Ctx strictCtx = ctx;
        JsObject protoParent = realm.getObjectPrototype();
        JsObject constructorParent = realm.getFunctionPrototype();
        if (cls.a != null) {
            JsValue sup = in.ex.eval(cls.a, classEnv, strictCtx);
            if (sup.isNull()) {
                protoParent = null;
            } else if (!(sup instanceof JsObject) || !((JsObject) sup).isConstructor()) {
                throw JsException.typeError("Class extends value " + Interpreter.describe(sup) + " is not a constructor or null");
            } else {
                JsValue pp = ((JsObject) sup).get("prototype");
                if (pp instanceof JsObject) {
                    protoParent = (JsObject) pp;
                } else if (pp.isNull()) {
                    protoParent = null;
                } else {
                    throw JsException.typeError("Class extends value does not have valid prototype property " + Interpreter.describe(pp));
                }
                constructorParent = (JsObject) sup;
            }
        }
        classEnv.privateBrand = brand;
        JsObject proto = new JsObject(protoParent);
        ScriptFunction f;
        if (cls.b != null) {
            f = in.createClosure(cls.b, classEnv, className);
        } else {
            FunctionInfo di = new FunctionInfo();
            di.classConstructor = true;
            di.derived = cls.a != null;
            di.strict = true;
            di.method = true;
            di.name = className;
            di.source = cls.value instanceof String ? (String) cls.value : null;
            di.start = cls.start;
            di.end = cls.end;
            f = new ScriptFunction(in, realm, realm.getFunctionPrototype(), di, classEnv, className);
            f.defaultConstructor = true;
        }
        f.classConstructor = true;
        f.classBrand = brand;
        brand.constructor = f;
        f.homeObject = proto;
        f.defineOwnProperty("name", PropertyDescriptor.data(JsString.of(className), false, false, true));
        if (constructorParent != realm.getFunctionPrototype()) {
            f.setPrototypeOf(constructorParent);
        }
        f.prototypeHandled();
        f.defineOwnProperty("prototype", PropertyDescriptor.data(proto, false, false, false));
        proto.defineBuiltin("constructor", f);
        preparePrivateElements(brand, cls);
        // static 필드와 static 블록은 모든 메서드를 정의하고 클래스 이름을 초기화한 뒤에 실행한다(ECMA-262 ClassDefinitionEvaluation).
        List<Node> staticElements = new ArrayList<Node>();
        List<Object> staticKeys = new ArrayList<Object>();
        // 요소를 소스 순서대로 정의하며 계산된 키를 평가한다.
        for (int i = 0; i < cls.list.length; i++) {
            Node m = cls.list[i];
            if (m.type == NodeType.CLASS_STATIC_BLOCK) {
                staticElements.add(m);
                staticKeys.add(null);
                continue;
            }
            if (m.op == Op.PROP_FIELD) {
                Object fieldKey = m.value == Boolean.TRUE ? Ops.toPropertyKey(in.ex.eval(m.a, classEnv, ctx)) : m.a.name;
                if (m.flag) {
                    staticElements.add(m);
                    staticKeys.add(fieldKey);
                } else {
                    brand.fields.add(new ClassRuntime.Field(fieldKey, m.privateName, m.b));
                }
                continue;
            }
            JsObject target = m.flag ? f : proto;
            Object key = m.value == Boolean.TRUE ? Ops.toPropertyKey(in.ex.eval(m.a, classEnv, strictCtx)) : m.a.name;
            if (m.op == Op.PROP_METHOD) {
                ScriptFunction mf = in.ex.createMethod(m.b, classEnv, target, key, null);
                mf.classBrand = brand;
                if (m.privateName) {
                    brand.privates.get(key.toString()).method = mf;
                } else {
                    target.definePropertyOrThrow(key, PropertyDescriptor.data(mf, true, false, true));
                }
            } else {
                boolean getter = m.op == Op.PROP_GET;
                ScriptFunction mf = in.ex.createMethod(m.b, classEnv, target, key, getter ? "get " : "set ");
                mf.classBrand = brand;
                if (m.privateName) {
                    ClassRuntime.PrivateDefinition pd = brand.privates.get(key.toString());
                    if (getter) {
                        pd.getter = mf;
                    } else {
                        pd.setter = mf;
                    }
                } else {
                    PropertyDescriptor d = new PropertyDescriptor();
                    if (getter) {
                        d.get = mf;
                    } else {
                        d.set = mf;
                    }
                    d.enumerable = Boolean.FALSE;
                    d.configurable = Boolean.TRUE;
                    target.definePropertyOrThrow(key, d);
                }
            }
        }
        if (cls.name != null) {
            classEnv.initialize(cls.name, f);
        }
        // static 필드와 블록을 소스 순서대로 실행한다.
        for (int i = 0; i < staticElements.size(); i++) {
            Node m = staticElements.get(i);
            if (m.type == NodeType.CLASS_STATIC_BLOCK) {
                runStaticBlock(m, f, classEnv, ctx);
            } else {
                defineStaticField(m, staticKeys.get(i), brand, f, classEnv, ctx);
            }
        }
        return f;
    }

    /**
     * Predeclares all private elements of the class before any method or initializer closes over them.
     * <p>
     * 메서드나 초기화 식이 닫기 전에 클래스의 모든 private 요소를 선언한다.
     *
     * @param brand class brand / 클래스 brand
     * @param cls class AST / 클래스 AST
     */
    private void preparePrivateElements(ClassRuntime.Brand brand, Node cls) {
        // private 필드·메서드·접근자를 먼저 모두 등록해 앞 요소도 뒤 요소 이름을 볼 수 있게 한다.
        for (int i = 0; i < cls.list.length; i++) {
            Node m = cls.list[i];
            if (!m.privateName) {
                continue;
            }
            ClassRuntime.PrivateDefinition pd = brand.privates.get(m.a.name);
            if (pd == null) {
                pd = new ClassRuntime.PrivateDefinition(m.flag);
                brand.privates.put(m.a.name, pd);
            }
            if (m.op == Op.PROP_FIELD) {
                pd.field = true;
                // 인스턴스 필드마다 저장소의 자리를 하나씩 정한다.
                if (!m.flag) {
                    pd.index = brand.instanceFields++;
                }
            } else if (!m.flag) {
                brand.hasInstancePrivateMethods = true;
            }
        }
    }

    /**
     * Defines one static field.
     * <p>
     * static 필드 하나를 정의한다.
     *
     * @param member field node / 필드 노드
     * @param key evaluated key or private name / 평가한 키 또는 private 이름
     * @param brand class brand / 클래스 brand
     * @param constructor constructor / 생성자
     * @param classEnv class lexical environment / 클래스 렉시컬 환경
     * @param outer surrounding context / 바깥 문맥
     */
    private void defineStaticField(Node member, Object key, ClassRuntime.Brand brand, ScriptFunction constructor,
            Environment classEnv, Ctx outer) {
        JsValue value = member.b == null ? Js.UNDEFINED
                : evalStatic(member.b, key, constructor, classEnv, outer.sourceName);
        if (member.privateName) {
            brand.privates.get(key.toString()).staticValue = value;
        } else {
            constructor.createDataPropertyOrThrow(key, value);
        }
    }

    /**
     * Evaluates a static field initializer in a class-static this/super context.
     * <p>
     * 클래스 static this/super 문맥에서 static 필드 초기화 식을 평가한다.
     */
    private JsValue evalStatic(Node expression, Object key, ScriptFunction constructor, Environment classEnv, String sourceName) {
        Environment env = staticEnvironment(constructor, classEnv, null);
        Ctx ctx = new Ctx(true, env, constructor);
        ctx.funcEnv = env;
        ctx.sourceName = sourceName;
        // 익명 함수와 클래스 초기화 식은 필드 이름을 얻는다(NamedEvaluation).
        return in.ex.isAnonymous(expression) ? in.ex.evalNamed(expression, Expressions.nameFromKey(key), env, ctx)
                : in.ex.eval(expression, env, ctx);
    }

    /**
     * Runs one class static initialization block.
     * <p>
     * 클래스 static 초기화 블록 하나를 실행한다.
     */
    private void runStaticBlock(Node block, ScriptFunction constructor, Environment classEnv, Ctx outer) {
        Environment env = staticEnvironment(constructor, classEnv, in.slotLayout(block.scope));
        in.declareLexicals(block.scope, env);
        in.instantiateBlockFunctions(block.scope, env);
        // static 블록의 var 이름을 초기화한 뒤 문장 실행에 사용한다.
        for (int i = 0; i < block.scope.varNames.length; i++) {
            if (env.own(block.scope.varNames[i]) == null) {
                env.declare(block.scope.varNames[i], true, true, Js.UNDEFINED);
            }
        }
        Ctx ctx = new Ctx(true, env, constructor);
        ctx.funcEnv = env;
        ctx.sourceName = outer.sourceName;
        in.st.execList(block.list, env, ctx);
    }

    /**
     * Creates the this environment for static field and block evaluation.
     * <p>
     * static 필드와 블록 평가용 this 환경을 만든다.
     */
    private static Environment staticEnvironment(ScriptFunction constructor, Environment classEnv, ScopeLayout layout) {
        Environment env = new Environment(classEnv, layout);
        env.function = constructor;
        env.hasThis = true;
        env.thisBound = true;
        env.thisValue = constructor;
        env.classStaticContext = true;
        return env;
    }

    /**
     * Initializes all non-static fields of one class brand on an instance.
     * <p>
     * 클래스 brand 하나의 모든 인스턴스 필드를 객체에 초기화한다.
     *
     * @param constructor class constructor / 클래스 생성자
     * @param object new instance / 새 인스턴스
     */
    void initializeInstanceFields(ScriptFunction constructor, JsObject object) {
        ClassRuntime.Brand brand = constructor.classBrand;
        if (brand == null) {
            return;
        }
        // private 메서드와 접근자를 먼저 추가하고, 호스트가 거부하면 필드 초기화를 시작하지 않는다.
        if (brand.hasInstancePrivateMethods) {
            ClassRuntime.addMethods(object, brand);
        }
        Environment fieldEnv = new Environment(constructor.scope);
        fieldEnv.function = constructor;
        fieldEnv.hasThis = true;
        fieldEnv.thisBound = true;
        fieldEnv.thisValue = object;
        fieldEnv.newTarget = constructor;
        Ctx ctx = new Ctx(true, fieldEnv, constructor);
        ctx.funcEnv = fieldEnv;
        ctx.sourceName = constructor.info.sourceName == null ? "" : constructor.info.sourceName;
        // 소스 순서에 따라 초기화 식이 끝난 필드만 추가한다.
        for (int i = 0; i < brand.fields.size(); i++) {
            ClassRuntime.Field field = brand.fields.get(i);
            JsValue value = field.initializer == null ? Js.UNDEFINED : in.ex.isAnonymous(field.initializer)
                    ? in.ex.evalNamed(field.initializer, Expressions.nameFromKey(field.key), fieldEnv, ctx)
                    : in.ex.eval(field.initializer, fieldEnv, ctx);
            if (field.privateField) {
                ClassRuntime.addField(object, brand, (String) field.key, value);
            } else {
                object.createDataPropertyOrThrow(field.key, value);
            }
        }
    }
}
