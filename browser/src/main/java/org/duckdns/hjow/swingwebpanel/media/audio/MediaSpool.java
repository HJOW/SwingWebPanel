package org.duckdns.hjow.swingwebpanel.media.audio;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;

/**
 * The receiver of the body of a media response while it streams in (plan item P18-08): the first {@link #MEMORY_LIMIT} bytes stay in memory;
 * when the body grows beyond that, everything moves to a temporary file (<code>File.createTempFile</code> in the default temporary directory)
 * and the rest is appended there, so a long recording never sits in the heap. A body larger than {@link #MAX_BYTES} fails with an
 * {@link IOException}, which aborts the request. {@link #finish()} turns the received bytes into a {@link MediaData} that owns the file;
 * {@link #discard()} deletes a partial file (failure, cancellation). Independent readers can consume bytes while the fetching thread writes.
 * <p>
 * 미디어 응답의 본문이 흘러 들어오는 동안의 받는 쪽(계획 P18-08): 처음 {@link #MEMORY_LIMIT} 바이트는 메모리에 두고, 본문이 그보다 커지면 모두 임시
 * 파일(기본 임시 디렉터리의 <code>File.createTempFile</code>)로 옮겨 나머지를 거기에 붙이므로 긴 녹음이 힙에 놓이지 않는다. {@link #MAX_BYTES} 보다 큰
 * 본문은 {@link IOException} 으로 실패하여 요청을 중단한다. {@link #finish()} 는 받은 바이트를 파일을 소유하는 {@link MediaData} 로 바꾸고
 * {@link #discard()} 는 덜 받은 파일을 지운다(실패, 취소). 가져오는 스레드가 쓰는 동안 독립된 판독기가 바이트를 읽을 수 있다.
 */
public final class MediaSpool extends OutputStream {

    /**
     * The largest body that stays in memory: 1 MiB (a short sound; anything longer goes to a temporary file).
     * <p>
     * 메모리에 남는 가장 큰 본문: 1 MiB(짧은 소리. 더 긴 것은 임시 파일로 간다).
     */
    public static final int MEMORY_LIMIT = 1024 * 1024;

    /**
     * The largest media body that is accepted on disk: 2 GiB minus one byte (<code>Integer.MAX_VALUE</code>), so that every position inside
     * the resource fits a Java <code>int</code> as the container parsers expect. A larger body fails like an unsupported resource.
     * <p>
     * 디스크에 받아들이는 가장 큰 미디어 본문: 2 GiB 에서 1 바이트 뺀 값(<code>Integer.MAX_VALUE</code>). 컨테이너 해석기가 기대하듯 리소스 안의 모든 위치가
     * Java <code>int</code> 에 들어가도록 한다. 더 큰 본문은 지원하지 않는 리소스처럼 실패한다.
     */
    public static final long MAX_BYTES = Integer.MAX_VALUE;

    /**
     * The prefix of the temporary file names.
     * <p>
     * 임시 파일 이름의 접두사.
     */
    static final String FILE_PREFIX = "swingwebpanel-media-";

    /**
     * The limit of this spool.
     * <p>
     * 이 받는 쪽의 한도.
     */
    private final long maxBytes;

    /**
     * The memory threshold of this spool.
     * <p>
     * 이 받는 쪽의 메모리 문턱.
     */
    private final int memoryLimit;

    /**
     * The bytes in memory, null after moving to the file.
     * <p>
     * 메모리의 바이트. 파일로 옮긴 뒤에는 null.
     */
    private Memory memory = new Memory();

    /**
     * The temporary file, null while in memory.
     * <p>
     * 임시 파일. 메모리에 있는 동안은 null.
     */
    private File file;

    /**
     * The stream into the file, null while in memory or after closing.
     * <p>
     * 파일로 가는 스트림. 메모리에 있거나 닫은 뒤에는 null.
     */
    private OutputStream out;

    /** Shared temporary file reader, open only during reception. / 수신 중에만 열려 있는 공유 임시 파일 판독기. */
    private RandomAccessFile input;

    /** Flushed prefix of the temporary file. / 임시 파일에 기록이 끝난 앞부분의 길이. */
    private long flushed;

