package org.duckdns.hjow.swingwebpanel.media.audio;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.playback.TrackPlayback;

/** Mixes independently selectable PCM sources on a fixed-rate media timeline.
 * 독립적으로 선택할 수 있는 PCM 소스를 고정 표본화율의 미디어 시간축에 섞는다. */
public final class TrackAudioMix implements PcmSource {
    /** Maximum number of output frames processed in one call. / 한 호출에서 처리할 최대 출력 프레임 수. */
    private static final int BLOCK = 2048;

    /** Buffered seekable decoder for one container track. / 컨테이너 트랙 하나의 버퍼와 탐색 가능한 복호기. */
    private static final class Input {
        /** Identifier from the container. / 컨테이너의 식별자. */
        final String id;
        /** PCM decoder. / PCM 복호기. */
        final PcmSource source;
        /** Start in output clock frames. / 출력 시계 프레임으로 나타낸 시작 위치. */
        final long start;
        /** Number of bytes in a PCM frame. / PCM 프레임의 바이트 수. */
        final int frameSize;
        /** Most recent section of the decoder's PCM. / 복호기가 최근 읽은 PCM 구간. */
        final byte[] buffer;
        /** First frame of the cached section. / 캐시 구간의 첫 프레임. */
        long first;
        /** Number of frames in the cached section. / 캐시 구간의 프레임 수. */
        int count;

        /** Wraps a decoder and its timestamp. / 복호기와 시간값을 감싼다.
         * @param id track identifier / 트랙 식별자
         * @param source decoder / 복호기
         * @param start output frame of the source's first sample / 입력 첫 표본의 출력 프레임 */
        Input(String id, PcmSource source, long start) {
            this.id = id;
            this.source = source;
            this.start = start;
            frameSize = source.getChannels() * 2;
            buffer = new byte[BLOCK * frameSize];
        }

        /** Reads a section at a native PCM frame. / 원래 PCM 프레임에서 시작하는 구간을 읽는다.
         * @param frame native frame index / 입력 프레임 인덱스
         * @return true if the frame is in the cache / 캐시에 프레임이 있으면 true
         * @throws MediaException on decode or seek failure / 복호나 탐색이 실패하면 */
        boolean readAt(long frame) throws MediaException {
            if (frame >= first && frame < first + count) {
                return true;
            }
            if (frame != first + count) { // 비활성 구간을 건너뛰었거나 탐색한 경우 복호기 위치를 옮긴다.
                source.seekToFrame(frame);
            }
            first = frame;
            int bytes = source.read(buffer, 0, buffer.length);
            count = Math.max(0, bytes / frameSize);
            return count > 0;
        }

        /** Adds a native frame to the output. / 입력의 표본을 출력 프레임에 더한다.
         * @param frame native frame index / 입력 프레임 인덱스
         * @param samples interleaved accumulation / 인터리브 출력 합계
         * @param offset position of the output frame / 출력 프레임 위치
         * @param channels output channel count / 출력 채널 수
         * @throws MediaException on decoder failure / 복호기가 실패하면 */
        void mix(long frame, int[] samples, int offset, int channels) throws MediaException {
            if (readAt(frame)) {
                int at = (int) (frame - first) * frameSize;
                samples[offset] += (short) ((buffer[at] & 255) | (buffer[at + 1] << 8));
                if (channels == 2) {
                    at += frameSize - 2; // 단일 채널은 양쪽 출력에 복제한다.
                    samples[offset + 1] += (short) ((buffer[at] & 255) | (buffer[at + 1] << 8));
                }
            }
        }
    }

    /** Player track selection. / 재생기의 트랙 선택. */
    private final TrackPlayback selection;
    /** Ordered decoder inputs. / 순서 있는 복호기 입력. */
    private final List<Input> inputs = new ArrayList<Input>();
    /** Accumulates up to a two-channel block before clipping. / 잘라 내기 전에 합산하는 최대 두 채널 블록. */
    private final int[] samples = new int[BLOCK * 2];
    /** Fixed output sample rate. / 고정 출력 표본화율. */
    private final int rate;
    /** Output channel count. / 출력 채널 수. */
    private int channels = 1;
    /** Timeline end in output frames. / 출력 프레임으로 나타낸 시간축 끝. */
    private long frames;
    /** Current output frame. / 현재 출력 프레임. */
    private long position;

