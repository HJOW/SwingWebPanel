package org.duckdns.hjow.swingwebpanel.js.host.structured;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredClone.Cell;
import org.duckdns.hjow.swingwebpanel.js.host.web.CryptoKeyObject;
import org.duckdns.hjow.swingwebpanel.js.host.web.RtcCertificateObject;

/** Binary representation of a structured clone graph in a process-local storage file. / 프로세스 내부 저장 파일의 구조화 복제 그래프 이진 표현. */
public final class CloneStorageFormat {
    /** Tag for an undefined primitive. / undefined 원시 값 태그. */
    private static final int UNDEFINED = 0;
    /** Tag for a null primitive. / null 원시 값 태그. */
    private static final int NULL = 1;
    /** Tag for a true primitive. / true 원시 값 태그. */
    private static final int TRUE = 2;
    /** Tag for a false primitive. / false 원시 값 태그. */
    private static final int FALSE = 3;
    /** Tag for a double primitive. / double 원시 값 태그. */
    private static final int NUMBER = 4;
    /** Tag for a BigInt primitive. / BigInt 원시 값 태그. */
    private static final int BIGINT = 5;
    /** Tag for a string primitive. / 문자열 원시 값 태그. */
    private static final int STRING = 6;
    /** Tag for a reference to another numbered cell. / 번호가 매겨진 다른 칸 참조 태그. */
    private static final int REFERENCE = 7;
    /** Tag for an absent optional parameter in a stored cell. / 저장 칸에 선택 매개변수가 없음을 나타내는 태그. */
    private static final int ABSENT = 8;
    /** Upper bound for data of a single stored graph. / 저장 그래프 한 개의 데이터 상한. */
    private static final int MAX_BYTES = (int) StructuredClone.DEFAULT_MAX_BYTES;

    /** Static binary graph utilities only. / 정적 이진 그래프 유틸리티만 제공한다. */
    private CloneStorageFormat() {
    }

    /** Stores opaque capability payloads separately from the public bytes of one file revision. / 파일 리비전 하나의 공개 바이트에서 불투명 기능 객체를 분리해 보관한다. */
    public static final class Handles {
        /** Opaque capability snapshots by file-local number. / 파일 내부 번호별 불투명 기능 스냅샷. */
        private final List<Object> values = new ArrayList<Object>();
        /** Object identity to file-local number during writing. / 쓰는 동안 객체 식별자에서 파일 내부 번호로의 매핑. */
        private final IdentityHashMap<Object, Integer> numbers = new IdentityHashMap<Object, Integer>();
        /** Keeps non-exportable keys in this process for the lifetime of the file revision. / 파일 리비전의 수명 동안 내보낼 수 없는 키를 현재 프로세스에 보관한다. */
        public Handles() {
        }
        /** Assigns a numeric capability reference. / 숫자로 된 기능 참조를 할당한다. */
        private int add(Object value) {
            Integer index = numbers.get(value);
            if (index == null) {
                index = Integer.valueOf(values.size());
                values.add(value);
                numbers.put(value, index);
            }
            return index.intValue();
        }
        /** Checks the referenced capability's kind before returning it. / 참조된 기능의 종류를 확인한 뒤 반환한다. */
        private Object get(int index, Class<?> type) throws IOException {
            if (index < 0 || index >= values.size() || !type.isInstance(values.get(index))) {
                throw new IOException("Invalid IndexedDB capability reference");
            }
            return values.get(index);
        }
    }

    /** Writes one immutable cloned graph using length-checked primitives and numbered references. / 길이를 검사한 원시 값과 번호 참조로 불변 복제 그래프를 기록한다. */
    public static void write(DataOutputStream out, ClonedValue value, Handles handles) throws IOException {
        if (value.sharedScope != null) {
            throw new IOException("Shared memory cannot be saved to IndexedDB");
        }
        out.writeLong(value.getSize());
        out.writeInt(value.cells.length);
        writeValue(out, value.root);
        for (Cell cell : value.cells) { // 객체 참조는 칸 번호로 저장해 순환과 공유 관계를 보존한다.
            out.writeByte(cell.kind);
            writeCell(out, cell, handles);
        }
    }

