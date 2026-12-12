package org.duckdns.hjow.swingwebpanel.net.rtc.rtp;

import java.io.IOException;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests the standard AES-CM profile and authenticated RTP rollover. / 표준 AES-CM 프로파일과 인증한 RTP 순번 넘김을 시험한다. */
public final class SrtpRtpTest {
    /** RFC 3711 appendix B.3 master key. / RFC 3711 부록 B.3의 마스터 키. */
    private static final byte[] KEY = hex("e1f97a0d3e018be0d64fa32c06de4139");
    /** RFC 3711 appendix B.3 master salt. / RFC 3711 부록 B.3의 마스터 솔트. */
    private static final byte[] SALT = hex("0ec675ad498afeebb6960b3aabe6");
    /** Test source with an unsigned high bit. / 부호 없는 최상위 비트가 설정된 시험 출처. */
    private static final long SOURCE = 0x81234567L;

    /** Creates the suite. / 시험 모음을 만든다. */
    public SrtpRtpTest() {
    }

    /** Checks RFC 3711's AES-CM, authentication and salt derivation. / RFC 3711의 AES-CM·인증·솔트 키 파생을 확인한다.
     * @throws IOException if the cipher cannot run / 암호를 실행할 수 없을 때 */
    public void testRfc3711Keys() throws IOException {
        Check.isTrue(Arrays.equals(hex("c61e7a93744f39ee10734afe3ff7a087"), SrtpCrypto.derive(KEY, SALT, 0, 16)),
                "RFC encryption key");
        Check.isTrue(Arrays.equals(hex("cebe321f6ff7716b6fd4ab49af256a156d38baa4"),
                SrtpCrypto.derive(KEY, SALT, 1, 20)), "RFC authentication key");
        Check.isTrue(Arrays.equals(hex("30cbbc08863d8c85d49db34a9ae1"), SrtpCrypto.derive(KEY, SALT, 2, 14)),
                "RFC salt");
    }

    /** Compares both sides of a rollover with OpenSSL AES-CTR and Python HMAC reference bytes. / 순번 넘김 전후를 OpenSSL AES-CTR 및 Python HMAC 참조 값과 비교한다.
     * @throws IOException if the protection context fails / 보호 컨텍스트가 실패할 때 */
    public void testWireVectorsAndReordering() throws IOException {
        SrtpRtp writer = new SrtpRtp(SOURCE, KEY, SALT, true);
        SrtpRtp reader = new SrtpRtp(SOURCE, KEY, SALT, false);
        byte[] previous = writer.protect(rtp(65534));
        byte[] last = writer.protect(rtp(65535));
        byte[] first = writer.protect(rtp(0));
        Check.isTrue(Arrays.equals(hex("b1e0fffffedcba988123456701020304bede0001112233449a84f540d17609475cfab5d75541efaf08"),
                last), "independent ROC zero datagram");
        Check.isTrue(Arrays.equals(hex("b1e00000fedcba988123456701020304bede0001112233440697f09d452e6dae99cc830937c041b643"),
                first), "independent ROC one datagram");
        Check.equal(65534, reader.unprotect(previous).getSequence(), "initial preceding packet");
        Check.equal(0, reader.unprotect(first).getSequence(), "first packet after rollover");
        RtpPacket old = reader.unprotect(last);
        Check.equal(65535, old.getSequence(), "valid late packet from previous epoch");
        Check.isTrue(Arrays.equals(hex("100506"), old.getPayload()), "decrypted unpadded payload");
        reject(reader, last);
        try {
            writer.protect(rtp(0));
            throw new AssertionError("reused outgoing AES-CM index");
        } catch (IOException expected) {
            Check.isTrue(expected.getMessage().indexOf("index") >= 0, "reject outgoing index reuse");
        }
    }

