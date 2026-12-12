package org.duckdns.hjow.swingwebpanel.net.rtc.rtp;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/** Reassembles one authenticated VP8 RTP stream into complete compressed frames. / 인증한 VP8 RTP 스트림 하나를 완전한 압축 프레임으로 재조립한다. */
public final class Vp8RtpAssembler {
    /** Maximum number of pictures held for packet reordering. / 패킷 재정렬을 위해 보관할 화면의 최대 수. */
    private static final int MAX_PENDING = 4;
    /** Maximum number of RTP packets allowed per picture. / 화면 하나에 허용하는 RTP 패킷의 최대 수. */
    private static final int MAX_PACKETS = 2048;
    /** Maximum compressed VP8 bytes per picture in the receive path. / 수신 경로에서 한 화면의 최대 VP8 압축 바이트. */
    private static final int DEFAULT_FRAME_BYTES = 4 * 1024 * 1024;
    /** Unsigned RTP media timestamp mask. / 부호 없는 RTP 미디어 타임스탬프 마스크. */
    private static final long TIMESTAMP_MASK = 0xffffffffL;

    /** A complete VP8 bitstream and the RTP clock value used to present it. / 완전한 VP8 비트스트림과 그 표시의 RTP 시계 값. */
    public static final class Frame {
        /** Owned VP8 compressed frame bytes. / 소유한 VP8 프레임 압축 바이트. */
        private final byte[] data;
        /** Unsigned RTP media timestamp. / 부호 없는 RTP 미디어 타임스탬프. */
        private final long timestamp;
        /** Optional encoded PictureID from the packet descriptors. / 패킷 서술자의 선택 PictureID. */
        private final int pictureId;
        /** Whether earlier frames may need renewed key references. / 앞선 화면의 키 참조를 다시 설정해야 할 수 있는지 여부. */
        private final boolean discontinuous;

        /** Captures one complete encoded frame. / 완전한 인코딩 프레임 하나를 확보한다.
         * @param data owned VP8 packet bytes / 소유한 VP8 패킷 바이트
         * @param timestamp RTP media timestamp / RTP 미디어 타임스탬프
         * @param pictureId known picture ID or minus one / 알려진 화면 ID 또는 -1
         * @param discontinuous whether continuity with the previous picture is missing / 이전 화면과 연속성이 없는지 여부 */
        private Frame(byte[] data, long timestamp, int pictureId, boolean discontinuous) {
            this.data = data;
            this.timestamp = timestamp;
            this.pictureId = pictureId;
            this.discontinuous = discontinuous;
        }

        /** Returns an independent complete compressed frame. / 독립된 전체 압축 프레임을 반환한다.
         * @return VP8 bytes for the optional decoder / 선택 복호기용 VP8 바이트 */
        public byte[] getData() {
            return data.clone();
        }

        /** Returns the media timestamp in the 90 kHz VP8 stream clock. / 90 kHz VP8 스트림 시계의 미디어 타임스탬프를 반환한다.
         * @return unsigned 32-bit RTP timestamp / 부호 없는 32비트 RTP 타임스탬프 */
        public long getTimestamp() {
            return timestamp;
        }

        /** Returns the sender's optional PictureID. / 송신 측의 선택 PictureID를 반환한다.
         * @return picture ID or minus one / 화면 ID 또는 -1 */
        public int getPictureId() {
            return pictureId;
        }

        /** Reports the VP8 frame tag's key-frame flag. / VP8 프레임 태그의 키 프레임 플래그를 알려 준다.
         * @return true if the bytes describe a potential key frame / 바이트가 키 프레임을 나타내면 true */
        public boolean isKeyFrame() {
            return data.length >= 3 && (data[0] & 1) == 0;
        }

        /** Reports that this frame started the stream or followed a packet sequence gap. / 이 프레임이 스트림을 시작했거나 순번 공백 뒤에 왔는지 알려 준다.
         * @return true when codec reference continuity must be checked / 코덱 참조 연속성을 확인해야 하면 true */
        public boolean isDiscontinuous() {
            return discontinuous;
        }
    }

