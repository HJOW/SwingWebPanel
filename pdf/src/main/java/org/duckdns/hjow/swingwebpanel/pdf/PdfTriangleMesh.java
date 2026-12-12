package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.geom.Rectangle2D;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Samples PDF Gouraud-shaded triangles with a bounded spatial index. / 크기를 제한한 공간 색인으로 PDF Gouraud 음영 삼각형을 샘플링한다. */
final class PdfTriangleMesh implements PdfShading.Geometry {
    /** Maximum number of source vertices in one triangle mesh. / 삼각형 메시 하나에 허용하는 원본 정점 수. */
    private static final int MAX_VERTICES = 32768;
    /** Maximum number of generated triangles. / 만들 수 있는 최대 삼각형 수. */
    private static final int MAX_TRIANGLES = 32768;
    /** Maximum number of index cells along one dimension. / 한 축의 최대 색인 셀 수. */
    private static final int MAX_CELLS = 32;
    /** Maximum number of triangle references in all index cells. / 모든 색인 셀에 들어갈 삼각형 참조 수 상한. */
    private static final int MAX_REFERENCES = 262144;

    /** Bounds of all nondegenerate triangles. / 퇴화하지 않은 삼각형 전체의 범위. */
    final Rectangle2D extent;
    /** Estimated cost of a single sample lookup. / 샘플 하나의 검색에 드는 추정 작업량. */
    final int work;
    /** Number of index cells on each axis. / 각 축의 색인 셀 수. */
    private final int side;
    /** Triangles intersecting each index cell's bounding rectangle. / 각 색인 셀 경계 사각형과 교차하는 삼각형. */
    private final List<List<Triangle>> cells;

    /** Builds the lookup grid over the supplied triangles. / 제공된 삼각형을 조회하는 격자를 만든다.
     * @param triangles triangles in their painting order / 그리기 순서의 삼각형
     * @param content common page work budget / 공용 쪽 작업 예산
     * @param offset caller source offset / 호출자 원본 위치
     * @throws IOException if the spatial index exceeds the budget or rendering is interrupted / 공간 색인 예산을 초과했거나 그리기를 중단했을 때
     */
    private PdfTriangleMesh(List<Triangle> triangles, PdfContent content, long offset) throws IOException {
        extent = new Rectangle2D.Double();
        // 첫 면을 기준으로 삼아 원점이 멀리 떨어진 메시의 색인 범위를 넓히지 않는다.
        if (!triangles.isEmpty()) {
            extent.setRect(triangles.get(0).bounds);
            // 모든 실면을 포함하도록 색인 좌표 범위를 확장한다.
            for (Triangle triangle : triangles) {
                extent.add(triangle.bounds);
            }
        }
        side = Math.max(1, Math.min(MAX_CELLS, (int) Math.ceil(Math.sqrt(triangles.size() / 4.0))));
        cells = new ArrayList<List<Triangle>>(side * side);
        // 실제로 사용하는 셀에만 삼각형 목록을 만든다.
        for (int i = 0; i < side * side; i++) {
            cells.add(null);
        }
        int references = 0;
        int maximum = 0;
        // 삼각형 경계 상자가 겹치는 셀에만 후보를 기록한다.
        for (Triangle triangle : triangles) {
            Rectangle2D bounds = triangle.bounds;
            int firstX = index(bounds.getMinX(), extent.getX(), extent.getWidth());
            int lastX = index(bounds.getMaxX(), extent.getX(), extent.getWidth());
            int firstY = index(bounds.getMinY(), extent.getY(), extent.getHeight());
            int lastY = index(bounds.getMaxY(), extent.getY(), extent.getHeight());
            references += (lastX - firstX + 1) * (lastY - firstY + 1);
            if (references > MAX_REFERENCES) {
                throw PdfLexer.limit("PDF triangle mesh exceeds its spatial index limit", offset);
            }
            // 경계와 교차하는 행과 열을 차례로 추가한다.
            for (int row = firstY; row <= lastY; row++) {
                // 이 행에서 삼각형 범위가 지나는 열만 처리한다.
                for (int column = firstX; column <= lastX; column++) {
                    int slot = row * side + column;
                    List<Triangle> bucket = cells.get(slot);
                    if (bucket == null) {
                        bucket = new ArrayList<Triangle>(4);
                        cells.set(slot, bucket);
                    }
                    bucket.add(triangle);
                    maximum = Math.max(maximum, bucket.size());
                }
            }
        }
        content.chargeShading(references, 2, offset);
        work = Math.max(1, maximum);
    }

