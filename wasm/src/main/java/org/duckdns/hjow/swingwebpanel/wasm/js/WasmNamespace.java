package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsBoolean;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseCapability;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseInterop;
import org.duckdns.hjow.swingwebpanel.wasm.binary.WasmMalformedException;
import org.duckdns.hjow.swingwebpanel.wasm.model.Export;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValidatedModule;
import org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.FunctionInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.GlobalInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Instantiation;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.LinearMemory;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.ModuleInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.ModuleLinker;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Store;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.TableInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmInstantiationException;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmStackExhaustedException;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmTrapException;
import org.duckdns.hjow.swingwebpanel.wasm.validate.WasmValidationException;

/**
 * Installs the {@code WebAssembly} namespace object of the JavaScript API
 * (WebAssembly JS Interface §5) and its streaming additions (WebAssembly Web
 * API) into one realm. Every realm gets fresh objects; compilation and
 * instantiation promises settle in later tasks.
 * <p>
 * JavaScript API 의 {@code WebAssembly} 네임스페이스 객체(WebAssembly JS Interface
 * §5)와 스트리밍 추가(WebAssembly Web API)를 realm 하나에 설치한다. realm 마다 새
 * 객체를 만들며 컴파일·인스턴스화 프라미스는 이후 작업에서 결정된다.
 */
public final class WasmNamespace {

    /** Global name of the namespace. / 네임스페이스의 전역 이름. */
    public static final String NAME = "WebAssembly";

    /** Prevents construction of the stateless installer. / 상태 없는 설치기의 인스턴스 생성을 막는다. */
    private WasmNamespace() {
    }

    /**
     * Installs the namespace into a realm and returns it.
     * 네임스페이스를 realm 에 설치하고 반환한다.
     *
     * @param realm target realm / 대상 realm
     * @return the namespace object / 네임스페이스 객체
     */
    public static JsObject install(JsRealm realm) {
        JsObject namespace = new JsObject(realm.getObjectPrototype());
        WebIdl.classString(namespace, NAME);
        WasmAgent agent = new WasmAgent(realm);
        WasmErrors.install(realm, namespace);
        WasmInterfaces.install(realm, namespace, agent);
        operations(realm, namespace, agent);
        realm.getGlobalObject().defineOwnProperty(NAME, PropertyDescriptor.data(namespace, true, false, true));
        return namespace;
    }

