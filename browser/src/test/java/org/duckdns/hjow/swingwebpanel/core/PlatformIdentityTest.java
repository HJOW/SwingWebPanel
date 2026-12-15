package org.duckdns.hjow.swingwebpanel.core;

import java.io.File;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks platform UA conventions and the available system library. / UA 플랫폼 표기와 사용 가능한 시스템 라이브러리를 검증한다. */
public final class PlatformIdentityTest {

    /** Creates the suite. / 시험 모음을 만든다. */
    public PlatformIdentityTest() {
    }

    /** Checks formatting with old Windows JVM reports and Unix platform values. / 이전 Windows JVM 보고 값과 Unix 환경의 형식을 검사한다. */
    public void testUserAgentPlatformFormats() {
        PlatformIdentity win64 = PlatformIdentity.of("Windows 8", "6.2", "amd64", "10.0", "");
        Check.equal("Windows NT 10.0; Win64; x64", win64.comment, "Windows uses the version resource");
        Check.equal("Win32", win64.platform, "Windows navigator platform");
        Check.equal("Windows NT 10.0; WOW64", PlatformIdentity.of("Windows 8.1", "6.3", "x86", "10.0", "AMD64").comment,
                "32-bit JVM on 64-bit Windows");
        Check.equal("Windows NT 6.1", PlatformIdentity.of("Windows 7", "6.1", "x86", "", "").comment, "32-bit Windows fallback");
        Check.equal("Windows NT 10.0; Win64; ARM64", PlatformIdentity.of("Windows 11", "10.0", "aarch64", "", "").comment,
                "Windows ARM64");
        PlatformIdentity linux = PlatformIdentity.of("Linux", "6.18.0", "amd64", "", "");
        Check.equal("X11; Linux x86_64", linux.comment, "Linux system comment");
        Check.equal("Linux x86_64", linux.platform, "Linux navigator platform");
        Check.equal("X11; Linux i686", PlatformIdentity.of("Linux", "6.18.0", "x86", "", "").comment, "32-bit Linux");
        PlatformIdentity mac = PlatformIdentity.of("Mac OS X", "10.15.7", "x86_64", "", "");
        Check.equal("Macintosh; Intel Mac OS X 10_15_7", mac.comment, "macOS system comment");
        Check.equal("MacIntel", mac.platform, "macOS navigator platform");
    }

    /** Reads a real Windows PE version resource when present. / 실제 Windows PE 버전 리소스가 있으면 읽는다.
     * @throws Exception if the present library cannot be read / 존재하는 라이브러리를 읽을 수 없으면 발생 */
    public void testUserAgentWindowsVersionResource() throws Exception {
        String root = System.getenv("SystemRoot");
        if (root == null || !new File(root, "System32/kernel32.dll").isFile()) {
            Check.skip("Windows system library is unavailable");
        }
        String actual = WindowsVersionResource.read(new File(root, "System32/kernel32.dll"));
        Check.isTrue(actual.matches("[0-9]+\\.[0-9]+"), "read the version from the Windows library");
        Check.isTrue(Version.DEFAULT_USER_AGENT.contains("(Windows NT " + actual), "UA uses the real NT major and minor");
    }
}
