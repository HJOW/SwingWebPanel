package org.duckdns.hjow.swingwebpanel.net.rtc.sctp;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * SCTP common header and ordered chunks for a DTLS datagram.
 * / DTLS 데이터그램에 담는 SCTP 공통 헤더와 순서가 있는 청크.
 */
public final class SctpPacket {
    /** SCTP common header width. / SCTP 공통 헤더 크기. */
    private static final int HEADER_SIZE = 12;
    /** First byte of the checksum field. / 체크섬 필드의 첫 바이트. */
    private static final int CHECKSUM_OFFSET = 8;
    /** Fixed width preceding a chunk value. / 청크 값에 앞선 고정 헤더 크기. */
    private static final int CHUNK_HEADER_SIZE = 4;
    /** Reflected Castagnoli polynomial table. / 반사된 Castagnoli 다항식의 표. */
    private static final int[] CRC_TABLE = buildCrcTable();

    /** Sender's SCTP port. / 송신 SCTP 포트. */
    private final int sourcePort;
    /** Receiver's SCTP port. / 수신 SCTP 포트. */
    private final int destinationPort;
    /** Received unsigned verification tag. / 수신한 부호 없는 검증 태그. */
    private final long verificationTag;
    /** Chunks in their wire order. / 전송 순서대로 담은 청크. */
    private final List<Chunk> chunks;

    /** Stores parsed packet fields. / 해석한 패킷 필드를 저장한다.
     * @param sourcePort nonzero sender port / 0이 아닌 송신 포트
     * @param destinationPort nonzero receiver port / 0이 아닌 수신 포트
     * @param verificationTag unsigned verification tag / 부호 없는 검증 태그
     * @param chunks owned mutable list / 소유한 가변 목록 */
    private SctpPacket(int sourcePort, int destinationPort, long verificationTag, List<Chunk> chunks) {
        this.sourcePort = sourcePort;
        this.destinationPort = destinationPort;
        this.verificationTag = verificationTag;
        this.chunks = Collections.unmodifiableList(chunks);
    }

    /** Parses and checks an SCTP datagram. / SCTP 데이터그램을 검사하고 해석한다.
     * @param wire receive buffer / 수신 버퍼
     * @param offset first byte of the packet / 패킷 시작 위치
     * @param length number of packet bytes / 패킷 바이트 수
     * @return immutable packet with independent chunk values / 각 청크 값을 복사한 불변 패킷 */
    public static SctpPacket parse(byte[] wire, int offset, int length) {
        if (wire == null || offset < 0 || length < HEADER_SIZE + CHUNK_HEADER_SIZE
                || (length & 3) != 0 || offset > wire.length - length) {
            throw new IllegalArgumentException("Invalid SCTP packet bounds");
        }
        ByteBuffer packet = ByteBuffer.wrap(wire, offset, length);
        int sourcePort = packet.getShort() & 0xffff;
        int destinationPort = packet.getShort() & 0xffff;
        long tag = packet.getInt() & 0xffffffffL;
        if (Integer.reverseBytes(packet.getInt()) != checksum(wire, offset, length)) {
            throw new IllegalArgumentException("Invalid SCTP checksum");
        }
        List<Chunk> chunks = new ArrayList<Chunk>();
        // 길이에서 패딩을 분리하고 다음 청크까지의 경계를 확인한다.
        while (packet.hasRemaining()) {
            int type = packet.get() & 0xff;
            int flags = packet.get() & 0xff;
            int chunkLength = packet.getShort() & 0xffff;
            int size = aligned(chunkLength);
            if (chunkLength < CHUNK_HEADER_SIZE || size - CHUNK_HEADER_SIZE > packet.remaining()) {
                throw new IllegalArgumentException("Invalid SCTP chunk length");
            }
            int start = packet.position();
            chunks.add(new Chunk(type, flags, Arrays.copyOfRange(wire, start, start + chunkLength - CHUNK_HEADER_SIZE)));
            packet.position(start + size - CHUNK_HEADER_SIZE);
        }
        validatePacket(sourcePort, destinationPort, tag, chunks);
        return new SctpPacket(sourcePort, destinationPort, tag, chunks);
    }

