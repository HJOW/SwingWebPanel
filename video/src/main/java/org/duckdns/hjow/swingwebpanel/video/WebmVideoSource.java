package org.duckdns.hjow.swingwebpanel.video;

import java.awt.image.BufferedImage;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.PcmSource;
import org.duckdns.hjow.swingwebpanel.media.playback.VideoSource;

/**
 * Shares an audio sample clock with the video timestamps. Pads the unoccupied parts of the timeline with silence.
 * <p>
 * 오디오 표본 시계를 영상 타임스탬프와 공유한다. 트랙이 없는 시간축 구간을 무음으로 채운다.
 */
final class WebmVideoSource implements VideoSource {

    /** File reader owned by this source. / 이 소스가 소유하는 파일 판독기. */
    private final ByteSource input;
    /** Video frame decoder. / 영상 프레임 복호기. */
    private final WebmAv1Video video;
    /** Optional audio decoder. / 선택적 오디오 복호기. */
    private final PcmSource audio;
    /** Audio frame position of the first decoded sample on the timeline. / 시간축에서 첫 복호 표본의 오디오 프레임 위치. */
    private final long audioStart;
    /** Total duration measured in audio frames. / 오디오 프레임으로 측정한 전체 길이. */
    private final long frameCount;
    /** Current audio frame position on the timeline. / 시간축의 현재 오디오 프레임 위치. */
    private long position;
    /** Whether there are remaining audio samples after the current position. / 현재 위치 뒤 오디오 표본이 남았는지 여부. */
    private boolean audioDone;

    /** Initializes the combined timeline. / 통합 시간축을 초기화한다.
     * @param input owned reader / 소유 판독기
     * @param video video decoder / 영상 복호기
     * @param audio audio decoder or null / 오디오 복호기 또는 null
     * @throws MediaException if the audio cannot be synchronized / 오디오를 동기화할 수 없으면
     */
    WebmVideoSource(ByteSource input, WebmAv1Video video, PcmSource audio) throws MediaException {
        this.input = input;
        this.video = video;
        this.audio = audio;
        int rate = getSampleRate();
        long videoFrames = (long) Math.ceil(video.durationNanos() * (rate / 1000000000.0));
        audioStart = audio == null ? 0 : Math.round(video.audioStartNanos() * (rate / 1000000000.0));
        if (audio != null && (!audio.isSeekable() || audio.getFrameCount() < 0)) {
            throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "WebM video requires a seekable audio track");
        }
        frameCount = Math.max(videoFrames, audio == null ? 0 : audioStart + audio.getFrameCount());
        seekToFrame(0);
    }

    /** Returns whether sound is present. / 소리가 있는지 반환한다. */
    public boolean hasAudio() {
        return audio != null;
    }

    /** Returns the display frame for the playback clock. / 재생 시계에 해당하는 화면을 반환한다. */
    public BufferedImage frameAt(double seconds) throws MediaException {
        return video.frameAt(Math.round(seconds * 1000000000.0));
    }

    /** Returns the sample rate or a 1 kHz silent clock. / 표본화율 또는 1 kHz 무음 시계를 반환한다. */
    public int getSampleRate() {
        return audio == null ? 1000 : audio.getSampleRate();
    }

    /** Returns the PCM channel count. / PCM 채널 수를 반환한다. */
    public int getChannels() {
        return audio == null ? 1 : audio.getChannels();
    }

    /** Returns the length of the combined timeline. / 통합 시간축의 길이를 반환한다. */
    public long getFrameCount() {
        return frameCount;
    }

    /** Reads audio within its interval and silence outside. / 오디오 구간은 음성을 읽고 그 밖은 무음을 읽는다. */
    public int read(byte[] buffer, int offset, int length) throws MediaException {
        int bytesPerFrame = getChannels() * 2;
        int count = (int) Math.min(frameCount - position, length / bytesPerFrame);
        if (count == 0) {
            return -1;
        }
        if (audio != null && !audioDone && position >= audioStart) {
            int read = audio.read(buffer, offset, count * bytesPerFrame);
            if (read >= 0) {
                position += read / bytesPerFrame;
                return read;
            }
            audioDone = true;
        }
        // 오디오가 나중에 시작하면 무음은 시작 시각까지만 생성한다.
        if (position < audioStart) {
            count = (int) Math.min(count, audioStart - position);
        }
        int bytes = count * bytesPerFrame;
        Arrays.fill(buffer, offset, offset + bytes, (byte) 0);
        position += count;
        return bytes;
    }

    /** Reports that the timeline can seek. / 시간축에서 탐색할 수 있음을 알린다. */
    public boolean isSeekable() {
        return true;
    }

    /** Seeks on the shared timeline and moves the sound reader. / 공유 시간축을 탐색하고 소리 판독기를 이동한다. */
    public void seekToFrame(long frame) throws MediaException {
        position = Math.max(0, Math.min(frameCount, frame));
        if (audio != null) {
            audio.seekToFrame(Math.max(0, position - audioStart));
            audioDone = false;
        }
    }

    /** Releases the audio and video readers. / 오디오와 비디오 판독기를 해제한다. */
    public void close() {
        try {
            if (audio != null) {
                audio.close();
            }
        } finally {
            input.close();
        }
    }
}
