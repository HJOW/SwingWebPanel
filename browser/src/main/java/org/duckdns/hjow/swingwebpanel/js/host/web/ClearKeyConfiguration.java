package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.js.IteratorHelper;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.media.audio.AudioDecoders;

/** Snapshot of an approved temporary Clear Key configuration.
 * 승인한 임시 Clear Key 구성의 스냅샷. */
final class ClearKeyConfiguration {
    /** Bound on configuration and capability sequences. / 구성과 재생 능력 시퀀스의 항목 한도. */
    private static final int MAX_ITEMS = 128;
    /** Application label. / 애플리케이션 이름표. */
    private final String label;
    /** Selected initialization data types. / 선택 초기화 데이터 유형. */
    private final List<String> initTypes;
    /** Approved audio capabilities. / 승인한 오디오 재생 능력. */
    private final List<Capability> audio;

    /** Approved single codec and encryption combination. / 승인한 코덱·암호 조합 하나. */
    private static final class Capability {
        /** Complete content type. / 완전한 콘텐츠 유형. */
        final String contentType;
        /** Selected encryption scheme, if the application constrained it. / 앱이 제한했다면 선택 암호 스킴. */
        final String scheme;

        /** Creates a supported capability record. / 지원 재생 능력 레코드를 만든다.
         * @param contentType full MIME type / 전체 MIME 유형
         * @param scheme encryption scheme or null / 암호 스킴 또는 null */
        Capability(String contentType, String scheme) {
            this.contentType = contentType;
            this.scheme = scheme;
        }
    }

    /** Captures the approved configuration. / 승인한 구성을 보관한다.
     * @param label application label / 앱 이름표
     * @param initTypes allowed initialization types / 허용 초기화 유형
     * @param audio approved audio capabilities / 승인 오디오 재생 능력 */
    private ClearKeyConfiguration(String label, List<String> initTypes, List<Capability> audio) {
        this.label = label;
        this.initTypes = initTypes;
        this.audio = audio;
    }

    /** Finds the first admissible requested configuration. / 요청 구성 중 처음 허용되는 것을 찾는다.
     * @param realm document realm / 문서 렐름
     * @param requested candidate iterable / 후보 반복 가능 객체
     * @return approved configuration or null / 승인 구성 또는 null */
    static ClearKeyConfiguration select(JsRealm realm, JsValue requested) {
        List<JsValue> candidates = sequence(realm, requested);
        if (candidates.isEmpty()) {
            throw JsException.typeError("At least one key system configuration is required");
        }
        for (JsValue value : candidates) { // 브라우저가 충족할 수 있는 첫 옵션을 선택한다.
            ClearKeyConfiguration accepted = selectCandidate(realm, dictionary(realm, value));
            if (accepted != null) {
                return accepted;
            }
        }
        return null;
    }

    /** Filters one candidate through the temporary Clear Key capabilities. / 임시 Clear Key가 지원하는지 후보 하나를 확인한다.
     * @param realm document realm / 문서 렐름
     * @param config application configuration / 앱 구성
     * @return approved configuration or null / 승인 구성 또는 null */
    private static ClearKeyConfiguration selectCandidate(JsRealm realm, JsObject config) {
        String distinct = text(config.get("distinctiveIdentifier"), "optional");
        String storage = text(config.get("persistentState"), "optional");
        if (!validRequirement(distinct) || !validRequirement(storage)) {
            throw JsException.typeError("Invalid media key system requirement");
        }
        if ("required".equals(distinct) || "required".equals(storage)) {
            return null;
        }
        for (JsValue type : optionalSequence(realm, config.get("sessionTypes"))) { // 이 구현은 영속 저장을 쓰지 않는 임시 세션만 승인한다.
            if (!"temporary".equals(Ops.toString(type))) {
                return null;
            }
        }
        List<JsValue> init = optionalSequence(realm, config.get("initDataTypes"));
        List<String> types = new ArrayList<String>();
        for (JsValue value : init) { // 지원 초기화 유형을 요청 순서대로 남긴다.
            String type = Ops.toString(value);
            if ("keyids".equals(type) || "cenc".equals(type)) {
                types.add(type);
            }
        }
        if ((!init.isEmpty() && types.isEmpty()) || !optionalSequence(realm, config.get("videoCapabilities")).isEmpty()) {
            return null;
        }
        List<JsValue> requestedAudio = optionalSequence(realm, config.get("audioCapabilities"));
        List<Capability> audio = new ArrayList<Capability>();
        for (JsValue value : requestedAudio) { // 현재 복호 가능한 ISO BMFF 오디오와 보호 스킴만 승인한다.
            JsObject requested = dictionary(realm, value);
            String type = text(requested.get("contentType"), "");
            String codec = AudioDecoders.codecsParameter(type);
            JsValue rawScheme = requested.get("encryptionScheme");
            String scheme = rawScheme.isNullOrUndefined() ? null : Ops.toString(rawScheme);
            if ("audio/mp4".equals(AudioDecoders.normalizeMime(type)) && (codec == null || "flac".equalsIgnoreCase(codec.trim()))
                    && text(requested.get("robustness"), "").length() == 0
                    && (scheme == null || "cenc".equals(scheme) || "cbcs".equals(scheme))) {
                audio.add(new Capability(type, scheme));
            }
        }
        if (!requestedAudio.isEmpty() && audio.isEmpty()) {
            return null;
        }
        return new ClearKeyConfiguration(text(config.get("label"), ""), types, audio);
    }

