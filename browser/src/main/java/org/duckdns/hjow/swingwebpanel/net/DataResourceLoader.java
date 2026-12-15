package org.duckdns.hjow.swingwebpanel.net;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.regex.Pattern;

/** Supplies local data URL responses using the Fetch data URL processor. / Fetch 데이터 URL 처리기로 로컬 응답을 만든다. */
final class DataResourceLoader {

    /** MIME for omitted or invalid types. / 타입이 없거나 올바르지 않을 때 쓰는 MIME. */
    private static final String DEFAULT_TYPE = "text/plain;charset=US-ASCII";

    /** MIME type and subtype token pattern. / MIME 타입과 하위 타입의 토큰 패턴. */
    private static final Pattern MIME = Pattern.compile("[a-z0-9!#$%&'*+.^_`|~-]+/[a-z0-9!#$%&'*+.^_`|~-]+");

    /** Maximum serialized header length, independent of the body size. / 본문과 별개의 최대 직렬화 헤더 길이. */
    private static final int MAX_HEADER = 8192;

    /** UTF-8 for literal non-ASCII URL code points. / URL에 직접 들어간 비 ASCII 코드 포인트를 부호화할 UTF-8. */
    private static final Charset UTF8 = Charset.forName("UTF-8");

    /** Alphabet of the forgiving base64 decoder. / 허용형 base64 디코더의 알파벳. */
    private static final String BASE64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";

    /** Buffered data URL size limit. / 버퍼에 읽는 데이터 URL의 크기 제한. */
    private final FetchLimits limits;

    /** Creates a loader sharing the fetch size limit. / 가져오기 크기 제한을 함께 쓰는 로더를 만든다.
     * @param limits fetch limits / 가져오기 한도 */
    DataResourceLoader(FetchLimits limits) {
        this.limits = limits;
    }

    /** Reads and reports a local GET response. / 로컬 GET 응답을 읽어서 전달한다.
     * @param request request for the data URL / 데이터 URL 요청
     * @param handler optional streamed response handler / 선택 스트리밍 응답 처리기
     * @return response or failure / 응답 또는 실패 */
    ResourceResponse load(ResourceRequest request, ResponseHandler handler) {
        String url = request.getUrl().trim();
        CancelToken cancel = request.getCancelToken();
        if (cancel.isCancelled()) {
            return ResourceResponse.failure(url, FailureKind.CANCELLED, "request cancelled");
        }
        if (!"GET".equals(request.getMethod())) {
            return ResourceResponse.failure(url, FailureKind.BLOCKED_SCHEME, "data URLs require GET");
        }
        int fragment = url.indexOf('#');
        int end = fragment < 0 ? url.length() : fragment;
        int comma = url.indexOf(',', 5);
        if (comma < 0 || comma >= end) {
            return ResourceResponse.failure(url, FailureKind.INVALID_URL, "data URL has no comma");
        }
        if (comma - 5 > MAX_HEADER) {
            return ResourceResponse.failure(url, FailureKind.TOO_LARGE, "data URL media type exceeds the length limit");
        }
        String media = url.substring(5, comma).replace("%20", " ").trim();
        int semi = media.lastIndexOf(';');
        boolean base64 = semi >= 0 && "base64".equalsIgnoreCase(media.substring(semi + 1).trim());
        if (base64) {
            media = media.substring(0, semi).trim();
        }
        media = UrlUtil.percentDecode(media);
        if (media.startsWith(";")) {
            media = "text/plain" + media;
        }
        ContentType type = ContentType.parse(media);
        // 디코딩된 MIME에 제어 문자를 넣거나 잘못된 타입을 쓰면 기본 타입을 적용한다.
        if (!MIME.matcher(type.getMime()).matches() || media.indexOf('\r') >= 0 || media.indexOf('\n') >= 0 || media.indexOf(0) >= 0) {
            media = DEFAULT_TYPE;
            type = ContentType.parse(media);
        }
        try {
            byte[] body = decode(url, comma + 1, end, base64, limits.getMaxMemoryBytes(), cancel);
            ResourceResponse response = new ResourceResponse(url);
            response.setFinalUrl(UrlUtil.normalize(url));
            response.setStatus(200, "OK");
            response.setDeclaredLength(body.length);
            response.setContentType(type.getMime(), type.getCharset());
            response.addHeader("Content-Type", media);
            response.addHeader("Content-Length", Integer.toString(body.length));
            cancel.throwIfCancelled();
            OutputStream sink = handler == null ? null : handler.onResponse(response);
            // 전송 목적지가 있으면 그곳으로 보내고, 아니면 버퍼 응답에 담는다.
            if (sink == null) {
                response.setBody(body);
            } else {
                try {
                    sink.write(body);
                    sink.flush();
                    response.setStreamed(body.length);
                } finally {
                    sink.close();
                }
            }
            cancel.throwIfCancelled();
            ProgressListener progress = request.getProgressListener();
            if (progress != null) {
                progress.onProgress(body.length, body.length);
            }
            return response;
        } catch (DecodeFailure invalid) {
            return ResourceResponse.failure(url, invalid.kind, invalid.getMessage());
        } catch (IOException failed) {
            return ResourceResponse.failure(url, cancel.isCancelled() ? FailureKind.CANCELLED : FailureKind.IO, failed.getMessage());
        }
    }

