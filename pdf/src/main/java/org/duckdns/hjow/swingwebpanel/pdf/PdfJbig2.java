package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Page.Region;
import org.duckdns.hjow.swingwebpanel.pdf.PdfJbig2Segment.Cursor;

/** Reconstructs PDF-embedded JBIG2 segments in decoding order. / PDF 내장 JBIG2 세그먼트를 디코딩 순서대로 복원한다. */
final class PdfJbig2 {
    /** Out-of-band result distinct from all Huffman and arithmetic integer values. / 모든 허프만·산술 정수값과 구별되는 OOB 결과. */
    static final long OOB = Long.MIN_VALUE;
    /** Intermediate generic bitmap consumed through a refinement reference. / 개선 참조로 소비되는 중간 일반 비트맵. */
    private static final int INTERMEDIATE_GENERIC = 36;
    /** Lossless immediate generic bitmap combined with the page. / 쪽과 합성되는 무손실 즉시 일반 비트맵. */
    private static final int LOSSLESS_GENERIC = 39;
    /** Maximum number of generic region samples reconstructed for a single embedded image. / 내장 이미지 하나에서 복원하는 최대 일반 영역 샘플 수. */
    private static final long MAX_REGION_SAMPLES = 32L * 1024 * 1024;

    /** Disallows an instance of the decoder entry point. / 디코더 진입점의 인스턴스 생성을 막는다. */
    private PdfJbig2() {
    }

    /** Decodes the one page described by the PDF image dictionary and its embedded streams. / PDF 이미지 사전과 내장 스트림의 한 쪽을 디코딩한다.
     * @param pageBytes page-associated segments / 쪽 연관 세그먼트
     * @param globals optional global segments / 선택 전역 세그먼트
     * @param width PDF image width / PDF 이미지 너비
     * @param height PDF image height / PDF 이미지 높이
     * @return packed PDF image samples in top-down order / 위에서 아래 순서의 압축 PDF 이미지 샘플
     * @throws IOException on unsupported, malformed or excessive image data, or cancellation / 미지원·형식 오류·과도한 이미지 데이터 또는 중단 시
     */
    static byte[] decode(byte[] pageBytes, byte[] globals, int width, int height) throws IOException {
        PdfJbig2Page page = null;
        long remaining = MAX_REGION_SAMPLES;
        // 검증한 번호 순서로 쪽 초기화, 영역 해석과 줄무늬 종료를 실행한다.
        for (PdfJbig2Segment segment : PdfJbig2Segment.read(pageBytes, globals)) {
            PdfInput.checkInterrupted();
            Cursor input = segment.data();
            switch (segment.type) {
                case PdfJbig2Segment.PAGE_INFORMATION:
                    page = new PdfJbig2Page(input, width, height);
                    break;
                case PdfJbig2Segment.END_STRIPE:
                    page.endStripe(input);
                    break;
                case INTERMEDIATE_GENERIC:
                case PdfJbig2Segment.IMMEDIATE_GENERIC:
                case LOSSLESS_GENERIC:
                    Region region = new Region(input);
                    int rows = segment.rows < 0 ? region.height : (int) segment.rows;
                    remaining -= (long) region.width * rows;
                    if (remaining < 0) {
                        throw PdfLexer.limit("PDF JBIG2 regions exceed the image sample budget", region.offset);
                    }
                    PdfJbig2Bitmap bitmap = PdfJbig2Generic.readRegion(input, region.width, rows, segment.rows >= 0);
                    // 중간 영역은 별도 참조용이며 현재 쪽에 바로 합성하지 않는다.
                    if (segment.type != INTERMEDIATE_GENERIC) {
                        page.paint(region, bitmap, false);
                    }
                    break;
                default:
                    throw new PdfException(PdfException.Kind.UNSUPPORTED_FEATURE, "Unsupported PDF JBIG2 segment type " + segment.type);
            }
        }
        return page.finish();
    }
}
