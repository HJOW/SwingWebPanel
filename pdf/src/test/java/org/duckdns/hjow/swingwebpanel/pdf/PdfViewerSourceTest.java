package org.duckdns.hjow.swingwebpanel.pdf;

import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies asynchronous PDF viewer source ownership and password response reuse. / 비동기 PDF 뷰어의 원본 소유권과 암호 응답 재사용을 검증한다. */
public final class PdfViewerSourceTest {
    /** Creates the PDF viewer source test suite. / PDF 뷰어 원본 시험 모음을 만든다. */
    public PdfViewerSourceTest() {
    }

    /** Opens copied bytes and an ordinary file, then disposes the component. / 복사한 바이트와 일반 파일을 연 다음 컴포넌트를 폐기한다.
     * @throws Exception when opening, scheduling or cleanup fails / 열기·스케줄·정리 실패 시
     */
    public void testByteAndFileSources() throws Exception {
        PdfViewer viewer = new PdfViewer();
        StatusLog log = new StatusLog(viewer);
        File local = File.createTempFile("swingwebpanel-viewer-test-", ".pdf");
        try {
            byte[] source = PdfRenderCorpusTest.corpus();
            viewer.setSource(source);
            source[0] = 0;
            log.expect(PdfViewer.Status.READY);
            Check.equal(20, viewer.getPageCount(), "viewer has a defensive copy of the byte input");
            Check.equal(1, viewer.getPageNumber(), "first page selected");
            FileOutputStream output = new FileOutputStream(local);
            try {
                output.write(PdfRenderCorpusTest.largePage());
            } finally {
                output.close();
            }
            viewer.setSource(local);
            log.expect(PdfViewer.Status.READY);
            Check.equal(1, viewer.getPageCount(), "ordinary file replaces the previous document");
            Check.equal("1", viewer.getPageLabel(), "physical page fallback label");
            viewer.dispose();
            log.expect(PdfViewer.Status.DISPOSED);
            viewer.dispose();
            Check.equal(0, viewer.getPageCount(), "viewer releases page metadata on disposal");
            Check.isTrue(local.exists(), "viewer does not own the caller's local file");
            try {
                viewer.setSource(local);
                Check.fail("disposed viewer accepted a source");
            } catch (IllegalStateException expected) {
                Check.contains(expected.getMessage(), "disposed", "disposed viewer diagnostic");
            }
        } finally {
            viewer.dispose();
            local.delete();
        }
    }

    /** Keeps a staged URL response across incorrect and correct password attempts. / 암호를 잘못 입력했다가 재시도할 때 저장한 URL 응답을 유지한다.
     * @throws Exception on fixture or scheduling failure / 시험 자료 또는 스케줄 실패 시
     */
    public void testPasswordRetryUsesOneUrlResponse() throws Exception {
        PdfViewer viewer = new PdfViewer();
        StatusLog log = new StatusLog(viewer);
        final AtomicInteger requests = new AtomicInteger();
        final byte[] encrypted = PdfAesSecurityTest.document(6, -4);
        try {
            viewer.setSource(address(new ByteArrayInputStream(encrypted), requests));
            log.expect(PdfViewer.Status.PASSWORD_REQUIRED);
            viewer.setPassword("incorrect".toCharArray());
            log.expect(PdfViewer.Status.PASSWORD_REQUIRED);
            char[] password = "gold-owner".toCharArray();
            viewer.setPassword(password);
            password[0] = 'x';
            log.expect(PdfViewer.Status.READY);
            Check.equal(1, viewer.getPageCount(), "correct password opens the document");
            Check.equal(1, requests.get(), "URL response is fetched only once");
        } finally {
            viewer.dispose();
            log.expect(PdfViewer.Status.DISPOSED);
        }
    }

