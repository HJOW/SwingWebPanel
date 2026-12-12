package org.duckdns.hjow.swingwebpanel.net;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Collects one HTTP attempt for an active diagnostic observer. / 활성 진단 관찰자가 사용할 HTTP 시도 하나를 모은다. */
final class HttpObservation {
    /** Destination of the attempt summary. / 시도 요약을 받을 대상. */
    private final RequestObserver.TransportExchange observer;
    /** Beginning of the attempt, measured with the monotonic clock. / 단조 시계에서 측정한 시도 시작 시각. */
    private final long start = System.nanoTime();
    /** Address before processing redirection. / 리디렉션 처리 전의 주소. */
    private final String url;
    /** Method before processing redirection. / 리디렉션 처리 전의 메서드. */
    private final String method;
    /** Headers supplied by the application to the connection. / 앱이 연결에 제공한 헤더. */
    private final Map<String, String> request = new LinkedHashMap<String, String>();
    /** Received headers, present only when a response begins. / 수신 헤더. 응답이 시작됐을 때에만 있다. */
    private Map<String, List<String>> response = Collections.emptyMap();
    /** Status while it is known. / 확인한 상태. */
    private int status;
    /** Encoded body bytes read, or minus one. / 읽은 인코딩 본문 바이트. 알 수 없으면 -1. */
    private long transferred = -1;
    /** Decoded body bytes read, or minus one. / 읽은 디코딩 본문 바이트. 알 수 없으면 -1. */
    private long decoded = -1;

    /** Starts an attempt at the target address. / 대상 주소에서 시도를 시작한다.
     * @param observer observing logical request / 관찰 중인 논리 요청
     * @param url address of this HTTP attempt / 이 HTTP 시도의 주소
     * @param method method for this attempt / 이 시도의 메서드 */
    HttpObservation(RequestObserver.TransportExchange observer, String url, String method) {
        this.observer = observer;
        this.url = url;
        this.method = method;
    }

    /** Sets the header normally and copies the configured field for the active observer. / 일반적인 헤더를 설정하고 관찰자가 있으면 설정 필드를 복사한다.
     * @param capture optional attempt being observed / 선택적 관찰 중인 시도
     * @param connection configured connection / 설정 중인 연결
     * @param name header name / 헤더 이름
     * @param value header field value / 헤더 필드 값 */
    static void setHeader(HttpObservation capture, HttpURLConnection connection, String name, String value) {
        connection.setRequestProperty(name, value);
        if (capture != null) {
            capture.request.put(name, value);
        }
    }

    /** Records the received response without taking ownership of its body. / 본문 소유권 없이 수신 응답을 기록한다.
     * @param status status code / 상태 코드
     * @param headers received header fields / 수신 헤더 필드 */
    void received(int status, Map<String, List<String>> headers) {
        this.status = status;
        response = headers;
    }

    /** Reports an interim HTTP response while the same attempt remains open. / 같은 시도를 열어 둔 채 HTTP 정보 응답을 보고한다.
     * @param head interim response containing the headers / 헤더가 들어 있는 정보 응답 */
    void informational(ResourceResponse head) {
        Map<String, List<String>> fields = new LinkedHashMap<String, List<String>>();
        // 103 헤더를 후속 최종 응답의 헤더와 분리해 전달한다.
        for (String name : head.getHeaderNames()) {
            fields.put(name, head.getHeaders(name));
        }
        report(head.getStatus(), 0, 0, fields);
    }

    /** Records the body counts while they are known. / 확인한 본문 크기를 기록한다.
     * @param raw encoded body bytes or -1 / 인코딩 본문 바이트. 알 수 없으면 -1
     * @param decoded decoded body bytes or -1 / 디코딩 본문 바이트. 알 수 없으면 -1 */
    void counted(long raw, long decoded) {
        transferred = raw;
        this.decoded = decoded;
    }

    /** Observes a fragment from the streaming delivery path. / 스트림 전달 경로의 조각을 관찰한다.
     * @param head response metadata / 응답 메타데이터
     * @param buffer reusable transport buffer / 재사용하는 전송 버퍼
     * @param length valid bytes from the start of the buffer / 버퍼 처음부터의 유효 바이트 수 */
    void body(ResourceResponse head, byte[] buffer, int length) {
        delivered(observer, head, buffer, length);
    }

