package canvasbench;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.ConsoleEvent;
import org.duckdns.hjow.swingwebpanel.ConsoleListener;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;

/**
 * Runs a page with an animation loop in a real component without a window and reads what its harness prints
 * (plan item P67-01).
 * <p>
 * 애니메이션 반복이 있는 페이지를 창 없는 실제 컴포넌트에서 실행하고 페이지의 측정 코드가 출력한 값을 읽는다(계획 항목 P67-01).
 */
final class PageBench implements ConsoleListener {

    /**
     * Prefix of the harness messages.
     * <p>
     * 측정 코드가 내는 메시지의 접두사.
     */
    private static final String PREFIX = "canvasbench ";

    /**
     * Released by the result message.
     * <p>
     * 결과 메시지가 여는 걸쇠.
     */
    private final CountDownLatch finished = new CountDownLatch(1);

    /**
     * The result line of the page.
     * <p>
     * 페이지의 결과 줄.
     */
    private volatile String result;

    /**
     * The component.
     * <p>
     * 컴포넌트.
     */
    private SwingWebPanel panel;

    /**
     * Creates the runner.
     * <p>
     * 실행기를 만든다.
     */
    private PageBench() {
    }

    /**
     * Receives the messages of the page.
     * <p>
     * 페이지의 메시지를 받는다.
     *
     * @param e the message / 메시지
     */
    public void consoleMessage(ConsoleEvent e) {
        String text = e.getMessage();
        if (text.startsWith(PREFIX)) {
            result = text.substring(PREFIX.length());
            finished.countDown();
        } else {
            System.out.println("console|" + text);
        }
    }

    /**
     * Reads a UTF-8 file.
     * <p>
     * UTF-8 파일을 읽는다.
     *
     * @param file the file / 파일
     * @return the text / 내용
     * @throws IOException if it cannot be read / 읽을 수 없으면
     */
    private static String read(File file) throws IOException {
        Reader in = new InputStreamReader(new FileInputStream(file), "UTF-8");
        try {
            StringBuilder text = new StringBuilder();
            char[] buffer = new char[4096];
            int n;
            // 파일 끝까지 읽는다.
            while ((n = in.read(buffer)) > 0) {
                text.append(buffer, 0, n);
            }
            return text.toString();
        } finally {
            in.close();
        }
    }

    /**
     * Measures one page.
     * <p>
     * 페이지 하나를 잰다.
     *
     * @param dir    directory of the pages / 페이지 디렉터리
     * @param name   page name without the extension / 확장자를 뺀 페이지 이름
     * @param frames number of measured frames / 재는 프레임 수
     * @return true if the page finished / 페이지가 끝났으면 true
     * @throws Exception on failure / 실패 시
     */
    static boolean run(File dir, String name, int frames) throws Exception {
        final PageBench bench = new PageBench();
        final String html = read(new File(dir, name + ".html")).replace("/*HARNESS*/", read(new File(dir, "harness.js")))
                .replace("%FRAMES%", Integer.toString(frames));
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Creates the component and shows the page. / 컴포넌트를 만들고 페이지를 표시한다. */
            public void run() {
                bench.panel = new SwingWebPanel();
                bench.panel.setSize(1280, 720);
                bench.panel.addConsoleListener(bench);
                bench.panel.setContent(html, "text/html");
            }
        });
        boolean ok = false;
        try {
            if (bench.finished.await(400, TimeUnit.SECONDS)) {
                System.out.println("page|" + name + "|frames=" + frames + "|" + bench.result);
                ok = true;
            }
            if (!ok) {
                System.out.println("page|" + name + "|error=timeout");
            }
        } finally {
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Disposes the component. / 컴포넌트를 폐기한다. */
                public void run() {
                    bench.panel.dispose();
                }
            });
        }
        return ok;
    }
}
