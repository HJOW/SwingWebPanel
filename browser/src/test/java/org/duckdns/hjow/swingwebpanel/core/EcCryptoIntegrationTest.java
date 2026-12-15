package org.duckdns.hjow.swingwebpanel.core;

import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.js.worker.WorkerTestSupport;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Tests ECDSA and ECDH with real Web Crypto keys and independent NIST curve vectors. / 실제 Web Crypto 키와 독립 NIST 곡선 벡터로 ECDSA 및 ECDH를 시험한다. */
public class EcCryptoIntegrationTest {
    /** Script helpers for known byte arrays and errors. / 알려진 바이트 배열과 오류를 다루는 스크립트 도우미. */
    private static final String HELPERS = "var s=crypto.subtle;"
            + "function bytes(hex){return Uint8Array.fromHex(hex);}"
            + "function hex(buffer){return new Uint8Array(buffer).toHex();}"
            + "function url(hex){return bytes(hex).toBase64({alphabet:'base64url',omitPadding:true});}"
            + "function error(p){return p.then(()=>'-',e=>e.name);}";

    /** Creates the EC integration tests. / EC 통합 시험을 만든다. */
    public EcCryptoIntegrationTest() {
    }

    /** Verifies an RFC 6979 ECDSA vector and checks generated keys on all three curves. / RFC 6979 ECDSA 벡터와 세 곡선의 생성 키를 검증한다. */
    public void testEcdsaVerificationAndEcKeyFormats() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/page", TestHttpServer.Response.html(WorkerTestSupport.page(HELPERS
                    + "(async()=>{var data=new TextEncoder().encode('sample'),a={name:'ECDSA',namedCurve:'P-256'},v={name:'ECDSA',hash:'SHA-256'};"
                    + "var publicKey=await s.importKey('raw',bytes('0460fed4ba255a9d31c961eb74c6356d68c049b8923b61fa6ce669622e60f29fb6"
                    + "7903fe1008b8bc99a41ae9e95628bc64f2f1b20c2d7e9f5177a3c294d4462299'),a,true,['verify']);"
                    + "var sig=bytes('efd48b2aacb6a8fd1140dd9cd45e81d69d2c877b56aaf991c34d0ea84eaf3716"
                    + "f7cb1c942d657c41d436c7a1b6e29f65f3e900dbb9aff4064dc4ab2f843acda8');"
                    + "var yes=await s.verify(v,publicKey,sig,data);sig[0]^=1;"
                    + "put('known',[yes,await s.verify(v,publicKey,sig,data),await s.verify(v,publicKey,sig.subarray(0,63),data)].join('|'));"
                    + "var results=[];for(var namedCurve of ['P-256','P-384','P-521']){"
                    + "var algo={name:'ECDSA',namedCurve},keys=await s.generateKey(algo,true,['sign','verify']);"
                    + "var pub=await s.exportKey('spki',keys.publicKey),priv=await s.exportKey('pkcs8',keys.privateKey);"
                    + "var raw=new Uint8Array(await s.exportKey('raw',keys.publicKey));"
                    + "var compressed=new Uint8Array((raw.length+1)/2);compressed[0]=2+(raw[raw.length-1]&1);"
                    + "compressed.set(raw.subarray(1,compressed.length),1);"
                    + "var q=await s.importKey('raw',compressed,algo,false,['verify']);"
                    + "var imported=await s.importKey('pkcs8',priv,algo,true,['sign']),publicDer=await s.importKey('spki',pub,algo,true,['verify']);"
                    + "var jwk=await s.exportKey('jwk',imported);"
                    + "var key=await s.importKey('jwk',jwk,algo,false,['sign']),sig=await s.sign(v,key,data);"
                    + "results.push([key.algorithm.namedCurve,key.type,jwk.crv,sig.byteLength,"
                    + "await s.verify(v,q,sig,data),await s.verify(v,publicDer,sig,data)].join(','));}"
                    + "put('curves',results.join('|'));"
                    + "})().catch(e=>{put('known','error:'+e.name+':'+e.message);put('curves','error:'+e.name+':'+e.message);});")));
            server.start();
            panel.setPage(server.url("/page"));
            Check.equal("true|false|false", WorkerTestSupport.await(panel, "known"), "RFC 6979 A.2.5");
            Check.equal("P-256,private,P-256,64,true,true|P-384,private,P-384,96,true,true|P-521,private,P-521,132,true,true",
                    WorkerTestSupport.await(panel, "curves"), "generated ECDSA and DER/JWK/compressed point conversion");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Verifies an RFC 5903 ECDH shared point, bit truncation and independently generated key pairs. / RFC 5903 ECDH 공유 점과 비트 절삭, 별도로 생성한 키 쌍을 검증한다. */
    public void testEcdhSharedPointAndPolicy() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/page", TestHttpServer.Response.html(WorkerTestSupport.page(HELPERS
                    + "(async()=>{var a={name:'ECDH',namedCurve:'P-256'};"
                    + "var priv=await s.importKey('jwk',{kty:'EC',crv:'P-256',"
                    + "x:url('dad0b65394221cf9b051e1feca5787d098dfe637fc90b9ef945d0c3772581180'),"
                    + "y:url('5271a0461cdb8252d61f1c456fa3e59ab1f45b33accf5f58389e0577b8990bb3'),"
                    + "d:url('c88f01f510d9ac3f70a292daa2316de544e9aab8afe84049c62a9c57862d1433')},a,false,['deriveKey','deriveBits']);"
                    + "var point=bytes('04d12dfb5289c8d4f81208b70270398c342296970a0bccb74c736fc7554494bf63"
                    + "56fbf3ca366cc23e8157854c13c58d6aac23f046ada30f8353e74f33039872ab');"
                    + "var pub=await s.importKey('raw',point,a,true,[]),algo={name:'ECDH',public:pub};"
                    + "var full=await s.deriveBits(algo,priv,null),partial=await s.deriveBits(algo,priv,9);"
                    + "var aes=await s.deriveKey(algo,priv,{name:'AES-GCM',length:128},true,['encrypt']);"
                    + "put('shared',[hex(full),hex(partial),hex(await s.exportKey('raw',aes)),pub.usages.length].join('|'));"
                    + "var all=[],wrong;for(var curve of ['P-384','P-521']){var params={name:'ECDH',namedCurve:curve};"
                    + "var left=await s.generateKey(params,false,['deriveBits']),right=await s.generateKey(params,false,['deriveBits']);"
                    + "var b1=await s.deriveBits({name:'ECDH',public:right.publicKey},left.privateKey,null);"
                    + "var b2=await s.deriveBits({name:'ECDH',public:left.publicKey},right.privateKey,null);"
                    + "all.push([curve,b1.byteLength,hex(b1)===hex(b2)].join(','));wrong=right.publicKey;}put('sizes',all.join('|'));"
                    + "point[1]^=64;var errors=[s.deriveBits({name:'ECDH',public:wrong},priv,8),s.deriveBits(algo,priv,264),"
                    + "s.deriveBits({name:'ECDH',public:priv},priv,8),s.importKey('raw',point,a,true,[]),"
                    + "s.exportKey('jwk',priv),s.importKey('raw',new Uint8Array(65),{name:'ECDH',namedCurve:'P-224'},true,[])];"
                    + "put('errors',(await Promise.all(errors.map(error))).join('|'));"
                    + "})().catch(e=>{put('shared','error:'+e.name+':'+e.message);put('sizes',e.message);put('errors',e.message);});")));
            server.start();
            panel.setPage(server.url("/page"));
            Check.equal("d6840f6b42f6edafd13116e0e12565202fef8e9ece7dce03812464d04b9442de|d680|d6840f6b42f6edafd13116e0e1256520|0",
                    WorkerTestSupport.await(panel, "shared"), "RFC 5903 section 8.1 and bit truncation");
            Check.equal("P-384,48,true|P-521,66,true", WorkerTestSupport.await(panel, "sizes"), "shared secrets on generated curves");
            Check.equal("InvalidAccessError|OperationError|InvalidAccessError|DataError|InvalidAccessError|NotSupportedError",
                    WorkerTestSupport.await(panel, "errors"), "curve, length, key and point restrictions");
        } finally {
            panel.dispose();
            server.stop();
        }
    }
}
