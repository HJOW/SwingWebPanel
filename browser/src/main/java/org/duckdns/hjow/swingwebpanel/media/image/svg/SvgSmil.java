package org.duckdns.hjow.swingwebpanel.media.image.svg;

import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import org.duckdns.hjow.swingwebpanel.css.anim.Easing;
import org.duckdns.hjow.swingwebpanel.dom.SvgTimeline;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/** Samples declarative SVG animation into a private renderer tree. / 선언형 SVG 애니메이션을 렌더러 전용 트리에 표본화한다. */
final class SvgSmil {
    /** Geometry attribute names sampled by this renderer. / 이 렌더러에서 표본화하는 기하 속성 이름. */
    private static final Pattern GEOMETRY = Pattern.compile(
            "x|y|x1|x2|y1|y2|cx|cy|r|rx|ry|width|height|offset|d|points|transform|pathLength|textLength|startOffset");

    /** Prevents construction. / 인스턴스 생성을 막는다. */
    private SvgSmil() {
    }

    /** Applies one time sample of the SVG animation sandwich without changing the source DOM. / 원본 DOM을 변경하지 않고 해당 시각의 SVG 애니메이션을 합성한다. */
    static double sample(List<SvgElement> animations, Map<String, SvgElement> ids, double time, SvgTimeline clock, boolean painting) {
        double delay = Double.POSITIVE_INFINITY;
        for (SvgElement animation : animations) { // 문서 순서로 합성하고 뒤의 애니메이션이 이전 값을 덮어쓸 수 있게 한다.
            delay = Math.min(delay, apply(animation, ids, time, clock, painting));
        }
        return delay;
    }

    /** Identifies the supported animation elements during the SVG index traversal. / SVG 색인을 순회하면서 지원하는 애니메이션 요소인지 식별한다. */
    static boolean isAnimation(SvgElement element) {
        return element.is("animate") || element.is("set") || element.is("animateTransform") || element.is("animateColor") || element.is("animateMotion");
    }

    /** Samples a supported SVG animation element and assigns its private presentation value. / 지원하는 SVG 애니메이션 요소를 표본화하여 전용 표현 값을 지정한다. */
    private static double apply(SvgElement animation, Map<String, SvgElement> ids, double time, SvgTimeline clock, boolean painting) {
        if (painting && animation.animationSource != null) {
            animation.animationSource.getOwnerDocument().observeSvgAnimation(animation.animationSource);
        }
        String ref = animation.href();
        SvgElement target = ref == null ? animation.parent : ref.startsWith("#") ? ids.get(UrlUtil.percentDecode(ref.substring(1))) : null;
        String name = animation.attr("attributeName");
        boolean motion = animation.is("animateMotion");
        if (target == null || !motion && (!animatable(name) || "CSS".equals(animation.attr("attributeType"))
                && !SvgCss.isPresentationAttribute(name))) {
            return Double.POSITIVE_INFINITY;
        }
        SvgAnimationInterval interval = SvgAnimationInterval.resolve(animation.attr("begin"), animation.attr("end"), animation.attr("dur"),
                animation.attr("repeatCount"), animation.attr("repeatDur"), animation.attr("restart"), time, clock, animation.animationSource);
        if (Double.isInfinite(interval.start)) {
            return interval.next - time;
        }
        if (painting && animation.animationSource != null) {
            clock.observe(animation.animationSource, interval.start, interval.end, interval.simple, time);
        }
        double active = interval.end - interval.start;
        double elapsed = time - interval.start;
        double delay = Math.min(interval.next - time, nextDelay(animation, interval.simple, active, elapsed));
        double progress = progress(animation, interval.simple, active, elapsed);
        if (Double.isNaN(progress)) {
            return delay;
        }
        if (motion) {
            SvgMotion.apply(animation, target, ids, progress);
            return delay;
        }
        String type = animation.is("animateTransform") ? animation.attr("type") : null;
        if (animation.is("animateTransform") && (!"transform".equals(name) || type == null)) {
            return Double.POSITIVE_INFINITY;
        }
        String base = target.declared.get(name);
        if (base == null) {
            base = target.attr(name);
        }
        String value = value(animation, type, base, progress);
        if (value == null) {
            return Double.POSITIVE_INFINITY;
        }
        if (type != null && "sum".equals(animation.attr("additive")) && base != null) {
            value = base + " " + value;
        }
        target.attrs.put(name, value);
        if (target.animatedValues == null) {
            target.animatedValues = new HashMap<String, String>();
        }
        target.animatedValues.put(name, value);
        if (SvgCss.isPresentationAttribute(name) || target.declared.containsKey(name)) {
            target.declared.put(name, value);
        }
        return delay;
    }

