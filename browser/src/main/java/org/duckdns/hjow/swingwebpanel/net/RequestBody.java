package org.duckdns.hjow.swingwebpanel.net;

import java.io.ByteArrayOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/** A repeatable HTTP request body with a known length. / 길이를 미리 아는 반복 전송 가능한 HTTP 요청 본문. */
public abstract class RequestBody {
    /** Creates a body with a stable representation. / 안정된 표현을 가진 본문을 만든다. */
    protected RequestBody() {
    }

    /** Returns the length without reading the payload. / 페이로드를 읽지 않고 바이트 길이를 반환한다.
     * @return byte length / 바이트 길이 */
    public abstract long getLength();

    /** Writes the same bytes on every invocation without closing the output. / 출력을 닫지 않고 호출마다 같은 바이트를 쓴다.
     * @param output caller-owned output / 호출자가 소유한 출력
     * @throws IOException when writing fails / 쓰기에 실패하면 발생 */
    public abstract void writeTo(OutputStream output) throws IOException;

    /** Copies a range for a caller that reads the body incrementally. / 본문을 조금씩 읽는 호출자에 범위의 바이트를 복사한다.
     * @param offset source byte offset / 원본 바이트 위치
     * @param target caller-owned byte buffer / 호출자가 소유한 바이트 버퍼
     * @param start first destination position / 버퍼의 시작 위치
     * @param count byte count to copy / 복사할 바이트 수
     * @throws IOException when reading fails / 읽기에 실패하면 발생 */
    public void read(long offset, byte[] target, int start, int count) throws IOException {
        checkRange(offset, target, start, count);
        if (count != 0) {
            System.arraycopy(toByteArray(), (int) offset, target, start, count);
        }
    }

    /** Checks the range without using overflowing addition. / 오버플로가 날 수 있는 덧셈 없이 범위를 검사한다.
     * @param offset source byte offset / 원본 바이트 위치
     * @param target target array / 대상 배열
     * @param start first destination position / 버퍼의 시작 위치
     * @param count byte count to copy / 복사할 바이트 수 */
    protected final void checkRange(long offset, byte[] target, int start, int count) {
        if (offset < 0 || start < 0 || count < 0 || offset > getLength() - count || start > target.length - count) {
            throw new IndexOutOfBoundsException("Request body range out of bounds");
        }
    }

    /** Transfers a body with a cancellation point at each write. / 각 쓰기에서 취소를 확인하며 본문을 전송한다.
     * @param output connection output / 연결의 출력
     * @param token request cancellation token / 요청 취소 토큰
     * @throws IOException on cancellation or an I/O failure / 취소 또는 입출력 실패 시 발생 */
    final void transfer(OutputStream output, final CancelToken token) throws IOException {
        token.throwIfCancelled();
        writeTo(new FilterOutputStream(output) {
            /** Sends a single byte after checking cancellation. / 취소를 확인한 뒤 바이트 하나를 보낸다.
             * @param value byte to send / 보낼 바이트
             * @throws IOException on cancellation or failure / 취소나 실패 시 발생 */
            public void write(int value) throws IOException {
                token.throwIfCancelled();
                out.write(value);
            }

            /** Sends a buffered block without checking each individual byte. / 바이트별 검사 없이 버퍼 블록을 보낸다.
             * @param bytes buffer / 버퍼
             * @param offset first byte / 처음 바이트 위치
             * @param length byte count / 바이트 수
             * @throws IOException on cancellation or failure / 취소나 실패 시 발생 */
            public void write(byte[] bytes, int offset, int length) throws IOException {
                token.throwIfCancelled();
                out.write(bytes, offset, length);
            }
        });
    }

    /** Materializes the body when a caller explicitly needs a byte array. / 호출자가 배열을 직접 요청하면 본문을 배열로 만든다.
     * @return the body bytes / 본문 바이트
     * @throws IOException if the body cannot be read or represented as an array / 본문을 읽거나 배열에 담을 수 없으면 발생 */
    public final byte[] toByteArray() throws IOException {
        long length = getLength();
        if (length > Integer.MAX_VALUE) {
            throw new IOException("The request body is too large for a byte array");
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream((int) length);
        writeTo(out);
        return out.toByteArray();
    }
}
