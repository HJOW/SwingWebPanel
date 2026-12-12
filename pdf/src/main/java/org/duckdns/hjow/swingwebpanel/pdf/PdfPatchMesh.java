package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Reads Coons and tensor-product patch meshes and subdivides them in device space. / Coons와 tensor-product 패치 메시를 읽고 장치 공간에서 분할한다. */
final class PdfPatchMesh {
    /** Upper bound on patches in one stream. / 스트림 하나의 패치 수 상한. */
    private static final int MAX_PATCHES = 4096;
    /** Upper bound on subdivisions along each parameter axis of a patch. / 패치의 각 매개변수 축에서 수행하는 최대 분할 수. */
    private static final int MAX_STEPS = 32;
    /** Target device-space positional error in pixels. / 장치 공간 위치 오차의 목표 화소 수. */
    private static final double FLATNESS = .25;
    /** PDF stream indices of control points laid out as rows from v=0 upwards. / v=0부터 올라가는 행 순서로 배치한 PDF 스트림 제어점 색인. */
    private static final int[] ORDER = { 0, 11, 10, 9, 1, 12, 15, 8, 2, 13, 14, 7, 3, 4, 5, 6 };

    /** Bounds of all control points enclosing the surface. / 곡면을 감싸는 전체 제어점 범위. */
    final Rectangle2D extent;
    /** Parsed patches in document order. / 문서 순서로 해석한 패치. */
    private final List<Patch> patches;

    /** Captures all control nets and computes their conservative enclosing rectangle. / 제어점 전체를 보관하고 이를 둘러싸는 보수적인 사각형을 구한다.
     * @param patches parsed patches from one shading stream / 한 음영 스트림에서 읽은 패치
     */
    private PdfPatchMesh(List<Patch> patches) {
        this.patches = patches;
        Point2D first = patches.get(0).net[0];
        extent = new Rectangle2D.Double(first.getX(), first.getY(), 0, 0);
        // Bézier 곡면은 제어점의 볼록 껍질 안에 있으므로 제어점 범위로 그리기를 제한할 수 있다.
        for (Patch patch : patches) {
            // 패치마다 열여섯 제어점 모두를 포함한다.
            for (Point2D point : patch.net) {
                extent.add(point);
            }
        }
    }

    /** Reads complete patch records and expands edge references as specified by their flags. / 완전한 패치 레코드를 읽고 플래그에 따라 이전 변 참조를 펼친다.
     * @param stream packed shading data / 비트 압축 음영 데이터
     * @param tensor true when each patch has four explicit internal controls / 패치마다 내부 제어점 네 개를 명시하면 true
     * @param offset caller source position / 호출자 원본 위치
     * @return loaded patch mesh / 읽은 패치 메시
     * @throws IOException for truncated records, missing prior patches or resource limits / 레코드 잘림·이전 패치 없음·리소스 한도 초과 시
     */
    static PdfPatchMesh read(PdfMeshStream stream, boolean tensor, long offset) throws IOException {
        List<Patch> patches = new ArrayList<Patch>();
        Point2D[] previousPoints = null;
        double[][] previousColors = null;
        // 플래그·제어점·모서리 색을 한 패치씩 읽고 레코드 끝에서 바이트를 맞춘다.
        while (!stream.finished()) {
            PdfInput.checkInterrupted();
            if (patches.size() == MAX_PATCHES) {
                throw PdfLexer.limit("PDF patch mesh exceeds its patch limit", offset);
            }
            int edge = stream.flag();
            Point2D[] points = new Point2D[16];
            double[][] colors = new double[4][];
            if (edge != 0) {
                if (previousPoints == null) {
                    throw PdfLexer.error("Invalid PDF patch mesh initial edge flag", offset);
                }
                // 기존 변의 제어점 네 개와 양끝 색을 문서에 지정된 순서로 공유한다.
                for (int i = 0; i < 4; i++) {
                    points[i] = previousPoints[(3 * edge + i) % 12];
                }
                colors[0] = previousColors[edge];
                colors[1] = previousColors[(edge + 1) % 4];
            }
            // 나머지 제어점을 전달 순서대로 읽는다. 유형 6의 내부점은 아래에서 계산한다.
            for (int i = edge == 0 ? 0 : 4; i < (tensor ? 16 : 12); i++) {
                points[i] = new Point2D.Double(stream.coordinate(0), stream.coordinate(1));
            }
            // 내장한 모서리 색도 공유하지 않은 항목만 스트림에 존재한다.
            for (int i = edge == 0 ? 0 : 2; i < colors.length; i++) {
                colors[i] = stream.color();
            }
            stream.align();
            patches.add(new Patch(points, colors, edge, tensor));
            previousPoints = points;
            previousColors = colors;
        }
        if (patches.isEmpty()) {
            throw PdfLexer.error("Empty PDF patch mesh", offset);
        }
        return new PdfPatchMesh(patches);
    }

