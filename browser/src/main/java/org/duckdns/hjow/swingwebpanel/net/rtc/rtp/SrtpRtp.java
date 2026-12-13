package org.duckdns.hjow.swingwebpanel.net.rtc.rtp;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.Arrays;

/** Protects one SSRC and direction using the DTLS-SRTP AES-CM/HMAC-SHA1-80 profile. / DTLS-SRTP AES-CM/HMAC-SHA1-80 프로파일로 SSRC 하나와 방향 하나를 보호한다. */
public final class SrtpRtp {
    /** Maximum authenticated sequence epoch. / 인증할 수 있는 최대 순번 에포크. */
    private static final long MAX_ROLLOVER = 0xffffffffL;
    /** Longest possible UDP datagram, including its security data. / 보호 데이터를 포함한 최대 UDP 데이터그램 길이. */
    private static final int MAX_DATAGRAM = 65535;
    /** Synchronization source, which may be learned on the first authenticated packet. / 처음 인증한 패킷에서 배울 수 있는 동기 출처. */
    private long ssrc;
    /** True for outgoing packets. / 송신 패킷용이면 true. */
    private final boolean writing;
    /** Directional key material. / 방향별 키 자료. */
    private final SrtpCrypto crypto;
    /** Authenticated index state for this SSRC. / 이 SSRC의 인증 인덱스 상태. */
    private final SrtpReplayWindow window = new SrtpReplayWindow();
    /** True once the protection state has been cleared. / 보호 상태를 지웠으면 true. */
    private boolean closed;

    /** Creates a directional media protection context. / 방향별 미디어 보호 컨텍스트를 만든다.
     * @param ssrc unsigned 32-bit synchronization source or minus one for learning on receive / 부호 없는 32비트 동기 출처. 수신 시 알아내려면 -1
     * @param masterKey directional 16-byte master key / 방향별 16바이트 마스터 키
     * @param masterSalt directional 14-byte master salt / 방향별 14바이트 마스터 솔트
     * @param writing true for RTP protection, false for reception / RTP 보호 송신이면 true, 수신이면 false
     * @throws IOException if session keys cannot be derived / 세션 키를 파생할 수 없을 때 */
    public SrtpRtp(long ssrc, byte[] masterKey, byte[] masterSalt, boolean writing) throws IOException {
        if (ssrc < (writing ? 0 : -1) || ssrc > 0xffffffffL) {
            throw new IllegalArgumentException("Invalid SRTP synchronization source");
        }
        this.ssrc = ssrc;
        this.writing = writing;
        this.crypto = new SrtpCrypto(masterKey, masterSalt, 0);
    }

    /** Protects the next outgoing RTP packet while preserving its header. / 다음 송신 RTP 패킷의 헤더를 보존하며 보호한다.
     * @param plaintext complete RTP datagram / 완전한 RTP 데이터그램
     * @return protected datagram with a ten-byte tag / 10바이트 태그를 포함한 보호 데이터그램
     * @throws IOException if the index is reused or encryption fails / 인덱스를 재사용하거나 암호화가 실패할 때 */
    public synchronized byte[] protect(byte[] plaintext) throws IOException {
        requireDirection(true);
        int length = checkedLength(plaintext, true);
        RtpPacket media = RtpPacket.parse(plaintext, 0, length);
        requireSsrc(media.getSsrc());
        long index = packetIndex(media.getSequence());
        if (index <= window.highest()) { // 같은 AES-CM 인덱스로 새 평문을 보호하지 않는다.
            throw new IOException("SRTP outgoing packet index did not advance");
        }
        int header = RtpPacket.headerLength(plaintext, 0, length);
        byte[] wire = Arrays.copyOf(plaintext, length + SrtpCrypto.TAG_BYTES);
        crypto.crypt(ssrc, index, wire, header, length - header);
        byte[] tag = crypto.tag(wire, length, index >>> 16);
        System.arraycopy(tag, 0, wire, length, tag.length);
        window.record(index);
        return wire;
    }

