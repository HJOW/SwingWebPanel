package org.duckdns.hjow.swingwebpanel.dom;

import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.WeakHashMap;

/** A monotonic SVG presentation clock shared by one SVG fragment. / SVG 프래그먼트 하나에서 공유하는 단조 표현 시계. */
public final class SvgTimeline {
    /** Whether this fragment has entered its presentation timeline. / 프래그먼트 표현 시간축이 시작되었는지 여부. */
    private boolean started;
    /** Whether the presentation clock is frozen. / 표현 시계가 정지 중인지 여부. */
    private boolean paused;
    /** Current seek position or the time held while paused, in seconds. / 초 단위의 탐색 위치 또는 정지한 시간. */
    private double position;
    /** Monotonic time at the last start, resume or seek. / 마지막 시작·재개·탐색 때의 단조 시각. */
    private long anchor;
    /** Wall-clock origin anchored when SVG presentation first starts. / SVG 표현이 처음 시작할 때 고정하는 실제 시계 원점. */
    private long wallOrigin;

    /** Document revision when the fragment was last sampled without animations. / 프래그먼트에 애니메이션이 없는 상태를 마지막으로 확인한 문서 버전. */
    private long staticRevision = Long.MIN_VALUE;
    /** Document owning the cached static revision. / 보관한 정적 버전을 소유한 문서. */
    private WeakReference<Document> staticDocument;
    /** Element-specific instance offsets supplied by scripts. / 스크립트가 공급한 요소별 인스턴스 오프셋. */
    private final Map<Element, InstanceTimes> instances = new WeakHashMap<Element, InstanceTimes>();
    /** Last timing boundary sampled for each animated node. / 애니메이션 노드마다 마지막으로 표본화한 시간 경계. */
    private final Map<Element, Observation> observed = new WeakHashMap<Element, Observation>();

    /** Initializes a pending clock at time zero. / 시간 0에서 시작을 기다리는 시계를 초기화한다. */
    SvgTimeline() {
    }

    /** Starts presentation once, preserving any earlier seek or pause. / 앞서 지정한 탐색과 정지를 유지하며 표현 시간축을 한 번 시작한다. */
    public synchronized void start() {
        if (!started) {
            anchor = System.nanoTime();
            wallOrigin = System.currentTimeMillis();
            started = true;
        }
    }

    /** Expresses a wall-clock timestamp as a fixed offset from the presentation origin. / 실제 시계 값을 표현 원점으로부터 고정 오프셋으로 바꾼다. */
    public synchronized double wallTime(double epochMillis) {
        return (epochMillis - (started ? wallOrigin : System.currentTimeMillis())) / 1000;
    }

    /** Returns the presentation time in seconds, or zero before start. / 표현 시간을 초 단위로 반환하며 시작 전에는 0을 반환한다. */
    public synchronized double currentTime() {
        if (!started) {
            return 0;
        }
        return paused ? position : position + (System.nanoTime() - anchor) / 1000000000.0;
    }

    /** Reports whether this clock is paused. / 이 시계가 정지 상태인지 반환한다. */
    public synchronized boolean isPaused() {
        return paused;
    }

    /** Remembers the static result of an animation scan for this document revision. / 현재 문서 버전의 애니메이션 검색 결과가 정적임을 기록한다. */
    public synchronized void recordAnimationScan(Document document, boolean hasAnimations) {
        staticRevision = hasAnimations ? Long.MIN_VALUE : document.getMutationVersion();
        if (hasAnimations) {
            staticDocument = null;
        } else if (staticDocument == null || staticDocument.get() != document) {
            staticDocument = new WeakReference<Document>(document);
        }
    }

    /** Returns true if this DOM revision was already inspected and is static. / 이 문서 버전을 이미 조사했고 정적 프래그먼트라면 true를 반환한다. */
    public synchronized boolean isKnownStatic(Document document) {
        return staticDocument != null && staticDocument.get() == document && staticRevision == document.getMutationVersion();
    }

    /** Holds the current time without changing an earlier seek before start. / 현재 시각을 고정하며 시작 전의 탐색 값은 유지한다. */
    public synchronized void pause() {
        if (!paused) {
            if (started) {
                position = currentTime();
            }
            paused = true;
        }
    }

    /** Continues the clock from the held time. / 정지한 시각부터 시계를 다시 진행한다. */
    public synchronized void resume() {
        if (paused) {
            anchor = System.nanoTime();
            paused = false;
        }
    }

    /** Sets the presentation position in seconds or remembers it for the upcoming start. / 초 단위의 표현 위치를 지정하거나 시작 시점까지 보관한다. */
    public synchronized void seek(double seconds) {
        if (Double.isNaN(seconds) || Double.isInfinite(seconds)) {
            throw new IllegalArgumentException("SVG timeline position must be finite");
        }
        position = seconds;
        anchor = System.nanoTime();
    }

