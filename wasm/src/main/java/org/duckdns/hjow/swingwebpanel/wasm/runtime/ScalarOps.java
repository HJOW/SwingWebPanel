package org.duckdns.hjow.swingwebpanel.wasm.runtime;

/**
 * Numeric operators of WebAssembly (Core §4.3): integer and float arithmetic
 * on {@link WasmValue} bits, executed against the interpreter stack.
 * Integer results wrap at their width, signed division traps on zero and on
 * overflow, and float results are rounded to their own precision.
 * <p>
 * WebAssembly 수치 연산자(Core §4.3)이다. {@link WasmValue} 비트에 대한 정수·부동소수
 * 연산을 해석기 스택에서 실행한다. 정수 결과는 자기 폭에서 순환하고, 부호 있는
 * 나눗셈은 0과 넘침에서 트랩하며, 부동소수 결과는 자기 정밀도로 반올림한다.
 */
final class ScalarOps {
    /** 2^31 as a double, the exclusive upper bound of signed i32 truncation. / 부호 있는 i32 변환의 배타적 상한. */
    private static final double TWO_31 = 2147483648.0;

    /** 2^32 as a double, the exclusive upper bound of unsigned i32 truncation. / 부호 없는 i32 변환의 배타적 상한. */
    private static final double TWO_32 = 4294967296.0;

    /** 2^63 as a double, the exclusive upper bound of signed i64 truncation. / 부호 있는 i64 변환의 배타적 상한. */
    private static final double TWO_63 = 9223372036854775808.0;

    /** 2^64 as a double, the exclusive upper bound of unsigned i64 truncation. / 부호 없는 i64 변환의 배타적 상한. */
    private static final double TWO_64 = 18446744073709551616.0;

    /** Prevents construction of the stateless utility. / 상태 없는 유틸리티의 인스턴스 생성을 막는다. */
    private ScalarOps() {
    }

    /**
     * Executes one numeric opcode against the interpreter stack.
     * 해석기 스택에서 숫자 opcode 하나를 실행한다.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param opcode numeric opcode 0x45..0xC4 / 숫자 opcode 0x45..0xC4
     */
    static void execute(Interpreter interpreter, int opcode) {
        if (opcode <= 0x4f) {
            i32Compare(interpreter, opcode);
            return;
        }
        if (opcode <= 0x5a) {
            i64Compare(interpreter, opcode);
            return;
        }
        if (opcode <= 0x66) {
            floatCompare(interpreter, opcode);
            return;
        }
        if (opcode <= 0x78) {
            i32Arithmetic(interpreter, opcode);
            return;
        }
        if (opcode <= 0x8a) {
            i64Arithmetic(interpreter, opcode);
            return;
        }
        if (opcode <= 0x98) {
            f32Arithmetic(interpreter, opcode);
            return;
        }
        if (opcode <= 0xa6) {
            f64Arithmetic(interpreter, opcode);
            return;
        }
        conversion(interpreter, opcode);
    }

    /**
     * i32 comparisons 0x45..0x4F.
     * i32 비교 0x45..0x4F.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param opcode opcode
     */
    private static void i32Compare(Interpreter interpreter, int opcode) {
        if (opcode == 0x45) { // eqz
            interpreter.push(WasmValue.i32(interpreter.pop().asI32() == 0 ? 1 : 0));
            return;
        }
        int b = interpreter.pop().asI32();
        int a = interpreter.pop().asI32();
        boolean result;
        switch (opcode) {
        case 0x46: result = a == b; break;
        case 0x47: result = a != b; break;
        case 0x48: result = a < b; break;
        case 0x49: result = unsignedCompare(a, b) < 0; break;
        case 0x4a: result = a > b; break;
        case 0x4b: result = unsignedCompare(a, b) > 0; break;
        case 0x4c: result = a <= b; break;
        case 0x4d: result = unsignedCompare(a, b) <= 0; break;
        case 0x4e: result = a >= b; break;
        case 0x4f: result = unsignedCompare(a, b) >= 0; break;
        default: throw new WasmTrapException("Unknown i32 comparison " + opcode);
        }
        interpreter.push(WasmValue.i32(result ? 1 : 0));
    }

