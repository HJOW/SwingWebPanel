package org.duckdns.hjow.swingwebpanel.media.audio;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.flac.FlacDecoder;
import org.duckdns.hjow.swingwebpanel.media.audio.mp4.Mp4Track;
import org.duckdns.hjow.swingwebpanel.media.audio.ogg.OggStream;
import org.duckdns.hjow.swingwebpanel.media.audio.opus.OpusDecoder;
import org.duckdns.hjow.swingwebpanel.media.audio.vorbis.VorbisDecoder;
import org.duckdns.hjow.swingwebpanel.media.audio.webm.WebmDecoder;
import org.duckdns.hjow.swingwebpanel.media.audio.webm.WebmFile;
import org.duckdns.hjow.swingwebpanel.media.encryption.MediaProtection;

/** Supplies the optional track codecs without moving the shared container indexes. / 공용 색인은 브라우저에 두고 선택 트랙 코덱을 제공한다. */
public final class OptionalTrackAudioDecoder implements TrackAudioDecoder {
    /** Creates the installed track decoder. / 설치된 트랙 복호기를 만든다. */
    public OptionalTrackAudioDecoder() {
    }

    /** Opens an indexed WebM audio track. / 색인된 WebM 오디오 트랙을 연다. */
    public PcmSource openWebm(ByteSource reader, WebmFile.Track track, DecodeLimits limits) throws MediaException {
        return WebmDecoder.openTrack(reader, track, limits);
    }

    /** Opens an indexed MP4 FLAC track. / 색인된 MP4 FLAC 트랙을 연다. */
    public PcmSource openMp4(ByteSource reader, Mp4Track track, MediaProtection protection) throws MediaException {
        return FlacDecoder.openMp4Track(reader, track, protection);
    }

    /** Opens an indexed Ogg audio stream. / 색인된 Ogg 오디오 스트림을 연다. */
    public PcmSource openOgg(ByteSource reader, OggStream stream) throws MediaException {
        String codec = stream.getCodec();
        if ("opus".equals(codec)) {
            return OpusDecoder.openTrack(reader, stream);
        }
        if ("vorbis".equals(codec)) {
            return VorbisDecoder.openTrack(reader, stream);
        }
        return FlacDecoder.openOggTrack(reader, stream);
    }
}
