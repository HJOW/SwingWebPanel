package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Evaluates CLDR cardinal, ordinal and range categories over decimal operands. / 십진 피연산자에서 CLDR 기수·서수·구간 범주를 계산한다. */
final class PluralRuleSet {
    /** Canonical ordering of plural categories in ECMA-402. / ECMA-402의 정준 복수형 범주 순서. */
    private static final String[] ORDER = {"zero", "one", "two", "few", "many", "other"};
    /** Syntax of the relation operators that CLDR 48 uses in plural rules. / CLDR 48 복수형 규칙에서 사용하는 관계 연산자의 문법. */
    private static final Pattern RELATION = Pattern.compile("([nivwftce])(?: % (\\d+))? (!?=) ([0-9.,]+)");

    /** Rules in their canonical category order. / 정준 범주 순서대로 보관한 규칙. */
    private final Rule[] rules;
    /** Language tag used for regional range preferences. / 지역별 구간 선호도에 사용하는 언어 태그. */
    private final String locale;
    /** Whether ranges use cardinal preferences. / 구간에 기수 선호도를 적용하는지 여부. */
    private final boolean cardinal;

    /** Selects the nearest language rule set. / 가장 가까운 언어의 규칙 집합을 고른다. */
    PluralRuleSet(String locale, boolean cardinal) {
        this.locale = LocaleIdentifier.lowerAscii(locale);
        this.cardinal = cardinal;
        String name = this.locale;
        Map<String, String> table = CldrLocaleData.table(cardinal ? "pluralCardinal" : "pluralOrdinal");
        while (name != null && !table.containsKey(name + ":other")) { // other 행이 있는 로케일만 완전한 집합으로 선택한다.
            name = CldrLocaleData.parent(name, false);
        }
        List<Rule> compiled = new ArrayList<Rule>();
        for (String category : ORDER) { // 범주 순서에 따라 CLDR 식을 해석해 저장한다.
            String condition = name == null ? null : table.get(name + ":" + category);
            if (condition != null) {
                compiled.add(new Rule(category, condition));
            }
        }
        rules = compiled.toArray(new Rule[compiled.size()]);
    }

    /** Returns the category for a rounded decimal and its compact exponent. / 반올림한 십진수와 축약 지수에 대한 범주를 반환한다. */
    String select(BigDecimal value, int compactExponent) {
        Operands operands = new Operands(value, compactExponent);
        for (Rule rule : rules) { // 식을 만족하는 첫 범주를 고른다.
            if (rule.matches(operands)) {
                return rule.category;
            }
        }
        return "other";
    }

    /** Matches the start and end category of a plural range. / 복수형 구간 시작·끝 범주를 대조한다. */
    String range(String first, String last) {
        if (cardinal) {
            Map<String, String> table = CldrLocaleData.table("pluralRange");
            String suffix = ":" + first + ":" + last;
            String name = locale;
            while (name != null) { // 지역별 조합을 우선하고 상위 루트를 차례로 확인한다.
                String result = table.get(name + suffix);
                if (result != null) {
                    return result;
                }
                name = CldrLocaleData.parent(name, false);
            }
        }
        return "other";
    }

    /** Returns a fresh list of the locale's possible results. / 로케일의 가능한 결과를 새 목록에 담아 반환한다. */
    String[] categories() {
        if (rules.length == 0) {
            return new String[] {"other"};
        }
        String[] categories = new String[rules.length];
        for (int i = 0; i < rules.length; i++) { // 다른 호출과 배열을 공유하지 않고 범주를 복사한다.
            categories[i] = rules[i].category;
        }
        return categories;
    }

    /** Decimal components used in a CLDR plural relation. / CLDR 복수형 관계 평가가 사용하는 십진 구성 요소. */
    private static final class Operands {
        /** Absolute mathematical value, with scale inherited from formatting. / 서식의 스케일을 가진 절대 수학적 값. */
        private final BigDecimal number;
        /** Integer part of the absolute value. / 절대값의 정수부. */
        private final BigDecimal integer;
        /** Absolute representation with insignificant fractional zeroes removed. / 소수부의 불필요한 0을 없앤 절대 표현. */
        private final BigDecimal stripped;
        /** Compact notation exponent, or zero when not using compact notation. / 축약 표기의 지수. 축약 표기가 아니면 0. */
        private final int exponent;

        /** Creates the exact decimal operands without a binary conversion. / 이진 변환 없이 정확한 십진 피연산자를 만든다. */
        Operands(BigDecimal value, int exponent) {
            number = value.abs().scaleByPowerOfTen(exponent);
            integer = number.setScale(0, RoundingMode.DOWN);
            stripped = number.signum() == 0 ? BigDecimal.ZERO : number.stripTrailingZeros();
            this.exponent = exponent;
        }

