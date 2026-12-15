package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.host.structured.CloneStorageFormat;
import org.duckdns.hjow.swingwebpanel.js.host.structured.CloneStorageFormat.Handles;
import org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredClone;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcCertificateIdentity;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcHostTransport;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies the storage encoding of cloned graphs and opaque process handles. / 복제 그래프와 불투명 프로세스 핸들의 저장 인코딩을 검증한다. */
public final class IndexedDbCloneStorageTest {
    /** Creates the focused test suite. / 집중 검증 스위트를 만든다. */
    public IndexedDbCloneStorageTest() {
    }

    /** Rebuilds a graph in another realm from file-form bytes, preserving binary aliases and string units. / 파일 형식 바이트에서 바이너리 참조 공유와 문자열 부호 단위를 보존하며 다른 렐름에 그래프를 복원한다. */
    public void testGraphRoundTrip() throws Exception {
        WebFixture source = new WebFixture("https://example.test/write", "<p>source</p>");
        WebFixture destination = new WebFixture("https://example.test/read", "<p>destination</p>");
        try {
            source.js("var buf=new ArrayBuffer(4,{maxByteLength:8}),a=new Uint16Array(buf,2),d=new DataView(buf);a[0]=582;"
                    + "var x={buf:buf,a:a,d:d,file:new File(['abc'],'file',{type:'text/plain',lastModified:99}),"
                    + "str:String.fromCharCode(55296,0,45208),big:99999999999999999999n,sparse:[,4],err:new Error('x',{cause:a})};"
                    + "x.map=new Map([[x,x.file]]);x.set=new Set([x]);x.self=x;");
            Handles handles = new Handles();
            byte[] encoded = encode(source.scripts.getRealm(), source.scripts.getRealm().getGlobalObject().get("x"), handles);
            JsRealm to = destination.scripts.getRealm();
            to.getGlobalObject().createDataProperty("x", decode(to, encoded, handles));
            Check.equal("true|true|true|true|true|8|582|true|file|text/plain|99|55296|0|45208|99999999999999999999|true|true",
                    destination.js("[x===x.self,x.map.get(x)===x.file,x.set.has(x),x.a.buffer===x.buf,x.d.buffer===x.buf,"
                            + "x.buf.maxByteLength,x.a[0],x.file instanceof File,x.file.name,x.file.type,x.file.lastModified,"
                            + "x.str.charCodeAt(0),x.str.charCodeAt(1),x.str.charCodeAt(2),String(x.big),!(0 in x.sparse),"
                            + "x.err.cause===x.a].join('|')"), "clone graph round trip");
            reject(to, Arrays.copyOf(encoded, encoded.length - 1), handles);
            byte[] corrupt = encoded.clone();
            corrupt[13] = 127;
            reject(to, corrupt, handles);
        } finally {
            source.scripts.dispose();
            destination.scripts.dispose();
        }
    }

    /** Verifies that RTCCertificate bytes reference a process-local opaque handle and preserve its signer and expiration. / RTCCertificate 바이트가 현재 프로세스의 불투명 핸들을 참조하며 서명기와 만료 시각을 유지하는지 확인한다. */
    public void testCertificateHandleRoundTrip() throws Exception {
        if (!RtcHostTransport.isDtlsAvailable()) {
            Check.skip("The optional TLS module provides the signing identity");
        }
        WebFixture source = new WebFixture("https://example.test/write", "<p>source</p>");
        WebFixture destination = new WebFixture("https://example.test/read", "<p>destination</p>");
        RtcCertificateIdentity signer = RtcCertificateIdentity.generate(System.currentTimeMillis(), 60000, false);
        try {
            JsRealm from = source.scripts.getRealm();
            JsRealm to = destination.scripts.getRealm();
            RtcCertificateObject certificate = new RtcCertificateObject(from.getIntrinsic(RtcCertificateObject.PROTOTYPE),
                    Origin.of("https://example.test/write"), signer);
            Handles handles = new Handles();
            byte[] encoded = encode(from, certificate, handles);
            RtcCertificateObject copy = (RtcCertificateObject) decode(to, encoded, handles);
            Check.isTrue(copy.identity == signer && copy.origin.isSameOrigin(certificate.origin),
                    "certificate continuity is preserved without exporting its signer");
            to.getGlobalObject().createDataProperty("copy", copy);
            Check.equal("true," + signer.getExpires(), destination.js("var p=new RTCPeerConnection({certificates:[copy]});p.close();"
                    + "[copy instanceof RTCCertificate,copy.expires].join()"), "certificate is usable after restoration");
            reject(to, encoded, new Handles());
        } finally {
            signer.discard();
            source.scripts.dispose();
            destination.scripts.dispose();
        }
    }

    /** Serializes a script value to the binary representation. / 스크립트 값을 이진 표현으로 직렬화한다. */
    private static byte[] encode(JsRealm realm, JsValue value, Handles handles) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        CloneStorageFormat.write(new DataOutputStream(bytes), StructuredClone.serialize(realm, value), handles);
        return bytes.toByteArray();
    }

    /** Deserializes a value using the matching opaque handles. / 대응하는 불투명 핸들로 값을 역직렬화한다. */
    private static JsValue decode(JsRealm realm, byte[] bytes, Handles handles) throws IOException {
        DataInputStream input = new DataInputStream(new ByteArrayInputStream(bytes));
        JsValue value = StructuredClone.deserialize(realm, CloneStorageFormat.read(input, handles));
        Check.equal(0, input.available(), "the graph consumes its complete encoding");
        return value;
    }

    /** Verifies that a damaged or unmatched representation fails validation. / 손상되거나 일치하지 않는 표현이 검증에서 실패하는지 확인한다. */
    private static void reject(JsRealm realm, byte[] bytes, Handles handles) throws IOException {
        try {
            decode(realm, bytes, handles);
        } catch (IOException expected) {
            return;
        }
        throw new AssertionError("Invalid IndexedDB graph was accepted");
    }
}