    /** Returns a fresh Web IDL dictionary of the approved configuration. / 승인 구성을 새 Web IDL 사전으로 반환한다.
     * @param realm caller realm / 호출자 렐름
     * @return independent configuration record / 독립 구성 레코드 */
    JsObject result(JsRealm realm) {
        JsObject out = realm.newObject();
        out.createDataProperty("label", Js.str(label));
        out.createDataProperty("distinctiveIdentifier", Js.str("not-allowed"));
        out.createDataProperty("persistentState", Js.str("not-allowed"));
        out.createDataProperty("sessionTypes", realm.newArray(Collections.<JsValue>singletonList(Js.str("temporary"))));
        List<JsValue> types = new ArrayList<JsValue>();
        for (String type : initTypes) { // 선택 초기화 유형을 새 배열에 담는다.
            types.add(Js.str(type));
        }
        out.createDataProperty("initDataTypes", realm.newArray(types));
        List<JsValue> supported = new ArrayList<JsValue>();
        for (Capability capability : audio) { // 승인한 오디오 재생 능력을 새 사전으로 복사한다.
            JsObject entry = realm.newObject();
            entry.createDataProperty("contentType", Js.str(capability.contentType));
            entry.createDataProperty("robustness", Js.str(""));
            entry.createDataProperty("encryptionScheme", capability.scheme == null ? Js.NULL : Js.str(capability.scheme));
            supported.add(entry);
        }
        out.createDataProperty("audioCapabilities", realm.newArray(supported));
        out.createDataProperty("videoCapabilities", realm.newArray(Collections.<JsValue>emptyList()));
        return out;
    }

    /** Reports whether initialization can use the requested data type. / 요청한 초기화 데이터 유형을 쓸 수 있는지 확인한다.
     * @param type requested initialization data type / 요청 초기화 데이터 유형
     * @return true for approved initialization / 승인 초기화이면 true */
    boolean permits(String type) {
        return ("keyids".equals(type) || "cenc".equals(type)) && (initTypes.isEmpty() || initTypes.contains(type));
    }

    /** Reads a string dictionary member with an undefined default. / 생략 시 기본값을 적용하는 문자열 멤버를 읽는다.
     * @param value member value / 멤버 값
     * @param otherwise default value / 기본값
     * @return converted value / 변환 값 */
    private static String text(JsValue value, String otherwise) {
        return value.isUndefined() ? otherwise : Ops.toString(value);
    }

    /** Checks a Web IDL requirement enum. / Web IDL 요구 수준 열거 값을 확인한다.
     * @param value requested requirement / 요청 수준
     * @return true for valid members / 올바른 값이면 true */
    private static boolean validRequirement(String value) {
        return "not-allowed".equals(value) || "optional".equals(value) || "required".equals(value);
    }

    /** Converts a configuration dictionary with ordinary Web IDL object rules. / 일반 Web IDL 객체 규칙으로 구성 사전을 변환한다.
     * @param realm document realm / 문서 렐름
     * @param value dictionary input / 사전 입력
     * @return dictionary or empty dictionary for null input / 사전 또는 null 입력이면 빈 사전 */
    private static JsObject dictionary(JsRealm realm, JsValue value) {
        if (value.isNullOrUndefined()) {
            return realm.newObject();
        }
        if (!(value instanceof JsObject)) {
            throw JsException.typeError("Expected a media key configuration dictionary");
        }
        return (JsObject) value;
    }

    /** Reads a bounded optional iterable. / 항목 수를 제한하여 선택 반복 가능 객체를 읽는다.
     * @param realm document realm / 문서 렐름
     * @param value optional sequence / 선택 시퀀스
     * @return copied sequence / 복사한 시퀀스 */
    private static List<JsValue> optionalSequence(JsRealm realm, JsValue value) {
        return value.isUndefined() ? Collections.<JsValue>emptyList() : sequence(realm, value);
    }

    /** Copies a sequence without relying on the caller's Array prototype. / 호출자의 Array 프로토타입에 기대지 않고 시퀀스를 복사한다.
     * @param realm document realm / 문서 렐름
     * @param value iterable object / 반복 가능 객체
     * @return copied sequence / 복사한 시퀀스 */
    private static List<JsValue> sequence(JsRealm realm, JsValue value) {
        if (!(value instanceof JsObject)) {
            throw JsException.typeError("Expected a media key configuration sequence");
        }
        JsObject iterator = IteratorHelper.getIterator(realm, value);
        List<JsValue> values = new ArrayList<JsValue>();
        JsObject result;
        while ((result = IteratorHelper.step(iterator)) != null) { // Web IDL 시퀀스의 순서대로 값을 모은다.
            if (values.size() >= MAX_ITEMS) {
                IteratorHelper.close(iterator);
                throw JsException.typeError("Media key configuration sequence exceeds the limit");
            }
            values.add(IteratorHelper.value(result));
        }
        return values;
    }
}
