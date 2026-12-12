package org.duckdns.hjow.swingwebpanel.devtools;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.net.FailureKind;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.RequestDocument;
import org.duckdns.hjow.swingwebpanel.net.RequestHeaders;
import org.duckdns.hjow.swingwebpanel.net.RequestObserver;
import org.duckdns.hjow.swingwebpanel.net.RequestPurpose;
import org.duckdns.hjow.swingwebpanel.net.ResourceRequest;
import org.duckdns.hjow.swingwebpanel.net.ResourceResponse;

/** Records a bounded set of resource requests for one open developer window. / 열린 개발자 창 하나의 리소스 요청을 한도 안에서 기록한다. */
public final class NetworkLog implements RequestObserver {
    /** Maximum number of pending or completed requests. / 대기 또는 완료 요청의 최대 수. */
    private static final int MAX_RECORDS = 500;
    /** Character budget per request or response header list. / 요청·응답 헤더 목록 단위의 문자 한도. */
    private static final int MAX_HEADERS = 16384;
    /** Maximum copied header value length. / 복사할 헤더 값의 최대 길이. */
    private static final int MAX_HEADER_VALUE = 2048;
    /** Maximum copied URL or diagnostic text length. / 복사할 주소 또는 진단 문구의 최대 길이. */
    private static final int MAX_TEXT = 8192;
    /** Maximum number of network attempts preserved for one request. / 요청 하나에 보존할 네트워크 시도 최대 개수. */
    private static final int MAX_ATTEMPTS = 16;
    /** Character budget per header list of an individual attempt. / 개별 시도의 헤더 목록마다 적용할 문자 한도. */
    private static final int MAX_ATTEMPT_HEADERS = 4096;
    /** Maximum bytes retained for one Network preview. / Network 미리보기 하나의 최대 보관 바이트. */
    private static final int MAX_PREVIEW_BYTES = 64 * 1024;
    /** Overall byte budget for Network previews. / Network 미리보기 전체 바이트 한도. */
    private static final int MAX_PREVIEWS_BYTES = 8 * 1024 * 1024;

    /** A request and the optional result known at snapshot time. / 요청과 스냅샷 시점에 확인된 선택적 결과. */
    public static final class Record {
        /** Increasing identifier within this log. / 이 기록 안에서 증가하는 식별자. */
        public final long id;
        /** Wall-clock start timestamp in milliseconds since the epoch. / 에포크 이후 밀리초 기준의 시작 시각. */
        public final long startedMillis;
        /** Monotonic start used to measure duration. / 소요 시간을 재기 위한 단조 시작 시각. */
        private final long startedNanos;
        /** HTTP method or equivalent for a local resource. / HTTP 메서드 또는 로컬 리소스에 대응하는 메서드. */
        public final String method;
        /** Original resource address. / 리소스의 최초 주소. */
        public final String url;
        /** Request class and policy purpose. / 요청 유형과 정책 목적. */
        public final RequestPurpose purpose;
        /** Initiating API, falling back to the request purpose. / 시작한 API. 없으면 요청 목적. */
        public final String type;
        /** Initiating origin, if known. / 시작 오리진. 알 수 없으면 빈 문자열. */
        public final String origin;
        /** Referring document or resource, if supplied. / 제공된 참조 문서나 리소스의 주소. */
        public final String referrer;
        /** Associated browsing context, with a safe document address. / 표시 가능한 문서 주소가 함께 있는 브라우징 문맥. */
        public final RequestDocument document;
        /** Recorded author headers plus the User-Agent. / 기록한 작성자 헤더와 User-Agent. */
        public final Map<String, String> headers;
        /** Completed result or null while pending. / 완료 결과. 대기 중에는 null. */
        public final Result result;

