package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Resolves the default display visibility of PDF optional content. / PDF 선택적 콘텐츠의 기본 표시 여부를 판단한다. */
final class PdfOptionalContent {

    /** Rendering event used to select automatic usage rules. / 자동 용도 규칙을 선택하는 그리기 이벤트. */
    enum Event {
        /** Interactive viewing. / 화면 보기. */
        VIEW("View"),
        /** Printing a viewed page. / 보고 있는 쪽 인쇄. */
        PRINT("Print"),
        /** Exporting a viewed page. / 보고 있는 쪽 내보내기. */
        EXPORT("Export");

        /** Case-sensitive PDF event name. / 대소문자를 구분하는 PDF 이벤트 이름. */
        final String name;

        /** Assigns the corresponding PDF name. / 대응하는 PDF 이름을 지정한다.
         * @param name name in the AS dictionary / AS 사전의 이름
         */
        Event(String name) {
            this.name = name;
        }
    }

    /** Largest number of groups or members processed in one list. / 그룹 또는 멤버 목록 하나에서 처리할 최대 개수. */
    private static final int MAX_GROUPS = 4096;
    /** Maximum nested expressions on a single evaluation path. / 하나의 평가 경로에서 허용하는 최대 식 중첩 깊이. */
    private static final int MAX_DEPTH = 32;
    /** Total operand and membership budget for one page. / 한 쪽의 피연산자와 멤버십 작업 한도. */
    private static final int MAX_EVALUATIONS = 262144;

    /** Source PDF file for references in the optional content dictionaries. / 선택적 콘텐츠 사전의 참조를 읽을 원본 PDF 파일. */
    private final PdfFile file;
    /** Whether the catalog declares optional content. / 카탈로그가 선택적 콘텐츠를 선언했는지 여부. */
    private final boolean configured;
    /** View-compatible groups and their states, indexed by number and generation. / 번호와 세대로 찾는 보기 용도 그룹 및 상태. */
    private final Map<Long, Boolean> groups = new HashMap<Long, Boolean>();
    /** Remaining evaluation work across marks and forms on the page. / 쪽의 표시 구역과 폼이 공유하는 남은 평가 작업량. */
    private int remaining = MAX_EVALUATIONS;

    /** Loads the configuration and automatic usage for one rendering context. / 한 그리기 문맥의 설정과 자동 용도를 읽는다.
     * @param file open source document / 열린 원본 문서
     * @param properties entry in the document catalog / 문서 카탈로그의 항목
     * @param zoom page view scale / 쪽 보기 배율
     * @param locale viewer locale / 뷰어 로케일
     * @param event active rendering event / 현재 그리기 이벤트
     * @throws IOException on invalid references or configuration / 참조 또는 설정 오류 시
     */
    PdfOptionalContent(PdfFile file, PdfObject properties, double zoom, Locale locale, Event event) throws IOException {
        this.file = file;
        PdfObject resolved = file.resolve(properties);
        configured = !PdfCatalog.missing(resolved);
        if (!configured) {
            return;
        }
        Map<String, PdfObject> entries = PdfCatalog.dictionary(resolved, "OCProperties");
        Map<String, PdfObject> defaults = dictionary(entries.get("D"), "optional content configuration");
        Set<String> intent = intents(defaults.get("Intent"));
        String base = name(file.resolve(defaults.get("BaseState")), "ON");
        if (!"ON".equals(base) && !"OFF".equals(base) && !"Unchanged".equals(base)) {
            throw PdfLexer.error("Invalid PDF optional content BaseState", 0);
        }
        Boolean initial = Boolean.valueOf(!"OFF".equals(base));
        // 명부의 간접 그룹을 확인한 다음 현재 설정과 용도가 맞는 그룹을 보관한다.
        for (PdfObject group : array(entries.get("OCGs"), "optional content groups")) {
            if (PdfCatalog.missing(group)) {
                continue;
            }
            if (group.type != PdfObject.Type.REFERENCE) {
                throw PdfLexer.error("Expected an indirect PDF optional content group", 0);
            }
            PdfObject value = file.resolve(group);
            if (PdfCatalog.missing(value)) {
                continue;
            }
            Map<String, PdfObject> dictionary = PdfCatalog.dictionary(value, "optional content group");
            if (!"OCG".equals(name(file.resolve(dictionary.get("Type")), ""))) {
                throw PdfLexer.error("Expected PDF /Type /OCG", 0);
            }
            Set<String> groupIntent = intents(dictionary.get("Intent"));
            if (!groupIntent.isEmpty() && (intent.contains("All") || !Collections.disjoint(intent, groupIntent))) {
                groups.put(key(group.reference()), initial);
            }
        }
        applyOverrides(defaults.get("ON"), Boolean.TRUE);
        applyOverrides(defaults.get("OFF"), Boolean.FALSE);
        List<PdfObject> applications = array(defaults.get("AS"), "optional content usage applications");
        if (!applications.isEmpty() && !groups.isEmpty()) {
            Usage usage = new Usage(zoom, locale);
            usage.apply(applications, Event.VIEW);
            if (event != Event.VIEW) {
                usage.apply(applications, event);
            }
        }
    }

