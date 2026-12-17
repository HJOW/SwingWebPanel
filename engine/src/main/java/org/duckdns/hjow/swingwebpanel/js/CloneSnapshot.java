package org.duckdns.hjow.swingwebpanel.js;

/**
 * The serialized form of one {@link CloneableHostObject}. It is restored in
 * the realm that receives the cloned value.
 * <p>
 * {@link CloneableHostObject} 하나의 직렬화 형식이다. 복제된 값을 받는 realm 에서
 * 복원된다.
 */
public interface CloneSnapshot {
    /**
     * Restores the host object in a realm.
     * realm 에서 호스트 객체를 복원한다.
     *
     * @param realm target realm / 대상 realm
     * @return the restored value / 복원한 값
     */
    JsValue restore(JsRealm realm);
}
