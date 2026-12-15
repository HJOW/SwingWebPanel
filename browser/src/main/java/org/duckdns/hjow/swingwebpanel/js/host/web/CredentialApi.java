package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.credential.CredentialRecord;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.html.FormEntry;
import org.duckdns.hjow.swingwebpanel.dom.html.FormEntryList;
import org.duckdns.hjow.swingwebpanel.dom.html.HtmlFormElement;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.dom.DomBridge;
import org.duckdns.hjow.swingwebpanel.js.host.PageScripts;
import org.duckdns.hjow.swingwebpanel.net.Origin;

/** Secure Window credential objects and their document container. / 보안 Window의 자격 증명 객체와 문서의 자격 증명 컨테이너. */
final class CredentialApi {
    /** Owning Window services. / 소유 Window 서비스. */
    private final WebApis api;
    /** Origin binding of objects created in this Window. / 이 Window가 만든 객체의 오리진 범위. */
    private final Origin origin;
    /** Document-side credential lookup, mediation and persistence. / 문서의 자격 증명 조회·중재·저장. */
    private final CredentialOperations operations;
    /** Password credential subtype prototype. / 암호 자격 증명 하위 타입의 프로토타입. */
    private JsObject passwordPrototype;
    /** Federated credential subtype prototype. / 연합 자격 증명 하위 타입의 프로토타입. */
    private JsObject federatedPrototype;

    /** Binds a credential container to one secure document. / 보안 문서 하나에 자격 증명 컨테이너를 연결한다. */
    CredentialApi(PageScripts page, WebApis api) {
        this.api = api;
        origin = Origin.of(page.getDocument().getOriginUrl());
        operations = new CredentialOperations(page, api, origin, this);
    }

    /** Installs the native types and the Window's navigator property. / 네이티브 타입과 Window의 navigator 속성을 설치한다. */
    void install(JsObject navigator) {
        JsRealm realm = api.realm();
        JsObject global = realm.getGlobalObject();
        JsObject base = Natives.defineClass(realm, global, "Credential", 0, null, illegalConstructor()).prototype;
        Natives.getter(realm, base, "id", this, "id");
        Natives.getter(realm, base, "type", this, "type");
        passwordPrototype = subtype(realm, global, base, true);
        federatedPrototype = subtype(realm, global, base, false);
        Natives.getter(realm, passwordPrototype, "password", this, "password");
        Natives.getter(realm, federatedPrototype, "provider", this, "provider");
        Natives.getter(realm, federatedPrototype, "protocol", this, "protocol");
        JsObject container = Natives.defineClass(realm, global, "CredentialsContainer", 0, null, illegalConstructor()).prototype;
        Natives.method(realm, container, "create", 0, this, "create");
        Natives.method(realm, container, "get", 0, this, "get");
        Natives.method(realm, container, "store", 1, this, "store");
        Natives.method(realm, container, "preventSilentAccess", 0, this, "preventSilentAccess");
        navigator.defineData("credentials", new Container(container, this), false, true, true);
    }

    /** Requests a credential from the receiver's document. / 수신 객체의 문서에서 자격 증명을 요청한다. */
    JsValue get(JsValue self, JsValue[] args) {
        try {
            return Natives.self(self, Container.class).owner.operations.get(Js.arg(args, 0), api);
        } catch (JsException invalid) {
            return Promises.rejected(api.realm(), invalid.getValue(api.realm()));
        }
    }

    /** Requests consent to save a native credential. / 네이티브 자격 증명 저장에 대한 동의를 요청한다. */
    JsValue store(JsValue self, JsValue[] args) {
        try {
            return Natives.self(self, Container.class).owner.operations.store(Natives.self(Js.arg(args, 0), Value.class), api);
        } catch (JsException invalid) {
            return Promises.rejected(api.realm(), invalid.getValue(api.realm()));
        }
    }

    /** Disallows silent access for the receiver's document origin. / 수신 객체의 문서 오리진에서 묵시적 접근을 금지한다. */
    JsValue preventSilentAccess(JsValue self, JsValue[] args) {
        try {
            return Natives.self(self, Container.class).owner.operations.prevent(api);
        } catch (JsException invalid) {
            return Promises.rejected(api.realm(), invalid.getValue(api.realm()));
        }
    }

    /** Wraps an approved host record in the recipient navigator's realm. / 승인한 호스트 레코드를 수신 navigator의 렐름에서 감싼다. */
    Value wrap(CredentialRecord record) {
        return new Value(record.getPassword() == null ? federatedPrototype : passwordPrototype, origin, record);
    }