    /** Reads one graph after checking cell types, references and encoded lengths. / 칸 종류, 참조 및 인코딩 길이를 검사하며 그래프 하나를 읽는다. */
    public static ClonedValue read(DataInputStream in, Handles handles) throws IOException {
        long size = in.readLong();
        if (size < 0 || size > MAX_BYTES) {
            throw new IOException("Invalid IndexedDB graph size");
        }
        int count = readLength(in, StructuredClone.MAX_CELLS, 1);
        Object root = readValue(in, count);
        if (root == null) {
            throw new IOException("Absent IndexedDB root");
        }
        Cell[] cells = new Cell[count];
        for (int i = 0; i < count; i++) { // 각 칸은 현재 버전에서 허용한 종류만 읽는다.
            Cell cell = new Cell(in.readUnsignedByte());
            readCell(in, cell, count, handles);
            cells[i] = cell;
        }
        for (Cell cell : cells) { // 뷰의 참조가 실제 버퍼를 가리키는지 확인한다.
            if ((cell.kind == StructuredClone.TYPED || cell.kind == StructuredClone.VIEW)
                    && cells[cell.bufferRef].kind != StructuredClone.BUFFER) {
                throw new IOException("Invalid IndexedDB view buffer");
            }
        }
        return new ClonedValue(root, cells, size, null);
    }

    /** Writes payload fields for supported structured clone kinds. / 지원하는 구조화 복제 종류의 내용 필드를 기록한다. */
    private static void writeCell(DataOutputStream out, Cell cell, Handles handles) throws IOException {
        switch (cell.kind) { // 종류별로 필요한 필드만 파일에 저장한다.
        case StructuredClone.BOOLEAN_OBJECT:
            out.writeBoolean(cell.flag);
            break;
        case StructuredClone.NUMBER_OBJECT:
        case StructuredClone.DATE:
            out.writeDouble(cell.number);
            break;
        case StructuredClone.BIGINT_OBJECT:
        case StructuredClone.STRING_OBJECT:
            writeString(out, cell.text);
            break;
        case StructuredClone.REGEXP:
        case StructuredClone.DOM_EXCEPTION:
            writeString(out, cell.text);
            writeString(out, cell.text2);
            break;
        case StructuredClone.ERROR:
            writeString(out, cell.text);
            writeString(out, cell.text2);
            writeString(out, cell.text3);
            writeValue(out, cell.cause);
            writeValue(out, cell.errors);
            break;
        case StructuredClone.ARRAY:
            out.writeLong(cell.arrayLength);
            writeProperties(out, cell);
            break;
        case StructuredClone.OBJECT:
            writeProperties(out, cell);
            break;
        case StructuredClone.MAP:
        case StructuredClone.SET:
            out.writeInt(cell.values.size());
            for (Object item : cell.values) { // 순서가 중요한 Map과 Set의 원소를 순서대로 기록한다.
                writeValue(out, item);
            }
            break;
        case StructuredClone.BUFFER:
            out.writeInt(cell.maxByteLength);
            writeBytes(out, cell.bytes);
            break;
        case StructuredClone.TYPED:
            writeString(out, cell.text);
            writeView(out, cell);
            break;
        case StructuredClone.VIEW:
            writeView(out, cell);
            break;
        case StructuredClone.BLOB:
            writeBytes(out, cell.bytes);
            writeString(out, cell.text);
            writeString(out, cell.text2);
            out.writeDouble(cell.number);
            break;
        case StructuredClone.CRYPTO_KEY:
        case StructuredClone.RTC_CERTIFICATE:
            out.writeInt(handles.add(cell.payload));
            break;
        default:
            throw new IOException("Unsupported IndexedDB clone cell " + cell.kind);
        }
    }

