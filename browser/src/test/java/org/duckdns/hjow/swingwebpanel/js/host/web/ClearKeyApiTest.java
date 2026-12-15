package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.encryption.ProtectionHeaders;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises secure Clear Key configuration, messages and temporary key lifetimes.
 * 보안 Clear Key 구성, 메시지와 임시 키 수명을 검증한다. */
public final class ClearKeyApiTest {
    /** Common SystemID version-1 box with one KID 00 through 0f. / 00부터 0f인 KID 하나를 담은 공통 SystemID 버전 1 상자. */
    private static final byte[] COMMON = {
        0, 0, 0, 52, 'p', 's', 's', 'h', 1, 0, 0, 0,
        0x10, 0x77, (byte) 0xef, (byte) 0xec, (byte) 0xc0, (byte) 0xb2, 0x4d, 0x02,
        (byte) 0xac, (byte) 0xe3, 0x3c, 0x1e, 0x52, (byte) 0xe2, (byte) 0xfb, 0x4b,
        0, 0, 0, 1, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 0, 0, 0, 0
    };

    /** Checks secure exposure, selected capabilities and immutable returned configuration. / 보안 노출, 선택한 재생 능력과 반환 구성의 독립성을 확인한다. */
    public void testClearKeyAccessAndRestrictions() {
        WebFixture insecure = new WebFixture("http://example.test/", "<p>Insecure</p>");
        WebFixture secure = new WebFixture("https://example.test/", "<p>Secure</p>");
        try {
            Check.equal("undefined,undefined", insecure.js("[typeof navigator.requestMediaKeySystemAccess,typeof MediaKeys].join(',')"),
                    "Encrypted Media is a secure Window API");
            secure.js("var results=[],selected;const nav=navigator;"
                    + "nav.requestMediaKeySystemAccess('org.w3.clearkey',[{label:'rejected',persistentState:'required'},"
                    + "{label:'approved',initDataTypes:['webm','keyids','cenc'],audioCapabilities:["
                    + "{contentType:'audio/mp4;codecs=mp4a.40.2'},{contentType:'audio/mp4;codecs=fLaC',encryptionScheme:'cbcs'}]}])"
                    + ".then(a=>{selected=a;const c=a.getConfiguration();c.audioCapabilities[0].encryptionScheme='mutated';"
                    + "return a.createMediaKeys()}).then(k=>k.setServerCertificate(new Uint8Array([1]))).then(x=>results.push(x));"
                    + "nav.requestMediaKeySystemAccess('com.widevine.alpha',[{}]).catch(e=>results.push(e.name));"
                    + "nav.requestMediaKeySystemAccess('org.w3.clearkey',[{sessionTypes:['persistent-license']}]).catch(e=>results.push(e.name));"
                    + "nav.requestMediaKeySystemAccess('org.w3.clearkey',[{audioCapabilities:[{contentType:'audio/mp4;codecs=flac',encryptionScheme:'cens'}]}])"
                    + ".catch(e=>results.push(e.name))");
            secure.run();
            Check.equal("true,org.w3.clearkey,approved,keyids+cenc,temporary,not-allowed,1,cbcs,NotSupportedError+NotSupportedError+NotSupportedError+false",
                    secure.js("const c=selected.getConfiguration();[selected instanceof MediaKeySystemAccess,selected.keySystem,c.label,"
                    + "c.initDataTypes.join('+'),c.sessionTypes,c.persistentState,c.audioCapabilities.length,c.audioCapabilities[0].encryptionScheme,"
                    + "results.join('+')].join(',')"), "selected capabilities exclude AAC, other key systems and unsupported persistence");
        } finally {
            insecure.scripts.dispose();
            secure.scripts.dispose();
        }
    }

