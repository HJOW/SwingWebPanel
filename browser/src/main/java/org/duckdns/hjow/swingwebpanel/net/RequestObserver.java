package org.duckdns.hjow.swingwebpanel.net;

/** Observes the lifecycle of a resource fetch on its worker thread. / 작업 스레드에서 리소스 가져오기의 수명을 관찰한다. */
public interface RequestObserver {
    /** A single observation associated with the fetch that began it. / 시작시킨 요청에 대응하는 관찰 하나. */
    interface Exchange {
        /** Receives the terminal result without owning its body. / 본문의 소유권 없이 최종 결과를 받는다.
         * @param response final response or null if the fetch threw / 최종 응답. 가져오기가 예외를 던지면 null */
        void finished(ResourceResponse response);
    }

    /** Starts a record without changing or retaining the supplied request. / 전달된 요청을 변경하거나 보존하지 않고 기록을 시작한다.
     * @param request current request / 현재 요청
     * @return observation token or null to skip this request / 관찰 토큰. 이 요청을 건너뛰려면 null */
    Exchange begin(ResourceRequest request);
}
