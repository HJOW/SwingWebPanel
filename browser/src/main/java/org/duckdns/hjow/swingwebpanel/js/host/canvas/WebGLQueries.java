package org.duckdns.hjow.swingwebpanel.js.host.canvas;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;

/** Owns asynchronous device queries in one generation of a WebGL 2 context.
 * WebGL 2 문맥의 한 세대에 속한 비동기 장치 질의를 관리한다. */
final class WebGLQueries {
    /** Context owning the device. / 장치를 소유한 문맥이다. */
    private final WebGLContext gl;
    /** Task queue for this script environment. / 스크립트 환경의 작업 큐다. */
    private final CanvasHost host;
    /** Occlusion and transform feedback use independent slots. / 가시성과 변환 피드백은 독립된 슬롯을 쓴다. */
    private final Query[] active = new Query[2];
    /** Live device names. / 활성 장치 이름 수다. */
    private int count;

    /** Common task-bound state of an asynchronous result. / 작업 경계를 지키는 비동기 결과 상태다. */
    static class Pending extends JsObject {
        /** Namespace generation. / 이름 공간 세대다. */
        final WebGLQueries owner;
        /** Private device handle. / 비공개 장치 핸들이다. */
        int id;
        /** Whether the current result is final. / 현재 결과의 확정 여부다. */
        boolean ready;
        /** Scheduled gate for the next availability check. / 다음 가용성 검사를 허용할 예약 작업이다. */
        volatile Runnable gate;

        /** Initializes the device and script identities. / 장치와 스크립트의 식별값을 초기화한다.
         * @param owner namespace / 이름 공간
         * @param proto script prototype / 스크립트 프로토타입
         * @param id device handle / 장치 핸들 */
        Pending(WebGLQueries owner, JsObject proto, int id) {
            super(proto);
            this.owner = owner;
            this.id = id;
        }

        /** Defers the next poll until the current task has finished.
         * 현재 작업이 끝날 때까지 다음 장치 조회를 미룬다. */
        void defer() {
            ready = false;
            gate = new Runnable() {
                /** Ignores a stale task after reuse. / 재사용 뒤 이전 작업을 무시한다. */
                public void run() { if (gate == this) gate = null; }
            };
            if (owner.host.isDisposed()) return;
            try {
                owner.host.postCanvasTask(gate);
            } catch (RuntimeException closing) {
                // 종료 중인 큐에는 장치 접근을 다시 예약하지 않는다.
            }
        }
    }

    /** An ordered fence in the current command stream. / 현재 명령열의 순서가 있는 동기화 지점이다. */
    static final class Sync extends Pending {
        /** Stores an opaque slot, never the device pointer. / 장치 포인터를 노출하지 않고 슬롯만 보관한다.
         * @param owner namespace / 이름 공간
         * @param proto prototype / 프로토타입
         * @param id slot / 슬롯 */
        Sync(WebGLQueries owner, JsObject proto, int id) { super(owner, proto, id); }

        /** Polls at most once per task until completion. / 완료까지 작업당 최대 한 번 조회한다.
         * @param flags flush flag / 제출 플래그
         * @return client wait result / 클라이언트 대기 결과 */
        int poll(int flags) {
            if (ready) return 0x911a;
            // 생성 때 이미 제출했으므로 같은 작업 중에는 다시 장치를 확인할 필요가 없다.
            if (gate != null) return 0x911b;
            int value = owner.gl.object(158, id, flags, null);
            if (value == 0x911b) defer();
            else if (value == 0x911a || value == 0x911c) ready = true;
            else return 0x911d;
            return value;
        }
    }

