package org.duckdns.hjow.swingwebpanel.js.host.web;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests the Credential Management Window objects. / Credential Management의 Window 객체를 시험한다. */
public final class CredentialApiTest {
    /** Creates the credential interface suite. / 자격 증명 인터페이스 시험 모음을 만든다. */
    public CredentialApiTest() {
    }

    /** Checks secure exposure, the native prototypes and type-specific values. / 보안 노출, 네이티브 프로토타입과 타입별 값을 확인한다. */
    public void testSecureCredentialTypesAndCreate() {
        WebFixture insecure = new WebFixture("http://example.test/", "<p>Insecure</p>");
        WebFixture secure = new WebFixture("https://example.test/", "<p>Secure</p>");
        try {
            Check.equal("undefined,undefined", insecure.js("[typeof navigator.credentials,typeof PasswordCredential].join(',')"),
                    "credential management is exposed only in secure Windows");
            Check.equal("true,true,true,true,user,password,example,name,https://example.test/icon.png,undefined", secure.js(
                    "var c=new PasswordCredential({id:'user',password:'example',name:'name',iconURL:'https://example.test/icon.png'});"
                    + "[navigator.credentials===navigator.credentials,navigator.credentials instanceof CredentialsContainer,c instanceof Credential,"
                    + "c instanceof PasswordCredential,c.id,c.type,c.password,c.name,c.iconURL,typeof PublicKeyCredential].join(',')"),
                    "branded secure password credentials and window container");
            Check.equal("true,federated,https://login.example.test,true", secure.js(
                    "var f=new FederatedCredential({id:'user',provider:'https://login.example.test/connect'});"
                    + "[f instanceof Credential,f.type,f.provider,f.protocol===null].join(',')"), "federated provider normalization");
            Check.equal("TypeError,SecurityError,TypeError", secure.js("var errors=[];"
                    + "try{new PasswordCredential({id:'n',password:''})}catch(e){errors.push(e.name)};"
                    + "try{new PasswordCredential({id:'n',password:'p',origin:'https://other.test/'})}catch(e){errors.push(e.name)};"
                    + "try{new FederatedCredential({id:'user',provider:'javascript:1'})}catch(e){errors.push(e.name)};errors.join(',')"),
                    "required fields, legal providers and origin binding");
            secure.js("var created,missing; navigator.credentials.create({federated:{id:'n',provider:'https://login.example.test',"
                    + "protocol:'openidconnect'}}).then(c=>created=c);navigator.credentials.create().then(c=>missing=c)");
            secure.run();
            Check.equal("true,openidconnect,true", secure.js("[created instanceof FederatedCredential,created.protocol,missing===null].join(',')"),
                    "create resolves with the correct subtype or null");
        } finally {
            insecure.scripts.dispose();
            secure.scripts.dispose();
        }
    }

    /** Creates a password from the live successful form entries and autocomplete hints. /
     * 실시간 폼 제출 항목과 자동 완성 힌트에서 암호 자격 증명을 만든다. */
    public void testPasswordCredentialFromFormUsesNewPasswordAndLiveValues() {
        WebFixture secure = new WebFixture("https://example.test/", "<form id=f>"
                + "<input name=user id=u autocomplete=username value='saved'>"
                + "<input name=old type=password autocomplete=current-password value='old'>"
                + "<input name=disabled type=password autocomplete=new-password value='disabled' disabled>"
                + "<input name=updated type=password autocomplete=new-password value='updated'>"
                + "<input name=display autocomplete=nickname value='Display name'></form>");
        try {
            Check.equal("live,updated,Display name", secure.js("document.getElementById('u').value='live';"
                    + "var form=document.getElementById('f'),credential=new PasswordCredential(form);"
                    + "[credential.id,credential.password,credential.name].join(',')"), "form entries match a normal form submission");
            secure.js("var copy;navigator.credentials.create({password:form}).then(c=>copy=c)");
            secure.run();
            Check.equal("true,live,updated", secure.js("[copy instanceof PasswordCredential,copy.id,copy.password].join(',')"),
                    "create supports the same form overload");
        } finally {
            secure.scripts.dispose();
        }
    }
}
