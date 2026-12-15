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

    /** Checks that the pinned alias and likely-subtag groups are packaged and readable. / 고정 별칭과 likelySubtags 표가 패키지로 제공되고 읽히는지 확인한다. */
    public void testCldrResource() {
        Check.equal("sr-Latn", CldrLocaleData.table("languageAlias").get("sh"), "language alias");
        Check.equal("Zinh", CldrLocaleData.table("scriptAlias").get("qaai"), "script alias");
        Check.equal("RU AM AZ BY EE GE KZ KG LV LT MD TJ TM UA UZ", CldrLocaleData.table("territoryAlias").get("su"),
                "territory candidates preserve source order");
        Check.equal("polyton", CldrLocaleData.table("variantAlias").get("polytoni"), "variant alias");
        Check.equal("AX", CldrLocaleData.table("subdivisionAlias").get("fi01"), "subdivision alias");
        Check.equal("uksystem", CldrLocaleData.table("extensionType").get("ms:imperial"), "extension type alias");
        Check.equal("zh-Hant-TW", CldrLocaleData.table("likelySubtag").get("und-hant"), "likely subtags");
    }

    /** Compares UTS #35 examples and locale identifiers exercised by another implementation. / UTS #35 예시와 별도 구현으로 실행해 본 로케일 식별자를 대조한다. */
    public void testCanonicalize() {
        String[][] cases = {{"EN-us", "en-US"}, {"sh-Cyrl-RS", "sr-Cyrl-RS"}, {"iw-IL", "he-IL"},
                {"hy-SU", "hy-AM"}, {"sr-Latn-SU", "sr-Latn-RU"}, {"en-Qaai", "en-Zinh"},
                {"ja-Latn-fonipa-hepburn-heploc", "ja-Latn-alalc97-fonipa"}, {"el-polytoni", "el-polyton"},
                {"en-u-foo-foo-0a-true-ca-buddhist-ca-islamic", "en-u-foo-0a-ca-buddhist"},
                {"en-u-ca-islamicc-ms-imperial-kb-yes", "en-u-ca-islamic-civil-kb-ms-uksystem"},
                {"en-u-sd-fi01-rg-fi01", "en-u-rg-axzzzz-sd-axzzzz"},
                {"en-t-hy-su-h0-hybrid", "en-t-hy-am-h0-hybrid"}, {"en-t-a0-foo-a0-bar", "en-t-a0-bar-a0-foo"},
                {"en-u-nu-latn-z-bar-a-foo-x-Z-HU", "en-a-foo-u-nu-latn-z-bar-x-z-hu"}};
        for (String[] item : cases) { // 기본 태그 및 모든 확장을 함께 정규화한 결과를 비교한다.
            Check.equal(item[1], LocaleIdentifier.canonicalize(item[0]), item[0]);
            Check.equal(item[1], LocaleIdentifier.canonicalize(item[1]), "idempotence " + item[0]);
        }
    }

    /** Checks added and removable likely subtags with variants and private use retained. / 변형과 사설 사용을 보존하며 가능성이 높은 부분 태그의 추가·제거를 확인한다. */
    public void testLikelySubtags() {
        String[][] cases = {{"zh", "zh-Hans-CN", "zh"}, {"zh-TW", "zh-Hant-TW", "zh-TW"}, {"und-Hant", "zh-Hant-TW", "zh-TW"},
                {"zh-SG", "zh-Hans-SG", "zh-SG"}, {"en-ZZ", "en-Latn-US", "en"}, {"und-Zzzz-ZZ", "en-Latn-US", "en"},
                {"ja-Latn-alalc97", "ja-Latn-JP-alalc97", "ja-Latn-alalc97"},
                {"qaa-Hant", "qaa-Hant", "qaa-Hant"}, {"sr-Latn-u-nu-latn-x-a", "sr-Latn-RS-u-nu-latn-x-a", "sr-Latn-u-nu-latn-x-a"}};
        for (String[] item : cases) { // 정규화한 로케일의 최대화 및 최소화를 각각 대조한다.
            Check.equal(item[1], LocaleIdentifier.likely(item[0], true), "maximize " + item[0]);
            Check.equal(item[2], LocaleIdentifier.likely(item[0], false), "minimize " + item[0]);
        }
    }
}
