package org.duckdns.hjow.swingwebpanel.layout;

import java.util.Locale;

/** Applies the supported CSS text-transform values. / 지원하는 CSS text-transform 값을 적용한다. */
public final class TextTransform {
    /** Noncontiguous pairs in MathML Core Appendix C.1. MathML Core 부록 C.1에서 연속하지 않는 원문·변환 문자 쌍. */
    private static final int[] MATH_ITALIC_EXCEPTIONS = {
        'h', 0x210E, 0x0131, 0x1D6A4, 0x0237, 0x1D6A5, 0x03F4, 0x1D6F3,
        0x2207, 0x1D6FB, 0x2202, 0x1D715, 0x03F5, 0x1D716, 0x03D1, 0x1D717,
        0x03F0, 0x1D718, 0x03D5, 0x1D719, 0x03F1, 0x1D71A, 0x03D6, 0x1D71B
    };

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
        if ("math-auto".equals(keyword) && text.length() == 1) {
            // 부록의 원문은 BMP 문자이며 변환 결과는 보충 문자가 될 수 있다.
            int source = text.charAt(0);
            int italic = mathItalic(source);
            return italic == source ? text : new String(Character.toChars(italic));
        }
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

    /**
     * Maps one source character to its MathML Core mathematical italic form.
     * 원문 문자 하나를 MathML Core의 수학 이탤릭 문자로 바꾼다.
     * @param source the Unicode source value / 원문의 유니코드 값
     * @return the mapped character, or the same value without a mapping / 변환 문자. 대응이 없으면 같은 값
     */
    private static int mathItalic(int source) {
        if (source >= 'A' && source <= 'Z') {
            return 0x1D434 + source - 'A';
        }
        if (source >= 'a' && source <= 'z' && source != 'h') {
            return 0x1D44E + source - 'a';
        }
        if (source >= 0x0391 && source <= 0x03A9 && source != 0x03A2) {
            return 0x1D6E2 + source - 0x0391;
        }
        if (source >= 0x03B1 && source <= 0x03C9) {
            return 0x1D6FC + source - 0x03B1;
        }
        // 알파벳 범위에서 빠진 형태와 수학 연산자를 확인한다.
        for (int i = 0; i < MATH_ITALIC_EXCEPTIONS.length; i += 2) {
            if (MATH_ITALIC_EXCEPTIONS[i] == source) {
                return MATH_ITALIC_EXCEPTIONS[i + 1];
            }
        }
        return source;
    }
}