    /**
     * i64 comparisons 0x50..0x5A.
     * i64 비교 0x50..0x5A.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param opcode opcode
     */
    private static void i64Compare(Interpreter interpreter, int opcode) {
        if (opcode == 0x50) { // eqz
            interpreter.push(WasmValue.i32(interpreter.pop().asI64() == 0 ? 1 : 0));
            return;
        }
        long b = interpreter.pop().asI64();
        long a = interpreter.pop().asI64();
        boolean result;
        switch (opcode) {
        case 0x51: result = a == b; break;
        case 0x52: result = a != b; break;
        case 0x53: result = a < b; break;
        case 0x54: result = compareUnsigned(a, b) < 0; break;
        case 0x55: result = a > b; break;
        case 0x56: result = compareUnsigned(a, b) > 0; break;
        case 0x57: result = a <= b; break;
        case 0x58: result = compareUnsigned(a, b) <= 0; break;
        case 0x59: result = a >= b; break;
        case 0x5a: result = compareUnsigned(a, b) >= 0; break;
        default: throw new WasmTrapException("Unknown i64 comparison " + opcode);
        }
        interpreter.push(WasmValue.i32(result ? 1 : 0));
    }

    /**
     * f32 and f64 comparisons 0x5B..0x66. NaN compares false except for ne.
     * f32·f64 비교 0x5B..0x66. NaN 은 ne 를 빼고 거짓이다.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param opcode opcode
     */
    private static void floatCompare(Interpreter interpreter, int opcode) {
        boolean isF32 = opcode <= 0x60;
        int local = isF32 ? opcode - 0x5b : opcode - 0x61;
        double b = isF32 ? interpreter.pop().asF32() : interpreter.pop().asF64();
        double a = isF32 ? interpreter.pop().asF32() : interpreter.pop().asF64();
        boolean result;
        switch (local) {
        case 0: result = a == b; break;
        case 1: result = a != b; break;
        case 2: result = a < b; break;
        case 3: result = a > b; break;
        case 4: result = a <= b; break;
        default: result = a >= b; break;
        }
        interpreter.push(WasmValue.i32(result ? 1 : 0));
    }

    /**
     * i32 arithmetic 0x67..0x78.
     * i32 산술 0x67..0x78.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param opcode opcode
     */
    private static void i32Arithmetic(Interpreter interpreter, int opcode) {
        if (opcode <= 0x69) {
            int value = interpreter.pop().asI32();
            int result;
            if (opcode == 0x67) {
                result = Integer.numberOfLeadingZeros(value);
            } else if (opcode == 0x68) {
                result = Integer.numberOfTrailingZeros(value);
            } else {
                result = Integer.bitCount(value);
            }
            interpreter.push(WasmValue.i32(result));
            return;
        }
        int b = interpreter.pop().asI32();
        int a = interpreter.pop().asI32();
        int result;
        switch (opcode) {
        case 0x6a: result = a + b; break;
        case 0x6b: result = a - b; break;
        case 0x6c: result = a * b; break;
        case 0x6d: // div_s
            if (b == 0) {
                throw new WasmTrapException("integer divide by zero");
            }
            if (a == Integer.MIN_VALUE && b == -1) {
                throw new WasmTrapException("integer overflow");
            }
            result = a / b;
            break;
        case 0x6e: // div_u
            if (b == 0) {
                throw new WasmTrapException("integer divide by zero");
            }
            result = (int) ((a & 0xffffffffL) / (b & 0xffffffffL));
            break;
        case 0x6f: // rem_s
            if (b == 0) {
                throw new WasmTrapException("integer divide by zero");
            }
            result = a % b;
            break;
        case 0x70: // rem_u
            if (b == 0) {
                throw new WasmTrapException("integer divide by zero");
            }
            result = (int) ((a & 0xffffffffL) % (b & 0xffffffffL));
            break;
        case 0x71: result = a & b; break;
        case 0x72: result = a | b; break;
        case 0x73: result = a ^ b; break;
        case 0x74: result = a << (b & 31); break;
        case 0x75: result = a >> (b & 31); break;
        case 0x76: result = a >>> (b & 31); break;
        case 0x77: result = Integer.rotateLeft(a, b); break;
        case 0x78: result = Integer.rotateRight(a, b); break;
        default: throw new WasmTrapException("Unknown i32 opcode " + opcode);
        }
        interpreter.push(WasmValue.i32(result));
    }