        /** Records request metadata without retaining the resource request. / 리소스 요청 객체를 보존하지 않고 메타데이터를 기록한다.
         * @param id increasing request identifier / 증가하는 요청 식별자
         * @param request request supplying metadata / 메타데이터를 제공할 요청 */
        private Record(long id, ResourceRequest request) {
            this.id = id;
            startedMillis = System.currentTimeMillis();
            startedNanos = System.nanoTime();
            method = clip(request.getMethod(), MAX_TEXT);
            url = displayAddress(request.getUrl());
            purpose = request.getPurpose();
            String source = request.getRequestSource();
            type = source == null ? purpose.name() : clip(source, MAX_HEADER_VALUE);
            Origin initiator = request.getInitiator();
            origin = initiator == null ? "" : clip(initiator.serialize(), MAX_TEXT);
            referrer = displayAddress(request.getReferrer());
            RequestDocument context = request.getRequestDocument();
            document = context == null ? null
                    : new RequestDocument(context.navigation, context.frame, context.frameNavigation, displayAddress(context.url));
            headers = requestHeaders(request);
            result = null;
        }

        /** Produces a completed version of the immutable row. / 불변 행의 완료 버전을 만든다.
         * @param request original record / 원래 기록
         * @param outcome completed result / 완료 결과 */
        private Record(Record request, Result outcome) {
            id = request.id;
            startedMillis = request.startedMillis;
            startedNanos = request.startedNanos;
            method = request.method;
            url = request.url;
            purpose = request.purpose;
            type = request.type;
            origin = request.origin;
            referrer = request.referrer;
            document = request.document;
            headers = request.headers;
            result = outcome;
        }
    }

    /** Application-visible information for one HTTP exchange. / 앱에서 확인할 수 있는 HTTP 교환 하나의 정보. */
    public static final class Attempt {
        /** Address for this transport attempt. / 이 전송 시도의 주소. */
        public final String url;
        /** HTTP method for this attempt. / 이 시도의 HTTP 메서드. */
        public final String method;
        /** HTTP status, or zero when unavailable. / HTTP 상태. 알 수 없으면 0. */
        public final int status;
        /** Time for this attempt in nanoseconds. / 이 시도에 걸린 나노초. */
        public final long durationNanos;
        /** Encoded payload length, or -1 if unavailable. / 인코딩 본문 길이. 알 수 없으면 -1. */
        public final long transferred;
        /** Decoded payload length, or -1 if unavailable. / 디코딩 본문 길이. 알 수 없으면 -1. */
        public final long decoded;
        /** Captured request fields after header masking. / 민감한 값을 마스킹한 요청 필드. */
        public final Map<String, String> requestHeaders;
        /** Captured response fields after header masking. / 민감한 값을 마스킹한 응답 필드. */
        public final Map<String, String> responseHeaders;

        /** Saves the bounded information for a single transport attempt. / 전송 시도 하나의 정보를 한도 내에서 저장한다.
         * @param url address for this attempt / 이 시도의 주소
         * @param method effective HTTP method / 실제 HTTP 메서드
         * @param status received status or zero / 수신 상태 또는 0
         * @param duration attempt length in nanoseconds / 시도 소요 시간(나노초)
         * @param raw received encoded bytes / 수신한 인코딩 바이트
         * @param decoded received decoded bytes / 수신한 디코딩 바이트
         * @param outgoing configured headers / 설정된 헤더
         * @param incoming response headers / 응답 헤더 */
        private Attempt(String url, String method, int status, long duration, long raw, long decoded,
                Map<String, String> outgoing, Map<String, List<String>> incoming) {
            this.url = displayAddress(url);
            this.method = clip(method, MAX_TEXT);
            this.status = status;
            durationNanos = duration;
            transferred = raw;
            this.decoded = decoded;
            requestHeaders = singleHeaders(outgoing, new Headers(MAX_ATTEMPT_HEADERS));
            Headers copy = new Headers(MAX_ATTEMPT_HEADERS);
            // 하나의 구간에서도 헤더 이름과 값의 총 길이를 제한한다.
            for (Map.Entry<String, List<String>> field : incoming.entrySet()) {
                if (!copy.appendAll(field.getKey(), field.getValue())) {
                    break;
                }
            }
            responseHeaders = Collections.unmodifiableMap(copy.values);
        }
    }

