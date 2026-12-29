package org.duckdns.hjow.swingwebpanel;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks discovery with only the bridge installed. / 브리지만 설치한 구성을 확인한다. */
public final class BridgeClasspathTest {
    /** Creates the suite. / 시험 모음을 만든다. */
    public BridgeClasspathTest() { }

    /** Loads the service without initializing JNI. / JNI 초기화 없이 서비스를 로드한다. */
    public void testBridgeDiscovery() {
        Check.isNull(NativeBridges.find(false), "disabled");
        String resource = new org.duckdns.hjow.swingwebpanel.nativebridge.SystemBridge().libraryResource();
        Check.equal(Boolean.valueOf(resource != null), Boolean.valueOf(NativeBridges.find(true) != null), "supported process");
    }
}
