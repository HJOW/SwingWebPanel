package org.duckdns.hjow.swingwebpanel.layout;

import java.util.Locale;

/** Applies the supported CSS text-transform values. / 지원하는 CSS text-transform 값을 적용한다. */
public final class TextTransform {
    /** Only static text transformations are provided. / 정적 텍스트 변환만 제공한다. */
    private TextTransform() {
    }

    /**
     * Transforms one logical text segment. / 논리 텍스트 세그먼트 하나를 변환한다.
     * @param text source text / 원문
     * @param keyword CSS keyword / CSS 키워드
     * @return transformed text / 변환된 텍스트
     */
    public static String apply(String text, String keyword) {
        if ("uppercase".equals(keyword)) {
            return text.toUpperCase(Locale.ROOT);
        }
        if ("lowercase".equals(keyword)) {
            return text.toLowerCase(Locale.ROOT);
        }
        if ("capitalize".equals(keyword)) {
            StringBuilder output = new StringBuilder(text.length());
            boolean start = true;
            // 단어의 첫 글자만 대문자로 바꾼다.
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                output.append(start && Character.isLetter(c) ? Character.toUpperCase(c) : c);
                start = Character.isWhitespace(c);
            }
            return output.toString();
        }
        return text;
    }
}
