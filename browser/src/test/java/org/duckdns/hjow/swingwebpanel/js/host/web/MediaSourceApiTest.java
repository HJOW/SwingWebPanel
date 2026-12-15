package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.io.InputStream;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.media.playback.FakeOutputs;
import org.duckdns.hjow.swingwebpanel.net.BlobUrlStore;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Exercises MediaSource URL attachment and asynchronous SourceBuffer operations.
 * MediaSource URL 연결과 SourceBuffer의 비동기 동작을 검증한다. */
public final class MediaSourceApiTest {
    /** Checks the interfaces and supported media types in a default Window. / 기본 Window의 인터페이스와 지원 미디어 유형을 확인한다.
     * @throws Exception if the test page cannot run its tasks / 시험 페이지가 작업을 실행할 수 없으면 */
    public void testFormatsBrandsAndUrlLifetime() throws Exception {
        WebFixture f = new WebFixture("https://example.test/", "<audio id=a></audio>");
        try {
            String initial = f.js("var m=new MediaSource(),a=document.getElementById('a'),url=URL.createObjectURL(m),opens=0,closes=0;"
                    + "m.onsourceopen=e=>opens+=e.isTrusted;m.onsourceclose=()=>closes++;"
                    + "[m instanceof EventTarget,m.readyState,Number.isNaN(m.duration),m.sourceBuffers instanceof SourceBufferList,"
                    + "m.sourceBuffers===m.sourceBuffers,MediaSource.isTypeSupported('audio/webm;codecs=opus,vorbis'),"
                    + "MediaSource.isTypeSupported('audio/mp4;codecs=fLaC'),MediaSource.isTypeSupported('audio/mp4;codecs=mp4a.40.2'),"
                    + "MediaSource.isTypeSupported('audio/mp2t;codecs=mp4a.40.2'),MediaSource.isTypeSupported('video/webm;codecs=vp8'),"
                    + "url.indexOf('blob:https://example.test/')===0].join(',')");
            Check.equal("true,closed,true,true,true,true,true,false,false,false,true", initial, "brands, AAC exclusion, module gate and URL origin");
            f.js("a.src=url");
            await(f, "opens===1 && m.readyState==='open' && a.currentSrc===url");
            String indexed = f.js("var b=m.addSourceBuffer('audio/mp4;codecs=flac');URL.revokeObjectURL(url);"
                    + "[m.readyState,m.sourceBuffers.length,m.sourceBuffers[0]===b,b instanceof SourceBuffer,"
                    + "b.buffered instanceof TimeRanges,b.mode,b.updating].join(',')");
            Check.equal("open,1,true,true,true,segments,false", indexed, "attached sources survive revocation");
            f.js("a.removeAttribute('src');a.load()");
            await(f, "closes===1 && m.readyState==='closed' && m.sourceBuffers.length===0 && Number.isNaN(m.duration)");
        } finally {
            f.scripts.dispose();
        }
    }