    /** Schedules a begin or end instance time relative to the presentation clock. / 표현 시계 기준으로 시작·끝 인스턴스 시각을 예약한다. */
    public synchronized void addInstanceTime(Element animation, double offset, boolean begin) {
        addAbsoluteInstanceTime(animation, currentTime() + offset, begin);
    }

    /** Schedules a begin or end at an absolute time on this fragment's clock. / 프래그먼트 시계의 절대 시각에 시작 또는 종료를 예약한다. */
    public synchronized void addAbsoluteInstanceTime(Element animation, double time, boolean begin) {
        InstanceTimes times = instances.get(animation);
        if (times == null) {
            times = new InstanceTimes();
            instances.put(animation, times);
        }
        (begin ? times.begins : times.ends).add(Double.valueOf(time));
    }

    /** Returns an isolated copy of the element's scripted times. / 요소의 스크립트 시각 사본을 반환한다. */
    public synchronized List<Double> instanceTimes(Element animation, boolean begin) {
        InstanceTimes times = instances.get(animation);
        return times == null ? Collections.<Double>emptyList() : new ArrayList<Double>(begin ? times.begins : times.ends);
    }

    /** Reports newly crossed interval boundaries once per live animation sample. / 실시간 애니메이션 표본마다 새로 통과한 구간 경계를 한 번 보고한다. */
    public synchronized void observe(Element animation, double start, double end, double repeatingEnd, double simple, double time) {
        Document document = animation.getOwnerDocument();
        if (document == null || Double.isInfinite(start)) {
            return;
        }
        Observation previous = observed.get(animation);
        if (previous != null && time < previous.time) {
            previous = null; // 뒤로 탐색한 시간부터 이후 경계를 다시 관찰한다.
        }
        boolean newInterval = previous == null || previous.start != start;
        if (newInterval) {
            if (previous != null && !previous.ended) {
                document.reportSvgTiming(animation, "endEvent", 0, Math.min(previous.end, start));
            }
            document.reportSvgTiming(animation, "beginEvent", 0, start);
        }
        boolean ended = time >= end;
        int repeat = Double.isInfinite(simple) ? 0 : (int) Math.max(0, Math.floor((Math.min(repeatingEnd, time) - start) / simple));
        if (time >= repeatingEnd && repeat > 0 && start + repeat * simple >= repeatingEnd) {
            repeat--; // 유효 반복 시간이 끝나는 경계에는 추가 반복 이벤트가 발생하지 않는다.
        }
        int previousRepeat = newInterval ? 0 : previous.repeat;
        int firstRepeat = Math.max(previousRepeat, repeat - 128);
        for (int index = firstRepeat; index < repeat; index++) { // 긴 탐색에서 작업 큐를 고갈시키지 않도록 최근 경계를 전달한다.
            document.reportSvgTiming(animation, "repeatEvent", index + 1, start + (index + 1) * simple);
        }
        if (ended && (newInterval || !previous.ended)) {
            document.reportSvgTiming(animation, "endEvent", 0, end);
        }
        observed.put(animation, new Observation(start, end, time, repeat, ended));
    }

    /** Cursor for the last emitted timing boundary of one interval. / 구간 하나에서 마지막으로 전달한 시간 경계 기록. */
    private static final class Observation {
        /** Identifies the current interval by its begin time. / 시작 시각으로 현재 구간을 식별한다. */
        final double start;
        /** End of the observed interval. / 관찰 구간의 끝. */
        final double end;
        /** Last observed presentation time. / 마지막으로 관찰한 표현 시각. */
        final double time;
        /** Last delivered repeat index. / 마지막으로 전달한 반복 번호. */
        final int repeat;
        /** Whether the end event was already delivered. / 종료 이벤트를 이미 전달했는지 여부. */
        final boolean ended;

        /** Records the clock position and last emitted boundary. / 시계 위치와 마지막 전달 경계를 기록한다. */
        Observation(double start, double end, double time, int repeat, boolean ended) {
            this.start = start;
            this.end = end;
            this.time = time;
            this.repeat = repeat;
            this.ended = ended;
        }
    }

    /** Scripted start and end times associated with one animation element. / 애니메이션 요소 하나에 연결된 스크립트 시작·끝 시각. */
    private static final class InstanceTimes {
        /** Scripted begin times. / 스크립트 시작 시각. */
        final List<Double> begins = new ArrayList<Double>();
        /** Scripted end times. / 스크립트 끝 시각. */
        final List<Double> ends = new ArrayList<Double>();
    }
}