    /** Recognizes supported geometry and presentation attributes. / 지원하는 기하 속성과 표현 속성을 식별한다. */
    private static boolean animatable(String name) {
        return name != null && (SvgCss.isPresentationAttribute(name) || GEOMETRY.matcher(name).matches());
    }

    /** Returns seconds until another sample matters, or infinity when no frame is needed. / 다음 표본화까지의 초 또는 프레임이 필요 없으면 무한대를 반환한다. */
    private static double nextDelay(SvgElement animation, double simple, double active, double elapsed) {
        if (elapsed < 0) {
            return -elapsed;
        }
        double remaining = active - elapsed;
        if (remaining <= 0 || Double.isNaN(remaining)) {
            return Double.POSITIVE_INFINITY;
        }
        return animation.is("set") || Double.isInfinite(simple) ? remaining : Math.min(0.016, remaining);
    }

    /** Returns the position in the current simple interval or NaN outside the active or frozen interval. / 현재 단순 구간 위치 또는 활성·고정 구간 바깥이면 NaN을 반환한다. */
    private static double progress(SvgElement animation, double simple, double active, double elapsed) {
        if (elapsed < 0) {
            return Double.NaN;
        }
        boolean ended = elapsed >= active;
        if (ended && !"freeze".equals(animation.attr("fill"))) {
            return Double.NaN;
        }
        if (animation.is("set")) {
            return 1;
        }
        if (Double.isInfinite(simple)) {
            return 0;
        }
        double fraction = ((ended ? active : elapsed) % simple) / simple;
        return ended && fraction == 0 && active > 0 ? 1 : fraction;
    }

    /** Resolves the active pair of key values and samples it. / 활성 키 값 쌍을 구하여 표본을 계산한다. */
    private static String value(SvgElement animation, String transformType, String base, double progress) {
        if (animation.is("set")) {
            return animation.attr("to");
        }
        String listed = animation.attr("values");
        String[] values = listed == null ? null : listed.split(";", -1);
        if (values == null) {
            String from = animation.attr("from");
            String to = animation.attr("to");
            if (to == null) {
                String by = animation.attr("by");
                double[] added = SvgScanner.numberList(by);
                double[] start = SvgScanner.numberList(from == null ? base : from);
                if (added == null || added.length != 1 || start != null && start.length != 1 || transformType != null) {
                    return null;
                }
                from = start == null ? "0" : Double.toString(start[0]);
                to = Double.toString(added[0] + (start == null ? 0 : start[0]));
            }
            values = new String[] {from == null ? base == null ? "0" : base : from, to};
        }
        boolean discrete = "discrete".equals(animation.attr("calcMode"));
        boolean paced = "paced".equals(animation.attr("calcMode"));
        double point = progress * (discrete ? values.length : values.length - 1);
        int left = Math.min(values.length - 1, (int) point);
        double ratio = discrete ? 0 : point - left;
        String keys = animation.attr("keyTimes");
        if (paced && values.length > 1) {
            double[] times = pacing(values, transformType);
            if (times != null) {
                left = keyIndex(times, progress);
                ratio = left + 1 >= times.length ? 0 : (progress - times[left]) / (times[left + 1] - times[left]);
            }
        } else if (keys != null) {
            double[] times = keyList(keys);
            if (times == null || times.length != values.length || !validTimes(times, discrete)) {
                return null;
            }
            left = keyIndex(times, progress);
            ratio = discrete || left + 1 >= times.length ? 0 : (progress - times[left]) / (times[left + 1] - times[left]);
        }
        ratio = ease(animation, left, values.length, ratio);
        if (Double.isNaN(ratio)) {
            return null;
        }
        String first = values[left].trim();
        String second = values[Math.min(left + 1, values.length - 1)].trim();
        if (transformType != null) {
            return transform(transformType, first, second, ratio);
        }
        return interpolate(first, second, ratio);
    }

