package wasmtest;

import java.util.HashMap;
import java.util.Map;

/**
 * One index space of a module during text parsing: symbolic {@code $name}
 * identifiers and numeric indices share the same 0-based numbering. Names are
 * registered in a first pass, so an identifier may be used before its
 * definition appears in the source; an unknown name is an error.
 * <p>
 * 텍스트 해석 중 모듈의 인덱스 공간 하나이다. 기호 이름 {@code $name} 과 숫자
 * 인덱스가 같은 0부터의 번호를 공유한다. 이름은 먼저 등록되므로 정의보다 앞에서
 * 이름을 쓸 수 있으며, 모르는 이름은 오류다.
 */
public final class NameSpace {
    /** Registered names to indices. / 등록한 이름과 인덱스. */
    private final Map<String, Integer> byName = new HashMap<String, Integer>();

    /** Number of entries, named or anonymous. / 이름이 있든 없든 항목 수. */
    private int count;

    /**
     * Registers the next entry.
     * 다음 항목을 등록한다.
     *
     * @param name identifier starting with {@code $} or null / {@code $} 로 시작하는 이름 또는 null
     * @return index of the new entry / 새 항목의 인덱스
     */
    public int define(String name) {
        if (name != null && byName.containsKey(name)) {
            throw new WastParseException("Duplicate identifier " + name);
        }
        int index = count++;
        if (name != null) {
            byName.put(name, Integer.valueOf(index));
        }
        return index;
    }

    /**
     * Resolves an identifier or a numeric index.
     * 이름 또는 숫자 인덱스를 해석한다.
     *
     * @param token {@code $name} or a number / {@code $name} 또는 숫자
     * @return resolved index / 해석한 인덱스
     */
    public int resolve(String token) {
        if (token.startsWith("$")) {
            Integer index = byName.get(token);
            if (index == null) {
                throw new WastParseException("Unknown identifier " + token);
            }
            return index.intValue();
        }
        return Numbers.parseIndex(token);
    }

    /**
     * Returns the number of registered entries.
     * 등록된 항목 수를 반환한다.
     *
     * @return entry count / 항목 수
     */
    public int size() {
        return count;
    }
}
