package org.duckdns.hjow.swingwebpanel.net.rtc.rtp;

import java.util.Arrays;

/** RFC 7741 VP8 payload descriptor and the enclosed compressed bytes. / RFC 7741 VP8 페이로드 서술자와 그 안의 압축 바이트. */
public final class Vp8RtpPayload {
    /** Whether the packet begins the indicated partition. / 패킷이 지정한 파티션을 시작하는지 여부. */
    private final boolean start;
    /** The VP8 partition index. / VP8 파티션 인덱스. */
    private final int partition;
    /** Whether the sender marked this frame as non-reference. / 송신 측이 화면을 비참조로 표시했는지 여부. */
    private final boolean nonReference;
    /** Seven- or fifteen-bit PictureID, with minus one if absent. / 7비트 또는 15비트 PictureID. 없으면 -1. */
    private final int pictureId;
    /** Temporal base-layer index, with minus one if absent. / 시간 기본 계층 인덱스. 없으면 -1. */
    private final int baseIndex;
    /** Temporal layer or minus one if absent. / 시간 계층. 없으면 -1. */
    private final int temporalLayer;
    /** Whether this packet's frame only needs its temporal base layer. / 이 패킷의 프레임이 시간 기본 계층만 필요로 하는지 여부. */
    private final boolean layerSync;
    /** Encoded key index or minus one if absent. / 인코딩된 키 인덱스. 없으면 -1. */
    private final int keyIndex;
    /** Compressed bytes excluding the RTP VP8 descriptor. / RTP VP8 서술자를 제외한 압축 바이트. */
    private final byte[] data;

    /** Captures the parsed descriptor and owned payload. / 해석한 서술자와 소유 페이로드를 확보한다.
     * @param flags mandatory descriptor bits / 필수 서술자 비트
     * @param pictureId optional picture ID / 선택적인 화면 ID
     * @param baseIndex optional temporal base-layer index / 선택적인 시간 기본 계층 인덱스
     * @param temporalLayer optional temporal-layer index / 선택적인 시간 계층 인덱스
     * @param layerSync whether the frame is synchronized to the base layer / 프레임이 기본 계층에 동기됐는지 여부
     * @param keyIndex optional key index / 선택적인 키 인덱스
     * @param data descriptor-free VP8 bytes / 서술자가 없는 VP8 바이트 */
    private Vp8RtpPayload(int flags, int pictureId, int baseIndex, int temporalLayer, boolean layerSync, int keyIndex, byte[] data) {
        start = (flags & 0x10) != 0;
        partition = flags & 7;
        nonReference = (flags & 0x20) != 0;
        this.pictureId = pictureId;
        this.baseIndex = baseIndex;
        this.temporalLayer = temporalLayer;
        this.layerSync = layerSync;
        this.keyIndex = keyIndex;
        this.data = data;
    }

    /** Reads the mandatory and optional descriptor fields without consuming VP8 bitstream bytes. / VP8 비트스트림 바이트를 소비하지 않고 필수·선택 서술자 필드를 읽는다.
     * @param payload unpadded RTP payload / 패딩 없는 RTP 페이로드
     * @return parsed descriptor and compressed body / 해석한 서술자와 압축 본문 */
    public static Vp8RtpPayload parse(byte[] payload) {
        if (payload == null) {
            throw new IllegalArgumentException("Missing VP8 RTP payload");
        }
        int flags = octet(payload, 0);
        int offset = 1;
        int pictureId = -1;
        int baseIndex = -1;
        int temporalLayer = -1;
        boolean layerSync = false;
        int keyIndex = -1;
        if ((flags & 0x80) != 0) { // 확장 비트가 켜졌을 때만 선택 필드를 순서대로 읽는다.
            int extension = octet(payload, offset++);
            if ((extension & 0x80) != 0) {
                int first = octet(payload, offset++);
                pictureId = first & 0x7f;
                if ((first & 0x80) != 0) {
                    pictureId = (pictureId << 8) | octet(payload, offset++);
                }
            }
            if ((extension & 0x40) != 0) {
                if ((extension & 0x20) == 0) {
                    throw new IllegalArgumentException("VP8 TL0PICIDX requires a temporal layer");
                }
                baseIndex = octet(payload, offset++);
            }
            if ((extension & 0x30) != 0) {
                int layerKey = octet(payload, offset++);
                if ((extension & 0x20) != 0) {
                    temporalLayer = layerKey >>> 6;
                    layerSync = (layerKey & 0x20) != 0;
                }
                if ((extension & 0x10) != 0) {
                    keyIndex = layerKey & 0x1f;
                }
            }
        }
        if (offset >= payload.length) {
            throw new IllegalArgumentException("VP8 RTP payload has no frame data");
        }
        return new Vp8RtpPayload(flags, pictureId, baseIndex, temporalLayer, layerSync, keyIndex,
                Arrays.copyOfRange(payload, offset, payload.length));
    }