    /** Converts an SVG spline's interval progress to eased progress. / SVG 스플라인 구간의 진행률을 완화 진행률로 바꾼다. */
    static double ease(SvgElement animation, int index, int count, double ratio) {
        if (!"spline".equals(animation.attr("calcMode")) || index == count - 1) {
            return ratio;
        }
        String source = animation.attr("keySplines");
        String[] splines = source == null ? new String[0] : source.split(";", -1);
        if (splines.length != count - 1) {
            return Double.NaN;
        }
        double[] control = SvgScanner.numberList(splines[index]);
        if (control == null || control.length != 4) {
            return Double.NaN;
        }
        for (double value : control) { // SVG 키 스플라인의 제어점은 두 축 모두 단위 범위에 속한다.
            if (!(value >= 0 && value <= 1)) {
                return Double.NaN;
            }
        }
        return Easing.cubicBezier(control[0], control[1], control[2], control[3]).at(ratio);
    }

    /** Uses distances between values to compute constant-speed key times. / 값 사이의 거리로 등속 키 시각을 계산한다. */
    private static double[] pacing(String[] values, String type) {
        double[] time = new double[values.length];
        for (int i = 1; i < values.length; i++) { // 값 차이를 누적한 뒤 전체 거리에 대한 비율로 바꾼다.
            double distance = distance(values[i - 1], values[i], type);
            if (Double.isNaN(distance)) {
                return null;
            }
            time[i] = time[i - 1] + distance;
        }
        double extent = time[time.length - 1];
        if (extent == 0 || Double.isInfinite(extent)) {
            return null;
        }
        for (int i = 1; i < time.length; i++) { // 마지막 키는 정확히 1이 된다.
            time[i] /= extent;
        }
        return time;
    }

    /** Measures an SVG value distance in its interpolation space. / 보간 공간에서 SVG 값의 거리를 잰다. */
    private static double distance(String first, String second, String type) {
        if (type != null) {
            double[] a = SvgScanner.numberList(first);
            double[] b = SvgScanner.numberList(second);
            if (a == null || b == null || a.length != b.length || a.length == 0) {
                return Double.NaN;
            }
            int count = "rotate".equals(type) ? 1 : a.length;
            double space = 0;
            for (int i = 0; i < count; i++) { // rotate는 중심 좌표를 제외한 각도로 속도를 정한다.
                space = Math.hypot(space, b[i] - a[i]);
            }
            return space;
        }
        SvgLength left = SvgLength.parse(first);
        SvgLength right = SvgLength.parse(second);
        if (left != null && right != null && left.unit.equals(right.unit)) {
            return Math.abs(right.value - left.value);
        }
        Integer a = SvgColors.parse(first);
        Integer b = SvgColors.parse(second);
        if (a == null || b == null) {
            return Double.NaN;
        }
        int c1 = a.intValue();
        int c2 = b.intValue();
        return Math.hypot(Math.hypot((c2 >>> 16 & 255) - (c1 >>> 16 & 255), (c2 >>> 8 & 255) - (c1 >>> 8 & 255)),
                (c2 & 255) - (c1 & 255));
    }

