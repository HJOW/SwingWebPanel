package org.duckdns.hjow.swingwebpanel.js.host.web;

import org.duckdns.hjow.swingwebpanel.media.audio.flac.FlacPcmEncoder;
import org.duckdns.hjow.swingwebpanel.media.audio.vorbis.VorbisPcmEncoder;

/** Adapts the optional FLAC and Vorbis encoders for MediaRecorder. / MediaRecorder에 선택 FLAC·Vorbis 인코더를 연결한다. */
public final class OptionalRecordingAudioFactory implements RecordingAudioFactory {
    /** Creates the installed recording codec factory. / 설치된 녹음 코덱 팩터리를 만든다. */
    public OptionalRecordingAudioFactory() {
    }

    /** Opens a codec for the requested PCM geometry. / 요청한 PCM 표본화율과 채널 수로 코덱을 연다. */
    public Encoder open(boolean flac, int rate, int channels) {
        if (flac) {
            final FlacPcmEncoder encoder = new FlacPcmEncoder(rate, channels);
            return new Encoder() {
                public int blockFrames() {
                    return VorbisPcmEncoder.HOP;
                }

                public byte[][] headers() {
                    return encoder.oggHeaders();
                }

                public byte[] encode(short[] samples, int frames) {
                    return encoder.encode(samples, frames);
                }
            };
        }
        final VorbisPcmEncoder encoder = new VorbisPcmEncoder(rate, channels);
        return new Encoder() {
            public int blockFrames() {
                return VorbisPcmEncoder.HOP;
            }

            public byte[][] headers() {
                return encoder.headers();
            }

            public byte[] encode(short[] samples, int frames) {
                return encoder.encode(samples, frames);
            }
        };
    }
}
