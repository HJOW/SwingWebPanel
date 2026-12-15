package org.duckdns.hjow.swingwebpanel.media.audio.vorbis;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.audio.AudioDecoders;
import org.duckdns.hjow.swingwebpanel.media.audio.PcmSource;
import org.duckdns.hjow.swingwebpanel.media.audio.ogg.OggPageWriter;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks Vorbis recording against deterministic PCM, channel order and exact end granules. / 결정적 PCM을 기준으로 Vorbis 녹음의 채널 순서와 정확한 끝 그라뉼을 검증한다. */
public class VorbisPcmEncoderTest {
    /** Verifies stereo channel spectra and a short final block at microphone and full audio rates. / 마이크 및 전체 오디오 표본화율에서 스테레오 주파수와 짧은 마지막 블록을 검증한다. */
    public void testRoundTripStereo() throws Exception {
        verifySignal(8000, 2, 2193);
        verifySignal(48000, 2, 7635);
    }

    /** Verifies the silence packet and overlap behavior of a mono capture. / 모노 캡처의 무음 패킷과 겹침 동작을 검증한다. */
    public void testMonoAndSilence() throws Exception {
        verifySignal(16000, 1, 411);
        byte[] audio = read(encode(new short[853], 8000, 1));
        Check.equal(1706, audio.length, "partial final silence granule");
        Check.isTrue(Arrays.equals(new byte[1706], audio), "silent floor reconstructs zero PCM");
    }

    /** Encodes a reference signal and checks amplitude, phase, and channel identity after overlap. / 기준 신호를 인코딩하고 겹침 뒤 진폭, 위상, 채널 정체성을 확인한다. */
    private static void verifySignal(int rate, int channels, int frames) throws Exception {
        short[] signal = signal(rate, channels, frames);
        byte[] audio = read(encode(signal, rate, channels));
        Check.equal(signal.length * 2, audio.length, "exact ending PCM granule");
        for (int c = 0; c < channels; c++) { // 채널별로 기준의 위상과 진폭을 대조한다.
            double squaredError = 0;
            double squaredSignal = 0;
            for (int i = c; i < signal.length; i += channels) { // 각 PCM 표본을 해당 채널의 기준 값과 비교한다.
                int pcm = (short) ((audio[2 * i] & 255) | (audio[2 * i + 1] << 8));
                double error = pcm - signal[i];
                squaredError += error * error;
                squaredSignal += (double) signal[i] * signal[i];
            }
            double relativeError = Math.sqrt(squaredError / squaredSignal);
            Check.isTrue(relativeError < 0.012, "channel " + c + " relative PCM error: " + relativeError);
        }
    }

    /** Makes a deterministic reference signal with two different channel spectra. / 서로 다른 두 채널 스펙트럼의 결정적 기준 신호를 만든다. */
    public static short[] signal(int rate, int channels, int frames) {
        short[] data = new short[channels * frames];
        for (int i = 0; i < frames; i++) { // 왼쪽은 620Hz, 오른쪽은 884Hz 기준 신호를 사용한다.
            for (int c = 0; c < channels; c++) { // 각 채널에 서로 다른 주파수와 같은 느린 진폭 변화를 적용한다.
                double envelope = 0.4 + 0.2 * Math.sin(2 * Math.PI * 3 * i / rate);
                double sample = Math.sin(2 * Math.PI * (c == 0 ? 620 : 884) * i / rate);
                data[i * channels + c] = (short) Math.round(32767 * envelope * sample);
            }
        }
        return data;
    }

    /** Creates an Ogg fixture from the actual recorder codec packets, allowing independent player verification. / 실제 녹음 코덱 패킷으로 독립 재생기 검증용 Ogg 자료를 만든다. */
    public static byte[] encode(short[] signal, int rate, int channels) throws Exception {
        VorbisPcmEncoder encoder = new VorbisPcmEncoder(rate, channels);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        OggPageWriter pages = new OggPageWriter(output, 74103);
        byte[][] header = encoder.headers();
        pages.packet(header[0], 0);
        pages.flush(false);
        pages.packet(header[1], 0);
        pages.packet(header[2], 0);
        pages.flush(false);
        int frames = signal.length / channels;
        for (int start = 0; start < frames; start += VorbisPcmEncoder.HOP) { // 마지막 패킷 전까지 실제 표본을 한 홉씩 기록한다.
            int count = Math.min(VorbisPcmEncoder.HOP, frames - start);
            pages.packet(encoder.encode(Arrays.copyOfRange(signal, start * channels, (start + count) * channels), count), start);
            if (start == 0) { // 첫 그라뉼 0을 독립 페이지로 기록해 종료 패딩과 구분한다.
                pages.flush(false);
            }
        }
        pages.packet(encoder.encode(new short[0], 0), frames);
        pages.flush(true);
        return output.toByteArray();
    }

    /** Reads the generated Vorbis bytes using the product decoder. / 제품 복호기로 생성한 Vorbis 바이트를 읽는다. */
    private static byte[] read(byte[] data) throws Exception {
        PcmSource source = AudioDecoders.open(data, "audio/ogg", DecodeLimits.DEFAULT);
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[2048];
            int count;
            while ((count = source.read(buffer, 0, buffer.length)) >= 0) { // 수신한 PCM을 끝까지 취합한다.
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        } finally {
            source.close();
        }
    }
}
