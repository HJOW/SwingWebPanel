package org.duckdns.hjow.swingwebpanel.core;

import org.duckdns.hjow.swingwebpanel.SwingWebPanel;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests autonomous custom elements in a real page. / 실제 페이지에서 자율 맞춤 요소를 검증한다. */
public final class CustomElementsIntegrationTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public CustomElementsIntegrationTest() {
    }

    /** Tests registration, existing elements, fresh creation, and lifecycle delivery. / 등록·기존 요소·새 요소 생성 및 생명 주기 전달을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testAutonomousLifecycle() throws Exception {
        verify("<x-note id=old note='one'></x-note><script>var log=[],old=document.getElementById('old');"
                + "class Note extends HTMLElement {constructor(){super();this.marker=8;}"
                + "static get observedAttributes(){return ['note'];}"
                + "connectedCallback(){log.push('connected:'+this.id);}"
                + "disconnectedCallback(){log.push('removed:'+this.id);}"
                + "attributeChangedCallback(n,a,b,ns){log.push(n+':'+a+':'+b+':'+ns);}}"
                + "var pending=customElements.whenDefined('x-note');"
                + "customElements.define('x-note',Note);"
                + "log.push(old instanceof Note,old.marker,customElements.get('x-note')===Note);"
                + "old.setAttribute('note','two');old.remove();"
                + "var fresh=document.createElement('x-note');log.push(fresh instanceof Note,new Note().localName);"
                + "fresh.id='new';document.body.appendChild(fresh);"
                + "pending.then(c=>{log.push(c===Note);document.title=log.join('|');});</script>",
                "true|8|true|true|x-note|note:null:one:null|connected:old|note:one:two:null|removed:old|connected:new|true");
    }

    /** Tests name and constructor errors and upgrades an explicitly supplied detached tree. / 이름·생성자 오류와 명시적으로 넘긴 분리 트리의 업그레이드를 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testRegistryErrorsAndDetachedUpgrade() throws Exception {
        verify("<script>var log=[],fragment=document.createDocumentFragment(),el=document.createElement('x-late');"
                + "fragment.appendChild(el);class Late extends HTMLElement {constructor(){super();this.mark=5;}}"
                + "function define(n,c){try{customElements.define(n,c)}catch(e){log.push(e.name)}}"
                + "define('Invalid',Late);define('x-arrow',()=>{});define('x-late',Late);define('x-late',Late);define('x-other',Late);"
                + "log.push(el instanceof Late,customElements.getName(Late));customElements.upgrade(fragment);"
                + "log.push(el instanceof Late,el.mark);customElements.whenDefined('invalid').catch(e=>{"
                + "log.push(e.name);document.title=log.join('|');});</script>",
                "SyntaxError|TypeError|NotSupportedError|NotSupportedError|false|x-late|true|5|SyntaxError");
    }

    /** Runs a test page and waits for its result. / 시험 페이지를 실행하고 결과를 기다린다.
     * @param html page source / 페이지 원문
     * @param expected expected title / 기대 제목
     * @throws Exception on failure / 실패 시 */
    private static void verify(String html, String expected) throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setContent("<!doctype html><title>waiting</title><body>" + html, "text/html");
            long deadline = System.currentTimeMillis() + 5000;
            // 문서의 스크립트와 프라미스가 검증 결과를 제목으로 게시할 때까지 기다린다.
            while ("waiting".equals(panel.getTitle()) || panel.getTitle().length() == 0) {
                if (System.currentTimeMillis() >= deadline) {
                    break;
                }
                Thread.sleep(10);
            }
            Check.equal(expected, panel.getTitle(), "custom element page result");
        } finally {
            panel.dispose();
        }
    }
}
