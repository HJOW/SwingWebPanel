package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.js.ErrorKind;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsErrorObject;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsString;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;

/**
 * The errors of the WebAssembly JavaScript API (JS §5.7 and §6):
 * {@code CompileError}, {@code LinkError} and {@code RuntimeError} follow the
 * ECMAScript NativeError object structure, and are raised at the stage where
 * the failure occurs. Argument errors use {@code TypeError}/{@code RangeError}.
 * <p>
 * WebAssembly JavaScript API 의 오류(JS §5.7·§6)다. {@code CompileError}·
 * {@code LinkError}·{@code RuntimeError} 는 ECMAScript NativeError 객체 구조를
 * 따르며 실패가 일어난 단계에서 발생시킨다. 인수 오류는
 * {@code TypeError}·{@code RangeError} 를 쓴다.
 */
public final class WasmErrors {

    /** Names of the WebAssembly error classes. / WebAssembly 오류 클래스 이름. */
    private static final String[] NAMES = { "CompileError", "LinkError", "RuntimeError" };

    /** Prevents construction of the stateless utility. / 상태 없는 유틸리티의 인스턴스 생성을 막는다. */
    private WasmErrors() {
    }

    /**
     * Installs the three error constructors on the namespace.
     * 네임스페이스에 세 오류 생성자를 설치한다.
     *
     * @param realm realm / realm
     * @param namespace WebAssembly namespace / WebAssembly 네임스페이스
     */
    static void install(JsRealm realm, JsObject namespace) {
        JsObject errorConstructor = realm.getIntrinsic("%Error%");
        // NativeError 마다 %Error% 를 상속하는 생성자와 %Error.prototype% 을 상속하는 프로토타입을 만든다.
        for (int index = 0; index < NAMES.length; index++) {
            final String name = NAMES[index];
            final String intrinsic = intrinsicName(name);
            JsObject prototype = new JsObject(realm.getErrorPrototype(ErrorKind.ERROR));
            NativeFunction constructor = new NativeFunction(realm, errorConstructor, name, 1, new NativeFunction.Call() {
                /** Creates an error when called without new. / new 없이 호출하면 오류 객체를 만든다. */
                public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                    return create(r.getIntrinsic(intrinsic), args);
                }
            }, new NativeFunction.Construct() {
                /** Creates an error with the prototype of new.target. / new.target 의 프로토타입으로 오류를 만든다. */
                public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                    return create(Ops.getIntrinsicPrototypeFromConstructor(r, newTarget, intrinsic), args);
                }
            });
            constructor.defineOwnProperty("prototype", PropertyDescriptor.data(prototype, false, false, false));
            prototype.defineOwnProperty("constructor", PropertyDescriptor.data(constructor, true, false, true));
            prototype.defineOwnProperty("name", PropertyDescriptor.data(JsString.of(name), true, false, true));
            prototype.defineOwnProperty("message", PropertyDescriptor.data(JsString.EMPTY, true, false, true));
            namespace.defineOwnProperty(name, PropertyDescriptor.data(constructor, true, false, true));
            realm.setIntrinsic(intrinsic, prototype);
        }
    }

    /** Creates an error instance from constructor arguments. / 생성자 인수로 오류 인스턴스를 만든다.
     * @param prototype prototype / 프로토타입
     * @param args message and options / message 와 options
     * @return error object / 오류 객체 */
    private static JsObject create(JsObject prototype, JsValue[] args) {
        JsErrorObject error = new JsErrorObject(prototype);
        String text = "";
        if (args.length > 0 && !args[0].isUndefined()) {
            text = Ops.toString(args[0]);
            error.defineOwnProperty("message", PropertyDescriptor.data(JsString.of(text), true, false, true));
        }
        JsValue options = Js.arg(args, 1);
        // InstallErrorCause: options 객체에 cause 가 있으면 옮긴다.
        if (options instanceof JsObject && ((JsObject) options).hasProperty("cause")) {
            JsValue cause = ((JsObject) options).get("cause", options);
            error.defineOwnProperty("cause", PropertyDescriptor.data(cause, true, false, true));
        }
        addStack(error, prototype, text);
        return error;
    }

    /** Adds the non-standard stack text used by this engine. / 이 엔진이 쓰는 비표준 stack 글을 더한다.
     * @param error error object / 오류 객체
     * @param prototype prototype giving the name / 이름을 주는 프로토타입
     * @param message message / 메시지 */
    private static void addStack(JsObject error, JsObject prototype, String message) {
        JsValue name = prototype.get("name", prototype);
        String head = (name.isUndefined() ? "Error" : Ops.toString(name)) + (message.length() == 0 ? "" : ": " + message);
        error.defineOwnProperty("stack",
                PropertyDescriptor.data(JsString.of(head + "\n    at <anonymous>"), true, false, true));
    }

    /**
     * Creates a {@code WebAssembly.CompileError}.
     * {@code WebAssembly.CompileError} 를 만든다.
     *
     * @param realm   realm of the error / 오류의 realm
     * @param message message / 메시지
     * @return exception to throw / 던질 예외
     */
    public static JsException compileError(JsRealm realm, String message) {
        return webAssemblyError(realm, "CompileError", message);
    }

    /**
     * Creates a {@code WebAssembly.LinkError}.
     * {@code WebAssembly.LinkError} 를 만든다.
     *
     * @param realm   realm of the error / 오류의 realm
     * @param message message / 메시지
     * @return exception to throw / 던질 예외
     */
    public static JsException linkError(JsRealm realm, String message) {
        return webAssemblyError(realm, "LinkError", message);
    }

    /**
     * Creates a {@code WebAssembly.RuntimeError}.
     * {@code WebAssembly.RuntimeError} 를 만든다.
     *
     * @param realm   realm of the error / 오류의 realm
     * @param message message / 메시지
     * @return exception to throw / 던질 예외
     */
    public static JsException runtimeError(JsRealm realm, String message) {
        return webAssemblyError(realm, "RuntimeError", message);
    }

    /**
     * Creates a Web IDL {@code TypeError}.
     * Web IDL {@code TypeError} 를 만든다.
     *
     * @param message message / 메시지
     * @return exception to throw / 던질 예외
     */
    public static JsException typeError(String message) {
        return JsException.typeError(message);
    }

    /**
     * Creates a Web IDL {@code RangeError}.
     * Web IDL {@code RangeError} 를 만든다.
     *
     * @param message message / 메시지
     * @return exception to throw / 던질 예외
     */
    public static JsException rangeError(String message) {
        return JsException.rangeError(message);
    }

    /**
     * Creates one error object with the intrinsic prototype of the realm.
     * realm 의 내장 프로토타입으로 오류 객체 하나를 만든다.
     *
     * @param realm    realm of the error / 오류의 realm
     * @param typeName CompileError, LinkError or RuntimeError
     * @param message  message / 메시지
     * @return exception carrying the error object / 오류 객체를 담은 예외
     */
    private static JsException webAssemblyError(JsRealm realm, String typeName, String message) {
        JsObject prototype = realm.getIntrinsic(intrinsicName(typeName));
        if (prototype == null) {
            // 네임스페이스를 설치하지 않은 realm 은 기본 Error 를 쓴다.
            prototype = realm.getErrorPrototype(ErrorKind.ERROR);
        }
        JsErrorObject error = new JsErrorObject(prototype);
        error.defineOwnProperty("message", PropertyDescriptor.data(JsString.of(message), true, false, true));
        addStack(error, prototype, message);
        return new JsException(error);
    }

    /** Returns the intrinsic name of an error prototype. / 오류 프로토타입의 내장 이름을 반환한다.
     * @param name error name / 오류 이름
     * @return intrinsic name / 내장 이름 */
    private static String intrinsicName(String name) {
        return "%WebAssembly." + name + ".prototype%";
    }
}
