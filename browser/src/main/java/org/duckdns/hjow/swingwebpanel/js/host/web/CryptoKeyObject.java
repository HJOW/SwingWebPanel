package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;

/** CryptoKey object whose internal permissions and material are independent of script attributes. / 내부 권한과 키 자료가 스크립트 속성과 분리된 CryptoKey 객체. */
final class CryptoKeyObject extends JsObject {
    /** Normalized algorithm name. / 정규화한 알고리즘 이름. */
    final String name;
    /** Hash used by the algorithm when fixed by the key. / 알고리즘이 키에서 해시를 지정할 때 사용하는 이름. */
    final String hash;
    /** Private key data owned by this handle. / 이 핸들이 소유하는 비공개 키 자료. */
    final byte[] secret;
    /** Whether to allow importing the material elsewhere by exporting it here. / 여기서 자료를 내보내 다른 곳에서 사용할 수 있는지 여부. */
    final boolean extractable;
    /** Immutable internal usage permissions. / 변경할 수 없는 내부 키 용도 권한. */
    final List<String> usages;
    /** Cached JS view of the algorithm. / 보관하는 알고리즘의 JS 조회 객체. */
    final JsObject algorithmView;
    /** Cached JS view of the permissible usages. / 보관하는 허용 용도의 JS 조회 배열. */
    final JsObject usageView;

    /** Creates a secret key and takes ownership of the material array. / 비밀 키를 만들고 자료 배열의 소유권을 넘겨받는다. */
    CryptoKeyObject(JsRealm realm, JsObject prototype, String name, String hash, long length, boolean extractable,
            List<String> usages, byte[] secret) {
        super(prototype);
        this.name = name;
        this.hash = hash;
        this.secret = secret;
        this.extractable = extractable;
        this.usages = Collections.unmodifiableList(new ArrayList<String>(usages));
        algorithmView = realm.newObject();
        algorithmView.createDataProperty("name", Js.str(name));
        algorithmView.createDataProperty("length", Js.num(length));
        JsObject digest = realm.newObject();
        digest.createDataProperty("name", Js.str(hash));
        algorithmView.createDataProperty("hash", digest);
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
        return "secret";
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
