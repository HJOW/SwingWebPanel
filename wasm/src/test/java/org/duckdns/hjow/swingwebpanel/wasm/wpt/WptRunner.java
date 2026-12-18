package org.duckdns.hjow.swingwebpanel.wasm.wpt;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.duckdns.hjow.swingwebpanel.ConsoleEvent;
import org.duckdns.hjow.swingwebpanel.ConsoleListener;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;

/**
 * Runs the pinned WPT WebAssembly tests in real {@link SwingWebPanel} windows and
 * dedicated workers with WPT's own {@code testharness.js}. Every applicable test
 * that does not pass must be listed in {@code /wpt/expected-failures.txt}.
 * <p>
 * 고정한 WPT WebAssembly 시험을 실제 {@link SwingWebPanel} 창과 전용 작업자에서 WPT 의
 * {@code testharness.js} 로 실행한다. 통과하지 못한 적용 시험은
 * {@code /wpt/expected-failures.txt} 에 있어야 한다.
 * <p>
 * 사용법: {@code WptRunner <wptRoot> <report file> [path filter]}
 */
public final class WptRunner {
    /** Longest wait for a normal test page. / 일반 시험 페이지의 최대 대기 시간. */
    private static final long NORMAL_TIMEOUT = 30000L;
    /** Longest wait for a page declaring a long timeout. / 긴 제한 시간을 선언한 페이지의 최대 대기 시간. */
    private static final long LONG_TIMEOUT = 90000L;
    /** testharness names of test statuses. / testharness 의 시험 상태 이름. */
    private static final String[] STATUS = { "PASS", "FAIL", "TIMEOUT", "NOTRUN", "PRECONDITION_FAILED" };

    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WptRunner() {
    }

    /** One page to run. / 실행할 페이지 하나. */
    private static final class Variant {
        /** Test file relative to the checkout. / 체크아웃 기준 시험 파일. */
        private final String file;
        /** Page path. / 페이지 경로. */
        private final String page;
        /** Scope label. / 실행 범위 이름. */
        private final String scope;
        /** Longest wait. / 최대 대기 시간. */
        private final long timeout;

        /** Creates a variant. / 변형을 만든다.
         * @param file test file / 시험 파일
         * @param page page path / 페이지 경로
         * @param scope scope label / 범위 이름
         * @param timeout longest wait / 최대 대기 */
        private Variant(String file, String page, String scope, long timeout) {
            this.file = file;
            this.page = page;
            this.scope = scope;
            this.timeout = timeout;
        }
    }

    /**
     * Runs the tests and exits with a nonzero status on unexpected results.
     * 시험을 실행하고 예상하지 않은 결과가 있으면 0 이 아닌 코드로 끝낸다.
     *
     * @param args checkout root, report file and optional path filter / 체크아웃 루트, 보고 파일, 선택 경로 필터
     * @throws Exception when the run cannot proceed / 실행을 계속할 수 없으면
     */
    public static void main(String[] args) throws Exception {
        File root = new File(args[0]).getCanonicalFile();
        if (!new File(root, "wasm/jsapi").isDirectory()) {
            System.out.println("WPT checkout is absent: " + root + " (skipped)");
            return;
        }
        String filter = args.length > 2 ? args[2] : "";
        List<String> skipped = new ArrayList<String>();
        List<Variant> variants = new ArrayList<Variant>();
        collect(root, new File(root, "wasm"), variants, skipped);
        Set<String> expected = expectedFailures();
        Set<String> seenExpected = new HashSet<String>();
        List<String> unexpected = new ArrayList<String>();
        int files = 0;
        int passed = 0;
        int failed = 0;
        PrintWriter report = new PrintWriter(new File(args[1]), "UTF-8");
        WptServer server = new WptServer(root);
        try {
            // 변형마다 새 컴포넌트에서 실행해 서로 영향이 없게 한다.
            for (int index = 0; index < variants.size(); index++) {
                Variant variant = variants.get(index);
                if (variant.file.indexOf(filter) < 0) {
                    continue;
                }
                files++;
                String[] lines = run(server, variant);
                String label = variant.file + " [" + variant.scope + "]";
                int filePassed = 0;
                List<String> fileFailed = new ArrayList<String>();
                if (lines == null) {
                    fileFailed.add("(harness) TIMEOUT: no report");
                } else {
                    // 첫 줄은 하네스 상태, 나머지는 사례다.
                    for (int item = 0; item < lines.length; item++) {
                        String[] fields = lines[item].split("\t", -1);
                        if (fields[0].equals("H")) {
                            if (!fields[1].equals("0")) {
                                fileFailed.add("(harness) " + fields[1] + ": " + decode(fields[2]));
                            }
                        } else if (fields[1].equals("0")) {
                            filePassed++;
                        } else {
                            fileFailed.add(decode(fields[2]) + " " + STATUS[Integer.parseInt(fields[1])] + ": "
                                    + decode(fields[3]).replace('\n', ' '));
                        }
                    }
                    if (filePassed == 0 && fileFailed.isEmpty()) {
                        fileFailed.add("(harness) no test ran");
                    }
                }
                passed += filePassed;
                failed += fileFailed.size();
                report.println((fileFailed.isEmpty() ? "PASS " : "FAIL ") + label + " passed=" + filePassed
                        + " failed=" + fileFailed.size());
                // 실패 사례를 예상 목록과 대조한다.
                for (int item = 0; item < fileFailed.size(); item++) {
                    String failure = fileFailed.get(item);
                    report.println("  " + failure);
                    String key = variant.file + "|" + variant.scope + "|" + name(failure);
                    if (expected.contains(key)) {
                        seenExpected.add(key);
                    } else {
                        unexpected.add(key + " :: " + failure);
                    }
                }
                report.flush();
            }
            // 적용 대상이 아닌 파일도 근거와 함께 남긴다.
            for (int index = 0; index < skipped.size(); index++) {
                report.println("SKIP " + skipped.get(index));
            }
            report.println("Summary: variants=" + files + " cases passed=" + passed + " failed=" + failed
                    + " unexpected=" + unexpected.size() + " skipped files=" + skipped.size());
        } finally {
            report.close();
            server.close();
        }
        System.out.println("WPT variants=" + files + " passed=" + passed + " failed=" + failed
                + " unexpected=" + unexpected.size() + " skipped=" + skipped.size() + " (" + args[1] + ")");
        // 예상하지 않은 실패를 모두 보인다.
        for (int index = 0; index < unexpected.size(); index++) {
            System.out.println("UNEXPECTED " + unexpected.get(index));
        }
        if (filter.length() == 0) {
            // 통과하게 된 예상 실패는 목록에서 지우도록 알린다.
            for (String key : expected) {
                if (!seenExpected.contains(key)) {
                    System.out.println("STALE expected failure " + key);
                }
            }
        }
        System.exit(unexpected.isEmpty() ? 0 : 1);
    }