    /** Performs fence operations without blocking a script thread.
     * 스크립트 스레드를 막지 않고 동기화 명령을 수행한다.
     * @param bridge script environment / 스크립트 환경
     * @param name operation / 명령
     * @param args arguments / 인수
     * @return script result / 스크립트 결과 */
    JsValue sync(DomBridge bridge, String name, JsValue[] args) {
        if ("fenceSync".equals(name)) {
            int condition = Ops.toInt32(args[0]), flags = Ops.toInt32(args[1]);
            if (condition != 0x9117 || flags != 0) {
                gl.fail(condition != 0x9117 ? 0x500 : 0x501);
                return Js.NULL;
            }
            int id = gl.object(156, 0, 0, null);
            if (id == 0) return Js.NULL;
            Sync result = new Sync(this, bridge.getInterface("WebGLSync").getPrototype(), id);
            result.defer();
            return result;
        }
        boolean check = "isSync".equals(name), delete = "deleteSync".equals(name);
        boolean client = "clientWaitSync".equals(name), get = "getSyncParameter".equals(name);
        if (!(args[0] instanceof Sync)) {
            if (!args[0].isNullOrUndefined() || !check && !delete) throw JsException.typeError("Expected WebGLSync");
            return check ? Js.FALSE : Js.UNDEFINED;
        }
        Sync s = (Sync)args[0];
        if (check) return Js.bool(s.owner == this && s.id != 0);
        int key = delete ? 0 : Ops.toInt32(args[1]);
        double timeout = delete || get ? 0 : Ops.toInteger(args[2]);
        // Web IDL의 64비트 정수 변환을 적용한 뒤 슬롯을 다시 확인한다.
        if (Double.isInfinite(timeout)) timeout = 0;
        timeout %= 0x1.0p64;
        if (s.owner != this || s.id == 0 && !delete) {
            gl.fail(0x502);
            return get ? Js.NULL : client ? Js.num(0x911d) : Js.UNDEFINED;
        }
        if (delete) {
            if (s.id != 0) gl.object(157, s.id, 0, null);
            s.id = 0;
            s.gate = null;
        } else if (get) {
            switch (key) {
                case 0x9112: return Js.num(0x9116);
                case 0x9113: return Js.num(0x9117);
                case 0x9114:
                    if (s.poll(0) == 0x911d) return Js.NULL;
                    return Js.num(s.ready ? 0x9119 : 0x9118);
                case 0x9115: return Js.num(0);
                default: gl.fail(0x500); return Js.NULL;
            }
        } else if (client) {
            if ((key & ~1) != 0 || timeout != 0) {
                gl.fail(0x502);
                return Js.num(0x911d);
            }
            return Js.num(s.poll(key));
        } else if (key != 0 || timeout != -1) gl.fail(0x501);
        else gl.object(159, s.id, 0, null);
        return Js.UNDEFINED;
    }

    /** One occlusion or primitive count query. / 가시성 또는 기본 요소 수 질의 하나다. */
    static final class Query extends Pending {
        /** Initial query type until deletion. / 삭제할 때까지의 최초 질의 유형이다. */
        int target;
        /** Adjustment when points were captured in pairs. / 점을 쌍으로 기록한 경우의 보정량이다. */
        int correction;

        /** Creates an unused query name. / 사용 전 질의 이름을 만든다.
         * @param owner namespace / 이름 공간
         * @param proto prototype / 프로토타입
         * @param id device name / 장치 이름 */
        Query(WebGLQueries owner, JsObject proto, int id) { super(owner, proto, id); }
    }

    /** Starts a fresh namespace after creation or restoration.
     * 생성하거나 복원한 뒤 새 이름 공간을 시작한다.
     * @param gl owner / 소유자
     * @param host script task queue / 스크립트 작업 큐 */
    WebGLQueries(WebGLContext gl, CanvasHost host) {
        this.gl = gl;
        this.host = host;
    }

    /** Gets the query slot and validates the target. / 질의 슬롯을 구하고 대상을 확인한다.
     * @param target query target / 질의 대상
     * @return index or minus one / 번호 또는 -1 */
    private int slot(int target) {
        if (target == 0x8c88) return 1;
        if (target == 0x8c2f || target == 0x8d6a) return 0;
        gl.fail(0x500);
        return -1;
    }

