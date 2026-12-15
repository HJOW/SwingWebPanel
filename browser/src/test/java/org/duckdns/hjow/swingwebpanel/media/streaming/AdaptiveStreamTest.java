package org.duckdns.hjow.swingwebpanel.media.streaming;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.playback.TrackPlayback;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies that manifest loading publishes real playable fragments and handles transport state. / 매니페스트 판독이 실제 재생 조각을 전달하고 전송 상태를 처리하는지 검증한다. */
public class AdaptiveStreamTest {
    /** Test playlist and segment origin. / 시험 플레이리스트와 세그먼트의 오리진. */
    private static final String SITE = "https://play.example/nested/";

    /** Checks ranged HLS, actual FLAC PCM and codec filtering. / 범위 HLS, 실제 FLAC PCM과 코덱 필터링을 확인한다. */
    public void testRangedHlsMasterAndPcm() throws Exception {
        byte[] all = encoded();
        List<MediaSegments.Segment> units = MediaSegments.create(false).append(all);
        int init = units.get(0).length();
        int first = units.get(1).length();
        Fixture source = new Fixture();
        source.add("flac.m3u8", "#EXTM3U\n#EXT-X-TARGETDURATION:2\n#EXT-X-MAP:URI=\"all.mp4\",BYTERANGE=\"" + init + "@0\"\n"
                + "#EXTINF:0.256,\n#EXT-X-BYTERANGE:" + first + "@" + init + "\nall.mp4\n#EXTINF:0.794,\n#EXT-X-BYTERANGE:"
                + (all.length - init - first) + "\nall.mp4\n#EXT-X-ENDLIST\n");
        source.assets.put(SITE + "all.mp4", all);
        AdaptiveStream.load(AdaptiveFormat.HLS, response("master.m3u8", "#EXTM3U\n"
                + "#EXT-X-STREAM-INF:BANDWIDTH=64000,CODECS=\"mp4a.40.2\"\naac.m3u8\n"
                + "#EXT-X-STREAM-INF:BANDWIDTH=96000,CODECS=\"fLaC\"\nflac.m3u8\n"), source, null);
        Check.isTrue(!source.requests.contains(SITE + "aac.m3u8:0:-1"), "unsupported AAC variant is skipped");
        Check.isTrue(source.requests.contains(SITE + "all.mp4:" + (init + first) + ":" + (all.length - init - first)), "implicit media range");
        checkPcm(source, 50400);
    }

