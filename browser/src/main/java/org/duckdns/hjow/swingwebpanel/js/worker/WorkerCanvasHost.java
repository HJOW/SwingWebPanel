package org.duckdns.hjow.swingwebpanel.js.worker;

import org.duckdns.hjow.swingwebpanel.css.cascade.StyleResolver;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.js.host.canvas.CanvasHost;
import org.duckdns.hjow.swingwebpanel.js.host.canvas.CanvasImage;

/** Supplies only the canvas services available in a worker realm.
 * 워커 영역에서 쓸 수 있는 캔버스 서비스만 제공한다. */
final class WorkerCanvasHost implements CanvasHost {
    /** Realm that owns new surfaces. / 새 표면을 소유한 영역이다. */
    private final WorkerScope scope;

    /** Connects the owner without exposing its document. / 문서를 노출하지 않고 소유자에 연결한다.
     * @param scope worker context / 워커 문맥 */
    WorkerCanvasHost(WorkerScope scope) { this.scope = scope; }

    /** Posts a task to this worker. / 이 워커에 작업을 예약한다.
     * @param task event task / 이벤트 작업 */
    public void postCanvasTask(Runnable task) { scope.post(task); }

    /** Checks permission at creation time. / 생성할 때 사용 권한을 확인한다.
     * @return current policy / 현재 정책 */
    public boolean graphicsEnabled() {
        return !isDisposed() && scope.getEnvironment().graphicsEnabled();
    }

    /** Returns the worker realm. / 워커 영역을 반환한다.
     * @return realm / 영역 */
    public JsRealm realm() { return scope.getRealm(); }

    /** Returns the worker's bindings. / 워커의 바인딩을 반환한다.
     * @return bridge / 브리지 */
    public DomBridge bridge() { return scope.getBridge(); }

    /** Workers have no document. / 워커에는 문서가 없다.
     * @return null in workers / 워커이면 null */
    public Document document() { return null; }

    /** Workers have no document styles. / 워커에는 문서 스타일이 없다.
     * @return null in workers / 워커이면 null */
    public StyleResolver styleResolver() { return null; }

    /** Rejects element input in workers. / 워커에서는 요소 입력을 거부한다.
     * @param img image element / 이미지 요소
     * @return null in workers / 워커이면 null */
    public CanvasImage imagePixels(Element img) { return null; }

    /** Rejects video elements in workers. / 워커에서는 영상 요소를 거부한다.
     * @param video video element / 영상 요소
     * @return null in workers / 워커이면 null */
    public CanvasImage videoPixels(Element video) { return null; }

    /** Transferred surfaces keep their own placeholder listener.
     * 전달받은 표면은 원래 요소의 알림 연결을 유지한다.
     * @param canvas placeholder / 자리표시 요소 */
    public void canvasChanged(Element canvas) { }

    /** Tests for termination. / 종료 여부를 확인한다.
     * @return termination state / 종료 여부 */
    public boolean isDisposed() { return scope.isTerminated(); }
}
