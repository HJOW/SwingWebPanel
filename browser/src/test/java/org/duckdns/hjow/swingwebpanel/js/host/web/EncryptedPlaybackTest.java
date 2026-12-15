package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.security.MessageDigest;
import java.util.Arrays;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.js.host.MediaRequestSource;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;
import org.duckdns.hjow.swingwebpanel.media.audio.mp4.Mp4EncryptionTest;
import org.duckdns.hjow.swingwebpanel.media.playback.FakeOutputs;
import org.duckdns.hjow.swingwebpanel.media.streaming.MediaSegments;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Drives Clear Key through web media elements and verifies playback and privacy. / 웹 미디어 요소의 Clear Key 재생과 정보 보호를 검증한다. */
public class EncryptedPlaybackTest {
    /** Public Common SystemID fixture licenses. / 공통 SystemID 공개 시험 라이선스. */
    private static final String LICENSES =
            "var licenses=[{kty:'oct',kid:'ABEiM0RVZneImaq7zN3u_w',k:'K34VFiiu0qar9xWICc9PPA'},"
            + "{kty:'oct',kid:'_-7dzLuqmYh3ZlVEMyIRAA',k:'AAECAwQFBgcICQoLDA0ODw'}];";
    /** Requests one approved key system, associates it and reacts to an actual initialization event. / 키 시스템을 승인받아 연결하고 실제 초기화 이벤트에 반응한다. */
    private static final String HANDSHAKE =
            "var a=document.getElementById('a'),events=[],keyset,session,request,fail='',playDone=false,waits=0;"
            + "a.onerror=()=>fail='media:'+a.error.message;a.onwaitingforkey=()=>++waits;"
            + "a.onencrypted=e=>{events.push([e instanceof MediaEncryptedEvent,e.isTrusted,e.initDataType]);"
            + "session=keyset.createSession();session.onmessage=x=>request=JSON.parse(new TextDecoder().decode(x.message));"
            + "session.generateRequest(e.initDataType,e.initData).catch(x=>fail=x.name);};"
            + "function license(i){return session.update(new TextEncoder().encode(JSON.stringify({keys:[licenses[i]]})));}"
            + "navigator.requestMediaKeySystemAccess('org.w3.clearkey',[{initDataTypes:['cenc'],"
            + "audioCapabilities:[{contentType:'audio/mp4;codecs=flac',encryptionScheme:scheme}]}])"
            + ".then(x=>x.createMediaKeys()).then(x=>a.setMediaKeys(x).then(()=>keyset=x)).catch(e=>fail=e.name);";

    /** Checks secure interfaces, promise ordering and exclusive element association. / 보안 인터페이스, 프라미스 순서 및 단일 요소 연결을 확인한다. */
    public void testMediaKeyAssociationAndEventInterface() throws Exception {
        WebFixture secure = new WebFixture("https://example.test/keys", "<audio id=a></audio><audio id=b></audio>");
        WebFixture insecure = new WebFixture("http://example.test/keys", "<audio></audio>");
        try {
            Check.equal("undefined,undefined", insecure.js("[typeof HTMLMediaElement.prototype.setMediaKeys,typeof MediaEncryptedEvent].join(',')"),
                    "insecure exposure");
            secure.js("var a=document.getElementById('a'),b=document.getElementById('b'),events=[],k;"
                    + "var buf=new ArrayBuffer(2),event=new MediaEncryptedEvent('encrypted',{initDataType:'keyids',initData:buf});"
                    + "events.push(String(a.mediaKeys),event instanceof Event,event.initData===buf,event.initDataType);"
                    + "navigator.requestMediaKeySystemAccess('org.w3.clearkey',[{}]).then(x=>x.createMediaKeys()).then(x=>{k=x;"
                    + "const first=a.setMediaKeys(k);a.setMediaKeys(k).catch(e=>events.push(e.name));"
                    + "return first.then(()=>b.setMediaKeys(k)).catch(e=>events.push(e.name)).then(()=>{a.load();events.push(a.mediaKeys===k);"
                    + "return a.setMediaKeys(null)}).then(()=>b.setMediaKeys(k)).then(()=>events.push(a.mediaKeys===null,b.mediaKeys===k));})");
            MediaSourceApiTest.await(secure, "events.length===9");
            Check.equal("null,true,true,keyids,InvalidStateError,QuotaExceededError,true,true,true", secure.js("events.join(',')"),
                    "one element per key association until detach");
        } finally {
            secure.scripts.dispose();
            insecure.scripts.dispose();
        }
    }