    /** The packet ranges of one RTP timestamp. / RTP 타임스탬프 하나의 패킷 구간. */
    private static final class Incomplete {
        /** Fragment payloads indexed by RTP sequence number modulo 65536. / 65536을 법으로 하는 RTP 순번별 조각. */
        private final Map<Integer, byte[]> packets = new HashMap<Integer, byte[]>();
        /** Sequence containing the start of VP8 partition zero. / VP8 파티션 0의 시작을 담은 순번. */
        private int start = -1;
        /** Sequence with the RTP marker. / RTP 마커가 있는 순번. */
        private int end = -1;
        /** Sum of retained compressed bytes. / 보관한 압축 바이트의 합. */
        private int bytes;
        /** Known PictureID from any packet for this timestamp. / 같은 타임스탬프의 패킷에서 알게 된 PictureID. */
        private int pictureId = -1;

        /** Creates an incomplete picture. / 미완성 화면을 만든다. */
        Incomplete() {
        }

        /** Captures the first instance of each sequence and checks the picture bounds. / 각 순번의 첫 패킷을 확보하고 화면 경계를 검사한다.
         * @param packet received RTP packet / 받은 RTP 패킷
         * @param descriptor verified VP8 descriptor / 검증한 VP8 서술자
         * @param limit allowed frame bytes / 허용 프레임 바이트
         * @return false if the picture must be dropped / 화면을 버려야 하면 false */
        boolean add(RtpPacket packet, Vp8RtpPayload descriptor, int limit) {
            int sequence = packet.getSequence();
            Integer id = Integer.valueOf(sequence);
            if (packets.containsKey(id)) {
                return true;
            }
            if (descriptor.isFrameStart()) {
                if (start >= 0) {
                    return false;
                }
                start = sequence;
            }
            if (packet.hasMarker()) {
                if (end >= 0) {
                    return false;
                }
                end = sequence;
            }
            if (descriptor.getPictureId() >= 0) {
                if (pictureId >= 0 && pictureId != descriptor.getPictureId()) {
                    return false;
                }
                pictureId = descriptor.getPictureId();
            }
            byte[] data = descriptor.getData();
            if (packets.size() >= MAX_PACKETS || data.length > limit - bytes
                    || (start >= 0 && end >= 0 && packetCount(start, end) > MAX_PACKETS)) {
                return false;
            }
            packets.put(id, data);
            bytes += data.length;
            return true;
        }

        /** Concatenates data in sequence order only when the entire marked range is present. / 마커가 지정한 전체 구간이 들어온 경우에만 순번대로 데이터를 이어 붙인다.
         * @return complete frame bytes or null if packets are missing / 완전한 프레임 바이트. 패킷이 부족하면 null */
        byte[] assemble() {
            if (start < 0 || end < 0) {
                return null;
            }
            int count = packetCount(start, end);
            if (packets.size() < count) {
                return null;
            }
            int length = 0;
            for (int i = 0; i < count; i++) { // 순번 사이에 빈 곳이 하나라도 있으면 완성하지 않는다.
                byte[] next = packets.get(Integer.valueOf((start + i) & 0xffff));
                if (next == null) {
                    return null;
                }
                length += next.length;
            }
            byte[] complete = new byte[length];
            int offset = 0;
            for (int i = 0; i < count; i++) { // 화면 압축 바이트를 순번에 맞춰 원래 순서로 복원한다.
                byte[] next = packets.get(Integer.valueOf((start + i) & 0xffff));
                System.arraycopy(next, 0, complete, offset, next.length);
                offset += next.length;
            }
            return complete;
        }
    }

    /** Candidate frames kept in arrival order for bounded eviction. / 제한된 퇴거를 위해 도착 순서대로 보관하는 후보 프레임. */
    private final Map<Long, Incomplete> pending = new LinkedHashMap<Long, Incomplete>();
    /** Agreed payload type of VP8. / 합의한 VP8 페이로드 유형. */
    private final int payloadType;
    /** RTP source selected for this media receiver. / 이 미디어 수신기에서 선택한 RTP 출처. */
    private final long ssrc;
    /** Upper bound on the compressed frame buffer. / 압축 프레임 버퍼 상한. */
    private final int maxFrameBytes;
    /** Last delivered timestamp, or minus one before the first picture. / 최근 전달 타임스탬프. 첫 화면 전에는 -1. */
    private long deliveredTime = -1;
    /** End sequence of the last delivered picture. / 최근 전달한 화면의 끝 순번. */
    private int deliveredEnd;

