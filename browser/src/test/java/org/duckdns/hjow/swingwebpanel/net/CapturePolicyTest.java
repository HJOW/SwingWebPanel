package org.duckdns.hjow.swingwebpanel.net;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Verifies independent response and frame policies for capture features. / 각 캡처 기능의 독립된 응답 및 프레임 정책을 검증한다. */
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

    /** Checks display capture inheritance, delegation and response denial. / 화면 캡처의 상속·위임과 응답 거부를 확인한다. */
    public void testDisplayCapturePolicy() {
        String address = "https://parent.example/";
        Origin parent = Origin.of(address);
        Origin child = Origin.of("https://child.example/");
        Origin other = Origin.of("https://other.example/");
        ResourceResponse response = new ResourceResponse(address);
        response.addHeader("Permissions-Policy", "display-capture=(self \"https://child.example\"), camera=()");
        CrossOriginPolicy policy = CrossOriginPolicy.from(response);
        Check.isTrue(policy.allowsDisplayCapture(parent), "display capture allows self independently of camera");
        Check.isFalse(policy.allowsCapture(parent, true), "camera denial is preserved");
        Check.isTrue(policy.allowsChildDisplayCapture(parent, parent, parent, null), "same-origin frame inherits the feature");
        Check.isFalse(policy.allowsChildDisplayCapture(parent, child, child, null), "cross-origin needs frame delegation");
        Check.isTrue(policy.allowsChildDisplayCapture(parent, child, child, "display-capture"), "frame delegates to its source");
        Check.isFalse(policy.allowsChildDisplayCapture(parent, other, child, "display-capture *"), "header bounds a frame wildcard");
        Check.isFalse(policy.allowsChildDisplayCapture(parent, Origin.opaque(), child, "display-capture *"), "opaque frame is denied");
        ResourceResponse denied = new ResourceResponse(address);
        denied.addHeader("Permissions-Policy", "display-capture=()");
        Check.isFalse(CrossOriginPolicy.from(denied).allowsDisplayCapture(parent), "response can deny display capture");
    }
}