    /** Evaluates usage dictionaries in one render context. / 그리기 문맥 하나에서 용도 사전을 평가한다. */
    private final class Usage {
        /** Magnification requested for view. / 보기에 요청한 배율. */
        private final double zoom;
        /** Normalized preferred viewer language tag. / 정규화한 뷰어 기본 언어 태그. */
        private final String languageTag;
        /** Primary subtag of the viewer language. / 뷰어 언어의 주 언어 부태그. */
        private final String primaryLanguage;

        /** Captures settings that may differ per render. / 렌더링마다 다를 수 있는 설정을 보관한다.
         * @param zoom requested view scale / 요청한 보기 배율
         * @param locale viewer locale / 뷰어 로케일
         */
        Usage(double zoom, Locale locale) {
            this.zoom = zoom;
            languageTag = language(locale.toString());
            primaryLanguage = primary(languageTag);
        }

        /** Combines recommended states across all application dictionaries of an event. / 이벤트에 해당하는 용도 사전 전체의 권장 상태를 합친다.
         * @param applications default configuration AS entries / 기본 설정의 AS 항목
         * @param event event to apply / 적용할 이벤트
         * @throws IOException on invalid usage or exceeded limits / 용도 오류 또는 한도 초과 시
         */
        void apply(List<PdfObject> applications, Event event) throws IOException {
            Map<Long, Boolean> decisions = new HashMap<Long, Boolean>();
            // 같은 이벤트 안에서 하나의 규칙이라도 OFF를 권장하면 그 그룹을 끈다.
            for (PdfObject application : applications) {
                charge();
                Map<String, PdfObject> rule = dictionary(application, "optional content usage application");
                if (event.name.equals(name(file.resolve(rule.get("Event")), ""))) {
                    applyRule(rule, decisions);
                }
            }
            groups.putAll(decisions);
        }

        /** Evaluates a rule after determining whether any of its groups exactly match the viewer language. / 그룹 중 뷰어 언어와 정확히 일치하는지 확인한 뒤 규칙을 평가한다.
         * @param rule usage application dictionary / 용도 적용 사전
         * @param decisions cumulative decisions for this event / 이벤트에 대해 누적한 결정
         * @throws IOException on invalid rule or group usage / 규칙 또는 그룹 용도 오류 시
         */
        private void applyRule(Map<String, PdfObject> rule, Map<Long, Boolean> decisions) throws IOException {
            List<PdfObject> categories = array(rule.get("Category"), "optional content usage categories");
            Set<String> names = new HashSet<String>();
            // 한 규칙에서 같은 조건을 여러 번 평가하지 않도록 범주 이름을 모은다.
            for (PdfObject category : categories) {
                names.add(name(file.resolve(category), ""));
            }
            Map<Long, Recommendation> recommendations = new HashMap<Long, Recommendation>();
            boolean exact = false;
            // 각 그룹의 권장 상태와 언어 일치 정도를 읽어 정확한 일치가 있는지 먼저 확인한다.
            for (PdfObject group : array(rule.get("OCGs"), "optional content usage groups")) {
                charge();
                if (groupState(group) == null) {
                    continue;
                }
                Map<String, PdfObject> ocg = dictionary(group, "optional content group");
                Map<String, PdfObject> usage = dictionary(ocg.get("Usage"), "optional content usage");
                Recommendation next = recommendation(usage, names);
                if (next.state != null || next.language != LanguageMatch.NONE) {
                    recommendations.put(key(group.reference()), next);
                    exact |= next.language == LanguageMatch.EXACT;
                }
            }
            // 정확한 언어가 있으면 부분 일치는 끄고, 나머지 범주의 OFF 결정도 유지한다.
            for (Map.Entry<Long, Recommendation> entry : recommendations.entrySet()) {
                Recommendation value = entry.getValue();
                boolean enable = !Boolean.FALSE.equals(value.state) && value.language.allows(exact);
                if (!Boolean.FALSE.equals(decisions.get(entry.getKey()))) {
                    decisions.put(entry.getKey(), Boolean.valueOf(enable));
                }
            }
        }

