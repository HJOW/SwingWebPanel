package org.duckdns.hjow.swingwebpanel.dom;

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

    /** Whether the most recent rendered fragment contains declarative SVG animations. / 마지막으로 그린 프래그먼트에 선언형 SVG 애니메이션이 있는지 여부. */
    private boolean hasAnimations;
    /** Element-specific instance offsets supplied by scripts. / 스크립트가 공급한 요소별 인스턴스 오프셋. */
    private final Map<Element, InstanceTimes> instances = new WeakHashMap<Element, InstanceTimes>();

    /** Initializes a pending clock at time zero. / 시간 0에서 시작을 기다리는 시계를 초기화한다. */
    SvgTimeline() {
    }

    /** Starts presentation once, preserving any earlier seek or pause. / 앞서 지정한 탐색과 정지를 유지하며 표현 시간축을 한 번 시작한다. */
    public synchronized void start() {
        if (!started) {
            anchor = System.nanoTime();
            started = true;
        }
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

    /** Records whether the rendered fragment contains animations. / 그린 프래그먼트에 애니메이션이 있는지 기록한다. */
    public synchronized void setHasAnimations(boolean value) {
        hasAnimations = value;
    }

    /** Tells whether an animated DOM value needs to be resolved. / 애니메이션 DOM 값을 계산해야 하는지 알려 준다. */
    public synchronized boolean hasAnimations() {
        return hasAnimations;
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
        InstanceTimes times = instances.get(animation);
        if (times == null) {
            times = new InstanceTimes();
            instances.put(animation, times);
        }
        (begin ? times.begins : times.ends).add(Double.valueOf(currentTime() + offset));
    }

    /** Returns an isolated copy of the element's scripted times. / 요소의 스크립트 시각 사본을 반환한다. */
    public synchronized List<Double> instanceTimes(Element animation, boolean begin) {
        InstanceTimes times = instances.get(animation);
        return times == null ? Collections.<Double>emptyList() : new ArrayList<Double>(begin ? times.begins : times.ends);
    }

    /** Scripted start and end times associated with one animation element. / 애니메이션 요소 하나에 연결된 스크립트 시작·끝 시각. */
    private static final class InstanceTimes {
        /** Scripted begin times. / 스크립트 시작 시각. */
        final List<Double> begins = new ArrayList<Double>();
        /** Scripted end times. / 스크립트 끝 시각. */
        final List<Double> ends = new ArrayList<Double>();
    }
}
