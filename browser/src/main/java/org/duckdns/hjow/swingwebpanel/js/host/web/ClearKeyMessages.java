package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.js.JsArray;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsString;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.builtins.datajson.JsonBuiltins;
import org.duckdns.hjow.swingwebpanel.media.MediaException;
import org.duckdns.hjow.swingwebpanel.media.encryption.ProtectionHeaders;

/** Validates Clear Key initialization and UTF-8 license messages. / Clear Key 초기화와 UTF-8 라이선스 메시지를 검증한다. */
final class ClearKeyMessages {
    /** Maximum bytes accepted from a single script message. / 스크립트 메시지 하나의 최대 수신 바이트 수. */
    static final int MAX_BYTES = 65536;
    /** Bound on identifier bytes outside ISO BMFF. / ISO BMFF 이외 키 식별자의 최대 바이트 수. */
    private static final int MAX_ID_BYTES = 256;
    /** UTF-8 encoding for license messages. / 라이선스 메시지의 UTF-8 인코딩. */
    private static final Charset UTF8 = Charset.forName("UTF-8");

    /** Prevents creation of a utility instance. / 도우미 객체 생성을 막는다. */
    private ClearKeyMessages() {
    }

    /** Determines the ordered, unique key IDs requested by initialization data. / 초기화 데이터가 요청한 순서 있는 고유 키 ID를 계산한다.
     * @param realm script realm / 스크립트 렐름
     * @param type init data type / 초기화 데이터 유형
     * @param data immutable initialization bytes / 불변 초기화 바이트
     * @return canonical base64url key IDs / 정규 Base64url 키 ID
     * @throws MediaException on invalid or unsupported CENC data / CENC 데이터가 올바르지 않거나 미지원이면 */
    static Set<String> identifiers(JsRealm realm, String type, byte[] data) throws MediaException {
        Set<String> keys = new LinkedHashSet<String>();
        if ("cenc".equals(type)) {
            List<byte[]> identifiers = ProtectionHeaders.ids(data);
            for (byte[] identifier : identifiers) { // 공통 보호 상자의 키 식별자를 요청 형식으로 바꾼다.
                keys.add(CryptoApi.base64Url(identifier));
            }
        } else {
            JsObject init = object(parse(realm, data));
            JsArray kids = array(init.get("kids"));
            for (int i = 0; i < kids.getLength(); i++) { // keyids의 순서를 유지하며 중복 식별자는 접는다.
                String encoded = string(kids.get(Integer.toString(i)));
                bytes(encoded, MAX_ID_BYTES, false);
                keys.add(encoded);
            }
        }
        return keys;
    }

    /** Serializes a Clear Key license request. / Clear Key 라이선스 요청을 직렬화한다.
     * @param keys ordered canonical key IDs / 순서 있는 정규 키 ID
     * @return UTF-8 JSON bytes / UTF-8 JSON 바이트 */
    static byte[] request(Set<String> keys) {
        StringBuilder result = new StringBuilder("{\"kids\":[");
        for (String key : keys) { // 이미 검증한 Base64url 문자열을 JSON 문자열로 연결한다.
            if (result.length() > 9) {
                result.append(',');
            }
            result.append('"').append(key).append('"');
        }
        return result.append("],\"type\":\"temporary\"}").toString().getBytes(UTF8);
    }

