package org.duckdns.hjow.swingwebpanel.media.audio;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.OptionalMedia;
import org.duckdns.hjow.swingwebpanel.media.audio.mp4.Mp4File;
import org.duckdns.hjow.swingwebpanel.media.audio.mp4.Mp4Track;
import org.duckdns.hjow.swingwebpanel.media.audio.ogg.OggReader;
import org.duckdns.hjow.swingwebpanel.media.audio.ogg.OggStream;
import org.duckdns.hjow.swingwebpanel.media.audio.webm.WebmFile;
import org.duckdns.hjow.swingwebpanel.media.encryption.MediaProtection;
import org.duckdns.hjow.swingwebpanel.media.playback.TrackPlayback;

/** Opens selectable audio tracks using the established container indexes and decoders.
 * 기존 컨테이너 색인과 복호기로 선택 가능한 오디오 트랙을 연다. */
public final class ContainerAudio {
    /** Audio track decoder supplied by the optional JAR. / 선택 JAR가 제공하는 오디오 트랙 복호기. */
    private static final TrackAudioDecoder TRACK_DECODER = OptionalMedia.load(
            "org.duckdns.hjow.swingwebpanel.media.audio.OptionalTrackAudioDecoder", TrackAudioDecoder.class);

    /** Upper bound on parallel audio decoders for one media element. / 미디어 요소 하나의 동시 오디오 복호기 한도. */
    private static final int MAX_TRACKS = 32;

    /** Prevents construction. / 객체 생성을 막는다. */
    private ContainerAudio() {
    }

    /** An opened audio track and its initial presentation metadata. / 연 오디오 트랙 및 초기 재생 메타데이터. */
    private static final class Input {
        /** Stable resource track ID. / 고정 리소스 트랙 식별자. */
        final String id;
        /** Track label. / 트랙 이름. */
        final String label;
        /** Language tag. / 언어 태그. */
        final String language;
        /** Container default-selection preference. / 컨테이너의 초기 선택 우선순위. */
        final boolean preferred;
        /** Track start on the shared timeline. / 공통 시간축의 트랙 시작점. */
        final long start;
        /** Decoder to transfer to the result. / 결과에 인계할 복호기. */
        PcmSource source;

        /** Creates an owned track record. / 소유 트랙 레코드를 만든다.
         * @param id track identifier / 트랙 식별자
         * @param label track name / 트랙 이름
         * @param language language tag / 언어 태그
         * @param preferred initial selection preference / 초기 선택 우선 여부
         * @param start track start in nanoseconds / 트랙 시작 나노초
         * @param source opened decoder / 연 복호기 */
        Input(String id, String label, String language, boolean preferred, long start, PcmSource source) {
            this.id = id;
            this.label = label;
            this.language = language;
            this.preferred = preferred;
            this.start = start;
            this.source = source;
        }
    }

    /** Opens the default audio pipeline with a catalog and selectable channels. / 기본 오디오 재생 경로를 목록과 트랙 선택 기능으로 연다.
     * @param data complete encoded data / 완성 인코딩 데이터
     * @param mime type hint / 미디어 유형 힌트
     * @param limits decode limits / 복호 한도
     * @param selection player selection / 재생기 선택
     * @return PCM source on the shared timeline / 공통 시간축의 PCM 소스
     * @throws MediaException if the data cannot be decoded / 데이터를 복호할 수 없으면 */
    public static PcmSource open(MediaData data, String mime, DecodeLimits limits, TrackPlayback selection) throws MediaException {
        return open(data, mime, limits, selection, null);
    }

