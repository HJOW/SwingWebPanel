package org.duckdns.hjow.swingwebpanel.video.vp9;

import org.duckdns.hjow.swingwebpanel.media.MediaException;

/**
 * Splits a complete VP9 container packet into coded frames using Annex B of the bitstream specification.
 * The returned boundaries refer to the original packet.
 * <p>
 * 비트스트림 규격 부속서 B에 따라 VP9 컨테이너 패킷을 부호화 프레임으로 나눈다.
 * 반환한 경계는 원래 패킷을 가리킨다.
 */
final class Vp9Packet {

    /** End offset of each frame, exclusive. / 각 프레임의 끝 오프셋(미포함). */
    private final int[] ends;

    /** Captures the validated frame boundaries. / 검사한 프레임 경계를 보관한다.
     * @param ends exclusive end offsets / 끝 오프셋(미포함)
     */
    private Vp9Packet(int[] ends) {
        this.ends = ends;
    }

    /** Reads the marker and little-endian superframe sizes. / 마커와 리틀 엔디언 슈퍼프레임 크기를 읽는다.
     * @param packet complete VP9 packet / 완전한 VP9 패킷
     * @return the frame boundaries / 프레임 경계
     * @throws MediaException for malformed packets / 잘못된 패킷이면
     */
    static Vp9Packet parse(byte[] packet) throws MediaException {
        int length = packet.length;
        if (length == 0) {
            throw new MediaException(MediaException.Kind.CORRUPT, "missing VP9 packet");
        }
        int marker = packet[length - 1] & 255;
        if ((marker & 0xe0) != 0xc0) {
            return new Vp9Packet(new int[] { length });
        }
        int frames = (marker & 7) + 1;
        int width = ((marker >> 3) & 3) + 1;
        int dataEnd = length - 2 - frames * width;
        if (dataEnd < frames || (packet[dataEnd] & 255) != marker) {
            throw new MediaException(MediaException.Kind.CORRUPT, "invalid VP9 superframe markers");
        }
        int[] ends = new int[frames];
        int offset = dataEnd + 1;
        int end = 0;
        for (int i = 0; i < frames; i++) { // 각 프레임 길이와 페이로드의 합계를 확인한다.
            long size = 0;
            for (int b = 0; b < width; b++) { // 크기는 리틀 엔디언이다.
                size |= (long) (packet[offset++] & 255) << (8 * b);
            }
            if (size == 0 || size > dataEnd - end) {
                throw new MediaException(MediaException.Kind.CORRUPT, "VP9 superframe extent exceeds packet");
            }
            end += (int) size;
            ends[i] = end;
        }
        if (end != dataEnd) {
            throw new MediaException(MediaException.Kind.CORRUPT, "VP9 superframe leaves unused bytes");
        }
        return new Vp9Packet(ends);
    }

    /** Returns the number of coded frames. / 부호화 프레임 수를 반환한다. */
    int count() {
        return ends.length;
    }

    /** Returns the frame's first byte offset. / 프레임의 첫 바이트 오프셋을 반환한다.
     * @param index frame number inside the packet / 패킷 안 프레임 번호
     * @return byte offset / 바이트 오프셋
     */
    int start(int index) {
        return index == 0 ? 0 : ends[index - 1];
    }

    /** Returns the frame's exclusive end. / 프레임의 끝 위치(미포함)를 반환한다.
     * @param index frame number inside the packet / 패킷 안 프레임 번호
     * @return exclusive end / 끝 위치(미포함)
     */
    int end(int index) {
        return ends[index];
    }
}
