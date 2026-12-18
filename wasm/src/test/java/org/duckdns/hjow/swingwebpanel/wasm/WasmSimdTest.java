package org.duckdns.hjow.swingwebpanel.wasm;

import java.util.Arrays;

import org.duckdns.hjow.swingwebpanel.wasm.binary.BinaryReader;
import org.duckdns.hjow.swingwebpanel.wasm.binary.InstructionReader;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Limits;
import org.duckdns.hjow.swingwebpanel.wasm.model.MemoryType;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.DefinedFunction;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.ExecutionLimits;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Interpreter;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.LinearMemory;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.ModuleInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Store;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Vector128;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmTrapException;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmValue;

/**
 * SIMD lane, splat, shuffle and bitwise checks.
 * SIMD lane, splat, 셔플, 비트 연산 시험이다.
 */
public final class WasmSimdTest {
    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WasmSimdTest() {
    }

    /**
     * Runs every SIMD check implemented so far.
     * 지금까지 구현한 SIMD 검사를 실행한다.
     */
    public static void run() {
        checkLaneLayout();
        checkSplatExtractReplace();
        checkShuffleSwizzle();
        checkBitwise();
        checkIntegerArithmetic();
        checkIntegerCompareAndMinMax();
        checkSaturating();
        checkExtendNarrow();
        checkFloatOps();
        checkSimdMemory();
    }

    /** h01: byte order across lane widths. / h01: lane 폭별 바이트 순서. */
    private static void checkLaneLayout() {
        byte[] bytes = new byte[16];
        // 색인과 같은 값의 바이트를 만든다.
        for (int index = 0; index < 16; index++) {
            bytes[index] = (byte) index;
        }
        WasmValue value = Vector128.fromBytes(bytes);
        long[] lanes = Vector128.fromValue(value);
        if (Vector128.getI8(lanes, 0) != 0 || Vector128.getI8(lanes, 15) != 15
                || Vector128.getI16(lanes, 0) != 0x0100 || Vector128.getI16(lanes, 7) != 0x0f0e
                || Vector128.getI32(lanes, 0) != 0x03020100 || Vector128.getI32(lanes, 3) != 0x0f0e0d0c
                || Vector128.getI64(lanes, 0) != 0x0706050403020100L
                || Vector128.getI64(lanes, 1) != 0x0f0e0d0c0b0a0908L) {
            throw new AssertionError("Lane layout");
        }
        if (!Arrays.equals(Vector128.toBytes(value), bytes)) {
            throw new AssertionError("Vector byte round trip");
        }
    }

    /** h02: splat and extract/replace. / h02: splat 과 extract/replace 를 확인한다. */
    private static void checkSplatExtractReplace() {
        WasmValue splat = run(15, new ValueType[] { ValueType.I32 }, ValueType.V128, WasmValue.i32(0x81));
        long[] lanes = Vector128.fromValue(splat);
        // 모든 레인이 같은 값인지 확인한다.
        for (int lane = 0; lane < 16; lane++) {
            if (Vector128.getI8(lanes, lane) != 0x81) {
                throw new AssertionError("i8x16.splat");
            }
        }
        WasmValue source = Vector128.fromBytes(new byte[] { -1, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15 });
        int signed = runWithImmediate(21, new byte[] { 0 }, new ValueType[] { ValueType.V128 }, ValueType.I32, source).asI32();
        int unsigned = runWithImmediate(22, new byte[] { 0 }, new ValueType[] { ValueType.V128 }, ValueType.I32, source).asI32();
        if (signed != -1 || unsigned != 255) {
            throw new AssertionError("i8x16.extract_lane_s/u");
        }
        WasmValue replaced = runWithImmediate(28, new byte[] { 0 }, new ValueType[] { ValueType.V128, ValueType.I32 }, ValueType.V128,
                Vector128.fromBytes(new byte[16]), WasmValue.i32(0x11223344));
        long[] replacedLanes = Vector128.fromValue(replaced);
        if (Vector128.getI32(replacedLanes, 0) != 0x11223344 || Vector128.getI32(replacedLanes, 1) != 0) {
            throw new AssertionError("i32x4.replace_lane");
        }
    }

