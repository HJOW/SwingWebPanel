package org.duckdns.hjow.swingwebpanel.media.image.svg;

import java.util.Collections;
import java.util.List;
import java.util.TreeSet;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.SvgTimeline;

/** Resolves the timed interval used by SVG painting and the animation DOM. / SVG 그림과 애니메이션 DOM이 사용하는 시간 구간을 구한다. */
public final class SvgAnimationInterval {
    /** The simple duration of a cycle. / 한 주기의 단순 지속 시간. */
    final double simple;
    /** Repeating duration before active bounds are applied. / 활성 상하한 적용 전의 반복 지속 시간. */
    final double repeating;
    /** Most recent begin reached by the presentation clock. / 표현 시계가 도달한 가장 최근 시작 시각. */
    double start = Double.POSITIVE_INFINITY;
    /** End of the most recent interval. / 가장 최근 구간의 끝 시각. */
    double end = Double.POSITIVE_INFINITY;
    /** Begin time of the next interval. / 다음 구간의 시작 시각. */
    double next = Double.POSITIVE_INFINITY;

    /** Records the simple and repeating durations of an interval. / 구간의 단순 및 반복 지속 시간을 저장한다. */
    private SvgAnimationInterval(double simple, double repeating) {
        this.simple = simple;
        this.repeating = repeating;
    }

    /** Returns the current active or upcoming interval start for the DOM query. / DOM 질의에 현재 활성 또는 예정 구간의 시작을 반환한다. */
    public static double currentStart(Element animation) {
        SvgTimeline clock = SvgAnimationTime.timeline(animation);
        double time = clock == null ? 0 : clock.currentTime();
        SvgAnimationInterval interval = resolve(animation.getAttributeNS(null, "begin"), animation.getAttributeNS(null, "end"),
                animation.getAttributeNS(null, "dur"), animation.getAttributeNS(null, "repeatCount"),
                animation.getAttributeNS(null, "repeatDur"), animation.getAttributeNS(null, "restart"),
                animation.getAttributeNS(null, "min"), animation.getAttributeNS(null, "max"),
                time, clock, animation);
        return time < interval.end && interval.start < Double.POSITIVE_INFINITY ? interval.start : interval.next;
    }

    /** Resolves intervals from ordered static and scripted instance times. / 정적 및 스크립트 인스턴스 시각을 정렬하여 구간을 구한다. */
    static SvgAnimationInterval resolve(String begin, String end, String duration, String repeatCount, String repeatDuration, String restart,
            String min, String max, double time, SvgTimeline clock, Element source) {
        double simple = SvgAnimationTime.duration(duration);
        SvgAnimationInterval interval = new SvgAnimationInterval(simple, repeatLength(simple, repeatCount, repeatDuration));
        TreeSet<Double> starts = times(begin, instances(clock, source, true), clock);
        if (begin == null) {
            starts.add(Double.valueOf(0));
        }
        TreeSet<Double> ends = times(end, instances(clock, source, false), clock);
        double minimum = SvgAnimationTime.seconds(min, false);
        double maximum = SvgAnimationTime.duration(max);
        if (Double.isNaN(minimum)) {
            minimum = 0;
        }
        if (minimum > maximum) {
            // 잘못된 상하한 조합에서는 두 속성을 함께 무시한다.
            minimum = 0;
            maximum = Double.POSITIVE_INFINITY;
        }
        for (Double value : starts) { // 도달한 재시작과 다음 유효 구간을 함께 구한다.
            double instant = value.doubleValue();
            if (interval.start < Double.POSITIVE_INFINITY) {
                if ("never".equals(restart)) {
                    break;
                }
                if ("whenNotActive".equals(restart) && instant < interval.end) {
                    continue;
                }
            }
            if (instant > time) {
                interval.next = instant;
                interval.end = Math.min(interval.end, instant);
                break;
            }
            Double firstEnd = ends.ceiling(value);
            interval.start = instant;
            double natural = firstEnd == null ? interval.repeating : Math.min(interval.repeating, firstEnd.doubleValue() - instant);
            interval.end = instant + Math.max(minimum, Math.min(maximum, natural));
        }
        return interval;
    }

    /** Reads scripted time instances for a live source or an empty list. / 실시간 원본의 스크립트 인스턴스 시각 또는 빈 목록을 읽는다. */
    private static List<Double> instances(SvgTimeline clock, Element source, boolean begin) {
        return clock == null || source == null ? Collections.<Double>emptyList() : clock.instanceTimes(source, begin);
    }

    /** Merges explicit clock offsets with the scripted instance times. / 명시된 시계 오프셋과 스크립트 인스턴스 시각을 합친다. */
    private static TreeSet<Double> times(String text, List<Double> instances, SvgTimeline clock) {
        TreeSet<Double> result = new TreeSet<Double>(instances);
        if (text != null) {
            for (String entry : text.split(";")) { // 수치 오프셋을 현재 지원하는 시작·끝 시각에 더한다.
                double seconds = SvgAnimationTime.seconds(entry, true);
                if (Double.isNaN(seconds)) {
                    seconds = SvgAnimationTime.wallClock(entry, clock);
                }
                if (!Double.isNaN(seconds)) {
                    result.add(Double.valueOf(seconds));
                }
            }
        }
        return result;
    }

    /** Computes the interval length before explicit end or restart cuts it short. / 명시한 끝 또는 재시작으로 줄이기 전의 구간 길이를 계산한다. */
    private static double repeatLength(double simple, String repeatCount, String repeatDuration) {
        double repeats = 1;
        if ("indefinite".equals(repeatCount) || repeatCount == null && repeatDuration != null) {
            repeats = Double.POSITIVE_INFINITY;
        } else if (repeatCount != null) {
            double[] values = SvgScanner.numberList(repeatCount);
            if (values != null && values.length == 1 && values[0] > 0) {
                repeats = values[0];
            }
        }
        return Math.min(simple * repeats, SvgAnimationTime.duration(repeatDuration));
    }
}
