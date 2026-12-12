package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJpxGeometry.Bounds;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks JPEG 2000 packet grid and code-block layout. / JPEG 2000 패킷 격자와 코드 블록 배치를 검사한다. */
public final class PdfJpxPacketGridTest {
    /** Creates the packet grid tests. / 패킷 격자 시험을 만든다. */
    public PdfJpxPacketGridTest() {
    }

    /** Checks nonzero origins, subsampling, empty bands, and code block clipping. / 0이 아닌 원점과 성분별 샘플 간격, 빈 서브밴드와 코드 블록 자르기를 확인한다.
     * @throws IOException if creating test parameters fails / 시험 매개변수를 만들지 못했을 때
     */
    public void testOffsetBandAndPrecinctCoordinates() throws IOException {
        PdfJpxGeometry geometry = geometry(new int[] { 17, 17, 3, 5, 32, 32, 1, 1 },
                new int[][] { { 7, 1, 1 }, { 7, 2, 3 }, { 7, 255, 255 } });
        PdfJpxPacketGrid grid = new PdfJpxPacketGrid(geometry, 0, options(3, 0x22, 0x22, 0x34));
        Check.equal(3, grid.resolutionCount, "LL and two finer resolutions");
        Check.equal(2, grid.components[1].bounds.left, "subsampled horizontal origin");
        Check.equal(2, grid.components[1].bounds.top, "subsampled vertical origin");
        Check.equal(9, grid.components[1].bounds.right, "subsampled right edge");
        Check.equal(6, grid.components[1].bounds.bottom, "subsampled lower edge");
        PdfJpxPacketGrid.Resolution ll = grid.components[0].resolutions[0];
        bounds(ll.bounds, 1, 2, 5, 5, "LL reduced domain");
        Check.equal(4, ll.precincts(), "first precinct can begin before LL tile origin");
        Check.equal(0, ll.bands[0].stepIndex, "LL is the first quantization step");
        bounds(ll.blocks(0, ll.bands[0]).block(0, 0), 1, 2, 4, 4, "first LL block");
        PdfJpxPacketGrid.Resolution full = grid.components[0].resolutions[2];
        Check.equal(2, full.columns, "two columns including the narrow rightmost precinct");
        Check.equal(3, full.rows, "three rows including the narrow bottom precinct");
        bounds(full.bands[0].bounds, 1, 3, 8, 9, "HL");
        bounds(full.bands[1].bounds, 2, 2, 9, 8, "LH");
        bounds(full.bands[2].bounds, 1, 2, 8, 8, "HH");
        Check.equal(6, full.bands[2].stepIndex, "last HH quantization index");
        PdfJpxPacketGrid.Blocks blocks = full.blocks(0, full.bands[0]);
        Check.equal(2, blocks.columns, "first HL packet has two code blocks across");
        bounds(blocks.block(0, 0), 1, 3, 4, 4, "first clipped HL block");
        bounds(blocks.block(1, 0), 4, 3, 8, 4, "second clipped HL block");
        Check.equal(0, full.blocks(1, full.bands[0]).columns, "rightmost precinct can lack this band");
        Check.equal(0, grid.components[2].resolutions[2].precincts(), "a subsampled empty tile component has no packets");
        verifyPartition(grid);
    }

    /** Rejects a dense precinct layout whose descriptors would exceed their allowed count. / 구성 개수가 허용 한도를 넘는 고밀도 프리싱트 배치를 거부한다.
     * @throws IOException if creation of valid setup fails / 유효한 시험 구성을 만들지 못했을 때
     */
    public void testGridCountLimit() throws IOException {
        PdfJpxGeometry frame = geometry(new int[] { 512, 512, 0, 0, 512, 512, 0, 0 }, new int[][] { { 7, 1, 1 } });
        try {
            new PdfJpxPacketGrid(frame, 0, options(1, 0));
            Check.fail("Accepted an excessive number of precincts and code blocks");
        } catch (PdfException error) {
            Check.equal(PdfException.Kind.LIMIT_EXCEEDED, error.getKind(), "packet grid resource limit");
            Check.contains(error.getMessage(), "precinct and code block count", "packet grid limit message");
        }
    }