    /**
     * i64 arithmetic 0x79..0x8A.
     * i64 산술 0x79..0x8A.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param opcode opcode
     */
    private static void i64Arithmetic(Interpreter interpreter, int opcode) {
        if (opcode <= 0x7b) {
            long value = interpreter.pop().asI64();
            long result;
            if (opcode == 0x79) {
                result = Long.numberOfLeadingZeros(value);
            } else if (opcode == 0x7a) {
                result = Long.numberOfTrailingZeros(value);
            } else {
                result = Long.bitCount(value);
            }
            interpreter.push(WasmValue.i64(result));
            return;
        }
        long b = interpreter.pop().asI64();
        long a = interpreter.pop().asI64();
        long result;
        switch (opcode) {
        case 0x7c: result = a + b; break;
        case 0x7d: result = a - b; break;
        case 0x7e: result = a * b; break;
        case 0x7f: // div_s
            if (b == 0) {
                throw new WasmTrapException("integer divide by zero");
            }
            if (a == Long.MIN_VALUE && b == -1) {
                throw new WasmTrapException("integer overflow");
            }
            result = a / b;
            break;
        case 0x80: // div_u
            if (b == 0) {
                throw new WasmTrapException("integer divide by zero");
            }
            result = divideUnsigned(a, b);
            break;
        case 0x81: // rem_s
            if (b == 0) {
                throw new WasmTrapException("integer divide by zero");
            }
            result = a % b;
            break;
        case 0x82: // rem_u
            if (b == 0) {
                throw new WasmTrapException("integer divide by zero");
            }
            result = a - divideUnsigned(a, b) * b;
            break;
        case 0x83: result = a & b; break;
        case 0x84: result = a | b; break;
        case 0x85: result = a ^ b; break;
        case 0x86: result = a << (int) (b & 63); break;
        case 0x87: result = a >> (int) (b & 63); break;
        case 0x88: result = a >>> (int) (b & 63); break;
        case 0x89: result = Long.rotateLeft(a, (int) b); break;
        case 0x8a: result = Long.rotateRight(a, (int) b); break;
        default: throw new WasmTrapException("Unknown i64 opcode " + opcode);
        }
        interpreter.push(WasmValue.i64(result));
    }

    /**
     * f32 arithmetic 0x8B..0x98.
     * f32 산술 0x8B..0x98.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param opcode opcode
     */
    private static void f32Arithmetic(Interpreter interpreter, int opcode) {
        int first = interpreter.pop().asF32Bits();
        boolean unary = opcode <= 0x91;
        int second = unary ? 0 : interpreter.pop().asF32Bits();
        float a = Float.intBitsToFloat(unary ? first : second);
        float b = Float.intBitsToFloat(first);
        int aBits = unary ? first : second;
        int result;
        switch (opcode) {
        case 0x8b: result = aBits & 0x7fffffff; break; // abs
        case 0x8c: result = aBits ^ 0x80000000; break; // neg
        case 0x8d: result = round32(a, 0); break; // ceil
        case 0x8e: result = round32(a, 1); break; // floor
        case 0x8f: result = round32(a, 2); break; // trunc
        case 0x90: result = round32(a, 3); break; // nearest
        case 0x91: result = Float.floatToRawIntBits(Float.isNaN(a) ? Float.NaN : (float) Math.sqrt(a)); break; // sqrt
        case 0x92: result = Float.floatToRawIntBits(a + b); break;
        case 0x93: result = Float.floatToRawIntBits(a - b); break;
        case 0x94: result = Float.floatToRawIntBits(a * b); break;
        case 0x95: result = Float.floatToRawIntBits(a / b); break;
        case 0x96: result = Float.floatToRawIntBits(min32(a, b)); break;
        case 0x97: result = Float.floatToRawIntBits(max32(a, b)); break;
        case 0x98: result = Float.floatToRawIntBits(Math.copySign(a, b)); break;
        default: throw new WasmTrapException("Unknown f32 opcode " + opcode);
        }
        interpreter.push(WasmValue.f32(result));
    }

