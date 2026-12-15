package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import javax.sound.sampled.AudioFormat;
import org.duckdns.hjow.swingwebpanel.media.DecodeLimits;
import org.duckdns.hjow.swingwebpanel.media.audio.AudioDecoders;
import org.duckdns.hjow.swingwebpanel.media.audio.PcmSource;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises recording through native capture, the document loop and the audio decoder. / 네이티브 캡처와 문서 루프 및 오디오 디코더를 거쳐 녹음을 검증한다. */
public final class MediaRecorderApiTest {
    /** Constructs the suite. / 시험 모음을 만든다. */
    public MediaRecorderApiTest() {
    }

    /** Verifies MIME declarations, BlobEvent and recorder errors. / MIME 선언과 BlobEvent 및 녹음 오류를 검증한다. */
    public void testInterfaceAndInvalidState() {
        WebFixture page = new WebFixture("https://example.test/", "");
        try {
            Check.equal("true,true,true,true,false,false", page.js(
                    "['','audio/webm;codecs=vorbis','audio/ogg;codecs=flac','audio/ogg;codecs=vorbis',"
                    + "'audio/mp4;codecs=mp4a.40.2','video/webm;codecs=vp8'].map(x=>MediaRecorder.isTypeSupported(x)).join()"), "MIME support");
            Check.equal("true,true,true,true,5", page.js("const b=new Blob(['abc']),e=new BlobEvent('data',{data:b,timecode:5,bubbles:true});"
                    + "[e instanceof BlobEvent,e instanceof Event,e.data===b,e.bubbles,e.timecode].join()"), "BlobEvent construction");
            Check.equal("true,true,NotSupportedError,InvalidStateError,InvalidStateError,InvalidStateError", page.js(
                    "var s=new MediaStream(),r=new MediaRecorder(s);"
                    + "[r instanceof EventTarget,r.stream===s,...['start','requestData','pause','resume'].map(m=>"
                    + "{try{r[m]()}catch(e){return e.name}})].join()"), "unsupported streams and inactive commands");
        } finally {
            page.scripts.dispose();
        }
    }

    /** Checks exact stereo PCM across pause, mute and data slices. / 일시정지·음소거·데이터 조각 전후의 정확한 스테레오 PCM을 검증한다. */
    public void testFlacRecordingSlicesAndPause() throws Exception {
        WebFixture page = new WebFixture("https://example.test/", "");
        Microphone microphone = new Microphone();
        try {
            start(page, microphone, "audio/ogg;codecs=flac", "");
            byte[] before = microphone.deliver(12000, -3100);
            byte[] next = microphone.deliver(9001, 2713);
            Check.equal("paused", page.js("r.pause();r.requestData();r.state"), "state after pause");
            MediaSourceApiTest.await(page, "chunks.length===1");
            microphone.deliver(111, 5500);
            Check.equal("recording", page.js("s.getAudioTracks()[0].enabled=false;r.resume();r.state"), "state after resume");
            microphone.deliver(800, -999);
            Check.equal("inactive", page.js("r.stop();r.state"), "state after stop");
            MediaSourceApiTest.await(page, "events[events.length-1]==='stop'");
            Check.equal("start,pause,data,resume,data,stop", page.js("events.join()"), "trusted event order");
            Check.equal("true,true", page.js("[chunks.every(b=>b.type===r.mimeType&&b.size>0),"
                    + "times[0]===0&&times[1]>=times[0]].join()"), "nonempty, monotonic BlobEvent data");
            byte[] observed = decode(page);
            byte[] expected = new byte[before.length * 3];
            System.arraycopy(before, 0, expected, 0, before.length);
            System.arraycopy(next, 0, expected, before.length, next.length);
            Check.isTrue(Arrays.equals(expected, observed), "stereo PCM preserves both channels and only the disabled track is silenced");
        } finally {
            page.scripts.dispose();
        }
    }

    /** Checks timed WebM output, automatic stop and track membership failure. / 시간 분할 WebM 출력과 자동 정지 및 트랙 구성 오류를 검증한다. */
    public void testWebmRecordingTimeslicesAndTrackEnd() throws Exception {
        WebFixture page = new WebFixture("https://example.test/", "");
        Microphone microphone = new Microphone();
        try {
            start(page, microphone, "", "30");
            microphone.deliver(7400, -2600);
            microphone.deliver(7400, -2600);
            MediaSourceApiTest.await(page, "chunks.some(b=>b.size>0)");
            page.js("s.getAudioTracks()[0].stop()");
            MediaSourceApiTest.await(page, "events[events.length-1]==='stop'");
            Check.equal("inactive;audio/webm;codecs=vorbis", page.js("r.state+';'+r.mimeType"), "automatic stop and default MIME");
            Check.equal(2560, decode(page).length, "recorded stereo sample count");
        } finally {
            page.scripts.dispose();
        }

        page = new WebFixture("https://example.test/", "");
        try {
            start(page, new Microphone(), "", "");
            page.js("s.addTrack(s.getAudioTracks()[0].clone())");
            MediaSourceApiTest.await(page, "events[events.length-1]==='stop'");
            Check.equal("start,InvalidModificationError,data,stop", page.js("events.join()"), "membership failure event order");
            Check.equal("inactive", page.js("r.state"), "state after membership failure");
        } finally {
            page.scripts.dispose();
        }
    }

