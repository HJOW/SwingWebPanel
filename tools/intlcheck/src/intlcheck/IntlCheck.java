package intlcheck;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.duckdns.hjow.swingwebpanel.js.embed.JsEngine;
import org.duckdns.hjow.swingwebpanel.js.embed.JsScriptError;

/** Runs pinned Test262 ECMA-402 script cases with the independent engine. / 독립 엔진으로 고정 Test262 ECMA-402 스크립트 사례를 실행한다. */
public final class IntlCheck {
    /** Supported upstream test path prefixes. / 실행할 상류 시험 경로 접두어. */
    private static final String[] ROOTS = {"test/intl402/", "test/staging/intl402/"};
    /** Limits one ZIP entry to an expected JavaScript test or harness size. / ZIP 항목 하나를 예상 스크립트 시험·하네스 크기로 제한한다. */
    private static final int MAX_SOURCE = 2000000;
    /** YAML metadata keys known to have sequence values. / YAML 시퀀스 값을 갖는 알려진 메타데이터 키. */
    private static final Pattern SEQUENCE = Pattern.compile("(?m)^([A-Za-z][A-Za-z0-9]*):[ \\t]*(?:\\[([^\\]]*)\\]|\\r?\\n((?:[ \\t]*-[ \\t]+[^\\r\\n]+\\r?\\n?)+))");
    /** Runtime and parse negative expectations. / 실행 및 파싱 예외 기대값. */
    private static final Pattern NEGATIVE = Pattern.compile("(?m)^negative:[ \\t]*\\r?\\n[ \\t]+phase:[ \\t]*(\\w+)[ \\t]*\\r?\\n[ \\t]+type:[ \\t]*(\\w+)");

    /** Prevents construction of the command line entry point. / 명령행 진입점의 인스턴스 생성을 막는다. */
    private IntlCheck() {
    }

    /** Accepts an upstream ZIP and an optional literal path filter. / 상류 ZIP과 선택 경로 문자열 필터를 받는다. */
    public static void main(String[] args) {
        if (args.length < 1 || args.length > 2) {
            System.err.println("Usage: IntlCheck <test262.zip> [path-fragment]");
            System.exit(2);
        }
        try {
            System.exit(run(new File(args[0]), args.length == 2 ? args[1] : ""));
        } catch (IOException error) {
            System.err.println(error.getMessage());
            System.exit(2);
        }
    }

    /** Runs selected paths in reproducible code-unit order. / 선택 경로를 재현 가능한 코드 단위 순서로 실행한다. */
    private static int run(File file, String filter) throws IOException {
        ZipFile archive = new ZipFile(file);
        try {
            List<String> paths = new ArrayList<String>();
            Map<String, String> harness = new HashMap<String, String>();
            Map<String, ZipEntry> tests = new HashMap<String, ZipEntry>();
            Enumeration<? extends ZipEntry> entries = archive.entries();
            while (entries.hasMoreElements()) { // 임시 디렉터리에 풀지 않고 ZIP 자체에서 하네스와 시험을 찾는다.
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                int slash = name.indexOf('/');
                if (slash < 0 || entry.isDirectory()) {
                    continue;
                }
                String qualified = name.substring(slash + 1);
                if (qualified.startsWith("harness/") && qualified.endsWith(".js")) {
                    harness.put(qualified.substring("harness/".length()), source(archive, entry));
                } else if (isTest(qualified) && qualified.indexOf(filter) >= 0) {
                    paths.add(qualified);
                    tests.put(qualified, entry);
                }
            }
            if (paths.isEmpty() || !harness.containsKey("assert.js") || !harness.containsKey("sta.js")) {
                throw new IOException("No matching tests or missing Test262 harness files");
            }
            Collections.sort(paths);
            Counts counts = new Counts();
            for (String path : paths) { // 파일마다 자체 렐름에서 일반 모드와 strict 모드를 실행한다.
                evaluate(path, source(archive, tests.get(path)), harness, counts);
            }
            System.out.println("FILES " + paths.size() + " PASS " + counts.passed + " FAIL " + counts.failed + " SKIP " + counts.skipped);
            return counts.failed == 0 ? 0 : 1;
        } finally {
            archive.close();
        }
    }

    /** Recognizes an ECMA-402 JavaScript test, excluding fixture modules. / 픽스처 모듈을 제외한 ECMA-402 JavaScript 시험을 식별한다. */
    private static boolean isTest(String path) {
        if (!path.endsWith(".js") || path.endsWith("_FIXTURE.js")) {
            return false;
        }
        for (String root : ROOTS) { // 일반 및 staging 위치에서 같은 적합성 파일 규약을 사용한다.
            if (path.startsWith(root)) {
                return true;
            }
        }
        return false;
    }

