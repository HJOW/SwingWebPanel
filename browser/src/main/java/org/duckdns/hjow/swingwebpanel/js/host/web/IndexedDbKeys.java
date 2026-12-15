package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsArray;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsNumber;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsString;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.IteratorHelper;
import org.duckdns.hjow.swingwebpanel.js.IteratorRecord;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.WellKnownSymbols;
import org.duckdns.hjow.swingwebpanel.js.builtins.datajson.DataAccess;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.ArrayBufferObject;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.DataViewObject;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrayObject;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrays;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.js.dom.DomExceptionObjects;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbKey;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbKeyPath;
import org.duckdns.hjow.swingwebpanel.storage.indexeddb.IdbKeyRange;

/** Converts JavaScript IndexedDB keys and installs IDBKeyRange in a realm. / 자바스크립트 IndexedDB 키를 변환하고 렐름에 IDBKeyRange를 설치한다. */
final class IndexedDbKeys {
    /** Maximum nesting of array keys. / 배열 키의 최대 중첩 깊이. */
    private static final int MAX_DEPTH = 128;
    /** Maximum size budget for one converted key. / 변환한 키 한 개의 최대 크기 예산. */
    private static final int MAX_BYTES = 8 * 1024 * 1024;
    /** Maximum total number of keys and subkeys in a conversion. / 한 번의 변환에서 전체 키와 하위 키의 최대 개수. */
    private static final int MAX_ITEMS = 65536;

    /** Realm of copied Date, ArrayBuffer, array and range values. / 복사한 Date·ArrayBuffer·배열·범위 값을 소유하는 렐름. */
    private final JsRealm realm;
    /** Bridge for browser exception objects. / 브라우저 예외 객체를 제공하는 브리지. */
    private final DomBridge bridge;
    /** IDBKeyRange instance prototype. / IDBKeyRange 인스턴스 프로토타입. */
    private JsObject prototype;

    /** Binds the conversion and range functionality to one realm. / 변환과 범위 기능을 렐름 하나에 연결한다. */
    IndexedDbKeys(DomBridge bridge) {
        this.realm = bridge.getRealm();
        this.bridge = bridge;
    }

    /** Installs IDBKeyRange alongside an IndexedDB factory. / IndexedDB 팩토리와 함께 IDBKeyRange를 설치한다. */
    void install() {
        Natives.ClassDef range = Natives.defineClass(realm, realm.getGlobalObject(), "IDBKeyRange", 0, null, null);
        prototype = range.prototype;
        Natives.method(realm, range.constructor, "only", 1, this, "only");
        Natives.method(realm, range.constructor, "lowerBound", 1, this, "lowerBound");
        Natives.method(realm, range.constructor, "upperBound", 1, this, "upperBound");
        Natives.method(realm, range.constructor, "bound", 2, this, "bound");
        Natives.getter(realm, prototype, "lower", this, "lower");
        Natives.getter(realm, prototype, "upper", this, "upper");
        Natives.getter(realm, prototype, "lowerOpen", this, "lowerOpen");
        Natives.getter(realm, prototype, "upperOpen", this, "upperOpen");
        Natives.method(realm, prototype, "includes", 1, this, "includes");
    }

    /** Converts a JavaScript value to a key or returns null for an invalid key. / 자바스크립트 값을 키로 바꾸고 잘못된 키이면 null을 반환한다. */
    static IdbKey convert(JsValue value) {
        return convert(value, new Conversion(), 0);
    }

    /** Converts a top-level multiEntry array into distinct valid index keys in input order. / 최상위 multiEntry 배열을 입력 순서의 서로 다른 유효 인덱스 키로 변환한다. */
    static IdbKey convertMultiEntry(JsValue value) {
        if (!(value instanceof JsArray)) {
            return convert(value);
        }
        JsArray array = (JsArray) value;
        long length = array.getLength();
        if (length > MAX_ITEMS) {
            return null;
        }
        Conversion context = new Conversion();
        context.seen.put(array, Boolean.TRUE);
        Set<IdbKey> keys = new LinkedHashSet<IdbKey>();
        for (int index = 0; index < length; index++) { // 유효한 하위 키만 뽑고 중복이나 예외는 인덱스 입력에서 제외한다.
            try {
                IdbKey key = convert(array.get(Integer.toString(index)), context, 1);
                if (key != null) {
                    keys.add(key);
                }
            } catch (JsException invalid) {
                // 잘못된 인덱스 항목은 건너뛴다.
            }
        }
        return IdbKey.array(new ArrayList<IdbKey>(keys));
    }

