package org.duckdns.hjow.swingwebpanel.js.interp;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.js.embed.JsEngine;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Tests of where private class elements are stored (plan item P67-02): independent realms on several threads must not share
 * any state, and the elements must not keep their objects or the realm alive.
 * <p>
 * private 클래스 요소의 저장 위치 시험(계획 항목 P67-02): 여러 스레드의 독립된 realm 은 상태를 공유하지 않아야 하고, 요소가 객체나 realm 을
 * 살려 두지 않아야 한다.
 */
public class PrivateElementStoreTest {

    /**
     * Number of threads that run scripts at the same time.
     * <p>
     * 동시에 스크립트를 실행하는 스레드 수.
     */
    private static final int THREADS = 4;

    /**
     * Creates the suite.
     * <p>
     * 스위트를 만든다.
     */
    public PrivateElementStoreTest() {
    }

    /**
     * Runs scripts that create and read private fields in independent engines on several threads. Every run must end within
     * the time limit with the same value.
     * <p>
     * 여러 스레드의 독립된 엔진에서 private 필드를 만들고 읽는 스크립트를 실행한다. 모든 실행이 제한 시간 안에 같은 값으로 끝나야 한다.
     *
     * @throws Exception if interrupted / 인터럽트되면
     */
    public void testIndependentRealmsOnThreads() throws Exception {
        final String source = "class A { #v = 1; #w; #twice(){ return this.#v * 2; } get #sum(){ return this.#v + this.#w; }"
                + " add(){ this.#w = this.#twice(); return ++this.#v; } total(){ return #w in this ? this.#sum : -1; } }"
                + "function run(){ var s = 0; for (var i = 0; i < 4000; i++) { var x = new A(); x.add(); s += x.add() + x.total(); } return s; }";
        final CountDownLatch ready = new CountDownLatch(THREADS);
        final CountDownLatch done = new CountDownLatch(THREADS);
        final List<String> failures = Collections.synchronizedList(new ArrayList<String>());
        // 스레드마다 자기 엔진을 만들어 같은 스크립트를 실행한다.
        for (int i = 0; i < THREADS; i++) {
            Thread thread = new Thread("private-elements-" + i) {
                /** Evaluates the script repeatedly in its own engine. / 자기 엔진에서 스크립트를 되풀이해 평가한다. */
                public void run() {
                    try {
                        JsEngine engine = new JsEngine();
                        engine.eval(source);
                        ready.countDown();
                        ready.await();
                        // 새 인스턴스를 계속 만들며 결과를 비교한다.
                        for (int round = 0; round < 25; round++) {
                            Object value = engine.call("run");
                            if (((Number) value).intValue() != 40000) {
                                failures.add("result " + value);
                            }
                        }
                    } catch (Throwable e) {
                        failures.add(String.valueOf(e));
                    } finally {
                        ready.countDown();
                        done.countDown();
                    }
                }
            };
            thread.setDaemon(true);
            thread.start();
        }
        Check.isTrue(done.await(120, TimeUnit.SECONDS), "every thread finished");
        Check.equal("[]", failures.toString(), "every run returned the same value");
    }

    /**
     * Evaluates a script in a new engine and returns only a weak reference to its realm.
     * <p>
     * 새 엔진에서 스크립트를 평가하고 realm 의 약한 참조만 반환한다.
     *
     * @param source the script / 스크립트
     * @return the weak reference / 약한 참조
     */
    private static WeakReference<Object> discardedRealm(String source) {
        JsEngine engine = new JsEngine();
        engine.eval(source);
        return new WeakReference<Object>(engine.getRealm());
    }

