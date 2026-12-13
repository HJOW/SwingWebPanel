package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;

/** Bounds cumulative bitmap work within a single embedded JBIG2 image. / 내장 JBIG2 이미지 하나의 누적 비트맵 작업량을 제한한다. */
final class PdfJbig2Work {
    /** Remaining samples that the decoder may process. / 디코더가 처리할 수 있는 남은 샘플 수. */
    private long remaining = 32L * 1024 * 1024;
    /** Allocation allowance for variable-size symbol resources and saved contexts. / 가변 크기 심벌 자원과 저장 문맥의 할당 한도. */
    private long symbolBytes = PdfFilters.outputLimit();
    /** Page work budget shared with other images or null during a standalone decode. / 다른 이미지와 공유하는 쪽 작업 한도, 독립 디코딩 시 null. */
    private final PdfContent page;
    /** PDF source location used when the shared page limit is reached. / 쪽 공유 한도에 도달할 때 사용할 PDF 원본 위치. */
    private final long source;

    /** Starts an independent work budget for a JBIG2 image. / JBIG2 이미지의 독립 작업 한도를 시작한다. */
    PdfJbig2Work() {
        this(null, 0);
    }

    /** Starts a work budget that also charges a PDF page. / PDF 쪽에도 작업량을 차감하는 한도를 시작한다.
     * @param page optional shared page budget / 선택 공유 쪽 작업 한도
     * @param source offset of the PDF image stream / PDF 이미지 스트림의 위치
     */
    PdfJbig2Work(PdfContent page, long source) {
        this.page = page;
        this.source = source;
    }

    /** Reserves work before allocating or processing bitmap samples. / 비트맵 샘플을 할당하거나 처리하기 전에 작업량을 차감한다.
     * @param samples nonnegative number of samples to process / 처리할 0 이상의 샘플 수
     * @param offset source address for diagnostics / 진단에 사용할 원본 주소
     * @throws IOException if the work exceeds a budget or cancellation occurs / 작업량 한도를 넘거나 작업이 중단될 때
     */
    void reserve(long samples, int offset) throws IOException {
        if (samples > remaining) {
            throw PdfLexer.limit("PDF JBIG2 bitmaps exceed the image sample budget", offset);
        }
        if (page != null) {
            page.chargeImage(samples, source);
        }
        remaining -= samples;
    }

    /** Reserves bytes for symbol resources before creating or retaining them. / 심벌 자원을 만들거나 보관하기 전에 바이트를 차감한다.
     * @param bytes estimated space of the resource / 자원의 추정 공간
     * @param offset source address for diagnostics / 진단에 사용할 원본 위치
     * @throws PdfException if the symbol resources exceed the remaining allowance / 심벌 자원이 남은 한도를 초과할 때
     */
    void reserveSymbols(long bytes, int offset) throws PdfException {
        if (bytes > symbolBytes) {
            throw PdfLexer.limit("PDF JBIG2 symbol resources exceed their byte limit", offset);
        }
        symbolBytes -= bytes;
    }
}