    /** Writes an SCTP datagram with zero padding and a checksum. / 0 패딩과 체크섬을 넣어 SCTP 데이터그램을 쓴다.
     * @param sourcePort sender's SCTP port / 송신 SCTP 포트
     * @param destinationPort receiver's SCTP port / 수신 SCTP 포트
     * @param verificationTag unsigned verification tag / 부호 없는 검증 태그
     * @param chunks nonempty ordered chunk list / 순서대로 담은 비어 있지 않은 청크 목록
     * @return serialized packet / 직렬화한 패킷 */
    public static byte[] encode(int sourcePort, int destinationPort, long verificationTag, List<Chunk> chunks) {
        validatePacket(sourcePort, destinationPort, verificationTag, chunks);
        int size = HEADER_SIZE;
        // 패딩을 포함한 길이를 합산하고 Java 배열의 크기 범위를 확인한다.
        for (Chunk chunk : chunks) {
            int chunkSize = aligned(CHUNK_HEADER_SIZE + chunk.value.length);
            if (chunkSize > Integer.MAX_VALUE - size) {
                throw new IllegalArgumentException("SCTP packet too large");
            }
            size += chunkSize;
        }
        byte[] wire = new byte[size];
        ByteBuffer packet = ByteBuffer.wrap(wire);
        packet.putShort((short) sourcePort).putShort((short) destinationPort).putInt((int) verificationTag);
        packet.position(HEADER_SIZE);
        // 네트워크 순서로 각 청크를 쓰고 이미 0인 패딩을 건너뛴다.
        for (Chunk chunk : chunks) {
            int chunkLength = CHUNK_HEADER_SIZE + chunk.value.length;
            packet.put((byte) chunk.type).put((byte) chunk.flags).putShort((short) chunkLength).put(chunk.value);
            packet.position(packet.position() + aligned(chunkLength) - chunkLength);
        }
        packet.putInt(CHECKSUM_OFFSET, Integer.reverseBytes(checksum(wire, 0, wire.length)));
        return wire;
    }

    /** Checks common header constraints and exclusive chunk types. / 공통 헤더의 범위와 단독 청크 제약을 확인한다.
     * @param sourcePort sender port / 송신 포트
     * @param destinationPort receiver port / 수신 포트
     * @param tag verification tag / 검증 태그
     * @param chunks ordered chunks / 순서가 있는 청크 */
    private static void validatePacket(int sourcePort, int destinationPort, long tag, List<Chunk> chunks) {
        if (sourcePort < 1 || sourcePort > 65535 || destinationPort < 1 || destinationPort > 65535
                || tag < 0 || tag > 0xffffffffL || chunks == null || chunks.isEmpty()) {
            throw new IllegalArgumentException("Invalid SCTP header");
        }
        // INIT·INIT ACK·SHUTDOWN COMPLETE는 다른 청크와 같은 패킷에 넣을 수 없다.
        for (Chunk chunk : chunks) {
            if (chunk == null) {
                throw new IllegalArgumentException("Missing SCTP chunk");
            }
            int type = chunk.type;
            if (((type == 1 || type == 2 || type == 14) && chunks.size() != 1) || (type == 1 && tag != 0L)) {
                throw new IllegalArgumentException("Invalid SCTP initiation or chunk bundle");
            }
        }
    }

    /** Rounds a chunk length up to four octets. / 청크 길이를 4바이트 경계로 올린다.
     * @param size unpadded length / 패딩 제외 길이
     * @return padded length / 패딩 포함 길이 */
    private static int aligned(int size) {
        return (size + 3) & ~3;
    }

    /** Computes CRC32C with the checksum field treated as zero. / 체크섬 필드를 0으로 간주해 CRC32C를 계산한다.
     * @param data packet buffer / 패킷 버퍼
     * @param offset first packet byte / 첫 패킷 바이트
     * @param length packet size / 패킷 크기
     * @return reflected and complemented CRC32C / 반사·보수 처리한 CRC32C */
    private static int checksum(byte[] data, int offset, int length) {
        int remainder = -1;
        // 수신 배열을 바꾸지 않고 체크섬 구간의 4바이트를 0으로 계산한다.
        for (int i = 0; i < length; i++) {
            int value = i >= CHECKSUM_OFFSET && i < HEADER_SIZE ? 0 : data[offset + i];
            remainder = (remainder >>> 8) ^ CRC_TABLE[(remainder ^ value) & 0xff];
        }
        return ~remainder;
    }