        /** Computes independent language and non-language recommendations for a group. / 그룹의 언어 조건과 다른 조건의 권장 결과를 각각 계산한다.
         * @param usage group's usage dictionary / 그룹 용도 사전
         * @param categories usage category names from the application / 용도 설정의 범주 이름
         * @return accumulated recommendations for one group / 그룹 하나의 누적 권장 결과
         * @throws IOException if usage values are invalid / 용도 값이 잘못되었을 때
         */
        private Recommendation recommendation(Map<String, PdfObject> usage, Set<String> categories) throws IOException {
            Recommendation result = new Recommendation();
            // 정의한 범주 중 이 그룹에 해당하는 사전만 읽는다.
            for (String category : categories) {
                charge();
                Map<String, PdfObject> parameters = dictionary(usage.get(category), "optional content " + category);
                if (parameters.isEmpty()) {
                    continue;
                }
                if ("Language".equals(category)) {
                    result.language = matchLanguage(parameters);
                } else {
                    Boolean state = categoryState(category, parameters);
                    if (state != null && !Boolean.FALSE.equals(result.state)) {
                        result.state = state;
                    }
                }
            }
            return result;
        }

        /** Applies a non-language usage rule supported by the viewer. / 뷰어가 지원하는 언어 외 용도 규칙을 적용한다.
         * @param category usage dictionary category / 용도 사전 범주
         * @param parameters category values / 범주 값
         * @return recommendation or null for a descriptive category / 권장 상태 또는 설명용 범주이면 null
         * @throws IOException if the rule is malformed / 규칙이 잘못되었을 때
         */
        private Boolean categoryState(String category, Map<String, PdfObject> parameters) throws IOException {
            if ("Zoom".equals(category)) {
                double minimum = zoomBound(parameters.get("min"), 0);
                double maximum = zoomBound(parameters.get("max"), Double.POSITIVE_INFINITY);
                return Boolean.valueOf(minimum <= zoom && zoom < maximum);
            }
            if ("View".equals(category) || "Print".equals(category) || "Export".equals(category)) {
                return state(parameters.get(category + "State"));
            }
            if ("User".equals(category)) {
                // 뷰어 호출자에게서 이름이나 소속 정보를 받지 않으므로 일치하는 사용자 식별자가 없다.
                return Boolean.FALSE;
            }
            return null;
        }

        /** Compares one usage language against the viewer language. / 용도 언어 하나를 뷰어 언어와 대조한다.
         * @param parameters language usage dictionary / 언어 용도 사전
         * @return exact, preferred partial or rejected match / 정확, 우선 부분 또는 불일치 여부
         * @throws IOException if a character string or preference is invalid / 문자열 또는 우선 항목 오류 시
         */
        private LanguageMatch matchLanguage(Map<String, PdfObject> parameters) throws IOException {
            PdfObject lang = file.resolve(parameters.get("Lang"));
            if (lang == null || lang.type != PdfObject.Type.STRING) {
                throw PdfLexer.error("Expected a PDF optional content language string", 0);
            }
            String tag = language(PdfDocEncoding.text(lang.stringBytes()));
            if (!tag.isEmpty() && tag.equals(languageTag)) {
                return LanguageMatch.EXACT;
            }
            if (!tag.isEmpty() && primary(tag).equals(primaryLanguage)
                    && Boolean.TRUE.equals(state(parameters.get("Preferred")))) {
                return LanguageMatch.PREFERRED;
            }
            return LanguageMatch.REJECTED;
        }
    }

