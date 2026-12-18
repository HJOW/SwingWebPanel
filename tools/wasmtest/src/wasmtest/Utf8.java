package wasmtest;

/**
 * Strict UTF-8 decoder for the text format. Java's decoder has historically
 * accepted surrogate code points, so the scalar-value rules are checked here:
 * no overlong forms, no surrogates and nothing above U+10FFFF.
 * <p>
 * 텍스트 형식용 엄격한 UTF-8 해독기이다. Java 해독기는 과거에 서로게이트 코드
 * 포인트를 받아들였으므로 스칼라 값 규칙을 여기서 확인한다: 과잉 인코딩, 서로게이트,
 * U+10FFFF 초과를 허용하지 않는다.
 */
public final class Utf8 {
    /** Prevents construction of the stateless utility. / 상태 없는 유틸리티의 인스턴스 생성을 막는다. */
    private Utf8() {
    }

    /**
     * Decodes a byte range as strict UTF-8.
     * 바이트 범위를 엄격한 UTF-8 로 해독한다.
     *
     * @param bytes source / 원본
     * @param offset start / 시작
     * @param length byte count / 바이트 수
     * @return decoded text / 해독한 문자열
     */
    public static String decode(byte[] bytes, int offset, int length) {
        StringBuilder text = new StringBuilder(length);
        int index = offset;
        int end = offset + length;
        // 범위 끝까지 UTF-8 시퀀스를 하나씩 해독한다.
        while (index < end) {
            int first = bytes[index] & 0xff;
            int codePoint;
            int needed;
            if (first < 0x80) {
                codePoint = first;
                needed = 0;
            } else if (first >= 0xc2 && first <= 0xdf) {
                codePoint = first & 0x1f;
                needed = 1;
            } else if (first >= 0xe0 && first <= 0xef) {
                codePoint = first & 0x0f;
                needed = 2;
            } else if (first >= 0xf0 && first <= 0xf4) {
                codePoint = first & 0x07;
                needed = 3;
            } else {
                throw new WastParseException("Malformed UTF-8 lead byte");
            }
            index++;
            // 선두 바이트가 요구한 연속 바이트를 검사해 코드 포인트에 합친다.
            for (int continuation = 0; continuation < needed; continuation++) {
                if (index >= end) {
                    throw new WastParseException("Truncated UTF-8 sequence");
                }
                int next = bytes[index] & 0xff;
                if ((next & 0xc0) != 0x80) {
                    throw new WastParseException("Malformed UTF-8 continuation");
                }
                codePoint = (codePoint << 6) | (next & 0x3f);
                index++;
            }
            int minimum = needed == 0 ? 0 : (needed == 1 ? 0x80 : (needed == 2 ? 0x800 : 0x10000));
            if (codePoint < minimum || codePoint > 0x10ffff
                    || (codePoint >= 0xd800 && codePoint <= 0xdfff)) {
                throw new WastParseException("Malformed UTF-8 code point");
            }
            text.appendCodePoint(codePoint);
        }
        return text.toString();
    }
}
