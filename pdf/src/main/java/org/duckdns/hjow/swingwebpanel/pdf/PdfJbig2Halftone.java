package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Bitmap.Operation;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Page.Region;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;

/** Decodes T.88 halftone indices and places the selected patterns on a fixed-point grid. / T.88 하프톤 색인을 해석해 선택한 패턴을 고정소수 격자에 배치한다. */
final class PdfJbig2Halftone {
    /** Number of grid columns. / 격자 열 수. */
    private final int columns;
    /** Number of grid rows. / 격자 행 수. */
    private final int rows;
    /** Signed horizontal and vertical grid origin in 1/256 pixel units. / 1/256 화소 단위의 부호 있는 격자 가로·세로 원점. */
    private final int originX, originY;
    /** Unsigned horizontal and vertical increments of the primary grid vector. / 주 격자 벡터의 부호 없는 가로·세로 증가량. */
    private final int stepX, stepY;

    /** Reads signed origins and unsigned vectors for the pattern grid. / 패턴 격자의 부호 있는 원점과 부호 없는 벡터를 읽는다.
     * @param input cursor after the halftone flags / 하프톤 플래그 다음의 커서
     * @throws PdfException on invalid grid dimensions or truncated data / 격자 치수 오류 또는 잘린 데이터 시
     */
    private PdfJbig2Halftone(Cursor input) throws PdfException {
        columns = PdfJbig2Bitmap.dimension(input.read(4), input.position - 4);
        rows = PdfJbig2Bitmap.dimension(input.read(4), input.position - 4);
        originX = (int) input.read(4);
        originY = (int) input.read(4);
        stepX = (int) input.read(2);
        stepY = (int) input.read(2);
    }

    /** Reads and composes one halftone region against a previously decoded dictionary. / 먼저 해석한 사전으로 하프톤 영역 하나를 읽고 합성한다.
     * @param input cursor after the common region information / 공통 영역 정보 다음의 커서
     * @param region dimensions of the region to reconstruct / 복원할 영역의 치수
     * @param patterns referenced pattern dictionary / 참조한 패턴 사전
     * @param work shared bitmap work budget / 공유 비트맵 작업 한도
     * @return bitmap of the complete halftone region / 전체 하프톤 영역 비트맵
     * @throws IOException on malformed or excessive data or cancellation / 형식 오류·데이터 한도 초과 또는 작업 중단 시
     */
    static PdfJbig2Bitmap read(Cursor input, Region region, PdfJbig2Patterns patterns, PdfJbig2Work work) throws IOException {
        int offset = input.position;
        int flags = (int) input.read(1);
        boolean mmr = (flags & 1) != 0;
        int template = flags >>> 1 & 3;
        boolean useSkip = (flags & 8) != 0;
        if (mmr && (template != 0 || useSkip)) {
            throw PdfLexer.error("Invalid PDF JBIG2 MMR halftone flags", offset);
        }
        Operation operation = Operation.fromCode(flags >>> 4 & 7, offset);
        PdfJbig2Halftone grid = new PdfJbig2Halftone(input);
        work.reserve((long) region.width * region.height, region.offset);
        PdfJbig2Bitmap bitmap = new PdfJbig2Bitmap(region.width, region.height, (flags & 128) != 0);
        PdfJbig2Bitmap skip = null;
        // 영역에 완전히 닿지 않는 위치에 대해서만 산술 결정의 생략을 허용한다.
        if (useSkip) {
            work.reserve((grid.columns + 1L) * grid.rows, offset);
            skip = grid.skip(bitmap, patterns);
        }
        int[] indices = PdfJbig2Gray.read(input, grid.columns, grid.rows, patterns.count, mmr ? -1 : template, skip, work);
        grid.paint(bitmap, patterns, indices, operation, work, offset);
        return bitmap;
    }

    /** Computes the horizontal origin of a cell, rounding down to the pixel boundary. / 격자 칸의 가로 원점을 화소 경계까지 내림하여 계산한다.
     * @param row grid row / 격자 행
     * @param column grid column / 격자 열
     * @return signed pixel position / 부호 있는 화소 위치
     */
    private long x(int row, int column) {
        return (originX + (long) row * stepY + (long) column * stepX) >> 8;
    }

    /** Computes the vertical origin of a cell with the rotated secondary vector. / 회전한 보조 벡터로 격자 칸의 세로 원점을 계산한다.
     * @param row grid row / 격자 행
     * @param column grid column / 격자 열
     * @return signed pixel position / 부호 있는 화소 위치
     */
    private long y(int row, int column) {
        return (originY + (long) row * stepX - (long) column * stepY) >> 8;
    }

    /** Builds the mask of grid points outside the region after allowing for the pattern size. / 패턴 크기를 고려하여 영역 밖 격자 칸의 마스크를 만든다.
     * @param bitmap target region / 대상 영역
     * @param patterns dictionary providing the pattern size / 패턴 크기를 제공하는 사전
     * @return positioned skip mask / 위치를 적용한 생략 마스크
     * @throws IOException on bitmap limits or cancellation / 비트맵 한도 초과 또는 작업 중단 시
     */
    private PdfJbig2Bitmap skip(PdfJbig2Bitmap bitmap, PdfJbig2Patterns patterns) throws IOException {
        PdfJbig2Bitmap skip = new PdfJbig2Bitmap(columns, rows, false);
        // 격자 행과 열을 같은 순서로 훑어 비트 평면의 배치에 맞춘다.
        for (int row = 0; row < rows; row++) {
            PdfInput.checkInterrupted();
            // 영역 외부의 칸만 마스크에 표시한다.
            for (int column = 0; column < columns; column++) {
                long x = x(row, column);
                long y = y(row, column);
                if (x >= bitmap.width || x <= -patterns.width || y >= bitmap.height || y <= -patterns.height) {
                    skip.set(column, row, 1);
                }
            }
        }
        return skip;
    }

    /** Composes pattern instances in row-major grid order, charging work for visible samples. / 격자 행 우선으로 패턴을 합성하고 보이는 샘플의 작업량을 차감한다.
     * @param bitmap initialized region / 초기화한 영역
     * @param patterns dictionary of available patterns / 사용 가능한 패턴 사전
     * @param indices index of each grid point / 각 격자 칸의 패턴 색인
     * @param operation operator to use at overlaps / 겹치는 위치에 사용할 연산
     * @param work shared bitmap budget / 공유 비트맵 작업 한도
     * @param offset source address for diagnostics / 진단에 사용할 원본 주소
     * @throws IOException on excessive composition work or cancellation / 합성 작업 한도 초과 또는 작업 중단 시
     */
    private void paint(PdfJbig2Bitmap bitmap, PdfJbig2Patterns patterns, int[] indices, Operation operation,
            PdfJbig2Work work, int offset) throws IOException {
        // 겹친 패턴의 합성 순서는 부호화된 격자의 행 순서를 따른다.
        for (int row = 0; row < rows; row++) {
            PdfInput.checkInterrupted();
            // 격자 열을 늘려가며 실제 합성 영역이 있는 경우에만 그린다.
            for (int column = 0; column < columns; column++) {
                long x = x(row, column);
                long y = y(row, column);
                long width = Math.min(bitmap.width, x + patterns.width) - Math.max(0, x);
                long height = Math.min(bitmap.height, y + patterns.height) - Math.max(0, y);
                if (width > 0 && height > 0) {
                    work.reserve(width * height, offset);
                    patterns.paint(indices[row * columns + column], bitmap, x, y, operation);
                }
            }
        }
    }
}
