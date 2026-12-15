package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.io.IOException;
import java.math.BigInteger;
import java.util.Collections;
import java.util.concurrent.RejectedExecutionException;
import org.duckdns.hjow.swingwebpanel.js.IteratorRecord;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.ElementType;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrayObject;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.js.host.WebRequestSource;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcCertificateIdentity;
import org.duckdns.hjow.swingwebpanel.net.rtc.RtcHostTransport;

/** Issues origin-bound certificate handles for DTLS in the optional TLS module. / 선택 TLS 모듈의 DTLS에 사용하는 오리진별 인증서 핸들을 발급한다. */
final class RtcCertificateApi {
    /** Default certificate lifetime in milliseconds. / 밀리초 단위의 기본 인증서 수명. */
    private static final long DEFAULT_LIFETIME = 2592000000L;
    /** Maximum certificate lifetime in milliseconds. / 밀리초 단위의 최대 인증서 수명. */
    private static final long MAX_LIFETIME = 31536000000L;
    /** Hexadecimal digits for colon-separated fingerprints. / 콜론으로 구분한 지문용 16진수 숫자. */
    private static final String HEX = "0123456789abcdef";
    /** Owning browser services. / 소유 브라우저 서비스. */
    private final WebApis api;
    /** Origin identifying the scope of its certificates. / 인증서의 범위를 식별하는 오리진. */
    private final Origin origin;
    /** Native certificate prototype in this Window. / 이 Window에 있는 네이티브 인증서 프로토타입. */
    private JsObject prototype;

    /** Ties native certificate objects to the relevant document origin. / 네이티브 인증서 객체를 해당 문서 오리진에 연결한다. */
    RtcCertificateApi(PageScripts page, WebApis api) {
        this.api = api;
        origin = Origin.of(page.getDocument().getOriginUrl());
    }

