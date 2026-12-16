package org.duckdns.hjow.swingwebpanel.media.image.svg;

import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.regex.Pattern;
import org.duckdns.hjow.swingwebpanel.css.anim.Easing;
import org.duckdns.hjow.swingwebpanel.dom.SvgTimeline;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/** Samples declarative SVG animation into a private renderer tree. / 선언형 SVG 애니메이션을 렌더러 전용 트리에 표본화한다. */
final class SvgSmil {
    /** Geometry attribute names sampled by this renderer. / 이 렌더러에서 표본화하는 기하 속성 이름. */
    private static final Pattern GEOMETRY = Pattern.compile(
            "x|y|dx|dy|x1|x2|y1|y2|cx|cy|r|rx|ry|width|height|offset|d|points|transform|pathLength|textLength|startOffset");

    /** A sample and its interval used for sandwich ordering. / 합성 순서 결정에 사용하는 표본과 시간 구간. */
    private static final class Sample {
        /** Source animation. / 원본 애니메이션. */
        final SvgElement animation;
        /** Active or frozen interval. / 활성 또는 고정 구간. */
        final SvgAnimationInterval interval;

        /** Records the sampled animation and interval. / 표본의 애니메이션과 구간을 저장한다. */
        Sample(SvgElement animation, SvgAnimationInterval interval) {
            this.animation = animation;
            this.interval = interval;
        }
    }

    /** Orders samples by begin time, preserving document order for simultaneous starts. / 시작 시각에 따라 정렬하고 동시 시작은 문서 순서를 보존한다. */
    private static final Comparator<Sample> PRIORITY = new Comparator<Sample>() {
        /** Compares the two active interval starts. / 두 활성 구간의 시작을 비교한다. */
        public int compare(Sample first, Sample second) {
            return Double.compare(first.interval.start, second.interval.start);
        }
    };

    /** Prevents construction. / 인스턴스 생성을 막는다. */
    private SvgSmil() {
    }

    /** Applies one time sample of the SVG animation sandwich without changing the source DOM. / 원본 DOM을 변경하지 않고 해당 시각의 SVG 애니메이션을 합성한다. */
    static double sample(SvgImage image, List<SvgElement> animations, Map<String, SvgElement> ids, double time, SvgTimeline clock, boolean painting) {
        double delay = Double.POSITIVE_INFINITY;
        List<Sample> ordered = new ArrayList<Sample>(animations.size());
        for (SvgElement animation : animations) { // 구간을 먼저 계산해야 서로 다른 시작 시각의 효과를 우선순위대로 합성할 수 있다.
            SvgAnimationInterval interval = SvgAnimationInterval.resolve(animation.attr("begin"), animation.attr("end"), animation.attr("dur"),
                    animation.attr("repeatCount"), animation.attr("repeatDur"), animation.attr("restart"),
                    animation.attr("min"), animation.attr("max"), time, clock, animation.animationSource);
            ordered.add(new Sample(animation, interval));
        }
        Collections.sort(ordered, PRIORITY);
        for (Sample sample : ordered) { // 더 늦게 시작한 애니메이션을 앞선 효과 위에 합성한다.
            delay = Math.min(delay, apply(image, sample, ids, time, clock, painting));
        }
        return delay;
    }

    /** Identifies the supported animation elements during the SVG index traversal. / SVG 색인을 순회하면서 지원하는 애니메이션 요소인지 식별한다. */
    static boolean isAnimation(SvgElement element) {
        return element.is("animate") || element.is("set") || element.is("animateTransform") || element.is("animateColor") || element.is("animateMotion");
    }

