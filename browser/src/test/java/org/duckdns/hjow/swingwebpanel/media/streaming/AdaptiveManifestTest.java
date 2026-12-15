package org.duckdns.hjow.swingwebpanel.media.streaming;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests HLS and DASH manifest addressing before any media request is made. / 미디어 요청 전 HLS와 DASH 매니페스트 주소 지정을 검증한다. */
public class AdaptiveManifestTest {
    /** Redirected HLS playlist location. / 리디렉션된 HLS 플레이리스트 위치. */
    private static final String HLS = "https://media.example/live/path/list.m3u8";
    /** Redirected DASH MPD location. / 리디렉션된 DASH MPD 위치. */
    private static final String DASH = "https://media.example/live/path/stream.mpd";
    /** Opening DASH element with its namespace. / 이름 공간을 포함한 MPD 시작 요소. */
    private static final String MPD = "<MPD xmlns='urn:mpeg:dash:schema:mpd:2011' ";

    /** Checks bandwidth, codec lists, quotes and alternate audio in a Master Playlist. / 마스터 플레이리스트의 전송률, 코덱 목록, 인용과 대체 오디오를 확인한다. */
    public void testHlsVariantsAndRenditions() throws Exception {
        HlsManifest master = hls("#EXTM3U\n#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"sound\",NAME=\"Kim, mono\",DEFAULT=YES,URI=\"../mono.m3u8\"\n"
                + "#EXT-X-STREAM-INF:BANDWIDTH=800000,CODECS=\"avc1.4d401e,mp4a.40.2\",RESOLUTION=640x360,AUDIO=\"sound\"\nhi.m3u8\n"
                + "#EXT-X-STREAM-INF:BANDWIDTH=80000,CODECS=\"fLaC\"\naudio/low.m3u8\n");
        Check.equal(2, master.variants.size(), "Master choices");
        Check.equal("avc1.4d401e,mp4a.40.2", master.variants.get(0).codecs, "quoted comma");
        Check.isTrue(master.variants.get(0).video && master.audio.get(0).preferred, "video information and audio default");
        Check.equal("https://media.example/live/mono.m3u8", master.audio.get(0).url, "media rendition URL");
        Check.equal("https://media.example/live/path/audio/low.m3u8", master.variants.get(1).url, "relative variant URL");
    }

    /** Checks ranges, explicit and implicit IVs, map scope and live sequence. / 범위, 명시·암묵 IV, 맵 범위 및 실시간 순번을 확인한다. */
    public void testHlsMapEncryptionAndRanges() throws Exception {
        HlsManifest list = hls("#EXTM3U\r\n#EXT-X-VERSION:7\r\n#EXT-X-TARGETDURATION:2\r\n#EXT-X-MEDIA-SEQUENCE:29\r\n"
                + "#EXT-X-DISCONTINUITY-SEQUENCE:5\r\n#EXT-X-KEY:METHOD=AES-128,URI=\"/key\",IV=0xABC\r\n"
                + "#EXT-X-MAP:URI=\"all.mp4\",BYTERANGE=\"150@0\"\r\n#EXT-X-KEY:METHOD=AES-128,URI=\"/key\"\r\n"
                + "#EXTINF:1.25,\r\n#EXT-X-BYTERANGE:293@150\r\nall.mp4\r\n#EXT-X-DISCONTINUITY\r\n"
                + "#EXT-X-KEY:METHOD=NONE\r\n#EXTINF:2.1,\r\n#EXT-X-BYTERANGE:412\r\nall.mp4\r\n");
        HlsManifest.Segment first = list.segments.get(0);
        HlsManifest.Segment second = list.segments.get(1);
        Check.isTrue(list.live, "playlist can reload until ENDLIST");
        Check.equal(Long.valueOf(29), Long.valueOf(first.sequence), "media sequence");
        Check.equal(Long.valueOf(443), Long.valueOf(second.resource.start), "implicit byte range");
        Check.equal(Long.valueOf(6), Long.valueOf(second.discontinuity), "discontinuity sequence");
        Check.equal(null, second.key, "METHOD=NONE clears the inherited envelope");
        Check.isTrue(first.initialization == second.initialization, "map persists across key changes");
        Check.equal("https://media.example/key", first.key.url, "origin-relative key URI");
        Check.equal(29, first.key.iv(first.sequence)[15] & 255, "media sequence forms the lower IV bytes");
        byte[] expected = new byte[16];
        expected[14] = 0x0a;
        expected[15] = (byte) 0xbc;
        Check.isTrue(Arrays.equals(expected, first.initialization.key.iv(0)), "explicit map IV is left padded");
    }