    /** Rejects forged payloads and headers without advancing the authenticated window. / 위조 페이로드와 헤더를 거부하고 인증 창을 진행시키지 않는다.
     * @throws IOException if valid packet protection fails / 유효한 패킷 보호가 실패할 때 */
    public void testTamperingAndWindowBoundary() throws IOException {
        SrtpRtp writer = new SrtpRtp(SOURCE, KEY, SALT, true);
        SrtpRtp reader = new SrtpRtp(SOURCE, KEY, SALT, false);
        byte[] oldest = writer.protect(rtp(0));
        byte[] windowEdge = writer.protect(rtp(1));
        byte[] newest = writer.protect(rtp(64));
        int[] changed = { 4, 22, 24, newest.length - 1 };
        // 타임스탬프, 확장 헤더, 암호문과 태그의 변조를 차례대로 검사한다.
        for (int i = 0; i < changed.length; i++) {
            byte[] forged = newest.clone();
            forged[changed[i]] ^= 1;
            reject(reader, forged);
        }
        SrtpRtp untouched = new SrtpRtp(-1, KEY, SALT, false);
        reject(untouched, tamperSource(newest));
        Check.equal(0, untouched.unprotect(oldest).getSequence(), "a forged source could not bind the receiver");
        SrtpRtp alternate = new SrtpRtp(SOURCE ^ 1, KEY, SALT, true);
        reject(untouched, alternate.protect(tamperSource(rtp(1))));
        Check.equal(0, reader.unprotect(oldest).getSequence(), "unauthenticated sequence does not age the window");
        Check.equal(64, reader.unprotect(newest).getSequence(), "valid packet after forged candidates");
        Check.equal(1, reader.unprotect(windowEdge).getSequence(), "oldest in-window index");
        reject(reader, windowEdge);
        SrtpRtp late = new SrtpRtp(SOURCE, KEY, SALT, false);
        late.unprotect(newest);
        reject(late, oldest);
    }

    /** Supports a header-only RTP packet and rejects use after closing. / 헤더만 있는 RTP 패킷을 지원하고 종료 후 사용을 거부한다.
     * @throws IOException if valid packet protection fails / 유효한 패킷 보호가 실패할 때 */
    public void testEmptyAndClose() throws IOException {
        SrtpRtp writer = new SrtpRtp(SOURCE, KEY, SALT, true);
        SrtpRtp reader = new SrtpRtp(SOURCE, KEY, SALT, false);
        byte[] empty = hex("80600000fedcba9881234567");
        byte[] wire = writer.protect(empty);
        Check.equal(0, reader.unprotect(wire).getPayload().length, "zero media bytes");
        reader.close();
        try {
            reader.unprotect(wire);
            throw new AssertionError("used a closed context");
        } catch (IllegalStateException expected) {
            Check.isTrue(expected.getMessage().indexOf("closed") >= 0, "closed SRTP context");
        }
    }

    /** Changes the clear source identifier of an authenticated packet. / 인증한 패킷의 평문 출처 식별자를 바꾼다.
     * @param packet protected packet / 보호 패킷
     * @return altered packet / 변경한 패킷 */
    private static byte[] tamperSource(byte[] packet) {
        byte[] copy = packet.clone();
        copy[11] ^= 1;
        return copy;
    }

    /** Requires a secure receive to decline the given bytes. / 보호 수신이 해당 바이트를 거부하는지 확인한다.
     * @param reader receive context / 수신 컨텍스트
     * @param wire protected datagram / 보호 데이터그램 */
    private static void reject(SrtpRtp reader, byte[] wire) {
        try {
            reader.unprotect(wire);
            throw new AssertionError("invalid SRTP packet accepted");
        } catch (IOException expected) {
            Check.isTrue(expected.getMessage().indexOf("SRTP") >= 0, "secure RTP rejection");
        }
    }

    /** Creates a padded RTP packet with a CSRC and header extension. / CSRC와 헤더 확장, 패딩이 있는 RTP 패킷을 만든다.
     * @param sequence RTP sequence / RTP 순번
     * @return complete RTP packet / 완전한 RTP 패킷 */
    private static byte[] rtp(int sequence) {
        byte[] packet = hex("b1e00000fedcba988123456701020304bede00011122334410050600000004");
        packet[2] = (byte) (sequence >>> 8);
        packet[3] = (byte) sequence;
        return packet;
    }

    /** Reads packed hexadecimal test bytes. / 붙여 쓴 16진수 시험 바이트를 읽는다.
     * @param value hexadecimal bytes / 16진수 바이트
     * @return decoded bytes / 변환한 바이트 */
    private static byte[] hex(String value) {
        byte[] bytes = new byte[value.length() / 2];
        // 연속한 16진수 문자 두 개씩 한 바이트로 변환한다.
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) Integer.parseInt(value.substring(2 * i, 2 * i + 2), 16);
        }
        return bytes;
    }
}
