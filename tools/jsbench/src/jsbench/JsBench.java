package jsbench;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.js.embed.JsEngine;
import org.duckdns.hjow.swingwebpanel.js.parser.Parser;

/**
 * Benchmark runner for the SwingWebPanel JavaScript engine (plan item P66-01-a). Every script in a directory defines a
 * <code>run()</code> function; the runner evaluates the script once in a fresh engine, calls <code>run()</code> for
 * warm-up, measures further calls and prints the minimum and the median. A first line <code>// expect: N</code> states the
 * number that <code>run()</code> must return. The runner uses this project's engine only.
 * <p>
 * Usage: <code>JsBench [--warm N] [--runs N] [--filter TEXT] [--parse FILE [--module]] [DIR ...]</code>
 * <p>
 * SwingWebPanel JavaScript 엔진의 벤치마크 실행기(계획 항목 P66-01-a). 디렉터리의 각 스크립트는 <code>run()</code> 함수를 정의한다.
 * 실행기는 새 엔진에서 스크립트를 한 번 평가하고, 예열로 <code>run()</code> 을 호출한 뒤 추가 호출 시간을 재서 최솟값과 중앙값을 출력한다.
 * 첫 줄의 <code>// expect: N</code> 은 <code>run()</code> 이 반환해야 하는 수이다. 이 프로젝트의 엔진만 사용한다.
 * <p>
 * 사용법: <code>JsBench [--warm N] [--runs N] [--filter TEXT] [--parse FILE [--module]] [DIR ...]</code>
 */
public final class JsBench {

    /**
     * Prefix of the first-line comment that states the expected result.
     * <p>
     * 기대 결과를 적는 첫 줄 주석의 접두사.
     */
    private static final String EXPECT_PREFIX = "// expect:";

    /**
     * Number of warm-up calls per script.
     * <p>
     * 스크립트마다 하는 예열 호출 수.
     */
    private int warm = 5;

    /**
     * Number of measured calls per script.
     * <p>
     * 스크립트마다 시간을 재는 호출 수.
     */
    private int runs = 7;

    /**
     * Only scripts whose file name contains this text run (null for all).
     * <p>
     * 파일 이름에 이 글이 있는 스크립트만 실행한다(null 이면 전부).
     */
    private String filter;

    /**
     * Number of scripts whose result differed from the expectation or that failed.
     * <p>
     * 결과가 기대와 다르거나 실패한 스크립트 수.
     */
    private int failures;

    /**
     * Creates a runner with the default counts.
     * <p>
     * 기본 횟수로 실행기를 만든다.
     */
    private JsBench() {
    }

    /**
     * Program entry point. Exit code 0: all results matched, 1: a script failed or returned another result, 2: usage or
     * input error.
     * <p>
     * 프로그램 진입점. 종료 코드 0: 모든 결과가 기대와 같음, 1: 스크립트 실패 또는 다른 결과, 2: 사용법이나 입력 오류.
     *
     * @param args command line arguments / 명령줄 인수
     */
    public static void main(String[] args) {
        JsBench bench = new JsBench();
        List<File> dirs = new ArrayList<File>();
        File parseFile = null;
        boolean module = false;
        try {
            // 명령줄 인수를 앞에서부터 해석한다.
            for (int i = 0; i < args.length; i++) {
                String a = args[i];
                if ("--warm".equals(a)) {
                    bench.warm = count(args, ++i, 0);
                } else if ("--runs".equals(a)) {
                    bench.runs = count(args, ++i, 1);
                } else if ("--filter".equals(a)) {
                    bench.filter = value(args, ++i);
                } else if ("--parse".equals(a)) {
                    parseFile = new File(value(args, ++i));
                } else if ("--module".equals(a)) {
                    module = true;
                } else if (a.startsWith("--")) {
                    throw new IllegalArgumentException("unknown option " + a);
                } else {
                    dirs.add(new File(a));
                }
            }
            if (parseFile == null && dirs.isEmpty()) {
                throw new IllegalArgumentException("no script directory");
            }
        } catch (IllegalArgumentException e) {
            System.err.println("[ERROR] " + e.getMessage());
            System.err.println("usage: JsBench [--warm N] [--runs N] [--filter TEXT] [--parse FILE [--module]] [DIR ...]");
            System.exit(2);
            return;
        }
        System.out.println("runtime|java=" + System.getProperty("java.version") + "|vm=" + System.getProperty("java.vm.name")
                + "|max_heap_bytes=" + Runtime.getRuntime().maxMemory() + "|warm=" + bench.warm + "|runs=" + bench.runs
                + "|optimizations=" + System.getProperty("swingwebpanel.js.optimizations", "default"));
        try {
            if (parseFile != null) {
                bench.parse(parseFile, module);
            }
            // 지정한 디렉터리를 차례로 실행한다.
            for (int i = 0; i < dirs.size(); i++) {
                bench.runDirectory(dirs.get(i));
            }
        } catch (IOException e) {
            System.err.println("[ERROR] " + e.getMessage());
            System.exit(2);
            return;
        }
        System.exit(bench.failures == 0 ? 0 : 1);
    }

