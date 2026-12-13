package org.duckdns.hjow.swingwebpanel.net.rtc;

import javax.sound.sampled.AudioFormat;
import org.duckdns.hjow.swingwebpanel.media.audio.PcmConverter;
import org.duckdns.hjow.swingwebpanel.media.webaudio.decode.Resampler;
import org.duckdns.hjow.swingwebpanel.net.rtc.rtp.G711Payload;

/** Converts captured PCM to successive mono blocks on the G.711 RTP sample clock. / 캡처 PCM을 G.711 RTP 표본 시계의 연속 모노 블록으로 바꾼다. */
public final class RtcAudioPacketizer {
    /** Receives complete PCM blocks before compression. / 압축 전 완전한 PCM 블록을 받는다. */
    public interface Consumer {
        /** Accepts ownership of a 20 ms PCM block. / 20 ms PCM 블록의 소유권을 받는다.
         * @param samples 160 mono samples at 8000 Hz / 8000 Hz 모노 160개 표본 */
        void audioPacket(short[] samples);
    }

    /** Number of channels in the captured PCM. / 캡처 PCM의 채널 수. */
    private final int channels;
    /** Number of input bytes occupied by one sample frame. / 표본 프레임 하나의 입력 바이트 수. */
    private final int frameSize;
    /** Most significant byte within each captured sample. / 캡처 표본에서 최상위 바이트 위치. */
    private final int high;
    /** Least significant byte within each captured sample. / 캡처 표본에서 최하위 바이트 위치. */
    private final int low;
    /** Shared band-limited sample-rate converter. / 공용 대역 제한 표본율 변환기. */
    private final Resampler resampler;
    /** Consumer of complete 20 ms audio payloads. / 완성된 20 ms 오디오 페이로드 소비자. */
    private final Consumer consumer;
    /** Reusable mono input for the resampler. / 리샘플러가 재사용하는 모노 입력. */
    private float[] mono = new float[0];
    /** Reusable resampled output. / 재사용하는 리샘플 출력. */
    private float[] output = new float[0];
    /** Unpublished RTP-time block. / 아직 게시하지 않은 RTP 시간 블록. */
    private short[] block = new short[G711Payload.DEFAULT_SAMPLES];
    /** Number of filled samples in the current block. / 현재 블록에 채운 표본 수. */
    private int filled;

    /** Tests a format without touching its capture device. / 캡처 장치를 건드리지 않고 형식을 검사한다.
     * @param format captured input format / 캡처 입력 형식
     * @return true for interleaved signed sixteen-bit PCM in the supported sample-rate range / 지원 표본율 범위의 부호 있는 16비트 교차 PCM이면 true */
    public static boolean supports(AudioFormat format) {
        if (format == null || !AudioFormat.Encoding.PCM_SIGNED.equals(format.getEncoding())
                || format.getSampleSizeInBits() != 16 || format.getChannels() < 1 || format.getChannels() > 32) {
            return false;
        }
        float rate = format.getSampleRate();
        return rate >= 8000 && rate <= 192000 && format.getFrameSize() == 2 * format.getChannels();
    }

    /** Prepares conversion on the capture thread. / 캡처 스레드에서 변환을 준비한다.
     * @param format captured input format / 캡처 입력 형식
     * @param consumer complete packet callback / 전체 패킷 콜백
     * @throws IllegalArgumentException for an unsupported PCM format or null consumer / 미지원 PCM 형식이나 null 소비자일 때 */
    public RtcAudioPacketizer(AudioFormat format, Consumer consumer) {
        if (!supports(format) || consumer == null) {
            throw new IllegalArgumentException("Expected interleaved 16-bit signed capture audio and a packet consumer");
        }
        this.consumer = consumer;
        channels = format.getChannels();
        frameSize = format.getFrameSize();
        high = format.isBigEndian() ? 0 : 1;
        low = 1 - high;
        resampler = new Resampler(format.getSampleRate(), G711Payload.CLOCK_RATE);
    }

    /** Consumes complete input frames and delivers any newly filled packet blocks synchronously. / 완전한 입력 프레임을 소비하고 새로 채운 패킷을 동기로 전달한다.
     * @param pcm captured sample bytes / 캡처 표본 바이트
     * @param length byte count from the start of the buffer / 버퍼 처음부터의 바이트 수 */
    public void push(byte[] pcm, int length) {
        if (pcm == null || length < 0 || length > pcm.length || length % frameSize != 0) {
            throw new IllegalArgumentException("Invalid captured PCM block");
        }
        int frames = length / frameSize;
        int capacity = resampler.maxOutputFrames(frames);
        if (mono.length < frames) {
            mono = new float[frames];
        }
        if (output.length < capacity) {
            output = new float[capacity];
        }
        int read = 0;
        // 같은 시각의 입력 채널을 평균해 리샘플러에 공급할 모노 표본을 만든다.
        for (int frame = 0; frame < frames; frame++) {
            int sum = 0;
            for (int channel = 0; channel < channels; channel++) { // 장치의 바이트 순서로 부호 있는 표본을 조합한다.
                sum += (short) ((pcm[read + high] << 8) | (pcm[read + low] & 255));
                read += 2;
            }
            mono[frame] = sum / (32768f * channels);
        }
        int produced = resampler.process(mono, 0, frames, output, 0);
        for (int i = 0; i < produced; i++) { // 요청 하나에 여러 RTP 블록을 완성하거나 다음 입력까지 보류할 수 있다.
            block[filled++] = PcmConverter.clip16(output[i]);
            if (filled == block.length) {
                short[] complete = block;
                block = new short[G711Payload.DEFAULT_SAMPLES];
                filled = 0;
                consumer.audioPacket(complete);
            }
        }
    }
}
