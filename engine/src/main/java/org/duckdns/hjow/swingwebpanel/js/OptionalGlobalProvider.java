package org.duckdns.hjow.swingwebpanel.js;

/**
 * Optional extension installed into a fresh realm when its JAR is on the class path.
 * The engine finds an implementation by class name and calls {@link #install(JsRealm)}
 * once per realm; without the JAR, or when the class cannot be loaded, the realm keeps
 * only its standard globals. The WebAssembly JavaScript binding is the only
 * implementation in this project.
 * <p>
 * JAR 이 클래스패스에 있을 때 새 realm 에 설치되는 선택 확장이다. 엔진이 클래스 이름으로
 * 구현을 찾아 realm마다 {@link #install(JsRealm)} 을 한 번 호출하며, JAR 이 없거나
 * 클래스를 읽을 수 없으면 realm 은 표준 전역만 유지한다. 이 프로젝트의 유일한 구현은
 * WebAssembly JavaScript 바인딩이다.
 */
public interface OptionalGlobalProvider {
    /**
     * Installs the provider's globals into one realm.
     * 공급자의 전역을 realm 하나에 설치한다.
     *
     * @param realm target realm / 대상 realm
     */
    void install(JsRealm realm);
}
