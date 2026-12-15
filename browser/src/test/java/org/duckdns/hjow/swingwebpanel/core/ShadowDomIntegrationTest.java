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

    /** Tests first-slot precedence, rename and flattened fallback. / 첫 슬롯 우선순위, 이름 변경과 평탄화된 대체 콘텐츠를 검증한다. */
    public void testNamedSlotsAndFallback() throws Exception {
        CustomElementsIntegrationTest.verify("<script>var host=document.body.appendChild(document.createElement('div'));"
                + "var root=host.attachShadow({mode:'open'}),item=document.createElement('i');item.slot='x';host.appendChild(item);"
                + "root.innerHTML='<slot name=x></slot><slot name=x><b id=duplicate></b></slot>'"
                + "+'<slot><slot name=deep><em id=fallback></em></slot></slot>';"
                + "var slots=root.querySelectorAll('slot'),one=slots[0],two=slots[1],outer=slots[2],inner=slots[3];"
                + "var log=[one instanceof HTMLSlotElement,one.name,one.assignedNodes()[0]===item,"
                + "item.assignedSlot===one,two.assignedElements({flatten:true})[0].id,outer.assignedNodes().length,"
                + "outer.assignedElements({flatten:true})[0].id];"
                + "one.name='renamed';log.push(item.assignedSlot===two);"
                + "item.slot='deep';log.push(item.assignedSlot===inner,outer.assignedElements({flatten:true})[0]===item);"
                + "var text=host.appendChild(document.createTextNode('text'));"
                + "log.push(text.assignedSlot===outer,outer.assignedNodes({flatten:true})[0]===text,outer.assignedElements().length);"
                + "document.title=log.join('|');</script>", "true|x|true|true|duplicate|0|fallback|true|true|true|true|true|0");
    }

    /** Tests ordered manual reassignment and closed-root encapsulation. / 순서를 갖는 수동 재할당과 닫힌 루트의 캡슐화를 검증한다. */
    public void testManualSlotAssignment() throws Exception {
        CustomElementsIntegrationTest.verify("<script>var host=document.body.appendChild(document.createElement('div'));"
                + "var root=host.attachShadow({mode:'closed',slotAssignment:'manual'});root.innerHTML='<slot></slot><slot></slot>';"
                + "var one=root.firstChild,two=root.lastChild,a=host.appendChild(document.createElement('a'));"
                + "var b=host.appendChild(document.createTextNode('b')),log=[];one.assign(b,a,b);"
                + "log.push(one.assignedNodes().map(e=>e.nodeName).join(','),a.assignedSlot===null,b.assignedSlot===null);"
                + "two.assign(b);log.push(one.assignedNodes()[0]===a,two.assignedNodes()[0]===b);"
                + "try{two.assign(document.createComment('wrong'))}catch(e){log.push(e.name)}"
                + "log.push(two.assignedNodes()[0]===b);b.remove();log.push(two.assignedNodes().length);"
                + "host.appendChild(b);log.push(two.assignedNodes()[0]===b);two.assign();log.push(two.assignedNodes().length);"
                + "document.title=log.join('|');</script>", "#text,A|true|true|true|true|TypeError|true|0|true|0");
    }

    /** Tests one bubbling slot notification after mutation observer callbacks. / 변경 관찰자 뒤에 한 번만 버블링하는 슬롯 알림을 검증한다. */
    public void testSlotChangeCheckpoint() throws Exception {
        CustomElementsIntegrationTest.verify("<script>var host=document.body.appendChild(document.createElement('div'));"
                + "var root=host.attachShadow({mode:'open'});root.innerHTML='<slot></slot>';var slot=root.firstChild,log=[];"
                + "root.addEventListener('slotchange',e=>log.push(e.type+':'+e.isTrusted+':'+(e.target===slot)));"
                + "host.addEventListener('slotchange',()=>log.push('host'));"
                + "new MutationObserver(records=>log.push('mutations:'+records.length)).observe(host,{childList:true});"
                + "var child=host.appendChild(document.createElement('b'));child.remove();"
                + "slot.appendChild(document.createElement('i'));log.push('script');"
                + "Promise.resolve().then(()=>document.title=log.join('|'));</script>",
                "script|mutations:2|slotchange:true:true");
    }

    /** Tests closed-root retargeting, composed phases and internal related targets. / 닫힌 루트의 대상 재지정, 합성 단계 및 내부 관련 대상을 검증한다. */
    public void testComposedEventRetargeting() throws Exception {
        CustomElementsIntegrationTest.verify("<script>var host=document.body.appendChild(document.createElement('div'));"
                + "var root=host.attachShadow({mode:'closed'});root.innerHTML='<b></b><i></i>';var inside=root.firstChild,other=root.lastChild,log=[];"
                + "document.addEventListener('probe',e=>log.push('doc-capture:'+e.eventPhase+':'+(e.target===host)+':'+e.composedPath().includes(root)),true);"
                + "host.addEventListener('probe',e=>log.push('host-capture:'+e.eventPhase),true);"
                + "inside.addEventListener('probe',e=>log.push('inside:'+e.eventPhase+':'+(e.composedPath()[0]===inside)));"
                + "root.addEventListener('probe',e=>log.push('root:'+e.eventPhase+':'+(e.target===inside)));"
                + "host.addEventListener('probe',e=>log.push('host:'+e.eventPhase+':'+(e.target===host)));"
                + "document.addEventListener('probe',e=>log.push('doc:'+e.eventPhase));"
                + "var local=new Event('probe',{bubbles:true});inside.dispatchEvent(local);log.push(local.target===null);"
                + "var event=new Event('probe',{composed:true,bubbles:true});inside.dispatchEvent(event);"
                + "log.push(event.target===host,event.composedPath().length);"
                + "inside.dispatchEvent(new Event('probe',{composed:true}));"
                + "root.addEventListener('mouseout',e=>log.push('related:'+(e.relatedTarget===other)));"
                + "host.addEventListener('mouseout',()=>log.push('unexpected'));"
                + "inside.dispatchEvent(new MouseEvent('mouseout',{bubbles:true,composed:true,relatedTarget:other}));"
                + "document.title=log.join('|');</script>", "inside:2:true|root:3:true|true|doc-capture:1:true:false|host-capture:2|"
                + "inside:2:true|root:3:true|host:2:true|doc:3|true|0|doc-capture:1:true:false|host-capture:2|inside:2:true|host:2:true|related:true");
    }

    /** Tests that a light-tree event goes through its closed slot without exposing it. / 일반 트리 이벤트가 닫힌 슬롯을 숨기면서 슬롯을 통해 전달되는지 확인한다. */
    public void testSlottedEventPath() throws Exception {
        CustomElementsIntegrationTest.verify("<script>var host=document.body.appendChild(document.createElement('div'));"
                + "var root=host.attachShadow({mode:'closed'});root.innerHTML='<slot></slot>';var slot=root.firstChild;"
                + "var child=host.appendChild(document.createElement('span')),log=[];"
                + "slot.addEventListener('probe',e=>log.push(e.target===child,e.composedPath()[1]===slot));"
                + "host.addEventListener('probe',e=>log.push(e.eventPhase,e.target===child,e.composedPath().includes(slot)));"
                + "document.addEventListener('probe',e=>log.push(e.target===child,e.composedPath()[1]===host));"
                + "child.dispatchEvent(new Event('probe',{bubbles:true}));document.title=log.join('|');</script>",
                "true|true|3|true|false|true|true");
    }

    /** Tests focus delegation and the active element in each tree scope. / 포커스 위임과 트리 범위별 활성 요소를 검증한다. */
    public void testShadowFocusDelegation() throws Exception {
        CustomElementsIntegrationTest.verify("<script>var host=document.body.appendChild(document.createElement('div'));"
                + "var root=host.attachShadow({mode:'closed',delegatesFocus:true});root.innerHTML='<button id=first></button><input id=auto autofocus>';"
                + "var outside=host.appendChild(document.createElement('button'));outside.focus();"
                + "var log=[document.activeElement===document.body,root.activeElement===null];host.focus();"
                + "log.push(document.activeElement===host,root.activeElement.id);root.firstChild.focus();"
                + "log.push(document.activeElement===host,root.activeElement.id);host.blur();"
                + "log.push(document.activeElement===document.body,root.activeElement===null);document.title=log.join('|');</script>",
                "true|true|true|auto|true|first|true|true");
    }

    /** Tests scope isolation and live changes of owned style sheets. / 시트 범위 격리와 시트 변경의 즉시 적용을 검증한다. */
    public void testScopedStyleSheets() throws Exception {
        CustomElementsIntegrationTest.verify("<style>.paint{color:red} .outside{color:orange}</style>"
                + "<div id=host></div><div id=outside class='paint outside'></div><script>"
                + "var host=document.getElementById('host'),root=host.attachShadow({mode:'open'});"
                + "root.innerHTML='<style>.paint{color:lime} .only{color:blue}</style><b class=paint></b><i class=outside></i>';"
                + "var second=document.body.appendChild(document.createElement('div')).attachShadow({mode:'open'});"
                + "second.innerHTML='<b class=paint></b>';"
                + "function color(node){return getComputedStyle(node).color}"
                + "var outside=document.getElementById('outside'),inside=root.querySelector('.paint');"
                + "var log=[color(outside),color(inside),color(root.querySelector('.outside')),"
                + "color(second.firstChild),document.styleSheets.length,root.styleSheets.length,root.styleSheets[0]===root.firstChild.sheet];"
                + "root.firstChild.textContent='.paint{color:purple}';"
                + "log.push(color(inside),color(outside),document.styleSheets.length);document.title=log.join('|');</script>",
                "rgb(255, 165, 0)|rgb(0, 255, 0)|rgb(0, 0, 0)|rgb(0, 0, 0)|1|1|true|rgb(128, 0, 128)|rgb(255, 165, 0)|1");
    }

    /** Tests featureless host matching and encapsulation priority. / 호스트의 선택자 경계와 캡슐화 우선순위를 검증한다. */
    public void testHostSelectorsAndCascade() throws Exception {
        CustomElementsIntegrationTest.verify("<style>#host{color:red;background:red!important}:host{color:yellow!important}</style>"
                + "<section class=theme><div id=host class=active style='background:red!important'></div></section><script>"
                + "var host=document.getElementById('host'),root=host.attachShadow({mode:'open'});"
                + "root.innerHTML='<style>:host {color:blue;background:blue!important} div {color:yellow!important}"
                + "section b {color:purple!important} :host(.active) > b {color:lime}"
                + " :host-context(.theme) b {background:orange}</style><b></b>';"
                + "var child=root.lastChild,c=getComputedStyle(host),s=getComputedStyle(child);"
                + "var log=[c.color,c.backgroundColor,s.color,s.backgroundColor,host.matches(':host')];"
                + "host.className='';host.parentElement.className='';s=getComputedStyle(child);"
                + "log.push(s.color,s.backgroundColor);document.title=log.join('|');</script>",
                "rgb(255, 0, 0)|rgb(0, 0, 255)|rgb(0, 255, 0)|rgb(255, 165, 0)|false|rgb(255, 0, 0)|rgba(0, 0, 0, 0)");
    }

    /** Tests that slotted styles address the assigned element and respect outer declarations. / slotted 스타일의 배정 요소 선택과 외부 선언 우선순위를 검증한다. */
    public void testSlottedSelectorsAndCascade() throws Exception {
        CustomElementsIntegrationTest.verify("<style>.sample{background:orange;color:red!important}</style>"
                + "<div id=host><div slot=a class=sample id=assigned><b id=nested></b></div><div class=sample id=other></div></div>"
                + "<script>var host=document.getElementById('host'),root=host.attachShadow({mode:'open'});"
                + "root.innerHTML='<style>slot.main::slotted(.sample){color:lime!important;background:blue}"
                + " slot.main::slotted(.sample)::before{content:\"slot\"} ::slotted(span){color:yellow}</style><slot name=a class=main></slot>';"
                + "var assigned=document.getElementById('assigned'),s=getComputedStyle(assigned),log=[s.color,s.backgroundColor,"
                + "getComputedStyle(assigned,'::before').content,getComputedStyle(document.getElementById('other')).color,"
                + "document.querySelector('::slotted(.sample)')===null];"
                + "root.lastChild.className='';log.push(getComputedStyle(assigned).color);"
                + "document.title=log.join('|');</script>", "rgb(0, 255, 0)|rgb(255, 165, 0)|\"slot\"|rgb(255, 0, 0)|true|rgb(255, 0, 0)");
    }

    /** Tests exposure of closed parts, nested remapping, and multi-name matching. / 닫힌 루트의 파트 노출, 중첩 별칭과 이름 여러 개의 매칭을 검증한다. */
    public void testPartSelectorsAndExportParts() throws Exception {
        CustomElementsIntegrationTest.verify("<style>#outer::part(label hot){color:lime} #outer::part(hidden){color:purple}"
                + "#outer::part(label){background:orange!important} #outer::part(label)::before{content:'part'}"
                + "#outer::part(local){color:blue} #outer::part(local):checked{color:maroon}</style>"
                + "<div id=outer></div><script>var host=document.getElementById('outer'),r=host.attachShadow({mode:'closed'});"
                + "r.innerHTML='<div id=inner exportparts=\"name:label,warm:hot\"></div><input type=checkbox checked part=local>';"
                + "var inner=r.firstChild,a=inner.attachShadow({mode:'closed'});"
                + "a.innerHTML='<style>[part]{color:red;background:navy!important}</style><b part=\"name warm\"></b><i part=hidden></i>';"
                + "var shown=a.querySelector('b'),hidden=a.querySelector('i'),s=getComputedStyle(shown);"
                + "var log=[s.color,s.backgroundColor,getComputedStyle(shown,'::before').content,getComputedStyle(hidden).color,"
                + "getComputedStyle(r.lastChild).color,document.querySelector('#outer::part(label)')===null];"
                + "shown.part.remove('warm');log.push(getComputedStyle(shown).color);"
                + "inner.setAttribute('exportparts','hidden');log.push(getComputedStyle(hidden).color);document.title=log.join('|');</script>",
                "rgb(0, 255, 0)|rgb(0, 0, 128)|\"part\"|rgb(255, 0, 0)|rgb(128, 0, 0)|true|rgb(255, 0, 0)|rgb(128, 0, 128)");
    }
}