    /**
     * f64 arithmetic 0x99..0xA6.
     * f64 산술 0x99..0xA6.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param opcode opcode
     */
    private static void f64Arithmetic(Interpreter interpreter, int opcode) {
        long first = interpreter.pop().asF64Bits();
        boolean unary = opcode <= 0x9f;
        long second = unary ? 0 : interpreter.pop().asF64Bits();
        double a = Double.longBitsToDouble(unary ? first : second);
        double b = Double.longBitsToDouble(first);
        long aBits = unary ? first : second;
        long result;
        switch (opcode) {
        case 0x99: result = aBits & 0x7fffffffffffffffL; break; // abs
        case 0x9a: result = aBits ^ 0x8000000000000000L; break; // neg
        case 0x9b: result = round64(a, 0); break;
        case 0x9c: result = round64(a, 1); break;
        case 0x9d: result = round64(a, 2); break;
        case 0x9e: result = round64(a, 3); break;
        case 0x9f: result = Double.doubleToRawLongBits(Double.isNaN(a) ? Double.NaN : Math.sqrt(a)); break;
        case 0xa0: result = Double.doubleToRawLongBits(a + b); break;
        case 0xa1: result = Double.doubleToRawLongBits(a - b); break;
        case 0xa2: result = Double.doubleToRawLongBits(a * b); break;
        case 0xa3: result = Double.doubleToRawLongBits(a / b); break;
        case 0xa4: result = Double.doubleToRawLongBits(min64(a, b)); break;
        case 0xa5: result = Double.doubleToRawLongBits(max64(a, b)); break;
        case 0xa6: result = Double.doubleToRawLongBits(Math.copySign(a, b)); break;
        default: throw new WasmTrapException("Unknown f64 opcode " + opcode);
        }
        interpreter.push(WasmValue.f64(result));
    }

    /**
     * Conversions 0xA7..0xC4.
     * 변환 0xA7..0xC4.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param opcode opcode
     */
    private static void conversion(Interpreter interpreter, int opcode) {
        switch (opcode) {
        case 0xa7: // i32.wrap_i64
            interpreter.push(WasmValue.i32((int) interpreter.pop().asI64()));
            return;
        case 0xa8: case 0xa9: case 0xaa: case 0xab: { // i32.trunc_f*
            boolean fromF32 = opcode <= 0xa9;
            boolean signed = opcode == 0xa8 || opcode == 0xaa;
            double value = fromF32 ? interpreter.pop().asF32() : interpreter.pop().asF64();
            if (signed) {
                interpreter.push(WasmValue.i32(truncSigned32(value)));
            } else {
                interpreter.push(WasmValue.i32((int) truncUnsigned(value, TWO_32)));
            }
            return;
        }
        case 0xac: // i64.extend_i32_s
            interpreter.push(WasmValue.i64(interpreter.pop().asI32()));
            return;
        case 0xad: // i64.extend_i32_u
            interpreter.push(WasmValue.i64(interpreter.pop().asI32() & 0xffffffffL));
            return;
        case 0xae: case 0xaf: case 0xb0: case 0xb1: { // i64.trunc_f*
            boolean fromF32 = opcode <= 0xaf;
            boolean signed = opcode == 0xae || opcode == 0xb0;
            double value = fromF32 ? interpreter.pop().asF32() : interpreter.pop().asF64();
            if (signed) {
                interpreter.push(WasmValue.i64(truncSigned64(value)));
            } else {
                interpreter.push(WasmValue.i64(truncUnsigned64(value)));
            }
            return;
        }
        case 0xb2: case 0xb3: case 0xb4: case 0xb5: case 0xb6: { // f32.convert
            float result;
            if (opcode == 0xb6) {
                result = (float) interpreter.pop().asF64();
            } else if (opcode <= 0xb3) {
                int value = interpreter.pop().asI32();
                result = opcode == 0xb2 ? (float) value : (float) (value & 0xffffffffL);
            } else {
                long value = interpreter.pop().asI64();
                result = opcode == 0xb4 ? (float) value : unsignedLongToFloat(value);
            }
            interpreter.push(WasmValue.f32(Float.floatToRawIntBits(result)));
            return;
        }
        case 0xb7: case 0xb8: case 0xb9: case 0xba: case 0xbb: { // f64.convert
            double result;
            if (opcode == 0xbb) {
                result = interpreter.pop().asF32();
            } else if (opcode <= 0xb8) {
                int value = interpreter.pop().asI32();
                result = opcode == 0xb7 ? (double) value : (double) (value & 0xffffffffL);
            } else {
                long value = interpreter.pop().asI64();
                result = opcode == 0xb9 ? (double) value : unsignedLongToDouble(value);
            }
            interpreter.push(WasmValue.f64(Double.doubleToRawLongBits(result)));
            return;
        }
        case 0xbc: // i32.reinterpret_f32
            interpreter.push(WasmValue.i32(interpreter.pop().asF32Bits()));
            return;
        case 0xbd: // i64.reinterpret_f64
            interpreter.push(WasmValue.i64(interpreter.pop().asF64Bits()));
            return;
        case 0xbe: // f32.reinterpret_i32
            interpreter.push(WasmValue.f32(interpreter.pop().asI32()));
            return;
        case 0xbf: // f64.reinterpret_i64
            interpreter.push(WasmValue.f64(interpreter.pop().asI64()));
            return;
        case 0xc0: // i32.extend8_s
            interpreter.push(WasmValue.i32((byte) interpreter.pop().asI32()));
            return;
        case 0xc1: // i32.extend16_s
            interpreter.push(WasmValue.i32((short) interpreter.pop().asI32()));
            return;
        case 0xc2: // i64.extend8_s
            interpreter.push(WasmValue.i64((byte) interpreter.pop().asI64()));
            return;
        case 0xc3: // i64.extend16_s
            interpreter.push(WasmValue.i64((short) interpreter.pop().asI64()));
            return;
        case 0xc4: // i64.extend32_s
            interpreter.push(WasmValue.i64((int) interpreter.pop().asI64()));
            return;
        default:
            throw new WasmTrapException("Unknown conversion " + opcode);
        }
    }