    /** Interprets a WebIDL key path as a string, sequence, or absent path. / WebIDL 키 경로를 문자열·시퀀스 또는 빠진 경로로 해석한다. */
    IdbKeyPath keyPath(JsValue input) {
        if (input.isNullOrUndefined()) {
            return null;
        }
        try {
            JsValue method = input instanceof JsObject ? Ops.getMethod(realm, input, WellKnownSymbols.ITERATOR) : Js.UNDEFINED;
            if (!method.isUndefined()) {
                IteratorRecord iterator = new IteratorRecord(IteratorHelper.getIteratorFromMethod(input, method));
                try {
                    List<String> paths = new ArrayList<String>();
                    for (JsValue part = iterator.stepValue(); part != null; part = iterator.stepValue()) { // WebIDL 시퀀스의 요소별 DOMString 변환을 적용한다.
                        if (paths.size() >= MAX_ITEMS) {
                            throw dataError("The IndexedDB key path sequence is too long");
                        }
                        paths.add(Ops.toString(part));
                    }
                    return IdbKeyPath.sequence(paths);
                } catch (JsException failure) {
                    iterator.closeOnError();
                    throw failure;
                }
            }
            return IdbKeyPath.single(Ops.toString(input));
        } catch (IllegalArgumentException invalid) {
            throw new JsException(DomExceptionObjects.create(bridge, "SyntaxError", invalid.getMessage()));
        }
    }

    /** Converts a stored key path into the interface's string or sequence value. / 저장한 키 경로를 인터페이스의 문자열 또는 시퀀스 값으로 변환한다. */
    JsValue pathValue(IdbKeyPath path) {
        if (path == null) {
            return Js.NULL;
        }
        if (!path.isCompound()) {
            return Js.str(path.paths().get(0));
        }
        List<JsValue> list = new ArrayList<JsValue>();
        for (String item : path.paths()) { // 경로 조각을 원래의 선언 순서대로 반환한다.
            list.add(Js.str(item));
        }
        return realm.newArray(list);
    }

    /** Extracts a value from an already deserialized record, returning Java null for a missing path. / 역직렬화한 레코드의 경로에서 값을 구한다. 경로가 없으면 Java null을 반환한다. */
    JsValue evaluatePath(JsValue input, IdbKeyPath path) {
        if (!path.isCompound()) {
            return evaluatePath(input, path.paths().get(0));
        }
        List<JsValue> list = new ArrayList<JsValue>();
        for (String part : path.paths()) { // 복합 키가 참조한 경로 모두에서 값을 찾아야 한다.
            JsValue selected = evaluatePath(input, part);
            if (selected == null) {
                return null;
            }
            list.add(selected);
        }
        return realm.newArray(list);
    }

    /** Evaluates one scalar key path using only copied values and specified builtin attributes. / 복사된 값과 규격의 내장 속성만으로 단일 키 경로를 계산한다. */
    private static JsValue evaluatePath(JsValue input, String path) {
        if (path.length() == 0) {
            return input;
        }
        JsValue current = input;
        for (String segment : path.split("\\.", -1)) { // 상속된 속성을 제외하고 각 경로 조각을 순서대로 읽는다.
            current = pathProperty(current, segment);
            if (current == null || current.isUndefined()) {
                return null;
            }
        }
        return current;
    }