    /** Terminal request facts with headers and redirect addresses safe to display. / 표시 가능한 헤더와 리디렉션 주소를 포함한 요청 결과. */
    public static final class Result {
        /** HTTP status, or zero when unavailable. / HTTP 상태. 알 수 없으면 0. */
        public final int status;
        /** Final address after redirects, or the requested address. / 리디렉션 뒤 최종 주소. 없으면 요청 주소. */
        public final String url;
        /** MIME type without parameters. / 매개변수가 없는 MIME 유형. */
        public final String mime;
        /** Time spent fetching in nanoseconds. / 가져오기에 걸린 나노초. */
        public final long durationNanos;
        /** Declared transfer length if present, or minus one. / 선언된 전송 길이. 없으면 -1. */
        public final long declaredLength;
        /** Decoded response bytes received, or minus one if unavailable. / 받은 디코딩 응답 바이트 수. 알 수 없으면 -1. */
        public final long decodedLength;
        /** Whether the response body came from cache. / 캐시에서 본문을 받았는지 여부. */
        public final boolean cached;
        /** Whether the server revalidated the entry with status 304. / 서버가 304로 저장 항목을 재검증했는지 여부. */
        public final boolean revalidated;
        /** HTTP attempts in transport order, including redirects. / 리디렉션을 포함해 전송 순서로 기록한 HTTP 시도. */
        public final List<Attempt> attempts;
        /** Redirect addresses preceding the final response. / 최종 응답 이전의 리디렉션 주소. */
        public final List<String> redirects;
        /** Sanitized response headers. / 값을 정리한 응답 헤더. */
        public final Map<String, String> headers;
        /** Transport or policy failure kind. / 전송 또는 정책의 실패 종류. */
        public final FailureKind failure;
        /** Failure detail when supplied by transport. / 전송 계층이 제공한 실패 설명. */
        public final String failureMessage;

        /** Copies diagnostic facts without retaining any response body. / 응답 본문을 보존하지 않고 진단 정보를 복사한다.
         * @param record request being completed / 완료 중인 요청
         * @param response final result, or null on an exception / 최종 결과. 예외 발생 시 null
         * @param attempts observed transport attempts / 관찰한 전송 시도 */
        private Result(Record record, ResourceResponse response, List<Attempt> attempts) {
            durationNanos = System.nanoTime() - record.startedNanos;
            this.attempts = Collections.unmodifiableList(new ArrayList<Attempt>(attempts));
            // 전송 계층이 예외를 던진 경우에도 대기 중 요청을 종료 상태로 바꾼다.
            if (response == null) {
                status = 0;
                url = record.url;
                mime = "";
                declaredLength = -1;
                decodedLength = -1;
                cached = false;
                revalidated = false;
                redirects = Collections.emptyList();
                headers = Collections.emptyMap();
                failure = FailureKind.IO;
                failureMessage = "The request did not return a response.";
            } else {
                status = response.getStatus();
                url = displayAddress(response.getFinalUrl());
                mime = clip(response.getMimeType(), MAX_HEADER_VALUE);
                declaredLength = response.getDeclaredLength();
                decodedLength = response.getFailureKind() == FailureKind.NONE ? response.getBodyLength() : -1;
                revalidated = response.isRevalidated();
                cached = response.isFromCache() || revalidated;
                redirects = redirectAddresses(response.getRedirects());
                headers = responseHeaders(response);
                failure = response.getFailureKind();
                failureMessage = clip(response.getFailureMessage(), MAX_TEXT);
            }
        }
    }

