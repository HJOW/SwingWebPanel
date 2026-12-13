package org.duckdns.hjow.swingwebpanel.pdf;

/** Bounds cumulative bitmap work within a single embedded JBIG2 image. / 내장 JBIG2 이미지 하나의 누적 비트맵 작업량을 제한한다. */
final class PdfJbig2Work {
    /** Remaining samples that the decoder may process. / 디코더가 처리할 수 있는 남은 샘플 수. */
    private long remaining = 32L * 1024 * 1024;

    /** Reserves work before allocating or processing bitmap samples. / 비트맵 샘플을 할당하거나 처리하기 전에 작업량을 차감한다.
     * @param samples nonnegative number of samples to process / 처리할 0 이상의 샘플 수
     * @param offset source address for diagnostics / 진단에 사용할 원본 주소
     * @throws PdfException if the work exceeds the remaining budget / 남은 한도보다 작업량이 많을 때
     */
    void reserve(long samples, int offset) throws PdfException {
        if (samples > remaining) {
            throw PdfLexer.limit("PDF JBIG2 bitmaps exceed the image sample budget", offset);
        }
        remaining -= samples;
    }
}
