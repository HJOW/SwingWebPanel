package org.duckdns.hjow.swingwebpanel.core;

import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetDropEvent;
import java.io.File;
import java.io.FileOutputStream;
import java.util.Arrays;
import java.util.List;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.core.EditingFixture.Panel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Exercises the native file drop boundary and the document that receives the selection. / 네이티브 파일 드롭 경계와 선택을 받는 문서를 검증한다. */
public class NativeFileDropTest {
    /** Creates the test suite. / 시험 스위트를 만든다. */
    public NativeFileDropTest() {
    }

    /** A platform-shaped drop with a controlled transfer and completion response. / 제어 가능한 전송과 완료 응답을 갖춘 플랫폼 형식의 드롭. */
    private static final class Drop extends DropTargetDropEvent implements Transferable {
        /** Serialization identifier. / 직렬화 식별자. */
        private static final long serialVersionUID = 1L;
        /** Paths offered by the platform. / 플랫폼에서 제공한 경로. */
        private final List<File> paths;
        /** Whether the target accepted the transfer. / 대상이 전송을 수락했는지 여부. */
        private boolean completed;

        /** Constructs a copy transfer. / 복사 전송을 만든다.
         * @param target native target / 네이티브 대상
         * @param point component position / 컴포넌트 위치
         * @param paths offered paths / 제공한 경로 */
        Drop(DropTarget target, Point point, List<File> paths) {
            super(target.getDropTargetContext(), point, DnDConstants.ACTION_COPY, DnDConstants.ACTION_COPY);
            this.paths = paths;
        }

        /** Returns the offered formats. / 제공한 형식을 반환한다.
         * @return the file list format / 파일 목록 형식 */
        public DataFlavor[] getTransferDataFlavors() {
            return new DataFlavor[] { DataFlavor.javaFileListFlavor };
        }

        /** Checks the offered format. / 제공 형식과 일치하는지 확인한다.
         * @param flavor format to check / 검사할 형식
         * @return true for file lists / 파일 목록이면 true */
        public boolean isDataFlavorSupported(DataFlavor flavor) {
            return DataFlavor.javaFileListFlavor.equals(flavor);
        }

        /** Returns the selected file list. / 선택한 파일 목록을 반환한다.
         * @param flavor requested format / 요청 형식
         * @return the paths / 파일 경로
         * @throws UnsupportedFlavorException for any other format / 다른 형식이면 발생 */
        public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
            if (!isDataFlavorSupported(flavor)) {
                throw new UnsupportedFlavorException(flavor);
            }
            return paths;
        }

        /** Returns this test transfer. / 이 시험의 전송을 반환한다.
         * @return the transfer / 전송 객체 */
        public Transferable getTransferable() {
            return this;
        }

        /** Checks that the original source will never be moved. / 원래 파일을 이동하지 않는지 확인한다.
         * @param action selected action / 선택한 동작 */
        public void acceptDrop(int action) {
            Check.equal(DnDConstants.ACTION_COPY, action, "native action");
        }

