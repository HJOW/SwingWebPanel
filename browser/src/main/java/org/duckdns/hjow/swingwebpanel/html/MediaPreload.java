package org.duckdns.hjow.swingwebpanel.html;

import org.duckdns.hjow.swingwebpanel.dom.Namespaces;

/**
 * Resolves the HTML media preload enumerated attribute for both playback and IDL reflection.
 * <p>
 * 재생과 IDL 반영에 함께 쓰는 HTML 미디어 preload 열거 속성의 값을 해석한다.
 */
public final class MediaPreload {

    /**
     * Prevents construction of the attribute helper.
     * <p>
     * 속성 도우미는 인스턴스로 만들지 않는다.
     */
    private MediaPreload() {
    }

    /**
     * Returns the canonical keyword. The component uses automatic loading as its default hint.
     * <p>
     * 정규 키워드를 반환한다. 컴포넌트의 기본 적재 힌트는 자동이다.
     *
     * @param contentValue the raw content attribute or null / 원래 콘텐츠 속성 값 또는 null
     * @return none, metadata or auto / none, metadata 또는 auto
     */
    public static String keyword(String contentValue) {
        String value = contentValue == null ? "" : Namespaces.asciiLower(contentValue);
        // 열거 키워드는 ASCII 대소문자만 무시한다. 공백이 붙은 값은 기본 상태를 사용한다.
        if ("none".equals(value) || "metadata".equals(value)) {
            return value;
        }
        return "auto";
    }
}
