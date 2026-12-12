package org.duckdns.hjow.swingwebpanel.core;

import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetDropEvent;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.io.InterruptedIOException;
import java.util.Arrays;
import java.util.List;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.FileReadLimits;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.EditingFixture.Panel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.dom.html.FileEntry;
import org.duckdns.hjow.swingwebpanel.testing.Block;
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

    /** Tests file types and bytes in a web drop, then verifies the protected views and canceled form default. / 웹 드롭의 파일 종류와 바이트, 보호된 뷰와 취소된 폼 기본 동작을 검증한다.
     * @throws Exception if a test step fails / 시험 절차 실패 시 */
    public void testWebDropAndProtection() throws Exception {
        Panel panel = EditingFixture.create(480, 340);
        try {
            if (GraphicsEnvironment.isHeadless()) {
                Check.skip("AWT drop targets need a display");
            }
            File a = file("swingwebpanel-web-drop");
            List<File> files = Arrays.asList(a);
            String body = "<div id=ed>fixture</div><div id=zone>Drop here</div><div id=other>No drops</div>"
                    + "<input type=file id=cancel><input type=file id=detached>";
            String script = "var zone=document.getElementById('zone'), cancel=document.getElementById('cancel');"
                    + "document.addEventListener('dragstart',function(){put('source','dragstart');});"
                    + "document.addEventListener('dragend',function(){put('source','dragend');});"
                    + "function protectedView(e){var d=e.dataTransfer,i=d.items[0];"
                    + "put(e.type,[e.isTrusted,d.types.join(),d.files.length,i.kind,i.getAsFile()===null,d.getData('text/plain')].join('|'));}"
                    + "zone.addEventListener('dragenter',protectedView);"
                    + "zone.addEventListener('dragover',function(e){protectedView(e);e.preventDefault();});"
                    + "document.getElementById('other').addEventListener('dragleave',function(){put('rejected','leave');});"
                    + "zone.addEventListener('drop',function(e){e.preventDefault();"
                    + "var d=e.dataTransfer,l=d.files,i=d.items[0],f=i.getAsFile();"
                    + "d.setData('text/plain','new value');"
                    + "put('drop',[e.isTrusted,d.types.join(),f instanceof File,l[0]===f,i.type,f.name,f.size,d.getData('text/plain')].join('|'));"
                    + "Promise.resolve().then(function(){put('expired',[d.types.length,l.length,i.kind,i.getAsFile()===null].join('|'));"
                    + "return f.slice(-1).text();}).then(function(value){put('content',value);});});"
                    + "document.getElementById('detached').addEventListener('dragover',function(e){e.target.remove();});"
                    + "cancel.addEventListener('drop',function(e){e.preventDefault();put('canceled','yes');});"
                    + "document.addEventListener('change',function(e){put('changed',e.target.id);});";
            EditingFixture.open(panel, EditingFixture.pageWith(body, script));
            drop(panel, "other", files);
            EditingFixture.await(panel, "rejected", "leave");
            drop(panel, "cancel", files);
            EditingFixture.await(panel, "canceled", "yes");
            drop(panel, "detached", files);
            drop(panel, "zone", files);
            EditingFixture.await(panel, "content", "x");
            Check.equal("true|Files|0|file|true|", EditingFixture.stored(panel, "dragenter"), "protected dragenter");
            Check.equal("true|Files|0|file|true|", EditingFixture.stored(panel, "dragover"), "protected dragover");
            Check.equal("true|Files|true|true|text/plain|" + a.getName() + "|1|", EditingFixture.stored(panel, "drop"), "drop file metadata");
            Check.equal("0|0||true", EditingFixture.stored(panel, "expired"), "transfer detached before microtasks");
            Check.equal("", EditingFixture.stored(panel, "source"), "no in-page source events");
            Check.equal("", EditingFixture.stored(panel, "changed"), "prevented and detached file controls did not change");
        } finally {
            EditingFixture.close(panel);
        }
    }

    /** Exercises an iframe and a navigation started during dragover. / iframe과 dragover 중 시작한 탐색을 검증한다.
     * @throws Exception if a test step fails / 시험 절차 실패 시 */
    public void testFrameDropDoesNotFollowNavigation() throws Exception {
        Panel panel = EditingFixture.create(480, 340);
        try {
            if (GraphicsEnvironment.isHeadless()) {
                Check.skip("AWT drop targets need a display");
            }
            File dropped = file("swingwebpanel-frame-drop");
            String body = "<div id=ed>fixture</div><iframe id=frame style='width:200px;height:100px' srcdoc=\""
                    + "<div style='height:90px;background:#18a030' ondragover='event.preventDefault()' "
                    + "ondrop='sessionStorage.setItem(&amp;quot;frameDrop&amp;quot;, event.dataTransfer.files[0].name)'>Frame</div>\"></iframe>"
                    + "<div id=nav>Changing page</div>";
            String script = "var nav=document.getElementById('nav');"
                    + "nav.addEventListener('dragover',function(e){e.preventDefault();put('leaving','yes');location.assign('about:blank');});"
                    + "nav.addEventListener('drop',function(){put('stale','dropped');});";
            EditingFixture.open(panel, EditingFixture.pageWith(body, script));
            FrameTestSupport.awaitPixel(panel, (int) EditingFixture.midX(panel, "frame"), (int) EditingFixture.midY(panel, "frame"),
                    0x18a030, "the iframe drop target is rendered");
            drop(panel, "frame", Arrays.asList(dropped));
            EditingFixture.await(panel, "frameDrop", dropped.getName());
            drop(panel, "nav", Arrays.asList(dropped));
            EditingFixture.await(panel, "leaving", "yes");
            long deadline = System.currentTimeMillis() + EditingFixture.WAIT_MS;
            // 이전 페이지의 진행률이 100일 수 있으므로 실제 주소가 바뀔 때까지 기다린다.
            while (!"about:blank".equals(panel.getPage()) && System.currentTimeMillis() < deadline) {
                Thread.sleep(10);
            }
            Check.equal("about:blank", panel.getPage(), "dragover navigated away");
            Check.equal("", EditingFixture.stored(panel, "stale"), "departing document received no drop");
        } finally {
            EditingFixture.close(panel);
        }
    }

    /** Checks the reading budget and ordinary-file restriction without allocating large fixtures. / 큰 시험 파일 없이 읽기 한도와 일반 파일 제한을 검증한다.
     * @throws Exception if fixture generation fails / 시험 파일 생성 실패 시 */
    public void testFileReadingBudget() throws Exception {
        File a = file("swingwebpanel-reader-a");
        File b = file("swingwebpanel-reader-b");
        List<FileEntry> selected = PageFormHost.readFiles(Arrays.asList(a.getParentFile(), a, b), true, 1, 1);
        Check.equal(1, selected.size(), "skip the directory and stop adding bytes at the budget");
        Check.equal(a.getName(), selected.get(0).getName(), "first readable file");
        Check.equal(0, PageFormHost.readFiles(Arrays.asList(b), true, 1, 0).size(), "skip files larger than the budget");
    }

    /** Captures a file larger than a constrained test heap and reads only a range after its source changes. / 제한된 시험 힙보다 큰 파일을 확보하고 원본을 바꾼 뒤 일부만 읽는다.
     * @throws Exception if fixture generation or capture fails / 시험 자료 작성이나 파일 읽기에 실패하면 발생 */
    public void testFileSnapshotKeepsSelectedBytes() throws Exception {
        File source = file("swingwebpanel-reader-large");
        long length = 48L * 1024 * 1024;
        long mark = length - 2;
        FileEntry selected;
        RandomAccessFile original = new RandomAccessFile(source, "rw");
        try {
            original.setLength(length);
            original.seek(mark);
            original.writeByte('a');
            original.writeByte('b');
            selected = PageFormHost.readFiles(Arrays.asList(source), false, length, length).get(0);
            original.setLength(0);
        } finally {
            original.close();
        }
        Check.isTrue(source.delete(), "the original file can be removed independently");
        Check.equal(length, selected.getSize(), "captured size");
        Check.isTrue(Arrays.equals(new byte[] {'a', 'b'}, selected.readBytes(mark, 2)), "captured bytes survive source modification and deletion");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        selected.writeTo(bytes, mark - 1, 2);
        selected.writeTo(bytes, length, 0);
        Check.isTrue(Arrays.equals(new byte[] {0, 'a'}, bytes.toByteArray()), "streaming reads the selected range only");
        try {
            selected.writeTo(bytes, mark, Long.MAX_VALUE);
            Check.fail("the full range must fit in the file");
        } catch (IndexOutOfBoundsException expected) {
            Check.equal(2, bytes.size(), "the rejected range writes nothing");
        }
        try {
            selected.writeTo(new OutputStream() {
                /** Simulates a connection failure on the first byte. / 첫 바이트 전송에서 연결 실패를 재현한다.
                 * @param value byte to send / 전송할 바이트
                 * @throws IOException always / 항상 발생 */
                public void write(int value) throws IOException {
                    throw new IOException("test destination failed");
                }
            }, mark, 2);
            Check.fail("the output failure must propagate");
        } catch (IOException expected) {
            Check.equal("test destination failed", expected.getMessage(), "destination failure is preserved");
        }
        bytes.reset();
        selected.writeTo(bytes, mark, 2);
        Check.isTrue(Arrays.equals(new byte[] {'a', 'b'}, bytes.toByteArray()), "the snapshot can be reopened after an output failure");
        bytes.reset();
        new FileEntry("memory.txt", "text/plain", 0, new byte[] {'z', 'a', 'b', 'z'}).writeTo(bytes, 1, 2);
        Check.isTrue(Arrays.equals(new byte[] {'a', 'b'}, bytes.toByteArray()), "the same range contract applies to in-memory files");
    }

    /** Keeps independent selections and aborts an interrupted copy. / 독립적인 선택을 보관하며 인터럽트된 복사를 중단한다.
     * @throws Exception if fixture generation or capture fails / 시험 자료 작성이나 파일 읽기에 실패하면 발생 */
    public void testFileSnapshotsAreIndependentAndInterruptible() throws Exception {
        File source = file("swingwebpanel-reader-interrupted");
        FileEntry first = FileEntry.capture(source, 1);
        FileOutputStream rewritten = new FileOutputStream(source);
        try {
            rewritten.write('y');
        } finally {
            rewritten.close();
        }
        FileEntry second = FileEntry.capture(source, 1);
        Check.isTrue(Arrays.equals(new byte[] {'x'}, first.getContent()), "the first selection holds its own bytes");
        Check.isTrue(Arrays.equals(new byte[] {'y'}, second.getContent()), "a later selection gets the new bytes");
        try {
            Thread.currentThread().interrupt();
            FileEntry.capture(source, 1);
            Check.fail("an interrupted copy must not publish a snapshot");
        } catch (InterruptedIOException expected) {
            Check.isTrue(Thread.currentThread().isInterrupted(), "the interruption is propagated");
        } finally {
            Thread.interrupted();
        }
    }

    /** Applies the file and drop limits independently with exact-byte fixtures. / 정확한 바이트 크기의 자료로 파일 한도와 드롭 한도를 독립 적용한다.
     * @throws Exception if dispatch or capture fails / 전달이나 파일 읽기에 실패하면 발생 */
    public void testConfiguredFileAndDropLimits() throws Exception {
        Panel panel = EditingFixture.create(480, 340);
        try {
            if (GraphicsEnvironment.isHeadless()) {
                Check.skip("AWT drop targets need a display");
            }
            File a = file("swingwebpanel-limit-a");
            File b = file("swingwebpanel-limit-b");
            File large = file("swingwebpanel-limit-large");
            FileOutputStream extra = new FileOutputStream(large, true);
            try {
                extra.write('2');
            } finally {
                extra.close();
            }
            String body = "<div id=ed>fixture</div><input type=file id=multi multiple>";
            String script = "document.getElementById('multi').addEventListener('change',function(e){"
                    + "put('chosen',Array.prototype.map.call(e.target.files,function(f){return f.name;}).join(','));});";
            EditingFixture.open(panel, EditingFixture.pageWith(body, script));
            List<File> files = Arrays.asList(large, a, b);
            panel.setFileReadLimits(new FileReadLimits(1, 1));
            drop(panel, "multi", files);
            EditingFixture.await(panel, "chosen", a.getName());
            panel.setFileReadLimits(new FileReadLimits(2, 3));
            drop(panel, "multi", files);
            EditingFixture.await(panel, "chosen", large.getName() + "," + a.getName());
        } finally {
            EditingFixture.close(panel);
        }
    }

    /** Checks default, invalid, per-component and disposal semantics of the public setting. / 공개 설정의 기본값, 잘못된 값, 컴포넌트 독립 적용 및 폐기를 검증한다. */
    public void testPublicFileReadLimits() {
        final SwingWebPanel first = new SwingWebPanel();
        SwingWebPanel second = new SwingWebPanel();
        try {
            Check.equal(64L * 1024 * 1024, first.getFileReadLimits().getMaxFileBytes(), "default file limit");
            Check.equal(64L * 1024 * 1024, first.getFileReadLimits().getMaxDropBytes(), "default drop limit");
            first.setFileReadLimits(new FileReadLimits(Long.MAX_VALUE, 7));
            Check.equal(new FileReadLimits(Long.MAX_VALUE, 7), first.getFileReadLimits(), "independently set both limits");
            Check.equal(FileReadLimits.DEFAULT, second.getFileReadLimits(), "second component retains its setting");
            Check.throwsException(IllegalArgumentException.class, new Block() {
                /** Sets a null policy. / null 정책을 지정한다. */
                public void run() {
                    first.setFileReadLimits(null);
                }
            }, "reject missing limits");
            Check.throwsException(IllegalArgumentException.class, new Block() {
                /** Creates an invalid pair. / 유효하지 않은 한도 쌍을 만든다. */
                public void run() {
                    new FileReadLimits(1, 0);
                }
            }, "reject zero aggregate limit");
            first.clean();
            Check.equal(7L, first.getFileReadLimits().getMaxDropBytes(), "clean preserves the setting");
            first.resetFileReadLimits();
            Check.equal(FileReadLimits.DEFAULT, first.getFileReadLimits(), "restore defaults");
        } finally {
            first.dispose();
            second.dispose();
        }
        Check.throwsException(IllegalStateException.class, new Block() {
            /** Tries to restore settings after disposal. / 폐기 후 설정을 복원하려 시도한다. */
            public void run() {
                first.resetFileReadLimits();
            }
        }, "reject changes after disposal");
    }
}
