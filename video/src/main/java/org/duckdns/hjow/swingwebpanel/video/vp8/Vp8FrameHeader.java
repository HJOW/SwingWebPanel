package org.duckdns.hjow.swingwebpanel.video.vp8;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** VP8 uncompressed frame header and the bounds of its first partition (RFC 6386 §9.1). / VP8 비압축 헤더와 첫 파티션 범위(RFC 6386 §9.1). */
final class Vp8FrameHeader {
    /** True when this frame starts a new reference sequence. / 이 프레임에서 새 참조 구간을 시작하면 true. */
    final boolean key;
    /** True when the decoded frame is displayed. / 복호한 프레임을 표시하면 true. */
    final boolean show;
    /** Bitstream version controlling inter prediction. / 인터 예측에 적용할 비트스트림 버전. */
    final int version;
    /** Coded width from a key frame or zero on an inter frame. / 키 프레임의 코딩 너비. 인터 프레임에서는 0. */
    final int width;
    /** Coded height from a key frame or zero on an inter frame. / 키 프레임의 코딩 높이. 인터 프레임에서는 0. */
    final int height;
    /** Horizontal display scale code from the key header. / 키 헤더의 가로 표시 배율 코드. */
    final int horizontalScale;
    /** Vertical display scale code from the key header. / 키 헤더의 세로 표시 배율 코드. */
    final int verticalScale;
    /** First byte of the compressed header. / 압축 헤더의 첫 바이트 위치. */
    final int partitionStart;
    /** Exclusive endpoint of the first partition. / 첫 파티션의 마지막 바이트 다음 위치. */
    final int partitionEnd;

    /** Stores a validated frame tag and its key-frame dimensions. / 검증한 프레임 태그와 키 프레임 크기를 보관한다.
     * @param tag uncompressed frame tag / 비압축 프레임 태그
     * @param horizontal packed width and scale / 너비·배율을 합친 값
     * @param vertical packed height and scale / 높이·배율을 합친 값
     * @param partitionStart first partition offset / 첫 파티션 시작 위치 */
    private Vp8FrameHeader(int tag, int horizontal, int vertical, int partitionStart) {
        key = (tag & 1) == 0;
        version = (tag >> 1) & 7;
        show = (tag & 16) != 0;
        width = horizontal & 0x3fff;
        height = vertical & 0x3fff;
        horizontalScale = horizontal >> 14;
        verticalScale = vertical >> 14;
        this.partitionStart = partitionStart;
        partitionEnd = partitionStart + (tag >> 5);
    }

    /** Reads a header within the specified packet and checks key-frame allocation limits. / 지정한 패킷에서 헤더를 읽고 키 프레임의 할당 한도를 확인한다.
     * @param bytes containing array / 데이터를 담은 배열
     * @param offset first packet byte / 패킷의 첫 바이트
     * @param end exclusive packet endpoint / 패킷의 끝 다음 위치
     * @param limits allowed frame and packet size / 허용 프레임·패킷 크기
     * @return validated uncompressed header / 검증한 비압축 헤더
     * @throws MediaException if the packet is damaged, unsupported or exceeds a limit / 패킷 손상·미지원·한도 초과 시 발생 */
    static Vp8FrameHeader parse(byte[] bytes, int offset, int end, DecodeLimits limits) throws MediaException {
        // 호출자가 지정한 패킷의 끝을 넘겨 다음 프레임을 읽지 않는다.
        if (bytes == null || offset < 0 || end < offset || end > bytes.length || end - offset < 3) {
            throw new MediaException(MediaException.Kind.CORRUPT, "truncated VP8 frame tag");
        }
        if (end - offset > limits.getMaxBytes()) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "VP8 packet exceeds the byte limit");
        }
        int tag = u16(bytes, offset) | ((bytes[offset + 2] & 255) << 16);
        if (((tag >> 1) & 7) > 3) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "reserved VP8 bitstream version");
        }
        boolean key = (tag & 1) == 0;
        int headerLength = key ? 10 : 3;
        int length = tag >> 5;
        if (length == 0 || length > end - offset - headerLength) {
            throw new MediaException(MediaException.Kind.CORRUPT, "invalid VP8 first partition length");
        }
        int horizontal = 0;
        int vertical = 0;
        // 인터 프레임의 크기는 이전 키 프레임에서 이어받으므로 패킷에 크기 필드가 없다.
        if (key) {
            if ((bytes[offset + 3] & 255) != 0x9d || bytes[offset + 4] != 1 || bytes[offset + 5] != 0x2a) {
                throw new MediaException(MediaException.Kind.CORRUPT, "invalid VP8 key frame start code");
            }
            horizontal = u16(bytes, offset + 6);
            vertical = u16(bytes, offset + 8);
            limits.checkImageSize(horizontal & 0x3fff, vertical & 0x3fff);
        }
        return new Vp8FrameHeader(tag, horizontal, vertical, offset + headerLength);
    }

    /** Reads two previously bounded little-endian bytes. / 범위를 확인한 리틀엔디언 바이트 두 개를 읽는다.
     * @param bytes containing array / 데이터를 담은 배열
     * @param offset low byte offset / 하위 바이트 위치
     * @return unsigned value / 부호 없는 값 */
    private static int u16(byte[] bytes, int offset) {
        return (bytes[offset] & 255) | ((bytes[offset + 1] & 255) << 8);
    }
}
