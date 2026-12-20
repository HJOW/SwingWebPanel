package org.duckdns.hjow.swingwebpanel.js.builtins.typed;

import org.duckdns.hjow.swingwebpanel.js.JsOptimizations;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;

/**
 * The function object of the built-in <code>%TypedArray%.prototype.length</code> getter (plan item P66-04-d). It is a marker:
 * a typed array that finds this getter for <code>length</code> along its prototype chain may read its length without calling
 * it, with the same result.
 * <p>
 * 내장 <code>%TypedArray%.prototype.length</code> getter 의 함수 객체(계획 항목 P66-04-d). 표식 역할을 한다. 형식화 배열이 프로토타입
 * 체인에서 <code>length</code> 로 이 getter 를 찾으면 호출하지 않고 길이를 읽어도 결과가 같다.
 */
final class TypedLengthGetter extends NativeFunction {

    /**
     * The optimization setting of the realm that created the getter.
     * <p>
     * getter 를 만든 realm 의 최적화 설정.
     */
    private final JsOptimizations optimizations;

    /**
     * Creates the getter.
     * <p>
     * getter 를 만든다.
     *
     * @param realm the realm / realm
     * @param call  the getter behaviour / getter 동작
     */
    TypedLengthGetter(JsRealm realm, NativeFunction.Call call) {
        super(realm, "get length", 0, call);
        this.optimizations = realm.getOptimizations();
    }

    /**
     * Tests whether typed arrays may skip the call.
     * <p>
     * 형식화 배열이 호출을 생략할 수 있는지 검사한다.
     *
     * @return true if the realm has {@link JsOptimizations#OBJECT_SHAPES} enabled / realm 에서
     *         {@link JsOptimizations#OBJECT_SHAPES} 가 켜져 있으면 true
     */
    boolean mayShortcut() {
        return optimizations.isEnabled(JsOptimizations.OBJECT_SHAPES);
    }
}