    /** Gets a copied own property or one of the IndexedDB key path slot values. / 복사된 자체 속성 또는 IndexedDB 키 경로의 슬롯 값을 읽는다. */
    private static JsValue pathProperty(JsValue value, String name) {
        if ("length".equals(name) && value instanceof JsString) {
            return Js.num(((JsString) value).getValue().length());
        }
        if ("length".equals(name) && value instanceof JsArray) {
            return Js.num(((JsArray) value).getLength());
        }
        if (value instanceof BlobApi.BlobObject) {
            BlobApi.BlobObject blob = (BlobApi.BlobObject) value;
            if ("size".equals(name)) {
                return Js.num(blob.size());
            }
            if ("type".equals(name)) {
                return Js.str(blob.type);
            }
        }
        if (value instanceof BlobApi.FileObject) {
            BlobApi.FileObject file = (BlobApi.FileObject) value;
            if ("name".equals(name)) {
                return Js.str(file.name);
            }
            if ("lastModified".equals(name)) {
                return Js.num(file.lastModified);
            }
        }
        if (!(value instanceof JsObject)) {
            return null;
        }
        JsObject object = (JsObject) value;
        return object.hasOwnProperty(name) ? object.get(name) : null;
    }

    /** Checks a deserialized record before creating properties for a generated key. / 생성 키 속성을 만들기 전에 역직렬화한 레코드를 검증한다. */
    boolean canInject(JsValue record, IdbKeyPath path) {
        if (path.isCompound() || path.paths().get(0).length() == 0) {
            return false;
        }
        String[] names = path.paths().get(0).split("\\.", -1);
        JsValue current = record;
        for (int index = 0; index < names.length - 1; index++) { // 중간 단계가 객체나 배열이 아니면 새 키를 만들 수 없다.
            if (!canCreateProperty(current)) {
                return false;
            }
            JsObject object = (JsObject) current;
            if (!object.hasOwnProperty(names[index])) {
                return true;
            }
            current = object.get(names[index]);
        }
        return canCreateProperty(current);
    }

    /** Inserts a key as own data into a previously checked deserialized value. / 검증을 마친 역직렬화 값에 생성 키를 자체 데이터로 넣는다. */
    void inject(JsValue record, IdbKeyPath path, IdbKey generated) {
        if (!canInject(record, path)) {
            throw dataError("A generated key cannot be inserted into this value");
        }
        String[] parts = path.paths().get(0).split("\\.", -1);
        JsObject current = (JsObject) record;
        for (int index = 0; index < parts.length - 1; index++) { // 없는 중간 경로에 일반 객체의 자체 속성을 만든다.
            if (!current.hasOwnProperty(parts[index])) {
                current.createDataProperty(parts[index], realm.newObject());
            }
            current = (JsObject) current.get(parts[index]);
        }
        if (!current.createDataProperty(parts[parts.length - 1], value(generated))) {
            throw dataError("The generated key could not be inserted");
        }
    }

    /** Restricts generated keys to cloned ordinary objects and arrays. / 생성 키 삽입 대상은 복제한 일반 객체와 배열로 제한한다. */
    private boolean canCreateProperty(JsValue value) {
        return value instanceof JsArray || value instanceof JsObject && ((JsObject) value).getPrototypeOf() == realm.getObjectPrototype();
    }

    /** Converts a required key, reporting invalid values as DataError. / 필수 키를 변환하고 유효하지 않은 값은 DataError로 알린다. */
    IdbKey requireKey(JsValue value) {
        IdbKey key = convert(value);
        if (key == null) {
            throw dataError("The supplied value is not a valid IndexedDB key");
        }
        return key;
    }

    /** Converts a query that is a key, a key range or optionally an absent value. / 키·키 범위 또는 선택적으로 빠진 조회 값을 변환한다. */
    IdbKeyRange query(JsValue query, boolean allowUnbounded) {
        if (query instanceof RangeObject) {
            return ((RangeObject) query).range;
        }
        if (query.isNullOrUndefined() && allowUnbounded) {
            return IdbKeyRange.ALL;
        }
        IdbKey single = requireKey(query);
        return new IdbKeyRange(single, single, false, false);
    }

    /** Checks whether a value implements the IDBKeyRange interface. / 값이 IDBKeyRange 인터페이스를 구현하는지 확인한다. */
    boolean isRange(JsValue value) {
        return value instanceof RangeObject;
    }

    /** Compares two required JavaScript keys using IndexedDB ordering. / 필수 자바스크립트 키 두 개를 IndexedDB 순서로 비교한다. */
    JsValue compare(JsValue self, JsValue[] args) {
        Natives.requireArgs(args, 2, "cmp", "IDBFactory");
        IdbKey first = requireKey(args[0]);
        return Js.num(first.compareTo(requireKey(args[1])));
    }

