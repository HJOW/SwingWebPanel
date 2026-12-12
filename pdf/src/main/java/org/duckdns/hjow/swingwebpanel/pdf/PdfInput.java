package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.Closeable;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.RandomAccessFile;

/** Bounded random access to the bytes of a PDF. / PDF 바이트를 한도 안에서 임의 접근으로 읽는다. */
final class PdfInput implements Closeable {

    /** Upper bound for the complete input. / 전체 입력의 상한. */
    private static final long MAX_LENGTH = 1024L * 1024 * 1024;
    /** Maximum size of one materialized binary range. / 메모리로 읽는 단일 바이너리 구간의 최대 크기. */
    private static final int MAX_RANGE = 32 * 1024 * 1024;
    /** Size of the read buffer for scanning a file. / 파일을 순회할 때 쓸 버퍼 크기. */
    private static final int BLOCK_SIZE = 8192;

    /** In-memory input, when present. / 메모리 입력을 사용하면 그 바이트 배열. */
    private final byte[] data;
    /** Open file for disk-backed input. / 디스크 입력에 사용하는 열린 파일. */
    private final RandomAccessFile file;
    /** Input length captured on opening. / 열었을 때 확인한 입력 길이. */
    private final long length;
    /** File read buffer, allocated only for a file. / 파일 입력에만 할당하는 읽기 버퍼. */
    private final byte[] block;
    /** First file offset represented in the read buffer. / 읽기 버퍼가 담고 있는 첫 파일 오프셋. */
    private long blockStart = -1;
    /** Whether the owner has released the input. / 소유자가 입력을 해제했는지 여부. */
    private boolean closed;

    /**
     * Creates input that takes ownership of the byte array. Keep the bytes unchanged until closing it.
     * 바이트 배열의 소유권을 받는다. 입력을 닫을 때까지 바이트를 변경하지 않는다.
     * @param data PDF bytes / PDF 바이트
     * @throws PdfException if the input is too large / 입력이 너무 클 때
     */
    PdfInput(byte[] data) throws PdfException {
        this(data, null, data.length);
    }

    /**
     * Opens a file for lazy reads. The caller closes the result when it finishes with the document.
     * 필요할 때만 읽도록 파일을 연다. 호출자는 문서 사용이 끝나면 결과를 닫는다.
     * @param path PDF file / PDF 파일
     * @return open PDF input / 열린 PDF 입력
     * @throws IOException when opening or measuring the file fails / 파일을 열거나 크기를 확인할 수 없을 때
     */
    static PdfInput open(File path) throws IOException {
        checkInterrupted();
        RandomAccessFile file = new RandomAccessFile(path, "r");
        try {
            return new PdfInput(null, file, file.length());
        } catch (IOException e) {
            file.close();
            throw e;
        }
    }

    /**
     * Creates the chosen backing input and stores its initial length.
     * 선택한 입력을 구성하고 처음 확인한 길이를 보관한다.
     * @param data memory input, if any / 메모리에서 읽을 배열
     * @param file file input, if any / 디스크에서 읽을 파일
     * @param length input length in bytes / 입력 바이트 길이
     * @throws PdfException if the input is too large / 입력 길이가 한도를 넘을 때
     */
    private PdfInput(byte[] data, RandomAccessFile file, long length) throws PdfException {
        if (length > MAX_LENGTH) {
            throw new PdfException(PdfException.Kind.LIMIT_EXCEEDED, "PDF input exceeds 1 GiB");
        }
        this.data = data;
        this.file = file;
        this.length = length;
        this.block = file == null ? null : new byte[BLOCK_SIZE];
    }

    /**
     * Returns the fixed length used for range checks.
     * 읽기 구간 검사에 쓰는 고정 길이를 반환한다.
     * @return input size in bytes / 입력의 바이트 크기
     */
    long length() {
        return length;
    }