    /** Indicates whether this packet begins a VP8 partition. / 이 패킷이 VP8 파티션을 시작하는지 알려 준다.
     * @return partition start flag / 파티션 시작 플래그 */
    public boolean isPartitionStart() {
        return start;
    }

    /** Indicates whether this packet begins the encoded frame. / 이 패킷이 인코딩 프레임을 시작하는지 알려 준다.
     * @return true for a start of partition zero / 파티션 0 시작이면 true */
    public boolean isFrameStart() {
        return start && partition == 0;
    }

    /** Returns the partition that contains the packet's first bitstream byte. / 패킷의 첫 비트스트림 바이트가 들어 있는 파티션을 반환한다.
     * @return partition number from zero to seven / 0–7 파티션 번호 */
    public int getPartition() {
        return partition;
    }

    /** Returns the sender's non-reference frame indication. / 송신 측의 비참조 프레임 표시를 반환한다.
     * @return true for a discardable frame / 버릴 수 있는 프레임이면 true */
    public boolean isNonReference() {
        return nonReference;
    }

    /** Returns the optional PictureID. / 선택 PictureID를 반환한다.
     * @return PictureID or minus one / PictureID 또는 -1 */
    public int getPictureId() {
        return pictureId;
    }

    /** Returns the optional temporal base-layer frame index. / 선택 시간 기본 계층 프레임 인덱스를 반환한다.
     * @return base-layer index or minus one / 기본 계층 인덱스 또는 -1 */
    public int getBaseIndex() {
        return baseIndex;
    }

    /** Returns the optional temporal layer. / 선택 시간 계층을 반환한다.
     * @return temporal layer or minus one / 시간 계층 또는 -1 */
    public int getTemporalLayer() {
        return temporalLayer;
    }

    /** Returns the optional layer synchronization bit. / 선택 계층 동기 비트를 반환한다.
     * @return true when the synchronization bit is present and set / 동기 비트가 있고 켜졌으면 true */
    public boolean isLayerSync() {
        return layerSync;
    }

    /** Returns the optional key index. / 선택 키 인덱스를 반환한다.
     * @return key index or minus one / 키 인덱스 또는 -1 */
    public int getKeyIndex() {
        return keyIndex;
    }

    /** Returns the bytes to concatenate into the encoded frame. / 인코딩한 프레임으로 이어 붙일 바이트를 반환한다.
     * @return independent compressed bytes / 독립 압축 바이트 */
    public byte[] getData() {
        return data.clone();
    }

    /** Reads a descriptor byte with checked bounds. / 범위를 검사해 서술자 바이트를 읽는다.
     * @param bytes payload buffer / 페이로드 버퍼
     * @param index current descriptor location / 현재 서술자 위치
     * @return unsigned octet / 부호 없는 바이트 */
    private static int octet(byte[] bytes, int index) {
        if (index >= bytes.length) {
            throw new IllegalArgumentException("Truncated VP8 RTP payload descriptor");
        }
        return bytes[index] & 0xff;
    }
}
