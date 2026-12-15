package html5test;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Frame;
import java.awt.GraphicsEnvironment;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.lang.reflect.Field;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.ConsoleEvent;
import org.duckdns.hjow.swingwebpanel.ConsoleListener;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.BrowserSession;
import org.duckdns.hjow.swingwebpanel.core.DevToolsEvaluation;
import org.duckdns.hjow.swingwebpanel.devtools.ConsoleValue;

/**
 * Opens the HTML5test site in a real SwingWebPanel (or in the desktop application) and writes the results the site displays.
 * The tool waits until the page shows its score, then reads the result table rows (<code>row-&lt;key&gt;</code>), the score and the
 * detected browser through the developer tools evaluation path, and writes them as UTF-8 files. Optional probe expressions are evaluated
 * in the same page afterwards so that a failed item can be checked against the browser's actual behaviour.
 * <p>
 * Usage: <code>Html5TestCheck --out DIR [--mode component|desktop] [--url URL] [--video] [--file-system] [--ua AGENT] [--timeout SECONDS]
 * [--probe FILE] [--home DIR]</code>. Exit code 0 when the score was read, 1 when the page failed or timed out, 2 for wrong arguments, 3 without a
 * display.
 * <p>
 * HTML5test 사이트를 실제 SwingWebPanel(또는 데스크톱 앱)에서 열고 사이트가 표시한 결과를 기록한다. 페이지가 점수를 보일 때까지 기다린 뒤
 * 개발자 도구 평가 경로로 결과 표의 행(<code>row-&lt;키&gt;</code>), 점수, 감지한 브라우저를 읽어 UTF-8 파일로 쓴다. 선택한 확인 식은 그 뒤 같은
 * 페이지에서 평가하므로 실패 항목을 브라우저의 실제 동작과 대조할 수 있다.
 * <p>
 * 사용법은 위와 같다. 점수를 읽으면 종료 코드 0, 페이지 실패·시간 초과는 1, 잘못된 인수는 2, 화면이 없으면 3 이다.
 */
public final class Html5TestCheck {
    /** Default test address. / 기본 시험 주소. */
    private static final String DEFAULT_URL = "https://html5test.co/";
    /** Characters fetched per evaluation chunk (ASCII after URI encoding). / 평가 한 번에 가져오는 문자 수(URI 인코딩한 ASCII). */
    private static final int CHUNK = 900;
    /** Poll interval while waiting for the score. / 점수를 기다리는 동안의 확인 간격. */
    private static final long POLL_MILLIS = 2000L;
    /** Maximum wait for a single evaluation. / 평가 하나를 기다리는 최대 시간. */
    private static final long EVAL_TIMEOUT_SECONDS = 120L;

    /**
     * Script that collects the displayed score, detected browser and result rows into <code>window.__h5r</code>.
     * <p>
     * 표시된 점수, 감지한 브라우저와 결과 행을 <code>window.__h5r</code> 에 모으는 스크립트.
     */
    private static final String COLLECT = "(function(){var o=[];var s=document.getElementById('score');"
            + "o.push('SCORE\\t'+(s?s.textContent.replace(/\\s+/g,' '):''));"
            + "o.push('UA\\t'+navigator.userAgent);"
            + "try{o.push('BROWSER\\t'+Browsers.toString());}catch(e){o.push('BROWSER\\t?');}"
            + "var heads=document.querySelectorAll('tr[id^=\"head-\"]');"
            + "for(var i=0;i<heads.length;i++){var h=heads[i];o.push('HEAD\\t'+h.id.substring(5)+'\\t'+h.textContent.replace(/\\s+/g,' '));}"
            + "var rows=document.querySelectorAll('tr[id^=\"row-\"]');"
            + "for(var i=0;i<rows.length;i++){var r=rows[i];var th=r.childNodes[0];var c=r.childNodes[1];"
            + "o.push('ROW\\t'+r.id.substring(4)+'\\t'+(r.className||'')+'\\t'+(c?c.textContent.replace(/\\s+/g,' '):'')"
            + "+'\\t'+(th?th.textContent.replace(/\\s+/g,' '):''));}"
            + "window.__h5r=encodeURIComponent(o.join('\\n'));return window.__h5r.length;})()";

