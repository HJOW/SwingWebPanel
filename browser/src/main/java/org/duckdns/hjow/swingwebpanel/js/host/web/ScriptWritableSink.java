package org.duckdns.hjow.swingwebpanel.js.host.web;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;

/**
 * Calls the script hooks of a default writable stream underlying sink.
 * <p>
 * 기본 쓰기 스트림 하위 싱크의 스크립트 콜백을 실행한다.
 */
final class ScriptWritableSink implements WritableStreamObject.Sink {
    /** Receiver of the callbacks. / 콜백의 수신 객체. */
    private final JsValue underlying;
    /** Start hook. / 시작 콜백. */
    private final JsValue start;
    /** Write hook. / 쓰기 콜백. */
    private final JsValue write;
    /** Close hook. / 닫기 콜백. */
    private final JsValue close;
    /** Abort hook. / 중단 콜백. */
    private final JsValue abort;
    /** Controller passed to the start and write hooks. / start와 write 콜백에 전달하는 컨트롤러. */
    private final JsObject controller;

    /** Creates a callback sink. / 콜백 싱크를 만든다.
     * @param underlying callback receiver / 콜백 수신 객체
     * @param controller sink controller / 싱크 컨트롤러
     * @param start start hook / 시작 콜백
     * @param write write hook / 쓰기 콜백
     * @param close close hook / 닫기 콜백
     * @param abort abort hook / 중단 콜백 */
    ScriptWritableSink(JsValue underlying, JsObject controller, JsValue start, JsValue write, JsValue close, JsValue abort) {
        this.underlying = underlying;
        this.controller = controller;
        this.start = start;
        this.write = write;
        this.close = close;
        this.abort = abort;
    }

    /** Calls start. / start를 부른다. */
    public JsValue start() {
        return start.isUndefined() ? Js.UNDEFINED : Ops.call(start, underlying, new JsValue[] { controller });
    }

    /** Calls write. / write를 부른다. */
    public JsValue write(JsValue chunk) {
        return write.isUndefined() ? Js.UNDEFINED : Ops.call(write, underlying, new JsValue[] { chunk, controller });
    }

    /** Calls close. / close를 부른다. */
    public JsValue close() {
        return close.isUndefined() ? Js.UNDEFINED : Ops.call(close, underlying, new JsValue[0]);
    }

    /** Calls abort. / abort를 부른다. */
    public JsValue abort(JsValue reason) {
        return abort.isUndefined() ? Js.UNDEFINED : Ops.call(abort, underlying, new JsValue[] { reason });
    }
}
