package org.duckdns.hjow.swingwebpanel.dom.html;

import java.io.DataInputStream;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLConnection;
import java.util.Arrays;

/**
 * One file that the user selected for a file upload control (<code>input type=file</code>): the file name without any directory, the MIME
 * type, the modification time and the bytes. The host (the file chooser of the Swing component) reads the file the user picked and
 * hands it over; a page can only see the name, size, type and modification time of such files and can never choose a path itself.
 * Instances are immutable.
 * <p>
 * 파일 업로드 컨트롤(<code>input type=file</code>)에 사용자가 선택한 파일 하나: 디렉터리가 없는 파일 이름, MIME 타입, 수정 시각, 바이트. 호스트(Swing 컴포넌트의
 * 파일 선택기)가 사용자가 고른 파일을 읽어 넘기며, 페이지는 그런 파일의 이름, 크기, 타입, 수정 시각만 볼 수 있고 스스로 경로를 고를 수는 없다. 인스턴스는
 * 불변이다.
 */
public final class FileEntry {

    /** The file name without a directory. / 디렉터리가 없는 파일 이름. */
    private final String name;

    /** The MIME type, empty if unknown. / MIME 타입. 모르면 빈 문자열. */
    private final String type;

    /** The modification time in milliseconds since the epoch. / 에포크 이후 밀리초의 수정 시각. */
    private final long lastModified;

    /** The content (never modified). / 내용(바뀌지 않는다). */
    private final byte[] content;

    /** A private copy of a user-selected file, when disk-backed. / 디스크에 저장하는 사용자 선택 파일의 비공개 복사본. */
    private final FileSnapshot snapshot;

    /** Immutable byte length. / 불변 바이트 크기. */
    private final long size;

    /**
     * Creates a file entry; directory parts of the name are dropped and the bytes are copied.
     * <p>
     * 파일 항목을 만든다. 이름의 디렉터리 부분은 버리고 바이트는 복사한다.
     *
     * @param name         file name (a path is reduced to its last segment) / 파일 이름(경로는 마지막 구간만 남긴다)
     * @param type         MIME type or null / MIME 타입 또는 null
     * @param lastModified modification time in milliseconds since the epoch / 에포크 이후 밀리초의 수정 시각
     * @param content      the bytes / 바이트
     */
    public FileEntry(String name, String type, long lastModified, byte[] content) {
        this(name, type, lastModified, content == null ? new byte[0] : content.clone(), null, content == null ? 0 : content.length);
    }

    /** Creates an entry from an owned copy of the bytes or a disk snapshot. / 소유한 바이트 배열이나 디스크 스냅샷에서 파일 항목을 만든다.
     * @param name file name / 파일 이름
     * @param type MIME type / MIME 타입
     * @param lastModified modification time / 수정 시각
     * @param content bytes owned by the entry or null for disk backing / 항목이 소유한 바이트. 디스크를 사용하면 null
     * @param snapshot private disk copy or null / 비공개 디스크 복사본 또는 null
     * @param size length in bytes / 바이트 크기 */
    private FileEntry(String name, String type, long lastModified, byte[] content, FileSnapshot snapshot, long size) {
        String n = name == null ? "" : name;
        int cut = Math.max(n.lastIndexOf('/'), n.lastIndexOf('\\'));
        this.name = cut >= 0 ? n.substring(cut + 1) : n;
        this.type = type == null ? "" : HtmlText.lower(type);
        this.lastModified = lastModified;
        this.content = content;
        this.snapshot = snapshot;
        this.size = size;
    }

    /** Captures the contents of a regular file passed by the trusted host. / 신뢰된 호스트가 건넨 일반 파일의 내용을 확보한다.
     * @param source file explicitly chosen by the user / 사용자가 직접 선택한 파일
     * @param limit maximum size in bytes / 최대 바이트 크기
     * @return snapshot, or null if absent, irregular or too large / 스냅샷. 파일이 없거나 일반 파일이 아니거나 한도를 넘으면 null
     * @throws IOException if the source or snapshot cannot be read or written / 원본 또는 스냅샷 입출력에 실패하면 발생 */
    public static FileEntry capture(File source, long limit) throws IOException {
        if (source == null || !source.isFile()) {
            return null;
        }
        long size = source.length();
        if (size > limit) {
            return null;
        }
        long modified = source.lastModified();
        String name = source.getName();
        String type = URLConnection.guessContentTypeFromName(name);
        return new FileEntry(name, type, modified, null, FileSnapshot.copy(source, size, modified), size);
    }

    /**
     * Returns the file name.
     * <p>
     * 파일 이름을 반환한다.
     *
     * @return the name without directory / 디렉터리가 없는 이름
     */
    public String getName() {
        return name;
    }

