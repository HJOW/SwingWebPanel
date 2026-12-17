package org.duckdns.hjow.swingwebpanel.wasm.runtime;

import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;

/**
 * One runtime WebAssembly value (Core §4.2.1–5): an i32, i64, f32 or f64
 * carried as raw bits, a 128-bit vector as two longs, or a reference.
 * Float bits are never normalized, so NaN payloads and -0 survive.
 * <p>
 * 실행 중의 WebAssembly 값 하나(Core §4.2.1–5)이다. i32·i64·f32·f64 는 원시
 * 비트로, 128비트 벡터는 long 두 개로, 참조는 객체로 담는다. 부동소수 비트는
 * 정규화하지 않으므로 NaN 페이로드와 -0 이 보존된다.
 */
public final class WasmValue {
    /** Value type. / 값 타입. */
    private final ValueType type;

    /** Low 64 bits of the payload. / 페이로드의 하위 64비트. */
    private final long low;

    /** High 64 bits of a vector, else 0. / 벡터의 상위 64비트, 아니면 0. */
    private final long high;

    /** Reference payload, null for a null reference. / 참조 페이로드, null 참조면 null. */
    private final Object reference;

    /**
     * Creates a value.
     * 값을 만든다.
     *
     * @param type value type / 값 타입
     * @param low low bits / 하위 비트
     * @param high high bits / 상위 비트
     * @param reference reference payload / 참조 페이로드
     */
    private WasmValue(ValueType type, long low, long high, Object reference) {
        this.type = type;
        this.low = low;
        this.high = high;
        this.reference = reference;
    }

    /**
     * Creates an i32 value.
     * i32 값을 만든다.
     *
     * @param value signed bits / 부호 있는 비트
     * @return i32 value / i32 값
     */
    public static WasmValue i32(int value) {
        return new WasmValue(ValueType.I32, value, 0, null);
    }

    /**
     * Creates an i64 value.
     * i64 값을 만든다.
     *
     * @param value bits / 비트
     * @return i64 value / i64 값
     */
    public static WasmValue i64(long value) {
        return new WasmValue(ValueType.I64, value, 0, null);
    }

    /**
     * Creates an f32 value from raw bits.
     * 원시 비트로 f32 값을 만든다.
     *
     * @param bits IEEE 754 binary32 bits / IEEE 754 binary32 비트
     * @return f32 value / f32 값
     */
    public static WasmValue f32(int bits) {
        return new WasmValue(ValueType.F32, bits, 0, null);
    }

    /**
     * Creates an f64 value from raw bits.
     * 원시 비트로 f64 값을 만든다.
     *
     * @param bits IEEE 754 binary64 bits / IEEE 754 binary64 비트
     * @return f64 value / f64 값
     */
    public static WasmValue f64(long bits) {
        return new WasmValue(ValueType.F64, bits, 0, null);
    }

    /**
     * Creates a v128 value.
     * v128 값을 만든다.
     *
     * @param low low 64 bits / 하위 64비트
     * @param high high 64 bits / 상위 64비트
     * @return v128 value / v128 값
     */
    public static WasmValue v128(long low, long high) {
        return new WasmValue(ValueType.V128, low, high, null);
    }

    /**
     * Creates a funcref value.
     * funcref 값을 만든다.
     *
     * @param function function instance or null / 함수 인스턴스 또는 null
     * @return funcref value / funcref 값
     */
    public static WasmValue funcref(Object function) {
        return new WasmValue(ValueType.FUNCREF, 0, 0, function);
    }

    /**
     * Creates an externref value.
     * externref 값을 만든다.
     *
     * @param object host object or null / 호스트 객체 또는 null
     * @return externref value / externref 값
     */
    public static WasmValue externref(Object object) {
        return new WasmValue(ValueType.EXTERNREF, 0, 0, object);
    }

