package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Bitmap.Operation;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;

/** Applies JBIG2 page information, bitmap region placement and stripe rules. / JBIG2 쪽 정보, 비트맵 영역 배치 및 줄무늬 규칙을 적용한다. */
final class PdfJbig2Page {
    /** Unknown page height sentinel used with striped pages. / 줄무늬가 있는 쪽과 함께 쓰는 높이 미지정 표시. */
    private static final long UNKNOWN_HEIGHT = 0xffffffffL;
    /** Complete destination whose dimensions are already known from the PDF image dictionary. / PDF 이미지 사전에서 치수를 확인한 전체 대상 비트맵. */
    final PdfJbig2Bitmap bitmap;
    /** Whether the height must be confirmed by the last end of stripe. / 마지막 줄무늬 종료에서 높이를 확인해야 하는지 여부. */
    private final boolean unknownHeight;
    /** Maximum stripe height or zero for an unstriped page. / 최대 줄무늬 높이. 줄무늬가 없는 쪽이면 0. */
    private final int stripeHeight;
    /** Page combination operator when direct regions may not override it. / 직접 영역에서 바꿀 수 없는 쪽 기본 합성 연산. */
    private final Operation mandatoryOperation;
    /** First row of the stripe that is currently being rendered. / 현재 그리는 줄무늬의 첫 행. */
    private int stripeStart;
    /** First row after the existing region data in the current stripe. / 현재 줄무늬의 영역 데이터가 끝난 뒤 첫 행. */
    private long regionEnd;

    /** Reads the page information and checks its width and height against the PDF XObject. / 쪽 정보를 읽어 너비와 높이를 PDF XObject와 대조한다.
     * @param info cursor containing the page information payload / 쪽 정보 본문을 담은 커서
     * @param width width from the PDF image dictionary / PDF 이미지 사전의 너비
     * @param height height from the PDF image dictionary / PDF 이미지 사전의 높이
     * @throws IOException on invalid page information, cancellation or a limit / 쪽 정보 오류·중단 또는 한도 초과 시
     */
    PdfJbig2Page(Cursor info, int width, int height) throws IOException {
        int offset = info.position;
        long sourceWidth = info.read(4);
        long sourceHeight = info.read(4);
        info.skip(8);
        int flags = (int) info.read(1);
        int stripe = (int) info.read(2);
        if (info.remaining() != 0 || (flags & 128) != 0) {
            throw PdfLexer.error("Invalid PDF JBIG2 page information", offset);
        }
        unknownHeight = sourceHeight == UNKNOWN_HEIGHT;
        if (sourceWidth != width || width <= 0 || height <= 0 || (!unknownHeight && sourceHeight != height)) {
            throw PdfLexer.error("PDF JBIG2 page dimensions disagree with the image dictionary", offset);
        }
        stripeHeight = (stripe & 32768) == 0 ? 0 : stripe & 32767;
        if (stripeHeight == 0 && (unknownHeight || (stripe & 32768) != 0)) {
            throw PdfLexer.error("Invalid PDF JBIG2 page striping information", offset + 17);
        }
        mandatoryOperation = (flags & 64) == 0 ? Operation.fromCode(flags >>> 3 & 3, offset + 16) : null;
        bitmap = new PdfJbig2Bitmap(width, height, (flags & 4) != 0);
    }

