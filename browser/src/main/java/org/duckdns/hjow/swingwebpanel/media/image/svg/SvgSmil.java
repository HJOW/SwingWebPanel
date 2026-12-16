package org.duckdns.hjow.swingwebpanel.media.image.svg;

import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** Samples declarative SVG animation into a private renderer tree. / 선언형 SVG 애니메이션을 렌더러 전용 트리에 표본화한다. */
final class SvgSmil {
    /** Geometry attribute names sampled by this renderer. / 이 렌더러에서 표본화하는 기하 속성 이름. */
    private static final Pattern GEOMETRY = Pattern.compile(
            "x|y|x1|x2|y1|y2|cx|cy|r|rx|ry|width|height|offset|d|points|transform|pathLength|textLength|startOffset");

    /** Prevents construction. / 인스턴스 생성을 막는다. */
    private SvgSmil() {
    }

    /** Applies one time sample of the SVG animation sandwich without changing the source DOM. / 원본 DOM을 변경하지 않고 해당 시각의 SVG 애니메이션을 합성한다. */
    static double sample(List<SvgElement> animations, Map<String, SvgElement> ids, double time) {
        double delay = Double.POSITIVE_INFINITY;
        for (SvgElement animation : animations) { // 문서 순서로 합성하고 뒤의 애니메이션이 이전 값을 덮어쓸 수 있게 한다.
            delay = Math.min(delay, apply(animation, ids, time));
        }
        return delay;
    }

    /** Identifies the supported animation elements during the SVG index traversal. / SVG 색인을 순회하면서 지원하는 애니메이션 요소인지 식별한다. */
    static boolean isAnimation(SvgElement element) {
        return element.is("animate") || element.is("set") || element.is("animateTransform") || element.is("animateColor");
    }

    /** Samples a supported SVG animation element and assigns its private presentation value. / 지원하는 SVG 애니메이션 요소를 표본화하여 전용 표현 값을 지정한다. */
    private static double apply(SvgElement animation, Map<String, SvgElement> ids, double time) {
        String ref = animation.href();
        SvgElement target = ref == null ? animation.parent : ref.startsWith("#") ? ids.get(ref.substring(1)) : null;
        String name = animation.attr("attributeName");
        if (target == null || !animatable(name) || "CSS".equals(animation.attr("attributeType")) && !SvgCss.isPresentationAttribute(name)) {
            return Double.POSITIVE_INFINITY;
        }
        double start = SvgAnimationTime.firstStart(animation.attr("begin"));
        double simple = SvgAnimationTime.duration(animation.attr("dur"));
        double active = activeDuration(animation, start, simple);
        double elapsed = time - start;
        double delay = nextDelay(animation, simple, active, elapsed);
        double progress = progress(animation, simple, active, elapsed);
        if (Double.isNaN(progress)) {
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

    /** Computes the active duration after repeat and end restrictions. / 반복 및 끝 제한을 적용한 활성 지속 시간을 구한다. */
    private static double activeDuration(SvgElement animation, double start, double simple) {
        double repeats = repeatCount(animation.attr("repeatCount"));
        String repeatDuration = animation.attr("repeatDur");
        if (repeatDuration != null && animation.attr("repeatCount") == null) {
            repeats = Double.POSITIVE_INFINITY;
        }
        double active = Math.min(simple * repeats, SvgAnimationTime.duration(repeatDuration));
        String end = animation.attr("end");
        if (end != null) {
            double absoluteEnd = SvgAnimationTime.firstStart(end);
            if (absoluteEnd >= start) {
                active = Math.min(active, absoluteEnd - start);
            }
        }
        return active;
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

    /** Returns the finite repeat count, infinity for indefinite, or the default one. / 유한 반복 횟수, 무기한이면 무한대, 지정하지 않으면 기본값 1을 반환한다. */
    private static double repeatCount(String text) {
        if ("indefinite".equals(text)) {
            return Double.POSITIVE_INFINITY;
        }
        double[] numbers = SvgScanner.numberList(text);
        return numbers != null && numbers.length == 1 && numbers[0] > 0 ? numbers[0] : 1;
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
        double point = progress * (discrete ? values.length : values.length - 1);
        int left = Math.min(values.length - 1, (int) point);
        String first = values[left].trim();
        String second = values[Math.min(left + 1, values.length - 1)].trim();
        double ratio = discrete ? 0 : point - left;
        if (transformType != null) {
            return transform(transformType, first, second, ratio);
        }
        return interpolate(first, second, ratio);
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
