package org.duckdns.hjow.swingwebpanel.wasm.runtime;

import org.duckdns.hjow.swingwebpanel.wasm.model.Instruction;

/**
 * SIMD operators of WebAssembly (Core §4.4.3) over 128-bit vectors.
 * Lane families are implemented lane by lane with {@link Vector128} helpers;
 * unsupported opcodes raise a trap instead of silently doing something else.
 * <p>
 * 128비트 벡터에 대한 WebAssembly SIMD 연산자(Core §4.4.3)이다. lane 계열은
 * {@link Vector128} 도우미로 lane 단위로 구현하며, 지원하지 않는 opcode는 다른 동작을
 * 조용히 수행하지 않고 트랩한다.
 */
final class SimdOps {
    /** Prevents construction of the stateless utility. / 상태 없는 유틸리티의 인스턴스 생성을 막는다. */
    private SimdOps() {
    }

    /**
     * Executes one 0xFD SIMD instruction.
     * 0xFD SIMD 명령 하나를 실행한다.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param instruction SIMD instruction
     */
    static void execute(Interpreter interpreter, Instruction instruction) {
        int sub = instruction.getSubOpcode();
        if (sub == 12) { // v128.const
            interpreter.push(Vector128.fromBytes(instruction.getBytes()));
            return;
        }
        if (sub == 13) { // i8x16.shuffle
            shuffle(interpreter, instruction.getBytes());
            return;
        }
        if (sub == 14) { // i8x16.swizzle
            swizzle(interpreter);
            return;
        }
        if (sub >= 15 && sub <= 20) { // splat
            splat(interpreter, sub);
            return;
        }
        if (sub >= 21 && sub <= 34) { // extract/replace lane
            extractReplace(interpreter, instruction);
            return;
        }
        if (sub == 77) { // v128.not
            long[] a = Vector128.fromValue(interpreter.pop());
            interpreter.push(WasmValue.v128(~a[0], ~a[1]));
            return;
        }
        if (sub >= 78 && sub <= 81) { // and, andnot, or, xor
            long[] b = Vector128.fromValue(interpreter.pop());
            long[] a = Vector128.fromValue(interpreter.pop());
            long low;
            long high;
            if (sub == 78) {
                low = a[0] & b[0];
                high = a[1] & b[1];
            } else if (sub == 79) {
                low = a[0] & ~b[0];
                high = a[1] & ~b[1];
            } else if (sub == 80) {
                low = a[0] | b[0];
                high = a[1] | b[1];
            } else {
                low = a[0] ^ b[0];
                high = a[1] ^ b[1];
            }
            interpreter.push(WasmValue.v128(low, high));
            return;
        }
        if (sub == 82) { // bitselect
            long[] mask = Vector128.fromValue(interpreter.pop());
            long[] second = Vector128.fromValue(interpreter.pop());
            long[] first = Vector128.fromValue(interpreter.pop());
            interpreter.push(WasmValue.v128(
                    (first[0] & ~mask[0]) | (second[0] & mask[0]),
                    (first[1] & ~mask[1]) | (second[1] & mask[1])));
            return;
        }
        if (sub == 83) { // v128.any_true
            WasmValue value = interpreter.pop();
            interpreter.push(WasmValue.i32(value.getLow() != 0 || value.getHigh() != 0 ? 1 : 0));
            return;
        }
        if (sub == 99 || sub == 131 || sub == 163 || sub == 195) { // all_true
            interpreter.push(WasmValue.i32(allTrue(interpreter.pop(), sub) ? 1 : 0));
            return;
        }
        if (sub == 100 || sub == 132 || sub == 164 || sub == 196) { // bitmask
            interpreter.push(WasmValue.i32(bitmask(interpreter.pop(), sub)));
            return;
        }
        throw new WasmTrapException("SIMD instruction not implemented: " + sub);
    }

    /**
     * lane 수와 폭으로 값을 채우는 splat.
     * Fills every lane of one width from a scalar.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param sub splat sub-opcode 15..20 / splat 하위 번호 15..20
     */
    private static void splat(Interpreter interpreter, int sub) {
        if (sub <= 17) { // i8x16, i16x8, i32x4
            int value = interpreter.pop().asI32();
            long[] lanes = Vector128.zero();
            if (sub == 15) {
                for (int lane = 0; lane < 16; lane++) {
                    Vector128.setI8(lanes, lane, value);
                }
            } else if (sub == 16) {
                for (int lane = 0; lane < 8; lane++) {
                    Vector128.setI16(lanes, lane, value);
                }
            } else {
                for (int lane = 0; lane < 4; lane++) {
                    Vector128.setI32(lanes, lane, value);
                }
            }
            interpreter.push(Vector128.toValue(lanes));
            return;
        }
        if (sub == 18) { // i64x2
            long value = interpreter.pop().asI64();
            interpreter.push(WasmValue.v128(value, value));
            return;
        }
        if (sub == 19) { // f32x4
            int bits = interpreter.pop().asF32Bits();
            long half = ((long) bits & 0xffffffffL) | (((long) bits) << 32);
            interpreter.push(WasmValue.v128(half, half));
            return;
        }
        // f64x2
        long bits = interpreter.pop().asF64Bits();
        interpreter.push(WasmValue.v128(bits, bits));
    }

