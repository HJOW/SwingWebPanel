package org.duckdns.hjow.swingwebpanel.js;

/**
 * The optimization groups of one realm (plan item P66-01-c). Every group changes only how the engine works inside, never
 * what a script can observe, so a realm with all groups off must give the same results as a realm with all groups on. The
 * regression tests run in both settings to prove this.
 * <p>
 * A new realm takes its initial setting from the system property {@link #PROPERTY}: <code>all</code> (the default),
 * <code>none</code>, or a comma separated list of group names ({@link #name(int)}). A host can change the setting of one
 * realm with {@link #setEnabled(int, boolean)} on the thread that owns the realm before it runs scripts; code that already
 * runs may keep the earlier setting. Realms never share this object.
 * <p>
 * realm 하나의 최적화 묶음(계획 항목 P66-01-c). 모든 묶음은 엔진 내부의 동작 방식만 바꾸고 스크립트가 관찰하는 결과는 바꾸지 않는다.
 * 따라서 모든 묶음을 끈 realm 과 켠 realm 의 결과는 같아야 하며, 회귀 시험을 두 설정으로 실행해 이를 확인한다.
 * <p>
 * 새 realm 은 시스템 속성 {@link #PROPERTY} 에서 처음 설정을 읽는다: <code>all</code>(기본값), <code>none</code>, 또는 쉼표로 구분한
 * 묶음 이름 목록({@link #name(int)}). 호스트는 스크립트를 실행하기 전에 realm 을 소유한 스레드에서 {@link #setEnabled(int, boolean)} 로
 * realm 하나의 설정을 바꿀 수 있다. 이미 실행 중인 코드는 이전 설정을 유지할 수 있다. realm 끼리 이 객체를 공유하지 않는다.
 */
public final class JsOptimizations {

    /**
     * System property with the initial setting of new realms.
     * <p>
     * 새 realm 의 처음 설정을 정하는 시스템 속성.
     */
    public static final String PROPERTY = "swingwebpanel.js.optimizations";

    /**
     * Fast paths that keep the engine structure (plan item P66-02), name <code>fast-paths</code>.
     * <p>
     * 엔진 구조를 바꾸지 않는 빠른 경로(계획 항목 P66-02). 이름 <code>fast-paths</code>.
     */
    public static final int FAST_PATHS = 1;

    /**
     * Statically resolved variables in slot environments (plan item P66-03), name <code>slots</code>.
     * <p>
     * 정적으로 해석한 변수와 슬롯 환경(계획 항목 P66-03). 이름 <code>slots</code>.
     */
    public static final int SLOT_ENVIRONMENTS = 2;

    /**
     * Object shapes and inline caches (plan item P66-04), name <code>shapes</code>.
     * <p>
     * 객체 shape 와 인라인 캐시(계획 항목 P66-04). 이름 <code>shapes</code>.
     */
    public static final int OBJECT_SHAPES = 4;

    /**
     * Specialized execution trees (plan item P66-05), name <code>exec-tree</code>. They were not implemented, so this group
     * changes nothing; the name stays accepted.
     * <p>
     * 특수화한 실행 트리(계획 항목 P66-05). 이름 <code>exec-tree</code>. 구현하지 않았으므로 이 묶음은 아무것도 바꾸지 않으며 이름은 계속
     * 받는다.
     */
    public static final int EXEC_TREE = 8;

    /**
     * Dropping the trees of functions without inner functions until their first call (plan item P66-06), name
     * <code>lazy-functions</code>.
     * <p>
     * 안에 함수가 없는 함수의 트리를 첫 호출까지 버리기(계획 항목 P66-06). 이름 <code>lazy-functions</code>.
     */
    public static final int LAZY_FUNCTIONS = 16;

    /**
     * All groups.
     * <p>
     * 모든 묶음.
     */
    public static final int ALL = FAST_PATHS | SLOT_ENVIRONMENTS | OBJECT_SHAPES | EXEC_TREE | LAZY_FUNCTIONS;

    /**
     * The groups in the order of their bits.
     * <p>
     * 비트 순서의 묶음 목록.
     */
    private static final int[] GROUPS = { FAST_PATHS, SLOT_ENVIRONMENTS, OBJECT_SHAPES, EXEC_TREE, LAZY_FUNCTIONS };

    /**
     * The names of {@link #GROUPS}.
     * <p>
     * {@link #GROUPS} 의 이름.
     */
    private static final String[] NAMES = { "fast-paths", "slots", "shapes", "exec-tree", "lazy-functions" };

    /**
     * The enabled groups as a bit set.
     * <p>
     * 켜진 묶음의 비트 집합.
     */
    private int enabled;

    /**
     * The Object.prototype of the realm, which carries the {@link #OBJECT_SHAPES} setting to its objects; null until the
     * realm has created its built-ins.
     * <p>
     * realm 의 Object.prototype. {@link #OBJECT_SHAPES} 설정을 객체들에 전한다. realm 이 내장 객체를 만들기 전에는 null.
     */
    private JsObject objectPrototype;

    /**
     * Creates the setting of a new realm from the system property {@link #PROPERTY}.
     * <p>
     * 시스템 속성 {@link #PROPERTY} 로 새 realm 의 설정을 만든다.
     *
     * @throws IllegalArgumentException if the property names an unknown group / 속성이 모르는 묶음 이름을 가지면
     */
    public JsOptimizations() {
        String text;
        try {
            text = System.getProperty(PROPERTY);
        } catch (SecurityException e) {
            // 속성을 읽을 수 없는 환경에서는 기본값을 쓴다.
            text = null;
        }
        enabled = text == null ? ALL : parse(text);
    }