    /**
     * Requests collections until the reference is cleared or the time is over.
     * <p>
     * 참조가 지워지거나 시간이 다 될 때까지 수거를 요청한다.
     *
     * @param reference the weak reference / 약한 참조
     * @return true if it was cleared / 지워졌으면 true
     * @throws Exception if interrupted / 인터럽트되면
     */
    private static boolean cleared(WeakReference<Object> reference) throws Exception {
        long end = System.currentTimeMillis() + 20000;
        // 수거 시점은 보장되지 않으므로 제한 시간 안에서 되풀이해 요청한다.
        while (reference.get() != null && System.currentTimeMillis() < end) {
            System.gc();
            Thread.sleep(50);
        }
        return reference.get() == null;
    }

    /**
     * A discarded engine is collected although private values, brands and class scopes refer back to the instances.
     * <p>
     * private 값, brand, 클래스 스코프가 인스턴스를 되가리켜도 버린 엔진은 수거된다.
     *
     * @throws Exception if interrupted / 인터럽트되면
     */
    public void testDiscardedRealmIsCollected() throws Exception {
        String[] sources = {
            "class A { v = 1; } var one = new A();",
            "class C { #v = 1; read(){ return this.#v; } } const one = new C(); one.read();",
            "class B { #h = () => this; get(){ return this.#h(); } } var last; for (var i = 0; i < 500; i++) { last = new B(); } last.get();",
            "class S { static #self = S; static #all = []; #x = S.#all.push(this); static own(){ return S.#self; } } new S(); S.own();",
            "class R { constructor(o){ return o; } } class T extends R { #m(){ return this; } #x = this; } var target = {}; new T(target);"
        };
        // 참조 고리의 종류마다 엔진 하나를 버리고 수거를 확인한다.
        for (int i = 0; i < sources.length; i++) {
            Check.isTrue(cleared(discardedRealm(sources[i])), "the realm was collected: " + sources[i]);
        }
    }

    /**
     * Private elements of one object from several classes, nested classes with the same name and proxies stay separate.
     * <p>
     * 한 객체에 있는 여러 클래스의 private 요소, 이름이 같은 중첩 클래스, 프록시의 요소가 서로 섞이지 않는다.
     */
    public void testSeveralBrandsOnOneObject() {
        String returning = "class R { constructor(o){ return o; } } ";
        Check.equal("1,2,3", Scripts.eval(returning + "class A extends R { #v = 1; static get(o){ return o.#v; } }"
                + "class B extends R { #v = 2; static get(o){ return o.#v; } } class C extends R { #v = 3; static get(o){ return o.#v; } }"
                + "var o = {}; new B(o); new A(o); new C(o); [A.get(o), B.get(o), C.get(o)].join()"), "three classes on one object");
        Check.equal("outer,inner,TypeError", Scripts.eval("class Outer { #v = 'outer'; read(){ return this.#v; } make(){"
                + " return class Inner { #v = 'inner'; read(o){ return o.#v; } }; } }"
                + "var outer = new Outer(), Inner = outer.make(), inner = new Inner(), e;"
                + "try { inner.read(outer); } catch (x) { e = x.name; } [outer.read(), inner.read(inner), e].join()"), "nested class of the same name");
        Check.equal("5,TypeError,true,false", Scripts.eval(returning + "class P extends R { #v = 5; static get(o){ return o.#v; }"
                + " static has(o){ return #v in o; } } var target = {}, proxy = new Proxy(target, {}), e; new P(proxy);"
                + "try { P.get(target); } catch (x) { e = x.name; } [P.get(proxy), e, P.has(proxy), P.has(target)].join()"), "proxy and target");
        Check.equal("7,8,8", Scripts.eval("class F { #a; #b = 7; set(v){ this.#a = v; } read(){ return this.#a; } b(){ return this.#b; } }"
                + "var f = Object.freeze(new F()); f.set(8); [f.b(), f.read(), f.read()].join()"), "a frozen object keeps writable private fields");
        Check.equal("undefined,true", Scripts.eval("class U { #a; read(){ return this.#a; } has(){ return #a in this; } }"
                + "var u = new U(); [String(u.read()), u.has()].join()"), "a field without a value exists");
    }
}
