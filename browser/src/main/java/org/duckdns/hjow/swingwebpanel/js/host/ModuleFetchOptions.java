package org.duckdns.hjow.swingwebpanel.js.host;

import org.duckdns.hjow.swingwebpanel.net.ContentSecurityPolicy;
import org.duckdns.hjow.swingwebpanel.net.ReferrerPolicy;

/** Module fetch settings captured when the document prepares a script. / 문서가 스크립트를 준비할 때 확보한 모듈 가져오기 설정. */
public final class ModuleFetchOptions {
    /** Credentials mode for the module request. / 모듈 요청의 자격 증명 모드. */
    private final ModuleScriptSource.Credentials credentials;
    /** CSP nonce metadata, if present. / CSP nonce 메타데이터. 있으면 사용한다. */
    private final String nonce;
    /** Whether the parser prepared the script. / 파서가 스크립트를 준비했는지 여부. */
    private final boolean parserInserted;
    /** Document policy at preparation time. / 준비 시점의 문서 정책. */
    private final ContentSecurityPolicy policy;
    /** Referrer policy established by the script or response. / 스크립트 또는 응답이 정한 참조 정책. */
    private final String referrerPolicy;
    /** Listener for violations that belong to a worker. / 워커에 속하는 위반의 리스너. */
    private final ContentSecurityPolicy.ViolationListener workerViolations;

    /** Stores the original module preparation settings. / 원래 모듈 준비 설정을 보관한다.
     * @param credentials selected credentials mode / 선택한 자격 증명 모드
     * @param nonce nonce metadata or null / nonce 메타데이터 또는 null
     * @param parserInserted whether the parser prepared the script / 파서가 스크립트를 준비했는지 여부
     * @param policy captured document policy or null / 확보한 문서 정책 또는 null
     * @param referrerPolicy declared or inherited referrer policy / 선언했거나 물려받은 참조 정책 */
    public ModuleFetchOptions(ModuleScriptSource.Credentials credentials, String nonce, boolean parserInserted, ContentSecurityPolicy policy,
            String referrerPolicy) {
        this(credentials, nonce, parserInserted, policy, referrerPolicy, null);
    }

    /** Preserves settings and the worker reporting context when preparing a request.
     * 요청을 준비할 때 설정과 워커 보고 문맥을 보존한다.
     * @param credentials selected credentials mode / 선택한 자격 증명 모드
     * @param nonce CSP nonce or null / CSP nonce 또는 null
     * @param parserInserted whether the parser prepared the script / 파서가 스크립트를 준비했는지 여부
     * @param policy selected CSP or null / 선택한 CSP 또는 null
     * @param referrerPolicy effective referrer policy / 유효 참조 정책
     * @param workerViolations worker listener or null / 워커 리스너 또는 null */
    private ModuleFetchOptions(ModuleScriptSource.Credentials credentials, String nonce, boolean parserInserted, ContentSecurityPolicy policy,
            String referrerPolicy, ContentSecurityPolicy.ViolationListener workerViolations) {
        this.credentials = credentials;
        this.nonce = nonce;
        this.parserInserted = parserInserted;
        this.policy = policy;
        this.referrerPolicy = ReferrerPolicy.keyword(referrerPolicy);
        this.workerViolations = workerViolations;
    }

    /** Returns the selected request credentials mode. / 선택한 요청의 자격 증명 모드를 반환한다.
     * @return credentials mode / 자격 증명 모드 */
    public ModuleScriptSource.Credentials getCredentials() {
        return credentials;
    }

    /** Returns the module's nonce metadata. / 모듈의 nonce 메타데이터를 반환한다.
     * @return nonce or null / nonce 또는 null */
    public String getNonce() {
        return nonce;
    }

    /** Returns the module's parser metadata. / 모듈의 파서 메타데이터를 반환한다.
     * @return true for parser insertion / 파서 삽입이면 true */
    public boolean isParserInserted() {
        return parserInserted;
    }

    /** Returns the policy that was captured for this module request. / 모듈 요청을 위해 확보한 정책을 반환한다.
     * @return document policy or null / 문서 정책 또는 null */
    public ContentSecurityPolicy getPolicy() {
        return policy;
    }

    /** Captures the current document policy for a newly requested dynamic import. / 새로 요청한 동적 가져오기에 현재 문서 정책을 확보한다.
     * @param current active policy or null / 활성 정책 또는 null
     * @return module settings for the new request / 새 요청의 모듈 설정 */
    ModuleFetchOptions withPolicy(ContentSecurityPolicy current) {
        return policy == current ? this : new ModuleFetchOptions(credentials, nonce, parserInserted, current, referrerPolicy, workerViolations);
    }

    /** Returns the selected referrer policy. / 선택한 참조 정책을 반환한다.
     * @return policy keyword or empty default / 정책 키워드 또는 빈 기본값 */
    public String getReferrerPolicy() {
        return referrerPolicy;
    }

    /** Applies a module response's effective referrer policy to its descendant fetch. / 모듈 응답의 유효 참조 정책을 의존 가져오기에 적용한다.
     * @param value effective referrer policy / 유효 참조 정책
     * @return options with the selected policy / 선택한 정책을 보관한 설정 */
    public ModuleFetchOptions withReferrerPolicy(String value) {
        return referrerPolicy.equals(value) ? this : new ModuleFetchOptions(credentials, nonce, parserInserted, policy, value, workerViolations);
    }

    /** Captures the worker's listener for a script request. / 스크립트 요청에 워커 리스너를 확보한다.
     * @param listener worker listener or null / 워커 리스너 또는 null
     * @return settings for the request / 요청에 사용할 설정 */
    public ModuleFetchOptions withWorkerViolations(ContentSecurityPolicy.ViolationListener listener) {
        return workerViolations == listener ? this : new ModuleFetchOptions(credentials, nonce, parserInserted, policy, referrerPolicy, listener);
    }

    /** Returns the worker reporting listener, if supplied. / 지정한 워커 보고 리스너를 반환한다.
     * @return worker listener or null / 워커 리스너 또는 null */
    public ContentSecurityPolicy.ViolationListener getWorkerViolations() {
        return workerViolations;
    }
}
