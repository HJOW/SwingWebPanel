package org.duckdns.hjow.swingwebpanel.net;

import java.io.IOException;
import java.io.OutputStream;

/** Sends pre-encoded multipart headers and text with repeatable file bodies. / 인코딩한 multipart 헤더·텍스트와 다시 읽을 수 있는 파일 본문을 전송한다. */
public final class MultipartRequestBody extends RequestBody {

    /** End of each part's content. / 각 부분의 내용 끝. */
    private static final byte[] CRLF = { '\r', '\n' };

    /** Encoded prefix plus an optional streamed value. / 인코딩한 부분 시작과 선택적 스트리밍 값. */
    public static final class Part {
        /** Encoded boundary, headers and any text value. / 인코딩한 경계·헤더·텍스트 값. */
        private final byte[] prefix;

        /** Optional binary payload. / 선택적 이진 데이터. */
        private final RequestBody payload;

        /** Creates an immutable multipart part. / 불변 multipart 부분을 만든다.
         * @param prefix encoded prefix / 인코딩한 부분 시작
         * @param payload optional payload or null / 선택적 데이터 또는 null */
        public Part(byte[] prefix, RequestBody payload) {
            this.prefix = prefix.clone();
            this.payload = payload;
        }
    }

    /** Parts in submission order. / 제출 순서의 부분. */
    private final Part[] parts;

    /** Encoded closing boundary. / 인코딩한 닫는 경계. */
    private final byte[] end;

    /** Sum of all frames and payloads. / 구분부와 데이터의 합계 크기. */
    private final long length;

    /** Captures immutable parts and calculates the length without opening files. / 불변 부분을 보관하고 파일을 열지 않고 길이를 계산한다.
     * @param parts the encoded parts / 인코딩한 부분
     * @param end the encoded closing boundary / 인코딩한 닫는 경계 */
    public MultipartRequestBody(Part[] parts, byte[] end) {
        this.parts = parts.clone();
        this.end = end.clone();
        long total = end.length;
        // 헤더와 구분부도 길이에 포함하고 long 오버플로를 막는다.
        for (Part part : this.parts) {
            long value = part.payload == null ? 0 : part.payload.getLength();
            long framing = (long) part.prefix.length + CRLF.length;
            if (value < 0 || total > Long.MAX_VALUE - framing || value > Long.MAX_VALUE - total - framing) {
                throw new IllegalArgumentException("Multipart request is too large");
            }
            total += value + framing;
        }
        length = total;
    }

    /** Returns the exact encoded length. / 인코딩한 정확한 길이를 반환한다.
     * @return total bytes / 전체 바이트 수 */
    public long getLength() {
        return length;
    }

    /** Copies a requested slice across part boundaries without replaying the whole body. / 본문 전체를 재전송하지 않고 부분 경계를 걸친 범위를 복사한다.
     * @param offset source offset / 원본 위치
     * @param target target byte array / 대상 바이트 배열
     * @param start first destination position / 대상 시작 위치
     * @param count exact byte count to copy / 복사할 정확한 바이트 수
     * @throws IOException if reading a payload fails / 데이터를 읽을 수 없으면 발생 */
    public void read(long offset, byte[] target, int start, int count) throws IOException {
        checkRange(offset, target, start, count);
        Range range = new Range(offset, target, start, count);
        // 건너뛸 부분의 헤더와 파일 길이는 데이터 읽기 없이 처리한다.
        for (Part part : parts) {
            range.copy(part.prefix);
            if (part.payload != null) {
                range.copy(part.payload);
            }
            range.copy(CRLF);
            if (range.left == 0) {
                return;
            }
        }
        range.copy(end);
    }

    /** Cursor for a read spanning several multipart sections. / 여러 multipart 구간을 읽는 커서. */
    private static final class Range {
        /** Bytes to skip in the remaining sections. / 남은 구간에서 건너뛸 바이트 수. */
        long skip;
        /** Target buffer provided by the caller. / 호출자가 제공한 대상 버퍼. */
        final byte[] target;
        /** Next destination position. / 다음 대상 위치. */
        int position;
        /** Bytes still requested. / 남은 요청 바이트 수. */
        int left;

        /** Creates a read cursor. / 읽기 커서를 만든다.
         * @param skip initial skip length / 처음에 건너뛸 길이
         * @param target destination buffer / 대상 버퍼
         * @param position initial buffer position / 버퍼의 첫 위치
         * @param left requested byte count / 요청 바이트 수 */
        Range(long skip, byte[] target, int position, int left) {
            this.skip = skip;
            this.target = target;
            this.position = position;
            this.left = left;
        }

        /** Copies bytes from a prefix or delimiter. / 부분 시작이나 구분부의 바이트를 복사한다.
         * @param bytes the section / 복사할 구간 */
        void copy(byte[] bytes) {
            int count = count(bytes.length);
            if (count > 0) {
                System.arraycopy(bytes, (int) skip, target, position, count);
            }
            advance(bytes.length, count);
        }

        /** Copies a range from a binary payload. / 이진 데이터의 범위를 복사한다.
         * @param payload the request body / 요청 본문
         * @throws IOException if the source cannot be read / 원본을 읽을 수 없으면 발생 */
        void copy(RequestBody payload) throws IOException {
            long size = payload.getLength();
            int count = count(size);
            if (count > 0) {
                payload.read(skip, target, position, count);
            }
            advance(size, count);
        }

        /** Returns the portion requested from this section. / 이 구간에서 요청한 부분의 크기를 반환한다.
         * @param size section length / 구간 길이
         * @return byte count / 바이트 수 */
        private int count(long size) {
            return skip >= size ? 0 : (int) Math.min(size - skip, left);
        }

        /** Moves to the next section, preserving unused skip and read lengths. / 남은 건너뛰기와 읽기 길이를 유지하며 다음 구간으로 이동한다.
         * @param size section length / 구간 길이
         * @param count bytes copied / 복사한 바이트 수 */
        private void advance(long size, int count) {
            skip = Math.max(0, skip - size);
            position += count;
            left -= count;
        }
    }

    /** Writes each part in order to the caller's open stream. / 호출자가 연 스트림에 각 부분을 순서대로 쓴다.
     * @param output the destination / 출력 스트림
     * @throws IOException if a part or destination fails / 부분의 읽기나 출력에 실패하면 발생 */
    public void writeTo(OutputStream output) throws IOException {
        // 큰 파일 데이터는 전체를 읽지 않고 부분 헤더 뒤에 전송한다.
        for (Part part : parts) {
            output.write(part.prefix);
            if (part.payload != null) {
                part.payload.writeTo(output);
            }
            output.write(CRLF);
        }
        output.write(end);
    }
}
