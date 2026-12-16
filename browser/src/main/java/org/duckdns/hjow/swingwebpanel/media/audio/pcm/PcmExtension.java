package org.duckdns.hjow.swingwebpanel.media.audio.pcm;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.ChannelMixer;

/** Opens optional variants of the shared PCM containers. / 공용 PCM 컨테이너의 선택 변형을 연다. */
interface PcmExtension {
    /** WAV IMA ADPCM. / WAV IMA ADPCM 형식. */
    int IMA = 0;
    /** WAV Microsoft ADPCM. / WAV Microsoft ADPCM 형식. */
    int MS = 1;
    /** AIFF-C QuickTime IMA ADPCM. / AIFF-C QuickTime IMA ADPCM 형식. */
    int IMA_QT = 2;

    /** Opens an ADPCM source with the requested precision. / 요청 정밀도의 ADPCM 소스를 연다. */
    Object adpcm(boolean wide, ByteSource data, int start, int end, int kind, int channels, int rate,
            int blockAlign, int samplesPerBlock, int[] coefficients, ChannelMixer mixer);

    /** Resolves an additional AIFF-C sample encoding. / AIFF-C 추가 표본 인코딩을 해석한다. */
    SampleFormat aifcFormat(String compression, int bits) throws MediaException;

    /** Resolves an additional AU sample encoding, or null. / AU 추가 표본 인코딩 또는 null을 반환한다. */
    SampleFormat auFormat(int encoding);
}
