package org.duckdns.hjow.swingwebpanel.net.rtc;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.sound.sampled.AudioFormat;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.G711Payload;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests microphone PCM input conversion to the audio RTP clock. / 마이크 PCM을 오디오 RTP 시계로 변환하는 과정을 시험한다. */
public final class RtcAudioPacketizerTest {
    /** Creates the audio input suite. / 오디오 입력 시험 모음을 만든다. */
    public RtcAudioPacketizerTest() {
    }

    /** Checks signed stereo downmix, endian conversion and packet boundaries. / 부호 있는 스테레오 혼합, 바이트 순서 및 패킷 경계를 확인한다. */
    public void testStereoMixAndPacketBoundary() {
        ByteBuffer pcm = ByteBuffer.allocate(640).order(ByteOrder.BIG_ENDIAN);
        for (int i = 0; i < 160; i++) { // 부호와 이득이 다른 두 채널을 표본마다 기록한다.
            pcm.putShort((short) -2000).putShort((short) 1000);
        }
        Collector collector = new Collector();
        RtcAudioPacketizer packetizer = new RtcAudioPacketizer(new AudioFormat(8000, 16, 2, true, true), collector);
        packetizer.push(Arrays.copyOf(pcm.array(), 636), 636);
        Check.equal(0, collector.packets.size(), "partial RTP block remains pending");
        packetizer.push(Arrays.copyOfRange(pcm.array(), 636, 640), 4);
        Check.equal(1, collector.packets.size(), "one completed RTP block");
        for (short sample : collector.packets.get(0)) { // 모든 출력 표본이 정확한 두 채널 평균인지 확인한다.
            Check.equal(-500, sample, "signed channel average");
        }
        Check.isFalse(RtcAudioPacketizer.supports(new AudioFormat(8000, 8, 1, true, false)), "8-bit PCM is not the transport input");
    }

    /** Compares fragmented and contiguous 44100 Hz input with the same resampler state. / 분할 및 연속 44100 Hz 입력을 같은 리샘플 상태에서 비교한다. */
    public void testResampleContinuityAcrossReads() {
        ByteBuffer pcm = ByteBuffer.allocate(2 * 11025).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < 11025; i++) { // 44100 Hz 장치에서 읽을 사인파 표본을 만든다.
            pcm.putShort((short) Math.round(10000 * Math.sin(2 * Math.PI * 440 * i / 44100)));
        }
        AudioFormat format = new AudioFormat(44100, 16, 1, true, false);
        Collector single = new Collector();
        new RtcAudioPacketizer(format, single).push(pcm.array(), pcm.position());
        Collector split = new Collector();
        RtcAudioPacketizer streaming = new RtcAudioPacketizer(format, split);
        for (int offset = 0; offset < pcm.position();) { // 20ms 프레임과 일치하지 않는 읽기 크기를 사용한다.
            int next = Math.min(offset + 974, pcm.position());
            byte[] piece = Arrays.copyOfRange(pcm.array(), offset, next);
            streaming.push(piece, piece.length);
            offset = next;
        }
        Check.equal(12, single.packets.size(), "quarter second yields twelve full 20 ms packets with a tail");
        Check.equal(single.packets.size(), split.packets.size(), "different reads produce equal sample count");
        for (int i = 0; i < single.packets.size(); i++) { // 같은 패킷 위치의 모든 표본을 비교한다.
            Check.equal(G711Payload.DEFAULT_SAMPLES, split.packets.get(i).length, "twenty millisecond packet");
            Check.isTrue(Arrays.equals(single.packets.get(i), split.packets.get(i)), "resampled PCM stays continuous");
        }
    }

    /** Collects immutable-by-convention payloads for a fixture. / 시험용으로 받은 페이로드를 변경하지 않고 모은다. */
    private static final class Collector implements RtcAudioPacketizer.Consumer {
        /** Received 20 ms blocks. / 받은 20 ms 블록. */
        final List<short[]> packets = new ArrayList<short[]>();

        /** Appends one block. / 블록 하나를 추가한다.
         * @param samples received PCM block / 수신 PCM 블록 */
        public void audioPacket(short[] samples) {
            packets.add(samples);
        }
    }
}
