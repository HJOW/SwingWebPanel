package org.duckdns.hjow.swingwebpanel.video.vp9;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Reads MSB-first fields of the uncompressed header within one declared frame. / 선언한 프레임 내 비압축 헤더의 필드를 상위 비트부터 읽는다. */
final class Vp9Bits {

    /** Encoded packet bytes. / 부호화 패킷 바이트. */
    private final byte[] data;
    /** Exclusive end of the frame in bytes. / 프레임의 끝 바이트 위치(미포함). */
    private final int end;
    /** Current byte offset. / 현재 바이트 오프셋. */
    private int offset;
    /** Bits consumed from the current byte. / 현재 바이트에서 소비한 비트 수. */
    private int used;

    /** Selects a frame's byte range. / 프레임의 바이트 범위를 선택한다.
     * @param data encoded data / 부호화 데이터
     * @param start start offset / 시작 오프셋
     * @param end exclusive end offset / 끝 오프셋(미포함)
     */
    Vp9Bits(byte[] data, int start, int end) {
        this.data = data;
        this.offset = start;
        this.end = end;
    }

    /** Reads an unsigned fixed-width field. / 부호 없는 고정폭 필드를 읽는다.
     * @param bits number of bits (0–24) / 비트 수(0~24)
     * @return field value / 필드 값
     * @throws MediaException if the frame ends mid-field / 필드를 읽다가 프레임이 끝나면
     */
    int read(int bits) throws MediaException {
        int value = 0;
        for (int count = bits; count > 0; count--) { // 상위 비트부터 조립한다.
            if (offset >= end) {
                throw new MediaException(MediaException.Kind.CORRUPT, "truncated VP9 uncompressed header");
            }
            value = (value << 1) | ((data[offset] >> (7 - used)) & 1);
            if (++used == 8) {
                offset++;
                used = 0;
            }
        }
        return value;
    }

    /** Reads a one-bit flag. / 1비트 플래그를 읽는다.
     * @return the flag / 플래그
     * @throws MediaException if the input is exhausted / 입력이 끝났으면
     */
    boolean flag() throws MediaException {
        return read(1) != 0;
    }

    /** Reads a sign-magnitude integer. / 부호와 크기를 따로 가진 정수를 읽는다.
     * @param bits number of magnitude bits / 크기 비트 수
     * @return the signed value / 부호 있는 값
     * @throws MediaException if the input is exhausted / 입력이 끝났으면
     */
    int signed(int bits) throws MediaException {
        int magnitude = read(bits);
        return flag() ? -magnitude : magnitude;
    }

    /** Reads the zero bits completing the byte. / 바이트의 남은 0 비트를 읽는다.
     * @return aligned byte offset / 정렬된 바이트 오프셋
     * @throws MediaException for nonzero padding / 패딩이 0이 아니면
     */
    int align() throws MediaException {
        if (used != 0 && read(8 - used) != 0) {
            throw new MediaException(MediaException.Kind.CORRUPT, "nonzero VP9 header padding");
        }
        return offset;
    }
}