    /** Defines one credential subtype and its user-facing metadata. / 자격 증명 하위 타입과 사용자용 메타데이터를 정의한다. */
    private JsObject subtype(JsRealm realm, JsObject global, JsObject parent, final boolean password) {
        String name = password ? "PasswordCredential" : "FederatedCredential";
        JsObject prototype = Natives.defineClass(realm, global, name, 1, parent, new NativeFunction.Construct() {
            /** Builds a native credential using the selected constructor overload. / 선택한 생성자 오버로드를 사용해 네이티브 자격 증명을 만든다. */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                Natives.requireArgs(args, 1, "constructor", password ? "PasswordCredential" : "FederatedCredential");
                Value value = value(args[0], password);
                value.setPrototypeOf(Ops.getPrototypeFromConstructor(r, newTarget, value.getPrototypeOf()));
                return value;
            }
        }).prototype;
        Natives.getter(realm, prototype, "name", this, "name");
        Natives.getter(realm, prototype, "iconURL", this, "iconUrl");
        return prototype;
    }

    /** Makes a constructor body for a platform type that cannot be instantiated in script. / 스크립트에서 만들 수 없는 플랫폼 타입의 생성자 본문을 만든다. */
    private static NativeFunction.Construct illegalConstructor() {
        return new NativeFunction.Construct() {
            /** Reports the unsupported construction attempt. / 지원하지 않는 생성 시도를 알린다. */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                throw JsException.typeError("Illegal constructor");
            }
        };
    }

    /** Creates a branded credential from the requested type or resolves to null for an empty request. /
     * 요청한 타입의 자격 증명을 만들며, 빈 요청이면 null로 확정한다. */
    JsValue create(JsValue self, JsValue[] args) {
        try {
            CredentialApi owner = Natives.self(self, Container.class).owner;
            if (!owner.api.active()) {
                throw api.domError("InvalidStateError", "The document is not fully active");
            }
            JsObject options = dictionary(Js.arg(args, 0), true);
            JsValue password = options.get("password");
            JsValue federated = options.get("federated");
            boolean hasPassword = !password.isUndefined();
            boolean hasFederated = !federated.isUndefined();
            if (hasPassword && hasFederated) {
                throw api.domError("NotSupportedError", "Choose one credential type");
            }
            JsValue result = hasPassword ? owner.value(password, true) : hasFederated ? owner.value(federated, false) : Js.NULL;
            return Promises.resolved(api.realm(), result);
        } catch (JsException invalid) {
            return Promises.rejected(api.realm(), invalid.getValue(api.realm()));
        }
    }

    /** Creates the requested password or federated record with validation. / 검증을 거쳐 요청한 암호 또는 연합 레코드를 만든다. */
    private Value value(JsValue input, boolean password) {
        HtmlFormElement form = password ? (HtmlFormElement) DomBridge.targetOf(input, HtmlFormElement.class) : null;
        if (form != null) {
            return new Value(passwordPrototype, origin, fromForm(form));
        }
        JsObject data = dictionary(input, false);
        if (data.get("origin") != Js.UNDEFINED) { // 오리진 생략은 기존 페이지와 호환되며, 지정한 오리진은 호출 문서와 같아야 한다.
            String given = required(data, "origin");
            if (!origin.equals(parseOrigin(given))) {
                throw api.domError("SecurityError", "The credential origin must match the document origin");
            }
        }
        String id = required(data, "id");
        String name = string(data.get("name"));
        String iconUrl = string(data.get("iconURL"));
        if (password) {
            return new Value(passwordPrototype, origin, CredentialRecord.password(id, required(data, "password"), name, iconUrl));
        }
        String provider = provider(required(data, "provider"));
        JsValue protocol = data.get("protocol");
        return new Value(federatedPrototype, origin, CredentialRecord.federated(id, provider,
                protocol == Js.UNDEFINED ? null : Ops.toString(protocol), name, iconUrl));
    }

    /** Uses successful form entries and autocomplete tokens, preferring new-password. /
     * 제출 가능한 폼 항목과 autocomplete 토큰을 사용하고 new-password를 우선한다. */
    private CredentialRecord fromForm(HtmlFormElement form) {
        List<FormEntry> entries = FormEntryList.construct(form, null, "UTF-8");
        Map<String, String> values = new LinkedHashMap<String, String>();
        for (FormEntry entry : entries) { // FormData.get과 같은 순서에서 첫 문자열 값을 사용한다.
            if (!entry.isFile() && !values.containsKey(entry.getName())) {
                values.put(entry.getName(), entry.getValue());
            }
        }
        String id = "", password = "", newPassword = null, name = "", icon = "";
        for (Element control : form.getElements().toList()) { // 폼에 속한 활성 컨트롤의 자동 완성 토큰만 읽는다.
            String value = values.get(control.getAttribute("name"));
            String autocomplete = control.getAttribute("autocomplete");
            if (value == null || autocomplete == null) {
                continue;
            }
            for (String token : autocomplete.trim().split("[\\t\\n\\r\\f ]+")) { // 토큰마다 규격에서 지정한 계정 필드를 선택한다.
                if ("username".equalsIgnoreCase(token)) {
                    id = value;
                } else if ("current-password".equalsIgnoreCase(token)) {
                    password = value;
                } else if ("new-password".equalsIgnoreCase(token)) {
                    newPassword = value;
                } else if ("name".equalsIgnoreCase(token) || "nickname".equalsIgnoreCase(token)) {
                    name = value;
                } else if ("photo".equalsIgnoreCase(token)) {
                    icon = value;
                }
            }
        }
        String chosen = newPassword == null ? password : newPassword;
        if (id.length() == 0 || chosen.length() == 0) {
            throw JsException.typeError("The credential form requires username and password fields");
        }
        return CredentialRecord.password(id, chosen, name, icon);
    }

    /** Reads a dictionary or uses an empty one for omitted options. / 사전을 읽고 생략된 선택 옵션은 빈 사전으로 처리한다. */
    JsObject dictionary(JsValue value, boolean optional) {
        if (value instanceof JsObject) {
            return (JsObject) value;
        }
        if (optional && value.isNullOrUndefined()) {
            return api.realm().newObject();
        }
        throw JsException.typeError("A credential dictionary is required");
    }

    /** Reads a required nonempty Unicode scalar string member. / 비어 있지 않은 필수 유니코드 스칼라 문자열 필드를 읽는다. */
    private static String required(JsObject values, String key) {
        String value = string(values.get(key));
        if (value.length() == 0) {
            throw JsException.typeError("A nonempty " + key + " is required");
        }
        return value;
    }

    /** Reads an optional scalar-value string. / 선택 유니코드 스칼라 문자열을 읽는다. */
    private static String string(JsValue value) {
        return value.isUndefined() ? "" : Natives.usv(value);
    }

    /** Canonicalizes the origin of a federated identity provider. / 연합 인증 공급자 오리진을 정규화한다. */
    static String provider(String value) {
        Origin origin = parseOrigin(value);
        if (origin.isOpaque() || !("http".equals(origin.getScheme()) || "https".equals(origin.getScheme()))) {
            throw JsException.typeError("The federated provider requires an HTTP or HTTPS origin");
        }
        return origin.serialize();
    }

    /** Converts invalid origin text to a script argument error. / 잘못된 오리진 문자열을 스크립트 인수 오류로 바꾼다. */
    private static Origin parseOrigin(String value) {
        try {
            return Origin.of(value);
        } catch (IllegalArgumentException invalid) {
            throw JsException.typeError("The credential origin is invalid");
        }
    }

    /** Returns the branded credential's identifier. / 브랜드가 있는 자격 증명의 식별자를 반환한다. */
    JsValue id(JsValue self, JsValue[] args) { return Js.str(Natives.self(self, Value.class).record.getId()); }

    /** Returns the branded credential's type. / 브랜드가 있는 자격 증명의 타입을 반환한다. */
    JsValue type(JsValue self, JsValue[] args) { return Js.str(Natives.self(self, Value.class).record.getType()); }

    /** Returns the account name. / 계정 이름을 반환한다. */
    JsValue name(JsValue self, JsValue[] args) { return Js.str(Natives.self(self, Value.class).record.getName()); }

    /** Returns the account icon URL. / 계정 아이콘 URL을 반환한다. */
    JsValue iconUrl(JsValue self, JsValue[] args) { return Js.str(Natives.self(self, Value.class).record.getIconUrl()); }

    /** Returns a password credential's password. / 암호 자격 증명의 암호를 반환한다. */
    JsValue password(JsValue self, JsValue[] args) {
        return Js.str(typed(self, "password").getPassword());
    }

    /** Returns a federated credential's provider origin. / 연합 자격 증명의 공급자 오리진을 반환한다. */
    JsValue provider(JsValue self, JsValue[] args) {
        return Js.str(typed(self, "federated").getProvider());
    }

    /** Returns the optional protocol of a federated credential. / 연합 자격 증명의 선택 프로토콜을 반환한다. */
    JsValue protocol(JsValue self, JsValue[] args) {
        String value = typed(self, "federated").getProtocol();
        return value == null ? Js.NULL : Js.str(value);
    }

    /** Checks the type-specific internal slots of a credential receiver. / 자격 증명 수신 객체의 타입별 내부 슬롯을 확인한다. */
    private static CredentialRecord typed(JsValue self, String type) {
        CredentialRecord record = Natives.self(self, Value.class).record;
        if (!record.getType().equals(type)) {
            throw JsException.typeError("Illegal invocation");
        }
        return record;
    }

    /** Native script value with inaccessible immutable account data. / 스크립트에서 변경할 수 없는 불변 계정 정보를 가진 네이티브 값. */
    static final class Value extends JsObject {
        /** Credential's fixed origin. / 자격 증명의 고정 오리진. */
        final Origin origin;
        /** Account information used by the getters. / 게터가 사용하는 계정 정보. */
        final CredentialRecord record;

        /** Stores the credential data independently of script properties. / 스크립트 속성과 별도로 자격 증명 정보를 보관한다. */
        Value(JsObject prototype, Origin origin, CredentialRecord record) {
            super(prototype);
            this.origin = origin;
            this.record = record;
        }
    }

    /** The same native credential container is returned for each navigator access. / navigator에서 조회할 때마다 같은 자격 증명 컨테이너를 반환한다. */
    private static final class Container extends JsObject {
        /** Owning document credential operations. / 소유 문서의 자격 증명 작업. */
        final CredentialApi owner;

        /** Associates the container with a single document. / 컨테이너를 문서 하나에 연결한다. */
        Container(JsObject prototype, CredentialApi owner) {
            super(prototype);
            this.owner = owner;
        }
    }
}
