package org.duckdns.hjow.swingwebpanel.js.worker;

import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Exercises canvas transfers without requiring hardware. / 하드웨어와 무관하게 캔버스 전달을 검증한다. */
public final class WorkerCanvasTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public WorkerCanvasTest() { }

    /** Checks revalidation, detachment, return transfer and port ordering.
     * 재검증, 분리, 반환 전달과 포트 순서를 확인한다.
     * @throws Exception on load errors / 로딩 오류 시 */
    public void testWorkerCanvasTransfer() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/w.js", WorkerTestSupport.js("onmessage=function(e){var c=e.data.c;"
                    + "postMessage({out:c,ports:e.ports.length,same:c===e.data.other},[c])}"));
            server.routeFixed("/page", TestHttpServer.Response.html("<script>var w=new Worker('/w.js');"
                    + "function attempt(v,t){try{w.postMessage(v,t);return 'sent'}catch(e){return e.name}}"
                    + "var a=new OffscreenCanvas(4,5),b=new OffscreenCanvas(9,3),buf=new ArrayBuffer(11);"
                    + "var checks=[attempt(a,[a,a]),attempt(a,[]),attempt({a:a,f:function(){}},[a])];"
                    + "var obj={get x(){b.getContext('2d');return b}};checks.push(attempt(obj,[buf,a,b]),buf.byteLength,b.width);"
                    + "checks.push(attempt(b,[b]),a.width);sessionStorage.errors=checks.join(',');"
                    + "w.onmessage=function(e){var c=e.data.out;sessionStorage.returned=[a.width,c.width,c.height,"
                    + "!!c.getContext('2d'),e.ports.length,e.data.ports,e.data.same].join(',');w.terminate()};"
                    + "var pair=new MessageChannel();w.postMessage({c:a,other:a},[a,pair.port1])</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            Check.equal("DataCloneError,DataCloneError,DataCloneError,InvalidStateError,11,9,InvalidStateError,4",
                    WorkerTestSupport.await(panel, "errors"), "atomic validation");
            Check.equal("0,4,5,true,0,1,true", WorkerTestSupport.await(panel, "returned"), "returned canvas");
        } finally {
            panel.disposeKeepingStorage();
            server.stop();
        }
    }
}
