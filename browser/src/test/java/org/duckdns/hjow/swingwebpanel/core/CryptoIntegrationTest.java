package org.duckdns.hjow.swingwebpanel.core;

import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.js.worker.WorkerTestSupport;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Exercises Web Crypto on the browser and worker task queues. / 브라우저와 워커의 작업 큐에서 Web Crypto를 검증한다. */
public class CryptoIntegrationTest {
    /** Converts an ArrayBuffer to lowercase hex inside the script under test. / 시험 스크립트 안에서 ArrayBuffer를 소문자 16진수로 바꾼다. */
    private static final String HEX = "function hex(buffer){return Array.from(new Uint8Array(buffer),x=>('0'+x.toString(16)).slice(-2)).join('');}";

    /** Creates the integration suite. / 통합 시험을 만든다. */
    public CryptoIntegrationTest() {
    }

    /** Probes digest input snapshots, SHA results and asynchronous errors. / 다이제스트 입력 복사, SHA 결과, 비동기 오류를 검증한다. */
    public void testDigestFromSecureWindow() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/page", TestHttpServer.Response.html(WorkerTestSupport.page(
                    HEX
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

    /** Verifies HMAC against RFC 4231 and checks export policy independently of script metadata. / RFC 4231로 HMAC을 검증하고 스크립트 메타데이터와 독립적인 내보내기 정책을 확인한다. */
    public void testHmacKeyAndJwk() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/page", TestHttpServer.Response.html(WorkerTestSupport.page(HEX
                    + "var a={name:'hmac',hash:{name:'sha-256'}},subtle=crypto.subtle,input=new Uint8Array(20).fill(11);"
                    + "var text=new TextEncoder().encode('Hi There'),pending=subtle.importKey('raw',input,a,true,['verify','sign','verify']);"
                    + "input.fill(0);(async()=>{var key=await pending;"
                    + "put('algorithm',[key instanceof CryptoKey,key.type,key.extractable,key.algorithm.name,key.algorithm.hash.name,"
                    + "key.algorithm.length,key.usages.join(','),key.algorithm===key.algorithm,key.usages===key.usages].join('|'));"
                    + "var tag=await subtle.sign('hmac',key,text);"
                    + "put('hmac',hex(tag));var good=await subtle.verify('HMAC',key,tag,text);"
                    + "new Uint8Array(tag)[0]^=1;var bad=await subtle.verify('HMAC',key,tag,text);"
                    + "var jwk=await subtle.exportKey('jwk',key);put('jwk',[jwk.kty,jwk.alg,jwk.ext,jwk.key_ops.join(','),jwk.k].join('|'));"
                    + "jwk.use='sig';var locked=await subtle.importKey('jwk',jwk,a,false,['verify']);"
                    + "locked.usages.push('sign');locked.algorithm.hash.name='SHA-1';new Uint8Array(tag)[0]^=1;"
                    + "put('checks',[good,bad,await subtle.verify('hmac',locked,tag,text)].join('|'));"
                    + "function error(p){return p.then(()=>'-',e=>e.name);}"
                    + "var errors=[subtle.exportKey('raw',locked),subtle.sign('HMAC',locked,text),"
                    + "subtle.importKey('raw',new Uint8Array(0),a,true,['sign']),"
                    + "subtle.importKey('raw',new Uint8Array(1),a,true,['encrypt']),"
                    + "subtle.importKey('jwk',{...jwk,ext:false},a,true,['verify']),"
                    + "subtle.importKey('jwk',{...jwk,key_ops:['sign','sign','verify']},a,false,['verify']),"
                    + "subtle.importKey('jwk',{...jwk,k:jwk.k+'='},a,false,['verify'])];"
                    + "put('errors',(await Promise.all(errors.map(error))).join('|'));"
                    + "var random=await subtle.generateKey({name:'HMAC',hash:'SHA-512',length:9},true,['sign']);"
                    + "var bytes=new Uint8Array(await subtle.exportKey('raw',random));"
                    + "put('generate',[random.algorithm.length,bytes.length,(bytes[1]&127)===0].join('|'));"
                    + "})().catch(e=>put('errors','uncaught:'+e.name+':'+e.message));")));
            server.start();
            panel.setPage(server.url("/page"));
            Check.equal("true|secret|true|HMAC|SHA-256|160|sign,verify|true|true",
                    WorkerTestSupport.await(panel, "algorithm"), "CryptoKey brand and metadata");
            Check.equal("b0344c61d8db38535ca8afceaf0bf12b881dc200c9833da726e9376c2e32cff7",
                    WorkerTestSupport.await(panel, "hmac"), "RFC 4231 test case one");
            Check.equal("oct|HS256|true|sign,verify|CwsLCwsLCwsLCwsLCwsLCwsLCws",
                    WorkerTestSupport.await(panel, "jwk"), "canonical JWK");
            Check.equal("true|false|true", WorkerTestSupport.await(panel, "checks"), "valid, altered and imported-key verification");
            Check.equal("InvalidAccessError|InvalidAccessError|DataError|SyntaxError|DataError|DataError|DataError",
                    WorkerTestSupport.await(panel, "errors"), "non-extractable, usage and malformed key failures");
            Check.equal("9|2|true", WorkerTestSupport.await(panel, "generate"), "partial-byte HMAC key generation");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Verifies HKDF and PBKDF2 byte derivations, including binary password bytes and multiple output blocks. / HKDF와 PBKDF2 파생에서 이진 암호와 여러 출력 블록을 검증한다. */
    public void testHkdfAndPbkdf2() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/page", TestHttpServer.Response.html(WorkerTestSupport.page(HEX
                    + "var subtle=crypto.subtle,encode=s=>new TextEncoder().encode(s);"
                    + "(async()=>{var hkdf=await subtle.importKey('raw',new Uint8Array(22).fill(11),'HKDF',false,['deriveKey','deriveBits']);"
                    + "var salt=new Uint8Array(13).map((_,i)=>i),info=new Uint8Array(10).map((_,i)=>240+i);"
                    + "var h={name:'hkdf',hash:'SHA-256',salt,info},pending=subtle.deriveBits(h,hkdf,336);"
                    + "var derived=subtle.deriveKey(h,hkdf,{name:'HMAC',hash:'SHA-256',length:256},true,['verify']);"
                    + "salt.fill(0);info.fill(0);put('hkdf',hex(await pending));var key=await derived;"
                    + "put('derived',[key.type,key.algorithm.length,key.usages.join(','),hex(await subtle.exportKey('raw',key))].join('|'));"
                    + "var pb=await subtle.importKey('raw',new Uint8Array([0,128,255,112]),'PBKDF2',false,['deriveBits']);"
                    + "var p={name:'PBKDF2',hash:'SHA-256',salt:encode('salt\\0bytes'),iterations:73};"
                    + "put('binary',hex(await subtle.deriveBits(p,pb,384)));"
                    + "var standard=await subtle.importKey('raw',encode('password'),'PBKDF2',false,['deriveBits']);"
                    + "put('standard',hex(await subtle.deriveBits({name:'PBKDF2',hash:'SHA-1',salt:encode('salt'),iterations:4096},standard,160)));"
                    + "function error(promise){return promise.then(()=>'-',e=>e.name);}"
                    + "var requests=[subtle.deriveBits(h,pb,16),subtle.deriveBits(h,hkdf,65536),subtle.deriveBits(p,pb,7),"
                    + "subtle.deriveBits({...p,iterations:0},pb,8),subtle.deriveBits({...p,iterations:-1},pb,8),"
                    + "subtle.deriveKey(p,pb,{name:'HMAC',hash:'SHA-256'},false,['sign']),"
                    + "subtle.importKey('raw',new Uint8Array(1),'HKDF',true,['deriveBits']),subtle.exportKey('raw',hkdf)];"
                    + "put('policy',(await Promise.all(requests.map(error))).join('|'));"
                    + "})().catch(e=>put('policy','uncaught:'+e.name+':'+e.message));")));
            server.start();
            panel.setPage(server.url("/page"));
            Check.equal("3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865",
                    WorkerTestSupport.await(panel, "hkdf"), "RFC 5869 test case one");
            Check.equal("secret|256|verify|3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf",
                    WorkerTestSupport.await(panel, "derived"), "derived HMAC key");
            Check.equal("dd557cd384cd219430aad091d084c6a8c6397109d35a9ea47b17c62a3bcfb4c6d958e76d80d2b2cde8daa63f203e16c9",
                    WorkerTestSupport.await(panel, "binary"), "binary password and salt with multiple PBKDF2 blocks");
            Check.equal("4b007901b765489abead49d926f721d065a429c1", WorkerTestSupport.await(panel, "standard"), "PBKDF2 SHA-1");
            Check.equal("InvalidAccessError|OperationError|OperationError|OperationError|TypeError|InvalidAccessError|SyntaxError|InvalidAccessError",
                    WorkerTestSupport.await(panel, "policy"), "key and derivation parameter restrictions");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Verifies that a non-extractable key retains its brand and restrictions across a Worker message. / 내보낼 수 없는 키의 브랜드와 권한이 워커 메시지를 거쳐 유지되는지 확인한다. */
    public void testStructuredCloneOfNonExtractableKey() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/worker.js", WorkerTestSupport.js(
                    "self.onmessage=async e=>{try{var key=e.data[0],subtle=crypto.subtle;"
                    + "var tag=await subtle.sign('HMAC',key,new Uint8Array([2]));var name='-';"
                    + "try{await subtle.exportKey('raw',key);}catch(x){name=x.name;}"
                    + "postMessage([key instanceof CryptoKey,key===e.data[1],key.extractable,key.usages.join(','),"
                    + "key.algorithm.hash.name,tag.byteLength,name,isSecureContext].join('|'));}catch(x){postMessage('error:'+x.name);}};"));
            server.routeFixed("/page", TestHttpServer.Response.html(WorkerTestSupport.page(
                    "var worker=new Worker('/worker.js');worker.onmessage=e=>put('key',e.data);"
                    + "worker.onmessageerror=()=>put('key','message error');"
                    + "crypto.subtle.importKey('raw',new Uint8Array([1]),{name:'HMAC',hash:'SHA-512'},false,['sign'])"
                    + ".then(key=>{var clone=structuredClone(key);key.usages.push('verify');"
                    + "put('local',[clone!==key,clone instanceof CryptoKey,clone.usages.join(',')].join('|'));worker.postMessage([key,key]);})"
                    + ".catch(e=>put('key','error:'+e.name));")));
            server.start();
            panel.setPage(server.url("/page"));
            Check.equal("true|true|sign", WorkerTestSupport.await(panel, "local"), "local key clone");
            Check.equal("true|true|false|sign|SHA-512|64|InvalidAccessError|true",
                    WorkerTestSupport.await(panel, "key"), "secure worker reconstructs an opaque key");
        } finally {
            panel.dispose();
            server.stop();
        }
    }
}