    /** h03: shuffle and swizzle. / h03: 셔플과 swizzle. */
    private static void checkShuffleSwizzle() {
        WasmValue first = Vector128.fromBytes(new byte[] { 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15 });
        WasmValue second = Vector128.fromBytes(new byte[] { 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31 });
        byte[] mask = new byte[16];
        // 순서를 뒤집는 마스크를 만든다.
        for (int index = 0; index < 16; index++) {
            mask[index] = (byte) (15 - index);
        }
        mask[0] = 31;
        WasmValue shuffled = runWithBytes(13, mask, first, second);
        long[] lanes = Vector128.fromValue(shuffled);
        if (Vector128.getI8(lanes, 0) != 31 || Vector128.getI8(lanes, 1) != 14 || Vector128.getI8(lanes, 15) != 0) {
            throw new AssertionError("i8x16.shuffle");
        }
        WasmValue indices = Vector128.fromBytes(new byte[] { 15, 16, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13 });
        WasmValue swizzled = run(14, new ValueType[] { ValueType.V128, ValueType.V128 }, ValueType.V128, first, indices);
        long[] swizzledLanes = Vector128.fromValue(swizzled);
        if (Vector128.getI8(swizzledLanes, 0) != 15 || Vector128.getI8(swizzledLanes, 1) != 0
                || Vector128.getI8(swizzledLanes, 2) != 0) {
            throw new AssertionError("i8x16.swizzle");
        }
    }

    /** h04: logic, bitselect, any_true, all_true and bitmask. / h04: 논리, bitselect, any_true, all_true, bitmask. */
    private static void checkBitwise() {
        WasmValue a = WasmValue.v128(0x0f0f0f0f0f0f0f0fL, 0xff00ff00ff00ff00L);
        WasmValue b = WasmValue.v128(0x3333333333333333L, 0x00ff00ff00ff00ffL);
        if (!run(78, new ValueType[] { ValueType.V128, ValueType.V128 }, ValueType.V128, a, b)
                .equals(WasmValue.v128(a.getLow() & b.getLow(), a.getHigh() & b.getHigh()))) {
            throw new AssertionError("v128.and");
        }
        if (!run(79, new ValueType[] { ValueType.V128, ValueType.V128 }, ValueType.V128, a, b)
                .equals(WasmValue.v128(a.getLow() & ~b.getLow(), a.getHigh() & ~b.getHigh()))) {
            throw new AssertionError("v128.andnot");
        }
        WasmValue mask = WasmValue.v128(-1L, 0L);
        if (!run(82, new ValueType[] { ValueType.V128, ValueType.V128, ValueType.V128 }, ValueType.V128, a, b, mask)
                .equals(WasmValue.v128(a.getLow(), b.getHigh()))) {
            throw new AssertionError("v128.bitselect");
        }
        if (run(83, new ValueType[] { ValueType.V128 }, ValueType.I32, WasmValue.v128(0, 0)).asI32() != 0
                || run(83, new ValueType[] { ValueType.V128 }, ValueType.I32, WasmValue.v128(0, 1)).asI32() != 1) {
            throw new AssertionError("v128.any_true");
        }
        if (run(99, new ValueType[] { ValueType.V128 }, ValueType.I32, WasmValue.v128(-1L, -1L)).asI32() != 1
                || run(99, new ValueType[] { ValueType.V128 }, ValueType.I32, WasmValue.v128(-1L, 0L)).asI32() != 0) {
            throw new AssertionError("i8x16.all_true");
        }
        WasmValue signs = WasmValue.v128(0x8000000080000000L, 0x0000000180000000L);
        if (run(164, new ValueType[] { ValueType.V128 }, ValueType.I32, signs).asI32() != 0x7) {
            throw new AssertionError("i32x4.bitmask");
        }
    }

