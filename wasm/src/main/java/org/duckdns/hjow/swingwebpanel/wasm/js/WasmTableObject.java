package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.TableInstance;

/**
 * JS wrapper of {@code WebAssembly.Table} (WebAssembly JS Interface §5.4):
 * the Core table and the agent that owns the wrappers.
 * <p>
 * {@code WebAssembly.Table} 의 JS 래퍼(WebAssembly JS Interface §5.4)이다.
 * Core 테이블과 래퍼를 소유한 에이전트를 가진다.
 */
public final class WasmTableObject extends JsObject {

    /** Agent owning the wrapper. / 래퍼를 소유한 에이전트. */
    private final WasmAgent agent;

    /** Core table. / Core 테이블. */
    private final TableInstance table;

    /**
     * Creates a table wrapper.
     * 테이블 래퍼를 만든다.
     *
     * @param prototype Table.prototype of the realm / realm 의 Table.prototype
     * @param agent     owning agent / 소유 에이전트
     * @param table     Core table / Core 테이블
     */
    public WasmTableObject(JsObject prototype, WasmAgent agent, TableInstance table) {
        super(prototype);
        this.agent = agent;
        this.table = table;
        table.setEmbedderObject(this);
    }

    /**
     * Returns the Core table.
     * Core 테이블을 반환한다.
     *
     * @return table / 테이블
     */
    public TableInstance getTable() {
        return table;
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
