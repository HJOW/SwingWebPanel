package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.ModuleInstance;

/**
 * JS wrapper of an instantiated {@code WebAssembly.Instance} (WebAssembly JS
 * Interface §5.2): the runtime module instance, its exports object and the
 * agent that owns the wrappers.
 * <p>
 * 인스턴스화한 {@code WebAssembly.Instance} 의 JS 래퍼(WebAssembly JS Interface
 * §5.2)이다. 실행 모듈 인스턴스, 내보내기 객체, 래퍼를 소유한 에이전트를 가진다.
 */
public final class WasmInstanceObject extends JsObject {

    /** Runtime module instance. / 실행 모듈 인스턴스. */
    private final ModuleInstance instance;

    /** Exports object created once at instantiation. / 인스턴스화 때 한 번 만든 내보내기 객체. */
    private final JsObject exports;

    /** Agent owning the wrappers. / 래퍼를 소유한 에이전트. */
    private final WasmAgent agent;

    /**
     * Creates an instance wrapper.
     * 인스턴스 래퍼를 만든다.
     *
     * @param prototype prototype from {@code newTarget}
     * @param instance  runtime module instance / 실행 모듈 인스턴스
     * @param exports   exports object / 내보내기 객체
     * @param agent     owning agent / 소유 에이전트
     */
    public WasmInstanceObject(JsObject prototype, ModuleInstance instance, JsObject exports, WasmAgent agent) {
        super(prototype);
        this.instance = instance;
        this.exports = exports;
        this.agent = agent;
    }

    /**
     * Returns the runtime module instance.
     * 실행 모듈 인스턴스를 반환한다.
     *
     * @return module instance / 모듈 인스턴스
     */
    public ModuleInstance getInstance() {
        return instance;
    }

    /**
     * Returns the exports object.
     * 내보내기 객체를 반환한다.
     *
     * @return exports / 내보내기
     */
    public JsObject getExports() {
        return exports;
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
