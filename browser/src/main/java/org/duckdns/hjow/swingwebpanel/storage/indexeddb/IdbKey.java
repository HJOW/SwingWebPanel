package org.duckdns.hjow.swingwebpanel.storage.indexeddb;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Immutable IndexedDB key and its typed total ordering. / 타입별 전체 순서를 가진 불변 IndexedDB 키. */
public final class IdbKey implements Comparable<IdbKey> {
    /** Key types in IndexedDB comparison order. / IndexedDB 비교 순서의 키 타입. */
    public enum Kind {
        /** ECMAScript Number except NaN. / NaN을 제외한 ECMAScript Number. */
        NUMBER,
        /** A valid Date time value. / 유효한 Date 시간 값. */
        DATE,
        /** A string compared by UTF-16 code units. / UTF-16 코드 단위로 비교하는 문자열. */
        STRING,
        /** Byte sequence compared as unsigned bytes. / 부호 없는 바이트로 비교하는 바이트열. */
        BINARY,
        /** A sequence of keys compared lexicographically. / 사전 순서로 비교하는 키 배열. */
        ARRAY
    }

    /** Type of this key. / 이 키의 타입. */
    private final Kind kind;
    /** Immutable value or a private byte array. / 불변 값 또는 내부 전용 바이트 배열. */
    private final Object value;

    /** Records a validated key payload. / 검증한 키 데이터를 기록한다. */
    private IdbKey(Kind kind, Object value) {
        this.kind = kind;
        this.value = value;
    }

    /** Creates a numeric key, canonicalizing negative zero. / 음의 0을 정규화해 숫자 키를 만든다. */
    public static IdbKey number(double value) {
        if (Double.isNaN(value)) {
            throw new IllegalArgumentException("NaN is not an IndexedDB key");
        }
        return new IdbKey(Kind.NUMBER, Double.valueOf(value == 0 ? 0 : value));
    }

    /** Creates a date key for an ECMAScript time value. / ECMAScript 시간 값의 날짜 키를 만든다. */
    public static IdbKey date(double value) {
        if (Double.isNaN(value) || Math.abs(value) > 8640000000000000.0 || value != Math.floor(value)) {
            throw new IllegalArgumentException("Invalid IndexedDB date key");
        }
        return new IdbKey(Kind.DATE, Double.valueOf(value == 0 ? 0 : value));
    }

    /** Creates a string key. / 문자열 키를 만든다. */
    public static IdbKey string(String value) {
        if (value == null) {
            throw new IllegalArgumentException("A string key cannot be null");
        }
        return new IdbKey(Kind.STRING, value);
    }

    /** Creates a binary key with its own copy of the bytes. / 바이트를 복사해 바이너리 키를 만든다. */
    public static IdbKey binary(byte[] value) {
        if (value == null) {
            throw new IllegalArgumentException("A binary key cannot be null");
        }
        return new IdbKey(Kind.BINARY, value.clone());
    }

    /** Creates an immutable array of keys. / 불변 키 배열을 만든다. */
    public static IdbKey array(List<IdbKey> value) {
        List<IdbKey> copy = new ArrayList<IdbKey>(value);
        if (copy.contains(null)) {
            throw new IllegalArgumentException("An array key cannot contain null");
        }
        return new IdbKey(Kind.ARRAY, Collections.unmodifiableList(copy));
    }

    /** Returns the key type. / 키 타입을 반환한다. */
    public Kind kind() {
        return kind;
    }

    /** Reads the numeric payload of a number or date key. / 숫자 또는 날짜 키의 숫자 데이터를 읽는다. */
    public double numericValue() {
        return ((Double) value).doubleValue();
    }

    /** Reads the string payload. / 문자열 데이터를 읽는다. */
    public String stringValue() {
        return (String) value;
    }

    /** Copies the binary payload. / 바이너리 데이터를 복사한다. */
    public byte[] binaryValue() {
        return ((byte[]) value).clone();
    }

    /** Reads the immutable array payload. / 불변 배열 데이터를 읽는다. */
    @SuppressWarnings("unchecked")
    public List<IdbKey> arrayValue() {
        return (List<IdbKey>) value;
    }

    /** Estimates the serialized bytes occupied by this key, including type framing. / 타입 구분을 포함해 이 키의 직렬화 바이트 수를 추정한다. */
    long estimatedBytes() {
        switch (kind) { // 타입별 데이터 길이와 저장 헤더 크기를 더한다.
            case NUMBER:
            case DATE:
                return 9;
            case STRING:
                return 5 + 2L * stringValue().length();
            case BINARY:
                return 5L + ((byte[]) value).length;
            case ARRAY:
                long bytes = 5;
                for (IdbKey item : arrayValue()) { // 각 하위 키의 헤더와 값을 포함한다.
                    bytes += item.estimatedBytes();
                }
                return bytes;
            default:
                throw new AssertionError(kind);
        }
    }

    /** Compares key kinds first, then their values. / 키 종류를 우선 비교하고 값을 비교한다. */
    public int compareTo(IdbKey other) {
        if (kind != other.kind) {
            return kind.ordinal() < other.kind.ordinal() ? -1 : 1;
        }
        switch (kind) { // 같은 종류의 데이터에 해당하는 비교 규칙을 적용한다.
            case NUMBER:
            case DATE:
                return Double.compare(numericValue(), other.numericValue());
            case STRING:
                return Integer.signum(stringValue().compareTo(other.stringValue()));
            case BINARY:
                return compareBytes((byte[]) value, (byte[]) other.value);
            case ARRAY:
                return compareArrays(arrayValue(), other.arrayValue());
            default:
                throw new AssertionError(kind);
        }
    }

    /** Compares the common unsigned byte prefix, then the lengths. / 공통 부호 없는 바이트 접두부 뒤에 길이를 비교한다. */
    private static int compareBytes(byte[] first, byte[] second) {
        int count = Math.min(first.length, second.length);
        for (int index = 0; index < count; index++) { // 처음 다른 바이트의 순서가 결과를 정한다.
            int distance = (first[index] & 255) - (second[index] & 255);
            if (distance != 0) {
                return Integer.signum(distance);
            }
        }
        return Integer.signum(first.length - second.length);
    }

    /** Compares the common key prefix recursively, then the lengths. / 공통 키 접두부를 재귀로 비교한 뒤 배열 길이를 비교한다. */
    private static int compareArrays(List<IdbKey> first, List<IdbKey> second) {
        int count = Math.min(first.size(), second.size());
        for (int index = 0; index < count; index++) { // 처음 다른 하위 키를 사용한다.
            int difference = first.get(index).compareTo(second.get(index));
            if (difference != 0) {
                return difference;
            }
        }
        return Integer.signum(first.size() - second.size());
    }

    /** Tests equality using the IndexedDB key ordering. / IndexedDB 키 순서를 기준으로 같은 키인지 확인한다. */
    @Override
    public boolean equals(Object other) {
        return other instanceof IdbKey && compareTo((IdbKey) other) == 0;
    }

    /** Hashes the key kind and value without depending on array identity. / 배열 동일성에 의존하지 않고 키 종류와 값을 해시한다. */
    @Override
    public int hashCode() {
        return 31 * kind.ordinal() + (kind == Kind.BINARY ? Arrays.hashCode((byte[]) value) : value.hashCode());
    }
}