    /** Checks license request, atomic JWK update, live status iteration and key removal. / 라이선스 요청, 원자적 JWK 갱신, 상태 순회와 키 제거를 확인한다. */
    public void testClearKeyTemporarySessionAndStatusMap() {
        WebFixture f = new WebFixture("https://example.test/", "<p>Clear Key</p>");
        try {
            f.js("var gkeys,s,request,st,events=[],enc=new TextEncoder();"
                    + "var kid='AAECAwQFBgcICQoLDA0ODw',key='EBESExQVFhcYGRobHB0eHw',id=Uint8Array.from({length:16},(_,i)=>i);"
                    + "navigator.requestMediaKeySystemAccess('org.w3.clearkey',[{initDataTypes:['keyids']}]).then(x=>x.createMediaKeys()).then(keys=>{"
                    + "gkeys=keys;s=keys.createSession();st=s.keyStatuses;"
                    + "s.onkeystatuseschange=()=>events.push('status:'+st.size);"
                    + "s.onmessage=e=>{request=JSON.parse(new TextDecoder().decode(e.message));events.push(e instanceof MediaKeyMessageEvent&&e.isTrusted?e.messageType:'wrong');"
                    + "s.update(enc.encode(JSON.stringify({keys:[{kty:'oct',kid,k:key}]}))).then(()=>events.push('installed'));};"
                    + "return s.generateRequest('keyids',enc.encode(JSON.stringify({kids:[kid,kid]})));}).then(()=>events.push('generated'));");
            f.run();
            Check.equal("generated,license-request,installed,status:1", f.js("events.join(',')"), "promises settle before the corresponding events");
            Check.equal("true,true,true,1,true,usable,usable,true,1,true,temporary,1", f.js(
                    "var calls=0;st.forEach((value,buffer,map)=>{if(value==='usable'&&map===st&&new Uint8Array(buffer)[15]===15)calls++});"
                    + "[gkeys instanceof MediaKeys,s instanceof MediaKeySession,st===s.keyStatuses,st.size,st.has(id),st.get(id),"
                    + "[...st][0][1],new Uint8Array([...st.keys()][0])[0]===0,calls,Number.isNaN(s.expiration),request.type,request.kids.length].join(',')"),
                    "stable map, key ID byte equality and callbacks");
            ClearKeyObjects.Keys keys = (ClearKeyObjects.Keys) DomBridge.targetOf(f.scripts.getRealm().getGlobalObject().get("gkeys"), ClearKeyObjects.Keys.class);
            byte[] original = keys.keyFor(keyId());
            Check.isTrue(original != null && original[0] == 16 && original[15] == 31, "private key is available to the media decoder");
            original[0] = 0;
            Check.equal(16, keys.keyFor(keyId())[0] & 255, "decoder key snapshot is independent");
            f.js("s.update(enc.encode(JSON.stringify({keys:[{kty:'oct',kid,k:'AAECAwQFBgcICQoLDA0ODw'},"
                    + "{kty:'oct',kid:'AQ',k:'bad'}]}))).catch(e=>events.push(e.name))");
            f.run();
            Check.equal(16, keys.keyFor(keyId())[0] & 255, "malformed license does not partially replace installed keys");
            f.js("s.remove().then(()=>events.push('removed'));");
            f.run();
            Check.equal(null, keys.keyFor(keyId()), "remove destroys the installed key");
            Check.equal("TypeError,removed,status:0", f.js("events.slice(-3).join(',')"), "removal emits updated empty key statuses");
            f.js("const closed=s.closed;s.close().then(()=>events.push('close'));closed.then(()=>events.push('closed'));");
            f.run();
            Check.equal("true,closed,close", f.js("[s.closed===closed].concat(events.slice(-2)).join(',')"), "closed promise retains identity");
        } finally {
            f.scripts.dispose();
        }
    }

    /** Verifies Common SystemID framing and TypeError for a damaged PSSH. / 공통 SystemID 구분과 손상 PSSH의 TypeError를 확인한다.
     * @throws Exception when the standardized fixture fails to parse / 표준 시험 자료를 해석하지 못하면 */
    public void testCencProtectionHeadersAndRequest() throws Exception {
        Check.isTrue(Arrays.equals(keyId(), ProtectionHeaders.ids(COMMON).get(0)), "common PSSH identifier bytes");
        try {
            ProtectionHeaders.ids(Arrays.copyOf(COMMON, COMMON.length - 1));
            throw new AssertionError("truncated PSSH accepted");
        } catch (MediaException expected) {
            Check.equal(MediaException.Kind.CORRUPT, expected.getKind(), "PSSH length validated");
        }
        WebFixture f = new WebFixture("https://example.test/", "<p>CENC</p>");
        try {
            StringBuilder expression = new StringBuilder("new Uint8Array([");
            for (byte value : COMMON) { // 시험 PSSH를 그대로 JavaScript Uint8Array에 전달한다.
                expression.append(value & 255).append(',');
            }
            expression.append("])");
            f.js("var msg,malformed,cert,valid=" + expression + ";"
                    + "navigator.requestMediaKeySystemAccess('org.w3.clearkey',[{initDataTypes:['cenc']}]).then(x=>x.createMediaKeys()).then(k=>{"
                    + "const a=k.createSession(),b=k.createSession();a.onmessage=e=>msg=JSON.parse(new TextDecoder().decode(e.message)).kids[0];"
                    + "a.generateRequest('cenc',valid);b.generateRequest('cenc',valid.subarray(0,valid.length-1)).catch(e=>malformed=e.name);"
                    + "const e=new MediaKeyMessageEvent('message',{messageType:'license-request',message:valid.buffer});cert=e.message===valid.buffer;});");
            f.run();
            Check.equal("AAECAwQFBgcICQoLDA0ODw,TypeError,true", f.js("[msg,malformed,cert].join(',')"), "cenc request and message event");
        } finally {
            f.scripts.dispose();
        }
    }

    /** Returns an independent copy of the fixture's binary key ID. / 시험 키 식별자의 독립 복사본을 반환한다.
     * @return key ID / 키 ID */
    private static byte[] keyId() {
        return Arrays.copyOfRange(COMMON, 32, 48);
    }
}
