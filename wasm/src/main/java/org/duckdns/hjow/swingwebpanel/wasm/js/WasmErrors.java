package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.js.ErrorKind;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsString;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;

/**
 * Creates the errors of the WebAssembly JavaScript API at the stage where they
 * occur (JS §5.7): {@code CompileError} for decoding and validation,
 * {@code LinkError} for instantiation, {@code RuntimeError} for traps, and the
 * Web IDL {@code TypeError}/{@code RangeError} for argument errors. The thrown
 * value is the error object of the current realm, so {@code instanceof} works
 * there, and a host-thrown value keeps its identity.
 * <p>
 * WebAssembly JavaScript API 의 오류를 발생 단계에 맞춰 만든다(JS §5.7):
 * 해석·검증에는 {@code CompileError}, 인스턴스화에는 {@code LinkError}, 트랩에는
 * {@code RuntimeError}, 인수 오류에는 Web IDL {@code TypeError}·
 * {@code RangeError} 다. 던지는 값은 현재 realm 의 오류 객체이므로 그 realm 에서
 * {@code instanceof} 가 성립하고, 호스트가 던진 값은 동일성을 유지한다.
 */
public final class WasmErrors {

    /** Prevents construction of the stateless utility. / 상태 없는 유틸리티의 인스턴스 생성을 막는다. */
    private WasmErrors() {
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
     * Creates one error object with the namespace prototype of the realm and
     * wraps it as the thrown value.
     * realm 의 네임스페이스 프로토타입으로 오류 객체를 만들어 던질 값으로 감싼다.
     *
     * @param realm    realm of the error / 오류의 realm
     * @param typeName CompileError, LinkError or RuntimeError
     * @param message  message / 메시지
     * @return exception carrying the error object / 오류 객체를 담은 예외
     */
    private static JsException webAssemblyError(JsRealm realm, String typeName, String message) {
        JsObject global = realm.getGlobalObject();
        JsValue namespace = global.get(WasmNamespace.NAME, global);
        JsObject error;
        if (namespace instanceof JsObject) {
            JsObject object = (JsObject) namespace;
            JsValue constructor = object.get(typeName, object);
            JsObject prototype = (JsObject) ((JsObject) constructor).get("prototype", (JsObject) constructor);
            error = new JsObject(prototype);
        } else {
            // 네임스페이스가 없으면 기본 오류로 대체한다.
            error = new JsObject(realm.getErrorPrototype(ErrorKind.ERROR));
        }
        error.defineOwnProperty("message", PropertyDescriptor.data(JsString.of(message), true, false, true));
        return new JsException(error);
    }
}
