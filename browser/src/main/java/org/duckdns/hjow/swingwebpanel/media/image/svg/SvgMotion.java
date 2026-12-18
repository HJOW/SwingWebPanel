package org.duckdns.hjow.swingwebpanel.media.image.svg;

import java.awt.geom.AffineTransform;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/** Samples animateMotion paths and rotations as supplemental SVG transforms. / animateMotion의 경로와 회전을 SVG 추가 변환으로 표본화한다. */
final class SvgMotion {
    /** Prevents construction. / 인스턴스 생성을 막는다. */
    private SvgMotion() {
    }

    /** Resolves the path position, tangent and optional additive transform for this sample. / 이 표본에서 경로 위치·접선·선택적 합성 변환을 구한다. */
    static void apply(SvgElement animation, SvgElement target, Map<String, SvgElement> ids, double progress, double repeats, boolean additive) {
        SvgPath path = path(animation, ids);
        if (path == null) {
            return;
        }
        SvgRoute route = new SvgRoute(path.shape, null);
        String mode = animation.attr("calcMode");
        double[] implicitPoints = mode != null && !"paced".equals(mode) && animation.attr("keyPoints") == null
                ? route.keyPositions(path) : null;
        double position = keyPosition(animation, progress, implicitPoints);
        double[] point = route.pointAt(route.length() * position, progress < 1);
        if (point == null) {
            return;
        }
        if (repeats > 0) {
            // 완료한 각 반복의 끝 위치를 현재 위치에 더하고 회전은 현재 접선을 따른다.
            double[] end = route.pointAt(route.length() * keyPosition(animation, 1, implicitPoints));
            if (end != null) {
                point[0] += end[0] * repeats;
                point[1] += end[1] * repeats;
            }
        }
        String rotation = animation.attr("rotate");
        double radians = angle(rotation, point[2]);
        AffineTransform matrix = AffineTransform.getTranslateInstance(point[0], point[1]);
        matrix.rotate(radians);
        if (target.motionTransform != null && additive) {
            target.motionTransform.concatenate(matrix);
        } else {
            target.motionTransform = matrix;
        }
    }

    /** Resolves mpath before path, values and coordinate endpoints. / mpath를 path·values·좌표 끝점보다 우선해 해석한다. */
    private static SvgPath path(SvgElement animation, Map<String, SvgElement> ids) {
        for (SvgElement child : animation.children) { // mpath가 지정되면 같은 SVG 프래그먼트의 경로를 찾는다.
            if (child.is("mpath")) {
                String ref = child.href();
                SvgElement linked = ref != null && ref.startsWith("#") ? ids.get(UrlUtil.percentDecode(ref.substring(1))) : null;
                return linked != null && linked.is("path") ? SvgPath.parse(linked.attr("d")) : null;
            }
        }
        String source = animation.attr("path");
        if (source != null) {
            return SvgPath.parse(source);
        }
        return endpoints(animation);
    }

    /** Creates a polygonal motion path from explicit coordinates. / 명시 좌표에서 선분으로 된 이동 경로를 만든다. */
    private static SvgPath endpoints(SvgElement animation) {
        String values = animation.attr("values");
        if (values != null) {
            String[] points = values.split(";", -1);
            StringBuilder path = new StringBuilder();
            for (int i = 0; i < points.length; i++) { // 좌표 쌍을 차례대로 연결한다.
                double[] point = coordinates(points[i]);
                if (point == null) {
                    return null;
                }
                path.append(i == 0 ? 'M' : 'L').append(point[0]).append(' ').append(point[1]);
            }
            return SvgPath.parse(path.toString());
        }
        String from = animation.attr("from");
        double[] beginning = from == null ? new double[] {0, 0} : coordinates(from);
        if (beginning == null) {
            return null;
        }
        String to = animation.attr("to");
        double[] end = coordinates(to == null ? animation.attr("by") : to);
        if (end == null) {
            return null;
        }
        double endX = to == null ? beginning[0] + end[0] : end[0];
        double endY = to == null ? beginning[1] + end[1] : end[1];
        return SvgPath.parse("M" + beginning[0] + " " + beginning[1] + "L" + endX + " " + endY);
    }

    /** Parses a two-dimensional coordinate pair. / 2차원 좌표 쌍을 해석한다. */
    private static double[] coordinates(String text) {
        double[] point = SvgScanner.numberList(text);
        return point != null && point.length == 2 ? point : null;
    }

    /** Remaps elapsed progress onto path distances using matching key points and times. / 대응하는 키 위치·시각으로 경과율을 경로 거리에 대응시킨다. */
    private static double keyPosition(SvgElement animation, double progress, double[] implicitPoints) {
        String mode = animation.attr("calcMode");
        if (mode == null || "paced".equals(mode)) {
            return progress;
        }
        double[] time = SvgSmil.keyList(animation.attr("keyTimes"));
        double[] position = implicitPoints == null ? SvgSmil.keyList(animation.attr("keyPoints")) : implicitPoints;
        boolean discrete = "discrete".equals(mode);
        if (time == null && animation.attr("keyTimes") == null && implicitPoints != null) {
            // 키 시각을 생략하면 작성 경로의 구간마다 시간을 균등 배분한다.
            time = new double[position.length];
            int divisions = Math.max(1, position.length - (discrete ? 0 : 1));
            // 분할 수에 맞춰 시간 표본을 고르게 배치한다.
            for (int i = 1; i < time.length; i++) {
                time[i] = (double) i / divisions;
            }
        }
        if (time == null || position == null || time.length != position.length || !SvgSmil.validTimes(time, discrete)) {
            return Double.NaN;
        }
        int i = SvgSmil.keyIndex(time, progress);
        if (i == time.length - 1 || discrete) {
            return position[i];
        }
        double ratio = (progress - time[i]) / (time[i + 1] - time[i]);
        ratio = SvgSmil.ease(animation, i, time.length, ratio);
        return position[i] + (position[i + 1] - position[i]) * ratio;
    }

    /** Resolves explicit degrees or the path tangent angle in radians. / 명시 각도 또는 경로 접선 각도를 라디안으로 구한다. */
    private static double angle(String rotation, double tangent) {
        if ("auto".equals(rotation)) {
            return tangent;
        }
        if ("auto-reverse".equals(rotation)) {
            return tangent + Math.PI;
        }
        double[] degrees = SvgScanner.numberList(rotation);
        return degrees == null || degrees.length != 1 ? 0 : Math.toRadians(degrees[0]);
    }
}