    /** Builds triangles at device-dependent resolution using matching samples on connected edges. / 장치에 따른 해상도로 삼각형을 만들고 연결한 변에서 같은 샘플을 사용한다.
     * @param toPixels map from shading coordinates to device pixels / 음영 좌표를 장치 화소로 보내는 변환
     * @param content shared page work allowance / 공용 쪽 작업 허용량
     * @param offset caller source position / 호출자 원본 위치
     * @return indexed triangles for sampling / 샘플링할 수 있도록 색인을 붙인 삼각형
     * @throws IOException if cancelled or subdivision exceeds limits / 중단 또는 분할 한도 초과 시
     */
    PdfTriangleMesh tessellate(AffineTransform toPixels, PdfContent content, long offset) throws IOException {
        PdfTriangleMesh.Builder output = new PdfTriangleMesh.Builder();
        int start = 0;
        // 공유 변이 이어지는 한 묶음에는 같은 분할 수를 적용해 경계의 균열을 막는다.
        while (start < patches.size()) {
            int steps = patches.get(start).steps(toPixels);
            int end = start + 1;
            // 연결이 끝나거나 스트림이 끝날 때까지 필요한 최대 분할 수를 찾는다.
            while (end < patches.size() && patches.get(end).edge != 0) {
                PdfInput.checkInterrupted();
                steps = Math.max(steps, patches.get(end++).steps(toPixels));
            }
            content.chargeShading((long) (end - start) * (steps + 1) * (steps + 1), 16, offset);
            double[][] basis = new double[steps + 1][4];
            // 각 축의 같은 분할 위치에서 사용할 Bernstein 다항식을 한 번 계산한다.
            for (int i = 0; i <= steps; i++) {
                double t = (double) i / steps;
                double s = 1 - t;
                basis[i][0] = s * s * s;
                basis[i][1] = 3 * t * s * s;
                basis[i][2] = 3 * t * t * s;
                basis[i][3] = t * t * t;
            }
            PdfTriangleMesh.Vertex[][] previous = null;
            // 한 패치씩 그리며 공유 좌표에 사용할 이전 정점 격자 하나를 보관한다.
            for (int i = start; i < end; i++) {
                previous = patches.get(i).addTriangles(output, previous, basis, offset);
            }
            start = end;
        }
        return output.build(content, offset);
    }

    /** Interpolates two values using a fraction in the unit interval. / 0~1의 비율로 값 두 개를 보간한다.
     * @param a first value / 첫 값
     * @param b second value / 둘째 값
     * @param t fraction between a and b / a와 b 사이의 비율
     * @return interpolated value / 보간한 값
     */
    private static double mix(double a, double b, double t) {
        return (1 - t) * a + t * b;
    }

    /** A bicubic geometric surface with four bilinearly interpolated colour corners. / 쌍선형 색 보간용 모서리 네 개가 있는 쌍삼차 곡면. */
    static final class Patch {
        /** Control net in row-major parametric order. / 매개변수의 행 우선 순서로 배치한 제어점. */
        private final Point2D[] net = new Point2D[16];
        /** Four corner colours in PDF order. / PDF 순서로 배치한 모서리 색 네 개. */
        private final double[][] colors;
        /** Previous edge reused as this patch's first edge, or zero to start anew. / 이 패치의 첫 변과 공유하는 이전 변, 새로 시작하면 0. */
        private final int edge;

