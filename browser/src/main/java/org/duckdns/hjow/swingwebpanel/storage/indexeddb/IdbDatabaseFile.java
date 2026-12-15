package org.duckdns.hjow.swingwebpanel.storage.indexeddb;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Random;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;
import java.util.zip.CheckedOutputStream;
import org.duckdns.hjow.swingwebpanel.js.host.structured.CloneStorageFormat;
import org.duckdns.hjow.swingwebpanel.js.host.structured.CloneStorageFormat.Handles;
import org.duckdns.hjow.swingwebpanel.net.Origin;

/** Publishes a database snapshot to a process-specific temporary file. / 데이터베이스 스냅샷을 프로세스 전용 임시 파일에 확정한다. */
final class IdbDatabaseFile {
    /** SWPIDB01 file identifier and version. / SWPIDB01 파일 식별자 및 버전. */
    private static final long MAGIC = 0x5357504944423031L;
    /** File size ceiling including clone metadata, keys, indexes, schemas and checksum. / 복제 메타데이터, 키, 인덱스, 스키마, 체크섬을 포함한 파일 크기 상한. */
    private static final long MAX_FILE_BYTES = 128L * 1024 * 1024;
    /** Unique nonce generator to bind opaque handles to one file revision. / 불투명 핸들을 파일 리비전 하나에 연결하는 난수 생성기. */
    private static final Random REVISIONS = new java.security.SecureRandom();
    /** Primary path of this origin and database pair. / 이 오리진과 데이터베이스 쌍의 기본 경로. */
    private final File file;
    /** Previous committed path while replacing a snapshot. / 스냅샷 교체 중 이전 확정 파일 경로. */
    private final File backup;
    /** Process-local handles of the committed snapshot. / 확정 스냅샷의 프로세스 내부 핸들. */
    private Handles handles = new Handles();
    /** Revision identifier matching the process-local handles. / 프로세스 내부 핸들과 일치하는 리비전 식별자. */
    private long revision;

    /** Associates an isolated file pair with the given origin and database name. / 지정한 오리진과 데이터베이스 이름을 격리 파일 쌍에 연결한다. */
    IdbDatabaseFile(File directory, Origin origin, String name) {
        String base = "db-" + digest(origin.serialize(), name);
        file = new File(directory, base + ".dat");
        backup = new File(directory, base + ".bak");
    }

    /** Writes the body of one database snapshot. / 데이터베이스 스냅샷의 본문 하나를 기록한다. */
    interface Writer {
        /** Writes the body through the bounded checked stream. / 길이 제한과 검사 기능이 있는 스트림에 본문을 쓴다. */
        void write(DataOutputStream output, Handles handles) throws IOException;
    }

    /** Reads and validates one database snapshot. / 데이터베이스 스냅샷 하나를 읽고 검증한다. */
    interface Reader {
        /** Reads a complete body with the matching process-local handles. / 일치하는 프로세스 내부 핸들로 본문 전체를 읽는다. */
        void read(DataInputStream input, Handles handles) throws IOException;
    }

