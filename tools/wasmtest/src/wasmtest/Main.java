package wasmtest;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;

/**
 * Command line entry point of the WebAssembly conformance runner.
 * With no arguments it prints usage and exits 1. Given the Core test
 * directory, it verifies every pinned file against the manifest and exits 0,
 * or exits 2 on a missing file or hash mismatch. Later steps execute the
 * verified .wast scripts.
 * <p>
 * WebAssembly 적합성 실행기의 명령행 진입점이다. 인수가 없으면 사용법을 출력하고
 * 종료 코드 1 로 끝난다. Core 시험 디렉터리를 받으면 고정 목록의 모든 파일을
 * 검증하고 0 으로, 파일이 없거나 해시가 다르면 2 로 끝난다. 뒤의 단계가 검증된
 * .wast 스크립트를 실행한다.
 */
public final class Main {
    /** Exit code for success. / 성공 종료 코드. */
    public static final int EXIT_OK = 0;

    /** Exit code for a usage error or missing input. / 사용법 오류·입력 없음 종료 코드. */
    public static final int EXIT_USAGE = 1;

    /** Exit code for a missing file or hash mismatch. / 파일 없음·해시 불일치 종료 코드. */
    public static final int EXIT_MISMATCH = 2;

    /** Exit code for a parse or execution failure. / 해석·실행 실패 종료 코드. */
    public static final int EXIT_FAILURE = 3;

    /** Prevents construction of the entry point. / 진입점의 인스턴스 생성을 막는다. */
    private Main() {
    }

    /**
     * Runs the tool.
     * 도구를 실행한다.
     *
     * @param args {@code <core-test-dir> [manifest]} / {@code <core-test-dir> [manifest]}
     */
    public static void main(String[] args) {
        if (args.length == 1 && "--selftest".equals(args[0])) {
            SelfTest.run();
            System.exit(EXIT_OK);
        }
        if (args.length == 2 && "--encode".equals(args[0])) {
            // (module ...) 텍스트를 바이너리 16진수로 출력하는 진단 모드
            try {
                File file = new File(args[1]);
                Lexer lexer = new Lexer(readFile(file));
                List<Token> tokens = new java.util.ArrayList<Token>();
                // EOF 토큰까지 원본을 모두 토큰화해 목록에 담는다.
                while (true) {
                    Token token = lexer.next();
                    tokens.add(token);
                    if (token.isEof()) {
                        break;
                    }
                }
                TokenCursor cursor = new TokenCursor(tokens);
                cursor.expectLparen();
                cursor.expectAtom("module");
                byte[] binary = ModuleParser.parseContent(cursor);
                StringBuilder hex = new StringBuilder();
                // 생성한 바이너리의 바이트를 16진수 문자열로 잇는다.
                for (int index = 0; index < binary.length; index++) {
                    hex.append(Integer.toHexString(binary[index] & 0xff)).append(' ');
                }
                System.out.println(hex.toString());
                System.exit(EXIT_OK);
            } catch (IOException failure) {
                System.err.println("[ERROR] " + failure.getMessage());
                System.exit(EXIT_USAGE);
            }
        }
        if (args.length < 1 || args.length > 2) {
            System.err.println("usage: wasmtest <core-test-dir> [manifest]");
            System.exit(EXIT_USAGE);
        }
        File directory = new File(args[0]);
        File manifestFile = new File(args.length == 2 ? args[1] : "tools/wasmtest/data/core-manifest.txt");
        if (directory.isFile()) {
            System.exit(runScript(directory) ? EXIT_OK : EXIT_FAILURE);
        }
        if (!directory.isDirectory() || !manifestFile.isFile()) {
            System.err.println("[ERROR] Missing test directory or manifest");
            System.exit(EXIT_USAGE);
        }
        try {
            Manifest manifest = Manifest.read(manifestFile);
            List<Manifest.Entry> entries = manifest.getEntries();
            // 매니페스트의 파일이 모두 있고 SHA-256 이 맞는지 차례로 확인한다.
            for (int index = 0; index < entries.size(); index++) {
                Manifest.Entry entry = entries.get(index);
                File file = new File(directory, entry.getPath());
                if (!file.isFile()) {
                    System.err.println("[ERROR] Missing file " + entry.getPath());
                    System.exit(EXIT_MISMATCH);
                }
                String actual = sha256(file);
                if (!actual.equals(entry.getSha256())) {
                    System.err.println("[ERROR] Hash mismatch " + entry.getPath());
                    System.exit(EXIT_MISMATCH);
                }
            }
            System.out.println("Verified " + entries.size() + " pinned files");
            java.util.Map<String, String> outOfVersion = readOutOfVersion();
            int failedFiles = 0;
            int skippedFiles = 0;
            int totalPassed = 0;
            // 고정 파일을 하나씩 실행해 통과·실패·건너뜀을 집계한다.
            for (int index = 0; index < entries.size(); index++) {
                File file = new File(directory, entries.get(index).getPath());
                if (outOfVersion.containsKey(entries.get(index).getPath())) {
                    skippedFiles++;
                    System.out.println("SKIP " + entries.get(index).getPath() + " ("
                            + outOfVersion.get(entries.get(index).getPath()) + ")");
                    continue;
                }
                ScriptRunner.Result result = runScriptResult(file);
                totalPassed += result.getPassed();
                if (result.getFailures().isEmpty() && result.getPassed() == 0 && result.getSkipped() > 0) {
                    System.out.println("SKIP " + entries.get(index).getPath() + " (" + result.getSkipped() + " skipped)");
                } else if (result.getFailures().isEmpty()) {
                    System.out.println("PASS " + entries.get(index).getPath() + " (" + result.getPassed()
                            + " assertions, " + result.getSkipped() + " skipped)");
                } else {
                    failedFiles++;
                    System.out.println("FAIL " + entries.get(index).getPath() + " (" + result.getPassed()
                            + " passed, " + result.getFailures().size() + " failures, "
                            + result.getSkipped() + " skipped)");
                    // 실패 내용은 앞의 5건까지만 출력한다.
                    for (int item = 0; item < result.getFailures().size() && item < 5; item++) {
                        System.out.println("  " + result.getFailures().get(item));
                    }
                }
            }
            System.out.println("Summary: " + (entries.size() - failedFiles - skippedFiles) + " files passed, "
                    + failedFiles + " failed, " + skippedFiles + " skipped, " + totalPassed + " assertions passed");
            System.exit(failedFiles == 0 ? EXIT_OK : EXIT_FAILURE);
        } catch (IOException failure) {
            System.err.println("[ERROR] " + failure.getMessage());
            System.exit(EXIT_FAILURE);
        }
    }