    /**
     * Saturating truncation 0xFC 0..7 (Core §4.3.4): NaN becomes zero and out
     * of range values clamp to the target bounds.
     * 포화 절단 변환 0xFC 0..7(Core §4.3.4)이다. NaN 은 0 이 되고 범위 밖 값은
     * 대상 경계로 제한된다.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param sub sub-opcode 0..7 / 하위 번호 0..7
     */
    static void truncSat(Interpreter interpreter, int sub) {
        boolean fromF32 = sub <= 1 || sub == 4 || sub == 5;
        boolean signed = (sub & 1) == 0;
        boolean toI64 = sub >= 4;
        double value = fromF32 ? interpreter.pop().asF32() : interpreter.pop().asF64();
        if (toI64) {
            long result;
            if (Double.isNaN(value)) {
                result = 0;
            } else if (signed) {
                if (value <= -TWO_63) {
                    result = Long.MIN_VALUE;
                } else if (value >= TWO_63) {
                    result = Long.MAX_VALUE;
                } else {
                    result = (long) value;
                }
            } else if (value <= 0) {
                result = 0;
            } else if (value >= TWO_64) {
                result = -1L;
            } else if (value < TWO_63) {
                result = (long) value;
            } else {
                result = ((long) (value - TWO_63)) | Long.MIN_VALUE;
            }
            interpreter.push(WasmValue.i64(result));
        } else {
            int result;
            if (Double.isNaN(value)) {
                result = 0;
            } else if (signed) {
                if (value <= Integer.MIN_VALUE) {
                    result = Integer.MIN_VALUE;
                } else if (value >= TWO_31) {
                    result = Integer.MAX_VALUE;
                } else {
                    result = (int) value;
                }
            } else if (value <= 0) {
                result = 0;
            } else if (value >= TWO_32) {
                result = -1;
            } else {
                result = (int) (long) value;
            }
            interpreter.push(WasmValue.i32(result));
        }
    }

    /**
     * Rounds an f32 to an integral value, returning bits. NaN becomes the
     * canonical quiet NaN.
     * f32 를 정수 값으로 반올림해 비트를 반환한다. NaN 은 정규 조용한 NaN 이 된다.
     *
     * @param value input / 입력
     * @param mode 0 ceil, 1 floor, 2 trunc, 3 nearest
     * @return binary32 bits / binary32 비트
     */
    private static int round32(float value, int mode) {
        if (Float.isNaN(value)) {
            return 0x7fc00000;
        }
        float result;
        if (mode == 0) {
            result = (float) Math.ceil(value);
        } else if (mode == 1) {
            result = (float) Math.floor(value);
        } else if (mode == 2) {
            result = (float) (value < 0 ? Math.ceil(value) : Math.floor(value));
        } else {
            result = (float) Math.rint(value);
        }
        return Float.floatToRawIntBits(result);
    }