    /** Reads a semicolon-delimited list of fractional key times or positions. / 세미콜론으로 구분한 비율 키 시각 또는 위치 목록을 읽는다. */
    static double[] keyList(String text) {
        if (text == null) {
            return null;
        }
        String[] entries = text.split(";", -1);
        double[] result = new double[entries.length];
        for (int i = 0; i < entries.length; i++) { // 각 항목은 [0, 1] 범위의 수 하나여야 한다.
            double[] parsed = SvgScanner.numberList(entries[i]);
            if (parsed == null || parsed.length != 1 || !(parsed[0] >= 0 && parsed[0] <= 1)) {
                return null;
            }
            result[i] = parsed[0];
        }
        return result;
    }

    /** Tests the starting key, ordering and terminal key of a time list. / 시간 목록의 시작값·순서·마지막 값을 검사한다. */
    static boolean validTimes(double[] times, boolean discrete) {
        if (times[0] != 0 || (!discrete && times.length > 1 && times[times.length - 1] != 1)) {
            return false;
        }
        for (int i = 1; i < times.length; i++) { // 같은 시각의 키는 마지막 값을 선택할 수 있게 허용한다.
            if (times[i] < times[i - 1]) {
                return false;
            }
        }
        return true;
    }

    /** Returns the last key at or before the current progress. / 현재 경과율까지 도달한 마지막 키를 반환한다. */
    static int keyIndex(double[] times, double progress) {
        int index = 0;
        while (index + 1 < times.length && times[index + 1] <= progress) { // 현재 시각에 도달한 키까지 이동한다.
            index++;
        }
        return index;
    }

    /** Interpolates lengths in the same unit, colors, and discrete values. / 단위가 같은 길이와 색 및 이산 값을 보간한다. */
    private static String interpolate(String first, String second, double ratio) {
        if (ratio == 0 || first.equals(second)) {
            return first;
        }
        SvgLength a = SvgLength.parse(first);
        SvgLength b = SvgLength.parse(second);
        if (a != null && b != null && a.unit.equals(b.unit)) {
            return Double.toString(mix(a.value, b.value, ratio)) + a.unit;
        }
        Integer c1 = SvgColors.parse(first);
        Integer c2 = SvgColors.parse(second);
        if (c1 != null && c2 != null) {
            int r = channel(c1.intValue(), c2.intValue(), 16, ratio);
            int g = channel(c1.intValue(), c2.intValue(), 8, ratio);
            int b2 = channel(c1.intValue(), c2.intValue(), 0, ratio);
            double alpha = mix(c1.intValue() >>> 24, c2.intValue() >>> 24, ratio) / 255;
            return "rgba(" + r + "," + g + "," + b2 + "," + alpha + ")";
        }
        return ratio < 0.5 ? first : second;
    }

    /** Builds an interpolated SVG transform function. / 보간한 SVG 변환 함수를 만든다. */
    private static String transform(String type, String first, String second, double ratio) {
        double[] a = SvgScanner.numberList(first);
        double[] b = SvgScanner.numberList(second);
        if (a == null || b == null || a.length != b.length || a.length == 0) {
            return null;
        }
        StringBuilder value = new StringBuilder(type).append('(');
        for (int i = 0; i < a.length; i++) { // 같은 타입의 변환 매개변수를 각각 보간한다.
            if (i > 0) {
                value.append(' ');
            }
            value.append(mix(a[i], b[i], ratio));
        }
        String transform = value.append(')').toString();
        return SvgTransforms.parse(transform, false, 0, 0) == null ? null : transform;
    }

    /** Interpolates one 8-bit color component. / 8비트 색 성분 하나를 보간한다. */
    private static int channel(int first, int second, int shift, double ratio) {
        return (int) Math.round(mix(first >>> shift & 255, second >>> shift & 255, ratio));
    }

    /** Interpolates a scalar at the given fraction. / 주어진 비율의 스칼라를 보간한다. */
    private static double mix(double first, double second, double ratio) {
        return first * (1 - ratio) + second * ratio;
    }
}