    /** Retained rows in request start order, including pending rows. / 대기 기록을 포함해 요청 시작 순서로 보관한 행. */
    private final Map<Long, Record> records = new LinkedHashMap<Long, Record>();
    /** Previews in body completion order. / 본문을 완료한 순서의 미리보기. */
    private final Map<Long, TextBody> previews = new LinkedHashMap<Long, TextBody>();
    /** Received source files for the active document. / 활성 문서의 수신 원문 파일. */
    private final SourceArchive sources = new SourceArchive();
    /** Total bytes held by the completed previews. / 완료한 미리보기가 보관하는 총 바이트. */
    private int previewBytes;
    /** Next unique request identifier. / 다음에 사용할 요청 고유 식별자. */
    private long nextId = 1;
    /** Earliest request eligible for the current source archive after a full reset. / 전체 초기화 뒤 원문 보관함에 들어갈 수 있는 첫 요청. */
    private long firstSourceId = 1;
    /** Most recent top-level navigation seen by this log. / 이 기록에서 확인한 최근 최상위 탐색. */
    private int navigation = -1;
    /** Keeps prior Network rows through navigations when selected. / 선택하면 탐색 뒤에도 이전 네트워크 행을 보관한다. */
    private boolean preserveRequests;
    /** Whether this window has stopped observing. / 이 창의 관찰을 중지했는지 여부. */
    private boolean closed;

    /** Creates an empty log for a new developer window. / 새 개발자 창에 비어 있는 기록을 만든다. */
    public NetworkLog() {
    }

    /** Starts recording a selected resource request. / 선택한 리소스 요청의 기록을 시작한다.
     * @param request resource being fetched / 가져오는 리소스
     * @return token for completion, or null after close / 완료할 때 사용할 토큰. 닫은 다음에는 null */
    public synchronized Exchange begin(ResourceRequest request) {
        if (closed) {
            return null;
        }
        RequestDocument document = request.getRequestDocument();
        if (document != null) {
            setSourceNavigation(document.navigation);
        }
        final Record record = new Record(nextId++, request);
        final Long key = Long.valueOf(record.id);
        // 오래된 행을 제거하며 대기 중이던 작업이 나중에 이 행을 되살릴 수 없게 한다.
        if (records.size() >= MAX_RECORDS) {
            Iterator<Long> oldest = records.keySet().iterator();
            dropPreview(oldest.next());
            oldest.remove();
        }
        records.put(key, record);
        return new BodyExchange() {
            /** Attempts for this request, supplied only by its transport thread. / 이 요청의 전송 스레드에서만 전달된 시도. */
            private final List<Attempt> attempts = new ArrayList<Attempt>();
            /** Temporary prefix of a streamed text body. / 스트림 텍스트 본문의 임시 앞부분. */
            private ByteArrayOutputStream prefix;

            /** Captures only the initial bytes of a streamed text response. / 스트림 텍스트 응답의 처음 바이트만 복사한다.
             * @param head response identity and type / 응답 식별 정보와 유형
             * @param bytes borrowed delivery buffer / 빌린 전달 버퍼
             * @param length valid bytes from the start of the buffer / 버퍼 처음부터의 유효 바이트 수 */
            public void receivedBody(ResourceResponse head, byte[] bytes, int length) {
                if (prefix != null && prefix.size() == MAX_PREVIEW_BYTES) {
                    return;
                }
                if (length <= 0 || !TextBody.isText(head.getMimeType()) || !contains(key, record)) {
                    return;
                }
                if (prefix == null) {
                    prefix = new ByteArrayOutputStream();
                }
                int allowed = Math.min(length, MAX_PREVIEW_BYTES - prefix.size());
                prefix.write(bytes, 0, allowed);
            }

            /** Appends one HTTP attempt within the bound. / 한도 안에서 HTTP 시도 하나를 추가한다.
             * @param url address of this attempt / 이 시도의 주소
             * @param method HTTP method / HTTP 메서드
             * @param status received status / 수신 상태
             * @param duration attempt duration / 시도에 걸린 시간
             * @param transferred encoded payload length / 인코딩 본문 길이
             * @param decoded decoded payload length / 디코딩 본문 길이
             * @param outgoing request headers / 요청 헤더
             * @param incoming response headers / 응답 헤더 */
            public void transferred(String url, String method, int status, long duration, long transferred, long decoded,
                    Map<String, String> outgoing, Map<String, List<String>> incoming) {
                if (attempts.size() < MAX_ATTEMPTS) {
                    attempts.add(new Attempt(url, method, status, duration, transferred, decoded, outgoing, incoming));
                }
            }

            /** Completes a retained record. / 보관 중인 기록을 완료한다.
             * @param response terminal response / 최종 응답 */
            public void finished(ResourceResponse response) {
                complete(key, record, response, attempts, prefix == null ? null : prefix.toByteArray());
            }
        };
    }