    /**
     * Rounds an f64 to an integral value, returning bits. NaN becomes the
     * canonical quiet NaN.
     * f64 를 정수 값으로 반올림해 비트를 반환한다. NaN 은 정규 조용한 NaN 이 된다.
     *
     * @param value input / 입력
     * @param mode 0 ceil, 1 floor, 2 trunc, 3 nearest
     * @return binary64 bits / binary64 비트
     */
    private static long round64(double value, int mode) {
        if (Double.isNaN(value)) {
            return 0x7ff8000000000000L;
        }
        double result;
        if (mode == 0) {
            result = Math.ceil(value);
        } else if (mode == 1) {
            result = Math.floor(value);
        } else if (mode == 2) {
            result = value < 0 ? Math.ceil(value) : Math.floor(value);
        } else {
            result = Math.rint(value);
        }
        return Double.doubleToRawLongBits(result);
    }

    /**
     * Wasm f32 minimum: NaN if either input is NaN, -0 below +0.
     * Wasm f32 최솟값: 하나라도 NaN 이면 NaN, +0 보다 -0 이 작다.
     *
     * @param a first / 첫째
     * @param b second / 둘째
     * @return minimum / 최솟값
     */
    private static float min32(float a, float b) {
        if (Float.isNaN(a) || Float.isNaN(b)) {
            return Float.NaN;
        }
        return Math.min(a, b);
    }

    /**
     * Wasm f32 maximum.
     * Wasm f32 최댓값.
     *
     * @param a first / 첫째
     * @param b second / 둘째
     * @return maximum / 최댓값
     */
    private static float max32(float a, float b) {
        if (Float.isNaN(a) || Float.isNaN(b)) {
            return Float.NaN;
        }
        return Math.max(a, b);
    }

    /**
     * Wasm f64 minimum.
     * Wasm f64 최솟값.
     *
     * @param a first / 첫째
     * @param b second / 둘째
     * @return minimum / 최솟값
     */
    private static double min64(double a, double b) {
        if (Double.isNaN(a) || Double.isNaN(b)) {
            return Double.NaN;
        }
        return Math.min(a, b);
    }

    /**
     * Wasm f64 maximum.
     * Wasm f64 최댓값.
     *
     * @param a first / 첫째
     * @param b second / 둘째
     * @return maximum / 최댓값
     */
    private static double max64(double a, double b) {
        if (Double.isNaN(a) || Double.isNaN(b)) {
            return Double.NaN;
        }
        return Math.max(a, b);
    }

    /**
     * Signed truncation with trapping outside the target range.
     * 대상 범위를 벗어나면 트랩하는 부호 있는 절단 변환.
     *
     * @param value source value / 원본 값
     * @param min inclusive minimum / 포함 최솟값
     * @param maxExclusive exclusive maximum / 배타적 최댓값
     * @return truncated value
     */
    private static int truncSigned32(double value) {
        // trunc 결과가 [-2^31, 2^31-1] 안이어야 한다. -2^31-1 미만만 트랩한다.
        if (Double.isNaN(value) || value <= -2147483649.0 || value >= TWO_31) {
            throw new WasmTrapException("invalid conversion to integer");
        }
        return (int) value;
    }

    /**
     * Signed 64-bit truncation with trapping.
     * 트랩하는 부호 있는 64비트 절단 변환.
     *
     * @param value source value / 원본 값
     * @return truncated value
     */
    private static long truncSigned64(double value) {
        if (Double.isNaN(value) || value < -TWO_63 || value >= TWO_63) {
            throw new WasmTrapException("invalid conversion to integer");
        }
        return (long) value;
    }

    /**
     * Unsigned 32-bit truncation with trapping.
     * 트랩하는 부호 없는 32비트 절단 변환.
     *
     * @param value source value / 원본 값
     * @param maxExclusive exclusive maximum / 배타적 최댓값
     * @return truncated value as unsigned bits in a long
     */
    private static long truncUnsigned(double value, double maxExclusive) {
        if (Double.isNaN(value) || value <= -1.0 || value >= maxExclusive) {
            throw new WasmTrapException("invalid conversion to integer");
        }
        return (long) value;
    }

    /**
     * Unsigned 64-bit truncation with trapping.
     * 트랩하는 부호 없는 64비트 절단 변환.
     *
     * @param value source value / 원본 값
     * @return truncated value as bits
     */
    private static long truncUnsigned64(double value) {
        if (Double.isNaN(value) || value <= -1.0 || value >= TWO_64) {
            throw new WasmTrapException("invalid conversion to integer");
        }
        if (value < TWO_63) {
            return (long) value;
        }
        return ((long) (value - TWO_63)) | Long.MIN_VALUE;
    }