    /** True when the body sink has been closed. / 본문을 쓰는 쪽이 닫히면 true. */
    private boolean sinkClosed;

    /** The completed resource, or null on failure and while receiving. / 완료된 리소스. 받는 중이거나 실패하면 null. */
    private MediaData completed;

    /**
     * The bytes received.
     * <p>
     * 받은 바이트 수.
     */
    private long count;

    /**
     * True after {@link #finish()} or {@link #discard()}.
     * <p>
     * {@link #finish()} 나 {@link #discard()} 뒤에 true.
     */
    private boolean done;

    /**
     * Creates a spool with the default limits.
     * <p>
     * 기본 한도로 받는 쪽을 만든다.
     */
    public MediaSpool() {
        this(MEMORY_LIMIT, MAX_BYTES);
    }

    /**
     * Creates a spool with given limits (tests use small ones).
     * <p>
     * 정한 한도로 받는 쪽을 만든다(시험은 작은 값을 쓴다).
     *
     * @param memoryLimit the largest body kept in memory / 메모리에 두는 가장 큰 본문
     * @param maxBytes    the largest body accepted / 받아들이는 가장 큰 본문
     */
    public MediaSpool(int memoryLimit, long maxBytes) {
        this.memoryLimit = Math.max(0, memoryLimit);
        this.maxBytes = Math.min(MAX_BYTES, Math.max(0, maxBytes));
    }

    /**
     * Writes one byte.
     * <p>
     * 바이트 하나를 쓴다.
     *
     * @param b the byte / 바이트
     * @throws IOException over the limit or on a disk error / 한도 초과나 디스크 오류 시
     */
    public void write(int b) throws IOException {
        write(new byte[] { (byte) b }, 0, 1);
    }

    /**
     * Writes bytes, moving to the temporary file when the memory threshold is passed.
     * <p>
     * 바이트를 쓴다. 메모리 문턱을 넘으면 임시 파일로 옮긴다.
     *
     * @param b   the bytes / 바이트
     * @param off the start / 시작
     * @param len the number / 수
     * @throws IOException over the limit or on a disk error / 한도 초과나 디스크 오류 시
     */
    public synchronized void write(byte[] b, int off, int len) throws IOException {
        if (b == null) {
            throw new NullPointerException("bytes");
        }
        if (off < 0 || len < 0 || off > b.length - len) {
            throw new IndexOutOfBoundsException();
        }
        if (sinkClosed) {
            throw new IOException("the media spool is closed");
        }
        if (count + len > maxBytes) {
            throw new IOException("the media resource is larger than " + maxBytes + " bytes");
        }
        // 메모리 문턱을 넘으면 지금까지 받은 것을 임시 파일로 옮긴다.
        if (memory != null && count + len > memoryLimit) {
            file = File.createTempFile(FILE_PREFIX, ".part");
            out = new BufferedOutputStream(new FileOutputStream(file), 64 * 1024);
            memory.writeTo(out);
            memory = null;
        }
        if (memory != null) {
            memory.write(b, off, len);
        } else {
            out.write(b, off, len);
        }
        count += len;
        notifyAll();
    }

    /**
     * Returns the bytes received so far.
     * <p>
     * 지금까지 받은 바이트 수를 반환한다.
     *
     * @return the count / 수
     */
    public synchronized long getCount() {
        return count;
    }

    /**
     * Returns the temporary file, or null while the body is in memory (for tests).
     * <p>
     * 임시 파일을 반환한다. 본문이 메모리에 있으면 null(시험용).
     *
     * @return the file or null / 파일 또는 null
     */
    public synchronized File getFile() {
        return file;
    }

    /**
     * Opens a reader at the start of the body. A read waits for the first requested byte, returns the available prefix,
     * and treats only a successfully completed body as end of stream. Close the reader to stop its reads.
     * <p>
     * 본문 시작 위치에 판독기를 연다. 읽기는 요청한 첫 바이트가 올 때까지 기다린 뒤 이미 받은 부분을 반환한다.
     * 성공적으로 완료한 본문에서만 스트림 끝을 반환한다. 판독기를 닫으면 읽기를 중단한다.
     * @return independent reader / 독립적인 판독기
     */
    public Reader openStream() {
        return new Reader();
    }

