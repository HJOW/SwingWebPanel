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