    /** Checks append division, update ordering, removal and ending. / 나뉜 추가, 갱신 순서, 구간 제거와 종료를 확인한다.
     * @throws Exception if the coded fixture or page cannot run / 인코딩 시험 자료나 페이지를 실행할 수 없으면 */
    public void testAppendSnapshotAbortRemoveAndEnd() throws Exception {
        WebFixture f = new WebFixture("https://example.test/mse", "<audio id=a></audio>");
        try {
            f.js("var m=new MediaSource(),a=document.getElementById('a');a.src=URL.createObjectURL(m)");
            await(f, "m.readyState==='open'");
            f.js("var b=m.addSourceBuffer('audio/mp4'),events=[];['updatestart','update','updateend','abort','error']"
                    + ".forEach(t=>b.addEventListener(t,e=>events.push(e.isTrusted?t:'untrusted')));"
                    + "b.appendBuffer(new Uint8Array([0,0,0,20]));b.abort()");
            await(f, "events.join() === 'updatestart,abort,updateend'");
            f.js("var sample=" + fixtureExpression() + ";var left=sample.slice(0,7);b.appendBuffer(left);left.fill(255)");
            await(f, "!b.updating && events.length===6");
            Check.equal("0,0", f.js("[b.buffered.length,m.activeSourceBuffers.length].join(',')"), "partial ftyp is waiting for input");
            f.js("var tail=sample.slice(7);b.appendBuffer(tail);tail.fill(255)");
            await(f, "!b.updating && events.length===9 && m.activeSourceBuffers.length===1");
            Check.equal("1,0,1.05,1,true", f.js("[b.buffered.length,b.buffered.start(0),b.buffered.end(0),a.buffered.length,"
                    + "m.activeSourceBuffers[0]===b].join(',')"), "copied bytes expose the coded timeline to the element");
            f.js("b.remove(0.2,0.7)");
            await(f, "!b.updating && b.buffered.length===2");
            Check.equal("0.2,0.7,1.05", f.js("[b.buffered.end(0),b.buffered.start(1),b.buffered.end(1)].join(',')"), "removal clips the requested interval");
            f.js("m.endOfStream()");
            await(f, "m.readyState==='ended' && m.duration===1.05 && a.duration===1.05");
            f.js("b.appendBuffer(new Uint8Array(0))");
            await(f, "m.readyState==='open' && !b.updating");
            Check.equal("true,0,0", f.js("m.removeSourceBuffer(b);[!b.updating,m.sourceBuffers.length,m.activeSourceBuffers.length].join(',')"),
                    "removed buffer leaves both lists");
        } finally {
            f.scripts.dispose();
        }
    }

    /** Checks that malformed data ends the source and reports a decode error. / 손상 데이터가 소스를 끝내고 복호 오류를 알리는지 확인한다.
     * @throws Exception if the test page cannot run / 시험 페이지를 실행할 수 없으면 */
    public void testAppendErrorCompletesAndEnds() throws Exception {
        WebFixture f = new WebFixture("https://example.test/", "<audio id=a></audio>");
        try {
            f.js("var m=new MediaSource(),a=document.getElementById('a'),events=[];a.src=URL.createObjectURL(m);"
                    + "m.onsourceended=()=>events.push('ended')");
            await(f, "m.readyState==='open'");
            f.js("var b=m.addSourceBuffer('audio/mp4');b.onupdatestart=()=>events.push('start');"
                    + "b.onerror=()=>events.push('error');b.onupdateend=()=>events.push('end');b.appendBuffer(new Uint8Array([0,0,0,4,109,111,111,118]))");
            await(f, "events.length===4");
            Check.equal("start,error,end,ended,ended,false", f.js("events.concat(m.readyState,b.updating).join(',')"), "append failure states and event order");
        } finally {
            f.scripts.dispose();
        }
    }