    /**
     * Converts an unsigned 64-bit value to double.
     * 부호 없는 64비트 값을 double 로 바꾼다.
     *
     * @param value bits / 비트
     * @return non-negative double approximation / 음이 아닌 double 근사
     */
    private static double unsignedLongToDouble(long value) {
        if (value >= 0) {
            return (double) value;
        }
        int bitLength = 64 - Long.numberOfLeadingZeros(value);
        int shift = bitLength - 53;
        long high = value >>> shift;
        long remainder = value & ((1L << shift) - 1);
        long halfway = 1L << (shift - 1);
        if (remainder > halfway || (remainder == halfway && (high & 1) != 0)) {
            high++;
            if (high == (1L << 53)) {
                high >>>= 1;
                shift++;
            }
        }
        return ((double) high) * pow2Double(shift);
    }

    /**
     * Converts an unsigned 64-bit value to float with correct rounding.
     * 부호 없는 64비트 값을 올바른 반올림으로 float 로 바꾼다.
     *
     * @param value bits / 비트
     * @return non-negative float approximation / 음이 아닌 float 근사
     */
    private static float unsignedLongToFloat(long value) {
        if (value >= 0) {
            return (float) value;
        }
        int bitLength = 64 - Long.numberOfLeadingZeros(value);
        int shift = bitLength - 24;
        long high = value >>> shift;
        long remainder = value & ((1L << shift) - 1);
        long halfway = 1L << (shift - 1);
        if (remainder > halfway || (remainder == halfway && (high & 1) != 0)) {
            high++;
            if (high == (1L << 24)) {
                high >>>= 1;
                shift++;
            }
        }
        return ((float) high) * pow2Float(shift);
    }

    /**
     * Returns 2^exponent as a double.
     * 2^exponent 를 double 로 반환한다.
     *
     * @param exponent power / 지수
     * @return exact power of two / 정확한 2의 거듭제곱
     */
    private static double pow2Double(int exponent) {
        return Double.longBitsToDouble(((long) (exponent + 1023)) << 52);
    }

    /**
     * Returns 2^exponent as a float.
     * 2^exponent 를 float 로 반환한다.
     *
     * @param exponent power / 지수
     * @return exact power of two / 정확한 2의 거듭제곱
     */
    private static float pow2Float(int exponent) {
        return Float.intBitsToFloat((exponent + 127) << 23);
    }

    /**
     * Compares two 32-bit values as unsigned.
     * 두 32비트 값을 부호 없이 비교한다.
     *
     * @param a first value / 첫 값
     * @param b second value / 둘째 값
     * @return comparison sign / 비교 부호
     */
    private static int unsignedCompare(int a, int b) {
        return ((a ^ Integer.MIN_VALUE) < (b ^ Integer.MIN_VALUE)) ? -1
                : (((a ^ Integer.MIN_VALUE) == (b ^ Integer.MIN_VALUE)) ? 0 : 1);
    }

    /**
     * Compares two 64-bit values as unsigned.
     * 두 64비트 값을 부호 없이 비교한다.
     *
     * @param a first value / 첫 값
     * @param b second value / 둘째 값
     * @return comparison sign / 비교 부호
     */
    static int compareUnsigned(long a, long b) {
        long flippedA = a ^ Long.MIN_VALUE;
        long flippedB = b ^ Long.MIN_VALUE;
        return flippedA < flippedB ? -1 : (flippedA == flippedB ? 0 : 1);
    }

    /**
     * Divides two 64-bit values as unsigned.
     * 두 64비트 값을 부호 없이 나눈다.
     *
     * @param dividend dividend / 피제수
     * @param divisor non-zero divisor / 0이 아닌 제수
     * @return quotient / 몫
     */
    static long divideUnsigned(long dividend, long divisor) {
        if (compareUnsigned(divisor, dividend) > 0) {
            return 0;
        }
        if (divisor < 0) {
            return 1;
        }
        if (dividend > 0) {
            return dividend / divisor;
        }
        int leadingZeros = Long.numberOfLeadingZeros(dividend);
        long quotient = ((dividend >>> 1) / divisor) << 1;
        long remainder = dividend - quotient * divisor;
        return quotient + (compareUnsigned(remainder, divisor) >= 0 ? 1 : 0);
    }
}
