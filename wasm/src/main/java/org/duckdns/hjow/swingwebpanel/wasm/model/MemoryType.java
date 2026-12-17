package org.duckdns.hjow.swingwebpanel.wasm.model;

/**
 * Type of a linear memory (Core §2.3.5): limits measured in 64 KiB pages.
 * <p>
 * 선형 메모리의 타입(Core §2.3.5)이다. 한도는 64 KiB 페이지 단위로 센다.
 */
public final class MemoryType {
    /** Page size in bytes (Core §4.2.8). / 바이트 단위 페이지 크기(Core §4.2.8). */
    public static final int PAGE_SIZE = 65536;

    /** Page limits. / 페이지 한도. */
    private final Limits limits;

    /**
     * Creates a memory type.
     * 메모리 타입을 만든다.
     *
     * @param limits page limits / 페이지 한도
     */
    public MemoryType(Limits limits) {
        if (limits == null) {
            throw new IllegalArgumentException("Memory limits are null");
        }
        this.limits = limits;
    }

    /**
     * Returns the page limits.
     * 페이지 한도를 반환한다.
     *
     * @return limits / 한도
     */
    public Limits getLimits() {
        return limits;
    }

    /**
     * Formats the type.
     * 타입을 문자열로 나타낸다.
     *
     * @return text / 문자열
     */
    public String toString() {
        return "memory " + limits;
    }
}
