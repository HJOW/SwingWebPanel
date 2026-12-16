package org.duckdns.hjow.swingwebpanel.media.image.jpegxl;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Reads least-significant-bit first fields from a JPEG XL codestream (ISO/IEC 18181-1 B.2.1).
 * <p>
 * JPEG XL 코드스트림의 최하위 비트부터 필드를 읽는다(ISO/IEC 18181-1 B.2.1).
 */
final class JpegXlBits {

    /** Encoded bytes. / 인코딩된 바이트. */
    private final byte[] data;

    /** First byte of this reader's region. / 이 판독기 범위의 첫 바이트. */
    private final int start;

    /** Exclusive end byte of this reader's region. / 이 판독기 범위의 끝 바이트. */
    private final int end;

    /** Index of the next unread byte. / 아직 읽지 않은 다음 바이트의 위치. */
    private int offset;

    /** Unread bits in the low part of this word. / 하위 위치에 아직 읽지 않은 비트가 있는 워드. */
    private long buffer;

    /** Number of unread bits in the buffer. / 버퍼에 남아 있는 비트 수. */
    private int buffered;

    /**
     * Creates a reader starting at the beginning of the stream.
     * <p>
     * 스트림 시작에서 읽는 객체를 만든다.
     *
     * @param data codestream bytes / 코드스트림 바이트
     */
    JpegXlBits(byte[] data) {
        this(data, 0, data.length);
    }

    /** Creates a bounded reader sharing the codestream bytes. / 코드스트림 바이트를 공유하는 범위 제한 판독기를 만든다. */
    private JpegXlBits(byte[] data, int start, int end) {
        this.data = data;
        this.start = start;
        this.end = end;
        this.offset = start;
    }

    /** Opens a byte-aligned region with positions still measured from the codestream start. / 코드스트림 시작 기준 위치를 유지하는 바이트 정렬 범위를 연다. */
    JpegXlBits slice(long first, int length) throws MediaException {
        if (first < start || first > end || length < 0 || length > end - first) {
            throw new MediaException(MediaException.Kind.CORRUPT, "invalid JPEG XL bit reader range");
        }
        return new JpegXlBits(data, (int) first, (int) first + length);
    }

    /**
     * Reads an unsigned field with zero to 32 bits. A zero-bit field returns zero.
     * <p>
     * 0~32비트의 부호 없는 필드를 읽는다. 0비트 필드는 0을 돌려준다.
     *
     * @param size bit count / 비트 수
     * @return unsigned field / 부호 없는 필드 값
     * @throws MediaException if the field is truncated / 필드가 잘렸을 때 발생
     */
    long read(int size) throws MediaException {
        if (size < 0 || size > 32) {
            throw new IllegalArgumentException("JPEG XL field width " + size);
        }
        // 필요한 비트 수만큼 다음 바이트를 상위 위치에 채운다.
        while (buffered < size) {
            if (offset == end) {
                throw new MediaException(MediaException.Kind.CORRUPT, "truncated JPEG XL bit field");
            }
            buffer |= (long) (data[offset++] & 255) << buffered;
            buffered += 8;
        }
        long value = buffer & ((1L << size) - 1);
        buffer >>>= size;
        buffered -= size;
        return value;
    }

    /**
     * Reads B.2.2's two-bit selection of one of four unsigned distributions.
     * <p>
     * B.2.2의 2비트 선택값으로 네 부호 없는 값 범위 중 하나를 읽는다.
     *
     * @param bases four starting values / 네 범위의 시작 값
     * @param widths four bit counts, zero for a constant / 네 비트 수. 상수는 0으로 적는다.
     * @return unsigned 32-bit value / 부호 없는 32비트 값
     * @throws MediaException if the field is truncated / 필드가 잘렸을 때 발생
     */
    long readU32(int[] bases, int[] widths) throws MediaException {
        int choice = (int) read(2);
        return (bases[choice] + read(widths[choice])) & 0xffffffffL;
    }

    /** Reads a B.2.3 U64 field with its unsigned value stored in a Java long. / B.2.3 U64를 읽어 부호 없는 비트 표현을 Java long에 보관한다. */
    long readU64() throws MediaException {
        int selector = (int) read(2);
        if (selector == 0) {
            return 0;
        }
        if (selector == 1) {
            return 1 + read(4);
        }
        if (selector == 2) {
            return 17 + read(8);
        }
        long result = read(12);
        for (int shift = 12; shift <= 60 && read(1) != 0; shift += 8) { // 처음 12비트 뒤에 8비트씩, 끝에서는 4비트만 더 읽는다.
            result |= read(shift == 60 ? 4 : 8) << shift;
        }
        return result;
    }

    /** Returns the consumed bit count without rounding to bytes. / 바이트로 반올림하지 않고 소비한 비트 수를 반환한다. */
    long position() {
        return offset * 8L - buffered;
    }

    /** Returns the unread bit count within the codestream. / 코드스트림에서 아직 읽지 않은 비트 수를 돌려준다. */
    long remaining() {
        return (end - (long) offset) * 8 + buffered;
    }

    /** Advances to the next byte boundary and checks the required zero padding. / 다음 바이트 경계까지 나아가며 필수 0 패딩을 검사한다. */
    void alignZero() throws MediaException {
        int padding = (int) (-position() & 7);
        if (read(padding) != 0) {
            throw new MediaException(MediaException.Kind.CORRUPT, "nonzero JPEG XL alignment bits");
        }
    }

    /** Advances over a checked unsigned bit length without reading the skipped fields. / 검증한 부호 없는 비트 길이만큼 내용을 읽지 않고 건너뛴다. */
    void skip(long size) throws MediaException {
        if (size < 0 || size > remaining()) {
            throw new MediaException(MediaException.Kind.CORRUPT, "truncated JPEG XL extension");
        }
        if (size <= buffered) {
            buffer >>>= (int) size;
            buffered -= (int) size;
        } else {
            long remaining = size - buffered;
            buffer = 0;
            buffered = 0;
            offset += (int) (remaining / 8);
            read((int) (remaining % 8));
        }
    }
}