    /** Writes a detached snapshot and replaces the current file only after the write succeeds. / 분리한 스냅샷을 기록하고 쓰기에 성공한 뒤에만 현재 파일을 교체한다. */
    void save(Origin origin, String name, Writer writer) throws IOException {
        File directory = file.getParentFile();
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException("Cannot create the IndexedDB directory");
        }
        File temporary = File.createTempFile("db-write-", ".tmp", directory);
        Handles next = new Handles();
        long nextRevision = REVISIONS.nextLong();
        try {
            write(temporary, origin, name, writer, next, nextRevision);
            replace(temporary);
            handles = next;
            revision = nextRevision;
        } finally {
            temporary.delete();
        }
    }

    /** Writes and synchronizes a single file image. / 파일 이미지 하나를 기록하고 저장 장치와 동기화한다. */
    private void write(File temporary, Origin origin, String name, Writer writer, Handles capacity, long nonce) throws IOException {
        FileOutputStream fileStream = new FileOutputStream(temporary);
        try {
            CheckedOutputStream checked = new CheckedOutputStream(new BoundedOutput(new BufferedOutputStream(fileStream)), new CRC32());
            DataOutputStream output = new DataOutputStream(checked);
            output.writeLong(MAGIC);
            CloneStorageFormat.writeString(output, origin.serialize());
            CloneStorageFormat.writeString(output, name);
            output.writeLong(nonce);
            writer.write(output, capacity);
            output.writeLong(checked.getChecksum().getValue());
            output.flush();
            fileStream.getFD().sync();
        } finally {
            fileStream.close();
        }
    }

    /** Replaces the prior file using a recoverable backup for Java 6 file systems. / Java 6 파일 시스템에서 복구 가능한 백업을 이용해 이전 파일을 교체한다. */
    private void replace(File temporary) throws IOException {
        if (file.exists()) {
            if (backup.exists() && !backup.delete() || !file.renameTo(backup)) {
                throw new IOException("Cannot back up the IndexedDB file");
            }
        }
        if (!temporary.renameTo(file)) {
            if (backup.exists() && !file.exists()) {
                backup.renameTo(file);
            }
            throw new IOException("Cannot replace the IndexedDB file");
        }
        backup.delete();
    }

    /** Loads the latest published image, or recovers a backup if interrupted during replacement. / 마지막에 확정한 파일을 읽고 교체 도중 중단됐으면 백업을 복구한다. */
    void load(Origin origin, String name, Reader reader) throws IOException {
        File source = file.isFile() ? file : backup;
        if (!source.exists()) {
            return;
        }
        if (!source.isFile() || source.length() > MAX_FILE_BYTES) {
            throw new IOException("Invalid IndexedDB file size");
        }
        FileInputStream stream = new FileInputStream(source);
        try {
            CheckedInputStream checked = new CheckedInputStream(new BufferedInputStream(stream), new CRC32());
            DataInputStream input = new DataInputStream(checked);
            if (input.readLong() != MAGIC || !origin.serialize().equals(CloneStorageFormat.readRequiredString(input))
                    || !name.equals(CloneStorageFormat.readRequiredString(input))) {
                throw new IOException("IndexedDB file header does not match its database");
            }
            Handles available = input.readLong() == revision ? handles : new Handles();
            reader.read(input, available);
            long checksum = checked.getChecksum().getValue();
            if (input.readLong() != checksum || input.read() != -1) {
                throw new IOException("IndexedDB file checksum or length is invalid");
            }
        } finally {
            stream.close();
        }
    }

    /** Removes both revisions and releases process-local signing and crypto handles. / 두 리비전을 삭제하고 프로세스 내부 서명 및 암호 핸들을 놓는다. */
    void delete() throws IOException {
        if (backup.exists() && !backup.delete() || file.exists() && !file.delete()) {
            throw new IOException("Cannot delete the IndexedDB file");
        }
        forgetHandles();
    }

    /** Releases references held by this file object when its catalog is invalidated. / 카탈로그가 무효화되면 파일 객체가 보유한 참조를 놓는다. */
    void forgetHandles() {
        handles = new Handles();
        revision = 0;
    }

    /** Clears snapshots managed by the process directory without touching unrelated files. / 관련 없는 파일을 건드리지 않고 프로세스 디렉터리의 스냅샷을 지운다. */
    static void clear(File directory) {
        File[] entries = directory.listFiles();
        if (entries != null) {
            for (File entry : entries) { // 프로세스 전용 형식의 일반 파일만 정리한다.
                if (entry.isFile() && entry.getName().matches("db-[0-9a-f]{64}\\.(dat|bak)|db-write-[0-9]+\\.tmp")) {
                    entry.delete();
                }
            }
        }
        directory.delete();
    }

    /** Hashes exact origin and name code units for a safe filename. / 안전한 파일 이름을 위해 오리진과 이름의 정확한 부호 단위를 해시한다. */
    private static String digest(String origin, String name) {
        try {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            add(hash, origin);
            add(hash, name);
            StringBuilder result = new StringBuilder(64);
            for (byte octet : hash.digest()) { // SHA-256의 각 바이트를 16진수로 표현한다.
                result.append(Character.forDigit((octet >>> 4) & 15, 16));
                result.append(Character.forDigit(octet & 15, 16));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException unavailable) {
            throw new AssertionError(unavailable);
        }
    }

    /** Adds one length-prefixed UTF-16 string to the filename digest. / 파일 이름 다이제스트에 길이와 UTF-16 문자열을 추가한다. */
    private static void add(MessageDigest digest, String text) {
        int length = text.length();
        digest.update((byte) (length >>> 24));
        digest.update((byte) (length >>> 16));
        digest.update((byte) (length >>> 8));
        digest.update((byte) length);
        for (int i = 0; i < length; i++) { // JavaScript의 홀로 있는 서로게이트도 서로 다른 이름으로 처리한다.
            char unit = text.charAt(i);
            digest.update((byte) (unit >>> 8));
            digest.update((byte) unit);
        }
    }

    /** Bounds bytes written by all layers of the IndexedDB storage writer. / IndexedDB 저장 작성기의 모든 계층이 쓰는 바이트 수를 제한한다. */
    private static final class BoundedOutput extends FilterOutputStream {
        /** Number of writable bytes left in this file. / 이 파일에 남은 쓰기 가능 바이트 수. */
        private long remaining = MAX_FILE_BYTES;

        /** Wraps the buffered output stream. / 버퍼링한 출력 스트림을 감싼다. */
        BoundedOutput(OutputStream output) {
            super(output);
        }

        /** Writes one byte after checking the file size ceiling. / 파일 크기 상한을 확인한 후 바이트 하나를 쓴다. */
        public void write(int value) throws IOException {
            charge(1);
            out.write(value);
        }

        /** Writes a slice without expanding it into individual byte calls. / 개별 바이트 호출로 분해하지 않고 조각을 쓴다. */
        public void write(byte[] buffer, int offset, int length) throws IOException {
            charge(length);
            out.write(buffer, offset, length);
        }

        /** Rejects additional bytes beyond the configured ceiling. / 설정된 상한을 넘는 바이트를 거부한다. */
        private void charge(int count) throws IOException {
            if (count > remaining) {
                throw new IOException("The IndexedDB file size limit was exceeded");
            }
            remaining -= count;
        }
    }
}
