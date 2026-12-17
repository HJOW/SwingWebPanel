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
        if (args.length < 1 || args.length > 2) {
            System.err.println("usage: wasmtest <core-test-dir> [manifest]");
            System.exit(EXIT_USAGE);
        }
        File directory = new File(args[0]);
        File manifestFile = new File(args.length == 2 ? args[1] : "tools/wasmtest/data/core-manifest.txt");
        if (!directory.isDirectory() || !manifestFile.isFile()) {
            System.err.println("[ERROR] Missing test directory or manifest");
            System.exit(EXIT_USAGE);
        }
        try {
            Manifest manifest = Manifest.read(manifestFile);
            List<Manifest.Entry> entries = manifest.getEntries();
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
            System.exit(EXIT_OK);
        } catch (IOException failure) {
            System.err.println("[ERROR] " + failure.getMessage());
            System.exit(EXIT_FAILURE);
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
            while ((read = input.read(buffer)) >= 0) {
                digest.update(buffer, 0, read);
            }
        } finally {
            input.close();
        }
        byte[] hash = digest.digest();
        StringBuilder text = new StringBuilder(hash.length * 2);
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
