package org.duckdns.hjow.swingwebpanel.wasm.runtime;

/**
 * Lane helpers for 128-bit vector values (Core §2.2.4). A vector is two longs;
 * lane layouts are little-endian: i8x16 has 16 byte lanes, i16x8 eight
 * 16-bit lanes, i32x4 four 32-bit lanes and i64x2 two 64-bit lanes, with
 * lane 0 in the least significant bits.
 * <p>
 * 128비트 벡터 값의 lane 도우미(Core §2.2.4)이다. 벡터는 long 두 개이며 lane 배치는
 * 리틀 엔디언이다. i8x16 은 8비트 lane 16개, i16x8 은 16비트 8개, i32x4 는 32비트
 * 4개, i64x2 는 64비트 2개이고 lane 0 이 가장 낮은 비트에 있다.
 */
public final class Vector128 {
    /** Bytes of one vector. / 벡터 하나의 바이트 수. */
    public static final int BYTE_LENGTH = 16;

    /** Prevents construction of the stateless utility. / 상태 없는 유틸리티의 인스턴스 생성을 막는다. */
    private Vector128() {
    }

    /**
     * Creates an all-zero lane pair.
     * 모두 0 인 lane 쌍을 만든다.
     *
     * @return two longs
     */
    public static long[] zero() {
        return new long[] { 0L, 0L };
    }

    /**
     * Creates a vector value from a lane pair.
     * lane 쌍으로 벡터 값을 만든다.
     *
     * @param lanes two longs / long 두 개
     * @return vector value / 벡터 값
     */
    public static WasmValue toValue(long[] lanes) {
        return WasmValue.v128(lanes[0], lanes[1]);
    }

    /**
     * Splits a vector value into its lane pair.
     * 벡터 값을 lane 쌍으로 나눈다.
     *
     * @param value vector value / 벡터 값
     * @return two longs
     */
    public static long[] fromValue(WasmValue value) {
        return new long[] { value.getLow(), value.getHigh() };
    }

    /**
     * Returns one 8-bit lane as 0..255.
     * 8비트 lane 하나를 0..255 로 반환한다.
     *
     * @param lanes lane pair / lane 쌍
     * @param lane lane index 0..15 / lane 위치 0..15
     * @return unsigned byte / 부호 없는 바이트
     */
    public static int getI8(long[] lanes, int lane) {
        return (int) ((lanes[lane >> 3] >>> ((lane & 7) * 8)) & 0xffL);
    }

    /**
     * Writes one 8-bit lane.
     * 8비트 lane 하나를 쓴다.
     *
     * @param lanes lane pair / lane 쌍
     * @param lane lane index 0..15 / lane 위치 0..15
     * @param value byte value / 바이트 값
     */
    public static void setI8(long[] lanes, int lane, int value) {
        int half = lane >> 3;
        int shift = (lane & 7) * 8;
        lanes[half] = (lanes[half] & ~(0xffL << shift)) | (((long) value & 0xffL) << shift);
    }

    /**
     * Returns one 16-bit lane.
     * 16비트 lane 하나를 반환한다.
     *
     * @param lanes lane pair / lane 쌍
     * @param lane lane index 0..7 / lane 위치 0..7
     * @return low 16 bits / 하위 16비트
     */
    public static int getI16(long[] lanes, int lane) {
        return (int) ((lanes[lane >> 2] >>> ((lane & 3) * 16)) & 0xffffL);
    }

    /**
     * Writes one 16-bit lane.
     * 16비트 lane 하나를 쓴다.
     *
     * @param lanes lane pair / lane 쌍
     * @param lane lane index 0..7 / lane 위치 0..7
     * @param value lane value / lane 값
     */
    public static void setI16(long[] lanes, int lane, int value) {
        int half = lane >> 2;
        int shift = (lane & 3) * 16;
        lanes[half] = (lanes[half] & ~(0xffffL << shift)) | (((long) value & 0xffffL) << shift);
    }

    /**
     * Returns one 32-bit lane.
     * 32비트 lane 하나를 반환한다.
     *
     * @param lanes lane pair / lane 쌍
     * @param lane lane index 0..3 / lane 위치 0..3
     * @return 32-bit bits / 32비트 값
     */
    public static int getI32(long[] lanes, int lane) {
        return (int) (lanes[lane >> 1] >>> ((lane & 1) * 32));
    }

