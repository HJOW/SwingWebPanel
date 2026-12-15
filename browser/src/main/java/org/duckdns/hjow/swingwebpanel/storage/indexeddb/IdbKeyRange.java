package org.duckdns.hjow.swingwebpanel.storage.indexeddb;

/** An inclusive or exclusive IndexedDB range over immutable keys. / 불변 IndexedDB 키의 포함 또는 제외 범위. */
public final class IdbKeyRange {
    /** The range including every valid key. / 모든 유효한 키를 포함하는 범위. */
    public static final IdbKeyRange ALL = new IdbKeyRange(null, null, true, true);
    /** Lower key or no bound. / 하한 키. 하한이 없으면 null. */
    private final IdbKey lower;
    /** Upper key or no bound. / 상한 키. 상한이 없으면 null. */
    private final IdbKey upper;
    /** Whether the lower key itself is excluded. / 하한 키 자체를 제외하는지 여부. */
    private final boolean lowerOpen;
    /** Whether the upper key itself is excluded. / 상한 키 자체를 제외하는지 여부. */
    private final boolean upperOpen;

    /** Creates a checked range and treats a missing bound as open. / 범위를 검증하고 없는 한계는 열린 값으로 간주한다. */
    public IdbKeyRange(IdbKey lower, IdbKey upper, boolean lowerOpen, boolean upperOpen) {
        if (lower != null && upper != null) {
            int order = lower.compareTo(upper);
            if (order > 0 || order == 0 && (lowerOpen || upperOpen)) {
                throw new IllegalArgumentException("Invalid IndexedDB key bounds");
            }
        }
        this.lower = lower;
        this.upper = upper;
        this.lowerOpen = lower == null || lowerOpen;
        this.upperOpen = upper == null || upperOpen;
    }

    /** Returns the lower limit, if any. / 설정한 경우 하한을 반환한다. */
    public IdbKey lower() {
        return lower;
    }

    /** Returns the upper limit, if any. / 설정한 경우 상한을 반환한다. */
    public IdbKey upper() {
        return upper;
    }

    /** Tells whether the lower bound is open. / 하한이 열려 있는지 확인한다. */
    public boolean lowerOpen() {
        return lowerOpen;
    }

    /** Tells whether the upper bound is open. / 상한이 열려 있는지 확인한다. */
    public boolean upperOpen() {
        return upperOpen;
    }

    /** Checks whether the key lies in this range. / 키가 이 범위에 속하는지 확인한다. */
    public boolean includes(IdbKey key) {
        int below = lower == null ? 1 : key.compareTo(lower);
        int above = upper == null ? -1 : key.compareTo(upper);
        return (below > 0 || below == 0 && !lowerOpen) && (above < 0 || above == 0 && !upperOpen);
    }
}