        /** Records whether the reference transfer completed. / 파일 참조 전송의 완료 여부를 기록한다.
         * @param success transfer result / 전송 결과 */
        public void dropComplete(boolean success) {
            completed = success;
        }
    }

    /** Creates a temporary file with one byte. / 한 바이트를 넣은 임시 파일을 만든다.
     * @param tag temporary filename prefix / 임시 파일 이름의 접두어
     * @return the file / 파일
     * @throws Exception on write failure / 쓰기 실패 시 */
    private static File file(String tag) throws Exception {
        File file = File.createTempFile(tag, ".txt");
        file.deleteOnExit();
        FileOutputStream out = new FileOutputStream(file);
        try {
            out.write('x');
        } finally {
            out.close();
        }
        return file;
    }

    /** Sends the file list through the installed target. / 설치된 대상에 파일 목록을 전달한다.
     * @param panel receiving panel / 받는 패널
     * @param id target element ID / 대상 요소 ID
     * @param files files offered by the platform / 플랫폼이 제공한 파일
     * @throws Exception if dispatch fails / 전달 실패 시 */
    private static void drop(final Panel panel, String id, List<File> files) throws Exception {
        Point point = new Point((int) EditingFixture.midX(panel, id), (int) EditingFixture.midY(panel, id));
        final DropTarget target = panel.getDropTarget();
        final Drop event = new Drop(target, point, files);
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Sends the drop as if called by the toolkit. / 툴킷이 호출한 것처럼 드롭을 보낸다. */
            public void run() {
                target.drop(event);
            }
        });
        Check.isTrue(event.completed, "AWT received the file paths");
    }

    /** Selects single and multiple files, ignores disabled targets and sends bytes only after submit. / 단일·다중 파일 선택, 비활성 대상 무시, 제출 후 바이트 전송을 확인한다.
     * @throws Exception if a test step fails / 시험 절차 실패 시 */
    public void testNativeDropIntoFileInputs() throws Exception {
        Panel panel = EditingFixture.create(480, 340);
        TestHttpServer receiver = new TestHttpServer();
        try {
            if (GraphicsEnvironment.isHeadless()) {
                Check.equal(null, panel.getDropTarget(), "headless mode has no AWT target");
                return;
            }
            receiver.start();
            receiver.routeFixed("/receive", TestHttpServer.Response.html("<p>Uploaded</p>"));
            File a = file("swingwebpanel-drop-a");
            File b = file("swingwebpanel-drop-b");
            List<File> files = Arrays.asList(a, b);
            String body = "<div id=ed>fixture</div><form method=post enctype='multipart/form-data' action='" + receiver.url("/receive")
                    + "'><input id=one type=file name=one style='display:block;height:28px'>"
                    + "<input id=multi type=file name=multi multiple style='display:block;height:28px'>"
                    + "<fieldset disabled><input id=disabled type=file style='display:block;height:28px'></fieldset>"
                    + "<button id=send>Send</button></form>";
            String script = "function seen(e) { var t=e.target; if(t.type==='file') put(t.id+e.type,"
                    + " e.isTrusted+'|'+Array.prototype.map.call(t.files,function(f){return f.name;}).join(',')); }"
                    + " document.addEventListener('input',seen); document.addEventListener('change',seen);";
            EditingFixture.open(panel, EditingFixture.pageWith(body, script));
            drop(panel, "disabled", files);
            drop(panel, "one", files);
            EditingFixture.await(panel, "onechange", "true|" + a.getName());
            Check.equal("true|" + a.getName(), EditingFixture.stored(panel, "oneinput"), "single input");
            drop(panel, "multi", files);
            EditingFixture.await(panel, "multichange", "true|" + a.getName() + "," + b.getName());
            Check.equal("true|" + a.getName() + "," + b.getName(), EditingFixture.stored(panel, "multiinput"), "multiple input");
            Check.equal("", EditingFixture.stored(panel, "disabledchange"), "file input in disabled fieldset");
            Check.equal(0, receiver.count("/receive"), "no upload before submit");
            FrameTestSupport.click(panel, (int) EditingFixture.midX(panel, "send"), (int) EditingFixture.midY(panel, "send"));
            Check.isTrue(receiver.awaitRequests(1, EditingFixture.WAIT_MS), "upload request");
            TestHttpServer.Request request = receiver.last("/receive");
            Check.isTrue(request != null, "upload endpoint received a request");
            String sent = new String(request.body, "ISO-8859-1");
            Check.contains(sent, "name=\"multi\"; filename=\"" + b.getName() + "\"", "multipart filename");
            Check.contains(sent, "\r\n\r\nx\r\n", "multipart bytes");
            Check.isTrue(a.exists() && b.exists(), "source files still exist");
        } finally {
            receiver.stop();
            EditingFixture.close(panel);
        }
    }
}