    /**
     * Flushes the file stream; the fetch layer calls it at the end of the body.
     * <p>
     * 파일 스트림을 비운다. 가져오기 계층이 본문 끝에서 부른다.
     *
     * @throws IOException on a disk error / 디스크 오류 시
     */
    public synchronized void flush() throws IOException {
        if (out != null) {
            out.flush();
            flushed = count;
        }
    }

    /**
     * Closes the file stream (the fetch layer closes the sink); the received bytes stay until {@link #finish()} or {@link #discard()}.
     * <p>
     * 파일 스트림을 닫는다(가져오기 계층이 받는 쪽을 닫는다). 받은 바이트는 {@link #finish()} 나 {@link #discard()} 까지 남는다.
     *
     * @throws IOException on a disk error / 디스크 오류 시
     */
    public synchronized void close() throws IOException {
        sinkClosed = true;
        OutputStream o = out;
        out = null;
        if (o != null) {
            o.close();
            flushed = count;
        }
    }

    /**
     * Ends the reception and returns the data; the caller owns it (and must release it).
     * <p>
     * 받기를 끝내고 데이터를 반환한다. 호출자가 소유한다(그리고 놓아야 한다).
     *
     * @return the data / 데이터
     * @throws IOException if the file cannot be completed / 파일을 마무리할 수 없으면
     */
    public synchronized MediaData finish() throws IOException {
        if (done) {
            throw new IOException("the media spool is finished");
        }
        close();
        closeInput();
        // 판독기는 같은 위치에서 완성된 저장소로 넘어간다.
        if (memory != null) {
            completed = MediaData.of(memory.toByteArray());
            memory = null;
        } else {
            completed = MediaData.ofTemporaryFile(file);
        }
        done = true;
        notifyAll();
        return completed;
    }

    /**
     * Drops what was received and deletes the temporary file (idempotent; nothing happens after {@link #finish()}).
     * <p>
     * 받은 것을 버리고 임시 파일을 지운다(여러 번 불러도 된다. {@link #finish()} 뒤에는 아무 일도 하지 않는다).
     */
    public synchronized void discard() {
        if (done) {
            return;
        }
        done = true;
        memory = null;
        try {
            close();
        } catch (IOException e) {
            // 닫기 실패는 무시하고 지우기를 시도한다.
            out = null;
        }
        try {
            closeInput();
        } catch (IOException e) {
            // 파일 닫기 오류와 관계없이 대기 중인 판독기를 깨운다.
        }
        notifyAll();
        if (file != null && file.exists() && !file.delete()) {
            // 지울 수 없으면 운영체제의 임시 파일 정리에 맡긴다.
            return;
        }
    }

    /**
     * Closes the temporary file reader before the file changes owners or is deleted.
     * <p>파일 소유권을 넘기거나 삭제하기 전에 임시 파일 판독기를 닫는다.
     * @throws IOException if the file cannot be closed / 파일 닫기 실패 시
     */
    private void closeInput() throws IOException {
        if (input != null) {
            RandomAccessFile old = input;
            input = null;
            old.close();
        }
    }

    /** In-memory prefix with bulk access without copying the entire buffer. / 전체 버퍼를 복제하지 않고 앞부분을 읽는 메모리 저장소. */
    private static final class Memory extends ByteArrayOutputStream {
        /** Creates an empty buffer. / 빈 버퍼를 만든다. */
        Memory() {
        }

        /** Copies a received range. / 받은 범위를 복사한다.
         * @param position source position / 원천 위치
         * @param b destination / 대상
         * @param off destination offset / 대상 시작 위치
         * @param len byte count / 바이트 수
         */
        void copy(int position, byte[] b, int off, int len) {
            System.arraycopy(buf, position, b, off, len);
        }
    }

