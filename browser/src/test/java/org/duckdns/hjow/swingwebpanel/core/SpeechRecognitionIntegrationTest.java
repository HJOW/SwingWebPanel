package org.duckdns.hjow.swingwebpanel.core;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider;
import org.duckdns.hjow.swingwebpanel.storage.StorageEntry;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Exercises secure Window recognition against granted and denied host capture. / 승인·거부 상태의 호스트 캡처로 보안 Window 음성 인식을 시험한다. */
public final class SpeechRecognitionIntegrationTest {
    /** Creates the integration suite. / 통합 시험 묶음을 만든다. */
    public SpeechRecognitionIntegrationTest() {
    }

    /** Checks recorded audio recognition and the immutable result exposed through indexed access. / 녹음 음성 인식과 인덱스로 접근하는 불변 결과를 확인한다. */
    public void testRecognizesGrantedMicrophone() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        TestHttpServer site = new TestHttpServer();
        RecordingInputs inputs = new RecordingInputs();
        try {
            panel.setMediaCaptureProvider(inputs);
            page(site, "let s=new SpeechRecognition(),events=[];s.lang='en-US';s.maxAlternatives=3;"
                    + "for(let k of ['start','audiostart','soundstart','speechstart','speechend','soundend','audioend'])"
                    + "{s['on'+k]=()=>events.push(k);}"
                    + "let result='missing';s.onresult=e=>{let r=e.results[0], a=r[0];"
                    + "result=[e instanceof SpeechRecognitionEvent,e.isTrusted,e.results.item(0)===r,"
                    + "r.item(r.length)===null,r.isFinal,a instanceof SpeechRecognitionAlternative,a.transcript,a.confidence>0,"
                    + "r.length,e.resultIndex,r.speechEndTime>r.speechStartTime].join('|');events.push('result');};"
                    + "s.onerror=e=>report('error:'+e.error+':'+e.message);"
                    + "s.onend=()=>report(result+'|'+events.join(','));s.start();");
            panel.setMediaCapturePermission(site.url("/speech"), false, true);
            panel.setPage(site.url("/speech"));
            Check.equal("true|true|true|true|true|true|yes|true|3|0|true|"
                    + "start,audiostart,soundstart,speechstart,speechend,soundend,result,audioend", result(panel),
                    "recognition result and ordered audio events");
            Check.equal(Integer.valueOf(1), Integer.valueOf(inputs.opened.get()), "uses exactly one granted audio input");
            Check.equal(Integer.valueOf(1), Integer.valueOf(inputs.closed.get()), "closes the granted input");
        } finally {
            panel.dispose();
            site.stop();
        }
    }

    /** Checks that missing permission and unsupported languages never open an input. / 권한 부재와 미지원 언어는 입력을 열지 않는지 확인한다. */
    public void testMissingGrantAndUnsupportedLocale() throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        TestHttpServer site = new TestHttpServer();
        RecordingInputs inputs = new RecordingInputs();
        try {
            panel.setMediaCaptureProvider(inputs);
            page(site, "let s=new webkitSpeechRecognition();s.lang='ko';let events=[];"
                    + "s.onstart=()=>events.push('unexpected start');"
                    + "s.onerror=e=>events.push(e instanceof SpeechRecognitionErrorEvent,e.error);"
                    + "s.onend=()=>report(events.join('|'));s.start();");
            panel.setPage(site.url("/speech"));
            Check.equal("true|not-allowed", result(panel), "default capture policy denies microphone");
            panel.setMediaCapturePermission(site.url("/speech"), false, true);
            panel.setPage(site.url("/speech"));
            Check.equal("true|language-not-supported", result(panel, "true|not-allowed"), "unsupported language checked before opening device");
            Check.equal(Integer.valueOf(0), Integer.valueOf(inputs.opened.get()), "denied operations never start capture");
        } finally {
            panel.dispose();
            site.stop();
        }
    }

    /** Starts one local secure-context document with a script result channel. / 스크립트 결과 경로가 있는 로컬 보안 문서를 제공한다. */
    private static void page(TestHttpServer site, String script) throws Exception {
        site.routeFixed("/speech", TestHttpServer.Response.html("<html lang=en-US><script>"
                + "function report(v){sessionStorage.setItem('recognition-result',v);}"
                + "window.onerror=e=>report('script:'+e);" + script + "</script>"));
        site.start();
    }

    /** Waits for the recognition callback result stored by the document. / 문서에서 저장한 인식 콜백 결과를 기다린다. */
    private static String result(SwingWebPanel panel) throws Exception {
        return result(panel, null);
    }

    /** Waits for a result different from a previous document's result. / 이전 문서의 결과와 다른 값을 기다린다. */
    private static String result(SwingWebPanel panel, String previous) throws Exception {
        long deadline = System.currentTimeMillis() + 9000;
        while (System.currentTimeMillis() < deadline) { // 문서 스레드가 세션 저장소에 결과를 기록할 때까지 기다린다.
            for (StorageEntry entry : panel.getSessionStorage()) {
                if ("recognition-result".equals(entry.getKey()) && !entry.getValue().equals(previous)) {
                    return entry.getValue();
                }
            }
            Thread.sleep(20);
        }
        throw new AssertionError("No recognition result from " + panel.getPage());
    }

    /** Supplies a held-out real utterance through the same input contract as Java Sound capture. / 학습 제외한 실제 음성을 Java Sound 캡처와 같은 입력 계약으로 제공한다. */
    private static final class RecordingInputs implements MediaCaptureProvider {
        /** Count of acquired test devices. / 열린 시험 장치 수. */
        final AtomicInteger opened = new AtomicInteger();
        /** Count of closed test devices. / 닫힌 시험 장치 수. */
        final AtomicInteger closed = new AtomicInteger();

        /** Creates the deterministic capture fixture. / 결정적인 캡처 시험 자료를 만든다. */
        RecordingInputs() {
        }

        /** Opens one independent audio stream for a granted request. / 권한을 받은 요청의 독립 오디오 스트림을 연다. */
        public Audio openAudio() throws IOException {
            final AudioInputStream stream;
            try {
                stream = AudioSystem.getAudioInputStream(new BufferedInputStream(
                        SpeechRecognitionIntegrationTest.class.getResourceAsStream("/media/speech/yes.wav")));
            } catch (UnsupportedAudioFileException e) {
                throw new IOException(e);
            }
            opened.incrementAndGet();
            return new Audio() {
                /** Returns the source's PCM format. / 출처의 PCM 형식을 반환한다. */
                public AudioFormat getFormat() { return stream.getFormat(); }
                /** Identifies the fixture device. / 시험 장치의 이름을 반환한다. */
                public String getLabel() { return "Held-out yes recording"; }
                /** Reads the authorized recording as microphone PCM. / 허용한 녹음을 마이크 PCM으로 읽는다. */
                public int read(byte[] target) throws IOException { return stream.read(target); }
                /** Records device closure and releases the stream. / 장치가 닫힌 것을 기록하고 스트림을 해제한다. */
                public void close() {
                    try {
                        stream.close();
                    } catch (IOException ignored) {
                        // 시험 자료의 입력은 별도 장치 상태를 갖지 않는다.
                    }
                    closed.incrementAndGet();
                }
            };
        }

        /** This microphone fixture has no video. / 마이크 시험 자료는 비디오를 제공하지 않는다. */
        public Video openVideo() { return null; }
    }
}