    /** Returns a consistent immutable snapshot in request start order. / 요청 시작 순서로 일관된 불변 스냅샷을 반환한다.
     * @return retained records / 보관 중인 기록 */
    public synchronized List<Record> snapshot() {
        return Collections.unmodifiableList(new ArrayList<Record>(records.values()));
    }

    /** Returns the retained preview, if any. / 보관 중인 미리보기가 있으면 반환한다.
     * @param requestId selected request identifier / 선택한 요청 식별자
     * @return preview or null / 미리보기 또는 null */
    public synchronized TextBody preview(long requestId) {
        return previews.get(Long.valueOf(requestId));
    }

    /** Returns retained source files for the current document tree. / 현재 문서 트리에서 보관 중인 원문 파일을 반환한다.
     * @return immutable source list / 불변 원문 목록 */
    public synchronized List<SourceArchive.Entry> sources() {
        return sources.snapshot();
    }

    /** Updates the source scope for local and network page changes. / 로컬·네트워크 페이지 변경 시 원문 범위를 갱신한다.
     * @param navigation new top-level navigation / 새 최상위 탐색 번호 */
    public synchronized void setSourceNavigation(int navigation) {
        if (!closed && navigation > this.navigation) {
            this.navigation = navigation;
            if (!preserveRequests) {
                clearRequests();
            }
            sources.page(navigation);
        }
    }

    /** Sets whether Network rows survive a new document. / 탐색 뒤에도 Network 행을 보존할지 설정한다.
     * @param preserve true to keep prior network rows / 이전 요청을 보존하려면 true */
    public synchronized void setPreserveRequests(boolean preserve) {
        preserveRequests = preserve;
    }

    /** Drops all rows and invalidates any callbacks still in progress. / 모든 행을 지우고 진행 중인 콜백을 무효화한다. */
    public synchronized void clear() {
        clearRequests();
        sources.clear();
        firstSourceId = nextId;
    }

    /** Clears Network rows and previews while leaving collected source files in the current tree. / 현재 트리의 원문을 보존하며 네트워크 행과 미리보기를 비운다. */
    public synchronized void clearRequests() {
        records.clear();
        previews.clear();
        previewBytes = 0;
    }

    /** Detaches this log permanently and discards its rows. / 이 기록을 영구적으로 닫고 행을 버린다. */
    public synchronized void close() {
        closed = true;
        clear();
    }

    /** Checks that the current row has not been cleared or replaced. / 현재 행이 삭제되거나 교체되지 않았는지 확인한다.
     * @param key tracked identifier / 추적하는 식별자
     * @param original original entry / 원래 항목
     * @return true for the still-pending entry / 여전히 대기 중인 항목이면 true */
    private synchronized boolean contains(Long key, Record original) {
        return records.get(key) == original;
    }

    /** Commits completion if the start record still belongs to this log. / 시작 기록이 이 로그에 남아 있을 때 완료를 확정한다.
     * @param key request key / 요청 키
     * @param original original record / 원래 기록
     * @param response final response / 최종 응답
     * @param attempts recorded attempts / 기록한 시도
     * @param streamedPrefix captured stream prefix or null / 복사한 스트림 앞부분 또는 null */
    private synchronized void complete(Long key, Record original, ResourceResponse response, List<Attempt> attempts, byte[] streamedPrefix) {
        boolean retained = contains(key, original);
        if (closed || (!retained && original.id < firstSourceId)) {
            return;
        }
        Record completed = new Record(original, new Result(original, response, attempts));
        if (retained) {
            records.put(key, completed);
            keepPreview(key, response, streamedPrefix);
        }
        sources.add(completed, response);
    }