    /** Language comparison outcome of a group in one rule. / 한 규칙에서 그룹의 언어 비교 결과. */
    private enum LanguageMatch {
        /** Group does not specify a language preference. / 그룹에 언어 조건이 없다. */
        NONE,
        /** Language and locale match. / 언어와 로케일이 일치한다. */
        EXACT,
        /** Language matches and the document marks the group preferred. / 언어가 일치하고 문서가 우선으로 지정했다. */
        PREFERRED,
        /** Group does not match the current preferences. / 현재 언어 조건과 일치하지 않는다. */
        REJECTED;

        /** Evaluates the comparison once all exact matches are known. / 정확히 일치하는 항목 전체를 확인한 뒤 비교 결과를 평가한다.
         * @param exactExists whether any group precisely matches / 정확하게 일치하는 그룹이 있는지 여부
         * @return true if this language condition allows the group / 이 언어 조건에서 그룹을 표시하면 true
         */
        boolean allows(boolean exactExists) {
            return this == NONE || this == EXACT || (this == PREFERRED && !exactExists);
        }
    }

    /** Independent language and other recommendations for a group. / 한 그룹의 언어 조건과 다른 조건에 대한 독립 권장 상태. */
    private static final class Recommendation {
        /** Combined non-language state, or null if none applies. / 종합한 언어 외의 상태 또는 적용 항목이 없으면 null. */
        Boolean state;
        /** Language result evaluated once other exact matches are known. / 다른 정확 일치 항목을 확인한 뒤 평가하는 언어 결과. */
        LanguageMatch language = LanguageMatch.NONE;
    }

    /** Reads an inclusive minimum or exclusive maximum magnification. / 포함하는 최소 배율 또는 제외하는 최대 배율을 읽는다.
     * @param field optional numeric field / 선택 숫자 필드
     * @param fallback default bound / 기본 한도
     * @return actual or default bound / 실제 또는 기본 한도
     * @throws IOException on invalid zoom values / 배율 값 오류 시
     */
    private double zoomBound(PdfObject field, double fallback) throws IOException {
        PdfObject value = file.resolve(field);
        if (PdfCatalog.missing(value)) {
            return fallback;
        }
        if (value.type != PdfObject.Type.INTEGER && value.type != PdfObject.Type.REAL) {
            throw PdfLexer.error("Invalid PDF optional content magnification", 0);
        }
        return value.numberValue();
    }

    /** Resolves a usage state name. / 용도의 상태 이름을 해석한다.
     * @param field optional state / 선택 상태
     * @return specified recommendation or null if absent / 지정한 권장 상태 또는 생략하면 null
     * @throws IOException if the value is neither ON nor OFF / 값이 ON 또는 OFF가 아닐 때
     */
    private Boolean state(PdfObject field) throws IOException {
        String value = name(file.resolve(field), "");
        if (value.isEmpty()) {
            return null;
        }
        if ("ON".equals(value)) {
            return Boolean.TRUE;
        }
        if ("OFF".equals(value)) {
            return Boolean.FALSE;
        }
        throw PdfLexer.error("Invalid PDF optional content usage state", 0);
    }

    /** Normalizes separators, case and the Java 6 legacy language aliases. / 구분자, 대소문자와 Java 6의 구형 언어 별칭을 정리한다.
     * @param language original language tag / 원래 언어 태그
     * @return normalized language tag / 정규화한 언어 태그
     */
    private static String language(String language) {
        String normalized = language.replace('_', '-').toLowerCase(Locale.ENGLISH);
        String primary = primary(normalized);
        if ("iw".equals(primary)) {
            return "he" + normalized.substring(2);
        } else if ("in".equals(primary)) {
            return "id" + normalized.substring(2);
        } else if ("ji".equals(primary)) {
            return "yi" + normalized.substring(2);
        }
        return normalized;
    }

