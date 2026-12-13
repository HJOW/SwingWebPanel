package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import javax.swing.event.HyperlinkEvent;
import javax.swing.event.HyperlinkListener;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests PDF link clicks and asynchronous page text operations. / PDF 링크 클릭과 비동기 쪽 텍스트 작업을 검증한다. */
public final class PdfViewerInteractionTest {
    /** Creates the PDF interaction test suite. / PDF 상호작용 시험 모음을 만든다. */
    public PdfViewerInteractionTest() {
    }

    /** Activates external and internal PDF links through real mouse events. / 실제 마우스 이벤트로 외부·내부 PDF 링크를 활성화한다.
     * @throws Exception on fixture or event delivery failure / 시험 자료 또는 이벤트 전달 실패 시
     */
    public void testExternalAndInternalLinks() throws Exception {
        final PdfViewer viewer = new PdfViewer();
        PdfViewerSourceTest.StatusLog log = new PdfViewerSourceTest.StatusLog(viewer);
        final CountDownLatch external = new CountDownLatch(1);
        final AtomicReference<HyperlinkEvent> activation = new AtomicReference<HyperlinkEvent>();
        final CountDownLatch internal = new CountDownLatch(1);
        viewer.addHyperlinkListener(new HyperlinkListener() {
            /** Records the external URL and event on the EDT. / EDT에서 외부 URL과 이벤트를 기록한다.
             * @param event link activation / 링크 활성화
             */
            public void hyperlinkUpdate(HyperlinkEvent event) {
                if (SwingUtilities.isEventDispatchThread()) {
                    activation.set(event);
                }
                external.countDown();
            }
        });
        viewer.addPropertyChangeListener(PdfViewer.PROPERTY_PAGE_NUMBER, new PropertyChangeListener() {
            /** Recognizes the second physical page reached by an internal link. / 내부 링크로 이동한 두 번째 물리 쪽을 확인한다.
             * @param event selected page event / 쪽 선택 이벤트
             */
            public void propertyChange(PropertyChangeEvent event) {
                if (Integer.valueOf(2).equals(event.getNewValue())) {
                    internal.countDown();
                }
            }
        });
        try {
            viewer.setSource(links());
            log.expect(PdfViewer.Status.READY);
            click(viewer, 55, 10);
            Check.isTrue(external.await(5, TimeUnit.SECONDS), "external link event received");
            Check.equal("https://example.test/item?5,5", activation.get().getDescription(), "clicked PDF image-map coordinates");
            Check.equal(1, viewer.getPageNumber(), "external link stays on the first page");
            click(viewer, 15, 10);
            Check.isTrue(internal.await(5, TimeUnit.SECONDS), "named internal destination selects the second page");
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Checks the final destination zoom after the EDT settles. / EDT가 끝난 뒤 최종 목적지 확대율을 확인한다. */
                public void run() {
                    Check.near(1.5, viewer.getZoom(), 0, "XYZ zoom applied");
                }
            });
        } finally {
            viewer.dispose();
            log.expect(PdfViewer.Status.DISPOSED);
        }
    }

    /** Searches text in document order and copies the selected page on the EDT. / 문서 순서로 텍스트를 검색하고 선택 쪽을 EDT에서 복사한다.
     * @throws Exception on fixture or background operation failure / 시험 자료 또는 백그라운드 동작 실패 시
     */
    public void testFindAndCopyPageText() throws Exception {
        final CountDownLatch copied = new CountDownLatch(1);
        final AtomicReference<String> text = new AtomicReference<String>();
        PdfViewer viewer = new PdfViewer() {
            /** Stable serialization identifier for the test viewer. / 시험 뷰어의 안정된 직렬화 식별자. */
            private static final long serialVersionUID = 1L;

            /** Captures the extracted text without touching the system clipboard. / 시스템 클립보드를 건드리지 않고 추출 텍스트를 보관한다.
             * @param value extracted page text / 추출한 쪽 텍스트
             */
            protected void copyToClipboard(String value) {
                if (SwingUtilities.isEventDispatchThread()) {
                    text.set(value);
                }
                copied.countDown();
            }
        };
        PdfViewerSourceTest.StatusLog log = new PdfViewerSourceTest.StatusLog(viewer);
        final CountDownLatch found = new CountDownLatch(1);
        final CountDownLatch repeated = new CountDownLatch(1);
        viewer.addPropertyChangeListener("statusText", new PropertyChangeListener() {
            /** Captures the first and repeated search messages. / 처음 검색과 반복 검색 메시지를 보관한다.
             * @param event changed feedback message / 변경한 상태 메시지
             */
            public void propertyChange(PropertyChangeEvent event) {
                if ("Found on page 1.".equals(event.getNewValue())) {
                    found.countDown();
                } else if ("Found on page 2.".equals(event.getNewValue())) {
                    repeated.countDown();
                }
            }
        });
        try {
            viewer.setSource(PdfRenderCorpusTest.corpus());
            log.expect(PdfViewer.Status.READY);
            viewer.findText("aaaa");
            Check.isTrue(found.await(5, TimeUnit.SECONDS), "case-insensitive search includes the current page");
            viewer.findText("AAAA");
            Check.isTrue(repeated.await(5, TimeUnit.SECONDS), "repeating the search moves to the next match");
            viewer.copyPageText();
            Check.isTrue(copied.await(5, TimeUnit.SECONDS), "page text extraction returns on EDT");
            Check.equal("AAAA", text.get(), "copy receives the selected page's source text");
        } finally {
            viewer.dispose();
            log.expect(PdfViewer.Status.DISPOSED);
        }
    }

    /** Sends an actual Swing mouse event at a page-local pixel. / 쪽 로컬 화소에 실제 Swing 마우스 이벤트를 보낸다.
     * @param viewer target PDF viewer / 대상 PDF 뷰어
     * @param x pixels from the first page left / 첫 쪽 왼쪽에서 떨어진 화소
     * @param y pixels from the first page top / 첫 쪽 위에서 떨어진 화소
     * @throws Exception on EDT setup failure / EDT 준비 실패 시
     */
    private static void click(final PdfViewer viewer, final int x, final int y) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Creates a properly laid-out viewer and dispatches the click. / 올바르게 배치한 뷰어에서 클릭을 전달한다. */
            public void run() {
                viewer.setSize(530, 360);
                PdfViewerCanvasTest.layout(viewer);
                PdfViewerCanvas canvas = PdfViewerCanvasTest.find(viewer, PdfViewerCanvas.class);
                Rectangle page = canvas.pageBounds(0);
                canvas.dispatchEvent(new MouseEvent(canvas, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(),
                        0, page.x + x, page.y + y, 1, false, MouseEvent.BUTTON1));
            }
        });
    }

    /** Creates an external map link and an internal named destination. / 외부 맵 링크와 내부 이름 목적지를 만든다.
     * @return serialized two-page PDF / 직렬화한 두 쪽 PDF
     * @throws IOException on fixture output failure / 시험 자료 출력 실패 시
     */
    private static byte[] links() throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R /Dests << /Next [4 0 R /XYZ 31 110 1.5] >> >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /MediaBox [0 0 100 120] /Count 2 /Kids [3 0 R 4 0 R] >>");
        int first = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /Annots [5 0 R 6 0 R] >>");
        int second = pdf.object(4, 0, "<< /Type /Page /Parent 2 0 R >>");
        int internal = pdf.object(5, 0, "<< /Subtype /Link /Rect [10 95 30 115] /Dest /Next >>");
        int external = pdf.object(6, 0, "<< /Subtype /Link /Rect [50 95 75 115] /A << /S /URI /URI (https://example.test/item) /IsMap true >> >>");
        return PdfPageContentTest.complete(pdf, root, pages, first, second, internal, external);
    }
}
