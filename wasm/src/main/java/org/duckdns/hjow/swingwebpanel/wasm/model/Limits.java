package org.duckdns.hjow.swingwebpanel.wasm.model;

/**
 * Resizable limits of a memory or table (Core §2.3.4): a minimum and an
 * optional maximum. Relationship checks belong to validation; this class only
 * carries the decoded numbers.
 * <p>
 * 메모리나 테이블의 가변 한도(Core §2.3.4)이다. 최솟값과 선택적 최댓값을 담는다.
 * 최소·최대 관계 검사는 검증 단계에 속하며, 이 클래스는 해석한 수만 보관한다.
 */
public final class Limits {
    /** Minimum size. / 최솟값. */
    private final int min;

    /** Maximum size bits. / 최댓값 비트. */
    private final int max;

    /** Whether a maximum was declared. / 최댓값이 선언되었는지. */
    private final boolean hasMax;

    /**
     * Creates limits.
     * 한도를 만든다.
     *
     * @param min minimum size / 최솟값
     * @param max maximum size or -1 / 최댓값 또는 -1
     */
    public Limits(int min, int max) {
        this(min, max, max != -1);
    }

    /**
     * Creates limits with an explicit maximum flag, so a declared maximum of
     * 0xFFFFFFFF is not confused with an absent one.
     * 최댓값 유무를 명시해 한도를 만든다. 선언된 최댓값 0xFFFFFFFF 가 없는 것과
     * 혼동되지 않게 한다.
     *
     * @param min minimum bits / 최솟값 비트
     * @param max maximum bits / 최댓값 비트
     * @param hasMax whether the maximum is declared / 최댓값 선언 여부
     */
    public Limits(int min, int max, boolean hasMax) {
        this.min = min;
        this.max = max;
        this.hasMax = hasMax;
    }

    /**
     * Returns the minimum.
     * 최솟값을 반환한다.
     *
     * @return minimum / 최솟값
     */
    public int getMin() {
        return min;
    }

    /**
     * Returns the maximum, or -1 when the limit is unbounded in the binary.
     * 최댓값을 반환하며, 바이너리에 없으면 -1 이다.
     *
     * @return maximum or -1 / 최댓값 또는 -1
     */
    public int getMax() {
        return max;
    }

    /**
     * Tells whether a maximum was declared.
     * 최댓값이 선언되었는지 알려 준다.
     *
     * @return true when max is not -1 / 최댓값이 -1 이 아니면 true
     */
    public boolean hasMax() {
        return hasMax;
    }

    /**
     * Formats the limits.
     * 한도를 문자열로 나타낸다.
     *
     * @return text such as {@code 1..2} or {@code 1..} / {@code 1..2} 또는 {@code 1..} 같은 문자열
     */
    public String toString() {
        return hasMax ? min + ".." + (max & 0xffffffffL) : min + "..";
    }
}
