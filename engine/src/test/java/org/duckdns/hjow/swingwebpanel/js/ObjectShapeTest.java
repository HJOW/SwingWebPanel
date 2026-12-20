package org.duckdns.hjow.swingwebpanel.js;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks that objects stored with shared key layouts (plan item P66-04-a) behave like objects with their own property
 * tables: key order, attributes, deletion, frozen objects, large and map like objects and prototype changes give the same
 * results with shapes on and off.
 * <p>
 * 공유 키 배치로 저장한 객체(계획 항목 P66-04-a)가 자기 프로퍼티 표를 가진 객체와 같게 동작하는지 확인한다: 키 순서, 속성, 삭제, frozen 객체,
 * 큰 객체와 맵처럼 쓰는 객체, 프로토타입 변경의 결과가 shape 를 켠 설정과 끈 설정에서 같다.
 */
public class ObjectShapeTest {

    /**
     * Script prelude: a helper that describes a property.
     * <p>
     * 스크립트 머리말: 프로퍼티를 설명하는 도우미.
     */
    private static final String PRELUDE = "function describe(o, k) { var d = Object.getOwnPropertyDescriptor(o, k);"
            + " return d ? [d.value, d.writable, d.enumerable, d.configurable].join(':') : 'none'; }"
            + "function keys(o) { return Reflect.ownKeys(o).map(String).join(); }";

    /**
     * Creates the suite.
     * <p>
     * 스위트를 만든다.
     */
    public ObjectShapeTest() {
    }

    /**
     * Evaluates a script in a new realm and returns the result text, or the error text of a thrown exception.
     * <p>
     * 새 realm 에서 스크립트를 평가해 결과 문자열을 반환한다. 예외가 나면 그 오류 문자열을 반환한다.
     *
     * @param script the script / 스크립트
     * @param shapes true to enable shapes / shape 를 켜려면 true
     * @return the text / 문자열
     */
    private static String run(String script, boolean shapes) {
        JsRealm realm = JsRealm.create();
        realm.getOptimizations().setEnabled(JsOptimizations.ALL, true);
        realm.getOptimizations().setEnabled(JsOptimizations.OBJECT_SHAPES, shapes);
        try {
            return Ops.toString(realm.evaluateScript(PRELUDE + script, "shape.js"));
        } catch (JsException e) {
            return "thrown " + e.getMessage();
        }
    }

    /**
     * Checks one script against an expected text in both settings.
     * <p>
     * 스크립트 하나를 두 설정에서 기대 문자열과 비교한다.
     *
     * @param expected the expected text / 기대 문자열
     * @param script   the script / 스크립트
     */
    private static void both(String expected, String script) {
        Check.equal(expected, run(script, false), "without shapes: " + script);
        Check.equal(expected, run(script, true), "with shapes: " + script);
    }

    /**
     * Own keys keep the required order when names, indices and symbols are mixed.
     * <p>
     * 이름, 인덱스, 심볼이 섞여도 자체 키가 정해진 순서를 지킨다.
     */
    public void testKeyOrder() {
        both("b,a,c", "var o = { b: 1, a: 2 }; o.c = 3; keys(o)");
        both("0,2,x,y,Symbol(s)", "var o = { x: 1 }; o[2] = 'a'; o[Symbol('s')] = 1; o[0] = 'b'; o.y = 1; keys(o)");
        both("a,Symbol(s)", "var o = {}; o[Symbol('s')] = 1; o.a = 2; keys(o)");
        both("b,c,a|4", "var o = { a: 1, b: 2, c: 3 }; delete o.a; o.a = 4; keys(o) + '|' + o.a");
        both("0,z", "keys(JSON.parse('{\"z\":1,\"0\":2}'))");
        both("a,b|3", "var o = { ...{ a: 1, b: 2 }, a: 3 }; keys(o) + '|' + o.a");
        both("a,b", "var o = {}; delete o.x; o.a = 1; delete o.x; o.b = 2; keys(o)");
    }

    /**
     * Attribute changes of one object do not reach other objects with the same keys.
     * <p>
     * 한 객체의 속성 변경이 같은 키를 가진 다른 객체에 미치지 않는다.
     */
    public void testAttributes() {
        both("1:true:false:true", "var o = { a: 1 }; Object.defineProperty(o, 'a', { enumerable: false }); describe(o, 'a')");
        both("1,7,9,4", "function make(x, y) { return { x: x, y: y }; } var a = make(1, 2), b = make(3, 4); b.x = 9;"
                + "Object.defineProperty(b, 'y', { writable: false }); b.y = 0; a.y = 7; [a.x, a.y, b.x, b.y].join()");
        both("5,2:true:true:true", "var o = { a: 1 }; Object.defineProperty(o, 'a', { get: function () { return 5; }, configurable: true });"
                + "var g = o.a; Object.defineProperty(o, 'a', { value: 2, writable: true }); g + ',' + describe(o, 'a')");
        both("2", "var o = { a: 1 }; Object.getOwnPropertyDescriptor(o, 'a'); o.a = 2; String(o.a)");
        both("true,1,true", "var o = Object.freeze({ a: 1, b: 2 }); o.a = 3; [Object.isFrozen(o), o.a, Object.isSealed(o)].join()");
        both("false,2", "var o = { a: 1 }; Object.preventExtensions(o); o.b = 1; o.a = 2; ('b' in o) + ',' + o.a");
        both("f:false:false:true", "describe(function f() { }, 'name')");
        both("8", "class C { constructor() { this.v = 1; } get d() { return this.v * 2; } } var c = new C(); c.v = 4; String(c.d)");
    }

    /**
     * Large objects and objects used as maps keep their values.
     * <p>
     * 큰 객체와 맵처럼 쓰는 객체가 값을 유지한다.
     */
    public void testLargeAndMapLikeObjects() {
        both("200,19900,p0,p199", "var o = {}; for (var i = 0; i < 200; i++) { o['p' + i] = i; } var k = Object.keys(o), s = 0;"
                + "for (var i = 0; i < k.length; i++) { s += o[k[i]]; } [k.length, s, k[0], k[k.length - 1]].join()");
        both("499500", "var all = []; for (var i = 0; i < 1000; i++) { var o = {}; o['k' + i] = i; o.z = 1; all.push(o); }"
                + "var s = 0; for (var i = 0; i < 1000; i++) { s += all[i]['k' + i]; } String(s)");
        both("4950,100", "var p = {}, objs = []; for (var i = 0; i < 100; i++) { var o = Object.create(p); o['q' + (i % 40)] = 1;"
                + "o.n = i; objs.push(o); } var s = 0; for (var i = 0; i < 100; i++) { s += objs[i].n; } s + ',' + objs.length");
    }

    /**
     * Objects without a prototype and objects whose prototype changes keep working.
     * <p>
     * 프로토타입이 없는 객체와 프로토타입이 바뀌는 객체가 계속 동작한다.
     */
    public void testPrototypes() {
        both("1,a", "var o = Object.create(null); o.a = 1; o.a + ',' + Object.keys(o).join()");
        both("2,a,b", "var p = { m: 1 }, q = { m: 2 }; var o = Object.create(p); o.a = 1; Object.setPrototypeOf(o, q); o.b = 2;"
                + "[o.m, Object.keys(o).join()].join()");
        both("3", "var o = { a: 1 }; Object.setPrototypeOf(o, null); o.b = 2; String(o.a + o.b)");
        both("1|9", "function F() { this.x = 1; } var a = new F(); F.prototype.y = 9; a.x + '|' + a.y");
    }
}
