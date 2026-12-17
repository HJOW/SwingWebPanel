package org.duckdns.hjow.swingwebpanel.wasm.js;

import java.util.LinkedHashMap;
import java.util.Map;

import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.PropertyDescriptor;
import org.duckdns.hjow.swingwebpanel.wasm.model.Limits;
import org.duckdns.hjow.swingwebpanel.wasm.model.MemoryType;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.LinearMemory;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmValue;
import org.duckdns.hjow.swingwebpanel.js.WellKnownSymbols;

/**
 * Installs the {@code WebAssembly} namespace object of the JavaScript API
 * (WebAssembly JS Interface §4–5) into one realm: the {@code Module},
 * {@code Instance}, {@code Memory}, {@code Table} and {@code Global}
 * constructors with their prototypes, and the {@code CompileError},
 * {@code LinkError} and {@code RuntimeError} error types.
 * Every realm gets fresh objects; nothing is shared between realms.
 * <p>
 * JavaScript API 의 {@code WebAssembly} 네임스페이스 객체(WebAssembly JS Interface
 * §4–5)를 realm 하나에 설치한다: {@code Module}·{@code Instance}·{@code Memory}·
 * {@code Table}·{@code Global} 생성자와 프로토타입, {@code CompileError}·
 * {@code LinkError}·{@code RuntimeError} 오류 타입이다.
 * realm 마다 새 객체를 만들며 realm 사이에 아무것도 공유하지 않는다.
 */
public final class WasmNamespace {

    /** Global name of the namespace. / 네임스페이스의 전역 이름. */
    public static final String NAME = "WebAssembly";

    /** Realm receiving the namespace. / 네임스페이스를 받는 realm. */
    private final JsRealm realm;

    /** The namespace object itself. / 네임스페이스 객체 자체. */
    private final JsObject namespace;

    /** Constructors by name, including the error types. / 오류 타입을 포함한 이름별 생성자. */
    private final Map<String, NativeFunction> constructors = new LinkedHashMap<String, NativeFunction>();

    /** Prototypes by constructor name. / 생성자 이름별 프로토타입. */
    private final Map<String, JsObject> prototypes = new LinkedHashMap<String, JsObject>();

    /** Agent owning the store and wrappers of this realm. / 이 realm 의 저장소와 래퍼를 소유한 에이전트. */
    private final WasmAgent agent;

    /**
     * Builds the namespace for one realm.
     * realm 하나의 네임스페이스를 만든다.
     *
     * @param realm target realm / 대상 realm
     */
    private WasmNamespace(JsRealm realm) {
        this.realm = realm;
        this.agent = new WasmAgent(realm);
        this.namespace = new JsObject(realm.getObjectPrototype());
        installConstructors();
        installErrorTypes();
        installNamespaceMethods();
        namespace.defineOwnProperty(WellKnownSymbols.TO_STRING_TAG,
                PropertyDescriptor.data(org.duckdns.hjow.swingwebpanel.js.JsString.of(NAME), false, false, true));
    }

