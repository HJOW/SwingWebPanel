package org.duckdns.hjow.swingwebpanel.net;

import java.util.List;
import java.util.Map;

/** Observes the lifecycle of a resource fetch on its worker thread. / 작업 스레드에서 리소스 가져오기의 수명을 관찰한다. */
public interface RequestObserver {
    /** A single observation associated with the fetch that began it. / 시작시킨 요청에 대응하는 관찰 하나. */
    interface Exchange {
        /** Receives the terminal result without owning its body. / 본문의 소유권 없이 최종 결과를 받는다.
         * @param response final response or null if the fetch threw / 최종 응답. 가져오기가 예외를 던지면 null */
        void finished(ResourceResponse response);
    }

    /** Receives individual HTTP transport attempts within a logical request. / 논리 요청에 속하는 개별 HTTP 전송 시도를 받는다. */
    interface TransportExchange extends Exchange {
        /** Observes one redirect, revalidation, or other HTTP attempt. / 리디렉션, 재검증 또는 그 밖의 HTTP 시도를 관찰한다.
         * @param url address of this attempt / 이 시도의 주소
         * @param method HTTP method / HTTP 메서드
         * @param status HTTP status or zero when unavailable / HTTP 상태. 알 수 없으면 0
         * @param duration elapsed nanoseconds / 소요 나노초
         * @param transferred encoded body bytes excluding framing, or -1 / 프레이밍을 제외한 인코딩 본문 바이트. 알 수 없으면 -1
         * @param decoded decoded bytes read, or -1 / 읽은 디코딩 바이트. 알 수 없으면 -1
         * @param requestHeaders configured request headers / 연결에 설정한 요청 헤더
         * @param responseHeaders received response headers / 받은 응답 헤더 */
        void transferred(String url, String method, int status, long duration, long transferred, long decoded,
                Map<String, String> requestHeaders, Map<String, List<String>> responseHeaders);
    }

    /** Observes decoded bytes already being delivered to a streaming consumer. / 스트림 소비자에게 전달하는 디코딩 바이트를 관찰한다. */
    interface BodyExchange extends TransportExchange {
        /** Receives a borrowed fragment, valid only during this call. / 호출 중에만 유효한 조각을 받는다.
         * @param head response metadata / 응답 메타데이터
         * @param bytes transfer buffer / 전송 버퍼
         * @param length number of bytes from the start of the buffer / 버퍼 처음부터 읽은 바이트 수 */
        void receivedBody(ResourceResponse head, byte[] bytes, int length);
    }

    /** Starts a record without changing or retaining the supplied request. / 전달된 요청을 변경하거나 보존하지 않고 기록을 시작한다.
     * @param request current request / 현재 요청
     * @return observation token or null to skip this request / 관찰 토큰. 이 요청을 건너뛰려면 null */
    Exchange begin(ResourceRequest request);
}
