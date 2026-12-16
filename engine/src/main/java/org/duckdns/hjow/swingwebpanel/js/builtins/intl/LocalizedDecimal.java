package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;

/** Renders decimal digits and grouping using the selected locale and numbering system. / 선택 로케일과 숫자 체계로 십진 숫자와 구분자를 표시한다. */
final class LocalizedDecimal {
    /** Resolved Unicode numbering system identifier. / 결정된 유니코드 숫자 체계 식별자. */
    final String numbering;
    /** Resolved locale including a retained numbering system extension. / 유지한 숫자 체계 확장을 포함한 결정 로케일. */
    final String locale;
    /** Locale used for inherited data lookup. / 자료 상속 조회에 사용하는 로케일. */
    private final String dataLocale;
    /** Digit for every ASCII value from zero through nine. / ASCII 0~9에 대응하는 숫자. */
    private final int[] digits = new int[10];
    /** Localized decimal separator. / 지역화한 소수 구분자. */
    private final String decimal;
    /** Localized grouping separator. / 지역화한 자릿수 구분자. */
    private final String group;
    /** Size of the least-significant group or zero if grouping is disabled by the locale. / 최하위 자릿수 그룹의 크기. 지역 그룹화가 꺼져 있으면 0. */
    private final int primary;
    /** Size of the repeated groups after the first group. / 처음 그룹 다음에 반복하는 그룹의 크기. */
    private final int secondary;
    /** Minimum number of digits required to the left of the first group separator. / 첫 자릿수 구분자 왼쪽에 필요한 최소 자릿수. */
    private final int minimumGrouping;

    /** Resolves a decimal numbering system, applicable separators and grouping sizes. / 적용할 십진 숫자 체계, 구분자, 그룹 크기를 결정한다. */
    LocalizedDecimal(IntlServiceLocales.Match match, JsValue explicit) {
        dataLocale = match.locale;
        String request = match.requested == null ? null : LocaleIdentifier.unicodeKeywords(match.requested).values.get("nu");
        String selected = supported(request) ? request : CldrLocaleData.inherited("numbering", match.locale, "");
        if (!explicit.isUndefined()) {
            String option = Ops.toString(explicit);
            if (!option.matches("[A-Za-z0-9]{3,8}(?:-[A-Za-z0-9]{3,8})*")) {
                throw JsException.rangeError("Invalid numberingSystem option: " + option);
            }
            option = LocaleIdentifier.unicodeKeywords(IntlInstaller.canonical("und-u-nu-" + option)).values.get("nu");
            if (supported(option)) {
                selected = option;
            }
        }
        numbering = supported(selected) ? selected : "latn";
        locale = numbering.equals(request) ? match.locale + "-u-nu-" + numbering : match.locale;
        String glyphs = CldrLocaleData.table("digits").get(numbering);
        int offset = 0;
        for (int i = 0; i < digits.length; i++) { // 보충 평면의 숫자도 코드 포인트 단위로 저장한다.
            digits[i] = glyphs.codePointAt(offset);
            offset += Character.charCount(digits[i]);
        }
        decimal = symbol(match.locale, numbering, "decimal", ".");
        group = symbol(match.locale, numbering, "group", ",");
        String pattern = pattern("decimal");
        String integerPattern = pattern == null ? "#,##0" : pattern.split("\\.", 2)[0];
        int comma = integerPattern.lastIndexOf(',');
        int previous = comma <= 0 ? -1 : integerPattern.lastIndexOf(',', comma - 1);
        primary = comma < 0 ? 0 : integerPattern.length() - comma - 1;
        secondary = previous < 0 ? primary : comma - previous - 1;
        String min = CldrLocaleData.inherited("numberGrouping", match.locale, "");
        minimumGrouping = min == null ? 1 : Integer.parseInt(min);
    }

