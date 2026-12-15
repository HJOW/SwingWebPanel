package org.duckdns.hjow.swingwebpanel.js.builtins.intl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Language, script, region and variants of a Unicode locale identifier. / 유니코드 로케일 식별자의 언어, 문자 체계, 지역과 변형. */
final class LocaleBase {
    /** Language subtag, possibly und. / 언어 부분 태그이며 und일 수 있다. */
    final String language;
    /** Optional script subtag in lower-case ASCII. / ASCII 소문자로 저장한 선택 문자 체계 부분 태그. */
    final String script;
    /** Optional region subtag in lower-case ASCII. / ASCII 소문자로 저장한 선택 지역 부분 태그. */
    final String region;
    /** Alphabetically ordered variant subtags. / 알파벳순으로 정렬한 변형 부분 태그. */
    final Set<String> variants;

    /** Constructs a base name from normalized components. / 정규화한 구성 요소에서 기본 이름을 만든다. */
    LocaleBase(String language, String script, String region, Set<String> variants) {
        this.language = language;
        this.script = script;
        this.region = region;
        this.variants = Collections.unmodifiableSet(new TreeSet<String>(variants));
    }

    /** Decomposes a lower-case base name without extensions. / 확장이 없는 소문자 기본 이름을 분해한다. */
    static LocaleBase parse(String[] parts, int start, int end) {
        String language = parts[start++];
        String script = start < end && parts[start].length() == 4 && parts[start].charAt(0) >= 'a' ? parts[start++] : "";
        String region = start < end && LocaleIdentifier.isRegion(parts[start]) ? parts[start++] : "";
        Set<String> variants = new TreeSet<String>();
        while (start < end) { // 문자 체계와 지역 다음에 있는 변형을 정렬한다.
            variants.add(parts[start++]);
        }
        return new LocaleBase(language, script, region, variants);
    }

    /** Applies the most specific available alias until the fields stabilize. / 일치하는 가장 구체적인 별칭을 필드가 안정될 때까지 적용한다. */
    LocaleBase canonical() {
        LocaleBase value = this;
        Set<String> seen = new HashSet<String>();
        while (seen.add(value.tag())) { // 별칭 적용 뒤 바뀐 필드에 다른 별칭이 있는지 다시 확인한다.
            LocaleBase next = value.applyAlias();
            if (next == value || value.tag().equals(next.tag())) {
                return value;
            }
            value = next;
        }
        throw new IllegalStateException("Cyclic CLDR locale alias: " + tag());
    }

    /** Applies the first matching complex alias or the next simple field replacement. / 첫 복합 별칭이나 다음 단일 필드 별칭을 적용한다. */
    private LocaleBase applyAlias() {
        for (Alias rule : Aliases.COMPOUND) { // 부분 태그가 많은 규칙부터 대조하고 단일 필드보다 먼저 적용한다.
            if (rule.matches(this)) {
                return rule.apply(this);
            }
        }
        Alias languageRule = Aliases.LANGUAGE.get(language);
        if (languageRule != null) {
            return languageRule.apply(this);
        }
        String targetScript = CldrLocaleData.table("scriptAlias").get(script);
        if (targetScript != null) {
            return new LocaleBase(language, LocaleIdentifier.lowerAscii(targetScript), region, variants);
        }
        String targetRegion = CldrLocaleData.table("territoryAlias").get(region);
        if (targetRegion != null) {
            return new LocaleBase(language, script, preferredRegion(targetRegion), variants);
        }
        for (String variant : variants) { // 단일 변형 별칭을 적용하면 복합 규칙을 다시 살핀다.
            String target = CldrLocaleData.table("variantAlias").get(variant);
            if (target != null) {
                Set<String> replacement = new TreeSet<String>(variants);
                replacement.remove(variant);
                replacement.add(LocaleIdentifier.lowerAscii(target));
                return new LocaleBase(language, script, region, replacement);
            }
        }
        return this;
    }

