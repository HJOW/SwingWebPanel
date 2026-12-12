package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks JPEG 2000 SIZ reference and component coordinates. / JPEG 2000 SIZ 기준 격자와 성분 좌표를 확인한다. */
public final class PdfJpxGeometryTest {
    /** Nonzero image and tile origins used for coordinate tests. / 좌표 시험에서 사용하는 0이 아닌 이미지·타일 원점. */
    private static final int[] GRID = { 25, 25, 3, 5, 8, 6, 1, 1 };
    /** Unsigned full resolution, signed subsampled, and unsigned subsampled components. / 부호 없는 전체 해상도, 부호 있는 낮은 해상도 및 부호 없는 낮은 해상도 성분. */
    private static final int[][] COMPONENTS = { { 7, 1, 1 }, { 0x8B, 2, 3 }, { 9, 4, 1 } };

    /** Creates the JPEG 2000 geometry tests. / JPEG 2000 영역 시험을 만든다. */
    public PdfJpxGeometryTest() {
    }

    /** Checks nonzero origins and clipping tiles to the image rectangle. / 0이 아닌 원점과 이미지 사각형에 맞춘 타일 자르기를 확인한다.
     * @throws IOException when reading fixture data fails / 시험 데이터를 읽지 못했을 때
     */
    public void testTileAndSubsampledComponentCoordinates() throws IOException {
        PdfJpxContainer container = PdfJpxContainer.read(sizStream(GRID, COMPONENTS));
        PdfJpxCursor input = container.codestream();
        PdfJpxGeometry geometry = PdfJpxGeometry.read(input, container);
        bounds(geometry.image, 3, 5, 25, 25, "reference image boundaries");
        Check.equal(3, geometry.across, "tile columns account for reference origin");
        Check.equal(4, geometry.down, "tile rows account for reference origin");
        bounds(geometry.tile(0), 3, 5, 9, 7, "first tile clipped by the image origin");
        bounds(geometry.tile(11), 17, 19, 25, 25, "last tile boundaries");
        PdfJpxGeometry.Component signed = geometry.components[1];
        Check.isTrue(signed.signed, "second component preserves signed sample flag");
        Check.equal(12, signed.precision, "component precision comes from lower seven bits plus one");
        bounds(signed.bounds(geometry.image), 2, 2, 13, 9, "component grid uses ceiling division at both ends");
        bounds(signed.bounds(geometry.tile(0)), 2, 2, 5, 3, "first tile's sample grid matches image grid origin");
        Check.equal(0xFFD9, input.peek16(), "decoder leaves subsequent marker untouched");
    }

    /** Checks consistency between container and codestream dimensions and depths. / 컨테이너와 코드스트림의 치수와 비트 깊이가 일치하는지 확인한다.
     * @throws IOException when fixture construction or reading fails / 시험 문서 생성 또는 읽기 실패 시
     */
    public void testContainerAgreement() throws IOException {
        byte[] data = sizStream(GRID, COMPONENTS);
        byte[] depths = { 7, (byte) 0x8B, 9 };
        PdfJpxGeometry valid = read(enclosed(22, 20, depths, data));
        Check.equal(22, valid.image.width(), "both declarations describe the same image");
        reject(enclosed(21, 20, depths, data), PdfException.Kind.INVALID_FORMAT, "disagrees with its image header");
        depths[1] = 11;
        reject(enclosed(22, 20, depths, data), PdfException.Kind.INVALID_FORMAT, "component depth disagrees");
    }

    /** Rejects invalid grid origin, component spacing and allocations beyond the budget. / 잘못된 격자 원점·성분 간격과 예산을 넘는 할당을 거부한다.
     * @throws IOException on unexpected fixture errors / 예상 밖 시험 자료 오류 시
     */
    public void testInvalidAndOversizedGrids() throws IOException {
        int[] badOrigin = GRID.clone();
        badOrigin[6] = 4;
        reject(sizStream(badOrigin, COMPONENTS), PdfException.Kind.INVALID_FORMAT, "SIZ geometry");
        reject(sizStream(GRID, new int[][] { { 7, 1, 0 } }), PdfException.Kind.INVALID_FORMAT, "SIZ component");
        reject(sizStream(new int[] { 16000, 16000, 0, 0, 16000, 16000, 0, 0 }, COMPONENTS),
                PdfException.Kind.LIMIT_EXCEEDED, "SIZ image exceeds");
        reject(sizStream(new int[] { 256, 256, 0, 0, 1, 1, 0, 0 }, COMPONENTS),
                PdfException.Kind.LIMIT_EXCEEDED, "tile grid exceeds");
        byte[] truncated = { (byte) 255, 0x4F, (byte) 255, 0x51, 0, 40, 0, 0 };
        reject(truncated, PdfException.Kind.INVALID_FORMAT, "Truncated PDF JPEG 2000 data");
    }