    /** Parses an entire JWK Set before committing any keys. / 어떤 키도 확정하기 전에 전체 JWK Set을 해석한다.
     * @param realm parsing realm / 해석 렐름
     * @param data license response bytes / 라이선스 응답 바이트
     * @return key bytes by canonical ID / 정규 식별자별 키 바이트 */
    static Map<String, byte[]> license(JsRealm realm, byte[] data) {
        JsObject license = object(parse(realm, data));
        JsValue type = license.get("type");
        if (!type.isUndefined() && !"temporary".equals(string(type))) {
            throw JsException.typeError("Clear Key license type must be temporary");
        }
        JsArray entries = array(license.get("keys"));
        Map<String, byte[]> keys = new LinkedHashMap<String, byte[]>();
        for (int i = 0; i < entries.getLength(); i++) { // 모든 키가 올바른 대칭 JWK인지 확인한 뒤 결과를 만든다.
            JsObject entry = object(entries.get(Integer.toString(i)));
            if (!"oct".equals(string(entry.get("kty")))) {
                throw JsException.typeError("Clear Key requires an octet JWK");
            }
            String id = string(entry.get("kid"));
            bytes(id, MAX_ID_BYTES, false);
            byte[] key = bytes(string(entry.get("k")), 16, true);
            if (keys.put(id, key) != null) {
                throw JsException.typeError("Duplicate key ID in Clear Key license");
            }
        }
        return keys;
    }

    /** Parses UTF-8 without consulting the page's replaceable JSON object. / 페이지가 바꿀 수 있는 JSON 객체를 쓰지 않고 UTF-8을 해석한다.
     * @param realm intrinsic parsing realm / 내장 해석 렐름
     * @param data encoded JSON / 인코딩 JSON
     * @return parsed value / 해석한 값 */
    private static JsValue parse(JsRealm realm, byte[] data) {
        if (data.length == 0 || data.length > MAX_BYTES) {
            throw JsException.typeError("Clear Key message byte count is out of range");
        }
        try {
            String json = UTF8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(data)).toString();
            return JsonBuiltins.parse(realm, json);
        } catch (CharacterCodingException e) {
            throw JsException.typeError("Clear Key requires UTF-8");
        } catch (JsException e) {
            throw JsException.typeError("Clear Key message is not valid JSON");
        }
    }

    /** Requires a JSON dictionary. / JSON 사전을 요구한다.
     * @param value parsed member / 해석한 멤버
     * @return object dictionary / 객체 사전 */
    private static JsObject object(JsValue value) {
        if (!(value instanceof JsObject) || value instanceof JsArray) {
            throw JsException.typeError("Expected a Clear Key dictionary");
        }
        return (JsObject) value;
    }

    /** Requires a non-empty JSON array within the supported key count. / 지원 키 수 범위의 비어 있지 않은 JSON 배열을 요구한다.
     * @param value parsed member / 해석한 멤버
     * @return array of keys / 키 배열 */
    private static JsArray array(JsValue value) {
        if (!(value instanceof JsArray) || ((JsArray) value).getLength() < 1 || ((JsArray) value).getLength() > ProtectionHeaders.MAX_KEYS) {
            throw JsException.typeError("Clear Key message requires a nonempty key array within the implemented limit");
        }
        return (JsArray) value;
    }

    /** Requires an actual JSON string. / 실제 JSON 문자열을 요구한다.
     * @param value parsed member / 해석한 멤버
     * @return string member / 문자열 멤버 */
    private static String string(JsValue value) {
        if (!(value instanceof JsString)) {
            throw JsException.typeError("Expected a Clear Key string");
        }
        return ((JsString) value).getValue();
    }

    /** Decodes canonical unpadded Base64url key material. / 패딩 없는 정규 Base64url 키 데이터를 복호한다.
     * @param text encoded bytes / 인코딩 바이트
     * @param length length limit / 길이 한도
     * @param exact whether byte count must equal length / 바이트 수가 지정 길이와 일치해야 하는지 여부
     * @return decoded bytes / 복호 바이트 */
    private static byte[] bytes(String text, int length, boolean exact) {
        if (text.length() > (length * 8 + 5) / 6) {
            throw JsException.typeError("Clear Key value exceeds its length limit");
        }
        byte[] decoded = CryptoApi.decodeBase64Url(text);
        if (decoded == null || decoded.length == 0 || decoded.length > length || (exact && decoded.length != length)) {
            throw JsException.typeError("Invalid Clear Key Base64url value or key length");
        }
        return decoded;
    }
}
