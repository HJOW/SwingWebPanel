package org.duckdns.hjow.swingwebpanel.dom.html;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.lang.ref.PhantomReference;
import java.lang.ref.ReferenceQueue;
import java.util.HashSet;
import java.util.Set;

/** A private disk snapshot of a user-selected file. / 사용자가 선택한 파일의 비공개 디스크 스냅샷. */
final class FileSnapshot {
    /** Buffer used for disk copies and streaming. / 디스크 복사와 스트리밍에 쓰는 버퍼 크기. */
    static final int BUFFER_BYTES = 64 * 1024;

    /** The temporary copy, never exposed to a document. / 문서에 노출하지 않는 임시 복사본. */
    private final File file;

    /** Associates a completed copy with its lifetime. / 완료한 복사본을 수명 관리에 연결한다.
     * @param file the completed temporary copy / 완료한 임시 복사본 */
    private FileSnapshot(File file) {
        this.file = file;
        synchronized (Cleanup.LIVE) {
            Cleanup.LIVE.add(new Cleanup(this, file));
        }
    }

    /** Copies exactly the original size in bounded chunks. / 처음 확인한 크기의 데이터를 일정한 버퍼로 복사한다.
     * @param source file selected by the user / 사용자가 선택한 파일
     * @param size verified source length / 확인한 원본 크기
     * @param modified initial modification time / 처음 확인한 수정 시각
     * @return an immutable snapshot / 불변 스냅샷
     * @throws IOException if the file changes or cannot be copied / 파일이 바뀌었거나 복사할 수 없으면 발생 */
    static FileSnapshot copy(File source, long size, long modified) throws IOException {
        File temp = File.createTempFile("swingwebpanel-upload-", ".part");
        boolean committed = false;
        try {
            // POSIX 임시 파일에서는 선택한 데이터가 들어가기 전에 사용자 전용 권한을 적용한다.
            if (File.separatorChar == '/' && (!temp.setReadable(false, false) || !temp.setWritable(false, false)
                    || !temp.setReadable(true, true) || !temp.setWritable(true, true))) {
                throw new IOException("Could not restrict access to the file snapshot");
            }
            copyBytes(source, temp, size);
            // 복사 도중 원본이 달라지면 변경 중인 사본을 선택 결과로 사용하지 않는다.
            if (source.length() != size || source.lastModified() != modified) {
                throw new IOException("The selected file changed while it was being read");
            }
            FileSnapshot snapshot = new FileSnapshot(temp);
            committed = true;
            return snapshot;
        } finally {
            if (!committed) {
                temp.delete();
            }
        }
    }

    /** Writes the snapshot before registering it for reuse. / 스냅샷을 다시 열 수 있도록 등록하기 전에 복사한다.
     * @param source the original file / 원본 파일
     * @param temp the private output file / 비공개 출력 파일
     * @param size expected file size / 예상한 파일 크기
     * @throws IOException if the copy fails / 복사에 실패하면 발생 */
    private static void copyBytes(File source, File temp, long size) throws IOException {
        InputStream in = new FileInputStream(source);
        try {
            FileOutputStream out = new FileOutputStream(temp);
            try {
                byte[] buffer = new byte[(int) Math.min(BUFFER_BYTES, size)];
                long left = size;
                // 선택 시 확인한 크기까지만 복사하며 취소된 파일 읽기를 중단한다.
                while (left > 0) {
                    if (Thread.currentThread().isInterrupted()) {
                        throw new InterruptedIOException("File selection was interrupted");
                    }
                    int count = in.read(buffer, 0, (int) Math.min(buffer.length, left));
                    if (count < 0) {
                        throw new IOException("The selected file became shorter");
                    }
                    out.write(buffer, 0, count);
                    left -= count;
                }
                // 길이가 0인 파일과 마지막 블록을 쓰는 사이에 취소된 파일도 게시하지 않는다.
                if (Thread.currentThread().isInterrupted()) {
                    throw new InterruptedIOException("File selection was interrupted");
                }
                if (in.read() != -1) {
                    throw new IOException("The selected file became larger");
                }
            } finally {
                out.close();
            }
        } finally {
            in.close();
        }
    }