    /**
     * Reads the value of an option.
     * <p>
     * 옵션의 값을 읽는다.
     *
     * @param args the arguments / 인수들
     * @param i    index of the value / 값의 위치
     * @return the value / 값
     */
    private static String value(String[] args, int i) {
        if (i >= args.length) {
            throw new IllegalArgumentException("missing value after " + args[i - 1]);
        }
        return args[i];
    }

    /**
     * Reads a count option.
     * <p>
     * 횟수 옵션을 읽는다.
     *
     * @param args the arguments / 인수들
     * @param i    index of the value / 값의 위치
     * @param min  smallest allowed value / 허용하는 가장 작은 값
     * @return the count / 횟수
     */
    private static int count(String[] args, int i, int min) {
        String text = value(args, i);
        try {
            int n = Integer.parseInt(text);
            if (n < min || n > 100000) {
                throw new IllegalArgumentException("count out of range: " + text);
            }
            return n;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("not a number: " + text);
        }
    }

    /**
     * Reads a UTF-8 text file.
     * <p>
     * UTF-8 텍스트 파일을 읽는다.
     *
     * @param file the file / 파일
     * @return the text / 내용
     * @throws IOException if the file cannot be read / 파일을 읽을 수 없으면
     */
    private static String read(File file) throws IOException {
        Reader in = new InputStreamReader(new FileInputStream(file), "UTF-8");
        try {
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[8192];
            int n;
            // 파일 끝까지 블록 단위로 읽는다.
            while ((n = in.read(buf)) > 0) {
                sb.append(buf, 0, n);
            }
            return sb.toString();
        } finally {
            in.close();
        }
    }

    /**
     * Formats nanoseconds as milliseconds with one decimal.
     * <p>
     * 나노초를 소수 한 자리의 밀리초로 적는다.
     *
     * @param nanos the duration / 시간
     * @return the text / 문자열
     */
    private static String millis(long nanos) {
        long tenths = (nanos + 50000L) / 100000L;
        return (tenths / 10) + "." + (tenths % 10);
    }

    /**
     * Returns the used heap after asking for a collection.
     * <p>
     * 수거를 요청한 뒤의 사용 힙을 반환한다.
     *
     * @return used bytes / 사용 바이트 수
     */
    private static long usedHeap() {
        Runtime vm = Runtime.getRuntime();
        // 수거 요청을 몇 번 되풀이해 떠 있는 쓰레기를 줄인다.
        for (int i = 0; i < 3; i++) {
            System.gc();
        }
        return vm.totalMemory() - vm.freeMemory();
    }

    /**
     * Measures parsing of one large script: the first parse, the median of the following parses and the heap held by one
     * syntax tree.
     * <p>
     * 큰 스크립트 하나의 파싱을 잰다: 첫 파싱, 이어지는 파싱의 중앙값, 구문 트리 하나가 붙잡는 힙.
     *
     * @param file   the script / 스크립트
     * @param module true to parse as a module / 모듈로 파싱하려면 true
     * @throws IOException if the file cannot be read / 파일을 읽을 수 없으면
     */
    private void parse(File file, boolean module) throws IOException {
        String source = read(file);
        String name = file.getName();
        long before = usedHeap();
        long t0 = System.nanoTime();
        Object tree = module ? Parser.parseModule(source, name) : Parser.parseScript(source, name);
        long first = System.nanoTime() - t0;
        long after = usedHeap();
        long[] times = new long[runs];
        // 예열된 상태의 파싱 시간을 반복해서 잰다.
        for (int i = 0; i < runs; i++) {
            long t = System.nanoTime();
            Object again = module ? Parser.parseModule(source, name) : Parser.parseScript(source, name);
            times[i] = System.nanoTime() - t;
            if (again == null) {
                throw new IOException("parser returned no tree");
            }
        }
        Arrays.sort(times);
        System.out.println("parse|" + name + "|chars=" + source.length() + "|first_ms=" + millis(first) + "|median_ms="
                + millis(times[runs / 2]) + "|heap_before_bytes=" + before + "|heap_after_bytes=" + after
                + "|tree_bytes=" + (tree == null ? 0 : after - before));
    }