    /**
     * Parses a setting text: <code>all</code>, <code>none</code> or a comma separated list of group names.
     * <p>
     * 설정 문자열을 해석한다: <code>all</code>, <code>none</code> 또는 쉼표로 구분한 묶음 이름 목록.
     *
     * @param text the text / 문자열
     * @return the bit set of groups / 묶음의 비트 집합
     * @throws IllegalArgumentException if the text is null or names an unknown group / 문자열이 null 이거나 모르는 묶음 이름이 있으면
     */
    public static int parse(String text) {
        if (text == null) {
            throw new IllegalArgumentException("optimization setting is null");
        }
        String trimmed = text.trim();
        if (trimmed.equals("all")) {
            return ALL;
        }
        if (trimmed.equals("none")) {
            return 0;
        }
        int bits = 0;
        String[] parts = trimmed.split(",");
        // 쉼표로 나눈 이름마다 해당 묶음의 비트를 더한다.
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i].trim();
            int group = 0;
            // 이름 표에서 같은 이름을 찾는다.
            for (int k = 0; k < NAMES.length; k++) {
                if (NAMES[k].equals(part)) {
                    group = GROUPS[k];
                }
            }
            if (group == 0) {
                throw new IllegalArgumentException("unknown optimization group '" + part + "' (use all, none, or a list of: "
                        + describe(ALL) + ")");
            }
            bits |= group;
        }
        return bits;
    }

    /**
     * Returns the name of one group as used in the system property.
     * <p>
     * 시스템 속성에 쓰는 묶음 하나의 이름을 반환한다.
     *
     * @param group one group constant / 묶음 상수 하나
     * @return the name / 이름
     * @throws IllegalArgumentException if the value is not one group / 값이 묶음 하나가 아니면
     */
    public static String name(int group) {
        // 묶음 표에서 같은 상수를 찾는다.
        for (int i = 0; i < GROUPS.length; i++) {
            if (GROUPS[i] == group) {
                return NAMES[i];
            }
        }
        throw new IllegalArgumentException("not an optimization group: " + group);
    }

    /**
     * Describes a bit set: <code>all</code>, <code>none</code> or the group names separated by commas.
     * <p>
     * 비트 집합을 설명한다: <code>all</code>, <code>none</code> 또는 쉼표로 구분한 묶음 이름.
     *
     * @param bits the bit set / 비트 집합
     * @return the text, which {@link #parse(String)} accepts / {@link #parse(String)} 이 받는 문자열
     */
    private static String describe(int bits) {
        StringBuilder sb = new StringBuilder();
        // 켜진 묶음의 이름을 순서대로 잇는다.
        for (int i = 0; i < GROUPS.length; i++) {
            if ((bits & GROUPS[i]) != 0) {
                if (sb.length() > 0) {
                    sb.append(',');
                }
                sb.append(NAMES[i]);
            }
        }
        return sb.toString();
    }

    /**
     * Tests whether a group is enabled.
     * <p>
     * 묶음이 켜져 있는지 검사한다.
     *
     * @param group one group constant / 묶음 상수 하나
     * @return true if enabled / 켜져 있으면 true
     */
    public boolean isEnabled(int group) {
        return (enabled & group) != 0;
    }

    /**
     * Turns groups on or off for this realm.
     * <p>
     * 이 realm 의 묶음을 켜거나 끈다.
     *
     * @param groups one group constant or several combined with <code>|</code> / 묶음 상수 하나 또는 <code>|</code> 로 합친 여러 개
     * @param on     true to enable / 켜려면 true
     * @throws IllegalArgumentException if the value has bits outside {@link #ALL} / 값에 {@link #ALL} 밖의 비트가 있으면
     */
    public void setEnabled(int groups, boolean on) {
        if ((groups & ~ALL) != 0) {
            throw new IllegalArgumentException("not an optimization group: " + groups);
        }
        enabled = on ? (enabled | groups) : (enabled & ~groups);
        attach(objectPrototype);
    }

    /**
     * Connects the setting to the Object.prototype of its realm.
     * <p>
     * 설정을 realm 의 Object.prototype 에 연결한다.
     *
     * @param prototype the Object.prototype, or null before it exists / Object.prototype. 아직 없으면 null
     */
    void attach(JsObject prototype) {
        objectPrototype = prototype;
        if (prototype != null) {
            prototype.shapesAllowed = isEnabled(OBJECT_SHAPES);
        }
    }

    /**
     * Returns the enabled groups as a bit set.
     * <p>
     * 켜진 묶음을 비트 집합으로 반환한다.
     *
     * @return the bit set / 비트 집합
     */
    public int getEnabled() {
        return enabled;
    }

    /**
     * Returns the setting as text: <code>all</code>, <code>none</code> or the enabled group names.
     * <p>
     * 설정을 문자열로 반환한다: <code>all</code>, <code>none</code> 또는 켜진 묶음 이름.
     *
     * @return the text, which {@link #parse(String)} accepts / {@link #parse(String)} 이 받는 문자열
     */
    public String toString() {
        if (enabled == ALL) {
            return "all";
        }
        return enabled == 0 ? "none" : describe(enabled);
    }
}
