package org.duckdns.hjow.swingwebpanel.js.ast;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The slot layout of one static scope (plan item P66-03): the names that the environment of the scope declares, each with a
 * fixed slot number. A layout is created while parsing and never changes, so one layout is shared by every environment created
 * for the scope, in every realm and thread.
 * <p>
 * 정적 스코프 하나의 칸 배치(계획 항목 P66-03): 스코프의 환경이 선언하는 이름과 이름마다의 고정 칸 번호. 배치는 파싱할 때 만들고 바꾸지
 * 않으므로 그 스코프에 만드는 모든 환경이 모든 realm 과 스레드에서 하나를 함께 쓴다.
 */
public final class ScopeLayout {

    /**
     * The names in slot order.
     * <p>
     * 칸 순서의 이름.
     */
    private final String[] names;

    /**
     * Slot number of each name.
     * <p>
     * 이름마다의 칸 번호.
     */
    private final Map<String, Integer> index;

    /**
     * Creates a layout.
     * <p>
     * 배치를 만든다.
     *
     * @param names the names; later duplicates of a name are ignored / 이름. 뒤에 다시 나온 같은 이름은 무시한다
     */
    public ScopeLayout(List<String> names) {
        Map<String, Integer> map = new HashMap<String, Integer>(names.size() * 2);
        int n = 0;
        String[] unique = new String[names.size()];
        // 처음 나온 순서대로 칸 번호를 준다.
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            if (!map.containsKey(name)) {
                map.put(name, Integer.valueOf(n));
                unique[n++] = name;
            }
        }
        String[] exact = new String[n];
        System.arraycopy(unique, 0, exact, 0, n);
        this.names = exact;
        this.index = map;
    }

    /**
     * Returns the number of slots.
     * <p>
     * 칸의 수를 반환한다.
     *
     * @return the size / 크기
     */
    public int size() {
        return names.length;
    }

    /**
     * Returns the slot of a name.
     * <p>
     * 이름의 칸 번호를 반환한다.
     *
     * @param name the name / 이름
     * @return the slot, or -1 if the layout does not have the name / 칸 번호. 배치에 없으면 -1
     */
    public int indexOf(String name) {
        Integer i = index.get(name);
        return i == null ? -1 : i.intValue();
    }

    /**
     * Returns the name of a slot.
     * <p>
     * 칸의 이름을 반환한다.
     *
     * @param slot the slot number / 칸 번호
     * @return the name / 이름
     */
    public String nameAt(int slot) {
        return names[slot];
    }

    /**
     * Returns the names, for diagnostics and tests.
     * <p>
     * 진단과 시험용으로 이름들을 반환한다.
     *
     * @return the text such as <code>[a, b]</code> / <code>[a, b]</code> 같은 문자열
     */
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder("[");
        // 칸 순서대로 이름을 이어 붙인다.
        for (int i = 0; i < names.length; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(names[i]);
        }
        return sb.append(']').toString();
    }
}
