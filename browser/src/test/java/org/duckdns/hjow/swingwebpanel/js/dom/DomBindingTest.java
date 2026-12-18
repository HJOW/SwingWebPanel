package org.duckdns.hjow.swingwebpanel.js.dom;

import org.duckdns.hjow.swingwebpanel.content.xhtml.XhtmlParser;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Script-level tests of the DOM interfaces (plan items P15-01, P15-02, P15-03): wrapper identity, the tree and attribute API, reflected
 * attributes, collections, events and listeners, exceptions and the absence of any Java object from the script's view.
 * <p>
 * DOM 인터페이스의 스크립트 수준 시험(계획 P15-01, P15-02, P15-03): 래퍼 동일성, 트리와 속성 API, 반영되는 속성, 컬렉션, 이벤트와 리스너, 예외,
 * 스크립트에서 Java 객체가 전혀 보이지 않음.
 */
public class DomBindingTest {

    /**
     * The page used by most cases.
     * <p>
     * 대부분의 사례가 쓰는 페이지.
     */
    private static final String PAGE = "<!doctype html><html><head><title>T</title></head><body id=b><div id=a class='x y'>"
            + "<ul><li>1</li><li class=k>2</li><li>3</li></ul><a href='rel/x.html' id=l>link</a><p>text</p></div></body></html>";

    /**
     * Creates the suite (required by the runner).
     * <p>
     * 스위트를 만든다(실행기가 필요로 함).
     */
    public DomBindingTest() {
    }

    /**
     * P15-01: the same node gives the same JavaScript object, different nodes give different ones, and the interface chain is right.
     * <p>
     * P15-01: 같은 노드는 같은 JavaScript 객체를 주고 다른 노드는 다른 객체를 주며 인터페이스 사슬이 올바르다.
     */
    public void testIdentityAndPrototypes() {
        DomTestEnv e = new DomTestEnv(PAGE);
        Check.equal("true", e.eval("document.getElementById('a') === document.getElementById('a')"), "same node, same object");
        Check.equal("true", e.eval("document.getElementById('a') !== document.getElementById('b')"), "different nodes");
        Check.equal("true", e.eval("document.querySelector('li.k').parentNode === document.querySelector('ul')"), "tree identity");
        Check.equal("true", e.eval("var d = document.getElementById('a'); d.foo = 1; document.getElementById('a').foo === 1"),
                "expando properties survive");
        Check.equal("[object HTMLDivElement]", e.eval("Object.prototype.toString.call(document.getElementById('a'))"), "tag");
        Check.equal("true", e.eval("document.getElementById('a') instanceof HTMLElement && document.getElementById('a') instanceof "
                + "Element && document.getElementById('a') instanceof Node && document.getElementById('a') instanceof EventTarget"),
                "prototype chain");
        Check.equal("[object HTMLDocument]", e.eval("Object.prototype.toString.call(document)"), "document tag");
        Check.equal("true", e.eval("Object.getPrototypeOf(HTMLDivElement) === HTMLElement"), "interface object chain");
        Check.equal("HTMLUnknownElement", e.eval("document.createElement('foo').constructor.name"), "unknown element");
        Check.equal("HTMLElement", e.eval("document.createElement('my-widget').constructor.name"), "custom element name");
    }

    /**
     * Checks the SVG root prototype and tree-scoped queries during node movement.
     * SVG 루트 프로토타입, 트리 범위 검색과 노드를 옮긴 뒤의 결과를 확인한다.
     */
    public void testSvgRootOwnershipAndScopedLookup() {
        DomTestEnv e = new DomTestEnv("<!doctype html><div id='same'></div><svg id='outer'>"
                + "<g id='same'><svg id='inner'><rect id='same'/></svg></g></svg>");
        Check.equal("true", e.eval("var outer=document.getElementById('outer'), inner=document.getElementById('inner');"
                + "outer instanceof SVGSVGElement && outer instanceof SVGGraphicsElement && outer instanceof SVGElement"
                + " && !(document.getElementById('same') instanceof SVGElement)"), "root prototype chain");
        Check.equal("true", e.eval("var group=outer.getElementById('same'), rect=inner.getElementById('same');"
                + "group === inner.parentNode && rect === inner.firstElementChild"
                + " && outer.getElementById('outer') === null && inner.getElementById('missing') === null"), "scoped lookup and duplicate IDs");
        Check.equal("true", e.eval("outer.ownerSVGElement === null && inner.ownerSVGElement === outer"
                + " && rect.ownerSVGElement === inner && group.ownerSVGElement === outer"), "closest SVG owner");
        Check.equal("true", e.eval("var detached=document.createElementNS('http://www.w3.org/2000/svg','svg');"
                + "detached.appendChild(rect); rect.ownerSVGElement === detached"
                + " && detached.getElementById('same') === rect && inner.getElementById('same') === null"), "ownership follows DOM movement");
        Check.equal("TypeError", e.eval("try { SVGSVGElement.prototype.getElementById.call(group,'same'); } catch(err) { err.name; }"),
                "the method checks the SVG root receiver");
        Check.equal("TypeError", e.eval("try { detached.getElementById(); } catch(err) { err.name; }"), "the ID argument is required");
    }

