package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.duckdns.hjow.swingwebpanel.CredentialRequest;
import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.core.frames.FrameTestSupport;
import org.duckdns.hjow.swingwebpanel.credential.CredentialRecord;
import org.duckdns.hjow.swingwebpanel.credential.CredentialStore;
import org.duckdns.hjow.swingwebpanel.testing.Check;
import org.duckdns.hjow.swingwebpanel.testing.TestHttpServer;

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

    /** Checks storage consent, silent opt-in, revocation and abort. / 저장 동의, 묵시적 접근 허용, 철회 및 중단을 확인한다. */
    public void testCredentialStoreConsentAndAbort() throws Exception {
        WebFixture secure = new WebFixture("https://example.test/", "<p>Account</p>");
        Store store = new Store();
        secure.env.credentialStore = store;
        try {
            secure.js("var state='pending', result, nav=navigator.credentials;"
                    + "var entry=new PasswordCredential({id:'alice',password:'only-for-test'});"
                    + "var done=x=>{result=x;state='done'},fail=e=>state=String(e);"
                    + "nav.store(entry).then(done,fail)");
            CredentialRequest save = prompt(secure);
            Check.isTrue(save.isStoring(), "storage needs a save decision");
            Check.equal("https://example.test", save.getOrigin(), "consent names the requesting origin");
            Check.equal("alice", save.getChoices().get(0), "consent sees account label only");
            Check.equal(0, store.records.size(), "no account is stored before consent");
            save.approve(0);
            await(secure, "state==='done'", "the approved write finished");
            Check.equal("https://example.test", store.savedOrigin, "host stores accounts in the document origin");
            Check.equal("undefined", secure.js("typeof result"), "store resolves with undefined");
            secure.js("state='pending';nav.get({password:true,mediation:'silent'}).then(done,fail)");
            await(secure, "state==='done'", "unapproved silent lookup returned");
            Check.equal("true", secure.js("String(result===null)"), "silent lookup returns no unapproved credentials");
            store.silent = true;
            secure.js("state='pending';nav.get({password:true,mediation:'silent'}).then(done,fail)");
            await(secure, "state==='done'", "host opt-in allowed a silent response");
            Check.equal("alice,only-for-test", secure.js("[result.id,result.password].join(',')"), "the matching authorized account was returned");
            Check.equal("https://example.test", secure.env.credentialSharedOrigin, "sharing notifies the user-facing host");
            secure.js("state='pending';nav.preventSilentAccess().then(done,fail)");
            await(secure, "state==='done'", "host silent access preference is revoked");
            Check.isTrue(!store.silent && secure.env.preventSilent, "current component and host both require consent");
            secure.env.credentialRequest = null;
            secure.js("var controller=new AbortController();state='pending';nav.get({password:true,mediation:'required',signal:controller.signal}).then(done,fail)");
            CredentialRequest open = prompt(secure);
            Check.isTrue(!open.isStoring(), "lookup prompts for account selection");
            secure.js("controller.abort('cancelled by site')");
            await(secure, "state==='cancelled by site'", "abort reasons reach the request promise");
            Check.isTrue(!open.isPending(), "aborting dismisses the account chooser");
            secure.env.credentialRequest = null;
            secure.js("state='pending';nav.get({password:true}).then(done,fail)");
            prompt(secure).reject();
            await(secure, "state==='done'&&result===null", "declining the chooser returns no account");
        } finally {
            secure.scripts.dispose();
        }
    }

    /** Checks that two actual localhost origins cannot obtain credentials via a cross-origin frame. /
     * 실제 로컬 오리진 두 개에서 교차 오리진 프레임이 자격 증명을 조회할 수 없는지 확인한다. */
    public void testCredentialStoreRejectsCrossOriginFrame() throws Exception {
        TestHttpServer outer = new TestHttpServer();
        TestHttpServer inner = new TestHttpServer();
        SwingWebPanel panel = FrameTestSupport.newPanel(400, 300);
        Store store = new Store();
        try {
            inner.routeFixed("/", TestHttpServer.Response.html("<script>navigator.credentials.get({password:true})"
                    + ".then(()=>parent.postMessage('unexpected','*'),e=>parent.postMessage(e.name,'*'));</script>"));
            inner.start();
            outer.routeFixed("/", TestHttpServer.Response.html("<script>addEventListener('message',e=>sessionStorage.setItem('reason',e.data));"
                    + "</script><iframe src='" + inner.url("/") + "'></iframe>"));
            outer.start();
            panel.setCredentialStore(store);
            panel.setPage(outer.url("/"));
            FrameTestSupport.awaitStored(panel, "reason", "NotAllowedError");
            Check.equal(null, store.loadedOrigin, "a cross-origin frame cannot query the host backend");
        } finally {
            panel.dispose();
            inner.stop();
            outer.stop();
        }
    }

    /** Checks that replacing the page dismisses a real host prompt and invalidates late approval. /
     * 페이지를 바꾸면 실제 호스트 동의가 닫히고 늦은 승인이 무효가 되는지 확인한다. */
    public void testCredentialStoreNavigationCancelsHostApproval() throws Exception {
        final AtomicReference<CredentialRequest> pending = new AtomicReference<CredentialRequest>();
        final CountDownLatch prompt = new CountDownLatch(1);
        final CountDownLatch dismissed = new CountDownLatch(1);
        SwingWebPanel panel = new SwingWebPanel() {
            /** Records the component's EDT consent callback without persisting credentials. / 저장하지 않고 컴포넌트의 EDT 동의 콜백을 기록한다. */
            @Override
            protected void chooseCredential(CredentialRequest request) {
                request.onCancel(new Runnable() {
                    /** Signals dismissal by the owning document. / 소유 문서가 동의를 닫았음을 알린다. */
                    public void run() {
                        dismissed.countDown();
                    }
                });
                pending.set(request);
                prompt.countDown();
            }
        };
        TestHttpServer site = new TestHttpServer();
        Store store = new Store();
        try {
            site.routeFixed("/", TestHttpServer.Response.html("<script>navigator.credentials.store("
                    + "new PasswordCredential({id:'fixture',password:'test-only'}));</script>"));
            site.start();
            panel.setCredentialStore(store);
            panel.setPage(site.url("/"));
            Check.isTrue(prompt.await(8, TimeUnit.SECONDS), "the active document opened host consent");
            panel.setPage("about:blank");
            Check.isTrue(dismissed.await(8, TimeUnit.SECONDS), "document replacement dismissed consent");
            pending.get().approve(0);
            Check.isTrue(!pending.get().isPending(), "a late response cannot reopen the request");
            Check.equal(null, store.savedOrigin, "late host approval does not write credentials");
        } finally {
            panel.dispose();
            site.stop();
        }
    }

    /** Waits for a host consent request on the manual loop. / 수동 큐에서 호스트 동의 요청이 올 때까지 기다린다. */
    private static CredentialRequest prompt(WebFixture fixture) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (fixture.env.credentialRequest == null && System.nanoTime() < end) { // 작업자 결과와 문서 큐를 함께 진행한다.
            fixture.run();
            Thread.sleep(10L);
        }
        Check.isTrue(fixture.env.credentialRequest != null, "expected a host consent request");
        return fixture.env.credentialRequest;
    }

    /** Waits for a promise reaction on the document loop. / 문서 큐에서 프라미스 반응을 기다린다. */
    private static void await(WebFixture fixture, String test, String detail) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!"true".equals(fixture.js(test)) && System.nanoTime() < end) { // 약속이 확정될 때까지 작업자와 문서에 실행 기회를 준다.
            fixture.run();
            Thread.sleep(10L);
        }
        Check.equal("true", fixture.js(test), detail);
    }

    /** In-memory test host store. / 메모리 안의 시험용 호스트 저장소. */
    private static final class Store implements CredentialStore.SilentAccess {
        /** Test accounts; recording the requester is handled independently. / 요청 오리진을 별도로 기록하는 시험 계정. */
        final List<CredentialRecord> records = new ArrayList<CredentialRecord>();
        /** Fixture preference consumed off the page thread. / 문서 스레드 밖에서 사용하는 시험 환경 설정. */
        volatile boolean silent;
        /** Last origin to query credentials. / 마지막 자격 증명 조회 오리진. */
        volatile String loadedOrigin;
        /** Last origin to save an account. / 마지막 계정 저장 오리진. */
        volatile String savedOrigin;

        /** Returns a snapshot for the requested fixture origin. / 요청한 시험 오리진의 스냅샷을 반환한다. */
        public synchronized List<CredentialRecord> load(String origin) {
            loadedOrigin = origin;
            return new ArrayList<CredentialRecord>(records);
        }

        /** Saves the test data after consent. / 동의 뒤 시험 데이터를 저장한다. */
        public synchronized void save(String origin, CredentialRecord record) {
            savedOrigin = origin;
            records.add(record);
        }

        /** Returns the explicit test preference. / 명시한 시험 설정을 반환한다. */
        public boolean permitsSilentAccess(String origin) { return silent; }

        /** Disables the optional test preference. / 선택 시험 설정을 끈다. */
        public void preventSilentAccess(String origin) { silent = false; }
    }
}