    /** Connects a permitted synthetic microphone and installs observable recorder handlers. / 허용한 합성 마이크를 연결하고 관찰할 녹음 핸들러를 설치한다. */
    private static void start(WebFixture page, final Microphone microphone, String type, String timeslice) throws Exception {
        page.env.captureProvider = new MediaCaptureProvider() {
            /** Supplies the synthetic audio source. / 합성 오디오 출처를 제공한다. */
            public Audio openAudio() {
                return microphone;
            }

            /** Supplies no video source. / 영상 출처 없음으로 응답한다. */
            public Video openVideo() {
                return null;
            }
        };
        page.js("var s,r,events=[],chunks=[],times=[];navigator.mediaDevices.getUserMedia({audio:true}).then(input=>{"
                + "s=input;r=new MediaRecorder(s,{mimeType:'" + type + "'});"
                + "for(const n of ['start','stop','pause','resume'])r['on'+n]=e=>events.push(e.isTrusted?n:'untrusted');"
                + "r.onerror=e=>events.push(e.isTrusted&&e.error instanceof DOMException?e.error.name:'untrusted error');"
                + "r.ondataavailable=e=>{events.push(e.isTrusted&&e instanceof BlobEvent?'data':'untrusted data');"
                + "chunks.push(e.data);times.push(e.timecode);};r.start(" + timeslice + ");});");
        MediaSourceApiTest.await(page, "events[0]==='start'");
        Check.isTrue(microphone.reads.tryAcquire(5, TimeUnit.SECONDS), "audio capture entered its first read");
    }

    /** Decodes the joined JavaScript Blob using the product audio path. / 합친 JavaScript Blob을 제품 오디오 경로로 복호한다. */
    private static byte[] decode(WebFixture page) throws Exception {
        page.js("var joined=new Blob(chunks,{type:r.mimeType});");
        BlobApi.BlobObject blob = (BlobApi.BlobObject) page.scripts.getRealm().getGlobalObject().get("joined");
        PcmSource source = AudioDecoders.open(blob.bytes(), page.js("r.mimeType"), DecodeLimits.DEFAULT);
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] bytes = new byte[4096];
            int size;
            while ((size = source.read(bytes, 0, bytes.length)) >= 0) { // 연속 컨테이너의 PCM을 끝까지 읽는다.
                output.write(bytes, 0, size);
            }
            return output.toByteArray();
        } finally {
            source.close();
        }
    }

    /** Supplies timed-by-test 16 kHz stereo PCM without using a device. / 장치 없이 시험이 시점을 제어하는 16 kHz 스테레오 PCM을 공급한다. */
    private static final class Microphone implements MediaCaptureProvider.Audio {
        /** PCM blocks waiting for capture. / 캡처 대기 중인 PCM 블록. */
        private final LinkedBlockingQueue<byte[]> queue = new LinkedBlockingQueue<byte[]>();
        /** Signals that the capture loop completed its prior read and callbacks. / 캡처 반복이 직전 읽기·콜백을 완료했음을 알린다. */
        final Semaphore reads = new Semaphore(0);

        /** Returns the native stereo device format. / 장치의 스테레오 형식을 반환한다. */
        public AudioFormat getFormat() {
            return new AudioFormat(16000, 16, 2, true, false);
        }

        /** Identifies the synthetic capture device. / 합성 캡처 장치를 식별한다. */
        public String getLabel() {
            return "Stereo recorder fixture";
        }

        /** Reads the next submitted block or signals end of stream. / 다음으로 보낸 블록을 읽거나 스트림 끝을 알린다. */
        public int read(byte[] buffer) throws IOException {
            reads.release();
            try {
                byte[] block = queue.take();
                System.arraycopy(block, 0, buffer, 0, block.length);
                return block.length;
            } catch (InterruptedException interrupted) {
                throw new IOException(interrupted);
            }
        }

        /** Releases any waiting capture loop. / 대기 중인 캡처 반복을 해제한다. */
        public void close() {
            queue.offer(new byte[0]);
        }

        /** Delivers one full block of two independent channel values. / 서로 다른 두 채널 값으로 완전한 블록 하나를 공급한다. */
        byte[] deliver(int left, int right) throws Exception {
            byte[] pcm = new byte[1280];
            for (int i = 0; i < pcm.length; i += 4) { // 리틀 엔디언 스테레오 샘플을 차례대로 기록한다.
                pcm[i] = (byte) left;
                pcm[i + 1] = (byte) (left >> 8);
                pcm[i + 2] = (byte) right;
                pcm[i + 3] = (byte) (right >> 8);
            }
            queue.offer(pcm);
            Check.isTrue(reads.tryAcquire(5, TimeUnit.SECONDS), "audio capture handed this block to the recorder");
            return pcm;
        }
    }
}
