package org.duckdns.hjow.swingwebpanel.wasm.js;

import java.util.ArrayList;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsArray;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsNumber;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsString;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.ArrayBufferObject;
import org.duckdns.hjow.swingwebpanel.wasm.model.CustomSection;
import org.duckdns.hjow.swingwebpanel.wasm.model.Export;
import org.duckdns.hjow.swingwebpanel.wasm.model.GlobalType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Import;
import org.duckdns.hjow.swingwebpanel.wasm.model.Limits;
import org.duckdns.hjow.swingwebpanel.wasm.model.MemoryType;
import org.duckdns.hjow.swingwebpanel.wasm.model.TableType;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;
import org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.GlobalInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.LinearMemory;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.TableInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmTrapException;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmValue;

/**
 * The {@code Module}, {@code Instance}, {@code Memory}, {@code Table} and
 * {@code Global} interfaces (WebAssembly JS Interface §5.1–5.5).
 * <p>
 * {@code Module}·{@code Instance}·{@code Memory}·{@code Table}·{@code Global}
 * 인터페이스(WebAssembly JS Interface §5.1–5.5)다.
 */
final class WasmInterfaces {

    /** Prevents construction of the stateless installer. / 상태 없는 설치기의 인스턴스 생성을 막는다. */
    private WasmInterfaces() {
    }

    /**
     * Installs the five interfaces.
     * 다섯 인터페이스를 설치한다.
     *
     * @param realm realm / realm
     * @param namespace WebAssembly namespace / WebAssembly 네임스페이스
     * @param agent realm agent / realm 에이전트
     */
    static void install(JsRealm realm, JsObject namespace, WasmAgent agent) {
        module(realm, namespace);
        instance(realm, namespace, agent);
        memory(realm, namespace, agent);
        table(realm, namespace, agent);
        global(realm, namespace, agent);
    }

