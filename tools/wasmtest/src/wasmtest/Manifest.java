package wasmtest;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the pinned test file manifest. Each non-blank line has a SHA-256
 * followed by two spaces and a path relative to the Core test directory.
 * <p>
 * 고정한 시험 파일 목록을 읽는다. 비어 있지 않은 각 줄은 SHA-256, 공백 두 개,
 * Core 시험 디렉터리 기준 상대 경로로 이루어진다.
 */
public final class Manifest {
    /** Parsed entries in file order. / 파일 순서의 항목. */
    private final List<Entry> entries;

    /**
     * Creates a manifest from entries.
     * 항목으로 목록을 만든다.
     *
     * @param entries parsed entries / 해석한 항목
     */
    private Manifest(List<Entry> entries) {
        this.entries = entries;
    }

    /**
     * Reads a manifest file as UTF-8.
     * 목록 파일을 UTF-8 로 읽는다.
     *
     * @param file manifest file / 목록 파일
     * @return parsed manifest / 해석한 목록
     * @throws IOException when the file cannot be read / 파일을 읽을 수 없을 때
     */
    public static Manifest read(File file) throws IOException {
        List<Entry> entries = new ArrayList<Entry>();
        BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"));
        try {
            String line;
            int lineNumber = 0;
            // 매니페스트를 한 줄씩 읽어 해시와 경로 항목을 만든다.
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                String trimmed = line.trim();
                if (trimmed.length() == 0) {
                    continue;
                }
                int separator = trimmed.indexOf(' ');
                if (separator != 64) {
                    throw new IOException("Malformed manifest line " + lineNumber);
                }
                String hash = trimmed.substring(0, separator).toLowerCase();
                String path = trimmed.substring(separator).trim();
                entries.add(new Entry(path, hash));
            }
        } finally {
            reader.close();
        }
        return new Manifest(entries);
    }

    /**
     * Returns the entries.
     * 항목을 반환한다.
     *
     * @return read-only view by convention / 관례상 읽기 전용
     */
    public List<Entry> getEntries() {
        return entries;
    }

    /**
     * One pinned file: relative path and expected SHA-256.
     * 고정한 파일 하나: 상대 경로와 기대 SHA-256.
     */
    public static final class Entry {
        /** Path relative to the Core test directory. / Core 시험 디렉터리 기준 상대 경로. */
        private final String path;

        /** Expected lower-case SHA-256. / 기대하는 소문자 SHA-256. */
        private final String sha256;

        /**
         * Creates an entry.
         * 항목을 만든다.
         *
         * @param path relative path / 상대 경로
         * @param sha256 expected hash / 기대 해시
         */
        Entry(String path, String sha256) {
            this.path = path;
            this.sha256 = sha256;
        }

        /**
         * Returns the relative path.
         * 상대 경로를 반환한다.
         *
         * @return path / 경로
         */
        public String getPath() {
            return path;
        }

        /**
         * Returns the expected hash.
         * 기대 해시를 반환한다.
         *
         * @return lower-case SHA-256 / 소문자 SHA-256
         */
        public String getSha256() {
            return sha256;
        }
    }
}