    /** Reads a decimal or percent pattern for the configured digit system. / 구성 숫자 체계의 십진 또는 백분율 패턴을 읽는다. */
    String pattern(String style) {
        if ("percent".equals(style)) {
            String pattern = CldrLocaleData.inherited("numberPercentPattern", dataLocale, ":" + numbering);
            if (pattern == null) {
                pattern = CldrLocaleData.inherited("numberPercentPattern", dataLocale, ":latn");
            }
            return pattern == null ? "#,##0%" : pattern;
        }
        String pattern = "latn".equals(numbering) ? null
                : CldrLocaleData.inherited("numberDecimalPattern", dataLocale, ":" + numbering);
        return pattern == null ? CldrLocaleData.inherited("numberPattern", dataLocale, "") : pattern;
    }

    /** Checks if the chosen system has an explicit ten-digit glyph mapping. / 선택 숫자 체계에 열 개의 숫자 매핑이 있는지 확인한다. */
    private static boolean supported(String system) {
        return system != null && CldrLocaleData.table("digits").containsKey(system);
    }

    /** Finds a localized symbol or its default when missing. / 지역 구분자 또는 없으면 기본값을 찾는다. */
    private static String symbol(String locale, String numbering, String name, String fallback) {
        String key = LocaleIdentifier.lowerAscii(name);
        String value = CldrLocaleData.inherited("numberSymbol", locale, ":" + numbering + ":" + key);
        return value == null ? fallback : value;
    }

    /** Finds a localized symbol for the digit system. / 숫자 체계의 지역 기호를 찾는다. */
    String symbol(String name, String fallback) {
        return symbol(dataLocale, numbering, name, fallback);
    }

    /** Adds decimal number parts to an existing formatted result. / 기존 서식 결과에 십진 숫자 부분을 추가한다. */
    void append(BigDecimal value, String unit, Parts result) {
        append(value, unit, result, 1, "auto");
    }

    /** Appends a decimal with the selected grouping policy and integer padding. / 선택한 그룹 정책과 정수 자리 채움으로 십진수를 추가한다. */
    void append(BigDecimal value, String unit, Parts result, int minimumInteger, String grouping) {
        String text = value.toPlainString();
        int separator = text.indexOf('.');
        String integral = separator < 0 ? text : text.substring(0, separator);
        if (integral.length() < minimumInteger) {
            integral = "000000000000000000000".substring(0, minimumInteger - integral.length()) + integral;
        }
        int length = integral.length();
        int minimum = "always".equals(grouping) ? 1 : "min2".equals(grouping) ? Math.max(2, minimumGrouping) : minimumGrouping;
        if (grouping != null && primary > 0 && length >= primary + minimum) {
            int end = length - primary;
            int first = (end - 1) % secondary + 1;
            result.add("integer", translate(integral.substring(0, first)), unit);
            for (int from = first; from < end; from += secondary) { // 가장 오른쪽 그룹 앞까지 동일한 너비의 그룹을 반복한다.
                result.add("group", group, unit);
                result.add("integer", translate(integral.substring(from, from + secondary)), unit);
            }
            result.add("group", group, unit);
            result.add("integer", translate(integral.substring(end)), unit);
        } else {
            result.add("integer", translate(integral), unit);
        }
        if (separator >= 0) {
            result.add("decimal", decimal, unit);
            result.add("fraction", translate(text.substring(separator + 1)), unit);
        }
    }

