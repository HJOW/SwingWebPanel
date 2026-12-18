package org.duckdns.hjow.swingwebpanel.wasm.binary;

/**
 * Bounded reader over a byte array for the WebAssembly binary format.
 * A reader owns a half-open range {@code [position, end)} of one backing array.
 * {@link #subReader(int)} cuts a child range out of the remaining bytes and
 * advances this reader past it, so a malformed subsection cannot consume bytes
 * that belong to the following section.
 * <p>
 * WebAssembly 이진 형식을 위한, 바이트 배열 위의 범위 제한 판독기이다.
 * 판독기는 하나의 바이트 배열에서 반 열린 범위 {@code [position, end)} 를 소유한다.
 * {@link #subReader(int)} 는 남은 바이트에서 자식 범위를 잘라 내고 이 판독기를 그만큼
 * 진행시키므로, 잘못된 하위 구역이 뒤따르는 구역의 바이트를 소비할 수 없다.
 */
public final class BinaryReader {
    /** Backing bytes shared by parent and child readers. / 부모와 자식 판독기가 공유하는 바이트. */
    private final byte[] data;

    /** Absolute index of the next byte to read. / 다음에 읽을 바이트의 절대 위치. */
    private int position;

    /** Absolute exclusive end of this reader's range. / 이 판독기 범위의 절대 끝(미포함). */
    private final int end;

    /**
     * Creates a reader over the whole array.
     * 배열 전체를 읽는 판독기를 만든다.
     *
     * @param data non-null backing bytes / null 이 아닌 원본 바이트
     */
    public BinaryReader(byte[] data) {
        this(data, 0, data.length);
    }

    /**
     * Creates a reader over a part of the array.
     * 배열의 일부를 읽는 판독기를 만든다.
     *
     * @param data non-null backing bytes / null 이 아닌 원본 바이트
     * @param offset first absolute index / 첫 절대 위치
     * @param length number of readable bytes / 읽을 수 있는 바이트 수
     */
    public BinaryReader(byte[] data, int offset, int length) {
        if (data == null || offset < 0 || length < 0 || offset + length > data.length) {
            throw new IllegalArgumentException("Invalid reader range");
        }
        this.data = data;
        this.position = offset;
        this.end = offset + length;
    }

    /**
     * Returns the absolute position of the next byte.
     * 다음 바이트의 절대 위치를 반환한다.
     *
     * @return absolute index / 절대 위치
     */
    public int position() {
        return position;
    }

    /**
     * Returns the absolute exclusive end of this range.
     * 이 범위의 절대 끝(미포함)을 반환한다.
     *
     * @return absolute end index / 절대 끝 위치
     */
    public int end() {
        return end;
    }

    /**
     * Returns how many bytes are still readable.
     * 아직 읽을 수 있는 바이트 수를 반환한다.
     *
     * @return remaining byte count / 남은 바이트 수
     */
    public int remaining() {
        return end - position;
    }

    /**
     * Tells whether at least one byte remains.
     * 한 바이트 이상 남았는지 알려 준다.
     *
     * @return true when a byte can be read / 바이트를 읽을 수 있으면 true
     */
    public boolean hasRemaining() {
        return position < end;
    }

    /**
     * Reads one unsigned byte as an int in 0..255.
     * 0..255 범위의 부호 없는 바이트 하나를 int 로 읽는다.
     *
     * @return byte value / 바이트 값
     */
    public int readU8() {
        require(1);
        return data[position++] & 0xff;
    }

    /**
     * Reads a fixed number of bytes and advances past them.
     * 정해진 수의 바이트를 읽고 그만큼 진행한다.
     *
     * @param length number of bytes, at least zero / 0 이상의 바이트 수
     * @return new array with a copy of the bytes / 바이트를 복사한 새 배열
     */
    public byte[] readBytes(int length) {
        if (length < 0) {
            throw new IllegalArgumentException("Negative length");
        }
        require(length);
        byte[] result = new byte[length];
        System.arraycopy(data, position, result, 0, length);
        position += length;
        return result;
    }

    /**
     * Skips bytes without returning them.
     * 바이트를 반환하지 않고 건너뛴다.
     *
     * @param length number of bytes, at least zero / 0 이상의 바이트 수
     */
    public void skip(int length) {
        if (length < 0) {
            throw new IllegalArgumentException("Negative length");
        }
        require(length);
        position += length;
    }

