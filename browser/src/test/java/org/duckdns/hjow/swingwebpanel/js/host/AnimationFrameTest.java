package org.duckdns.hjow.swingwebpanel.js.host;

import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Tests of when animation frames run (plan item P67-05), with a manual clock that scripts can move to stand for the time they need.
 * <p>
 * 애니메이션 프레임이 실행되는 시각의 시험(계획 항목 P67-05). 스크립트가 걸린 시간을 나타내도록 옮길 수 있는 수동 시계를 쓴다.
 */
public class AnimationFrameTest {

    /**
     * Creates the suite.
     * <p>
     * 스위트를 만든다.
     */
    public AnimationFrameTest() {
    }

    /**
     * Loads a script into a page that has the function <code>spend(ms)</code>, which moves the clock, and <code>at()</code>, which returns the
     * milliseconds since the start.
     * <p>
     * 시계를 옮기는 <code>spend(ms)</code> 와 시작 뒤의 밀리초를 반환하는 <code>at()</code> 함수가 있는 페이지에 스크립트를 넣는다.
     *
     * @param script the script / 스크립트
     * @return the page / 페이지
     */
    private static PageFixture page(String script) {
        final PageFixture f = new PageFixture().load("<p>frames</p>");
        final long start = f.env.scheduler.now();
        JsRealm realm = f.scripts.getRealm();
        realm.getGlobalObject().defineBuiltin("spend", realm.newFunction("spend", 1, new NativeFunction.Call() {
            /** Moves the clock. / 시계를 옮긴다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                synchronized (f.env.scheduler) {
                    f.env.scheduler.now += (long) Ops.toNumber(args[0]);
                }
                return Js.UNDEFINED;
            }
        }));
        realm.getGlobalObject().defineBuiltin("at", realm.newFunction("at", 0, new NativeFunction.Call() {
            /** Returns the time since the start. / 시작 뒤의 시간을 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return Js.num(f.env.scheduler.now() - start);
            }
        }));
        f.scripts.evaluate("var log = [], n = 0; " + script, "test");
        return f;
    }

    /**
     * Returns the entries that the script wrote into <code>log</code>.
     * <p>
     * 스크립트가 <code>log</code> 에 적은 항목을 반환한다.
     *
     * @param f the page / 페이지
     * @return the joined entries / 이은 항목
     */
    private static String log(PageFixture f) {
        return f.scripts.evaluate("log.join()", "test");
    }

    /**
     * The time that the callbacks need is not added to the distance of the frames, wherever the next frame is requested.
     * <p>
     * 다음 프레임을 어디서 요청하든 콜백이 걸린 시간은 프레임 간격에 더해지지 않는다.
     */
    public void testShortCallbacksKeepTheInterval() {
        PageFixture f = page("requestAnimationFrame(function tick() { log.push(at()); requestAnimationFrame(tick); spend(5); });");
        f.advance(80);
        Check.equal("16,32,48,64,80", log(f), "requested first");
        f = page("requestAnimationFrame(function tick() { log.push(at()); spend(9); requestAnimationFrame(tick); });");
        f.advance(80);
        Check.equal("16,32,48,64,80", log(f), "requested last");
        f = page("requestAnimationFrame(function tick() { log.push(at()); spend(4); setTimeout(function () { requestAnimationFrame(tick); }, 3); });");
        f.advance(64);
        Check.equal("16,32,48,64", log(f), "requested in a timer after the frame");
        f = page("(async function () { while (true) { await new Promise(requestAnimationFrame); log.push(at()); spend(6); } })();");
        f.advance(64);
        Check.equal("16,32,48,64", log(f), "requested in a microtask after the frame");
    }

    /**
     * Callbacks that need longer than the interval run one after the other, and a single long one is not followed by a burst.
     * <p>
     * 간격보다 오래 걸리는 콜백은 차례로 이어지며, 한 번 오래 걸린 뒤에 프레임이 몰려 실행되지 않는다.
     */
    public void testLateFramesAreNotCaughtUp() {
        PageFixture f = page("requestAnimationFrame(function tick() { log.push(at()); requestAnimationFrame(tick); spend(20); });");
        f.advance(90);
        Check.equal("16,36,56,76", log(f), "every frame starts when the last one ended");
        f = page("requestAnimationFrame(function tick() { log.push(at()); requestAnimationFrame(tick); spend(n++ == 1 ? 100 : 1); });");
        f.advance(200);
        Check.equal("16,32,132,148,164,180,196", log(f), "one long frame");
        f = page("(async function () { while (true) { await new Promise(requestAnimationFrame); log.push(at()); spend(30); } })();");
        f.advance(100);
        Check.equal("16,46,76", log(f), "a late frame requested in a microtask");
    }

    /**
     * After a pause the next frame comes one interval after the request, like the first one.
     * <p>
     * 쉰 뒤의 다음 프레임은 첫 프레임처럼 요청에서 한 간격 뒤에 온다.
     */
    public void testFrameAfterAPause() {
        PageFixture f = page("requestAnimationFrame(function () { log.push(at()); }); setTimeout(function () { requestAnimationFrame(function () {"
                + " log.push(at()); }); }, 1000);");
        f.advance(1100);
        Check.equal("16,1016", log(f), "times of the two frames");
        Check.equal(0, f.env.scheduler.pending(), "no frame runs without a request");
    }

    /**
     * Timers and other tasks run between frames even if the callbacks use the whole time.
     * <p>
     * 콜백이 시간을 모두 써도 타이머와 다른 작업은 프레임 사이에 실행된다.
     */
    public void testOtherTasksAreNotStarved() {
        PageFixture f = page("requestAnimationFrame(function tick() { log.push('f'); requestAnimationFrame(tick);"
                + " setTimeout(function () { log.push('t'); }, 0); spend(40); });");
        f.advance(150);
        Check.equal("f,t,f,t,f,t,f,t", log(f), "the work queued by a frame runs before the next frame");
    }

    /**
     * All callbacks of a frame get the same time, which does not decrease when the system time is set back.
     * <p>
     * 한 프레임의 콜백은 모두 같은 시각을 받으며, 시스템 시각이 뒤로 가도 그 시각은 줄어들지 않는다.
     */
    public void testFrameTime() {
        PageFixture f = page("var last = -1; function tick(t) { log.push(t >= last); last = t; spend(3); if (n++ == 1) spend(-200);"
                + " if (n < 6) requestAnimationFrame(tick); } requestAnimationFrame(tick);"
                + " var a; requestAnimationFrame(function (t) { a = t; spend(2); }); requestAnimationFrame(function (t) { log.push(a === t); });");
        f.advance(600);
        Check.equal("true,true,true,true,true,true,true", log(f), "times");
    }

    /**
     * A callback can cancel another one of the same frame, and requests made in a frame wait for the next one.
     * <p>
     * 콜백은 같은 프레임의 다른 콜백을 취소할 수 있고, 프레임 안의 요청은 다음 프레임을 기다린다.
     */
    public void testCancelInsideAFrame() {
        PageFixture f = page("var later; requestAnimationFrame(function () { log.push('a'); cancelAnimationFrame(later);"
                + " cancelAnimationFrame(requestAnimationFrame(function () { log.push('never'); }));"
                + " requestAnimationFrame(function () { log.push('d' + at()); }); });"
                + " later = requestAnimationFrame(function () { log.push('b'); }); requestAnimationFrame(function () { log.push('c' + at()); });");
        f.advance(40);
        Check.equal("a,c16,d32", log(f), "order");
    }

    /**
     * An error or an aborted script does not stop the animation, and disposing the page inside a frame ends it.
     * <p>
     * 오류나 중단된 스크립트는 애니메이션을 멈추지 않으며, 프레임 안에서 페이지를 폐기하면 끝난다.
     */
    public void testErrorsAndDisposal() {
        PageFixture f = page("requestAnimationFrame(function tick() { log.push(at()); requestAnimationFrame(tick); if (n++ == 0) throw new Error('x'); });");
        f.advance(48);
        Check.equal("16,32,48", log(f), "frames after an error");
        f.scripts.dispose();
        f.advance(100);
        Check.equal(0, f.env.scheduler.pending(), "nothing is scheduled after the disposal");
    }
}
