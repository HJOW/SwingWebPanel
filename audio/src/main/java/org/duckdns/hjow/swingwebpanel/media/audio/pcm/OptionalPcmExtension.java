package org.duckdns.hjow.swingwebpanel.media.audio.pcm;

import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.ByteSource;
import org.duckdns.hjow.swingwebpanel.media.audio.ChannelMixer;

/** Provides additional encodings for the PCM container readers. / PCM 컨테이너 판독기에 추가 인코딩을 제공한다. */
public final class OptionalPcmExtension implements PcmExtension {
    /** Creates the extension for the installed audio module. / 설치된 오디오 모듈의 확장을 만든다. */
    public OptionalPcmExtension() {
    }

    /** Opens a seekable ADPCM source with the requested precision. / 요청 정밀도로 탐색 가능한 ADPCM 소스를 연다. */
    public Object adpcm(boolean wide, ByteSource data, int start, int end, int kind, int channels, int rate,
            int blockAlign, int samplesPerBlock, int[] coefficients, ChannelMixer mixer) {
        if (kind == MS && coefficients == null) {
            coefficients = AdpcmSource.MS_DEFAULT_COEFS;
        }
        AdpcmSource source = new AdpcmSource(data, start, end, kind, channels, rate, blockAlign, samplesPerBlock, coefficients, mixer);
        return wide ? new AdpcmFloatSource(source) : source;
    }

    /** Resolves AIFF-C sample types beyond the baseline NONE and mu-law. / 기본 NONE과 mu-law 외의 AIFF-C 표본 형식을 해석한다. */
    public SampleFormat aifcFormat(String compression, int bits) throws MediaException {
        if ("twos".equals(compression)) {
            return AiffDecoder.signedFormat(bits);
        }
        if ("in24".equals(compression)) {
            return SampleFormat.S24BE;
        }
        if ("in32".equals(compression)) {
            return SampleFormat.S32BE;
        }
        if ("sowt".equals(compression)) {
            // 리틀 엔디언 정수는 컨테이너의 표본 바이트 수로 고른다.
            switch ((bits + 7) / 8) {
            case 1:
                return SampleFormat.S8;
            case 2:
                return SampleFormat.S16LE;
            case 3:
                return SampleFormat.S24LE;
            case 4:
                return SampleFormat.S32LE;
            default:
                throw new MediaException(MediaException.Kind.UNSUPPORTED_FORMAT, "unsupported AIFF-C sample size of " + bits + " bits");
            }
        }
        if ("raw ".equals(compression)) {
            return SampleFormat.U8;
        }
        if ("fl32".equals(compression) || "FL32".equals(compression)) {
            return SampleFormat.F32BE;
        }
        if ("fl64".equals(compression) || "FL64".equals(compression)) {
            return SampleFormat.F64BE;
        }
        if ("alaw".equals(compression) || "ALAW".equals(compression)) {
            return SampleFormat.ALAW;
        }
        return null;
    }

    /** Resolves the two floating-point AU encodings. / 두 가지 부동 소수점 AU 인코딩을 해석한다. */
    public SampleFormat auFormat(int encoding) {
        if (encoding == 6) {
            return SampleFormat.F32BE;
        }
        return encoding == 7 ? SampleFormat.F64BE : null;
    }
}