    /** Samples a supported SVG animation element and assigns its private presentation value. / 지원하는 SVG 애니메이션 요소를 표본화하여 전용 표현 값을 지정한다. */
    private static double apply(SvgImage image, Sample sample, Map<String, SvgElement> ids, double time, SvgTimeline clock, boolean painting) {
        SvgElement animation = sample.animation;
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
        SvgAnimationInterval interval = sample.interval;
        if (Double.isInfinite(interval.start)) {
            return interval.next - time;
        }
        double active = Math.min(interval.repeating, interval.end - interval.start);
        if (painting && animation.animationSource != null) {
            clock.observe(animation.animationSource, interval.start, interval.end, interval.start + active, interval.simple, time);
        }
        double elapsed = time - interval.start;
        double delay = Math.min(interval.next - time, nextDelay(animation, interval.simple, active, elapsed));
        if (time < interval.end) {
            delay = Math.min(delay, interval.end - time);
        }
        double progress = progress(animation, interval.simple, active, elapsed);
        if (Double.isNaN(progress)) {
            return delay;
        }
        boolean byOnly = animation.attr("values") == null && animation.attr("from") == null
                && animation.attr("to") == null && animation.attr("by") != null;
        boolean toOnly = animation.attr("values") == null && animation.attr("from") == null && animation.attr("to") != null;
        double repeats = 0;
        if ("sum".equals(animation.attr("accumulate")) && (!toOnly || motion && hasMotionPath(animation))) {
            // 고정된 완전 주기의 끝값에는 이미 직전 주기가 포함된다.
            repeats = Math.max(0, Math.floor(Math.min(elapsed, active) / interval.simple) - (progress == 1 ? 1 : 0));
        }
        boolean additive = !animation.is("set") && (byOnly || !toOnly && "sum".equals(animation.attr("additive")));
        if (motion) {
            SvgMotion.apply(animation, target, ids, progress, repeats,
                    "sum".equals(animation.attr("additive")) || byOnly && !hasMotionPath(animation));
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
        Units units = new Units(image, target, name, ids);
        String value = value(animation, units, type, base, progress, repeats);
        if (value == null) {
            return Double.POSITIVE_INFINITY;
        }
        if (additive && base != null) {
            String combined = type == null ? add(base, value, 1, units) : base + " " + value;
            value = combined == null ? value : combined;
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

    /** Determines whether a motion path overrides coordinate endpoints. / 이동 경로가 좌표 끝점보다 우선하는지 확인한다. */
    private static boolean hasMotionPath(SvgElement animation) {
        if (animation.attr("path") != null) {
            return true;
        }
        for (SvgElement child : animation.children) { // 자식 mpath도 좌표 속성보다 우선한다.
            if (child.is("mpath")) {
                return true;
            }
        }
        return false;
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
    private static String value(SvgElement animation, Units units, String transformType, String base, double progress, double repeats) {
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
                if (by == null) {
                    return null;
                }
                if (from == null) {
                    from = zero(by, transformType);
                    to = by;
                } else {
                    to = transformType == null ? add(from, by, 1, units) : vectorSum(from, by, 1, transformType);
                }
                if (from == null || to == null) {
                    return null;
                }
            } else if (from == null && transformType != null) {
                String underlying = base == null ? "" : base.trim();
                String prefix = transformType + "(";
                from = underlying.startsWith(prefix) && underlying.endsWith(")")
                        && underlying.indexOf(')', prefix.length()) == underlying.length() - 1
                        ? underlying.substring(prefix.length(), underlying.length() - 1) : zero(to, transformType);
                if (from == null) {
                    return null;
                }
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
            double[] times = pacing(values, transformType, units);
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
            return transform(transformType, first, second, ratio, values[values.length - 1], repeats);
        }
        String value = interpolate(units, first, second, ratio);
        String accumulated = repeats > 0 ? add(value, values[values.length - 1].trim(), repeats, units) : null;
        return accumulated == null ? value : accumulated;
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
    private static double[] pacing(String[] values, String type, Units units) {
        double[] time = new double[values.length];
        for (int i = 1; i < values.length; i++) { // 값 차이를 누적한 뒤 전체 거리에 대한 비율로 바꾼다.
            double distance = distance(values[i - 1], values[i], type, units);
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
    private static double distance(String first, String second, String type, Units units) {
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
        if (left != null && right != null) {
            return left.unit.equals(right.unit) ? Math.abs(right.value - left.value) : Math.abs(units.user(right) - units.user(left));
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
    private static String interpolate(Units units, String first, String second, double ratio) {
        if (ratio == 0 || first.equals(second)) {
            return first;
        }
        if ("d".equals(units.name)) {
            String path = SvgAnimatedPath.interpolate(first, second, ratio);
            return path == null ? ratio < 0.5 ? first : second : path;
        }
        SvgLength a = SvgLength.parse(first);
        SvgLength b = SvgLength.parse(second);
        if (a != null && b != null && a.unit.equals(b.unit)) {
            return Double.toString(mix(a.value, b.value, ratio)) + a.unit;
        }
        if (a != null && b != null) {
            double x = units.user(a);
            double y = units.user(b);
            if (!Double.isNaN(x) && !Double.isNaN(y)) {
                return Double.toString(mix(x, y, ratio));
            }
        }
        if ("points".equals(units.name)) {
            double[] x = SvgScanner.numberList(first);
            double[] y = SvgScanner.numberList(second);
            if (x != null && y != null && x.length == y.length && x.length % 2 == 0) {
                StringBuilder result = new StringBuilder();
                for (int i = 0; i < x.length; i++) { // 대응하는 각 좌표를 독립적으로 보간한다.
                    result.append(i == 0 ? "" : " ").append(mix(x[i], y[i], ratio));
                }
                return result.toString();
            }
        }
        if (units.list()) {
            SvgLength[] x = SvgLength.parseList(first);
            SvgLength[] y = SvgLength.parseList(second);
            if (x != null && y != null && x.length == y.length) {
                StringBuilder result = new StringBuilder();
                for (int i = 0; i < x.length; i++) { // 목록의 각 대응 길이를 단위 문맥에 맞춰 보간한다.
                    boolean same = x[i].unit.equals(y[i].unit);
                    double value = mix(same ? x[i].value : units.user(x[i]), same ? y[i].value : units.user(y[i]), ratio);
                    result.append(i == 0 ? "" : " ").append(value).append(same ? x[i].unit : "");
                }
                return result.toString();
            }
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

    /** Resolves the additive zero in the value's unit or vector type. / 값의 단위 또는 벡터 타입에 맞는 덧셈의 영을 구한다. */
    private static String zero(String value, String type) {
        if (type != null) {
            double[] vector = SvgScanner.numberList(value);
            return vector == null ? null : vector(new double[vector.length]);
        }
        SvgLength length = SvgLength.parse(value);
        if (length != null) {
            return "0" + length.unit;
        }
        return SvgColors.parse(value) == null ? null : "rgb(0,0,0)";
    }

    /** Adds repeated values in a common length or RGB color space. / 같은 길이 또는 RGB 색 공간에서 반복 값을 더한다. */
    private static String add(String first, String second, double factor, Units units) {
        SvgLength a = SvgLength.parse(first);
        SvgLength b = SvgLength.parse(second);
        if (a != null && b != null) {
            if (a.unit.equals(b.unit)) {
                return Double.toString(a.value + factor * b.value) + a.unit;
            }
            double result = units.user(a) + factor * units.user(b);
            return Double.isNaN(result) ? null : Double.toString(result);
        }
        Integer x = SvgColors.parse(first);
        Integer y = SvgColors.parse(second);
        if (x == null || y == null) {
            return null;
        }
        int c1 = x.intValue();
        int c2 = y.intValue();
        return "rgba(" + addedChannel(c1, c2, 16, factor) + "," + addedChannel(c1, c2, 8, factor) + ","
                + addedChannel(c1, c2, 0, factor) + "," + ((c1 >>> 24) / 255.0) + ")";
    }

    /** Resolves mixed SVG lengths in the target's inherited styles and current viewport. / 대상의 상속 스타일과 현재 뷰포트에서 서로 다른 단위의 SVG 길이를 해석한다. */
    private static final class Units {
        /** Document being sampled. / 표본화 중인 문서. */
        private final SvgImage image;
        /** Element whose animation needs unit conversion. / 애니메이션 단위 변환이 필요한 요소. */
        private final SvgElement target;
        /** Animated property or attribute. / 애니메이션의 속성 또는 특성. */
        final String name;
        /** Same-fragment path references. / 같은 프래그먼트 안의 경로 참조. */
        private final Map<String, SvgElement> ids;
        /** Cached style resolved only when geometry-dependent units are needed. / 기하 의존 단위가 필요할 때만 계산해 보관한 스타일. */
        private SvgStyle style;
        /** Cached percentage base for path text offsets. / 경로 텍스트 오프셋의 백분율 기준 길이. */
        private double pathBase = Double.NaN;

        /** Captures the DOM-independent context of the target's animation sample. / 대상의 애니메이션 표본에 필요한 DOM 독립 문맥을 보관한다. */
        Units(SvgImage image, SvgElement target, String name, Map<String, SvgElement> ids) {
            this.image = image;
            this.target = target;
            this.name = name;
            this.ids = ids;
        }

        /** Identifies length lists whose members interpolate independently. / 각 항목을 독립 보간하는 길이 목록을 식별한다. */
        boolean list() {
            return "stroke-dasharray".equals(name) || target.is("text") || target.is("tspan");
        }

        /** Converts one length into document user units. / 길이 하나를 문서 사용자 단위로 변환한다. */
        double user(SvgLength length) {
            double absolute = length.toPx(Double.NaN, Double.NaN, Double.NaN, Double.NaN);
            if (!Double.isNaN(absolute)) {
                return absolute;
            }
            if (length.isPercent() && (name.endsWith("opacity") || "offset".equals(name))) {
                return length.value / 100;
            }
            if (style == null) {
                BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB_PRE);
                SvgRenderer renderer = new SvgRenderer(image, probe);
                style = renderer.resolveLocalStyle("font-size".equals(name) && target.parent != null ? target.parent : target);
                if ("startOffset".equals(name)) {
                    pathBase = pathBase(renderer);
                }
            }
            if ("startOffset".equals(name) && length.isPercent()) {
                return length.value * pathBase / 100;
            }
            if ("font-size".equals(name) && length.isPercent()) {
                return length.value * style.fontSize / 100;
            }
            int axis = name.matches("x|x1|x2|dx|cx|rx|width|textLength|startOffset") ? 0
                    : name.matches("y|y1|y2|dy|cy|ry|height") ? 1 : 2;
            return style.px(length, axis);
        }

        /** Finds the authored text path scale or the actual length of its transformed outline. / 작성자가 정한 문자 경로 척도 또는 변환한 윤곽의 실제 길이를 구한다. */
        private double pathBase(SvgRenderer renderer) {
            String ref = target.href();
            SvgElement path = ref != null && ref.startsWith("#") ? ids.get(UrlUtil.percentDecode(ref.substring(1))) : null;
            if (path == null) {
                return Double.NaN;
            }
            double[] authored = SvgScanner.numberList(path.attr("pathLength"));
            if (authored != null && authored.length == 1 && authored[0] > 0) {
                return authored[0];
            }
            SvgStyle pathStyle = renderer.resolveLocalStyle(path);
            Shape shape = path.is("path") ? renderer.pathOf(path, pathStyle).shape : renderer.basicShape(path, pathStyle);
            if (shape == null) {
                return Double.NaN;
            }
            AffineTransform transform = renderer.transformOf(path, pathStyle);
            return new SvgRoute(transform == null ? shape : transform.createTransformedShape(shape), renderer).length();
        }
    }

    /** Adds a color component and bounds it to the displayable range. / 색 성분을 더하여 표시 가능한 범위로 제한한다. */
    private static int addedChannel(int first, int second, int shift, double factor) {
        return (int) Math.round(Math.min(255, (first >>> shift & 255) + factor * (second >>> shift & 255)));
    }

    /** Builds an interpolated SVG transform function. / 보간한 SVG 변환 함수를 만든다. */
    private static String transform(String type, String first, String second, double ratio, String last, double repeats) {
        double[] a = SvgScanner.numberList(first);
        double[] b = SvgScanner.numberList(second);
        double[] end = repeats == 0 ? new double[0] : SvgScanner.numberList(last);
        if (a == null || b == null || end == null || a.length == 0 || b.length == 0) {
            return null;
        }
        double[] parameters = new double[Math.max(Math.max(a.length, b.length), end.length)];
        for (int i = 0; i < parameters.length; i++) { // 변환 행렬에 곱하는 대신 매개변수 벡터를 보간하고 누적한다.
            parameters[i] = mix(component(a, i, type), component(b, i, type), ratio)
                    + (repeats == 0 ? 0 : repeats * component(end, i, type));
        }
        String transform = type + "(" + vector(parameters) + ")";
        return SvgTransforms.parse(transform, false, 0, 0) == null ? null : transform;
    }

    /** Adds typed transform operands before interpolation. / 보간 전에 형식이 있는 변환 피연산자를 더한다. */
    private static String vectorSum(String first, String second, double factor, String type) {
        double[] a = SvgScanner.numberList(first);
        double[] b = SvgScanner.numberList(second);
        if (a == null || b == null || a.length == 0 || b.length == 0) {
            return null;
        }
        double[] result = new double[Math.max(a.length, b.length)];
        for (int i = 0; i < result.length; i++) { // from과 by의 대응 매개변수를 더한다.
            result[i] = component(a, i, type) + factor * component(b, i, type);
        }
        return vector(result);
    }

    /** Returns a coordinate or its implied value. / 좌표 또는 생략 시의 기본값을 반환한다. */
    private static double component(double[] values, int index, String type) {
        return index < values.length ? values[index] : "scale".equals(type) ? 1 : 0;
    }

    /** Serializes an SVG numeric vector. / SVG 수치 벡터를 직렬화한다. */
    private static String vector(double[] values) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < values.length; i++) { // 다음 수치 앞에 공백을 넣는다.
            result.append(i == 0 ? "" : " ").append(values[i]);
        }
        return result.toString();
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
