package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks Coons and tensor-product patch shadings through the page renderer. / 쪽 렌더러를 통해 Coons·tensor-product 패치 음영을 확인한다. */
public final class PdfPatchMeshTest {
    /** Mesh fields shared by the two patch fixtures. / 두 패치 시험 문서의 공용 메시 항목. */
    private static final String COMMON = " /BitsPerCoordinate 8 /BitsPerComponent 8 /BitsPerFlag 2";
    /** Coons shader with one gray component. / 회색 성분 하나를 쓰는 Coons 음영. */
    private static final String COONS = "/ShadingType 6 /ColorSpace /DeviceGray" + COMMON + " /Decode [.5 255.5 .5 255.5 0 1]";
    /** Tensor-product shader with a scalar colour function. / 단일 색 함수를 쓰는 tensor-product 음영. */
    private static final String TENSOR = "/ShadingType 7 /ColorSpace /DeviceGray" + COMMON
            + " /Decode [.5 255.5 .5 255.5 0 1] /Function 6 0 R";
    /** Coons shader with three independently varying components. / 독립적인 성분 세 개를 쓰는 Coons 음영. */
    private static final String COONS_RGB = "/ShadingType 6 /ColorSpace /DeviceRGB" + COMMON
            + " /Decode [.5 255.5 .5 255.5 0 1 0 1 0 1]";
    /** Rectangular patch with the stream order of the four internal control points. / 내부 제어점 네 개를 스트림 순서로 둔 직사각형 패치. */
    private static final int[][] RECTANGLE = { { 2, 2 }, { 2, 10 }, { 2, 18 }, { 2, 26 }, { 10, 26 }, { 18, 26 }, { 26, 26 },
            { 26, 18 }, { 26, 10 }, { 26, 2 }, { 18, 2 }, { 10, 2 }, { 10, 10 }, { 10, 18 }, { 18, 18 }, { 18, 10 } };

    /** Creates the patch mesh tests. / 패치 메시 시험을 만든다. */
    public PdfPatchMeshTest() {
    }

    /** Checks bilinear colour in a flat patch and the curved boundary of a Coons patch. / 평평한 패치의 쌍선형 색과 Coons 패치의 곡선 경계를 확인한다.
     * @throws IOException when rendering fails / 그리기에 실패했을 때
     */
    public void testCoonsBilinearColorsAndCurvedBoundary() throws IOException {
        BufferedImage flat = PdfMeshTest.render(fixture("flat"), 1);
        PdfMeshTest.pixel(flat, 14, 14, new Color(64, 64, 64), "centre uses all four corners");
        PdfMeshTest.pixel(flat, 8, 20, new Color(48, 48, 48), "asymmetric bilinear colour");
        PdfMeshTest.pixel(flat, 14, 29, Color.WHITE, "outside a flat patch");
        BufferedImage curved = PdfMeshTest.render(fixture("curved"), 1);
        PdfMeshTest.pixel(curved, 14, 34, Color.BLACK, "cubic top edge rises above its two corners");
        PdfMeshTest.pixel(curved, 14, 36, Color.WHITE, "point above the cubic extremum stays clear");
        PdfMeshTest.pixel(curved, 3, 32, Color.WHITE, "the edge returns to the left endpoint");
        BufferedImage zoomed = PdfMeshTest.render(fixture("curved"), 8);
        PdfMeshTest.pixel(zoomed, 115, 278, Color.BLACK, "enlarged cubic boundary includes a point close to the apex");
        PdfMeshTest.pixel(zoomed, 115, 285, Color.WHITE, "enlarged cubic boundary leaves its exterior clear");
    }

    /** Checks all three continuation flags and colour continuity across the shared edges. / 이어지는 세 플래그와 공유 변의 색 연속성을 확인한다.
     * @throws IOException when rendering fails / 그리기에 실패했을 때
     */
    public void testCoonsContinuationFlagsAndSharedColors() throws IOException {
        BufferedImage connected = PdfMeshTest.render(fixture("edges"), 1);
        // 공유 변의 양옆과 같은 위치를 포함해 연결된 네 패치의 내부를 모두 확인한다.
        for (int y = 5; y < 28; y++) {
            // 좌표에 비례하는 색이 매 위치에서 이어진다.
            for (int x = 3; x < 26; x++) {
                PdfMeshTest.pixel(connected, x, y, new Color((x - 2) * 10, (y - 4) * 10, 0), "connected patch pixel " + x + ", " + y);
            }
        }
        PdfMeshTest.pixel(connected, 27, 17, Color.WHITE, "connected patches only cover their own geometry");
    }

