package org.duckdns.hjow.swingwebpanel.js.worker;

import java.util.Locale;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.UrlUtil;

/** Checks the Service Worker registration URLs and response-defined maximum scope. / Service Worker 등록 URL과 응답이 정한 최대 스코프를 검사한다. */
final class ServiceWorkerScopePolicy {
    /** Target origin shared by a client, worker script and worker scope. / 클라이언트와 Worker 스크립트, 스코프가 공유하는 대상 오리진. */
    final Origin origin;
    /** Resolved script address without a fragment. / 프래그먼트를 제거한 해석 스크립트 주소. */
    final String script;
    /** Resolved scope address without a fragment. / 프래그먼트를 제거한 해석 스코프 주소. */
    final String scope;

    /** Records resolved and validated registration addresses. / 해석하고 검증한 등록 주소를 기록한다. */
    private ServiceWorkerScopePolicy(Origin origin, String script, String scope) {
        this.origin = origin;
        this.script = script;
        this.scope = scope;
    }

    /** Resolves both addresses from the client base with the standard script-directory default. / 클라이언트 기준 주소와 표준 스크립트 디렉터리 기본값으로 두 주소를 해석한다. */
    static ServiceWorkerScopePolicy resolve(Origin origin, String base, String scriptInput, String scopeInput) {
        if (origin == null || !origin.isPotentiallyTrustworthy() || origin.isOpaque()) {
            throw new Rejection("SecurityError", "The client origin does not support Service Worker registration");
        }
        String script = resolveHttp(base, scriptInput);
        String scope = scopeInput == null ? resolveHttp(script, "./") : resolveHttp(base, scopeInput);
        if (!origin.isSameOrigin(Origin.of(script)) || !origin.isSameOrigin(Origin.of(scope))) {
            throw new Rejection("SecurityError", "The script and scope must match the client origin");
        }
        return new ServiceWorkerScopePolicy(origin, script, scope);
    }

    /** Checks the final script response and the Service-Worker-Allowed path. / 스크립트 최종 응답과 Service-Worker-Allowed 경로를 검사한다. */
    void checkResponse(String finalUrl, String allowed, boolean redirected) {
        if (redirected || finalUrl == null || !UrlUtil.stripFragment(finalUrl).equals(script)) {
            throw new Rejection("SecurityError", "Service Worker script redirects are not allowed");
        }
        String maximum;
        try {
            maximum = resolveHttp(script, allowed == null ? "./" : allowed);
        } catch (Rejection malformed) {
            throw new Rejection("SecurityError", "Invalid Service-Worker-Allowed scope");
        }
        String scopePath = UrlUtil.parse(scope).path;
        String maximumPath = UrlUtil.parse(maximum).path;
        if (!origin.isSameOrigin(Origin.of(maximum)) || !scopePath.startsWith(maximumPath)) {
            throw new Rejection("SecurityError", "The requested Service Worker scope is outside the allowed path");
        }
    }

    /** Tests whether a URL belongs to this registration under the same-origin scope-prefix rule. / 같은 오리진 스코프 접두어 규칙에서 URL이 이 등록에 속하는지 검사한다. */
    boolean covers(String client) {
        String url;
        try {
            url = UrlUtil.stripFragment(UrlUtil.normalize(client));
        } catch (IllegalArgumentException malformed) {
            return false;
        }
        return origin.isSameOrigin(Origin.of(url)) && url.startsWith(scope);
    }

    /** Resolves a worker script or scope as HTTP(S) without encoded path delimiters. / Worker 스크립트 또는 스코프를 경로 구분자의 인코딩이 없는 HTTP(S) 주소로 해석한다. */
    private static String resolveHttp(String base, String address) {
        String resolved;
        try {
            resolved = UrlUtil.stripFragment(UrlUtil.resolve(base, address));
        } catch (IllegalArgumentException malformed) {
            throw new Rejection("TypeError", "Invalid Service Worker URL");
        }
        UrlUtil.Parts parts = UrlUtil.parse(resolved);
        if (!"http".equals(parts.scheme) && !"https".equals(parts.scheme)) {
            throw new Rejection("TypeError", "Service Worker registration requires an HTTP(S) URL");
        }
        String path = parts.path.toLowerCase(Locale.ENGLISH);
        if (path.indexOf("%2f") >= 0 || path.indexOf("%5c") >= 0) {
            throw new Rejection("TypeError", "Encoded slash characters are not allowed in the Service Worker path");
        }
        return resolved;
    }

    /** Registration failure carrying the error name to present to script. / 스크립트에 표시할 오류 이름을 가진 등록 실패. */
    static final class Rejection extends RuntimeException {
        /** Serialization version. / 직렬화 버전. */
        private static final long serialVersionUID = 1L;
        /** Web API error name. / 웹 API 오류 이름. */
        final String name;

        /** Creates a Web API registration error. / 웹 API 등록 오류를 만든다. */
        Rejection(String name, String message) {
            super(message);
            this.name = name;
        }
    }
}
