package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.GlobalInstance;

/**
 * JS wrapper of {@code WebAssembly.Global} (WebAssembly JS Interface §5.5):
 * the Core global cell and the agent that owns the wrappers.
 * <p>
 * {@code WebAssembly.Global} 의 JS 래퍼(WebAssembly JS Interface §5.5)이다.
 * Core 전역 셀과 래퍼를 소유한 에이전트를 가진다.
 */
public final class WasmGlobalObject extends JsObject {

    /** Agent owning the wrapper. / 래퍼를 소유한 에이전트. */
    private final WasmAgent agent;

    /** Core global. / Core 전역. */
    private final GlobalInstance global;

    /**
     * Creates a global wrapper.
     * 전역 래퍼를 만든다.
     *
     * @param prototype Global.prototype of the realm / realm 의 Global.prototype
     * @param agent     owning agent / 소유 에이전트
     * @param global    Core global / Core 전역
     */
    public WasmGlobalObject(JsObject prototype, WasmAgent agent, GlobalInstance global) {
        super(prototype);
        this.agent = agent;
        this.global = global;
        global.setEmbedderObject(this);
    }

    /**
     * Returns the Core global.
     * Core 전역을 반환한다.
     *
     * @return global / 전역
     */
    public GlobalInstance getGlobal() {
        return global;
    }

    /**
     * Returns the owning agent.
     * 소유 에이전트를 반환한다.
     *
     * @return agent / 에이전트
     */
    public WasmAgent getAgent() {
        return agent;
    }
}
