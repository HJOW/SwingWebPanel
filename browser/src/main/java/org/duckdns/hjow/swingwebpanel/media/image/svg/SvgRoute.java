package org.duckdns.hjow.swingwebpanel.media.image.svg;

import java.awt.Shape;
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

    /** Returns x, y and angle at a distance, or null outside the path. / 거리의 x·y·각도를 반환한다. 경로 바깥이면 null이다. */
    double[] pointAt(double distance) {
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
        double start = low == 0 ? 0 : segments.get(low - 1)[4];
        double ratio = (distance - start) / (segment[4] - start);
        double dx = segment[2] - segment[0];
        double dy = segment[3] - segment[1];
        return new double[] {segment[0] + dx * ratio, segment[1] + dy * ratio, Math.atan2(dy, dx)};
    }
}