    /** Checks the position of an asymmetric internal tensor control point and its nonlinear colour. / 비대칭 텐서 내부 제어점의 위치와 비선형 색을 확인한다.
     * @throws IOException if the PDF cannot be rendered / PDF를 그릴 수 없을 때
     */
    public void testTensorControlOrderingAndParametricColor() throws IOException {
        BufferedImage image = PdfMeshTest.render(fixture("tensor"), 1);
        approximate(image, 14, 8, tensorGray(.25), "lower parameter line lies farther from the moved point");
        approximate(image, 14, 20, tensorGray(.75), "upper parameter line follows the moved interior point");
        PdfMeshTest.pixel(image, 14, 28, Color.WHITE, "interior control leaves the straight boundary intact");
    }

    /** Rejects missing first patches and incomplete continuation data. / 첫 패치가 없거나 이어지는 데이터가 불완전한 경우를 거부한다.
     * @throws IOException on unexpected I/O errors / 예상 밖 입출력 오류 시
     */
    public void testInvalidPatchRecords() throws IOException {
        PdfMeshTest.Packed bits = new PdfMeshTest.Packed();
        patch(bits, 0, RECTANGLE, new int[][] { { 0 }, { 0 }, { 255 }, { 0 } }, 16);
        byte[] tensor = bits.bytes();
        reject(TENSOR, Arrays.copyOf(tensor, tensor.length - 1), "Truncated PDF packed bit field");
        tensor[0] |= 0x40;
        reject(TENSOR, tensor, "initial edge flag");
        reject(COONS, new byte[0], "Empty PDF patch mesh");
        byte[] linked = edges();
        reject(COONS_RGB, Arrays.copyOf(linked, linked.length - 2), "Truncated PDF packed bit field");
    }

    /** Independently inverts the tensor test surface at x=14.5 using the known moved point. / 이동한 제어점이 알려진 텐서 시험 곡면에서 x=14.5의 역함수를 독립적으로 구한다.
     * @param v vertical parameter, unchanged by this test deformation / 이 시험 변형에서 바뀌지 않는 세로 매개변수
     * @return expected squared gray value as a display byte / 제곱한 기대 회색 표시 바이트
     */
    private static int tensorGray(double v) {
        double low = 0;
        double high = 1;
        // 실제 점 위치를 이분법으로 역산해 삼각형 보간 구현과 독립된 기대값을 구한다.
        for (int i = 0; i < 40; i++) {
            double u = (low + high) / 2;
            double x = 2.5 + 24 * u + 16 * (3 * u * (1 - u) * (1 - u)) * (3 * v * v * (1 - v));
            if (x < 14.5) {
                low = u;
            } else {
                high = u;
            }
        }
        return (int) Math.round(low * low * 255);
    }

    /** Allows one channel of precision for curved-surface position approximation. / 곡면 위치의 근사 오차로 색 성분 한 단계를 허용한다.
     * @param image rendered page / 그린 쪽
     * @param x horizontal coordinate / 가로 좌표
     * @param y vertical coordinate / 세로 좌표
     * @param expected expected gray value / 기대 회색 값
     * @param detail assertion description / 확인 항목 설명
     */
    private static void approximate(BufferedImage image, int x, int y, int expected, String detail) {
        int actual = image.getRGB(x, image.getHeight() - y - 1) & 255;
        Check.isTrue(Math.abs(actual - expected) <= 1, detail + " expected " + expected + " actual " + actual);
    }

    /** Expects a format error when the patch stream is malformed. / 패치 스트림이 잘못되면 형식 오류를 기대한다.
     * @param dictionary shading dictionary fields / 음영 사전 항목
     * @param data stream bytes / 스트림 바이트
     * @param diagnostic expected diagnostic fragment / 기대 진단 일부
     * @throws IOException on unexpected I/O errors / 예상 밖 입출력 오류 시
     */
    private static void reject(String dictionary, byte[] data, String diagnostic) throws IOException {
        try {
            PdfMeshTest.render(PdfMeshTest.document(dictionary, data, "/M sh"), 1);
            Check.fail("Accepted malformed PDF patch");
        } catch (PdfException error) {
            Check.equal(PdfException.Kind.INVALID_FORMAT, error.getKind(), "patch error category");
            Check.contains(error.getMessage(), diagnostic, "patch error diagnostic");
        }
    }

