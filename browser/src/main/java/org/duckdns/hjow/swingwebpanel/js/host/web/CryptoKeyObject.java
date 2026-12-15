package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.security.Key;
import java.security.PrivateKey;
import java.security.interfaces.RSAKey;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrays;
import org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredCloneException;

/** CryptoKey object whose internal permissions and material are independent of script attributes. / 내부 권한과 키 자료가 스크립트 속성과 분리된 CryptoKey 객체. */
public final class CryptoKeyObject extends JsObject {
    /** Realm intrinsic key for the native prototype of this interface. / 이 인터페이스의 렐름 내장 프로토타입 이름. */
    static final String PROTOTYPE = "%CryptoKey.prototype%";

    /** Normalized algorithm name. / 정규화한 알고리즘 이름. */
    final String name;
    /** Hash used by the algorithm when fixed by the key. / 알고리즘이 키에서 해시를 지정할 때 사용하는 이름. */
    final String hash;
    /** Effective key length in bits, or -1 if the algorithm exposes no length. / 비트 단위 유효 키 길이. 길이를 공개하지 않는 알고리즘이면 -1. */
    final long length;
    /** Symmetric key data owned by this handle, or null for asymmetric keys. / 이 핸들이 소유하는 대칭 키 자료. 비대칭 키면 null. */
    final byte[] secret;
    /** Provider key for asymmetric operations, or null for a secret key. / 비대칭 연산에 사용되는 공급자 키. 대칭 키면 null. */
    final Key asymmetric;
    /** Encoded RSA public exponent when relevant. / RSA 키의 인코딩된 공개 지수. */
    private final byte[] publicExponent;
    /** Named curve for an EC key, or null for other families. / EC 키의 이름 있는 곡선. 다른 계열이면 null. */
    private final String namedCurve;
    /** Whether to allow importing the material elsewhere by exporting it here. / 여기서 자료를 내보내 다른 곳에서 사용할 수 있는지 여부. */
    final boolean extractable;
    /** Immutable internal usage permissions. / 변경할 수 없는 내부 키 용도 권한. */
    final List<String> usages;
    /** Cached JS view of the algorithm. / 보관하는 알고리즘의 JS 조회 객체. */
    final JsObject algorithmView;
    /** Cached JS view of the permissible usages. / 보관하는 허용 용도의 JS 조회 배열. */
    final JsObject usageView;

    /** Internal clone record that carries an immutable key handle and retains no realm objects. / 불변 키 핸들을 지니며 렐름 객체를 보관하지 않는 내부 복제 기록. */
    public static final class Snapshot {
        /** Algorithm name. / 알고리즘 이름. */
        private final String name;
        /** Optional hash name. / 선택적 해시 이름. */
        private final String hash;
        /** Exposed bit length, or -1 if unavailable. / 공개하는 비트 길이. 없으면 -1. */
        private final long length;
        /** Whether extraction is allowed. / 내보내기를 허용하는지 여부. */
        private final boolean extractable;
        /** Immutable internal key usages. / 불변 내부 키 용도. */
        private final List<String> usages;
        /** Shared internal material, accessible only to crypto operations. / 암호 연산만 사용하는 공용 내부 키 자료. */
        private final byte[] secret;
        /** Provider key held opaquely by the clone. / 복제 자료가 불투명하게 보관하는 공급자 키. */
        private final Key asymmetric;
        /** Encoded public exponent for an RSA key. / RSA 키의 인코딩된 공개 지수. */
        private final byte[] publicExponent;
        /** Named curve of an EC key. / EC 키의 이름 있는 곡선. */
        private final String namedCurve;

        /** Captures only the key's internal slots. / 키의 내부 슬롯만 수집한다. */
        private Snapshot(CryptoKeyObject key) {
            name = key.name;
            hash = key.hash;
            length = key.length;
            extractable = key.extractable;
            usages = key.usages;
            secret = key.secret;
            asymmetric = key.asymmetric;
            publicExponent = key.publicExponent;
            namedCurve = key.namedCurve;
        }

        /** Counts key material for the structured clone size limit. / 구조화 복제 크기 제한에 포함할 키 자료 길이를 반환한다. */
        public int byteLength() {
            return secret != null ? secret.length : (int) ((length + 7) / 8) * (asymmetric instanceof PrivateKey ? 5 : 1);
        }