    /** Reader whose state is guarded by the spool monitor. / 스풀 모니터가 상태를 보호하는 판독기. */
    public final class Reader extends InputStream {
        /** Position of the next byte. / 다음 바이트 위치. */
        private long position;
        /** Source opened after successful completion. / 성공적으로 완료한 뒤 연 원천. */
        private ByteSource source;
        /** Whether this reader was closed independently. / 이 판독기를 별도로 닫았는지 여부. */
        private boolean closed;

        /** Starts at the beginning of the body. / 본문 시작 위치에서 연다. */
        private Reader() {
        }

        /**
         * Shares this reader with a decoder that knows the declared body length. A range inside that length waits for all of its bytes.
         * The decoder must close the view when done. Closing either view stops both.
         * <p>선언된 본문 길이를 아는 디코더와 이 판독기를 공유한다. 그 길이 안의 범위를 요청하면 범위 전체가 도착하기를 기다린다.
         * 디코더는 다 읽으면 원천을 닫아야 한다. 어느 쪽을 닫아도 둘 다 닫힌다.
         * @param length declared decoded length / 선언된 디코딩 후 본문 길이
         * @return fixed-length view of the body / 길이가 고정된 본문 원천
         */
        public ByteSource asByteSource(long length) {
            if (length < 0 || length > maxBytes) {
                throw new IllegalArgumentException("invalid declared audio length");
            }
            return new DeclaredByteSource(this, length);
        }

        /** Checks whether the pending body was discarded by the fetch owner. / 가져오기 소유자가 미완성 본문을 버렸는지 검사한다. */
        public boolean isDiscarded() {
            synchronized (MediaSpool.this) {
                return done && completed == null;
            }
        }

        /** Reads one byte or returns -1 at the end. / 한 바이트를 읽거나 끝에서 -1을 반환한다.
         * @return unsigned byte or -1 / 부호 없는 바이트 또는 -1
         * @throws IOException on cancellation or input failure / 취소 또는 입력 실패 시
         */
        public int read() throws IOException {
            byte[] b = new byte[1];
            return read(b, 0, 1) < 0 ? -1 : b[0] & 0xff;
        }

        /** Reads from the current position, waiting until at least one byte is available. / 현재 위치에 한 바이트 이상 도착하면 읽는다.
         * @param b destination / 대상
         * @param off offset / 시작 위치
         * @param len maximum count / 최대 수
         * @return bytes read or -1 at successful end / 읽은 바이트 수 또는 완료 후 끝에서 -1
         * @throws IOException on cancellation or input failure / 취소 또는 입력 실패 시
         */
        public int read(byte[] b, int off, int len) throws IOException {
            if (b == null) {
                throw new NullPointerException("bytes");
            }
            if (off < 0 || len < 0 || off > b.length - len) {
                throw new IndexOutOfBoundsException();
            }
            if (len == 0) {
                return 0;
            }
            synchronized (MediaSpool.this) {
                int n = readAt(position, b, off, len, 1);
                if (n == 0) {
                    return -1;
                }
                position += n;
                return n;
            }
        }

        /** Reads a range while guarding both the backing storage and this reader. / 저장소와 판독기의 상태를 보호하며 범위를 읽는다.
         * @param start source position / 원천 위치
         * @param b destination / 대상
         * @param off offset / 시작 위치
         * @param len maximum bytes / 최대 바이트 수
         * @param min minimum bytes before a pending read can return / 대기 중인 읽기를 끝낼 최소 바이트 수
         * @return bytes read or 0 at successful end / 읽은 바이트 수 또는 완료 후 끝에서 0
         * @throws IOException on cancellation or input failure / 취소 또는 입력 실패 시
         */
        private int readAt(long start, byte[] b, int off, int len, int min) throws IOException {
            // 아직 범위가 도착하지 않았으면 스풀 모니터를 놓고 쓰기나 종료를 기다린다.
            while (!closed && !done && count < start + min) {
                try {
                    MediaSpool.this.wait();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new InterruptedIOException("interrupted while waiting for media data");
                }
            }
            checkOpen();
            int n = (int) Math.min(len, Math.max(0, count - start));
            if (n == 0) {
                return 0;
            }
            // 저장 위치와 수신 단계에 맞춰 이미 도착한 범위만 읽는다.
            if (completed != null) {
                if (source == null) {
                    source = completed.open();
                }
                try {
                    return source.read(start, b, off, n);
                } catch (ByteSourceException e) {
                    throw new IOException(e.getMessage(), e);
                }
            }
            if (memory != null) {
                memory.copy((int) start, b, off, n);
            } else {
                if (start + n > flushed) {
                    flush();
                }
                if (input == null) {
                    input = new RandomAccessFile(file, "r");
                }
                input.seek(start);
                input.readFully(b, off, n);
            }
            return n;
        }