    /** Reports observed streamed bytes from either a connection or a cache hit. / 연결 또는 캐시 적중에서 관찰한 스트림 바이트를 보고한다.
     * @param track optional diagnostic observer / 선택적 진단 관찰자
     * @param head response metadata / 응답 메타데이터
     * @param buffer borrowed body buffer / 빌린 본문 버퍼
     * @param length valid bytes from the start of the buffer / 버퍼 처음부터의 유효 바이트 수 */
    static void delivered(RequestObserver.Exchange track, ResourceResponse head, byte[] buffer, int length) {
        if (track instanceof RequestObserver.BodyExchange) {
            try {
                ((RequestObserver.BodyExchange) track).receivedBody(head, buffer, length);
            } catch (RuntimeException ignored) {
                // 관찰 코드에 오류가 있어도 저장이나 재생을 계속한다.
            }
        }
    }

    /** Reports the result without affecting the transport. / 전송에 영향을 주지 않고 결과를 보고한다. */
    void complete() {
        report(status, transferred, decoded, response);
    }

    /** Reports one response without applying any transport policy. / 전송 정책을 적용하지 않고 응답 하나를 보고한다.
     * @param code interim or final status / 정보 또는 최종 상태
     * @param encoded encoded payload count / 인코딩 본문 크기
     * @param decoded decoded payload count / 디코딩 본문 크기
     * @param headers available response headers / 제공된 응답 헤더 */
    private void report(int code, long encoded, long decoded, Map<String, List<String>> headers) {
        try {
            observer.transferred(url, method, code, System.nanoTime() - start, encoded, decoded, request, headers);
        } catch (RuntimeException ignored) {
            // 관찰 실패 때문에 완료된 HTTP 결과를 폐기하지 않는다.
        }
    }

    /** Measures payload before decompression without changing flow control. / 흐름 제어에 영향을 주지 않고 압축 해제 전 본문을 측정한다. */
    static final class Meter extends FilterInputStream {
        /** Actual encoded body bytes read or skipped. / 읽거나 건너뛴 실제 인코딩 본문 바이트. */
        private long count;

        /** Wraps the payload of an HTTP connection. / HTTP 연결의 본문을 감싼다.
         * @param input transfer stream with framing removed / 프레이밍을 제거한 전송 스트림 */
        Meter(InputStream input) {
            super(input);
        }

        /** Reads a single byte. / 한 바이트를 읽는다.
         * @return byte or -1 at EOF / 바이트. EOF이면 -1
         * @throws IOException if the transport fails / 전송이 실패하면 */
        public int read() throws IOException {
            int value = in.read();
            if (value != -1) {
                count++;
            }
            return value;
        }

        /** Reads bytes into an array. / 배열에 바이트를 읽는다.
         * @param bytes destination buffer / 대상 버퍼
         * @param offset write offset / 쓰기 위치
         * @param length maximum requested bytes / 읽을 최대 바이트 수
         * @return number read or -1 at EOF / 읽은 수. EOF이면 -1
         * @throws IOException if the transport fails / 전송이 실패하면 */
        public int read(byte[] bytes, int offset, int length) throws IOException {
            int size = in.read(bytes, offset, length);
            if (size > 0) {
                count += size;
            }
            return size;
        }

        /** Skips bytes and counts those consumed. / 바이트를 건너뛰고 소비한 크기를 센다.
         * @param length requested byte count / 요청한 바이트 수
         * @return actual skipped bytes / 실제 건너뛴 바이트
         * @throws IOException if the transport fails / 전송이 실패하면 */
        public long skip(long length) throws IOException {
            long skipped = in.skip(length);
            count += skipped;
            return skipped;
        }

        /** Returns bytes consumed from transport. / 전송에서 소비한 바이트 수를 반환한다.
         * @return measured payload bytes / 측정한 본문 바이트 수 */
        long count() {
            return count;
        }
    }
}
