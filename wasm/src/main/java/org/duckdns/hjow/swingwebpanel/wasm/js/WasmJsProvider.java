package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.OptionalGlobalProvider;

/**
 * Installs the WebAssembly JavaScript namespace into a realm when the optional
 * module is on the class path. The engine names this class in
 * {@code JsRealm.DEFAULT_OPTIONAL_PROVIDER}.
 * <p>
 * 선택 모듈이 클래스패스에 있을 때 realm 에 WebAssembly JavaScript 네임스페이스를
 * 설치한다. 엔진은 {@code JsRealm.DEFAULT_OPTIONAL_PROVIDER} 에서 이 클래스를 지목한다.
 */
public final class WasmJsProvider implements OptionalGlobalProvider {

    /**
     * Creates the provider through the reflective entry point.
     * 리플렉션 진입점을 통해 공급자를 만든다.
     */
    public WasmJsProvider() {
    }

    /**
     * Installs the namespace into the realm.
     * realm 에 네임스페이스를 설치한다.
     *
     * @param realm target realm / 대상 realm
     */
    public void install(JsRealm realm) {
        WasmNamespace.install(realm);
    }
}
