package org.duckdns.hjow.swingwebpanel.devtools;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.net.FailureKind;
import org.duckdns.hjow.swingwebpanel.net.RequestDocument;
import org.duckdns.hjow.swingwebpanel.net.RequestPurpose;
import org.duckdns.hjow.swingwebpanel.net.ResourceResponse;

/** Retains received document, script and style source for the active inspection session. / 현재 조사 세션의 문서·스크립트·스타일 원문을 보관한다. */
public final class SourceArchive {
    /** Maximum retained sources in a session. / 세션에 보관할 원문 최대 개수. */
    private static final int MAX_SOURCES = 128;
    /** Maximum bytes per source. / 원문 하나의 최대 바이트. */
    private static final int MAX_SOURCE_BYTES = 1024 * 1024;
    /** Maximum retained source bytes. / 보관할 원문 전체 최대 바이트. */
    private static final int MAX_TOTAL_BYTES = 8 * MAX_SOURCE_BYTES;

    /** A received source file and its browsing context. / 수신한 원문 파일과 브라우징 문맥. */
    public static final class Entry {
        /** Unique request identity from which this source was captured. / 원문을 가져온 요청의 고유 식별자. */
        public final long requestId;
        /** Effective resource address. / 최종 리소스 주소. */
        public final String url;
        /** Document associated with the resource. / 리소스의 소유 문서. */
        public final RequestDocument document;
        /** Resource use within its document. / 문서에서 리소스를 사용하는 목적. */
        public final RequestPurpose purpose;
        /** Bounded body with the received encoding. / 수신 인코딩을 적용한 제한된 본문. */
        public final TextBody source;

        /** Creates an immutable source list entry. / 불변 원문 목록 항목을 만든다.
         * @param request originating request record / 원래 요청 기록
         * @param source bounded text body / 제한된 텍스트 본문 */
        private Entry(NetworkLog.Record request, TextBody source) {
            requestId = request.id;
            url = request.result.url;
            document = request.document;
            purpose = request.purpose;
            this.source = source;
        }
    }

    /** Captures in insertion order and replaces repeated addresses within a document. / 삽입 순서로 보관하고 문서 안의 반복 주소는 교체한다. */
    private final Map<String, Entry> entries = new LinkedHashMap<String, Entry>();
    /** Total bytes occupied by the source archive. / 원문 보관함이 사용하는 총 바이트. */
    private int occupied;
    /** Navigation whose requests may enter the current archive. / 현재 보관함에 요청을 넣을 수 있는 탐색 번호. */
    private int navigation = -1;

    /** Creates an empty archive for a single diagnostic log. / 진단 기록 하나의 빈 보관함을 만든다. */
    SourceArchive() {
    }

    /** Moves to a new page and clears sources from the previous page. / 새 페이지로 이동하고 이전 페이지의 원문을 지운다.
     * @param id active top-level navigation / 현재 최상위 탐색 번호 */
    void page(int id) {
        if (id > navigation) {
            clear();
            navigation = id;
        }
    }

    /** Resets the archive and its diagnostic scope. / 원문 보관함과 진단 범위를 초기화한다. */
    void clear() {
        entries.clear();
        occupied = 0;
        navigation = -1;
    }

    /** Copies an eligible source while retaining the view's original reads. / 화면이 수신한 원문을 유지하며 대상 원문을 복사한다.
     * @param request completed logical request / 완료한 논리 요청
     * @param response response that owns the received bytes / 수신 바이트를 소유한 응답 */
    void add(NetworkLog.Record request, ResourceResponse response) {
        if (response == null || response.getFailureKind() != FailureKind.NONE || response.getStatus() >= 400
                || response.isStreamed() || !TextBody.isText(response.getMimeType()) || !isSource(request.purpose)) {
            return;
        }
        RequestDocument doc = request.document;
        if (doc != null) {
            if (doc.navigation < navigation) {
                return;
            }
            page(doc.navigation);
        }
        byte[] body = response.getBody();
        byte[] bytes = Arrays.copyOf(body, Math.min(body.length, MAX_SOURCE_BYTES));
        TextBody source = new TextBody(bytes, response.getMimeType(), response.getCharset(), bytes.length < response.getBodyLength());
        String key = doc == null ? request.result.url : doc.navigation + ":" + doc.frame + ":" + doc.frameNavigation + ":" + request.result.url;
        remove(key);
        // 오래된 항목을 지워 항목 개수와 바이트 한도를 모두 지킨다.
        while (entries.size() >= MAX_SOURCES || occupied + bytes.length > MAX_TOTAL_BYTES) {
            remove(entries.keySet().iterator().next());
        }
        entries.put(key, new Entry(request, source));
        occupied += bytes.length;
    }

    /** Copies the current file list for an inspector view. / 조사 화면에 사용할 현재 원문 목록을 복사한다.
     * @return immutable snapshot of the source list / 원문 목록의 불변 스냅샷 */
    List<Entry> snapshot() {
        return Collections.unmodifiableList(new ArrayList<Entry>(entries.values()));
    }

    /** Deletes an entry and releases its allocation. / 항목을 지우고 사용하던 바이트를 반환한다.
     * @param key document and resource identifier / 문서 및 리소스 식별자 */
    private void remove(String key) {
        Entry removed = entries.remove(key);
        if (removed != null) {
            occupied -= removed.source.size();
        }
    }

    /** Selects sources eligible for display in the Sources panel. / Sources 탭에 표시할 수 있는 원문을 고른다.
     * @param purpose purpose of the resource request / 리소스 요청의 목적
     * @return true for documents, scripts and styles / 문서·스크립트·스타일이면 true */
    private static boolean isSource(RequestPurpose purpose) {
        switch (purpose) {
        case DOCUMENT:
        case FRAME:
        case SCRIPT:
        case SCRIPT_CORS:
        case MODULE:
        case WORKER_SCRIPT:
        case WORKER_MODULE:
        case STYLESHEET:
        case STYLESHEET_CORS:
            return true;
        default:
            return false;
        }
    }
}