    /** h05: full, lane, splat, zero and extending loads plus stores. / h05: 전체·lane·splat·zero·확장 load 와 store. */
    private static void checkSimdMemory() {
        byte[] pattern = new byte[16];
        // 레인을 구별할 수 있는 무늬를 만든다.
        for (int index = 0; index < 16; index++) {
            pattern[index] = (byte) (0x40 + index);
        }
        LinearMemory memory = new LinearMemory(new MemoryType(new Limits(1, -1)));
        // v128.store 뒤 v128.load 로 같은 바이트를 읽는다.
        invokeIn(memory, 11, new byte[] { 4, 0 }, new ValueType[] { ValueType.I32, ValueType.V128 }, null, WasmValue.i32(0), Vector128.fromBytes(pattern));
        WasmValue loaded = invokeIn(memory, 0, new byte[] { 4, 0 }, new ValueType[] { ValueType.I32 }, ValueType.V128, WasmValue.i32(0));
        if (!Arrays.equals(Vector128.toBytes(loaded), pattern)) {
            throw new AssertionError("v128 load/store round trip");
        }
        memory.store8(100, 0x80);
        memory.store8(101, 0x7f);
        long[] signed = Vector128.fromValue(invokeIn(memory, 1, new byte[] { 3, 0 }, new ValueType[] { ValueType.I32 }, ValueType.V128, WasmValue.i32(100)));
        long[] unsigned = Vector128.fromValue(invokeIn(memory, 2, new byte[] { 3, 0 }, new ValueType[] { ValueType.I32 }, ValueType.V128, WasmValue.i32(100)));
        if (Vector128.getI16(signed, 0) != 0xff80 || Vector128.getI16(signed, 1) != 0x007f
                || Vector128.getI16(unsigned, 0) != 0x0080 || Vector128.getI16(unsigned, 1) != 0x007f) {
            throw new AssertionError("8x8 extending loads");
        }
        memory.store8(200, 0xab);
        long[] splat = Vector128.fromValue(invokeIn(memory, 7, new byte[] { 0, 0 }, new ValueType[] { ValueType.I32 }, ValueType.V128, WasmValue.i32(200)));
        if (Vector128.getI8(splat, 0) != 0xab || Vector128.getI8(splat, 15) != 0xab) {
            throw new AssertionError("load8_splat");
        }
        memory.storeInt(300, 4, 0x04030201);
        WasmValue zeroExtended = invokeIn(memory, 92, new byte[] { 2, 0 }, new ValueType[] { ValueType.I32 }, ValueType.V128, WasmValue.i32(300));
        if (zeroExtended.getLow() != 0x04030201L || zeroExtended.getHigh() != 0) {
            throw new AssertionError("load32_zero");
        }
        // lane load 는 지정 lane 만 바꾼다.
        WasmValue laneLoaded = invokeIn(memory, 84, new byte[] { 0, 0, 5 }, new ValueType[] { ValueType.I32, ValueType.V128 },
                ValueType.V128, WasmValue.i32(200), Vector128.fromBytes(new byte[16]));
        long[] laneLanes = Vector128.fromValue(laneLoaded);
        if (Vector128.getI8(laneLanes, 5) != 0xab || Vector128.getI8(laneLanes, 4) != 0
                || Vector128.getI8(laneLanes, 6) != 0) {
            throw new AssertionError("v128.load8_lane");
        }
        // lane store 는 지정 lane 만 메모리에 쓴다.
        byte[] laneSource = new byte[16];
        laneSource[5] = 0x5a;
        invokeIn(memory, 88, new byte[] { 0, 0, 5 }, new ValueType[] { ValueType.I32, ValueType.V128 }, null,
                WasmValue.i32(400), Vector128.fromBytes(laneSource));
        if (memory.load8(400) != 0x5a || memory.load8(399) != 0 || memory.load8(401) != 0) {
            throw new AssertionError("v128.store8_lane");
        }
        // 범위 밖 접근은 트랩한다.
        try {
            invokeIn(memory, 0, new byte[] { 4, 0 }, new ValueType[] { ValueType.I32 }, ValueType.V128, WasmValue.i32(65535));
            throw new AssertionError("Out of bounds SIMD load accepted");
        } catch (WasmTrapException expected) {
            // 마지막 바이트에서 16바이트를 읽을 수 없다.
        }
    }