    /** Cancels a blocked source before publishing a replacement. / 읽기에서 기다리던 원본을 취소한 뒤 대체 원본을 확정한다.
     * @throws Exception on fixture or scheduling failure / 시험 자료 또는 스케줄 실패 시
     */
    public void testSourceReplacementCancelsOpen() throws Exception {
        PdfViewer viewer = new PdfViewer();
        StatusLog log = new StatusLog(viewer);
        final CountDownLatch reading = new CountDownLatch(1);
        final CountDownLatch closed = new CountDownLatch(1);
        try {
            InputStream slow = new InputStream() {
                /** Blocks until the viewer cancels its read. / 뷰어가 읽기를 취소할 때까지 기다린다.
                 * @return normally end of input / 일반적으로 입력 끝
                 * @throws IOException when the viewer interrupts the read / 뷰어가 읽기를 중단했을 때
                 */
                public int read() throws IOException {
                    reading.countDown();
                    try {
                        closed.await(5, TimeUnit.SECONDS);
                        return -1;
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new InterruptedIOException("cancelled source");
                    }
                }

                /** Reports release of the original response stream. / 원래 응답 스트림 해제를 알린다. */
                public void close() {
                    closed.countDown();
                }
            };
            viewer.setSource(address(slow, new AtomicInteger()));
            Check.isTrue(reading.await(5, TimeUnit.SECONDS), "original URL started reading");
            viewer.setSource(PdfRenderCorpusTest.corpus());
            log.expect(PdfViewer.Status.READY);
            Check.equal(20, viewer.getPageCount(), "replacement source wins");
            Check.isTrue(closed.await(5, TimeUnit.SECONDS), "cancelled response stream closed");
        } finally {
            viewer.dispose();
            log.expect(PdfViewer.Status.DISPOSED);
        }
    }

    /** Makes a URL with an instrumented response stream. / 계측한 응답 스트림을 가진 URL을 만든다.
     * @param input response stream / 응답 스트림
     * @param requests open-call counter / 열기 호출 횟수
     * @return synthetic address / 합성 주소
     * @throws IOException on malformed address / 주소 형식 오류 시
     */
    private static URL address(final InputStream input, final AtomicInteger requests) throws IOException {
        return new URL(null, "https://viewer.test/document.pdf", new URLStreamHandler() {
            /** Supplies the test connection without dialing a server. / 서버에 연결하지 않고 시험 연결을 제공한다.
             * @param url original requested address / 원래 요청 주소
             * @return instrumented test connection / 계측한 시험 연결
             */
            protected URLConnection openConnection(URL url) {
                return new URLConnection(url) {
                    /** Records a test connection. / 시험 연결을 기록한다. */
                    public void connect() {
                        connected = true;
                    }

                    /** Supplies the test PDF stream once per request. / 요청마다 시험 PDF 스트림을 한 번 제공한다.
                     * @return original response stream / 원래 응답 스트림
                     */
                    public InputStream getInputStream() {
                        requests.incrementAndGet();
                        return input;
                    }
                };
            }
        });
    }

    /** Records status changes together with the delivery-thread assertion. / 전달 스레드 검사와 함께 상태 변경을 기록한다. */
    private static final class StatusLog implements PropertyChangeListener {
        /** Published status events in order. / 순서대로 보관한 확정 상태 이벤트. */
        private final BlockingQueue<PdfViewer.Status> events = new LinkedBlockingQueue<PdfViewer.Status>();
        /** Whether all status events arrived on the EDT. / 모든 상태 이벤트가 EDT에 도착했는지 여부. */
        private volatile boolean eventThread = true;

        /** Registers this listener for the viewer status property. / 뷰어의 상태 속성에 이 리스너를 등록한다.
         * @param viewer source of status events / 상태 이벤트 제공 뷰어
         */
        StatusLog(PdfViewer viewer) {
            viewer.addPropertyChangeListener(PdfViewer.PROPERTY_STATUS, this);
        }

        /** Records one status event. / 상태 이벤트 하나를 기록한다.
         * @param event Swing property change / Swing 속성 변경
         */
        public void propertyChange(PropertyChangeEvent event) {
            eventThread &= SwingUtilities.isEventDispatchThread();
            events.add((PdfViewer.Status) event.getNewValue());
        }

        /** Waits for a terminal status while tolerating transient loading events. / 중간 로딩 이벤트를 허용하면서 종료 상태를 기다린다.
         * @param expected expected terminal status / 기대하는 종료 상태
         * @throws InterruptedException when the test worker is interrupted / 시험 작업 스레드가 중단되었을 때
         */
        void expect(PdfViewer.Status expected) throws InterruptedException {
            PdfViewer.Status event;
            // 로딩 표시를 읽은 뒤 바로 이어지는 결과 상태를 비교한다.
            do {
                event = events.poll(6, TimeUnit.SECONDS);
            } while (event == PdfViewer.Status.LOADING);
            Check.equal(expected, event, "PDF viewer lifecycle status");
            Check.isTrue(eventThread, "status events are delivered on the EDT");
        }
    }
}
