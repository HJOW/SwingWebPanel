package org.duckdns.hjow.swingwebpanel.js.host;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import org.duckdns.hjow.swingwebpanel.content.xhtml.XhtmlParser;
import org.duckdns.hjow.swingwebpanel.content.xhtml.XhtmlResult;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Event;
import org.duckdns.hjow.swingwebpanel.dom.EventTarget;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.media.speech.SpeechPlayback;

/** Window Web Speech synthesis bindings and the utterance queue. / Window의 Web Speech 합성 바인딩과 발화 큐. */
public final class SpeechSynthesisApi extends EventTarget {
    /** Upper bound of one utterance in UTF-16 code units. / 발화 하나의 UTF-16 코드 단위 상한. */
    private static final int MAX_TEXT = 32767;
    /** Maximum queued utterances for one window. / 창 하나에 대기시킬 수 있는 최대 발화 수. */
    private static final int MAX_PENDING = 256;
    /** Utterance event handlers initialized on its prototype. / 발화 프로토타입에 설치하는 이벤트 핸들러. */
    private static final String[] UTTERANCE_EVENTS = {"start", "end", "error", "pause", "resume", "mark", "boundary"};
    /** Owning script page. / 발화 큐를 소유한 스크립트 페이지. */
    private final PageScripts page;
    /** One bundled voice. / 번들 음성 하나. */
    private final Voice voice = new Voice();
    /** Pending utterances in order of submission. / 제출한 순서의 대기 발화. */
    private final Deque<Job> pending = new ArrayDeque<Job>();
    /** Job assigned to the audio thread, or null when idle. / 오디오 스레드에 할당한 작업이며 유휴 상태이면 null. */
    private Job current;
    /** Whether the queue is currently paused. / 현재 큐의 일시정지 여부. */
    private boolean paused;
    /** Whether the window has discovered its installed voice. / 창에서 설치한 음성을 발견했는지 여부. */
    private boolean voicesReady;
    /** Stops the audio and suppresses all queued speech callbacks. / 음성 출력을 중단하고 예정된 음성 콜백을 막는 상태. */
    private volatile boolean closed;

    /** Creates the speech synthesizer for a Window. / Window의 음성 합성기를 만든다. */
    private SpeechSynthesisApi(PageScripts page) {
        this.page = page;
    }

