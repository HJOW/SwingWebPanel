package org.duckdns.hjow.swingwebpanel.core;

import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.playback.AudioOutput;
import org.duckdns.hjow.swingwebpanel.media.playback.AudioOutputFactory;
import org.duckdns.hjow.swingwebpanel.storage.StorageEntry;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Exercises Web Speech synthesis through a loaded Swing document. / Swing으로 연 문서를 통해 Web Speech 음성 합성을 검증한다. */
public final class SpeechSynthesisIntegrationTest {
    /** Constructs the suite. / 시험 묶음을 만든다. */
    public SpeechSynthesisIntegrationTest() {
    }

    /** Checks voice discovery, event branding, word offsets, playback controls and actual PCM output. / 음성 발견, 이벤트 내부 타입, 단어 위치, 재생 제어 및 실제 PCM 출력을 검증한다. */
    public void testSpeechQueueAndCapturedAudio() throws Exception {
        final Recording output = new Recording();
        SwingWebPanel panel = new SwingWebPanel() {
            /** Provides a time-based recording output for the document's speech. / 문서 발화에 시간을 반영하는 기록용 출력을 제공한다. */
            protected AudioOutputFactory createAudioOutputFactory() {
                return new AudioOutputFactory() {
                    /** Opens the recording at the synthesizer's sample rate and channel count. / 합성기의 표본율과 채널 수로 기록 출력을 연다. */
                    public AudioOutput open(int rate, int channels) {
                        Check.equal(Integer.valueOf(22050), Integer.valueOf(rate), "speech PCM rate");
                        Check.equal(Integer.valueOf(1), Integer.valueOf(channels), "speech is mono");
                        return output;
                    }
                };
            }
        };
        TestHttpServer server = new TestHttpServer();
        try {
            run(server, panel, "<script>let sw=speechSynthesis, log=[];"
                    + "sw.onvoiceschanged=function(){let voice=sw.getVoices()[0];"
                    + "log.push(sw===speechSynthesis,voice instanceof SpeechSynthesisVoice,voice.lang,voice.default,voice.localService);"
                    + "class Utterance extends SpeechSynthesisUtterance{};let u=new Utterance('Hello, world!');"
                    + "u.voice=voice;log.push(u instanceof Utterance,u.voice===voice);"
                    + "let event=new SpeechSynthesisErrorEvent('sample',{utterance:u,error:'canceled',charIndex:2});"
                    + "log.push(event instanceof SpeechSynthesisEvent,event.utterance===u,event.error,event.charIndex);"
                    + "let words=[];u.onstart=e=>{log.push('start',e.isTrusted,sw.speaking);sw.pause();};"
                    + "u.onpause=e=>{log.push('pause',sw.paused,sw.speaking);setTimeout(()=>sw.resume(),60);};"
                    + "u.onresume=e=>log.push('resume',sw.paused);"
                    + "u.onboundary=e=>words.push(e.charIndex+':'+e.charLength+':'+e.name);"
                    + "u.onend=e=>{log.push(words.join(','),sw.speaking,e.elapsedTime>0,e.utterance===u);report(log.join('|'));};"
                    + "u.onerror=e=>report('unexpected:'+e.error);sw.speak(u);};</script>");
            Check.equal("true|true|en-US|true|true|true|true|true|true|canceled|2|start|true|true|pause|true|true"
                    + "|resume|false|0:5:word,7:5:word|false|true|true", await(panel), "synthesis events and voice discovery");
            Check.isTrue(output.nonzero > 1000, "audio output writes non-silent PCM samples");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Checks pending cancellation, pause preservation, unsupported locale and absent output. / 대기 취소, 일시정지 보존, 미지원 언어 및 출력 부재를 검증한다. */
    public void testSpeechCancellationAndMissingDevice() throws Exception {
        SwingWebPanel panel = new SwingWebPanel() {
            /** Simulates a host with no usable audio line. / 사용 가능한 오디오 라인이 없는 호스트를 모사한다. */
            protected AudioOutputFactory createAudioOutputFactory() {
                return new AudioOutputFactory() {
                    /** Fails to allocate an audio device. / 오디오 장치 할당을 실패시킨다. */
                    public AudioOutput open(int rate, int channels) throws MediaException {
                        throw new MediaException(MediaException.Kind.ACCESS_FAILED, "No audio line in fixture");
                    }
                };
            }
        };
        TestHttpServer server = new TestHttpServer();
        try {
            run(server, panel, "<script>let s=speechSynthesis,log=[];s.pause();"
                    + "let a=new SpeechSynthesisUtterance('Hello');"
                    + "a.onerror=e=>log.push(e.error,s.paused,s.pending);s.speak(a);log.push(s.pending,s.speaking);s.cancel();"
                    + "let b=new SpeechSynthesisUtterance('abc'),c=new SpeechSynthesisUtterance('speech');b.lang='ko';"
                    + "b.onerror=e=>log.push(e.error);c.onerror=e=>{log.push(e.error,e instanceof SpeechSynthesisErrorEvent);"
                    + "report(log.join('|'));};s.speak(b);s.speak(c);setTimeout(()=>s.resume(),20);</script>");
            Check.equal("true|false|canceled|true|true|language-unavailable|audio-hardware|true", await(panel),
                    "failed work advances the queue and does not claim to speak");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Opens one local document and directs script results to its storage. / 로컬 문서를 열고 스크립트 결과를 문서 저장소에 기록한다. */
    private static void run(TestHttpServer server, SwingWebPanel panel, String script) throws Exception {
        server.routeFixed("/speech", TestHttpServer.Response.html("<!doctype html><html lang=en-US>"
                + "<script>function report(value){sessionStorage.setItem('speech-result',value);}"
                + "window.onerror=function(e){report('error:'+e);};</script>" + script));
        server.start();
        panel.setPage(server.url("/speech"));
    }

    /** Waits for the script's event-driven result. / 이벤트로 전달하는 스크립트 결과를 기다린다. */
    private static String await(SwingWebPanel panel) throws Exception {
        long until = System.currentTimeMillis() + 9000;
        while (System.currentTimeMillis() < until) { // 로컬 페이지가 결과를 기록할 때까지 기다린다.
            for (StorageEntry entry : panel.getSessionStorage()) { // 스크립트 결과의 키를 찾는다.
                if ("speech-result".equals(entry.getKey())) {
                    return entry.getValue();
                }
            }
            Thread.sleep(20);
        }
        throw new AssertionError("No speech result at " + panel.getPage());
    }

    /** Audio line fixture that consumes a small buffer at approximately the real sample rate. / 실제 표본율에 가깝게 작은 버퍼를 소비하는 오디오 라인 시험 자료. */
    private static final class Recording implements AudioOutput {
        /** Number of nonzero frames accepted by this output. / 출력이 받은 0이 아닌 프레임 수. */
        volatile int nonzero;
        /** Queued data not yet simulated as playing. / 아직 재생하지 않은 것으로 모사한 데이터. */
        private long queued;
        /** Last timestamp used to simulate consumption. / 모사 소비에 사용한 최근 시각. */
        private long last = System.nanoTime();
        /** Whether consumption is active. / 모사 소비가 활성인지 여부. */
        private boolean active;

        /** Creates a stopped output for the integration test. / 통합 시험에 쓸 정지 상태 출력을 만든다. */
        Recording() {
        }

        /** Adds available frames to the small buffer and verifies that some hold nonzero samples. / 작은 버퍼에 프레임을 넣고 0이 아닌 표본 수를 기록한다. */
        public int write(byte[] data, int offset, int length) {
            int frames = Math.min(length / 2, (int) (256 - getQueuedFrames()));
            for (int i = offset; i < offset + frames * 2; i += 2) { // 모노 프레임마다 무음 여부를 기록한다.
                if ((data[i] | data[i + 1]) != 0) {
                    nonzero++;
                }
            }
            queued += frames;
            return frames * 2;
        }

        /** Reports frames that have yet to be consumed by the test clock. / 시험 시계가 아직 소비하지 않은 프레임 수를 반환한다. */
        public long getQueuedFrames() {
            long now = System.nanoTime();
            long consume = (now - last) * 22050 / 1000000000L;
            if (active && consume > 0) {
                queued = Math.max(0, queued - consume);
                last = now;
            }
            return queued;
        }

        /** Restarts sample consumption. / 표본 소비를 재개한다. */
        public void start() {
            last = System.nanoTime();
            active = true;
        }

        /** Pauses sample consumption. / 표본 소비를 일시정지한다. */
        public void stop() {
            getQueuedFrames();
            active = false;
        }

        /** Clears the test queue. / 시험 큐를 비운다. */
        public void flush() {
            queued = 0;
        }

        /** Stops the test output and clears outstanding samples. / 시험 출력을 멈추고 남은 표본을 비운다. */
        public void close() {
            stop();
            flush();
        }
    }
}