    /** Authenticates, decrypts and parses an incoming RTP packet. / 수신 RTP 패킷을 인증하고 복호한 뒤 해석한다.
     * @param wire complete SRTP datagram / 완전한 SRTP 데이터그램
     * @return authenticated RTP header and unpadded payload / 인증한 RTP 헤더와 패딩 없는 페이로드
     * @throws IOException if authentication, decryption or replay checks fail / 인증, 복호 또는 재생 검사가 실패할 때 */
    public synchronized RtpPacket unprotect(byte[] wire) throws IOException {
        requireDirection(false);
        int length = checkedLength(wire, false);
        int header = RtpPacket.headerLength(wire, 0, length);
        ByteBuffer fields = ByteBuffer.wrap(wire);
        long source = fields.getInt(8) & 0xffffffffL;
        requireSsrc(source);
        long index = packetIndex(fields.getShort(2) & 0xffff);
        if (!window.accepts(index)) {
            throw new IOException("SRTP replayed or expired packet");
        }
        byte[] tag = Arrays.copyOfRange(wire, length, wire.length);
        if (!MessageDigest.isEqual(crypto.tag(wire, length, index >>> 16), tag)) {
            throw new IOException("SRTP authentication failed");
        }
        byte[] plaintext = Arrays.copyOf(wire, length);
        crypto.crypt(source, index, plaintext, header, length - header);
        RtpPacket packet = RtpPacket.parse(plaintext, 0, length);
        ssrc = source; // 인증과 RTP 파싱을 마친 출처만 수신 문맥에 연결한다.
        window.record(index);
        return packet;
    }

    /** Returns the configured or authenticated source. / 설정하거나 인증한 출처를 반환한다.
     * @return bound source or minus one while unknown / 연결 출처. 알 수 없으면 -1 */
    public synchronized long getSource() {
        return ssrc;
    }

    /** Makes the context unusable and clears its owned key arrays. / 컨텍스트 사용을 끝내고 소유한 키 배열을 지운다. */
    public synchronized void close() {
        closed = true;
        crypto.clear();
    }

    /** Checks packet size before interpreting or allocating fields. / 필드를 읽거나 할당하기 전 패킷 길이를 확인한다.
     * @param data packet bytes / 패킷 바이트
     * @param outgoing whether the tag remains to be appended / 태그를 아직 덧붙여야 하는지
     * @return length without authentication tag / 인증 태그를 제외한 길이 */
    private static int checkedLength(byte[] data, boolean outgoing) {
        if (data == null || data.length > MAX_DATAGRAM - (outgoing ? SrtpCrypto.TAG_BYTES : 0)
                || data.length < 12 + (outgoing ? 0 : SrtpCrypto.TAG_BYTES)) {
            throw new IllegalArgumentException("Invalid SRTP packet size");
        }
        return outgoing ? data.length : data.length - SrtpCrypto.TAG_BYTES;
    }

    /** Estimates the 48-bit packet index using the closest sequence epoch. / 가장 가까운 순번 에포크에서 48비트 패킷 인덱스를 추정한다.
     * @param sequence unsigned RTP sequence / 부호 없는 RTP 순번
     * @return combined rollover counter and sequence / 순번 넘김 횟수와 순번을 합친 값
     * @throws IOException if the index is outside the key's rollover range / 인덱스가 이 키의 순번 넘김 범위를 벗어날 때 */
    private long packetIndex(int sequence) throws IOException {
        long highest = window.highest();
        if (highest < 0) {
            return sequence;
        }
        int difference = sequence - ((int) highest & 0xffff);
        long rollover = highest >>> 16;
        // 순번 거리의 절반을 기준으로 이전 또는 다음 16비트 구간을 선택한다.
        if (difference > 32768) {
            rollover--;
        } else if (difference < -32768) {
            rollover++;
        }
        if (rollover < 0 || rollover > MAX_ROLLOVER) {
            throw new IOException("Invalid SRTP rollover counter");
        }
        return (rollover << 16) | sequence;
    }

    /** Confirms that a method matches this open context's direction. / 열린 컨텍스트와 메서드의 방향이 같은지 확인한다.
     * @param outgoing true for protection / 보호 송신이면 true */
    private void requireDirection(boolean outgoing) {
        if (closed || writing != outgoing) {
            throw new IllegalStateException("SRTP context is closed or has a different direction");
        }
    }

    /** Checks the synchronization source against this context. / 동기 출처와 이 컨텍스트를 대조한다.
     * @param source packet synchronization source / 패킷 동기 출처
     * @throws IOException if the packet belongs to a different source / 패킷이 다른 출처에 속할 때 */
    private void requireSsrc(long source) throws IOException {
        if (ssrc >= 0 && source != ssrc) {
            throw new IOException("SRTP synchronization source mismatch");
        }
    }
}
