package org.duckdns.hjow.swingwebpanel.pdf;

import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Resolves the default display visibility of PDF optional content. / PDF 선택적 콘텐츠의 기본 표시 여부를 판단한다. */
final class PdfOptionalContent {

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

    /** Loads the viewing configuration for a page render. / 쪽을 그릴 때 사용하는 보기 설정을 읽는다.
     * @param file open source document / 열린 원본 문서
     * @param properties entry in the document catalog / 문서 카탈로그의 항목
     * @throws IOException on invalid references or configuration / 참조 또는 설정 오류 시
     */
    PdfOptionalContent(PdfFile file, PdfObject properties) throws IOException {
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
