package org.duckdns.hjow.swingwebpanel.js.worker;

import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Exercises canvas transfers without requiring hardware. / 하드웨어와 무관하게 캔버스 전달을 검증한다. */
public final class WorkerCanvasTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public WorkerCanvasTest() { }

    /** Checks frame order, cancellation and timestamps without a graphics device.
     * 그래픽 장치 없이 프레임 순서와 취소, 시각을 확인한다.
     * @throws Exception on load errors / 로딩 오류 시 */
    public void testWorkerCanvasAnimationFrames() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/frames.js", WorkerTestSupport.js("var a=[],t,id,start=performance.now();"
                    + "try{requestAnimationFrame(null)}catch(e){a.push(e.name)}"
                    + "requestAnimationFrame(function(s){t=s;a.push(t>=start);cancelAnimationFrame(id);"
                    + "requestAnimationFrame(function(u){a.push(u>t,u<=performance.now());postMessage(a.join(','))})});"
                    + "id=requestAnimationFrame(function(){a.push('cancelled')});"
                    + "requestAnimationFrame(function(s){a.push(s===t)})"));
            server.routeFixed("/page", TestHttpServer.Response.html("<script>var w=new Worker('/frames.js');"
                    + "w.onmessage=function(e){sessionStorage.frames=e.data;w.terminate()}</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            Check.equal("TypeError,true,true,true,true", WorkerTestSupport.await(panel, "frames"), "frame batches");
        } finally {
            panel.disposeKeepingStorage();
            server.stop();
        }
    }

    /** Verifies bitmap transfer, getter revalidation and identity in the worker.
     * 워커 비트맵 전달, 접근자 실행 후 재검증과 객체 동일성을 확인한다.
     * @throws Exception on load errors / 로딩 오류 시 */
    public void testWorkerCanvasBitmapTransfer() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/bitmap.js", WorkerTestSupport.js("onmessage=function(e){var b=e.data.b;"
                    + "postMessage({b:b,same:b===e.data.x,ports:e.ports.length},[b]);postMessage(b.width)}"));
            server.routeFixed("/page", TestHttpServer.Response.html("<script>var w=new Worker('/bitmap.js');"
                    + "function attempt(v,t){try{w.postMessage(v,t);return 'sent'}catch(e){return e.name}}"
                    + "var c=new OffscreenCanvas(3,2),g=c.getContext('2d');g.fillStyle='red';g.fillRect(0,0,3,2);"
                    + "var b=c.transferToImageBitmap(),a=c.transferToImageBitmap(),buf=new ArrayBuffer(7);"
                    + "var obj={get p(){a.close();return 1}},v=[attempt(b,[b,b]),attempt(obj,[buf,b,a]),"
                    + "buf.byteLength,b.width,attempt(a,[a])];"
                    + "w.onmessage=function(e){if(typeof e.data==='number'){sessionStorage.done='w'+e.data;w.terminate();return}"
                    + "var r=e.data.b;g.drawImage(r,0,0);sessionStorage.pixels=[r instanceof ImageBitmap,r.width,r.height,"
                    + "e.data.same,e.data.ports,e.ports.length,g.getImageData(1,1,1,1).data[0]].join(',')};"
                    + "v.push(attempt({b:b,x:b},[b]),b.width,attempt(b,[b]));sessionStorage.errors=v.join(',')</script>"));
            server.start();
            panel.setPage(server.url("/page"));
            Check.equal("DataCloneError,DataCloneError,7,3,DataCloneError,sent,0,DataCloneError",
                    WorkerTestSupport.await(panel, "errors"), "sender and atomic validation");
            Check.equal("true,3,2,true,0,0,255", WorkerTestSupport.await(panel, "pixels"), "returned bitmap pixels");
            Check.equal("w0", WorkerTestSupport.await(panel, "done"), "worker detached");
        } finally {
            panel.disposeKeepingStorage();
            server.stop();
        }
    }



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