    /** Reads byte-aligned vertices into either independent or lattice-connected triangles. / 바이트에 정렬한 정점을 독립 또는 격자로 연결한 삼각형으로 읽는다.
     * @param stream validated packed mesh input / 검증한 압축 메시 입력
     * @param columns lattice width, or zero for free-form triangles / 격자 너비 또는 자유 형식 삼각형이면 0
     * @param content shared page work budget / 공용 쪽 작업 예산
     * @param offset caller source offset / 호출자 원본 위치
     * @return indexed mesh / 색인을 만든 메시
     * @throws IOException on incomplete records, disallowed flags or limits / 불완전 레코드·허용하지 않는 플래그·한도 초과 시
     */
    static PdfTriangleMesh read(PdfMeshStream stream, int columns, PdfContent content, long offset) throws IOException {
        int count = stream.vertexCount();
        if (count > MAX_VERTICES) {
            throw PdfLexer.limit("PDF triangle mesh exceeds its vertex limit", offset);
        }
        if (count < 3 || (columns > 0 && (columns < 2 || columns > count / 2 || count % columns != 0))) {
            throw PdfLexer.error("Incomplete PDF triangle mesh", offset);
        }
        Builder builder = new Builder();
        if (columns == 0) {
            freeForm(stream, count, builder, offset);
        } else {
            lattice(stream, count, columns, builder, offset);
        }
        return builder.build(content, offset);
    }

    /** Reads triangles linked by previous-edge flags. / 이전 변 플래그로 연결한 삼각형을 읽는다.
     * @param stream vertex input / 정점 입력
     * @param count number of vertices / 정점 수
     * @param builder destination triangles / 결과 삼각형을 모을 곳
     * @param offset caller source offset / 호출자 원본 위치
     * @throws IOException on malformed flags or incomplete triangles / 잘못된 플래그 또는 불완전 삼각형 시
     */
    private static void freeForm(PdfMeshStream stream, int count, Builder builder, long offset) throws IOException {
        Vertex a = null;
        Vertex b = null;
        Vertex c = null;
        // 플래그 0은 세 정점으로 시작하고 1·2는 직전 삼각형에서 변을 가져온다.
        for (int remaining = count; remaining > 0; remaining--) {
            PdfInput.checkInterrupted();
            int edge = stream.flag();
            Vertex point = vertex(stream);
            if (edge == 0) {
                if (remaining < 3) {
                    throw PdfLexer.error("Incomplete initial PDF mesh triangle", offset);
                }
                a = point;
                stream.flag();
                b = vertex(stream);
                stream.flag();
                c = vertex(stream);
                remaining -= 2;
            } else {
                if (edge == 3 || c == null) {
                    throw PdfLexer.error("Invalid PDF triangle mesh edge flag", offset);
                }
                if (edge == 1) {
                    a = b;
                }
                b = c;
                c = point;
            }
            builder.add(a, b, c, offset);
        }
    }

    /** Reads overlapping pairs of rows without retaining all vertices. / 모든 정점을 보관하지 않고 겹치는 두 행씩 읽는다.
     * @param stream vertex input / 정점 입력
     * @param count total number of vertices / 전체 정점 수
     * @param columns vertices per row / 행마다 있는 정점 수
     * @param builder destination triangles / 결과 삼각형을 모을 곳
     * @param offset caller source offset / 호출자 원본 위치
     * @throws IOException on decoding errors or limits / 해석 오류 또는 한도 초과 시
     */
    private static void lattice(PdfMeshStream stream, int count, int columns, Builder builder, long offset) throws IOException {
        Vertex[] previous = new Vertex[columns];
        Vertex[] current = new Vertex[columns];
        // 첫 행의 각 정점을 다음 행과 공유한다.
        for (int column = 0; column < columns; column++) {
            previous[column] = vertex(stream);
        }
        // 행 하나를 읽을 때마다 직전 행과 연결하고 이전 배열은 재사용한다.
        for (int row = 1; row < count / columns; row++) {
            PdfInput.checkInterrupted();
            current[0] = vertex(stream);
            // 격자 사각형마다 표준의 대각선을 기준으로 두 면을 만든다.
            for (int column = 1; column < columns; column++) {
                current[column] = vertex(stream);
                builder.add(previous[column - 1], previous[column], current[column - 1], offset);
                builder.add(previous[column], current[column - 1], current[column], offset);
            }
            Vertex[] next = previous;
            previous = current;
            current = next;
        }
    }

    /** Reads a complete vertex and skips its padding bits. / 완전한 정점을 읽고 채움 비트를 건너뛴다.
     * @param stream vertex input / 정점 입력
     * @return vertex and its decoded colours / 정점과 해석한 색
     * @throws PdfException if data is truncated / 데이터가 잘렸을 때
     */
    private static Vertex vertex(PdfMeshStream stream) throws PdfException {
        Vertex vertex = new Vertex(stream.coordinate(0), stream.coordinate(1), stream.color());
        stream.align();
        return vertex;
    }

