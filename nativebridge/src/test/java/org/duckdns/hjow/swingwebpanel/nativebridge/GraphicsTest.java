package org.duckdns.hjow.swingwebpanel.nativebridge;

import org.duckdns.hjow.swingwebpanel.NativeBridgeProvider.Surface;
import org.duckdns.hjow.swingwebpanel.NativeBridges;
import org.duckdns.hjow.swingwebpanel.js.host.canvas.CanvasSurface;
import org.duckdns.hjow.swingwebpanel.js.host.canvas.CanvasGraphics;
import org.duckdns.hjow.swingwebpanel.media.image.DecodedImage;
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

    /** Checks command lengths and exact readback limits without a script wrapper.
     * 스크립트 래퍼 없이 명령 길이와 읽기 경계를 검사한다.
     * @throws Exception on device errors / 장치 오류 시 */
    public void testBridgeWebGLNativeBounds() throws Exception {
        int initial = SystemGraphics.count();
        Surface s = NativeBridges.openGraphics(true, 2, 4, 4);
        if (s == null) {
            if ("hardware".equals(System.getProperty("swp.test.gpu"))) Check.fail("Expected graphics device");
            if ("reject".equals(System.getProperty("swp.test.gpu"))) return;
            Check.skip("No graphics device");
        }
        try {
            Check.equal(0x501, s.command(40, null, null, null), "missing parameters");
            Check.equal(0x501, s.command(80, new int[3], null, null), "unused tail");
            Check.equal(0x501, s.command(72, new int[4], null, null), "short clear color");
            Check.equal(0x500, s.command(999, new int[2], null, null), "unknown operation");
            Check.equal(0x501, s.command(40, new int[] { 0, 0, 4, 4 }, new byte[63], null), "short output");
            Check.equal(0x501, s.command(40, new int[] { 1, 0, Integer.MAX_VALUE, 1 }, new byte[4], null), "large width");
            Check.equal(0x502, s.command(20, new int[] { 0, 2, 0x1406, 0, 0, 4 }, new byte[8], null), "vertex end");
            Check.equal(0x501, s.command(22, new int[] { 4, 2, Integer.MAX_VALUE, 0 }, null, null), "last vertex");
            Check.equal(0x502, s.command(23, new int[] { 4, 1, 2, 0x1403 }, new byte[3], null), "index end");
            Check.equal(0x501, s.command(36, new int[] { 0, 4 }, new byte[63], null), "short matrix");
            Check.equal(0x501, s.command(55, new int[] { 0xde1, 12, 0, 0, 2, 2, 0x1908, 0x1401 },
                    new byte[16], null), "mip dimensions");
            Check.isTrue(s.clear(1, 0, 0, 1), "survives invalid input");
            byte[] rgba = new byte[4];
            Check.equal(0, s.command(40, new int[] { 3, 3, 1, 1 }, rgba, null), "last pixel");
            Check.equal(255, rgba[0] & 255, "red");
            Check.equal(255, rgba[3] & 255, "opaque");
        } finally {
            s.close();
            drained(initial);
        }
    }


    /** Waits for the graphics workers to release their native targets.
     * 그래픽 스레드가 네이티브 대상을 해제할 때까지 기다린다.
     * @param initial previous context count / 이전 컨텍스트 개수
     * @throws InterruptedException on cancellation / 취소 시 */
    private void drained(int initial) throws InterruptedException {
        long deadline = System.nanoTime() + 5000000000L;
        // 비동기 해제가 끝날 때까지 기다린다.
        while (SystemGraphics.count() != initial && System.nanoTime() < deadline) Thread.sleep(10L);
        Check.equal(initial, SystemGraphics.count(), "owners released");
    }

    /** Tests isolation, resize and disposal under contention.
     * 독립성, 크기 변경과 동시 폐기를 검증한다.
     * @throws Exception on interruption / 중단 시 */
    public void testBridgeGraphicsOwners() throws Exception {
        int initial = SystemGraphics.count();
        SystemBridge bridge = new SystemBridge();
        String expected = System.getProperty("swp.test.gpu", "");
        boolean reject = "reject".equals(expected) || java.awt.GraphicsEnvironment.isHeadless();
        Check.isNull(bridge.openGraphics(2, Integer.MAX_VALUE, 3), "overflow");
        Check.isNull(bridge.openGraphics(1, 1, 1), "unknown version");
        final Surface first = NativeBridges.openGraphics(true, 2, 9, 5);
        Surface second = null;
        try {
            if (reject) {
                Check.isNull(first, "unavailable GPU");
                if (Boolean.getBoolean("swp.test.expectVideo")) Check.isTrue(bridge.videoProvider() != null, "video survives");
                return;
            }
            if (first == null) {
                if ("hardware".equals(expected)) Check.fail("missing hardware owner");
                Check.skip("GPU unavailable");
            }
            if (Boolean.getBoolean("swp.test.noVideo")) Check.isNull(bridge.videoProvider(), "no system media");
            second = NativeBridges.openGraphics(true, 2, 9, 5);
            Check.isTrue(second != null, "second context");
            Check.isTrue(first.clear(1, 0, 0, 1), "red");
            Check.isTrue(second.clear(0, 0, 1, 1), "blue");
            int[] frame = new int[45];
            Check.isFalse(first.read(new int[44]), "bad buffer");
            Check.isTrue(first.read(frame), "read first");
            Check.equal(0xffff0000, frame[0], "isolated red");
            Check.isTrue(first.scissor(true, 0, 0, 9, 2), "lower rows");
            Check.isTrue(first.resize(7, 3), "resize");
            int[] resized = new int[21];
            Check.isTrue(first.read(resized), "resize pixels");
            // 크기가 바뀌면 자르기 밖의 화소도 모두 지워야 한다.
            for (int pixel : resized) Check.equal(0, pixel, "blank after resize");
            Check.isTrue(first.clear(0, 1, 0, 0.5f) && first.read(resized), "half green");
            Check.equal(0, resized[0], "transparent top");
            Check.equal(0x8000ff00, resized[20], "bottom half green");
            final java.util.concurrent.CountDownLatch ready = new java.util.concurrent.CountDownLatch(1);
            Thread reader = new Thread(new Runnable() {
                public void run() {
                    int[] pixels = new int[21];
                    ready.countDown();
                    // 닫기와 읽기를 경합시킨다.
                    while (first.read(pixels)) { Thread.yield(); }
                }
            });
            reader.setDaemon(true);
            reader.start();
            ready.await();
            first.close();
            first.close();
            reader.join(3000);
            Check.isFalse(reader.isAlive(), "closed while reading");
            Check.isFalse(first.clear(0, 0, 0, 1), "use after close");
            Check.isTrue(second.read(frame), "second alive");
            Check.equal(0xff0000ff, frame[44], "isolated blue");
            Check.isFalse(second.resize(4097, 4096), "target limit");
            Check.isFalse(second.read(frame), "lost on allocation refusal");
        } finally {
            if (first != null) first.close();
            if (second != null) second.close();
            drained(initial);
        }
    }

    /** Verifies frame orientation, color conversion and immutable Swing snapshots.
     * 프레임 방향과 색 변환, 불변 Swing 스냅샷을 검증한다.
     * @throws Exception on interruption / 중단 시 */
    public void testBridgeGraphicsCanvas() throws Exception {
        int initial = SystemGraphics.count();
        final int[] notifications = new int[1];
        // 일반 알파, 미리 곱한 알파, 불투명 모드를 비교한다.
        for (int mode = 0; mode < 3; mode++) {
            CanvasSurface canvas = new CanvasSurface(11, 7, new CanvasSurface.Listener() {
                public void surfaceChanged() { notifications[0]++; }
            });
            try {
                CanvasGraphics graphics = canvas.attachGraphics(NativeBridges.openGraphics(true, 2, 11, 7), mode != 2, mode == 1);
                if (graphics == null) {
                    if ("hardware".equals(System.getProperty("swp.test.gpu"))) Check.fail("no GPU for canvas");
                    Check.skip("No hardware canvas");
                }
                Check.isNull(canvas.getContext(), "no second 2D mode");
                canvas.snapshot();
                notifications[0] = 0;
                graphics.clear(1, 0, 0, 1);
                graphics.scissor(true, 0, 0, 11, 3);
                graphics.clear(0, mode == 1 ? 0.5f : 1, 0, 0.5f);
                Check.equal(1, notifications[0], "one notification per frame");
                DecodedImage image = canvas.snapshot();
                int[] pixels = image.getFrames().get(0).getArgb();
                Check.isTrue(image == canvas.snapshot(), "snapshot reused");
                Check.equal(0xffff0000, pixels[43], "upper edge");
                Check.equal(mode == 2 ? 0xff00ff00 : 0x8000ff00, pixels[44], "lower edge");
                Check.equal(pixels[44], canvas.image(true).getPixels()[76], "image source");
                canvas.resize(5, 4);
                Check.equal(mode == 2 ? 0xff000000 : 0, canvas.snapshot().getFrames().get(0).getArgb()[19], "blank");
                graphics.clear(0, 0, 1, 1);
                Check.equal(0xff0000ff, canvas.snapshot().getFrames().get(0).getArgb()[19], "new output");
                Check.equal(0xffff0000, image.getFrames().get(0).getArgb()[43], "published image unchanged");
                canvas.dispose();
                Check.isTrue(graphics.isLost(), "disposed");
                graphics.clear(1, 1, 0, 1);
                Check.isNull(canvas.snapshot(), "no stale frame");
            } finally {
                canvas.dispose();
                drained(initial);
            }
        }
    }

    /** Checks ES 2. / ES 2를 검증한다. */
    public void testBridgeGraphicsES2() { device(2); }

    /** Checks ES 3. / ES 3을 검증한다. */
    public void testBridgeGraphicsES3() { device(3); }
}