    /**
     * Installs the static namespace members (JS §5): {@code validate} now, with
     * the compile and instantiate functions added by their own rows.
     * 네임스페이스 정적 멤버(JS §5)를 설치한다: 지금은 {@code validate} 이며
     * compile·instantiate 는 해당 행에서 추가한다.
     */
    private void installNamespaceMethods() {
        realm.method(namespace, "validate", 1, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                return org.duckdns.hjow.swingwebpanel.js.JsBoolean.of(
                        WasmValidate.validate(r, org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 0)));
            }
        });
        // WebAssembly.compile(bytes) 는 Promise 를 돌려준다 (JS §5).
        realm.method(namespace, "compileStreaming", 1, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                return WasmStreaming.compileStreaming(r, org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 0),
                        prototypes.get("Module"));
            }
        });
        // WebAssembly.instantiateStreaming(response, imports?) 는 {module, instance} 로 resolve 한다.
        realm.method(namespace, "instantiateStreaming", 1, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                final JsValue importObject = org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 1);
                return WasmStreaming.streaming(r, org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 0),
                        new WasmStreaming.StreamCompiler() {
                    public JsValue compile(JsRealm realm, byte[] bytes) {
                        WasmModuleObject module = compileModule(realm, bytes, prototypes.get("Module"));
                        JsObject instance = instantiateModule(realm, module, importObject,
                                prototypes.get("Instance"));
                        JsObject result = realm.newObject();
                        result.defineOwnProperty("module", PropertyDescriptor.data(module, true, true, true));
                        result.defineOwnProperty("instance", PropertyDescriptor.data(instance, true, true, true));
                        return result;
                    }
                });
            }
        });
        realm.method(namespace, "compile", 1, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseCapability capability =
                        org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseInterop.newCapability(r);
                try {
                    // 원본을 먼저 복사하므로 호출 뒤 원본 변경은 결과에 영향이 없다.
                    byte[] bytes = WasmBufferSource.copy(org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 0));
                    JsValue module = compileModule(r, bytes, prototypes.get("Module"));
                    org.duckdns.hjow.swingwebpanel.js.Ops.call(capability.getResolveFunction(),
                            org.duckdns.hjow.swingwebpanel.js.Js.UNDEFINED, new JsValue[] { module });
                } catch (JsException failure) {
                    org.duckdns.hjow.swingwebpanel.js.Ops.call(capability.getRejectFunction(),
                            org.duckdns.hjow.swingwebpanel.js.Js.UNDEFINED,
                            new JsValue[] { failure.getValue(r) });
                }
                return capability.getPromise();
            }
        });
        // WebAssembly.instantiate(bytes) 는 {module, instance} 로, Module 은 Instance 로 resolve 한다 (JS §5).
        realm.method(namespace, "instantiate", 1, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseCapability capability =
                        org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseInterop.newCapability(r);
                try {
                    JsValue source = org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 0);
                    JsValue importObject = org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 1);
                    if (source instanceof WasmModuleObject) {
                        JsValue instance = instantiateModule(r, (WasmModuleObject) source, importObject,
                                prototypes.get("Instance"));
                        org.duckdns.hjow.swingwebpanel.js.Ops.call(capability.getResolveFunction(),
                                org.duckdns.hjow.swingwebpanel.js.Js.UNDEFINED, new JsValue[] { instance });
                    } else {
                        byte[] bytes = WasmBufferSource.copy(source);
                        WasmModuleObject module = compileModule(r, bytes, prototypes.get("Module"));
                        JsValue instance = instantiateModule(r, module, importObject, prototypes.get("Instance"));
                        JsObject result = r.newObject();
                        result.defineOwnProperty("module", PropertyDescriptor.data(module, true, true, true));
                        result.defineOwnProperty("instance", PropertyDescriptor.data(instance, true, true, true));
                        org.duckdns.hjow.swingwebpanel.js.Ops.call(capability.getResolveFunction(),
                                org.duckdns.hjow.swingwebpanel.js.Js.UNDEFINED, new JsValue[] { result });
                    }
                } catch (JsException failure) {
                    org.duckdns.hjow.swingwebpanel.js.Ops.call(capability.getRejectFunction(),
                            org.duckdns.hjow.swingwebpanel.js.Js.UNDEFINED,
                            new JsValue[] { failure.getValue(r) });
                }
                return capability.getPromise();
            }
        });
    }

    /**
     * Applies the realm WebAssembly compilation policy (Content Security Policy) before compiling.
     * 컴파일 전에 realm 의 WebAssembly 컴파일 정책(Content Security Policy)을 적용한다.
     *
     * @param realm realm / realm
     */
    private static void checkCompilationPolicy(JsRealm realm) {
        org.duckdns.hjow.swingwebpanel.js.JsRealm.WasmCompilationPolicy policy = realm.getWasmCompilationPolicy();
        if (policy != null && !policy.permitsCompilation()) {
            throw WasmErrors.compileError(realm, "WebAssembly compilation was blocked by Content Security Policy");
        }
    }

    /**
     * Decodes and validates a binary into a Module wrapper.
     * 바이너리를 해석·검증해 Module 래퍼로 만든다.
     *
     * @param realm     realm / realm
     * @param bytes     binary / 바이너리
     * @param prototype prototype of the wrapper / 래퍼의 프로토타입
     * @return module wrapper / 모듈 래퍼
     */
    static WasmModuleObject compileModule(JsRealm realm, byte[] bytes, JsObject prototype) {
        checkCompilationPolicy(realm);
        org.duckdns.hjow.swingwebpanel.wasm.model.ValidatedModule validated;
        try {
            validated = org.duckdns.hjow.swingwebpanel.wasm.validate.ModuleValidator.validate(
                    new org.duckdns.hjow.swingwebpanel.wasm.binary.ModuleReader(bytes).readModule());
        } catch (org.duckdns.hjow.swingwebpanel.wasm.binary.WasmMalformedException malformed) {
            throw WasmErrors.compileError(realm, malformed.getMessage());
        } catch (org.duckdns.hjow.swingwebpanel.wasm.validate.WasmValidationException invalid) {
            throw WasmErrors.compileError(realm, invalid.getMessage());
        }
        return new WasmModuleObject(prototype, bytes, validated);
    }

    /**
     * Installs the namespace into a realm and returns it.
     * 네임스페이스를 realm 에 설치하고 반환한다.
     *
     * @param realm target realm / 대상 realm
     * @return the namespace object / 네임스페이스 객체
     */
    public static JsObject install(JsRealm realm) {
        WasmNamespace binding = new WasmNamespace(realm);
        realm.getGlobalObject().defineOwnProperty(NAME,
                PropertyDescriptor.data(binding.namespace, true, false, true));
        return binding.namespace;
    }

    /**
     * Installs the five interface constructors and their prototype members.
     * 다섯 인터페이스 생성자와 프로토타입 멤버를 설치한다.
     */
    private void installConstructors() {
        final JsObject modulePrototype = new JsObject(realm.getObjectPrototype());
        NativeFunction moduleConstructor = new NativeFunction(realm, "Module", 1, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                throw JsException.typeError("WebAssembly.Module is a constructor and must be called with new");
            }
        }, new NativeFunction.Construct() {
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                // 인수를 사본으로 만들고 해석·검증한다.
                byte[] bytes = WasmBufferSource.copy(org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 0));
                JsObject prototype = org.duckdns.hjow.swingwebpanel.js.Ops.getPrototypeFromConstructor(
                        r, newTarget, modulePrototype);
                return compileModule(r, bytes, prototype);
            }
        });
        moduleConstructor.defineOwnProperty("prototype", PropertyDescriptor.data(modulePrototype, false, false, false));
        modulePrototype.defineOwnProperty("constructor", PropertyDescriptor.data(moduleConstructor, true, false, true));
        namespace.defineOwnProperty("Module", PropertyDescriptor.data(moduleConstructor, true, false, true));
        constructors.put("Module", moduleConstructor);
        JsObject module = modulePrototype;
        // 정적 메타데이터 접근자 (JS §5.1)
        final NativeFunction.Call imports = new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule decoded = moduleArgument(r, args).getValidatedModule().getModule();
                JsValue[] entries = new JsValue[decoded.getImports().size()];
                for (int index = 0; index < entries.length; index++) {
                    org.duckdns.hjow.swingwebpanel.wasm.model.Import entry = decoded.getImports().get(index);
                    JsObject object = r.newObject();
                    object.defineOwnProperty("module", PropertyDescriptor.data(
                            org.duckdns.hjow.swingwebpanel.js.JsString.of(entry.getModule()), true, true, true));
                    object.defineOwnProperty("name", PropertyDescriptor.data(
                            org.duckdns.hjow.swingwebpanel.js.JsString.of(entry.getName()), true, true, true));
                    object.defineOwnProperty("kind", PropertyDescriptor.data(
                            org.duckdns.hjow.swingwebpanel.js.JsString.of(kindName(entry.getKind())), true, true, true));
                    entries[index] = object;
                }
                return new org.duckdns.hjow.swingwebpanel.js.JsArray(r.getArrayPrototype(), entries);
            }
        };
        moduleConstructor.defineOwnProperty("imports", PropertyDescriptor.data(
                new NativeFunction(realm, "imports", 1, imports), true, false, true));
        final NativeFunction.Call exports = new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule decoded = moduleArgument(r, args).getValidatedModule().getModule();
                JsValue[] entries = new JsValue[decoded.getExports().size()];
                for (int index = 0; index < entries.length; index++) {
                    org.duckdns.hjow.swingwebpanel.wasm.model.Export entry = decoded.getExports().get(index);
                    JsObject object = r.newObject();
                    object.defineOwnProperty("name", PropertyDescriptor.data(
                            org.duckdns.hjow.swingwebpanel.js.JsString.of(entry.getName()), true, true, true));
                    object.defineOwnProperty("kind", PropertyDescriptor.data(
                            org.duckdns.hjow.swingwebpanel.js.JsString.of(kindName(entry.getKind())), true, true, true));
                    entries[index] = object;
                }
                return new org.duckdns.hjow.swingwebpanel.js.JsArray(r.getArrayPrototype(), entries);
            }
        };
        moduleConstructor.defineOwnProperty("exports", PropertyDescriptor.data(
                new NativeFunction(realm, "exports", 1, exports), true, false, true));
        final NativeFunction.Call customSections = new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                WasmModuleObject module = moduleArgument(r, args);
                String name = org.duckdns.hjow.swingwebpanel.js.Ops.toString(org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 1));
                java.util.List<JsValue> entries = new java.util.ArrayList<JsValue>();
                JsObject global = r.getGlobalObject();
                JsObject arrayBuffer = (JsObject) global.get("ArrayBuffer", global);
                JsObject bufferPrototype = (JsObject) arrayBuffer.get("prototype", arrayBuffer);
                java.util.List<org.duckdns.hjow.swingwebpanel.wasm.model.CustomSection> sections = module.getValidatedModule().getModule().getCustomSections();
                for (int index = 0; index < sections.size(); index++) {
                    if (name.equals(sections.get(index).getName())) {
                        entries.add(new org.duckdns.hjow.swingwebpanel.js.builtins.typed.ArrayBufferObject(
                                bufferPrototype, sections.get(index).getData()));
                    }
                }
                return new org.duckdns.hjow.swingwebpanel.js.JsArray(r.getArrayPrototype(),
                        entries.toArray(new JsValue[entries.size()]));
            }
        };
        moduleConstructor.defineOwnProperty("customSections", PropertyDescriptor.data(
                new NativeFunction(realm, "customSections", 2, customSections), true, false, true));
        final JsObject instancePrototype = new JsObject(realm.getObjectPrototype());
        NativeFunction instanceConstructor = new NativeFunction(realm, "Instance", 1, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                throw JsException.typeError("WebAssembly.Instance is a constructor and must be called with new");
            }
        }, new NativeFunction.Construct() {
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                JsValue moduleValue = org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 0);
                if (!(moduleValue instanceof WasmModuleObject)) {
                    throw JsException.typeError("Argument is not a WebAssembly.Module");
                }
                WasmModuleObject moduleObject = (WasmModuleObject) moduleValue;
                JsObject prototype = org.duckdns.hjow.swingwebpanel.js.Ops.getPrototypeFromConstructor(
                        r, newTarget, instancePrototype);
                return instantiateModule(r, moduleObject, org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 1), prototype);
            }
        });
        instanceConstructor.defineOwnProperty("prototype", PropertyDescriptor.data(instancePrototype, false, false, false));
        instancePrototype.defineOwnProperty("constructor", PropertyDescriptor.data(instanceConstructor, true, false, true));
        namespace.defineOwnProperty("Instance", PropertyDescriptor.data(instanceConstructor, true, false, true));
        constructors.put("Instance", instanceConstructor);
        realm.getter(instancePrototype, "exports", new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                if (!(thisValue instanceof WasmInstanceObject)) {
                    throw JsException.typeError("Receiver is not a WebAssembly.Instance");
                }
                return ((WasmInstanceObject) thisValue).getExports();
            }
        });
        JsObject instance = instancePrototype;
        final JsObject memoryPrototype = new JsObject(realm.getObjectPrototype());
        NativeFunction memoryConstructor = new NativeFunction(realm, "Memory", 0, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                throw JsException.typeError("WebAssembly.Memory is a constructor and must be called with new");
            }
        }, new NativeFunction.Construct() {
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                return createMemory(r, args);
            }
        });
        memoryConstructor.defineOwnProperty("prototype", PropertyDescriptor.data(memoryPrototype, false, false, false));
        memoryPrototype.defineOwnProperty("constructor", PropertyDescriptor.data(memoryConstructor, true, false, true));
        namespace.defineOwnProperty("Memory", PropertyDescriptor.data(memoryConstructor, true, false, true));
        constructors.put("Memory", memoryConstructor);
        agent.setMemoryPrototype(memoryPrototype);
        JsObject memory = memoryPrototype;
        final JsObject tablePrototype = new JsObject(realm.getObjectPrototype());
        NativeFunction tableConstructor = new NativeFunction(realm, "Table", 1, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                throw JsException.typeError("WebAssembly.Table is a constructor and must be called with new");
            }
        }, new NativeFunction.Construct() {
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                return createTable(r, args);
            }
        });
        tableConstructor.defineOwnProperty("prototype", PropertyDescriptor.data(tablePrototype, false, false, false));
        tablePrototype.defineOwnProperty("constructor", PropertyDescriptor.data(tableConstructor, true, false, true));
        namespace.defineOwnProperty("Table", PropertyDescriptor.data(tableConstructor, true, false, true));
        constructors.put("Table", tableConstructor);
        agent.setTablePrototype(tablePrototype);
        JsObject table = tablePrototype;
        final JsObject globalPrototype = new JsObject(realm.getObjectPrototype());
        NativeFunction globalConstructor = new NativeFunction(realm, "Global", 1, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                throw JsException.typeError("WebAssembly.Global is a constructor and must be called with new");
            }
        }, new NativeFunction.Construct() {
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                return createGlobal(r, args);
            }
        });
        globalConstructor.defineOwnProperty("prototype", PropertyDescriptor.data(globalPrototype, false, false, false));
        globalPrototype.defineOwnProperty("constructor", PropertyDescriptor.data(globalConstructor, true, false, true));
        namespace.defineOwnProperty("Global", PropertyDescriptor.data(globalConstructor, true, false, true));
        constructors.put("Global", globalConstructor);
        agent.setGlobalPrototype(globalPrototype);
        JsObject global = globalPrototype;

        // Memory.prototype.buffer, grow (JS §5.3)
        realm.getter(memory, "buffer", new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                if (!(thisValue instanceof WasmMemoryObject)) {
                    throw JsException.typeError("Receiver is not a WebAssembly.Memory");
                }
                return ((WasmMemoryObject) thisValue).getBuffer();
            }
        });
        // 고정 길이와 가변 길이 버퍼 전환 (JS §5.3)
        realm.method(memory, "toFixedLengthBuffer", 0, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                if (!(thisValue instanceof WasmMemoryObject)) {
                    throw JsException.typeError("Receiver is not a WebAssembly.Memory");
                }
                return ((WasmMemoryObject) thisValue).toFixedLengthBuffer();
            }
        });
        realm.method(memory, "toResizableBuffer", 0, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                if (!(thisValue instanceof WasmMemoryObject)) {
                    throw JsException.typeError("Receiver is not a WebAssembly.Memory");
                }
                return ((WasmMemoryObject) thisValue).toResizableBuffer();
            }
        });
        realm.method(memory, "grow", 1, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                if (!(thisValue instanceof WasmMemoryObject)) {
                    throw JsException.typeError("Receiver is not a WebAssembly.Memory");
                }
                int previous = ((WasmMemoryObject) thisValue).grow(
                        org.duckdns.hjow.swingwebpanel.js.Ops.toInt32(
                            org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 0)));
                if (previous < 0) {
                    throw JsException.rangeError("Memory grow failed");
                }
                return org.duckdns.hjow.swingwebpanel.js.JsNumber.of(previous);
            }
        });
        // Table.prototype.length (JS §5.4)
        realm.getter(table, "length", new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                return org.duckdns.hjow.swingwebpanel.js.JsNumber.of(tableObject(thisValue).getTable().size());
            }
        });
        // Global.prototype.value (JS §5.5)
        NativeFunction valueGetter = new NativeFunction(realm, "get value", 0, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                WasmGlobalObject object = globalObject(thisValue);
                return WasmValueConversions.toJs(object.getGlobal().get(), object.getAgent());
            }
        });
        NativeFunction valueSetter = new NativeFunction(realm, "set value", 1, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                WasmGlobalObject object = globalObject(thisValue);
                if (!object.getGlobal().getType().isMutable()) {
                    throw JsException.typeError("Global is immutable");
                }
                WasmValue converted = WasmValueConversions.toWasm(
                        org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 0),
                        object.getGlobal().getType().getValueType(), object.getAgent());
                object.getGlobal().set(converted);
                return org.duckdns.hjow.swingwebpanel.js.Js.UNDEFINED;
            }
        });
        globalPrototype.defineOwnProperty("value",
                PropertyDescriptor.accessor(valueGetter, valueSetter, false, true));
        // Table.prototype.get/set/grow (JS §5.4)
        realm.method(table, "get", 1, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                WasmTableObject object = tableObject(thisValue);
                int index = org.duckdns.hjow.swingwebpanel.js.Ops.toInt32(
                        org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 0));
                if (index < 0 || index >= object.getTable().size()) {
                    throw JsException.rangeError("Table index is out of bounds");
                }
                return WasmValueConversions.toJs(object.getTable().get(index), object.getAgent());
            }
        });
        realm.method(table, "set", 2, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                WasmTableObject object = tableObject(thisValue);
                int index = org.duckdns.hjow.swingwebpanel.js.Ops.toInt32(
                        org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 0));
                JsValue value = args.length > 1 ? args[1] : org.duckdns.hjow.swingwebpanel.js.Js.NULL;
                WasmValue converted = WasmValueConversions.toWasm(value,
                        object.getTable().getElementType(), object.getAgent());
                if (index < 0 || index >= object.getTable().size()) {
                    throw JsException.rangeError("Table index is out of bounds");
                }
                object.getTable().set(index, converted);
                return org.duckdns.hjow.swingwebpanel.js.Js.UNDEFINED;
            }
        });
        realm.method(table, "grow", 1, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                WasmTableObject object = tableObject(thisValue);
                int delta = org.duckdns.hjow.swingwebpanel.js.Ops.toInt32(
                        org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 0));
                JsValue value = args.length > 1 ? args[1] : org.duckdns.hjow.swingwebpanel.js.Js.NULL;
                WasmValue converted = WasmValueConversions.toWasm(value,
                        object.getTable().getElementType(), object.getAgent());
                int previous = object.getTable().grow(delta, converted);
                if (previous < 0) {
                    throw JsException.rangeError("Table grow failed");
                }
                return org.duckdns.hjow.swingwebpanel.js.JsNumber.of(previous);
            }
        });
        // Global.prototype.valueOf (JS §5.5)
        realm.method(global, "valueOf", 0, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                WasmGlobalObject object = globalObject(thisValue);
                return WasmValueConversions.toJs(object.getGlobal().get(), object.getAgent());
            }
        });
        prototypes.put("Module", module);
        prototypes.put("Instance", instance);
        prototypes.put("Memory", memory);
        prototypes.put("Table", table);
        prototypes.put("Global", global);
    }

    /**
     * Creates a Global from a descriptor dictionary (JS §5.5): value is required, mutable defaults to false and a missing initial value is the type default.
     * Global 을 설명자 사전(JS §5.5)에서 만든다: value 는 필수, mutable 기본 false, 초기값이 없으면 타입 기본값이다.
     *
     * @param realm realm / realm
     * @param args  constructor arguments / 생성자 인수
     * @return global wrapper / 전역 래퍼
     */
    private WasmGlobalObject createGlobal(JsRealm realm, JsValue[] args) {
        JsValue descriptorValue = org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 0);
        if (!(descriptorValue instanceof JsObject)) {
            throw JsException.typeError("Global descriptor is not an object");
        }
        JsObject descriptor = (JsObject) descriptorValue;
        if (!descriptor.hasProperty("value")) {
            throw JsException.typeError("Global descriptor value is required");
        }
        String name = org.duckdns.hjow.swingwebpanel.js.Ops.toString(descriptor.get("value", descriptor));
        ValueType type = valueTypeByName(name);
        if (type == null) {
            throw JsException.typeError("Unknown global value type " + name);
        }
        boolean mutable = org.duckdns.hjow.swingwebpanel.js.Ops.toBoolean(descriptor.get("mutable", descriptor));
        JsValue initial = args.length > 1 ? args[1] : defaultValue(type, realm);
        WasmValue converted = WasmValueConversions.toWasm(initial, type, agent);
        org.duckdns.hjow.swingwebpanel.wasm.runtime.GlobalInstance instance =
                new org.duckdns.hjow.swingwebpanel.wasm.runtime.GlobalInstance(
                        new org.duckdns.hjow.swingwebpanel.wasm.model.GlobalType(type, mutable), converted);
        return (WasmGlobalObject) agent.wrapGlobal(instance);
    }

    /**
     * Maps a JS value type name to the Core type.
     * JS 값 타입 이름을 Core 타입으로 대응한다.
     *
     * @param name value type name / 값 타입 이름
     * @return the type or null / 타입 또는 null
     */
    private static ValueType valueTypeByName(String name) {
        if ("i32".equals(name)) {
            return ValueType.I32;
        }
        if ("i64".equals(name)) {
            return ValueType.I64;
        }
        if ("f32".equals(name)) {
            return ValueType.F32;
        }
        if ("f64".equals(name)) {
            return ValueType.F64;
        }
        if ("v128".equals(name)) {
            return ValueType.V128;
        }
        if ("externref".equals(name)) {
            return ValueType.EXTERNREF;
        }
        if ("anyfunc".equals(name) || "funcref".equals(name)) {
            return ValueType.FUNCREF;
        }
        return null;
    }

    /**
     * Returns the default JS value of a value type (0 for numbers, null for references).
     * 값 타입의 기본 JS 값(숫자는 0, 참조는 null)을 반환한다.
     *
     * @param type value type / 값 타입
     * @param realm realm / realm
     * @return default JS value / 기본 JS 값
     */
    private static JsValue defaultValue(ValueType type, JsRealm realm) {
        if (type == ValueType.I32 || type == ValueType.F32 || type == ValueType.F64) {
            return org.duckdns.hjow.swingwebpanel.js.JsNumber.of(0);
        }
        if (type == ValueType.I64 || type == ValueType.V128) {
            return org.duckdns.hjow.swingwebpanel.js.JsBigInt.ZERO;
        }
        return org.duckdns.hjow.swingwebpanel.js.Js.NULL;
    }

    /**
     * Checks the Global receiver.
     * Global 수신자를 확인한다.
     *
     * @param thisValue receiver
     * @return the global wrapper / 전역 래퍼
     */
    private static WasmGlobalObject globalObject(JsValue thisValue) {
        if (!(thisValue instanceof WasmGlobalObject)) {
            throw JsException.typeError("Receiver is not a WebAssembly.Global");
        }
        return (WasmGlobalObject) thisValue;
    }

    /**
     * Creates a Table from a descriptor dictionary (JS §5.4): element and initial are required, maximum is optional and the initial value defaults to null.
     * Table 을 설명자 사전(JS §5.4)에서 만든다: element·initial 은 필수, maximum 은 선택이며 초기값은 null 이다.
     *
     * @param realm realm / realm
     * @param args  constructor arguments / 생성자 인수
     * @return table wrapper / 테이블 래퍼
     */
    private WasmTableObject createTable(JsRealm realm, JsValue[] args) {
        JsValue descriptorValue = org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 0);
        if (!(descriptorValue instanceof JsObject)) {
            throw JsException.typeError("Table descriptor is not an object");
        }
        JsObject descriptor = (JsObject) descriptorValue;
        if (!descriptor.hasProperty("element")) {
            throw JsException.typeError("Table descriptor element is required");
        }
        String element = org.duckdns.hjow.swingwebpanel.js.Ops.toString(descriptor.get("element", descriptor));
        ValueType type;
        if ("anyfunc".equals(element) || "funcref".equals(element)) {
            type = ValueType.FUNCREF;
        } else if ("externref".equals(element)) {
            type = ValueType.EXTERNREF;
        } else {
            throw JsException.typeError("Unknown table element type " + element);
        }
        if (!descriptor.hasProperty("initial")) {
            throw JsException.typeError("Table descriptor initial is required");
        }
        long initial = toIndex(descriptor.get("initial", descriptor));
        if (initial > Integer.MAX_VALUE) {
            throw JsException.rangeError("Table initial size is too large");
        }
        JsValue maximumValue = descriptor.get("maximum", descriptor);
        long maximum = -1;
        if (!maximumValue.isUndefined()) {
            maximum = toIndex(maximumValue);
            if (maximum < initial || maximum > Integer.MAX_VALUE) {
                throw JsException.rangeError("Invalid table maximum size");
            }
        }
        JsValue value = args.length > 1 ? args[1] : org.duckdns.hjow.swingwebpanel.js.Js.NULL;
        WasmValue initialElement = WasmValueConversions.toWasm(value, type, agent);
        org.duckdns.hjow.swingwebpanel.wasm.runtime.TableInstance table =
                new org.duckdns.hjow.swingwebpanel.wasm.runtime.TableInstance(new org.duckdns.hjow.swingwebpanel.wasm.model.TableType(
                    type, new Limits((int) initial, (int) maximum)));
        for (int index = 0; index < table.size(); index++) {
            table.set(index, initialElement);
        }
        return (WasmTableObject) agent.wrapTable(table);
    }

    /**
     * Checks the Table receiver.
     * Table 수신자를 확인한다.
     *
     * @param thisValue receiver
     * @return the table wrapper / 테이블 래퍼
     */
    private static WasmTableObject tableObject(JsValue thisValue) {
        if (!(thisValue instanceof WasmTableObject)) {
            throw JsException.typeError("Receiver is not a WebAssembly.Table");
        }
        return (WasmTableObject) thisValue;
    }

    /**
     * Creates a Memory from a descriptor dictionary (JS §5.3): initial is required, maximum is optional and both are bounded by 65536 pages. Shared memory is not supported.
     * Memory 를 설명자 사전(JS §5.3)에서 만든다: initial 은 필수, maximum 은 선택이며 둘 다 65536페이지 이하다. 공유 메모리는 지원하지 않는다.
     *
     * @param realm realm / realm
     * @param args  constructor arguments / 생성자 인수
     * @return memory wrapper / 메모리 래퍼
     */
    private WasmMemoryObject createMemory(JsRealm realm, JsValue[] args) {
        JsValue descriptorValue = org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 0);
        if (!(descriptorValue instanceof JsObject)) {
            throw JsException.typeError("Memory descriptor is not an object");
        }
        JsObject descriptor = (JsObject) descriptorValue;
        // WebIDL 사전 멤버는 이름 순서(initial, maximum, shared)로 읽는다.
        // 필수 멤버는 존재해야 하며 undefined 값은 0 으로 변환된다.
        if (!descriptor.hasProperty("initial")) {
            throw JsException.typeError("Memory descriptor initial is required");
        }
        long initial = toIndex(descriptor.get("initial", descriptor));
        if (initial > 65536) {
            throw JsException.rangeError("Memory initial size exceeds 65536 pages");
        }
        JsValue maximumValue = descriptor.get("maximum", descriptor);
        long maximum = -1;
        if (!maximumValue.isUndefined()) {
            maximum = toIndex(maximumValue);
            if (maximum > 65536) {
                throw JsException.rangeError("Memory maximum size exceeds 65536 pages");
            }
            if (maximum < initial) {
                throw JsException.rangeError("Memory maximum is smaller than initial");
            }
        }
        JsValue sharedValue = descriptor.get("shared", descriptor);
        if (org.duckdns.hjow.swingwebpanel.js.Ops.toBoolean(sharedValue)) {
            throw JsException.typeError("Shared memory is not supported");
        }
        LinearMemory memory = new LinearMemory(new MemoryType(new Limits((int) initial, (int) maximum)));
        return (WasmMemoryObject) agent.wrapMemory(memory);
    }

    /**
     * ToIndex (ECMA-262 7.1.17) for descriptor members.
     * 설명자 멤버에 대한 ToIndex(ECMA-262 7.1.17)다.
     *
     * @param value JS value / JS 값
     * @return non-negative index / 음이 아닌 인덱스
     */
    private static long toIndex(JsValue value) {
        double number = org.duckdns.hjow.swingwebpanel.js.Ops.toNumber(value);
        if (Double.isNaN(number) || number == 0) {
            return 0;
        }
        if (number < 0 || number > 9007199254740991.0) {
            throw JsException.rangeError("Index is out of range");
        }
        return (long) Math.floor(number);
    }

    /**
     * Links and instantiates one compiled module.
     * 컴파일한 모듈 하나를 연결·인스턴스화한다.
     *
     * @param realm        realm / realm
     * @param moduleObject compiled module / 컴파일한 모듈
     * @param importObject JS import object / JS 가져오기 객체
     * @param prototype    prototype of the instance wrapper / 인스턴스 래퍼의 프로토타입
     * @return instance wrapper / 인스턴스 래퍼
     */
    private WasmInstanceObject instantiateModule(JsRealm realm, WasmModuleObject moduleObject,
            JsValue importObject, JsObject prototype) {
        org.duckdns.hjow.swingwebpanel.wasm.runtime.ModuleLinker linker = WasmImports.read(
                realm, importObject, moduleObject.getValidatedModule().getModule(), agent);
        org.duckdns.hjow.swingwebpanel.wasm.runtime.ModuleInstance instance;
        try {
            instance = org.duckdns.hjow.swingwebpanel.wasm.runtime.Instantiation.instantiate(
                    moduleObject.getValidatedModule(), agent.getStore(), linker,
                    org.duckdns.hjow.swingwebpanel.wasm.runtime.ExecutionLimits.DEFAULT);
        } catch (org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmInstantiationException failure) {
            throw WasmErrors.linkError(realm, failure.getMessage());
        } catch (org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmTrapException trap) {
            throw WasmErrors.runtimeError(realm, trap.getMessage());
        }
        JsObject exports = buildExports(realm, instance, moduleObject.getValidatedModule().getModule());
        return new WasmInstanceObject(prototype, instance, exports, agent);
    }

    /**
     * Builds the exports object of an instance, wrapping each external value
     * through the agent so repeated exports are identical.
     * 내보내기 객체를 만든다. 각 외부 값을 에이전트로 감싸 반복 내보내기가 같은 객체가 되게 한다.
     *
     * @param realm    realm / realm
     * @param instance runtime instance / 실행 인스턴스
     * @param module   decoded module / 해석한 모듈
     * @return exports object / 내보내기 객체
     */
    private JsObject buildExports(JsRealm realm, org.duckdns.hjow.swingwebpanel.wasm.runtime.ModuleInstance instance,
            org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule module) {
        // 규격: exports 객체는 프로토타입이 null 인 보통 객체다.
        JsObject exports = new JsObject(null);
        for (int index = 0; index < module.getExports().size(); index++) {
            org.duckdns.hjow.swingwebpanel.wasm.model.Export entry = module.getExports().get(index);
            JsObject wrapper;
            if (entry.getKind() == 0) {
                wrapper = agent.wrapFunction((org.duckdns.hjow.swingwebpanel.wasm.runtime.FunctionInstance)
                        instance.getStore().resolve(instance.getFunctionAddress(entry.getIndex())));
            } else if (entry.getKind() == 1) {
                wrapper = agent.wrapTable((org.duckdns.hjow.swingwebpanel.wasm.runtime.TableInstance)
                        instance.getStore().resolve(instance.getTableAddress(entry.getIndex())));
            } else if (entry.getKind() == 2) {
                wrapper = agent.wrapMemory((org.duckdns.hjow.swingwebpanel.wasm.runtime.LinearMemory)
                        instance.getStore().resolve(instance.getMemoryAddress(entry.getIndex())));
            } else {
                wrapper = agent.wrapGlobal((org.duckdns.hjow.swingwebpanel.wasm.runtime.GlobalInstance)
                        instance.getStore().resolve(instance.getGlobalAddress(entry.getIndex())));
            }
            exports.defineOwnProperty(entry.getName(), PropertyDescriptor.data(wrapper, true, true, true));
        }
        // 규격: exports 객체는 확장할 수 없다.
        exports.preventExtensions();
        return exports;
    }

    /**
     * Checks the Module brand of the first argument.
     * 첫 인수의 Module 브랜드를 확인한다.
     *
     * @param realm realm / realm
     * @param args  arguments / 인수
     * @return the module wrapper / 모듈 래퍼
     */
    private static WasmModuleObject moduleArgument(JsRealm realm, JsValue[] args) {
        JsValue value = org.duckdns.hjow.swingwebpanel.js.Js.arg(args, 0);
        if (!(value instanceof WasmModuleObject)) {
            throw JsException.typeError("Argument is not a WebAssembly.Module");
        }
        return (WasmModuleObject) value;
    }

    /**
     * Returns the JS name of an external kind.
     * 외부 종류의 JS 이름을 반환한다.
     *
     * @param kind binary kind
     * @return function, table, memory or global
     */
    private static String kindName(int kind) {
        return kind == 0 ? "function" : (kind == 1 ? "table" : (kind == 2 ? "memory" : "global"));
    }

    /**
     * Installs one interface constructor with its prototype and the namespace
     * property, returning the prototype for member installation.
     * 인터페이스 생성자 하나를 프로토타입과 네임스페이스 속성까지 설치하고,
     * 멤버 설치를 위해 프로토타입을 반환한다.
     *
     * @param name constructor name / 생성자 이름
     * @param length declared length / 선언 길이
     * @return the prototype object / 프로토타입 객체
     */
    private JsObject constructor(final String name, int length) {
        final JsObject prototype = new JsObject(realm.getObjectPrototype());
        NativeFunction ctor = new NativeFunction(realm, name, length, new NativeFunction.Call() {
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                throw JsException.typeError(name + " is a constructor and must be called with new");
            }
        }, new NativeFunction.Construct() {
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                throw JsException.typeError(name + " construction is not available yet");
            }
        });
        ctor.defineOwnProperty("prototype", PropertyDescriptor.data(prototype, false, false, false));
        prototype.defineOwnProperty("constructor", PropertyDescriptor.data(ctor, true, false, true));
        prototype.defineOwnProperty(WellKnownSymbols.TO_STRING_TAG,
                PropertyDescriptor.data(org.duckdns.hjow.swingwebpanel.js.JsString.of(NAME + "." + name),
                    false, false, true));
        namespace.defineOwnProperty(name, PropertyDescriptor.data(ctor, true, false, true));
        constructors.put(name, ctor);
        return prototype;
    }

    /**
     * Installs the three WebAssembly error types whose prototypes inherit
     * {@code Error.prototype} (JS §5.7).
     * {@code Error.prototype} 을 상속하는 세 WebAssembly 오류 타입을 설치한다(JS §5.7).
     */
    private void installErrorTypes() {
        String[] names = { "CompileError", "LinkError", "RuntimeError" };
        for (int index = 0; index < names.length; index++) {
            final String name = names[index];
            final JsObject prototype = new JsObject(realm.getErrorPrototype(org.duckdns.hjow.swingwebpanel.js.ErrorKind.ERROR));
            prototype.defineOwnProperty("name", PropertyDescriptor.data(
                    org.duckdns.hjow.swingwebpanel.js.JsString.of(name), true, false, true));
            prototype.defineOwnProperty("message", PropertyDescriptor.data(
                    org.duckdns.hjow.swingwebpanel.js.JsString.of(""), true, false, true));
            NativeFunction ctor = new NativeFunction(realm, name, 1, new NativeFunction.Call() {
                public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                    return createError(prototype, args);
                }
            }, new NativeFunction.Construct() {
                public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                    return createError(prototype, args);
                }
            });
            ctor.defineOwnProperty("prototype", PropertyDescriptor.data(prototype, false, false, false));
            prototype.defineOwnProperty("constructor", PropertyDescriptor.data(ctor, true, false, true));
            namespace.defineOwnProperty(name, PropertyDescriptor.data(ctor, true, false, true));
            constructors.put(name, ctor);
        }
    }

    /**
     * Creates one error object with the given prototype and an optional message.
     * 주어진 프로토타입과 선택 메시지로 오류 객체 하나를 만든다.
     *
     * @param prototype error prototype / 오류 프로토타입
     * @param args constructor arguments / 생성자 인수
     * @return new error object / 새 오류 객체
     */
    private JsObject createError(JsObject prototype, JsValue[] args) {
        JsObject error = new JsObject(prototype);
        if (args.length > 0 && !args[0].isUndefined()) {
            error.defineOwnProperty("message", PropertyDescriptor.data(
                    org.duckdns.hjow.swingwebpanel.js.JsString.of(
                        org.duckdns.hjow.swingwebpanel.js.Ops.toString(args[0])), true, false, true));
        }
        return error;
    }

    /**
     * Returns one installed constructor by name.
     * 이름으로 설치된 생성자 하나를 반환한다.
     *
     * @param name constructor name / 생성자 이름
     * @return constructor or null / 생성자 또는 null
     */
    public NativeFunction getConstructor(String name) {
        return constructors.get(name);
    }
}