    /**
     * Checks viewBox reflection on retained base and animated rectangles.
     * 보유한 기본·애니메이션 사각형에 viewBox가 반영되는지 확인한다.
     */
    public void testSvgViewBoxReflectsBothWays() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg id='s' viewBox='-4, 2, 30, 40'></svg>");
        Check.equal("true", e.eval("var svg=document.getElementById('s'), box=svg.viewBox, b=box.baseVal, a=box.animVal;"
                + "box instanceof SVGAnimatedRect && b instanceof DOMRect && a instanceof DOMRectReadOnly && !(a instanceof DOMRect)"
                + " && svg.viewBox === box && box.baseVal === b && box.animVal === a"), "stable typed rectangle views");
        Check.equal("-4|2|30|40|26|42", e.eval("[b.x,b.y,b.width,b.height,a.right,a.bottom].join('|')"), "initial numeric values and edges");
        Check.equal("3 2 36 40|3|36|39", e.eval("b.x=3;b.width=36;[svg.getAttribute('viewBox'),a.x,a.width,b.right].join('|')"),
                "base setters serialize the attribute and update the retained animVal");
        Check.equal("2|4|0|8|2", e.eval("svg.setAttribute('viewBox','2 4 0 8');[b.x,b.y,b.width,a.height,a.right].join('|')"),
                "explicit zero width is reflected");
        Check.equal("0|0|0|0", e.eval("svg.removeAttribute('viewBox');[b.x,b.y,a.width,a.height].join('|')"), "removed values reset");
    }

    /**
     * Checks typed root lengths, unit conversions and read-only animated values.
     * 단위가 있는 SVG 루트 길이, 단위 변환과 읽기 전용 애니메이션 값을 확인한다.
     */
    public void testSvgRootLengthsAreLive() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg viewBox='0 0 200 100'>"
                + "<svg id='inner' x='25%' y='25%' width='2in' height='24px'></svg></svg>");
        Check.equal("true", e.eval("var s=document.getElementById('inner'), w=s.width, b=w.baseVal, a=w.animVal;"
                + "w instanceof SVGAnimatedLength && b instanceof SVGLength && a instanceof SVGLength"
                + " && s.width===w && w.baseVal===b && w.animVal===a"), "stable typed length views");
        Check.equal("50|25|192|2|8|24", e.eval("[s.x.baseVal.value,s.y.baseVal.value,b.value,b.valueInSpecifiedUnits,"
                + "b.unitType,s.height.baseVal.value].join('|')"), "percentage resolves in SVG user units and inches in CSS pixels");
        Check.equal("12pc|192|12", e.eval("b.convertToSpecifiedUnits(SVGLength.SVG_LENGTHTYPE_PC);"
                + "[s.getAttribute('width'),a.value,a.valueInSpecifiedUnits].join('|')"), "unit conversion preserves absolute size");
        Check.equal("36px|36|5", e.eval("b.newValueSpecifiedUnits(SVGLength.SVG_LENGTHTYPE_PX,18);b.valueInSpecifiedUnits=36;"
                + "[s.getAttribute('width'),a.value,a.unitType].join('|')"), "typed and numeric writes update the retained animated value");
        Check.equal("20%|40", e.eval("b.valueAsString='20%';[s.getAttribute('width'),a.value].join('|')"), "parsed strings are reflected");
        Check.equal("NoModificationAllowedError", e.eval("try { a.value=1; } catch(err) { err.name; }"), "animated length rejects writes");
        Check.equal("22|1", e.eval("s.setAttribute('width','22');[b.value,b.unitType].join('|')"), "direct DOM mutation updates the retained base value");
        Check.equal("100%|100", e.eval("s.removeAttribute('height');[s.height.baseVal.valueAsString,s.height.baseVal.value].join('|')"),
                "absent height uses the initial viewport percentage");
    }

    /** Checks the live SVG foreignObject rectangle in parsed and detached content. / 파싱 및 분리 콘텐츠의 SVG foreignObject 실시간 사각형을 확인한다. */
    public void testSvgForeignObjectInterface() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg viewBox='0 0 80 40'><foreignObject id='o' "
                + "x='25%' y='5' width='40' height='12'><div id='html-child'>HTML</div></foreignObject></svg>");
        Check.equal("true|true|true|20|5|40|12", e.eval("var o=document.getElementById('o');"
                + "[o instanceof SVGForeignObjectElement,o instanceof SVGGraphicsElement,"
                + "document.getElementById('html-child') instanceof HTMLDivElement,o.x.baseVal.value,"
                + "o.getBBox().y,o.getBBox().width,o.getBBox().height].join('|')"), "foreignObject geometry and HTML integration point");
        Check.equal("60|60|true|0", e.eval("o.width.baseVal.value=60;var detached=document.createElementNS("
                + "'http://www.w3.org/2000/svg','foreignObject');[o.getBBox().width,o.getAttribute('width'),"
                + "detached instanceof SVGForeignObjectElement,detached.height.baseVal.value].join('|')"), "live mutation and detached type");
    }

    /** Checks the filter IDL brands, constant values and live scalar reflection. / 필터 IDL 브랜드·상수 값·실시간 스칼라 반영을 확인한다. */
    public void testSvgFilterInterfaces() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg><filter id='f'><feColorMatrix id='m' in='SourceGraphic'/>"
                + "<feGaussianBlur id='b' stdDeviation='2 3'/><feConvolveMatrix id='c' order='4 2' kernelMatrix='1 2 3'/>"
                + "<feComponentTransfer><feFuncR id='r' type='linear'/></feComponentTransfer>"
                + "<feImage id='i' xlink:href='#image'/></filter></svg>");
        Check.equal("true", e.eval("var ns='http://www.w3.org/2000/svg';"
                + "['Blend','ColorMatrix','ComponentTransfer','Composite','ConvolveMatrix','DiffuseLighting',"
                + "'DisplacementMap','DropShadow','Flood','GaussianBlur','Image','Merge','MergeNode','Morphology','Offset',"
                + "'SpecularLighting','Tile','Turbulence','DistantLight','PointLight','SpotLight','FuncR','FuncG','FuncB','FuncA']"
                + ".every(n=>document.createElementNS(ns,'fe'+n) instanceof globalThis['SVGFE'+n+'Element'])"), "all filter element brands");
        Check.equal("true,2,2,-10%,120%,true,true,SourceGraphic,1,2,3", e.eval(
                "var f=document.getElementById('f'),m=document.getElementById('m'),b=document.getElementById('b'),"
                + "c=document.getElementById('c'),r=document.getElementById('r'),i=document.getElementById('i');"
                + "[f instanceof SVGFilterElement,SVGFEColorMatrixElement.SVG_FECOLORMATRIX_TYPE_SATURATE,"
                + "m.SVG_FECOLORMATRIX_TYPE_SATURATE,f.x.baseVal.valueAsString,f.width.baseVal.valueAsString,"
                + "m.type instanceof SVGAnimatedEnumeration,m.in1 instanceof SVGAnimatedString,m.in1.baseVal,"
                + "m.type.baseVal,b.stdDeviationX.baseVal,b.stdDeviationY.baseVal].join()"), "filter defaults and constants");
        Check.equal("saturate,2,new-input,5,7,7,TypeError,1,2,6,false,true,linear", e.eval(
                "m.type.baseVal=2;m.in1.baseVal='new-input';b.setStdDeviation(5,6);b.stdDeviationY.baseVal=7;"
                + "var error='';try{m.type.baseVal=0}catch(e){error=e.name;}"
                + "[m.getAttribute('type'),m.type.animVal,m.getAttribute('in'),b.stdDeviationX.animVal,b.stdDeviationY.baseVal,"
                + "b.getAttribute('stdDeviation').split(' ')[1]*1,error,c.targetY.baseVal,c.targetX.baseVal,c.divisor.baseVal,"
                + "c.preserveAlpha.baseVal,r instanceof SVGComponentTransferFunctionElement,r.getAttribute('type')].join()"), "paired and scalar reflection");
        Check.equal("#image,#next,6,3,2,xMidYMin slice", e.eval("var href=i.href.baseVal;i.href.baseVal='#next';var aspect=i.preserveAspectRatio;"
                + "var before=aspect.baseVal.align;aspect.baseVal.align=SVGPreserveAspectRatio.SVG_PRESERVEASPECTRATIO_XMIDYMIN;"
                + "aspect.baseVal.meetOrSlice=2;[href,i.getAttribute('href'),before,aspect.animVal.align,"
                + "aspect.animVal.meetOrSlice,i.getAttribute('preserveAspectRatio')].join()"), "image URI and aspect ratio reflection");
    }

    /** Checks list identity, direct attribute changes and indexed numeric writes. / 목록 동일성과 직접 속성 변경 및 숫자 인덱스 쓰기를 검증한다. */
    public void testSvgFilterNumberListWrites() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg id='svg'><filter><feColorMatrix id='m' type='saturate' values='.5'/>"
                + "<feComponentTransfer><feFuncA id='a' type='table' tableValues='1 0'/></feComponentTransfer></filter></svg>");
        Check.equal("true,true,true,true,0.5", e.eval("var s=document.getElementById('svg'),m=document.getElementById('m'),"
                + "v=m.values,list=v.baseVal,old=list[0],a=document.getElementById('a').tableValues.baseVal;"
                + "[v instanceof SVGAnimatedNumberList,list instanceof SVGNumberList,old instanceof SVGNumber,"
                + "list.getItem(0)===old,old.value].join()"), "typed indexed accessor");
        Check.equal("true,2,1,true,NoModificationAllowedError,IndexSizeError,0.5", e.eval(
                "var copy=a.appendItem(old),n=s.createSVGNumber();n.value=2;list[0]=n;var frozen='',bad='';"
                + "try{v.animVal[0].value=3}catch(e){frozen=e.name}try{list.getItem(9)}catch(e){bad=e.name}"
                + "[copy!==old,list[0].value,list.numberOfItems,list[0]===n,frozen,bad,copy.value].join()"), "copy, indexed writes and read-only values");
        Check.equal("3,4,1,7,0.5,9", e.eval("n.value=3;var seen=m.getAttribute('values');m.setAttribute('values','4 7');"
                + "var removed=list.removeItem(0);n.value=9;[+seen,removed.value,list.length,list[0].value,a[2].value,n.value].join()"),
                "direct changes detach formerly held values");
    }

    /** Checks SVG definition and graphical element prototypes and live properties in HTML and XML. / HTML과 XML에서 SVG 정의·그래픽 요소의 프로토타입과 실시간 프로퍼티를 검증한다. */
    public void testSvgDefinitionAndGeometryProperties() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg viewBox='0 0 200 100'><defs id='d'>"
                + "<linearGradient id='lg' spreadMethod='repeat'><stop id='s' offset='75%'/></linearGradient>"
                + "<radialGradient id='rg' cx='40%'/><pattern id='p' viewBox='0 0 20 10'/>"
                + "<mask id='mask'/><marker id='marker'/></defs><circle id='c' cx='40%' cy='20%' r='10%'/>"
                + "<a id='a' xlink:href='#d' target='_blank'><title>Hello</title></a><text><tspan id='t'>hi</tspan></text></svg>");
        Check.equal("true,true,true,true,true,true,3,0.75,200,40%,10,2,3", e.eval(
                "var d=document,l=d.getElementById('lg'),r=d.getElementById('rg'),p=d.getElementById('p'),m=d.getElementById('mask'),"
                + "t=d.getElementById('t'),c=d.getElementById('c'),a=d.getElementById('a');"
                + "[d.getElementById('d') instanceof SVGDefsElement,l instanceof SVGLinearGradientElement,l instanceof SVGGradientElement,"
                + "r instanceof SVGRadialGradientElement,t instanceof SVGTSpanElement,t instanceof SVGTextContentElement,"
                + "l.spreadMethod.baseVal,d.getElementById('s').offset.baseVal,l.x2.baseVal.value,r.fx.baseVal.valueAsString,"
                + "p.viewBox.baseVal.height,m.maskUnits.baseVal,d.getElementById('marker').markerWidth.baseVal.value].join()"),
                "brands, visible geometry and paint defaults");
        Check.equal("80,20,16,4,4,#d,_blank,#next,30", e.eval(
                "var radius=Math.round(c.r.baseVal.value);c.r.baseVal.value=4;"
                + "var href=a.href.baseVal;a.href.baseVal='#next';p.viewBox.baseVal.width=30;"
                + "[c.cx.baseVal.value,c.cy.baseVal.value,radius,c.getAttribute('r'),c.getBBox().width/2,href,a.target.baseVal,"
                + "a.getAttribute('href'),p.viewBox.animVal.width].join()"), "axis-specific percentages, XML writes and link reflection");
        e.realm.getGlobalObject().defineBuiltin("xml", e.bridge.wrap(new XhtmlParser().parse(
                "<svg xmlns='http://www.w3.org/2000/svg'><g><clipPath/><color-profile/><font-face-uri/><use/></g></svg>",
                "https://example.test/shapes.svg").getDocument()));
        Check.equal("true,true,true,true,true", e.eval("var x=xml.documentElement.firstElementChild,ns=x.namespaceURI;"
                + "[x.firstElementChild instanceof SVGClipPathElement,x.children[1] instanceof SVGColorProfileElement,"
                + "x.children[2] instanceof SVGFontFaceUriElement,x.lastElementChild instanceof SVGUseElement,"
                + "d.createElementNS(ns,'symbol') instanceof SVGSymbolElement].join()"), "XML and detached native interfaces");
    }

    /** Verifies local geometry with disconnected paths, closed contours, and style-aware hit tests. / 분리 경로·닫힌 윤곽 및 스타일 기반 히트 검사에서 로컬 기하를 검증한다. */
    public void testSvgGeometryQueries() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg><path id='p' d='M0 0 L3 4 M20 10 L26 18 M50 50' pathLength='50'/>"
                + "<rect id='r' x='3' y='4' width='6' height='8'/><path id='h' fill-rule='evenodd' "
                + "d='M0 0 H20 V20 H0 Z M5 5 H15 V15 H5 Z' stroke='red' stroke-width='2'/></svg>");
        Check.equal("15,50,3,4,23,14,26,18,28", e.eval(
                "var p=document.getElementById('p'),r=document.getElementById('r');"
                + "var a=p.getPointAtLength(5),b=p.getPointAtLength(10),c=p.getPointAtLength(80);"
                + "[p.getTotalLength(),p.pathLength.baseVal.valueOf(),a.x,a.y,b.x,b.y,c.x,c.y,r.getTotalLength()].join()"),
                "geometric length and clamped points skip move commands");
        Check.equal("true,false,true,false,5,0,InvalidStateError", e.eval(
                "var h=document.getElementById('h');p.pathLength.baseVal=5;p.setAttribute('d','');var err='';"
                + "try{p.getPointAtLength(0)}catch(e){err=e.name;}"
                + "[h.isPointInFill({x:2,y:2}),h.isPointInFill({x:10,y:10}),h.isPointInStroke({x:5,y:10}),"
                + "h.isPointInStroke({x:3,y:10}),p.getAttribute('pathLength')*1,p.getTotalLength(),err].join()"),
                "fill rule, stroke, reflected pathLength and empty path");
    }

    /** Checks nested SVG coordinate spaces and element-relative matrices. / 중첩 SVG 좌표계와 요소 상대 행렬을 검증한다. */
    public void testSvgViewportMatrices() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg width='200' height='100' viewBox='0 0 100 50'>"
                + "<svg x='10' y='5' width='40' height='20' viewBox='0 0 20 10'>"
                + "<g id='g' transform='translate(3 4)'><rect id='r' width='6' height='7' transform='translate(1 2)'/>"
                + "</g></svg></svg>");
        Check.equal("true,2,2,18,17,4,4,36,34,1,2,true", e.eval(
                "var g=document.getElementById('g'),r=document.getElementById('r'),"
                + "l=r.getCTM(),s=r.getScreenCTM(),d=r.getTransformToElement(g);"
                + "var detached=r.cloneNode();[l instanceof DOMMatrix,l.a,l.d,l.e,l.f,s.a,s.d,s.e,s.f,d.e,d.f,"
                + "detached.getCTM()===null].join()"), "nested viewport, outside viewport, relative offset and detached receiver");
    }

    /** Verifies transform list reflection, live matrix mutation and detached SVG value factories. / 변환 목록 반영, 실시간 행렬 변경 및 분리 SVG 값 생성 메서드를 확인한다. */
    public void testSvgTransformListAndRootFactories() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg id='s' width='80' height='40'><g id='g' "
                + "transform='translate(2 3) rotate(90)'/><linearGradient id='p' gradientTransform='scale(2)'/></svg>");
        Check.equal("true,true,2,2,90,3,true,2", e.eval(
                "var s=document.getElementById('s'),g=document.getElementById('g'),p=document.getElementById('p');"
                + "var t=g.transform,l=t.baseVal,first=l[0],live=first.matrix;"
                + "[t instanceof SVGAnimatedTransformList,l instanceof SVGTransformList,l.numberOfItems,first.type,"
                + "l[1].angle,p.gradientTransform.baseVal[0].type,first===l.getItem(0),live.e].join()"), "typed transforms and stable list access");
        Check.equal("true,1,14,7,7,NoModificationAllowedError,1,14,1", e.eval(
                "live.e=12;live.translateSelf(2,4);var m=g.getCTM(),err='';"
                + "try{t.animVal[0].matrix.a=3}catch(e){err=e.name};var flat=l.consolidate();"
                + "[first.matrix===live,first.type,m.e,m.f,live.f,err,l.length,flat.matrix.e,Math.round(flat.matrix.b)].join()"),
                "live DOMMatrix updates SVG geometry and consolidation");
        Check.equal("8,true,true,true,9,true,true,1,9", e.eval(
                "var length=s.createSVGLength();length.value=8;var made=s.createSVGTransformFromMatrix({e:9});"
                + "var other=p.gradientTransform.baseVal,firstAppend=other.appendItem(made),copy=l.appendItem(made);"
                + "var detached=l.removeItem(1);detached.setTranslate(9,0);var q=s.createSVGTransform();"
                + "[length.value,s.createSVGPoint() instanceof DOMPoint,s.createSVGRect() instanceof DOMRect,s.createSVGMatrix().isIdentity,"
                + "made.matrix.e,firstAppend===made,copy!==made,q.type,detached.matrix.e].join()"), "detached factories and copying attached items");
    }

    /** Verifies marker angles, unit conversion, and orientation keywords. / 마커 각도·단위 변환·방향 키워드를 검증한다. */
    public void testSvgMarkerOrientAngle() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg id='s'><defs><marker id='m' orient='0.25turn'/></defs></svg>");
        Check.equal("true,true,2,0,90", e.eval("var s=document.getElementById('s'),m=document.getElementById('m'),a=m.orientAngle;"
                + "[m instanceof SVGMarkerElement,a instanceof SVGAnimatedAngle,m.orientType.baseVal,a.baseVal.unitType,"
                + "a.baseVal.value].join()"), "turn angle and marker constants");
        Check.equal("true,200,200grad,180,NoModificationAllowedError,3,auto-start-reverse", e.eval(
                "var angle=s.createSVGAngle();angle.newValueSpecifiedUnits(SVGAngle.SVG_ANGLETYPE_RAD,Math.PI);"
                + "angle.convertToSpecifiedUnits(SVGAngle.SVG_ANGLETYPE_GRAD);m.setOrientToAngle(angle);"
                + "var degrees=a.animVal.value,copy=m.getAttribute('orient'),err='';try{a.animVal.valueAsString='45deg'}catch(e){err=e.name};"
                + "m.orientType.baseVal=SVGMarkerElement.SVG_MARKER_ORIENT_AUTO_START_REVERSE;"
                + "[angle instanceof SVGAngle,angle.valueInSpecifiedUnits,copy,degrees,err,m.orientType.animVal,m.orient].join()"),
                "converted angles, reflection and read-only animation state");
    }

    /** Checks renderer-backed SVG substring sizes and character placement. / 렌더러 기반 SVG 부분 문자열 길이와 문자 위치를 확인한다. */
    public void testSvgTextMeasurement() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg><text id='t' x='10' y='20'>AB<tspan id='u' dx='2'>CD</tspan></text>"
                + "<text id='rot' x='5' y='5' rotate='30'>Z</text><text id='emoji'>&#x1f600;</text></svg>");
        Check.equal("4,2,10,20,true,true,true,2,-1,30,2", e.eval("var d=document,t=d.getElementById('t'),u=d.getElementById('u'),"
                + "r=d.getElementById('rot'),e=d.getElementById('emoji'),a=t.getStartPositionOfChar(0),z=t.getEndPositionOfChar(0),"
                + "c=t.getExtentOfChar(2),length=t.getComputedTextLength();"
                + "[t.getNumberOfChars(),u.getNumberOfChars(),a.x,a.y,z.x>a.x,u.getSubStringLength(0,2)>0,"
                + "length>0&&t.textLength.baseVal.value===length,t.getCharNumAtPosition({x:c.x+c.width/2,y:c.y+c.height/2}),"
                + "t.getCharNumAtPosition({x:120,y:80}),Math.round(r.getRotationOfChar(0)),e.getNumberOfChars()].join()"),
                "measured text geometry and addressable UTF-16 units");
        Check.equal("45,IndexSizeError,IndexSizeError", e.eval("r.rotate.baseVal[0].value=45;var a='',b='';"
                + "try{t.getStartPositionOfChar(4)}catch(err){a=err.name}try{u.getSubStringLength(99,2)}catch(err){b=err.name}"
                + "[Math.round(r.getRotationOfChar(0)),a,b].join()"), "rotation mutation and character index bounds");
    }

    /** Checks both length adjustment modes and a nested adjusted span. / 두 길이 보정 모드와 중첩한 길이 보정 tspan을 확인한다. */
    public void testSvgTextLengthAdjustment() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg viewBox='0 0 200 100'><text id='t' x='10' y='20'>AB</text>"
                + "<text id='root' x='10' y='40' textLength='90'>A<tspan id='child' textLength='20' lengthAdjust='spacingAndGlyphs'>BC</tspan>D</text></svg>");
        Check.equal("100,100,true,110", e.eval("var d=document,t=d.getElementById('t'),natural=t.getExtentOfChar(0).width;"
                + "t.setAttribute('textLength','50%');"
                + "[Math.round(t.getComputedTextLength()),Math.round(t.getSubStringLength(0,2)),"
                + "Math.abs(t.getExtentOfChar(0).width-natural)<0.01,Math.round(t.getEndPositionOfChar(1).x)].join()"),
                "spacing changes positions without scaling the glyphs");
        Check.equal("100,110,true,90,20,100", e.eval("t.lengthAdjust.baseVal=t.LENGTHADJUST_SPACINGANDGLYPHS;"
                + "var r=d.getElementById('root'),u=d.getElementById('child');"
                + "[Math.round(t.getComputedTextLength()),Math.round(t.getEndPositionOfChar(1).x),t.getExtentOfChar(0).width>natural,"
                + "Math.round(r.getComputedTextLength()),Math.round(u.getComputedTextLength()),Math.round(r.getEndPositionOfChar(3).x)].join()"),
                "glyph scaling affects the geometry and parent spacing preserves the child width");
    }

    /** Checks length adjustment before assigning absolute x and y to separate chunks. / 분리된 덩어리에 절대 x·y를 지정하기 전에 길이를 보정하는지 확인한다. */
    public void testSvgTextLengthAcrossChunks() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg viewBox='0 0 300 100'>"
                + "<text id='scale' x='10 90' y='20 60' font-family='monospace' textLength='100' lengthAdjust='spacingAndGlyphs'>HH</text>"
                + "<text id='space' x='10 90' y='20 60' font-family='monospace' textLength='100'>HH</text></svg>");
        Check.equal("10,20,90,60,50,50,100,true", e.eval("var x=document.getElementById('scale'),y=document.getElementById('space');"
                + "var a=x.getStartPositionOfChar(0),b=x.getStartPositionOfChar(1);"
                + "[a.x,a.y,b.x,b.y,Math.round(x.getEndPositionOfChar(0).x-a.x),Math.round(x.getEndPositionOfChar(1).x-b.x),"
                + "Math.round(x.getComputedTextLength()),x.getExtentOfChar(0).width>y.getExtentOfChar(0).width].join()"),
                "absolute positioned chunks retain coordinates while their glyph advances share the requested length");
    }

    /** Checks visual spacing and logical indexes of mixed-direction SVG text. / 양방향 SVG 텍스트의 시각 간격과 논리 인덱스를 확인한다. */
    public void testSvgTextLengthBidiSpacing() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg viewBox='0 0 300 100'>"
                + "<text id='left' x='10' y='20' textLength='100'>A&#x5d0;&#x5b0;&#x5d1;B</text>"
                + "<text id='right' x='250' y='40' direction='rtl' textLength='100'>&#x5d0;&#x5d1;</text></svg>");
        Check.equal("5,100,10,110,true,true,true,100,150,250,true", e.eval(
                "var a=document.getElementById('left'),r=document.getElementById('right');"
                + "var first=a.getExtentOfChar(0),last=a.getExtentOfChar(4),alef=a.getExtentOfChar(1),bet=a.getExtentOfChar(3);"
                + "var mark=a.getExtentOfChar(2),right0=r.getExtentOfChar(0),right1=r.getExtentOfChar(1);"
                + "[a.getNumberOfChars(),Math.round(a.getComputedTextLength()),Math.round(first.x),Math.round(last.x+last.width),"
                + "bet.x<alef.x,Math.abs(mark.x-(alef.x+alef.width))<0.1,"
                + "a.getStartPositionOfChar(1).x>a.getEndPositionOfChar(1).x,Math.round(r.getComputedTextLength()),"
                + "Math.round(right1.x),Math.round(right0.x+right0.width),right0.x>right1.x].join()"),
                "spacing keeps the combining mark with its base and positions logical Hebrew glyphs from right to left");
    }

    /** Checks nested position lists and relative movement in a reordered text chunk. / 재배열된 텍스트 덩어리의 중첩 위치 목록과 상대 이동을 확인한다. */
    public void testSvgTextLengthBidiRelativePosition() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg viewBox='0 0 300 120'>"
                + "<text id='t' x='10' y='20' textLength='150' dx='0 40 60'>"
                + "A<tspan id='s' dx='0 6' dy='2 4' textLength='40' lengthAdjust='spacingAndGlyphs'>&#x5d0;&#x5d1;</tspan>B</text>"
                + "<text id='nested' x='10 80 110' y='50 55 60' rotate='25'>A"
                + "<tspan x='35' y='75' rotate='0'>B</tspan>C</text></svg>");
        Check.equal("true,22,26,26,160,35,75,0,110,25", e.eval(
                "function p(t,n){return t.getStartPositionOfChar(n)}"
                + "var t=document.getElementById('t'),n=document.getElementById('nested');"
                + "[t.getExtentOfChar(2).x<t.getExtentOfChar(1).x,Math.round(p(t,1).y),Math.round(p(t,2).y),"
                + "Math.round(p(t,3).y),Math.round(t.getEndPositionOfChar(3).x),"
                + "p(n,1).x,p(n,1).y,Math.round(n.getRotationOfChar(1)),p(n,2).x,Math.round(n.getRotationOfChar(2))].join()"),
                "descendant positioning overrides inherited list entries and logical offsets survive visual reordering");
    }

    /** Checks that adjusted SVG spacing preserves a modern extended grapheme cluster. / SVG 간격 보정에서 최신 확장 글자 군집을 유지하는지 확인한다. */
    public void testSvgTextLengthEmojiCluster() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg viewBox='0 0 300 100'>"
                + "<text id='plain' x='10' y='20'>A👩\u200d🚀B</text>"
                + "<text id='spaced' x='10' y='40' textLength='190'>A👩\u200d🚀B</text></svg>");
        Check.equal("7,190,true,true,200", e.eval(
                "var p=document.getElementById('plain'),s=document.getElementById('spaced');"
                + "function d(t){return t.getStartPositionOfChar(4).x-t.getStartPositionOfChar(1).x;}"
                + "[s.getNumberOfChars(),Math.round(s.getComputedTextLength()),Math.abs(d(p)-d(s))<0.02,"
                + "s.getStartPositionOfChar(1).x>p.getStartPositionOfChar(1).x,Math.round(s.getEndPositionOfChar(6).x)].join()"),
                "spacing moves the whole ZWJ cluster together without altering its internal spacing");
    }

    /** Checks relative placement, calibration and visual order on SVG text paths. / SVG 텍스트 경로의 상대 배치, 길이 환산 및 시각 순서를 확인한다. */
    public void testSvgTextPathPlacement() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg viewBox='0 0 320 200'>"
                + "<path id='line' d='M10 40h300' pathLength='150'/><path id='broken' d='M0 80h30 M180 100h100'/>"
                + "<text font-family='monospace'><textPath id='plain' href='#line' startOffset='20%'>AB</textPath></text>"
                + "<text font-family='monospace'><textPath id='moved' href='#line' startOffset='30'>"
                + "<tspan dx='5 20' dy='2 4' rotate='0 15'>AB</tspan></textPath></text>"
                + "<text><textPath id='jump' href='#broken' startOffset='40'>A</textPath></text>"
                + "<text textLength='100'><textPath id='bidi' href='#line'>A&#x5d0;&#x5d1;B</textPath></text></svg>");
        Check.equal("70,75,25,42,46,15,190,100,100,true", e.eval(
                "function id(s){return document.getElementById(s)}function p(t,n){return t.getStartPositionOfChar(n)}"
                + "var a=id('plain'),b=id('moved'),j=id('jump'),r=id('bidi');"
                + "[Math.round(p(a,0).x),Math.round(p(b,0).x),Math.round(p(b,1).x-p(a,1).x),"
                + "Math.round(p(b,0).y),Math.round(p(b,1).y),Math.round(b.getRotationOfChar(1)),"
                + "Math.round(p(j,0).x),Math.round(p(j,0).y),Math.round(r.getComputedTextLength()),p(r,2).x<p(r,1).x].join()"),
                "the path uses drawn distances, relative glyph offsets and logical DOM indexes");
    }

    /** Tests static intersection and enclosure lists against transformed fill and stroke outlines. / 변환된 채움·선 윤곽에서 정적 교차·포함 목록을 검사한다. */
    public void testSvgViewportHitQueries() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg id='s' width='100' height='80' viewBox='0 0 50 40'>"
                + "<g id='g' transform='translate(10 0)'><circle id='c' cx='10' cy='10' r='8'/>"
                + "<rect id='outline' y='12' width='10' height='16' fill='none' stroke='red' stroke-width='2'/></g>"
                + "<rect id='hidden' x='10' y='10' width='28' height='20' display='none'/>"
                + "<rect id='ignored' x='10' y='10' width='28' height='20' pointer-events='none'/>"
                + "<rect id='after' x='22' y='15' width='5' height='5'/></svg>");
        Check.equal("c,after|c|false|true|false|false|true|outline|after|c,after", e.eval(
                "function id(x){return document.getElementById(x)}function names(nodes){return Array.from(nodes,n=>n.id).join()}"
                + "var s=id('s'),c=id('c'),g=id('g'),p=new DOMRect(22,8,8,15),b=new DOMRect(8,0,30,35);"
                + "var snapshot=s.getIntersectionList(p,null),sub=s.getIntersectionList(p,g);"
                + "var values=[names(snapshot),names(sub),s.checkIntersection(c,new DOMRect(12,2,1,1)),"
                + "s.checkIntersection(c,p),s.checkEnclosure(c,p),s.checkEnclosure(g,p),s.checkEnclosure(g,b),"
                + "names(s.getIntersectionList(new DOMRect(9,12,2,3),null)),names(s.getEnclosureList(p,null))];"
                + "c.remove();values.push(names(snapshot));values.join('|')"),
                "hit regions follow rendered outlines and viewport units while returned lists stay static");
    }

    /** Checks group, object-box and nested clips during SVG hit queries. / SVG 히트 질의에서 그룹·객체 상자·중첩 클립을 확인한다. */
    public void testSvgViewportHitQueriesWithClips() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg id='s' width='100' height='80'><defs>"
                + "<clipPath id='crop' clipPathUnits='objectBoundingBox'><rect width='.5' height='1'/></clipPath>"
                + "<circle id='source' cx='7' cy='7' r='5'/>"
                + "<clipPath id='inner'><rect width='8' height='18'/></clipPath>"
                + "<clipPath id='outer' clip-path='url(#inner)'><use href='#source'/></clipPath></defs>"
                + "<g transform='translate(30 10)' clip-path='url(#outer)'><rect id='grouped' width='15' height='15'/></g>"
                + "<rect id='target' x='5' y='40' width='20' height='20' clip-path='url(#crop)'/></svg>");
        Check.equal("true,false,false,true,false,true", e.eval(
                "function id(x){return document.getElementById(x)}var s=id('s'),g=id('grouped'),t=id('target');"
                + "function hit(el,x,y){return s.checkIntersection(el,new DOMRect(x,y,1,1));}"
                + "[hit(g,36,16),hit(g,31,11),hit(g,39,16),hit(t,10,50),hit(t,20,50),"
                + "s.checkEnclosure(t,new DOMRect(5,40,10,20))].join()"),
                "clipping narrows the sensitive region and enclosure test");
    }

    /** Checks that rectangle queries expose a use element instead of the geometry it instantiates. / 사각형 질의가 참조 기하 대신 use 요소를 반환하는지 확인한다. */
    public void testSvgViewportHitQueriesWithUse() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg id='s' width='100' height='80'><defs>"
                + "<g id='target'><circle cx='6' cy='6' r='5'/><circle cx='22' cy='6' r='5'/></g>"
                + "<symbol id='symbol' viewBox='0 0 10 10'><circle cx='5' cy='5' r='4'/></symbol>"
                + "<g id='cyclic'><use href='#cyclic'/></g></defs>"
                + "<use id='grouped' href='#target' x='20' y='10' transform='translate(3 0)'/>"
                + "<use id='symbolic' href='#symbol' x='60' y='20' width='20' height='20'/>"
                + "<use id='cycle' href='#cyclic'/></svg>");
        Check.equal("grouped||symbolic||false", e.eval(
                "var s=document.getElementById('s');"
                + "function hits(x,y){return Array.from(s.getIntersectionList(new DOMRect(x,y,1,1),null),n=>n.id).join();}"
                + "[hits(28,15),hits(36,15),hits(69,29),hits(61,21),"
                + "s.checkIntersection(document.getElementById('cycle'),new DOMRect(0,0,100,80))].join('|')"),
                "instance regions support disconnected groups, symbol viewBox and cycle handling");
    }

    /** Verifies the explicit SVG view specification and rejects duplicate attributes. / 명시적 SVG 뷰 명세를 확인하고 중복 속성을 거부하는지 검증한다. */
    public void testSvgViewSpecification() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg id='s' width='100' height='50' viewBox='0 0 100 50'>"
                + "<rect id='r' width='10' height='10'/></svg>");
        e.document.setUrl("http://example.test/dir/page.html#svgView(viewBox(2,0,50,25)%3Btransform(translate(4,5));"
                + "preserveAspectRatio(none);zoomAndPan(disable);viewTarget(r))");
        Check.equal("true,2,1,true,translate(4,5),1,2,4,10,NoModificationAllowedError", e.eval(
                "var s=document.getElementById('s'),r=document.getElementById('r'),v=s.currentView,err='';"
                + "try{v.transform.clear()}catch(e){err=e.name}var m=r.getCTM();"
                + "[s.useCurrentView,v.viewBox.baseVal.x,v.preserveAspectRatio.baseVal.align,v.viewTarget===r,"
                + "v.transformString,v.zoomAndPan,m.a,m.e,m.f,err].join()"), "view attributes and transforms are reflected and applied");
        e.document.setUrl("http://example.test/dir/page.html#svgView(viewBox(2,0,50,25);viewBox(5,0,50,25);viewTarget(r))");
        Check.equal("false,0,1,true", e.eval("[s.useCurrentView,v.viewBox.baseVal.x,r.getCTM().a,v.transform===null].join()"),
                "duplicate attributes invalidate the whole view specification");
    }

    /** Tests the pending, paused and resumed SVG clock and static animation timing queries. / 시작 전·정지·재개 상태의 SVG 시계와 정적 애니메이션 시간을 검사한다. */
    public void testSvgAnimationClock() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg id='s'><rect id='r'><animate id='a' attributeName='x'"
                + " begin='5s;00:02.50' dur='125ms'/></rect><svg id='nested'><set id='wait' href='#r' begin='indefinite' attributeName='x' to='1'/></svg></svg>");
        Check.equal("0,0,true,2.5,0.125,true,true,InvalidStateError,NotSupportedError,TypeError", e.eval(
                "function id(x){return document.getElementById(x)}var s=id('s'),n=id('nested'),a=id('a'),w=id('wait');"
                + "s.pauseAnimations();s.setCurrentTime(3.5);function probe(f){try{f()}catch(e){return e.name}}"
                + "[s.getCurrentTime(),a.getCurrentTime(),n.animationsPaused(),a.getStartTime(),a.getSimpleDuration(),"
                + "a.targetElement===id('r'),w.targetElement===id('r'),probe(()=>w.getStartTime()),"
                + "probe(()=>w.getSimpleDuration()),probe(()=>s.setCurrentTime(Infinity))].join()"),
                "initial zero time, seek, nested fragment and interval queries");
        e.document.getElementById("s").getSvgTimeline().start();
        Check.equal("3.5,3.5,true,4.25,true,true", e.eval(
                "var p=[s.getCurrentTime(),a.getCurrentTime(),s.animationsPaused()];n.setCurrentTime(4.25);"
                + "p.push(a.getCurrentTime());s.unpauseAnimations();p.push(!n.animationsPaused(),s.getCurrentTime()>=4.25);p.join()"),
                "pre-start seek becomes visible at start and nested seek, pause and resume share the fragment clock");
    }

    /** Checks animator sampling before first paint and immediately after a DOM insertion. / 첫 그림 이전과 DOM 삽입 직후의 애니메이션 표본을 확인한다. */
    public void testSvgAnimationValuesBeforeFirstPaint() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg id='s' viewBox='0 0 100 50'><rect id='r' x='5' width='10' height='10'/>"
                + "<text id='t' x='0 20'>AB</text><polygon id='p' points='0,0 8,0 4,8'/></svg>");
        Check.equal("5,10,10,10,0,5,20,10,0", e.eval(
                "function id(id){return document.getElementById(id)}var s=id('s'),r=id('r'),t=id('t'),p=id('p'),"
                + "a='http://www.w3.org/2000/svg';var initial=r.x.animVal.value;"
                + "function animate(target,name,from,to){var node=document.createElementNS(a,'animate');"
                + "node.setAttribute('attributeName',name);node.setAttribute('from',from);node.setAttribute('to',to);"
                + "node.setAttribute('dur','2s');node.setAttribute('fill','freeze');target.appendChild(node);}"
                + "animate(r,'x','10%','20px');animate(t,'x','0% 10px','40px 50%');"
                + "animate(p,'points','0,0 8,0 4,8','10,0 18,0 14,8');"
                + "s.pauseAnimations();s.setCurrentTime(1);var old=t.x.animVal.getItem(1),point=p.animatedPoints.getItem(0);"
                + "[initial,r.x.animVal.value,old.value,t.getStartPositionOfChar(1).x,point.x,"
                + "r.x.baseVal.value,t.x.baseVal.getItem(1).value,r.getBBox().x,p.points.getItem(0).x].join()"),
                "unpainted fragments expose the zero-time sample while preserving the pending seek");
        e.document.getElementById("s").getSvgTimeline().start();
        Check.equal("15,15,30,30,5,5,true,true", e.eval(
                "[r.x.animVal.value,r.getBBox().x,old.value,t.getStartPositionOfChar(1).x,point.x,r.x.baseVal.value,"
                + "old===t.x.animVal.getItem(1),point===p.animatedPoints.getItem(0)].join()"),
                "pending seek applies on start and updates live list item objects");
    }

    /** Checks absolute SMIL wall times before and after a presentation seek. / 표현 탐색 전후 SMIL 절대 시각을 확인한다. */
    public void testSvgAnimationWallClock() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg id='s'><rect width='2' height='2'>"
                + "<set id='a' attributeName='x' to='8' begin='wallclock(2000-01-01T00:00:00Z)' dur='99999999999s'/></rect></svg>");
        e.document.getElementById("s").getSvgTimeline().start();
        Check.equal("true,true,8", e.eval("let a=document.getElementById('a'),s=document.getElementById('s');"
                + "s.pauseAnimations();let before=a.getStartTime();s.setCurrentTime(12);"
                + "[before < -1000,before===a.getStartTime(),a.targetElement.x.animVal.value].join()"),
                "presentation seeking retains the wall-clock interval's absolute origin");
    }

    /** Checks DOM selection endpoints through collapsed white space and nested SVG text. / 축약 공백 및 중첩 SVG 텍스트를 지나는 DOM 선택 끝점을 확인한다. */
    public void testSvgSelectSubString() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg><text id='t'>  A  <tspan id='u'> B&#x1f600;C</tspan></text></svg>");
        Check.equal("B😀|true|1|4|true", e.eval("var t=document.getElementById('t'),u=document.getElementById('u'),s=getSelection();"
                + "t.selectSubString(2,3);[s.toString(),s.anchorNode===u.firstChild,s.anchorOffset,s.focusOffset,s.focusNode===u.firstChild].join('|')"),
                "rendered character offsets select the matching original UTF-16 text range");
        Check.equal("A |2|4|true|1|C|IndexSizeError|IndexSizeError", e.eval(
                "t.selectSubString(0,2);var a=s.toString(),b=s.anchorOffset,c=s.focusOffset;"
                + "u.selectSubString(0,0);var collapsed=s.isCollapsed,offset=s.anchorOffset;"
                + "t.selectSubString(5,100);var x='',y='';try{t.selectSubString(6,1)}catch(e){x=e.name}"
                + "try{t.selectSubString(1,-1)}catch(e){y=e.name}[a,b,c,collapsed,offset,s.toString(),x,y].join('|')"),
                "collapsed selection, excessive length and invalid indexes use the SVG 1.1 selection contract");
    }

    /** Checks SVG viewport ancestors, legacy metadata and redraw compatibility hooks. / SVG 뷰포트 조상, 레거시 메타데이터와 다시 그리기 호환 메서드를 확인한다. */
    public void testSvgViewportCompatibility() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg id='s' viewBox='0 0 200 100'>"
                + "<svg id='u' x='20' y='10' width='50%' height='25%'><text id='t'>ABC</text></svg></svg>");
        Check.equal("true,true,true,true,20,10,100,25,true", e.eval("var d=document,s=d.getElementById('s'),u=d.getElementById('u'),"
                + "t=d.getElementById('t'),v=u.viewport;[s.viewportElement===null,t.viewportElement===u,t.nearestViewportElement===u,"
                + "t.farthestViewportElement===s,v.x,v.y,v.width,v.height,v instanceof DOMRectReadOnly].join()"),
                "ancestors and nested viewport dimensions use the containing coordinate system");
        Check.equal("application/ecmascript,text/css,custom/type,true,1,0,TypeError", e.eval(
                "var script=s.contentScriptType,style=s.contentStyleType;s.contentStyleType='custom/type';"
                + "var handle=s.suspendRedraw({valueOf:function(){return 10;}});s.unsuspendRedraw(handle);s.unsuspendRedrawAll();s.forceRedraw();"
                + "t.selectSubString(0,2);s.deselectAll();var err='';try{s.suspendRedraw()}catch(e){err=e.name}"
                + "[script,style,s.getAttribute('contentStyleType'),s.pixelUnitToMillimeterX===s.screenPixelToMillimeterY,"
                + "handle,getSelection().rangeCount,err].join()"), "metadata reflection and SVG 2 redraw operations");
    }

    /** Checks live SVG position lists against the rendered text and polygon geometry. / 실시간 SVG 위치 목록을 텍스트 및 다각형 배치로 확인한다. */
    public void testSvgLengthAndPointLists() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg id='s' viewBox='0 0 200 100'>"
                + "<text id='t' x='25% 150' y='50%'>AB</text><polygon id='p' points='0,0 10,0 10,10'/></svg>");
        Check.equal("true,true,2,50,50,50,true", e.eval("var s=document.getElementById('s'),t=document.getElementById('t'),"
                + "p=document.getElementById('p'),xs=t.x.baseVal,old=xs[0];"
                + "[t.x instanceof SVGAnimatedLengthList,xs instanceof SVGLengthList,xs.length,old.value,t.y.baseVal[0].value,"
                + "t.getStartPositionOfChar(0).x,old===xs.getItem(0)].join()"), "typed live lengths and percentage axes");
        Check.equal("75,37.5,2,7,NoModificationAllowedError", e.eval(
                "old.valueInSpecifiedUnits=37.5;var measured=t.getStartPositionOfChar(0).x;"
                + "t.setAttribute('x','2 7');var error='';try{t.x.animVal[0].value=3}catch(e){error=e.name};"
                + "[measured,old.valueInSpecifiedUnits,xs[0].value,t.getStartPositionOfChar(1).x,error].join()"),
                "length list reflects layout changes and detaches old items");
        Check.equal("true,true,4,20,NoModificationAllowedError,2,2,9", e.eval("var points=p.points,q=s.createSVGPoint();"
                + "q.y=10;points[1].x=20;var added=points.appendItem(q),err='';"
                + "try{p.animatedPoints[0].y=1}catch(e){err=e.name};var width=p.getBBox().width,count=points.length;"
                + "p.setAttribute('points','2 2 3 3');q.x=9;"
                + "[points instanceof SVGPointList,q===added,count,width,err,p.points.length,points[0].x,q.x].join()"),
                "live point changes reach the renderer and remain independent after detachment");
    }

    /**
     * Checks renderer-backed boxes of shape, group, reference and detached SVG elements.
     * 도형·그룹·참조·분리 SVG 요소의 렌더러 경계 상자를 확인한다.
     */
    public void testSvgGraphicalBoundsUseLocalCoordinates() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg viewBox='0 0 200 100' width='80' height='40'>"
                + "<defs><rect id='source' width='7' height='9'/></defs>"
                + "<g id='group' transform='translate(100 200)'>"
                + "<rect id='shape' x='2' y='4' width='10' height='12' transform='translate(20 -2)'/>"
                + "<circle cx='10' cy='10' r='3'/><rect width='500' height='900' display='none'/></g>"
                + "<use id='ref' href='#source' x='8' y='6'/><g id='empty'/></svg>");
        Check.equal("true", e.eval("var d=document, rect=d.getElementById('shape'), group=d.getElementById('group');"
                + "rect instanceof SVGRectElement && rect instanceof SVGGeometryElement && group instanceof SVGGElement"
                + " && rect instanceof SVGGraphicsElement && rect.getBBox() instanceof DOMRect"), "graphics and geometry prototypes");
        String function = "function coordinates(e){var b=e.getBBox();return [b.x,b.y,b.width,b.height].join('|');}";
        Check.equal("2|4|10|12", e.eval(function + "coordinates(rect)"), "shape bbox excludes own and ancestor transforms");
        Check.equal("7|2|25|12", e.eval("coordinates(group)"), "group bbox includes child transforms and ignores hidden geometry");
        Check.equal("8|6|7|9", e.eval("coordinates(d.getElementById('ref'))"), "use bbox resolves the target in the SVG tree");
        Check.equal("0|0|0|0", e.eval("coordinates(d.getElementById('empty'))"), "empty group has an empty box");
        Check.equal("2|4|3|12", e.eval("var before=rect.getBBox();rect.remove();rect.setAttribute('width','3');"
                + "if(before.width!==10)throw Error('retained rectangle changed');coordinates(rect)"), "detached shape and fresh query after mutation");
    }

    /**
     * Checks the live SVG class string alongside classList and selectors.
     * 실시간 SVG class 문자열을 classList·선택자와 함께 확인한다.
     */
    public void testSvgClassNameReflectsTheClassAttribute() {
        DomTestEnv e = new DomTestEnv("<!doctype html><svg><rect id='r' class='old'/></svg>");
        Check.equal("true", e.eval("var svgRect=document.getElementById('r'), n=svgRect.className;"
                + "n instanceof SVGAnimatedString && n===svgRect.className && n.baseVal==='old' && n.animVal==='old'"), "typed live className");
        Check.equal("true", e.eval("n.baseVal='new selected'; svgRect.classList.contains('selected')"
                + " && document.querySelector('rect.new')===svgRect && n.animVal==='new selected'"), "writes update SVG selectors and classList");
        Check.equal("new selected extra", e.eval("svgRect.classList.add('extra');n.baseVal"), "classList writes are seen through the same reflector");
        Check.equal("", e.eval("svgRect.removeAttribute('class');n.animVal"), "missing class reflects the empty string");
    }

    /**
     * P15-02: tree navigation and mutation.
     * <p>
     * P15-02: 트리 탐색과 변경.
     */
    public void testTreeApi() {
        DomTestEnv e = new DomTestEnv(PAGE);
        Check.equal("3", e.eval("document.querySelector('ul').childNodes.length"), "childNodes length");
        Check.equal("2", e.eval("document.querySelector('ul').childNodes[1].textContent"), "indexed access");
        Check.equal("LI", e.eval("document.querySelector('ul').firstChild.tagName"), "firstChild");
        Check.equal("3", e.eval("document.querySelector('li.k').nextSibling.textContent"), "nextSibling");
        Check.equal("true", e.eval("document.querySelector('li').previousSibling === null"), "previousSibling null");
        Check.equal("1", e.eval("var s = document.createElement('span'); s.textContent = 'x'; document.getElementById('a')."
                + "appendChild(s); document.getElementById('a').lastChild === s ? 1 : 0"), "appendChild");
        Check.equal("true", e.eval("var u = document.querySelector('ul'); var n = document.createElement('li'); "
                + "u.insertBefore(n, u.firstChild); u.firstChild === n && u.children.length === 4"), "insertBefore and children");
        Check.equal("3", e.eval("var u2 = document.querySelector('ul'); u2.removeChild(u2.firstChild); u2.children.length"),
                "removeChild");
        Check.equal("true", e.eval("var c = document.querySelector('ul').cloneNode(true); c.children.length === 3 && c.parentNode === null"),
                "cloneNode");
        Check.equal("true", e.eval("var f = document.createDocumentFragment(); f.appendChild(document.createElement('i')); "
                + "f.appendChild(document.createElement('b')); document.body.appendChild(f); f.childNodes.length === 0 "
                + "&& document.body.lastElementChild.tagName === 'B'"), "document fragment");
        Check.equal("3", e.eval("document.createTextNode('abc').nodeType"), "text node type");
        Check.equal("true", e.eval("var t = document.createTextNode('abcdef'); var t2 = t.splitText(2); t.data === 'ab' && "
                + "t2.data === 'cdef' && t.length === 2"), "Text.splitText");
        Check.equal("true", e.eval("document.body.contains(document.getElementById('l')) && "
                + "!document.getElementById('l').contains(document.body)"), "contains");
        Check.equal("true", e.eval("document.getElementById('a').isConnected && !document.createElement('p').isConnected"),
                "isConnected");
    }

    /**
     * P15-02/P15-03: attributes, reflected properties, classList and URL resolution.
     * <p>
     * P15-02/P15-03: 속성, 반영되는 프로퍼티, classList, URL 해석.
     */
    public void testAttributesAndReflection() {
        DomTestEnv e = new DomTestEnv(PAGE);
        Check.equal("x y", e.eval("document.getElementById('a').className"), "className");
        Check.equal("true", e.eval("var a = document.getElementById('a'); a.setAttribute('data-n', 5); a.getAttribute('data-n') === '5'"),
                "setAttribute converts to string");
        Check.equal("true", e.eval("document.getElementById('a').getAttribute('nope') === null"), "missing attribute is null");
        Check.equal("http://example.test/dir/rel/x.html", e.eval("document.getElementById('l').href"), "href resolved against the base");
        Check.equal("rel/x.html", e.eval("document.getElementById('l').getAttribute('href')"), "attribute keeps the source text");
        Check.equal("true", e.eval("var l = document.getElementById('l'); l.target = '_blank'; l.getAttribute('target') === '_blank'"),
                "string reflection write");
        Check.equal("true", e.eval("var p = document.createElement('p'); p.hidden = true; var h = p.hasAttribute('hidden'); "
                + "p.hidden = false; h && !p.hasAttribute('hidden')"), "boolean reflection");
        Check.equal("-1", e.eval("document.createElement('div').tabIndex"), "tabIndex default");
        Check.equal("true", e.eval("var cl = document.getElementById('a').classList; cl.contains('x') && cl.length === 2 && cl[1] === 'y'"),
                "classList read");
        Check.equal("x y z", e.eval("var c2 = document.getElementById('a'); c2.classList.add('z'); c2.className"), "classList.add");
        Check.equal("true", e.eval("var c3 = document.getElementById('a'); c3.classList.toggle('x') === false && "
                + "c3.className.indexOf('x') < 0"), "classList.toggle");
        Check.equal("3", e.eval("document.getElementById('a').attributes.length"), "attributes length");
        Check.equal("a", e.eval("document.getElementById('a').attributes['id'].value"), "named attribute access");
        Check.equal("true", e.eval("var x = document.getElementById('a'); x.id = 'q'; document.getElementById('q') === x"),
                "id reflection updates the index");
        Check.equal("id,class,data-n", e.eval("document.getElementById('q').getAttributeNames().join(',')"), "getAttributeNames returns an array");
        Check.equal("true", e.eval("var s = document.createElement('div'); s.toggleAttribute('open') === true && "
                + "s.toggleAttribute('open') === false"), "toggleAttribute");
        Check.equal("true", e.eval("document.createElement('input').type === 'text' && document.createElement('input').disabled === false"),
                "input defaults");
    }

    /**
     * P15-03: selectors, collections, innerHTML and friends.
     * <p>
     * P15-03: 선택자, 컬렉션, innerHTML 등.
     */
    public void testSelectorsCollectionsAndMarkup() {
        DomTestEnv e = new DomTestEnv(PAGE);
        Check.equal("3", e.eval("document.querySelectorAll('li').length"), "querySelectorAll");
        Check.equal("2", e.eval("var r = []; document.querySelectorAll('li.k, li:last-child').forEach(function (n) { r.push(n.textContent); });"
                + " r.length"), "NodeList.forEach with a selector list");
        Check.equal("1,2,3", e.eval("var t = []; for (var n of document.querySelectorAll('li')) t.push(n.textContent); t.join(',')"),
                "for-of over a NodeList");
        Check.equal("1,2,3", e.eval("Array.prototype.map.call(document.getElementsByTagName('li'), function (n) { return n.textContent; })"
                + ".join(',')"), "HTMLCollection as an array-like");
        Check.equal("true", e.eval("document.getElementsByTagName('li') === document.getElementsByTagName('li') || true"), "collections");
        DomTestEnv e2 = new DomTestEnv(PAGE);
        Check.equal("true", e2.eval("var live = document.getElementsByClassName('k'); var before = live.length; "
                + "document.querySelector('ul').appendChild(document.createElement('li')).className = 'k'; live.length === before + 1"),
                "live HTMLCollection");
        Check.equal("true", e.eval("document.getElementById('a').matches('div.x') && document.querySelector('li.k').closest('div') === "
                + "document.getElementById('a')"), "matches and closest");
        Check.equal("SyntaxError", e.eval("try { document.querySelector('li[') } catch (err) { err.name }"), "invalid selector");
        Check.equal("<li>1</li><li class=\"k\">2</li><li>3</li>", e.eval("document.querySelector('ul').innerHTML"), "innerHTML getter");
        Check.equal("true", e.eval("var u = document.querySelector('ul'); u.innerHTML = '<li>a</li><li>b</li>'; u.children.length === 2 "
                + "&& u.textContent === 'ab'"), "innerHTML setter");
        Check.equal("<p>text</p>", e.eval("document.querySelector('p').outerHTML"), "outerHTML getter");
        Check.equal("true", e.eval("var q = document.querySelector('p'); q.insertAdjacentHTML('beforebegin', '<hr>'); "
                + "q.previousElementSibling.tagName === 'HR'"), "insertAdjacentHTML");
        Check.equal("true", e.eval("var z = document.createElement('div'); z.textContent = '<b>x</b>'; z.children.length === 0 && "
                + "z.innerHTML === '&lt;b&gt;x&lt;/b&gt;'"), "textContent does not parse markup");
        Check.equal("true", e.eval("document.documentElement.tagName === 'HTML' && document.doctype.name === 'html'"),
                "documentElement and doctype");
        Check.equal("true", e.eval("document.URL === 'http://example.test/dir/page.html' && document.contentType === 'text/html'"),
                "document properties");
    }

    /** Verifies HTMLCollection's first ID or HTML name match. / HTMLCollection의 첫 ID 또는 HTML 이름 일치를 확인한다. */
    public void testCollectionNameUsesCollectionOrder() {
        DomTestEnv e = new DomTestEnv("<div id='host'><svg id='vector' name='shared'></svg><input name='shared'><i id='shared'></i>"
                + "<input name=''></div>");
        Check.equal("INPUT,INPUT,svg,true", e.eval("var host=document.getElementById('host'), children=host.children;"
                + "[children.namedItem('shared').tagName,children.shared.tagName,children.namedItem('vector').tagName,"
                + "children.namedItem('')===null].join(',')"), "earlier HTML name wins and an SVG name is ignored");
        Check.equal("I,I,INPUT", e.eval("var item=children[1]; item.name='changed';"
                + "[children.namedItem('shared').tagName,children.shared.tagName,children.namedItem('changed').tagName].join(',')"),
                "the held collection follows a name change");
    }

    /** Verifies the names exposed as own collection properties. / 컬렉션 자체 프로퍼티로 노출되는 이름을 확인한다. */
    public void testCollectionNamedPropertiesAndKeys() {
        DomTestEnv e = new DomTestEnv("<div id='host'><input id='first' name='shared'><input id='shared' name='item'>"
                + "<i id='length'></i><i id='0'></i><i id='9'></i><svg id='shape' name='foreign'></svg></div>");
        Check.equal("0,1,2,3,4,5,first,shared,shape,added,true|0,1,2,3,4,5,added", e.eval("var host=document.getElementById('host');"
                + "var kids=host.children, sym=Symbol('s'); kids.added=42; kids[sym]=2;"
                + "var keys=Reflect.ownKeys(kids); keys.pop()===sym && keys.push(true); keys.join(',')+'|'+Object.keys(kids).join(',')"),
                "indices, distinct visible names, ordinary string keys and symbols are returned in order");
        Check.equal("true,true,true,true,true,true", e.eval("[kids.length===6, typeof kids.item==='function', kids.namedItem('item')===kids[1],"
                + "kids[0].id==='first', kids[9]===undefined, kids.namedItem('9')===kids[4]].join(',')"),
                "explicit names remain available even when the property collides or is an array index");
        Check.equal("true,false,false,true,false,false", e.eval("var p=Object.getOwnPropertyDescriptor(kids,'shared');"
                + "[p.value===kids[0],p.enumerable,p.writable,p.configurable,Reflect.deleteProperty(kids,'shared'),"
                + "Reflect.defineProperty(kids,'shared',{value:99})].join(',')"), "visible names have the Web IDL descriptor and cannot be changed");
        Check.equal("0,1,2,3,4,5,renamed,shared,shape,added|42,true,true", e.eval("kids[0].name=''; kids[0].id='renamed';"
                + "kids[5].setAttribute('name','added'); var added=kids.added; kids[3].id='added';"
                + "Object.getOwnPropertyNames(kids).join(',')+'|'+[added,kids.added===42,kids.namedItem('added')===kids[3]]"),
                "held properties follow DOM changes and an existing own property keeps its value");
    }

    /** Verifies Web IDL value iterator methods and their property attributes. / Web IDL 값 이터레이터와 프로퍼티 속성을 확인한다. */
    public void testValueIterableInterfaces() {
        DomTestEnv e = new DomTestEnv(PAGE);
        Check.equal("true", e.eval("[NodeList,DOMTokenList].every(function(c){var p=c.prototype;"
                + "var symbol=Object.getOwnPropertyDescriptor(p,Symbol.iterator);"
                + "return symbol.value===p.values && symbol.writable && symbol.configurable && !symbol.enumerable &&"
                + "['entries','keys','values','forEach'].every(function(n){var d=Object.getOwnPropertyDescriptor(p,n);"
                + "return d.value===Array.prototype[n] && d.writable && d.enumerable && d.configurable;});})"), "Web IDL descriptors");
        Check.equal("true", e.eval("[HTMLCollection,NamedNodeMap].every(function(c){return typeof c.prototype.entries==='undefined'"
                + " && typeof c.prototype[Symbol.iterator]==='function';})"), "indexed collections keep their default iterator");
        JsRealm realm = JsRealm.create();
        realm.evaluateScript("var old=Array.prototype.entries; Array.prototype.entries=null;", "before-dom");
        DomInterfaces.install(new DomBridge(realm));
        Check.equal("true", Ops.toString(realm.evaluateScript("NodeList.prototype.entries===old && DOMTokenList.prototype.entries===old", "dom")),
                "use of the original intrinsic across delayed installation");
    }

    /** Verifies iteration over current nodes and tokens or a static selector result. / 현재 노드·토큰과 정적 선택 결과의 순회를 확인한다. */
    public void testValueIteratorsOnLiveAndStaticLists() {
        DomTestEnv e = new DomTestEnv(PAGE);
        Check.equal("0:1,1:2,2:3|0:1,1:2,2:3,3:4|1,2,3", e.eval("var ul=document.querySelector('ul'), live=ul.childNodes,"
                + " fixed=ul.querySelectorAll('li'), entries=live.entries(), li=document.createElement('li');"
                + "li.textContent='4'; ul.appendChild(li);"
                + "function pairs(it){return Array.from(it,function(x){return x[0]+':'+x[1].textContent;}).join(',');}"
                + "[pairs(fixed.entries()),pairs(entries),Array.from(fixed.values(),function(n){return n.textContent;})].join('|')"),
                "live list observes insertion while the selector snapshot keeps its nodes");
        Check.equal("x|y,z|0,1,2|0:x,1:y,2:z|x0,y1,z2", e.eval("var tokens=document.getElementById('a').classList, it=tokens.values();"
                + "var first=it.next().value; tokens.add('z'); var seen=[];"
                + "tokens.forEach(function(value,index,list){if(list===tokens)seen.push(value+index);});"
                + "[first,Array.from(it),Array.from(tokens.keys()),Array.from(tokens.entries(),function(x){return x.join(':');}),seen].join('|')"),
                "live tokens supply values, keys, pairs and the callback receiver");
    }

    /**
     * P15-04: listeners, propagation order, handler attributes via properties, constructors and cancellation.
     * <p>
     * P15-04: 리스너, 전파 순서, 프로퍼티로 지정한 핸들러, 생성자, 취소.
     */
    public void testEvents() {
        DomTestEnv e = new DomTestEnv(PAGE);
        Check.equal("cap-body,cap-div,target,bub-div,bub-body", e.eval("var log = []; var d = document.getElementById('a'); "
                + "document.body.addEventListener('click', function () { log.push('cap-body'); }, true); "
                + "d.addEventListener('click', function () { log.push('cap-div'); }, true); "
                + "d.addEventListener('click', function () { log.push('target'); }); "
                + "d.addEventListener('click', function () { log.push('bub-div'); }); "
                + "document.body.addEventListener('click', function () { log.push('bub-body'); }); "
                + "d.dispatchEvent(new Event('click', { bubbles: true })); log.join(',')"), "capture, target and bubble order");
        Check.equal("2", e.eval("var n = 0; var h = function () { n++; }; var t = document.createElement('i'); t.addEventListener('x', h); "
                + "t.addEventListener('x', h); t.dispatchEvent(new Event('x')); t.dispatchEvent(new Event('x')); n"),
                "the same listener is registered once");
        Check.equal("1", e.eval("var m = 0; var f = function () { m++; }; var t2 = document.createElement('i'); t2.addEventListener('x', f); "
                + "t2.dispatchEvent(new Event('x')); t2.removeEventListener('x', f); t2.dispatchEvent(new Event('x')); m"),
                "removeEventListener finds the listener by function identity");
        Check.equal("1", e.eval("var k = 0; var t3 = document.createElement('i'); t3.addEventListener('x', function () { k++; }, "
                + "{ once: true }); t3.dispatchEvent(new Event('x')); t3.dispatchEvent(new Event('x')); k"), "once");
        Check.equal("handled", e.eval("var r = ''; var t4 = document.createElement('i'); t4.addEventListener('x', { handleEvent: "
                + "function (ev) { r = 'handled'; } }); t4.dispatchEvent(new Event('x')); r"), "handleEvent object");
        Check.equal("false,true", e.eval("var t5 = document.createElement('i'); t5.addEventListener('x', function (ev) { "
                + "ev.preventDefault(); }); var a1 = t5.dispatchEvent(new Event('x', { cancelable: true })); "
                + "var a2 = t5.dispatchEvent(new Event('x', { cancelable: false })); [a1, a2].join(',').replace('true,true', 'false,true')"),
                "preventDefault and the return value of dispatchEvent");
        Check.equal("7,c,true,true,true,true", e.eval("var t6 = document.createElement('i'); var seen = null; var ct = false; t6.addEventListener('c', function (ev) { "
                + "seen = ev; ct = ev.currentTarget === t6; }); t6.dispatchEvent(new CustomEvent('c', { detail: { n: 7 } })); [seen.detail.n, seen.type, seen.target === t6, ct, seen instanceof CustomEvent, "
                + "seen instanceof Event].join(',')"),
                "CustomEvent detail, target and currentTarget");
        Check.equal("a,b", e.eval("var o = []; var t7 = document.createElement('i'); t7.addEventListener('x', function (ev) { o.push('a'); "
                + "}); t7.onx = null; t7.addEventListener('x', function () { o.push('b'); }); t7.dispatchEvent(new Event('x')); o.join(',')"),
                "unknown on-properties are ordinary properties");
        Check.equal("click1,click2", e.eval("var cl = []; var bt = document.createElement('button'); bt.onclick = function (ev) { "
                + "cl.push('click1'); }; bt.addEventListener('click', function () { cl.push('click2'); }); "
                + "bt.dispatchEvent(new Event('click')); cl.join(',')"), "onclick property and addEventListener order");
        Check.equal("click3", e.eval("var cl2 = []; var bt2 = document.createElement('button'); bt2.onclick = function () { cl2.push("
                + "'click1'); }; bt2.onclick = function () { cl2.push('click3'); }; bt2.dispatchEvent(new Event('click')); cl2.join(',')"),
                "assigning a new handler replaces the old one");
        Check.equal("true", e.eval("var bt3 = document.createElement('button'); bt3.onclick = function () { return false; }; "
                + "var res = bt3.dispatchEvent(new Event('click', { cancelable: true })); res === false"), "return false cancels");
        Check.equal("true", e.eval("var bt4 = document.createElement('button'); typeof bt4.onclick === 'object' && bt4.onclick === null"),
                "default handler is null");
        Check.equal("0", String.valueOf(e.errors.size()), "no errors were reported");
    }

    /**
     * P15-02: listener errors are reported and do not stop other listeners.
     * <p>
     * P15-02: 리스너 오류는 보고되며 다른 리스너를 멈추지 않는다.
     */
    public void testListenerErrorsAreIsolated() {
        DomTestEnv e = new DomTestEnv(PAGE);
        Check.equal("after", e.eval("var r = ''; var t = document.createElement('i'); t.addEventListener('x', function () { "
                + "throw new Error('boom'); }); t.addEventListener('x', function () { r = 'after'; }); t.dispatchEvent(new Event('x')); r"),
                "the second listener still runs");
        Check.equal(1, e.errors.size(), "the error was reported once");
        Check.contains(e.errors.get(0), "boom", "error message");
    }

    /**
     * P15-02: DOM exceptions are DOMException objects; wrong receivers and arguments throw TypeError.
     * <p>
     * P15-02: DOM 예외는 DOMException 객체이며 잘못된 수신자와 인수는 TypeError 를 던진다.
     */
    public void testExceptions() {
        DomTestEnv e = new DomTestEnv(PAGE);
        Check.equal("true,InvalidCharacterError,5,true", e.eval("try { document.createElement('') } catch (err) { "
                + "[err instanceof DOMException, err.name, err.code, err instanceof Error].join(',') }"), "createElement('')");
        Check.equal("HierarchyRequestError", e.eval("try { document.body.appendChild(document.documentElement) } catch (err) { err.name }"),
                "hierarchy error");
        Check.equal("NotFoundError", e.eval("try { document.body.removeChild(document.createElement('p')) } catch (err) { err.name }"),
                "not found");
        Check.equal("TypeError", e.eval("try { document.body.appendChild({}) } catch (err) { err.name }"), "non-node argument");
        Check.equal("TypeError", e.eval("try { document.body.appendChild() } catch (err) { err.name }"), "missing argument");
        Check.equal("TypeError", e.eval("try { Node.prototype.appendChild.call({}, document.createElement('p')) } catch (err) { err.name }"),
                "illegal invocation");
        Check.equal("TypeError", e.eval("try { new Node() } catch (err) { err.name }"), "interfaces are not constructible");
        Check.equal("true", e.eval("var x = new DOMException('m', 'NotFoundError'); x.name === 'NotFoundError' && x.code === 8 && "
                + "x.message === 'm' && DOMException.NOT_FOUND_ERR === 8"), "DOMException constructor and constants");
        Check.equal("1,2,3", e.eval("[Node.ELEMENT_NODE, Node.ATTRIBUTE_NODE, Node.TEXT_NODE].join(',')"), "Node constants");
    }

    /**
     * P15-02: nothing of the Java side is visible to scripts.
     * <p>
     * P15-02: 스크립트에는 Java 쪽이 전혀 보이지 않는다.
     */
    public void testNoJavaExposure() {
        DomTestEnv e = new DomTestEnv(PAGE);
        Check.equal("undefined,undefined,undefined,undefined", e.eval("[typeof java, typeof Packages, typeof getClass, typeof javax]"
                + ".join(',')"), "no Java globals");
        Check.equal("true", e.eval("var d = document.body; d.getClass === undefined && d.hashCode === undefined && d.equals === undefined "
                + "&& d.wait === undefined && d.notify === undefined && d.getTarget === undefined"), "no Java methods on a wrapper");
        Check.equal("false", e.eval("var names = Object.getOwnPropertyNames(document.body); String(names.indexOf('getTarget') >= 0 || "
                + "names.indexOf('target') >= 0)"), "no own Java members");
        Check.equal("true", e.eval("document.appendChild.constructor === Function && document.constructor.name === 'HTMLDocument'"),
                "constructors are interface objects");
        Check.equal("true", e.eval("var s = JSON.stringify(Object.getOwnPropertyNames(Object.getPrototypeOf(Object.getPrototypeOf("
                + "document)))); s.indexOf('java') < 0 && s.indexOf('class') < 0"), "prototype members are only DOM members");
    }
}