    /** Places an immediate region into the correct page stripe. / 즉시 영역을 해당 쪽 줄무늬에 배치한다.
     * @param region decoded region placement fields / 해석한 영역 배치 필드
     * @param samples decoded region bitmap / 디코딩한 영역 비트맵
     * @param refinesPage whether this replaces area obtained from the page itself / 쪽 자체에서 가져온 영역을 교체하는지 여부
     * @throws IOException on invalid composition or cancellation / 합성 오류 또는 작업 중단 시
     */
    void paint(Region region, PdfJbig2Bitmap samples, boolean refinesPage) throws IOException {
        if (samples.width != region.width || samples.height > region.height) {
            throw PdfLexer.error("Invalid PDF JBIG2 decoded region dimensions", region.offset);
        }
        // 쪽 자신을 개선한 영역은 원래 표본을 교체하고 나머지는 선언한 합성 연산을 쓴다.
        Operation required = refinesPage ? Operation.REPLACE : mandatoryOperation;
        if (required != null && required != region.operation) {
            throw PdfLexer.error("PDF JBIG2 region uses an incompatible page combination operator", region.offset + 16);
        }
        long bottom = region.y + samples.height;
        if (stripeHeight != 0 && (region.y < stripeStart || bottom > Math.min((long) stripeStart + stripeHeight, bitmap.height))) {
            throw PdfLexer.error("PDF JBIG2 region crosses its page stripe", region.offset);
        }
        bitmap.combine(samples, region.x, region.y, region.operation);
        regionEnd = Math.max(regionEnd, bottom);
    }

    /** Closes the current stripe at the encoded inclusive end row. / 현재 줄무늬를 부호화한 마지막 행까지 끝낸다.
     * @param input end-of-stripe contents / 줄무늬 종료 본문
     * @throws PdfException if the row is out of order, outside the stripe or inside painted data / 행 순서 오류·줄무늬 밖 또는 합성한 데이터 중간일 때
     */
    void endStripe(Cursor input) throws PdfException {
        int offset = input.position;
        long nextStart = input.read(4) + 1;
        if (input.remaining() != 0 || stripeHeight == 0 || nextStart <= stripeStart || nextStart > bitmap.height
                || nextStart - stripeStart > stripeHeight || nextStart < regionEnd) {
            throw PdfLexer.error("Invalid PDF JBIG2 end of stripe row", offset);
        }
        stripeStart = (int) nextStart;
    }

    /** Checks the required end stripe and returns the final PDF image samples. / 필수 줄무늬 종료를 확인하고 최종 PDF 이미지 샘플을 반환한다.
     * @return packed PDF sample rows / 압축한 PDF 샘플 행
     * @throws IOException on a conflicting page height or cancellation / 쪽 높이 충돌 또는 작업 중단 시
     */
    byte[] finish() throws IOException {
        if (unknownHeight && stripeStart != bitmap.height) {
            throw PdfLexer.error("PDF JBIG2 final stripe height disagrees with the image dictionary", 0);
        }
        return bitmap.pdfSamples();
    }

    /** Holds the common placement fields at the beginning of all region headers. / 모든 영역 머리부 앞에 있는 공통 배치 필드를 보관한다. */
    static final class Region {
        /** Declared width in pixels. / 선언한 화소 단위 너비. */
        final int width;
        /** Declared maximum height in pixels. / 선언한 화소 단위 최대 높이. */
        final int height;
        /** Horizontal page offset. / 가로 쪽 위치. */
        final long x;
        /** Vertical page offset. / 세로 쪽 위치. */
        final long y;
        /** External bitmap composition operator. / 외부 비트맵 합성 연산. */
        final Operation operation;
        /** Position of the common region data. / 공통 영역 데이터 위치. */
        final int offset;

        /** Reads the 17-byte common region prefix. / 17바이트 공통 영역 접두부를 읽는다.
         * @param input cursor at the start of a region segment / 영역 세그먼트 시작점의 커서
         * @throws PdfException on an invalid dimension, flag or truncated data / 치수·플래그 오류 또는 데이터 잘림 시
         */
        Region(Cursor input) throws PdfException {
            offset = input.position;
            width = PdfJbig2Bitmap.dimension(input.read(4), offset);
            height = PdfJbig2Bitmap.dimension(input.read(4), offset + 4);
            x = input.read(4);
            y = input.read(4);
            operation = Operation.fromCode((int) input.read(1), offset + 16);
        }

        /** Checks whether refinement preserves the original size, placement and operator. / 개선 영역이 원래 치수, 배치 및 연산을 유지하는지 확인한다.
         * @param original intermediate region data / 중간 영역 데이터
         * @return whether the fields are equal / 필드가 일치하는지 여부
         */
        boolean matches(Region original) {
            return width == original.width && height == original.height && x == original.x && y == original.y && operation == original.operation;
        }
    }
}