    /** h11–h12: float arithmetic, rounding, min/max and vector conversions. / h11–h12: 부동소수 산술, 반올림, min/max, 벡터 변환. */
    private static void checkFloatOps() {
        WasmValue oneAndHalf = f32Vector(1.5f, 0, 0, 0);
        WasmValue twoAndHalf = f32Vector(2.5f, 0, 0, 0);
        if (Vector128.getF32(Vector128.fromValue(run(227, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, oneAndHalf, twoAndHalf)), 0) != 4.0f) {
            throw new AssertionError("f32x4.add");
        }
        WasmValue positiveZero = f32Vector(0.0f, 0, 0, 0);
        WasmValue negativeZero = f32Vector(-0.0f, 0, 0, 0);
        long[] minimum = Vector128.fromValue(run(231, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, positiveZero, negativeZero));
        long[] maximum = Vector128.fromValue(run(232, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, positiveZero, negativeZero));
        if (Vector128.getI32(minimum, 0) != 0x80000000 || Vector128.getI32(maximum, 0) != 0) {
            throw new AssertionError("f32x4 min/max of zeros");
        }
        WasmValue nan = f32Vector(Float.NaN, 0, 0, 0);
        WasmValue one = f32Vector(1.0f, 0, 0, 0);
        // pmin 은 둘째 인수가 NaN 이면 첫 인수를 돌려준다.
        if (Vector128.getF32(Vector128.fromValue(run(233, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, one, nan)), 0) != 1.0f) {
            throw new AssertionError("f32x4.pmin order");
        }
        if (!Float.isNaN(Vector128.getF32(Vector128.fromValue(run(233, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, nan, one)), 0))) {
            throw new AssertionError("f32x4.pmin NaN");
        }
        WasmValue nearest = f32Vector(3.5f, 2.5f, 0, 0);
        long[] rounded = Vector128.fromValue(run(106, new ValueType[] { ValueType.V128 }, ValueType.V128, nearest));
        if (Vector128.getF32(rounded, 0) != 4.0f || Vector128.getF32(rounded, 1) != 2.0f) {
            throw new AssertionError("f32x4.nearest");
        }
        // i32x4.trunc_sat_f32x4_s 는 NaN 0, 큰 값 경계로 포화한다.
        WasmValue extreme = f32Vector(Float.NaN, 1.0e30f, -1.0e30f, 0);
        long[] truncated = Vector128.fromValue(run(247, new ValueType[] { ValueType.V128 }, ValueType.V128, extreme));
        if (Vector128.getI32(truncated, 0) != 0 || Vector128.getI32(truncated, 1) != Integer.MAX_VALUE
                || Vector128.getI32(truncated, 2) != Integer.MIN_VALUE) {
            throw new AssertionError("i32x4.trunc_sat_f32x4_s");
        }
        WasmValue minusOne = WasmValue.v128(0xffffffffL, 0);
        if (Vector128.getF32(Vector128.fromValue(run(250, new ValueType[] { ValueType.V128 }, ValueType.V128,
                minusOne)), 0) != 4294967296.0f) {
            throw new AssertionError("f32x4.convert_i32x4_u");
        }
        // demote 는 두 lane 만 채우고 나머지는 0 이다.
        long[] demoted = Vector128.fromValue(run(94, new ValueType[] { ValueType.V128 }, ValueType.V128,
                WasmValue.v128(Double.doubleToRawLongBits(1.5d), Double.doubleToRawLongBits(2.5d))));
        if (Vector128.getF32(demoted, 0) != 1.5f || Vector128.getF32(demoted, 2) != 0.0f) {
            throw new AssertionError("f32x4.demote_f64x2_zero");
        }
        // f64x2.promote_low_f32x4 는 낮은 두 f32 lane 을 사용한다.
        long[] promoted = Vector128.fromValue(run(95, new ValueType[] { ValueType.V128 }, ValueType.V128,
                f32Vector(1.5f, 2.5f, 3.5f, 4.5f)));
        if (Vector128.getF64(promoted, 0) != 1.5d || Vector128.getF64(promoted, 1) != 2.5d) {
            throw new AssertionError("f64x2.promote_low_f32x4");
        }
    }

    /** Builds an f32x4 vector from four values. / 네 값으로 f32x4 벡터를 만든다. */
    private static WasmValue f32Vector(float a, float b, float c, float d) {
        long[] lanes = Vector128.zero();
        Vector128.setF32(lanes, 0, a);
        Vector128.setF32(lanes, 1, b);
        Vector128.setF32(lanes, 2, c);
        Vector128.setF32(lanes, 3, d);
        return Vector128.toValue(lanes);
    }

