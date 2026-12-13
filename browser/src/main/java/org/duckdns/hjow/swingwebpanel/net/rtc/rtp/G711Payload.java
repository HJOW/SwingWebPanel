package org.duckdns.hjow.swingwebpanel.net.rtc.rtp;

import org.duckdns.hjow.swingwebpanel.media.audio.PcmConverter;

/** Carries mono G.711 audio in RTP according to RFC 3551. / RFC 3551에 따라 RTP로 모노 G.711 오디오를 전송한다. */
public enum G711Payload {
    /** G.711 mu-law static payload mapping. / G.711 mu-law 고정 페이로드 매핑. */
    PCMU(0),
    /** G.711 A-law static payload mapping. / G.711 A-law 고정 페이로드 매핑. */
    PCMA(8);

    /** RTP clock rate and audio sample rate for both modes. / 두 형식의 RTP 시계 주파수 및 오디오 샘플 레이트. */
    public static final int CLOCK_RATE = 8000;
    /** Default sample count for one 20 ms packet. / 기본 20ms 패킷의 샘플 수. */
    public static final int DEFAULT_SAMPLES = CLOCK_RATE / 50;
    /** Default assigned payload number. / 기본 고정 페이로드 번호. */
    private final int staticNumber;

    /** Associates the media encoding with its RTP number. / 미디어 부호화와 RTP 번호를 연결한다.
     * @param staticNumber static payload number / 고정 페이로드 번호 */
    G711Payload(int staticNumber) {
        this.staticNumber = staticNumber;
    }

    /** Returns the RFC 3551 static payload assignment. / RFC 3551 고정 페이로드 번호를 반환한다.
     * @return static RTP payload number / 고정 RTP 페이로드 번호 */
    public int getStaticNumber() {
        return staticNumber;
    }

    /** Writes one G.711 byte per input sample. / 입력 표본마다 G.711 바이트 하나를 쓴다.
     * @param pcm 8000 Hz mono samples / 8000 Hz 모노 표본
     * @param offset first sample index / 첫 표본 위치
     * @param count number of complete samples / 완전한 표본 수
     * @return G.711 RTP payload / G.711 RTP 페이로드 */
    public byte[] encode(short[] pcm, int offset, int count) {
        if (pcm == null || count <= 0 || offset < 0 || offset > pcm.length - count) {
            throw new IllegalArgumentException("Invalid G.711 sample range");
        }
        byte[] payload = new byte[count];
        // PCM 표본마다 협상한 법칙으로 바이트 하나를 부호화한다.
        for (int i = 0; i < count; i++) {
            short sample = pcm[offset + i];
            payload[i] = this == PCMU ? PcmConverter.encodeUlaw(sample) : PcmConverter.encodeAlaw(sample);
        }
        return payload;
    }

    /** Expands each payload byte into one signed PCM sample. / 페이로드의 바이트마다 부호 있는 PCM 표본 하나를 복원한다.
     * @param payload unpadded G.711 RTP bytes / 패딩 없는 G.711 RTP 바이트
     * @return 8000 Hz mono samples / 8000 Hz 모노 표본 */
    public short[] decode(byte[] payload) {
        if (payload == null || payload.length == 0) {
            throw new IllegalArgumentException("Missing G.711 audio samples");
        }
        short[] pcm = new short[payload.length];
        // 옥텟의 축소 표본을 16비트 PCM으로 확장한다.
        for (int i = 0; i < pcm.length; i++) {
            pcm[i] = this == PCMU ? PcmConverter.ulaw(payload[i]) : PcmConverter.alaw(payload[i]);
        }
        return pcm;
    }
}