    /** Copies the final content prefix without retaining the transfer response. / 최종 응답을 보관하지 않고 본문 앞부분을 복사한다.
     * @param key request identifier / 요청 식별자
     * @param response completed response / 완료 응답
     * @param streamedPrefix captured bytes or null / 복사한 바이트 또는 null */
    private void keepPreview(Long key, ResourceResponse response, byte[] streamedPrefix) {
        if (response == null || response.getFailureKind() != FailureKind.NONE || !TextBody.isText(response.getMimeType())) {
            return;
        }
        // 버퍼 응답은 수신이 완료됐을 때만 미리보기를 복사하므로 기존 HTTP 캐시를 변경하지 않는다.
        byte[] bytes = response.isStreamed() ? streamedPrefix
                : Arrays.copyOf(response.getBody(), Math.min(response.getBody().length, MAX_PREVIEW_BYTES));
        if (bytes == null || bytes.length == 0) {
            return;
        }
        // 가장 오래된 미리보기부터 지워 전체 바이트 한도를 지킨다.
        while (previewBytes + bytes.length > MAX_PREVIEWS_BYTES) {
            dropPreview(previews.keySet().iterator().next());
        }
        previews.put(key, new TextBody(bytes, response.getMimeType(), response.getCharset(), bytes.length < response.getBodyLength()));
        previewBytes += bytes.length;
    }

    /** Drops a retained preview and updates its budget. / 보관한 미리보기를 삭제하고 한도를 갱신한다.
     * @param key request identifier / 요청 식별자 */
    private void dropPreview(Long key) {
        TextBody previous = previews.remove(key);
        if (previous != null) {
            previewBytes -= previous.size();
        }
    }

    /** Copies and masks the outgoing author headers and User-Agent. / 출력 작성자 헤더와 User-Agent를 복사하고 값을 가린다.
     * @param request source request / 원본 요청
     * @return immutable recorded headers / 불변 기록 헤더 */
    private static Map<String, String> requestHeaders(ResourceRequest request) {
        Headers copy = new Headers(MAX_HEADERS);
        copy.append("User-Agent", request.getUserAgent(), false);
        RequestHeaders extra = request.getExtraHeaders();
        return extra == null ? Collections.unmodifiableMap(copy.values) : singleHeaders(extra.toMap(), copy);
    }

    /** Copies single-value headers, preserving the original field spelling. / 단일 값 헤더를 원본 이름 철자 그대로 복사한다.
     * @param fields source headers / 원본 헤더
     * @param copy bounded header collector / 한도를 적용하는 헤더 수집기
     * @return immutable sanitized headers / 민감한 값을 가린 불변 헤더 */
    private static Map<String, String> singleHeaders(Map<String, String> fields, Headers copy) {
        // 남은 문자 허용량에 헤더 전체가 들어가는지 확인하며 복사한다.
        for (Map.Entry<String, String> entry : fields.entrySet()) {
            if (!copy.append(entry.getKey(), entry.getValue(), false)) {
                break;
            }
        }
        return Collections.unmodifiableMap(copy.values);
    }

    /** Copies and masks available response headers. / 사용 가능한 응답 헤더를 복사하고 값을 가린다.
     * @param response source response / 원본 응답
     * @return immutable recorded headers / 불변 기록 헤더 */
    private static Map<String, String> responseHeaders(ResourceResponse response) {
        Headers copy = new Headers(MAX_HEADERS);
        // 한도를 넘는 헤더의 나머지 값과 항목은 참조하지 않는다.
        for (String name : response.getHeaderNames()) {
            if (!copy.appendAll(name, response.getHeaders(name))) {
                break;
            }
        }
        return Collections.unmodifiableMap(copy.values);
    }

    /** Copies redirect addresses for display. / 표시할 리디렉션 주소를 복사한다.
     * @param source redirect chain received from transport / 전송 계층의 리디렉션 연쇄
     * @return immutable masked addresses / 비공개 정보를 가린 불변 주소 목록 */
    private static List<String> redirectAddresses(List<String> source) {
        List<String> redirects = new ArrayList<String>(source.size());
        // 리디렉션마다 주소에 포함된 사용자 정보를 지운다.
        for (String address : source) {
            redirects.add(displayAddress(address));
        }
        return Collections.unmodifiableList(redirects);
    }

