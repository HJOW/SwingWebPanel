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
                "note:null:one:null|connected:old|true|8|true|note:one:two:null|removed:old|true|x-note|connected:new|true");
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

    /** Tests parser is, explicit is, inheritance and adoption. / 파서의 is, 명시적인 is, 상속과 입양을 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testCustomizedBuiltInAndAdoption() throws Exception {
        verify("<button is='x-button' id=old></button><button id=normal></button><script>"
                + "var log=[],old=document.getElementById('old'),normal=document.getElementById('normal');"
                + "class Button extends HTMLButtonElement {constructor(){super();this.marker=9;}"
                + "connectedCallback(){log.push('connected:'+this.id);}"
                + "disconnectedCallback(){log.push('disconnected');}"
                + "adoptedCallback(a,b){log.push('adopted:'+(a===document)+':'+(b===target));}}"
                + "normal.setAttribute('is','x-button');customElements.define('x-button',Button,{extends:'button'});"
                + "var explicit=document.createElement('button',{is:'x-button'});"
                + "log.push(old instanceof Button,old.marker,normal instanceof Button,explicit instanceof Button,"
                + "explicit instanceof HTMLButtonElement,new Button().localName);"
                + "var target=document.implementation.createHTMLDocument('target');target.adoptNode(old);"
                + "log.push(old.ownerDocument===target);document.title=log.join('|');</script>",
                "connected:old|true|9|false|true|true|button|disconnected|adopted:true:true|true");
    }

    /** Tests construction before parser attributes and connection before following scripts. / 파서 속성보다 앞선 생성과 후속 스크립트보다 앞선 연결을 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testParserConstructionAndConnectionOrder() throws Exception {
        verify("<script>var log=[];class Parsed extends HTMLElement {constructor(){super();"
                + "log.push('ctor:'+this.hasAttribute('note')+':'+this.isConnected);}"
                + "static get observedAttributes(){return ['note'];}"
                + "attributeChangedCallback(n,a,b){log.push('attr:'+b);}"
                + "connectedCallback(){log.push('connected:'+this.getAttribute('note')+':'+this.textContent);}}"
                + "customElements.define('x-parsed',Parsed);</script>"
                + "<x-parsed id=parsed note='token'>child</x-parsed>"
                + "<script>log.push(document.getElementById('parsed') instanceof Parsed);document.title=log.join('|');</script>",
                "ctor:false:false|attr:token|connected:token:|true");
    }

    /** Checks that a failed synchronous construction cannot return a partial element. / 실패한 동기 생성이 일부만 초기화된 요소를 반환하지 않는지 확인한다.
     * @throws Exception on failure / 실패 시 */
    public void testFailedConstructionReturnsCleanElement() throws Exception {
        verify("<script>window.onerror=function(){return true;};"
                + "var attempts=0;class Broken extends HTMLElement {constructor(){super();attempts++;this.id='partial';}}"
                + "customElements.define('x-broken',Broken);var result=document.createElement('x-broken');"
                + "document.body.appendChild(result);"
                + "customElements.upgrade(result);document.title=[result.localName,result.id,result instanceof Broken,attempts].join(':');"
                + "</script>", "x-broken::false:1");
    }

    /** Tests tree order and delivery before reentrant operations return. / 트리 순서 및 재진입 연산이 반환하기 전의 전달을 검증한다.
     * @throws Exception on failure / 실패 시 */
    public void testConnectionTreeOrderAndReentry() throws Exception {
        verify("<script>var log=[];class Item extends HTMLElement {"
                + "static get observedAttributes(){return ['value'];}"
                + "attributeChangedCallback(n,a,b){log.push(this.id+':'+b);}"
                + "connectedCallback(){log.push(this.id+'+');if(this.id==='parent'){"
                + "this.firstChild.setAttribute('value','nested');log.push('returned');}}"
                + "disconnectedCallback(){log.push(this.id+'-');}}"
                + "customElements.define('x-item',Item);"
                + "var outer=document.createElement('x-item'),inner=document.createElement('x-item');"
                + "outer.id='parent';inner.id='child';outer.appendChild(inner);"
                + "document.body.appendChild(outer);outer.remove();document.title=log.join('|');</script>",
                "parent+|child+|child:nested|returned|parent-|child-");
    }

    /** Runs a test page and waits for its result. / 시험 페이지를 실행하고 결과를 기다린다.
     * @param html page source / 페이지 원문
     * @param expected expected title / 기대 제목
     * @throws Exception on failure / 실패 시 */
    private static void verify(String html, String expected) throws Exception {
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setContent("<!doctype html><title>waiting</title><body>"
                    + "<script>window.onerror=function(message){document.title='Script error: '+message};</script>"
                    + html, "text/html");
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