    /**
     * Runs every script of a directory in name order and prints the geometric mean of the medians.
     * <p>
     * 디렉터리의 모든 스크립트를 이름 순서로 실행하고 중앙값의 기하 평균을 출력한다.
     *
     * @param dir the directory / 디렉터리
     * @throws IOException if the directory or a script cannot be read / 디렉터리나 스크립트를 읽을 수 없으면
     */
    private void runDirectory(File dir) throws IOException {
        File[] files = dir.listFiles();
        if (files == null) {
            throw new IOException("not a directory: " + dir.getPath());
        }
        Arrays.sort(files);
        double logSum = 0;
        int measured = 0;
        // 이름 순서대로 스크립트를 하나씩 잰다.
        for (int i = 0; i < files.length; i++) {
            String name = files[i].getName();
            if (!name.endsWith(".js") || (filter != null && name.indexOf(filter) < 0)) {
                continue;
            }
            long median = runScript(files[i]);
            if (median > 0) {
                logSum += Math.log(median / 1000000.0);
                measured++;
            }
        }
        if (measured > 0) {
            double mean = Math.exp(logSum / measured);
            System.out.println("geomean|" + dir.getName() + "|scripts=" + measured + "|median_ms=" + millis((long) (mean * 1000000.0)));
        }
    }

    /**
     * Measures one script.
     * <p>
     * 스크립트 하나를 잰다.
     *
     * @param file the script / 스크립트
     * @return the median in nanoseconds, or 0 if the script failed / 중앙값(나노초). 스크립트가 실패했으면 0
     * @throws IOException if the script cannot be read / 스크립트를 읽을 수 없으면
     */
    private long runScript(File file) throws IOException {
        String name = file.getName();
        String source = read(file);
        Double expected = expectation(source);
        Object result = null;
        long[] times = new long[runs];
        try {
            JsEngine engine = new JsEngine();
            engine.eval(source, name);
            // 예열: JIT 가 실행 경로를 컴파일하도록 미리 호출한다.
            for (int i = 0; i < warm; i++) {
                result = engine.call("run");
            }
            // 측정: 호출마다 걸린 시간을 기록한다.
            for (int i = 0; i < runs; i++) {
                long t = System.nanoTime();
                result = engine.call("run");
                times[i] = System.nanoTime() - t;
            }
        } catch (RuntimeException e) {
            failures++;
            System.out.println("case|" + name + "|error=" + e);
            return 0;
        }
        Arrays.sort(times);
        boolean ok = expected == null || (result instanceof Number && ((Number) result).doubleValue() == expected.doubleValue());
        if (!ok) {
            failures++;
        }
        System.out.println("case|" + name + "|min_ms=" + millis(times[0]) + "|median_ms=" + millis(times[runs / 2])
                + "|result=" + result + "|" + (expected == null ? "unchecked" : ok ? "ok" : "MISMATCH expected " + expected));
        return times[runs / 2];
    }

    /**
     * Reads the expected result from the first line of a script.
     * <p>
     * 스크립트의 첫 줄에서 기대 결과를 읽는다.
     *
     * @param source the script text / 스크립트 내용
     * @return the expected number, or null if the script states none / 기대하는 수. 적혀 있지 않으면 null
     */
    private static Double expectation(String source) {
        if (!source.startsWith(EXPECT_PREFIX)) {
            return null;
        }
        int end = source.indexOf('\n');
        String text = source.substring(EXPECT_PREFIX.length(), end < 0 ? source.length() : end).trim();
        try {
            return Double.valueOf(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