    /** Builds a raw codestream limited to layout metadata for these tests. / 이 시험에 쓰도록 배치 메타데이터만 가진 원시 코드스트림을 만든다.
     * @param grid Xsiz, Ysiz, XOsiz, YOsiz and the tile grid size and origin / Xsiz·Ysiz·XOsiz·YOsiz·타일 격자 크기와 원점
     * @param components component depth and sampling declarations / 성분 비트 깊이와 샘플링 선언
     * @return metadata-only codestream / 메타데이터만 포함한 코드스트림
     * @throws IOException if creating the test data fails / 시험 데이터를 만들지 못했을 때
     */
    static byte[] sizStream(int[] grid, int[][] components) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(buffer);
        out.writeShort(0xFF4F);
        out.writeShort(0xFF51);
        out.writeShort(38 + 3 * components.length);
        out.writeShort(0);
        // 여덟 격자 필드를 사양 순서로 기록한다.
        for (int value : grid) {
            out.writeInt(value);
        }
        out.writeShort(components.length);
        // 각 성분의 깊이·가로·세로 간격을 한 바이트씩 기록한다.
        for (int[] component : components) {
            out.writeByte(component[0]);
            out.writeByte(component[1]);
            out.writeByte(component[2]);
        }
        out.writeShort(0xFFD9);
        return buffer.toByteArray();
    }

    /** Wraps geometry in a bounded JP2 container. / 영역 데이터를 구간을 제한한 JP2 컨테이너로 감싼다.
     * @param width container width / 컨테이너 너비
     * @param height container height / 컨테이너 높이
     * @param depths per-component depth declarations / 성분별 깊이 선언
     * @param data raw codestream bytes / 원시 코드스트림 바이트
     * @return complete JP2 fixture / 완성한 JP2 시험 문서
     * @throws IOException if creating the fixture fails / 시험 문서를 만들지 못했을 때
     */
    private static byte[] enclosed(int width, int height, byte[] depths, byte[] data) throws IOException {
        return PdfJpxContainerTest.container("jp2 ", "jp2 ", PdfJpxContainerTest.header(width, height, depths.length, 255, depths),
                PdfJpxContainerTest.box("jp2c", data, 0), new byte[0]);
    }

    /** Reads only reference-grid geometry from an encoded source. / 인코딩 원본에서 기준 격자 영역만 읽는다.
     * @param data encoded source bytes / 인코딩 원본 바이트
     * @return decoded geometry / 디코딩 영역
     * @throws IOException when parsing fails / 해석에 실패했을 때
     */
    private static PdfJpxGeometry read(byte[] data) throws IOException {
        PdfJpxContainer container = PdfJpxContainer.read(data);
        return PdfJpxGeometry.read(container.codestream(), container);
    }

    /** Checks the reported failure for a malformed SIZ. / 잘못된 SIZ에서 보고한 오류를 확인한다.
     * @param data sample bytes / 표본 바이트
     * @param kind expected failure category / 기대 오류 분류
     * @param message expected diagnostic fragment / 기대 진단 일부
     * @throws IOException on unexpected I/O failures / 예상 밖 입출력 실패 시
     */
    private static void reject(byte[] data, PdfException.Kind kind, String message) throws IOException {
        try {
            read(data);
            Check.fail("Accepted invalid JPEG 2000 SIZ");
        } catch (PdfException error) {
            Check.equal(kind, error.getKind(), "SIZ error category");
            Check.contains(error.getMessage(), message, "SIZ diagnostic");
        }
    }

    /** Compares all four exclusive-edge coordinates. / 끝 경계를 제외하는 좌표 네 개를 모두 대조한다.
     * @param actual returned rectangle / 반환된 사각형
     * @param left expected first x / 기대 첫 x
     * @param top expected first y / 기대 첫 y
     * @param right expected exclusive x / 기대 끝 다음 x
     * @param bottom expected exclusive y / 기대 끝 다음 y
     * @param reason diagnostic explanation / 진단 설명
     */
    private static void bounds(PdfJpxGeometry.Bounds actual, int left, int top, int right, int bottom, String reason) {
        Check.equal(left, actual.left, reason + " left");
        Check.equal(top, actual.top, reason + " top");
        Check.equal(right, actual.right, reason + " right");
        Check.equal(bottom, actual.bottom, reason + " bottom");
    }
}