    /**
     * Reads the out-of-version file list, empty when the file is absent.
     * 판본 밖 파일 목록을 읽는다. 파일이 없으면 빈 목록이다.
     *
     * @return path to reason map / 경로에서 이유로 가는 표
     */
    private static java.util.Map<String, String> readOutOfVersion() {
        java.util.Map<String, String> entries = new java.util.HashMap<String, String>();
        File file = new File("tools/wasmtest/data/out-of-version.txt");
        if (!file.isFile()) {
            return entries;
        }
        try {
            java.io.BufferedReader reader = new java.io.BufferedReader(
                    new java.io.InputStreamReader(new FileInputStream(file), "UTF-8"));
            try {
                String line;
                // 주석과 빈 줄을 뺀 각 줄에서 판본 밖 파일 경로와 이유를 읽는다.
                while ((line = reader.readLine()) != null) {
                    String trimmed = line.trim();
                    if (trimmed.length() == 0 || trimmed.startsWith("#")) {
                        continue;
                    }
                    int space = trimmed.indexOf(' ');
                    if (space > 0) {
                        entries.put(trimmed.substring(0, space), trimmed.substring(space).trim());
                    }
                }
            } finally {
                reader.close();
            }
        } catch (IOException failure) {
            System.err.println("[ERROR] Cannot read out-of-version list: " + failure.getMessage());
        }
        return entries;
    }

    /**
     * Runs one .wast file and prints its failures.
     * .wast 파일 하나를 실행하고 실패를 출력한다.
     *
     * @param file script file / 스크립트 파일
     * @return true when every assertion passed / 모든 단언이 통과하면 true
     */
    private static boolean runScript(File file) {
        ScriptRunner.Result result = runScriptResult(file);
        System.out.println(result.getFileName() + ": " + result.getPassed() + " assertions passed, "
                + result.getFailures().size() + " failures, " + result.getSkipped() + " skipped");
        // 실행 결과의 실패 메시지를 모두 출력한다.
        for (int index = 0; index < result.getFailures().size(); index++) {
            System.out.println("  " + result.getFailures().get(index));
        }
        return result.getFailures().isEmpty();
    }

    /**
     * Runs one .wast file.
     * .wast 파일 하나를 실행한다.
     *
     * @param file script file / 스크립트 파일
     * @return result / 결과
     */
    private static ScriptRunner.Result runScriptResult(File file) {
        try {
            byte[] source = readFile(file);
            return new ScriptRunner(file.getPath(), source).run();
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        } catch (RuntimeException failure) {
            // 한 파일의 실패가 나머지 파일 실행을 막지 않게 한다.
            List<String> failures = new java.util.ArrayList<String>();
            failures.add(String.valueOf(failure));
            return new ScriptRunner.Result(file.getPath(), 0, 0, failures, 0);
        }
    }

    /**
     * Reads a whole file.
     * 파일 전체를 읽는다.
     *
     * @param file input / 입력
     * @return bytes / 바이트
     * @throws IOException when reading fails / 읽기 실패 시
     */
    private static byte[] readFile(File file) throws IOException {
        InputStream input = new FileInputStream(file);
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[16384];
            int read;
            // 스트림 끝까지 읽어 메모리 버퍼에 모은다.
            while ((read = input.read(buffer)) >= 0) {
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        } finally {
            input.close();
        }
    }

    /**
     * Computes the SHA-256 of a file.
     * 파일의 SHA-256 을 계산한다.
     *
     * @param file input file / 입력 파일
     * @return lower-case hex digest / 소문자 16진수 요약
     * @throws IOException when reading fails / 읽기 실패 시
     */
    private static String sha256(File file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException missing) {
            throw new IOException("SHA-256 is unavailable");
        }
        InputStream input = new FileInputStream(file);
        try {
            byte[] buffer = new byte[16384];
            int read;
            // 파일을 블록 단위로 읽으며 해시에 반영한다.
            while ((read = input.read(buffer)) >= 0) {
                digest.update(buffer, 0, read);
            }
        } finally {
            input.close();
        }
        byte[] hash = digest.digest();
        StringBuilder text = new StringBuilder(hash.length * 2);
        // 해시 바이트를 두 자리 16진수로 바꿔 잇는다.
        for (int index = 0; index < hash.length; index++) {
            int value = hash[index] & 0xff;
            if (value < 0x10) {
                text.append('0');
            }
            text.append(Integer.toHexString(value));
        }
        return text.toString();
    }
}
