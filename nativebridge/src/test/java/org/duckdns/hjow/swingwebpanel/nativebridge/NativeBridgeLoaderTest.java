package org.duckdns.hjow.swingwebpanel.nativebridge;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Exercises JNI extraction, linking and failure isolation. / JNI 추출과 연결, 실패 격리를 시험한다. */
public final class NativeBridgeLoaderTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public NativeBridgeLoaderTest() { }

    /** Loads the real library on supported test JVMs. / 지원 시험 JVM에서 실제 파일을 로드한다. */
    public void testBridgeRealLink() {
        SystemBridge bridge = new SystemBridge();
        if (bridge.libraryResource() == null) {
            Check.skip("Unsupported test JVM");
        }
        Check.isNull(bridge.initialize(), "JNI identity");
        Check.isNull(new SystemBridge().initialize(), "shared loader");
    }

    /** Repeats system discovery and verifies JNI remains usable.
     * 시스템 기능을 재조회하고 JNI가 계속 동작하는지 확인한다. */
    public void testBridgeDecoderRegistration() {
        SystemBridge bridge = new SystemBridge();
        String path = bridge.libraryResource();
        int flags = NativeBridgeLoader.decoderFlags();
        if (path == null) {
            Check.equal(0, flags, "Unsupported system");
            return;
        }
        Check.isNull(bridge.initialize(), "JNI after media discovery");
        boolean linux = path.startsWith("native/linux-");
        Check.equal(0, flags & ~(linux ? 4095 : 1023), "known decoder flags");
        if (linux && flags != 0) {
            Check.isTrue((flags & 3072) != 0, "Linux container available");
        }
        Check.equal(flags, NativeBridgeLoader.decoderFlags(), "repeat enumeration");
        System.out.println((linux ? "GStreamer" : "Media Foundation") + " decoder flags: " + flags);
    }

    /** Counts initialization attempts and emulates linker responses.
     * 초기화 시도 횟수를 세고 링커 응답을 모의한다. */
    private static final class Probe extends NativeBridgeLoader {
        /** Expected identity or simulated failure. / 기대 식별자 또는 모의 실패다. */
        private final String answer;
        /** Extracted file for cleanup checks. / 정리 확인용 추출 파일이다. */
        private File extracted;
        /** Number of link attempts. / 연결 시도 횟수다. */
        private int count;

        /** Sets the response for one independent loader. / 독립 로더의 응답을 정한다.
         * @param answer simulated identity / 모의 식별자 */
        Probe(String answer) { this.answer = answer; }

        /** Simulates denied access. / 쓰기 권한 거부를 모의한다.
         * @return extraction directory / 추출 디렉터리
         * @throws IOException on directory error / 경로 오류 시 */
        File directory() throws IOException {
            if ("denied".equals(answer)) {
                throw new SecurityException("denied");
            }
            return super.directory();
        }

        /** Checks the file before reporting an ABI. / ABI 응답 전에 파일을 확인한다.
         * @param file temporary library / 임시 라이브러리
         * @return simulated ABI / 모의 ABI */
        String link(File file) {
            count++;
            extracted = file;
            Check.isTrue(file.isAbsolute() && file.isFile(), "absolute file");
            if (answer == null) {
                throw new UnsatisfiedLinkError("missing dependency");
            }
            return answer;
        }
    }

    /** Checks concurrent first use and stable errors. / 동시 최초 사용과 실패 결과 보존을 확인한다.
     * @throws Exception on interruption / 대기 중단 시 */
    public void testBridgeConcurrentLink() throws Exception {
        final String path = new SystemBridge().libraryResource();
        if (path == null) {
            Check.skip("Unsupported test JVM");
        }
        final Probe probe = new Probe("1:" + path.split("/")[1]);
        final CountDownLatch ready = new CountDownLatch(1);
        final CountDownLatch done = new CountDownLatch(8);
        final String[] results = new String[8];
        // 최초 호출을 여러 스레드에서 동시에 시작한다.
        for (int i = 0; i < results.length; i++) {
            final int slot = i;
            results[i] = "not called";
            new Thread(new Runnable() {
                public void run() {
                    try {
                        ready.await();
                        results[slot] = probe.initialize(path);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                }
            }).start();
        }
        ready.countDown();
        Check.isTrue(done.await(10, TimeUnit.SECONDS), "initialization timeout");
        // 호출자가 모두 성공했지만 추출과 연결은 한 차례여야 한다.
        for (String result : results) {
            Check.isNull(result, "concurrent load");
        }
        Check.equal(1, probe.count, "one link");
        Check.isFalse(probe.extracted.exists(), "cleanup");
        Probe absent = new Probe(null);
        Check.isTrue(absent.initialize(path).contains("missing dependency"), "link failure");
        Check.notNull(absent.initialize(path), "stable failure");
        Check.equal(1, absent.count, "no retry");
        Check.isFalse(absent.extracted.exists(), "failed link cleanup");
        Check.isTrue(new Probe("denied").initialize(path).contains("denied"), "permissions");
        Check.isTrue(new Probe("2:future").initialize(path).contains("Unexpected native ABI"), "ABI mismatch");
        Check.notNull(new Probe("other").initialize("native/../wrong.dll"), "unknown resource");
    }
}
