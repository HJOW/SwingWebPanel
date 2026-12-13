package org.duckdns.hjow.swingwebpanel.net.rtc.rtp;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies the PCM transformations and RTP wire representation. / PCM 변환과 RTP 바이트 표현을 검증한다. */
public final class G711PayloadTest {
    /** Creates the G.711 test suite. / G.711 시험 모음을 만든다. */
    public G711PayloadTest() {
    }

    /** Matches independent FFmpeg outputs on signs, boundaries and saturation. / 부호, 경계, 포화 구간을 독립 FFmpeg 출력과 대조한다. */
    public void testIndependentCompressionVectors() {
        short[] pcm = { -32768, -32124, -30000, -16384, -4096, -1024, -97, -32, -16, -8, -1, 0, 1, 8, 16, 32, 97, 1024,
                4096, 16384, 30000, 32124, 32767 };
        Check.equal("0000020f2f4d727b7d7e7efffffefdfbf3cdaf8f828080", hex(G711Payload.PCMU.encode(pcm, 0, pcm.length)),
                "FFmpeg mu-law sample encoding");
        short[] alaw = { -32768, -32256, -30208, -16896, -4224, -1056, -104, -40, -24, -8, -1, 0, 1, 8, 24, 40,
                104, 1056, 4224, 16896, 30208, 32256, 32767 };
        Check.equal("2a2a282505655357545555d5d5d5d4d7d3e585a5a8aaaa", hex(G711Payload.PCMA.encode(alaw, 0, alaw.length)),
                "FFmpeg A-law sample encoding");
        for (int code = 0; code < 256; code++) { // A-law 복원된 각 양자화 중심이 같은 옥텟으로 돌아오는지 확인한다.
            byte[] wire = { (byte) code };
            Check.equal(code, G711Payload.PCMA.encode(G711Payload.PCMA.decode(wire), 0, 1)[0] & 255, "A-law center " + code);
        }
    }

    /** Checks a sliced PCM payload and unsigned RTP header fields. / 자른 PCM 페이로드와 부호 없는 RTP 헤더 필드를 확인한다. */
    public void testAudioPacketWrapAndExpandedValues() {
        short[] audio = { 0, -32124, -8, 0, 32124, 0 };
        byte[] payload = G711Payload.PCMU.encode(audio, 1, 4);
        byte[] packet = RtpPacket.encode(0, true, 65535, 0xfffffff0L, 0xfedcba98L, payload);
        Check.equal("8080fffffffffff0fedcba98007eff80", hex(packet), "basic RTP header and packed audio");
        RtpPacket read = RtpPacket.parse(packet, 0, packet.length);
        Check.isTrue(read.hasMarker() && read.getSequence() == 65535 && read.getTimestamp() == 0xfffffff0L
                && read.getSsrc() == 0xfedcba98L && read.getPayloadType() == G711Payload.PCMU.getStaticNumber(),
                "unsigned fields and talkspurt marker");
        short[] decoded = G711Payload.PCMU.decode(read.getPayload());
        Check.equal(-32124, decoded[0], "negative clipped sample");
        Check.equal(-8, decoded[1], "near-zero negative sample");
        Check.equal(0, decoded[2], "digital silence");
        Check.equal(32124, decoded[3], "positive clipped sample");
        Check.equal(8, G711Payload.PCMA.decode(new byte[] { (byte) 0xd5 })[0], "positive A-law silence cell");
        Check.equal(8, G711Payload.PCMA.getStaticNumber(), "PCMA static payload mapping");
        Check.equal(160, G711Payload.DEFAULT_SAMPLES, "twenty milliseconds at eight kilohertz");
    }

    /** Formats expected packet bytes without platform conversions. / 플랫폼 변환 없이 예상하는 패킷 바이트를 표현한다.
     * @param bytes bytes to format / 표현할 바이트
     * @return low-case hexadecimal bytes / 소문자 16진수 바이트 */
    private static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder(2 * bytes.length);
        for (byte value : bytes) { // 선행 0을 포함해 바이트를 두 자리로 기록한다.
            result.append(Character.forDigit((value >> 4) & 15, 16));
            result.append(Character.forDigit(value & 15, 16));
        }
        return result.toString();
    }
}
