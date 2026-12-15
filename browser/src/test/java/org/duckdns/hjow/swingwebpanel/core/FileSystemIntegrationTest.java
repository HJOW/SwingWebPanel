package org.duckdns.hjow.swingwebpanel.core;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.storage.StorageEntry;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Exercises the opt-in legacy FileSystem API through real Swing pages and workers. / 실제 Swing 페이지와 Worker를 통해 선택 활성화하는 레거시 FileSystem API를 검증한다. */
public final class FileSystemIntegrationTest {
    /** Page helpers that expose asynchronous test results to the Java harness. / 비동기 검증 결과를 Java 하네스에 알리는 페이지 도우미. */
    private static final String REPORT = "<script>function report(v){sessionStorage.setItem('fs-test',String(v));}"
            + "function error(e){report('error:'+e.name+':'+e.message);}window.onerror=function(e){report('error:'+e);};</script>";

    /** Creates the test suite. / 검증 스위트를 만든다. */
    public FileSystemIntegrationTest() {
    }

    /** Checks async entry creation, File snapshots, reader batches and URL resolution. / 비동기 항목 생성, File 스냅샷, 디렉터리 읽기 묶음 및 URL 해석을 확인한다. */
    public void testAsyncVirtualEntries() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            server.routeFixed("/entries", TestHttpServer.Response.html(REPORT + "<script>var later=false,items=[];"
                    + "requestFileSystem(TEMPORARY,1024,function(fs){"
                    + "items.push(later,fs instanceof FileSystem,requestFileSystem===webkitRequestFileSystem);"
                    + "fs.root.getDirectory('work',{create:true},function(dir){"
                    + "dir.getFile('한글.txt',{create:true,exclusive:true},function(f){"
                    + "items.push(f instanceof FileSystemFileEntry,f.fullPath,f.filesystem===fs);"
                    + "var url=f.toURL();items.push(url.indexOf('%ED%95%9C%EA%B8%80.txt')>0);"
                    + "resolveLocalFileSystemURL(url,function(resolved){resolved.file(function(blob){"
                    + "items.push(blob instanceof File,blob.name,blob.size,blob.type);"
                    + "var reader=dir.createReader();reader.readEntries(function(entries){items.push(entries.length);"
                    + "reader.readEntries(function(empty){items.push(empty.length);"
                    + "navigator.getFileSystem().then(function(root){items.push(root===fs.root);"
                    + "f.getMetadata(function(m){items.push(m instanceof Metadata,m.modificationTime instanceof Date);"
                    + "resolveLocalFileSystemURL('filesystem:https://outside.example/temporary/work/',function(){report('unexpected');},"
                    + "function(e){items.push(e instanceof FileError,e.code===FileError.SECURITY_ERR,e.name);report(items.join('|'));});"
                    + "},error);},error);},error);},error);},error);},error);},error);},error);},error);later=true;</script>"));
            server.start();
            panel.setFileSystemApiEnabled(true);
            panel.setPage(server.url("/entries"));
            Check.equal("true|true|true|true|/work/한글.txt|true|true|true|한글.txt|0|text/plain|1|0|true|true|true|true|true|SecurityError",
                    await(panel), "the origin-private handles, callbacks and File snapshots are functional");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Verifies writer cursor, atomic bytes, events, abort and quota errors in a real page. / 실제 페이지에서 작성기 커서·원자적 바이트·이벤트·중단·용량 오류를 검증한다. */
    public void testFileWriterLifecycle() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            server.routeFixed("/writer", TestHttpServer.Response.html(REPORT + "<script>"
                    + "requestFileSystem(TEMPORARY,0,function(fs){fs.root.getFile('log.txt',{create:true},function(f){f.createWriter(function(w){"
                    + "var phase=0,checks=[w instanceof FileWriter,w instanceof EventTarget,w.readyState],events=[];"
                    + "['writestart','progress','write','abort','error','writeend'].forEach(function(name){w.addEventListener(name,function(e){"
                    + "events.push(name);if(name==='progress')checks.push(e.isTrusted,e.loaded,e.total);});});"
                    + "w.onwritestart=function(){if(phase===3)w.abort();};"
                    + "w.onwriteend=function(){checks.push(w.readyState,w.position,w.length);"
                    + "if(phase===0){phase=1;w.seek(-1);w.write(new Blob(['Z']));}"
                    + "else if(phase===1){phase=2;w.truncate(5);}"
                    + "else if(phase===2){phase=3;w.seek(0);w.write(new Blob(['bad']));}"
                    + "else if(phase===3){checks.push(w.error.name);phase=4;w.truncate(16777217);}"
                    + "else{checks.push(w.error.name);f.file(function(snapshot){snapshot.text().then(function(text){"
                    + "report(checks.join(',')+'|'+events.join(',')+'|'+JSON.stringify(text));},error);},error);}};"
                    + "w.write(new Blob(['abc']));checks.push(w.readyState===w.WRITING);"
                    + "try{w.seek(0);}catch(e){checks.push(e.name);}"
                    + "},error);},error);},error);</script>"));
            server.start();
            panel.setFileSystemApiEnabled(true);
            panel.setPage(server.url("/writer"));
            String expected = "true,true,0,true,InvalidStateError,true,3,3,2,3,3,true,1,1,2,3,3,2,3,5,2,0,5,AbortError,2,0,5,QuotaExceededError"
                    + "|writestart,progress,write,writeend,writestart,progress,write,writeend,writestart,write,writeend,"
                    + "writestart,abort,writeend,writestart,error,writeend|\"abZ\\u0000\\u0000\"";
            Check.equal(expected, await(panel), "writes progress in order, abort and quota preserve data, and the final bytes are correct");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Exercises synchronous volume, file and Blob operations in a dedicated worker. / 전용 Worker에서 동기 볼륨·파일·Blob 연산을 검증한다. */
    public void testSynchronousWorkerFiles() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        final CountDownLatch release = new CountDownLatch(1);
        try {
            server.routeFixed("/worker-wait", new TestHttpServer.Response(200).streamedBy(new TestHttpServer.Streamer() {
                /** Holds the response until the main thread revokes the permission. / 주 스레드가 권한을 해제할 때까지 응답을 대기한다. */
                public void produce(TestHttpServer.Sink sink) throws Exception {
                    release.await(10, TimeUnit.SECONDS);
                    sink.write("1");
                }
            }));
            server.routeFixed("/sync", TestHttpServer.Response.html(REPORT + "<script>var w=new Worker('/sync.js'),ready='';"
                    + "w.onerror=function(e){report('error:'+e.message);};w.onmessage=function(e){"
                    + "if(ready){report(ready+'|'+e.data);}else{ready=typeof requestFileSystemSync+'|'+e.data;"
                    + "fetch('/worker-wait').then(function(r){return r.text()}).then(function(){w.postMessage('continue');},error);}};</script>"));
            server.routeFixed("/sync.js", TestHttpServer.Response.ok("text/javascript; charset=UTF-8",
                    "var fs=webkitRequestFileSystemSync(PERSISTENT,50),dir=fs.root.getDirectory('dir',{create:true});"
                    + "var f=dir.getFile('file.txt',{create:true}),w=f.createWriter();w.write(new Blob(['abcd']));"
                    + "w.seek(-2);w.write(new Blob(['XY']));w.truncate(5);"
                    + "var moved=f.copyTo(dir,'copy.txt').moveTo(fs.root,'moved.txt');var u=webkitResolveLocalFileSystemSyncURL(moved.toURL());"
                    + "var reader=dir.createReader(),r=new FileReaderSync(),blob=u.file();"
                    + "postMessage([fs instanceof FileSystemSync,w instanceof FileWriterSync,u instanceof FileEntrySync,u.filesystem===fs,"
                    + "u.getParent()===fs.root,w.position,w.length,u.getMetadata().size,reader.readEntries().length,reader.readEntries().length,"
                    + "JSON.stringify(r.readAsText(blob)),r.readAsArrayBuffer(blob).byteLength].join('|'));"
                    + "onmessage=function(){var a='',b='',c='';try{requestFileSystemSync(PERSISTENT,0);}catch(e){a=e.name;}"
                    + "try{w.write(new Blob(['no']));}catch(e){b=e.name;}try{dir.getFile('forbidden',{create:true});}catch(e){c=e.name;}"
                    + "postMessage([a,b,c].join('|'));};"));
            server.start();
            panel.setFileSystemApiEnabled(true);
            panel.setPage(server.url("/sync"));
            long deadline = System.currentTimeMillis() + 10000;
            while (server.count("/worker-wait") == 0 && System.currentTimeMillis() < deadline) { // Worker가 파일을 작성하고 읽기까지 기다린다.
                Thread.sleep(10);
            }
            Check.equal(1, server.count("/worker-wait"), "the worker performed the synchronous file operations");
            panel.setFileSystemApiEnabled(false);
            release.countDown();
            Check.equal("undefined|true|true|true|true|true|4|5|5|1|0|\"abXY\\u0000\"|5|SecurityError|SecurityError|SecurityError",
                    await(panel), "synchronous file methods are Worker-only and recheck access on already acquired handles");
        } finally {
            release.countDown();
            panel.dispose();
            server.stop();
        }
    }

    /** Checks the persistent volume lifetime through navigation, refresh and explicit component cleanup. / 탐색·새로고침 및 명시적인 컴포넌트 정리에서 영속 볼륨의 수명을 확인한다. */
    public void testPersistentVolumeLifetime() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        SwingWebPanel replacement = new SwingWebPanel();
        try {
            server.routeFixed("/persist", TestHttpServer.Response.html(REPORT + "<script>requestFileSystem(PERSISTENT,50,function(fs){"
                    + "fs.root.getFile('saved.txt',{create:true},function(f){f.createWriter(function(w){"
                    + "w.onwriteend=function(){if(w.error)error(w.error);else report('stored');};w.write(new Blob(['persisted']));"
                    + "},error);},error);},error);</script>"));
            server.routeFixed("/lookup", TestHttpServer.Response.html(REPORT + "<script>requestFileSystem(PERSISTENT,0,function(fs){"
                    + "fs.root.getFile('saved.txt',{},function(f){f.file(function(b){b.text().then(function(t){"
                    + "var count=1+ +(sessionStorage.getItem('read-count')||0);sessionStorage.setItem('read-count',count);report(t+'|'+count);"
                    + "},error);},error);},function(e){report(e.name);});},error);</script>"));
            server.start();
            panel.setFileSystemApiEnabled(true);
            panel.setPage(server.url("/persist"));
            Check.equal("stored", await(panel), "the persistent volume accepted a write");
            panel.setPage(server.url("/lookup"));
            Check.equal("persisted|1", await(panel, "persisted|1"), "same-origin navigation preserves the file");
            panel.refresh(true);
            Check.equal("persisted|2", await(panel, "persisted|2"), "refresh preserves the file and reopens its volume");
            panel.clean();
            panel.setPage(server.url("/lookup"));
            Check.equal("NotFoundError", await(panel), "explicit clean clears the persistent volume while preserving the host policy");
            panel.setPage(server.url("/persist"));
            Check.equal("stored", await(panel, "stored"), "the volume can be allocated again after clean");
            panel.dispose();
            replacement.setFileSystemApiEnabled(true);
            replacement.setPage(server.url("/lookup"));
            Check.equal("NotFoundError", await(replacement), "a replacement component cannot recover data from a disposed component");
        } finally {
            panel.dispose();
            replacement.dispose();
            server.stop();
        }
    }

    /** Checks per-component exposure and the inherited frame and worker policy after reload. / 컴포넌트별 노출과 새로고침 후 프레임·Worker에 상속한 권한을 확인한다. */
    public void testExposureAcrossRefreshFramesAndWorkers() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel selected = new SwingWebPanel();
        SwingWebPanel other = new SwingWebPanel();
        try {
            server.routeFixed("/config", TestHttpServer.Response.html(REPORT + "<iframe id='frame' src='/frame'></iframe>"
                    + "<script>window.onload=function(){var own=[typeof requestFileSystem,typeof navigator.getFileSystem,"
                    + "typeof document.getElementById('frame').contentWindow.requestFileSystem];var w=new Worker('/worker.js');"
                    + "var load=1+ +(sessionStorage.getItem('fs-load')||0);sessionStorage.setItem('fs-load',load);"
                    + "w.onmessage=function(e){report(own.concat(e.data,load).join('|'));};};</script>"));
            server.routeFixed("/frame", TestHttpServer.Response.html("<title>frame</title>"));
            server.routeFixed("/worker.js", TestHttpServer.Response.ok("text/javascript", "if(typeof requestFileSystem==='function'){"
                    + "requestFileSystem(TEMPORARY,0,function(fs){fs.root.getDirectory('from-worker',{create:true},function(dir){"
                    + "postMessage(dir.fullPath);});});}else{postMessage(typeof requestFileSystem);}"));
            server.start();
            selected.setPage(server.url("/config"));
            other.setPage(server.url("/config"));
            Check.equal("undefined|undefined|undefined|undefined|1", await(selected), "the default API surface is hidden");
            Check.equal("undefined|undefined|undefined|undefined|1", await(other), "the other component begins disabled");
            selected.setFileSystemApiEnabled(true);
            selected.refresh(true);
            String enabled = "function|function|function|/from-worker|2";
            Check.equal(enabled, await(selected, enabled), "the enabled component exposes APIs to its refreshed page, frame and worker");
            selected.setFileSystemApiEnabled(false);
            selected.refresh(true);
            String disabled = "undefined|undefined|undefined|undefined|3";
            Check.equal(disabled, await(selected, disabled), "new environments after revocation hide the API again");
            Check.equal("undefined|undefined|undefined|undefined|1", await(other), "the other component retains its separate policy");
        } finally {
            selected.dispose();
            other.dispose();
            server.stop();
        }
    }

    /** Checks that disabling the host revokes already acquired functions and directory objects. / 호스트가 비활성화할 때 이미 얻은 함수와 디렉터리 객체의 접근을 거부하는지 확인한다. */
    public void testRevocationOfExistingObjects() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        final CountDownLatch release = new CountDownLatch(1);
        try {
            server.routeFixed("/wait", new TestHttpServer.Response(200).streamedBy(new TestHttpServer.Streamer() {
                /** Holds the request until the Java host has revoked the permission. / Java 호스트가 권한을 해제할 때까지 요청을 잡아 둔다. */
                public void produce(TestHttpServer.Sink sink) throws Exception {
                    release.await(10, TimeUnit.SECONDS);
                    sink.write("1");
                }
            }));
            server.routeFixed("/revoke", TestHttpServer.Response.html(REPORT + "<script>var cached=requestFileSystem;"
                    + "cached(TEMPORARY,0,function(fs){var root=fs.root;fetch('/wait').then(function(r){return r.arrayBuffer();}).then(function(){"
                    + "cached(TEMPORARY,0,function(){report('unexpected volume');},function(a){"
                    + "root.getFile('unexpected',{create:true},function(){report('unexpected file');},function(b){"
                    + "navigator.getFileSystem().then(function(){report('unexpected promise');},function(c){report([a.name,b.name,c.name].join('|'));});"
                    + "});});},error);},error);</script>"));
            server.start();
            panel.setFileSystemApiEnabled(true);
            panel.setPage(server.url("/revoke"));
            long deadline = System.currentTimeMillis() + 10000;
            while (server.count("/wait") == 0 && System.currentTimeMillis() < deadline) { // 저장 핸들을 얻은 문서가 대기 요청에 도달할 때까지 확인한다.
                Thread.sleep(10);
            }
            Check.equal(1, server.count("/wait"), "the page obtained its handles before revocation");
            panel.setFileSystemApiEnabled(false);
            release.countDown();
            Check.equal("SecurityError|SecurityError|SecurityError", await(panel), "every cached access path rechecks the host setting");
        } finally {
            release.countDown();
            panel.dispose();
            server.stop();
        }
    }

    /** Waits for the document to report the result of an asynchronous test. / 문서가 비동기 검증 결과를 알릴 때까지 기다린다. */
    private static String await(SwingWebPanel panel) throws InterruptedException {
        return await(panel, null);
    }

    /** Waits for a specific report, skipping results from preceding page loads. / 직전 페이지의 결과를 건너뛰고 지정한 보고를 기다린다. */
    private static String await(SwingWebPanel panel, String expected) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 15000;
        String observed = "no report from " + panel.getPage();
        while (System.currentTimeMillis() < deadline) { // 문서 스레드에서 기록한 결과를 찾아서 반환한다.
            for (StorageEntry entry : panel.getSessionStorage()) { // 파일 시스템 시험의 보고 키만 읽는다.
                if ("fs-test".equals(entry.getKey())) {
                    observed = entry.getValue();
                    if (expected == null || expected.equals(observed) || observed.startsWith("error:")) {
                        return observed;
                    }
                }
            }
            Thread.sleep(10);
        }
        return observed;
    }
}
