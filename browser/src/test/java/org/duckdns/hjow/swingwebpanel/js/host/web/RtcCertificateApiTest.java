package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.host.structured.ClonedValue;
import org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredClone;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcHostTransport;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies WebRTC certificate generation and use with the optional DTLS module. / 선택 DTLS 모듈에서 WebRTC 인증서 생성과 사용을 검증한다. */
public final class RtcCertificateApiTest {
    /** ECDSA parameters required by WebRTC. / WebRTC가 요구하는 ECDSA 매개변수. */
    private static final String ECDSA = "{name:'ECDSA',namedCurve:'P-256',expires:60000}";
    /** RSA parameters required by WebRTC. / WebRTC가 요구하는 RSA 매개변수. */
    private static final String RSA = "{name:'RSASSA-PKCS1-v1_5',modulusLength:2048,publicExponent:new Uint8Array([1,0,1]),hash:'SHA-256'}";
    /** Creates the browser certificate suite. / 브라우저 인증서 시험 모음을 만든다. */
    public RtcCertificateApiTest() {
    }

    /** Checks the factory brand, input validation, expiration and unavailable module. / 팩터리 브랜드, 입력 검증, 만료, 모듈 미사용 환경을 확인한다. */
    public void testRtcCertificateExpirationAndModuleBoundary() throws Exception {
        WebFixture f = secureFixture();
        try {
            Check.equal("function,function", f.js("[typeof RTCPeerConnection.generateCertificate,typeof RTCCertificate].join(',')"),
                    "Window exposes the static factory and brand");
            f.js("var invalid=[], expired, capped, before=Date.now();"
                    + "function generate(options){return RTCPeerConnection.generateCertificate(options);}"
                    + "generate({name:'ECDSA',namedCurve:'P-256',expires:-1}).catch(e=>invalid.push(e.name));"
                    + "generate({name:'ECDSA'}).catch(e=>invalid.push(e.name));"
                    + "generate({name:'ECDSA',namedCurve:'P-384'}).catch(e=>invalid.push(e.name));");
            await(f, "invalid.length===3", "the malformed requests were rejected");
            Check.equal("TypeError,TypeError,NotSupportedError", f.js("invalid.join(',')"), "validation failures");
            if (!RtcHostTransport.isDtlsAvailable()) {
                f.js("generate({name:'ECDSA',namedCurve:'P-256'}).catch(e=>expired=e.name)");
                await(f, "expired==='NotSupportedError'", "certificate factory requires the optional DTLS module");
                return;
            }
            f.js("generate({name:'ECDSA',namedCurve:'P-256',expires:0}).then(c=>expired=c);"
                    + "generate({name:'ECDSA',namedCurve:'P-256',expires:1e13}).then(c=>capped=c);");
            await(f, "!!expired&&!!capped", "expiry-limited certificates were generated");
            Check.equal("true,true,true,InvalidAccessError,TypeError", f.js("var rejected;try{new RTCPeerConnection({certificates:[expired]})}"
                    + "catch(e){rejected=e.name}var type;try{new RTCPeerConnection({certificates:[{}]})}catch(e){type=e.name}"
                    + "[expired instanceof RTCCertificate,capped.expires-before>=31536000000,"
                    + "capped.expires-Date.now()<=31536000000,rejected,type].join(',')"), "expiry, authenticity and maximum lifetime");
        } finally {
            f.scripts.dispose();
        }
    }

    /** Uses issued certificates in a real DTLS association and keeps their identity during ICE restart. /
     * 발급한 인증서를 실제 DTLS에 사용하고 ICE 재시작 중에 식별자를 유지한다. */
    public void testRtcCertificateUsedOnWireAndRetainedOnIceRestart() throws Exception {
        certificateOnWire(ECDSA, ECDSA);
    }

    /** Checks RSA in both DTLS roles with an ECDSA peer. / ECDSA 피어와 DTLS 양쪽 역할에서 RSA를 확인한다. */
    public void testRtcRsaCertificateAuthenticatesInBothRoles() throws Exception {
        certificateOnWire(RSA, ECDSA);
        certificateOnWire(ECDSA, RSA);
    }

