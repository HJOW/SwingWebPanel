package org.duckdns.hjow.swingwebpanel.video;

import java.awt.image.BufferedImage;
import org.duckdns.hjow.swingwebpanel.media.MediaException;

/** Pictures displayed on a WebM playback timeline. / WebM 재생 시간축에 표시되는 화면. */
interface WebmPictures {

    /** Returns the video duration in nanoseconds. / 나노초 단위 영상 길이를 반환한다. */
    long durationNanos();

    /** Returns the first audio timestamp, or Long.MIN_VALUE if absent. / 첫 오디오 시각 또는 없으면 Long.MIN_VALUE를 반환한다. */
    long audioStartNanos();

    /** Returns the unmodified image to display at a playback position. / 재생 위치에 표시할 변경하지 않은 이미지를 반환한다.
     * @param nanos timestamp in nanoseconds / 나노초 단위 타임스탬프
     * @return image or null before the first picture / 이미지 또는 첫 화면 전이면 null
     * @throws MediaException if the packet cannot be decoded / 패킷을 복호할 수 없으면
     */
    BufferedImage frameAt(long nanos) throws MediaException;
}