    /** Opens the copy, keeping it alive while the stream is open. / 복사본을 열고 스트림이 열려 있는 동안 복사본을 유지한다.
     * @return an independent reader / 독립적인 읽기 스트림
     * @throws IOException if the copy cannot be opened / 복사본을 열 수 없으면 발생 */
    InputStream open() throws IOException {
        try {
            return new SnapshotReader(this);
        } catch (IOException e) {
            throw new IOException("The selected file snapshot could not be opened");
        } catch (SecurityException e) {
            throw new IOException("The selected file snapshot could not be opened");
        }
    }

    /** Keeps the snapshot reachable while bytes are being read. / 바이트를 읽는 중에 스냅샷 참조를 유지한다. */
    private static final class SnapshotReader extends FileInputStream {
        /** A strong reference for the lifetime of the stream. / 스트림 수명 동안의 강한 참조. */
        private FileSnapshot snapshot;

        /** Opens an independent reader with a snapshot reference. / 스냅샷 참조를 갖는 독립적인 읽기 스트림을 연다.
         * @param snapshot leased snapshot / 참조할 스냅샷
         * @throws IOException if the stream cannot be opened / 스트림을 열 수 없으면 발생 */
        SnapshotReader(FileSnapshot snapshot) throws IOException {
            super(snapshot.file);
            this.snapshot = snapshot;
        }

        /** Closes the handle before releasing the file reference. / 파일 참조를 놓기 전에 핸들을 닫는다.
         * @throws IOException if closing fails / 닫기가 실패하면 발생 */
        public void close() throws IOException {
            try {
                super.close();
            } finally {
                snapshot = null;
            }
        }
    }

    /** Tracks cleanup without holding the file snapshot itself. / 스냅샷을 붙잡지 않고 임시 파일 정리를 추적한다. */
    private static final class Cleanup extends PhantomReference<FileSnapshot> {
        /** Completed snapshots awaiting reachability cleanup. / 참조 수명 종료 뒤 정리를 기다리는 완료한 스냅샷 목록. */
        private static final Set<Cleanup> LIVE = new HashSet<Cleanup>();
        /** Snapshot references after their last holder leaves. / 마지막 소유자가 사라진 스냅샷 참조 큐. */
        private static final ReferenceQueue<FileSnapshot> COLLECTED = new ReferenceQueue<FileSnapshot>();

        static {
            Thread reaper = new Thread(new Runnable() {
                /** Deletes collected snapshots, retrying failures at shutdown. / 수거된 스냅샷을 지우며 실패한 삭제는 종료 시 다시 시도한다. */
                public void run() {
                    // 수거 알림이 올 때까지 기다렸다가 파일을 정리한다.
                    while (!Thread.currentThread().isInterrupted()) {
                        try {
                            Cleanup stale = (Cleanup) COLLECTED.remove();
                            synchronized (LIVE) {
                                if (stale.file.delete() || !stale.file.exists()) {
                                    LIVE.remove(stale);
                                }
                            }
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    }
                }
            }, "swingwebpanel-upload-cleanup");
            reaper.setDaemon(true);
            reaper.start();
            Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
                /** Removes remaining snapshots on normal JVM shutdown. / JVM이 정상 종료할 때 남은 스냅샷을 제거한다. */
                public void run() {
                    synchronized (LIVE) {
                        // 이 프로세스가 생성해 아직 보유한 파일만 지운다.
                        for (Cleanup copy : LIVE) {
                            copy.file.delete();
                        }
                    }
                }
            }, "swingwebpanel-upload-shutdown"));
        }

        /** Path to delete after the snapshot is collected. / 스냅샷 수거 뒤 삭제할 경로. */
        private final File file;

        /** Registers the cleanup target. / 정리할 대상을 등록한다.
         * @param snapshot tracked snapshot / 추적할 스냅샷
         * @param file temporary file / 임시 파일 */
        Cleanup(FileSnapshot snapshot, File file) {
            super(snapshot, COLLECTED);
            this.file = file;
        }
    }
}