    /**
     * Reads an unsigned 32-bit integer in LEB128 encoding (Core §5.2.2).
     * Up to five bytes are accepted; zero padding is allowed, the fifth byte
     * may only use its low four bits and a sixth byte is malformed.
     * The returned Java int carries the unsigned 32-bit value as raw bits.
     * <p>
     * LEB128 로 부호화된 부호 없는 32비트 정수를 읽는다(Core §5.2.2).
     * 최대 다섯 바이트를 허용하며 0 패딩은 허용된다. 다섯째 바이트는 하위 4비트만
     * 사용할 수 있고 여섯째 바이트는 잘못된 입력이다.
     * 반환된 Java int 는 부호 없는 32비트 값을 원시 비트로 담는다.
     *
     * @return unsigned value as Java bits / Java 비트로 표현한 부호 없는 값
     */
    public int readU32() {
        int result = 0;
        int shift = 0;
        // LEB128 바이트를 연속 비트가 끝날 때까지 읽는다.
        for (int index = 0; ; index++) {
            int b = readU8();
            if (index == 5) {
                throw new WasmMalformedException("Integer representation too long", position - 1);
            }
            if (index == 4 && (b & 0xf0) != 0) {
                // 다섯째 바이트의 상위 비트는 32비트 범위를 넘는다.
                if ((b & 0x80) != 0) {
                    throw new WasmMalformedException("Integer representation too long", position - 1);
                }
                throw new WasmMalformedException("Integer too large", position - 1);
            }
            result |= (b & 0x7f) << shift;
            if ((b & 0x80) == 0) {
                return result;
            }
            shift += 7;
        }
    }

    /**
     * Reads a signed 32-bit integer in LEB128 encoding (Core §5.2.2).
     * The unused bits of the last byte must be a sign extension.
     * <p>
     * LEB128 로 부호화된 부호 있는 32비트 정수를 읽는다(Core §5.2.2).
     * 마지막 바이트의 남는 비트는 부호 확장과 같아야 한다.
     *
     * @return signed value / 부호 있는 값
     */
    public int readS32() {
        return (int) readSigned(32, 5);
    }

    /**
     * Reads a signed 64-bit integer in LEB128 encoding (Core §5.2.2).
     * <p>
     * LEB128 로 부호화된 부호 있는 64비트 정수를 읽는다(Core §5.2.2).
     *
     * @return signed value / 부호 있는 값
     */
    public long readS64() {
        return readSigned(64, 10);
    }

    /**
     * Reads the signed 33-bit block type immediate (Core §5.2.2).
     * It is returned as a long so a positive type index up to 2^32-1 does not
     * lose its high bit in a Java int.
     * <p>
     * 블록 타입 즉시값인 부호 있는 33비트 정수를 읽는다(Core §5.2.2).
     * 최대 2^32-1 의 양수 타입 인덱스가 Java int 에서 높은 비트를 잃지 않도록
     * long 으로 반환한다.
     *
     * @return signed 33-bit value / 부호 있는 33비트 값
     */
    public long readS33() {
        return readSigned(33, 5);
    }

    /**
     * Reads a signed LEB128 integer of a fixed bit width and maximum length.
     * 부호 있는 LEB128 정수를 정해진 비트 폭과 최대 길이로 읽는다.
     *
     * @param bits value width in bits / 비트 단위 값 폭
     * @param maxBytes maximum encoded length / 최대 인코딩 길이
     * @return sign-extended long / 부호 확장된 long
     */
    private long readSigned(int bits, int maxBytes) {
        long result = 0;
        int shift = 0;
        // 부호 있는 LEB128 바이트를 연속 비트가 끝날 때까지 읽는다.
        for (int index = 0; ; index++) {
            int b = readU8();
            if (index == maxBytes) {
                throw new WasmMalformedException("Integer representation too long", position - 1);
            }
            result |= (long) (b & 0x7f) << shift;
            shift += 7;
            if ((b & 0x80) == 0) {
                // 마지막 바이트에 남는 비트가 부호 확장인지 확인한다.
                int usedBits = bits - (shift - 7);
                if (usedBits < 7) {
                    int mask = (0x7f << usedBits) & 0x7f;
                    int signBit = 1 << (usedBits - 1);
                    int rest = b & mask;
                    boolean negative = (b & signBit) != 0;
                    if (negative ? rest != mask : rest != 0) {
                        throw new WasmMalformedException("Integer too large", position - 1);
                    }
                }
                // 64비트를 채운 뒤에는 부호 확장할 자리가 없다.
                if (shift < 64 && (b & 0x40) != 0) {
                    result |= -1L << shift;
                }
                return result;
            }
        }
    }

    /**
     * Reads the raw little-endian bits of an IEEE 754 binary32 value
     * (Core §2.2.3, §5.2.3). Returning bits preserves NaN payloads and -0.
     * <p>
     * IEEE 754 binary32 값의 리틀 엔디언 원시 비트를 읽는다(Core §2.2.3, §5.2.3).
     * 비트를 반환하므로 NaN 페이로드와 -0 이 보존된다.
     *
     * @return raw binary32 bits / binary32 원시 비트
     */
    public int readF32Bits() {
        require(4);
        int bits = 0;
        // 리틀 엔디언 바이트를 낮은 자리부터 채운다.
        for (int index = 0; index < 4; index++) {
            bits |= (data[position + index] & 0xff) << (index * 8);
        }
        position += 4;
        return bits;
    }

    /**
     * Reads the raw little-endian bits of an IEEE 754 binary64 value
     * (Core §2.2.3, §5.2.3).
     * <p>
     * IEEE 754 binary64 값의 리틀 엔디언 원시 비트를 읽는다(Core §2.2.3, §5.2.3).
     *
     * @return raw binary64 bits / binary64 원시 비트
     */
    public long readF64Bits() {
        require(8);
        long bits = 0;
        // 리틀 엔디언 바이트를 낮은 자리부터 채운다.
        for (int index = 0; index < 8; index++) {
            bits |= ((long) (data[position + index] & 0xff)) << (index * 8);
        }
        position += 8;
        return bits;
    }