    /** Looks up the covering triangle and interpolates its inputs. / 점을 덮는 삼각형을 찾아 입력 성분을 보간한다.
     * @param x horizontal coordinate / 가로 좌표
     * @param y vertical coordinate / 세로 좌표
     * @param values colour or function input buffer / 색 또는 함수 입력 버퍼
     * @return true if a triangle covers the point / 삼각형이 점을 덮으면 true
     */
    public boolean map(double x, double y, double[] values) {
        if (x < extent.getMinX() || x > extent.getMaxX() || y < extent.getMinY() || y > extent.getMaxY()) {
            return false;
        }
        int column = index(x, extent.getX(), extent.getWidth());
        int row = index(y, extent.getY(), extent.getHeight());
        List<Triangle> bucket = cells.get(row * side + column);
        if (bucket == null) {
            return false;
        }
        // 여러 면이 겹치면 스트림에서 가장 나중에 나타난 면을 사용한다.
        for (int i = bucket.size() - 1; i >= 0; i--) {
            if (bucket.get(i).interpolate(x, y, values)) {
                return true;
            }
        }
        return false;
    }

    /** Maps an extent coordinate to its column or row. / 범위 내 좌표를 열 또는 행에 대응시킨다.
     * @param coordinate sample coordinate / 샘플 좌표
     * @param start extent origin / 범위 원점
     * @param length extent length / 범위 길이
     * @return index cell coordinate / 색인 셀 좌표
     */
    private int index(double coordinate, double start, double length) {
        return Math.min(side - 1, (int) ((coordinate - start) / length * side));
    }

    /** Mesh vertex in shading space, with continuous colour or function inputs. / 음영 공간의 점과 연속 색 또는 함수 입력을 가진 메시 정점. */
    static final class Vertex {
        /** Horizontal coordinate in shading space. / 음영 공간의 가로 좌표. */
        final double x;
        /** Vertical coordinate in shading space. / 음영 공간의 세로 좌표. */
        final double y;
        /** Predecoded components used during interpolation. / 보간에 사용하는 해석한 성분. */
        final double[] values;

        /** Captures a position and its owned component array. / 위치와 소유하는 성분 배열을 보관한다.
         * @param x horizontal coordinate / 가로 좌표
         * @param y vertical coordinate / 세로 좌표
         * @param values colour or function inputs / 색 또는 함수 입력
         */
        Vertex(double x, double y, double[] values) {
            this.x = x;
            this.y = y;
            this.values = values;
        }
    }

    /** Collects a bounded number of triangles before indexing. / 색인을 만들기 전에 한도 안에서 삼각형을 모은다. */
    static final class Builder {
        /** Nondegenerate triangles collected in paint order. / 그리기 순서로 모은 퇴화하지 않은 삼각형. */
        private final List<Triangle> triangles = new ArrayList<Triangle>();
        /** Number of attempted triangle insertions including degenerate faces. / 퇴화한 면을 포함해 추가를 시도한 삼각형 수. */
        private int count;

        /** Starts an empty triangle collection. / 비어 있는 삼각형 목록을 만든다. */
        Builder() {
        }

        /** Adds one nonzero-area triangle, charging even a degenerate attempt. / 넓이가 있는 삼각형을 추가하고 퇴화한 면도 작업량에 포함한다.
         * @param a first vertex / 첫 정점
         * @param b second vertex / 둘째 정점
         * @param c third vertex / 셋째 정점
         * @param offset caller source offset / 호출자 원본 위치
         * @throws PdfException if too many triangles were requested / 요청한 삼각형 수가 한도를 넘었을 때
         */
        void add(Vertex a, Vertex b, Vertex c, long offset) throws PdfException {
            add(a, b, c, null, offset);
        }

        /** Adds a triangle whose vertices may hold curved patch parameters. / 정점이 곡면 패치 매개변수를 가질 수 있는 삼각형을 추가한다.
         * @param a first vertex / 첫 정점
         * @param b second vertex / 둘째 정점
         * @param c third vertex / 셋째 정점
         * @param patch patch with bilinear corner colours or null / 모서리 색을 쌍선형 보간할 패치 또는 null
         * @param offset caller source offset / 호출자 원본 위치
         * @throws PdfException if too many triangles were requested / 요청한 삼각형 수가 한도를 넘었을 때
         */
        void add(Vertex a, Vertex b, Vertex c, PdfPatchMesh.Patch patch, long offset) throws PdfException {
            if (++count > MAX_TRIANGLES) {
                throw PdfLexer.limit("PDF triangle mesh exceeds its triangle limit", offset);
            }
            double area = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x);
            if (area != 0) {
                triangles.add(new Triangle(a, b, c, area, patch));
            }
        }

