package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Bitmap.Operation;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;

/** Decodes and exposes equal-size patterns in a T.88 halftone pattern dictionary. / T.88 하프톤 사전에 저장된 같은 크기의 패턴을 해석하고 제공한다. */
final class PdfJbig2Patterns {
    /** Common pattern width in pixels. / 패턴의 공통 화소 너비. */
    final int width;
    /** Common pattern height in pixels. / 패턴의 공통 화소 높이. */
    final int height;
    /** Number of patterns in gray level order. / 회색 단계 순서의 패턴 개수. */
    final int count;
    /** Patterns stored side by side, starting at gray level zero. / 회색 단계 0부터 나란히 저장한 패턴. */
    private final PdfJbig2Bitmap collective;

    /** Keeps the decoded patterns in their horizontal collective layout. / 해석한 패턴을 가로로 연결한 배치 그대로 유지한다.
     * @param width individual pattern width / 개별 패턴의 너비
     * @param collective decoded common bitmap / 해석한 공동 비트맵
     */
    private PdfJbig2Patterns(int width, PdfJbig2Bitmap collective) {
        this.width = width;
        height = collective.height;
        count = collective.width / width;
        this.collective = collective;
    }

    /** Reads one pattern dictionary segment with MMR or arithmetic coding. / MMR 또는 산술 부호의 패턴 사전 세그먼트 하나를 읽는다.
     * @param input bounded dictionary payload / 범위를 제한한 사전 본문
     * @param work common decode sample budget / 공통 디코딩 샘플 한도
     * @return decoded dictionary in gray level order / 회색 단계 순서로 해석한 사전
     * @throws IOException on malformed or excessive input, or cancellation / 형식 오류·입력 한도 초과 또는 작업 중단 시
     */
    static PdfJbig2Patterns read(Cursor input, PdfJbig2Work work) throws IOException {
        int offset = input.position;
        int flags = (int) input.read(1);
        boolean mmr = (flags & 1) != 0;
        int template = flags >>> 1 & 3;
        if ((flags & 0xf8) != 0 || mmr && template != 0) {
            throw PdfLexer.error("Invalid PDF JBIG2 pattern dictionary flags", offset);
        }
        int width = (int) input.read(1);
        int height = (int) input.read(1);
        if (width == 0 || height == 0) {
            throw PdfLexer.error("Empty PDF JBIG2 pattern dimensions", offset + 1);
        }
        long count = input.read(4) + 1;
        int columns = PdfJbig2Bitmap.dimension(count * width, offset + 3);
        work.reserve((long) columns * height, offset);
        PdfJbig2Bitmap bitmap;
        // 산술 적응 위치 하나는 현재 화소와 같은 높이에 있는 이전 패턴의 비트를 사용한다.
        if (mmr) {
            bitmap = PdfJbig2Bitmap.mmr(input, columns, height, true);
        } else {
            int[] adaptive = template == 0 ? new int[] {-width, 0, -3, -1, 2, -2, -2, -2} : new int[] {-width, 0};
            PdfJbig2Generic generic = new PdfJbig2Generic(template, adaptive, false, offset);
            PdfMqDecoder mq = PdfJbig2Arithmetic.open(input);
            bitmap = generic.decode(mq, generic.newContexts(), columns, height, null);
            PdfJbig2Arithmetic.finish(input, mq);
        }
        return new PdfJbig2Patterns(width, bitmap);
    }

    /** Composes only the columns of the selected pattern, clipping at the destination. / 선택한 패턴 열만 대상 영역으로 잘라 합성한다.
     * @param index gray level from zero through count minus one / 0부터 패턴 개수보다 하나 작은 수까지의 회색 단계
     * @param destination destination bitmap / 대상 비트맵
     * @param x horizontal placement / 가로 배치 위치
     * @param y vertical placement / 세로 배치 위치
     * @param operation combination operator / 합성 연산
     * @throws IOException on cancellation / 작업 중단 시
     */
    void paint(int index, PdfJbig2Bitmap destination, long x, long y, Operation operation) throws IOException {
        destination.combineColumns(collective, index * width, width, x, y, operation);
    }
}
