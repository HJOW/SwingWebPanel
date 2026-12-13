package org.duckdns.hjow.swingwebpanel.pdf;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.print.Pageable;
import java.awt.print.PageFormat;
import java.awt.print.Printable;
import java.awt.print.PrinterException;
import java.awt.print.PrinterJob;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies original-byte saving and PDF-native printing through a fake print service. / 가짜 인쇄 서비스로 원본 바이트 저장과 PDF 자체 인쇄를 검증한다. */
public final class PdfViewerOutputTest {
    /** Creates the PDF viewer output test suite. / PDF 뷰어 출력 시험 모음을 만든다. */
    public PdfViewerOutputTest() {
    }

    /** Saves the PDF bytes over an existing file and preserves the requested output after disposal. / 기존 파일에 PDF 바이트를 저장하고 뷰어 폐기 뒤에도 요청한 출력을 보존한다.
     * @throws Exception on fixture, file or scheduling failure / 시험 자료·파일 또는 스케줄 실패 시
     */
    public void testSaveCopiesOriginalBytes() throws Exception {
        final PdfViewer viewer = new PdfViewer();
        PdfViewerSourceTest.StatusLog log = new PdfViewerSourceTest.StatusLog(viewer);
        final File target = File.createTempFile("swingwebpanel-pdf-save-test-", ".pdf");
        byte[] original = PdfRenderCorpusTest.corpus();
        try {
            FileOutputStream old = new FileOutputStream(target);
            try {
                old.write(42);
            } finally {
                old.close();
            }
            viewer.setSource(original);
            log.expect(PdfViewer.Status.READY);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Schedules a save before disposing the old viewer. / 앞 뷰어를 폐기하기 전에 저장을 예약한다. */
                public void run() {
                    viewer.save(target);
                    viewer.dispose();
                }
            });
            log.expect(PdfViewer.Status.DISPOSED);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            // 저장 파일이 완성 원본 길이로 교체될 때까지 확인한다.
            while (target.length() != original.length && System.nanoTime() < deadline) {
                Thread.sleep(20);
            }
            Check.equal(original.length, target.length(), "entire source replaced previous file");
            byte[] received = new byte[original.length];
            DataInputStream input = new DataInputStream(new FileInputStream(target));
            try {
                input.readFully(received);
            } finally {
                input.close();
            }
            Check.isTrue(Arrays.equals(original, received), "saved bytes exactly match original PDF");
        } finally {
            viewer.dispose();
            target.delete();
        }
    }

    /** Checks rotation, user units, crop placement and printing after the viewer is disposed. / 회전·사용자 단위·크롭 배치와 뷰어 폐기 뒤 인쇄를 확인한다.
     * @throws Exception on fixture or scheduling failure / 시험 자료 또는 스케줄 실패 시
     */
    public void testPrintKeepsOriginalPaperAndSource() throws Exception {
        final FakePrintJob job = new FakePrintJob();
        PdfViewer viewer = new PdfViewer() {
            /** Stable serialization identifier for the test viewer. / 시험 뷰어의 안정된 직렬화 식별자. */
            private static final long serialVersionUID = 1L;

            /** Returns the fake print service for the caller. / 호출자에게 가짜 인쇄 서비스를 반환한다.
             * @return configured fake print job / 설정한 가짜 인쇄 작업
             */
            protected PrinterJob createPrinterJob() {
                return job;
            }
        };
        PdfViewerSourceTest.StatusLog log = new PdfViewerSourceTest.StatusLog(viewer);
        try {
            viewer.setSource(rotated());
            log.expect(PdfViewer.Status.READY);
            viewer.print();
            Check.isTrue(job.started.await(5, TimeUnit.SECONDS), "print starts on output worker");
            viewer.dispose();
            log.expect(PdfViewer.Status.DISPOSED);
            job.go.countDown();
            Check.isTrue(job.done.await(5, TimeUnit.SECONDS), "print job finishes after the viewer closes");
            Check.isNull(job.failure, "retained render source remains readable");
            Check.isTrue(job.dialogOnEdt && job.renderOffEdt, "dialog and print used their expected threads");
            Check.near(400, job.format.getWidth(), 0, "original rotated paper width");
            Check.near(200, job.format.getHeight(), 0, "original rotated paper height");
            Check.equal(Color.RED.getRGB(), job.printed.getRGB(56, 30), "print-only appearance at original material coordinates");
            Check.equal(Color.WHITE.getRGB(), job.printed.getRGB(50, 58), "white cropped interior");
            Check.equal(Color.CYAN.getRGB(), job.printed.getRGB(3, 3), "printer surface outside crop is untouched");
        } finally {
            viewer.dispose();
            job.go.countDown();
            job.printed.flush();
        }
    }

    /** Creates a cropped page on larger rotated media with a print-only annotation. / 인쇄 전용 주석이 있는 더 큰 회전 매체의 크롭 쪽을 만든다.
     * @return serialized PDF / 직렬화한 PDF
     * @throws IOException on fixture output failure / 시험 자료 출력 실패 시
     */
    private static byte[] rotated() throws IOException {
        PdfFixture pdf = new PdfFixture();
        int root = pdf.object(1, 0, "<< /Type /Catalog /Pages 2 0 R >>");
        int pages = pdf.object(2, 0, "<< /Type /Pages /MediaBox [0 0 100 200] /Count 1 /Kids [3 0 R] >>");
        int page = pdf.object(3, 0, "<< /Type /Page /Parent 2 0 R /CropBox [10 20 70 150] /UserUnit 2 /Rotate 90 /Annots [4 0 R] >>");
        int stamp = pdf.object(4, 0, "<< /Subtype /Stamp /F 36 /Rect [12 24 20 32] /AP << /N 5 0 R >> >>");
        int ink = pdf.streamObject(5, " /Subtype /Form /BBox [0 0 10 10]", PdfPageContentTest.ascii("1 0 0 rg 0 0 10 10 re f"));
        return PdfPageContentTest.complete(pdf, root, pages, page, stamp, ink);
    }

    /** Captures physical print format and pixels without selecting an OS printer. / 운영체제 프린터를 선택하지 않고 물리 인쇄 형식과 화소를 보관한다. */
    private static final class FakePrintJob extends PrinterJob {
        /** Signals the output task's entrance. / 출력 작업 시작을 알린다. */
        final CountDownLatch started = new CountDownLatch(1);
        /** Authorizes the fake task to begin drawing after starting. / 시작한 가짜 작업이 그리기를 시작하도록 신호를 보낸다. */
        final CountDownLatch go = new CountDownLatch(1);
        /** Signals final print result. / 최종 인쇄 결과를 알린다. */
        final CountDownLatch done = new CountDownLatch(1);
        /** Virtual printer surface. / 가상 프린터 영역. */
        final BufferedImage printed = new BufferedImage(400, 200, BufferedImage.TYPE_INT_RGB);
        /** Document assigned to the service by the viewer. / 뷰어가 서비스에 배정한 문서. */
        private Pageable book;
        /** Actual format submitted for the print page. / 인쇄 쪽에 실제 전달한 형식. */
        PageFormat format;
        /** Failure recorded during the fake print. / 가짜 인쇄에서 기록한 실패. */
        Throwable failure;
        /** Whether the dialog occurred on the event thread. / 대화상자가 이벤트 스레드에서 실행되었는지 여부. */
        boolean dialogOnEdt;
        /** Whether the PDF painting occurred in the worker. / PDF 그리기가 작업 스레드에서 실행되었는지 여부. */
        boolean renderOffEdt;

        /** Creates a fake print job. / 가짜 인쇄 작업을 만든다. */
        FakePrintJob() {
        }

        /** Rejects assignments that lose per-page formats. / 개별 쪽 형식을 잃는 할당을 거부한다.
         * @param printable single painter / 단일 그리기 객체
         */
        public void setPrintable(Printable printable) {
            Check.fail("PDF output must retain Pageable size");
        }

        /** Rejects assignments that give all pages one format. / 모든 쪽에 형식 하나를 주는 할당을 거부한다.
         * @param printable single painter / 단일 그리기 객체
         * @param page format of that painter / 해당 그리기 객체의 형식
         */
        public void setPrintable(Printable printable, PageFormat page) {
            Check.fail("PDF output must retain per-page format");
        }

        /** Saves the complete pageable PDF document. / 전체 쪽 방식 PDF 문서를 저장한다.
         * @param document PDF print book / PDF 인쇄 책자
         */
        public void setPageable(Pageable document) {
            book = document;
        }

        /** Approves the fake print dialog. / 가짜 인쇄 대화상자를 승인한다.
         * @return true for approval / 승인하면 true
         */
        public boolean printDialog() {
            dialogOnEdt = SwingUtilities.isEventDispatchThread();
            return true;
        }

        /** Returns the entered paper format. / 입력한 용지 형식을 반환한다.
         * @param page current paper format / 현재 용지 형식
         * @return unchanged paper / 전달한 용지
         */
        public PageFormat pageDialog(PageFormat page) {
            return page;
        }

        /** Returns the requested paper as the default. / 요청한 용지를 기본으로 반환한다.
         * @param page desired page format / 원하는 쪽 형식
         * @return default page / 기본 쪽
         */
        public PageFormat defaultPage(PageFormat page) {
            return page;
        }

        /** Accepts a physical format without modification. / 물리 형식을 수정 없이 받아들인다.
         * @param page paper format / 용지 형식
         * @return accepted format / 받아들인 형식
         */
        public PageFormat validatePage(PageFormat page) {
            return page;
        }

        /** Draws the retained document to a virtual printer surface. / 보유한 문서를 가상 프린터 영역에 그린다. */
        public void print() {
            started.countDown();
            try {
                Check.isTrue(go.await(5, TimeUnit.SECONDS), "test may draw PDF now");
                renderOffEdt = !SwingUtilities.isEventDispatchThread();
                format = book.getPageFormat(0);
                Graphics2D graphics = printed.createGraphics();
                try {
                    graphics.setColor(Color.CYAN);
                    graphics.fillRect(0, 0, printed.getWidth(), printed.getHeight());
                    Check.equal(Printable.PAGE_EXISTS, book.getPrintable(0).print(graphics, format, 0), "printable page status");
                } finally {
                    graphics.dispose();
                }
            } catch (Throwable e) {
                failure = e;
            } finally {
                done.countDown();
            }
        }

        /** Accepts an unused copy count. / 사용하지 않는 복사 수를 받는다.
         * @param copies requested number of copies / 요청한 복사 수
         */
        public void setCopies(int copies) {
        }

        /** Returns the fixed fake copy count. / 고정한 가짜 복사 수를 반환한다.
         * @return one copy / 한 부
         */
        public int getCopies() {
            return 1;
        }

        /** Returns the virtual user name. / 가상 사용자 이름을 반환한다.
         * @return fixed test identity / 고정 시험 이름
         */
        public String getUserName() {
            return "test";
        }

        /** Accepts the unused print job title. / 사용하지 않는 인쇄 작업 제목을 받는다.
         * @param title requested title / 요청한 제목
         */
        public void setJobName(String title) {
        }

        /** Returns the virtual job title. / 가상 작업 제목을 반환한다.
         * @return fixed test title / 고정 시험 제목
         */
        public String getJobName() {
            return "PDF test";
        }

        /** Implements cancellation of this synthetic job. / 합성 작업의 취소를 구현한다. */
        public void cancel() {
        }

        /** Returns whether this synthetic job was cancelled. / 합성 작업의 취소 여부를 반환한다.
         * @return false because the fake job is kept active / 가짜 작업을 활성 상태로 두므로 false
         */
        public boolean isCancelled() {
            return false;
        }
    }
}
