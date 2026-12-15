package org.duckdns.hjow.swingwebpanel.css.selector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A compound selector: a sequence of simple selectors that must all match the same element (for example <code>a.link#top:hover</code>),
 * optionally ending in a pseudo-element.
 * <p>
 * 복합 선택자: 같은 요소에 모두 일치해야 하는 단순 선택자의 나열(예: <code>a.link#top:hover</code>). 끝에 의사 요소가 올 수 있다.
 */
public final class CompoundSelector {

    /** The simple selectors in source order. / 소스 순서의 단순 선택자. */
    private final List<SimpleSelector> simples;

    /** Lower-case pseudo-element path without leading colons, or null. / 앞의 콜론을 뺀 소문자 의사 요소 경로. 없으면 null. */
    private final String pseudoElement;

    /** Pseudo-classes that qualify the details content slot rather than its host. / 호스트 대신 details 내용 슬롯을 한정하는 의사 클래스. */
    private final List<SimpleSelector> slotQualifiers;

    /** Shadow selector projection or null for an ordinary selector. / 섀도 선택자의 대상 지정 또는 일반 선택자의 null. */
    private final ShadowProjection projection;

    /** Pseudo-classes tested against the projected part element. / 지정된 파트 요소에서 평가할 의사 클래스. */
    private final List<SimpleSelector> partQualifiers;

    /**
     * Creates a compound selector.
     * <p>
     * 복합 선택자를 만든다.
     *
     * @param simples       simple selectors / 단순 선택자
     * @param pseudoElement pseudo-element name or null / 의사 요소 이름 또는 null
     */
    public CompoundSelector(List<SimpleSelector> simples, String pseudoElement) {
        this(simples, pseudoElement, Collections.<SimpleSelector>emptyList());
    }

    /** Creates a compound selector with optional qualifiers on the details slot. / details 슬롯의 선택적 한정을 포함한 복합 선택자를 만든다.
     * @param simples simple selectors on the originating element / 기원 요소의 단순 선택자
     * @param pseudoElement pseudo-element path or null / 의사 요소 경로 또는 null
     * @param slotQualifiers pseudo-classes on the slot / 슬롯의 의사 클래스 */
    CompoundSelector(List<SimpleSelector> simples, String pseudoElement, List<SimpleSelector> slotQualifiers) {
        this(simples, pseudoElement, slotQualifiers, null, null);
    }

    /** Creates a compound selector with tree-crossing projection. / 트리 경계를 넘는 섀도 대상을 가진 복합 선택자를 만든다. */
    CompoundSelector(List<SimpleSelector> simples, String pseudoElement, List<SimpleSelector> slotQualifiers,
            ShadowProjection projection, List<SimpleSelector> partQualifiers) {
        this.simples = Collections.unmodifiableList(new ArrayList<SimpleSelector>(simples));
        this.pseudoElement = pseudoElement;
        this.slotQualifiers = immutableList(slotQualifiers);
        this.projection = projection;
        this.partQualifiers = immutableList(partQualifiers);
    }

    /** Returns a stable qualifier list. / 고정된 한정 선택자 목록을 반환한다. */
    private static List<SimpleSelector> immutableList(List<SimpleSelector> list) {
        return list == null || list.isEmpty() ? Collections.<SimpleSelector>emptyList()
                : Collections.unmodifiableList(new ArrayList<SimpleSelector>(list));
    }

    /**
     * Returns the simple selectors.
     * <p>
     * 단순 선택자를 반환한다.
     *
     * @return unmodifiable list / 수정할 수 없는 목록
     */
    public List<SimpleSelector> getSimples() {
        return simples;
    }

    /**
     * Returns the pseudo-element.
     * <p>
     * 의사 요소를 반환한다.
     *
     * @return name or null / 이름 또는 null
     */
    public String getPseudoElement() {
        return pseudoElement;
    }

    /** Returns the shadow projection, if any. / 섀도 대상 지정이 있으면 반환한다. */
    public ShadowProjection getProjection() { return projection; }

    /** Returns qualifiers on the projected part. / 지정한 파트의 한정 선택자를 반환한다. */
    List<SimpleSelector> getPartQualifiers() { return partQualifiers; }

    /** Returns the qualifiers of the slot in source order. / 원문 순서대로 슬롯의 한정 선택자를 반환한다.
     * @return unmodifiable list of pseudo-classes / 수정할 수 없는 의사 클래스 목록 */
    List<SimpleSelector> getSlotQualifiers() {
        return slotQualifiers;
    }

    /**
     * Returns the specificity of this compound selector (a pseudo-element counts as a type selector).
     * <p>
     * 이 복합 선택자의 구체성을 반환한다(의사 요소는 타입 선택자로 센다).
     *
     * @return packed specificity / 묶은 구체성
     */
    public long specificity() {
        long s = pseudoElement != null ? SimpleSelector.SPEC_TYPE : 0;
        if (projection != null) {
            s += projection.specificity();
        }
        // 연쇄의 생성 자식도 다른 의사 요소와 같이 타입 구체성 하나를 더한다.
        if (pseudoElement != null && pseudoElement.indexOf("::") >= 0) {
            s += SimpleSelector.SPEC_TYPE;
        }
        // 단순 선택자의 구체성을 모두 더한다.
        for (int i = 0; i < simples.size(); i++) {
            s += simples.get(i).specificity();
        }
        // 슬롯을 한정한 의사 클래스도 본 선택자의 구체성에 더한다.
        for (SimpleSelector qualifier : slotQualifiers) {
            s += qualifier.specificity();
        }
        // 파트를 한정한 의사 클래스도 구체성에 포함한다.
        for (SimpleSelector qualifier : partQualifiers) {
            s += qualifier.specificity();
        }
        return s;
    }

    /**
     * Serializes the compound selector.
     * <p>
     * 복합 선택자를 직렬화한다.
     *
     * @return text / 문자열
     */
    public String toCssText() {
        StringBuilder sb = new StringBuilder();
        // 단순 선택자를 순서대로 이어 쓴다.
        for (int i = 0; i < simples.size(); i++) {
            sb.append(simples.get(i).toCssText());
        }
        if (projection != null) {
            sb.append(projection.toCssText());
            // 파트 뒤에 붙은 상태 의사 클래스를 이어 쓴다.
            for (SimpleSelector qualifier : partQualifiers) {
                sb.append(qualifier.toCssText());
            }
        }
        if (pseudoElement != null) {
            int child = pseudoElement.indexOf("::");
            sb.append("::").append(child < 0 ? pseudoElement : pseudoElement.substring(0, child));
            // 한정 선택자는 호스트가 아닌 슬롯 이름 뒤에 복원한다.
            for (SimpleSelector qualifier : slotQualifiers) {
                sb.append(qualifier.toCssText());
            }
            if (child >= 0) {
                sb.append(pseudoElement.substring(child));
            }
        }
        return sb.toString();
    }
}
