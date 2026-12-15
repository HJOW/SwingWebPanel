package org.duckdns.hjow.swingwebpanel.js.host;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.net.ContentSecurityPolicy;
import org.duckdns.hjow.swingwebpanel.net.CrossOriginPolicy;

/**
 * Supplies the text of external scripts and modules to the page (the component fetches them through its request layer, so User-Agent, extra
 * headers, cookies, SSL hook, scheme limits and cancellation apply). The call may block the calling thread.
 * <p>
 * 페이지에 외부 스크립트와 모듈의 텍스트를 공급한다(컴포넌트가 요청 계층으로 가져오므로 User-Agent, 추가 헤더, 쿠키, SSL 훅, 스킴 제한, 취소가
 * 적용된다). 호출한 스레드를 막을 수 있다.
 */
public interface ScriptSource {

    /**
     * A host source that supplies response metadata for classic scripts.
     * <p>
     * 일반 스크립트의 응답 정보도 제공하는 호스트 공급원.
     */
    interface WithResponse extends ScriptSource {
        /**
         * Fetches a classic script with its final URL and response policy.
         * <p>
         * 최종 URL과 응답 정책을 담아 일반 스크립트를 가져온다.
         *
         * @param url the requested URL / 요청한 URL
         * @return the fetched script / 읽은 스크립트
         * @throws IOException if the request fails / 요청 실패 시
         */
        ScriptText fetchScript(String url) throws IOException;

        /**
         * Fetches a worker's classic script using the worker's own embedder policy.
         * <p>
         * 워커의 삽입 정책을 사용해 일반 스크립트를 가져온다.
         *
         * @param url the requested URL / 요청한 URL
         * @param policy the requester's policy / 요청자의 삽입 정책
         * @return the fetched script / 읽은 스크립트
         * @throws IOException if the request fails / 요청 실패 시
         */
        ScriptText fetchScript(String url, CrossOriginPolicy.Embedder policy) throws IOException;
    }

    /** Extends classic script requests with a CORS settings attribute. / 일반 스크립트 요청에 CORS 설정 속성을 추가한다. */
    interface WithCors extends WithResponse {
        /** Fetches a classic script in its element's CORS mode. / 요소의 CORS 모드로 일반 스크립트를 가져온다.
         * @param url the requested URL / 요청 URL
         * @param cors anonymous or use-credentials / anonymous 또는 use-credentials
         * @return fetched text and response metadata / 읽은 원문과 응답 메타데이터
         * @throws IOException if the request is refused or fails / 요청이 거부되거나 실패하면 */
        ScriptText fetchScriptWithCors(String url, String cors) throws IOException;
    }

    /** Adds integrity validation to a document classic script request. / 문서의 일반 스크립트 요청에 무결성 검증을 추가한다. */
    interface WithIntegrity extends WithCors {
        /** Fetches a classic script and checks its declared integrity before exposing text. / 일반 스크립트를 가져오고 텍스트를 제공하기 전에 선언 무결성을 확인한다.
         * @param url requested address / 요청 주소
         * @param cors CORS settings or null / CORS 설정 또는 null
         * @param integrity declared integrity / 선언 무결성
         * @return fetched and verified script / 가져와 검증한 스크립트
         * @throws IOException if the request or integrity check fails / 요청이나 무결성 검사에 실패하면 */
        ScriptText fetchClassicWithIntegrity(String url, String cors, String integrity) throws IOException;
    }

    /** Supplies external code with the author element's complete fetch metadata.
     * 작성자 요소의 온전한 가져오기 메타데이터로 외부 코드를 공급한다. */
    interface WithElementMetadata extends WithIntegrity {
        /** Fetches and checks a document script or module entry.
         * 문서의 스크립트 또는 모듈 진입점을 가져와 검사한다.
         * @param url external source address / 외부 원문 주소
         * @param module whether the script is a module / 모듈 스크립트 여부
         * @param cors CORS setting or null / CORS 설정 또는 null
         * @param integrity declared integrity / 선언 무결성
         * @param options captured script fetch settings / 확보한 스크립트 가져오기 설정
         * @return verified script and its response metadata / 검증한 스크립트와 응답 메타데이터
         * @throws IOException if a network, origin or policy check fails / 네트워크·오리진·정책 검사에 실패하면 */
        ScriptText fetchElementScript(String url, boolean module, String cors, String integrity, ModuleFetchOptions options) throws IOException;

        /** Captures the current source policy before dispatching the request to a worker.
         * 작업자에 요청을 전달하기 전에 현재 소스 정책을 확보한다.
         * @return the captured policy or null / 확보한 정책 또는 null */
        ContentSecurityPolicy currentScriptPolicy();
    }

    /** Uses the creator's or worker's policy for a classic worker script. / 일반 워커의 스크립트 요청에 생성자 또는 워커 정책을 사용한다. */
    interface WithWorkerPolicy extends WithResponse {
        /** Fetches a worker entry or a script compiled by importScripts. / 워커 진입점 또는 importScripts가 컴파일할 스크립트를 가져온다.
         * @param url script URL / 스크립트 URL
         * @param embedder effective embedder policy / 유효 삽입 정책
         * @param options captured creator or worker settings / 확보한 생성자 또는 워커 설정
         * @param entry whether this is the entry script / 진입 스크립트인지 여부
         * @param referrer worker source URL or null for creator / 워커 소스 URL. 생성자이면 null
         * @return fetched script and response settings / 가져온 스크립트와 응답 설정
         * @throws IOException on fetching or policy failure / 가져오기·정책 실패 시 */
        ScriptText fetchWorkerScript(String url, CrossOriginPolicy.Embedder embedder, ModuleFetchOptions options, boolean entry, String referrer)
                throws IOException;
    }

    /** Supplies a Service Worker entry script with stricter MIME, redirect and response-scope checks. / 더 엄격한 MIME, 리디렉션 및 응답 스코프 검사로 Service Worker 진입 스크립트를 제공한다. */
    interface WithServiceWorkerEntry extends WithWorkerPolicy {
        /** Reads a worker entry using the Service-Worker request header and the creator's policy. / Service-Worker 요청 헤더와 생성자 정책으로 워커 진입 스크립트를 읽는다. */
        ScriptText fetchServiceWorkerEntry(String url, ModuleFetchOptions options, boolean forceReload) throws IOException;

        /** Fetches a Service Worker module dependency outside the current document's controller. / 현재 문서의 컨트롤러를 거치지 않고 Service Worker 모듈 의존성을 가져온다. */
        ScriptText fetchServiceWorkerModule(org.duckdns.hjow.swingwebpanel.js.ModuleRequest request, ModuleFetchOptions options,
                String referrer, boolean forceReload) throws IOException;
    }

    /**
     * Fetches the text of a script.
     * <p>
     * 스크립트의 텍스트를 가져온다.
     *
     * @param url the absolute URL / 절대 URL
     * @return the source text / 원문
     * @throws IOException if the script cannot be fetched (the page then gets an <code>error</code> event on the script element) / 가져올 수 없으면(페이지는 script 요소에 <code>error</code> 이벤트를 받는다)
     */
    String fetch(String url) throws IOException;
}
