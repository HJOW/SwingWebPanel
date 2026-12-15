package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.math.BigDecimal;
import java.util.Arrays;
import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks decimal operands and cardinal, ordinal, and range rule resolution. / 십진 피연산자 및 기수·서수·구간 규칙의 해석을 검증한다. */
public final class PluralRuleSetTest {
    /** Creates the plural data test suite. / 복수형 자료 시험 모음을 만든다. */
    public PluralRuleSetTest() {
    }

    /** Distinguishes fractions, zeroes, remainders, and locale-specific classes. / 소수, 0, 모듈러와 로케일별 범주를 구분한다. */
    public void testCardinalOperands() {
        check("en-US", true, new String[] {"0", "1", "1.0", "2"}, new String[] {"other", "one", "other", "other"});
        check("ar", true, new String[] {"0", "0.0", "1", "2", "3", "15", "100", "103", "3.5"},
                new String[] {"zero", "zero", "one", "two", "few", "many", "other", "few", "other"});
        check("ru-RU", true, new String[] {"1", "24", "25", "103", "111", "2.0"},
                new String[] {"one", "few", "many", "few", "many", "other"});
        check("pt-BR", true, new String[] {"0", "1.2", "2"}, new String[] {"one", "one", "other"});
        check("pt-PT", true, new String[] {"0", "1.2", "1", "1000000"}, new String[] {"other", "other", "one", "many"});
        PluralRuleSet french = new PluralRuleSet("fr-CA", true);
        Check.equal("many", french.select(BigDecimal.ONE, 6), "French compact exponent participates in cardinal selection");
    }

    /** Checks ordinal classes, regions with distinct range results, and root fallback. / 서수 범주, 지역별 구간 결과와 루트 대체값을 확인한다. */
    public void testOrdinalAndRange() {
        check("en", false, new String[] {"1", "11", "21", "2", "12", "3", "13", "90071992547409921"},
                new String[] {"one", "other", "one", "two", "other", "few", "other", "one"});
        PluralRuleSet french = new PluralRuleSet("fr-FR", true);
        Check.equal("one", french.range("one", "one"), "French cardinal category for two singular values");
        Check.equal("other", french.range("one", "other"), "French mixed cardinal range");
        Check.equal("other", new PluralRuleSet("fr", false).range("one", "one"), "ordinal ranges do not inherit cardinal rules");
        Check.equal("[other]", Arrays.toString(new PluralRuleSet("zzzzzz", true).categories()), "missing language uses the root category");
    }

    /** Compiles every complete cardinal and ordinal set in the generated data. / 생성 자료의 모든 기수·서수 완전 집합을 해석한다. */
    public void testAllBundledRulesAreReadable() {
        for (String table : new String[] {"pluralCardinal", "pluralOrdinal"}) { // 두 판정 종류에서 지원하는 전체 언어를 확인한다.
            for (String key : CldrLocaleData.table(table).keySet()) { // other 행을 기준으로 각 규칙 집합을 한 번씩 생성한다.
                if (key.endsWith(":other")) {
                    String locale = key.substring(0, key.length() - 6);
                    PluralRuleSet rules = new PluralRuleSet(locale, "pluralCardinal".equals(table));
                    String[] categories = rules.categories();
                    Check.equal("other", categories[categories.length - 1], "fallback category for " + locale);
                    String selected = rules.select(new BigDecimal("103.010"), 0);
                    Check.isTrue(Arrays.asList(categories).contains(selected), "selected category belongs to " + locale);
                }
            }
        }
    }

    /** Compares the selected category of each exact decimal. / 각 정확한 십진수의 선택 범주를 비교한다. */
    private static void check(String locale, boolean cardinal, String[] values, String[] expected) {
        PluralRuleSet rules = new PluralRuleSet(locale, cardinal);
        for (int i = 0; i < values.length; i++) { // 소수부 끝의 0을 보존한 입력을 전달한다.
            Check.equal(expected[i], rules.select(new BigDecimal(values[i]), 0), locale + " plural category for " + values[i]);
        }
    }
}
