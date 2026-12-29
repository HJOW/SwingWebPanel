package org.duckdns.hjow.swingwebpanel;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks the browser without optional platform libraries. / 선택 플랫폼 라이브러리 없이 브라우저를 검증한다. */
public final class NativeBridgesTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public NativeBridgesTest() { }

    /** Checks independent settings, cleanup and disposal. / 독립 설정과 정리 및 폐기를 확인한다. */
    public void testBridgePanelPolicy() {
        SwingWebPanel first = new SwingWebPanel();
        SwingWebPanel second = new SwingWebPanel();
        try {
            Check.isTrue(first.isNativeBridgeEnabled(), "default allowed");
            Check.isFalse(first.isVideoModuleEnabled(), "default video off");
            first.setNativeBridgeEnabled(false);
            boolean cpu = SwingWebPanel.isVideoModuleAvailable(false);
            if (cpu) {
                first.setVideoModuleEnabled(true);
            }
            first.setContent("first", "text/plain");
            second.setContent("second", "text/plain");
            first.clean();
            Check.isFalse(first.isNativeBridgeEnabled(), "clean keeps preference");
            Check.equal(Boolean.valueOf(cpu), Boolean.valueOf(first.isVideoModuleEnabled()), "clean keeps video");
            Check.isTrue(second.isNativeBridgeEnabled(), "independent panel");
            first.setNativeBridgeEnabled(true);
            first.setNativeBridgeEnabled(false);
            Check.equal(Boolean.valueOf(cpu), Boolean.valueOf(first.isVideoModuleEnabled()), "fallback");
            first.disposeKeepingStorage();
            Check.isFalse(first.isNativeBridgeEnabled(), "disposed");
            Check.isFalse(first.isVideoModuleEnabled(), "video released");
            try {
                first.setNativeBridgeEnabled(true);
                Check.fail("disposed setting");
            } catch (IllegalStateException expected) {
                Check.isTrue(second.isNativeBridgeEnabled(), "second still alive");
            }
        } finally {
            first.disposeKeepingStorage();
            second.disposeKeepingStorage();
        }
    }

    /** Checks isolation of two optional services. / 두 선택 서비스의 독립성을 확인한다. */
    public void testBridgeIndependentServices() {
        Check.isNull(NativeBridges.openGraphics(false, 2, 1, 1), "disabled graphics");
        // 두 서비스 중 각각 하나만 실패하게 한다.
        for (int i = 0; i < 2; i++) {
            final boolean mediaFails = i == 0;
            final ClassLoader loader = NativeBridgesTest.class.getClassLoader();
            java.lang.reflect.InvocationHandler handler = new java.lang.reflect.InvocationHandler() {
                public Object invoke(Object proxy, java.lang.reflect.Method method, Object[] args) {
                    if (mediaFails == "videoProvider".equals(method.getName())) {
                        throw new UnsatisfiedLinkError("service unavailable");
                    }
                    return java.lang.reflect.Proxy.newProxyInstance(loader, new Class<?>[] { method.getReturnType() }, this);
                }
            };
            NativeBridgeProvider provider = (NativeBridgeProvider) java.lang.reflect.Proxy.newProxyInstance(loader,
                    new Class<?>[] { NativeBridgeProvider.Graphics.class, NativeBridgeProvider.Video.class }, handler);
            Check.isTrue((NativeBridges.video(provider) == null) == mediaFails, "video discovery");
            Check.isTrue((NativeBridges.graphics(provider, 2, 3, 4) != null) == mediaFails, "graphics discovery");
            Check.isTrue((NativeBridges.video(provider) == null) == mediaFails, "repeat after graphics");
        }
    }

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