    /** Copies certificate handles between Windows while preserving the signing origin. / 인증서 핸들을 창 사이에서 복제하고 서명 오리진을 보존한다. */
    public void testRtcCertificateClonePreservesTheIssuingOrigin() throws Exception {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("Optional TLS module required for a serializable certificate handle");
        }
        WebFixture source = secureFixture();
        WebFixture matching = new WebFixture("https://example.test/second", "<p>Same origin</p>");
        WebFixture foreign = new WebFixture("https://other.test/", "<p>Different origin</p>");
        try {
            source.js("var original;RTCPeerConnection.generateCertificate(" + ECDSA + ").then(x=>original=x)");
            await(source, "!!original", "the origin created its certificate");
            Check.equal("true,true,true,true", source.js("original.privateField=7;var copies=structuredClone([original,original]);"
                    + "[copies[0]!==original,copies[0]===copies[1],copies[0] instanceof RTCCertificate,"
                    + "copies[0].privateField===undefined].join(',')"), "structured clone copies internal slots and preserves graph identity");
            JsRealm from = source.scripts.getRealm();
            ClonedValue serialized = StructuredClone.serializeForMessaging(from, from.getGlobalObject().get("original"), 10000, null, null);
            JsRealm same = matching.scripts.getRealm();
            same.getGlobalObject().createDataProperty("copied", StructuredClone.deserializeForMessaging(same, serialized, null, null));
            JsRealm different = foreign.scripts.getRealm();
            different.getGlobalObject().createDataProperty("copied", StructuredClone.deserializeForMessaging(different, serialized, null, null));
            Check.equal("true", matching.js("var peer=new RTCPeerConnection({certificates:[copied]});peer.close();"
                    + "String(copied instanceof RTCCertificate)"), "same-origin receiving Window can use the cloned signer");
            Check.equal("true,InvalidAccessError", foreign.js("var rejected;try{new RTCPeerConnection({certificates:[copied]})}"
                    + "catch(e){rejected=e.name} [copied instanceof RTCCertificate,rejected].join(',')"),
                    "cross-origin receiver can inspect the certificate but cannot use its private key");
            Check.equal(source.js("original.getFingerprints()[0].value"), foreign.js("copied.getFingerprints()[0].value"),
                    "serializing the handle preserved its public fingerprint");
        } finally {
            foreign.scripts.dispose();
            matching.scripts.dispose();
            source.scripts.dispose();
        }
    }

    /** Negotiates and restarts a real DTLS path using each requested certificate. / 요청한 각 인증서를 사용해 실제 DTLS 경로를 협상·재시작한다. */
    private static void certificateOnWire(String initiatorParameters, String responderParameters) throws Exception {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("Optional TLS module required for an issued certificate on the wire");
        }
        WebFixture f = secureFixture();
        try {
            f.js("var a,b,issues=[],first,initiator,responder,sent,remoteDigest;"
                    + "var create=(p)=>RTCPeerConnection.generateCertificate(p);"
                    + "function signal(o){return a.setLocalDescription(o).then(()=>b.setRemoteDescription(a.localDescription))"
                    + ".then(()=>b.createAnswer()).then(o=>b.setLocalDescription(o)).then(()=>a.setRemoteDescription(b.localDescription))}"
                    + "function fp(s){return s.sdp.match(/a=fingerprint:sha-256 ([0-9A-Fa-f:]+)/)[1].toLowerCase()}"
                    + "Promise.all([create(" + initiatorParameters + "),create(" + responderParameters + ")]).then(cs=>{initiator=cs[0];responder=cs[1];"
                    + "a=new RTCPeerConnection({certificates:[initiator]});b=new RTCPeerConnection({certificates:[responder]});"
                    + "a.onnegotiationneeded=()=>a.createOffer().then(signal).catch(e=>issues.push(e.name));"
                    + "sent=a.createDataChannel('signed');sent.onopen=()=>{first=a.sctp;crypto.subtle.digest('SHA-256',"
                    + "a.sctp.transport.getRemoteCertificates()[0]).then(d=>remoteDigest=Array.from(new Uint8Array(d),"
                    + "x=>x.toString(16).padStart(2,'0')).join(':')).catch(e=>issues.push(e.name))};}).catch(e=>issues.push(e.name));");
            await(f, "!!remoteDigest||issues.length>0", "the explicit certificates were used on the wire");
            Check.equal("", f.js("issues.join(',')"), "certificate generation and negotiation succeeded");
            Check.equal("true,true,true,sha-256", f.js("var fingerprints=initiator.getFingerprints();"
                    + "[fp(a.localDescription)===fingerprints[0].value,fp(b.localDescription)===remoteDigest,"
                    + "responder.getFingerprints()[0].value===remoteDigest,fingerprints[0].algorithm].join(',')"), "SDP pins match signed DER");
            f.js("a.restartIce()");
            await(f, "!!a.sctp&&a.sctp!==first&&a.connectionState==='connected'&&b.connectionState==='connected'",
                    "ICE restart retained usable credentials");
            Check.equal("true", f.js("String(fp(a.localDescription)===initiator.getFingerprints()[0].value)"),
                    "restart preserved the selected certificate");
            f.js("a.close();b.close();var c=new RTCPeerConnection({certificates:[initiator]}), offerAgain;c.createDataChannel('reuse');"
                    + "c.createOffer().then(o=>offerAgain=o)");
            await(f, "!!offerAgain", "closing the endpoint did not release the app's signing identity");
            Check.equal("true", f.js("String(fp(offerAgain)===initiator.getFingerprints()[0].value)"), "certificate can be reused");
        } finally {
            f.scripts.dispose();
        }
    }

    /** Creates a secure fixture with a stable tuple origin. / 고정 튜플 오리진의 보안 시험 문서를 만든다. */
    private static WebFixture secureFixture() {
        return new WebFixture("https://example.test/", "<p>WebRTC certificate</p>");
    }

    /** Drives the script queue while waiting for crypto and UDP work. / 암호 및 UDP 작업을 기다리면서 스크립트 큐를 진행한다. */
    private static void await(WebFixture fixture, String condition, String detail) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
        while (System.nanoTime() < deadline) { // 워커 스레드와 수동 문서 시계를 함께 진행한다.
            if ("true".equals(fixture.js(condition))) {
                return;
            }
            fixture.advance(25);
            Thread.sleep(10);
        }
        Check.equal("true", fixture.js(condition), detail);
    }
}
