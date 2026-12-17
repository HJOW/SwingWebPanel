package org.duckdns.hjow.swingwebpanel.wasm;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseJobs;

/** Runs the pinned WPT wasm/jsapi .any.js files with a minimal testharness subset. / 최소 testharness 부분집합으로 고정 WPT wasm/jsapi .any.js 파일을 실행한다. */
public final class WptJsapiRunner {
    /** Maximum microtask drains per file. / 파일당 최대 마이크로태스크 비우기 횟수. */
    private static final int MAX_DRAINS = 100;

    /** Prevents construction of the test entry point. / 시험 진입점의 인스턴스 생성을 막는다. */
    private WptJsapiRunner() {
    }

    /** Runs the jsapi tests. / jsapi 시험을 실행한다.
     * @param args wptRoot [subdirectory] [limit] / wpt 루트, 하위 디렉터리, 제한
     * @throws IOException when test files cannot be read / 시험 파일을 읽을 수 없을 때 */
    public static void main(String[] args) throws IOException {
        File root = new File(args.length > 0 ? args[0] : "build/wpt");
        String subdirectory = args.length > 1 ? args[1] : "wasm/jsapi";
        int limit = args.length > 2 ? Integer.parseInt(args[2]) : Integer.MAX_VALUE;
        List<File> files = new ArrayList<File>();
        collect(new File(root, subdirectory), files);
        int executed = 0;
        int passedFiles = 0;
        int failedFiles = 0;
        int unsupportedFiles = 0;
        int totalPassed = 0;
        int totalFailed = 0;
        for (int index = 0; index < files.size() && executed < limit; index++) {
            File file = files.get(index);
            executed++;
            String relative = file.getPath().substring(root.getPath().length() + 1).replace('\\', '/');
            if (isOutOfVersion(relative)) {
                // 2.0 판본 밖 제안의 시험은 실행하지 않고 따로 센다.
                unsupportedFiles++;
                System.out.println("SKIP " + relative + " (out of pinned version)");
                continue;
            }
            try {
                Result result = runFile(root, file);
                totalPassed += result.passed;
                totalFailed += result.failures.size();
                if (result.failures.isEmpty() && result.passed > 0) {
                    passedFiles++;
                    System.out.println("PASS " + relative + " (" + result.passed + " cases)");
                } else if (result.failures.isEmpty()) {
                    unsupportedFiles++;
                    System.out.println("SKIP " + relative + " (no cases ran)");
                } else {
                    failedFiles++;
                    System.out.println("FAIL " + relative + " (" + result.passed + " passed, "
                            + result.failures.size() + " failures)");
                    for (int item = 0; item < result.failures.size() && item < 2; item++) {
                        System.out.println("  " + result.failures.get(item));
                    }
                }
            } catch (RuntimeException failure) {
                failedFiles++;
                totalFailed++;
                System.out.println("ERROR " + relative + ": " + failure);
            }
        }
        System.out.println("Summary: " + executed + " files, " + passedFiles + " passed, " + failedFiles
                + " failed, " + unsupportedFiles + " unsupported, " + totalPassed + " cases passed, "
                + totalFailed + " cases failed");
    }

    /**
     * Tells whether a WPT path belongs to a post-2.0 proposal.
     * WPT 경로가 2.0 이후 제안에 속하는지 알려 준다.
     *
     * @param relative path relative to the WPT root / WPT 루트 기준 경로
     * @return true for a proposal directory / 제안 디렉터리이면 true
     */
    private static boolean isOutOfVersion(String relative) {
        return relative.indexOf("/esm-integration/") >= 0
                || relative.indexOf("/custom-descriptors/") >= 0
                || relative.indexOf("/js-string/") >= 0
                || relative.indexOf("/jspi/") >= 0
                || relative.indexOf("/exception/") >= 0
                || relative.indexOf("/gc/") >= 0
                || relative.indexOf("/tag/") >= 0;
    }