    /** Chooses the likely successor of a historical region or uses the first listed territory. / 역사적 지역의 가능성이 큰 후속 지역을 고르며 없으면 첫 후보를 사용한다. */
    private String preferredRegion(String candidates) {
        String[] regions = LocaleIdentifier.lowerAscii(candidates).split(" ");
        if (regions.length > 1) {
            LocaleBase likely = new LocaleBase(language, script, "", Collections.<String>emptySet()).maximize();
            for (String option : regions) { // 같은 언어와 문자 체계에 흔한 지역이 후보에 있는지 확인한다.
                if (option.equals(likely.region)) {
                    return option;
                }
            }
        }
        return regions[0];
    }

    /** Completes language, script and region from the pinned likely-subtag table. / 고정 likelySubtags 표를 사용해 언어, 문자 체계와 지역을 채운다. */
    LocaleBase maximize() {
        String s = "zzzz".equals(script) ? "" : script;
        String r = "zz".equals(region) ? "" : region;
        if (!"und".equals(language) && s.length() != 0 && r.length() != 0) {
            return this;
        }
        Map<String, String> likely = CldrLocaleData.table("likelySubtag");
        String[] keys = {join(language, s, r), join(language, s, ""), join(language, "", r), language};
        for (String key : keys) { // 구체적인 조합부터 조회한 뒤 입력에 명시한 부분을 복원한다.
            String result = likely.get(key);
            if (result != null) {
                String[] fields = LocaleIdentifier.lowerAscii(result).split("-");
                return new LocaleBase("und".equals(language) ? fields[0] : language,
                        s.length() == 0 ? fields[1] : s, r.length() == 0 ? fields[2] : r, variants);
            }
        }
        return this;
    }

    /** Drops maximization defaults, preferring the territory when either field can be removed. / 최대화에서 채워지는 값을 생략하며 어느 쪽도 생략할 수 있으면 지역을 우선한다. */
    LocaleBase minimize() {
        LocaleBase maximal = maximize();
        LocaleBase[] trials = {new LocaleBase(maximal.language, "", "", variants),
                new LocaleBase(maximal.language, "", maximal.region, variants),
                new LocaleBase(maximal.language, maximal.script, "", variants)};
        String target = maximal.tag();
        for (LocaleBase trial : trials) { // 같은 최대화 결과를 복원하는 가장 짧은 후보를 고른다.
            if (target.equals(trial.maximize().tag())) {
                return trial;
            }
        }
        return maximal;
    }

    /** Formats the base in BCP 47 case and variant order. / BCP 47 대소문자와 변형 순서로 기본 이름을 만든다. */
    String tag() {
        String titleScript = script.length() == 0 ? "" : script.substring(0, 1).toUpperCase(Locale.US) + script.substring(1);
        StringBuilder value = new StringBuilder(join(language, titleScript, region.toUpperCase(Locale.US)));
        for (String variant : variants) { // 정렬된 변형을 기본 이름 뒤에 붙인다.
            value.append('-').append(variant);
        }
        return value.toString();
    }

    /** Joins a language and up to two nonempty subtags. / 언어와 비어 있지 않은 선택 부분 태그 두 개를 연결한다. */
    private static String join(String language, String script, String region) {
        return language + (script.length() == 0 ? "" : "-" + script) + (region.length() == 0 ? "" : "-" + region);
    }

    /** Alias tables compiled by source specificity when first needed. / 처음 사용할 때 원본의 구체성으로 정렬한 별칭 표. */
    private static final class Aliases {
        /** Compound rules ordered by field count and CLDR precedence. / 필드 개수와 CLDR 우선순위에 따라 정렬한 복합 규칙. */
        static final List<Alias> COMPOUND = new ArrayList<Alias>();
        /** Single-language rules indexed by old language subtag. / 과거 언어 부분 태그를 키로 쓰는 단일 언어 규칙. */
        static final Map<String, Alias> LANGUAGE = new java.util.HashMap<String, Alias>();

