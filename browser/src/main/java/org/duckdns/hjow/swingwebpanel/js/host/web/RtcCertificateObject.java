package org.duckdns.hjow.swingwebpanel.js.host.web;

import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredCloneException;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcCertificateIdentity;

/** Script certificate with private signer and storage-origin slots. / 비공개 서명기 및 저장소 오리진 슬롯을 갖는 스크립트 인증서. */
public final class RtcCertificateObject extends JsObject {
    /** Intrinsic name of the interface in a recipient Window. / 수신 Window의 인터페이스 내부 이름. */
    static final String PROTOTYPE = "%RTCCertificate.prototype%";
    /** Origin of the document that issued the certificate. / 인증서를 발급한 문서의 오리진. */
    final Origin origin;
    /** Private native signer handle. / 비공개 네이티브 서명 핸들. */
    final RtcCertificateIdentity identity;

    /** Associates a public wrapper with its original origin and signer. / 공개 래퍼를 원래 오리진과 서명기에 연결한다. */
    RtcCertificateObject(JsObject prototype, Origin origin, RtcCertificateIdentity identity) {
        super(prototype);
        this.origin = origin;
        this.identity = identity;
    }

    /** Records an opaque key handle and its originating scope for a structured clone. / 구조화 복제용으로 불투명 키 핸들과 생성 범위를 기록한다. */
    public Snapshot snapshot() {
        return new Snapshot(origin, identity);
    }

    /** Serializable slots of an RTCCertificate in the running process. / 실행 중 프로세스에서 직렬화할 수 있는 RTCCertificate 슬롯. */
    public static final class Snapshot {
        /** Source storage origin retained even after transfer to a different origin. / 다른 오리진으로 옮긴 뒤에도 유지하는 발급 저장소 오리진. */
        private final Origin origin;
        /** Opaque handle whose signer remains available to the authorized origin. / 허용된 오리진에서 서명기를 사용할 수 있게 하는 불투명 핸들. */
        private final RtcCertificateIdentity identity;

        /** Copies only the internal slots of a certificate. / 인증서의 내부 슬롯만 기록한다. */
        private Snapshot(Origin origin, RtcCertificateIdentity identity) {
            this.origin = origin;
            this.identity = identity;
        }

        /** Accounts for the certificate DER and its public origin. / 인증서 DER와 공개 오리진의 크기를 계산한다. */
        public long byteLength() {
            return 32L + identity.getEncodedSize() + origin.serialize().length() * 2L;
        }

        /** Creates a distinct wrapper in the recipient Window and preserves the origin restriction. /
         * 원래 오리진 제한을 보존하며 수신 Window에서 별도 래퍼를 만든다. */
        public RtcCertificateObject restore(JsRealm realm) {
            JsObject prototype = realm.getIntrinsic(PROTOTYPE);
            if (prototype == null) {
                throw new StructuredCloneException("RTCCertificate is unavailable in the receiving context.");
            }
            return new RtcCertificateObject(prototype, origin, identity);
        }
    }
}
