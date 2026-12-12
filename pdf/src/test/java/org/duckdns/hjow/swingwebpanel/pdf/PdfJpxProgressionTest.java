package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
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

    /** Checks overlapping progression volumes and the part at which new packets become available. / 겹치는 진행 볼륨과 패킷이 사용 가능해지는 타일 부분을 검사한다.
     * @throws IOException if creating or reading the test codestream fails / 시험 코드스트림을 만들거나 읽지 못했을 때
     */
    public void testProgressionChangesFollowPartBoundaries() throws IOException {
        byte[] main = poc(0, 0, 0, 2, 2, 2, 4);
        byte[] first = poc(0, 0, 0, 1, 1, 2, 1);
        byte[] later = poc(0, 0, 0, 2, 2, 2, 3);
        PdfJpxProgression progression = progression(main, first, later);
        verify(progression, new int[] { 0, 10, 1000, 1, 100, 101, 1001, 1100, 1101, 11, 110, 111 });
        Check.equal(3, progression.available(0), "part one can only use the first volume");
        Check.equal(12, progression.available(1), "part two completes overlapping volumes");
        PdfJpxProgression inherited = progression(main, new byte[0]);
        verify(inherited, ORDERS[4]);
        Check.equal(12, inherited.available(0), "main header order is available at the first part");
    }

    /** Rejects malformed or misplaced progression changes without silently using COD. / 잘못된 내용이나 배치의 진행 변경을 COD로 대체하지 않고 거부한다.
     * @throws IOException on unexpected fixture construction or reading errors / 시험 자료 생성·읽기 중 예상 밖 오류 시
     */
    public void testMalformedProgressionMarkers() throws IOException {
        byte[] empty = new byte[0];
        byte[] valid = poc(0, 0, 0, 2, 2, 2, 0);
        ByteArrayOutputStream duplicate = new ByteArrayOutputStream();
        duplicate.write(valid);
        duplicate.write(valid);
        reject("Duplicate PDF JPEG 2000 POC", duplicate.toByteArray(), empty);
        reject("tile POC must begin in its first part", empty, empty, valid);
        reject("POC length", poc(0, 0, 0, 1), empty);
        reject("POC range", poc(1, 0, 0, 1, 1, 2, 0), empty);
        reject("POC range", poc(0, 0, 0, 1, 1, 3, 0), empty);
        reject("POC range", empty, poc(0, 1, 0, 1, 1, 1, 0));
    }

    /** Checks an order against the complete sequence of expected tuples. / 전체 기대 좌표와 진행 순서를 비교한다.
     * @param progression ordered packet locations / 진행 순서대로 저장한 패킷 위치
     * @param expected expected packet tuples / 기대 패킷 좌표
     */
    private static void verify(PdfJpxProgression progression, int[] expected) {
        Check.equal(expected.length, progression.size(), "packet count has no duplicates");
        // 모든 패킷 좌표를 네 자리 숫자로 표현해 순서와 중복 여부를 비교한다.
        for (int i = 0; i < expected.length; i++) {
            PdfJpxProgression.Precinct p = progression.precinct(i);
            int actual = p.component * 1000 + p.level * 100 + p.index * 10 + progression.layer(i);
            Check.equal(expected[i], actual, "progression change tuple " + i);
        }
    }

    /** Checks the diagnostics for an invalid POC layout. / 잘못된 POC 배치의 진단을 검사한다.
     * @param message expected diagnostic fragment / 기대 진단 일부
     * @param main supplemental main header bytes / 주 머리부의 추가 바이트
     * @param parts supplemental bytes for each tile-part header / 타일 부분 머리부별 추가 바이트
     * @throws IOException on unexpected fixture errors / 시험 자료에서 예상 밖 오류 시
     */
    private static void reject(String message, byte[] main, byte[]... parts) throws IOException {
        try {
            progression(main, parts);
            Check.fail("Accepted invalid progression change");
        } catch (PdfException error) {
            Check.contains(error.getMessage(), message, "JPEG 2000 POC diagnostic");
        }
    }

    /** Wraps the test progression rows with a POC marker and length. / 시험 진행 행을 POC 마커와 길이로 감싼다.
     * @param fields progression fields as unsigned bytes / 부호 없는 바이트로 표현한 진행 필드
     * @return complete POC segment / 완성한 POC 세그먼트
     * @throws IOException if writing the test bytes fails / 시험 바이트를 쓰지 못했을 때
     */
    private static byte[] poc(int... fields) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeShort(0xFF5F);
        out.writeShort(fields.length + 2);
        // 지정한 필드를 하나씩 바이트로 기록한다.
        for (int value : fields) {
            out.writeByte(value);
        }
        return bytes.toByteArray();
    }

    /** Builds a tile progression with optional POC segments in different headers. / 서로 다른 머리부에 선택 POC를 두고 타일 진행 순서를 만든다.
     * @param main supplemental main header bytes / 주 머리부의 추가 바이트
     * @param parts supplemental bytes for each tile-part header / 타일 부분 머리부별 추가 바이트
     * @return validated progression / 검증한 진행
     * @throws IOException on test data construction or read failures / 시험 자료 생성 또는 읽기 실패 시
     */
    private static PdfJpxProgression progression(byte[] main, byte[]... parts) throws IOException {
        byte[] siz = PdfJpxGeometryTest.sizStream(new int[] { 3, 1, 0, 0, 3, 1, 0, 0 },
                new int[][] { { 7, 1, 1 }, { 7, 2, 1 } });
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.write(siz, 0, siz.length - 2);
        out.write(new byte[] { (byte) 255, 0x52, 0, 14, 1, 0, 0, 2, 0, 1, 0, 0, 0, 1, 0, 0x11 });
        out.write(new byte[] { (byte) 255, 0x5C, 0, 7, 0x40, 0x30, 0x30, 0x30, 0x30 });
        out.write(main);
        // 각 타일 부분의 선택 진행 마커를 해당 머리부에 넣는다.
        for (int i = 0; i < parts.length; i++) {
            out.write(PdfJpxCodestreamTest.part(0, i, parts.length, -1, parts[i], true, new byte[0]));
        }
        out.writeShort(0xFFD9);
        PdfJpxCodestream stream = PdfJpxCodestream.read(PdfJpxContainer.read(bytes.toByteArray()));
        PdfJpxCodestream.Tile tile = stream.tiles[0];
        return new PdfJpxProgression(new PdfJpxPacketGrid(stream.geometry, 0, tile.options), tile, stream.mainSegments);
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
