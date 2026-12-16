package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.util.Locale;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;

/** Provides validated unit and currency options with their CLDR formatting patterns. / 검증한 단위·통화 옵션과 CLDR 서식 패턴을 제공한다. */
final class NumberStyle {
    /** ECMA-402 sanctioned simple units. / ECMA-402가 허용하는 단일 단위. */
    static final String UNITS = "acre|bit|byte|celsius|centimeter|day|degree|fahrenheit|fluid-ounce|foot|gallon|gigabit|gigabyte"
            + "|gram|hectare|hour|inch|kilobit|kilobyte|kilogram|kilometer|liter|megabit|megabyte|meter|microsecond|mile"
            + "|mile-scandinavian|milliliter|millimeter|millisecond|minute|month|nanosecond|ounce|percent|petabyte|pound|second"
            + "|stone|terabit|terabyte|week|yard|year";
    /** Chosen currency code for currency style, or null. / 통화 스타일의 통화 코드. 다른 스타일이면 null. */
    final String currency;
    /** Chosen unit identifier for unit style, or null. / 단위 스타일에서 고른 단위 식별자. 다른 스타일이면 null. */
    final String unit;
    /** NumberFormat style identifier. / NumberFormat 스타일 식별자. */
    final String style;
    /** Currency display style. / 통화 표시 스타일. */
    final String currencyDisplay;
    /** Standard or accounting currency signs. / 일반 또는 회계 통화 부호. */
    final String currencySign;
    /** Unit rendering width. / 단위 표시 너비. */
    final String unitDisplay;
    /** Locale providing the source data. / 원본 자료를 제공하는 로케일. */
    private final String locale;
    /** Formatter numbering system. / 서식기의 숫자 체계. */
    private final String numbering;

    /** Reads style options in their ECMA-402 property access order. / ECMA-402 프로퍼티 순서에 따라 스타일 옵션을 읽는다. */
    NumberStyle(String locale, String numbering, JsObject options) {
        this.locale = locale;
        this.numbering = numbering;
        style = IntlServiceLocales.option(options, "style", "decimal|percent|currency|unit", "decimal");
        String requestedCurrency = string(options, "currency");
        if (requestedCurrency == null && "currency".equals(style)) {
            throw JsException.typeError("Currency style requires a currency");
        }
        if (requestedCurrency != null && !requestedCurrency.matches("[A-Za-z]{3}")) {
            throw JsException.rangeError("Invalid currency code: " + requestedCurrency);
        }
        currency = "currency".equals(style) ? requestedCurrency.toUpperCase(Locale.US) : null;
        currencyDisplay = IntlServiceLocales.option(options, "currencyDisplay", "code|symbol|narrowSymbol|name", "symbol");
        currencySign = IntlServiceLocales.option(options, "currencySign", "standard|accounting", "standard");
        String requestedUnit = string(options, "unit");
        if (requestedUnit == null && "unit".equals(style)) {
            throw JsException.typeError("Unit style requires a unit");
        }
        if (requestedUnit != null && !requestedUnit.matches("(?:" + UNITS + ")(?:-per-(?:" + UNITS + "))?")) {
            throw JsException.rangeError("Invalid unit identifier: " + requestedUnit);
        }
        unit = "unit".equals(style) ? requestedUnit : null;
        unitDisplay = IntlServiceLocales.option(options, "unitDisplay", "short|narrow|long", "short");
    }

    /** Reads an optional string without converting the undefined sentinel. / undefined 표지를 변환하지 않고 선택 문자열을 읽는다. */
    private static String string(JsObject options, String name) {
        JsValue value = options.get(name);
        return value.isUndefined() ? null : Ops.toString(value);
    }

    /** Reads ISO currency precision from CLDR, defaulting to two places. / CLDR의 ISO 통화 정밀도를 읽고 없으면 소수 두 자리로 정한다. */
    int currencyDigits() {
        String value = CldrLocaleData.table("numberCurrencyDigits").get(LocaleIdentifier.lowerAscii(currency));
        return value == null ? 2 : Integer.parseInt(value);
    }

    /** Resolves the visible code, symbol, or plural-aware currency name. / 표시 코드·기호 또는 복수형을 적용한 통화 이름을 구한다. */
    String currencyLabel(String category) {
        String key = ":" + LocaleIdentifier.lowerAscii(currency);
        if ("name".equals(currencyDisplay)) {
            String label = pluralPattern("numberCurrencyName", key, category);
            return label == null ? currency : label;
        }
        if ("code".equals(currencyDisplay)) {
            return currency;
        }
        String narrow = "narrowSymbol".equals(currencyDisplay) ? localized("numberCurrencySymbol", key + ":narrow") : null;
        String label = narrow == null ? localized("numberCurrencySymbol", key) : narrow;
        return label == null ? currency : label;
    }