    /**
     * Creates a null reference of the given reference type.
     * 주어진 참조 타입의 null 참조를 만든다.
     *
     * @param type funcref or externref / funcref 또는 externref
     * @return null reference / null 참조
     */
    public static WasmValue nullReference(ValueType type) {
        if (type == ValueType.FUNCREF) {
            return funcref(null);
        }
        if (type == ValueType.EXTERNREF) {
            return externref(null);
        }
        throw new IllegalArgumentException("Not a reference type: " + type);
    }

    /**
     * Returns the value type.
     * 값 타입을 반환한다.
     *
     * @return value type / 값 타입
     */
    public ValueType getType() {
        return type;
    }

    /**
     * Returns the low 64 payload bits.
     * 페이로드의 하위 64비트를 반환한다.
     *
     * @return low bits / 하위 비트
     */
    public long getLow() {
        return low;
    }

    /**
     * Returns the high 64 payload bits of a vector.
     * 벡터의 상위 64비트를 반환한다.
     *
     * @return high bits / 상위 비트
     */
    public long getHigh() {
        return high;
    }

    /**
     * Returns the i32 payload.
     * i32 페이로드를 반환한다.
     *
     * @return 32-bit value / 32비트 값
     */
    public int asI32() {
        return (int) low;
    }

    /**
     * Returns the i64 payload.
     * i64 페이로드를 반환한다.
     *
     * @return 64-bit value / 64비트 값
     */
    public long asI64() {
        return low;
    }

    /**
     * Returns the f32 raw bits.
     * f32 원시 비트를 반환한다.
     *
     * @return binary32 bits / binary32 비트
     */
    public int asF32Bits() {
        return (int) low;
    }

    /**
     * Returns the f64 raw bits.
     * f64 원시 비트를 반환한다.
     *
     * @return binary64 bits / binary64 비트
     */
    public long asF64Bits() {
        return low;
    }

    /**
     * Returns the f32 payload as a Java float.
     * f32 페이로드를 Java float 로 반환한다.
     *
     * @return float value / float 값
     */
    public float asF32() {
        return Float.intBitsToFloat((int) low);
    }

    /**
     * Returns the f64 payload as a Java double.
     * f64 페이로드를 Java double 로 반환한다.
     *
     * @return double value / double 값
     */
    public double asF64() {
        return Double.longBitsToDouble(low);
    }

    /**
     * Returns the reference payload.
     * 참조 페이로드를 반환한다.
     *
     * @return object or null / 객체 또는 null
     */
    public Object getReference() {
        return reference;
    }

    /**
     * Tells whether this is a null reference.
     * null 참조인지 알려 준다.
     *
     * @return true when the reference payload is null / 참조 페이로드가 null 이면 true
     */
    public boolean isNullReference() {
        return type.isReference() && reference == null;
    }

    /**
     * Compares type and payload. References compare by identity.
     * 타입과 페이로드를 비교한다. 참조는 동일성으로 비교한다.
     *
     * @param other other object / 다른 객체
     * @return true when equal / 같으면 true
     */
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof WasmValue)) {
            return false;
        }
        WasmValue that = (WasmValue) other;
        return type == that.type && low == that.low && high == that.high
                && reference == that.reference;
    }

    /**
     * Hashes type and payload.
     * 타입과 페이로드로 해시한다.
     *
     * @return hash value / 해시 값
     */
    public int hashCode() {
        int result = type.hashCode();
        result = result * 31 + (int) (low ^ (low >>> 32));
        result = result * 31 + (int) (high ^ (high >>> 32));
        result = result * 31 + (reference == null ? 0 : reference.hashCode());
        return result;
    }

    /**
     * Formats the type and payload for diagnostics.
     * 진단을 위해 타입과 페이로드를 문자열로 나타낸다.
     *
     * @return text / 문자열
     */
    public String toString() {
        if (type.isReference()) {
            return type + "(" + reference + ")";
        }
        if (type == ValueType.V128) {
            return "v128(" + Long.toHexString(high) + ":" + Long.toHexString(low) + ")";
        }
        return type + "(" + low + ")";
    }
}