    /** Verifies direct MP4 encrypted initialization, key waiting, exact PCM, and document key cleanup. / 직접 MP4 초기화, 키 대기, 정확한 PCM과 문서 키 정리를 검증한다. */
    public void testDirectCencPlayback() throws Exception {
        final byte[] file = Mp4EncryptionTest.cencWithInitializationData();
        WebFixture f = new WebFixture("https://example.test/cenc", "<audio id=a></audio>");
        FakeOutputs outputs = new FakeOutputs();
        f.env.audioOutputFactory = outputs;
        f.env.mediaRequests = new MediaRequestSource() {
            /** Returns the fixture as a readable same-origin response. / 시험 파일을 읽을 수 있는 동일 오리진 응답으로 반환한다. */
            public Request request(String url, Callback callback) {
                ((OriginAudioCallback) callback).doneAudio(MediaData.of(file), "audio/mp4", null, true);
                return new Request() {
                    /** Completes cancellation of already returned data. / 이미 전달한 데이터의 취소를 마친다. */
                    public void cancel() {
                    }
                };
            }
        };
        ClearKeyObjects.Keys keys = null;
        try {
            f.js(LICENSES + "var scheme='cenc';" + HANDSHAKE);
            MediaSourceApiTest.await(f, "!!keyset");
            f.js("a.src='song.mp4';a.play().then(()=>playDone=true,e=>fail=e.name)");
            MediaSourceApiTest.await(f, "waits===1 && !!request");
            Check.equal("true,true,cenc,ABEiM0RVZneImaq7zN3u_w,false,0,", f.js("[events[0],request.kids[0],playDone,a.currentTime,fail].join()"),
                    "the play promise and position wait for key installation");
            FakeOutputs.Out output = outputs.await(0);
            Check.equal(Integer.valueOf(0), Integer.valueOf(output.written().length), "no PCM without the key");
            f.js("license(0).catch(e=>fail=e.name)");
            MediaSourceApiTest.await(f, "a.ended && playDone");
            byte[] expected = decodeHex("0298f776bd2ffe02cc95b2582cbf5ee4270023af6959aca33dbc9cb1d5d8dd01");
            Check.isTrue(Arrays.equals(expected, MessageDigest.getInstance("SHA-256").digest(output.written())),
                    "PCM output matches all 8,400 FFmpeg reference samples");
            Check.equal("1,1,,true", f.js("[waits,events.length,fail,a.mediaKeys===keyset].join()"), "one key wait and one initialization event");
            keys = (ClearKeyObjects.Keys) DomBridge.targetOf(f.scripts.getRealm().getGlobalObject().get("keyset"), ClearKeyObjects.Keys.class);
        } finally {
            f.scripts.dispose();
        }
        Check.equal(null, keys.keyFor(decodeHex("00112233445566778899aabbccddeeff")), "closing the document clears the private temporary key");
    }

