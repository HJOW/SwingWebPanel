package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;

/** Holds a PDF source and engine for the viewer and any ongoing output jobs. / 뷰어와 진행 중인 출력 작업을 위해 PDF 원본과 엔진을 보유한다. */
final class PdfViewerDocument {
    /** Original source shared by save operations. / 저장 작업에서 공유하는 원본. */
    final PdfViewerSource source;
    /** Document renderer shared with the print job. / 인쇄 작업과 공유하는 문서 렌더러. */
    final PdfPageRenderer renderer;
    /** Open PDF input, which remains usable until the last owner releases it. / 마지막 소유자가 해제할 때까지 사용할 열린 PDF 입력. */
    private final PdfFile file;
    /** Active owners including the current viewer. / 현재 뷰어를 포함한 활성 소유자 수. */
    private int owners = 1;

    /** Takes ownership of an opened source and its renderer. / 열린 원본과 렌더러의 소유권을 넘겨받는다.
     * @param source original source / 원본
     * @param file open PDF file / 열린 PDF 파일
     * @param renderer prepared page renderer / 준비한 쪽 렌더러
     */
    PdfViewerDocument(PdfViewerSource source, PdfFile file, PdfPageRenderer renderer) {
        this.source = source;
        this.file = file;
        this.renderer = renderer;
    }

    /** Holds the source for an output job started on the EDT. / EDT에서 시작한 출력 작업을 위해 원본을 보유한다. */
    synchronized void retain() {
        owners++;
    }

    /** Releases one owner and closes the backing data on the last release. / 소유자 하나를 해제하고 마지막 해제 시 원본 자료를 닫는다. */
    synchronized void release() {
        if (--owners != 0) {
            return;
        }
        try {
            file.close();
        } catch (IOException ignored) {
            // 닫기 실패가 임시 원본 해제를 막지 않게 한다.
        } finally {
            source.release();
        }
    }
}
