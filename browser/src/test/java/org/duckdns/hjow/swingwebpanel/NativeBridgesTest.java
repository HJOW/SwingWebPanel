package org.duckdns.hjow.swingwebpanel;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks the browser without optional platform libraries. / 선택 플랫폼 라이브러리 없이 브라우저를 검증한다. */
public final class NativeBridgesTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public NativeBridgesTest() { }

    /** Simulates a broken provider. / 연결에 실패하는 공급자를 모의한다. */
    public static final class Broken implements NativeBridgeProvider {
        /** Creates the provider. / 공급자를 만든다. */
        public Broken() { }
        /** Simulates library incompatibility. / 라이브러리 호환 오류를 모의한다.
         * @return never returns / 반환하지 않음 */
        public String libraryResource() { throw new UnsatisfiedLinkError("test"); }
    }

    /** Verifies optional loading and normal page commit. / 선택 로딩과 정상적인 페이지 확정을 검증한다.
     * @throws Exception on interruption / 대기 중단 시 */
    public void testBridgeIsolation() throws Exception {
        Check.isNull(NativeBridges.find(false), "disabled");
        Check.isNull(NativeBridges.resolve("missing.Test"), "absent");
        Check.isNull(NativeBridges.resolve("java.lang.String"), "incompatible");
        Check.isNull(NativeBridges.resolve(Broken.class.getName()), "link error");
        SwingWebPanel panel = new SwingWebPanel();
        try {
            panel.setContent("<p>ok</p>", "text/html");
            long deadline = System.nanoTime() + 5000000000L;
            // EDT의 페이지 확정까지 제한 시간 안에서 기다린다.
            while (!"about:text".equals(panel.getPage()) && System.nanoTime() < deadline) {
                Thread.sleep(10);
            }
            Check.equal("<p>ok</p>", panel.getContent(), "page without bridge");
        } finally {
            panel.dispose();
        }
    }
}