    /** h09–h10: narrow, extend, extmul, extadd_pairwise and dot. / h09–h10: narrow, extend, extmul, extadd_pairwise, dot 연산을 확인한다. */
    private static void checkExtendNarrow() {
        long[] wide = Vector128.zero();
        Vector128.setI16(wide, 0, -200);
        Vector128.setI16(wide, 1, 200);
        WasmValue wideValue = Vector128.toValue(wide);
        long[] narrowed = Vector128.fromValue(run(101, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, wideValue, wideValue));
        long[] narrowedUnsigned = Vector128.fromValue(run(102, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, wideValue, wideValue));
        if (Vector128.getI8(narrowed, 0) != 0x80 || Vector128.getI8(narrowed, 1) != 0x7f
                || Vector128.getI8(narrowedUnsigned, 0) != 0 || Vector128.getI8(narrowedUnsigned, 1) != 0xc8) {
            throw new AssertionError("i8x16.narrow_i16x8_s/u");
        }
        byte[] sourceBytes = new byte[16];
        sourceBytes[0] = (byte) 0x80;
        sourceBytes[8] = 2;
        WasmValue source = Vector128.fromBytes(sourceBytes);
        long[] lowSigned = Vector128.fromValue(run(135, new ValueType[] { ValueType.V128 }, ValueType.V128, source));
        long[] highUnsigned = Vector128.fromValue(run(138, new ValueType[] { ValueType.V128 }, ValueType.V128, source));
        if (Vector128.getI16(lowSigned, 0) != 0xff80 || Vector128.getI16(lowSigned, 7) != 0
                || Vector128.getI16(highUnsigned, 0) != 2) {
            throw new AssertionError("i16x8.extend");
        }
        long[] product = Vector128.fromValue(run(156, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, source, source));
        if (Vector128.getI16(product, 0) != (0x80 * 0x80)) {
            throw new AssertionError("i16x8.extmul");
        }
        WasmValue pairs = Vector128.fromBytes(new byte[] { 1, 2, 3, 4, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0 });
        long[] sums = Vector128.fromValue(run(124, new ValueType[] { ValueType.V128 }, ValueType.V128, pairs));
        if (Vector128.getI16(sums, 0) != 3 || Vector128.getI16(sums, 1) != 7) {
            throw new AssertionError("i16x8.extadd_pairwise_i8x16_s");
        }
        long[] dotInput = Vector128.zero();
        Vector128.setI16(dotInput, 0, 1);
        Vector128.setI16(dotInput, 1, 2);
        WasmValue dotValue = Vector128.toValue(dotInput);
        long[] dotResult = Vector128.fromValue(run(186, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, dotValue, dotValue));
        if (Vector128.getI32(dotResult, 0) != 5) {
            throw new AssertionError("i32x4.dot_i16x8_s");
        }
    }

    /** h08: saturating arithmetic, averaging and Q15 multiply. / h08: 포화 산술, 평균, Q15 곱셈. */
    private static void checkSaturating() {
        WasmValue maxByte = Vector128.fromBytes(filled((byte) 0x7f));
        WasmValue minByte = Vector128.fromBytes(filled((byte) 0x80));
        WasmValue one = Vector128.fromBytes(filled((byte) 1));
        WasmValue unsignedMax = Vector128.fromBytes(filled((byte) 0xff));
        WasmValue zero = WasmValue.v128(0, 0);
        if (Vector128.getI8(Vector128.fromValue(run(111, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, maxByte, one)), 0) != 0x7f) {
            throw new AssertionError("i8x16.add_sat_s upper");
        }
        if (Vector128.getI8(Vector128.fromValue(run(114, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, minByte, one)), 0) != 0x80) {
            throw new AssertionError("i8x16.sub_sat_s lower");
        }
        if (Vector128.getI8(Vector128.fromValue(run(112, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, unsignedMax, one)), 0) != 0xff) {
            throw new AssertionError("i8x16.add_sat_u upper");
        }
        if (Vector128.getI8(Vector128.fromValue(run(115, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, zero, one)), 0) != 0) {
            throw new AssertionError("i8x16.sub_sat_u lower");
        }
        WasmValue two = Vector128.fromBytes(filled((byte) 2));
        if (Vector128.getI8(Vector128.fromValue(run(123, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, one, two)), 0) != 2) {
            throw new AssertionError("i8x16.avgr_u");
        }
        long[] q15 = Vector128.zero();
        Vector128.setI16(q15, 0, 0x4000);
        Vector128.setI16(q15, 1, -32768);
        WasmValue q15Value = Vector128.toValue(q15);
        long[] product = Vector128.fromValue(run(130, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, q15Value, q15Value));
        if (Vector128.getI16(product, 0) != 0x2000 || Vector128.getI16(product, 1) != 0x7fff) {
            throw new AssertionError("i16x8.q15mulr_sat_s");
        }
    }