    /** Creates a mix; attach its inputs before publishing it to a player. / 믹스를 만든다. 재생기에 전달하기 전에 입력을 연결한다.
     * @param selection shared presentation selection / 공유 표시 선택
     * @param rate output sample rate / 출력 표본화율 */
    public TrackAudioMix(TrackPlayback selection, int rate) {
        this.selection = selection;
        this.rate = rate;
    }

    /** Takes ownership of a seekable input. / 탐색 가능한 입력의 소유권을 받는다.
     * @param id resource track identifier / 리소스 트랙 식별자
     * @param source seekable PCM source / 탐색 가능한 PCM 소스
     * @param startNanos start of the track on the timeline / 시간축에서 트랙의 시작 나노초
     * @throws MediaException if the input lacks a stable clock / 입력에 고정된 시계가 없으면 */
    public void add(String id, PcmSource source, long startNanos) throws MediaException {
        if (!source.isSeekable() || source.getFrameCount() < 0 || source.getSampleRate() < 1
                || (source.getChannels() != 1 && source.getChannels() != 2)) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "audio track has no supported seekable PCM timeline");
        }
        long start = Math.round(startNanos * (rate / 1000000000.0));
        long length = (long) Math.ceil(source.getFrameCount() * ((double) rate / source.getSampleRate()));
        inputs.add(new Input(id, source, start));
        channels = Math.max(channels, source.getChannels());
        frames = Math.max(frames, start + length);
    }

    /** Returns the common sample rate. / 공통 표본화율을 반환한다.
     * @return sample rate / 표본화율 */
    public int getSampleRate() {
        return rate;
    }

    /** Returns the common channel count. / 공통 채널 수를 반환한다.
     * @return channel count / 채널 수 */
    public int getChannels() {
        return channels;
    }

    /** Returns the duration in output frames. / 출력 프레임 수로 재생 시간을 반환한다.
     * @return total frames / 전체 프레임 */
    public long getFrameCount() {
        return frames;
    }

    /** Reports that all inputs can seek on the common timeline. / 모든 입력을 공통 시간축에서 탐색할 수 있음을 알린다.
     * @return true / true */
    public boolean isSeekable() {
        return true;
    }

    /** Moves the output clock; enabled input cursors follow on the next read. / 출력 시계를 옮기고 다음 읽기에서 활성 입력이 따라오게 한다.
     * @param frame requested frame / 요청 프레임 */
    public void seekToFrame(long frame) {
        position = Math.min(frames, Math.max(0, frame));
    }

    /** Reads output PCM, accumulating the selected track samples at each output timestamp.
     * 각 출력 시각에 해당하는 선택 트랙 표본을 합산해 출력 PCM을 읽는다.
     * @param buffer destination array / 출력 배열
     * @param offset byte offset / 바이트 위치
     * @param length maximum byte count / 최대 바이트 수
     * @return PCM bytes or -1 at the end / PCM 바이트 수 또는 끝이면 -1
     * @throws MediaException if an audio input fails / 오디오 입력이 실패하면 */
    public int read(byte[] buffer, int offset, int length) throws MediaException {
        if (position >= frames) {
            return -1;
        }
        int count = (int) Math.min(frames - position, Math.min(BLOCK, length / (2 * channels)));
        int used = count * channels;
        Arrays.fill(samples, 0, used, 0);
        Set<String> active = selection.audio();
        for (Input input : inputs) { // 활성 트랙의 PCM만 합산한다.
            if (!active.contains(input.id)) {
                continue;
            }
            int first = (int) Math.max(0, Math.min(count, input.start - position));
            int inputRate = input.source.getSampleRate();
            long inputFrames = input.source.getFrameCount();
            for (int i = first; i < count; i++) { // 각 출력 시각의 입력 표본을 계산한다.
                long frame = (long) Math.floor((position + i - input.start) * ((double) inputRate / rate));
                if (frame >= inputFrames) {
                    break;
                }
                input.mix(frame, samples, i * channels, channels);
            }
        }
        for (int i = 0; i < used; i++) { // 합산한 표본을 signed PCM16 범위로 제한한다.
            int value = Math.max(-32768, Math.min(32767, samples[i]));
            buffer[offset++] = (byte) value;
            buffer[offset++] = (byte) (value >> 8);
        }
        position += count;
        return used * 2;
    }

    /** Closes each owned PCM decoder. / 소유한 PCM 복호기를 각각 닫는다. */
    public void close() {
        for (Input input : inputs) { // 파일 소스와 파생 패킷 저장소를 해제한다.
            input.source.close();
        }
        inputs.clear();
    }
}