    /** Applies Test262 metadata and records each requested script variant. / Test262 메타데이터를 적용하여 요청한 이형을 각각 기록한다. */
    private static void evaluate(String path, String script, Map<String, String> harness, Counts counts) {
        int begin = script.indexOf("/*---");
        int end = script.indexOf("---*/");
        if (begin < 0 || end <= begin) {
            fail(path, "-", "Missing metadata", counts);
            return;
        }
        String meta = script.substring(begin + 5, end);
        Map<String, Set<String>> values = new HashMap<String, Set<String>>();
        Matcher sequences = SEQUENCE.matcher(meta);
        while (sequences.find()) { // 인라인 및 여러 줄 YAML 배열에서 플래그·기능·보조 파일 목록을 모은다.
            String data = sequences.group(2) == null ? sequences.group(3).replaceAll("(?m)^[ \\t]*-[ \\t]+", "") : sequences.group(2);
            Set<String> items = new LinkedHashSet<String>();
            for (String entry : data.trim().split("[,\\r\\n]+")) { // 안정적인 includes 로드 순서를 보존한다.
                String value = entry.trim();
                if (value.length() != 0) {
                    items.add(value);
                }
            }
            values.put(sequences.group(1), items);
        }
        Set<String> flags = entries(values, "flags");
        Set<String> features = entries(values, "features");
        if (flags.contains("module") || features.contains("Temporal") || features.contains("Intl.Era-monthcode")
                || flags.contains("async") || script.indexOf("$262.") >= 0) {
            // 이 실행기는 동기 일반 스크립트만 다루며 제외된 이유를 파일마다 기록한다.
            String reason = flags.contains("module") ? "module" : features.contains("Temporal") ? "Temporal"
                    : features.contains("Intl.Era-monthcode") ? "Intl.Era-monthcode (ECMA-402 2027)"
                    : flags.contains("async") ? "async" : "host binding";
            counts.skipped++;
            System.out.println("SKIP " + path + " " + reason);
            return;
        }
        Matcher negative = NEGATIVE.matcher(meta);
        String phase = negative.find() ? negative.group(1) : null;
        String expected = phase == null ? null : negative.group(2);
        if (!flags.contains("onlyStrict")) {
            variant(path, script, false, flags.contains("raw"), entries(values, "includes"), phase, expected, harness, counts);
        }
        if (!flags.contains("noStrict") && !flags.contains("raw")) {
            variant(path, script, true, false, entries(values, "includes"), phase, expected, harness, counts);
        }
    }

    /** Runs one strictly isolated test variant and checks the exact exception phase and type. / 독립된 시험 이형 하나를 실행하고 예외 단계와 유형을 확인한다. */
    private static void variant(String path, String script, boolean strict, boolean raw, Set<String> includes,
            String phase, String expected, Map<String, String> harness, Counts counts) {
        String mode = strict ? "strict" : "default";
        String text = strict ? "'use strict';\n" + script : script;
        JsEngine engine = new JsEngine();
        engine.getLimits().setMaxTimeMillis(10000);
        boolean loading = false;
        boolean execution = false;
        try {
            if (!"parse".equals(phase) && !raw) {
                loading = true;
                Set<String> files = new LinkedHashSet<String>(Arrays.asList("sta.js", "assert.js"));
                files.addAll(includes);
                for (String include : files) { // 메타데이터에 지정된 순서대로 공식 하네스를 설치한다.
                    String helper = harness.get(include);
                    if (helper == null) {
                        fail(path, mode, "Missing harness " + include, counts);
                        return;
                    }
                    engine.eval(helper, "harness/" + include);
                }
                loading = false;
            }
            if ("parse".equals(phase)) {
                engine.compile(text, path);
            } else {
                org.duckdns.hjow.swingwebpanel.js.ParsedScript compiled = engine.compile(text, path);
                execution = true;
                engine.eval(compiled);
            }
            if (expected == null) {
                counts.passed++;
            } else {
                fail(path, mode, "Expected " + expected + " during " + phase, counts);
            }
        } catch (JsScriptError error) {
            if (!loading && expected != null && expected.equals(error.getErrorName()) && execution == "runtime".equals(phase)) {
                counts.passed++;
            } else {
                fail(path, mode, (loading ? "Harness " : "") + error.getErrorName() + " " + error.getErrorMessage(), counts);
            }
        } catch (RuntimeException error) {
            fail(path, mode, error.getClass().getSimpleName() + " " + error.getMessage(), counts);
        }
    }

    /** Returns a metadata sequence, defaulting to no entries. / 메타데이터 시퀀스를 반환하며 없으면 빈 집합을 쓴다. */
    private static Set<String> entries(Map<String, Set<String>> metadata, String key) {
        Set<String> values = metadata.get(key);
        return values == null ? Collections.<String>emptySet() : values;
    }

    /** Reports a failure as one tab-free line. / 실패를 탭이 없는 한 줄로 기록한다. */
    private static void fail(String path, String mode, String detail, Counts counts) {
        counts.failed++;
        System.out.println("FAIL " + path + " " + mode + " " + detail.replaceAll("[\\r\\n\\t]+", " "));
    }

    /** Reads one bounded UTF-8 archive member without extracting it. / 크기를 제한한 아카이브 항목 하나를 풀지 않고 UTF-8로 읽는다. */
    private static String source(ZipFile archive, ZipEntry entry) throws IOException {
        if (entry.getSize() < 0 || entry.getSize() > MAX_SOURCE) {
            throw new IOException("Invalid archive entry size: " + entry.getName());
        }
        InputStream stream = archive.getInputStream(entry);
        ByteArrayOutputStream content = new ByteArrayOutputStream((int) entry.getSize());
        try {
            byte[] buffer = new byte[8192];
            int size;
            while ((size = stream.read(buffer)) >= 0) { // 입력에서 읽은 분량을 붙이고 실제 크기도 확인한다.
                if (content.size() + size > MAX_SOURCE) {
                    throw new IOException("Oversized archive entry: " + entry.getName());
                }
                content.write(buffer, 0, size);
            }
        } finally {
            stream.close();
        }
        return content.toString("UTF-8");
    }

    /** Accumulates variant outcomes and explicitly skipped source files. / 이형별 결과와 명시적으로 건너뛴 원본 파일을 집계한다. */
    private static final class Counts {
        /** Passing variants. / 통과한 이형 수. */
        int passed;
        /** Failing variants. / 실패한 이형 수. */
        int failed;
        /** Skipped source files. / 건너뛴 원본 파일 수. */
        int skipped;
    }
}