    /** h07: comparisons, min/max and popcount. / h07: 비교, min/max, popcount. */
    private static void checkIntegerCompareAndMinMax() {
        WasmValue one = WasmValue.v128(0x0101010101010101L, 0x0101010101010101L);
        WasmValue two = WasmValue.v128(0x0202020202020202L, 0x0202020202020202L);
        long[] equal = Vector128.fromValue(run(35, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, one, one));
        long[] notEqual = Vector128.fromValue(run(36, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, one, one));
        if (Vector128.getI8(equal, 0) != 0xff || Vector128.getI8(notEqual, 0) != 0) {
            throw new AssertionError("i8x16.eq/ne");
        }
        WasmValue negativeByte = Vector128.fromBytes(filled((byte) 0x80));
        long[] signedLess = Vector128.fromValue(run(37, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, negativeByte, one));
        long[] unsignedLess = Vector128.fromValue(run(38, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, negativeByte, one));
        if (Vector128.getI8(signedLess, 0) != 0xff || Vector128.getI8(unsignedLess, 0) != 0) {
            throw new AssertionError("i8x16.lt_s/lt_u");
        }
        WasmValue minusOne = WasmValue.v128(-1L, 0);
        WasmValue oneI32 = WasmValue.v128(1L, 0);
        if (Vector128.getI32(Vector128.fromValue(run(183, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, minusOne, oneI32)), 0) != 1) {
            throw new AssertionError("i32x4.min_u");
        }
        if (Vector128.getI32(Vector128.fromValue(run(182, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, minusOne, oneI32)), 0) != -1) {
            throw new AssertionError("i32x4.min_s");
        }
        WasmValue nan = WasmValue.v128(0x7fc00000L, 0);
        long[] nanEqual = Vector128.fromValue(run(65, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, nan, nan));
        long[] nanNotEqual = Vector128.fromValue(run(66, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, nan, nan));
        if (Vector128.getI32(nanEqual, 0) != 0 || Vector128.getI32(nanNotEqual, 0) != -1) {
            throw new AssertionError("f32x4 NaN comparisons");
        }
        long[] greaterEqual = Vector128.fromValue(run(218, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, WasmValue.v128(-1, 0), WasmValue.v128(-2, 0)));
        if (Vector128.getI64(greaterEqual, 0) != -1L) {
            throw new AssertionError("i64x2.ge_s");
        }
        long[] popcount = Vector128.fromValue(run(98, new ValueType[] { ValueType.V128 }, ValueType.V128,
                Vector128.fromBytes(filled((byte) 0xff))));
        if (Vector128.getI8(popcount, 0) != 8) {
            throw new AssertionError("i8x16.popcnt");
        }
    }