    /** Checks decryption of a live HLS AES-128 segment and skipping duplicate sequence numbers. / 실시간 HLS AES-128 복호와 중복 순번 생략을 확인한다. */
    public void testEncryptedHlsReload() throws Exception {
        List<MediaSegments.Segment> units = MediaSegments.create(false).append(encoded());
        byte[] key = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15};
        byte[] firstIv = new byte[16];
        firstIv[15] = 9;
        Fixture source = new Fixture();
        String declarations = "#EXTM3U\n#EXT-X-TARGETDURATION:1\n#EXT-X-MEDIA-SEQUENCE:9\n#EXT-X-MAP:URI=\"init.mp4\"\n"
                + "#EXT-X-KEY:METHOD=AES-128,URI=\"key.bin\"\n#EXTINF:0.256,\nfirst.m4s\n";
        source.add("event.m3u8", declarations + "#EXT-X-KEY:METHOD=NONE\n#EXTINF:0.256,\nsecond.m4s\n#EXT-X-ENDLIST\n");
        source.assets.put(SITE + "init.mp4", units.get(0).bytes());
        source.assets.put(SITE + "first.m4s", encrypt(units.get(1).bytes(), key, firstIv));
        source.assets.put(SITE + "second.m4s", units.get(2).bytes());
        source.assets.put(SITE + "key.bin", key);
        AdaptiveStream.load(AdaptiveFormat.HLS, response("event.m3u8", declarations), source, null);
        Check.equal(1, java.util.Collections.frequency(source.requests, SITE + "first.m4s:0:-1"), "one request for first live sequence");
        Check.equal(1, java.util.Collections.frequency(source.requests, SITE + "init.mp4:0:-1"), "map retained across playlist reload");
        Check.isTrue(source.livePublished, "live input was published before end");
        checkPcm(source, 24576);
    }

    /** Checks actual DASH SegmentTemplate playback and container range mapping. / DASH SegmentTemplate의 실제 재생과 컨테이너 시각 대응을 확인한다. */
    public void testDashTemplatePcm() throws Exception {
        List<MediaSegments.Segment> units = MediaSegments.create(false).append(encoded());
        Fixture source = new Fixture();
        source.assets.put(SITE + "header.mp4", units.get(0).bytes());
        for (int i = 1; i < units.size(); i++) { // 템플릿 번호 순서대로 시험 조각을 전송 경로에 넣는다.
            source.assets.put(SITE + "tone-" + (i + 9) + ".m4s", units.get(i).bytes());
        }
        AdaptiveStream.load(AdaptiveFormat.DASH, response("video.mpd",
                "<MPD xmlns='urn:mpeg:dash:schema:mpd:2011' mediaPresentationDuration='PT1.05S'><Period>"
                + "<AdaptationSet mimeType='audio/mp4' codecs='fLaC'><SegmentTemplate timescale='8000' startNumber='10'"
                + " duration='2048' initialization='header.mp4' media='tone-$Number$.m4s'/>"
                + "<Representation id='tone' bandwidth='64000'/></AdaptationSet></Period></MPD>"), source, null);
        Check.equal(Integer.valueOf(units.size()), Integer.valueOf(source.requests.size()), "init plus each numbered fragment");
        checkPcm(source, 50400);
    }

    /** Verifies that a packed MP3 media playlist uses a supported standalone decoder. / 패킹된 MP3 미디어 목록이 지원 독립 복호기를 사용하는지 검증한다. */
    public void testPackedHlsMp3() throws Exception {
        Fixture source = new Fixture();
        source.assets.put(SITE + "music.mp3", fixture("/media/audio/mp3/mp3_cbr16_8000_mono.mp3"));
        AdaptiveStream.load(AdaptiveFormat.HLS, response("music.m3u8", "#EXTM3U\n#EXT-X-TARGETDURATION:4\n"
                + "#EXTINF:4,\nmusic.mp3\n#EXT-X-ENDLIST\n"), source, null);
        Check.isTrue(source.input.isEnded() && source.input.duration() > 0, "standalone audio is indexed");
        StreamingPlayback pcm = new StreamingPlayback(source.input, null, new TrackPlayback(), DecodeLimits.DEFAULT);
        try {
            Check.isTrue(pcm.read(new byte[4096], 0, 4096) > 0, "packed MP3 reaches PCM");
        } finally {
            pcm.close();
        }
    }

    /** Verifies a cancelled worker stops before fetching any media. / 취소한 작업자가 미디어를 가져오기 전에 중지하는지 확인한다. */
    public void testCancelledBeforeFetch() throws Exception {
        Fixture source = new Fixture();
        source.cancelled = true;
        try {
            AdaptiveStream.load(AdaptiveFormat.HLS, response("music.m3u8", "#EXTM3U\n#EXT-X-TARGETDURATION:1\n"
                    + "#EXTINF:1,\nnever.mp3\n#EXT-X-ENDLIST\n"), source, null);
            throw new AssertionError("Cancelled manifest loaded");
        } catch (MediaException expected) {
            Check.equal(MediaException.Kind.CANCELLED, expected.getKind(), "worker stopped");
            Check.equal(0, source.requests.size(), "transport was not opened");
        }
    }

    /** Records range requests and independently supplies the requested byte slices. / 범위 요청을 기록하며 요청된 바이트 조각을 독립적으로 공급한다. */
    private static final class Fixture implements AdaptiveStream.Transport {
        /** Test response bytes indexed by resolved address. / 해석 주소로 색인한 시험 응답 바이트. */
        final Map<String, byte[]> assets = new HashMap<String, byte[]>();
        /** Observed addresses and byte ranges. / 확인한 주소와 바이트 범위. */
        final List<String> requests = new ArrayList<String>();
        /** Last output playback input. / 마지막 출력 재생 입력. */
        StreamingInput input;
        /** Whether a live, unfinished state was published. / 끝나지 않은 실시간 상태를 공개했는지 여부. */
        boolean livePublished;
        /** Fixture cancellation state. / 시험 취소 상태. */
        boolean cancelled;

        /** Adds a textual manifest. / 텍스트 매니페스트를 추가한다. */
        void add(String path, String content) throws Exception {
            assets.put(SITE + path, content.getBytes("UTF-8"));
        }

        /** Records and responds to one requested range. / 요청 범위를 기록하고 그 응답을 전달한다. */
        public AdaptiveStream.Response fetch(String url, long offset, long length, int limit) throws MediaException {
            requests.add(url + ":" + offset + ":" + length);
            byte[] bytes = assets.get(url);
            if (bytes == null) {
                throw new MediaException(MediaException.Kind.ACCESS_FAILED, url);
            }
            byte[] data = length < 0 ? bytes.clone() : Arrays.copyOfRange(bytes, (int) offset, (int) (offset + length));
            return new AdaptiveStream.Response(url, data);
        }

        /** Reports fixture cancellation. / 시험 취소 상태를 알린다. */
        public boolean isCancelled() {
            return cancelled;
        }

        /** Accepts each new playback snapshot. / 각 새 재생 스냅샷을 받는다. */
        public void published(StreamingInput updated) {
            input = updated;
            livePublished |= !updated.isEnded() && updated.duration() == Double.POSITIVE_INFINITY;
        }
    }

    /** Checks the complete PCM timeline and the original 620-Hz signal. / 전체 PCM 시간축과 원본 620Hz 신호를 검증한다. */
    private static void checkPcm(Fixture source, int frames) throws Exception {
        Check.isTrue(source.input != null && source.input.isEnded(), "complete playback input");
        TrackPlayback selection = new TrackPlayback();
        StreamingPlayback pcm = new StreamingPlayback(source.input, null, selection, DecodeLimits.DEFAULT);
        try {
            Check.equal(Long.valueOf(frames), Long.valueOf(pcm.getFrameCount()), "playable frame count");
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] block = new byte[4096];
            int length;
            while ((length = pcm.read(block, 0, block.length)) >= 0) { // 버퍼에서 연속된 스테레오 PCM을 끝까지 읽는다.
                Check.isTrue(length > 0, "no missing coded media within fixture");
                output.write(block, 0, length);
            }
            byte[] audio = output.toByteArray();
            Check.equal(frames * 4, audio.length, "PCM size");
            int crossings = 0;
            for (int i = 4; i < 9600; i += 4) { // 첫 채널에서 50ms 동안의 상승 영점 교차를 센다.
                int before = (short) ((audio[i - 4] & 255) | audio[i - 3] << 8);
                int now = (short) ((audio[i] & 255) | audio[i + 1] << 8);
                if (before <= 0 && now > 0) {
                    crossings++;
                }
            }
            Check.isTrue(crossings >= 30 && crossings <= 32, "620 Hz test tone reaches the player");
        } finally {
            pcm.close();
        }
    }

    /** Creates the response for a text manifest. / 텍스트 매니페스트 응답을 만든다. */
    private static AdaptiveStream.Response response(String path, String text) throws Exception {
        return new AdaptiveStream.Response(SITE + path, text.getBytes("UTF-8"));
    }

    /** Encrypts an HLS fragment using the independent JRE AES implementation. / 독립 JRE AES로 HLS 조각을 암호화한다. */
    private static byte[] encrypt(byte[] data, byte[] key, byte[] iv) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new IvParameterSpec(iv));
        return cipher.doFinal(data);
    }

    /** Reads the existing 620-Hz fragmented FLAC fixture. / 기존 620Hz 조각화 FLAC 시험 자료를 읽는다. */
    private static byte[] encoded() throws Exception {
        return fixture("/media/audio/flac/stream-fragments.mp4");
    }

    /** Reads the named audio fixture. / 지정한 오디오 시험 파일을 읽는다. */
    private static byte[] fixture(String path) throws Exception {
        InputStream resource = AdaptiveStreamTest.class.getResourceAsStream(path);
        Check.notNull(resource, "adaptive media fixture");
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] bytes = new byte[4096];
            int count;
            while ((count = resource.read(bytes)) >= 0) { // 파일을 끝까지 읽는다.
                output.write(bytes, 0, count);
            }
            return output.toByteArray();
        } finally {
            resource.close();
        }
    }
}