        /** Indexes the collected triangles for sampling. / 샘플링할 수 있도록 모은 삼각형에 색인을 붙인다.
         * @param content common page work budget / 공용 쪽 작업 예산
         * @param offset caller source offset / 호출자 원본 위치
         * @return indexed mesh geometry / 색인을 붙인 메시 영역
         * @throws IOException when the index is too large or interrupted / 색인이 너무 크거나 중단했을 때
         */
        PdfTriangleMesh build(PdfContent content, long offset) throws IOException {
            content.chargeShading(count, 4, offset);
            return new PdfTriangleMesh(triangles, content, offset);
        }
    }

    /** A ready-to-sample triangle in shading space. / 음영 공간에서 샘플링할 수 있는 삼각형. */
    private static final class Triangle {
        /** Relative tolerance at triangle edges for shared samples. / 공유 샘플에서 삼각형 변의 상대 허용 오차. */
        private static final double EDGE_EPSILON = 1.0E-10;
        /** First vertex and origin of the barycentric calculation. / 첫 정점이자 무게중심 계산의 원점. */
        private final Vertex a;
        /** Second vertex. / 둘째 정점. */
        private final Vertex b;
        /** Third vertex. / 셋째 정점. */
        private final Vertex c;
        /** Signed area determinant. / 방향을 포함한 넓이 행렬식. */
        private final double area;
        /** Axis-aligned bounds for the spatial index. / 공간 색인에 쓰는 축 방향 경계. */
        private final Rectangle2D bounds;
        /** Patch colours when this triangle stores parametric vertices. / 정점에 매개변수를 저장하는 경우 사용하는 패치 색. */
        private final PdfPatchMesh.Patch patch;

        /** Stores vertices and prepares the bounding rectangle. / 정점을 저장하고 경계 사각형을 준비한다.
         * @param a first vertex / 첫 정점
         * @param b second vertex / 둘째 정점
         * @param c third vertex / 셋째 정점
         * @param area signed nonzero determinant / 0이 아닌 부호 있는 행렬식
         * @param patch bilinear corner colours if applicable / 해당할 경우 쌍선형 보간할 모서리 색
         */
        Triangle(Vertex a, Vertex b, Vertex c, double area, PdfPatchMesh.Patch patch) {
            this.a = a;
            this.b = b;
            this.c = c;
            this.area = area;
            this.patch = patch;
            double left = Math.min(a.x, Math.min(b.x, c.x));
            double bottom = Math.min(a.y, Math.min(b.y, c.y));
            bounds = new Rectangle2D.Double(left, bottom,
                    Math.max(a.x, Math.max(b.x, c.x)) - left, Math.max(a.y, Math.max(b.y, c.y)) - bottom);
        }

        /** Interpolates a covered point in the original component space. / 점이 내부에 있으면 원래 성분 공간으로 보간한다.
         * @param x horizontal sample / 가로 샘플
         * @param y vertical sample / 세로 샘플
         * @param values result buffer / 결과 버퍼
         * @return true if the point is covered / 점을 덮으면 true
         */
        boolean interpolate(double x, double y, double[] values) {
            double dx = x - a.x;
            double dy = y - a.y;
            double wb = (dx * (c.y - a.y) - dy * (c.x - a.x)) / area;
            double wc = ((b.x - a.x) * dy - (b.y - a.y) * dx) / area;
            double wa = 1 - wb - wc;
            if (wa < -EDGE_EPSILON || wb < -EDGE_EPSILON || wc < -EDGE_EPSILON) {
                return false;
            }
            wa = Math.max(0, wa);
            wb = Math.max(0, wb);
            wc = Math.max(0, wc);
            double sum = wa + wb + wc;
            wa /= sum;
            wb /= sum;
            wc /= sum;
            if (patch != null) {
                double u = wa * a.values[0] + wb * b.values[0] + wc * c.values[0];
                double v = wa * a.values[1] + wb * b.values[1] + wc * c.values[1];
                patch.blend(u, v, values);
                return true;
            }
            // 먼저 반올림 오차를 정리한 비율로 모든 성분에 같은 가중치를 적용한다.
            for (int i = 0; i < values.length; i++) {
                values[i] = wa * a.values[i] + wb * b.values[i] + wc * c.values[i];
            }
            return true;
        }
    }
}