    /**
     * Returns the MIME type.
     * <p>
     * MIME 타입을 반환한다.
     *
     * @return the type, empty if unknown / 타입. 모르면 빈 문자열
     */
    public String getType() {
        return type;
    }

    /**
     * Returns the modification time.
     * <p>
     * 수정 시각을 반환한다.
     *
     * @return milliseconds since the epoch / 에포크 이후 밀리초
     */
    public long getLastModified() {
        return lastModified;
    }

    /**
     * Returns the size in bytes.
     * <p>
     * 바이트 크기를 반환한다.
     *
     * @return the size / 크기
     */
    public long getSize() {
        return size;
    }

    /**
     * Returns a copy of the bytes.
     * <p>
     * 바이트의 복사본을 반환한다.
     *
     * @return the bytes / 바이트
     */
    public byte[] getContent() {
        try {
            if (size > Integer.MAX_VALUE) {
                throw new IOException("The file is too large for a byte array");
            }
            return readBytes(0, (int) size);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read the file snapshot", e);
        }
    }

    /** Reads a range without loading bytes outside it. / 범위 밖의 바이트를 읽지 않고 지정한 범위만 반환한다.
     * @param offset first byte / 처음 읽을 바이트 위치
     * @param count number of bytes to return / 읽을 바이트 수
     * @return copy of the requested bytes / 요청한 바이트의 사본
     * @throws IOException if the snapshot cannot supply the bytes / 스냅샷에서 읽을 수 없으면 발생 */
    public byte[] readBytes(long offset, int count) throws IOException {
        checkRange(offset, count);
        if (snapshot == null) {
            return Arrays.copyOfRange(content, (int) offset, (int) offset + count);
        }
        byte[] bytes = new byte[count];
        DataInputStream in = new DataInputStream(snapshot.open());
        try {
            skipToRange(in, offset);
            in.readFully(bytes);
            return bytes;
        } finally {
            in.close();
        }
    }

    /** Writes the file to a caller-owned stream. / 파일을 호출자가 소유한 스트림에 쓴다.
     * @param out destination stream / 출력 스트림
     * @throws IOException if reading or writing fails / 입출력에 실패하면 발생 */
    public void writeTo(OutputStream out) throws IOException {
        writeTo(out, 0, size);
    }

    /** Writes a file range without allocating an array for the range. / 범위 전체를 배열로 만들지 않고 파일의 지정 범위를 쓴다.
     * @param out caller-owned output stream / 호출자가 소유한 출력 스트림
     * @param offset first byte to write / 처음 쓸 바이트 위치
     * @param length byte count / 바이트 수
     * @throws IndexOutOfBoundsException if the range is outside the file / 범위가 파일을 벗어나면 발생
     * @throws IOException if reading or writing fails / 입출력에 실패하면 발생 */
    public void writeTo(OutputStream out, long offset, long length) throws IOException {
        checkRange(offset, length);
        if (length == 0) {
            return;
        }
        if (snapshot == null) {
            out.write(content, (int) offset, (int) length);
            return;
        }
        InputStream in = snapshot.open();
        try {
            skipToRange(in, offset);
            byte[] buffer = new byte[(int) Math.min(FileSnapshot.BUFFER_BYTES, length)];
            long left = length;
            // 요청한 부분만 고정 크기 버퍼 단위로 전송한다.
            while (left > 0) {
                int count = in.read(buffer, 0, (int) Math.min(buffer.length, left));
                if (count < 0) {
                    throw new EOFException("The file snapshot ended while reading");
                }
                out.write(buffer, 0, count);
                left -= count;
            }
        } finally {
            in.close();
        }
    }

    /** Validates a range without overflowing a long. / long 오버플로 없이 범위를 검사한다.
     * @param offset first byte / 첫 바이트 위치
     * @param length byte count / 바이트 수 */
    private void checkRange(long offset, long length) {
        if (offset < 0 || length < 0 || offset > size - length) {
            throw new IndexOutOfBoundsException("File range out of bounds");
        }
    }

    /** Skips to a range in a newly opened snapshot. / 새로 연 스냅샷에서 범위 시작점까지 이동한다.
     * @param in open snapshot stream / 열린 스냅샷 스트림
     * @param offset starting byte / 시작 바이트 위치
     * @throws IOException if the snapshot cannot supply the bytes / 스냅샷에서 필요한 위치까지 이동할 수 없으면 발생 */
    private static void skipToRange(InputStream in, long offset) throws IOException {
        // 운영체제가 skip을 일부만 처리하면 남은 위치까지 계속 이동한다.
        while (offset > 0) {
            long skipped = in.skip(offset);
            if (skipped == 0) {
                if (in.read() == -1) {
                    throw new EOFException("The file snapshot ended before the requested range");
                }
                skipped = 1;
            }
            offset -= skipped;
        }
    }
}
