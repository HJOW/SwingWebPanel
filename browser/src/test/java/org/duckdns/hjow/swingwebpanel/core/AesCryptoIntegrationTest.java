package org.duckdns.hjow.swingwebpanel.core;

import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.js.worker.WorkerTestSupport;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Tests the Web Crypto AES modes through scripts running in SwingWebPanel. / SwingWebPanel에서 실행하는 스크립트로 Web Crypto AES 모드를 시험한다. */
public class AesCryptoIntegrationTest {
    /** JavaScript helpers for byte vectors and key import. / 바이트 벡터와 키 가져오기에 쓰는 자바스크립트 도우미. */
    private static final String HELPERS = "var s=crypto.subtle;"
            + "function bytes(hex){return new Uint8Array((hex.match(/../g)||[]).map(x=>parseInt(x,16)));}"
            + "function hex(buffer){return Array.from(new Uint8Array(buffer),x=>('0'+x.toString(16)).slice(-2)).join('');}"
            + "function load(name,data){return s.importKey('raw',data,name,true,['encrypt','decrypt']);}"
            + "function error(p){return p.then(()=>'-',e=>e.name);}";

    /** Creates the AES Web Crypto suite. / AES Web Crypto 시험을 만든다. */
    public AesCryptoIntegrationTest() {
    }

