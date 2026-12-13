package org.duckdns.hjow.swingwebpanel.video.vp8;

import java.util.Arrays;

/** Writes one VP8 arithmetic partition according to RFC 6386 §7. / RFC 6386 §7의 VP8 산술 파티션 하나를 쓴다. */
final class Vp8BoolEncoder {
    /** Encoded bytes that precede the pending low bits. / 대기 중인 하위 비트 앞의 확정 바이트. */
    private byte[] output = new byte[64];
    /** Count of bytes emitted so far. / 지금까지 내보낸 바이트 수. */
    private int used;
    /** Size of the current coding interval. / 현재 부호화 구간의 크기. */
    private int range = 255;
    /** Low end of the interval, with room for a carry beyond 32 bits. / 32비트 너머의 올림 공간을 둔 구간 하한. */
    private long low;
    /** Shifts until the next byte can be emitted. / 다음 바이트를 내보내기까지 필요한 이동 수. */
    private int remaining = 24;

    /** Starts an independent partition with the default interval. / 기본 구간으로 독립 파티션을 시작한다. */
    Vp8BoolEncoder() {
    }

    /** Narrows the interval to code a single binary decision. / 비트 하나를 부호화하도록 구간을 좁힌다.
     * @param bit binary decision, zero or one / 이진 값 0 또는 1
     * @param probability probability of zero in units of 1/256 / 1/256 단위의 0 확률 */
    void write(int bit, int probability) {
        int split = 1 + ((range - 1) * probability >>> 8);
        // 상위 구간은 하한과 폭을 함께 옮긴다.
        if (bit == 0) {
            range = split;
        } else {
            low += split;
            range -= split;
        }
        int shift = Integer.numberOfLeadingZeros(range) - 24;
        range <<= shift;
        // 이미 채운 바이트가 있으면 먼저 쓰고 남은 이동을 다음 바이트에 반영한다.
        if (shift >= remaining) {
            low <<= remaining;
            if ((low >>> 32) != 0) {
                carry();
            }
            append((int) (low >>> 24));
            low &= 0xffffff;
            shift -= remaining;
            remaining = 8;
        }
        low <<= shift;
        remaining -= shift;
    }

    /** Writes an unsigned literal with equally probable bits. / 같은 확률의 비트로 부호 없는 리터럴을 쓴다.
     * @param value literal value / 리터럴 값
     * @param bits field width / 필드 비트 수 */
    void literal(int value, int bits) {
        for (int i = bits - 1; i >= 0; i--) { // 상위 비트를 먼저 쓴다.
            write((value >>> i) & 1, 128);
        }
    }

    /** Finalizes the partition once and returns the bytes. / 파티션을 한 번 끝내고 바이트를 반환한다.
     * @return complete arithmetic partition / 완성된 산술 파티션 */
    byte[] finish() {
        literal(0, 32);
        return Arrays.copyOf(output, used);
    }

    /** Propagates a carry through the previously emitted bytes. / 이미 쓴 바이트를 거슬러 올림을 전파한다. */
    private void carry() {
        for (int i = used - 1; i >= 0; i--) { // 올림이 끝날 때까지 255를 0으로 돌린다.
            if (++output[i] != 0) {
                return;
            }
        }
        throw new IllegalStateException("VP8 interval overflow");
    }

    /** Appends the low eight bits to the growable buffer. / 하위 8비트를 가변 버퍼에 추가한다.
     * @param value byte value / 바이트 값 */
    private void append(int value) {
        if (used == output.length) {
            output = Arrays.copyOf(output, used * 2);
        }
        output[used++] = (byte) value;
    }
}