    /** Utility class. / 유틸리티 클래스. */
    private Html5TestCheck() {
    }

    /**
     * Runs the check.
     * <p>
     * 확인을 실행한다.
     *
     * @param args command-line arguments described in the class comment / 클래스 설명의 명령행 인수
     * @throws Exception when interrupted / 인터럽트되면
     */
    public static void main(String[] args) throws Exception {
        String mode = "component";
        String url = DEFAULT_URL;
        String out = null;
        String probe = null;
        String home = null;
        String agent = null;
        boolean video = false;
        boolean fileSystem = false;
        long timeout = 900L;
        // 인수를 순서대로 읽는다.
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if ("--mode".equals(a) && i + 1 < args.length) {
                mode = args[++i];
            } else if ("--url".equals(a) && i + 1 < args.length) {
                url = args[++i];
            } else if ("--out".equals(a) && i + 1 < args.length) {
                out = args[++i];
            } else if ("--probe".equals(a) && i + 1 < args.length) {
                probe = args[++i];
            } else if ("--home".equals(a) && i + 1 < args.length) {
                home = args[++i];
            } else if ("--timeout".equals(a) && i + 1 < args.length) {
                timeout = Long.parseLong(args[++i]);
            } else if ("--ua".equals(a) && i + 1 < args.length) {
                agent = args[++i];
            } else if ("--video".equals(a)) {
                video = true;
            } else if ("--file-system".equals(a)) {
                fileSystem = true;
            } else {
                System.err.println("Unknown argument: " + a);
                usage();
                System.exit(2);
            }
        }
        if (out == null || (!"component".equals(mode) && !"desktop".equals(mode))) {
            usage();
            System.exit(2);
        }
        if (fileSystem && !"component".equals(mode)) { // 데스크톱 기본값 검사는 컴포넌트 설정에 의한 활성화와 구별한다.
            System.err.println("--file-system requires --mode component.");
            System.exit(2);
        }
        if (GraphicsEnvironment.isHeadless()) {
            System.err.println("A display is required.");
            System.exit(3);
        }
        File dir = new File(out);
        if (!dir.isDirectory() && !dir.mkdirs()) {
            System.err.println("Cannot create " + dir);
            System.exit(2);
        }
        int code = run(mode, url, dir, probe, home, agent, video, fileSystem, timeout);
        System.exit(code);
    }

    /** Prints the usage line. / 사용법을 출력한다. */
    private static void usage() {
        System.err.println("Usage: Html5TestCheck --out DIR [--mode component|desktop] [--url URL] [--video] [--file-system] [--ua AGENT]"
                + " [--timeout SECONDS] [--probe FILE] [--home DIR]");
    }

    /**
     * Opens the page, waits for the score and writes the reports.
     * <p>
     * 페이지를 열고 점수를 기다린 뒤 보고서를 쓴다.
     *
     * @param mode component or desktop / component 또는 desktop
     * @param url test address / 시험 주소
     * @param dir output directory / 출력 디렉터리
     * @param probe optional file of probe expressions, one per line / 한 줄에 하나씩 확인 식을 적은 선택 파일
     * @param home user home for the desktop settings / 데스크톱 설정에 쓸 사용자 홈
     * @param agent User-Agent for the component, or null for the default / 컴포넌트의 User-Agent, 기본값이면 null
     * @param video whether the component enables the optional video module / 컴포넌트에서 선택 비디오 모듈을 켤지 여부
     * @param fileSystem whether the component grants the FileSystem API / 컴포넌트에서 FileSystem API를 활성화할지 여부
     * @param timeout seconds to wait for the score / 점수를 기다릴 초
     * @return exit code / 종료 코드
     * @throws Exception when interrupted / 인터럽트되면
     */
    private static int run(String mode, final String url, File dir, String probe, String home, final String agent, final boolean video,
            final boolean fileSystem, long timeout)
            throws Exception {
        final Writer console = new OutputStreamWriter(new FileOutputStream(new File(dir, "console.txt")), "UTF-8");
        final ConsoleListener listener = new ConsoleListener() {
            /** Appends a console message. / 콘솔 메시지를 덧붙인다.
             * @param e console event / 콘솔 이벤트 */
            public void consoleMessage(ConsoleEvent e) {
                try {
                    synchronized (console) {
                        console.write(e.getLevel() + "\t" + e.getMessage() + "\t" + e.getScriptUrl() + ":" + e.getLineNumber() + "\n");
                        console.flush();
                    }
                } catch (IOException ignored) {
                    // 기록 실패는 확인 결과에 영향을 주지 않는다.
                }
            }
        };
        long started = System.currentTimeMillis();
        SwingWebPanel panel;
        if ("desktop".equals(mode)) {
            // 데스크톱 앱이 쓰는 사용자 홈을 시험 전용 경로로 바꿔 실제 설정을 건드리지 않는다.
            if (home != null) {
                new File(home).mkdirs();
                System.setProperty("user.home", new File(home).getAbsolutePath());
            }
            org.duckdns.hjow.swingwebpanel.desktopapp.Main.main(new String[] {url});
            panel = findPanel(url, 120000L);
            if (panel == null) {
                System.err.println("The desktop window did not open " + url);
                console.close();
                return 1;
            }
            final SwingWebPanel found = panel;
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Registers the console listener. / 콘솔 리스너를 등록한다. */
                public void run() {
                    found.addConsoleListener(listener);
                }
            });
        } else {
            final SwingWebPanel[] made = new SwingWebPanel[1];
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Builds the component window. / 컴포넌트 창을 만든다. */
                public void run() {
                    SwingWebPanel p = new SwingWebPanel();
                    p.addConsoleListener(listener);
                    String spec = System.getProperty("java.specification.version", "");
                    // Java 6·7 은 최신 TLS 가 없으므로 데스크톱 앱과 같이 선택 TLS 모듈을 쓴다.
                    if (("1.6".equals(spec) || "1.7".equals(spec)) && SwingWebPanel.isTls13ModuleAvailable()) {
                        p.setTls13ModuleEnabled(true);
                    }
                    if (agent != null) {
                        p.setUserAgent(agent);
                    }
                    if (video && SwingWebPanel.isVideoModuleAvailable()) {
                        p.setVideoModuleEnabled(true);
                    }
                    p.setFileSystemApiEnabled(fileSystem);
                    JFrame frame = new JFrame("html5test check");
                    frame.getContentPane().add(new JScrollPane(p), BorderLayout.CENTER);
                    frame.setSize(1100, 800);
                    frame.setVisible(true);
                    p.setPage(url);
                    made[0] = p;
                }
            });
            panel = made[0];
        }
        DevToolsEvaluation evaluation = new DevToolsEvaluation(session(panel));
        long deadline = started + timeout * 1000L;
        String state = "";
        // 점수가 표시되거나 시간이 다 될 때까지 기다린다.
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(POLL_MILLIS);
            state = evaluate(evaluation, "(document.getElementById('score')?document.getElementById('score').textContent:'')"
                    + "+'|'+document.readyState+'|'+(typeof Browsers)");
            if (state.indexOf("scores") >= 0) {
                break;
            }
        }
        long elapsed = (System.currentTimeMillis() - started) / 1000L;
        if (state.indexOf("scores") < 0) {
            write(new File(dir, "summary.txt"), "mode=" + mode + "\nurl=" + url + "\nresult=timeout after " + elapsed + "s\nlast=" + state + "\n");
            System.err.println("No score after " + elapsed + "s: " + state);
            console.close();
            return 1;
        }
        String report = fetch(evaluation, COLLECT, "window.__h5r");
        write(new File(dir, "report.tsv"), report);
        StringBuilder summary = new StringBuilder();
        summary.append("mode=").append(mode).append('\n');
        summary.append("url=").append(url).append('\n');
        summary.append("java=").append(System.getProperty("java.version")).append('\n');
        summary.append("fileSystem=").append(panel.isFileSystemApiEnabled()).append('\n');
        summary.append("seconds=").append(elapsed).append('\n');
        List<String> missing = new ArrayList<String>();
        String[] lines = report.split("\n");
        // 점수와 표시된 실패 행을 요약한다.
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.startsWith("SCORE\t") || line.startsWith("UA\t") || line.startsWith("BROWSER\t")) {
                summary.append(line).append('\n');
            } else if (line.startsWith("ROW\t") && line.indexOf("missing") >= 0) {
                missing.add(line);
            }
        }
        summary.append("missingRows=").append(missing.size()).append('\n');
        // 사이트가 지원하지 않는다고 표시한 행을 요약에 덧붙인다.
        for (int i = 0; i < missing.size(); i++) {
            summary.append(missing.get(i)).append('\n');
        }
        write(new File(dir, "summary.txt"), summary.toString());
        if (probe != null) {
            write(new File(dir, "probes.txt"), probes(evaluation, new File(probe)));
        }
        console.close();
        System.out.println(summary);
        return 0;
    }

    /**
     * Evaluates each non-empty line of a probe file and returns the labelled results.
     * <p>
     * 확인 파일의 비어 있지 않은 각 줄을 평가하고 레이블을 붙인 결과를 반환한다.
     *
     * @param evaluation page evaluator / 페이지 평가기
     * @param file UTF-8 file, lines starting with <code>#</code> are comments and <code>@wait N</code> sleeps N milliseconds / UTF-8 파일,
     *        <code>#</code> 로 시작하는 줄은 주석, <code>@wait N</code> 은 N 밀리초 기다림
     * @return probe output / 확인 출력
     * @throws Exception when reading or evaluation fails / 읽기나 평가가 실패하면
     */
    private static String probes(DevToolsEvaluation evaluation, File file) throws Exception {
        StringBuilder out = new StringBuilder();
        BufferedReader in = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"));
        try {
            String line;
            // 확인 식을 한 줄씩 평가한다.
            while ((line = in.readLine()) != null) {
                String expr = line.trim();
                if (expr.length() == 0 || expr.startsWith("#")) {
                    continue;
                }
                // "@wait 밀리초" 줄은 비동기 확인이 끝나도록 기다린다.
                if (expr.startsWith("@wait ")) {
                    Thread.sleep(Long.parseLong(expr.substring(6).trim()));
                    continue;
                }
                String value;
                try {
                    value = evaluate(evaluation, expr);
                } catch (Exception e) {
                    value = "<" + e + ">";
                }
                out.append(expr).append("\n  => ").append(value).append('\n');
            }
        } finally {
            in.close();
        }
        return out.toString();
    }

    /**
     * Runs a script that stores a URI-encoded string in a global, then reads it back in chunks and decodes it.
     * <p>
     * URI 인코딩한 문자열을 전역 변수에 저장하는 스크립트를 실행한 뒤 조각으로 읽어 디코딩한다.
     *
     * @param evaluation page evaluator / 페이지 평가기
     * @param script script returning the encoded length / 인코딩한 길이를 반환하는 스크립트
     * @param global global expression holding the encoded text / 인코딩한 글을 담은 전역 식
     * @return decoded text / 디코딩한 글
     * @throws Exception when evaluation fails / 평가가 실패하면
     */
    private static String fetch(DevToolsEvaluation evaluation, String script, String global) throws Exception {
        String length = evaluate(evaluation, script);
        int total;
        try {
            total = Integer.parseInt(length.trim());
        } catch (NumberFormatException e) {
            throw new IOException("Collection failed: " + length);
        }
        StringBuilder encoded = new StringBuilder(total);
        // 레이블 한도를 넘지 않도록 나눠 가져온다.
        for (int at = 0; at < total; at += CHUNK) {
            String part = evaluate(evaluation, global + ".substr(" + at + "," + CHUNK + ")");
            if (part.length() >= 2 && part.charAt(0) == '"' && part.charAt(part.length() - 1) == '"') {
                part = part.substring(1, part.length() - 1);
            }
            encoded.append(part);
        }
        return URLDecoder.decode(encoded.toString(), "UTF-8");
    }

    /**
     * Evaluates one expression in the top document and waits for its label.
     * <p>
     * 최상위 문서에서 식 하나를 평가하고 그 레이블을 기다린다.
     *
     * @param evaluation page evaluator / 페이지 평가기
     * @param expression expression / 식
     * @return result label, strings are quoted / 결과 레이블, 문자열은 따옴표로 감싼다
     * @throws Exception when the result does not arrive / 결과가 오지 않으면
     */
    private static String evaluate(final DevToolsEvaluation evaluation, final String expression) throws Exception {
        final CountDownLatch done = new CountDownLatch(1);
        final String[] result = new String[1];
        SwingUtilities.invokeAndWait(new Runnable() {
            /** Submits the expression on the event dispatch thread. / 이벤트 디스패치 스레드에서 식을 제출한다. */
            public void run() {
                List<DevToolsEvaluation.Target> targets = evaluation.targets();
                DevToolsEvaluation.Target top = targets.isEmpty() ? null : targets.get(0);
                evaluation.evaluate(top, expression, new DevToolsEvaluation.Result() {
                    /** Keeps the result label. / 결과 레이블을 보관한다.
                     * @param value console value / 콘솔 값 */
                    public void completed(ConsoleValue value) {
                        result[0] = value.label;
                        done.countDown();
                    }
                });
            }
        });
        if (!done.await(EVAL_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            throw new IOException("Evaluation timed out: " + expression);
        }
        return result[0];
    }

    /**
     * Reads the private browser session of a component for the developer tools evaluator.
     * <p>
     * 개발자 도구 평가기에 쓸 컴포넌트의 비공개 브라우저 세션을 읽는다.
     *
     * @param panel component / 컴포넌트
     * @return session / 세션
     * @throws Exception when the field cannot be read / 필드를 읽을 수 없으면
     */
    private static BrowserSession session(SwingWebPanel panel) throws Exception {
        Field field = SwingWebPanel.class.getDeclaredField("session");
        field.setAccessible(true);
        return (BrowserSession) field.get(panel);
    }

    /**
     * Searches the open windows for the component showing the test address.
     * <p>
     * 열린 창에서 시험 주소를 보이는 컴포넌트를 찾는다.
     *
     * @param url test address / 시험 주소
     * @param wait maximum wait in milliseconds / 최대 대기 밀리초
     * @return component or null / 컴포넌트 또는 null
     * @throws Exception when interrupted / 인터럽트되면
     */
    private static SwingWebPanel findPanel(final String url, long wait) throws Exception {
        long end = System.currentTimeMillis() + wait;
        final SwingWebPanel[] found = new SwingWebPanel[1];
        // 창과 탭이 만들어질 때까지 반복해서 찾는다.
        while (System.currentTimeMillis() < end && found[0] == null) {
            Thread.sleep(500L);
            SwingUtilities.invokeAndWait(new Runnable() {
                /** Walks every frame on the event dispatch thread. / 이벤트 디스패치 스레드에서 모든 창을 순회한다. */
                public void run() {
                    Frame[] frames = Frame.getFrames();
                    // 시험 주소를 보이는 컴포넌트를 찾을 때까지 창을 차례로 살핀다.
                    for (int i = 0; i < frames.length && found[0] == null; i++) {
                        found[0] = search(frames[i]);
                    }
                }
            });
        }
        return found[0];
    }

    /**
     * Returns the first SwingWebPanel inside a container.
     * <p>
     * 컨테이너 안의 첫 SwingWebPanel 을 반환한다.
     *
     * @param c container / 컨테이너
     * @return component or null / 컴포넌트 또는 null
     */
    private static SwingWebPanel search(Container c) {
        Component[] children = c.getComponents();
        // 자식을 깊이 우선으로 살핀다.
        for (int i = 0; i < children.length; i++) {
            if (children[i] instanceof SwingWebPanel) {
                return (SwingWebPanel) children[i];
            }
            if (children[i] instanceof Container) {
                SwingWebPanel inner = search((Container) children[i]);
                if (inner != null) {
                    return inner;
                }
            }
        }
        return null;
    }

    /**
     * Writes UTF-8 text.
     * <p>
     * UTF-8 글을 쓴다.
     *
     * @param file destination / 대상 파일
     * @param text content / 내용
     * @throws IOException when writing fails / 쓰기가 실패하면
     */
    private static void write(File file, String text) throws IOException {
        Writer w = new OutputStreamWriter(new FileOutputStream(file), "UTF-8");
        try {
            w.write(text);
        } finally {
            w.close();
        }
    }
}