    /**
     * Writes one 32-bit lane.
     * 32비트 lane 하나를 쓴다.
     *
     * @param lanes lane pair / lane 쌍
     * @param lane lane index 0..3 / lane 위치 0..3
     * @param value lane value / lane 값
     */
    public static void setI32(long[] lanes, int lane, int value) {
        int half = lane >> 1;
        int shift = (lane & 1) * 32;
        lanes[half] = (lanes[half] & ~(0xffffffffL << shift)) | (((long) value & 0xffffffffL) << shift);
    }

    /**
     * Returns one 64-bit lane.
     * 64비트 lane 하나를 반환한다.
     *
     * @param lanes lane pair / lane 쌍
     * @param lane lane index 0..1 / lane 위치 0..1
     * @return 64-bit value / 64비트 값
     */
    public static long getI64(long[] lanes, int lane) {
        return lanes[lane];
    }

    /**
     * Writes one 64-bit lane.
     * 64비트 lane 하나를 쓴다.
     *
     * @param lanes lane pair / lane 쌍
     * @param lane lane index 0..1 / lane 위치 0..1
     * @param value lane value / lane 값
     */
    public static void setI64(long[] lanes, int lane, long value) {
        lanes[lane] = value;
    }

    /**
     * Returns one f32 lane.
     * f32 lane 하나를 반환한다.
     *
     * @param lanes lane pair / lane 쌍
     * @param lane lane index 0..3 / lane 위치 0..3
     * @return float / float 값
     */
    public static float getF32(long[] lanes, int lane) {
        return Float.intBitsToFloat(getI32(lanes, lane));
    }

    /**
     * Writes one f32 lane.
     * f32 lane 하나를 쓴다.
     *
     * @param lanes lane pair / lane 쌍
     * @param lane lane index 0..3 / lane 위치 0..3
     * @param value float value / float 값
     */
    public static void setF32(long[] lanes, int lane, float value) {
        setI32(lanes, lane, Float.floatToRawIntBits(value));
    }

    /**
     * Returns one f64 lane.
     * f64 lane 하나를 반환한다.
     *
     * @param lanes lane pair / lane 쌍
     * @param lane lane index 0..1 / lane 위치 0..1
     * @return double / double 값
     */
    public static double getF64(long[] lanes, int lane) {
        return Double.longBitsToDouble(lanes[lane]);
    }

    /**
     * Writes one f64 lane.
     * f64 lane 하나를 쓴다.
     *
     * @param lanes lane pair / lane 쌍
     * @param lane lane index 0..1 / lane 위치 0..1
     * @param value double value / double 값
     */
    public static void setF64(long[] lanes, int lane, double value) {
        lanes[lane] = Double.doubleToRawLongBits(value);
    }

    /**
     * Converts a vector to its 16 bytes in memory order.
     * 벡터를 메모리 순서의 16바이트로 바꾼다.
     *
     * @param value vector value / 벡터 값
     * @return byte array / 바이트 배열
     */
    public static byte[] toBytes(WasmValue value) {
        byte[] bytes = new byte[BYTE_LENGTH];
        long low = value.getLow();
        long high = value.getHigh();
        // 두 64비트 값을 리틀 엔디언 바이트로 나눈다.
        for (int index = 0; index < 8; index++) {
            bytes[index] = (byte) (low >>> (index * 8));
            bytes[8 + index] = (byte) (high >>> (index * 8));
        }
        return bytes;
    }

    /**
     * Converts 16 memory-order bytes to a vector.
     * 메모리 순서의 16바이트를 벡터로 바꾼다.
     *
     * @param bytes byte array / 바이트 배열
     * @return vector value / 벡터 값
     */
    public static WasmValue fromBytes(byte[] bytes) {
        long low = 0;
        long high = 0;
        // 바이트를 두 64비트 값으로 합친다.
        for (int index = 0; index < 8; index++) {
            low |= ((long) (bytes[index] & 0xff)) << (index * 8);
            high |= ((long) (bytes[8 + index] & 0xff)) << (index * 8);
        }
        return WasmValue.v128(low, high);
    }
}
