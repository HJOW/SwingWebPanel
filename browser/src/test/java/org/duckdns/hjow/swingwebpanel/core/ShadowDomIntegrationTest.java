package org.duckdns.hjow.swingwebpanel.core;

/** Tests root isolation and attachment in a real page. / 실제 페이지에서 루트 격리와 연결을 검증한다. */
public final class ShadowDomIntegrationTest {
    /** Creates the test suite. / 시험 모음을 만든다. */
    public ShadowDomIntegrationTest() {
    }

    /** Tests tree-scoped lookup, ordinary and composed roots, and markup. / 트리 범위 조회와 일반·합성 루트, 마크업을 검증한다. */
    public void testRootAndTreeIsolation() throws Exception {
        CustomElementsIntegrationTest.verify("<div id=outer><p id=light>light</p></div><script>"
                + "var host=document.getElementById('outer');"
                + "var root=host.attachShadow({mode:'open',delegatesFocus:true,clonable:true,serializable:true});"
                + "root.innerHTML='<b id=shadow><i>shadow</i></b>';var b=root.getElementById('shadow');"
                + "var clone=host.cloneNode(false);"
                + "document.title=[root instanceof ShadowRoot,root instanceof DocumentFragment,root.host===host,"
                + "root===host.shadowRoot,root.mode,root.delegatesFocus,root.slotAssignment,root.clonable,root.serializable,"
                + "b.getRootNode()===root,b.getRootNode({composed:true})===document,b.isConnected,root.parentNode===null,"
                + "document.querySelector('#shadow')===null,host.querySelector('#shadow')===null,"
                + "root.querySelector('#light')===null,root.innerHTML,clone.shadowRoot.firstChild.firstChild.textContent].join('|');"
                + "</script>", "true|true|true|true|open|true|named|true|true|true|true|true|true|true|true|true|<b id=\"shadow\"><i>shadow</i></b>|shadow");
    }

    /** Tests closed attachment, validation, owner changes, and the host-inclusive cycle guard. / 닫힌 루트, 입력 검사, 소유 문서 변경과 순환 방지를 검증한다. */
    public void testClosedRootAndAdoption() throws Exception {
        CustomElementsIntegrationTest.verify("<script>var host=document.createElement('div'),log=[];"
                + "function attempt(fn){try{fn();log.push('none')}catch(e){log.push(e.name)}}"
                + "attempt(()=>host.attachShadow({}));attempt(()=>host.attachShadow({mode:'bad'}));"
                + "attempt(()=>document.createElement('img').attachShadow({mode:'open'}));"
                + "var root=host.attachShadow({mode:'closed',slotAssignment:'manual'});"
                + "var child=root.appendChild(document.createElement('span'));"
                + "attempt(()=>host.attachShadow({mode:'closed'}));attempt(()=>child.appendChild(host));attempt(()=>root.cloneNode());"
                + "var other=document.implementation.createHTMLDocument('other');other.adoptNode(host);"
                + "log.push(host.shadowRoot===null,root.slotAssignment,root.ownerDocument===other,child.ownerDocument===other,"
                + "child.getRootNode({composed:true})===host,child.isConnected);"
                + "other.body.appendChild(host);log.push(child.getRootNode({composed:true})===other,child.isConnected);"
                + "class Disabled extends HTMLElement{static get disabledFeatures(){return ['shadow'];}}"
                + "customElements.define('x-disabled',Disabled);"
                + "attempt(()=>document.createElement('x-disabled').attachShadow({mode:'open'}));"
                + "document.title=log.join('|');</script>", "TypeError|TypeError|NotSupportedError|NotSupportedError|HierarchyRequestError|"
                + "NotSupportedError|true|manual|true|true|true|false|true|true|NotSupportedError");
    }

    /** Tests parser declarations, root takeover, and ordinary templates in fragment parsing. / 파서 선언, 루트 인수, 조각 파서의 일반 템플릿을 검증한다. */
    public void testDeclarativeShadowRoots() throws Exception {
        CustomElementsIntegrationTest.verify("<script>class Disabled extends HTMLElement {static get disabledFeatures(){return ['shadow']}}"
                + "customElements.define('x-disabled',Disabled);</script>"
                + "<div id=host><template shadowrootmode=OPEN shadowrootclonable shadowrootserializable shadowrootdelegatesfocus"
                + " shadowrootslotassignment=manual><span id=inside><template shadowrootmode=open><b>nested</b></template></span>"
                + "</template><template id=duplicate shadowrootmode=open>ordinary</template></div>"
                + "<p id=closed><template shadowrootmode=closed>closed text</template></p>"
                + "<a id=ineligible><template shadowrootmode=open>ordinary</template></a>"
                + "<x-disabled id=disabled><template shadowrootmode=open>ordinary</template></x-disabled>"
                + "<script>var host=document.getElementById('host'),root=host.shadowRoot,log=[];"
                + "var nested=root.querySelector('#inside').shadowRoot;"
                + "log.push(nested.textContent,root.clonable,root.serializable,root.delegatesFocus,root.slotAssignment,host.children.length);"
                + "function attempt(fn){try{fn();log.push('none')}catch(e){log.push(e.name)}}"
                + "attempt(()=>host.attachShadow({mode:'closed'}));"
                + "log.push(host.attachShadow({mode:'open'})===root,root.childNodes.length);"
                + "attempt(()=>host.attachShadow({mode:'open'}));"
                + "var c=document.getElementById('closed');log.push(c.childNodes.length,c.shadowRoot===null,"
                + "c.attachShadow({mode:'closed'}).childNodes.length);"
                + "log.push(document.getElementById('ineligible').firstElementChild.content.textContent,"
                + "document.getElementById('disabled').firstElementChild.content.textContent);"
                + "host.innerHTML='<p><template shadowrootmode=open>fragment</template></p>';"
                + "log.push(host.firstChild.shadowRoot===null,host.firstChild.firstChild.content.textContent);"
                + "document.title=log.join('|');</script>", "nested|true|true|true|manual|1|NotSupportedError|true|0|"
                + "NotSupportedError|0|true|0|ordinary|ordinary|true|fragment");
    }
}
