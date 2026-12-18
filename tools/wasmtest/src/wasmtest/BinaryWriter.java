package wasmtest;

import java.io.ByteArrayOutputStream;

/**
 * Little helper that writes the binary encodings used by the WebAssembly
 * binary format: unsigned LEB128, names and raw bytes. It is independent of the
 * product encoder and lives only in the test tool.
 * <p>
 * WebAssembly 바이너리 형식이 쓰는 인코딩을 쓰는 작은 도우미이다: 부호 없는
 * LEB128, 이름, 원시 바이트. 제품 인코더와 독립이며 시험 도구에만 있다.
 */
public final class BinaryWriter {
    /** Accumulated output. / 누적 출력. */
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();

    /**
     * Writes one byte.
     * 바이트 하나를 쓴다.
     *
     * @param value byte value / 바이트 값
     * @return this writer / 이 기록기
     */
    public BinaryWriter u8(int value) {
        out.write(value & 0xff);
        return this;
    }

    /**
     * Writes an unsigned 32-bit LEB128 value.
     * 부호 없는 32비트 LEB128 값을 쓴다.
     *
     * @param value bits / 비트
     * @return this writer / 이 기록기
     */
    public BinaryWriter u32(int value) {
        int remaining = value;
        // 하위 7비트씩 내보내며 남은 값이 0 이 될 때까지 부호 없는 LEB128 로 쓴다.
        do {
            int next = remaining & 0x7f;
            remaining = remaining >>> 7;
            out.write(remaining == 0 ? next : (next | 0x80));
        } while (remaining != 0);
        return this;
    }

    /**
     * Writes an unsigned 64-bit LEB128 value.
     * 부호 없는 64비트 LEB128 값을 쓴다.
     *
     * @param value bits / 비트
     * @return this writer / 이 기록기
     */
    public BinaryWriter u64(long value) {
        long remaining = value;
        // 64비트 값을 7비트 묶음으로 나눠 상위가 0 이 될 때까지 쓴다.
        do {
            int next = (int) (remaining & 0x7f);
            remaining = remaining >>> 7;
            out.write(remaining == 0 ? next : (next | 0x80));
        } while (remaining != 0);
        return this;
    }

    /**
     * Writes a signed 32-bit LEB128 value.
     * 부호 있는 32비트 LEB128 값을 쓴다.
     *
     * @param value value / 값
     * @return this writer / 이 기록기
     */
    public BinaryWriter s32(int value) {
        int remaining = value;
        // 남은 비트가 부호 확장만 남을 때까지 부호 있는 LEB128 바이트를 쓴다.
        while (true) {
            int next = remaining & 0x7f;
            remaining >>= 7;
            boolean done = (remaining == 0 && (next & 0x40) == 0) || (remaining == -1 && (next & 0x40) != 0);
            out.write(done ? next : (next | 0x80));
            if (done) {
                return this;
            }
        }
    }

    /**
     * Writes a signed 64-bit LEB128 value.
     * 부호 있는 64비트 LEB128 값을 쓴다.
     *
     * @param value value / 값
     * @return this writer / 이 기록기
     */
    public BinaryWriter s64(long value) {
        long remaining = value;
        // 64비트 부호 있는 값을 부호 비트가 확정될 때까지 7비트씩 쓴다.
        while (true) {
            int next = (int) (remaining & 0x7f);
            remaining >>= 7;
            boolean done = (remaining == 0 && (next & 0x40) == 0) || (remaining == -1 && (next & 0x40) != 0);
            out.write(done ? next : (next | 0x80));
            if (done) {
                return this;
            }
        }
    }

    /**
     * Writes raw bytes.
     * 원시 바이트를 쓴다.
     *
     * @param bytes bytes / 바이트
     * @return this writer / 이 기록기
     */
    public BinaryWriter raw(byte[] bytes) {
        out.write(bytes, 0, bytes.length);
        return this;
    }

    /**
     * Writes a length-prefixed name in UTF-8.
     * UTF-8 이름을 길이와 함께 쓴다.
     *
     * @param name name / 이름
     * @return this writer / 이 기록기
     */
    public BinaryWriter name(String name) {
        byte[] bytes;
        try {
            bytes = name.getBytes("UTF-8");
        } catch (java.io.UnsupportedEncodingException impossible) {
            throw new IllegalStateException("UTF-8 is unavailable");
        }
        u32(bytes.length);
        return raw(bytes);
    }

    /**
     * Writes a length-prefixed byte vector.
     * 길이가 앞서는 바이트 벡터를 쓴다.
     *
     * @param bytes bytes / 바이트
     * @return this writer / 이 기록기
     */
    public BinaryWriter vector(byte[] bytes) {
        u32(bytes.length);
        return raw(bytes);
    }

    /**
     * Returns the number of written bytes.
     * 기록한 바이트 수를 반환한다.
     *
     * @return byte count / 바이트 수
     */
    public int size() {
        return out.size();
    }

    /**
     * Returns a copy of the written bytes.
     * 기록한 바이트의 복사본을 반환한다.
     *
     * @return bytes / 바이트
     */
    public byte[] toByteArray() {
        return out.toByteArray();
    }
}