    /** Decodes percent bytes directly into a bounded body or the base64 decoder. / 퍼센트 바이트를 크기 제한이 있는 본문 또는 base64 디코더에 바로 전달한다.
     * @param url URL input / URL 입력
     * @param start first body character / 본문의 첫 문자
     * @param end exclusive body end / 본문 범위의 끝
     * @param base64 whether base64 was selected / base64 여부
     * @param maximum maximum decoded length / 최대 복호 길이
     * @param cancel request cancellation token / 요청 취소 토큰
     * @return decoded body / 복호된 본문
     * @throws IOException on malformed data, size limit or cancellation / 형식 오류, 크기 초과 또는 취소 시 발생 */
    private static byte[] decode(String url, int start, int end, boolean base64, long maximum, CancelToken cancel) throws IOException {
        Body body = new Body(base64, maximum);
        // 퍼센트 이스케이프는 바이트 하나이며, 잘못된 이스케이프와 '+'는 그대로 읽는다.
        for (int i = start, nextCheck = start; i < end;) {
            if (i >= nextCheck) {
                cancel.throwIfCancelled();
                nextCheck = i + Math.min(1024, end - i);
            }
            char c = url.charAt(i++);
            if (c == '%' && i + 1 < end) {
                int high = hex(url.charAt(i));
                int low = hex(url.charAt(i + 1));
                if (high >= 0 && low >= 0) {
                    body.put(high * 16 + low);
                    i += 2;
                    continue;
                }
            }
            if (c == '\r' || c == '\n' || c == '\t') {
                continue;
            }
            if (c < 128) {
                body.put(c);
            } else {
                int code = url.codePointAt(i - 1);
                i += Character.charCount(code) - 1;
                // 이스케이프하지 않은 유니코드 문자는 UTF-8 바이트로 변환한다.
                for (byte b : new String(Character.toChars(code)).getBytes(UTF8)) {
                    body.put(b & 255);
                }
            }
        }
        return body.finish();
    }

    /** Maps an ASCII hexadecimal digit to its numeric value. / ASCII 16진 숫자를 값으로 바꾼다.
     * @param c input character / 입력 문자
     * @return digit or -1 / 숫자 또는 -1 */
    private static int hex(char c) {
        if (c >= '0' && c <= '9') {
            return c - '0';
        }
        char lower = (char) (c | 32);
        return lower >= 'a' && lower <= 'f' ? lower - 'a' + 10 : -1;
    }

    /** Carries a classified malformed-body or size-limit failure. / 잘못된 본문 또는 크기 초과 실패의 종류를 보관한다. */
    private static final class DecodeFailure extends IOException {
        /** Serialization version. / 직렬화 버전. */
        private static final long serialVersionUID = 1L;
        /** Failure reason. / 실패 종류. */
        private final FailureKind kind;

