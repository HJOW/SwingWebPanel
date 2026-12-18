package org.duckdns.hjow.swingwebpanel.wasm.model;

/**
 * One WebAssembly value type (Core §2.3.1): a number type, a vector type or a
 * reference type. Instances are the constants; equality compares the binary
 * code.
 * <p>
 * WebAssembly 값 타입 하나(Core §2.3.1)이다. 숫자 타입, 벡터 타입, 참조 타입을
 * 나타낸다. 인스턴스는 상수이며 동등성은 바이너리 코드로 비교한다.
 */
public final class ValueType {
    /** 32-bit integer type, binary code 0x7F. / 32비트 정수 타입, 바이너리 코드 0x7F. */
    public static final ValueType I32 = new ValueType(0x7f, "i32");

    /** 64-bit integer type, binary code 0x7E. / 64비트 정수 타입, 바이너리 코드 0x7E. */
    public static final ValueType I64 = new ValueType(0x7e, "i64");

    /** 32-bit float type, binary code 0x7D. / 32비트 부동소수 타입, 바이너리 코드 0x7D. */
    public static final ValueType F32 = new ValueType(0x7d, "f32");

    /** 64-bit float type, binary code 0x7C. / 64비트 부동소수 타입, 바이너리 코드 0x7C. */
    public static final ValueType F64 = new ValueType(0x7c, "f64");

    /** 128-bit vector type, binary code 0x7B. / 128비트 벡터 타입, 바이너리 코드 0x7B. */
    public static final ValueType V128 = new ValueType(0x7b, "v128");

    /** Function reference type, binary code 0x70. / 함수 참조 타입, 바이너리 코드 0x70. */
    public static final ValueType FUNCREF = new ValueType(0x70, "funcref");

    /** External reference type, binary code 0x6F. / 외부 참조 타입, 바이너리 코드 0x6F. */
    public static final ValueType EXTERNREF = new ValueType(0x6f, "externref");

    /** Every type the binary format can name. / 바이너리 형식이 나타낼 수 있는 모든 타입. */
    private static final ValueType[] ALL = { I32, I64, F32, F64, V128, FUNCREF, EXTERNREF };

    /** Binary code of the type. / 타입의 바이너리 코드. */
    private final int code;

    /** Short specification name. / 규격에서 쓰는 짧은 이름. */
    private final String name;

    /**
     * Creates one value type.
     * 값 타입 하나를 만든다.
     *
     * @param code binary code / 바이너리 코드
     * @param name short name / 짧은 이름
     */
    private ValueType(int code, String name) {
        this.code = code;
        this.name = name;
    }

    /**
     * Returns the binary code.
     * 바이너리 코드를 반환한다.
     *
     * @return byte code / 바이트 코드
     */
    public int getCode() {
        return code;
    }

    /**
     * Returns the specification name.
     * 규격 이름을 반환한다.
     *
     * @return short name / 짧은 이름
     */
    public String getName() {
        return name;
    }

    /**
     * Tells whether this is a reference type.
     * 참조 타입인지 알려 준다.
     *
     * @return true for funcref or externref / funcref 또는 externref 이면 true
     */
    public boolean isReference() {
        return this == FUNCREF || this == EXTERNREF;
    }

    /**
     * Tells whether this is a numeric type (integer or float).
     * 숫자 타입(정수 또는 부동소수)인지 알려 준다.
     *
     * @return true for i32, i64, f32 or f64 / i32·i64·f32·f64 이면 true
     */
    public boolean isNumeric() {
        return this == I32 || this == I64 || this == F32 || this == F64;
    }

    /**
     * Finds a value type by binary code.
     * 바이너리 코드로 값 타입을 찾는다.
     *
     * @param code binary code / 바이너리 코드
     * @return type or null when unknown / 알 수 없으면 null
     */
    public static ValueType forCode(int code) {
        // 부호가 일치하는 값 타입을 찾는다.
        for (int index = 0; index < ALL.length; index++) {
            if (ALL[index].code == code) {
                return ALL[index];
            }
        }
        return null;
    }

    /**
     * Returns the specification name.
     * 규격 이름을 반환한다.
     *
     * @return short name / 짧은 이름
     */
    public String toString() {
        return name;
    }
}
