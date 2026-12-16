package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.duckdns.hjow.swingwebpanel.js.IteratorRecord;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsString;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.WellKnownSymbols;

/** Installs and implements Intl.ListFormat with bundled CLDR templates. / 번들 CLDR 템플릿을 사용하는 Intl.ListFormat을 설치하고 구현한다. */
final class ListFormatBuiltins {
    /** Intrinsic name of the built-in instance prototype. / 내장 인스턴스 프로토타입의 내재 이름. */
    private static final String PROTOTYPE = "%Intl.ListFormat.prototype%";

    /** Prevents construction of the installer. / 설치기 생성자의 인스턴스 생성을 막는다. */
    private ListFormatBuiltins() {
    }

    /** Installs the ListFormat constructor and branded instance methods. / ListFormat 생성자와 내부 슬롯 검사 메서드를 설치한다. */
    static void install(JsRealm realm, JsObject intl) {
        JsObject prototype = realm.newObject();
        realm.setIntrinsic(PROTOTYPE, prototype);
        NativeFunction constructor = new NativeFunction(realm, "ListFormat", 0, new NativeFunction.Call() {
            /** Requires construction with new. / new를 통한 생성을 요구한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                throw JsException.typeError("Intl.ListFormat must be called with new");
            }
        }, new NativeFunction.Construct() {
            /** Resolves the locale, format type and style in specification order. / 명세 순서대로 로케일, 형식 유형, 스타일을 해석한다. */
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                JsObject proto = Ops.getIntrinsicPrototypeFromConstructor(r, newTarget, PROTOTYPE);
                Set<String> requested = IntlInstaller.canonicalList(r, Js.arg(args, 0));
                JsObject options = IntlServiceLocales.options(Js.arg(args, 1));
                String matcher = IntlServiceLocales.option(options, "localeMatcher", "lookup|best fit", "best fit");
                String locale = IntlServiceLocales.resolve(requested, matcher);
                String type = IntlServiceLocales.option(options, "type", "conjunction|disjunction|unit", "conjunction");
                String style = IntlServiceLocales.option(options, "style", "long|short|narrow", "long");
                return new Formatter(proto, locale, type, style);
            }
        });
        constructor.defineData("prototype", prototype, false, false, false);
        realm.setIntrinsic("%Intl.ListFormat%", constructor);
        intl.defineBuiltin("ListFormat", constructor);
        prototype.defineBuiltin("constructor", constructor);
        prototype.defineData(WellKnownSymbols.TO_STRING_TAG, Js.str("Intl.ListFormat"), false, false, true);
        realm.method(constructor, "supportedLocalesOf", 1, new NativeFunction.Call() {
            /** Filters the requested locale IDs using the selected matcher. / 선택한 방법으로 요청 로케일 ID를 걸러낸다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                return IntlServiceLocales.supported(r, Js.arg(args, 0), Js.arg(args, 1));
            }
        });
        realm.method(prototype, "resolvedOptions", 0, new NativeFunction.Call() {
            /** Returns a new object with the formatter's resolved internal slots. / 서식기의 결정된 내부 슬롯을 새 객체로 반환한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Formatter format = require(self);
                JsObject result = r.newObject();
                result.defineData("locale", Js.str(format.locale), true, true, true);
                result.defineData("type", Js.str(format.type), true, true, true);
                result.defineData("style", Js.str(format.style), true, true, true);
                return result;
            }
        });
        installFormat(realm, prototype, "format", false);
        installFormat(realm, prototype, "formatToParts", true);
    }

    /** Installs either the string or parts variant of the formatting operation. / 문자열 또는 부분 배열을 반환하는 서식 메서드를 설치한다. */
    private static void installFormat(JsRealm realm, JsObject prototype, String name, final boolean parts) {
        realm.method(prototype, name, 1, new NativeFunction.Call() {
            /** Formats the strings produced by the supplied iterable. / 주어진 이터러블에서 받은 문자열을 서식화한다. */
            public JsValue call(JsRealm r, JsValue self, JsValue[] args) {
                Formatter format = require(self);
                return format.format(r, strings(r, Js.arg(args, 0)), parts);
            }
        });
    }

    /** Rejects receivers that lack initialized list format slots. / 초기화된 목록 서식 슬롯이 없는 수신자를 거부한다. */
    private static Formatter require(JsValue value) {
        if (!(value instanceof Formatter)) {
            throw JsException.typeError("Intl.ListFormat method called on an incompatible receiver");
        }
        return (Formatter) value;
    }

    /** Collects string values with synchronous iterator protocol and closes on invalid elements. / 동기 이터레이터에서 문자열을 모으고 잘못된 원소를 만나면 이터레이터를 닫는다. */
    private static List<String> strings(JsRealm realm, JsValue iterable) {
        List<String> strings = new ArrayList<String>();
        if (iterable.isUndefined()) {
            return strings;
        }
        IteratorRecord input = IteratorRecord.from(realm, iterable);
        try {
            JsValue item;
            while ((item = input.stepValue()) != null) { // 차례대로 받아 원시 문자열인지 확인한다.
                realm.getLimits().tick();
                if (!(item instanceof JsString)) {
                    throw JsException.typeError("Intl.ListFormat expects every list element to be a string");
                }
                strings.add(((JsString) item).getValue());
            }
        } catch (JsException e) {
            input.closeOnError();
            throw e;
        }
        return strings;
    }

    /** Finds a CLDR template using inherited values and LDML style aliases. / CLDR 상속값과 LDML 스타일 별칭으로 템플릿을 찾는다. */
    private static String pattern(String locale, String style, String part) {
        Map<String, String> patterns = CldrLocaleData.table("listPattern");
        Map<String, String> aliases = CldrLocaleData.table("listAlias");
        String original = LocaleIdentifier.lowerAscii(locale);
        // 각 스타일의 상위 로케일을 조회하고 별칭을 만나면 원래 로케일에서 그 스타일을 다시 찾는다.
        for (int depth = 0; depth < 8; depth++) {
            String search = original;
            String alias = null;
            while (search != null) { // 더 구체적인 로케일의 패턴을 우선한다.
                String path = search + ":" + style;
                String value = patterns.get(path + ":" + part);
                if (value != null) {
                    return value;
                }
                alias = aliases.get(path);
                if (alias != null) {
                    break;
                }
                search = CldrLocaleData.parent(search, false);
            }
            if (alias == null) {
                break;
            }
            style = alias;
        }
        return "{0}, {1}";
    }

    /** Combines already partitioned number-and-unit groups using the locale's unit list pattern. / 로케일 단위 목록 패턴으로 이미 분할한 수·단위 묶음을 합친다. */
    static void appendUnitGroups(JsRealm realm, String locale, String width, List<LocalizedDecimal.Parts> groups, LocalizedDecimal.Parts result) {
        Formatter formatter = new Formatter(realm.getIntrinsic(PROTOTYPE), locale, "unit", width);
        List<String> texts = new ArrayList<String>(groups.size());
        for (LocalizedDecimal.Parts group : groups) { // 서식기 템플릿 입력 순서를 보관한다.
            texts.add(group.asText());
        }
        JsObject list = (JsObject) formatter.format(realm, texts, true);
        int length = (int) Ops.lengthOf(list);
        int next = 0;
        for (int index = 0; index < length; index++) { // 목록의 리터럴 사이에 원래 단위 부분을 넣는다.
            JsObject part = (JsObject) list.get(Integer.toString(index));
            if ("element".equals(Ops.toString(part.get("type")))) {
                result.addAll(groups.get(next++), null);
            } else {
                result.add("literal", Ops.toString(part.get("value")), null);
            }
        }
    }

    /** A template split before, between and after its two placeholders. / 두 자리표시자 앞, 사이, 뒤로 나눈 템플릿. */
    private static final class Template {
        /** Literal appearing before the first item. / 첫 항목 앞의 리터럴. */
        private final String prefix;
        /** Literal appearing between items. / 항목 사이의 리터럴. */
        private final String separator;
        /** Literal appearing after the last item. / 마지막 항목 뒤의 리터럴. */
        private final String suffix;

        /** Extracts the literals from a generated CLDR pattern. / 생성한 CLDR 패턴에서 리터럴을 추출한다. */
        Template(String pattern) {
            int left = pattern.indexOf("{0}");
            int right = pattern.indexOf("{1}", left + 3);
            prefix = pattern.substring(0, left);
            separator = pattern.substring(left + 3, right);
            suffix = pattern.substring(right + 3);
        }
    }

    /** Branded list formatter with resolved locale and templates. / 결정한 로케일과 템플릿을 저장한 목록 서식기. */
    private static final class Formatter extends JsObject {
        /** Canonical resolved language tag. / 결정한 정준 언어 태그. */
        private final String locale;
        /** Requested list type. / 요청한 목록 유형. */
        private final String type;
        /** Requested display style. / 요청한 표시 스타일. */
        private final String style;
        /** Template for a list of two strings. / 문자열 두 개의 템플릿. */
        private final Template pair;
        /** Template beginning a longer list. / 긴 목록을 시작하는 템플릿. */
        private final Template start;
        /** Template between the start and final pair. / 시작과 마지막 두 원소 사이 템플릿. */
        private final Template middle;
        /** Template joining the last two strings. / 마지막 두 문자열을 연결하는 템플릿. */
        private final Template end;

        /** Loads each template for the resolved format once. / 결정한 서식의 각 템플릿을 한 번 불러온다. */
        Formatter(JsObject prototype, String locale, String type, String style) {
            super(prototype);
            this.locale = locale;
            this.type = type;
            this.style = style;
            String kind = "conjunction".equals(type) ? "standard" : "disjunction".equals(type) ? "or" : "unit";
            String key = "long".equals(style) ? kind : kind + "-" + style;
            pair = new Template(pattern(locale, key, "2"));
            start = new Template(pattern(locale, key, "start"));
            middle = new Template(pattern(locale, key, "middle"));
            end = new Template(pattern(locale, key, "end"));
        }

        /** Partitions the nested pattern in linear time while preserving element positions. / 중첩 패턴을 선형 시간에 분할하며 원소 위치를 보존한다. */
        JsValue format(JsRealm realm, List<String> items, boolean parts) {
            Result result = new Result(realm, parts);
            int last = items.size() - 1;
            List<String> suffixes = new ArrayList<String>();
            for (int i = 0; i < last; i++) { // 열린 템플릿의 접두어, 원소, 구분자를 먼저 쓰고 접미사는 보류한다.
                Template template = last == 1 ? pair : i == 0 ? start : i + 1 == last ? end : middle;
                result.add("literal", template.prefix);
                result.add("element", items.get(i));
                result.add("literal", template.separator);
                if (template.suffix.length() > 0) {
                    suffixes.add(template.suffix);
                }
            }
            if (last >= 0) {
                result.add("element", items.get(last));
            }
            for (int i = suffixes.size() - 1; i >= 0; i--) { // 가장 안쪽 템플릿의 접미사부터 닫는다.
                result.add("literal", suffixes.get(i));
            }
            return result.parts == null ? Js.str(result.text.toString()) : realm.newArray(result.parts);
        }
    }

    /** Accumulates either the final string or its typed formatting parts. / 최종 문자열 또는 유형이 있는 서식 부분을 모은다. */
    private static final class Result {
        /** Realm used to create each part object. / 부분 객체를 만드는 렐름. */
        private final JsRealm realm;
        /** String accumulator for format(). / format()의 문자열 수집기. */
        private final StringBuilder text;
        /** Part accumulator for formatToParts(). / formatToParts()의 부분 수집기. */
        private final List<JsValue> parts;

        /** Creates only the accumulator requested by the caller. / 호출자가 선택한 수집기만 만든다. */
        Result(JsRealm realm, boolean parts) {
            this.realm = realm;
            this.text = parts ? null : new StringBuilder();
            this.parts = parts ? new ArrayList<JsValue>() : null;
        }

        /** Appends a literal or element without changing the original input string. / 원래 입력 문자열을 변경하지 않고 리터럴 또는 원소를 붙인다. */
        void add(String type, String value) {
            if (parts == null) {
                text.append(value);
            } else if (value.length() > 0 || "element".equals(type)) {
                JsObject part = realm.newObject();
                part.defineData("type", Js.str(type), true, true, true);
                part.defineData("value", Js.str(value), true, true, true);
                parts.add(part);
            }
        }
    }
}