    /** Binds one authenticated RTP source and payload type. / 인증된 RTP 출처와 페이로드 유형 하나를 연결한다.
     * @param payloadType negotiated VP8 payload type / 협상 VP8 페이로드 유형
     * @param ssrc negotiated or selected synchronization source / 협상 또는 선택한 동기 출처 */
    public Vp8RtpAssembler(int payloadType, long ssrc) {
        this(payloadType, ssrc, DEFAULT_FRAME_BYTES);
    }

    /** Configures one receiver with an explicit maximum compressed frame size. / 최대 압축 프레임 크기를 명시하여 수신기를 구성한다.
     * @param payloadType negotiated VP8 payload type / 협상 VP8 페이로드 유형
     * @param ssrc synchronization source / 동기 출처
     * @param maxFrameBytes maximum compressed bytes / 최대 압축 바이트 */
    Vp8RtpAssembler(int payloadType, long ssrc, int maxFrameBytes) {
        if (payloadType < 0 || payloadType > 127 || ssrc < 0 || ssrc > TIMESTAMP_MASK || maxFrameBytes < 1) {
            throw new IllegalArgumentException("Invalid VP8 RTP receiver parameters");
        }
        this.payloadType = payloadType;
        this.ssrc = ssrc;
        this.maxFrameBytes = maxFrameBytes;
    }

    /** Offers a plaintext authenticated RTP packet in arrival order. / 도착 순서의 평문 인증 RTP 패킷을 제공한다.
     * @param packet RTP packet from the selected media route / 선택 미디어 경로의 RTP 패킷
     * @return newly completed frame or null while there is no complete picture / 새로 완성한 프레임. 완전한 화면이 없으면 null */
    public Frame offer(RtpPacket packet) {
        long timestamp = packet.getTimestamp();
        if (packet.getPayloadType() != payloadType || packet.getSsrc() != ssrc
                || (deliveredTime >= 0 && !after(timestamp, deliveredTime))) {
            return null;
        }
        Vp8RtpPayload descriptor = Vp8RtpPayload.parse(packet.getPayload());
        Long key = Long.valueOf(timestamp);
        Incomplete picture = pending.get(key);
        if (picture == null) {
            if (pending.size() == MAX_PENDING) {
                pending.remove(pending.keySet().iterator().next());
            }
            picture = new Incomplete();
            pending.put(key, picture);
        }
        if (!picture.add(packet, descriptor, maxFrameBytes)) {
            pending.remove(key);
            return null;
        }
        byte[] complete = picture.assemble();
        if (complete == null) {
            return null;
        }
        boolean discontinuous = deliveredTime < 0 || picture.start != ((deliveredEnd + 1) & 0xffff);
        deliveredTime = timestamp;
        deliveredEnd = picture.end;
        Iterator<Long> earlier = pending.keySet().iterator();
        while (earlier.hasNext()) { // 이미 표시할 시각을 지난 미완성 화면은 보관하지 않는다.
            if (!after(earlier.next().longValue(), timestamp)) {
                earlier.remove();
            }
        }
        return new Frame(complete, timestamp, picture.pictureId, discontinuous);
    }

    /** Tests relative ordering of unsigned RTP timestamps, including clock wrap. / 시계 넘김을 포함한 부호 없는 RTP 타임스탬프 상대 순서를 검사한다.
     * @param timestamp candidate time / 후보 시각
     * @param reference latest delivered time / 가장 최근 전달 시각
     * @return true if timestamp is newer in the forward half of the clock / 시계 앞쪽 절반에서 후보가 더 새로우면 true */
    private static boolean after(long timestamp, long reference) {
        long distance = (timestamp - reference) & TIMESTAMP_MASK;
        return distance > 0 && distance < 0x80000000L;
    }

    /** Counts an inclusive range of 16-bit sequences across wrap. / 16비트 순번 넘김을 포함해 양끝을 포함한 범위를 센다.
     * @param start first sequence / 첫 순번
     * @param end final sequence / 끝 순번
     * @return packet count / 패킷 수 */
    private static int packetCount(int start, int end) {
        return ((end - start) & 0xffff) + 1;
    }
}
