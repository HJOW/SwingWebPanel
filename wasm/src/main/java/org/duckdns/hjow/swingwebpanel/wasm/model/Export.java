package org.duckdns.hjow.swingwebpanel.wasm.model;

/**
 * One export entry (Core §2.5.4): an external name, the kind of the exported
 * item and its index in that kind's index space.
 * <p>
 * 내보내기 항목 하나(Core §2.5.4)이다. 외부 이름, 내보내는 대상의 종류, 그 종류의
 * 인덱스 공간에서의 위치를 담는다.
 */
public final class Export {
    /** Function export kind byte. / 함수 내보내기 종류 바이트. */
    public static final int FUNCTION = 0;

    /** Table export kind byte. / 테이블 내보내기 종류 바이트. */
    public static final int TABLE = 1;

    /** Memory export kind byte. / 메모리 내보내기 종류 바이트. */
    public static final int MEMORY = 2;

    /** Global export kind byte. / 전역 내보내기 종류 바이트. */
    public static final int GLOBAL = 3;

    /** External name. / 외부 이름. */
    private final String name;

    /** One of the four kind constants. / 네 종류 상수 중 하나. */
    private final int kind;

    /** Index in the kind's index space. / 해당 종류 인덱스 공간에서의 위치. */
    private final int index;

    /**
     * Creates an export entry.
     * 내보내기 항목을 만든다.
     *
     * @param name external name / 외부 이름
     * @param kind export kind / 내보내기 종류
     * @param index index in that kind / 해당 종류의 위치
     */
    public Export(String name, int kind, int index) {
        this.name = name;
        this.kind = kind;
        this.index = index;
    }

    /**
     * Returns the external name.
     * 외부 이름을 반환한다.
     *
     * @return name / 이름
     */
    public String getName() {
        return name;
    }

    /**
     * Returns the export kind.
     * 내보내기 종류를 반환한다.
     *
     * @return one of the kind constants / 종류 상수 중 하나
     */
    public int getKind() {
        return kind;
    }

    /**
     * Returns the index in the kind's index space.
     * 해당 종류 인덱스 공간에서의 위치를 반환한다.
     *
     * @return index / 위치
     */
    public int getIndex() {
        return index;
    }

    /**
     * Formats the entry.
     * 항목을 문자열로 나타낸다.
     *
     * @return text / 문자열
     */
    public String toString() {
        return name + ":" + kind + ":" + index;
    }
}
