package org.duckdns.hjow.swingwebpanel.net;

import java.io.IOException;
import java.io.OutputStream;

/**
 * Lets the caller decide what happens with a body after the response head is known, without loading it first.
 * The fetch layer calls {@link #onResponse(ResourceResponse)} once for the final non-error response (status below 400)
 * with a head-only response. Returning an {@link OutputStream} makes the body stream into it without any memory limit
 * (downloads); returning <code>null</code> keeps the normal in-memory handling (documents, images, ...). The stream is
 * closed by the fetch layer. Throwing {@link IOException} aborts the request. An HTTP {@link BodyObserver} can receive a copy of
 * the body on arrival, including HTTP error statuses, while retaining the normal cache and memory limits. Classpath observers
 * receive a bounded stream directly.
 * <p>
 * 응답 머리를 안 뒤에, 본문을 먼저 읽지 않고도 호출자가 본문의 처리 방식을 정하게 한다. 가져오기 계층은 최종 비오류 응답
 * (상태 400 미만)마다 본문 없는 응답으로 {@link #onResponse(ResourceResponse)} 를 한 번 호출한다. {@link OutputStream} 을 돌려주면
 * 본문이 메모리 제한 없이 그 스트림으로 흐르고(다운로드), <code>null</code> 을 돌려주면 평소처럼 메모리에 읽는다(문서, 이미지 등).
 * 스트림은 가져오기 계층이 닫는다. {@link IOException} 을 던지면 요청을 중단한다. HTTP {@link BodyObserver}는 오류 상태를 포함한
 * 본문 사본을 도착하는 대로 받고 기존 캐시와 메모리 한도를 유지할 수 있다. 클래스패스 관찰자는 크기가 제한된 스트림을 직접 받는다.
 */
public interface ResponseHandler {

    /**
     * Observes a bounded body. HTTP keeps a cacheable copy, while classpath resources are delivered directly.
     * <p>
     * 크기가 제한된 본문을 관찰한다. HTTP는 캐시용 사본을 유지하고 클래스패스 리소스는 바로 전달한다.
     */
    interface BodyObserver extends ResponseHandler {
    }

    /** Receives HTTP 103 heads on a direct connection before the final response.
     * 직접 연결에서 최종 응답보다 먼저 HTTP 103 머리를 받는다. */
    interface EarlyHintsObserver extends ResponseHandler {
        /** Observes hints on the request thread without waiting for the final response.
         * 최종 응답을 기다리지 않고 요청 스레드에서 힌트를 관찰한다.
         * @param head interim head with the URL of this hop / 현재 구간 URL을 가진 정보 응답 머리
         * @throws IOException to abort the transfer / 전송을 중단하려면 던진다 */
        void onEarlyHints(ResourceResponse head) throws IOException;

        /** Discards the earlier origin's hints before the next request starts.
         * 다음 요청을 보내기 전에 이전 오리진의 힌트를 폐기한다. */
        void onEarlyHintsOriginChanged();
    }

    /**
     * Decides where the body goes.
     * <p>
     * 본문을 어디로 보낼지 정한다.
     *
     * @param head response without body (status, headers, mime, final URL) / 본문 없는 응답(상태, 헤더, MIME, 최종 URL)
     * @return stream to receive the body, or null to read it into memory / 본문을 받을 스트림. 메모리로 읽으려면 null
     * @throws IOException to abort the request / 요청을 중단하려면 던진다
     */
    OutputStream onResponse(ResourceResponse head) throws IOException;
}