    /** Removes embedded user information before the address reaches the log. / 기록에 넣기 전에 주소에 포함된 사용자 정보를 지운다.
     * @param address optional address / 선택적 주소
     * @return bounded address with user information removed / 사용자 정보를 지운 제한 길이 주소 */
    private static String displayAddress(String address) {
        if (address == null) {
            return "";
        }
        int scheme = address.indexOf("://");
        if (scheme >= 0) {
            int start = scheme + 3;
            int authorityEnd = start;
            // authority 안의 마지막 @ 앞까지가 사용자 정보다.
            while (authorityEnd < address.length()) {
                char c = address.charAt(authorityEnd);
                if (c == '/' || c == '?' || c == '#') {
                    break;
                }
                authorityEnd++;
            }
            int user = address.lastIndexOf('@', authorityEnd - 1);
            if (user >= start) {
                address = address.substring(0, start) + address.substring(user + 1);
            }
        }
        return clip(address, MAX_TEXT);
    }

    /** Bounds the text retained by a record. / 기록에 보관할 글자 수를 제한한다.
     * @param value original text or null / 원래 문자열 또는 null
     * @param limit maximum character count / 최대 문자 수
     * @return bounded text, using an empty string for null / 제한한 문자열. null이면 빈 문자열 */
    private static String clip(String value, int limit) {
        if (value == null) {
            return "";
        }
        return value.length() <= limit ? value : value.substring(0, limit - 1) + "\u2026";
    }

    /** Collects bounded headers without storing sensitive values. / 민감한 값을 저장하지 않으며 한도 내에서 헤더를 모은다. */
    private static final class Headers {
        /** Headers retained in transport order. / 전송 순서로 보존한 헤더. */
        private final Map<String, String> values = new LinkedHashMap<String, String>();
        /** Remaining character allowance. / 남은 문자 할당량. */
        private int remaining;

        /** Sets the character limit for the header list. / 헤더 목록의 문자 한도를 설정한다.
         * @param limit maximum characters / 최대 문자 수 */
        Headers(int limit) {
            remaining = limit;
        }

        /** Copies the values of one repeated header field. / 반복 헤더 필드 하나의 값을 복사한다.
         * @param name header name / 헤더 이름
         * @param fields all field values / 전체 필드 값
         * @return true if all field values fit / 모든 필드 값이 들어갔으면 true */
        private boolean appendAll(String name, List<String> fields) {
            // 같은 헤더의 값은 전송 순서대로 보관하며 한도까지 복사한다.
            for (String value : fields) {
                if (!append(name, value, true)) {
                    return false;
                }
            }
            return true;
        }

        /** Adds a header or its next field value. / 헤더 또는 다음 필드 값을 넣는다.
         * @param name header name / 헤더 이름
         * @param value header line value / 헤더 행 값
         * @param multiline whether the header can repeat / 같은 헤더가 반복될 수 있는지 여부
         * @return true if another header may still be recorded / 다음 헤더도 기록할 수 있으면 true */
        private boolean append(String name, String value, boolean multiline) {
            String boundedName = clip(name, MAX_HEADER_VALUE);
            boolean sensitive = "Authorization".equalsIgnoreCase(name) || "Proxy-Authorization".equalsIgnoreCase(name)
                    || "Cookie".equalsIgnoreCase(name) || "Set-Cookie".equalsIgnoreCase(name) || "Set-Cookie2".equalsIgnoreCase(name);
            boolean address = "Location".equalsIgnoreCase(name) || "Referer".equalsIgnoreCase(name);
            String boundedValue = sensitive ? "[redacted]" : clip(address ? displayAddress(value) : value, MAX_HEADER_VALUE);
            int cost = boundedName.length() + boundedValue.length() + 2;
            if (remaining < cost) {
                return false;
            }
            String previous = multiline ? values.get(boundedName) : null;
            values.put(boundedName, previous == null ? boundedValue : previous + "\n" + boundedValue);
            remaining -= cost;
            return true;
        }
    }
}