    /** Returns the test name part of a failure line. / 실패 줄에서 시험 이름 부분을 반환한다.
     * @param failure failure line / 실패 줄
     * @return name / 이름 */
    private static String name(String failure) {
        int mark = -1;
        // 상태 이름 앞까지가 시험 이름이다.
        for (int index = 1; index < STATUS.length; index++) {
            int at = failure.indexOf(" " + STATUS[index] + ": ");
            if (at >= 0 && (mark < 0 || at < mark)) {
                mark = at;
            }
        }
        if (mark < 0) {
            return failure.startsWith("(harness)") ? "(harness)" : failure;
        }
        return failure.substring(0, mark);
    }

    /** Decodes an encodeURIComponent value. / encodeURIComponent 값을 해석한다.
     * @param value encoded text / 부호화한 글
     * @return text / 글
     * @throws IOException never for UTF-8 / UTF-8 에서는 발생하지 않는다 */
    private static String decode(String value) throws IOException {
        return URLDecoder.decode(value.replace("+", "%2B"), "UTF-8");
    }

    /** Loads one page and waits for its report. / 페이지 하나를 불러와 보고를 기다린다.
     * @param server WPT server / WPT 서버
     * @param variant page / 페이지
     * @return report lines, or null on timeout / 보고 줄. 시간 초과면 null
     * @throws InterruptedException when interrupted / 인터럽트되면 */
    private static String[] run(WptServer server, Variant variant) throws InterruptedException {
        // WPT 는 팝업 차단을 끈 환경을 가정한다. 화면이 없으므로 팝업은 창 없이 컴포넌트만 만든다.
        SwingWebPanel panel = new SwingWebPanel() {
            /** Allows popups without a display. / 화면 없이도 팝업을 허용한다. */
            @Override
            protected boolean canOpenPopupWindows() {
                return true;
            }

            /** Keeps popup components unshown. / 팝업 컴포넌트를 보이지 않고 둔다. */
            @Override
            protected void openPopupWindow(org.duckdns.hjow.swingwebpanel.WindowRequest request) {
            }
        };
        panel.setPopupBlockingEnabled(false);
        final StringBuilder console = new StringBuilder();
        panel.addConsoleListener(new ConsoleListener() {
            /** Keeps error output for diagnostics. / 진단을 위해 오류 출력을 보관한다.
             * @param event console event / 콘솔 이벤트 */
            public void consoleMessage(ConsoleEvent event) {
                synchronized (console) {
                    if (console.length() < 2000) {
                        console.append(event.getMessage()).append('\n');
                    }
                }
            }
        });
        try {
            panel.setPage(server.origin() + variant.page);
            String report = server.awaitReport(variant.page, variant.timeout);
            if (report == null) {
                synchronized (console) {
                    System.out.println("No report from " + variant.page + "\n" + console);
                }
                return null;
            }
            return report.split("\n");
        } finally {
            panel.dispose();
        }
    }

