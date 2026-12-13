package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises Swing viewport painting, page labels and navigation controls. / Swing 뷰포트 그리기·쪽 레이블·이동 컨트롤을 시험한다. */
public final class PdfViewerCanvasTest {
    /** Creates the PDF viewer viewport test suite. / PDF 뷰어 뷰포트 시험 모음을 만든다. */
    public PdfViewerCanvasTest() {
    }

    /** Paints and reflows the document while tracking the physical page selection. / 물리 쪽 선택을 추적하며 문서를 그린 뒤 다시 배치한다.
     * @throws Exception on drawing or scheduling failure / 그리기 또는 스케줄 실패 시
     */
    public void testContinuousPagesAndFit() throws Exception {
        final PdfViewer viewer = new PdfViewer();
        PdfViewerSourceTest.StatusLog log = new PdfViewerSourceTest.StatusLog(viewer);
        try {
            viewer.setSource(PdfRenderCorpusTest.corpus());
            log.expect(PdfViewer.Status.READY);
            final BufferedImage image = new BufferedImage(670, 450, BufferedImage.TYPE_INT_RGB);
            final Point[] stamp = new Point[1];
            try {
                long limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                boolean displayed = false;
                // 앞쪽 캔버스의 실제 페이지 이미지가 백그라운드에서 도착할 때까지 기다린다.
                while (System.nanoTime() < limit && !displayed) {
                    SwingUtilities.invokeAndWait(new Runnable() {
                        /** Lays out and paints the viewer in a test viewport. / 시험 뷰포트에서 뷰어를 배치하고 그린다. */
                        public void run() {
                            viewer.setSize(image.getWidth(), image.getHeight());
                            layout(viewer);
                            PdfViewerCanvas canvas = find(viewer, PdfViewerCanvas.class);
                            Rectangle first = canvas.pageBounds(0);
                            stamp[0] = SwingUtilities.convertPoint(canvas, first.x + 90, first.y + 90, viewer);
                            Graphics2D graphics = image.createGraphics();
                            try {
                                viewer.paint(graphics);
                            } finally {
                                graphics.dispose();
                            }
                        }
                    });
                    displayed = hasBlueStamp(image, stamp[0]);
                    if (!displayed) {
                        Thread.sleep(25);
                    }
                }
                Check.isTrue(displayed, "visible raster contains the embedded blue annotation");
            } finally {
                image.flush();
            }
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Tests real viewport movement and the zoom control wiring on the EDT. / EDT에서 실제 뷰포트 이동과 확대 컨트롤 연결을 시험한다. */
                public void run() {
                    JScrollPane scroll = find(viewer, JScrollPane.class);
                    PdfViewerCanvas canvas = (PdfViewerCanvas) scroll.getViewport().getView();
                    viewer.setPageNumber(4);
                    Check.equal(4, viewer.getPageNumber(), "explicit page number");
                    Check.isTrue(scroll.getViewport().getViewPosition().y > 1000, "page number scrolls the continuous canvas");
                    viewer.nextPage();
                    Check.equal(5, viewer.getPageNumber(), "next page");
                    scroll.getViewport().setViewPosition(new Point(0, canvas.pageBounds(6).y));
                    Check.equal(7, viewer.getPageNumber(), "manual scrolling updates the page number");
                    viewer.fitPage();
                    Check.isTrue(viewer.getZoom() < 1, "fit page reduces zoom to fit the viewport");
                    Check.equal(7, viewer.getPageNumber(), "fit preserves physical page");
                    viewer.setZoom(1.5);
                    Check.near(1.5, viewer.getZoom(), 0, "numeric zoom");
                    Check.equal(7, viewer.getPageNumber(), "zoom preserves physical page");
                    Object key = viewer.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).get(KeyStroke.getKeyStroke("PAGE_UP"));
                    Action action = viewer.getActionMap().get(key);
                    action.actionPerformed(new ActionEvent(viewer, ActionEvent.ACTION_PERFORMED, "key"));
                    Check.equal(6, viewer.getPageNumber(), "keyboard mapping selects the previous page");
                }
            });
        } finally {
            viewer.dispose();
            log.expect(PdfViewer.Status.DISPOSED);
        }
    }

    /** Resolves a typed page label through the real Swing editor. / 실제 Swing 편집기에서 입력한 쪽 레이블을 해석한다.
     * @throws Exception on fixture or scheduling failure / 시험 자료 또는 스케줄 실패 시
     */
    public void testPageLabelEditor() throws Exception {
        final PdfViewer viewer = new PdfViewer();
        PdfViewerSourceTest.StatusLog log = new PdfViewerSourceTest.StatusLog(viewer);
        final CountDownLatch selected = new CountDownLatch(1);
        viewer.addPropertyChangeListener(PdfViewer.PROPERTY_PAGE_NUMBER, new java.beans.PropertyChangeListener() {
            /** Signals arrival at the third physical page. / 세 번째 물리 쪽에 도착했음을 알린다.
             * @param event Swing selection change / Swing 선택 변경
             */
            public void propertyChange(java.beans.PropertyChangeEvent event) {
                if (Integer.valueOf(3).equals(event.getNewValue())) {
                    selected.countDown();
                }
            }
        });
        try {
            viewer.setSource(labels());
            log.expect(PdfViewer.Status.READY);
            Check.equal("i", viewer.getPageLabel(), "first Roman display label");
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Submits the physical document label through the toolbar field. / 도구 모음 입력칸으로 실제 문서 레이블을 제출한다. */
                public void run() {
                    viewer.setSize(520, 270);
                    layout(viewer);
                    JTextField field = find(viewer, JTextField.class);
                    field.setText("iii");
                    field.postActionEvent();
                }
            });
            Check.isTrue(selected.await(5, TimeUnit.SECONDS), "typed label reaches its page");
            Check.equal("iii", viewer.getPageLabel(), "selected Roman label");
        } finally {
            viewer.dispose();
            log.expect(PdfViewer.Status.DISPOSED);
        }
    }

    /** Creates three blank PDF pages with lowercase Roman labels. / 소문자 로마 숫자 레이블이 있는 빈 PDF 쪽 세 개를 만든다.
     * @return serialized PDF / 직렬화한 PDF
     * @throws IOException on fixture output failure / 시험 자료 출력 실패 시
     */
    private static byte[] labels() throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R /PageLabels << /Nums [0 << /S /r >>] >> >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /MediaBox [0 0 350 520] /Count 3 /Kids [3 0 R 4 0 R 5 0 R] >>");
        int first = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R >>");
        int second = pdf.object(4, 0, "<< /Type /Page /Parent 2 0 R >>");
        int third = pdf.object(5, 0, "<< /Type /Page /Parent 2 0 R >>");
        return PdfPageContentTest.complete(pdf, root, pages, first, second, third);
    }

    /** Recursively performs layout of an unattached Swing component tree. / 창에 연결하지 않은 Swing 컴포넌트 트리를 재귀적으로 배치한다.
     * @param parent container to lay out / 배치할 컨테이너
     */
    private static void layout(Container parent) {
        parent.doLayout();
        // 화면 창이 없으므로 각 가시 컨테이너의 배치도 직접 적용한다.
        for (Component child : parent.getComponents()) {
            if (child.isVisible() && child instanceof Container) {
                layout((Container) child);
            }
        }
    }

    /** Finds the first visible child of the requested Swing type. / 요청한 Swing 유형의 첫 가시 자식을 찾는다.
     * @param parent container to search / 검색할 컨테이너
     * @param type desired component class / 원하는 컴포넌트 클래스
     * @param <T> component type / 컴포넌트 유형
     * @return component or null if absent / 컴포넌트 또는 없으면 null
     */
    private static <T extends Component> T find(Container parent, Class<T> type) {
        // 보이는 카드와 도구 모음의 자식만 확인한다.
        for (Component child : parent.getComponents()) {
            if (!child.isVisible()) {
                continue;
            }
            if (type.isInstance(child)) {
                return type.cast(child);
            }
            if (child instanceof Container) {
                T nested = find((Container) child, type);
                if (nested != null) {
                    return nested;
                }
            }
        }
        return null;
    }

    /** Looks for opaque blue pixels in the corpus annotation region. / 혼합 문서 주석 영역에서 불투명 파랑 화소를 찾는다.
     * @param image painted viewport image / 그린 뷰포트 이미지
     * @param stamp top-left location in the painted image / 그린 이미지 내부의 스탬프 왼쪽 위 위치
     * @return whether the annotation ink appeared / 주석 색이 표시되었는지 여부
     */
    private static boolean hasBlueStamp(BufferedImage image, Point stamp) {
        // 첫 페이지의 위쪽에 있는 파란 스탬프 영역을 검사한다.
        for (int y = Math.max(0, stamp.y); y < Math.min(image.getHeight(), stamp.y + 7); y++) {
            // 도구 모음과 용지 여백을 포함한 스탬프의 가로 범위를 확인한다.
            for (int x = Math.max(0, stamp.x); x < Math.min(image.getWidth(), stamp.x + 9); x++) {
                if ((image.getRGB(x, y) & 0xFFFFFF) == 0x0000FF) {
                    return true;
                }
            }
        }
        return false;
    }
}
