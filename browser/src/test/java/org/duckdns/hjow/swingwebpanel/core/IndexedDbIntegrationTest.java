package org.duckdns.hjow.swingwebpanel.core;

import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.storage.StorageEntry;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Exercises IndexedDB through Swing's real document and Worker entry points. / Swing의 실제 문서와 Worker 진입점에서 IndexedDB를 검증한다. */
public final class IndexedDbIntegrationTest {
    /** Reports asynchronous script assertions in the component's session storage. / 비동기 스크립트 단언 결과를 컴포넌트 세션 저장소에 기록한다. */
    private static final String REPORT = "<script>function report(v){sessionStorage.setItem('idb-result',String(v));}"
            + "function bad(e){report('ERR:'+((e.target&&e.target.error)||e));}window.onerror=function(e){report('ERR:'+e);};"
            + "function check(v,label){if(!v)report('ERR:'+label);}</script>";

    /** Creates the test suite. / 검증 스위트를 만든다. */
    public IndexedDbIntegrationTest() {
    }

    /** Verifies upgrades, data isolation, generated keys, index cursors, clones and request cancellation. / 업그레이드, 데이터 격리, 생성 키, 인덱스 커서, 복제 및 요청 오류 취소를 검증한다. */
    public void testPageReadWriteAndCursors() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            server.routeFixed("/db", TestHttpServer.Response.html(REPORT + "<script>var trace=[],opened=indexedDB.open('test',2);"
                    + "check(opened instanceof IDBRequest && opened instanceof IDBOpenDBRequest,'open brand');"
                    + "try{opened.result;report('ERR:pending');}catch(e){trace.push(e.name);}"
                    + "opened.onerror=bad;opened.onupgradeneeded=function(e){"
                    + "trace.push(e instanceof IDBVersionChangeEvent,e.isTrusted,e.oldVersion,e.newVersion);"
                    + "var db=opened.result,tx=opened.transaction,names=db.objectStoreNames;"
                    + "var store=db.createObjectStore('books',{keyPath:'id',autoIncrement:true});"
                    + "trace.push(names.contains('books'),names.item(0),names[0],tx.mode,tx.objectStore('books')===store);"
                    + "store.createIndex('title','title',{unique:true});var bytes=new Uint8Array([7,8]);"
                    + "var input={title:'a',file:new File(['hello'],'x.txt',{type:'text/plain',lastModified:123}),bytes:bytes.buffer};"
                    + "input.self=input;var a=store.add(input);bytes[0]=99;input.title='other';"
                    + "a.onsuccess=function(){trace.push(a.result,!('id' in input));};"
                    + "var dup=store.add({title:'a'});dup.onerror=function(e){trace.push(dup.error.name,e.bubbles);e.preventDefault();};"
                    + "Promise.resolve().then(function(){store.add({title:'b'}).onsuccess=function(e){trace.push(e.target.result);};});"
                    + "tx.oncomplete=function(){trace.push('complete');};};"
                    + "opened.onsuccess=function(){var db=opened.result,tx=db.transaction('books'),s=tx.objectStore('books');"
                    + "trace.push(db.name,db.version,opened.transaction===null,tx.mode);"
                    + "try{s.add({title:'ro'});}catch(e){trace.push(e.name);}"
                    + "var q=s.index('title').openCursor(null,'prev'),rows=[];q.onerror=bad;"
                    + "q.onsuccess=function(){var c=q.result;if(c){rows.push(c.key+':'+c.primaryKey);"
                    + "trace.push(c instanceof IDBCursorWithValue,c.request===q);c.continue();}else{trace.push(rows.join(','));}};"
                    + "var get=s.get(1);get.onerror=bad;get.onsuccess=function(){var x=get.result;"
                    + "trace.push(x===x.self,x.id,x.title,new Uint8Array(x.bytes)[0],x.file instanceof File,x.file.name,x.file.lastModified);"
                    + "x.file.text().then(function(t){trace.push(t);});};"
                    + "tx.oncomplete=function(){db.close();var again=indexedDB.open('test');again.onerror=bad;"
                    + "again.onsuccess=function(){var read=again.result.transaction('books').objectStore('books').get(1);read.onerror=bad;"
                    + "read.onsuccess=function(){trace.push(read.result.file instanceof File,new Uint8Array(read.result.bytes)[1]);"
                    + "again.result.close();report(trace.join('|'));};};};};</script>"));
            server.start();
            panel.setPage(server.url("/db"));
            Check.equal("InvalidStateError|true|true|0|2|true|books|books|versionchange|true|1|true|ConstraintError|true|2|complete"
                    + "|test|2|true|readonly|ReadOnlyError|true|true|true|1|a|7|true|x.txt|123|hello|true|true|b:2,a:1|true|8",
                    await(panel), "transaction, index, cursor and recorded clone behavior");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Verifies Worker access and ordered blocking during an upgrade and deletion. / Worker 접근과 업그레이드·삭제 중 순차 차단을 검증한다. */
    public void testWorkerAndVersionChanges() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = new SwingWebPanel();
        try {
            server.routeFixed("/worker", TestHttpServer.Response.html(REPORT + "<script>var log=[],r=indexedDB.open('shared',1);"
                    + "r.onerror=bad;r.onupgradeneeded=function(){r.result.createObjectStore('x').put('value','key');};"
                    + "r.onsuccess=function(){var db=r.result,w=new Worker('/db.js');w.onerror=bad;"
                    + "db.onversionchange=function(e){log.push(e.oldVersion+'>'+e.newVersion);};"
                    + "w.onmessage=function(e){log.push(e.data);if(e.data==='blocked'){db.close();}"
                    + "if(e.data==='removed'){indexedDB.databases().then(function(list){log.push(list.length);report(log.join('|'));},bad);}};};</script>"));
            server.routeFixed("/db.js", TestHttpServer.Response.ok("text/javascript; charset=UTF-8",
                    "var q=indexedDB.open('shared',2);q.onerror=function(){postMessage('open failed');};"
                    + "q.onblocked=function(){postMessage('blocked');};"
                    + "q.onupgradeneeded=function(){q.transaction.objectStore('x').get('key').onsuccess=function(e){postMessage(e.target.result);};};"
                    + "q.onsuccess=function(){var db=q.result,d=indexedDB.deleteDatabase('shared');"
                    + "db.onversionchange=function(e){postMessage('delete:'+e.oldVersion+'>'+e.newVersion);db.close();};"
                    + "d.onblocked=function(){postMessage('unexpected block');};d.onsuccess=function(e){postMessage('removed');};};"));
            server.start();
            panel.setPage(server.url("/worker"));
            Check.equal("1>2|blocked|value|delete:2>null|removed|0", await(panel), "version changes cross realm boundaries in order");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Waits for the first test result with a finite timeout. / 제한 시간 동안 첫 검증 결과를 기다린다. */
    private static String await(SwingWebPanel panel) throws Exception {
        long deadline = System.currentTimeMillis() + 10000;
        while (System.currentTimeMillis() < deadline) { // 스크립트의 종료 알림이 세션 저장소에 올라올 때까지 확인한다.
            for (StorageEntry entry : panel.getSessionStorage()) { // 전용 결과 키의 값을 읽는다.
                if ("idb-result".equals(entry.getKey())) {
                    return entry.getValue();
                }
            }
            Thread.sleep(20);
        }
        throw new AssertionError("IndexedDB result not reported from " + panel.getPage());
    }
}
