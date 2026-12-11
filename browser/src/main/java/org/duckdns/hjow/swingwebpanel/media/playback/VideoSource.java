package org.duckdns.hjow.swingwebpanel.media.playback;

import java.awt.image.BufferedImage;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.PcmSource;

/**
 * Video and its audio timeline, consumed on the media worker thread.
 * A silent track supplies a clock so that audio and video share the same pause and seek logic.
 * <p>
 * 미디어 작업 스레드에서 소비하는 영상과 오디오 시간축.
 * 음성 트랙이 없으면 무음 시간축으로 동일한 일시정지와 탐색 처리를 사용한다.
 */
public interface VideoSource extends PcmSource {

    /** Reports whether the timeline contains an audio track. / 시간축에 오디오 트랙이 있는지 알려 준다.
     * @return true when the player should open the host's audio output / 호스트 오디오 출력을 열어야 하면 true
     */
    boolean hasAudio();

    /** Finds the read-only display image for the given media position. / 해당 미디어 시각의 읽기 전용 표시 화면을 찾는다.
     * @param seconds media position on the shared timeline / 공유 시간축의 미디어 시각
     * @return the latest display image, or null before the first frame / 최근 화면 또는 첫 프레임 전이면 null
     * @throws MediaException if the video is damaged or unsupported / 영상이 손상되었거나 미지원이면
     */
    BufferedImage frameAt(double seconds) throws MediaException;
}