    /** Constructs a range that matches only one key. / 키 하나에만 해당하는 범위를 만든다. */
    JsValue only(JsValue self, JsValue[] args) {
        Natives.requireArgs(args, 1, "only", "IDBKeyRange");
        IdbKey key = requireKey(args[0]);
        return wrap(key, key, false, false);
    }

    /** Constructs a range with a lower bound. / 하한이 있는 범위를 만든다. */
    JsValue lowerBound(JsValue self, JsValue[] args) {
        Natives.requireArgs(args, 1, "lowerBound", "IDBKeyRange");
        return wrap(requireKey(args[0]), null, Ops.toBoolean(Js.arg(args, 1)), true);
    }

    /** Constructs a range with an upper bound. / 상한이 있는 범위를 만든다. */
    JsValue upperBound(JsValue self, JsValue[] args) {
        Natives.requireArgs(args, 1, "upperBound", "IDBKeyRange");
        return wrap(null, requireKey(args[0]), true, Ops.toBoolean(Js.arg(args, 1)));
    }

    /** Constructs a range with two checked bounds. / 두 한계를 검증한 범위를 만든다. */
    JsValue bound(JsValue self, JsValue[] args) {
        Natives.requireArgs(args, 2, "bound", "IDBKeyRange");
        return wrap(requireKey(args[0]), requireKey(args[1]), Ops.toBoolean(Js.arg(args, 2)), Ops.toBoolean(Js.arg(args, 3)));
    }

    /** Reads a detached copy of the lower bound's value. / 하한 값의 분리된 복사본을 읽는다. */
    JsValue lower(JsValue self, JsValue[] args) {
        return value(Natives.self(self, RangeObject.class).range.lower());
    }

    /** Reads a detached copy of the upper bound's value. / 상한 값의 분리된 복사본을 읽는다. */
    JsValue upper(JsValue self, JsValue[] args) {
        return value(Natives.self(self, RangeObject.class).range.upper());
    }

    /** Returns whether the lower bound is open. / 하한이 열려 있는지 반환한다. */
    JsValue lowerOpen(JsValue self, JsValue[] args) {
        return Js.bool(Natives.self(self, RangeObject.class).range.lowerOpen());
    }

    /** Returns whether the upper bound is open. / 상한이 열려 있는지 반환한다. */
    JsValue upperOpen(JsValue self, JsValue[] args) {
        return Js.bool(Natives.self(self, RangeObject.class).range.upperOpen());
    }

    /** Checks whether the converted key belongs to this range. / 변환한 키가 이 범위에 속하는지 확인한다. */
    JsValue includes(JsValue self, JsValue[] args) {
        IdbKeyRange range = Natives.self(self, RangeObject.class).range;
        Natives.requireArgs(args, 1, "includes", "IDBKeyRange");
        return Js.bool(range.includes(requireKey(args[0])));
    }

    /** Copies a storage key into JavaScript without sharing its mutable inputs. / 변경 가능한 입력을 공유하지 않고 저장 키를 자바스크립트 값으로 복사한다. */
    JsValue value(IdbKey key) {
        if (key == null) {
            return Js.UNDEFINED;
        }
        switch (key.kind()) { // 저장된 타입에 맞는 렐름 값을 새로 만든다.
            case NUMBER:
                return Js.num(key.numericValue());
            case DATE:
                return DataAccess.newDate(realm, key.numericValue());
            case STRING:
                return Js.str(key.stringValue());
            case BINARY:
                return TypedArrays.newArrayBuffer(realm, key.binaryValue());
            case ARRAY:
                List<JsValue> result = new ArrayList<JsValue>(key.arrayValue().size());
                for (IdbKey child : key.arrayValue()) { // 배열의 하위 키를 순서대로 복사한다.
                    result.add(value(child));
                }
                return realm.newArray(result);
            default:
                throw new AssertionError(key.kind());
        }
    }