    /** Retrieves the primary language subtag. / 주 언어 부태그를 얻는다.
     * @param language normalized language tag / 정규화한 언어 태그
     * @return primary subtag / 주 언어 부태그
     */
    private static String primary(String language) {
        int separator = language.indexOf('-');
        return separator < 0 ? language : language.substring(0, separator);
    }

    /** Determines whether a marked-content property or object OC entry allows painting. / 표시 콘텐츠 속성이나 객체 OC 항목에 따라 그려도 되는지 판단한다.
     * @param property group reference or membership dictionary / 그룹 참조 또는 멤버십 사전
     * @return true to display the content / 콘텐츠를 표시하면 true
     * @throws IOException on a malformed or oversized visibility expression / 가시성 식 오류 또는 한도 초과 시
     */
    boolean visible(PdfObject property) throws IOException {
        if (!configured || PdfCatalog.missing(property)) {
            return true;
        }
        charge();
        Boolean directGroup = groupState(property);
        if (directGroup != null) {
            return directGroup.booleanValue();
        }
        PdfObject object = file.resolve(property);
        // OC 태그는 다른 마크업에도 사용될 수 있으므로 멤버십 사전만 추가로 검사한다.
        if (PdfCatalog.missing(object) || object.type != PdfObject.Type.DICTIONARY) {
            return true;
        }
        PdfObject type = file.resolve(object.entries().get("Type"));
        if (type == null || type.type != PdfObject.Type.NAME || !"OCMD".equals(type.name())) {
            return true;
        }
        PdfObject visibility = file.resolve(object.entries().get("VE"));
        if (!PdfCatalog.missing(visibility)) {
            Boolean result = expression(array(visibility, "visibility expression"), new HashSet<Long>(), 0);
            return result == null || result.booleanValue();
        }
        return membership(object.entries());
    }

    /** Evaluates a visibility array with path-based cycle detection. / 현재 경로의 순환을 확인하며 가시성 배열을 평가한다.
     * @param terms resolved visibility array terms / 해석한 가시성 배열 항목
     * @param visited indirect expressions on the current path / 현재 경로에 있는 간접 식
     * @param depth current expression depth / 현재 식 깊이
     * @return result, or null if no group applies / 평가 결과 또는 적용할 그룹이 없으면 null
     * @throws IOException on malformed terms or exceeded work limits / 항목 오류 또는 작업 한도 초과 시
     */
    private Boolean expression(List<PdfObject> terms, Set<Long> visited, int depth) throws IOException {
        if (depth == MAX_DEPTH) {
            throw PdfLexer.limit("PDF visibility expression nesting exceeds its budget", 0);
        }
        if (terms.size() < 2) {
            throw PdfLexer.error("Incomplete PDF visibility expression", 0);
        }
        String operator = name(file.resolve(terms.get(0)), "");
        boolean not = "Not".equals(operator);
        boolean and = "And".equals(operator);
        if ((not && terms.size() != 2) || (!not && !and && !"Or".equals(operator))) {
            throw PdfLexer.error("Invalid PDF visibility expression operator", 0);
        }
        Boolean result = null;
        // 단락 평가를 피하여 가시성과 무관한 가지에서도 잘못된 순환을 확인한다.
        for (int i = 1; i < terms.size(); i++) {
            Boolean term = expressionOperand(terms.get(i), visited, depth);
            if (term == null) {
                continue;
            }
            if (not) {
                result = Boolean.valueOf(!term.booleanValue());
            } else if (result == null) {
                result = term;
            } else {
                result = Boolean.valueOf(and ? result.booleanValue() && term.booleanValue()
                        : result.booleanValue() || term.booleanValue());
            }
        }
        return result;
    }