    /** Reads a number pattern for the currency label, using spacing for alphabetic symbols. / 통화 표기의 패턴을 읽고 문자 기호일 때 띄어쓰기를 사용한다. */
    String currencyPattern(String label) {
        String ordinary = numbered("numberCurrencyPattern", ":" + currencySign);
        String kind = ordinary == null ? "standard" : currencySign;
        if (ordinary == null) {
            ordinary = numbered("numberCurrencyPattern", ":standard");
        }
        String alpha = numbered("numberCurrencyPattern", ":" + kind + ":alpha");
        boolean prefix = ordinary == null || ordinary.indexOf('¤') < Math.max(ordinary.indexOf('#'), ordinary.indexOf('0'));
        boolean letter = Character.isLetterOrDigit(prefix ? label.codePointBefore(label.length()) : label.codePointAt(0));
        if (letter && alpha != null) {
            return alpha;
        }
        return ordinary == null ? (letter ? "¤\u00a0#,##0.00" : "¤#,##0.00") : ordinary;
    }

    /** Reads a currency-name pattern and substitutes the typed currency field. / 통화 이름 패턴을 읽고 유형이 있는 통화 필드를 넣는다. */
    String currencyNamePattern(String category) {
        String template = numbered("numberCurrencyUnit", ":" + category);
        if (template == null) {
            template = numbered("numberCurrencyUnit", ":other");
        }
        return template == null ? "{0} {1}" : template;
    }

    /** Builds a localized unit template including any denominator. / 분모를 포함한 지역 단위 서식 템플릿을 만든다. */
    String unitPattern(String category) {
        int at = unit.indexOf("-per-");
        String numerator = at < 0 ? unit : unit.substring(0, at);
        String direct = unitLabelPattern(unit, category);
        if (direct != null) {
            return direct;
        }
        String left = simpleUnit(numerator, category);
        if (at < 0) {
            return left;
        }
        String denominator = unit.substring(at + 5);
        String per = localized("numberUnitPer", ":" + unitDisplay + ":" + denominator);
        if (per != null) {
            return per.replace("{0}", left);
        }
        per = localized("numberCompoundPer", ":" + unitDisplay);
        String right = simpleUnit(denominator, "one").replace("{0}", "").trim();
        return (per == null ? "{0}/{1}" : per).replace("{0}", left).replace("{1}", right);
    }

    /** Reads compact notation using the locale and preferred digit system. / 로케일과 선호 숫자 체계로 축약 표기를 읽는다. */
    String compactPattern(String width, int magnitude, String category) {
        String key = ":" + width + ":" + magnitude;
        String result = numbered("numberCompactPattern", key + ":" + category);
        return result == null && !"other".equals(category) ? numbered("numberCompactPattern", key + ":other") : result;
    }

    /** Looks up a sanctioned simple unit in its selected plural form. / 허용된 단일 단위를 선택한 복수형으로 찾는다. */
    private String simpleUnit(String name, String category) {
        String pattern = unitLabelPattern(name, category);
        return pattern == null ? "{0} " + name : pattern;
    }

    /** Finds a complete unit pattern, using another width if a locale inherits an alias. / 완전한 단위 패턴을 찾고 로케일이 별칭을 상속하면 다른 너비를 사용한다. */
    private String unitLabelPattern(String name, String category) {
        String pattern = pluralPattern("numberUnitPattern", ":" + unitDisplay + ":" + name, category);
        if (pattern == null && !"short".equals(unitDisplay)) {
            pattern = pluralPattern("numberUnitPattern", ":short:" + name, category);
        }
        if (pattern == null && !"long".equals(unitDisplay)) {
            pattern = pluralPattern("numberUnitPattern", ":long:" + name, category);
        }
        return pattern;
    }

    /** Tries the selected plural category before the other category. / other 범주보다 선택한 복수형 범주를 우선한다. */
    private String pluralPattern(String table, String key, String category) {
        String result = localized(table, key + ":" + category);
        return result == null && !"other".equals(category) ? localized(table, key + ":other") : result;
    }

    /** Finds a pattern for the active number system or falls back to Latin digits' pattern. / 현재 숫자 체계의 패턴을 찾고 없으면 라틴 숫자 패턴을 사용한다. */
    String numbered(String table, String suffix) {
        String result = localized(table, ":" + numbering + suffix);
        return result == null && !"latn".equals(numbering) ? localized(table, ":latn" + suffix) : result;
    }

    /** Reads an inherited CLDR pattern. / 상속을 적용해 CLDR 패턴을 읽는다. */
    private String localized(String table, String key) {
        return CldrLocaleData.inherited(table, locale, key);
    }
}
