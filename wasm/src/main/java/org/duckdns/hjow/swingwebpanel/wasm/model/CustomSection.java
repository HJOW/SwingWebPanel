package org.duckdns.hjow.swingwebpanel.wasm.model;

/**
 * One custom section (Core §5.5.1): a name and an uninterpreted payload.
 * <p>
 * 사용자 정의 섹션 하나(Core §5.5.1)이다. 이름과 해석하지 않는 본문을 담는다.
 */
public final class CustomSection {
    /** Section name. / 섹션 이름. */
    private final String name;

    /** Uninterpreted payload bytes. / 해석하지 않는 본문 바이트. */
    private final byte[] data;

    /**
     * Creates a custom section.
     * 사용자 정의 섹션을 만든다.
     *
     * @param name section name / 섹션 이름
     * @param data payload bytes / 본문 바이트
     */
    public CustomSection(String name, byte[] data) {
        this.name = name;
        this.data = data.clone();
    }

    /**
     * Returns the section name.
     * 섹션 이름을 반환한다.
     *
     * @return name / 이름
     */
    public String getName() {
        return name;
    }

    /**
     * Returns a copy of the payload.
     * 본문의 복사본을 반환한다.
     *
     * @return payload bytes / 본문 바이트
     */
    public byte[] getData() {
        return data.clone();
    }
}
