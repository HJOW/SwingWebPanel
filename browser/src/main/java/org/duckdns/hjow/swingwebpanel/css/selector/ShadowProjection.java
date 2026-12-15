package org.duckdns.hjow.swingwebpanel.css.selector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.css.syntax.CssEscape;

/** Parsed arguments for a shadow selector that styles another element. / 다른 요소의 스타일을 지정하는 섀도 선택자의 인수. */
public final class ShadowProjection {
    /** Compound selector argument of slotted, or null for part. / slotted의 복합 선택자 인수 또는 part의 null. */
    private final SelectorList slotted;
    /** Names an exposed part must have. / 노출된 파트가 가져야 하는 이름. */
    private final List<String> partNames;

    /** Creates a slotted or part projection. / slotted 또는 part 대상을 만든다. */
    ShadowProjection(SelectorList slotted, List<String> parts) {
        this.slotted = slotted;
        this.partNames = parts == null ? Collections.<String>emptyList() : Collections.unmodifiableList(new ArrayList<String>(parts));
    }

    /** Returns the selector of the assigned element, or null for part. / 배정된 요소의 선택자 또는 part의 null을 반환한다. */
    public SelectorList getSlotted() { return slotted; }

    /** Returns the names required of a part. / 파트에 요구하는 이름을 반환한다. */
    public List<String> getPartNames() { return partNames; }

    /** Returns the pseudo-element specificity and the specificity of a slotted argument. / 의사 요소 및 slotted 인수의 구체성을 반환한다. */
    long specificity() { return SimpleSelector.SPEC_TYPE + (slotted == null ? 0 : slotted.maxSpecificity()); }

    /** Serializes the projection for CSSOM. / CSSOM용으로 선택자를 직렬화한다. */
    String toCssText() {
        if (slotted != null) {
            return "::slotted(" + slotted.toCssText() + ")";
        }
        StringBuilder text = new StringBuilder("::part(");
        // 파트 이름을 식별자로 이스케이프하고 공백으로 구분한다.
        for (int i = 0; i < partNames.size(); i++) {
            if (i > 0) {
                text.append(' ');
            }
            text.append(CssEscape.ident(partNames.get(i)));
        }
        return text.append(')').toString();
    }
}
