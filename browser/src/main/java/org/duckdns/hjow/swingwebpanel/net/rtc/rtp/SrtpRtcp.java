package org.duckdns.hjow.swingwebpanel.net.rtc.rtp;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Protects directional RTCP with separate keys and its explicit SRTCP sequence index. / 별도 키와 명시적 SRTCP 순번 인덱스로 방향별 RTCP를 보호한다. */
public final class SrtpRtcp {
    /** Number of bytes in the E flag and 31-bit index. / E 플래그와 31비트 인덱스의 바이트 수. */
    private static final int INDEX_BYTES = 4;
    /** SRTCP tag and index trailer length. / SRTCP 태그와 인덱스 트레일러 길이. */
    private static final int TRAILER_BYTES = INDEX_BYTES + SrtpCrypto.TAG_BYTES;
    /** SRTCP first-session key index ceiling. / SRTCP 첫 세션 키의 인덱스 상한. */
    private static final long MAX_INDEX = 0x7fffffffL;
    /** Longest UDP datagram the protection context accepts. / 보호 컨텍스트가 허용하는 최대 UDP 데이터그램 크기. */
    private static final int MAX_DATAGRAM = 65535;
    /** Maximum separately authenticated senders sharing one control association. / 하나의 제어 연관을 공유할 수 있는 인증 송신자의 최대 수. */
    private static final int MAX_SOURCES = 32;
    /** First sender SSRC, which may be learned after authentication. / 인증 뒤 알아낼 수 있는 첫 송신자 SSRC. */
    private long source;
    /** True for outgoing feedback and report packets. / 송신 피드백과 보고서 패킷용이면 true. */
    private final boolean writing;
    /** Control-specific encryption and authentication keys. / 제어 패킷 전용 암호화와 인증 키. */
    private final SrtpCrypto crypto;
    /** Tracks only authenticated control indexes. / 인증을 마친 제어 인덱스만 추적한다. */
    private final SrtpReplayWindow window = new SrtpReplayWindow();
    /** Separate replay windows for bundled remote control sources. / 번들 원격 제어 출처별 독립 재생 방지 창. */
    private final Map<Long, SrtpReplayWindow> sources;
    /** True after instance key material has been cleared. / 인스턴스 키 자료를 삭제한 뒤 true. */
    private boolean closed;

    /** Creates the AES-CM/HMAC-SHA1-80 context for an RTCP source. / RTCP 출처의 AES-CM/HMAC-SHA1-80 컨텍스트를 만든다.
     * @param source sender SSRC or minus one for learning on receive / 송신자 SSRC. 수신 시 알아내려면 -1
     * @param key directional 16-byte master key / 방향별 16바이트 마스터 키
     * @param salt directional 14-byte master salt / 방향별 14바이트 마스터 솔트
     * @param writing true for outgoing feedback / 송신 피드백에 쓰면 true
     * @throws IOException if the key derivation fails / 키 파생에 실패할 때 */
    public SrtpRtcp(long source, byte[] key, byte[] salt, boolean writing) throws IOException {
        this(source, key, salt, writing, false);
    }

    /** Creates a control context with optional bundled reception. / 선택적 번들 수신을 사용하는 제어 문맥을 만든다.
     * @param source sender SSRC or minus one for unbound reception / 송신자 SSRC. 수신할 때 정하지 않으면 -1
     * @param key directional 16-byte master key / 방향별 16바이트 마스터 키
     * @param salt directional 14-byte master salt / 방향별 14바이트 마스터 솔트
     * @param writing true for outgoing feedback / 송신 피드백에 쓰면 true
     * @param bundled true for independent authenticated remote sources / 독립 인증 원격 출처를 사용할 때 true
     * @throws IOException if the key derivation fails / 키 파생에 실패할 때 */
    public SrtpRtcp(long source, byte[] key, byte[] salt, boolean writing, boolean bundled) throws IOException {
        if (source < (writing ? 0 : -1) || source > 0xffffffffL) {
            throw new IllegalArgumentException("Invalid SRTCP source");
        }
        if (bundled && (writing || source != -1)) {
            throw new IllegalArgumentException("Bundled SRTCP uses unbound reception");
        }
        this.source = source;
        this.writing = writing;
        sources = bundled ? new HashMap<Long, SrtpReplayWindow>() : null;
        this.crypto = new SrtpCrypto(key, salt, 3);
    }