    /** Decodes FLAC before end-of-stream and resumes on more data. / 종료 전 FLAC을 복호하고 추가 입력으로 재생을 재개한다.
     * @throws Exception if playback or the local test fixture fails / 재생이나 로컬 시험이 실패하면 */
    public void testAppendedFlacPlaysAndResumesBeforeEnd() throws Exception {
        WebFixture f = new WebFixture("https://example.test/mse", "<audio id=a></audio>");
        FakeOutputs outputs = new FakeOutputs();
        f.env.audioOutputFactory = outputs;
        try {
            f.js("var m=new MediaSource(),a=document.getElementById('a'),waits=0,played=false;"
                    + "a.onwaiting=()=>waits++;a.src=URL.createObjectURL(m)");
            await(f, "m.readyState==='open'");
            f.js("var b=m.addSourceBuffer('audio/mp4;codecs=fLaC'),sample=" + fixtureExpression() + ",next=0,moofs=0;"
                    + "for(var i=0;i+8<sample.length;){var size=(sample[i]<<24)|(sample[i+1]<<16)|(sample[i+2]<<8)|sample[i+3];"
                    + "if(sample[i+4]===109&&sample[i+5]===111&&sample[i+6]===111&&sample[i+7]===102&&++moofs===2){next=i;break;}"
                    + "if(size<8)break;i+=size;}b.appendBuffer(sample.slice(0,next));a.play().then(()=>played=true);");
            await(f, "played && m.readyState==='open' && a.audioTracks.length===1 && a.currentTime>=0.25 && waits>=2");
            FakeOutputs.Out out = outputs.await(0);
            int first = out.written().length;
            Check.isTrue(first > 48000, "first fragment writes real stereo PCM before endOfStream");
            f.js("b.appendBuffer(sample.slice(next))");
            await(f, "!b.updating && a.currentTime>0.9 && m.readyState==='open' && !a.ended");
            Check.isTrue(out.written().length > first * 2, "the existing output accepts PCM again");
            int crossings = 0;
            byte[] pcm = out.written();
            for (int i = 4; i < 9600; i += 4) { // 첫 채널의 상승 영점 교차로 원래 620 Hz가 출력되는지 확인한다.
                int previous = (short) ((pcm[i - 4] & 255) | pcm[i - 3] << 8);
                int sample = (short) ((pcm[i] & 255) | pcm[i + 1] << 8);
                if (previous <= 0 && sample > 0) {
                    crossings++;
                }
            }
            Check.isTrue(crossings >= 30 && crossings <= 32, "decoded fixture tone reaches Java Sound output adapter");
            f.js("m.endOfStream()");
            await(f, "a.ended && a.currentTime===m.duration");
        } finally {
            f.scripts.dispose();
        }
    }

    /** Checks seeking and output inside a translated append window. / 시각을 이동한 추가 창 안에서 탐색과 출력을 확인한다.
     * @throws Exception if the playback fixture fails / 재생 시험이 실패하면 */
    public void testAppendedTimestampOffsetAndWindow() throws Exception {
        WebFixture f = new WebFixture("https://example.test/mse", "<audio id=a></audio>");
        FakeOutputs outputs = new FakeOutputs();
        f.env.audioOutputFactory = outputs;
        try {
            f.js("var m=new MediaSource(),a=document.getElementById('a');a.src=URL.createObjectURL(m)");
            await(f, "m.readyState==='open'");
            f.js("var b=m.addSourceBuffer('audio/mp4'),seeked=false;m.duration=3;b.timestampOffset=.5;"
                    + "b.appendWindowStart=.6;b.appendWindowEnd=1.2;"
                    + "a.onloadedmetadata=()=>{a.currentTime=.75};a.onseeked=()=>{seeked=true;a.play()};b.appendBuffer(" + fixtureExpression() + ")");
            await(f, "seeked && a.currentTime>1.18 && a.currentTime<=1.2 && !a.ended");
            Check.equal("0.6,1.2", f.js("[b.buffered.start(0),b.buffered.end(0)].join(',')"), "append window trims shifted ranges");
            FakeOutputs.Out out = outputs.await(0);
            Check.isTrue(out.written().length >= 85000 && out.written().length <= 87500, "only the 0.45 s after the seek reach the output");
            f.js("m.endOfStream()");
            await(f, "a.ended && a.currentTime===1.2 && a.duration===1.2");
        } finally {
            f.scripts.dispose();
        }
    }