        /** Creates a tensor-product representation for either PDF patch type. / 두 PDF 패치 유형을 텐서 곱 표현으로 만든다.
         * @param points control points in stream order / 스트림 순서로 배치한 제어점
         * @param colors corner components in stream order / 스트림 순서로 배치한 모서리 성분
         * @param edge previous edge connection, or zero / 이전 변 연결 또는 0
         * @param tensor whether internal control points are explicit / 내부 제어점이 명시되어 있는지 여부
         */
        Patch(Point2D[] points, double[][] colors, int edge, boolean tensor) {
            this.edge = edge;
            this.colors = colors;
            // 사양의 스트림 순서를 행 우선 제어점 배열로 바꾼다.
            for (int i = 0; i < net.length; i++) {
                net[i] = points[ORDER[i]];
            }
            if (!tensor) {
                // Coons의 내부점은 두 쌍의 경계를 보간한 합에서 모서리 중복분을 뺀다.
                for (int row = 1; row <= 2; row++) {
                    // 각 내부 열에 대해 두 축의 보간을 적용한다.
                    for (int column = 1; column <= 2; column++) {
                        Point2D left = net[row * 4];
                        Point2D right = net[row * 4 + 3];
                        double u = column / 3.0;
                        double v = row / 3.0;
                        net[row * 4 + column] = new Point2D.Double(
                                mix(left.getX(), right.getX(), u) + mix(net[column].getX(), net[12 + column].getX(), v)
                                        - mix(mix(net[0].getX(), net[3].getX(), u), mix(net[12].getX(), net[15].getX(), u), v),
                                mix(left.getY(), right.getY(), u) + mix(net[column].getY(), net[12 + column].getY(), v)
                                        - mix(mix(net[0].getY(), net[3].getY(), u), mix(net[12].getY(), net[15].getY(), u), v));
                    }
                }
            }
        }

        /** Estimates a subdivision count from Bézier second differences in device pixels. / 장치 화소에서 Bézier의 이차 차분으로 분할 수를 추정한다.
         * @param transform shading-to-device transform / 음영에서 장치로 보내는 변환
         * @return subdivision count bounded by the raster budget / 래스터 예산으로 제한한 분할 수
         */
        int steps(AffineTransform transform) {
            double alongU = 0;
            double alongV = 0;
            double mixed = 0;
            // 모든 인접 제어점에서 단일 축 차분과 혼합 차분의 최대값을 찾는다.
            for (int row = 0; row < 4; row++) {
                // 열 또는 행 경계 안에 완전히 들어가는 차분만 계산한다.
                for (int column = 0; column < 4; column++) {
                    int at = row * 4 + column;
                    if (column < 2) {
                        alongU = Math.max(alongU, difference(net[at], net[at + 1], net[at + 1], net[at + 2], transform));
                    }
                    if (row < 2) {
                        alongV = Math.max(alongV, difference(net[at], net[at + 4], net[at + 4], net[at + 8], transform));
                    }
                    if (row < 3 && column < 3) {
                        mixed = Math.max(mixed, difference(net[at], net[at + 1], net[at + 4], net[at + 5], transform));
                    }
                }
            }
            double error = (3 * (alongU + alongV) + 9 * mixed) / FLATNESS;
            return Math.max(1, Math.min(MAX_STEPS, (int) Math.ceil(Math.sqrt(error))));
        }

        /** Measures a second difference after the linear part of the device transform. / 장치 변환의 선형 부분을 적용한 이차 차분의 크기를 잰다.
         * @param a first positive point / 첫 양의 점
         * @param b first negative point / 첫 음의 점
         * @param c second negative point / 둘째 음의 점
         * @param d second positive point / 둘째 양의 점
         * @param transform shading-to-device transform / 음영에서 장치로 보내는 변환
         * @return maximum horizontal or vertical displacement in device pixels / 장치 화소에서 가로와 세로 중 큰 변위
         */
        private static double difference(Point2D a, Point2D b, Point2D c, Point2D d, AffineTransform transform) {
            double x = (a.getX() - b.getX()) + (d.getX() - c.getX());
            double y = (a.getY() - b.getY()) + (d.getY() - c.getY());
            return Math.max(Math.abs(transform.getScaleX() * x + transform.getShearX() * y),
                    Math.abs(transform.getShearY() * x + transform.getScaleY() * y));
        }