    /** Waits after a CBCS key rotation in a MediaSource and resumes the same output. / MediaSource의 CBCS 키 교체를 기다린 뒤 같은 출력을 재개한다. */
    public void testCbcsSourceBufferPlayback() throws Exception {
        List<MediaSegments.Segment> segments = MediaSegments.create(false).append(Mp4EncryptionTest.cbcsFragment());
        WebFixture f = new WebFixture("https://example.test/mse-keys", "<audio id=a></audio>");
        FakeOutputs outputs = new FakeOutputs();
        f.env.audioOutputFactory = outputs;
        try {
            f.js(LICENSES + "var scheme='cbcs';" + HANDSHAKE);
            MediaSourceApiTest.await(f, "!!keyset");
            f.js("var m=new MediaSource();a.src=URL.createObjectURL(m);");
            MediaSourceApiTest.await(f, "m.readyState==='open'");
            f.js("var b=m.addSourceBuffer('audio/mp4;codecs=flac');b.appendBuffer(" + array(segments.get(0).bytes()) + ");");
            MediaSourceApiTest.await(f, "!!request && !b.updating");
            Check.equal("true,true,cenc,2,0,", f.js("[events[0],request.kids.length,a.readyState,fail].join()"),
                    "initialization event arrives before the first coded media segment");
            f.js("b.appendBuffer(" + array(segments.get(1).bytes()) + ");a.play().then(()=>playDone=true,e=>fail=e.name);");
            MediaSourceApiTest.await(f, "waits===1");
            f.js("license(0).catch(e=>fail=e.name)");
            MediaSourceApiTest.await(f, "waits===2 && playDone && a.currentTime>=.12");
            FakeOutputs.Out out = outputs.await(0);
            Check.isTrue(out.written().length > 23000 && out.written().length <= 24576, "first protection group produced PCM up to rotation");
            f.js("license(1).then(()=>m.endOfStream()).catch(e=>fail=e.name)");
            MediaSourceApiTest.await(f, "a.ended");
            Check.equal(Integer.valueOf(49152), Integer.valueOf(out.written().length), "rotated key resumed the same full PCM timeline");
            Check.equal("1,2,,0.256", f.js("[events.length,waits,fail,a.currentTime].join()"), "one event for the common PSSH and two key waits");
        } finally {
            f.scripts.dispose();
        }
    }

    /** Verifies that an HTTP redirect through a different origin redacts initialization bytes. / 다른 오리진을 거친 HTTP 이동의 초기화 바이트를 가리는지 확인한다. */
    public void testRedirectRedactsInitializationData() throws Exception {
        TestHttpServer origin = new TestHttpServer();
        TestHttpServer other = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(400, 300);
        try {
            other.routeFixed("/song", new TestHttpServer.Response(200).bytes("audio/mp4", Mp4EncryptionTest.cencWithInitializationData()));
            other.start();
            origin.routeFixed("/start", TestHttpServer.Response.html("<audio id=a></audio><script>"
                    + "const a=document.getElementById('a');a.onencrypted=e=>sessionStorage.setItem('eme',"
                    + "[e.isTrusted,e.initDataType,e.initData===null].join(':'));a.src='/redirect';</script>"));
            origin.routeFixed("/redirect", TestHttpServer.Response.redirect(302, other.url("/song")));
            origin.start();
            panel.setPage(origin.url("/start"));
            FrameTestSupport.awaitStored(panel, "eme", "true::true");
        } finally {
            panel.dispose();
            origin.stop();
            other.stop();
        }
    }

    /** Builds a JavaScript byte array expression for a test fixture. / 시험 파일을 JavaScript 바이트 배열 표현식으로 만든다. */
    private static String array(byte[] data) {
        StringBuilder result = new StringBuilder("new Uint8Array([");
        for (byte value : data) { // 각 바이트를 부호 없는 리터럴로 기록한다.
            result.append(value & 255).append(',');
        }
        return result.append("])").toString();
    }

    /** Reads bytes from a lower-case hexadecimal test literal. / 시험의 소문자 16진 리터럴에서 바이트를 읽는다. */
    private static byte[] decodeHex(String data) {
        byte[] result = new byte[data.length() / 2];
        for (int i = 0; i < result.length; i++) { // 각 바이트를 16진 두 자리에서 읽는다.
            result[i] = (byte) Integer.parseInt(data.substring(i * 2, i * 2 + 2), 16);
        }
        return result;
    }
}
