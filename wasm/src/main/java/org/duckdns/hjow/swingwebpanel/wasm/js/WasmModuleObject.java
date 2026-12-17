package org.duckdns.hjow.swingwebpanel.wasm.js;

import org.duckdns.hjow.swingwebpanel.js.CloneSnapshot;
import org.duckdns.hjow.swingwebpanel.js.HostCloneException;
import org.duckdns.hjow.swingwebpanel.js.CloneableHostObject;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.wasm.binary.ModuleReader;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValidatedModule;
import org.duckdns.hjow.swingwebpanel.wasm.validate.ModuleValidator;

/**
 * JS wrapper of a compiled {@code WebAssembly.Module} (WebAssembly JS Interface
 * §5.1). It keeps an internal copy of the binary and the validated module, so
 * later changes to the source buffer cannot affect it.
 * <p>
 * 컴파일한 {@code WebAssembly.Module} 의 JS 래퍼(WebAssembly JS Interface §5.1)이다.
 * 바이너리의 내부 사본과 검증한 모듈을 보관하므로 원본 버퍼가 나중에 바뀌어도 영향을
 * 받지 않는다.
 */
public final class WasmModuleObject extends JsObject implements CloneableHostObject {

    /** Internal copy of the module bytes. / 모듈 바이트의 내부 사본. */
    private final byte[] bytes;

    /** Decoded and validated module. / 해석·검증한 모듈. */
    private final ValidatedModule validated;

    /**
     * Creates a module wrapper.
     * 모듈 래퍼를 만든다.
     *
     * @param prototype prototype from {@code newTarget}
     * @param bytes     internal byte copy / 내부 바이트 사본
     * @param validated validated module / 검증한 모듈
     */
    public WasmModuleObject(JsObject prototype, byte[] bytes, ValidatedModule validated) {
        super(prototype);
        this.bytes = bytes.clone();
        this.validated = validated;
    }

    /**
     * Returns a copy of the stored binary.
     * 보관한 바이너리의 사본을 반환한다.
     *
     * @return module bytes / 모듈 바이트
     */
    public byte[] getBytes() {
        return bytes.clone();
    }

    /**
     * Returns the validated module used to create instances.
     * 인스턴스를 만들 때 쓰는 검증한 모듈을 반환한다.
     *
     * @return validated module / 검증한 모듈
     */
    public ValidatedModule getValidatedModule() {
        return validated;
    }

    /**
     * Creates a snapshot that re-decodes the stored bytes in the target realm
     * (WebAssembly Web API §3).
     * 대상 realm 에서 보관한 바이트를 다시 해석하는 스냅샷을 만든다
     * (WebAssembly Web API §3).
     *
     * @param realm source realm or null / 원본 realm 또는 null
     * @return the snapshot / 스냅샷
     */
    public CloneSnapshot createCloneSnapshot(JsRealm realm) {
        return new ModuleSnapshot(bytes.clone(), realm == null ? null : realm.getAgentCluster());
    }

    /**
     * Snapshot of one compiled module: the internal byte copy.
     * 컴파일한 모듈 하나의 스냅샷: 내부 바이트 사본.
     */
    private static final class ModuleSnapshot implements CloneSnapshot {
        /** Internal module bytes. / 내부 모듈 바이트. */
        private final byte[] bytes;

        /** Agent cluster of the source realm or null. / 원본 realm 의 에이전트 클러스터 또는 null. */
        private final Object agentCluster;

        /**
         * Creates the snapshot.
         * 스냅샷을 만든다.
         *
         * @param bytes module bytes / 모듈 바이트
         * @param agentCluster source agent cluster or null / 원본 에이전트 클러스터 또는 null
         */
        ModuleSnapshot(byte[] bytes, Object agentCluster) {
            this.bytes = bytes;
            this.agentCluster = agentCluster;
        }

        /**
         * Rebuilds a Module object in the target realm.
         * 대상 realm 에서 Module 객체를 다시 만든다.
         *
         * @param realm target realm / 대상 realm
         * @return the new Module object / 새 Module 객체
         */
        public JsValue restore(JsRealm realm) {
            if (agentCluster != null && realm.getAgentCluster() != agentCluster) {
                // 모듈은 같은 에이전트 클러스터 안에서만 주고받을 수 있다.
                throw new HostCloneException("WebAssembly.Module cannot be received in another agent cluster");
            }
            JsObject global = realm.getGlobalObject();
            JsObject namespace = (JsObject) global.get(WasmNamespace.NAME, global);
            JsObject constructor = (JsObject) namespace.get("Module", namespace);
            JsObject prototype = (JsObject) constructor.get("prototype", constructor);
            ValidatedModule restored = ModuleValidator.validate(new ModuleReader(bytes).readModule());
            return new WasmModuleObject(prototype, bytes, restored);
        }
    }
}
