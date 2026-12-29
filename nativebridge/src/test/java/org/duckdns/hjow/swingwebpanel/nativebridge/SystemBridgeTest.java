package org.duckdns.hjow.swingwebpanel.nativebridge;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Tests platform selection independently of installed codecs. / 코덱 설치와 무관하게 플랫폼 선택을 시험한다. */
public final class SystemBridgeTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public SystemBridgeTest() { }

    /** Checks supported targets and exclusions. / 지원 대상과 제외 대상을 확인한다. */
    public void testPlatforms() {
        Check.equal("native/windows-x64/swpbridge.dll", SystemBridge.resource("Windows 10", "amd64"), "win");
        Check.equal("native/windows-arm64/swpbridge.dll", SystemBridge.resource("Windows 11", "aarch64"), "win arm");
        Check.equal("native/linux-x64/libswpbridge.so", SystemBridge.resource("Linux", "x86_64"), "linux");
        Check.equal("native/linux-arm64/libswpbridge.so", SystemBridge.resource("Linux", "ARM64"), "linux arm");
        Check.isNull(SystemBridge.resource("Darwin", "amd64"), "other OS");
        Check.isNull(SystemBridge.resource("Linux", "x86"), "32 bit");
        Check.isNull(SystemBridge.resource("Linux", "../arm64"), "unknown");
    }
}