    /** Rejects invalid ranges, integer overflow and encrypted maps without an IV. / 잘못된 범위, 정수 오버플로와 IV 없는 암호화 맵을 거부한다. */
    public void testRejectedHlsDeclarations() throws Exception {
        badHls("#EXTM3U\n#EXT-X-TARGETDURATION:2\n#EXTINF:2,\n#EXT-X-BYTERANGE:900\na.mp4\n");
        badHls("#EXTM3U\n#EXT-X-TARGETDURATION:2\n#EXTINF:2,\n#EXT-X-BYTERANGE:2@9223372036854775807\na.mp4\n");
        badHls("#EXTM3U\n#EXT-X-TARGETDURATION:1\n#EXT-X-KEY:METHOD=AES-128,URI=\"key.bin\"\n#EXT-X-MAP:URI=\"header.mp4\"\n");
        badHls("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1,CODECS=\"fLaC\",BANDWIDTH=2\na.m3u8\n");
        badHls("\ufeff#EXTM3U\n#EXT-X-TARGETDURATION:2\n");
    }

    /** Checks inherited BaseURL, SegmentTemplate, zero-padded numbers and negative repeat. / 상속 BaseURL, SegmentTemplate, 앞자리 0과 음수 반복을 확인한다. */
    public void testDashTemplateAndTimeline() throws Exception {
        DashManifest result = dash(MPD + "mediaPresentationDuration='PT3S'><BaseURL>../batch/</BaseURL>"
                + "<Period start='PT1S' duration='PT2S'><BaseURL>period/</BaseURL>"
                + "<AdaptationSet contentType='audio' mimeType='audio/mp4' codecs='flac'><BaseURL>sound/</BaseURL>"
                + "<SegmentTemplate timescale='1000' presentationTimeOffset='4000' initialization='init-$RepresentationID$.mp4'"
                + " media='part-$Number%04d$-$Time$-$$.m4s' startNumber='21'><SegmentTimeline>"
                + "<S t='4000' d='500' r='-1'/><S t='5500' d='500'/></SegmentTimeline></SegmentTemplate>"
                + "<Representation id='tone' bandwidth='60000'><BaseURL>track/</BaseURL><SegmentTemplate startNumber='7'/></Representation>"
                + "</AdaptationSet></Period></MPD>", 0);
        DashManifest.Representation track = result.periods.get(0).representations.get(0);
        String base = "https://media.example/live/batch/period/sound/track/";
        Check.equal(4, track.segments.size(), "bounded negative repeat");
        Check.equal("audio/mp4", track.mime, "inherited MIME");
        Check.equal("flac", track.codecs, "inherited codec");
        Check.equal(base + "init-tone.mp4", track.initialization.url, "layered BaseURL");
        Check.equal(base + "part-0007-4000-$.m4s", track.segments.get(0).resource.url, "first template reference");
        Check.equal(base + "part-0010-5500-$.m4s", track.segments.get(3).resource.url, "last template reference");
        Check.equal(Double.valueOf(-3), Double.valueOf(track.offset), "media to presentation offset");
    }

