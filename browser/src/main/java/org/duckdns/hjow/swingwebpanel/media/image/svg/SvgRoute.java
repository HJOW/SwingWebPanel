package org.duckdns.hjow.swingwebpanel.media.image.svg;

import java.awt.Shape;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.List;

/** Distance and tangent along a flattened path for SVG text and motion. / SVG 텍스트와 경로 애니메이션에 쓰는 평탄화 경로의 거리 및 접선. */
final class SvgRoute {
    /** Drawn segments as start x/y, end x/y and cumulative end distance. / 시작·끝 좌표와 끝까지의 누적 거리로 저장한 그리기 선분. */
    private final List<double[]> segments = new ArrayList<double[]>();
    /** Total length excluding moves between different subpaths. / 다른 하위 경로 사이의 이동을 제외한 전체 길이. */
    private double length;
    /** Initial point used by a degenerate motion path. / 길이가 없는 이동 경로에서 쓰는 시작점. */
    private double[] initial;

    /** Makes the distance table from drawn segments only. / 그리는 선분만으로 거리 표를 만든다. */
    SvgRoute(Shape shape, SvgRenderer renderer) {
        PathIterator it = shape.getPathIterator(null, 0.1);
        double[] coordinates = new double[6];
        double sx = 0;
        double sy = 0;
        double x = 0;
        double y = 0;
        while (!it.isDone()) { // 하위 경로 사이의 이동은 거리에 더하지 않는다.
            if (renderer != null) {
                renderer.tick();
            }
            int type = it.currentSegment(coordinates);
            double nextX = type == PathIterator.SEG_CLOSE ? sx : coordinates[0];
            double nextY = type == PathIterator.SEG_CLOSE ? sy : coordinates[1];
            if (type == PathIterator.SEG_MOVETO) {
                sx = nextX;
                sy = nextY;
                if (initial == null) {
                    initial = new double[] {nextX, nextY, 0};
                }
            } else {
                double distance = Math.hypot(nextX - x, nextY - y);
                if (distance > 0) {
                    length += distance;
                    segments.add(new double[] {x, y, nextX, nextY, length});
                }
            }
            x = nextX;
            y = nextY;
            it.next();
        }
    }

    /** Measures the drawn segments. / 그리는 선분의 길이를 반환한다. */
    double length() {
        return length;
    }

    /** Returns normalized distances at authored path commands, excluding inner move commands. / 내부 이동 명령을 제외한 작성 경로 명령의 거리를 정규화해 반환한다. */
    double[] keyPositions(SvgPath path) {
        List<Double> positions = new ArrayList<Double>();
        positions.add(Double.valueOf(0));
        PathIterator it = path.shape.getPathIterator(null);
        double[] coordinates = new double[6];
        double accumulated = 0;
        double x = 0;
        double y = 0;
        double startX = 0;
        double startY = 0;
        int segment = 0;
        int pieces = 0;
        while (!it.isDone()) { // Java2D가 분할한 호라도 작성한 SVG 명령의 끝점만 키로 저장한다.
            int type = it.currentSegment(coordinates);
            it.next();
            if (type == PathIterator.SEG_MOVETO) {
                x = startX = coordinates[0];
                y = startY = coordinates[1];
                continue;
            }
            while (segment < path.segs.size() && path.segs.get(segment).kind == SvgPath.MOVE) { // 내부 이동은 키 수 증가 없이 건너뛴다.
                segment++;
            }
            if (segment == path.segs.size()) {
                break;
            }
            if (type == PathIterator.SEG_CLOSE) {
                accumulated += Math.hypot(startX - x, startY - y);
                x = startX;
                y = startY;
            } else if (type == PathIterator.SEG_LINETO) {
                accumulated += Math.hypot(coordinates[0] - x, coordinates[1] - y);
                x = coordinates[0];
                y = coordinates[1];
            } else {
                Path2D.Double curve = new Path2D.Double();
                curve.moveTo(x, y);
                if (type == PathIterator.SEG_QUADTO) {
                    curve.quadTo(coordinates[0], coordinates[1], coordinates[2], coordinates[3]);
                    x = coordinates[2];
                    y = coordinates[3];
                } else {
                    curve.curveTo(coordinates[0], coordinates[1], coordinates[2], coordinates[3], coordinates[4], coordinates[5]);
                    x = coordinates[4];
                    y = coordinates[5];
                }
                accumulated += new SvgRoute(curve, null).length();
            }
            if (++pieces == path.segs.get(segment).pieces) {
                positions.add(Double.valueOf(length == 0 ? 0 : Math.min(1, accumulated / length)));
                segment++;
                pieces = 0;
            }
        }
        double[] result = new double[positions.size()];
        for (int i = 0; i < result.length; i++) { // 수치 배열로 복사한다.
            result[i] = positions.get(i).doubleValue();
        }
        if (length > 0) {
            result[result.length - 1] = 1;
        }
        return result;
    }

    /** Returns x, y and angle at a distance, or null outside the path. / 거리의 x·y·각도를 반환한다. 경로 바깥이면 null이다. */
    double[] pointAt(double distance) {
        return pointAt(distance, false);
    }

    /** Samples a point, optionally using the following subpath at an instantaneous jump. / 점을 표본화하며 필요하면 순간 이동 경계에서 다음 하위 경로를 사용한다. */
    double[] pointAt(double distance, boolean afterMove) {
        if (distance < 0 || distance > length || Double.isNaN(distance)) {
            return null;
        }
        if (segments.isEmpty()) {
            return initial == null ? null : initial.clone();
        }
        int low = 0;
        int high = segments.size() - 1;
        while (low < high) { // 누적 거리에서 해당 선분을 이진 탐색한다.
            int mid = (low + high) >>> 1;
            if (segments.get(mid)[4] < distance) {
                low = mid + 1;
            } else {
                high = mid;
            }
        }
        double[] segment = segments.get(low);
        if (afterMove && low + 1 < segments.size() && Math.abs(distance - segment[4]) <= Math.ulp(segment[4])) {
            double[] next = segments.get(low + 1);
            if (segment[2] != next[0] || segment[3] != next[1]) {
                return new double[] {next[0], next[1], Math.atan2(next[3] - next[1], next[2] - next[0])};
            }
        }
        double start = low == 0 ? 0 : segments.get(low - 1)[4];
        double ratio = (distance - start) / (segment[4] - start);
        double dx = segment[2] - segment[0];
        double dy = segment[3] - segment[1];
        return new double[] {segment[0] + dx * ratio, segment[1] + dy * ratio, Math.atan2(dy, dx)};
    }
}
