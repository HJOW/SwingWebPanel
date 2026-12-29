package org.duckdns.hjow.swingwebpanel.nativebridge;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks real device allocation without requiring a GPU for the default build.
 * 기본 빌드에 GPU를 요구하지 않고 실제 장치 할당을 확인한다. */
public final class GraphicsTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public GraphicsTest() { }

    /** Exercises a hardware framebuffer or verifies a clean rejection.
     * 하드웨어 프레임버퍼 또는 안전한 거부를 검증한다.
     * @param major requested ES major version / 요청 ES 주 버전 */
    private void device(int major) {
        SystemBridge provider = new SystemBridge();
        if (provider.libraryResource() == null) Check.skip("Unsupported JVM");
        Check.isNull(provider.initialize(), "native bridge loaded");
        String expected = System.getProperty("swp.test.gpu", "");
        // 매번 새 자원을 생성하고 이전 프레임의 화소가 보이지 않는지 확인한다.
        for (int i = 0; i < 3; i++) {
            String report = NativeBridgeLoader.gpuOpen(major, 37, 29);
            if (i == 0) System.out.println("ES " + major + " " + report);
            int[] pixels = new int[37 * 29];
            if (!report.startsWith("OK | ")) {
                Check.isFalse(NativeBridgeLoader.gpuRead(pixels), "no target after rejection");
                if ("hardware".equals(expected)) Check.fail(report);
                if ("reject".equals(expected)) return;
                Check.skip(report);
            }
            try {
                Check.isFalse("reject".equals(expected), report);
                Check.isFalse(NativeBridgeLoader.gpuOpen(major, 1, 1).startsWith("OK"), "one context per worker");
                Check.isFalse(NativeBridgeLoader.gpuRead(new int[1]), "short output");
                Check.isTrue(NativeBridgeLoader.gpuRead(pixels), "read initial surface");
                // 투명한 초기 화면으로 시작한다.
                for (int argb : pixels) Check.equal(0, argb, "initialized");
                Check.isTrue(NativeBridgeLoader.gpuClear(1, 0, 1, 1), "clear magenta");
                Check.isTrue(NativeBridgeLoader.gpuRead(pixels), "read magenta");
                // 가장자리와 홀수 너비의 행 끝까지 확인한다.
                for (int argb : pixels) Check.equal(0xffff00ff, argb, "hardware pixel");
            } finally {
                NativeBridgeLoader.gpuClose();
                NativeBridgeLoader.gpuClose();
            }
            Check.isFalse(NativeBridgeLoader.gpuRead(pixels), "closed target");
        }
    }

    /** Checks ES 2. / ES 2를 검증한다. */
    public void testBridgeGraphicsES2() { device(2); }

    /** Checks ES 3. / ES 3을 검증한다. */
    public void testBridgeGraphicsES3() { device(3); }
}
