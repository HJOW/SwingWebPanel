package org.duckdns.hjow.swingwebpanel.core;

import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.js.worker.WorkerTestSupport;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Exercises Web Crypto on the browser and worker task queues. / 브라우저와 워커의 작업 큐에서 Web Crypto를 검증한다. */
public class CryptoIntegrationTest {
    /** Creates the integration suite. / 통합 시험을 만든다. */
    public CryptoIntegrationTest() {
    }

    /** Probes digest input snapshots, SHA results and asynchronous errors. / 다이제스트 입력 복사, SHA 결과, 비동기 오류를 검증한다. */
    public void testDigestFromSecureWindow() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/page", TestHttpServer.Response.html(WorkerTestSupport.page(
                    "function hex(buffer){return Array.from(new Uint8Array(buffer), x=>('0'+x.toString(16)).slice(-2)).join('');}"
                    + "var data=new Uint8Array([1,97,98,99,2]),view=new DataView(data.buffer,1,3),subtle=crypto.subtle;"
                    + "var started=['sha-1','Sha-256','SHA-384','SHA-512'].map(name=>subtle.digest({name},view));"
                    + "data.fill(0);var log=['sync'];"
                    + "Promise.resolve().then(()=>log.push('microtask'));"
                    + "Promise.all(started).then(values=>{put('digests',values.map(hex).join('|'));put('order',log.join('|'));});"
                    + "var names=[subtle.digest('SHA-9',view),subtle.digest({},view),subtle.digest('SHA-256',[]),"
                    + "SubtleCrypto.prototype.digest.call({},'SHA-256',view),subtle.digest('SHA-256')];"
                    + "Promise.all(names.map(p=>p.then(()=>'-',e=>e.name))).then(values=>put('errors',values.join('|')));")));
            server.start();
            panel.setPage(server.url("/page"));
            Check.equal("a9993e364706816aba3e25717850c26c9cd0d89d|"
                    + "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad|"
                    + "cb00753f45a35e8bb5a03d699ac65007272c32ab0eded1631a8b605a43ff5bed8086072ba1e7cc2358baeca134c825a7|"
                    + "ddaf35a193617abacc417349ae20413112e6fa4e89a97ea20a9eeee64b55d39a"
                    + "2192992a274fc1a836ba3c23a3feebbd454d4423643ce80e2a9ac94fa54ca49f",
                    WorkerTestSupport.await(panel, "digests"), "known SHA digests of the DataView bytes");
            Check.equal("sync|microtask", WorkerTestSupport.await(panel, "order"), "crypto settlement follows the script checkpoint");
            Check.equal("NotSupportedError|TypeError|TypeError|TypeError|TypeError",
                    WorkerTestSupport.await(panel, "errors"), "error conditions as Promise rejections");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Confirms that a dedicated worker can complete a digest within its own realm. / 전용 워커가 자기 렐름 안에서 다이제스트를 완료하는지 확인한다. */
    public void testDigestFromSecureWorker() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/worker.js", WorkerTestSupport.js(
                    "crypto.subtle.digest('SHA-256',new Uint8Array([97,98,99])).then(buffer=>"
                    + "postMessage([crypto instanceof Crypto,crypto.subtle instanceof SubtleCrypto,"
                    + "buffer instanceof ArrayBuffer,new Uint8Array(buffer)[0]].join('|')));"));
            server.routeFixed("/page", TestHttpServer.Response.html(WorkerTestSupport.page(
                    "var worker=new Worker('/worker.js');worker.onmessage=e=>put('worker',e.data);"
                    + "worker.onerror=e=>put('worker','error:'+e.message);")));
            server.start();
            panel.setPage(server.url("/page"));
            Check.equal("true|true|true|186", WorkerTestSupport.await(panel, "worker"), "worker realm digest");
        } finally {
            panel.dispose();
            server.stop();
        }
    }
}
