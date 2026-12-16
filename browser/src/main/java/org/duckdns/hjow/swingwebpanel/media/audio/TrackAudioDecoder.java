package org.duckdns.hjow.swingwebpanel.media.audio;

import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.audio.mp4.Mp4Track;
import org.duckdns.hjow.swingwebpanel.media.audio.ogg.OggStream;
import org.duckdns.hjow.swingwebpanel.media.audio.webm.WebmFile;
import org.duckdns.hjow.swingwebpanel.media.encryption.MediaProtection;

/** Opens audio from a shared container index using installed codecs. / 공용 컨테이너 색인에서 설치된 코덱으로 오디오를 연다. */
interface TrackAudioDecoder {
    /** Opens a WebM Opus or Vorbis track and takes ownership of its reader on success.
     * WebM Opus 또는 Vorbis 트랙을 열고 성공 시 판독기를 인계받는다. */
    PcmSource openWebm(ByteSource reader, WebmFile.Track track, DecodeLimits limits) throws MediaException;

    /** Opens an MP4 FLAC track and takes ownership of its reader on success.
     * MP4 FLAC 트랙을 열고 성공 시 판독기를 인계받는다. */
    PcmSource openMp4(ByteSource reader, Mp4Track track, MediaProtection protection) throws MediaException;

    /** Opens an Ogg Opus, Vorbis or FLAC stream and takes ownership of its reader on success.
     * Ogg Opus, Vorbis 또는 FLAC 스트림을 열고 성공 시 판독기를 인계받는다. */
    PcmSource openOgg(ByteSource reader, OggStream stream) throws MediaException;
}