    /** Installs {@code WebAssembly.Module}. / {@code WebAssembly.Module} 을 설치한다.
     * @param realm realm / realm
     * @param namespace namespace / 네임스페이스 */
    private static void module(JsRealm realm, JsObject namespace) {
        JsObject prototype = WebIdl.interfaceObject(realm, namespace, "Module", 1, new NativeFunction.Construct() {
            /** new WebAssembly.Module(bytes). */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                WebIdl.require(args, 1, "WebAssembly.Module");
                byte[] bytes = WasmBufferSource.copy(args[0]);
                return WasmNamespace.compileModule(r, bytes, WebIdl.prototypeFor(r, newTarget, "Module"));
            }
        });
        JsObject constructor = (JsObject) prototype.get("constructor", prototype);
        WebIdl.operation(realm, constructor, "exports", 1, new NativeFunction.Call() {
            /** Module.exports(module). */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                WasmModule decoded = moduleArgument(args).getValidatedModule().getModule();
                JsValue[] entries = new JsValue[decoded.getExports().size()];
                // 선언 순서대로 {kind, name} 을 만든다.
                for (int index = 0; index < entries.length; index++) {
                    Export entry = decoded.getExports().get(index);
                    JsObject object = r.newObject();
                    object.createDataProperty("kind", JsString.of(kindName(entry.getKind())));
                    object.createDataProperty("name", JsString.of(entry.getName()));
                    entries[index] = object;
                }
                return new JsArray(r.getArrayPrototype(), entries);
            }
        });
        WebIdl.operation(realm, constructor, "imports", 1, new NativeFunction.Call() {
            /** Module.imports(module). */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                WasmModule decoded = moduleArgument(args).getValidatedModule().getModule();
                JsValue[] entries = new JsValue[decoded.getImports().size()];
                // 선언 순서대로 {kind, module, name} 을 만든다.
                for (int index = 0; index < entries.length; index++) {
                    Import entry = decoded.getImports().get(index);
                    JsObject object = r.newObject();
                    object.createDataProperty("kind", JsString.of(kindName(entry.getKind())));
                    object.createDataProperty("module", JsString.of(entry.getModule()));
                    object.createDataProperty("name", JsString.of(entry.getName()));
                    entries[index] = object;
                }
                return new JsArray(r.getArrayPrototype(), entries);
            }
        });
        WebIdl.operation(realm, constructor, "customSections", 2, new NativeFunction.Call() {
            /** Module.customSections(module, sectionName). */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                WebIdl.require(args, 2, "WebAssembly.Module.customSections");
                WasmModuleObject module = moduleArgument(args);
                String name = Ops.toString(args[1]);
                JsObject bufferPrototype = r.getIntrinsic("%ArrayBufferPrototype%");
                List<CustomSection> sections = module.getValidatedModule().getModule().getCustomSections();
                List<JsValue> entries = new ArrayList<JsValue>();
                // 이름이 같은 custom 섹션마다 내용 사본을 담는다.
                for (int index = 0; index < sections.size(); index++) {
                    if (name.equals(sections.get(index).getName())) {
                        entries.add(new ArrayBufferObject(bufferPrototype, sections.get(index).getData()));
                    }
                }
                return new JsArray(r.getArrayPrototype(), entries.toArray(new JsValue[entries.size()]));
            }
        });
    }

    /** Installs {@code WebAssembly.Instance}. / {@code WebAssembly.Instance} 를 설치한다.
     * @param realm realm / realm
     * @param namespace namespace / 네임스페이스
     * @param agent agent / 에이전트 */
    private static void instance(JsRealm realm, JsObject namespace, final WasmAgent agent) {
        JsObject prototype = WebIdl.interfaceObject(realm, namespace, "Instance", 1, new NativeFunction.Construct() {
            /** new WebAssembly.Instance(module, importObject). */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                WebIdl.require(args, 1, "WebAssembly.Instance");
                WasmModuleObject module = moduleArgument(args);
                JsValue imports = WasmNamespace.importObject(args, 1);
                return WasmNamespace.instantiate(r, module, WasmNamespace.readImports(r, module, imports, agent),
                        WebIdl.prototypeFor(r, newTarget, "Instance"), agent);
            }
        });
        WebIdl.attribute(realm, prototype, "exports", new NativeFunction.Call() {
            /** Returns [[Exports]]. / [[Exports]] 를 반환한다. */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                if (!(thisValue instanceof WasmInstanceObject)) {
                    throw JsException.typeError("Receiver is not a WebAssembly.Instance");
                }
                return ((WasmInstanceObject) thisValue).getExports();
            }
        }, null);
    }

    /** Installs {@code WebAssembly.Memory}. / {@code WebAssembly.Memory} 를 설치한다.
     * @param realm realm / realm
     * @param namespace namespace / 네임스페이스
     * @param agent agent / 에이전트 */
    private static void memory(JsRealm realm, JsObject namespace, final WasmAgent agent) {
        JsObject prototype = WebIdl.interfaceObject(realm, namespace, "Memory", 1, new NativeFunction.Construct() {
            /** new WebAssembly.Memory(descriptor). */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                WebIdl.require(args, 1, "WebAssembly.Memory");
                return createMemory(r, args[0], newTarget, agent);
            }
        });
        WebIdl.operation(realm, prototype, "grow", 1, new NativeFunction.Call() {
            /** memory.grow(delta). */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                WasmMemoryObject object = memoryReceiver(thisValue);
                WebIdl.require(args, 1, "WebAssembly.Memory.grow");
                long delta = WebIdl.enforceUnsignedLong(args[0], "delta");
                int previous = object.getMemory().grow((int) delta);
                if (previous < 0) {
                    throw JsException.rangeError("WebAssembly.Memory grow failed");
                }
                return JsNumber.of(previous);
            }
        });
        WebIdl.operation(realm, prototype, "toFixedLengthBuffer", 0, new NativeFunction.Call() {
            /** memory.toFixedLengthBuffer(). */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                return memoryReceiver(thisValue).toFixedLengthBuffer();
            }
        });
        WebIdl.operation(realm, prototype, "toResizableBuffer", 0, new NativeFunction.Call() {
            /** memory.toResizableBuffer(). */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                return memoryReceiver(thisValue).toResizableBuffer();
            }
        });
        WebIdl.attribute(realm, prototype, "buffer", new NativeFunction.Call() {
            /** Returns [[BufferObject]]. / [[BufferObject]] 를 반환한다. */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                return memoryReceiver(thisValue).getBuffer();
            }
        }, null);
    }

    /** Creates a Memory from a MemoryDescriptor. / MemoryDescriptor 로 Memory 를 만든다.
     * @param realm realm / realm
     * @param argument descriptor / 설명자
     * @param newTarget new.target / new.target
     * @param agent agent / 에이전트
     * @return memory object / 메모리 객체 */
    private static JsObject createMemory(JsRealm realm, JsValue argument, JsObject newTarget, WasmAgent agent) {
        JsObject descriptor = WebIdl.dictionary(argument, "MemoryDescriptor");
        // 사전 멤버는 이름 순서(initial, maximum)로 읽고 바로 변환한다.
        JsValue initialValue = WebIdl.member(descriptor, "initial");
        if (initialValue.isUndefined()) {
            throw JsException.typeError("MemoryDescriptor.initial is required");
        }
        long initial = WebIdl.enforceUnsignedLong(initialValue, "initial");
        JsValue maximumValue = WebIdl.member(descriptor, "maximum");
        long maximum = maximumValue.isUndefined() ? -1 : WebIdl.enforceUnsignedLong(maximumValue, "maximum");
        if (initial > LinearMemory.MAX_PAGES || maximum > LinearMemory.MAX_PAGES
                || maximum >= 0 && maximum < initial) {
            throw JsException.rangeError("Invalid WebAssembly.Memory limits");
        }
        LinearMemory memory;
        try {
            memory = new LinearMemory(new MemoryType(new Limits((int) initial, (int) maximum)));
        } catch (WasmTrapException failure) {
            throw JsException.rangeError("WebAssembly.Memory allocation failed");
        }
        return new WasmMemoryObject(WebIdl.prototypeFor(realm, newTarget, "Memory"), agent, memory);
    }

    /** Installs {@code WebAssembly.Table}. / {@code WebAssembly.Table} 을 설치한다.
     * @param realm realm / realm
     * @param namespace namespace / 네임스페이스
     * @param agent agent / 에이전트 */
    private static void table(JsRealm realm, JsObject namespace, final WasmAgent agent) {
        JsObject prototype = WebIdl.interfaceObject(realm, namespace, "Table", 1, new NativeFunction.Construct() {
            /** new WebAssembly.Table(descriptor, value). */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                WebIdl.require(args, 1, "WebAssembly.Table");
                return createTable(r, args, newTarget, agent);
            }
        });
        WebIdl.operation(realm, prototype, "grow", 1, new NativeFunction.Call() {
            /** table.grow(delta, value). */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                WasmTableObject object = tableReceiver(thisValue);
                WebIdl.require(args, 1, "WebAssembly.Table.grow");
                long delta = WebIdl.enforceUnsignedLong(args[0], "delta");
                TableInstance table = object.getTable();
                WasmValue reference = optionalReference(args, 1, table.getElementType(), agent);
                if (table.size() + delta > WasmLimits.MAX_TABLE_SIZE) {
                    throw JsException.rangeError("WebAssembly.Table grow exceeds the maximum size");
                }
                int previous = table.grow((int) delta, reference);
                if (previous < 0) {
                    throw JsException.rangeError("WebAssembly.Table grow failed");
                }
                return JsNumber.of(previous);
            }
        });
        WebIdl.operation(realm, prototype, "get", 1, new NativeFunction.Call() {
            /** table.get(index). */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                WasmTableObject object = tableReceiver(thisValue);
                WebIdl.require(args, 1, "WebAssembly.Table.get");
                int index = tableIndex(object.getTable(), WebIdl.enforceUnsignedLong(args[0], "index"));
                return WasmValueConversions.toJs(object.getTable().get(index), object.getAgent());
            }
        });
        WebIdl.operation(realm, prototype, "set", 1, new NativeFunction.Call() {
            /** table.set(index, value). */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                WasmTableObject object = tableReceiver(thisValue);
                WebIdl.require(args, 1, "WebAssembly.Table.set");
                long index = WebIdl.enforceUnsignedLong(args[0], "index");
                WasmValue reference = optionalReference(args, 1, object.getTable().getElementType(), agent);
                object.getTable().set(tableIndex(object.getTable(), index), reference);
                return Js.UNDEFINED;
            }
        });
        WebIdl.attribute(realm, prototype, "length", new NativeFunction.Call() {
            /** Returns the table size. / 테이블 크기를 반환한다. */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                return JsNumber.of(tableReceiver(thisValue).getTable().size());
            }
        }, null);
    }

    /** Creates a Table from a TableDescriptor. / TableDescriptor 로 Table 을 만든다.
     * @param realm realm / realm
     * @param args constructor arguments / 생성자 인수
     * @param newTarget new.target / new.target
     * @param agent agent / 에이전트
     * @return table object / 테이블 객체 */
    private static JsObject createTable(JsRealm realm, JsValue[] args, JsObject newTarget, WasmAgent agent) {
        JsObject descriptor = WebIdl.dictionary(args[0], "TableDescriptor");
        // 사전 멤버는 이름 순서(element, initial, maximum)로 읽는다.
        JsValue elementValue = WebIdl.member(descriptor, "element");
        if (elementValue.isUndefined()) {
            throw JsException.typeError("TableDescriptor.element is required");
        }
        String element = Ops.toString(elementValue);
        ValueType type;
        if ("anyfunc".equals(element)) {
            type = ValueType.FUNCREF;
        } else if ("externref".equals(element)) {
            type = ValueType.EXTERNREF;
        } else {
            throw JsException.typeError("Unknown table element type " + element);
        }
        JsValue initialValue = WebIdl.member(descriptor, "initial");
        if (initialValue.isUndefined()) {
            throw JsException.typeError("TableDescriptor.initial is required");
        }
        long initial = WebIdl.enforceUnsignedLong(initialValue, "initial");
        JsValue maximumValue = WebIdl.member(descriptor, "maximum");
        long maximum = maximumValue.isUndefined() ? -1 : WebIdl.enforceUnsignedLong(maximumValue, "maximum");
        if (maximum >= 0 && maximum < initial) {
            throw JsException.rangeError("Table maximum is smaller than initial");
        }
        if (initial > WasmLimits.MAX_TABLE_SIZE) {
            throw JsException.rangeError("Table initial size is too large");
        }
        WasmValue reference = optionalReference(args, 1, type, agent);
        TableInstance table = new TableInstance(new TableType(type, new Limits((int) initial, (int) maximum,
                maximum >= 0)));
        // 모든 항목을 초기 참조로 채운다.
        for (int index = 0; index < table.size(); index++) {
            table.set(index, reference);
        }
        return new WasmTableObject(WebIdl.prototypeFor(realm, newTarget, "Table"), agent, table);
    }

    /** Converts an optional reference argument; missing means DefaultValue. / 선택 참조 인수를 변환한다. 없으면 DefaultValue 다.
     * @param args arguments / 인수
     * @param position argument position / 인수 위치
     * @param type reference type / 참조 타입
     * @param agent agent / 에이전트
     * @return reference / 참조 */
    private static WasmValue optionalReference(JsValue[] args, int position, ValueType type, WasmAgent agent) {
        // 테이블 연산은 인수 개수로 판단한다. 명시한 undefined 는 값으로 변환한다(WPT 와 구현 관행).
        if (args.length <= position) {
            return WasmValueConversions.defaultValue(type, agent);
        }
        return WasmValueConversions.toWasm(args[position], type, agent);
    }

    /** Checks a table index. / 테이블 인덱스를 검사한다.
     * @param table table / 테이블
     * @param index requested index / 요청 인덱스
     * @return valid index / 유효한 인덱스 */
    private static int tableIndex(TableInstance table, long index) {
        if (index >= table.size()) {
            throw JsException.rangeError("Table index is out of bounds");
        }
        return (int) index;
    }

    /** Installs {@code WebAssembly.Global}. / {@code WebAssembly.Global} 을 설치한다.
     * @param realm realm / realm
     * @param namespace namespace / 네임스페이스
     * @param agent agent / 에이전트 */
    private static void global(JsRealm realm, JsObject namespace, final WasmAgent agent) {
        JsObject prototype = WebIdl.interfaceObject(realm, namespace, "Global", 1, new NativeFunction.Construct() {
            /** new WebAssembly.Global(descriptor, v). */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                WebIdl.require(args, 1, "WebAssembly.Global");
                return createGlobal(r, args, newTarget, agent);
            }
        });
        WebIdl.operation(realm, prototype, "valueOf", 0, new NativeFunction.Call() {
            /** global.valueOf(). */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                return globalValue(globalReceiver(thisValue));
            }
        });
        WebIdl.attribute(realm, prototype, "value", new NativeFunction.Call() {
            /** Returns GetGlobalValue. / GetGlobalValue 를 반환한다. */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                return globalValue(globalReceiver(thisValue));
            }
        }, new NativeFunction.Call() {
            /** Writes the global. / 전역에 쓴다. */
            public JsValue call(JsRealm r, JsValue thisValue, JsValue[] args) {
                WasmGlobalObject object = globalReceiver(thisValue);
                GlobalType type = object.getGlobal().getType();
                if (type.getValueType() == ValueType.V128) {
                    throw JsException.typeError("v128 globals cannot be accessed from JavaScript");
                }
                if (!type.isMutable()) {
                    throw JsException.typeError("Global is immutable");
                }
                object.getGlobal().set(WasmValueConversions.toWasm(Js.arg(args, 0), type.getValueType(), object.getAgent()));
                return Js.UNDEFINED;
            }
        });
    }

    /** Implements GetGlobalValue. / GetGlobalValue 를 구현한다.
     * @param object global object / 전역 객체
     * @return JS value / JS 값 */
    private static JsValue globalValue(WasmGlobalObject object) {
        if (object.getGlobal().getType().getValueType() == ValueType.V128) {
            throw JsException.typeError("v128 globals cannot be accessed from JavaScript");
        }
        return WasmValueConversions.toJs(object.getGlobal().get(), object.getAgent());
    }

    /** Creates a Global from a GlobalDescriptor. / GlobalDescriptor 로 Global 을 만든다.
     * @param realm realm / realm
     * @param args constructor arguments / 생성자 인수
     * @param newTarget new.target / new.target
     * @param agent agent / 에이전트
     * @return global object / 전역 객체 */
    private static JsObject createGlobal(JsRealm realm, JsValue[] args, JsObject newTarget, WasmAgent agent) {
        JsObject descriptor = WebIdl.dictionary(args[0], "GlobalDescriptor");
        // 사전 멤버는 이름 순서(mutable, value)로 읽는다.
        boolean mutable = Ops.toBoolean(WebIdl.member(descriptor, "mutable"));
        JsValue typeValue = WebIdl.member(descriptor, "value");
        if (typeValue.isUndefined()) {
            throw JsException.typeError("GlobalDescriptor.value is required");
        }
        ValueType type = valueType(Ops.toString(typeValue));
        if (type == ValueType.V128) {
            throw JsException.typeError("v128 globals cannot be created from JavaScript");
        }
        WasmValue value = args.length <= 1 || args[1].isUndefined()
                ? WasmValueConversions.defaultValue(type, agent)
                : WasmValueConversions.toWasm(args[1], type, agent);
        GlobalInstance instance = new GlobalInstance(new GlobalType(type, mutable), value);
        return new WasmGlobalObject(WebIdl.prototypeFor(realm, newTarget, "Global"), agent, instance);
    }

    /** Maps a ValueType enumeration string. / ValueType 열거 문자열을 대응한다.
     * @param name enumeration value / 열거 값
     * @return value type / 값 타입 */
    private static ValueType valueType(String name) {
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
        if ("anyfunc".equals(name)) {
            return ValueType.FUNCREF;
        }
        throw JsException.typeError("Unknown value type " + name);
    }

    /** Requires a Module argument. / Module 인수를 요구한다.
     * @param args arguments / 인수
     * @return module / 모듈 */
    static WasmModuleObject moduleArgument(JsValue[] args) {
        JsValue value = Js.arg(args, 0);
        if (!(value instanceof WasmModuleObject)) {
            throw JsException.typeError("Argument is not a WebAssembly.Module");
        }
        return (WasmModuleObject) value;
    }

    /** Requires a Memory receiver. / Memory 수신자를 요구한다.
     * @param value this / this
     * @return memory / 메모리 */
    private static WasmMemoryObject memoryReceiver(JsValue value) {
        if (!(value instanceof WasmMemoryObject)) {
            throw JsException.typeError("Receiver is not a WebAssembly.Memory");
        }
        return (WasmMemoryObject) value;
    }

    /** Requires a Table receiver. / Table 수신자를 요구한다.
     * @param value this / this
     * @return table / 테이블 */
    private static WasmTableObject tableReceiver(JsValue value) {
        if (!(value instanceof WasmTableObject)) {
            throw JsException.typeError("Receiver is not a WebAssembly.Table");
        }
        return (WasmTableObject) value;
    }

    /** Requires a Global receiver. / Global 수신자를 요구한다.
     * @param value this / this
     * @return global / 전역 */
    private static WasmGlobalObject globalReceiver(JsValue value) {
        if (!(value instanceof WasmGlobalObject)) {
            throw JsException.typeError("Receiver is not a WebAssembly.Global");
        }
        return (WasmGlobalObject) value;
    }

    /** Returns the JS name of an external kind. / 외부 종류의 JS 이름을 반환한다.
     * @param kind binary kind / 바이너리 종류
     * @return function, table, memory or global */
    private static String kindName(int kind) {
        return kind == 0 ? "function" : kind == 1 ? "table" : kind == 2 ? "memory" : "global";
    }
}