    /** Installs RTCCertificate and the peer's static certificate factory. / RTCCertificate 및 피어의 정적 인증서 팩터리를 설치한다. */
    void install(JsObject peerConstructor) {
        JsRealm realm = api.realm();
        prototype = Natives.defineClass(realm, realm.getGlobalObject(), "RTCCertificate", 0, null, new NativeFunction.Construct() {
            /** Requires the factory to create the native slots. / 팩터리가 네이티브 슬롯을 만들도록 한다. */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                throw JsException.typeError("Illegal constructor");
            }
        }).prototype;
        Natives.getter(realm, prototype, "expires", this, "expires");
        Natives.method(realm, prototype, "getFingerprints", 0, this, "fingerprints");
        Natives.method(realm, peerConstructor, "generateCertificate", 1, this, "generate");
    }

    /** Returns the expiry without exposing the private signing material. / 개인 서명 자료를 노출하지 않고 만료 시각을 반환한다. */
    JsValue expires(JsValue self, JsValue[] args) {
        return Js.num(Natives.self(self, Certificate.class).identity.getExpires());
    }

    /** Returns the signature digest in a fresh fingerprint dictionary. / 새 지문 사전에 서명 다이제스트를 반환한다. */
    JsValue fingerprints(JsValue self, JsValue[] args) {
        byte[] value = Natives.self(self, Certificate.class).identity.getFingerprint();
        StringBuilder formatted = new StringBuilder(value.length * 3);
        for (byte item : value) { // 각 다이제스트 바이트를 두 자리 16진수로 인코딩한다.
            if (formatted.length() != 0) {
                formatted.append(':');
            }
            formatted.append(HEX.charAt((item >>> 4) & 15)).append(HEX.charAt(item & 15));
        }
        JsObject entry = api.realm().newObject();
        entry.createDataProperty("algorithm", Js.str("sha-256"));
        entry.createDataProperty("value", Js.str(formatted.toString()));
        return api.realm().newArray(Collections.<JsValue>singletonList(entry));
    }

    /** Validates the supported key generation dictionary and starts background issuance. /
     * 지원하는 키 생성 사전을 검증하고 백그라운드에서 인증서를 발급한다. */
    JsValue generate(JsValue self, JsValue[] args) {
        try {
            Natives.requireArgs(args, 1, "generateCertificate", "RTCPeerConnection");
            JsValue argument = args[0];
            JsObject parameters = argument instanceof JsObject ? (JsObject) argument : null;
            long lifetime = expiry(parameters);
            boolean rsa = rsaAlgorithm(argument);
            if (!RtcHostTransport.isDtlsAvailable()) {
                throw api.domError("NotSupportedError", "This DTLS certificate configuration is unavailable");
            }
            Generate job = new Generate(lifetime, rsa);
            job.start();
            return job.result.promise;
        } catch (JsException error) {
            return Promises.rejected(api.realm(), error.getValue(api.realm()));
        }
    }

    /** Validates the mandatory WebRTC algorithms and identifies the requested key type. /
     * 필수 WebRTC 알고리즘을 검증하고 요청한 키 유형을 확인한다. */
    private boolean rsaAlgorithm(JsValue argument) {
        String name = CryptoApi.algorithmName(argument);
        if ("ECDSA".equals(name)) {
            JsValue curve = CryptoApi.requiredMember(argument, "namedCurve");
            if ("P-256".equals(Ops.toString(curve))) {
                return false;
            }
        } else if ("RSASSA-PKCS1-V1_5".equals(name)) {
            JsValue hash = CryptoApi.requiredMember(argument, "hash");
            long bits = CryptoApi.optionalUnsignedLong(argument, "modulusLength", -1);
            JsValue exponent = CryptoApi.requiredMember(argument, "publicExponent");
            if (bits < 0 || !(exponent instanceof TypedArrayObject) || ((TypedArrayObject) exponent).getType() != ElementType.UINT8) {
                throw JsException.typeError("RSA certificate requires a modulus length and a Uint8Array exponent");
            }
            if (bits == 2048 && "SHA-256".equals(CryptoApi.algorithmName(hash))
                    && new BigInteger(1, CryptoApi.bytes(exponent)).equals(BigInteger.valueOf(65537L))) {
                return true;
            }
        }
        throw api.domError("NotSupportedError", "The certificate algorithm is not supported");
    }

    /** Applies Web IDL range checks and the WebRTC maximum lifetime. / Web IDL 범위 검사와 WebRTC 최대 수명을 적용한다. */
    private static long expiry(JsObject parameters) {
        JsValue value = parameters == null ? Js.UNDEFINED : parameters.get("expires");
        if (value == Js.UNDEFINED) {
            return DEFAULT_LIFETIME;
        }
        double number = Ops.toNumber(value);
        double whole = number < 0 ? Math.ceil(number) : Math.floor(number);
        if (Double.isNaN(whole) || whole < 0 || whole >= 18446744073709551616.0) {
            throw JsException.typeError("RTCCertificate expires is outside the unsigned range");
        }
        return (long) Math.min(whole, MAX_LIFETIME);
    }

    /** Validates all supplied certificate handles and selects the first supported identity. /
     * 전달받은 인증서 핸들을 모두 검증하고 지원하는 첫 식별자를 선택한다. */
    RtcCertificateIdentity configuration(JsValue value) {
        if (value == Js.UNDEFINED) {
            return null;
        }
        IteratorRecord iterator = IteratorRecord.from(api.realm(), value);
        RtcCertificateIdentity first = null;
        long now = System.currentTimeMillis();
        try {
            JsValue item;
            while ((item = iterator.stepValue()) != null) { // 만료되거나 다른 오리진의 인증서가 하나라도 있으면 구성 전체를 거부한다.
                Certificate certificate = Natives.self(item, Certificate.class);
                if (!origin.equals(certificate.origin) || now >= certificate.identity.getExpires()) {
                    throw api.domError("InvalidAccessError", "A certificate has expired or belongs to another origin");
                }
                if (first == null) {
                    first = certificate.identity;
                }
            }
        } catch (JsException invalid) {
            iterator.closeOnError();
            throw invalid;
        }
        return first;
    }

    /** Native script handle to an origin-bound signer. / 오리진별로 제한한 서명기의 네이티브 스크립트 핸들. */
    private static final class Certificate extends JsObject {
        /** Origin of the document that issued the certificate. / 인증서를 발급한 문서의 오리진. */
        private final Origin origin;
        /** Private native signing handle. / 비공개 네이티브 서명 핸들. */
        private final RtcCertificateIdentity identity;

        /** Associates a public wrapper with the private origin and signer. / 공개 래퍼를 비공개 오리진과 서명기에 연결한다. */
        Certificate(JsObject prototype, Origin origin, RtcCertificateIdentity identity) {
            super(prototype);
            this.origin = origin;
            this.identity = identity;
        }
    }

    /** Generates a certificate without executing script on the crypto worker. / 암호 작업자에서 스크립트를 실행하지 않고 인증서를 만든다. */
    private final class Generate implements Runnable, WebRequestSource.Call {
        /** Result returned to the caller. / 호출자에게 반환할 결과. */
        final Promises.Deferred result = Promises.create(api.realm());
        /** Expiration duration for this request. / 요청한 유효 기간. */
        private final long lifetime;
        /** Whether the job issues an RSA certificate. / 작업이 RSA 인증서를 발급하는지 여부. */
        private final boolean rsa;
        /** True after completion or navigation cancellation. / 완료 또는 탐색 취소 후 true. */
        private volatile boolean cancelled;
        /** Key awaiting delivery, guarded by this job. / 이 작업이 보호하는 전달 대기 키. */
        private RtcCertificateIdentity pending;

        /** Captures expiration for background work. / 백그라운드 작업의 유효 기간을 보관한다. */
        Generate(long lifetime, boolean rsa) {
            this.lifetime = lifetime;
            this.rsa = rsa;
        }

        /** Registers cancellation and starts the bounded crypto worker. / 취소를 등록하고 작업 수를 제한한 암호 작업자를 시작한다. */
        void start() {
            api.track(this);
            try {
                CryptoApi.runWorker(this);
            } catch (RejectedExecutionException busy) {
                cancel();
                result.reject(api.domError("OperationError", "Cryptographic work queue is full").getValue(api.realm()));
            }
        }

        /** Issues a certificate and transfers it to the document if still active. / 인증서를 발급하고 문서가 활성 상태이면 전달한다. */
        public void run() {
            if (cancelled) {
                return;
            }
            RtcCertificateIdentity identity = null;
            try {
                identity = RtcCertificateIdentity.generate(System.currentTimeMillis(), lifetime, rsa);
            } catch (IOException unavailable) {
                // 문서 스레드에서 발급 실패를 전달한다.
            }
            synchronized (this) {
                if (cancelled) {
                    if (identity != null) {
                        identity.discard();
                    }
                    return;
                }
                pending = identity;
            }
            api.post(new Runnable() {
                /** Resolves the promise in the originating document. / 발급한 문서에서 프라미스를 확정한다. */
                public void run() {
                    RtcCertificateIdentity identity;
                    synchronized (Generate.this) {
                        if (cancelled) {
                            return;
                        }
                        identity = pending;
                        pending = null;
                        cancelled = true;
                    }
                    api.untrack(Generate.this);
                    if (identity == null) {
                        result.reject(api.domError("OperationError", "Cannot generate a WebRTC certificate").getValue(api.realm()));
                    } else {
                        result.resolve(new Certificate(prototype, origin, identity));
                    }
                }
            });
        }

        /** Releases generated private keys that will no longer be delivered. / 전달하지 않게 된 개인 키를 해제한다. */
        public void cancel() {
            RtcCertificateIdentity discard;
            synchronized (this) {
                cancelled = true;
                discard = pending;
                pending = null;
            }
            api.untrack(this);
            if (discard != null) {
                discard.discard();
            }
        }
    }
}