    /** Ends a matching query before reading or discarding it. / 조회 또는 삭제하기 전에 일치하는 질의를 종료한다.
     * @param index active slot / 활성 슬롯
     * @param q query / 질의
     * @param publish defer a public result / 결과 공개를 예약할지 여부 */
    private void end(int index, Query q, boolean publish) {
        int[] v = { q.target, 0 };
        if (gl.vertex(154, v, null)) {
            active[index] = null;
            q.correction = v[0];
            if (publish) q.defer();
        }
    }

    /** Executes query commands. / 질의 명령을 실행한다.
     * @param bridge script environment / 스크립트 환경
     * @param name operation / 연산
     * @param args arguments / 인수
     * @return script result / 스크립트 결과 */
    JsValue call(DomBridge bridge, String name, JsValue[] args) {
        if ("createQuery".equals(name)) {
            if (count >= 4096) {
                gl.fail(0x505);
                return Js.NULL;
            }
            int id = gl.object(151, 0, 0, null);
            if (id == 0) return Js.NULL;
            count++;
            return new Query(this, bridge.getInterface("WebGLQuery").getPrototype(), id);
        }
        if ("getQuery".equals(name) || "endQuery".equals(name)) {
            int target = Ops.toInt32(args[0]), i = slot(target);
            if ("getQuery".equals(name)) {
                if (Ops.toInt32(args[1]) != 0x8865) gl.fail(0x500);
                else if (i >= 0 && active[i] != null && active[i].target == target) return active[i];
                return Js.NULL;
            }
            if (i >= 0) {
                if (active[i] == null || active[i].target != target) gl.fail(0x502);
                else end(i, active[i], true);
            }
            return Js.UNDEFINED;
        }
        boolean begin = "beginQuery".equals(name), check = "isQuery".equals(name), delete = "deleteQuery".equals(name);
        int target = begin ? Ops.toInt32(args[0]) : 0;
        JsValue value = args[begin ? 1 : 0];
        if (!(value instanceof Query) && (!value.isNullOrUndefined() || !check && !delete)) throw JsException.typeError("Expected WebGLQuery");
        Query q = value instanceof Query ? (Query)value : null;
        if (check) return Js.bool(q != null && q.owner == this && q.id != 0 && q.target != 0);
        if (q == null) return Js.UNDEFINED;
        if (q.owner != this || q.id == 0 && !delete) {
            gl.fail(0x502);
            return begin || delete ? Js.UNDEFINED : Js.NULL;
        }
        if (delete) {
            if (q.id == 0) return Js.UNDEFINED;
            // WebGL 2는 활성 질의 삭제 시 암묵적으로 종료한다.
            for (int i = 0; i < active.length; i++) if (active[i] == q) end(i, q, false);
            gl.object(152, q.id, 0, null);
            q.id = 0;
            q.gate = null;
            count--;
        } else if (begin) {
            int i = slot(target);
            if (i < 0) return Js.UNDEFINED;
            if (active[i] != null || q.target != 0 && q.target != target) gl.fail(0x502);
            else if (gl.vertex(153, new int[] { target, q.id }, null)) {
                q.target = target;
                active[i] = q;
            }
        } else {
            int key = Ops.toInt32(args[1]);
            if (key != 0x8866 && key != 0x8867) gl.fail(0x500);
            else if (q.target == 0 || active[slot(q.target)] == q) gl.fail(0x502);
            else {
                if (!q.ready && q.gate == null) {
                    q.ready = gl.object(155, q.id, 0x8867, null) != 0;
                    if (!q.ready) q.defer();
                }
                if (key == 0x8867) return Js.bool(q.ready);
                if (!q.ready) return Js.NULL;
                int result = gl.object(155, q.id, key, null);
                return Js.num((result + q.correction) & 0xffffffffL);
            }
            return Js.NULL;
        }
        return Js.UNDEFINED;
    }
}