    /** Converts the complete key under one budget and seen-array set. / 한 번의 예산과 방문 배열 집합 안에서 전체 키를 변환한다. */
    private static IdbKey convert(JsValue input, Conversion context, int depth) {
        if (depth > MAX_DEPTH || context.items-- <= 0) {
            return null;
        }
        if (input instanceof JsNumber) {
            double number = ((JsNumber) input).getValue();
            return Double.isNaN(number) ? null : IdbKey.number(number);
        }
        if (DataAccess.isDate(input)) {
            double time = DataAccess.dateValue((JsObject) input);
            return Double.isNaN(time) ? null : IdbKey.date(time);
        }
        if (input instanceof JsString) {
            String text = ((JsString) input).getValue();
            return context.reserve(2L * text.length()) ? IdbKey.string(text) : null;
        }
        ArrayBufferObject buffer = TypedArrays.bufferOf(input);
        if (buffer != null) {
            if (buffer.isShared() || buffer.isDetached()) { // 공유 저장소와 분리된 버퍼는 키로 사용할 수 없다.
                return null;
            }
            int count = input instanceof TypedArrayObject ? ((TypedArrayObject) input).getByteLength()
                    : input instanceof DataViewObject ? ((DataViewObject) input).getByteLength() : buffer.getByteLength();
            return context.reserve(count) ? IdbKey.binary(TypedArrays.copyBytes(input)) : null;
        }
        if (input instanceof JsArray) {
            return convertArray((JsArray) input, context, depth);
        }
        return null;
    }

    /** Converts an array in index order, rejecting holes and a repeated array object. / 배열을 인덱스 순서로 변환하며 빈 슬롯과 반복 배열 객체를 거부한다. */
    private static IdbKey convertArray(JsArray array, Conversion context, int depth) {
        if (context.seen.put(array, Boolean.TRUE) != null) {
            return null;
        }
        long length = (long) Ops.toLength(array.get("length"));
        if (length > context.items) {
            return null;
        }
        List<IdbKey> keys = new ArrayList<IdbKey>((int) length);
        for (int index = 0; index < length; index++) { // 상속한 인덱스는 빈 슬롯을 채우지 못한다.
            String property = Integer.toString(index);
            if (!array.hasOwnProperty(property)) {
                return null;
            }
            IdbKey key = convert(array.get(property), context, depth + 1);
            if (key == null) {
                return null;
            }
            keys.add(key);
        }
        return IdbKey.array(keys);
    }

    /** Wraps valid bounds as a script IDBKeyRange. / 유효한 한계값을 스크립트 IDBKeyRange로 감싼다. */
    private JsObject wrap(IdbKey lower, IdbKey upper, boolean lowerOpen, boolean upperOpen) {
        try {
            return new RangeObject(prototype, new IdbKeyRange(lower, upper, lowerOpen, upperOpen));
        } catch (IllegalArgumentException invalid) {
            throw dataError(invalid.getMessage());
        }
    }

    /** Creates an IndexedDB DataError exception. / IndexedDB DataError 예외를 만든다. */
    private JsException dataError(String message) {
        return new JsException(DomExceptionObjects.create(bridge, "DataError", message));
    }

    /** Budget and seen objects used by one key conversion. / 한 번의 키 변환에서 쓰는 예산과 방문 객체. */
    private static final class Conversion {
        /** Arrays already visited in this conversion. / 현재 변환에서 이미 방문한 배열. */
        final IdentityHashMap<JsArray, Boolean> seen = new IdentityHashMap<JsArray, Boolean>();
        /** Remaining keys that may be visited. / 앞으로 방문할 수 있는 남은 키 수. */
        int items = MAX_ITEMS;
        /** Remaining bytes for strings and buffers. / 문자열과 버퍼 데이터에 남은 바이트 수. */
        long bytes = MAX_BYTES;

        /** Charges bytes without allocating beyond the conversion budget. / 변환 예산 밖에 할당하지 않도록 바이트를 차감한다. */
        boolean reserve(long amount) {
            if (amount > bytes) {
                return false;
            }
            bytes -= amount;
            return true;
        }
    }

    /** Script object carrying a checked immutable range. / 검증한 불변 범위를 보관하는 스크립트 객체. */
    private static final class RangeObject extends JsObject {
        /** Immutable key range. / 불변 키 범위. */
        final IdbKeyRange range;

        /** Creates an object with the realm's range prototype. / 렐름의 범위 프로토타입을 가진 객체를 만든다. */
        RangeObject(JsObject prototype, IdbKeyRange range) {
            super(prototype);
            this.range = range;
        }
    }
}
