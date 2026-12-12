package org.duckdns.hjow.swingwebpanel;

import java.awt.GraphicsEnvironment;
import java.awt.Window;
import javax.swing.JDialog;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies the public source command and owned dialogs. / 공개 원문 보기 명령과 소유 창의 수명을 검증한다. */
public final class SourceWindowTest {
    /** Panel that records its source dialog creation. / 원문 보기 창 생성을 기록하는 패널. */
    private static final class Panel extends SwingWebPanel {
        /** Serialization version. / 직렬화 버전. */
        private static final long serialVersionUID = 1L;
        /** The most recent dialog. / 마지막으로 만든 창. */
        JDialog dialog;
        /** The original passed to the source dialog. / 창에 전달한 원문. */
        String original;

        /** Creates a normal browser panel. / 일반 브라우저 패널을 만든다. */
        Panel() {
            super();
        }

        /** Records the committed source sent to the normal source window. / 기본 소스 창에 확정 원문이 전달되는지 기록한다.
         * @param owner owning window or null / 소유 창 또는 null
         * @param url committed address / 확정 주소
         * @param type media type / MIME 타입
         * @param source original source / 원문
         * @return actual source dialog / 실제 원문 보기 창 */
        protected JDialog createSourceWindow(Window owner, String url, String type, String source) {
            Check.isTrue(SwingUtilities.isEventDispatchThread(), "factory runs on the EDT");
            original = source;
            dialog = super.createSourceWindow(owner, url, type, source);
            return dialog;
        }
    }

    /** Creates this suite. / 이 시험 모음을 만든다. */
    public SourceWindowTest() {
    }

    /** Tests a real source window, its replacement, and panel disposal.
     * 실제 원문 창, 창 교체와 패널 폐기를 시험한다.
     * @throws Exception on failure / 실패 시 */
    public void testSnapshotAndWindowReplacement() throws Exception {
        if (GraphicsEnvironment.isHeadless()) {
            Check.skip("requires a Swing display");
        }
        final Panel panel = new Panel();
        final String received = "<p>first source</p><script>document.body.innerHTML='changed'</script>";
        try {
            panel.setContent(received, "text/html");
            long end = System.currentTimeMillis() + 5000;
            // 스크립트를 실행한 문서가 확정되어 getContent의 원문을 제공할 때까지 기다린다.
            while (!received.equals(panel.getContent()) && System.currentTimeMillis() < end) {
                Thread.sleep(20);
            }
            Check.equal(received, panel.getContent(), "navigation committed the provided source");
            panel.showSource();
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Replaces and then disposes an actual source dialog. / 실제 원문 보기 창을 교체한 뒤 폐기한다. */
                public void run() {
                    JDialog first = panel.dialog;
                    Check.isTrue(first != null && first.isShowing(), "the worker-thread request opened a window");
                    Check.equal(received, panel.original, "window factory receives the original before DOM edits");
                    panel.showSource();
                    Check.isFalse(first.isDisplayable(), "opening another source window disposes the first");
                    JDialog second = panel.dialog;
                    Check.isTrue(second != first && second.isShowing(), "replacement window shown");
                    panel.dispose();
                    Check.isFalse(second.isDisplayable(), "panel disposal closes its source window");
                }
            });
        } finally {
            panel.dispose();
        }
    }

    /** Rejects an already disposed panel. / 이미 폐기한 패널에서 원문 보기 요청을 거부한다.
     * @throws Exception on failure / 실패 시 */
    public void testDisposedRequest() throws Exception {
        final Panel panel = new Panel();
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Disposes the panel before making another request. / 패널을 폐기한 뒤 다시 원문 보기 창을 요청한다. */
            public void run() {
                panel.dispose();
                try {
                    panel.showSource();
                    Check.isTrue(false, "a disposed panel rejects a source request");
                } catch (IllegalStateException expected) {
                    Check.equal(null, panel.dialog, "no source dialog was created");
                }
            }
        });
    }

    /** Discards a queued request when disposal wins. / EDT에 대기 중인 요청보다 폐기가 먼저 실행되면 창을 만들지 않는다.
     * @throws Exception on failure / 실패 시 */
    public void testDisposalBeforeQueuedWindow() throws Exception {
        final Panel panel = new Panel();
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Queues the dialog creation from a caller outside the EDT. / EDT 바깥 호출자에서 원문 창 생성을 예약한다. */
            public void run() {
                Thread caller = new Thread(new Runnable() {
                    /** Requests a source window asynchronously. / 원문 보기 창을 비동기로 요청한다. */
                    public void run() {
                        panel.showSource();
                    }
                });
                caller.start();
                try {
                    caller.join(2000);
                    Check.isFalse(caller.isAlive(), "the source command returns while the EDT is occupied");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(e);
                } finally {
                    panel.dispose();
                }
            }
        });
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Checks that the queued operation had no visible effect. / 대기 중이던 작업이 창을 열지 않았는지 확인한다. */
            public void run() {
                Check.equal(null, panel.dialog, "a request queued before disposal never opens a window");
            }
        });
    }
}