        /** Returns the requested operand from the exact decimal representation. / 정확한 십진 표현에서 요청 피연산자를 반환한다. */
        BigDecimal get(char operand) {
            switch (operand) {
            case 'n': return number;
            case 'i': return integer;
            case 'v': return BigDecimal.valueOf(Math.max(0, number.scale()));
            case 'w': return BigDecimal.valueOf(Math.max(0, stripped.scale()));
            case 'f': return number.subtract(integer).movePointRight(Math.max(0, number.scale()));
            case 't': return stripped.subtract(integer).movePointRight(Math.max(0, stripped.scale()));
            case 'c':
            case 'e': return BigDecimal.valueOf(exponent);
            default: throw new IllegalArgumentException("Unknown plural operand: " + operand);
            }
        }
    }

    /** One category condition in disjunction-of-conjunctions form. / 논리곱 묶음을 논리합으로 연결한 범주 조건. */
    private static final class Rule {
        /** The category produced when this expression succeeds. / 식을 만족할 때 내는 범주. */
        private final String category;
        /** Each array contains the relations that must all match. / 각 배열에는 모두 성립해야 하는 관계가 들어 있다. */
        private final Relation[][] alternatives;

        /** Compiles an expression from the CLDR table. / CLDR 표의 식을 평가할 구조로 변환한다. */
        Rule(String category, String expression) {
            this.category = category;
            String[] disjunction = "always".equals(expression) ? new String[] {""} : expression.split(" or ");
            alternatives = new Relation[disjunction.length][];
            for (int i = 0; i < disjunction.length; i++) { // and가 or보다 우선하므로 각 or 갈래 안에서 관계를 묶는다.
                String[] terms = disjunction[i].length() == 0 ? new String[0] : disjunction[i].split(" and ");
                Relation[] group = new Relation[terms.length];
                for (int j = 0; j < terms.length; j++) { // 관계마다 피연산자와 숫자 범위를 읽는다.
                    group[j] = new Relation(terms[j]);
                }
                alternatives[i] = group;
            }
        }

        /** Checks each alternative until one entire group succeeds. / 관계가 전부 성립하는 한 갈래를 찾을 때까지 비교한다. */
        boolean matches(Operands values) {
            for (Relation[] group : alternatives) { // 논리곱 묶음 하나가 참이면 전체 식이 성립한다.
                boolean match = true;
                for (Relation relation : group) { // 성립하지 않는 관계가 있으면 다음 갈래로 진행한다.
                    if (!relation.matches(values)) {
                        match = false;
                        break;
                    }
                }
                if (match) {
                    return true;
                }
            }
            return false;
        }
    }

    /** One integer-range test over a selected decimal operand. / 선택한 십진 피연산자에 적용하는 정수 범위 검사. */
    private static final class Relation {
        /** Operand selector. / 피연산자 선택값. */
        private final char operand;
        /** Remainder divisor, or null when the rule does not use a remainder. / 나머지 연산의 제수. 나머지를 사용하지 않으면 null. */
        private final BigDecimal divisor;
        /** Whether this test is the complement of membership. / 범위 포함 여부를 반전하는지 여부. */
        private final boolean negative;
        /** First boundary of each inclusive range. / 각 양끝 포함 범위의 시작값. */
        private final BigDecimal[] min;
        /** Last boundary of each inclusive range. / 각 양끝 포함 범위의 끝값. */
        private final BigDecimal[] max;

        /** Parses one equality or inequality with an optional modulus and a list of ranges. / 선택 모듈러와 범위 목록을 포함한 동등 또는 부등 식 하나를 해석한다. */
        Relation(String expression) {
            Matcher fields = RELATION.matcher(expression);
            if (!fields.matches()) {
                throw new IllegalArgumentException("Invalid CLDR plural relation: " + expression);
            }
            operand = fields.group(1).charAt(0);
            divisor = fields.group(2) == null ? null : new BigDecimal(fields.group(2));
            negative = "!=".equals(fields.group(3));
            String[] ranges = fields.group(4).split(",");
            min = new BigDecimal[ranges.length];
            max = new BigDecimal[ranges.length];
            for (int i = 0; i < ranges.length; i++) { // 상수는 시작과 끝이 같은 범위로 처리한다.
                String[] boundary = ranges[i].split("\\.\\.", 2);
                min[i] = new BigDecimal(boundary[0]);
                max[i] = boundary.length == 1 ? min[i] : new BigDecimal(boundary[1]);
            }
        }

        /** Checks membership in integer ranges, applying the optional modulus before comparison. / 선택 모듈러를 먼저 적용하고 정수 범위 포함 여부를 비교한다. */
        boolean matches(Operands values) {
            BigDecimal value = values.get(operand);
            if (divisor != null) {
                value = value.remainder(divisor);
            }
            if (value.signum() == 0 || value.stripTrailingZeros().scale() <= 0) {
                for (int i = 0; i < min.length; i++) { // 정수 값이 포함된 범위가 있는지 확인한다.
                    if (value.compareTo(min[i]) >= 0 && value.compareTo(max[i]) <= 0) {
                        return !negative;
                    }
                }
            }
            return negative;
        }
    }
}