        /** Adds sampled triangles carrying u and v values for later colour lookup. / 나중에 색을 계산할 u와 v를 가진 삼각형 샘플을 추가한다.
         * @param output destination geometry / 결과 영역을 모을 곳
         * @param previous sampled grid of the preceding patch or null / 직전 패치의 샘플 격자 또는 null
         * @param basis Bernstein weights for each step / 각 분할 위치의 Bernstein 가중치
         * @param offset caller source location / 호출자 원본 위치
         * @return vertices of this patch for the following patch / 다음 패치에서 사용할 이 패치의 정점
         * @throws IOException on limits or cancellation / 한도 초과 또는 중단 시
         */
        PdfTriangleMesh.Vertex[][] addTriangles(PdfTriangleMesh.Builder output, PdfTriangleMesh.Vertex[][] previous, double[][] basis,
                long offset) throws IOException {
            int steps = basis.length - 1;
            PdfTriangleMesh.Vertex[][] grid = new PdfTriangleMesh.Vertex[steps + 1][steps + 1];
            // u=0의 왼쪽 변은 공유 시 이전 패치에서 계산한 위치를 그대로 쓴다.
            for (int row = 0; row <= steps; row++) {
                PdfInput.checkInterrupted();
                double v = (double) row / steps;
                // 한 행을 채울 때 바로 이전 행과 연결해 두 삼각형씩 만든다.
                for (int column = 0; column <= steps; column++) {
                    double[] uv = { (double) column / steps, v };
                    PdfTriangleMesh.Vertex vertex;
                    if (column == 0 && previous != null) {
                        PdfTriangleMesh.Vertex reuse = edge == 1 ? previous[steps][row]
                                : edge == 2 ? previous[steps - row][steps] : previous[0][steps - row];
                        vertex = new PdfTriangleMesh.Vertex(reuse.x, reuse.y, uv);
                    } else {
                        vertex = evaluate(basis[column], basis[row], uv);
                    }
                    grid[row][column] = vertex;
                    if (row > 0 && column > 0) {
                        PdfTriangleMesh.Vertex a = grid[row - 1][column - 1];
                        PdfTriangleMesh.Vertex b = grid[row - 1][column];
                        PdfTriangleMesh.Vertex c = grid[row][column - 1];
                        output.add(a, b, c, this, offset);
                        output.add(b, c, vertex, this, offset);
                    }
                }
            }
            return grid;
        }

        /** Evaluates the common bicubic surface at a grid point. / 격자 점에서 공통 쌍삼차 곡면을 평가한다.
         * @param u Bernstein weights on the horizontal axis / 가로축의 Bernstein 가중치
         * @param v Bernstein weights on the vertical axis / 세로축의 Bernstein 가중치
         * @param uv parametric coordinates carried by the vertex / 정점에 보관할 매개변수 좌표
         * @return sampled point and its parameters / 샘플 점과 매개변수
         */
        private PdfTriangleMesh.Vertex evaluate(double[] u, double[] v, double[] uv) {
            double x = 0;
            double y = 0;
            // u와 v의 Bernstein 기저 곱으로 열여섯 제어점을 가중 합산한다.
            for (int row = 0; row < 4; row++) {
                // 한 행 안의 각 제어점에도 같은 두 축의 가중치를 적용한다.
                for (int column = 0; column < 4; column++) {
                    double weight = u[column] * v[row];
                    Point2D point = net[row * 4 + column];
                    x += point.getX() * weight;
                    y += point.getY() * weight;
                }
            }
            return new PdfTriangleMesh.Vertex(x, y, uv);
        }

        /** Computes the colour or function parameter from all four corners. / 모서리 네 곳에서 색 또는 함수 매개변수를 구한다.
         * @param u horizontal patch parameter / 패치 가로 매개변수
         * @param v vertical patch parameter / 패치 세로 매개변수
         * @param result output components / 출력 성분
         */
        void blend(double u, double v, double[] result) {
            // 각각의 성분을 양쪽 경계에서 세로로 보간한 뒤 가로로 결합한다.
            for (int i = 0; i < result.length; i++) {
                result[i] = mix(mix(colors[0][i], colors[1][i], v), mix(colors[3][i], colors[2][i], v), u);
            }
        }
    }
}