    /** Replaces ASCII digits with digits from the resolved numbering system. / ASCII 숫자를 결정한 체계의 숫자로 바꾼다. */
    String translate(String text) {
        StringBuilder result = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) { // 숫자 하나를 스칼라 값 하나로 변환한다.
            result.appendCodePoint(digits[text.charAt(i) - '0']);
        }
        return result.toString();
    }

    /** Accumulates typed fields as either parts objects or the final formatted string. / 유형이 있는 필드를 부분 객체 또는 최종 문자열로 모은다. */
    static final class Parts {
        /** Realm that owns the constructed objects. / 생성한 객체를 소유한 렐름. */
        private final JsRealm realm;
        /** String consumer when the caller requested text. / 호출자가 문자열을 요청했을 때 수집기. */
        private final StringBuilder text;
        /** Individual formatted parts when the caller requested objects. / 호출자가 객체를 요청했을 때 각 서식 부분. */
        private final List<Field> list;

        /** Selects the requested result shape. / 요청한 결과 형태를 선택한다. */
        Parts(JsRealm realm, boolean parts) {
            this.realm = realm;
            text = parts ? null : new StringBuilder();
            list = parts ? new ArrayList<Field>() : null;
        }

        /** Appends a part and optionally associates it with a relative unit. / 부분 하나를 추가하고 필요한 경우 상대 단위를 연결한다. */
        void add(String type, String value, String unit) {
            add(type, value, unit, null);
        }

        /** Appends a field with an optional range source. / 선택적 범위 출처와 함께 필드를 추가한다. */
        void add(String type, String value, String unit, String source) {
            if (text != null) {
                text.append(value);
            } else if (value.length() != 0) {
                list.add(new Field(type, value, unit, source));
            }
        }

        /** Appends the formatted fields using a single range source. / 서식 필드에 하나의 범위 출처를 적용해 추가한다. */
        void addAll(Parts parts, String source) {
            for (Field field : parts.list) { // 시작과 끝의 필드를 순서대로 출력하고 각 필드에 출처를 지정한다.
                add(field.type, field.value, field.unit, source == null ? field.source : source);
            }
        }

        /** Returns the partition's field count. / 분할된 필드 수를 반환한다. */
        int size() {
            return list.size();
        }

        /** Returns a field from a recorded partition. / 기록한 분할 결과에서 필드를 반환한다. */
        Field field(int index) {
            return list.get(index);
        }

        /** Copies the selected fields with an assigned range source. / 선택한 필드를 지정한 범위 출처와 함께 복사한다. */
        void addRange(Parts parts, int from, int to, String source) {
            for (int i = from; i < to; i++) { // 선택한 필드와 단위를 순서대로 복사한다.
                Field field = parts.field(i);
                add(field.type, field.value, field.unit, source);
            }
        }

        /** Appends number fields carrying the duration's simple unit. / 기간의 단일 단위를 붙여 수치 필드를 추가한다. */
        void addUnit(Parts parts, String unit) {
            for (Field field : parts.list) { // 한 수치 서식에서 만들어진 부분 전체에 기간 단위를 붙인다.
                add(field.type, field.value, unit, field.source);
            }
        }

        /** Returns the assembled text, including for a partition that also tracks fields. / 필드를 추적하는 표본에서도 조립된 문자열을 반환한다. */
        String asText() {
            if (text != null) {
                return text.toString();
            }
            StringBuilder result = new StringBuilder();
            for (Field field : list) { // 로케일의 숫자와 리터럴을 누락 없이 이어 붙인다.
                result.append(field.value);
            }
            return result.toString();
        }

        /** Returns the completed text or parts array. / 완성한 문자열 또는 부분 배열을 반환한다. */
        JsValue result() {
            if (text != null) {
                return Js.str(text.toString());
            }
            List<JsValue> output = new ArrayList<JsValue>(list.size());
            for (Field field : list) { // 공개 객체의 프로퍼티를 명세 순서대로 생성한다.
                JsObject part = realm.newObject();
                part.defineData("type", Js.str(field.type), true, true, true);
                part.defineData("value", Js.str(field.value), true, true, true);
                if (field.unit != null) {
                    part.defineData("unit", Js.str(field.unit), true, true, true);
                }
                if (field.source != null) {
                    part.defineData("source", Js.str(field.source), true, true, true);
                }
                output.add(part);
            }
            return realm.newArray(output);
        }

        /** Internal record whose JavaScript shape is allocated only for visible parts. / 외부에 노출할 때만 JavaScript 모양을 할당하는 내부 필드. */
        static final class Field {
            /** Part type. / 부분 유형. */
            final String type;
            /** Formatted part value. / 서식에 맞춘 부분 값. */
            final String value;
            /** Relative time unit when applicable. / 해당하는 경우 상대 시간 단위. */
            final String unit;
            /** Number range source when applicable. / 해당하는 경우 수 범위 출처. */
            final String source;

            /** Stores the emitted field and its optional metadata. / 출력 필드와 선택 메타데이터를 저장한다. */
            Field(String type, String value, String unit, String source) {
                this.type = type;
                this.value = value;
                this.unit = unit;
                this.source = source;
            }
        }
    }
}