    /**
     * Extracts or replaces one lane.
     * lane 하나를 추출하거나 교체한다.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param sub sub-opcode 21..34 / 하위 번호 21..34
     */
    private static void extractReplace(Interpreter interpreter, Instruction instruction) {
        int sub = instruction.getSubOpcode();
        int lane = instruction.getLane();
        boolean replace = sub == 23 || sub == 26 || sub == 28 || sub == 30 || sub == 32 || sub == 34;
        if (replace) {
            WasmValue scalar = interpreter.pop();
            long[] lanes = Vector128.fromValue(interpreter.pop());
            if (sub == 23) {
                Vector128.setI8(lanes, lane, scalar.asI32());
            } else if (sub == 26) {
                Vector128.setI16(lanes, lane, scalar.asI32());
            } else if (sub == 28) {
                Vector128.setI32(lanes, lane, scalar.asI32());
            } else if (sub == 30) {
                Vector128.setI64(lanes, lane, scalar.asI64());
            } else if (sub == 32) {
                Vector128.setF32(lanes, lane, scalar.asF32());
            } else {
                Vector128.setF64(lanes, lane, scalar.asF64());
            }
            interpreter.push(Vector128.toValue(lanes));
            return;
        }
        long[] lanes = Vector128.fromValue(interpreter.pop());
        if (sub == 21) {
            interpreter.push(WasmValue.i32((byte) Vector128.getI8(lanes, lane)));
        } else if (sub == 22) {
            interpreter.push(WasmValue.i32(Vector128.getI8(lanes, lane)));
        } else if (sub == 24) {
            interpreter.push(WasmValue.i32((short) Vector128.getI16(lanes, lane)));
        } else if (sub == 25) {
            interpreter.push(WasmValue.i32(Vector128.getI16(lanes, lane)));
        } else if (sub == 27) {
            interpreter.push(WasmValue.i32(Vector128.getI32(lanes, lane)));
        } else if (sub == 29) {
            interpreter.push(WasmValue.i64(Vector128.getI64(lanes, lane)));
        } else if (sub == 31) {
            interpreter.push(WasmValue.f32(Float.floatToRawIntBits(Vector128.getF32(lanes, lane))));
        } else {
            interpreter.push(WasmValue.f64(Double.doubleToRawLongBits(Vector128.getF64(lanes, lane))));
        }
    }

    /**
     * Shuffles two vectors by 16 lane indices.
     * 16개 lane 인덱스로 두 벡터를 섞는다.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param mask 16 lane indices 0..31 / 16개 lane 인덱스 0..31
     */
    private static void shuffle(Interpreter interpreter, byte[] mask) {
        long[] second = Vector128.fromValue(interpreter.pop());
        long[] first = Vector128.fromValue(interpreter.pop());
        long[] result = Vector128.zero();
        for (int lane = 0; lane < 16; lane++) {
            int source = mask[lane] & 0xff;
            int value = source < 16 ? Vector128.getI8(first, source) : Vector128.getI8(second, source - 16);
            Vector128.setI8(result, lane, value);
        }
        interpreter.push(Vector128.toValue(result));
    }

    /**
     * Swizzles one vector by lane indices from another; out-of-range indices
     * produce zero.
     * 다른 벡터의 lane 인덱스로 벡터를 섞는다. 범위 밖 인덱스는 0 이 된다.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     */
    private static void swizzle(Interpreter interpreter) {
        long[] indices = Vector128.fromValue(interpreter.pop());
        long[] source = Vector128.fromValue(interpreter.pop());
        long[] result = Vector128.zero();
        for (int lane = 0; lane < 16; lane++) {
            int index = Vector128.getI8(indices, lane);
            Vector128.setI8(result, lane, index < 16 ? Vector128.getI8(source, index) : 0);
        }
        interpreter.push(Vector128.toValue(result));
    }

    /**
     * Checks all_true for the lane width selected by the opcode.
     * opcode 가 고른 lane 폭으로 all_true 를 확인한다.
     *
     * @param value vector / 벡터
     * @param sub sub-opcode / 하위 번호
     * @return true when every lane is non-zero / 모든 lane 이 0 이 아니면 true
     */
    private static boolean allTrue(WasmValue value, int sub) {
        long[] lanes = Vector128.fromValue(value);
        if (sub == 99) {
            for (int lane = 0; lane < 16; lane++) {
                if (Vector128.getI8(lanes, lane) == 0) {
                    return false;
                }
            }
        } else if (sub == 131) {
            for (int lane = 0; lane < 8; lane++) {
                if (Vector128.getI16(lanes, lane) == 0) {
                    return false;
                }
            }
        } else if (sub == 163) {
            for (int lane = 0; lane < 4; lane++) {
                if (Vector128.getI32(lanes, lane) == 0) {
                    return false;
                }
            }
        } else {
            for (int lane = 0; lane < 2; lane++) {
                if (Vector128.getI64(lanes, lane) == 0) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Computes bitmask: the sign bit of every lane becomes one result bit.
     * bitmask 를 계산한다: 각 lane 의 부호 비트가 결과 비트 하나가 된다.
     *
     * @param value vector / 벡터
     * @param sub sub-opcode / 하위 번호
     * @return lane sign bits / lane 부호 비트
     */
    private static int bitmask(WasmValue value, int sub) {
        long[] lanes = Vector128.fromValue(value);
        int result = 0;
        if (sub == 100) {
            for (int lane = 0; lane < 16; lane++) {
                if ((Vector128.getI8(lanes, lane) & 0x80) != 0) {
                    result |= 1 << lane;
                }
            }
        } else if (sub == 132) {
            for (int lane = 0; lane < 8; lane++) {
                if ((Vector128.getI16(lanes, lane) & 0x8000) != 0) {
                    result |= 1 << lane;
                }
            }
        } else if (sub == 164) {
            for (int lane = 0; lane < 4; lane++) {
                if (Vector128.getI32(lanes, lane) < 0) {
                    result |= 1 << lane;
                }
            }
        } else {
            for (int lane = 0; lane < 2; lane++) {
                if (Vector128.getI64(lanes, lane) < 0) {
                    result |= 1 << lane;
                }
            }
        }
        return result;
    }
}