    /**
     * Reads one unsigned byte. File access is serialized across readers.
     * 부호 없는 바이트 하나를 읽는다. 여러 읽기 작업의 파일 접근은 직렬화한다.
     * @param offset byte offset / 바이트 오프셋
     * @return unsigned byte, or -1 at end of input / 부호 없는 바이트 또는 EOF이면 -1
     * @throws IOException if the source was closed, truncated or could not be read / 입력이 닫혔거나 잘렸거나 읽을 수 없을 때
     */
    synchronized int at(long offset) throws IOException {
        checkRange(offset, 0);
        // 연속 스캔은 주기적으로 취소를 확인한다.
        if ((offset & 4095) == 0) {
            checkInterrupted();
        }
        if (offset == length) {
            return -1;
        }
        if (data != null) {
            return data[(int) offset] & 0xFF;
        }
        // 연속 읽기에서 디스크 호출을 반복하지 않도록 해당 블록을 채운다.
        if (blockStart < 0 || offset < blockStart || offset - blockStart >= BLOCK_SIZE) {
            long start = offset - offset % BLOCK_SIZE;
            blockStart = -1;
            try {
                file.seek(start);
                file.readFully(block, 0, (int) Math.min(length - start, BLOCK_SIZE));
            } catch (EOFException e) {
                throw new PdfException(PdfException.Kind.INVALID_FORMAT, "PDF file was truncated at byte " + offset);
            }
            blockStart = start;
        }
        return block[(int) (offset - blockStart)] & 0xFF;
    }

    /**
     * Copies a contiguous byte range after validating it and the allocation limit.
     * 읽기 구간과 할당 한도를 확인한 뒤 연속한 바이트를 복사한다.
     * @param offset start byte offset / 첫 바이트 오프셋
     * @param count number of bytes / 바이트 수
     * @return copied bytes / 복사한 바이트
     * @throws IOException if the range is invalid or cannot be read / 잘못된 구간 또는 읽기 실패 시
     */
    synchronized byte[] bytes(long offset, int count) throws IOException {
        checkInterrupted();
        checkRange(offset, count);
        if (count > MAX_RANGE) {
            throw new PdfException(PdfException.Kind.LIMIT_EXCEEDED, "PDF byte range exceeds 32 MiB");
        }
        byte[] result = new byte[count];
        if (data != null) {
            System.arraycopy(data, (int) offset, result, 0, count);
        } else {
            try {
                file.seek(offset);
                file.readFully(result);
            } catch (EOFException e) {
                throw new PdfException(PdfException.Kind.INVALID_FORMAT, "PDF file was truncated at byte " + offset);
            }
        }
        checkInterrupted();
        return result;
    }

    /** Stops a cancellable PDF read without clearing the interrupt status. / 인터럽트 상태를 유지하며 취소 가능한 PDF 읽기를 멈춘다.
     * @throws InterruptedIOException if the current job was interrupted / 현재 작업이 중단되었을 때
     */
    static void checkInterrupted() throws InterruptedIOException {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedIOException("PDF processing interrupted");
        }
    }

    /**
     * Validates the address without computing an overflowing end offset.
     * 덧셈 오버플로 없이 바이트 구간 주소를 검사한다.
     * @param offset start byte offset / 첫 바이트 오프셋
     * @param count byte count / 바이트 수
     * @throws IOException if the source is closed or the range is invalid / 입력이 닫혔거나 구간이 잘못되었을 때
     */
    private void checkRange(long offset, int count) throws IOException {
        if (closed) {
            throw new IOException("PDF input is closed");
        }
        if (offset < 0 || count < 0 || offset > length || count > length - offset) {
            throw new PdfException(PdfException.Kind.INVALID_FORMAT, "PDF byte range is out of bounds at " + offset);
        }
    }

    /** Closes the underlying file and invalidates the source. / 파일을 닫고 이후의 입력 접근을 막는다.
     * @throws IOException on close failure / 파일을 닫는 데 실패했을 때
     */
    public synchronized void close() throws IOException {
        if (!closed) {
            closed = true;
            if (file != null) {
                file.close();
            }
        }
    }
}
