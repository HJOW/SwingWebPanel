package org.duckdns.hjow.swingwebpanel.core;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.media.playback.FakeOutputs;
import org.duckdns.hjow.swingwebpanel.media.streaming.MediaSegments;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Verifies actual HTTP adaptive playback, standalone presentation and resource policy. / 실제 HTTP 적응형 재생, 독립 표시와 리소스 정책을 검증한다. */
public class AdaptiveNetworkPlaybackTest {
    /** Checks ranged HTTP after a manifest redirect using the normal HTML media route. / 매니페스트 리디렉션 뒤 일반 HTML 미디어 경로의 HTTP 범위 요청을 확인한다. */
    public void testRangedHlsThroughVideoElement() throws Exception {
        final byte[] bytes = fixture();
        List<MediaSegments.Segment> pieces = MediaSegments.create(false).append(bytes);
        final int init = pieces.get(0).length();
        TestHttpServer server = new TestHttpServer();
        FakeOutputs outputs = new FakeOutputs();
        SwingWebPanel panel = AudioIntegrationTest.newPanel(outputs);
        try {
            server.routeFixed("/page", TestHttpServer.Response.html("<video id=v muted></video><script>const v=document.getElementById('v');"
                    + "v.onerror=()=>sessionStorage.setItem('hls','error:'+v.error.code+':'+v.error.message);"
                    + "v.onended=()=>sessionStorage.setItem('hls',[v.currentTime,v.audioTracks.length].join(':'));"
                    + "sessionStorage.setItem('hls-types',[v.canPlayType('application/vnd.apple.mpegurl'),"
                    + "v.canPlayType('application/dash+xml; codecs=flac'),v.canPlayType('application/dash+xml; codecs=mp4a.40.2')].join(':'));"
                    + "v.src='/playlist.m3u8';v.play().catch(e=>sessionStorage.setItem('hls-promise',e.name));</script>"));
            server.routeFixed("/nested/main.m3u8", playlist("#EXTM3U\n#EXT-X-TARGETDURATION:2\n#EXT-X-MAP:URI=\"body.mp4\",BYTERANGE=\""
                    + init + "@0\"\n#EXTINF:1.05,\n#EXT-X-BYTERANGE:" + (bytes.length - init) + "@" + init
                    + "\nbody.mp4\n#EXT-X-ENDLIST\n"));
            server.route("/nested/body.mp4", new TestHttpServer.Handler() {
                /** Responds only to the two expected byte-range requests. / 기대한 두 바이트 범위 요청에만 응답한다. */
                public TestHttpServer.Response handle(TestHttpServer.Request request) {
                    String range = request.header("Range");
                    if (("bytes=0-" + (init - 1)).equals(range)) {
                        return partial(bytes, 0, init);
                    }
                    if (("bytes=" + init + "-" + (bytes.length - 1)).equals(range)) {
                        return partial(bytes, init, bytes.length);
                    }
                    return new TestHttpServer.Response(416);
                }
            });
            server.start();
            server.routeFixed("/playlist.m3u8", TestHttpServer.Response.redirect(302, server.url("/nested/main.m3u8")));
            panel.setPage(server.url("/page"));
            FrameTestSupport.awaitStored(panel, "hls-types", "maybe:probably:");
            FrameTestSupport.awaitStored(panel, "hls", "1.05:1");
            Check.isTrue(server.awaitRequests(5, 2000L), "navigation, redirect, manifest, two partial responses");
            Check.isTrue(outputs.await(0).written().length > 0, "decoded audio reaches the test output");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Verifies standalone DASH uses the original MPD response and fetches its initialization and media. / 독립 DASH 표시가 원래 MPD 응답을 재사용하고 초기화·미디어를 요청하는지 확인한다. */
    public void testStandaloneDashDocument() throws Exception {
        byte[] bytes = fixture();
        int init = MediaSegments.create(false).append(bytes).get(0).length();
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(400, 250);
        try {
            server.routeFixed("/tone.mpd", new TestHttpServer.Response(200).text("application/dash+xml",
                    "<MPD xmlns='urn:mpeg:dash:schema:mpd:2011' mediaPresentationDuration='PT1.05S'>"
                    + "<Period><AdaptationSet mimeType='audio/mp4' codecs='flac'><SegmentList timescale='1000' duration='1050'>"
                    + "<Initialization sourceURL='init.bin'/><SegmentURL media='segment.bin'/></SegmentList>"
                    + "<Representation id='tone' bandwidth='96000'/></AdaptationSet></Period></MPD>"));
            server.routeFixed("/init.bin", new TestHttpServer.Response(200).bytes("application/octet-stream", Arrays.copyOf(bytes, init)));
            server.routeFixed("/segment.bin", new TestHttpServer.Response(200).bytes("application/octet-stream",
                    Arrays.copyOfRange(bytes, init, bytes.length)));
            server.start();
            panel.setPage(server.url("/tone.mpd"));
            Check.isTrue(server.awaitRequests(3, 6000L), "standalone audio loads the manifest's children");
            Check.equal(server.url("/tone.mpd"), panel.getPage(), "original navigation address");
            Check.isTrue(panel.getContent().contains("<audio controls"), "standalone controls");
            int mpdRequests = 0;
            for (TestHttpServer.Request request : server.requests()) { // 최초 MPD를 플레이어에 넘겨 중복 요청하지 않았는지 확인한다.
                if ("/tone.mpd".equals(request.path)) {
                    mpdRequests++;
                }
            }
            Check.equal(1, mpdRequests, "original MPD response is transferred to the media element");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Verifies media-src restrictions also apply to child segments. / media-src 제약이 하위 세그먼트에도 적용되는지 확인한다. */
    public void testAdaptiveChildrenRespectMediaPolicy() throws Exception {
        TestHttpServer local = new TestHttpServer();
        TestHttpServer blocked = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(400, 250);
        try {
            blocked.routeFixed("/init.mp4", new TestHttpServer.Response(200).bytes("audio/mp4", fixture()));
            blocked.start();
            local.routeFixed("/page", TestHttpServer.Response.html("<audio id=a></audio><script>const a=document.getElementById('a');"
                    + "a.onerror=()=>sessionStorage.setItem('adaptive-csp',String(a.error.code));a.src='/stream.m3u8';</script>")
                    .header("Content-Security-Policy", "media-src 'self'"));
            local.routeFixed("/stream.m3u8", playlist("#EXTM3U\n#EXT-X-TARGETDURATION:2\n#EXT-X-MAP:URI=\""
                    + blocked.url("/init.mp4") + "\"\n#EXTINF:1,\nsegment.m4s\n#EXT-X-ENDLIST\n"));
            local.start();
            panel.setPage(local.url("/page"));
            FrameTestSupport.awaitStored(panel, "adaptive-csp", "4");
            Check.equal(0, blocked.requests().size(), "cross-origin child blocked before transmission");
        } finally {
            panel.dispose();
            local.stop();
            blocked.stop();
        }
    }

    /** Creates a ranged response with a matching Content-Range. / 일치하는 Content-Range가 있는 범위 응답을 만든다. */
    private static TestHttpServer.Response partial(byte[] bytes, int start, int end) {
        return new TestHttpServer.Response(206).header("Content-Range", "bytes " + start + "-" + (end - 1) + "/" + bytes.length)
                .bytes("audio/mp4", Arrays.copyOfRange(bytes, start, end));
    }

    /** Creates an HLS playlist response. / HLS 플레이리스트 응답을 만든다. */
    private static TestHttpServer.Response playlist(String body) {
        return new TestHttpServer.Response(200).text("application/vnd.apple.mpegurl", body);
    }

    /** Reads the existing fragmented FLAC test file. / 기존 조각화 FLAC 시험 파일을 읽는다. */
    private static byte[] fixture() throws Exception {
        InputStream input = AdaptiveNetworkPlaybackTest.class.getResourceAsStream("/media/audio/flac/stream-fragments.mp4");
        Check.notNull(input, "adaptive streaming fixture");
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[2048];
            int count;
            while ((count = input.read(buffer)) != -1) { // 자료를 끝까지 복사한다.
                out.write(buffer, 0, count);
            }
            return out.toByteArray();
        } finally {
            input.close();
        }
    }
}