        /** Reports how many bytes can be read without waiting for reception. / 수신을 기다리지 않고 읽을 수 있는 바이트 수를 반환한다.
         * @return readable byte count / 읽을 수 있는 바이트 수
         * @throws IOException on cancellation or input failure / 취소 또는 입력 실패 시
         */
        public int available() throws IOException {
            synchronized (MediaSpool.this) {
                checkOpen();
                return (int) (count - position);
            }
        }

        /** Closes this reader and wakes its pending reads. / 이 판독기를 닫고 대기 중인 읽기를 깨운다. */
        public void close() {
            synchronized (MediaSpool.this) {
                closed = true;
                if (source != null) {
                    source.close();
                    source = null;
                }
                MediaSpool.this.notifyAll();
            }
        }

        /** Checks the reader and its owner while the spool monitor is held. / 스풀 모니터를 잡고 판독기와 소유자의 상태를 검사한다.
         * @throws IOException if the reader can no longer read / 판독기가 더 읽을 수 없으면
         */
        private void checkOpen() throws IOException {
            if (closed || (done && (completed == null || completed.isReleased()))) {
                throw new IOException("the media input was closed");
            }
        }
    }

    /** Fixed-length random-access view for the container readers. / 컨테이너 판독기가 사용하는 고정 길이 임의 접근 원천. */
    private final class DeclaredByteSource implements ByteSource.Growing {
        /** The shared reader. / 공유하는 판독기. */
        private final Reader reader;
        /** Length of the declared body. / 선언된 본문 길이. */
        private final long length;

        /** Wraps the reader. / 판독기를 감싼다.
         * @param reader body reader / 본문 판독기
         * @param length declared length / 선언된 길이
         */
        DeclaredByteSource(Reader reader, long length) {
            this.reader = reader;
            this.length = length;
        }

        /** Returns the fixed declared length. / 선언된 고정 길이를 반환한다. */
        public long length() {
            return length;
        }

        /** Returns the received part of this view. / 이 원천에서 이미 수신한 부분의 길이를 반환한다. */
        public long receivedLength() {
            return Math.min(length, getCount());
        }

        /** Gets one unsigned byte within the declared range. / 선언 범위 내 부호 없는 한 바이트를 반환한다. */
        public int get(long position) {
            if (position < 0 || position >= length) {
                throw new IndexOutOfBoundsException("position outside declared audio length");
            }
            byte[] b = new byte[1];
            read(position, b, 0, 1);
            return b[0] & 0xff;
        }

        /** Gets a range, waiting for the final requested byte inside the body. / 본문 안에서 마지막으로 요청한 바이트까지 기다려 범위를 읽는다. */
        public int read(long position, byte[] b, int off, int len) {
            if (b == null) {
                throw new NullPointerException("bytes");
            }
            if (position < 0 || off < 0 || len < 0 || off > b.length - len) {
                throw new IndexOutOfBoundsException();
            }
            int n = (int) Math.min(len, Math.max(0, length - position));
            synchronized (MediaSpool.this) {
                try {
                    reader.checkOpen();
                    if (n > 0 && reader.readAt(position, b, off, n, n) != n) {
                        throw new IOException("the audio response ended before its declared length");
                    }
                    return n;
                } catch (IOException e) {
                    throw new ByteSourceException(e.getMessage(), e);
                }
            }
        }

        /** Closes the reader and stops its pending reads. / 판독기를 닫고 대기 중인 읽기를 중단한다. */
        public void close() {
            reader.close();
        }
    }
}