    /** h06: integer add/sub/mul/abs/neg and shifts. / h06: 정수 add/sub/mul/abs/neg 와 시프트. */
    private static void checkIntegerArithmetic() {
        WasmValue bytes127 = Vector128.fromBytes(filled((byte) 0x7f));
        WasmValue bytes1 = Vector128.fromBytes(filled((byte) 1));
        long[] added = Vector128.fromValue(run(110, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, bytes127, bytes1));
        if (Vector128.getI8(added, 0) != 0x80) {
            throw new AssertionError("i8x16.add wraps");
        }
        // 1 + (-1) 은 모든 lane 이 0 이어야 한다(i8 폭 선택 회귀).
        long[] cancelled = Vector128.fromValue(run(110, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, Vector128.fromBytes(filled((byte) 1)), Vector128.fromBytes(filled((byte) 0xff))));
        // 모든 레인이 0인지 확인한다.
        for (int lane = 0; lane < 16; lane++) {
            if (Vector128.getI8(cancelled, lane) != 0) {
                throw new AssertionError("i8x16.add lane width");
            }
        }
        long[] subtracted = Vector128.fromValue(run(113, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, bytes1, bytes1));
        if (Vector128.getI8(subtracted, 0) != 0) {
            throw new AssertionError("i8x16.sub");
        }
        long[] negated = Vector128.fromValue(run(97, new ValueType[] { ValueType.V128 }, ValueType.V128, bytes1));
        if (Vector128.getI8(negated, 0) != 0xff) {
            throw new AssertionError("i8x16.neg");
        }
        long[] absolute = Vector128.fromValue(run(96, new ValueType[] { ValueType.V128 }, ValueType.V128,
                Vector128.fromBytes(filled((byte) 0x80))));
        if (Vector128.getI8(absolute, 0) != 0x80) {
            throw new AssertionError("i8x16.abs of minimum wraps");
        }
        WasmValue high = WasmValue.v128(0x80000000L, 0);
        if (Vector128.getI32(Vector128.fromValue(run(172, new ValueType[] { ValueType.V128, ValueType.I32 },
                ValueType.V128, high, WasmValue.i32(31))), 0) != -1) {
            throw new AssertionError("i32x4.shr_s");
        }
        if (Vector128.getI32(Vector128.fromValue(run(173, new ValueType[] { ValueType.V128, ValueType.I32 },
                ValueType.V128, high, WasmValue.i32(31))), 0) != 1) {
            throw new AssertionError("i32x4.shr_u");
        }
        // 이동량은 lane 폭으로 나눈 나머지다.
        if (Vector128.getI32(Vector128.fromValue(run(171, new ValueType[] { ValueType.V128, ValueType.I32 },
                ValueType.V128, WasmValue.v128(1, 0), WasmValue.i32(32))), 0) != 1) {
            throw new AssertionError("i32x4.shl masks the amount");
        }
        long[] i64 = Vector128.fromValue(run(206, new ValueType[] { ValueType.V128, ValueType.V128 },
                ValueType.V128, WasmValue.v128(Long.MAX_VALUE, 0), WasmValue.v128(1, 0)));
        if (Vector128.getI64(i64, 0) != Long.MIN_VALUE) {
            throw new AssertionError("i64x2.add wraps");
        }
    }

    /** Returns 16 copies of one byte. / 한 바이트를 16개 복사한다. */
    private static byte[] filled(byte value) {
        byte[] bytes = new byte[16];
        Arrays.fill(bytes, value);
        return bytes;
    }

    /**
     * Runs a SIMD opcode in a module with the given memory.
     * 주어진 메모리를 가진 모듈에서 SIMD opcode 를 실행한다.
     *
     * @param memory memory instance / 메모리 인스턴스
     * @param sub sub-opcode / 하위 번호
     * @param immediate optional immediate / 선택적 즉시값
     * @param params parameter types / 매개변수 타입
     * @param result result type or null / 결과 타입 또는 null
     * @param arguments arguments / 인수
     * @return result value or null / 결과 값 또는 null
     */
    private static WasmValue invokeIn(LinearMemory memory, int sub, byte[] immediate, ValueType[] params,
            ValueType result, WasmValue... arguments) {
        Store store = new Store();
        FunctionType type = new FunctionType(params, result == null ? new ValueType[0] : new ValueType[] { result });
        ModuleInstance module = new ModuleInstance(store, Arrays.asList(new FunctionType[] { type }));
        module.addMemory(store.allocate(memory));
        DefinedFunction function = new DefinedFunction(type, module,
                InstructionReader.readExpression(new BinaryReader(code(sub, immediate, params.length))), new ValueType[0]);
        module.addFunction(store.allocate(function));
        WasmValue[] results = new Interpreter(store, ExecutionLimits.DEFAULT).invoke(function, arguments);
        return results.length == 0 ? null : results[0];
    }

    /**
     * Builds the expression bytes of a SIMD call.
     * SIMD 호출의 식 바이트를 만든다.
     *
     * @param sub sub-opcode / 하위 번호
     * @param immediate optional immediate / 선택적 즉시값
     * @param paramCount parameter count / 매개변수 수
     * @return expression bytes / 식 바이트
     */
    private static byte[] code(int sub, byte[] immediate, int paramCount) {
        byte[] code = new byte[paramCount * 2 + 5 + (immediate == null ? 0 : immediate.length)];
        int position = 0;
        // 매개변수를 차례로 읽는 명령을 만든다.
        for (int index = 0; index < paramCount; index++) {
            code[position++] = 0x20;
            code[position++] = (byte) index;
        }
        code[position++] = (byte) 0xfd;
        int remaining = sub;
        // 하위 연산 코드를 LEB128 로 쓴다.
        do {
            int next = remaining & 0x7f;
            remaining = remaining >>> 7;
            code[position++] = (byte) (remaining == 0 ? next : (next | 0x80));
        } while (remaining != 0);
        if (immediate != null) {
            System.arraycopy(immediate, 0, code, position, immediate.length);
            position += immediate.length;
        }
        code[position++] = 0x0b;
        byte[] exact = new byte[position];
        System.arraycopy(code, 0, exact, 0, position);
        return exact;
    }