    /** Checks every coefficient is reached once by precinct and code-block iteration. / 프리싱트와 코드 블록을 순서대로 순회할 때 모든 계수를 정확히 한 번 방문하는지 확인한다.
     * @param grid small packet grid to inspect / 검사할 작은 패킷 격자
     */
    private static void verifyPartition(PdfJpxPacketGrid grid) {
        int precincts = 0;
        // 전 성분에서 각 프리싱트가 고유 색인을 갖고 블록이 서브밴드를 정확히 덮는지 확인한다.
        for (PdfJpxPacketGrid.Component component : grid.components) {
            int samples = 0;
            // 해상도별 프리싱트 색인이 앞 해상도와 겹치지 않아야 한다.
            for (PdfJpxPacketGrid.Resolution resolution : component.resolutions) {
                Check.equal(precincts, resolution.firstPrecinct, "unique tile precinct base");
                precincts += resolution.precincts();
                // 각 서브밴드의 블록 전체를 확인한다.
                for (PdfJpxPacketGrid.Band band : resolution.bands) {
                    int area = 0;
                    boolean[] visited = new boolean[band.bounds.width() * band.bounds.height()];
                    // 같은 서브밴드에 속한 모든 프리싱트를 순회한다.
                    for (int p = 0; p < resolution.precincts(); p++) {
                        PdfJpxPacketGrid.Blocks blocks = resolution.blocks(p, band);
                        // 프리싱트의 블록을 행 우선 순서로 읽는다.
                        for (int y = 0; y < blocks.rows; y++) {
                            // 행의 코드 블록마다 계수 구역을 기록한다.
                            for (int x = 0; x < blocks.columns; x++) {
                                Bounds block = blocks.block(x, y);
                                visit(band.bounds, block, visited);
                                area += block.width() * block.height();
                            }
                        }
                    }
                    Check.equal(band.bounds.width() * band.bounds.height(), area, "band area equals its blocks");
                    samples += area;
                }
            }
            Check.equal(component.bounds.width() * component.bounds.height(), samples, "bands cover the full component");
        }
        Check.equal(precincts, grid.precinctCount, "sum of all per-resolution precinct counts");
    }

    /** Marks a block's coefficients and rejects overlaps. / 블록의 계수를 표시하고 중복을 거부한다.
     * @param band containing coefficient rectangle / 계수를 포함하는 서브밴드 사각형
     * @param block clipped block coefficients / 잘라낸 블록의 계수 영역
     * @param visited previous marks for this band / 이 서브밴드에서 앞서 표시한 계수
     */
    private static void visit(Bounds band, Bounds block, boolean[] visited) {
        // 코드 블록의 각 계수 행을 검사한다.
        for (int y = block.top; y < block.bottom; y++) {
            // 계수마다 처음 방문하는 위치인지 확인한다.
            for (int x = block.left; x < block.right; x++) {
                int index = (y - band.top) * band.width() + x - band.left;
                Check.isTrue(!visited[index], "coefficient visited once");
                visited[index] = true;
            }
        }
    }

    /** Creates an image geometry from a SIZ test segment. / SIZ 시험 세그먼트에서 이미지 영역을 만든다.
     * @param grid frame and tile fields / 프레임 및 타일 필드
     * @param components sample depths and periods / 샘플 깊이와 주기
     * @return validated image and tile geometry / 검증한 이미지와 타일 영역
     * @throws IOException on fixture creation or decoding failure / 시험 자료 생성 또는 해석 실패 시
     */
    private static PdfJpxGeometry geometry(int[] grid, int[][] components) throws IOException {
        PdfJpxContainer container = PdfJpxContainer.read(PdfJpxGeometryTest.sizStream(grid, components));
        return PdfJpxGeometry.read(container.codestream(), container);
    }

    /** Makes a coding style with explicitly sized precincts and four-sample code blocks. / 프리싱트 크기를 명시하고 코드 블록 크기가 네 샘플인 부호화 설정을 만든다.
     * @param components sample component count / 샘플 성분 수
     * @param precincts packed width and height exponents / 너비와 높이 지수의 압축 값
     * @return effective coding and quantization settings / 최종 부호화 및 양자화 설정
     * @throws PdfException if the fixture is invalid / 시험 자료가 잘못되었을 때
     */
    private static PdfJpxOptions.Effective options(int components, int... precincts) throws PdfException {
        PdfJpxOptions options = new PdfJpxOptions(components);
        byte[] cod = new byte[10 + precincts.length];
        cod[0] = 1;
        cod[3] = 1;
        cod[5] = (byte) (precincts.length - 1);
        cod[9] = 1;
        // 명시한 각 해상도의 프리싱트 지수와 가역 단계 표를 기록한다.
        for (int r = 0; r < precincts.length; r++) {
            cod[10 + r] = (byte) precincts[r];
        }
        byte[] qcd = new byte[2 + 3 * (precincts.length - 1)];
        qcd[0] = 0x40;
        options.read(0xFF52, new PdfJpxCursor(cod));
        options.read(0xFF5C, new PdfJpxCursor(qcd));
        return options.resolve(null);
    }

    /** Compares a decoded code-block or sub-band rectangle against explicit coordinates. / 해석한 코드 블록·서브밴드 사각형과 명시한 좌표를 비교한다.
     * @param actual decoded integer rectangle / 해석한 정수 사각형
     * @param left expected left edge / 기대 왼쪽 경계
     * @param top expected upper edge / 기대 위쪽 경계
     * @param right expected exclusive right edge / 기대 오른쪽 끝 다음 경계
     * @param bottom expected exclusive lower edge / 기대 아래쪽 끝 다음 경계
     * @param label rectangle name for diagnostics / 진단에서 표시할 사각형 이름
     */
    private static void bounds(Bounds actual, int left, int top, int right, int bottom, String label) {
        Check.equal(left, actual.left, label + " left");
        Check.equal(top, actual.top, label + " top");
        Check.equal(right, actual.right, label + " right");
        Check.equal(bottom, actual.bottom, label + " bottom");
    }
}
