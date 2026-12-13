package org.duckdns.hjow.swingwebpanel.net;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies independent camera and microphone response and frame policies. / 독립적인 카메라·마이크의 응답 및 프레임 정책을 검증한다. */
public final class CapturePolicyTest {
    /** Creates the capture policy suite. / 캡처 정책 시험 모음을 만든다. */
    public CapturePolicyTest() {
    }

    /** Exercises the response use, default inheritance, explicit delegation and opaque denial. / 응답 적용, 기본 상속, 명시 위임과 불투명 오리진 거부를 시험한다. */
    public void testCameraAndMicrophonePolicy() {
        String address = "https://parent.example";
        Origin parent = Origin.of(address);
        Origin child = Origin.of("https://child.example");
        Origin other = Origin.of("https://other.example");
        ResourceResponse response = new ResourceResponse(address);
        response.addHeader("Permissions-Policy", "camera=(), cross-origin-isolated=()");
        response.addHeader("Permissions-Policy", "microphone=(self \"https://child.example\")");
        CrossOriginPolicy policy = CrossOriginPolicy.from(response);
        Check.isTrue(!policy.allowsCapture(parent, true), "camera header disables the parent");
        Check.isTrue(policy.allowsCapture(parent, false), "microphone allows self");
        Check.isTrue(!policy.allowsIsolation(parent), "isolation field keeps its existing meaning");
        Check.isTrue(policy.allowsChildCapture(parent, parent, parent, null, false), "default same-origin inheritance");
        Check.isTrue(!policy.allowsChildCapture(parent, child, child, null, false), "cross-origin frame requires delegation");
        Check.isTrue(policy.allowsChildCapture(parent, child, child, "camera 'none'; microphone", false), "bare feature delegates to src");
        Check.isTrue(!policy.allowsChildCapture(parent, child, child, "camera *", true), "container cannot override a response denial");
        Check.isTrue(!policy.allowsChildCapture(parent, other, child, "microphone *", false), "header limits a wildcard frame");
        Check.isTrue(!policy.allowsChildCapture(parent, Origin.opaque(), child, "microphone *", false), "opaque frame is denied");
    }
}