    /**
     * Runs one SIMD opcode with arguments.
     * 인수와 함께 SIMD opcode 하나를 실행한다.
     *
     * @param sub sub-opcode / 하위 번호
     * @param params parameter types / 매개변수 타입
     * @param result result type / 결과 타입
     * @param arguments arguments / 인수
     * @return result value / 결과 값
     */
    private static WasmValue run(int sub, ValueType[] params, ValueType result, WasmValue... arguments) {
        return invoke(sub, null, params, result, arguments);
    }

    /**
     * Runs one SIMD opcode with a byte immediate.
     * 바이트 즉시값과 함께 SIMD opcode 하나를 실행한다.
     *
     * @param sub sub-opcode / 하위 번호
     * @param immediate immediate bytes / 즉시값 바이트
     * @param params parameter types / 매개변수 타입
     * @param result result type / 결과 타입
     * @param arguments arguments / 인수
     * @return result value / 결과 값
     */
    private static WasmValue runWithImmediate(int sub, byte[] immediate, ValueType[] params, ValueType result,
            WasmValue... arguments) {
        return invoke(sub, immediate, params, result, arguments);
    }

    /**
     * Runs a shuffle with a 16-byte immediate.
     * 16바이트 즉시값으로 셔플을 실행한다.
     *
     * @param sub sub-opcode / 하위 번호
     * @param immediate 16-byte immediate / 16바이트 즉시값
     * @param arguments arguments / 인수
     * @return result value / 결과 값
     */
    private static WasmValue runWithBytes(int sub, byte[] immediate, WasmValue... arguments) {
        return invoke(sub, immediate, new ValueType[] { ValueType.V128, ValueType.V128 }, ValueType.V128, arguments);
    }

    /**
     * Builds and invokes a SIMD function.
     * SIMD 함수를 만들어 호출한다.
     *
     * @param sub sub-opcode / 하위 번호
     * @param immediate optional 16-byte immediate / 선택적 16바이트 즉시값
     * @param params parameter types / 매개변수 타입
     * @param result result type / 결과 타입
     * @param arguments arguments / 인수
     * @return result value / 결과 값
     */
    private static WasmValue invoke(int sub, byte[] immediate, ValueType[] params, ValueType result,
            WasmValue[] arguments) {
        Store store = new Store();
        FunctionType type = new FunctionType(params, new ValueType[] { result });
        ModuleInstance module = new ModuleInstance(store, Arrays.asList(new FunctionType[] { type }));
        byte[] code = new byte[params.length * 2 + 5 + (immediate == null ? 0 : immediate.length)];
        int position = 0;
        // 매개변수를 차례로 읽는 명령을 만든다.
        for (int index = 0; index < params.length; index++) {
            code[position++] = 0x20;
            code[position++] = (byte) index;
        }
        code[position++] = (byte) 0xfd;
        // 하위 번호는 LEB128 이다.
        int remaining = sub;
        do {
            int next = remaining & 0x7f;
            remaining = remaining >>> 7;
            code[position++] = (byte) (remaining == 0 ? next : (next | 0x80));
        } while (remaining != 0);
        if (immediate != null) {
            System.arraycopy(immediate, 0, code, position, immediate.length);
            position += immediate.length;
        }
        code[position++] = 0x0b;
        byte[] exact = new byte[position];
        System.arraycopy(code, 0, exact, 0, position);
        DefinedFunction function = new DefinedFunction(type, module,
                InstructionReader.readExpression(new BinaryReader(exact)), new ValueType[0]);
        module.addFunction(store.allocate(function));
        return new Interpreter(store, ExecutionLimits.DEFAULT).invoke(function, arguments)[0];
    }
}