    /** Constructs a sample PDF for unit tests and independent reference rendering. / 단위 시험과 독립 참조 렌더링에 사용할 시험 PDF를 만든다.
     * @param name selected geometry or connection fixture / 선택한 영역 또는 연결 시험 문서
     * @return complete PDF / 완성한 PDF
     * @throws IOException when constructing the fixture fails / 시험 문서를 만들지 못했을 때
     */
    static byte[] fixture(String name) throws IOException {
        if ("edges".equals(name)) {
            return PdfMeshTest.document(COONS_RGB, edges(), "/M sh");
        }
        PdfMeshTest.Packed bits = new PdfMeshTest.Packed();
        int[][] points = RECTANGLE.clone();
        if ("tensor".equals(name)) {
            points[13] = new int[] { 26, 18 };
            patch(bits, 0, points, new int[][] { { 0 }, { 0 }, { 255 }, { 255 } }, 16);
            return PdfMeshTest.document(TENSOR, bits.bytes(), "/M sh");
        }
        int[][] colors = { { 0 }, { 0 }, { 255 }, { 0 } };
        if ("curved".equals(name)) {
            points[4] = new int[] { 10, 38 };
            points[5] = new int[] { 18, 38 };
            colors[2] = new int[] { 0 };
        }
        patch(bits, 0, points, colors, 12);
        return PdfMeshTest.document(COONS, bits.bytes(), "/M sh");
    }

    /** Encodes the four oriented patches with continuation flags 2, 3 and 1. / 이어지는 플래그 2, 3, 1을 써서 방향이 있는 네 패치를 인코딩한다.
     * @return packed colour patches / 압축한 색 패치
     */
    private static byte[] edges() {
        int[][][] corners = { { { 2, 4 }, { 2, 16 }, { 14, 16 }, { 14, 4 } }, { { 14, 16 }, { 14, 4 }, { 26, 4 }, { 26, 16 } },
                { { 26, 16 }, { 14, 16 }, { 14, 28 }, { 26, 28 } }, { { 14, 16 }, { 14, 28 }, { 2, 28 }, { 2, 16 } } };
        int[] flags = { 0, 2, 3, 1 };
        PdfMeshTest.Packed bits = new PdfMeshTest.Packed();
        // 네 사각형의 모서리 좌표와 사이의 등간격 제어점을 원본 순서로 쓴다.
        for (int i = 0; i < corners.length; i++) {
            int[][] points = new int[12][2];
            int[][] colors = new int[4][3];
            // 각 모서리 색은 문서 좌표의 선형 함수로 정한다.
            for (int j = 0; j < 4; j++) {
                int[] start = corners[i][j];
                int[] end = corners[i][(j + 1) % 4];
                colors[j][0] = (start[0] - 2) * 10;
                colors[j][1] = (start[1] - 4) * 10;
                // 첫 위치와 1/3, 2/3의 제어 위치를 기록한다.
                for (int k = 0; k < 3; k++) {
                    points[3 * j + k][0] = ((3 - k) * start[0] + k * end[0]) / 3;
                    points[3 * j + k][1] = ((3 - k) * start[1] + k * end[1]) / 3;
                }
            }
            patch(bits, flags[i], points, colors, 12);
        }
        return bits.bytes();
    }

    /** Writes one independent or continued patch and its ignored padding. / 독립 또는 이어지는 패치 하나와 무시할 패딩을 쓴다.
     * @param bits packed data writer / 압축 데이터 기록기
     * @param edge edge flag / 변 플래그
     * @param points all geometric control coordinates / 모든 기하 제어 좌표
     * @param colors all corner components / 모든 모서리 성분
     * @param count number of points in the chosen patch type / 선택한 패치 유형의 점 수
     */
    private static void patch(PdfMeshTest.Packed bits, int edge, int[][] points, int[][] colors, int count) {
        bits.write(edge, 2);
        // 이어지는 변에 해당하는 처음 네 점은 중복 기록하지 않는다.
        for (int i = edge == 0 ? 0 : 4; i < count; i++) {
            bits.write(points[i][0], 8);
            bits.write(points[i][1], 8);
        }
        // 이어지는 변의 두 모서리 색은 이전 패치의 값을 사용한다.
        for (int i = edge == 0 ? 0 : 2; i < colors.length; i++) {
            // 색 공간 순서로 성분을 기록한다.
            for (int value : colors[i]) {
                bits.write(value, 8);
            }
        }
        bits.align();
    }
}
