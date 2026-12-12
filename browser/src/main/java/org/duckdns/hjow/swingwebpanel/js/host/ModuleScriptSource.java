package org.duckdns.hjow.swingwebpanel.js.host;

import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.js.ModuleRequest;

/**
 * A {@link ScriptSource} that also knows the browser rules of module scripts: the request uses CORS mode (a cross-origin module must be
 * allowed by the server), cookies are sent to the page's own origin only unless the page asked for credentials
 * (<code>crossorigin="use-credentials"</code>), the response must have a JavaScript MIME type, and the final URL after redirects is
 * reported so that the module's relative imports resolve against it. A source that does not implement it is used for modules through
 * {@link ScriptSource#fetch(String)} without these checks (tests and simple hosts).
 * <p>
 * 모듈 스크립트의 브라우저 규칙까지 아는 {@link ScriptSource}: 요청은 CORS 모드를 쓰고(교차 오리진 모듈은 서버가 허용해야 한다), 페이지가 자격
 * 증명을 요청하지(<code>crossorigin="use-credentials"</code>) 않으면 쿠키는 페이지 자신의 오리진에만 보내며, 응답은 JavaScript MIME 타입이어야
 * 하고, 리디렉션 뒤의 최종 URL을 알려 모듈의 상대 import 가 그 URL을 기준으로 해석되게 한다. 이를 구현하지 않은 공급원은
 * {@link ScriptSource#fetch(String)} 로 이런 검사 없이 모듈에 쓰인다(시험과 단순한 호스트).
 */
public interface ModuleScriptSource extends ScriptSource {

    /**
     * Fetch credentials mode for a module graph.
     * <p>
     * 모듈 그래프를 가져올 때의 자격 증명 모드.
     */
    enum Credentials {
        /** Omits all credentials. / 자격 증명을 모두 생략한다. */
        OMIT,
        /** Sends credentials only to the initiator's origin. / 시작 오리진에만 자격 증명을 보낸다. */
        SAME_ORIGIN,
        /** Includes credentials across origins. / 다른 오리진에도 자격 증명을 보낸다. */
        INCLUDE
    }

    /**
     * Provides typed module responses with the host's MIME and origin checks.
     * <p>
     * 호스트의 MIME 및 오리진 검사를 적용한 모듈 타입별 응답을 제공한다.
     */
    interface WithAttributes extends ModuleScriptSource {

        /**
         * Fetches a module of the type selected by the resolved request.
         * <p>
         * 해석된 요청이 선택한 타입의 모듈을 가져온다.
         *
         * @param request resolved module request / 해석된 모듈 요청
         * @param credentials credentials mode / 자격 증명 모드
         * @param workerEntry true to limit the entry request to the same origin / worker 진입 요청을 같은 오리진으로 제한하면 true
         * @return source text and final URL / 소스 텍스트와 최종 URL
         * @throws IOException if the request or its MIME or origin checks fail / 요청이나 MIME·오리진 검사가 실패하면
         */
        ScriptText fetchModule(ModuleRequest request, Credentials credentials, boolean workerEntry) throws IOException;
    }

    /** Applies a script element's integrity to its entry module. / script 요소의 무결성을 진입 모듈에 적용한다. */
    interface WithEntryIntegrity extends WithAttributes {
        /** Fetches one document entry module with its integrity metadata. / 문서 진입 모듈 하나를 무결성 메타데이터로 가져온다.
         * @param url module script address / 모듈 스크립트 주소
         * @param useCredentials whether to include cross-origin credentials / 교차 오리진 자격 증명 포함 여부
         * @param integrity the script element's metadata / script 요소의 메타데이터
         * @return verified module source / 검증한 모듈 소스
         * @throws IOException if the request, type or integrity check fails / 요청·타입·무결성 검사에 실패하면 */
        ScriptText fetchEntryWithIntegrity(String url, boolean useCredentials, String integrity) throws IOException;
    }

    /** Uses the referring document script's captured fetch options. / 참조한 문서 스크립트의 가져오기 설정을 사용한다. */
    interface WithFetchOptions extends WithEntryIntegrity {
        /** Fetches a document module with explicit metadata and entry integrity. / 명시한 메타데이터와 진입 무결성으로 문서 모듈을 가져온다.
         * @param request resolved module request / 해석한 모듈 요청
         * @param options captured module settings / 확보한 모듈 설정
         * @param integrity entry integrity metadata or null / 진입 무결성 메타데이터 또는 null
         * @param referrer importing script's base address or null for the document / 가져오는 스크립트의 기준 주소. 문서이면 null
         * @return verified source and final URL / 검증한 원문과 최종 URL
         * @throws IOException if fetching or validation fails / 가져오기나 검증에 실패하면 */
        ScriptText fetchModule(ModuleRequest request, ModuleFetchOptions options, String integrity, String referrer) throws IOException;
    }

    /** Uses the creator policy only for a worker entry and the worker policy for its imports. / 워커 진입에는 생성자의 정책, 의존 요청에는 워커 정책을 사용한다. */
    interface WithWorkerPolicy extends WithAttributes {
        /** Fetches one worker module with the caller's captured policy. / 호출자에게서 확보한 정책으로 워커 모듈 하나를 가져온다.
         * @param request resolved module request / 해석한 모듈 요청
         * @param options captured worker or creator settings / 확보한 워커 또는 생성자 설정
         * @param entry true for the worker's entry module / 워커 진입 모듈이면 true
         * @param referrer worker's referring script or null for the creator / 워커의 참조 스크립트. 생성자이면 null
         * @return verified source and response settings / 검증한 소스와 응답 설정
         * @throws IOException if fetching or validation fails / 가져오기나 검증 실패 시 */
        ScriptText fetchWorkerModule(ModuleRequest request, ModuleFetchOptions options, boolean entry, String referrer) throws IOException;
    }

    /**
     * Fetches a module script or a module that a module imports.
     * <p>
     * 모듈 스크립트나 모듈이 import 하는 모듈을 가져온다.
     *
     * @param url            the absolute URL / 절대 URL
     * @param useCredentials true to send cookies to every origin (<code>crossorigin="use-credentials"</code>), false to send them to the
     *                       page's own origin only / 모든 오리진에 쿠키를 보내려면 true(<code>crossorigin="use-credentials"</code>), 페이지 자신의
     *                       오리진에만 보내려면 false
     * @return the text and the final URL / 텍스트와 최종 URL
     * @throws IOException if the request fails, the server refuses the origin or the MIME type is not JavaScript / 요청이 실패하거나 서버가 오리진을
     *                     거부하거나 MIME 타입이 JavaScript 가 아니면
     */
    ScriptText fetchModule(String url, boolean useCredentials) throws IOException;
}