    /** Reads and validates payload fields for a stored cell. / 저장한 칸의 필드를 읽고 확인한다. */
    private static void readCell(DataInputStream in, Cell cell, int references, Handles handles) throws IOException {
        switch (cell.kind) { // 파일의 칸 종류에 따라 필드를 각각 검사한다.
        case StructuredClone.BOOLEAN_OBJECT:
            cell.flag = in.readBoolean();
            break;
        case StructuredClone.NUMBER_OBJECT:
        case StructuredClone.DATE:
            cell.number = in.readDouble();
            break;
        case StructuredClone.BIGINT_OBJECT:
            cell.text = readRequiredString(in);
            try {
                new BigInteger(cell.text);
            } catch (NumberFormatException failure) {
                throw new IOException("Invalid IndexedDB BigInt object", failure);
            }
            break;
        case StructuredClone.STRING_OBJECT:
            cell.text = readRequiredString(in);
            break;
        case StructuredClone.REGEXP:
        case StructuredClone.DOM_EXCEPTION:
            cell.text = readRequiredString(in);
            cell.text2 = readRequiredString(in);
            break;
        case StructuredClone.ERROR:
            cell.text = readRequiredString(in);
            cell.text2 = readString(in);
            cell.text3 = readString(in);
            cell.cause = readValue(in, references);
            cell.errors = readValue(in, references);
            break;
        case StructuredClone.ARRAY:
            cell.arrayLength = in.readLong();
            if (cell.arrayLength < 0 || cell.arrayLength > 4294967295L) {
                throw new IOException("Invalid IndexedDB array length");
            }
            readProperties(in, cell, references);
            break;
        case StructuredClone.OBJECT:
            readProperties(in, cell, references);
            break;
        case StructuredClone.MAP:
        case StructuredClone.SET:
            int count = readLength(in, StructuredClone.MAX_CELLS * 2, 1);
            if (cell.kind == StructuredClone.MAP && (count & 1) != 0) {
                throw new IOException("Invalid IndexedDB map entry");
            }
            for (int i = 0; i < count; i++) { // 저장한 Map 또는 Set 원소를 같은 순서로 읽는다.
                cell.values.add(readRequiredValue(in, references));
            }
            break;
        case StructuredClone.BUFFER:
            cell.maxByteLength = in.readInt();
            cell.bytes = readBytes(in);
            if (cell.maxByteLength < -1 || cell.maxByteLength >= 0 && cell.maxByteLength < cell.bytes.length) {
                throw new IOException("Invalid IndexedDB buffer length");
            }
            break;
        case StructuredClone.TYPED:
            cell.text = readRequiredString(in);
            readView(in, cell, references);
            break;
        case StructuredClone.VIEW:
            readView(in, cell, references);
            break;
        case StructuredClone.BLOB:
            cell.bytes = readBytes(in);
            cell.text = readRequiredString(in);
            cell.text2 = readString(in);
            cell.number = in.readDouble();
            break;
        case StructuredClone.CRYPTO_KEY:
            cell.payload = handles.get(in.readInt(), CryptoKeyObject.Snapshot.class);
            break;
        case StructuredClone.RTC_CERTIFICATE:
            cell.payload = handles.get(in.readInt(), RtcCertificateObject.Snapshot.class);
            break;
        default:
            throw new IOException("Unsupported IndexedDB clone cell " + cell.kind);
        }
    }

    /** Writes string-keyed object properties in clone order. / 문자열 키 객체 속성을 복제 순서로 기록한다. */
    private static void writeProperties(DataOutputStream out, Cell cell) throws IOException {
        out.writeInt(cell.keys.size());
        for (int i = 0; i < cell.keys.size(); i++) { // 속성 이름과 값을 쌍으로 기록한다.
            writeString(out, (String) cell.keys.get(i));
            writeValue(out, cell.values.get(i));
        }
    }

    /** Reads property names and encoded values within the supplied graph. / 주어진 그래프 안에서 속성 이름과 값을 읽는다. */
    private static void readProperties(DataInputStream in, Cell cell, int references) throws IOException {
        int size = readLength(in, StructuredClone.MAX_CELLS, 5);
        for (int i = 0; i < size; i++) { // 속성 이름과 값의 존재를 함께 검사한다.
            cell.keys.add(readRequiredString(in));
            cell.values.add(readRequiredValue(in, references));
        }
    }

    /** Writes typed array or DataView offsets and its buffer cell index. / 형식화 배열 또는 DataView 위치와 버퍼 칸 번호를 기록한다. */
    private static void writeView(DataOutputStream out, Cell cell) throws IOException {
        out.writeInt(cell.bufferRef);
        out.writeInt(cell.offset);
        out.writeInt(cell.length);
    }

    /** Reads bounded offsets and a checked buffer reference. / 범위 안의 위치와 확인된 버퍼 참조를 읽는다. */
    private static void readView(DataInputStream in, Cell cell, int references) throws IOException {
        cell.bufferRef = readReference(in, references);
        cell.offset = in.readInt();
        cell.length = in.readInt();
        if (cell.offset < 0 || cell.length < -1) {
            throw new IOException("Invalid IndexedDB view range");
        }
    }

    /** Writes a primitive, cell reference, or absent optional value. / 원시 값, 칸 참조 또는 빠진 선택 값을 기록한다. */
    private static void writeValue(DataOutputStream out, Object value) throws IOException {
        if (value == StructuredClone.UNDEFINED) {
            out.writeByte(UNDEFINED);
        } else if (value == StructuredClone.NULL) {
            out.writeByte(NULL);
        } else if (value == null) {
            out.writeByte(ABSENT);
        } else if (value instanceof Boolean) {
            out.writeByte(((Boolean) value).booleanValue() ? TRUE : FALSE);
        } else if (value instanceof Double) {
            out.writeByte(NUMBER);
            out.writeDouble(((Double) value).doubleValue());
        } else if (value instanceof BigInteger) {
            out.writeByte(BIGINT);
            writeBytes(out, ((BigInteger) value).toByteArray());
        } else if (value instanceof String) {
            out.writeByte(STRING);
            writeString(out, (String) value);
        } else if (value instanceof Integer) {
            out.writeByte(REFERENCE);
            out.writeInt(((Integer) value).intValue());
        } else {
            throw new IOException("Invalid IndexedDB clone value");
        }
    }

