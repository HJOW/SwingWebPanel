package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.util.Locale;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.WellKnownSymbols;

/** Installs Intl.DisplayNames backed by pinned CLDR label data. / 고정 CLDR 표시 자료를 사용하는 Intl.DisplayNames를 설치한다. */
final class DisplayNamesBuiltins {
    /** Intrinsic instance prototype. / 내재 인스턴스 프로토타입. */
    private static final String PROTOTYPE = "%Intl.DisplayNames.prototype%";

    /** Prevents construction of the static installer. / 정적 설치기의 인스턴스 생성을 막는다. */
    private DisplayNamesBuiltins() {
    }

    /** Adds the constructor, supported locales and branded instance methods. / 생성자, 지원 로케일 및 내부 슬롯을 쓰는 인스턴스 메서드를 추가한다. */
    static void install(JsRealm realm, JsObject intl) {
        JsObject proto = realm.newObject();
        realm.setIntrinsic(PROTOTYPE, proto);
        NativeFunction constructor = new NativeFunction(realm, "DisplayNames", 2, new NativeFunction.Call() {
            /** Rejects invocation without a new target. / new 대상 없이 호출하면 거부한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                throw JsException.typeError("Intl.DisplayNames requires new");
            }
        }, new NativeFunction.Construct() {
            /** Builds the locale and validated label-selection options. / 로케일과 검증한 표시 선택 옵션을 구성한다. */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject target) {
                JsObject proto = Ops.getIntrinsicPrototypeFromConstructor(r, target, PROTOTYPE);
                Set<String> requested = IntlInstaller.canonicalList(r, Js.arg(args, 0));
                JsValue input = Js.arg(args, 1);
                if (input.isUndefined()) {
                    throw JsException.typeError("Intl.DisplayNames requires options");
                }
                JsObject options = Ops.toObject(r, input);
                String matcher = IntlServiceLocales.option(options, "localeMatcher", "lookup|best fit", "best fit");
                String locale = IntlServiceLocales.resolve(requested, matcher);
                String style = IntlServiceLocales.option(options, "style", "long|short|narrow", "long");
                JsValue typeValue = options.get("type");
                if (typeValue.isUndefined()) {
                    throw JsException.typeError("Intl.DisplayNames requires a type");
                }
                String type = Ops.toString(typeValue);
                if (!type.matches("language|region|script|currency|calendar|dateTimeField")) {
                    throw JsException.rangeError("Invalid display name type: " + type);
                }
                String fallback = IntlServiceLocales.option(options, "fallback", "code|none", "code");
                String languageDisplay = IntlServiceLocales.option(options, "languageDisplay", "dialect|standard", "dialect");
                return new DisplayNames(proto, locale, type, style, fallback, languageDisplay);
            }
        });
        constructor.defineData("prototype", proto, false, false, false);
        proto.defineBuiltin("constructor", constructor);
        proto.defineData(WellKnownSymbols.TO_STRING_TAG, Js.str("Intl.DisplayNames"), false, false, true);
        intl.defineBuiltin("DisplayNames", constructor);
        realm.setIntrinsic("%Intl.DisplayNames%", constructor);
        realm.method(constructor, "supportedLocalesOf", 1, new NativeFunction.Call() {
            /** Filters requested canonical tags through locale availability. / 로케일 가용성에 따라 요청 정준 태그를 거른다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return IntlServiceLocales.supported(r, Js.arg(args, 0), Js.arg(args, 1));
            }
        });
        realm.method(proto, "of", 1, new NativeFunction.Call() {
            /** Canonicalizes the requested code and returns the localized label. / 요청 코드를 정준화하고 지역 표시 이름을 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return require(self).of(Ops.toString(Js.arg(args, 0)));
            }
        });
        realm.method(proto, "resolvedOptions", 0, new NativeFunction.Call() {
            /** Returns the initialized display name options. / 초기화된 표시 이름 옵션을 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return require(self).resolved(r);
            }
        });
    }

    /** Tests the required internal initialization slot. / 필요한 초기화 내부 슬롯을 확인한다. */
    private static DisplayNames require(JsValue self) {
        if (!(self instanceof DisplayNames)) {
            throw JsException.typeError("Intl.DisplayNames method requires an initialized instance");
        }
        return (DisplayNames) self;
    }

    /** Display-name selector with immutable locale and options. / 불변 로케일과 옵션을 보유한 표시 이름 선택기. */
    private static final class DisplayNames extends JsObject {
        /** Resolved data locale. / 결정한 자료 로케일. */
        private final String locale;
        /** The type of code accepted by of(). / of()에서 받는 코드 유형. */
        private final String type;
        /** Requested label width. / 요청한 표시 이름 너비. */
        private final String style;
        /** Behavior when the data lacks a label. / 자료에 표시 이름이 없을 때의 동작. */
        private final String fallback;
        /** Whether to prefer dialect or decomposed language names. / 방언 이름 또는 언어를 분해한 이름을 우선할지 여부. */
        private final String languageDisplay;

        /** Stores resolved locale and label-selection settings. / 결정한 로케일과 표시 이름 선택 설정을 보관한다. */
        DisplayNames(JsObject proto, String locale, String type, String style, String fallback, String languageDisplay) {
            super(proto);
            this.locale = locale;
            this.type = type;
            this.style = style;
            this.fallback = fallback;
            this.languageDisplay = languageDisplay;
        }

        /** Looks up the canonical code and applies the configured missing-label policy. / 정준 코드로 이름을 찾고 누락 정책을 적용한다. */
        JsValue of(String input) {
            String code = canonical(input);
            String lower = LocaleIdentifier.lowerAscii(code);
            String value;
            if ("language".equals(type)) {
                value = language(lower);
            } else if ("currency".equals(type)) {
                value = CldrLocaleData.inherited("numberCurrencyName", locale, ":" + lower + ":default");
            } else if ("script".equals(type) || "region".equals(type)) {
                value = label("region".equals(type) ? "territory" : "script", lower);
            } else if ("calendar".equals(type)) {
                String legacy = "gregory".equals(lower) ? "gregorian" : "ethioaa".equals(lower) ? "ethiopic-amete-alem" : lower;
                value = label("calendar", legacy);
            } else {
                String field = "weekOfYear".equals(code) ? "week" : "dayPeriod".equals(code) ? "dayperiod" : "timeZoneName".equals(code) ? "zone" : lower;
                String width = "long".equals(style) ? field : field + "-" + style;
                value = inherited("field", width);
                if (value == null) {
                    value = inherited("field", field);
                }
            }
            return value != null ? Js.str(value) : "code".equals(fallback) ? Js.str(code) : Js.UNDEFINED;
        }

        /** Computes canonical casing and verifies the syntax of the configured code type. / 구성 코드 유형의 문법을 확인하고 정준 대소문자를 계산한다. */
        private String canonical(String code) {
            if ("language".equals(type)) {
                String[] parts = LocaleIdentifier.lowerAscii(code).split("-", -1);
                if (LocaleIdentifier.isWellFormed(code) && LocaleIdentifier.languageEnd(parts, 0, parts.length) == parts.length) {
                    return IntlInstaller.canonical(code);
                }
            } else if ("region".equals(type) && code.matches("[A-Za-z]{2}|[0-9]{3}")
                    || "currency".equals(type) && code.matches("[A-Za-z]{3}")) {
                return code.toUpperCase(Locale.US);
            } else if ("script".equals(type) && code.matches("[A-Za-z]{4}")) {
                return code.substring(0, 1).toUpperCase(Locale.US) + LocaleIdentifier.lowerAscii(code.substring(1));
            } else if ("calendar".equals(type) && code.matches("[A-Za-z0-9]{3,8}(?:-[A-Za-z0-9]{3,8})*")) {
                String lower = LocaleIdentifier.lowerAscii(code);
                String alias = CldrLocaleData.table("extensionType").get("ca:" + lower);
                if (alias == null || alias.equals(lower)) {
                    return lower;
                }
            } else if ("dateTimeField".equals(type)
                    && code.matches("era|year|quarter|month|weekOfYear|weekday|day|dayPeriod|hour|minute|second|timeZoneName")) {
                return code;
            }
            throw JsException.rangeError("Invalid " + type + " code: " + code);
        }

        /** Composes the chosen dialect or standard name with remaining locale subtags. / 선택한 방언 또는 표준어 이름에 남은 로케일 부분 태그를 조합한다. */
        private String language(String lower) {
            String[] parts = lower.split("-");
            LocaleBase base = LocaleBase.parse(parts, 0, parts.length);
            String script = base.script;
            String region = base.region;
            String label = null;
            if ("dialect".equals(languageDisplay)) {
                label = label("language", lower);
                if (label != null) {
                    return label;
                }
                if (script.length() != 0 && region.length() != 0) {
                    label = label("language", base.language + "-" + script + "-" + region);
                    if (label != null) {
                        script = region = "";
                    }
                }
                if (label == null && script.length() != 0) {
                    label = label("language", base.language + "-" + script);
                    if (label != null) {
                        script = "";
                    }
                }
                if (label == null && region.length() != 0) {
                    label = label("language", base.language + "-" + region);
                    if (label != null) {
                        region = "";
                    }
                }
            }
            if (label == null) {
                label = label("language", base.language);
            }
            if (label == null) {
                return null;
            }
            String extra = extra("", "script", script);
            extra = extra(extra, "territory", region);
            for (String variant : base.variants) { // 변형 부분 태그의 표시를 localeSeparator 패턴으로 잇는다.
                extra = extra(extra, "variant", variant);
            }
            return extra.length() == 0 ? label : catenate("localepattern", "{0} ({1})", label, extra);
        }

        /** Adds a localized script, territory or variant to a language qualifier. / 문자 체계·지역·변형의 지역 이름을 언어 설명에 덧붙인다. */
        private String extra(String list, String kind, String key) {
            if (key.length() == 0) {
                return list;
            }
            String value = label(kind, key);
            if (value == null) {
                value = "territory".equals(kind) ? key.toUpperCase(Locale.US)
                        : "script".equals(kind) ? key.substring(0, 1).toUpperCase(Locale.US) + key.substring(1) : key;
            }
            return list.length() == 0 ? value : catenate("localeseparator", "{0}, {1}", list, value);
        }

        /** Applies a CLDR language display composition pattern. / CLDR 언어 표시 조합 패턴을 적용한다. */
        private String catenate(String key, String fallback, String first, String second) {
            String template = CldrLocaleData.inherited("displayPattern", locale, ":" + key);
            return (template == null ? fallback : template).replace("{0}", first).replace("{1}", second);
        }

        /** Tries narrower label widths before the standard name. / 기본 이름에 앞서 더 좁은 표시 너비를 시도한다. */
        private String label(String group, String key) {
            String narrow = "narrow".equals(style) ? inherited(group, key + ":narrow") : null;
            String shortName = narrow == null && !"long".equals(style) ? inherited(group, key + ":short") : null;
            return narrow != null ? narrow : shortName != null ? shortName : inherited(group, key);
        }

        /** Finds the name through CLDR locale inheritance. / CLDR 로케일 상속을 따라 표시 이름을 찾는다. */
        private String inherited(String group, String key) {
            return CldrLocaleData.inherited("displayName", locale, ":" + group + ":" + key);
        }

        /** Exposes the resolved option fields in specification order. / 명세 순서로 결정 옵션 필드를 공개한다. */
        JsObject resolved(JsRealm realm) {
            JsObject result = realm.newObject();
            result.createDataProperty("locale", Js.str(locale));
            result.createDataProperty("style", Js.str(style));
            result.createDataProperty("type", Js.str(type));
            result.createDataProperty("fallback", Js.str(fallback));
            if ("language".equals(type)) {
                result.createDataProperty("languageDisplay", Js.str(languageDisplay));
            }
            return result;
        }
    }
}