    /** Installs the namespace operations. / 네임스페이스 연산을 설치한다.
     * @param realm realm / realm
     * @param namespace namespace / 네임스페이스
     * @param agent agent / 에이전트 */
    private static void operations(JsRealm realm, JsObject namespace, final WasmAgent agent) {
        WebIdl.operation(realm, namespace, "validate", 1, new NativeFunction.Call() {
            /** WebAssembly.validate(bytes). */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                WebIdl.require(args, 1, "WebAssembly.validate");
                return JsBoolean.of(WasmValidate.validate(r, args[0]));
            }
        });
        WebIdl.operation(realm, namespace, "compile", 1, new NativeFunction.Call() {
            /** WebAssembly.compile(bytes). */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                final PromiseCapability capability = PromiseInterop.newCapability(r);
                try {
                    WebIdl.require(args, 1, "WebAssembly.compile");
                    final byte[] bytes = WasmBufferSource.copy(args[0]);
                    queue(r, capability, new Step() {
                        /** Compiles and resolves the module. / 컴파일하고 모듈로 해결한다. */
                        public void run(JsRealm realm) {
                            resolve(capability, compileModule(realm, bytes,
                                    realm.getIntrinsic(WebIdl.intrinsicName("Module"))));
                        }
                    });
                } catch (JsException failure) {
                    reject(capability, failure.getValue(r));
                }
                return capability.getPromise();
            }
        });
        WebIdl.operation(realm, namespace, "instantiate", 1, new NativeFunction.Call() {
            /** WebAssembly.instantiate(bytes or module, importObject). */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                final PromiseCapability capability = PromiseInterop.newCapability(r);
                try {
                    WebIdl.require(args, 1, "WebAssembly.instantiate");
                    final JsValue imports = importObject(args, 1);
                    if (args[0] instanceof WasmModuleObject) {
                        final WasmModuleObject module = (WasmModuleObject) args[0];
                        final ModuleLinker linker = readImports(r, module, imports, agent);
                        queue(r, capability, new Step() {
                            /** Instantiates and resolves the instance. / 인스턴스화하고 인스턴스로 해결한다. */
                            public void run(JsRealm realm) {
                                resolve(capability, instantiate(realm, module, linker,
                                        realm.getIntrinsic(WebIdl.intrinsicName("Instance")), agent));
                            }
                        });
                    } else {
                        final byte[] bytes = WasmBufferSource.copy(args[0]);
                        queue(r, capability, new Step() {
                            /** Compiles, then instantiates the module. / 컴파일한 뒤 모듈을 인스턴스화한다. */
                            public void run(JsRealm realm) {
                                instantiateSource(realm, compileModule(realm, bytes,
                                        realm.getIntrinsic(WebIdl.intrinsicName("Module"))), imports, capability, agent);
                            }
                        });
                    }
                } catch (JsException failure) {
                    reject(capability, failure.getValue(r));
                }
                return capability.getPromise();
            }
        });
        WebIdl.operation(realm, namespace, "compileStreaming", 1, new NativeFunction.Call() {
            /** WebAssembly.compileStreaming(source). */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                return WasmStreaming.run(r, Js.arg(args, 0), new WasmStreaming.Consumer() {
                    /** Compiles the body. / 본문을 컴파일한다. */
                    public void accept(JsRealm realm, byte[] bytes, PromiseCapability result) {
                        resolve(result, compileModule(realm, bytes,
                                realm.getIntrinsic(WebIdl.intrinsicName("Module"))));
                    }
                });
            }
        });
        WebIdl.operation(realm, namespace, "instantiateStreaming", 1, new NativeFunction.Call() {
            /** WebAssembly.instantiateStreaming(source, importObject). */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                final JsValue imports;
                try {
                    imports = importObject(args, 1);
                } catch (JsException failure) {
                    PromiseCapability capability = PromiseInterop.newCapability(r);
                    reject(capability, failure.getValue(r));
                    return capability.getPromise();
                }
                return WasmStreaming.run(r, Js.arg(args, 0), new WasmStreaming.Consumer() {
                    /** Compiles and instantiates the body. / 본문을 컴파일하고 인스턴스화한다. */
                    public void accept(JsRealm realm, byte[] bytes, PromiseCapability result) {
                        instantiateSource(realm, compileModule(realm, bytes,
                                realm.getIntrinsic(WebIdl.intrinsicName("Module"))), imports, result, agent);
                    }
                });
            }
        });
    }

    /** One queued step of an asynchronous operation. / 비동기 연산의 예약 단계 하나. */
    private interface Step {
        /** Runs the step; a thrown JsException rejects the promise. / 단계를 실행한다. JsException 은 프라미스를 거부한다.
         * @param realm realm / realm */
        void run(JsRealm realm);
    }

    /** Queues a task that runs a step unless the realm is discarded. / realm 이 폐기되지 않았으면 단계를 실행하는 작업을 예약한다.
     * @param realm realm / realm
     * @param capability promise rejected by a failure / 실패 시 거부할 프라미스
     * @param step step / 단계 */
    private static void queue(final JsRealm realm, final PromiseCapability capability, final Step step) {
        realm.enqueueExternalJob(new Runnable() {
            /** Runs the step on the realm's agent. / realm 의 에이전트에서 단계를 실행한다. */
            public void run() {
                if (realm.isDiscarded()) {
                    return;
                }
                try {
                    step.run(realm);
                } catch (JsException failure) {
                    reject(capability, failure.getValue(realm));
                }
            }
        });
    }

    /** "Instantiate a promise of a module": reads imports now and instantiates in a later task. / "instantiate a promise of a module": import 는 지금 읽고 이후 작업에서 인스턴스화한다.
     * @param realm realm / realm
     * @param module compiled module / 컴파일한 모듈
     * @param imports import object / 가져오기 객체
     * @param capability result / 결과
     * @param agent agent / 에이전트 */
    private static void instantiateSource(JsRealm realm, final WasmModuleObject module, JsValue imports,
            final PromiseCapability capability, final WasmAgent agent) {
        final ModuleLinker linker = readImports(realm, module, imports, agent);
        queue(realm, capability, new Step() {
            /** Resolves with {instance, module}. / {instance, module} 로 해결한다. */
            public void run(JsRealm r) {
                JsObject instance = instantiate(r, module, linker,
                        r.getIntrinsic(WebIdl.intrinsicName("Instance")), agent);
                JsObject result = r.newObject();
                result.createDataProperty("instance", instance);
                result.createDataProperty("module", module);
                resolve(capability, result);
            }
        });
    }

    /** Converts the optional importObject argument. / 선택 importObject 인수를 변환한다.
     * @param args arguments / 인수
     * @param position argument position / 인수 위치
     * @return object or undefined / 객체 또는 undefined */
    static JsValue importObject(JsValue[] args, int position) {
        JsValue value = Js.arg(args, position);
        if (!value.isUndefined() && !(value instanceof JsObject)) {
            throw JsException.typeError("The import object must be an object");
        }
        return value;
    }

    /** Reads the imports of a module. / 모듈의 import 를 읽는다.
     * @param realm realm / realm
     * @param module module / 모듈
     * @param imports import object / 가져오기 객체
     * @param agent agent / 에이전트
     * @return linker / 연결기 */
    static ModuleLinker readImports(JsRealm realm, WasmModuleObject module, JsValue imports, WasmAgent agent) {
        return WasmImports.read(realm, imports, module.getValidatedModule().getModule(), agent);
    }

    /**
     * Applies the realm WebAssembly compilation policy (Content Security Policy) before compiling.
     * 컴파일 전에 realm 의 WebAssembly 컴파일 정책(Content Security Policy)을 적용한다.
     *
     * @param realm realm / realm
     */
    private static void checkCompilationPolicy(JsRealm realm) {
        JsRealm.WasmCompilationPolicy policy = realm.getWasmCompilationPolicy();
        if (policy != null && !policy.permitsCompilation()) {
            throw WasmErrors.compileError(realm, "WebAssembly compilation was blocked by Content Security Policy");
        }
    }

    /**
     * Decodes, validates and limits a binary into a Module wrapper.
     * 바이너리를 해석·검증하고 한도를 적용해 Module 래퍼로 만든다.
     *
     * @param realm     realm / realm
     * @param bytes     binary / 바이너리
     * @param prototype prototype of the wrapper / 래퍼의 프로토타입
     * @return module wrapper / 모듈 래퍼
     */
    static WasmModuleObject compileModule(JsRealm realm, byte[] bytes, JsObject prototype) {
        checkCompilationPolicy(realm);
        ValidatedModule validated;
        try {
            validated = WasmLimits.compile(bytes);
        } catch (WasmMalformedException malformed) {
            throw WasmErrors.compileError(realm, malformed.getMessage());
        } catch (WasmValidationException invalid) {
            throw WasmErrors.compileError(realm, invalid.getMessage());
        }
        return new WasmModuleObject(prototype, bytes, validated);
    }

    /**
     * Links and instantiates one compiled module and creates its exports object.
     * 컴파일한 모듈 하나를 연결·인스턴스화하고 exports 객체를 만든다.
     *
     * @param realm        realm / realm
     * @param moduleObject compiled module / 컴파일한 모듈
     * @param linker       resolved imports / 해석한 import
     * @param prototype    prototype of the instance wrapper / 인스턴스 래퍼의 프로토타입
     * @param agent        agent / 에이전트
     * @return instance wrapper / 인스턴스 래퍼
     */
    static JsObject instantiate(JsRealm realm, WasmModuleObject moduleObject, ModuleLinker linker,
            JsObject prototype, WasmAgent agent) {
        ModuleInstance instance;
        try {
            instance = Instantiation.instantiate(moduleObject.getValidatedModule(), new Store(), linker,
                    agent.limits());
        } catch (WasmInstantiationException failure) {
            throw WasmErrors.linkError(realm, failure.getMessage());
        } catch (WasmStackExhaustedException exhausted) {
            throw JsException.rangeError("Maximum call stack size exceeded");
        } catch (WasmTrapException trap) {
            throw WasmErrors.runtimeError(realm, trap.getMessage());
        } catch (StackOverflowError exhausted) {
            throw JsException.rangeError("Maximum call stack size exceeded");
        }
        JsObject exports = exports(instance, moduleObject.getValidatedModule().getModule(), agent);
        return new WasmInstanceObject(prototype, instance, exports, agent);
    }

    /**
     * "Create an exports object": a frozen object without a prototype.
     * "create an exports object": 프로토타입 없는 동결 객체를 만든다.
     *
     * @param instance runtime instance / 실행 인스턴스
     * @param module   decoded module / 해석한 모듈
     * @param agent    agent / 에이전트
     * @return exports object / 내보내기 객체
     */
    private static JsObject exports(ModuleInstance instance, WasmModule module, WasmAgent agent) {
        JsObject exports = new JsObject(null);
        // 선언 순서대로 외부 값의 JavaScript 객체를 담는다.
        for (int index = 0; index < module.getExports().size(); index++) {
            Export entry = module.getExports().get(index);
            JsObject wrapper;
            if (entry.getKind() == Export.FUNCTION) {
                wrapper = agent.wrapFunction((FunctionInstance) instance.getStore()
                        .resolve(instance.getFunctionAddress(entry.getIndex())));
            } else if (entry.getKind() == Export.TABLE) {
                wrapper = agent.wrapTable((TableInstance) instance.getStore()
                        .resolve(instance.getTableAddress(entry.getIndex())));
            } else if (entry.getKind() == Export.MEMORY) {
                wrapper = agent.wrapMemory((LinearMemory) instance.getStore()
                        .resolve(instance.getMemoryAddress(entry.getIndex())));
            } else {
                wrapper = agent.wrapGlobal((GlobalInstance) instance.getStore()
                        .resolve(instance.getGlobalAddress(entry.getIndex())));
            }
            exports.defineOwnProperty(entry.getName(), PropertyDescriptor.data(wrapper, false, true, false));
        }
        exports.preventExtensions();
        return exports;
    }

    /** Resolves a promise. / 프라미스를 해결한다.
     * @param capability capability / capability
     * @param value value / 값 */
    private static void resolve(PromiseCapability capability, JsValue value) {
        Ops.call(capability.getResolveFunction(), Js.UNDEFINED, new JsValue[] { value });
    }

    /** Rejects a promise. / 프라미스를 거부한다.
     * @param capability capability / capability
     * @param reason reason / 이유 */
    private static void reject(PromiseCapability capability, JsValue reason) {
        Ops.call(capability.getRejectFunction(), Js.UNDEFINED, new JsValue[] { reason });
    }
}
