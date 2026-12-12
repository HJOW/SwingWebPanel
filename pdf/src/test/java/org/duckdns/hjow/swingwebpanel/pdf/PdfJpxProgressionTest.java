package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks the five JPEG 2000 packet progressions. / JPEG 2000 패킷의 다섯 진행 순서를 검사한다. */
public final class PdfJpxProgressionTest {
    /** Expected tuples encoded as component, resolution, precinct and layer digits. / 성분·해상도·프리싱트·계층 숫자로 압축한 기대 좌표. */
    private static final int[][] ORDERS = {
        { 0, 10, 1000, 100, 110, 1100, 1, 11, 1001, 101, 111, 1101 },
        { 0, 10, 1000, 1, 11, 1001, 100, 110, 1100, 101, 111, 1101 },
        { 0, 1, 1000, 1001, 10, 11, 100, 101, 1100, 1101, 110, 111 },
        { 0, 1, 100, 101, 1000, 1001, 1100, 1101, 10, 11, 110, 111 },
        { 0, 1, 100, 101, 10, 11, 110, 111, 1000, 1001, 1100, 1101 }
    };

    /** Creates the packet progression tests. / 패킷 진행 시험을 만든다. */
    public PdfJpxProgressionTest() {
    }

    /** Compares the complete tuple order for two components, resolutions, and layers. / 두 성분·해상도·계층의 좌표 순서 전체를 대조한다.
     * @throws IOException on fixture construction or read failures / 시험 자료를 만들거나 읽지 못했을 때
     */
    public void testFiveProgressionOrders() throws IOException {
        int[] extent = { 3, 1, 0, 0, 3, 1, 0, 0 };
        int[][] components = { { 7, 1, 1 }, { 7, 2, 1 } };
        // 작은 공통 격자 위에 다섯 진행 순서의 좌표를 모두 비교한다.
        for (int style = 0; style < ORDERS.length; style++) {
            PdfJpxProgression result = progression(extent, components, style);
            Check.equal(ORDERS[style].length, result.size(), "number of packets for progression " + style);
            // 같은 좌표 표현으로 바꿔 기대 순서와 한 패킷씩 비교한다.
            for (int i = 0; i < result.size(); i++) {
                PdfJpxProgression.Precinct precinct = result.precinct(i);
                int tuple = precinct.component * 1000 + precinct.level * 100 + precinct.index * 10 + result.layer(i);
                Check.equal(ORDERS[style][i], tuple, "tuple " + i + " in progression " + style);
            }
        }
    }

    /** Checks clipped precinct origins and position ordering across components with different periods. / 프리싱트 원점 자르기와 샘플 주기가 다른 성분 간 위치 순서를 검사한다.
     * @throws IOException on fixture construction or read failures / 시험 자료를 만들거나 읽지 못했을 때
     */
    public void testPositionProgressionUsesReferenceCoordinates() throws IOException {
        int[] extent = { 12, 7, 5, 3, 16, 16, 1, 1 };
        int[][] components = { { 7, 1, 1 }, { 7, 2, 2 } };
        PdfJpxProgression result = progression(extent, components, 3);
        PdfJpxProgression.Precinct first = result.precinct(0);
        Check.equal(5, first.x, "first horizontal packet position is clipped at tile origin");
        Check.equal(3, first.y, "first vertical packet position is clipped at tile origin");
        PdfJpxProgression.Precinct last = result.precinct(result.size() - 1);
        Check.equal(10, last.x, "last horizontal precinct starts at regular grid position");
        Check.equal(6, last.y, "last vertical precinct starts at regular grid position");
        // PCRL은 서로 다른 성분의 실제 첫 위치를 행 우선으로 비교한다.
        for (int i = 1; i < result.size(); i++) {
            PdfJpxProgression.Precinct before = result.precinct(i - 1);
            PdfJpxProgression.Precinct current = result.precinct(i);
            Check.isTrue(before.y < current.y || (before.y == current.y && before.x <= current.x),
                    "reference position is nondecreasing");
        }
    }

    /** Enforces the sampling rules of the different spatial progression orders. / 공간 진행 순서에 따라 샘플 간격 규칙을 적용한다.
     * @throws IOException on fixture construction or unexpected read failures / 시험 자료 생성 또는 예상 밖 읽기 실패 시
     */
    public void testSpatialSamplingPeriodRules() throws IOException {
        int[] extent = { 12, 7, 5, 3, 16, 16, 1, 1 };
        int[][] components = { { 7, 1, 1 }, { 7, 3, 2 } };
        Check.isTrue(progression(extent, components, 4).size() > 0, "CPRL walks each component independently");
        try {
            progression(extent, components, 3);
            Check.fail("Accepted incompatible sample period in PCRL");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), "Invalid sampling", "spatial progression sampling diagnostic");
        }
    }

    /** Builds one tiled packet order from a synthetic SIZ and COD. / 시험 SIZ·COD에서 타일 패킷 순서를 만든다.
     * @param extent image and tile reference grid / 이미지와 타일의 기준 격자
     * @param components component descriptions from SIZ / SIZ 성분 설명
     * @param order progression order / 진행 순서
     * @return sorted packet locations / 진행 순서로 정렬한 패킷 위치
     * @throws IOException if constructing or reading the fixture fails / 시험 자료를 만들거나 읽지 못했을 때
     */
    private static PdfJpxProgression progression(int[] extent, int[][] components, int order) throws IOException {
        PdfJpxContainer container = PdfJpxContainer.read(PdfJpxGeometryTest.sizStream(extent, components));
        PdfJpxGeometry geometry = PdfJpxGeometry.read(container.codestream(), container);
        PdfJpxOptions options = new PdfJpxOptions(components.length);
        options.read(0xFF52, new PdfJpxCursor(new byte[] { 1, (byte) order, 0, 2, 0, 1, 0, 0, 0, 1, 0, 0x11 }));
        options.read(0xFF5C, new PdfJpxCursor(new byte[] { 0x40, 0x30, 0x30, 0x30, 0x30 }));
        PdfJpxOptions.Effective resolved = options.resolve(null);
        return new PdfJpxProgression(new PdfJpxPacketGrid(geometry, 0, resolved), resolved.coding);
    }
}