        static {
            for (Map.Entry<String, String> row : CldrLocaleData.table("languageAlias").entrySet()) { // ECMA-402 문법에 맞는 언어 별칭만 읽는다.
                LocaleBase source = parseBase(row.getKey());
                LocaleBase target = parseBase(row.getValue());
                if (source == null || target == null) {
                    continue;
                }
                Alias rule = new Alias(source, target);
                if (rule.mask == 8) {
                    LANGUAGE.put(source.language, rule);
                } else if (rule.mask != 0) {
                    COMPOUND.add(rule);
                }
            }
            Collections.sort(COMPOUND, new Comparator<Alias>() {
                /** Places more specific aliases first. / 구체적인 별칭을 먼저 정렬한다. */
                public int compare(Alias a, Alias b) {
                    int order = b.size - a.size;
                    if (order == 0) {
                        order = b.mask - a.mask;
                    }
                    return order == 0 ? a.source.tag().compareTo(b.source.tag()) : order;
                }
            });
        }

        /** Prevents alias index instances. / 별칭 인덱스의 인스턴스 생성을 막는다. */
        private Aliases() {
        }

        /** Parses a usable base name from a CLDR alias record. / CLDR 별칭 기록에서 사용할 수 있는 기본 이름을 읽는다. */
        private static LocaleBase parseBase(String name) {
            if (!LocaleIdentifier.isWellFormed(name)) {
                return null;
            }
            String[] parts = LocaleIdentifier.lowerAscii(name).split("-");
            int end = LocaleIdentifier.languageEnd(parts, 0, parts.length);
            return end == parts.length ? parse(parts, 0, end) : null;
        }
    }

    /** A CLDR language alias interpreted as matched and replacement fields. / 일치 필드와 대체 필드로 해석한 CLDR 언어 별칭. */
    private static final class Alias {
        /** Fields required to match the source. / 원본이 일치해야 하는 필드. */
        final LocaleBase source;
        /** Fields substituted or supplied by the rule. / 규칙이 대체하거나 추가하는 필드. */
        final LocaleBase target;
        /** Priority of the field types used for matching. / 일치에 사용하는 필드 종류의 우선순위. */
        final int mask;
        /** Number of subtags in the rule's match. / 규칙에서 일치하는 부분 태그 수. */
        final int size;

        /** Records a match and its priority. / 일치 조건과 우선순위를 기록한다. */
        Alias(LocaleBase source, LocaleBase target) {
            this.source = source;
            this.target = target;
            mask = ("und".equals(source.language) ? 0 : 8) | (source.script.length() == 0 ? 0 : 4)
                    | (source.region.length() == 0 ? 0 : 2) | (source.variants.isEmpty() ? 0 : 1);
            size = Integer.bitCount(mask & ~1) + source.variants.size();
        }

        /** Checks the CLDR subtag containment condition. / CLDR 부분 태그 포함 조건을 확인한다. */
        boolean matches(LocaleBase value) {
            return ((mask & 8) == 0 || source.language.equals(value.language))
                    && ((mask & 4) == 0 || source.script.equals(value.script))
                    && ((mask & 2) == 0 || source.region.equals(value.region))
                    && value.variants.containsAll(source.variants);
        }

        /** Replaces matched fields and fills missing fields supplied by the alias. / 일치 필드를 대체하고 별칭에서 제공한 누락 필드를 채운다. */
        LocaleBase apply(LocaleBase value) {
            Set<String> variants = new TreeSet<String>(value.variants);
            if (!source.variants.isEmpty() || variants.isEmpty()) {
                variants.removeAll(source.variants);
                variants.addAll(target.variants);
            }
            return new LocaleBase((mask & 8) != 0 || "und".equals(value.language) ? target.language : value.language,
                    (mask & 4) != 0 || value.script.length() == 0 ? target.script : value.script,
                    (mask & 2) != 0 || value.region.length() == 0 ? target.region : value.region, variants);
        }
    }
}