    /** Checks CBC and CTR against SP 800-38A and an independent JRE cipher. / SP 800-38A와 독립 JRE 암호로 CBC 및 CTR을 대조한다. */
    public void testCbcAndCtrVectors() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/page", TestHttpServer.Response.html(WorkerTestSupport.page(HELPERS
                    + "(async()=>{var input=bytes('6bc1bee22e409f96e93d7e117393172a'),key=bytes('2b7e151628aed2a6abf7158809cf4f3c');"
                    + "var cbc={name:'aes-cbc',iv:bytes('000102030405060708090a0b0c0d0e0f')},cbcKey=await load('AES-CBC',key);"
                    + "var encrypted=await s.encrypt(cbc,cbcKey,input);"
                    + "put('cbc',[hex(encrypted),hex(await s.decrypt(cbc,cbcKey,encrypted))].join('|'));"
                    + "var ctrKey=await load('AES-CTR',key),ctr={name:'AES-CTR',counter:bytes('f0f1f2f3f4f5f6f7f8f9fafbfcfdfeff'),length:128};"
                    + "var stream=await s.encrypt(ctr,ctrKey,input);"
                    + "put('ctr',[hex(stream),hex(await s.decrypt(ctr,ctrKey,stream))].join('|'));"
                    + "var short={name:'AES-CTR',counter:bytes('000102030405060708090a0b0c0d0ea7'),length:3};"
                    + "put('wrap-counter',hex(await s.encrypt(short,ctrKey,new Uint8Array(32))));"
                    + "var errors=[s.decrypt(cbc,cbcKey,bytes('7649abac8119b246cee98e9b12e9197d')),s.decrypt(cbc,cbcKey,new Uint8Array(0)),"
                    + "s.encrypt({...short,length:1},ctrKey,new Uint8Array(33)),s.encrypt({...short,length:0},ctrKey,input),"
                    + "s.encrypt({...short,length:256},ctrKey,input),s.encrypt(ctr,cbcKey,input)];"
                    + "put('errors',(await Promise.all(errors.map(error))).join('|'));"
                    + "})().catch(e=>put('errors','uncaught:'+e.name+':'+e.message));")));
            server.start();
            panel.setPage(server.url("/page"));
            Check.equal("7649abac8119b246cee98e9b12e9197d8964e0b149c10b7b682e6e39aaeb731c|6bc1bee22e409f96e93d7e117393172a",
                    WorkerTestSupport.await(panel, "cbc"), "CBC ciphertext including PKCS#7 padding");
            Check.equal("874d6191b620e3261bef6864990db6ce|6bc1bee22e409f96e93d7e117393172a",
                    WorkerTestSupport.await(panel, "ctr"), "first CTR block in SP 800-38A F.5.1");
            Check.equal("793dfc3ef7037189d9f099f26b795fb09def9ee47bdbf546c6144aa40c10a385",
                    WorkerTestSupport.await(panel, "wrap-counter"), "only the rightmost three counter bits wrap");
            Check.equal("OperationError|OperationError|OperationError|OperationError|TypeError|InvalidAccessError",
                    WorkerTestSupport.await(panel, "errors"), "CBC and CTR malformed arguments");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Verifies GCM including a short IV, truncated tag, AAD and tampering errors. / 짧은 IV, 잘린 태그, 추가 인증과 변조 오류를 포함해 GCM을 검증한다. */
    public void testGcmVectorsAndAuthentication() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/page", TestHttpServer.Response.html(WorkerTestSupport.page(HELPERS
                    + "(async()=>{var g={name:'AES-GCM',iv:new Uint8Array(12)},key=await load('AES-GCM',new Uint8Array(16));"
                    + "var encrypted=await s.encrypt(g,key,new Uint8Array(16));put('zero',hex(encrypted));"
                    + "var large=await load('AES-GCM',new Uint8Array(32));put('large',hex(await s.encrypt(g,large,new Uint8Array(0))));"
                    + "var key2=await load('AES-GCM',bytes('feffe9928665731c6d6a8f9467308308'));"
                    + "var n={name:'AES-GCM',iv:bytes('cafebabefacedbad'),tagLength:104,additionalData:bytes('feedfacedeadbeeffeedfacedeadbeefabaddad2')};"
                    + "var plain=bytes('d9313225f88406e5a55909c5aff5269a86a7a9531534f7da2e4c303d8a318a721c3c0c95956809532fcf0e2449a6b525b16aedf5aa0de657ba637b39');"
                    + "var pending=s.encrypt(n,key2,plain);var kept=structuredClone(n);n.iv.fill(0);n.additionalData.fill(0);"
                    + "var ciphertext=await pending;put('short',hex(ciphertext));put('plain',hex(await s.decrypt(kept,key2,ciphertext))===hex(plain));"
                    + "new Uint8Array(ciphertext)[0]^=1;var failures=[s.decrypt(kept,key2,ciphertext),"
                    + "s.encrypt({...kept,tagLength:48},key2,plain),s.encrypt({...kept,iv:new Uint8Array(0)},key2,plain),"
                    + "s.decrypt(g,key,new Uint8Array(8))];put('policy',(await Promise.all(failures.map(error))).join('|'));"
                    + "})().catch(e=>put('policy','uncaught:'+e.name+':'+e.message));")));
            server.start();
            panel.setPage(server.url("/page"));
            Check.equal("0388dace60b6a392f328c2b971b2fe78ab6e47d42cec13bdf53a67b21257bddf",
                    WorkerTestSupport.await(panel, "zero"), "GCM zero vector");
            Check.equal("530f8afbc74536b9a963b4f1c4cb738b", WorkerTestSupport.await(panel, "large"), "GCM with AES-256");
            Check.equal("61353b4c2806934a777ff51fa22a4755699b2a714fcdc6f83766e5f97b6c742373806900e49f24b22b097544d4896b424989b5e1ebac0f07c23f4598"
                    + "3612d2e79e3b0785561be14aac",
                    WorkerTestSupport.await(panel, "short"), "non-96 bit IV, associated data and 104-bit tag");
            Check.equal("true", WorkerTestSupport.await(panel, "plain"), "GCM decryption");
            Check.equal("OperationError|OperationError|OperationError|OperationError",
                    WorkerTestSupport.await(panel, "policy"), "GCM integrity and parameter errors");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Checks RFC 3394, wrapped JWKs, generated keys and derived AES keys. / RFC 3394, JWK 래핑, 키 생성 및 AES 키 파생을 확인한다. */
    public void testKeyWrapAndGeneration() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/page", TestHttpServer.Response.html(WorkerTestSupport.page(HELPERS
                    + "(async()=>{var kw=await s.importKey('raw',bytes('000102030405060708090a0b0c0d0e0f'),'AES-KW',false,['wrapKey','unwrapKey']);"
                    + "var key=await load('AES-CBC',bytes('00112233445566778899aabbccddeeff'));"
                    + "var raw=await s.wrapKey('raw',key,kw,'AES-KW');put('wrapped',hex(raw));"
                    + "var restored=await s.unwrapKey('raw',raw,kw,'AES-KW','AES-CBC',true,['encrypt']);"
                    + "put('restored',hex(await s.exportKey('raw',restored)));"
                    + "var jwk=await s.exportKey('jwk',restored);put('jwk',[jwk.alg,jwk.use,restored.algorithm.name,restored.algorithm.length].join('|'));"
                    + "var wrapped=await s.wrapKey('jwk',key,kw,'AES-KW');"
                    + "var hidden=await s.unwrapKey('jwk',wrapped,kw,'AES-KW','AES-CBC',false,['encrypt']);"
                    + "var generated=await s.generateKey({name:'AES-KW',length:192},true,['wrapKey']);"
                    + "put('generated',[generated.algorithm.length,(await s.exportKey('raw',generated)).byteLength].join('|'));"
                    + "var base=await s.importKey('raw',new Uint8Array([1,2,3]),'HKDF',false,['deriveKey']);"
                    + "var derived=await s.deriveKey({name:'HKDF',hash:'SHA-256',salt:new Uint8Array(0),info:new Uint8Array(0)},"
                    + "base,{name:'AES-GCM',length:256},true,['encrypt']);put('derived',[derived.algorithm.name,derived.algorithm.length].join('|'));"
                    + "new Uint8Array(raw)[0]^=1;"
                    + "var wrong=[s.wrapKey('raw',hidden,kw,'AES-KW'),s.unwrapKey('raw',raw,kw,'AES-KW','AES-CBC',true,['encrypt']),"
                    + "s.encrypt('AES-KW',kw,new Uint8Array(16)),s.importKey('jwk',{...jwk,alg:'A128CTR'},'AES-CBC',true,['encrypt']),"
                    + "s.generateKey({name:'AES-GCM',length:100},true,['encrypt'])];"
                    + "put('errors',(await Promise.all(wrong.map(error))).join('|'));"
                    + "})().catch(e=>put('errors','uncaught:'+e.name+':'+e.message));")));
            server.start();
            panel.setPage(server.url("/page"));
            Check.equal("1fa68b0a8112b447aef34bd8fb5a7b829d3e862371d2cfe5",
                    WorkerTestSupport.await(panel, "wrapped"), "RFC 3394 section 4.1");
            Check.equal("00112233445566778899aabbccddeeff", WorkerTestSupport.await(panel, "restored"), "raw round trip");
            Check.equal("A128CBC||AES-CBC|128", WorkerTestSupport.await(panel, "jwk"), "AES JWK metadata");
            Check.equal("192|24", WorkerTestSupport.await(panel, "generated"), "generated 192-bit key");
            Check.equal("AES-GCM|256", WorkerTestSupport.await(panel, "derived"), "derivation of an AES key");
            Check.equal("InvalidAccessError|OperationError|NotSupportedError|DataError|OperationError",
                    WorkerTestSupport.await(panel, "errors"), "wrapped data integrity and key authorization");
        } finally {
            panel.dispose();
            server.stop();
        }
    }
}