    /** Opens a selectable audio pipeline with optional protection callbacks. / 선택적인 보호 알림으로 오디오 트랙 재생 경로를 연다.
     * @param data complete encoded data / 완성 인코딩 데이터
     * @param mime type hint / 미디어 유형 힌트
     * @param limits decode limits / 복호 한도
     * @param selection player selection / 재생기 선택
     * @param protection optional key lookup and event observer / 선택적인 키 조회와 이벤트 감시
     * @return PCM source on the shared timeline / 공통 시간축의 PCM 소스
     * @throws MediaException if the data cannot be decoded / 데이터를 복호할 수 없으면 */
    public static PcmSource open(MediaData data, String mime, DecodeLimits limits, TrackPlayback selection,
            MediaProtection protection) throws MediaException {
        if (data.length() > limits.getMaxBytes()) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "audio data exceeds the decode limit");
        }
        List<TrackPlayback.Track> catalog = new ArrayList<TrackPlayback.Track>();
        PcmSource source = null;
        ByteSource probe = openReader(data);
        try {
            if (TRACK_DECODER != null && WebmFile.looksLikeEbmlSource(probe)) {
                source = openWebm(data, WebmFile.parseSource(probe), limits, selection, catalog, false);
            } else if (Mp4File.looksLikeMp4Source(probe)) {
                Mp4File file = Mp4File.parseSource(probe);
                if (protection != null && file.hasSupportedProtection()) {
                    protection.protectedTrack(file.protectionHeaders());
                }
                source = openMp4(data, file, selection, catalog, protection);
            } else if (TRACK_DECODER != null && Bytes.matches(probe, 0, "OggS")) {
                source = openOgg(data, probe, mime, limits, selection, catalog);
            }
        } catch (ByteSourceException e) {
            throw e.toMediaException();
        } finally {
            probe.close();
        }
        if (source == null) {
            source = AudioDecoders.openMedia(data, mime, limits);
            catalog.add(new TrackPlayback.Track("", false, "", "", "", true));
        }
        selection.publish(catalog);
        return source;
    }

    /** Uses indexed WebM audio entries, preserving their position for video playback.
     * 색인된 WebM 오디오 항목을 사용하며 영상 재생에서는 트랙 위치도 보존한다.
     * @param data encoded file / 인코딩 파일
     * @param file WebM index with audio packet offsets / 오디오 패킷 위치가 있는 WebM 색인
     * @param limits decode limits / 복호 한도
     * @param selection player selection / 재생기 선택
     * @param catalog destination track list / 메타데이터를 넣을 목록
     * @param offsets apply absolute WebM start timestamps / WebM 시작 시각을 반영할지 여부
     * @return PCM source or null if there is no supported audio / PCM 소스 또는 지원 오디오가 없으면 null
     * @throws MediaException if opening a supported track fails / 지원 트랙을 열 수 없으면 */
    public static PcmSource openWebm(MediaData data, WebmFile file, DecodeLimits limits, TrackPlayback selection,
            List<TrackPlayback.Track> catalog, boolean offsets) throws MediaException {
        // 영상만 재생하는 구성에서는 선택 오디오 트랙을 열지 않는다.
        if (TRACK_DECODER == null) {
            return null;
        }
        List<Input> inputs = new ArrayList<Input>();
        try {
            for (WebmFile.Track track : file.getTracks()) { // 재생할 수 있는 오디오 트랙의 복호기만 연다.
                String codec = track.getCodecId();
                if (track.getType() != 2 || !track.isEnabled() || track.hasContentEncodings() || track.getFrameCount() == 0
                        || (!"A_OPUS".equals(codec) && !"A_VORBIS".equals(codec))) {
                    continue;
                }
                checkTrackCount(inputs);
                ByteSource reader = openReader(data);
                boolean opened = false;
                try {
                    PcmSource source = TRACK_DECODER.openWebm(reader, track, limits);
                    inputs.add(new Input(Integer.toString(track.getNumber()), track.getName(), track.getLanguage(),
                            track.isDefaultTrack(), offsets ? track.getTime(0) : 0L, source));
                    opened = true;
                } finally {
                    if (!opened) {
                        reader.close();
                    }
                }
            }
            return combine(inputs, selection, catalog, offsets);
        } finally {
            closeRemaining(inputs);
        }
    }

    /** Opens all supported audio sample tables from ISO base media. / ISO 기본 미디어에서 지원 오디오 샘플 표를 연다.
     * @param data completed input / 완성 입력
     * @param file parsed MP4 index / 해석한 MP4 색인
     * @param selection player selection / 재생기 선택
     * @param catalog destination track list / 메타데이터를 넣을 목록
     * @return PCM source or null / PCM 소스 또는 null
     * @throws MediaException if a supported track is invalid / 지원 트랙이 올바르지 않으면 */
    private static PcmSource openMp4(MediaData data, Mp4File file, TrackPlayback selection,
            List<TrackPlayback.Track> catalog, MediaProtection protection) throws MediaException {
        if (TRACK_DECODER == null) {
            return null;
        }
        List<Input> inputs = new ArrayList<Input>();
        try {
            for (Mp4Track track : file.getTracks()) { // AAC 등 기본 배포가 지원하지 않는 형식에는 복호기를 열지 않는다.
                if (!"soun".equals(track.getHandler()) || !"fLaC".equals(track.getFormat())) {
                    continue;
                }
                checkTrackCount(inputs);
                ByteSource reader = openReader(data);
                boolean opened = false;
                try {
                    PcmSource source = TRACK_DECODER.openMp4(reader, track, protection);
                    inputs.add(new Input(unsignedId(track.getId()), track.getLabel(), track.getLanguage(), false, 0, source));
                    opened = true;
                } finally {
                    if (!opened) {
                        reader.close();
                    }
                }
            }
            return combine(inputs, selection, catalog, false);
        } finally {
            closeRemaining(inputs);
        }
    }

    /** Opens simultaneous logical streams of an Ogg link. / 첫 Ogg 링크에서 동시에 재생하는 논리 스트림을 연다.
     * @param data complete file / 완성 파일
     * @param probe borrowed container reader / 빌린 컨테이너 판독기
     * @param mime MIME hint / MIME 힌트
     * @param limits decode limits / 복호 한도
     * @param selection player selection / 재생기 선택
     * @param catalog destination track list / 메타데이터를 넣을 목록
     * @return selected PCM source or null / 선택 PCM 소스 또는 null
     * @throws MediaException if a supported stream is invalid / 지원 스트림이 올바르지 않으면 */
    private static PcmSource openOgg(MediaData data, ByteSource probe, String mime, DecodeLimits limits,
            TrackPlayback selection, List<TrackPlayback.Track> catalog) throws MediaException {
        List<OggStream> streams = OggReader.scanSource(probe).getStreams();
        int initial = Math.min(streams.size(), OggReader.sniffSourceCodecs(probe).size());
        List<Integer> supported = new ArrayList<Integer>();
        for (int i = 0; i < initial; i++) { // 뒤에 이어지는 체인 링크와 처음부터 동시에 들어 있는 스트림을 구분한다.
            String codec = streams.get(i).getCodec();
            if ("opus".equals(codec) || "vorbis".equals(codec) || "flac".equals(codec)) {
                supported.add(Integer.valueOf(i));
            }
        }
        if (supported.size() == 1) {
            OggStream stream = streams.get(supported.get(0).intValue());
            PcmSource pcm = AudioDecoders.openMedia(data, mime, limits);
            catalog.add(new TrackPlayback.Track(unsignedId(stream.getSerial()), false, "", "", "", true));
            return pcm;
        }
        List<Input> inputs = new ArrayList<Input>();
        try {
            for (Integer index : supported) { // 각 논리 스트림을 독립적으로 탐색하고 복호한다.
                checkTrackCount(inputs);
                ByteSource reader = openReader(data);
                boolean opened = false;
                try {
                    OggStream stream = OggReader.scanSource(reader).getStreams().get(index.intValue());
                    PcmSource pcm = TRACK_DECODER.openOgg(reader, stream);
                    inputs.add(new Input(unsignedId(stream.getSerial()), "", "", false, 0, pcm));
                    opened = true;
                } finally {
                    if (!opened) {
                        reader.close();
                    }
                }
            }
            return combine(inputs, selection, catalog, false);
        } finally {
            closeRemaining(inputs);
        }
    }

    /** Builds the catalog and combines PCM sources on the same timeline. / 메타데이터 목록을 채우고 PCM 소스를 같은 시간축에 합친다.
     * @param inputs opened tracks / 연 트랙
     * @param selection player selection / 재생기 선택
     * @param catalog destination track list / 메타데이터를 넣을 목록
     * @param offsets whether to preserve timeline offsets for one track / 트랙 하나에서도 시간축 시작점을 반영할지 여부
     * @return combined PCM source or null / 공통 PCM 소스 또는 null
     * @throws MediaException if a decoder has no compatible timeline / 복호기의 시간축이 호환되지 않으면 */
    private static PcmSource combine(List<Input> inputs, TrackPlayback selection, List<TrackPlayback.Track> catalog, boolean offsets)
            throws MediaException {
        if (inputs.isEmpty()) {
            return null;
        }
        Input chosen = inputs.get(0);
        for (Input input : inputs) { // 명시적으로 기본 후보인 첫 트랙을 찾는다.
            if (input.preferred) {
                chosen = input;
                break;
            }
        }
        for (Input input : inputs) { // 컨테이너 순서대로 메타데이터를 공개한다.
            catalog.add(new TrackPlayback.Track(input.id, false, "", input.label, input.language, input == chosen));
        }
        if (inputs.size() == 1 && !offsets) {
            PcmSource source = chosen.source;
            chosen.source = null;
            return source;
        }
        TrackAudioMix mix = new TrackAudioMix(selection, chosen.source.getSampleRate());
        boolean success = false;
        try {
            for (Input input : inputs) { // 믹스가 맡은 복호기의 소유권을 이전한다.
                mix.add(input.id, input.source, input.start);
                input.source = null;
            }
            success = true;
            return mix;
        } finally {
            if (!success) {
                mix.close();
            }
        }
    }

    /** Releases PCM inputs that have not been transferred. / 소유권을 넘기지 않은 PCM 입력을 닫는다.
     * @param inputs owned track records / 소유 트랙 레코드 */
    private static void closeRemaining(List<Input> inputs) {
        for (Input input : inputs) { // 복호기 열기 도중 실패한 경우 기존 입력도 해제한다.
            if (input.source != null) {
                input.source.close();
            }
        }
    }

    /** Limits the number of parallel decoders. / 동시에 열 복호기 수를 제한한다.
     * @param inputs opened tracks / 연 트랙
     * @throws MediaException if the next track exceeds the limit / 다음 트랙이 한도를 넘으면 */
    private static void checkTrackCount(List<Input> inputs) throws MediaException {
        if (inputs.size() >= MAX_TRACKS) {
            throw new MediaException(MediaException.Kind.TOO_LARGE, "too many playable audio tracks");
        }
    }

    /** Opens an independent reader and reports transport failures as media errors. / 독립 판독기를 열고 입력 오류를 미디어 오류로 전달한다.
     * @param data completed data / 완성 데이터
     * @return seekable reader / 탐색 가능한 판독기
     * @throws MediaException if the reader is unavailable / 판독기를 열 수 없으면 */
    private static ByteSource openReader(MediaData data) throws MediaException {
        try {
            return data.open();
        } catch (IOException e) {
            throw new MediaException(MediaException.Kind.ACCESS_FAILED, "cannot open media tracks", e);
        }
    }

    /** Formats an unsigned container identifier using Java 6 arithmetic. / Java 6 연산으로 부호 없는 컨테이너 식별자를 만든다.
     * @param value identifier bits / 식별자 비트
     * @return decimal identifier / 십진수 식별자 */
    private static String unsignedId(int value) {
        return Long.toString(value & 0xFFFFFFFFL);
    }
}