    /** Resolves one group or nested expression, preserving the original group identity. / 그룹 식별자를 보존하면서 그룹 또는 중첩 식 하나를 해석한다.
     * @param value original expression operand / 원래 식 피연산자
     * @param visited indirect expressions on the active branch / 현재 분기의 간접 식
     * @param depth current expression depth / 현재 식 깊이
     * @return boolean result or null for an inapplicable group / 불리언 결과 또는 적용 대상이 아니면 null
     * @throws IOException on a malformed or cyclic expression / 식 오류 또는 순환 시
     */
    private Boolean expressionOperand(PdfObject value, Set<Long> visited, int depth) throws IOException {
        charge();
        Boolean group = groupState(value);
        if (group != null) {
            return group;
        }
        PdfObject resolved = file.resolve(value);
        if (PdfCatalog.missing(resolved) || resolved.type == PdfObject.Type.DICTIONARY
                && "OCG".equals(name(file.resolve(resolved.entries().get("Type")), ""))) {
            return null;
        }
        Long reference = value.type == PdfObject.Type.REFERENCE ? key(value.reference()) : null;
        if (reference != null && !visited.add(reference)) {
            throw PdfLexer.error("Cyclic PDF visibility expression", 0);
        }
        try {
            return expression(array(resolved, "nested visibility expression"), visited, depth + 1);
        } finally {
            if (reference != null) {
                visited.remove(reference);
            }
        }
    }

    /** Applies one of the four membership policies to groups that affect visibility. / 가시성에 영향을 주는 그룹에 멤버십 정책 하나를 적용한다.
     * @param entries membership dictionary entries / 멤버십 사전 항목
     * @return whether the associated content is visible / 관련 콘텐츠가 보이는지 여부
     * @throws IOException on invalid groups or policy / 그룹 또는 정책 오류 시
     */
    private boolean membership(Map<String, PdfObject> entries) throws IOException {
        PdfObject members = entries.get("OCGs");
        PdfObject resolved = file.resolve(members);
        if (PdfCatalog.missing(resolved)) {
            return true;
        }
        List<PdfObject> list = resolved.type == PdfObject.Type.ARRAY ? array(resolved, "membership groups")
                : Collections.singletonList(members);
        boolean on = false;
        boolean off = false;
        // 삭제·널 참조와 현재 Intent에 적용되지 않는 그룹은 가시성을 바꾸지 않는다.
        for (PdfObject member : list) {
            charge();
            Boolean state = groupState(member);
            if (Boolean.TRUE.equals(state)) {
                on = true;
            } else if (Boolean.FALSE.equals(state)) {
                off = true;
            }
        }
        if (!on && !off) {
            return true;
        }
        String policy = name(file.resolve(entries.get("P")), "AnyOn");
        if ("AllOn".equals(policy)) {
            return !off;
        } else if ("AnyOn".equals(policy)) {
            return on;
        } else if ("AnyOff".equals(policy)) {
            return off;
        } else if ("AllOff".equals(policy)) {
            return !on;
        }
        throw PdfLexer.error("Invalid PDF optional content visibility policy", 0);
    }

    /** Updates states of applicable groups named in the default ON or OFF array. / 기본 ON 또는 OFF 배열에서 적용할 그룹의 상태를 변경한다.
     * @param entries array of group references / 그룹 참조 배열
     * @param state requested state / 요청한 상태
     * @throws IOException if the override list is invalid / 덮어쓸 목록이 잘못되었을 때
     */
    private void applyOverrides(PdfObject entries, Boolean state) throws IOException {
        // 기본 그룹 목록과 세대 번호까지 일치하는 덮어쓰기만 반영한다.
        for (PdfObject entry : array(entries, "optional content group overrides")) {
            if (groupState(entry) != null) {
                groups.put(key(entry.reference()), state);
            }
        }
    }

