package org.duckdns.hjow.swingwebpanel.media.recording;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.audio.AudioDecoders;
import org.duckdns.hjow.swingwebpanel.media.audio.PcmSource;
import org.duckdns.hjow.swingwebpanel.media.audio.flac.FlacPcmEncoder;
import org.duckdns.hjow.swingwebpanel.media.audio.ogg.OggRecordingWriter;
import org.duckdns.hjow.swingwebpanel.media.audio.vorbis.VorbisPcmEncoder;
import org.duckdns.hjow.swingwebpanel.media.audio.vorbis.VorbisPcmEncoderTest;
import org.duckdns.hjow.swingwebpanel.media.audio.webm.WebmFile;
import org.duckdns.hjow.swingwebpanel.media.audio.webm.WebmRecordingWriter;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Rejoins emitted recording slices and verifies true FLAC and Vorbis container playback. / 출력된 녹음 조각을 합쳐 실제 FLAC·Vorbis 컨테이너 재생을 검증한다. */
public class RecordingMuxTest {
    /** Confirms lossless Ogg FLAC, multi-byte frame numbers and the final short frame. / 무손실 Ogg FLAC, 여러 바이트의 프레임 번호와 짧은 마지막 프레임을 확인한다. */
    public void testLosslessFlacOggSlices() throws Exception {
        short[] original = VorbisPcmEncoderTest.signal(16000, 2, 8493);
        byte[] audio = decode(encodeFlac(original, 16000, 2), "audio/ogg");
        Check.equal(original.length * 2, audio.length, "lossless slice PCM size");
        for (int i = 0; i < original.length; i++) { // 프레임과 채널 순서대로 모든 PCM16 표본을 대조한다.
            Check.equal((int) original[i], (int) (short) ((audio[i * 2] & 255) | (audio[i * 2 + 1] << 8)), "exact PCM");
        }
    }

    /** Confirms consecutive WebM clusters in delivered slices preserve two Vorbis tracks. / 전달한 조각들의 연속 WebM 클러스터가 Vorbis 트랙 두 개를 보존하는지 확인한다. */
    public void testVorbisWebmSlices() throws Exception {
        short[] original = VorbisPcmEncoderTest.signal(16000, 1, 2359);
        byte[] file = encodeWebm(original, 16000);
        WebmFile indexed = WebmFile.parse(file);
        Check.equal(2, indexed.getTracks().size(), "independent mono track identities");
        Check.equal("A_VORBIS", indexed.getTracks().get(1).getCodecId(), "second codec");
        Check.equal(1, indexed.getTracks().get(1).getFrameCount(), "second track kept");
        byte[] audio = decode(file, "audio/webm");
        Check.equal(original.length * 2, audio.length, "WebM DiscardPadding trims the final overlap");
        double error = 0;
        double energy = 0;
        for (int i = 0; i < original.length; i++) { // 처음 트랙의 PCM이 기준 파형으로 재생되는지 확인한다.
            double actual = (short) ((audio[i * 2] & 255) | (audio[i * 2 + 1] << 8));
            double difference = original[i] - actual;
            error += difference * difference;
            energy += (double) original[i] * original[i];
        }
        Check.isTrue(Math.sqrt(error / energy) < 0.012, "WebM Vorbis reconstructed signal");
    }

    /** Encodes FLAC with repeated sink resets that model dataavailable slices. / dataavailable 조각을 모델링하는 반복 출력 초기화와 함께 FLAC을 인코딩한다. */
    public static byte[] encodeFlac(short[] data, int sampleRate, int channels) throws Exception {
        FlacPcmEncoder encoder = new FlacPcmEncoder(sampleRate, channels);
        ByteArrayOutputStream slice = new ByteArrayOutputStream();
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        OggRecordingWriter writer = new OggRecordingWriter(slice, 1872, encoder.oggHeaders());
        int frames = data.length / channels;
        for (int start = 0; start < frames; start += FlacPcmEncoder.BLOCK) { // 프레임 번호를 유지하며 데이터를 분할한다.
            int count = Math.min(FlacPcmEncoder.BLOCK, frames - start);
            writer.packet(encoder.encode(Arrays.copyOfRange(data, start * channels, (start + count) * channels), count), encoder.position());
            append(result, slice);
        }
        writer.finish();
        append(result, slice);
        return result.toByteArray();
    }

    /** Creates a fragmented WebM output with two separately identifiable audio tracks. / 별도로 식별하는 오디오 트랙 두 개가 있는 분할 WebM 출력을 만든다. */
    public static byte[] encodeWebm(short[] data, int sampleRate) throws Exception {
        VorbisPcmEncoder encoder = new VorbisPcmEncoder(sampleRate, 1);
        byte[][] headers = encoder.headers();
        ByteArrayOutputStream slice = new ByteArrayOutputStream();
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        WebmRecordingWriter writer = new WebmRecordingWriter(slice, Arrays.asList(WebmRecordingWriter.Track.vorbis(sampleRate, 1, headers),
                WebmRecordingWriter.Track.vorbis(sampleRate, 1, headers)));
        append(result, slice);
        writer.packet(2, 0, new VorbisPcmEncoder(sampleRate, 1).encode(new short[0], 0), 0);
        for (int start = 0; start < data.length; start += VorbisPcmEncoder.HOP) { // 0부터 증가하는 패킷 시각을 사용한다.
            int count = Math.min(VorbisPcmEncoder.HOP, data.length - start);
            writer.packet(1, Math.max(0, start - VorbisPcmEncoder.HOP) * 1000L / sampleRate,
                    encoder.encode(Arrays.copyOfRange(data, start, start + count), count), 0);
            append(result, slice);
        }
        int pending = data.length % VorbisPcmEncoder.HOP;
        int padding = pending == 0 ? 0 : VorbisPcmEncoder.HOP - pending;
        writer.packet(1, (data.length + padding - VorbisPcmEncoder.HOP) * 1000L / sampleRate,
                encoder.encode(new short[0], 0), padding * 1000000000L / sampleRate);
        append(result, slice);
        return result.toByteArray();
    }

    /** Delivers one slice and clears only its output bytes. / 조각 하나를 전달하고 그 출력 바이트만 지운다. */
    private static void append(ByteArrayOutputStream destination, ByteArrayOutputStream slice) throws Exception {
        slice.writeTo(destination);
        slice.reset();
    }

    /** Reads the codec output through the normal audio registry. / 일반 오디오 레지스트리로 코덱 출력을 읽는다. */
    private static byte[] decode(byte[] data, String mime) throws Exception {
        PcmSource pcm = AudioDecoders.open(data, mime, DecodeLimits.DEFAULT);
        try {
            byte[] bytes = new byte[4096];
            int length;
            ByteArrayOutputStream result = new ByteArrayOutputStream();
            while ((length = pcm.read(bytes, 0, bytes.length)) >= 0) { // 생성된 PCM 전체를 결합한다.
                result.write(bytes, 0, length);
            }
            return result.toByteArray();
        } finally {
            pcm.close();
        }
    }
}