        /** Creates a branded object in a receiving secure realm. / 수신하는 보안 렐름에서 브랜드가 붙은 객체를 만든다. */
        public CryptoKeyObject restore(JsRealm realm) {
            JsObject prototype = realm.getIntrinsic(PROTOTYPE);
            if (prototype == null) {
                throw new StructuredCloneException("CryptoKey is unavailable in the receiving context.");
            }
            return new CryptoKeyObject(realm, prototype, name, hash, length, extractable, usages, secret, asymmetric, publicExponent, namedCurve);
        }
    }

    /** Creates a secret key and takes ownership of the material array. / 비밀 키를 만들고 자료 배열의 소유권을 넘겨받는다. */
    CryptoKeyObject(JsRealm realm, JsObject prototype, String name, String hash, long length, boolean extractable,
            List<String> usages, byte[] secret) {
        this(realm, prototype, name, hash, length, extractable, usages, secret, null, null, null);
    }

    /** Creates a public or private RSA or EC key wrapper. / RSA 또는 EC의 공개 키나 개인 키 래퍼를 만든다. */
    CryptoKeyObject(JsRealm realm, JsObject prototype, String name, String hash, boolean extractable, List<String> usages, Key key) {
        this(realm, prototype, name, hash, key instanceof RSAKey ? ((RSAKey) key).getModulus().bitLength()
                : ((CryptoEc.EcKey) key).curve.arithmetic.fieldBytes() * 8, extractable, usages, null,
                key, key instanceof RSAKey ? CryptoRsa.unsigned(CryptoRsa.publicExponent(key)) : null,
                key instanceof CryptoEc.EcKey ? ((CryptoEc.EcKey) key).curve.webName : null);
    }

    /** Creates a key view over either symmetric or asymmetric internal material. / 대칭 또는 비대칭 내부 자료의 키 조회 객체를 만든다. */
    private CryptoKeyObject(JsRealm realm, JsObject prototype, String name, String hash, long length, boolean extractable,
            List<String> usages, byte[] secret, Key asymmetric, byte[] publicExponent, String namedCurve) {
        super(prototype);
        this.name = name;
        this.hash = hash;
        this.length = length;
        this.secret = secret;
        this.asymmetric = asymmetric;
        this.publicExponent = publicExponent;
        this.namedCurve = namedCurve;
        this.extractable = extractable;
        this.usages = Collections.unmodifiableList(new ArrayList<String>(usages));
        algorithmView = realm.newObject();
        algorithmView.createDataProperty("name", Js.str(CryptoRsa.PKCS1.equals(name) ? "RSASSA-PKCS1-v1_5" : name));
        // RSA는 모듈러스와 지수, EC는 곡선 이름, 대칭 암호는 키 길이를 노출한다.
        if (publicExponent != null) {
            algorithmView.createDataProperty("modulusLength", Js.num(length));
            algorithmView.createDataProperty("publicExponent", TypedArrays.newUint8Array(realm, publicExponent.clone()));
        } else if (namedCurve != null) {
            algorithmView.createDataProperty("namedCurve", Js.str(namedCurve));
        } else if (length >= 0) {
            algorithmView.createDataProperty("length", Js.num(length));
        }
        if (hash != null) {
            JsObject digest = realm.newObject();
            digest.createDataProperty("name", Js.str(hash));
            algorithmView.createDataProperty("hash", digest);
        }
        usageView = usageArray(realm);
    }

    /** Rejects an object that lacks the CryptoKey internal slots. / CryptoKey 내부 슬롯이 없는 객체를 거부한다. */
    static CryptoKeyObject require(JsValue value) {
        if (!(value instanceof CryptoKeyObject)) {
            throw JsException.typeError("Expected a CryptoKey");
        }
        return (CryptoKeyObject) value;
    }

    /** Returns the internal type of the key. / 키의 내부 타입을 반환한다. */
    String keyType() {
        return asymmetric == null ? "secret" : asymmetric instanceof PrivateKey ? "private" : "public";
    }

    /** Returns the opaque structured-clone record for this key. / 키의 불투명 구조화 복제 기록을 반환한다. */
    public Snapshot snapshot() {
        return new Snapshot(this);
    }

    /** Copies the internal usages to a new array. / 내부 권한을 새 배열로 복사한다. */
    JsObject usageArray(JsRealm realm) {
        JsValue[] values = new JsValue[usages.size()];
        // 스크립트에 노출한 배열을 읽지 않고 내부 권한에서 새 배열을 만든다.
        for (int i = 0; i < values.length; i++) {
            values[i] = Js.str(usages.get(i));
        }
        return realm.newArray(values);
    }
}