    /** Reads the intent list, using View for an omitted field. / 용도 목록을 읽고 생략한 항목에는 View를 사용한다.
     * @param field optional intent name or array / 생략할 수 있는 용도 이름 또는 배열
     * @return set of intent names / 용도 이름의 집합
     * @throws IOException if the field is malformed / 항목이 잘못되었을 때
     */
    private Set<String> intents(PdfObject field) throws IOException {
        PdfObject value = file.resolve(field);
        if (PdfCatalog.missing(value) || value.type == PdfObject.Type.NAME) {
            return Collections.singleton(name(value, "View"));
        }
        Set<String> result = new HashSet<String>();
        // 간접 이름 항목을 포함한 그룹의 용도 값을 읽는다.
        for (PdfObject item : array(value, "optional content intents")) {
            result.add(name(file.resolve(item), "View"));
        }
        return result;
    }

    /** Reads a bounded optional array. / 크기에 한도가 있는 선택 배열을 읽는다.
     * @param field source PDF value / 원본 PDF 값
     * @param label diagnostic name / 진단용 이름
     * @return array entries or an empty list / 배열 항목 또는 빈 목록
     * @throws IOException for unreadable, non-array or overly large values / 참조 오류, 배열이 아닌 값 또는 크기 초과 시
     */
    private List<PdfObject> array(PdfObject field, String label) throws IOException {
        PdfObject value = file.resolve(field);
        if (PdfCatalog.missing(value)) {
            return Collections.emptyList();
        }
        if (value.type != PdfObject.Type.ARRAY) {
            throw PdfLexer.error("Expected PDF array for " + label, 0);
        }
        if (value.items().size() > MAX_GROUPS) {
            throw PdfLexer.limit("PDF " + label + " exceeds its entry limit", 0);
        }
        return value.items();
    }

    /** Resolves an optional configuration dictionary. / 선택 설정 사전의 참조를 해석한다.
     * @param field source PDF value / 원본 PDF 값
     * @param label diagnostic name / 진단용 이름
     * @return dictionary or an empty map / 사전 또는 빈 맵
     * @throws IOException if the field is unreadable or not a dictionary / 항목을 읽을 수 없거나 사전이 아닐 때
     */
    private Map<String, PdfObject> dictionary(PdfObject field, String label) throws IOException {
        PdfObject value = file.resolve(field);
        return PdfCatalog.missing(value) ? Collections.<String, PdfObject>emptyMap() : PdfCatalog.dictionary(value, label);
    }

    /** Reads a PDF name whose absence has a defined default. / 누락 시 기본값이 정해진 PDF 이름을 읽는다.
     * @param value resolved source value / 해석한 원본 값
     * @param fallback default value / 기본값
     * @return actual or default name / 실제 또는 기본 이름
     * @throws PdfException if a field has the wrong type / 항목의 종류가 잘못되었을 때
     */
    private static String name(PdfObject value, String fallback) throws PdfException {
        if (PdfCatalog.missing(value)) {
            return fallback;
        }
        if (value.type != PdfObject.Type.NAME) {
            throw PdfLexer.error("Expected PDF optional content name", 0);
        }
        return value.name();
    }

    /** Looks up the configured state of one indirect group. / 간접 그룹 하나의 설정 상태를 찾는다.
     * @param value group reference / 그룹 참조
     * @return visible state or null if the reference does not apply / 표시 여부 또는 참조가 적용되지 않으면 null
     */
    private Boolean groupState(PdfObject value) {
        return value != null && value.type == PdfObject.Type.REFERENCE ? groups.get(key(value.reference())) : null;
    }

    /** Packs a reference without losing its generation. / 세대 번호를 보존하면서 참조를 정수 하나로 묶는다.
     * @param reference object identity / 객체 식별자
     * @return combined object number and generation / 합친 객체 번호와 세대 번호
     */
    private static Long key(PdfObject.Reference reference) {
        return Long.valueOf(((long) reference.number << 16) | reference.generation);
    }

    /** Charges a visibility decision to the page and honors cancellation. / 쪽 예산에서 가시성 판단을 차감하고 중단을 확인한다.
     * @throws IOException on cancellation or budget exhaustion / 중단 또는 예산 초과 시
     */
    private void charge() throws IOException {
        PdfInput.checkInterrupted();
        if (--remaining < 0) {
            throw PdfLexer.limit("PDF optional content evaluation exceeds its budget", 0);
        }
    }
}