    /** Collects .any.js files.
     * .any.js 파일을 모은다.
     * @param directory start directory / 시작 디렉터리
     * @param into destination / 대상 */
    private static void collect(File directory, List<File> into) {
        File[] entries = directory.listFiles();
        if (entries == null) {
            return;
        }
        java.util.Arrays.sort(entries);
        for (int index = 0; index < entries.length; index++) {
            if (entries[index].isDirectory()) {
                collect(entries[index], into);
            } else if (entries[index].getName().endsWith(".any.js")) {
                into.add(entries[index]);
            }
        }
    }

    /** Result of one file. / 파일 하나의 결과. */
    private static final class Result {
        /** Passed case count. / 통과한 사례 수. */
        private int passed;

        /** Failure messages. / 실패 메시지. */
        private final List<String> failures = new ArrayList<String>();
    }

    /** Runs one .any.js file in a fresh realm. / 새 realm 에서 .any.js 파일 하나를 실행한다.
     * @param root wpt root / wpt 루트
     * @param file test file / 시험 파일
     * @return result / 결과
     * @throws IOException when reading fails / 읽기 실패 시 */
    private static Result runFile(File root, File file) throws IOException {
        StringBuilder source = new StringBuilder();
        source.append(readResource("/wpt/testharness-subset.js")).append('\n');
        List<String> metaScripts = new ArrayList<String>();
        String text = read(file);
        String[] lines = text.split("\n");
        for (int index = 0; index < lines.length; index++) {
            String line = lines[index].trim();
            if (line.startsWith("// META: script=")) {
                metaScripts.add(line.substring("// META: script=".length()).trim());
            }
        }
        for (int index = 0; index < metaScripts.size(); index++) {
            String path = metaScripts.get(index);
            File script = path.startsWith("/") ? new File(root, path.substring(1))
                    : new File(file.getParentFile(), path);
            if (script.isFile()) {
                source.append(read(script)).append('\n');
            }
        }
        source.append(text);
        JsRealm realm = JsRealm.create();
        realm.evaluateScript(source.toString(), file.getPath());
        realm.evaluateScript("__runTests()", file.getPath());
        for (int drain = 0; drain < MAX_DRAINS; drain++) {
            if (Ops.toString(realm.evaluateScript("__done", file.getPath())).equals("true")) {
                break;
            }
            PromiseJobs.drain(realm);
        }
        Result result = new Result();
        result.passed = (int) Ops.toNumber(realm.evaluateScript("__passed.length", file.getPath()));
        int failureCount = (int) Ops.toNumber(realm.evaluateScript("__failures.length", file.getPath()));
        for (int index = 0; index < failureCount; index++) {
            result.failures.add(Ops.toString(realm.evaluateScript("__failures[" + index + "]", file.getPath())));
        }
        if (Ops.toString(realm.evaluateScript("__done", file.getPath())).equals("false")) {
            result.failures.add("harness did not finish (pending promise)");
        }
        return result;
    }

    /** Reads a UTF-8 classpath resource. / UTF-8 클래스패스 자원을 읽는다.
     * @param name resource name / 자원 이름
     * @return text / 문자열
     * @throws IOException when reading fails / 읽기 실패 시 */
    private static String readResource(String name) throws IOException {
        InputStream input = WptJsapiRunner.class.getResourceAsStream(name);
        if (input == null) {
            throw new IOException("Missing resource " + name);
        }
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) >= 0) {
                out.write(buffer, 0, count);
            }
            return new String(out.toByteArray(), "UTF-8");
        } finally {
            input.close();
        }
    }

    /** Reads a UTF-8 file completely. / UTF-8 파일을 끝까지 읽는다.
     * @param file input / 입력
     * @return text / 문자열
     * @throws IOException when reading fails / 읽기 실패 시 */
    private static String read(File file) throws IOException {
        InputStream input = new FileInputStream(file);
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) >= 0) {
                out.write(buffer, 0, count);
            }
            return new String(out.toByteArray(), "UTF-8");
        } finally {
            input.close();
        }
    }
}