    /** Encrypts and authenticates the next control packet. / 다음 제어 패킷을 암호화하고 인증한다.
     * @param plaintext compound or negotiated reduced-size RTCP datagram / 복합 또는 협상한 축소 크기 RTCP 데이터그램
     * @return encrypted SRTCP datagram / 암호화한 SRTCP 데이터그램
     * @throws IOException if the key's index is exhausted or protection fails / 키 인덱스를 모두 사용했거나 보호에 실패할 때 */
    public synchronized byte[] protect(byte[] plaintext) throws IOException {
        requireDirection(true);
        int length = checkedLength(plaintext, true);
        requireSource(RtcpPacket.validate(plaintext));
        long index = window.highest() + 1;
        if (index > MAX_INDEX) { // 같은 키로 보호하는 인덱스의 재사용을 막는다.
            throw new IOException("SRTCP index exhausted");
        }
        byte[] wire = Arrays.copyOf(plaintext, length + TRAILER_BYTES);
        crypto.crypt(source, index, wire, RtcpPacket.CLEAR_BYTES, length - RtcpPacket.CLEAR_BYTES);
        ByteBuffer.wrap(wire).putInt(length, (int) (0x80000000L | index));
        byte[] tag = crypto.tag(wire, length + INDEX_BYTES, -1);
        System.arraycopy(tag, 0, wire, length + INDEX_BYTES, tag.length);
        window.record(index);
        return wire;
    }

    /** Authenticates and decodes one compound or reduced-size control packet. / 복합 또는 축소 크기 제어 패킷 하나를 인증하고 복호한다.
     * @param wire SRTCP authenticated datagram bytes / SRTCP 인증 데이터그램 바이트
     * @return clear RTCP datagram / 평문 RTCP 데이터그램
     * @throws IOException if the authentication or replay checks fail / 인증 또는 재생 검사에 실패할 때 */
    public synchronized byte[] unprotect(byte[] wire) throws IOException {
        requireDirection(false);
        int length = checkedLength(wire, false);
        long sender = RtcpPacket.sender(wire, length);
        requireSource(sender);
        int trailer = ByteBuffer.wrap(wire).getInt(length);
        long index = trailer & MAX_INDEX;
        Long senderKey = sources == null ? null : Long.valueOf(sender);
        SrtpReplayWindow replay = sources == null ? window : sources.get(senderKey);
        if (replay != null && !replay.accepts(index)) {
            throw new IOException("SRTCP replayed or expired packet");
        }
        if (replay == null && sources.size() == MAX_SOURCES) {
            throw new IOException("Too many bundled SRTCP sources");
        }
        byte[] tag = Arrays.copyOfRange(wire, length + INDEX_BYTES, wire.length);
        if (!MessageDigest.isEqual(crypto.tag(wire, length + INDEX_BYTES, -1), tag)) {
            throw new IOException("SRTCP authentication failed");
        }
        byte[] plaintext = Arrays.copyOf(wire, length);
        if (trailer < 0) { // E 플래그가 있는 제어 패킷의 첫 SSRC 뒤부터 복호화한다.
            crypto.crypt(sender, index, plaintext, RtcpPacket.CLEAR_BYTES, length - RtcpPacket.CLEAR_BYTES);
        }
        RtcpPacket.validate(plaintext);
        // 인증과 프레이밍 검사 뒤에만 새 출처를 저장한다.
        if (sources == null) {
            source = sender;
        } else if (replay == null) {
            replay = new SrtpReplayWindow();
            sources.put(senderKey, replay);
        }
        replay.record(index);
        return plaintext;
    }

    /** Clears the owned control key arrays and disables this context. / 소유한 제어 키 배열을 지우고 컨텍스트를 비활성화한다. */
    public synchronized void close() {
        closed = true;
        crypto.clear();
        if (sources != null) {
            sources.clear();
        }
    }

    /** Checks packet size and determines the end of RTCP data. / 패킷 크기를 검사하고 RTCP 데이터의 끝을 구한다.
     * @param data datagram bytes / 데이터그램 바이트
     * @param outgoing true before protection / 보호를 추가하기 전이면 true
     * @return length without the trailer / 트레일러를 제외한 길이 */
    private static int checkedLength(byte[] data, boolean outgoing) {
        if (data == null || data.length > MAX_DATAGRAM - (outgoing ? TRAILER_BYTES : 0)
                || data.length < RtcpPacket.CLEAR_BYTES + (outgoing ? 0 : TRAILER_BYTES)) {
            throw new IllegalArgumentException("Invalid SRTCP packet size");
        }
        return outgoing ? data.length : data.length - TRAILER_BYTES;
    }

    /** Checks context lifetime and direction. / 컨텍스트의 수명과 방향을 검사한다.
     * @param outgoing true for an outgoing packet / 송신 패킷이면 true */
    private void requireDirection(boolean outgoing) {
        if (closed || outgoing != writing) {
            throw new IllegalStateException("SRTCP context is closed or has a different direction");
        }
    }

    /** Checks the SSRC against the bound control source. / SSRC를 연결된 제어 출처와 대조한다.
     * @param sender SSRC of the first RTCP entry / 첫 RTCP 항목의 SSRC
     * @throws IOException if the control packet is from another source / 제어 패킷이 다른 출처에서 왔을 때 */
    private void requireSource(long sender) throws IOException {
        if (source >= 0 && sender != source) {
            throw new IOException("SRTCP sender mismatch");
        }
    }
}
