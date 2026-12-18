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
        if (sub <= 11 || (sub >= 84 && sub <= 93)) { // 메모리 load/store
            memoryOp(interpreter, instruction);
            return;
        }
        if (sub == 12) { // v128.const
            interpreter.push(Vector128.fromBytes(instruction.getImmediateBytes()));
            return;
        }
        if (sub == 13) { // i8x16.shuffle
            shuffle(interpreter, instruction.getImmediateBytes());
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
        if (sub == 35 || sub == 36 || (sub >= 37 && sub <= 44)) {
            intCompare(interpreter, 8, sub - 35);
            return;
        }
        if (sub >= 45 && sub <= 54) {
            intCompare(interpreter, 16, sub - 45);
            return;
        }
        if (sub >= 55 && sub <= 64) {
            intCompare(interpreter, 32, sub - 55);
            return;
        }
        if (sub >= 65 && sub <= 70) {
            floatCompare(interpreter, 32, sub - 65);
            return;
        }
        if (sub >= 71 && sub <= 76) {
            floatCompare(interpreter, 64, sub - 71);
            return;
        }
        if (sub >= 213 && sub <= 218) {
            int[] modes = { 0, 1, 2, 4, 6, 8 };
            intCompare(interpreter, 64, modes[sub - 213]);
            return;
        }
        if (sub == 98) { // i8x16.popcnt
            long[] lanes = Vector128.fromValue(interpreter.pop());
            long[] result = Vector128.zero();
            // 바이트 레인마다 1인 비트 수를 센다.
            for (int lane = 0; lane < 16; lane++) {
                Vector128.setI8(result, lane, Integer.bitCount(Vector128.getI8(lanes, lane)));
            }
            interpreter.push(Vector128.toValue(result));
            return;
        }
        if (sub == 118 || sub == 119 || sub == 120 || sub == 121
                || sub == 150 || sub == 151 || sub == 152 || sub == 153
                || sub == 182 || sub == 183 || sub == 184 || sub == 185) {
            int width = sub >= 182 ? 32 : (sub >= 150 ? 16 : 8);
            int local = sub - (width == 32 ? 182 : (width == 16 ? 150 : 118));
            minMax(interpreter, width, local);
            return;
        }
        if (sub == 96 || sub == 97 || sub == 128 || sub == 129 || sub == 160 || sub == 161
                || sub == 192 || sub == 193) { // abs/neg
            int width = sub >= 192 ? 64 : (sub >= 160 ? 32 : (sub >= 128 ? 16 : 8));
            intLanes(interpreter, width, sub == 97 || sub == 129 || sub == 161 || sub == 193 ? 1 : 0);
            return;
        }
        if (sub == 107 || sub == 108 || sub == 109 || sub == 139 || sub == 140 || sub == 141
                || sub == 171 || sub == 172 || sub == 173 || sub == 203 || sub == 204 || sub == 205) {
            int width = sub >= 203 ? 64 : (sub >= 171 ? 32 : (sub >= 139 ? 16 : 8));
            int within = sub - (width == 64 ? 203 : (width == 32 ? 171 : (width == 16 ? 139 : 107)));
            intShifts(interpreter, width, within);
            return;
        }
        if (sub == 101 || sub == 102 || sub == 133 || sub == 134) { // narrow
            narrow(interpreter, sub >= 133 ? 32 : 16, sub == 101 || sub == 133);
            return;
        }
        if ((sub >= 135 && sub <= 138) || (sub >= 167 && sub <= 170) || (sub >= 199 && sub <= 202)) { // extend
            int base = sub >= 199 ? 199 : (sub >= 167 ? 167 : 135);
            int sourceWidth = sub >= 199 ? 32 : (sub >= 167 ? 16 : 8);
            int local = sub - base;
            extend(interpreter, sourceWidth, (local & 1) == 1, (local & 2) == 0);
            return;
        }
        if ((sub >= 156 && sub <= 159) || (sub >= 188 && sub <= 191) || (sub >= 219 && sub <= 222)) { // extmul
            int base = sub >= 219 ? 219 : (sub >= 188 ? 188 : 156);
            int sourceWidth = sub >= 219 ? 32 : (sub >= 188 ? 16 : 8);
            int local = sub - base;
            extMul(interpreter, sourceWidth, (local & 1) == 1, (local & 2) == 0);
            return;
        }
        if (sub == 124 || sub == 125 || sub == 126 || sub == 127) { // extadd_pairwise
            extAddPairwise(interpreter, sub >= 126 ? 16 : 8, sub == 124 || sub == 126);
            return;
        }
        if (sub == 186) { // i32x4.dot_i16x8_s
            dot(interpreter);
            return;
        }
        if (sub >= 247 && sub <= 254 || sub == 94 || sub == 95) { // 벡터 숫자 변환
            vectorConversion(interpreter, sub);
            return;
        }
        if (sub == 103 || sub == 104 || sub == 105 || sub == 106
                || sub == 116 || sub == 117 || sub == 122 || sub == 148) {
            int width = sub >= 116 && sub <= 148 && sub != 103 && sub != 104 && sub != 105 && sub != 106 ? 64 : 32;
            int op;
            if (sub == 103 || sub == 116) {
                op = 11; // ceil
            } else if (sub == 104 || sub == 117) {
                op = 12; // floor
            } else if (sub == 105 || sub == 122) {
                op = 13; // trunc
            } else {
                op = 14; // nearest
            }
            floatOp(interpreter, width, op);
            return;
        }
        if (sub == 223 || sub == 224 || sub == 226 || (sub >= 227 && sub <= 234)) {
            floatOp(interpreter, 32, sub == 223 ? 0 : (sub == 224 ? 1 : (sub == 226 ? 2
                    : (sub == 231 ? 7 : (sub == 232 ? 8 : (sub == 233 ? 9 : (sub == 234 ? 10 : sub - 224)))))));
            return;
        }
        if (sub == 235 || sub == 236 || sub == 238 || (sub >= 239 && sub <= 246)) {
            floatOp(interpreter, 64, sub == 235 ? 0 : (sub == 236 ? 1 : (sub == 238 ? 2
                    : (sub == 243 ? 7 : (sub == 244 ? 8 : (sub == 245 ? 9 : (sub == 246 ? 10 : sub - 236)))))));
            return;
        }
        if (sub == 111 || sub == 112 || sub == 114 || sub == 115
                || sub == 143 || sub == 144 || sub == 146 || sub == 147) {
            int width = sub >= 143 ? 16 : 8;
            boolean add = sub == 111 || sub == 143 || sub == 112 || sub == 144;
            boolean signed = sub == 111 || sub == 143 || sub == 114 || sub == 146;
            saturating(interpreter, width, add, signed);
            return;
        }
        if (sub == 123 || sub == 155) { // avgr_u
            average(interpreter, sub == 123 ? 8 : 16);
            return;
        }
        if (sub == 130) { // i16x8.q15mulr_sat_s
            q15Multiply(interpreter);
            return;
        }
        if (sub == 110 || sub == 113 || sub == 142 || sub == 145 || sub == 149
                || sub == 174 || sub == 177 || sub == 181 || sub == 206 || sub == 209 || sub == 212) {
            int width = sub >= 206 ? 64 : (sub >= 174 ? 32 : (sub >= 142 ? 16 : 8));
            int op;
            if (sub == 110 || sub == 142 || sub == 174 || sub == 206) {
                op = 0; // add
            } else if (sub == 113 || sub == 145 || sub == 177 || sub == 209) {
                op = 1; // sub
            } else {
                op = 2; // mul
            }
            intLanes(interpreter, width, 2 + op);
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
        if (sub == 82) { // bitselect: 마스크 비트가 1이면 첫 벡터, 0이면 둘째 벡터
            long[] mask = Vector128.fromValue(interpreter.pop());
            long[] second = Vector128.fromValue(interpreter.pop());
            long[] first = Vector128.fromValue(interpreter.pop());
            interpreter.push(WasmValue.v128(
                    (first[0] & mask[0]) | (second[0] & ~mask[0]),
                    (first[1] & mask[1]) | (second[1] & ~mask[1])));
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
     * Executes a SIMD memory instruction (Core §4.4.3): full, lane, splat,
     * zero and extending loads, and full or lane stores.
     * SIMD 메모리 명령을 실행한다(Core §4.4.3): 전체·lane·splat·zero·확장 load 와
     * 전체·lane store.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param instruction SIMD instruction
     */
    private static void memoryOp(Interpreter interpreter, Instruction instruction) {
        int sub = instruction.getSubOpcode();
        LinearMemory memory = interpreter.memory();
        long offset = instruction.getB() & 0xffffffffL;
        if (sub == 11) { // v128.store
            WasmValue value = interpreter.pop();
            long address = (interpreter.pop().asI32() & 0xffffffffL) + offset;
            byte[] bytes = Vector128.toBytes(value);
            // 벡터 16바이트를 메모리에 쓴다.
            for (int index = 0; index < 16; index++) {
                memory.store8(address + index, bytes[index]);
            }
            return;
        }
        if (sub >= 88 && sub <= 91) { // v128.storeN_lane
            WasmValue value = interpreter.pop();
            long address = (interpreter.pop().asI32() & 0xffffffffL) + offset;
            int width = 1 << (sub - 88);
            byte[] bytes = Vector128.toBytes(value);
            int start = instruction.getLane() * width;
            // 선택한 레인의 바이트를 메모리에 쓴다.
            for (int index = 0; index < width; index++) {
                memory.store8(address + index, bytes[start + index]);
            }
            return;
        }
        if (sub >= 84 && sub <= 87) { // v128.loadN_lane
            WasmValue value = interpreter.pop();
            long address = (interpreter.pop().asI32() & 0xffffffffL) + offset;
            int width = 1 << (sub - 84);
            byte[] bytes = Vector128.toBytes(value);
            int start = instruction.getLane() * width;
            // 메모리에서 선택한 레인의 바이트를 읽는다.
            for (int index = 0; index < width; index++) {
                bytes[start + index] = (byte) memory.load8(address + index);
            }
            interpreter.push(Vector128.fromBytes(bytes));
            return;
        }
        long address = (interpreter.pop().asI32() & 0xffffffffL) + offset;
        if (sub == 0) { // v128.load
            interpreter.push(WasmValue.v128(read(memory, address, 8), read(memory, address + 8, 8)));
            return;
        }
        if (sub >= 1 && sub <= 6) { // 8x8/16x4/32x2 extending loads
            long[] lanes = Vector128.zero();
            if (sub == 1 || sub == 2) {
                // 8비트 값 여덟 개를 16비트 레인으로 확장한다.
                for (int lane = 0; lane < 8; lane++) {
                    int raw = (int) read(memory, address + lane, 1);
                    Vector128.setI16(lanes, lane, sub == 1 ? (byte) raw : raw);
                }
            } else if (sub == 3 || sub == 4) {
                // 16비트 값 네 개를 32비트 레인으로 확장한다.
                for (int lane = 0; lane < 4; lane++) {
                    int raw = (int) read(memory, address + lane * 2L, 2);
                    Vector128.setI32(lanes, lane, sub == 3 ? (short) raw : raw & 0xffff);
                }
            } else {
                // 32비트 값 두 개를 64비트 레인으로 확장한다.
                for (int lane = 0; lane < 2; lane++) {
                    long raw = read(memory, address + lane * 4L, 4);
                    Vector128.setI64(lanes, lane, sub == 5 ? (int) raw : raw & 0xffffffffL);
                }
            }
            interpreter.push(Vector128.toValue(lanes));
            return;
        }
        if (sub >= 7 && sub <= 10) { // splat loads
            int width = 1 << (sub - 7);
            long raw = read(memory, address, width);
            long[] lanes = Vector128.zero();
            // 읽은 값을 모든 레인에 복제한다.
            for (int lane = 0; lane < 16 / width; lane++) {
                if (width == 1) {
                    Vector128.setI8(lanes, lane, (int) raw);
                } else if (width == 2) {
                    Vector128.setI16(lanes, lane, (int) raw);
                } else if (width == 4) {
                    Vector128.setI32(lanes, lane, (int) raw);
                } else {
                    Vector128.setI64(lanes, lane, raw);
                }
            }
            interpreter.push(Vector128.toValue(lanes));
            return;
        }
        if (sub == 92) { // v128.load32_zero
            interpreter.push(WasmValue.v128(read(memory, address, 4), 0));
            return;
        }
        // v128.load64_zero
        interpreter.push(WasmValue.v128(read(memory, address, 8), 0));
    }

    /**
     * Reads 1..8 little-endian bytes as a long.
     * 1~8바이트 리틀 엔디언 값을 long 으로 읽는다.
     *
     * @param memory memory / 메모리
     * @param address unsigned effective address / 부호 없는 유효 주소
     * @param width byte count 1..8 / 바이트 수 1..8
     * @return loaded bits / 읽은 비트
     */
    private static long read(LinearMemory memory, long address, int width) {
        long result = 0;
        // 바이트를 리틀 엔디언 순서로 합친다.
        for (int index = 0; index < width; index++) {
            result |= ((long) memory.load8(address + index)) << (index * 8);
        }
        return result;
    }

    /**
     * Lane-wise integer comparisons producing all-ones or zero lanes.
     * lane 단위 정수 비교로 모든 비트 1 또는 0 인 lane 을 만든다.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param width lane width / lane 폭
     * @param mode 0 eq, 1 ne, 2 lt_s, 3 lt_u, 4 gt_s, 5 gt_u, 6 le_s, 7 le_u, 8 ge_s, 9 ge_u
     */
    private static void intCompare(Interpreter interpreter, int width, int mode) {
        long[] second = Vector128.fromValue(interpreter.pop());
        long[] first = Vector128.fromValue(interpreter.pop());
        long[] result = Vector128.zero();
        int count = 128 / width;
        // 레인마다 부호 여부에 맞춰 비교한다.
        for (int lane = 0; lane < count; lane++) {
            boolean signed = mode == 0 || mode == 1 || (mode & 1) == 0;
            boolean outcome;
            if (mode == 0) {
                outcome = signedLane(first, width, lane) == signedLane(second, width, lane);
            } else if (mode == 1) {
                outcome = signedLane(first, width, lane) != signedLane(second, width, lane);
            } else if (signed) {
                long x = signedLane(first, width, lane);
                long y = signedLane(second, width, lane);
                outcome = mode == 2 ? x < y : (mode == 4 ? x > y : (mode == 6 ? x <= y : x >= y));
            } else {
                int comparison = ScalarOps.compareUnsigned(rawLane(first, width, lane), rawLane(second, width, lane));
                outcome = mode == 3 ? comparison < 0 : (mode == 5 ? comparison > 0 : (mode == 7 ? comparison <= 0 : comparison >= 0));
            }
            setLane(result, width, lane, outcome ? -1L : 0L);
        }
        interpreter.push(Vector128.toValue(result));
    }

    /**
     * Lane-wise float comparisons producing all-ones or zero lanes.
     * lane 단위 부동소수 비교로 모든 비트 1 또는 0 인 lane 을 만든다.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param width 32 for f32x4, 64 for f64x2 / f32x4 는 32, f64x2 는 64
     * @param mode 0 eq, 1 ne, 2 lt, 3 gt, 4 le, 5 ge
     */
    private static void floatCompare(Interpreter interpreter, int width, int mode) {
        long[] second = Vector128.fromValue(interpreter.pop());
        long[] first = Vector128.fromValue(interpreter.pop());
        long[] result = Vector128.zero();
        int count = width == 32 ? 4 : 2;
        // 부동소수점 레인마다 비교한다.
        for (int lane = 0; lane < count; lane++) {
            double x = width == 32 ? Vector128.getF32(first, lane) : Vector128.getF64(first, lane);
            double y = width == 32 ? Vector128.getF32(second, lane) : Vector128.getF64(second, lane);
            boolean outcome;
            if (mode == 0) {
                outcome = x == y;
            } else if (mode == 1) {
                outcome = x != y;
            } else if (mode == 2) {
                outcome = x < y;
            } else if (mode == 3) {
                outcome = x > y;
            } else if (mode == 4) {
                outcome = x <= y;
            } else {
                outcome = x >= y;
            }
            if (width == 32) {
                Vector128.setI32(result, lane, outcome ? -1 : 0);
            } else {
                Vector128.setI64(result, lane, outcome ? -1L : 0L);
            }
        }
        interpreter.push(Vector128.toValue(result));
    }

    /**
     * Lane-wise signed or unsigned minimum and maximum.
     * lane 단위 부호 있는·없는 최솟값·최댓값.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param width lane width / lane 폭
     * @param local 0 min_s, 1 min_u, 2 max_s, 3 max_u
     */
    private static void minMax(Interpreter interpreter, int width, int local) {
        long[] second = Vector128.fromValue(interpreter.pop());
        long[] first = Vector128.fromValue(interpreter.pop());
        long[] result = Vector128.zero();
        int count = 128 / width;
        boolean minimum = local <= 1;
        boolean signed = local == 0 || local == 2;
        // 레인마다 최솟값 또는 최댓값을 고른다.
        for (int lane = 0; lane < count; lane++) {
            long chosen;
            if (signed) {
                long x = signedLane(first, width, lane);
                long y = signedLane(second, width, lane);
                chosen = minimum ? Math.min(x, y) : Math.max(x, y);
            } else {
                long x = rawLane(first, width, lane);
                long y = rawLane(second, width, lane);
                boolean takeFirst = minimum ? ScalarOps.compareUnsigned(x, y) <= 0 : ScalarOps.compareUnsigned(x, y) >= 0;
                chosen = takeFirst ? x : y;
            }
            setLane(result, width, lane, chosen);
        }
        interpreter.push(Vector128.toValue(result));
    }

    /**
     * Returns one lane as zero-extended bits.
     * lane 하나를 0 확장 비트로 반환한다.
     *
     * @param vector lane pair / lane 쌍
     * @param width lane width / lane 폭
     * @param lane lane index / lane 위치
     * @return zero-extended value / 0 확장 값
     */
    private static long rawLane(long[] vector, int width, int lane) {
        if (width == 8) {
            return Vector128.getI8(vector, lane);
        }
        if (width == 16) {
            return Vector128.getI16(vector, lane);
        }
        if (width == 32) {
            return Vector128.getI32(vector, lane) & 0xffffffffL;
        }
        return Vector128.getI64(vector, lane);
    }

    /**
     * Saturating narrow of two vectors into the low and high halves.
     * 두 벡터를 낮은·높은 절반으로 포화 축소한다.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param sourceWidth source lane width / 원본 lane 폭
     * @param signed true for signed saturation / 부호 있는 포화이면 true
     */
    private static void narrow(Interpreter interpreter, int sourceWidth, boolean signed) {
        long[] second = Vector128.fromValue(interpreter.pop());
        long[] first = Vector128.fromValue(interpreter.pop());
        int resultWidth = sourceWidth / 2;
        int resultLanes = 128 / resultWidth;
        long[] result = Vector128.zero();
        long min = signed ? -(1L << (resultWidth - 1)) : 0;
        long max = signed ? (1L << (resultWidth - 1)) - 1 : (1L << resultWidth) - 1;
        // 넓은 레인 값을 범위 안으로 잘라 좁은 레인에 담는다.
        for (int lane = 0; lane < resultLanes / 2; lane++) {
            setLane(result, resultWidth, lane, clamp(signedLane(first, sourceWidth, lane), min, max));
            setLane(result, resultWidth, lane + resultLanes / 2,
                    clamp(signedLane(second, sourceWidth, lane), min, max));
        }
        interpreter.push(Vector128.toValue(result));
    }

    /**
     * Extends the low or high half of a vector to wider lanes.
     * 벡터의 낮은·높은 절반을 더 넓은 lane 으로 확장한다.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param sourceWidth source lane width / 원본 lane 폭
     * @param high true for the high half / 높은 절반이면 true
     * @param signed true for sign extension / 부호 확장이면 true
     */
    private static void extend(Interpreter interpreter, int sourceWidth, boolean high, boolean signed) {
        long[] source = Vector128.fromValue(interpreter.pop());
        int resultWidth = sourceWidth * 2;
        int lanes = 128 / resultWidth;
        long[] result = Vector128.zero();
        // 선택한 절반의 레인을 넓은 폭으로 확장한다.
        for (int lane = 0; lane < lanes; lane++) {
            int sourceLane = (high ? lanes : 0) + lane;
            long value = signed ? signedLane(source, sourceWidth, sourceLane)
                    : rawLane(source, sourceWidth, sourceLane);
            setLane(result, resultWidth, lane, value);
        }
        interpreter.push(Vector128.toValue(result));
    }

    /**
     * Extended multiply of the low or high halves of two vectors.
     * 두 벡터의 낮은·높은 절반을 확장해 곱한다.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param sourceWidth source lane width / 원본 lane 폭
     * @param high true for the high half / 높은 절반이면 true
     * @param signed true for sign extension / 부호 확장이면 true
     */
    private static void extMul(Interpreter interpreter, int sourceWidth, boolean high, boolean signed) {
        long[] second = Vector128.fromValue(interpreter.pop());
        long[] first = Vector128.fromValue(interpreter.pop());
        int resultWidth = sourceWidth * 2;
        int lanes = 128 / resultWidth;
        long[] result = Vector128.zero();
        // 선택한 절반의 레인끼리 곱해 넓은 레인에 담는다.
        for (int lane = 0; lane < lanes; lane++) {
            int sourceLane = (high ? lanes : 0) + lane;
            long x = signed ? signedLane(first, sourceWidth, sourceLane) : rawLane(first, sourceWidth, sourceLane);
            long y = signed ? signedLane(second, sourceWidth, sourceLane) : rawLane(second, sourceWidth, sourceLane);
            setLane(result, resultWidth, lane, x * y);
        }
        interpreter.push(Vector128.toValue(result));
    }

    /**
     * Pairwise extended addition of adjacent lanes.
     * 인접 lane 두 개를 확장해 더한다.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param sourceWidth source lane width / 원본 lane 폭
     * @param signed true for sign extension / 부호 확장이면 true
     */
    private static void extAddPairwise(Interpreter interpreter, int sourceWidth, boolean signed) {
        long[] source = Vector128.fromValue(interpreter.pop());
        int resultWidth = sourceWidth * 2;
        int lanes = 128 / resultWidth;
        long[] result = Vector128.zero();
        // 이웃한 두 레인을 더해 넓은 레인에 담는다.
        for (int lane = 0; lane < lanes; lane++) {
            long x = signed ? signedLane(source, sourceWidth, lane * 2)
                    : rawLane(source, sourceWidth, lane * 2);
            long y = signed ? signedLane(source, sourceWidth, lane * 2 + 1)
                    : rawLane(source, sourceWidth, lane * 2 + 1);
            setLane(result, resultWidth, lane, x + y);
        }
        interpreter.push(Vector128.toValue(result));
    }

    /**
     * i32x4.dot_i16x8_s: sum of adjacent i16 products.
     * i32x4.dot_i16x8_s: 인접 i16 곱의 합.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     */
    private static void dot(Interpreter interpreter) {
        long[] second = Vector128.fromValue(interpreter.pop());
        long[] first = Vector128.fromValue(interpreter.pop());
        long[] result = Vector128.zero();
        // 16비트 곱 두 개를 더해 32비트 레인에 담는다.
        for (int lane = 0; lane < 4; lane++) {
            int x0 = (short) Vector128.getI16(first, lane * 2);
            int x1 = (short) Vector128.getI16(first, lane * 2 + 1);
            int y0 = (short) Vector128.getI16(second, lane * 2);
            int y1 = (short) Vector128.getI16(second, lane * 2 + 1);
            Vector128.setI32(result, lane, x0 * y0 + x1 * y1);
        }
        interpreter.push(Vector128.toValue(result));
    }

    /**
     * Lane-wise float operations.
     * lane 단위 부동소수 연산.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param width 32 or 64 / 32 또는 64
     * @param op 0 abs, 1 neg, 2 sqrt, 3 add, 4 sub, 5 mul, 6 div, 7 min, 8 max, 9 pmin, 10 pmax, 11 ceil, 12 floor, 13 trunc, 14 nearest
     */
    private static void floatOp(Interpreter interpreter, int width, int op) {
        boolean binary = op >= 3 && op <= 10;
        long[] second = binary ? Vector128.fromValue(interpreter.pop()) : null;
        long[] first = Vector128.fromValue(interpreter.pop());
        long[] result = Vector128.zero();
        int count = width == 32 ? 4 : 2;
        // 부동소수점 레인마다 단항 연산을 적용한다.
        for (int lane = 0; lane < count; lane++) {
            if (width == 32) {
                float x = Vector128.getF32(first, lane);
                float y = binary ? Vector128.getF32(second, lane) : 0.0f;
                Vector128.setF32(result, lane, f32Op(op, x, y));
            } else {
                double x = Vector128.getF64(first, lane);
                double y = binary ? Vector128.getF64(second, lane) : 0.0d;
                Vector128.setF64(result, lane, f64Op(op, x, y));
            }
        }
        interpreter.push(Vector128.toValue(result));
    }

    /**
     * Applies one f32 operation.
     * f32 연산 하나를 적용한다.
     *
     * @param op operation index / 연산 번호
     * @param x first operand / 첫 피연산자
     * @param y second operand / 둘째 피연산자
     * @return result / 결과
     */
    private static float f32Op(int op, float x, float y) {
        switch (op) {
        case 0: return Float.intBitsToFloat(Float.floatToRawIntBits(x) & 0x7fffffff);
        case 1: return Float.intBitsToFloat(Float.floatToRawIntBits(x) ^ 0x80000000);
        case 2: return Float.isNaN(x) ? Float.NaN : (float) Math.sqrt(x);
        case 3: return x + y;
        case 4: return x - y;
        case 5: return x * y;
        case 6: return x / y;
        case 7: return Float.isNaN(x) || Float.isNaN(y) ? Float.NaN : Math.min(x, y);
        case 8: return Float.isNaN(x) || Float.isNaN(y) ? Float.NaN : Math.max(x, y);
        case 9: return y < x ? y : x;
        case 10: return x < y ? y : x;
        case 11: return Float.isNaN(x) ? Float.NaN : (float) Math.ceil(x);
        case 12: return Float.isNaN(x) ? Float.NaN : (float) Math.floor(x);
        case 13: return Float.isNaN(x) ? Float.NaN : (float) (x < 0 ? Math.ceil(x) : Math.floor(x));
        default: return Float.isNaN(x) ? Float.NaN : (float) Math.rint(x);
        }
    }

    /**
     * Applies one f64 operation.
     * f64 연산 하나를 적용한다.
     *
     * @param op operation index / 연산 번호
     * @param x first operand / 첫 피연산자
     * @param y second operand / 둘째 피연산자
     * @return result / 결과
     */
    private static double f64Op(int op, double x, double y) {
        switch (op) {
        case 0: return Double.longBitsToDouble(Double.doubleToRawLongBits(x) & 0x7fffffffffffffffL);
        case 1: return Double.longBitsToDouble(Double.doubleToRawLongBits(x) ^ 0x8000000000000000L);
        case 2: return Double.isNaN(x) ? Double.NaN : Math.sqrt(x);
        case 3: return x + y;
        case 4: return x - y;
        case 5: return x * y;
        case 6: return x / y;
        case 7: return Double.isNaN(x) || Double.isNaN(y) ? Double.NaN : Math.min(x, y);
        case 8: return Double.isNaN(x) || Double.isNaN(y) ? Double.NaN : Math.max(x, y);
        case 9: return y < x ? y : x;
        case 10: return x < y ? y : x;
        case 11: return Double.isNaN(x) ? Double.NaN : Math.ceil(x);
        case 12: return Double.isNaN(x) ? Double.NaN : Math.floor(x);
        case 13: return Double.isNaN(x) ? Double.NaN : (x < 0 ? Math.ceil(x) : Math.floor(x));
        default: return Double.isNaN(x) ? Double.NaN : Math.rint(x);
        }
    }

    /**
     * Vector numeric conversions.
     * 벡터 숫자 변환.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param sub sub-opcode / 하위 번호
     */
    private static void vectorConversion(Interpreter interpreter, int sub) {
        if (sub == 94) { // f32x4.demote_f64x2_zero
            long[] source = Vector128.fromValue(interpreter.pop());
            long[] result = Vector128.zero();
            Vector128.setF32(result, 0, (float) Vector128.getF64(source, 0));
            Vector128.setF32(result, 1, (float) Vector128.getF64(source, 1));
            interpreter.push(Vector128.toValue(result));
            return;
        }
        if (sub == 95) { // f64x2.promote_low_f32x4
            long[] source = Vector128.fromValue(interpreter.pop());
            long[] result = Vector128.zero();
            Vector128.setF64(result, 0, Vector128.getF32(source, 0));
            Vector128.setF64(result, 1, Vector128.getF32(source, 1));
            interpreter.push(Vector128.toValue(result));
            return;
        }
        if (sub == 247 || sub == 248) { // i32x4.trunc_sat_f32x4_s/u
            long[] source = Vector128.fromValue(interpreter.pop());
            long[] result = Vector128.zero();
            // 단정도 레인을 포화 변환한 정수로 바꾼다.
            for (int lane = 0; lane < 4; lane++) {
                Vector128.setI32(result, lane, truncSat(Vector128.getF32(source, lane), sub == 247));
            }
            interpreter.push(Vector128.toValue(result));
            return;
        }
        if (sub == 249 || sub == 250) { // f32x4.convert_i32x4_s/u
            long[] source = Vector128.fromValue(interpreter.pop());
            long[] result = Vector128.zero();
            // 정수 레인을 단정도 값으로 바꾼다.
            for (int lane = 0; lane < 4; lane++) {
                int value = Vector128.getI32(source, lane);
                Vector128.setF32(result, lane, sub == 249 ? (float) value : (float) (value & 0xffffffffL));
            }
            interpreter.push(Vector128.toValue(result));
            return;
        }
        if (sub == 251 || sub == 252) { // i32x4.trunc_sat_f64x2_s_zero
            long[] source = Vector128.fromValue(interpreter.pop());
            long[] result = Vector128.zero();
            // 배정도 레인을 포화 변환하고 상위 레인은 0으로 둔다.
            for (int lane = 0; lane < 2; lane++) {
                Vector128.setI32(result, lane, truncSat(Vector128.getF64(source, lane), sub == 251));
            }
            interpreter.push(Vector128.toValue(result));
            return;
        }
        // f64x2.convert_low_i32x4_s/u
        long[] source = Vector128.fromValue(interpreter.pop());
        long[] result = Vector128.zero();
        // 하위 정수 레인을 배정도 값으로 바꾼다.
        for (int lane = 0; lane < 2; lane++) {
            int value = Vector128.getI32(source, lane);
            Vector128.setF64(result, lane, sub == 253 ? (double) value : (double) (value & 0xffffffffL));
        }
        interpreter.push(Vector128.toValue(result));
    }

    /**
     * Saturating float to i32 truncation.
     * 포화 float→i32 절단 변환.
     *
     * @param value source value / 원본 값
     * @param signed true for the signed range / 부호 있는 범위이면 true
     * @return converted bits / 변환한 비트
     */
    private static int truncSat(double value, boolean signed) {
        if (Double.isNaN(value)) {
            return 0;
        }
        if (signed) {
            if (value <= Integer.MIN_VALUE) {
                return Integer.MIN_VALUE;
            }
            if (value >= 2147483648.0) {
                return Integer.MAX_VALUE;
            }
            return (int) value;
        }
        if (value <= 0) {
            return 0;
        }
        if (value >= 4294967296.0) {
            return -1;
        }
        return (int) (long) value;
    }

    /**
     * Clamps a value into an inclusive range.
     * 값을 포함 범위로 제한한다.
     *
     * @param value value / 값
     * @param min minimum / 최솟값
     * @param max maximum / 최댓값
     * @return clamped value / 제한된 값
     */
    private static long clamp(long value, long min, long max) {
        return value < min ? min : (value > max ? max : value);
    }

    /**
     * Lane-wise saturating add or subtract.
     * lane 단위 포화 덧셈·뺄셈.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param width lane width / lane 폭
     * @param add true for add, false for sub / 덧셈이면 true, 뺄셈이면 false
     * @param signed true for signed lanes / 부호 있는 lane 이면 true
     */
    private static void saturating(Interpreter interpreter, int width, boolean add, boolean signed) {
        long[] second = Vector128.fromValue(interpreter.pop());
        long[] first = Vector128.fromValue(interpreter.pop());
        long[] result = Vector128.zero();
        int count = 128 / width;
        // 정수 레인마다 단항 연산을 적용한다.
        for (int lane = 0; lane < count; lane++) {
            long r;
            if (signed) {
                long x = signedLane(first, width, lane);
                long y = signedLane(second, width, lane);
                long raw = add ? x + y : x - y;
                long min = -(1L << (width - 1));
                long max = (1L << (width - 1)) - 1;
                r = raw < min ? min : (raw > max ? max : raw);
            } else {
                long x = rawLane(first, width, lane);
                long y = rawLane(second, width, lane);
                long max = (1L << width) - 1;
                if (add) {
                    r = x + y;
                    if (r > max) {
                        r = max;
                    }
                } else {
                    r = x < y ? 0 : x - y;
                }
            }
            setLane(result, width, lane, r);
        }
        interpreter.push(Vector128.toValue(result));
    }

    /**
     * Lane-wise unsigned rounding average: (x + y + 1) / 2.
     * lane 단위 부호 없는 반올림 평균: (x + y + 1) / 2.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param width lane width / lane 폭
     */
    private static void average(Interpreter interpreter, int width) {
        long[] second = Vector128.fromValue(interpreter.pop());
        long[] first = Vector128.fromValue(interpreter.pop());
        long[] result = Vector128.zero();
        int count = 128 / width;
        // 정수 레인마다 이항 연산을 적용한다.
        for (int lane = 0; lane < count; lane++) {
            long x = rawLane(first, width, lane);
            long y = rawLane(second, width, lane);
            setLane(result, width, lane, (x + y + 1) >>> 1);
        }
        interpreter.push(Vector128.toValue(result));
    }

    /**
     * i16x8.q15mulr_sat_s: saturating rounded Q15 multiply.
     * i16x8.q15mulr_sat_s: 포화 반올림 Q15 곱셈.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     */
    private static void q15Multiply(Interpreter interpreter) {
        long[] second = Vector128.fromValue(interpreter.pop());
        long[] first = Vector128.fromValue(interpreter.pop());
        long[] result = Vector128.zero();
        // 16비트 레인마다 Q15 곱셈을 반올림하고 포화시킨다.
        for (int lane = 0; lane < 8; lane++) {
            int x = (short) Vector128.getI16(first, lane);
            int y = (short) Vector128.getI16(second, lane);
            int product = (x * y + 0x4000) >> 15;
            Vector128.setI16(result, lane, product < -32768 ? -32768 : (product > 32767 ? 32767 : product));
        }
        interpreter.push(Vector128.toValue(result));
    }

    /**
     * Lane-wise integer abs, neg, add, sub or mul.
     * lane 단위 정수 abs, neg, add, sub, mul.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param width lane width 8, 16, 32 or 64 / lane 폭
     * @param op 0 abs, 1 neg, 2 add, 3 sub, 4 mul
     */
    private static void intLanes(Interpreter interpreter, int width, int op) {
        long[] second = op >= 2 ? Vector128.fromValue(interpreter.pop()) : null;
        long[] first = Vector128.fromValue(interpreter.pop());
        long[] result = Vector128.zero();
        int count = 128 / width;
        // 레인마다 포화 연산을 적용한다.
        for (int lane = 0; lane < count; lane++) {
            long x = signedLane(first, width, lane);
            long r;
            if (op == 0) {
                r = x < 0 ? -x : x;
            } else if (op == 1) {
                r = -x;
            } else {
                long y = signedLane(second, width, lane);
                if (op == 2) {
                    r = x + y;
                } else if (op == 3) {
                    r = x - y;
                } else {
                    r = x * y;
                }
            }
            setLane(result, width, lane, r);
        }
        interpreter.push(Vector128.toValue(result));
    }

    /**
     * Lane-wise shifts; the amount is taken modulo the lane width.
     * lane 단위 시프트. 이동량은 lane 폭으로 나눈 나머지다.
     *
     * @param interpreter running interpreter / 실행 중 해석기
     * @param width lane width / lane 폭
     * @param mode 0 shl, 1 shr_s, 2 shr_u
     */
    private static void intShifts(Interpreter interpreter, int width, int mode) {
        int amount = interpreter.pop().asI32();
        long[] value = Vector128.fromValue(interpreter.pop());
        long[] result = Vector128.zero();
        int count = 128 / width;
        int shift = amount & (width - 1);
        // 레인마다 지정한 비트만큼 옮긴다.
        for (int lane = 0; lane < count; lane++) {
            long r;
            if (mode == 0) {
                r = signedLane(value, width, lane) << shift;
            } else if (mode == 1) {
                r = signedLane(value, width, lane) >> shift;
            } else if (width == 32) {
                r = Vector128.getI32(value, lane) >>> shift;
            } else if (width == 64) {
                r = Vector128.getI64(value, lane) >>> shift;
            } else {
                r = (width == 8 ? Vector128.getI8(value, lane) : Vector128.getI16(value, lane)) >>> shift;
            }
            setLane(result, width, lane, r);
        }
        interpreter.push(Vector128.toValue(result));
    }

    /**
     * Returns one lane sign-extended to long.
     * lane 하나를 부호 확장해 long 으로 반환한다.
     *
     * @param vector lane pair / lane 쌍
     * @param width lane width / lane 폭
     * @param lane lane index / lane 위치
     * @return sign-extended value / 부호 확장 값
     */
    private static long signedLane(long[] vector, int width, int lane) {
        if (width == 8) {
            return (byte) Vector128.getI8(vector, lane);
        }
        if (width == 16) {
            return (short) Vector128.getI16(vector, lane);
        }
        if (width == 32) {
            return Vector128.getI32(vector, lane);
        }
        return Vector128.getI64(vector, lane);
    }

    /**
     * Writes the low bits of a value into one lane.
     * 값의 하위 비트를 lane 하나에 쓴다.
     *
     * @param vector lane pair / lane 쌍
     * @param width lane width / lane 폭
     * @param lane lane index / lane 위치
     * @param value value / 값
     */
    private static void setLane(long[] vector, int width, int lane, long value) {
        if (width == 8) {
            Vector128.setI8(vector, lane, (int) value);
        } else if (width == 16) {
            Vector128.setI16(vector, lane, (int) value);
        } else if (width == 32) {
            Vector128.setI32(vector, lane, (int) value);
        } else {
            Vector128.setI64(vector, lane, value);
        }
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
                // 8비트 레인을 같은 값으로 채운다.
                for (int lane = 0; lane < 16; lane++) {
                    Vector128.setI8(lanes, lane, value);
                }
            } else if (sub == 16) {
                // 16비트 레인을 같은 값으로 채운다.
                for (int lane = 0; lane < 8; lane++) {
                    Vector128.setI16(lanes, lane, value);
                }
            } else {
                // 32비트 레인을 같은 값으로 채운다.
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
        // 마스크가 고른 두 벡터의 바이트를 모은다.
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
        // 색인 레인이 가리키는 바이트를 모은다.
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
            // 8비트 레인에 0이 있는지 확인한다.
            for (int lane = 0; lane < 16; lane++) {
                if (Vector128.getI8(lanes, lane) == 0) {
                    return false;
                }
            }
        } else if (sub == 131) {
            // 16비트 레인에 0이 있는지 확인한다.
            for (int lane = 0; lane < 8; lane++) {
                if (Vector128.getI16(lanes, lane) == 0) {
                    return false;
                }
            }
        } else if (sub == 163) {
            // 32비트 레인에 0이 있는지 확인한다.
            for (int lane = 0; lane < 4; lane++) {
                if (Vector128.getI32(lanes, lane) == 0) {
                    return false;
                }
            }
        } else {
            // 64비트 레인에 0이 있는지 확인한다.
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
            // 8비트 레인의 부호 비트를 모은다.
            for (int lane = 0; lane < 16; lane++) {
                if ((Vector128.getI8(lanes, lane) & 0x80) != 0) {
                    result |= 1 << lane;
                }
            }
        } else if (sub == 132) {
            // 16비트 레인의 부호 비트를 모은다.
            for (int lane = 0; lane < 8; lane++) {
                if ((Vector128.getI16(lanes, lane) & 0x8000) != 0) {
                    result |= 1 << lane;
                }
            }
        } else if (sub == 164) {
            // 32비트 레인의 부호 비트를 모은다.
            for (int lane = 0; lane < 4; lane++) {
                if (Vector128.getI32(lanes, lane) < 0) {
                    result |= 1 << lane;
                }
            }
        } else {
            // 64비트 레인의 부호 비트를 모은다.
            for (int lane = 0; lane < 2; lane++) {
                if (Vector128.getI64(lanes, lane) < 0) {
                    result |= 1 << lane;
                }
            }
        }
        return result;
    }
}