    /**
     * Reads a vector length (Core §5.1.3). A vector is a count followed by that
     * many elements; the caller reads the elements. The count is returned as an
     * unsigned 32-bit value in a Java int and must be bounded by the caller
     * before allocating.
     * <p>
     * 벡터 길이를 읽는다(Core §5.1.3). 벡터는 개수와 그 수만큼의 원소로 이루어지며
     * 원소는 호출하는 쪽이 읽는다. 개수는 Java int 에 부호 없는 32비트 값으로 담기며,
     * 호출하는 쪽이 할당 전에 한도를 확인해야 한다.
     *
     * @return unsigned element count as Java bits / Java 비트로 표현한 부호 없는 원소 수
     */
    public int readVectorCount() {
        return readU32();
    }

    /**
     * Reads a name: a byte length followed by strict UTF-8 (Core §5.2.4).
     * Overlong forms, surrogate code points, values above U+10FFFF and
     * truncated sequences are rejected.
     * <p>
     * 이름을 읽는다: 바이트 길이 뒤에 엄격한 UTF-8 이 이어진다(Core §5.2.4).
     * 과잉 인코딩, 서로게이트 코드 포인트, U+10FFFF 초과 값, 잘린 시퀀스는 거부한다.
     *
     * @return decoded name / 해독한 이름
     */
    public String readName() {
        int length = readU32();
        if (length < 0 || length > remaining()) {
            throw new WasmMalformedException("Name length exceeds input", position);
        }
        byte[] bytes = readBytes(length);
        StringBuilder result = new StringBuilder(length);
        int index = 0;
        // 바이트를 하나씩 해독하며 잘못된 선두·연속 바이트를 거부한다.
        while (index < bytes.length) {
            int first = bytes[index] & 0xff;
            int codePoint;
            int needed;
            if (first < 0x80) {
                codePoint = first;
                needed = 0;
            } else if (first >= 0xc2 && first <= 0xdf) {
                codePoint = first & 0x1f;
                needed = 1;
            } else if (first >= 0xe0 && first <= 0xef) {
                codePoint = first & 0x0f;
                needed = 2;
            } else if (first >= 0xf0 && first <= 0xf4) {
                codePoint = first & 0x07;
                needed = 3;
            } else {
                throw new WasmMalformedException("Malformed UTF-8 lead byte", position - length + index);
            }
            index++;
            // UTF-8 후속 바이트를 필요한 수만큼 검사한다.
            for (int continuation = 0; continuation < needed; continuation++) {
                if (index >= bytes.length) {
                    throw new WasmMalformedException("Truncated UTF-8 sequence", position - length + index);
                }
                int b = bytes[index] & 0xff;
                if ((b & 0xc0) != 0x80) {
                    throw new WasmMalformedException("Malformed UTF-8 continuation", position - length + index);
                }
                codePoint = (codePoint << 6) | (b & 0x3f);
                index++;
            }
            // 최소 인코딩, 서로게이트, 최대 코드 포인트를 검사한다.
            int minimum = needed == 0 ? 0 : (needed == 1 ? 0x80 : (needed == 2 ? 0x800 : 0x10000));
            if (codePoint < minimum || codePoint > 0x10ffff
                    || (codePoint >= 0xd800 && codePoint <= 0xdfff)) {
                throw new WasmMalformedException("Invalid UTF-8 code point", position - length + index);
            }
            result.appendCodePoint(codePoint);
        }
        return result.toString();
    }

    /**
     * Cuts a bounded child reader out of the remaining bytes and advances this
     * reader past the child range. The child has an independent cursor, so
     * reading it does not move this reader and leaving bytes unread in it does
     * not affect the next section.
     * 남은 바이트에서 범위가 제한된 자식 판독기를 잘라 내고, 이 판독기는 자식 범위만큼
     * 진행한다. 자식은 독립된 커서를 가지므로 자식을 읽어도 이 판독기는 움직이지 않고,
     * 자식에 바이트를 남겨 두어도 다음 구역에 영향을 주지 않는다.
     *
     * @param length child range length / 자식 범위 길이
     * @return independent child reader / 독립된 자식 판독기
     */
    public BinaryReader subReader(int length) {
        if (length < 0) {
            throw new IllegalArgumentException("Negative length");
        }
        require(length);
        BinaryReader child = new BinaryReader(data, position, length);
        position += length;
        return child;
    }

    /**
     * Ensures that the requested number of bytes is inside this range without
     * consuming anything.
     * 아무것도 소비하지 않고 요청한 바이트 수가 이 범위 안에 있는지 확인한다.
     *
     * @param length requested byte count / 요청 바이트 수
     */
    private void require(int length) {
        if (length > end - position) {
            throw new WasmMalformedException("Unexpected end of input", position);
        }
    }
}