    /** Installs the synthesis interfaces and the Window's SameObject property. / 음성 합성 인터페이스와 Window의 SameObject 프로퍼티를 설치한다. */
    public static SpeechSynthesisApi install(PageScripts page) {
        final SpeechSynthesisApi api = new SpeechSynthesisApi(page);
        final DomBridge bridge = page.getBridge();
        final JsRealm realm = page.getRealm();
        bridge.addPriorityClassifier(new DomBridge.Classifier() {
            /** Selects the speech interface before generic EventTarget and Event wrappers. / 일반 EventTarget과 Event 래퍼 전에 음성 인터페이스를 고른다. */
            public String classify(Object value) {
                if (value instanceof SpeechSynthesisApi) {
                    return "SpeechSynthesis";
                }
                if (value instanceof Utterance) {
                    return "SpeechSynthesisUtterance";
                }
                if (value instanceof Voice) {
                    return "SpeechSynthesisVoice";
                }
                if (value instanceof SpeechError) {
                    return "SpeechSynthesisErrorEvent";
                }
                return value instanceof SpeechEvent ? "SpeechSynthesisEvent" : null;
            }
        });
        JsObject synth = bridge.defineInterface("SpeechSynthesis", "EventTarget", SpeechSynthesisApi.class,
                new String[] {"a:pending", "a:speaking", "a:paused", "m:cancel()", "m:pause()", "m:resume()", "m:getVoices()"}).getPrototype();
        bridge.getEventHandlers().define(synth, SpeechSynthesisApi.class, new String[] {"voiceschanged"});
        final JsObject utter = bridge.defineInterface("SpeechSynthesisUtterance", "EventTarget", Utterance.class,
                new String[] {"a:text=", "a:lang=", "a:voice", "a:volume=", "a:rate=", "a:pitch="}).getPrototype();
        bridge.getEventHandlers().define(utter, Utterance.class, UTTERANCE_EVENTS);
        JsObject voiceGetter = (JsObject) utter.getOwnProperty("voice").get;
        utter.defineAccessor("voice", voiceGetter, realm.newFunction("set voice", 1, new NativeFunction.Call() {
            /** Assigns a voice or clears the optional selection. / 음성을 지정하거나 선택한 음성을 해제한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Utterance target = require(self, Utterance.class);
                JsValue value = Js.arg(args, 0);
                target.voice = value.isNullOrUndefined() ? null : require(value, Voice.class);
                return Js.UNDEFINED;
            }
        }), true, true);
        bridge.defineInterface("SpeechSynthesisVoice", null, Voice.class,
                new String[] {"a:voiceURI", "a:name", "a:lang", "a:localService", "a:default"});
        JsObject eventPrototype = bridge.defineInterface("SpeechSynthesisEvent", "Event", SpeechEvent.class,
                new String[] {"a:utterance", "a:charIndex", "a:charLength", "a:elapsedTime", "a:name"}).getPrototype();
        JsObject errorPrototype = bridge.defineInterface("SpeechSynthesisErrorEvent", "SpeechSynthesisEvent", SpeechError.class,
                new String[] {"a:error"}).getPrototype();
        constructEvents(bridge, realm, eventPrototype, errorPrototype);
        bridge.setConstructor("SpeechSynthesisUtterance", new NativeFunction(realm, "SpeechSynthesisUtterance", 0, noCall(),
                new NativeFunction.Construct() {
                    /** Constructs an unscheduled utterance from the optional text. / 선택 텍스트로 아직 예약되지 않은 발화를 만든다. */
                    public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                        JsValue text = Js.arg(args, 0);
                        JsObject result = bridge.wrap(new Utterance(text.isUndefined() ? "" : Ops.toString(text)));
                        result.setPrototypeOf(Ops.getPrototypeFromConstructor(r, newTarget, utter));
                        return result;
                    }
                }));
        synth.defineData("speak", realm.newFunction("speak", 1, new NativeFunction.Call() {
            /** Transfers an utterance into this speech queue. / 발화를 이 음성 큐에 넣는다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                require(self, SpeechSynthesisApi.class).enqueue(require(Js.arg(args, 0), Utterance.class));
                return Js.UNDEFINED;
            }
        }), true, true, true);
        realm.getGlobalObject().defineAccessor("speechSynthesis", realm.newFunction("get speechSynthesis", 0, new NativeFunction.Call() {
            /** Returns the Window's stable synthesis controller. / Window의 동일 음성 합성 제어 객체를 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return bridge.wrap(api);
            }
        }), null, true, true);
        if (page.getEnvironment().getScheduler() == null) {
            api.voicesReady = true;
        } else {
            api.post(new Runnable() {
                /** Publishes the bundled voice and sends the discovery event. / 번들 음성의 목록을 게시하고 발견 이벤트를 보낸다. */
                public void run() {
                    api.voicesReady = true;
                    api.dispatchTrustedEvent(new Event("voiceschanged"));
                }
            });
        }
        return api;
    }

    /** Binds the constructors for author-created speech events. / 작성자가 만드는 음성 이벤트의 생성자를 바인딩한다. */
    private static void constructEvents(final DomBridge bridge, JsRealm realm, JsObject eventPrototype, JsObject errorPrototype) {
        for (final boolean error : new boolean[] {false, true}) { // 일반 이벤트와 오류 이벤트의 딕셔너리 필드를 각각 확인한다.
            String name = error ? "SpeechSynthesisErrorEvent" : "SpeechSynthesisEvent";
            final JsObject prototype = error ? errorPrototype : eventPrototype;
            bridge.setConstructor(name, new NativeFunction(realm, name, 2, noCall(), new NativeFunction.Construct() {
                /** Creates an untrusted event with Web IDL dictionary conversion. / Web IDL 딕셔너리를 변환해 비신뢰 이벤트를 만든다. */
                public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                    if (args.length < 2) {
                        throw JsException.typeError("Speech event requires type and options");
                    }
                    String type = Ops.toString(args[0]);
                    if (!(args[1] instanceof JsObject)) {
                        throw JsException.typeError("Speech event options must supply an utterance");
                    }
                    JsObject init = (JsObject) args[1];
                    boolean bubbles = Ops.toBoolean(init.get("bubbles"));
                    boolean cancelable = Ops.toBoolean(init.get("cancelable"));
                    boolean composed = Ops.toBoolean(init.get("composed"));
                    long index = Ops.toUint32(init.get("charIndex"));
                    long length = Ops.toUint32(init.get("charLength"));
                    double elapsed = number(init.get("elapsedTime"), 0);
                    JsValue label = init.get("name");
                    String eventName = label.isUndefined() ? "" : Ops.toString(label);
                    Utterance utterance = require(init.get("utterance"), Utterance.class);
                    SpeechEvent event;
                    if (error) {
                        String code = Ops.toString(init.get("error"));
                        if (!code.matches("canceled|interrupted|audio-busy|audio-hardware|network|synthesis-unavailable|synthesis-failed"
                                + "|language-unavailable|voice-unavailable|text-too-long|invalid-argument|not-allowed")) {
                            throw JsException.typeError("Invalid speech synthesis error code: " + code);
                        }
                        event = new SpeechError(type, utterance, index, length, elapsed, eventName, code, bubbles, cancelable);
                    } else {
                        event = new SpeechEvent(type, utterance, index, length, elapsed, eventName, bubbles, cancelable);
                    }
                    event.setComposed(composed);
                    JsObject result = bridge.wrap(event);
                    result.setPrototypeOf(Ops.getPrototypeFromConstructor(r, newTarget, prototype));
                    return result;
                }
            }));
        }
    }

    /** Creates a constructor call hook that requires the new operator. / new 연산자를 요구하는 생성자 호출 훅을 만든다. */
    private static NativeFunction.Call noCall() {
        return new NativeFunction.Call() {
            /** Rejects function-style calls. / 함수 형식 호출을 거부한다. */
            public JsValue call(JsRealm realm, JsValue self, JsValue[] args) {
                throw JsException.typeError("A Speech Synthesis constructor requires new");
            }
        };
    }

    /** Checks the Java target represented by a DOM wrapper. / DOM 래퍼가 나타내는 Java 대상을 검사한다. */
    private static <T> T require(JsValue value, Class<T> expected) {
        Object target = DomBridge.targetOf(value, expected);
        if (target == null) {
            throw JsException.typeError("Expected " + expected.getSimpleName() + " speech object");
        }
        return expected.cast(target);
    }

    /** Converts a restricted Web IDL float, normalizing it to single precision. / 제한 Web IDL float를 단정밀도로 변환한다. */
    private static double number(JsValue value, double fallback) {
        return value.isUndefined() ? fallback : finite(Ops.toNumber(value));
    }

    /** Checks that a converted single-precision value remains finite. / 단정밀도로 변환한 뒤에도 유한한 값인지 확인한다. */
    private static double finite(double value) {
        float result = (float) value;
        if (Float.isNaN(result) || Float.isInfinite(result)) {
            throw JsException.typeError("Speech synthesis values must be finite");
        }
        return result;
    }

    /** Returns the voices currently visible to the window. / 창에 현재 표시되는 음성 목록을 반환한다. */
    public List<Voice> getVoices() {
        return voicesReady ? Collections.singletonList(voice) : Collections.<Voice>emptyList();
    }

    /** Reports whether any utterance is waiting to start. / 시작 대기 중인 발화가 있는지 반환한다. */
    public synchronized boolean isPending() {
        return !pending.isEmpty() || current != null && !current.started;
    }

    /** Reports whether an utterance has started and has yet to complete. / 이미 시작했고 완료되지 않은 발화가 있는지 반환한다. */
    public synchronized boolean isSpeaking() {
        return current != null && current.started;
    }

    /** Reports the queue's independent pause state. / 큐의 독립 일시정지 상태를 반환한다. */
    public synchronized boolean isPaused() {
        return paused;
    }

    /** Pauses current and subsequent utterances. / 현재 발화와 후속 발화를 일시정지한다. */
    public synchronized void pause() {
        paused = true;
        if (current != null && current.playback != null) {
            current.playback.setPaused(true);
        }
    }

    /** Resumes the current utterance or starts the next pending job. / 현재 발화를 재개하거나 다음 대기 작업을 시작한다. */
    public synchronized void resume() {
        paused = false;
        if (current != null && current.playback != null) {
            current.playback.setPaused(false);
        }
        startNext();
    }

    /** Clears the utterance queue and posts cancellation or interruption events. / 발화 큐를 비우고 취소 또는 중단 이벤트를 예약한다. */
    public synchronized void cancel() {
        if (current != null) {
            Job removed = current;
            haltCurrent();
            queueError(removed, removed.started ? "interrupted" : "canceled");
        }
        while (!pending.isEmpty()) { // 아직 시작하지 않은 발화는 각각 canceled 오류를 받는다.
            queueError(pending.removeFirst(), "canceled");
        }
    }

    /** Stops all speech when the owning document is disposed. / 소유 문서를 폐기하면 모든 발화를 중단한다. */
    public synchronized void close() {
        closed = true;
        haltCurrent();
        pending.clear();
    }

    /** Stops and detaches the current job under the queue lock. / 큐 잠금 상태에서 현재 작업을 중단하고 분리한다. */
    private void haltCurrent() {
        if (current != null && current.playback != null) {
            current.playback.cancel();
        }
        current = null;
    }

    /** Takes exclusive ownership and snapshots the utterance options. / 발화의 배타 소유권을 갖고 옵션의 스냅샷을 만든다. */
    private synchronized void enqueue(Utterance utterance) {
        synchronized (utterance) {
            if (utterance.owner != null && utterance.owner != this) {
                throw JsException.typeError("Utterance belongs to a different speech synthesizer");
            }
            utterance.owner = this;
        }
        Job job = new Job(utterance);
        if (pending.size() >= MAX_PENDING || closed) {
            queueError(job, "synthesis-unavailable");
            return;
        }
        pending.addLast(job);
        startNext();
    }

    /** Starts the next eligible job and handles validation failures as queued errors. / 시작 가능한 다음 작업을 진행하고 입력 오류를 이벤트로 예약한다. */
    private void startNext() {
        if (closed || paused || current != null || pending.isEmpty()) {
            return;
        }
        final Job job = pending.removeFirst();
        current = job;
        String lang = job.utterance.getLang();
        if (lang.length() == 0 && page.getDocument().getDocumentElement() != null) {
            lang = page.getDocument().getDocumentElement().getAttribute("lang");
        }
        String locale = lang == null ? "" : lang.toLowerCase(Locale.US);
        String error = job.text.length() > MAX_TEXT ? "text-too-long" : job.voice != null && job.voice != voice ? "voice-unavailable"
                : job.voice == null && locale.length() != 0 && !"en".equals(locale) && !locale.startsWith("en-") ? "language-unavailable" : null;
        if (error != null) {
            job.failed(error);
            return;
        }
        String spoken = plainText(job.text);
        job.playback = new SpeechPlayback(page.getEnvironment().getAudioOutputFactory(), job, spoken, job.rate, job.pitch, job.volume);
        job.playback.start();
    }

    /** Extracts text from a well-formed SSML document without fetching resources. / 리소스를 가져오지 않고 올바른 SSML 문서에서 텍스트를 추출한다. */
    private static String plainText(String text) {
        if (!text.trim().startsWith("<")) {
            return text;
        }
        XhtmlResult xml = XhtmlParser.parseDocument(text, "about:blank");
        Element root = xml.getDocument().getDocumentElement();
        return xml.getError() == null && root != null && "speak".equals(root.getLocalName()) ? root.getTextContent() : text;
    }

    /** Posts a cancellation event on the page task queue without advancing another job. / 다른 발화를 진행하지 않고 페이지 작업 큐에 취소 이벤트를 예약한다. */
    private void queueError(final Job job, final String code) {
        post(new Runnable() {
            /** Delivers the cancellation reason. / 취소 원인을 전달한다. */
            public void run() {
                job.utterance.dispatchTrustedEvent(new SpeechError("error", job.utterance, job.charIndex, 0,
                        job.elapsed, "", code, false, false));
            }
        });
    }

    /** Schedules on the owner thread, with page script limits and close suppression. / 소유 스레드에 스크립트 한도를 적용하고 페이지 종료 시 억제하는 작업을 예약한다. */
    private void post(final Runnable task) {
        Scheduler scheduler = page.getEnvironment().getScheduler();
        if (!closed && scheduler != null) {
            scheduler.post(new Runnable() {
                /** Invokes a speech callback only for the current live page. / 여전히 활성인 페이지의 음성 콜백만 실행한다. */
                public void run() {
                    if (!closed) {
                        page.runTask(task);
                    }
                }
            }, 0);
        }
    }

    /** One submission, including its snapshot and audio-thread notifications. / 제출 옵션 스냅샷과 오디오 스레드 알림을 가진 작업 하나. */
    private final class Job implements SpeechPlayback.Listener {
        /** Event target for this job. / 이 작업의 이벤트 대상. */
        final Utterance utterance;
        /** Text captured at submission time. / 제출할 때 저장한 텍스트. */
        final String text;
        /** Voice from the submitted options. / 제출 옵션에서 선택한 음성. */
        final Voice voice;
        /** Speech rate captured at submission. / 제출할 때 저장한 속도. */
        final double rate;
        /** Speech pitch captured at submission. / 제출할 때 저장한 높이. */
        final double pitch;
        /** Speech volume captured at submission. / 제출할 때 저장한 음량. */
        final double volume;
        /** Whether a start event has reached the document. / 시작 이벤트가 문서에 전달됐는지 여부. */
        boolean started;
        /** Most recent character position delivered to the page. / 페이지에 전달한 최근 문자 위치. */
        int charIndex;
        /** Most recent elapsed time delivered to the page. / 페이지에 전달한 최근 경과 시간. */
        double elapsed;
        /** Playback operation after validation. / 입력 검사 뒤의 재생 작업. */
        SpeechPlayback playback;

        /** Captures the utterance's playback settings. / 발화의 재생 설정을 저장한다. */
        Job(Utterance utterance) {
            this.utterance = utterance;
            text = utterance.text;
            voice = utterance.voice;
            rate = utterance.rate;
            pitch = utterance.pitch;
            volume = utterance.volume;
        }

        /** Schedules trusted events from the audio thread. / 오디오 스레드가 보고한 신뢰 이벤트를 예약한다. */
        public void event(final String type, final int index, final int length, final double time) {
            post(new Runnable() {
                /** Publishes the current job's event and advances the queue after its end. / 현재 작업의 이벤트를 게시하고 종료 후 큐를 진행한다. */
                public void run() {
                    boolean end = "end".equals(type);
                    synchronized (SpeechSynthesisApi.this) {
                        if (current != Job.this) {
                            return;
                        }
                        started |= "start".equals(type);
                        charIndex = index;
                        elapsed = time;
                        if (end) {
                            current = null;
                        }
                    }
                    utterance.dispatchTrustedEvent(new SpeechEvent(type, utterance, index, length, time,
                            "boundary".equals(type) ? "word" : "", false, false));
                    if (end) {
                        advance();
                    }
                }
            });
        }

        /** Schedules a terminal failure and advances the queue. / 종료 오류를 예약하고 큐를 진행한다. */
        public void failed(final String error) {
            post(new Runnable() {
                /** Sends the job's terminal error when it still owns the audio slot. / 작업이 여전히 오디오 슬롯을 소유하면 종료 오류를 보낸다. */
                public void run() {
                    synchronized (SpeechSynthesisApi.this) {
                        if (current != Job.this) {
                            return;
                        }
                        current = null;
                    }
                    utterance.dispatchTrustedEvent(new SpeechError("error", utterance, charIndex, 0, elapsed, "", error, false, false));
                    advance();
                }
            });
        }
    }

    /** Starts the next job after a dispatched terminal event. / 종료 이벤트 전달 뒤에 다음 작업을 시작한다. */
    private synchronized void advance() {
        startNext();
    }

    /** Mutable speech options and the DOM event target for an utterance. / 가변 음성 옵션이 있고 DOM 이벤트를 받는 발화 객체. */
    public static final class Utterance extends EventTarget {
        /** Utterance text or SSML. / 발화 텍스트 또는 SSML. */
        private String text;
        /** Requested language tag. / 요청한 언어 태그. */
        private String lang = "";
        /** Optional voice selected by script. / 스크립트가 선택한 음성. */
        private Voice voice;
        /** Requested volume. / 요청한 음량. */
        private double volume = 1;
        /** Requested rate. / 요청한 속도. */
        private double rate = 1;
        /** Requested pitch. / 요청한 높이. */
        private double pitch = 1;
        /** Synthesizer with exclusive ownership after submission. / 제출 뒤 발화를 배타 소유하는 합성기. */
        private SpeechSynthesisApi owner;

        /** Creates an utterance holding the provided text. / 전달한 텍스트를 가진 발화를 만든다. */
        Utterance(String text) { this.text = text; }
        /** Returns the input text. / 입력 텍스트를 반환한다. */
        public String getText() { return text; }
        /** Updates the input text. / 입력 텍스트를 바꾼다. */
        public void setText(String value) { text = value; }
        /** Returns the specified language tag. / 지정한 언어 태그를 반환한다. */
        public String getLang() { return lang; }
        /** Updates the specified language. / 지정한 언어를 바꾼다. */
        public void setLang(String value) { lang = value; }
        /** Returns the selected voice or null for the default. / 선택한 음성을 반환하며 기본값이면 null을 반환한다. */
        public Voice getVoice() { return voice; }
        /** Returns the specified volume. / 지정한 음량을 반환한다. */
        public double getVolume() { return volume; }
        /** Updates the volume after Web IDL conversion. / Web IDL 변환 후 음량을 바꾼다. */
        public void setVolume(double value) { volume = finite(value); }
        /** Returns the specified rate. / 지정한 속도를 반환한다. */
        public double getRate() { return rate; }
        /** Updates the rate after Web IDL conversion. / Web IDL 변환 후 속도를 바꾼다. */
        public void setRate(double value) { rate = finite(value); }
        /** Returns the specified pitch. / 지정한 높이를 반환한다. */
        public double getPitch() { return pitch; }
        /** Updates the pitch after Web IDL conversion. / Web IDL 변환 후 높이를 바꾼다. */
        public void setPitch(double value) { pitch = finite(value); }
    }

    /** Describes one built-in voice. / 내장 음성 하나를 설명한다. */
    public static final class Voice {
        /** Creates the built-in American English voice. / 내장 미국 영어 음성을 만든다. */
        Voice() { }
        /** Returns the voice's stable URI. / 음성의 고정 URI를 반환한다. */
        public String getVoiceURI() { return "urn:swingwebpanel:speech:en-US"; }
        /** Returns the display name. / 표시 이름을 반환한다. */
        public String getName() { return "American English"; }
        /** Returns the language tag. / 언어 태그를 반환한다. */
        public String getLang() { return "en-US"; }
        /** Reports local operation. / 로컬 동작을 나타낸다. */
        public boolean isLocalService() { return true; }
        /** Reports default selection. / 기본 선택을 나타낸다. */
        public boolean isDefault() { return true; }
    }

    /** DOM speech event with a reference to its utterance and source location. / 발화와 원문 위치를 담는 DOM 음성 이벤트. */
    public static class SpeechEvent extends Event {
        /** Source utterance. / 이벤트의 발화 객체. */
        private final Utterance utterance;
        /** UTF-16 offset. / UTF-16 단위의 위치. */
        private final long index;
        /** UTF-16 length of the boundary. / 이벤트 범위의 UTF-16 길이. */
        private final long length;
        /** Elapsed synthesis time in seconds. / 초 단위 합성 경과 시간. */
        private final double elapsed;
        /** Boundary or mark name. / 경계 또는 마크 이름. */
        private final String name;

        /** Creates a speech event with the standard event flags. / 표준 이벤트 플래그를 사용해 음성 이벤트를 만든다. */
        SpeechEvent(String type, Utterance utterance, long index, long length, double elapsed, String name, boolean bubbles, boolean cancelable) {
            super(type, bubbles, cancelable);
            this.utterance = utterance;
            this.index = index;
            this.length = length;
            this.elapsed = elapsed;
            this.name = name;
        }

        /** Returns the utterance associated with the event. / 이벤트에 해당하는 발화를 반환한다. */
        public Utterance getUtterance() { return utterance; }
        /** Returns the UTF-16 offset. / UTF-16 위치를 반환한다. */
        public long getCharIndex() { return index; }
        /** Returns the UTF-16 text length. / UTF-16 텍스트 길이를 반환한다. */
        public long getCharLength() { return length; }
        /** Returns the elapsed time in seconds. / 초 단위 경과 시간을 반환한다. */
        public double getElapsedTime() { return elapsed; }
        /** Returns the boundary or mark name. / 경계 또는 마크 이름을 반환한다. */
        public String getName() { return name; }
    }

    /** Speech event carrying a terminal error code. / 종료 오류 코드를 담은 음성 이벤트. */
    public static final class SpeechError extends SpeechEvent {
        /** Web Speech error classification. / Web Speech 오류 분류. */
        private final String error;

        /** Creates a synthesis error event. / 음성 합성 오류 이벤트를 만든다. */
        SpeechError(String type, Utterance utterance, long index, long length, double elapsed, String name, String error,
                boolean bubbles, boolean cancelable) {
            super(type, utterance, index, length, elapsed, name, bubbles, cancelable);
            this.error = error;
        }

        /** Returns the error code. / 오류 코드를 반환한다. */
        public String getError() { return error; }
    }
}
