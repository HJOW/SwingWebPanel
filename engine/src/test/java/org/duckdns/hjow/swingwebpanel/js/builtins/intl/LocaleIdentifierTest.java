package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import org.duckdns.hjow.swingwebpanel.testing.Check;

/** Checks ECMA-402 locale tag syntax without relying on the JRE locale database. / JRE 지역 자료에 의존하지 않고 ECMA-402 로케일 태그 문법을 검증한다. */
public final class LocaleIdentifierTest {
    /** Constructs the grammar test group. / 문법 시험 그룹을 만든다. */
    public LocaleIdentifierTest() {
    }

    /** Checks language, script, region, variant and extension combinations. / 언어, 문자 체계, 지역, 변형 및 확장 조합을 확인한다. */
    public void testWellFormedTags() {
        String[] valid = {"en", "sl-rozaj-biske-1994", "sr-Latn-BA", "es-419", "abcdefg-001", "und",
                "de-1996-u-ca-gregory-co-phonebk", "en-u-foo-foo-0a-true-ca-buddhist-ca-islamic",
                "en-t-sr-Latn-RS-h0-hybrid", "en-t-a0-foo-a0-bar", "en-t-fr",
                "en-0-ab-foo-a-bar-u-nu-latn-x-u-ca-u-1", "en-x-x"};
        for (String tag : valid) { // 실제 알려진 태그와 의미와 무관하게 구문에 맞는 태그를 확인한다.
            Check.equal(Boolean.TRUE, Boolean.valueOf(LocaleIdentifier.isWellFormed(tag)), tag);
        }
    }

    /** Rejects legacy forms, invalid keys, duplicate variants and malformed extensions. / 레거시 표기, 잘못된 키, 중복 변형 및 잘못된 확장을 거부한다. */
    public void testIllFormedTags() {
        String[] invalid = {"", "x-private", "root", "Latn", "en_US", "i-klingon", "zh-cmn", "ko-한국",
                "\u212A\u212A", "a", "abcde-", "-en", "en--US", "en-abc", "en-abcdefghi", "en-1234-1234",
                "sl-rozaj-ROZAJ", "en-a-a", "en-a-foo-A-bar", "en-u-ca-U-co", "en-u-0",
                "en-u-a0-bar", "en-u-99", "en-t-a0", "en-t-en-abc", "en-t-en-rozaj-ROZAJ", "en-t-abcde-a0",
                "en-t-h0-hybrid-t-fr", "en-x"};
        for (String tag : invalid) { // 각 구문 또는 중복 규칙의 오류가 실제로 거부되는지 확인한다.
            Check.equal(Boolean.FALSE, Boolean.valueOf(LocaleIdentifier.isWellFormed(tag)), tag);
        }
    }
}