    /** Checks explicit URL ranges and period duration inference. / 명시적 URL 범위와 구간 길이 추론을 확인한다. */
    public void testDashListsAndPeriodEnd() throws Exception {
        DashManifest result = dash(MPD + "mediaPresentationDuration='PT4S'><Period>"
                + "<AdaptationSet mimeType='audio/mp4'><SegmentList duration='2' timescale='2'>"
                + "<Initialization sourceURL='all.mp4' range='0-99'/><SegmentURL media='all.mp4' mediaRange='100-299'/>"
                + "<SegmentURL media='all.mp4' mediaRange='300-499'/></SegmentList><Representation id='a'/></AdaptationSet></Period>"
                + "<Period start='PT2S'><AdaptationSet mimeType='audio/mp4'><Representation id='b'><BaseURL>whole.mp4</BaseURL>"
                + "<SegmentBase indexRange='400-499'/></Representation></AdaptationSet></Period></MPD>", 0);
        DashManifest.Period first = result.periods.get(0);
        Check.equal(Double.valueOf(2), Double.valueOf(first.duration), "period duration inferred from next start");
        DashManifest.Representation track = first.representations.get(0);
        Check.equal(Long.valueOf(100), Long.valueOf(track.initialization.length), "inclusive initialization range");
        Check.equal(Long.valueOf(300), Long.valueOf(track.segments.get(1).resource.start), "second explicit segment range");
        Check.equal("https://media.example/live/path/whole.mp4", result.periods.get(1).representations.get(0).complete.url,
                "single-resource representation");
    }

    /** Checks a sliding live window without generating the expired sequence. / 만료 순번을 만들지 않고 실시간 창을 구분하는지 확인한다. */
    public void testDashDynamicWindow() throws Exception {
        DashManifest result = dash(MPD + "type='dynamic' availabilityStartTime='1970-01-01T00:00:00Z'"
                + " minimumUpdatePeriod='PT2S' timeShiftBufferDepth='PT10S'><Period start='PT0S'>"
                + "<AdaptationSet mimeType='video/webm' codecs='vp9'><Representation id='v'>"
                + "<SegmentTemplate timescale='1000' duration='2000' media='video-$Number$.chk' initialization='init.webm'/>"
                + "</Representation></AdaptationSet></Period></MPD>", 1002500L);
        Check.isTrue(result.live, "dynamic MPD flag");
        Check.equal(Double.valueOf(2), Double.valueOf(result.updatePeriod), "preferred fetch interval");
        DashManifest.Representation track = result.periods.get(0).representations.get(0);
        Check.equal(5, track.segments.size(), "live references within one window");
        Check.equal(Long.valueOf(497), Long.valueOf(track.segments.get(0).number), "initial expired segments were skipped");
    }

    /** Rejects an XML external identifier and an overflowing timeline. / XML 외부 식별자와 시간축 오버플로를 거부한다. */
    public void testRejectedDashDeclarations() throws Exception {
        badDash("<!DOCTYPE MPD SYSTEM 'https://example.test/dtd'>" + MPD + "/>");
        badDash(MPD + "mediaPresentationDuration='PT4S'><Period><AdaptationSet><Representation>"
                + "<SegmentTemplate media='m-$Number$.mp4'><SegmentTimeline>"
                + "<S t='9223372036854775800' d='8' r='2'/></SegmentTimeline></SegmentTemplate>"
                + "</Representation></AdaptationSet></Period></MPD>");
    }

    /** Parses one inline HLS fixture. / 인라인 HLS 시험 자료를 구분한다. */
    private static HlsManifest hls(String input) throws Exception {
        return HlsManifest.parse(input.getBytes("UTF-8"), HLS);
    }

    /** Parses one inline DASH fixture at an explicit time. / 지정한 시각의 인라인 DASH 시험 자료를 구분한다. */
    private static DashManifest dash(String input, long now) throws Exception {
        return DashManifest.parse(input.getBytes("UTF-8"), DASH, now);
    }

    /** Checks that a corrupted HLS playlist is rejected. / 손상된 HLS 플레이리스트를 거부하는지 확인한다. */
    private static void badHls(String input) throws Exception {
        try {
            hls(input);
            throw new AssertionError("Malformed HLS was accepted");
        } catch (MediaException expected) {
            Check.equal(MediaException.Kind.CORRUPT, expected.getKind(), "invalid HLS record");
        }
    }

    /** Checks that a corrupted MPD is rejected. / 손상된 MPD를 거부하는지 확인한다. */
    private static void badDash(String input) throws Exception {
        try {
            dash(input, 0);
            throw new AssertionError("Malformed MPD was accepted");
        } catch (MediaException expected) {
            Check.equal(MediaException.Kind.CORRUPT, expected.getKind(), "invalid MPD record");
        }
    }
}
