package org.duckdns.hjow.swingwebpanel.net.rtc.rtp;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies SRTCP encryption, authenticity and VP8 picture loss feedback. / SRTCP 암호화·인증과 VP8 화면 손실 피드백을 검증한다. */
public final class SrtpRtcpTest {
    /** RFC 3711 appendix B.3 master key. / RFC 3711 부록 B.3의 마스터 키. */
    private static final byte[] KEY = hex("e1f97a0d3e018be0d64fa32c06de4139");
    /** RFC 3711 appendix B.3 master salt. / RFC 3711 부록 B.3의 마스터 솔트. */
    private static final byte[] SALT = hex("0ec675ad498afeebb6960b3aabe6");
    /** Feedback sender SSRC. / 피드백 송신자 SSRC. */
    private static final long SENDER = 0x01020304L;
    /** Lost picture's media stream SSRC. / 화면을 잃은 미디어 스트림의 SSRC. */
    private static final long MEDIA = 0x81234567L;

    /** Creates the suite. / 시험 모음을 만든다. */
    public SrtpRtcpTest() {
    }

    /** Compares encrypted reduced-size and compound control packets with independent reference bytes. / 암호화한 축소 크기와 복합 제어 패킷을 독립 참조 바이트와 비교한다.
     * @throws IOException if valid protection fails / 유효한 보호에 실패할 때 */
    public void testControlWireVectors() throws IOException {
        SrtpRtcp writer = new SrtpRtcp(SENDER, KEY, SALT, true);
        SrtpRtcp reader = new SrtpRtcp(SENDER, KEY, SALT, false);
        byte[] pli = new RtcpPictureLoss(SENDER, MEDIA).encode();
        Check.isTrue(Arrays.equals(hex("81ce00020102030481234567"), pli), "RFC 4585 twelve-byte PLI");
        byte[] compound = hex("80c900010102030481ca0002010203040101610081ce00020102030481234567");
        byte[] first = writer.protect(pli);
        byte[] second = writer.protect(compound);
        Check.isTrue(Arrays.equals(hex("81ce0002010203049952698c80000000b38c254ca0650cefab27"), first),
                "independent first SRTCP vector");
        Check.isTrue(Arrays.equals(hex("80c9000101020304c36c25e6a5742691c230aa9266af05d63c5283d1a30b3ec580000001368a369d606100c58ea4"),
                second), "independent compound SRTCP vector");
        Check.isTrue(Arrays.equals(compound, reader.unprotect(second)), "compound data authentication and decryption");
        Check.isTrue(Arrays.equals(pli, reader.unprotect(first)), "late SRTCP index");
        List<RtcpPictureLoss> indications = RtcpPictureLoss.parse(compound);
        Check.equal(1, indications.size(), "only one PLI within the compound packet");
        Check.equal(Long.valueOf(MEDIA), Long.valueOf(indications.get(0).getSource()), "unsigned media SSRC");
        reject(reader, first);
    }

    /** Authenticates an unencrypted SRTCP control packet and protects against index, SSRC and tag changes. / 암호화하지 않은 SRTCP 제어 패킷을 인증하고 인덱스·SSRC·태그 변조를 거부한다.
     * @throws IOException if valid control reception fails / 유효한 제어 패킷 수신에 실패할 때 */
    public void testAuthenticatedClearControl() throws IOException {
        byte[] wire = hex("81ce00020102030481234567000000028d14743e60db247fedde");
        SrtpRtcp reader = new SrtpRtcp(SENDER, KEY, SALT, false);
        int[] changed = { 6, 9, 12, 13, 25 };
        // SSRC, 페이로드, E 플래그, 인덱스와 태그를 각각 위조해 상태가 유지되는지 확인한다.
        for (int i = 0; i < changed.length; i++) {
            byte[] forged = wire.clone();
            forged[changed[i]] ^= (byte) 0x80;
            reject(reader, forged);
        }
        Check.isTrue(Arrays.equals(hex("81ce00020102030481234567"), reader.unprotect(wire)), "E bit clear, authentic PLI");
        reject(reader, wire);
    }

    /** Authenticates two separate RTCP source indexes on one bundled association. / 번들 연관 하나에서 두 독립 RTCP 출처의 인덱스를 인증한다.
     * @throws IOException if valid control reception fails / 유효한 제어 패킷 수신에 실패할 때 */
    public void testBundledControlReplayIsPerSource() throws IOException {
        SrtpRtcp first = new SrtpRtcp(SENDER, KEY, SALT, true);
        SrtpRtcp second = new SrtpRtcp(SENDER + 1, KEY, SALT, true);
        SrtpRtcp reader = new SrtpRtcp(-1, KEY, SALT, false, true);
        try {
            byte[] a = new RtcpPictureLoss(SENDER, MEDIA).encode();
            byte[] b = new RtcpPictureLoss(SENDER + 1, MEDIA).encode();
            byte[] packetA = first.protect(a);
            byte[] packetB = second.protect(b);
            byte[] forged = packetB.clone();
            forged[8] ^= 1;
            reject(reader, forged);
            Check.isTrue(Arrays.equals(a, reader.unprotect(packetA)), "first source starts with its own index zero");
            Check.isTrue(Arrays.equals(b, reader.unprotect(packetB)), "second source can also start with index zero");
            reject(reader, packetA);
            reject(reader, packetB);
        } finally {
            reader.close();
            first.close();
            second.close();
        }
    }