        /** Sets the failure classification and diagnostic. / 실패의 분류와 진단 문구를 지정한다.
         * @param kind failure kind / 실패 종류
         * @param message diagnosis / 진단 문구 */
        DecodeFailure(FailureKind kind, String message) {
            super(message);
            this.kind = kind;
        }
    }

    /** Buffered output with an optional forgiving base64 stage. / 선택적 허용형 base64 단계를 가진 버퍼 출력. */
    private static final class Body {
        /** Output bytes. / 출력 바이트. */
        private final ByteArrayOutputStream out = new ByteArrayOutputStream();
        /** Whether the percent-decoded bytes are base64 input. / 퍼센트 복호 바이트가 base64 입력인지 여부. */
        private final boolean base64;
        /** Maximum number of output bytes. / 최대 출력 바이트 수. */
        private final long maximum;
        /** Unemitted bits in the low end. / 아직 출력하지 않은 하위 비트. */
        private int bits;
        /** Number of pending bits. / 남아 있는 비트의 수. */
        private int pending;
        /** Number of accepted base64 characters excluding padding. / 패딩을 제외한 base64 문자 수. */
        private int count;
        /** Number of padding symbols. / 패딩 기호 수. */
        private int padding;

        /** Initializes the bounded output and optional decoding. / 크기가 제한된 출력과 선택 복호를 초기화한다.
         * @param base64 whether to decode base64 / base64 복호 여부
         * @param maximum maximum output bytes / 최대 출력 바이트 수 */
        Body(boolean base64, long maximum) {
            this.base64 = base64;
            this.maximum = maximum;
        }

        /** Processes one percent-decoded byte. / 퍼센트 복호한 바이트 하나를 처리한다.
         * @param value byte value / 바이트 값
         * @throws DecodeFailure on invalid base64 or excess output / base64 오류나 출력 초과 시 발생 */
        void put(int value) throws DecodeFailure {
            if (!base64) {
                write(value);
                return;
            }
            // 허용형 base64는 ASCII 공백을 무시하며 패딩 뒤에 새 알파벳 기호를 받지 않는다.
            if (value == ' ' || value == '\t' || value == '\f' || value == '\r' || value == '\n') {
                return;
            }
            if (value == '=') {
                if (++padding > 2) {
                    throw invalidBase64();
                }
                return;
            }
            int code = BASE64.indexOf(value);
            if (code < 0 || padding != 0) {
                throw invalidBase64();
            }
            count++;
            bits = (bits << 6) | code;
            pending += 6;
            if (pending >= 8) {
                pending -= 8;
                write(bits >>> pending);
            }
        }

        /** Enforces the shared body-size limit. / 공통 본문 크기 한도를 적용한다.
         * @param value output byte / 출력 바이트
         * @throws DecodeFailure when the limit is exceeded / 한도 초과 시 발생 */
        private void write(int value) throws DecodeFailure {
            if (out.size() >= maximum) {
                throw new DecodeFailure(FailureKind.TOO_LARGE, "data URL body exceeds the memory limit");
            }
            out.write(value);
        }

        /** Finishes the body after validating base64 alignment. / base64 정렬을 확인하고 본문을 완성한다.
         * @return decoded bytes / 복호된 바이트
         * @throws DecodeFailure for invalid alignment / 잘못된 정렬이면 발생 */
        byte[] finish() throws DecodeFailure {
            if (base64 && (count % 4 == 1 || (padding != 0 && (count + padding) % 4 != 0))) {
                throw invalidBase64();
            }
            return out.toByteArray();
        }

        /** Creates the base64 error response classification. / base64 오류의 응답 분류를 만든다.
         * @return malformed URL failure / 잘못된 URL 실패 */
        private static DecodeFailure invalidBase64() {
            return new DecodeFailure(FailureKind.INVALID_URL, "invalid data URL base64");
        }
    }
}
