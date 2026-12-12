package uicheck;

import java.awt.Point;
import java.awt.Robot;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DragGestureEvent;
import java.awt.dnd.DragGestureListener;
import java.awt.dnd.DragSource;
import java.awt.dnd.DragSourceAdapter;
import java.awt.dnd.DragSourceDropEvent;
import java.awt.event.InputEvent;
import java.io.File;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JWindow;
import javax.swing.SwingUtilities;

/** Drives a real AWT file drag from a utility window into the test page. / 보조 창에서 시험 페이지로 실제 AWT 파일 드래그를 실행한다. */
final class FileDrag implements Transferable, DragGestureListener {
    /** File the tool is explicitly asked to drag. / 도구에 끌도록 명시한 파일. */
    private final File file;
    /** Signals that the native operation finished. / 네이티브 동작이 끝났음을 알린다. */
    private final CountDownLatch finished = new CountDownLatch(1);
    /** Whether the platform reported success. / 플랫폼이 성공을 알렸는지 여부. */
    private boolean success;

    /** Creates a single-file drag source. / 단일 파일의 드래그 출처를 만든다.
     * @param file offered file / 제공하는 파일 */
    private FileDrag(File file) {
        this.file = file;
    }

    /** Supplies the AWT file-list format. / AWT 파일 목록 형식을 제공한다.
     * @return the supported formats / 지원하는 형식 */
    public DataFlavor[] getTransferDataFlavors() {
        return new DataFlavor[] { DataFlavor.javaFileListFlavor };
    }

    /** Checks the requested transfer format. / 요청한 전송 형식을 확인한다.
     * @param flavor requested format / 요청 형식
     * @return true for files / 파일이면 true */
    public boolean isDataFlavorSupported(DataFlavor flavor) {
        return DataFlavor.javaFileListFlavor.equals(flavor);
    }

    /** Supplies the chosen file to the native transfer. / 네이티브 전송에 선택한 파일을 제공한다.
     * @param flavor requested format / 요청 형식
     * @return the one-file list / 파일 하나의 목록
     * @throws UnsupportedFlavorException for any other format / 다른 형식이면 발생 */
    public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
        if (!isDataFlavorSupported(flavor)) {
            throw new UnsupportedFlavorException(flavor);
        }
        return Collections.singletonList(file);
    }

    /** Starts an AWT native drag in response to real pointer movement. / 실제 포인터 움직임에 반응해 AWT 네이티브 드래그를 시작한다.
     * @param event detected gesture / 감지한 드래그 */
    public void dragGestureRecognized(DragGestureEvent event) {
        event.startDrag(DragSource.DefaultCopyDrop, this, new DragSourceAdapter() {
            /** Records native completion. / 네이티브 완료를 기록한다.
             * @param result the platform result / 플랫폼 결과 */
            public void dragDropEnd(DragSourceDropEvent result) {
                success = result.getDropSuccess() && result.getDropAction() == DnDConstants.ACTION_COPY;
                finished.countDown();
            }
        });
    }

    /** Offers a file in a small source window and drags it to a page point. / 작은 출처 창에서 파일을 제공해 페이지의 한 점으로 끈다.
     * @param owner browser window / 브라우저 창
     * @param robot native input driver / 네이티브 입력을 만드는 Robot
     * @param file file to offer / 제공하는 파일
     * @param destination target screen point / 대상 화면 좌표
     * @throws Exception on failure or a rejected platform transfer / 실패하거나 플랫폼 전송이 거절되면 발생 */
    static void drop(final JFrame owner, Robot robot, File file, final Point destination) throws Exception {
        if (!file.isFile()) {
            throw new IllegalArgumentException("File does not exist: " + file);
        }
        final FileDrag drag = new FileDrag(file);
        final JWindow[] source = new JWindow[1];
        final Point start = new Point();
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Places the source away from the destination within the browser. / 브라우저 안에서 대상과 겹치지 않게 출처를 놓는다. */
            public void run() {
                JWindow window = new JWindow(owner);
                source[0] = window;
                JLabel label = new JLabel("Drag file", JLabel.CENTER);
                window.add(label);
                window.setSize(130, 44);
                Point origin = owner.getRootPane().getLocationOnScreen();
                int right = origin.x + owner.getRootPane().getWidth() - 146;
                int left = origin.x + 16;
                int x = Math.abs(destination.x - right) > Math.abs(destination.x - left) ? right : left;
                window.setLocation(x, origin.y + 80);
                DragSource.getDefaultDragSource().createDefaultDragGestureRecognizer(label, DnDConstants.ACTION_COPY, drag);
                window.setVisible(true);
                Point position = label.getLocationOnScreen();
                start.setLocation(position.x + label.getWidth() / 2, position.y + label.getHeight() / 2);
            }
        });
        try {
            robot.mouseMove(start.x, start.y);
            robot.waitForIdle();
            robot.mousePress(InputEvent.BUTTON1_MASK);
            try {
                // 드래그를 실제 마우스로 여러 점을 거쳐 진행하고 위에서 잠시 머문다.
                for (int i = 1; i <= 16; i++) {
                    robot.mouseMove(start.x + (destination.x - start.x) * i / 16, start.y + (destination.y - start.y) * i / 16);
                    Thread.sleep(35);
                }
                Thread.sleep(400);
            } finally {
                robot.mouseRelease(InputEvent.BUTTON1_MASK);
            }
            if (!drag.finished.await(8, TimeUnit.SECONDS) || !drag.success) {
                throw new IllegalStateException("Native file drag did not finish with a copy");
            }
            System.out.println("[drop-file] " + file.getName() + " copied to " + destination.x + "," + destination.y);
        } finally {
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Closes the source window. / 출처 창을 닫는다. */
                public void run() {
                    source[0].dispose();
                }
            });
        }
    }
}
