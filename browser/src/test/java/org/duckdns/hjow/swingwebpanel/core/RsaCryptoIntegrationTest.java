package org.duckdns.hjow.swingwebpanel.core;

import java.io.InputStream;
import java.util.Properties;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.js.worker.WorkerTestSupport;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

/** Tests public RSA operations from a script and independent standard vectors. / 스크립트에서 RSA 공개키 연산을 실행하고 독립 표준 벡터로 검증한다. */
public class RsaCryptoIntegrationTest {
    /** Helpers shared by the script scenarios. / 스크립트 시나리오가 공유하는 도우미. */
    private static final String HELPERS = "var s=crypto.subtle,exponent=new Uint8Array([1,0,1]),text=new TextEncoder().encode('rsa input');"
            + "function algorithm(name,bits,hash){return {name,modulusLength:bits,publicExponent:exponent,hash};}"
            + "function error(p){return p.then(()=>'-',e=>e.name);}";

    /** Creates the RSA integration suite. / RSA 통합 시험을 만든다. */
    public RsaCryptoIntegrationTest() {
    }

    /** Verifies RFC 9474 case A.3 with the unblinded RSA-PSS signature. / RFC 9474 A.3의 블라인드를 해제한 RSA-PSS 서명을 검증한다. */
    public void testPssKnownPublicSignature() throws Exception {
        Properties vector = new Properties();
        InputStream input = getClass().getResourceAsStream("/webcrypto/rfc9474-a3.properties");
        Check.isTrue(input != null, "RSA public vector is present");
        try {
            vector.load(input);
        } finally {
            input.close();
        }
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            String data = "'" + vector.getProperty("prepared_msg") + "'";
            String sig = "'" + vector.getProperty("sig") + "'";
            String modulus = "'" + vector.getProperty("n") + "'";
            String exponent = "'" + vector.getProperty("e") + "'";
            server.routeFixed("/page", TestHttpServer.Response.html(WorkerTestSupport.page(HELPERS
                    + "function url(hex){return Uint8Array.fromHex(hex).toBase64({alphabet:'base64url',omitPadding:true});}"
                    + "(async()=>{var key=await s.importKey('jwk',{kty:'RSA',alg:'PS384',n:url(" + modulus + "),e:url(" + exponent + ")},"
                    + "{name:'RSA-PSS',hash:'SHA-384'},false,['verify']);var message=Uint8Array.fromHex(" + data + ");"
                    + "var signature=Uint8Array.fromHex(" + sig + "),params={name:'RSA-PSS',saltLength:48};"
                    + "var good=await s.verify(params,key,signature,message),wrong=await s.verify({...params,saltLength:47},key,signature,message);"
                    + "signature[0]^=1;put('vector',[key.algorithm.modulusLength,good,wrong,await s.verify(params,key,signature,message)].join('|'));"
                    + "})().catch(e=>put('vector','error:'+e.name+':'+e.message));")));
            server.start();
            panel.setPage(server.url("/page"));
            Check.equal("4096|true|false|false", WorkerTestSupport.await(panel, "vector"), "RFC 9474 verification and rejection");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Checks the RSA signing APIs and JWK, SPKI and PKCS#8 key conversions. / RSA 서명 API와 JWK, SPKI, PKCS#8 키 변환을 확인한다. */
    public void testRsaSignaturesAndKeyFormats() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/page", TestHttpServer.Response.html(WorkerTestSupport.page(HELPERS
                    + "(async()=>{var params={name:'RSA-PSS',saltLength:32};"
                    + "var keys=await s.generateKey(algorithm(params.name,1024,'SHA-256'),true,['verify','sign']);"
                    + "var p=keys.publicKey,priv=keys.privateKey;"
                    + "var spki=await s.exportKey('spki',p),pkcs8=await s.exportKey('pkcs8',priv);"
                    + "var j=await s.exportKey('jwk',priv);var imported=await s.importKey('jwk',j,{name:'RSA-PSS',hash:'SHA-256'},false,['sign']);"
                    + "var sig=await s.sign(params,imported,text);var zero={...params,saltLength:0};var z=await s.sign(zero,priv,text);"
                    + "put('pss',[p.algorithm.publicExponent.join(','),imported.type,p.type,priv.type,p.usages.join(','),"
                    + "await s.verify(params,p,sig,text),await s.verify(zero,p,z,text),await s.verify(params,p,z,text)].join('|'));"
                    + "var a={name:'RSASSA-PKCS1-v1_5',hash:'SHA-256'};"
                    + "var pk=await s.importKey('pkcs8',pkcs8,a,false,['sign']),pub=await s.importKey('spki',spki,a,true,['verify']);"
                    + "var sign=await s.sign(a.name,pk,text);put('pkcs',[pub.algorithm.name,pk.extractable,sign.byteLength,"
                    + "await s.verify(a.name,pub,sign,text),await s.verify(a.name,pub,sign,new Uint8Array([3]))].join('|'));"
                    + "var trailing=new Uint8Array(spki.byteLength+1);trailing.set(new Uint8Array(spki));"
                    + "var errors=[s.exportKey('spki',priv),s.exportKey('jwk',pk),s.sign(params,p,text),"
                    + "s.importKey('spki',trailing,a,true,['verify']),s.importKey('spki',spki,a,true,['sign']),"
                    + "s.importKey('jwk',{...j,dp:'AQ'},{name:'RSA-PSS',hash:'SHA-256'},false,['sign']),"
                    + "s.sign({name:'RSA-PSS',saltLength:1024},priv,text),"
                    + "s.generateKey(algorithm(params.name,1024,'SHA-256'),true,['verify'])];"
                    + "put('errors',(await Promise.all(errors.map(error))).join('|'));"
                    + "})().catch(e=>put('errors','uncaught:'+e.name+':'+e.message));")));
            server.start();
            panel.setPage(server.url("/page"));
            Check.equal("1,0,1|private|public|private|verify|true|true|false", WorkerTestSupport.await(panel, "pss"), "RSA-PSS signatures and key usage");
            Check.equal("RSASSA-PKCS1-v1_5|false|128|true|false", WorkerTestSupport.await(panel, "pkcs"), "RSA PKCS1 signatures from DER keys");
            Check.equal("InvalidAccessError|InvalidAccessError|InvalidAccessError|DataError|SyntaxError|DataError|OperationError|SyntaxError",
                    WorkerTestSupport.await(panel, "errors"), "RSA signature and key conversion errors");
        } finally {
            panel.dispose();
            server.stop();
        }
    }

    /** Checks labelled RSA-OAEP encryption and wrapping using private/public key separation. / 공개 키와 개인 키의 분리를 적용한 라벨 RSA-OAEP 암호화 및 래핑을 확인한다. */
    public void testRsaOaepEncryptionAndWrap() throws Exception {
        TestHttpServer server = new TestHttpServer();
        SwingWebPanel panel = WorkerTestSupport.newPanel();
        try {
            server.routeFixed("/page", TestHttpServer.Response.html(WorkerTestSupport.page(HELPERS
                    + "(async()=>{var keys=await s.generateKey(algorithm('RSA-OAEP',2048,'SHA-512'),false,['encrypt','decrypt','wrapKey','unwrapKey']);"
                    + "var h={name:'RSA-OAEP',label:new Uint8Array([4,2])},kept=structuredClone(h);"
                    + "var pending=s.encrypt(h,keys.publicKey,text);h.label.fill(0);var ciphertext=await pending;"
                    + "put('oaep',[ciphertext.byteLength,new TextDecoder().decode(await s.decrypt(kept,keys.privateKey,ciphertext)),"
                    + "keys.publicKey.extractable,keys.privateKey.extractable,(await s.exportKey('jwk',keys.publicKey)).alg].join('|'));"
                    + "var key=await s.generateKey({name:'AES-GCM',length:128},true,['encrypt']);"
                    + "var wrapped=await s.wrapKey('raw',key,keys.publicKey,kept);"
                    + "var restored=await s.unwrapKey('raw',wrapped,keys.privateKey,kept,'AES-GCM',false,['encrypt']);"
                    + "put('wrapped',[wrapped.byteLength,restored.algorithm.length,restored.extractable].join('|'));"
                    + "put('errors',(await Promise.all([s.decrypt(h,keys.privateKey,ciphertext),s.encrypt(h,keys.privateKey,text),"
                    + "s.decrypt(h,keys.publicKey,ciphertext),s.exportKey('pkcs8',keys.privateKey)].map(error))).join('|'));"
                    + "})().catch(e=>{put('oaep','uncaught:'+e.name+':'+e.message);put('wrapped','error:'+e.name);put('errors',e.message);});")));
            server.start();
            panel.setPage(server.url("/page"));
            Check.equal("256|rsa input|true|false|RSA-OAEP-512", WorkerTestSupport.await(panel, "oaep"), "RSA OAEP labelled SHA-512 encryption");
            Check.equal("256|128|false", WorkerTestSupport.await(panel, "wrapped"), "RSA OAEP wrap of an AES key");
            Check.equal("OperationError|InvalidAccessError|InvalidAccessError|InvalidAccessError",
                    WorkerTestSupport.await(panel, "errors"), "OAEP label, key type and extraction restrictions");
        } finally {
            panel.dispose();
            server.stop();
        }
    }
}