    /** Checks that media-src applies to attachment URLs in a real HTTP document. / 실제 HTTP 문서에서 연결 URL에 media-src가 적용되는지 확인한다.
     * @throws Exception when the local server or page fails / 로컬 서버나 페이지 실패 시 */
    public void testMediaObjectUrlRespectsContentSecurityPolicy() throws Exception {
        TestHttpServer site = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(400, 300);
        try {
            site.routeFixed("/mse", TestHttpServer.Response.html("<audio id=a></audio><script>"
                    + "const a=document.getElementById('a'),m=new MediaSource(),url=URL.createObjectURL(m);"
                    + "m.onsourceopen=()=>sessionStorage.setItem('csp','opened');"
                    + "a.onerror=()=>sessionStorage.setItem('csp',m.readyState+':'+a.error.code);a.src=url;"
                    + "fetch(url).then(()=>sessionStorage.setItem('fetch','read'),()=>sessionStorage.setItem('fetch','rejected'));"
                    + "</script>").header("Content-Security-Policy", "media-src 'none'"));
            site.start();
            panel.setPage(site.url("/mse"));
            FrameTestSupport.awaitStored(panel, "csp", "closed:4");
            FrameTestSupport.awaitStored(panel, "fetch", "rejected");
        } finally {
            panel.dispose();
            site.stop();
        }
    }

    /** Checks object URL isolation without opening a network request. / 네트워크 요청 없이 객체 URL 격리를 확인한다. */
    public void testMediaObjectUrlRespectsOriginAndScope() {
        BlobUrlStore store = new BlobUrlStore();
        BlobUrlStore.Scope creator = store.open("https://example.test/new");
        BlobUrlStore.Scope same = store.open("https://example.test/other");
        BlobUrlStore.Scope other = store.open("https://cross.test/");
        Object attachment = new Object();
        String url = creator.createMediaSource(attachment);
        Check.isTrue(same.resolveMediaSource(url) == attachment, "tuple origin can share the attachment");
        Check.equal(null, other.resolveMediaSource(url), "cross-origin media element cannot attach it");
        Check.equal(null, store.resolve(url, same, null, true), "navigation cannot expose a media source as a Blob");
        Check.equal(null, same.resolve(url), "fetch cannot expose a media source as a Blob");
        other.revoke(url);
        Check.isTrue(same.resolveMediaSource(url) == attachment, "another origin cannot revoke an attachment");
        creator.close();
        Check.equal(null, same.resolveMediaSource(url), "creator scope cleanup removes the object URL");
    }

    /** Waits for the media task or background parser to report a result. / 미디어 작업이나 백그라운드 구분기의 결과를 기다린다.
     * @param f test window / 시험 창
     * @param expression desired condition / 기다릴 조건
     * @throws Exception on interruption or timeout / 중단 또는 시간 초과 시 */
    private static void await(WebFixture f, String expression) throws Exception {
        long end = System.nanoTime() + 5000000000L;
        while (System.nanoTime() < end) { // 문서 작업을 진행하며 완료 조건을 확인한다.
            f.run();
            if ("true".equals(f.js(expression))) {
                return;
            }
            Thread.sleep(5L);
        }
        throw new AssertionError(expression + " " + f.js("[typeof events==='undefined'?'':events.join(),"
                + "typeof a==='undefined'?'':[a.currentTime,a.readyState,a.paused,a.audioTracks.length,a.error&&a.error.message],"
                + "typeof waits==='undefined'?'':waits,typeof next==='undefined'?'':next,"
                + "typeof played==='undefined'?'':played,typeof m==='undefined'?'':m.readyState].join(' / ')"));
    }

    /** Returns a typed-array expression containing the test FLAC-on-MP4 bytes. / 시험 MP4 FLAC 바이트를 담은 형식화 배열 표현식을 반환한다.
     * @return JavaScript expression for the full test asset / 시험 파일 전체의 JavaScript 표현식
     * @throws Exception if the asset is missing / 시험 파일이 없으면 */
    private static String fixtureExpression() throws Exception {
        InputStream in = MediaSourceApiTest.class.getResourceAsStream("/media/audio/flac/stream-fragments.mp4");
        if (in == null) {
            throw new AssertionError("missing fragmented FLAC fixture");
        }
        try {
            StringBuilder data = new StringBuilder("new Uint8Array([");
            int value;
            while ((value = in.read()) >= 0) { // 시험 데이터를 배열 리터럴로 옮긴다.
                data.append(value).append(',');
            }
            return data.append("])").toString();
        } finally {
            in.close();
        }
    }
}