    /** Detects a missing VP8 reference and exchanges an authenticated PLI. / VP8 참조 손실을 감지하고 인증한 PLI를 교환한다.
     * @throws IOException if protection or authentication fails / 보호 또는 인증에 실패할 때 */
    public void testPictureLossAfterMissingRtpPacket() throws IOException {
        Vp8RtpAssembler receiver = new Vp8RtpAssembler(96, MEDIA);
        Check.isTrue(receiver.offer(media(0, 0, 0)).isKeyFrame(), "initial key frame establishes references");
        Vp8RtpAssembler.Frame inter = receiver.offer(media(2, 2, 1));
        Check.isTrue(inter.isDiscontinuous() && !inter.isKeyFrame(), "missing reference before inter frame");
        SrtpRtcp feedbackSender = new SrtpRtcp(SENDER, KEY, SALT, true);
        SrtpRtcp feedbackReceiver = new SrtpRtcp(SENDER, KEY, SALT, false);
        byte[] wire = feedbackSender.protect(new RtcpPictureLoss(SENDER, MEDIA).encode());
        byte[] forged = wire.clone();
        forged[8] ^= 1;
        reject(feedbackReceiver, forged);
        RtcpPictureLoss indication = RtcpPictureLoss.parse(feedbackReceiver.unprotect(wire)).get(0);
        Check.equal(Long.valueOf(SENDER), Long.valueOf(indication.getSender()), "feedback from the receiving peer");
        Check.equal(Long.valueOf(MEDIA), Long.valueOf(indication.getSource()), "key frame requested from the affected source");
        Check.isTrue(receiver.offer(media(3, 3, 0)).isKeyFrame(), "replacement key frame available to the decoder");
    }

    /** Rejects bad common framing and unexpected PLI feedback control information. / 잘못된 공통 프레이밍과 예상하지 않은 PLI 피드백 정보를 거부한다. */
    public void testBadFeedbackLengthAndPadding() {
        badControl(hex("81ce000201020304812345"));
        badControl(hex("81ce0003010203048123456700000000"));
        badControl(hex("a1ce0003010203048123456700000000"));
        badControl(hex("71ce00020102030481234567"));
    }

    /** Checks that the PLI parser rejects malformed control. / PLI 파서가 잘못된 제어를 거부하는지 확인한다.
     * @param wire malformed control bytes / 잘못된 제어 바이트 */
    private static void badControl(byte[] wire) {
        try {
            RtcpPictureLoss.parse(wire);
            throw new AssertionError("invalid RTCP accepted");
        } catch (IllegalArgumentException expected) {
            Check.isTrue(expected.getMessage().indexOf("RTCP") >= 0, "control parser error");
        }
    }

    /** Checks that a packet does not pass SRTCP authentication or replay validation. / 패킷이 SRTCP 인증이나 재생 검사를 통과하지 못하는지 확인한다.
     * @param receiver receiving context / 수신 컨텍스트
     * @param wire protected bytes / 보호 바이트 */
    private static void reject(SrtpRtcp receiver, byte[] wire) {
        try {
            receiver.unprotect(wire);
            throw new AssertionError("invalid SRTCP accepted");
        } catch (IOException expected) {
            Check.isTrue(expected.getMessage().indexOf("SRTCP") >= 0, "authentication or replay error");
        }
    }

    /** Creates a complete synthetic VP8 RTP picture. / 합성한 완전 VP8 RTP 화면을 만든다.
     * @param sequence RTP sequence / RTP 순번
     * @param timestamp RTP timestamp / RTP 타임스탬프
     * @param tag VP8 frame tag byte / VP8 프레임 태그 바이트
     * @return parsed RTP media / 해석한 RTP 미디어 */
    private static RtpPacket media(int sequence, int timestamp, int tag) {
        byte[] wire = ByteBuffer.allocate(16).put((byte) 0x80).put((byte) 0xe0).putShort((short) sequence)
                .putInt(timestamp).putInt((int) MEDIA).put((byte) 0x10).put((byte) tag).putShort((short) 0).array();
        return RtpPacket.parse(wire, 0, wire.length);
    }

    /** Decodes packed hexadecimal test bytes. / 붙여 쓴 16진수 시험 바이트를 변환한다.
     * @param value hexadecimal bytes / 16진수 바이트
     * @return decoded value / 변환한 값 */
    private static byte[] hex(String value) {
        byte[] data = new byte[value.length() / 2];
        // 연속한 16진수 문자 두 개씩 한 바이트로 읽는다.
        for (int i = 0; i < data.length; i++) {
            data[i] = (byte) Integer.parseInt(value.substring(2 * i, 2 * i + 2), 16);
        }
        return data;
    }
}
