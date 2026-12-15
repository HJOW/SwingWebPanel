package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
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
import org.duckdns.hjow.swingwebpanel.js.dom.IndexedObject;
import org.duckdns.hjow.swingwebpanel.js.host.BrowsingContext;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.js.host.WebRequestSource;
import org.duckdns.hjow.swingwebpanel.media.capture.MediaCaptureProvider;
import org.duckdns.hjow.swingwebpanel.media.speech.CommandCapture;
import org.duckdns.hjow.swingwebpanel.media.speech.KeywordRecognizer;

/** Installs secure Window speech recognition backed by local command models. / 로컬 명령어 모델을 사용하는 보안 Window 음성 인식을 설치한다. */
final class SpeechRecognitionApi {
    /** Event handler attributes of SpeechRecognition. / SpeechRecognition의 이벤트 핸들러 속성. */
    private static final String[] EVENTS = {"audiostart", "audioend", "soundstart", "soundend", "speechstart", "speechend", "result",
        "nomatch", "error", "start", "end"};

    /** Prevents instances of the interface installer. / 인터페이스 설치기의 인스턴스 생성을 막는다. */
    private SpeechRecognitionApi() {
    }

    /** Adds the constructor, event interfaces, and result collections to a secure Window. / 생성자, 이벤트 인터페이스 및 결과 컬렉션을 보안 Window에 추가한다. */
    static void install(final WebApis api, final PageScripts page) {
        final DomBridge bridge = api.bridge();
        final JsRealm realm = api.realm();
        bridge.addPriorityClassifier(new DomBridge.Classifier() {
            /** Resolves the speech-specific DOM interfaces before the generic ones. / 일반 DOM 인터페이스 이전에 음성 인식 전용 인터페이스를 고른다. */
            public String classify(Object value) {
                if (value instanceof Recognition) {
                    return "SpeechRecognition";
                }
                if (value instanceof ErrorEvent) {
                    return "SpeechRecognitionErrorEvent";
                }
                if (value instanceof ResultEvent) {
                    return "SpeechRecognitionEvent";
                }
                if (value instanceof ResultList) {
                    return "SpeechRecognitionResultList";
                }
                if (value instanceof Result) {
                    return "SpeechRecognitionResult";
                }
                return value instanceof Alternative ? "SpeechRecognitionAlternative" : null;
            }
        });
        final JsObject prototype = bridge.defineInterface("SpeechRecognition", "EventTarget", Recognition.class,
                new String[] {"a:lang=", "a:continuous=", "a:interimResults=", "a:unspokenPunctuation=", "a:processLocally=",
                    "a:maxAlternatives=", "m:start()", "m:stop()", "m:abort()"}).getPrototype();
        bridge.getEventHandlers().define(prototype, Recognition.class, EVENTS);
        bridge.defineInterface("SpeechRecognitionAlternative", null, Alternative.class, new String[] {"a:transcript", "a:confidence"});
        bridge.defineInterface("SpeechRecognitionResult", null, Result.class, new String[] {"a:length", "m:item(int)", "a:isFinal",
            "a:speechStartTime", "a:speechEndTime"});
        bridge.defineInterface("SpeechRecognitionResultList", null, ResultList.class, new String[] {"a:length", "m:item(int)"});
        bridge.defineInterface("SpeechRecognitionEvent", "Event", ResultEvent.class, new String[] {"a:resultIndex", "a:results"});
        bridge.defineInterface("SpeechRecognitionErrorEvent", "Event", ErrorEvent.class, new String[] {"a:error", "a:message"});
        IndexedObject.Source indexed = new IndexedObject.Source() {
            /** Returns the collection size used by indexed DOM getters. / DOM 인덱스 접근자가 사용하는 컬렉션의 크기를 반환한다. */
            public int length(Object object) {
                return ((Items) object).getLength();
            }

            /** Reads an item from a speech result list or alternative list. / 음성 인식 결과 또는 대안 목록에서 항목을 읽는다. */
            public Object item(Object object, int index) {
                return ((Items) object).item(index);
            }

            /** Speech result collections expose only numeric indexes. / 음성 인식 결과 컬렉션은 숫자 인덱스만 제공한다. */
            public Object named(Object object, String name) {
                return null;
            }
        };
        bridge.setIndexed("SpeechRecognitionResult", indexed);
        bridge.setIndexed("SpeechRecognitionResultList", indexed);
        NativeFunction ctor = new NativeFunction(realm, "SpeechRecognition", 0, new NativeFunction.Call() {
            /** Rejects a function call on the constructor. / 생성자에 대한 함수 호출을 거부한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                throw JsException.typeError("SpeechRecognition must be called with new");
            }
        }, new NativeFunction.Construct() {
            /** Creates one independent recognition state machine for this Window. / 이 Window의 독립 인식 상태 객체를 만든다. */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                JsObject result = bridge.wrap(new Recognition(api, page));
                result.setPrototypeOf(Ops.getPrototypeFromConstructor(r, newTarget, prototype));
                return result;
            }
        });
        bridge.setConstructor("SpeechRecognition", ctor);
        realm.getGlobalObject().defineBuiltin("webkitSpeechRecognition", ctor);
    }

    /** The live script object and settings of a single SpeechRecognition object. / SpeechRecognition 객체 하나의 라이브 스크립트 상태 및 설정. */
    public static final class Recognition extends EventTarget {
        /** Page Web API scheduling and disposal service. / 페이지 Web API의 작업 예약 및 폐기 서비스. */
        private final WebApis api;
        /** Owner that supplies approved input devices. / 승인된 입력 장치를 제공하는 소유자. */
        private final PageScripts page;
        /** Requested recognition language. / 요청한 인식 언어. */
        private String lang = "";
        /** Whether to continue after the first command. / 첫 명령 뒤에 계속 인식할지 여부. */
        private boolean continuous;
        /** Whether to report interim result candidates. / 잠정 결과 후보를 보고할지 여부. */
        private boolean interimResults;
        /** Whether the caller requested automatic sentence punctuation. / 호출자가 문장 부호의 자동 삽입을 요청했는지 여부. */
        private boolean unspokenPunctuation;
        /** Whether the caller requires offline operation. / 호출자가 오프라인 동작을 요구했는지 여부. */
        private boolean processLocally;
        /** Requested alternative count. / 요청한 대안 수. */
        private long maxAlternatives = 1;
        /** Active start request until its end callback. / 종료 콜백을 받기 전까지 활성인 시작 요청. */
        private Session session;

        /** Attaches a recognizer to an owning page. / 소유 페이지에 인식기를 연결한다. */
        Recognition(WebApis api, PageScripts page) {
            this.api = api;
            this.page = page;
        }

        /** Returns the requested language. / 요청한 언어를 반환한다. */
        public String getLang() { return lang; }
        /** Sets the requested language. / 요청 언어를 설정한다. */
        public void setLang(String value) { lang = value; }
        /** Returns the continuous option. / 연속 인식 옵션을 반환한다. */
        public boolean isContinuous() { return continuous; }
        /** Sets the continuous option. / 연속 인식 옵션을 설정한다. */
        public void setContinuous(boolean value) { continuous = value; }
        /** Returns whether provisional results were requested. / 잠정 결과를 요청했는지 반환한다. */
        public boolean isInterimResults() { return interimResults; }
        /** Updates the provisional result preference. / 잠정 결과 설정을 바꾼다. */
        public void setInterimResults(boolean value) { interimResults = value; }
        /** Returns the punctuation preference. / 문장 부호 자동 삽입 설정을 반환한다. */
        public boolean isUnspokenPunctuation() { return unspokenPunctuation; }
        /** Updates the punctuation preference. / 문장 부호 자동 삽입 설정을 바꾼다. */
        public void setUnspokenPunctuation(boolean value) { unspokenPunctuation = value; }
        /** Returns the local-processing preference. / 로컬 처리 설정을 반환한다. */
        public boolean isProcessLocally() { return processLocally; }
        /** Updates the local-processing preference. / 로컬 처리 설정을 바꾼다. */
        public void setProcessLocally(boolean value) { processLocally = value; }
        /** Returns the requested count of alternatives. / 요청한 후보 개수를 반환한다. */
        public long getMaxAlternatives() { return maxAlternatives; }
        /** Stores the Web IDL unsigned long alternative limit. / Web IDL unsigned long 후보 상한을 저장한다. */
        public void setMaxAlternatives(double value) { maxAlternatives = Ops.toUint32(value); }

        /** Checks permission before requesting a live microphone and validates the selected language. / 실제 마이크를 요청하기 전에 권한과 선택 언어를 확인한다. */
        public void start() {
            if (session != null) {
                throw api.domError("InvalidStateError", "Speech recognition is already running");
            }
            final Session current = new Session(this);
            session = current;
            BrowsingContext context = page.getEnvironment().getBrowsingContext();
            if (!api.active() || context != null && context.getMessageScripts() != page || !current.authorized()) {
                current.reject("not-allowed", "Speech recognition requires a microphone grant");
                return;
            }
            String language = lang;
            if (language.length() == 0) {
                Element root = page.getDocument().getDocumentElement();
                language = root == null ? "" : root.getAttribute("lang");
            }
            String normalized = language == null ? "" : language.toLowerCase(Locale.US);
            if (normalized.length() != 0 && !"en".equals(normalized) && !"en-us".equals(normalized)) {
                current.reject("language-not-supported", "The local command model supports en-US");
                return;
            }
            MediaCaptureProvider provider = page.getEnvironment().getMediaCaptureProvider();
            if (provider == null) {
                current.reject("audio-capture", "The host has no microphone provider");
                return;
            }
            current.capture = new CommandCapture(provider, current, continuous, interimResults);
            api.track(current);
            current.capture.start();
        }

        /** Ends capture and asks the recognizer to use any already captured speech. / 캡처를 끝내고 이미 캡처한 발화로 인식하도록 요청한다. */
        public void stop() {
            if (session != null && session.capture != null) {
                session.capture.stop(false);
            }
        }

        /** Ends capture and discards its pending result. / 캡처를 끝내고 대기 결과를 버린다. */
        public void abort() {
            if (session != null && session.capture != null) {
                session.aborted = true;
                session.capture.stop(true);
            }
        }
    }

    /** One device start and the ordered results generated while it is active. / 장치 시작과 활성 기간에 생성된 순서 있는 결과 하나. */
    private static final class Session implements CommandCapture.Listener, WebRequestSource.Call {
        /** Recognizer to notify and release at completion. / 완료 시 알리고 해제할 인식기. */
        final Recognition owner;
        /** Number of alternatives requested at start. / 시작할 때 요청된 후보 수. */
        final int alternatives;
        /** Finalized results in order. / 순서대로 저장한 확정 결과. */
        final List<Result> confirmed = new ArrayList<Result>();
        /** Worker that owns the microphone, if one was opened. / 마이크를 열었을 때 이를 소유하는 작업 스레드. */
        CommandCapture capture;
        /** Suppresses results already queued before abort. / 중단 전에 이미 예약한 결과를 억제한다. */
        boolean aborted;
        /** Whether the previous event contained a replaceable interim result. / 이전 이벤트에 교체 가능한 잠정 결과가 있었는지 여부. */
        boolean provisional;

        /** Captures the settings that must stay fixed throughout a live request. / 활성 요청 중 고정해야 할 설정을 저장한다. */
        Session(Recognition owner) {
            this.owner = owner;
            alternatives = (int) Math.min(owner.maxAlternatives, 8);
        }

        /** Checks the dynamic microphone grant. / 현재 마이크 권한을 확인한다. */
        public boolean authorized() {
            return owner.api.active() && owner.page.getEnvironment().allowsMediaCapture(false, true);
        }

        /** Emits a terminal validation error even when no audio thread was needed. / 오디오 스레드가 필요 없는 경우에도 종료 검사 오류를 보낸다. */
        void reject(String code, String message) {
            error(code, message);
            event("end");
        }

        /** Delivers a simple event message through the page task queue. / 페이지 작업 큐로 단순 이벤트를 전달한다. */
        public void event(final String type) {
            owner.api.post(new Runnable() {
                /** Releases the finished capture before dispatching end. / end 전달 전에 완료 캡처를 분리한다. */
                public void run() {
                    if (owner.session != Session.this) {
                        return;
                    }
                    if ("end".equals(type)) {
                        owner.api.untrack(Session.this);
                        owner.session = null;
                    }
                    owner.dispatchTrustedEvent(new Event(type));
                }
            });
        }

        /** Posts the recognition result snapshot to the owner realm. / 인식 결과 스냅샷을 소유 렐름에 예약한다. */
        public void result(final List<KeywordRecognizer.Result> scores, final boolean accepted, final boolean finished, final double begin,
                final double end) {
            owner.api.post(new Runnable() {
                /** Dispatches an interim, final or no-match event with stable result indexes. / 일관된 결과 인덱스로 잠정, 최종 또는 불일치 이벤트를 보낸다. */
                public void run() {
                    if (owner.session != Session.this || aborted) {
                        return;
                    }
                    int index = confirmed.size();
                    List<Alternative> values = new ArrayList<Alternative>();
                    for (int i = 0; i < Math.min(alternatives, scores.size()); i++) { // 요청한 범위에 해당하는 순위 후보를 복사한다.
                        KeywordRecognizer.Result raw = scores.get(i);
                        values.add(new Alternative(raw.word, raw.getConfidence()));
                    }
                    Result result = new Result(values, finished, begin, end);
                    if (!accepted) {
                        if (provisional) {
                            owner.dispatchTrustedEvent(new ResultEvent("result", index, new ResultList(confirmed)));
                        }
                        owner.dispatchTrustedEvent(new ResultEvent("nomatch", index, new ResultList(confirmed)));
                        provisional = false;
                    } else if (finished) {
                        provisional = false;
                        confirmed.add(result);
                        owner.dispatchTrustedEvent(new ResultEvent("result", index, new ResultList(confirmed)));
                    } else {
                        provisional = true;
                        List<Result> current = new ArrayList<Result>(confirmed);
                        current.add(result);
                        owner.dispatchTrustedEvent(new ResultEvent("result", index, new ResultList(current)));
                    }
                }
            });
        }

        /** Posts a capture or recognition error to the current page. / 캡처 또는 인식 오류를 현재 페이지에 예약한다. */
        public void error(final String code, final String message) {
            owner.api.post(new Runnable() {
                /** Reports the error only while this session belongs to the recognizer. / 이 세션이 인식기에 속해 있을 때만 오류를 알린다. */
                public void run() {
                    if (owner.session == Session.this) {
                        owner.dispatchTrustedEvent(new ErrorEvent(code, message));
                    }
                }
            });
        }

        /** Releases the active microphone when the page is cancelled. / 페이지가 취소되면 활성 마이크를 해제한다. */
        public void cancel() {
            if (capture != null) {
                capture.stop(true);
            }
        }
    }

    /** Shared shape of the two array-like result objects. / 결과의 두 유사 배열 객체가 공유하는 구조. */
    private interface Items {
        /** Returns the number of items. / 항목 개수를 반환한다. */
        int getLength();

        /** Returns the requested item, or null outside the collection. / 지정 항목을 반환하며 범위 밖이면 null을 반환한다. */
        Object item(int index);
    }

    /** One alternative recognized command word. / 인식한 명령어 후보 하나. */
    public static final class Alternative {
        /** Transcript obtained by the model. / 모델에서 얻은 전사. */
        private final String transcript;
        /** Relative command likelihood. / 상대적인 명령어 가능도. */
        private final double confidence;

        /** Records one immutable alternative. / 불변 후보 하나를 저장한다. */
        Alternative(String transcript, double confidence) {
            this.transcript = transcript;
            this.confidence = confidence;
        }

        /** Returns the transcript. / 전사를 반환한다. */
        public String getTranscript() { return transcript; }
        /** Returns the confidence in the range 0 to 1. / 0부터 1까지의 상대 가능도를 반환한다. */
        public double getConfidence() { return confidence; }
    }

    /** One provisional or final set of command alternatives. / 명령어의 잠정 또는 최종 후보 집합. */
    public static final class Result implements Items {
        /** Alternatives by descending likelihood. / 상대 가능도 내림차순의 후보. */
        private final List<Alternative> alternatives;
        /** Whether this result can still be replaced. / 결과의 교체 가능 여부를 판정하는 최종 플래그. */
        private final boolean finished;
        /** Start time from the captured input, in seconds. / 입력 캡처 이후 시작 시간(초). */
        private final double start;
        /** End time from the captured input, in seconds. / 입력 캡처 이후 끝 시간(초). */
        private final double end;

        /** Stores the alternatives and recognition timing. / 후보들과 인식 시간을 저장한다. */
        Result(List<Alternative> alternatives, boolean finished, double start, double end) {
            this.alternatives = Collections.unmodifiableList(new ArrayList<Alternative>(alternatives));
            this.finished = finished;
            this.start = start;
            this.end = end;
        }

        /** Returns the number of alternatives. / 후보 개수를 반환한다. */
        public int getLength() { return alternatives.size(); }
        /** Returns an alternative at the index. / 인덱스에 해당하는 후보를 반환한다. */
        public Alternative item(int index) { return index < 0 || index >= alternatives.size() ? null : alternatives.get(index); }
        /** Returns whether the result has been finalized. / 결과의 확정 여부를 반환한다. */
        public boolean getIsFinal() { return finished; }
        /** Returns the speech start time. / 발화 시작 시간을 반환한다. */
        public double getSpeechStartTime() { return start; }
        /** Returns the speech end time. / 발화 종료 시간을 반환한다. */
        public double getSpeechEndTime() { return end; }
    }

    /** Immutable snapshot of the available speech results. / 사용 가능한 음성 인식 결과의 불변 스냅샷. */
    public static final class ResultList implements Items {
        /** Results in recognition order. / 인식 순서대로 정렬한 결과. */
        private final List<Result> results;

        /** Copies a history list for one event. / 이벤트 하나에 사용할 결과 이력을 복사한다. */
        ResultList(List<Result> results) {
            this.results = new ArrayList<Result>(results);
        }

        /** Returns the number of results. / 결과 개수를 반환한다. */
        public int getLength() { return results.size(); }
        /** Returns the result at the index. / 인덱스에 해당하는 결과를 반환한다. */
        public Result item(int index) { return index < 0 || index >= results.size() ? null : results.get(index); }
    }

    /** Event with an immutable snapshot of the outcome and the changed index. / 결과 스냅샷과 변경 인덱스를 가지는 이벤트. */
    public static final class ResultEvent extends Event {
        /** Index of the first changed result. / 처음 변경된 결과의 인덱스. */
        private final int index;
        /** Result snapshot for this event. / 이 이벤트에 해당하는 결과 스냅샷. */
        private final ResultList results;

        /** Creates a result or no-match event. / 결과 또는 불일치 이벤트를 만든다. */
        ResultEvent(String type, int index, ResultList results) {
            super(type);
            this.index = index;
            this.results = results;
        }

        /** Returns the first changed result index. / 처음 변경된 결과 인덱스를 반환한다. */
        public int getResultIndex() { return index; }
        /** Returns the results for this update. / 이 갱신의 결과들을 반환한다. */
        public ResultList getResults() { return results; }
    }

    /** Error event emitted by the speech recognizer. / 음성 인식기가 내는 오류 이벤트. */
    public static final class ErrorEvent extends Event {
        /** Standard recognition error code. / 표준 인식 오류 코드. */
        private final String code;
        /** Diagnostic message for this failure. / 이 실패의 진단 메시지. */
        private final String message;

        /** Creates the error event with a code and an optional message. / 코드와 선택 메시지를 가진 오류 이벤트를 만든다. */
        ErrorEvent(String code, String message) {
            super("error");
            this.code = code;
            this.message = message == null ? "" : message;
        }

        /** Returns the standard error code. / 표준 오류 코드를 반환한다. */
        public String getError() { return code; }
        /** Returns the diagnostic message. / 진단 메시지를 반환한다. */
        public String getMessage() { return message; }
    }
}
