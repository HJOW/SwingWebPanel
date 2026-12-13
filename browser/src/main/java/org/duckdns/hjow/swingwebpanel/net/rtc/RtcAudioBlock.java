package org.duckdns.hjow.swingwebpanel.net.rtc;

/** A block of authenticated 8000 Hz mono PCM and its RTP clock position. / 인증한 8000 Hz 모노 PCM 블록과 RTP 시계 위치. */
public final class RtcAudioBlock {
    /** Clock position of the first sample in the block. / 블록의 첫 표본 시계 위치. */
    private final long timestamp;
    /** Owned decoded samples, never exposed in place. / 원본을 노출하지 않는 소유 복호 표본. */
    private final short[] samples;

    /** Captures the decoded payload and its unsigned timestamp. / 복호 페이로드와 부호 없는 타임스탬프를 보관한다.
     * @param timestamp unsigned 32-bit RTP clock position / 부호 없는 32비트 RTP 시계 위치
     * @param samples owned decoded PCM / 소유 복호 PCM */
    RtcAudioBlock(long timestamp, short[] samples) {
        this.timestamp = timestamp;
        this.samples = samples;
    }

    /** Returns the first sample's RTP time. / 첫 표본의 RTP 시각을 반환한다.
     * @return unsigned timestamp / 부호 없는 타임스탬프 */
    public long getTimestamp() {
        return timestamp;
    }

    /** Returns a copy of the decoded PCM block. / 복호 PCM 블록의 복사본을 반환한다.
     * @return independent samples / 독립 표본 */
    public short[] getSamples() {
        return samples.clone();
    }
}
