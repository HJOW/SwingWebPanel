package org.duckdns.hjow.swingwebpanel.net;

import java.util.List;

/** Immutable, origin-filtered timing of a completed resource request. / 완료된 리소스 요청의 오리진 규칙을 적용한 불변 시간 자료. */
public final class ResourceTiming {
    /** Receives timing metadata without retaining the resource body. / 리소스 본문을 보관하지 않고 시간 자료를 받는다. */
    public interface Listener {
        /** Receives a completed request timing from the fetching thread. / 가져오기 스레드에서 완료한 요청의 시간 자료를 받는다. */
        void completed(ResourceTiming timing);
    }

    /** Resource address as requested by the document. / 문서가 요청한 리소스 주소. */
    public final String name;
    /** Resource initiator as exposed by the timeline. / 타임라인에 노출하는 리소스 시작자 종류. */
    public final String initiatorType;
    /** Fetch start on the document clock's epoch scale. / 문서 시계와 같은 에포크 기준 가져오기 시작 시각. */
    public final long startMillis;
    /** Fetch duration on the monotonic clock. / 단조 시계로 측정한 가져오기 소요 시간. */
    public final double duration;
    /** Request start in milliseconds relative to fetch start, or -1 if unavailable. / 가져오기 시작 이후 요청 시작 밀리초. 없으면 -1. */
    public final double requestOffset;
    /** Response start in milliseconds relative to fetch start, or -1 if unavailable. / 가져오기 시작 이후 응답 시작 밀리초. 없으면 -1. */
    public final double responseOffset;
    /** Encoded response body length, subject to origin filtering. / 오리진 규칙을 적용한 인코딩 본문 길이. */
    public final long encodedSize;
    /** Decoded response body length, subject to origin filtering. / 오리진 규칙을 적용한 디코딩 본문 길이. */
    public final long decodedSize;
    /** Estimated network transfer size per Resource Timing. / Resource Timing 규격에 따른 추정 전송 크기. */
    public final long transferSize;
    /** Status visible to the initiating origin. / 시작 오리진에 공개하는 응답 상태. */
    public final int responseStatus;
    /** Whether the response came from a cache. / 응답이 캐시에서 왔는지 여부. */
    public final boolean fromCache;

    /** Captures genuine transport times, suppressing cross-origin details without permission. / 실제 전송 시간을 보관하고 권한 없는 교차 오리진 세부 정보를 숨긴다. */
    ResourceTiming(ResourceRequest request, ResourceResponse response, long startMillis, long startNanos) {
        name = request.getUrl();
        initiatorType = label(request);
        this.startMillis = startMillis;
        duration = millis(System.nanoTime() - startNanos);
        Origin origin = request.getInitiator();
        boolean same = origin != null && origin.isSameOrigin(Origin.of(response.getFinalUrl()));
        boolean sameRedirects = origin != null && sameOriginRedirects(origin, response.getRedirects());
        boolean allowed = sameRedirects && permitsDetails(origin, response, same);
        requestOffset = allowed ? offset(response.timingRequestNanos(), startNanos) : -1;
        responseOffset = allowed ? offset(response.timingResponseNanos(), startNanos) : -1;
        fromCache = allowed && response.isFromCache();
        decodedSize = allowed ? Math.max(0, response.getBodyLength()) : 0;
        long counted = response.timingEncodedBytes();
        String encoding = response.getHeader("Content-Encoding");
        boolean identity = encoding == null || encoding.trim().length() == 0 || "identity".equalsIgnoreCase(encoding.trim());
        encodedSize = allowed ? (counted >= 0 ? counted : (identity ? decodedSize : 0)) : 0;
        transferSize = allowed && !response.isFromCache() && response.timingResponseNanos() != 0 ? 300 + encodedSize : 0;
        boolean credentials = request.isSendCredentials() && !request.isSameOriginCredentialsOnly()
                && !CrossOriginPolicy.omitsCredentials(request, response.getFinalUrl());
        // CORS로 읽을 수 있는 응답의 상태는 시간 공개 헤더와 독립해서 공개한다.
        boolean statusVisible = sameRedirects && (same || OriginPolicy.requiresCors(request.getPurpose())
                && OriginPolicy.corsAllowsDocument(origin, response.getHeader("Access-Control-Allow-Origin"),
                        response.getHeader("Access-Control-Allow-Credentials"), credentials));
        responseStatus = statusVisible ? response.getStatus() : 0;
    }

    /** Reads a monotonic phase relative to the beginning of the fetch. / 단조 시각을 가져오기 시작에 상대적인 값으로 읽는다. */
    private static double offset(long phase, long start) {
        return phase == 0 ? -1 : millis(phase - start);
    }

    /** Converts a monotonic interval to milliseconds. / 단조 시계의 시간 간격을 밀리초로 바꾼다. */
    private static double millis(long nanos) {
        return Math.max(0, nanos) / 1000000.0;
    }

    /** Checks that intermediate responses belong to the initiating origin. / 중간 응답들이 요청 시작 오리진에 속하는지 확인한다. */
    private static boolean sameOriginRedirects(Origin origin, List<String> redirects) {
        // 교차 오리진 중간 응답의 허용 여부는 보존하지 않으므로 세부 시간 공개를 제한한다.
        for (String location : redirects) {
            if (!origin.isSameOrigin(Origin.of(location))) {
                return false;
            }
        }
        return true;
    }

    /** Tests Timing-Allow-Origin on the final response. / 최종 응답의 Timing-Allow-Origin을 확인한다. */
    private static boolean permitsDetails(Origin origin, ResourceResponse response, boolean same) {
        if (same) {
            return true;
        }
        // 최종 응답이 허용하는 오리진을 쉼표 목록에서 찾는다.
        for (String field : response.getHeaders("Timing-Allow-Origin")) {
            for (String item : field.split(",")) {
                String value = item.trim();
                if ("*".equals(value) || origin.serialize().equals(value)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Returns the initiator label for observable page resources. / 관찰하는 페이지 리소스의 시작자 이름을 반환한다. */
    private static String label(ResourceRequest request) {
        String source = request.getRequestSource();
        if ("FETCH".equals(source)) {
            return "fetch";
        }
        if ("XHR".equals(source)) {
            return "xmlhttprequest";
        }
        if ("BEACON".equals(source)) {
            return "beacon";
        }
        switch (request.getPurpose()) {
        case IMAGE:
        case IMAGE_CORS:
            return "img";
        case SCRIPT:
        case SCRIPT_CORS:
        case MODULE:
            return "script";
        case STYLESHEET:
        case STYLESHEET_CORS:
            return "link";
        case FONT:
        case FONT_NO_CORS:
            return "css";
        case AUDIO:
            return "audio";
        case TRACK:
        case TRACK_CORS:
            return "track";
        default:
            return "other";
        }
    }
}
