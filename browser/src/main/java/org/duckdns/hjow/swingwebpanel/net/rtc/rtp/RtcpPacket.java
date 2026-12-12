package org.duckdns.hjow.swingwebpanel.net.rtc.rtp;

import java.nio.ByteBuffer;

/** Checks the common headers of RTCP and reduced-size RTCP. / RTCP와 축소 크기 RTCP의 공통 헤더를 검사한다. */
final class RtcpPacket {
    /** Bytes before the encrypted portion of SRTCP. / SRTCP 암호화 부분 앞의 바이트 수. */
    static final int CLEAR_BYTES = 8;

    /** Prevents construction of the header helpers. / 헤더 보조 클래스의 생성을 막는다. */
    private RtcpPacket() {
    }

    /** Reads the sender SSRC of the first RTCP packet. / 첫 RTCP 패킷의 송신자 SSRC를 읽는다.
     * @param data datagram bytes, with or without SRTCP trailer / SRTCP 트레일러가 있거나 없는 데이터그램
     * @param length RTCP length excluding the SRTCP trailer / SRTCP 트레일러를 제외한 RTCP 길이
     * @return unsigned sender SSRC / 부호 없는 송신자 SSRC */
    static long sender(byte[] data, int length) {
        if (size(data, 0, length) < CLEAR_BYTES) {
            throw new IllegalArgumentException("Missing RTCP sender SSRC");
        }
        return ByteBuffer.wrap(data).getInt(4) & 0xffffffffL;
    }

    /** Checks the size and version of a single RTCP entry. / 개별 RTCP 항목의 크기와 버전을 검사한다.
     * @param data RTCP bytes / RTCP 바이트
     * @param offset entry offset / 항목 위치
     * @param end end of the complete RTCP datagram / 전체 RTCP 데이터그램의 끝
     * @return entry length including padding / 패딩을 포함한 항목 길이 */
    static int size(byte[] data, int offset, int end) {
        if (data == null || end > data.length || offset < 0 || end - offset < 4
                || ((data[offset] & 0xff) >>> 6) != 2) {
            throw new IllegalArgumentException("Invalid RTCP common header");
        }
        int type = data[offset + 1] & 0xff;
        // RTCP 다중화 유형과 헤더의 워드 길이가 현재 데이터그램에 들어가는지 검사한다.
        int length = ((((data[offset + 2] & 0xff) << 8) | (data[offset + 3] & 0xff)) + 1) * 4;
        if (type < 192 || type > 223 || length > end - offset) {
            throw new IllegalArgumentException("Invalid RTCP packet type or length");
        }
        return length;
    }

    /** Finds the length of the entry after checking any single final-entry padding. / 끝 항목에만 있는 패딩을 검사해 항목 길이를 구한다.
     * @param data clear datagram bytes / 평문 데이터그램 바이트
     * @param offset entry offset / 항목 위치
     * @param size entry length from the common header / 공통 헤더에서 읽은 항목 길이
     * @return meaningful bytes including the entry header / 항목 헤더를 포함한 유효 바이트 수 */
    static int unpaddedSize(byte[] data, int offset, int size) {
        if ((data[offset] & 0x20) == 0) {
            return size;
        }
        int end = offset + size;
        int padding = data[end - 1] & 0xff;
        if (end != data.length || padding == 0 || padding > size - 4) {
            throw new IllegalArgumentException("Invalid RTCP padding");
        }
        return size - padding;
    }

    /** Checks all entry boundaries and final padding of one clear datagram. / 평문 데이터그램 하나의 모든 항목 경계와 끝 패딩을 검사한다.
     * @param data clear compound or reduced-size RTCP datagram / 평문 복합 또는 축소 크기 RTCP 데이터그램
     * @return first sender SSRC / 첫 송신자 SSRC */
    static long validate(byte[] data) {
        long sender = sender(data, data.length);
        int offset = 0;
        // 복합 데이터그램을 헤더의 각 워드 길이만큼 전진해 끝까지 검사한다.
        while (offset < data.length) {
            int size = size(data, offset, data.length);
            unpaddedSize(data, offset, size);
            offset += size;
        }
        return sender;
    }
}
