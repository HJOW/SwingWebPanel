package org.duckdns.hjow.swingwebpanel.html;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.content.xhtml.XhtmlParser;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.DocumentFragment;
import org.duckdns.hjow.swingwebpanel.dom.DomMutationListener;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.MutationRecord;
import org.duckdns.hjow.swingwebpanel.dom.Node;
import org.duckdns.hjow.swingwebpanel.net.ContentSecurityPolicy;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies installation of meta-delivered CSP in the document tree.
 * 문서 트리에 meta CSP를 설치하는 동작을 검증한다. */
public final class MetaContentSecurityPolicyTest {
    /** Document URL for the test policies. / 시험 정책의 문서 URL. */
    private static final String PAGE = "https://meta-policy.example/page";

    /** Creates this suite. / 이 시험 모음을 만든다. */
    public MetaContentSecurityPolicyTest() {
    }

    /** Verifies policy availability to synchronous observers in parse order with scripting disabled.
     * 스크립트 비활성 상태의 파싱 순서에 따라 동기 관찰자가 정책을 읽는지 검증한다. */
    public void testMarkupInstallsPolicyBeforeLaterInsertionObservers() {
        final Document document = Document.createHtmlDocument();
        document.setScriptingEnabled(false);
        document.setUrl(PAGE);
        final List<String> observed = new ArrayList<String>();
        document.addMutationListener(new DomMutationListener() {
            /** Observes marker elements and the current policy. / 표시 요소와 현재 정책을 관찰한다.
             * @param record mutation record / 변경 기록
             * @param connected whether the parent is connected / 부모의 연결 여부 */
            public void mutated(MutationRecord record, boolean connected) {
                // 정책 설치 앞뒤에 파서가 삽입한 표시 요소를 확인한다.
                for (Node child : record.getAddedNodes()) {
                    if (connected && child instanceof Element && ((Element) child).hasAttribute("id")) {
                        observed.add(((Element) child).getAttribute("id") + ":" + permitsEvaluation(document));
                    }
                }
            }
        });
        HtmlParser parser = new HtmlParser(document, "<!doctype html><html><head><link id='first'>"
                + "<meta id='csp' http-equiv='Content-Security-Policy' content=\"script-src 'none'\"><link id='last'></head></html>");
        parser.setScripting(false);
        parser.run();
        Check.equal(Arrays.asList("first:true", "csp:false", "last:false"), observed, "the pragma applies before reporting its insertion");
    }

    /** Tests insertion, inert and body exclusions and the lifetime of an already applied policy.
     * 삽입과 비활성·본문 제외, 적용한 정책의 수명을 검증한다. */
    public void testDynamicMetaRequiresAnAttachedHeadAndDoesNotFollowAttributeEdits() {
        Document document = HtmlParser.parseDocument("<!doctype html><head><template><meta http-equiv='content-security-policy'"
                + " content=\"script-src 'none'\"></template></head><body><meta http-equiv='content-security-policy'"
                + " content=\"script-src 'none'\"></body>", PAGE, null, false);
        Check.equal(null, document.getContentSecurityPolicy(), "template contents and body meta are inert");
        Element head = (Element) document.getDocumentElement().getFirstChild();
        Element unrelated = document.createElement("meta");
        unrelated.setAttribute("http-equiv", "Content-Security-Policy-Report-Only");
        unrelated.setAttribute("content", "script-src 'none'");
        head.appendChild(unrelated);
        Check.equal(null, document.getContentSecurityPolicy(), "a report-only meta is ignored");

        DocumentFragment fragment = document.createDocumentFragment();
        Element meta = document.createElement("meta");
        meta.setAttribute("http-equiv", "CONTENT-SECURITY-POLICY");
        meta.setAttribute("content", "script-src 'unsafe-eval'");
        fragment.appendChild(meta);
        Check.equal(null, document.getContentSecurityPolicy(), "detached fragment did not change the policy");
        head.appendChild(fragment);
        ContentSecurityPolicy effective = document.getContentSecurityPolicy();
        Check.isTrue(effective != null && permitsEvaluation(document), "fragment insertion installed the meta policy");
        meta.setAttribute("content", "script-src 'none'");
        head.removeChild(meta);
        Check.isTrue(document.getContentSecurityPolicy() == effective, "editing or removing an installed pragma does not replace its policy");
        head.appendChild(meta);
        Check.isFalse(permitsEvaluation(document), "a new insertion applies the current pragma alongside the previous one");
    }

    /** Accepts XHTML meta and confines the pragma to the HTML namespace.
     * XHTML meta를 적용하고 HTML 네임스페이스에만 pragma를 처리한다. */
    public void testXhtmlMetaUsesTheHtmlNamespace() {
        Document xml = XhtmlParser.parseDocument("<html xmlns='http://www.w3.org/1999/xhtml' xmlns:z='urn:foreign'><head>"
                + "<z:meta http-equiv='content-security-policy' content=\"script-src 'none'\"/>"
                + "<meta http-equiv='content-security-policy' content=\"script-src 'unsafe-eval'\"/>"
                + "</head><body/></html>", PAGE).getDocument();
        Check.isTrue(xml.getContentSecurityPolicy() != null && permitsEvaluation(xml), "only the HTML namespaced pragma was installed");
    }

    /** Checks string compilation under the current document policy. / 현재 문서 정책에서 문자열 컴파일 허용 여부를 확인한다.
     * @param document document under test / 시험 대상 문서
     * @return true if compilation is allowed / 컴파일이 허용되면 true */
    private static boolean permitsEvaluation(Document document) {
        ContentSecurityPolicy policy = document.getContentSecurityPolicy();
        return policy == null || policy.permitsScriptEvaluation();
    }
}
