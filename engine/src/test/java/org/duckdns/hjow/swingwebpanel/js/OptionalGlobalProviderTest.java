package org.duckdns.hjow.swingwebpanel.js;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/**
 * Checks the optional global provider hook: an installed provider adds its globals, a missing class or a failing
 * provider leaves the standard realm working (plan item P65-01-b03).
 * <p>
 * 선택 전역 공급자 접점을 확인한다: 설치된 공급자는 전역을 추가하고, 없는 클래스나 실패한 공급자는 표준 realm 을
 * 정상으로 유지한다(계획 P65-01-b03).
 */
public class OptionalGlobalProviderTest {

    /**
     * Creates the suite.
     * <p>
     * 스위트를 만든다.
     */
    public OptionalGlobalProviderTest() {
    }

    /**
     * A test provider that defines one marker global.
     * <p>
     * 표식 전역 하나를 정의하는 시험 공급자.
     */
    public static final class InstalledProvider implements OptionalGlobalProvider {

        /**
         * Creates the provider through the reflective entry point.
         * <p>
         * 리플렉션 진입점을 통해 공급자를 만든다.
         */
        public InstalledProvider() {
        }

        /**
         * Installs the marker global.
         * <p>
         * 표식 전역을 설치한다.
         *
         * @param realm target realm / 대상 realm
         */
        public void install(JsRealm realm) {
            realm.getGlobalObject().defineOwnProperty("installedMarker",
                    PropertyDescriptor.data(JsString.of("yes"), true, false, true));
        }
    }

    /**
     * A test provider whose static initializer always fails.
     * <p>
     * 정적 초기화가 항상 실패하는 시험 공급자.
     */
    public static final class FailingProvider implements OptionalGlobalProvider {

        static {
            // 의도적으로 클래스 초기화를 실패시킨다.
            if (Boolean.TRUE.booleanValue()) {
                throw new IllegalStateException("provider failure");
            }
        }

        /**
         * Creates the provider through the reflective entry point.
         * <p>
         * 리플렉션 진입점을 통해 공급자를 만든다.
         */
        public FailingProvider() {
        }

        /**
         * Never reached because class initialization fails first.
         * <p>
         * 클래스 초기화가 먼저 실패하므로 도달하지 않는다.
         *
         * @param realm target realm / 대상 realm
         */
        public void install(JsRealm realm) {
            throw new AssertionError("install must not be reached");
        }
    }

    /**
     * An installed provider adds its global to the new realm.
     * <p>
     * 설치된 공급자는 새 realm 에 전역을 추가한다.
     */
    public void testInstalledProviderAddsGlobal() {
        withProvider(InstalledProvider.class.getName(), new Body() {
            public void run() {
                JsRealm realm = JsRealm.create();
                Check.equal("string", Ops.toString(realm.evaluateScript("typeof installedMarker", "provider.js")),
                        "the provider defined the marker");
                Check.equal("yes", Ops.toString(realm.evaluateScript("installedMarker", "provider.js")),
                        "the marker value");
            }
        });
    }

    /**
     * A missing provider class leaves the standard realm working.
     * <p>
     * 없는 공급자 클래스는 표준 realm 을 정상으로 유지한다.
     */
    public void testAbsentProviderKeepsDefaultRealm() {
        withProvider("no.such.OptionalProvider", new Body() {
            public void run() {
                JsRealm realm = JsRealm.create();
                Check.equal("undefined", Ops.toString(realm.evaluateScript("typeof WebAssembly", "absent.js")),
                        "no WebAssembly global without the provider");
                Check.equal("42", Ops.toString(realm.evaluateScript("6 * 7", "absent.js")), "ordinary script works");
            }
        });
    }

    /**
     * A provider whose class initialization fails leaves the standard realm working.
     * <p>
     * 클래스 초기화가 실패하는 공급자는 표준 realm 을 정상으로 유지한다.
     */
    public void testFailingProviderKeepsDefaultRealm() {
        withProvider(FailingProvider.class.getName(), new Body() {
            public void run() {
                JsRealm realm = JsRealm.create();
                Check.equal("undefined", Ops.toString(realm.evaluateScript("typeof WebAssembly", "failing.js")),
                        "no WebAssembly global after a failed provider");
                Check.equal("42", Ops.toString(realm.evaluateScript("6 * 7", "failing.js")), "ordinary script works");
            }
        });
    }

    /**
     * A runnable body for one provider configuration.
     * <p>
     * 공급자 설정 하나에 대한 실행 본문.
     */
    private interface Body {

        /**
         * Runs the check.
         * <p>
         * 검사를 실행한다.
         */
        void run();
    }

    /**
     * Sets the provider property for one body and restores it afterwards.
     * <p>
     * 본문 하나 동안 공급자 속성을 지정하고 뒤에 원래대로 되돌린다.
     *
     * @param className provider class name / 공급자 클래스 이름
     * @param body      check to run / 실행할 검사
     */
    private static void withProvider(String className, Body body) {
        String previous = System.getProperty(JsRealm.OPTIONAL_PROVIDER_PROPERTY);
        System.setProperty(JsRealm.OPTIONAL_PROVIDER_PROPERTY, className);
        try {
            body.run();
        } finally {
            if (previous == null) {
                System.clearProperty(JsRealm.OPTIONAL_PROVIDER_PROPERTY);
            } else {
                System.setProperty(JsRealm.OPTIONAL_PROVIDER_PROPERTY, previous);
            }
        }
    }
}
