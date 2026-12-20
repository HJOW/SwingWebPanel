package org.duckdns.hjow.swingwebpanel.js.ast;

import java.util.HashMap;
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
     * Layouts with at most this many names search the array; larger ones use a map. Most functions and blocks are this small,
     * and a map per scope costs parse time and memory.
     * <p>
     * 이름이 이 수 이하인 배치는 배열을 검색하고, 더 큰 배치는 맵을 쓴다. 대부분의 함수와 블록은 이렇게 작고, 스코프마다 맵을 두면 파싱
     * 시간과 메모리가 든다.
     */
    private static final int LINEAR_LIMIT = 8;

    /**
     * The names in slot order.
     * <p>
     * 칸 순서의 이름.
     */
    private final String[] names;

    /**
     * Slot number of each name, or null for small layouts.
     * <p>
     * 이름마다의 칸 번호. 작은 배치는 null.
     */
    private final Map<String, Integer> index;

    /**
     * The last reference created for each slot, reused by identifiers at the same depth while parsing.
     * <p>
     * 칸마다 마지막으로 만든 참조. 파싱할 때 같은 깊이의 식별자가 다시 쓴다.
     */
    private ScopeRef[] refs;

    /**
     * Creates a layout.
     * <p>
     * 배치를 만든다.
     *
     * @param names the names; later duplicates of a name are ignored / 이름. 뒤에 다시 나온 같은 이름은 무시한다
     * @param count the number of valid entries of the array / 배열에서 유효한 항목 수
     */
    public ScopeLayout(String[] names, int count) {
        String[] unique = new String[count];
        Map<String, Integer> map = count > LINEAR_LIMIT ? new HashMap<String, Integer>(count * 2) : null;
        int n = 0;
        // 처음 나온 순서대로 칸 번호를 준다.
        for (int i = 0; i < count; i++) {
            String name = names[i];
            if (map != null ? !map.containsKey(name) : indexIn(unique, n, name) < 0) {
                if (map != null) {
                    map.put(name, Integer.valueOf(n));
                }
                unique[n++] = name;
            }
        }
        if (n != count) {
            String[] exact = new String[n];
            System.arraycopy(unique, 0, exact, 0, n);
            unique = exact;
        }
        this.names = unique;
        this.index = map;
    }

    /**
     * Searches the first entries of an array.
     * <p>
     * 배열의 앞 항목들에서 검색한다.
     *
     * @param array the array / 배열
     * @param count the number of entries / 항목 수
     * @param name  the name / 이름
     * @return the position or -1 / 위치 또는 -1
     */
    private static int indexIn(String[] array, int count, String name) {
        // 앞에서부터 같은 이름을 찾는다.
        for (int i = 0; i < count; i++) {
            if (array[i].equals(name)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Returns a reference to a slot at a depth. Used by the parser only, before the layout is shared with other threads.
     * <p>
     * 깊이와 칸의 참조를 반환한다. 배치를 다른 스레드와 함께 쓰기 전의 파서만 사용한다.
     *
     * @param depth the depth / 깊이
     * @param slot  the slot / 칸 번호
     * @return the reference / 참조
     */
    public ScopeRef ref(int depth, int slot) {
        if (refs == null) {
            refs = new ScopeRef[names.length];
        }
        ScopeRef r = refs[slot];
        if (r == null || r.depth != depth) {
            r = new ScopeRef(depth, this, slot);
            refs[slot] = r;
        }
        return r;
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
        if (index == null) {
            return indexIn(names, names.length, name);
        }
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