    /** Reads one tagged primitive or cell reference. / 태그가 있는 원시 값 또는 칸 참조 하나를 읽는다. */
    private static Object readValue(DataInputStream in, int references) throws IOException {
        switch (in.readUnsignedByte()) { // 태그의 타입에 따라 값을 복원한다.
        case UNDEFINED:
            return StructuredClone.UNDEFINED;
        case NULL:
            return StructuredClone.NULL;
        case ABSENT:
            return null;
        case TRUE:
            return Boolean.TRUE;
        case FALSE:
            return Boolean.FALSE;
        case NUMBER:
            return Double.valueOf(in.readDouble());
        case BIGINT:
            byte[] bytes = readBytes(in);
            if (bytes.length == 0) {
                throw new IOException("Empty IndexedDB BigInt encoding");
            }
            return new BigInteger(bytes);
        case STRING:
            return readRequiredString(in);
        case REFERENCE:
            return Integer.valueOf(readReference(in, references));
        default:
            throw new IOException("Invalid IndexedDB value tag");
        }
    }

    /** Reads a value and rejects the absent marker. / 값을 읽으며 값 없음 표식을 거부한다. */
    private static Object readRequiredValue(DataInputStream in, int references) throws IOException {
        Object value = readValue(in, references);
        if (value == null) {
            throw new IOException("Missing IndexedDB clone value");
        }
        return value;
    }

    /** Validates a reference against the finite cell array. / 참조가 유한한 칸 배열에 속하는지 검사한다. */
    private static int readReference(DataInputStream in, int references) throws IOException {
        int index = in.readInt();
        if (index < 0 || index >= references) {
            throw new IOException("Invalid IndexedDB cell reference");
        }
        return index;
    }

    /** Writes an optional string as UTF-16 units, preserving isolated ECMAScript surrogates. / ECMAScript의 홀로 있는 서로게이트를 보존하며 선택 문자열을 UTF-16 단위로 기록한다. */
    public static void writeString(DataOutputStream out, String value) throws IOException {
        if (value == null) {
            out.writeInt(-1);
        } else {
            out.writeInt(value.length());
            out.writeChars(value);
        }
    }

    /** Reads a required UTF-16 string field. / 필수 UTF-16 문자열 필드를 읽는다. */
    public static String readRequiredString(DataInputStream in) throws IOException {
        String value = readString(in);
        if (value == null) {
            throw new IOException("Missing IndexedDB string");
        }
        return value;
    }

    /** Reads an optional string within the available byte limit. / 사용할 수 있는 바이트 제한 안에서 선택 문자열을 읽는다. */
    private static String readString(DataInputStream in) throws IOException {
        int units = in.readInt();
        if (units == -1) {
            return null;
        }
        if (units < 0 || units > MAX_BYTES / 2 || units > in.available() / 2) {
            throw new IOException("Invalid IndexedDB string length");
        }
        char[] chars = new char[units];
        for (int i = 0; i < units; i++) { // 자바스크립트 문자열의 실제 부호 단위를 복원한다.
            chars[i] = in.readChar();
        }
        return new String(chars);
    }

    /** Writes a length-prefixed byte sequence. / 길이를 앞에 붙인 바이트열을 기록한다. */
    public static void writeBytes(DataOutputStream out, byte[] bytes) throws IOException {
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    /** Reads a byte sequence with a checked allocation size. / 할당 크기를 검사해 바이트열을 읽는다. */
    public static byte[] readBytes(DataInputStream in) throws IOException {
        byte[] bytes = new byte[readLength(in, MAX_BYTES, 1)];
        in.readFully(bytes);
        return bytes;
    }

    /** Reads a length bounded by both a format limit and the remaining file bytes. / 형식 한도와 남은 파일 바이트에 모두 맞는 길이를 읽는다. */
    public static int readLength(DataInputStream in, int limit, int minSize) throws IOException {
        int count = in.readInt();
        if (count < 0 || count > limit || count > in.available() / minSize) {
            throw new IOException("Invalid IndexedDB field length");
        }
        return count;
    }
}
