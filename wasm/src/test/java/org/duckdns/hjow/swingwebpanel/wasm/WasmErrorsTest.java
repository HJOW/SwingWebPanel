package org.duckdns.hjow.swingwebpanel.wasm;

import java.util.ArrayList;
import java.util.Arrays;

import org.duckdns.hjow.swingwebpanel.js.ErrorKind;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsString;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.wasm.binary.BinaryReader;
import org.duckdns.hjow.swingwebpanel.wasm.binary.InstructionReader;
import org.duckdns.hjow.swingwebpanel.wasm.js.WasmErrors;
import org.duckdns.hjow.swingwebpanel.wasm.js.WasmNamespace;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.DefinedFunction;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.ExecutionLimits;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.HostFunction;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Interpreter;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.ModuleInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Store;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmValue;

/** Checks the WebAssembly error mapping of the JS binding. / JS 바인딩의 WebAssembly 오류 매핑을 확인한다. */
public final class WasmErrorsTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmErrorsTest() {
    }

    /** Runs the error checks. / 오류 검사를 실행한다.
     * @param args unused command arguments / 사용하지 않는 명령행 인수 */
    public static void main(String[] args) {
        JsRealm realm = JsRealm.create();
        JsObject compilePrototype = prototype(realm, "CompileError");
        JsValue compile = WasmErrors.compileError(realm, "bad module").getValue(realm);
        if (!(compile instanceof JsObject) || ((JsObject) compile).getPrototypeOf() != compilePrototype) {
            throw new AssertionError("CompileError prototype");
        }
        // 오류 타입은 Error.prototype 을 상속한다.
        if (!inheritsFrom((JsObject) compile, realm.getErrorPrototype(ErrorKind.ERROR))) {
            throw new AssertionError("CompileError is not an Error");
        }
        JsValue link = WasmErrors.linkError(realm, "bad link").getValue(realm);
        if (((JsObject) link).getPrototypeOf() != prototype(realm, "LinkError")) {
            throw new AssertionError("LinkError prototype");
        }
        JsValue runtime = WasmErrors.runtimeError(realm, "trap").getValue(realm);
        if (((JsObject) runtime).getPrototypeOf() != prototype(realm, "RuntimeError")) {
            throw new AssertionError("RuntimeError prototype");
        }
        // 다른 realm 의 오류 타입과 섞이지 않는다.
        JsRealm other = JsRealm.create();
        if (prototype(other, "CompileError") == compilePrototype) {
            throw new AssertionError("Error prototypes are shared between realms");
        }
        // Web IDL 오류는 엔진의 기본 오류 종류로 간다.
        if (WasmErrors.typeError("x").getKind() != ErrorKind.TYPE_ERROR
                || WasmErrors.rangeError("x").getKind() != ErrorKind.RANGE_ERROR) {
            throw new AssertionError("Web IDL error kinds");
        }
        // 호스트가 던진 값은 그대로 전파된다.
        JsValue custom = JsString.of("custom");
        JsException thrown = new JsException(custom);
        if (thrown.getValue(realm) != custom) {
            throw new AssertionError("Thrown value changed");
        }
        // 해석기를 거쳐도 원래 값이 유지된다.
        Store store = new Store();
        FunctionType type = new FunctionType(new ValueType[0], new ValueType[0]);
        ModuleInstance module = new ModuleInstance(store, new ArrayList<FunctionType>());
        final JsValue hostValue = JsString.of("host");
        HostFunction host = new HostFunction(type) {
            protected WasmValue[] call(Interpreter caller, WasmValue[] arguments) {
                throw new JsException(hostValue);
            }
        };
        module.addFunction(store.allocate(host));
        DefinedFunction caller = new DefinedFunction(type, module,
                InstructionReader.readExpression(new BinaryReader(new byte[] { 0x10, 0, 0x0b })),
                new ValueType[0]);
        module.addFunction(store.allocate(caller));
        try {
            new Interpreter(store, ExecutionLimits.DEFAULT).invoke(caller, new WasmValue[0]);
            throw new AssertionError("Host error was not propagated");
        } catch (JsException propagated) {
            if (propagated.getValue(realm) != hostValue) {
                throw new AssertionError("Host value identity");
            }
        }
        System.out.println("WebAssembly errors OK");
    }

    /** Returns one namespace constructor prototype. / 네임스페이스 생성자 프로토타입 하나를 반환한다.
     * @param realm realm / realm
     * @param name constructor name / 생성자 이름
     * @return prototype object / 프로토타입 객체 */
    private static JsObject prototype(JsRealm realm, String name) {
        JsObject global = realm.getGlobalObject();
        JsObject namespace = (JsObject) global.get(WasmNamespace.NAME, global);
        JsObject constructor = (JsObject) namespace.get(name, namespace);
        return (JsObject) constructor.get("prototype", constructor);
    }

    /** Tells whether the prototype chain of an object contains a prototype. / 객체의 프로토타입 체인에 프로토타입이 있는지 알려 준다.
     * @param object object / 객체
     * @param prototype searched prototype / 찾는 프로토타입
     * @return true when found / 찾으면 true */
    private static boolean inheritsFrom(JsObject object, JsObject prototype) {
        JsObject current = object.getPrototypeOf();
        // 프로토타입 사슬을 따라 찾는다.
        while (current != null) {
            if (current == prototype) {
                return true;
            }
            current = current.getPrototypeOf();
        }
        return false;
    }
}