    /** Builds the reflected CRC32C lookup table. / 반사된 CRC32C 조회 표를 만든다.
     * @return polynomial remainders for each octet / 바이트별 다항식 나머지 */
    private static int[] buildCrcTable() {
        int[] table = new int[256];
        // 초기 입력 바이트마다 Castagnoli 다항식의 나머지를 구한다.
        for (int i = 0; i < table.length; i++) {
            int remainder = i;
            // 반사 형식이므로 최하위 비트를 먼저 처리한다.
            for (int bit = 0; bit < 8; bit++) {
                remainder = (remainder >>> 1) ^ ((remainder & 1) == 0 ? 0 : 0x82f63b78);
            }
            table[i] = remainder;
        }
        return table;
    }

    /** Returns the sender's port. / 송신 포트를 반환한다.
     * @return sender port / 송신 포트 */
    public int getSourcePort() {
        return sourcePort;
    }

    /** Returns the receiver's port. / 수신 포트를 반환한다.
     * @return receiver port / 수신 포트 */
    public int getDestinationPort() {
        return destinationPort;
    }

    /** Returns the received verification tag. / 수신 검증 태그를 반환한다.
     * @return unsigned 32-bit tag / 부호 없는 32비트 태그 */
    public long getVerificationTag() {
        return verificationTag;
    }

    /** Returns the immutable, ordered chunks. / 순서가 있는 불변 청크 목록을 반환한다.
     * @return ordered unmodifiable list / 수정할 수 없는 순서 목록 */
    public List<Chunk> getChunks() {
        return chunks;
    }

    /** Type, flags and unpadded bytes of an SCTP chunk. / SCTP 청크의 유형, 플래그와 패딩을 뺀 바이트. */
    public static final class Chunk {
        /** Unsigned chunk type. / 부호 없는 청크 유형. */
        private final int type;
        /** Unsigned chunk flags. / 부호 없는 청크 플래그. */
        private final int flags;
        /** Unpadded bytes after the chunk header. / 청크 헤더 뒤의 패딩 없는 바이트. */
        private final byte[] value;

        /** Creates a chunk with an owned value. / 소유한 값을 담은 청크를 만든다.
         * @param type unsigned chunk type / 부호 없는 청크 유형
         * @param flags unsigned chunk flags / 부호 없는 청크 플래그
         * @param value owned chunk value / 소유한 청크 값 */
        private Chunk(int type, int flags, byte[] value) {
            this.type = type;
            this.flags = flags;
            this.value = value;
        }

        /** Creates a raw chunk and copies its value. / 값 바이트를 복사해 청크를 만든다.
         * @param type unsigned chunk type / 부호 없는 청크 유형
         * @param flags unsigned chunk flags / 부호 없는 청크 플래그
         * @param value unpadded chunk value / 패딩 없는 청크 값
         * @return immutable chunk / 불변 청크 */
        public static Chunk of(int type, int flags, byte[] value) {
            if (type < 0 || type > 255 || flags < 0 || flags > 255
                    || value == null || value.length > 65535 - CHUNK_HEADER_SIZE) {
                throw new IllegalArgumentException("Invalid SCTP chunk");
            }
            return new Chunk(type, flags, value.clone());
        }

        /** Returns the unsigned type. / 부호 없는 유형을 반환한다.
         * @return chunk type / 청크 유형 */
        public int getType() {
            return type;
        }

        /** Returns the unsigned flags. / 부호 없는 플래그를 반환한다.
         * @return chunk flags / 청크 플래그 */
        public int getFlags() {
            return flags;
        }

        /** Copies the unpadded payload. / 패딩 없는 페이로드를 복사한다.
         * @return independent chunk value / 청크 값 복사본 */
        public byte[] getValue() {
            return value.clone();
        }
    }
}
