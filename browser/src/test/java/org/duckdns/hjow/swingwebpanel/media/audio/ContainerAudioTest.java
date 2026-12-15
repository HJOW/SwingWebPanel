package org.duckdns.hjow.swingwebpanel.media.audio;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.audio.testkit.AudioKit;
import org.duckdns.hjow.swingwebpanel.media.playback.TrackPlayback;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Compares independent streams, output mixing and container track metadata.
 * 독립 스트림, 출력 혼합 및 컨테이너 트랙 메타데이터를 대조한다. */
public class ContainerAudioTest {
    /** Reads a generated container fixture. / 생성한 컨테이너 시험 파일을 읽는다.
     * @param path path within media/audio / media/audio 안의 경로
     * @return encoded data / 인코딩 데이터
     * @throws Exception if the fixture is missing or unreadable / 시험 파일이 없거나 읽을 수 없으면 */
    private static MediaData data(String path) throws Exception {
        InputStream input = ContainerAudioTest.class.getResourceAsStream("/media/audio/" + path);
        if (input == null) {
            throw new AssertionError("missing fixture: " + path);
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] bytes = new byte[4096];
            int read;
            while ((read = input.read(bytes)) >= 0) { // 인코딩 파일을 끝까지 읽는다.
                out.write(bytes, 0, read);
            }
            return MediaData.of(out.toByteArray());
        } finally {
            input.close();
        }
    }

    /** Independently decoded FLAC tracks match at every sample. / 독립 복호한 FLAC 트랙과 모든 표본이 일치한다.
     * @throws Exception on decode or verification failure / 복호나 검증이 실패하면 */
    public void testMp4FlacTracksMatchIndependentPcmAndMix() throws Exception {
        MediaData data = data("flac/dual-tracks.mp4");
        TrackPlayback playback = new TrackPlayback();
        PcmSource source = ContainerAudio.open(data, "audio/mp4", DecodeLimits.DEFAULT, playback);
        try {
            List<TrackPlayback.Track> tracks = playback.tracks();
            Check.equal(2, tracks.size(), "both FLAC sample tables were found");
            Check.equal("1:eng:First", tracks.get(0).id + ":" + tracks.get(0).language + ":" + tracks.get(0).label, "first track");
            Check.equal("2:kor:Second", tracks.get(1).id + ":" + tracks.get(1).language + ":" + tracks.get(1).label, "second track");
            byte[] first = AudioKit.readAll(source);
            Check.equal("818974c69246a23526e814a09822e0873825085609e6e23a3150fe1b6890338b", hash(first), "FFmpeg PCM for 440 Hz");
            playback.choose(Collections.singleton("2"), null);
            source.seekToFrame(0);
            byte[] second = AudioKit.readAll(source);
            Check.equal("2e784e13ec48ebd85a5ea8d7855c933141163d480e4e3d4e206a3f7db747f0ee", hash(second), "FFmpeg PCM for 880 Hz");
            playback.choose(new HashSet<String>(Arrays.asList("1", "2")), null);
            source.seekToFrame(1700);
            byte[] both = AudioKit.readAll(source);
            for (int i = 0; i < both.length / 2; i++) { // 탐색한 위치부터 두 활성 트랙을 표본 단위로 더한다.
                Check.equal(sample(first, i + 1700) + sample(second, i + 1700), sample(both, i), "both channels at frame " + i);
            }
            playback.choose(Collections.<String>emptySet(), null);
            source.seekToFrame(1700);
            byte[] silent = AudioKit.readAll(source);
            Check.equal(both.length, silent.length, "same timeline after disabling both tracks");
            Check.isTrue(Arrays.equals(new byte[silent.length], silent), "all disabled tracks are silent");
        } finally {
            source.close();
            data.release();
        }
    }

    /** Checks the two distinct WebM audio tracks in one resource. / 한 WebM 리소스의 서로 다른 오디오 트랙 둘을 확인한다.
     * @throws Exception on decode or verification failure / 복호나 검증이 실패하면 */
    public void testWebmAudioTrackSelection() throws Exception {
        verifyDifferentTones("webm/dual-tracks.webm", "audio/webm", "3", "en", "4", "ko");
    }

    /** Checks multiplexed Ogg tracks independently of sequential Opus links. / 다중화 Ogg 트랙을 순차 Opus 링크와 따로 확인한다.
     * @throws Exception on decode or verification failure / 복호나 검증이 실패하면 */
    public void testOggAudioTrackSelection() throws Exception {
        verifyDifferentTones("opus/dual-tracks.ogg", "audio/ogg", null, "", null, "");
    }

    /** Compares the number of rising zero crossings after seeking to the same time.
     * 같은 재생 위치로 옮긴 뒤 음수에서 양수로 바뀌는 횟수를 비교한다.
     * @param path fixture path / 시험 파일 경로
     * @param mime media type / 미디어 유형
     * @param firstId expected first ID or null / 첫 트랙 ID 또는 null
     * @param firstLanguage expected first language / 첫 언어
     * @param secondId expected second ID or null / 두 번째 트랙 ID 또는 null
     * @param secondLanguage expected second language / 두 번째 언어
     * @throws Exception on decode or verification failure / 복호나 검증이 실패하면 */
    private static void verifyDifferentTones(String path, String mime, String firstId, String firstLanguage, String secondId,
            String secondLanguage) throws Exception {
        MediaData data = data(path);
        TrackPlayback playback = new TrackPlayback();
        PcmSource source = ContainerAudio.open(data, mime, DecodeLimits.DEFAULT, playback);
        try {
            List<TrackPlayback.Track> tracks = playback.tracks();
            Check.equal(2, tracks.size(), "two playable streams");
            Check.isTrue(!tracks.get(0).id.equals(tracks.get(1).id), "the streams have distinct resource identifiers");
            if (firstId != null) {
                Check.equal(firstId, tracks.get(0).id, "first track identifier");
                Check.equal(secondId, tracks.get(1).id, "second track identifier");
            }
            Check.equal(firstLanguage, tracks.get(0).language, "first language");
            Check.equal(secondLanguage, tracks.get(1).language, "second language");
            source.seekToFrame(4800);
            int first = crossings(source);
            playback.choose(Collections.singleton(tracks.get(1).id), null);
            source.seekToFrame(4800);
            int second = crossings(source);
            Check.isTrue(first >= 17 && first <= 20 && second >= 36 && second <= 39, "expected tones, got " + first + " and " + second);
        } finally {
            source.close();
            data.release();
        }
    }

    /** Counts rising crossings in the next block of mono PCM. / 다음 모노 PCM 블록의 상승 영점 교차를 센다.
     * @param source PCM source / PCM 소스
     * @return number of inter-sample sign transitions / 표본 사이 부호 전환 횟수
     * @throws Exception if decoding fails / 복호가 실패하면 */
    private static int crossings(PcmSource source) throws Exception {
        byte[] data = new byte[4096];
        Check.equal(data.length, source.read(data, 0, data.length), "one complete PCM block");
        int result = 0;
        for (int i = 1; i < data.length / 2; i++) { // 표본 두 개 사이의 상승 전환을 센다.
            if (sample(data, i - 1) <= 0 && sample(data, i) > 0) {
                result++;
            }
        }
        return result;
    }

    /** Reads one signed PCM16 sample. / 부호 있는 PCM16 표본 하나를 읽는다.
     * @param pcm little-endian PCM / 리틀 엔디언 PCM
     * @param at sample index / 표본 인덱스
     * @return sample / 표본 */
    private static int sample(byte[] pcm, int at) {
        return (short) ((pcm[at * 2] & 255) | (pcm[at * 2 + 1] << 8));
    }

    /** Computes a compact representation of a full PCM comparison. / PCM 전체를 비교할 해시를 계산한다.
     * @param pcm decoded samples / 복호 표본
     * @return SHA-256 in hexadecimal / SHA-256 16진 문자열
     * @throws Exception if the digest is unavailable / 해시 알고리즘을 사용할 수 없으면 */
    private static String hash(byte[] pcm) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(pcm);
        StringBuilder out = new StringBuilder();
        for (byte value : digest) { // 바이트별 두 자리 16진수로 변환한다.
            out.append(Character.forDigit((value >>> 4) & 15, 16));
            out.append(Character.forDigit(value & 15, 16));
        }
        return out.toString();
    }
}