    /**
     * Collects the applicable variants under a directory.
     * 디렉터리 아래의 적용 변형을 모은다.
     *
     * @param root checkout root / 체크아웃 루트
     * @param directory start directory / 시작 디렉터리
     * @param variants applicable pages / 적용 페이지
     * @param skipped files that do not apply, with reasons / 적용하지 않는 파일과 근거
     * @throws IOException when reading fails / 읽기에 실패하면
     */
    private static void collect(File root, File directory, List<Variant> variants, List<String> skipped)
            throws IOException {
        File[] entries = directory.listFiles();
        if (entries == null) {
            return;
        }
        java.util.Arrays.sort(entries);
        // 파일마다 종류를 정하고 판본 밖·환경 밖 파일은 근거를 남긴다.
        for (int index = 0; index < entries.length; index++) {
            File entry = entries[index];
            String relative = entry.getPath().substring(root.getPath().length() + 1).replace('\\', '/');
            if (entry.isDirectory()) {
                if (!relative.equals("wasm/core") && !relative.equals("wasm/proposals") && !relative.endsWith("/resources")) {
                    collect(root, entry, variants, skipped);
                }
                continue;
            }
            String file = entry.getName();
            boolean any = file.endsWith(".any.js");
            boolean window = file.endsWith(".window.js");
            String text = any || window || file.endsWith(".html")
                    ? new String(WptServer.read(entry), "UTF-8") : null;
            if (text == null || file.endsWith(".html") && text.indexOf("testharness.js") < 0) {
                continue;
            }
            String reason = skipReason(root, relative, text);
            if (reason != null) {
                skipped.add(relative + " (" + reason + ")");
                continue;
            }
            long timeout = text.indexOf("timeout=long") >= 0 || text.indexOf("content=\"long\"") >= 0
                    ? LONG_TIMEOUT : NORMAL_TIMEOUT;
            String base = "/" + relative.substring(0, relative.lastIndexOf('.'));
            if (file.endsWith(".html")) {
                variants.add(new Variant(relative, "/" + relative, "window", timeout));
            } else if (window) {
                variants.add(new Variant(relative, base + ".html", "window", timeout));
            } else {
                String globals = meta(text, "global");
                if (globals == null) {
                    globals = "window,dedicatedworker";
                }
                if (globals.indexOf("window") >= 0) {
                    variants.add(new Variant(relative, base + ".html", "window", timeout));
                }
                if (globals.indexOf("worker") >= 0) {
                    variants.add(new Variant(relative, base + ".worker.html", "worker", timeout));
                }
            }
        }
    }

    /** Explains why a file is outside the pinned version or environment. / 파일이 고정 판본이나 환경 밖인 이유를 알려 준다.
     * @param root checkout root / 체크아웃 루트
     * @param relative file path / 파일 경로
     * @param text file content / 파일 내용
     * @return reason, or null when applicable / 이유. 적용 대상이면 null */
    private static String skipReason(File root, String relative, String text) {
        if (relative.indexOf("/esm-integration/") >= 0 || relative.indexOf("/custom-descriptors/") >= 0
                || relative.indexOf("/js-string/") >= 0 || relative.indexOf("/jspi/") >= 0
                || relative.indexOf("/exception/") >= 0 || relative.indexOf("/gc/") >= 0
                || relative.indexOf("/tag/") >= 0) {
            return "proposal outside 2.0";
        }
        if (relative.indexOf(".tentative.") >= 0) {
            return "tentative proposal";
        }
        if (relative.startsWith("wasm/serialization/memory/") || relative.indexOf("-shared.any.js") >= 0) {
            return "shared memory (threads proposal)";
        }
        if (relative.indexOf(".https.") >= 0) {
            return "requires a trusted https server";
        }
        java.util.regex.Matcher script = java.util.regex.Pattern
                .compile("(?:script=|<script\\s+src=[\"']?)(/[^\\s\"'>]+)").matcher(text);
        // 저장소에 없는 보조 자원이 필요하면 실행하지 않고 근거를 남긴다.
        while (script.find()) {
            String path = script.group(1);
            if (!path.startsWith("/resources/testharness") && !new File(root, path.substring(1)).isFile()) {
                return "missing checkout file " + path;
            }
        }
        return null;
    }

    /** Reads one META directive. / META 지시자 하나를 읽는다.
     * @param text source / 원본
     * @param key directive / 지시자
     * @return value or null / 값 또는 null */
    private static String meta(String text, String key) {
        String prefix = "// META: " + key + "=";
        int at = text.indexOf(prefix);
        if (at < 0) {
            return null;
        }
        int end = text.indexOf('\n', at);
        return text.substring(at + prefix.length(), end < 0 ? text.length() : end).trim();
    }

    /** Reads the expected failure list. / 예상 실패 목록을 읽는다.
     * @return keys of the form file|scope|name / file|scope|name 형식의 키
     * @throws IOException when reading fails / 읽기에 실패하면 */
    private static Set<String> expectedFailures() throws IOException {
        Set<String> expected = new HashSet<String>();
        BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(new File(WptRunner.class.getResource("/wpt/expected-failures.txt")
                        .getFile().replace("%20", " "))), "UTF-8"));
        try {
            // 주석과 빈 줄을 뺀 나머지를 키로 쓴다.
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (line.length() > 0 && line.charAt(0) != '#') {
                    expected.add(line);
                }
            }
        } finally {
            reader.close();
        }
        return expected;
    }
}
